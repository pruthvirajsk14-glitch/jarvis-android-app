package com.example.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class RealtimeToolResult(
    val toolName: String,
    val summary: String,
    val rawContext: String
)

class RealtimeTools {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetchRelevantRealtimeContext(
        query: String,
        detectedLangCode: String
    ): RealtimeToolResult? = withContext(Dispatchers.IO) {
        val lower = query.lowercase(Locale.ROOT)
        return@withContext when {
            isWeatherQuery(lower) -> fetchLiveWeather(extractCityFromQuery(query))
            isNewsQuery(lower) -> fetchLiveTechAndWorldNews()
            isTimeDateQuery(lower) -> buildLiveTimeDate()
            isSearchOrCurrentInfoQuery(lower) -> fetchWikipediaLiveSummary(query, detectedLangCode)
            else -> null
        }
    }

    fun buildLiveTimeDate(): RealtimeToolResult {
        val now = Date()
        val enFormat = SimpleDateFormat("EEEE, MMMM d, yyyy 'at' hh:mm:ss a z", Locale.ENGLISH).format(now)
        val hiFormat = SimpleDateFormat("EEEE, d MMMM yyyy, hh:mm a", Locale.forLanguageTag("hi-IN")).format(now)
        val mrFormat = SimpleDateFormat("EEEE, d MMMM yyyy, hh:mm a", Locale.forLanguageTag("mr-IN")).format(now)
        return RealtimeToolResult(
            toolName = "System Clock",
            summary = "Live Device Time & Date",
            rawContext = "Current Device Time (English): $enFormat\nHindi: $hiFormat\nMarathi: $mrFormat"
        )
    }

    suspend fun fetchLiveWeather(cityInput: String): RealtimeToolResult = withContext(Dispatchers.IO) {
        val city = cityInput.ifBlank { "Mumbai" }
        try {
            val encodedCity = URLEncoder.encode(city, "UTF-8")
            val geoReq = Request.Builder()
                .url("https://geocoding-api.open-meteo.com/v1/search?name=$encodedCity&count=1&language=en&format=json")
                .build()
            val geoBody = client.newCall(geoReq).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext weatherFallbackError("Geocoding HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
            val results = JSONObject(geoBody).optJSONArray("results")
            if (results == null || results.length() == 0) {
                return@withContext weatherFallbackError("Location '$city' not found")
            }
            val place = results.getJSONObject(0)
            val lat = place.getDouble("latitude")
            val lon = place.getDouble("longitude")
            val resolvedName = listOfNotNull(
                place.optString("name").takeIf { it.isNotBlank() },
                place.optString("admin1").takeIf { it.isNotBlank() },
                place.optString("country").takeIf { it.isNotBlank() }
            ).joinToString(", ")

            val weatherReq = Request.Builder()
                .url("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,apparent_temperature,wind_speed_10m,weather_code&timezone=auto")
                .build()
            val weatherBody = client.newCall(weatherReq).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext weatherFallbackError("Weather HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
            val current = JSONObject(weatherBody).getJSONObject("current")
            val temp = current.optDouble("temperature_2m")
            val feelsLike = current.optDouble("apparent_temperature")
            val humidity = current.optInt("relative_humidity_2m")
            val wind = current.optDouble("wind_speed_10m")
            val wmo = describeWmoCode(current.optInt("weather_code", -1))

            RealtimeToolResult(
                toolName = "Open-Meteo Live Weather",
                summary = "Live Weather: $resolvedName (${temp}°C, $wmo)",
                rawContext = "LIVE WEATHER DATA for $resolvedName (fetched just now): Temperature ${temp}°C, Feels like ${feelsLike}°C, Condition: $wmo, Humidity: $humidity%, Wind Speed: $wind km/h."
            )
        } catch (e: Exception) {
            weatherFallbackError(e.localizedMessage ?: "Network unavailable")
        }
    }

    suspend fun fetchLiveTechAndWorldNews(): RealtimeToolResult = withContext(Dispatchers.IO) {
        try {
            val topIdsReq = Request.Builder()
                .url("https://hacker-news.firebaseio.com/v0/topstories.json")
                .build()
            val idsBody = client.newCall(topIdsReq).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext newsFallbackError("News HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
            val idsArray = JSONArray(idsBody)
            val stories = mutableListOf<String>()
            val limit = minOf(5, idsArray.length())
            for (i in 0 until limit) {
                val id = idsArray.getLong(i)
                val itemReq = Request.Builder()
                    .url("https://hacker-news.firebaseio.com/v0/item/$id.json")
                    .build()
                client.newCall(itemReq).execute().use { itemResp ->
                    if (itemResp.isSuccessful) {
                        val obj = JSONObject(itemResp.body?.string().orEmpty())
                        val title = obj.optString("title")
                        val score = obj.optInt("score")
                        if (title.isNotBlank()) {
                            stories.add("${i + 1}. $title ($score pts)")
                        }
                    }
                }
            }
            if (stories.isEmpty()) return@withContext newsFallbackError("No headlines retrieved")
            RealtimeToolResult(
                toolName = "Live Tech Headlines",
                summary = "Live Top Stories (${stories.size} items)",
                rawContext = "LIVE CURRENT TECH & WORLD HEADLINES (fetched just now from Hacker News):\n" + stories.joinToString("\n")
            )
        } catch (e: Exception) {
            newsFallbackError(e.localizedMessage ?: "Network unavailable")
        }
    }

    suspend fun fetchWikipediaLiveSummary(query: String, langCode: String): RealtimeToolResult? = withContext(Dispatchers.IO) {
        try {
            val wikiLang = when (langCode) {
                "hi" -> "hi"
                "mr" -> "mr"
                else -> "en"
            }
            val cleanQuery = query
                .replace(Regex("(?i)(search|wikipedia|wiki|what is|who is|tell me about|explain|बारे में|काय आहे|माहिती)"), "")
                .trim()
                .ifBlank { query.trim() }
            val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
            val searchReq = Request.Builder()
                .url("https://$wikiLang.wikipedia.org/w/api.php?action=opensearch&search=$encoded&limit=1&namespace=0&format=json")
                .header("User-Agent", "JarvisAIAndroid/1.0")
                .build()
            val searchBody = client.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                resp.body?.string().orEmpty()
            }
            val array = JSONArray(searchBody)
            val titles = array.optJSONArray(1) ?: return@withContext null
            if (titles.length() == 0) return@withContext null
            val topTitle = titles.getString(0)
            val encodedTitle = URLEncoder.encode(topTitle.replace(" ", "_"), "UTF-8")
            val sumReq = Request.Builder()
                .url("https://$wikiLang.wikipedia.org/api/rest_v1/page/summary/$encodedTitle")
                .header("User-Agent", "JarvisAIAndroid/1.0")
                .build()
            val sumBody = client.newCall(sumReq).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                resp.body?.string().orEmpty()
            }
            val sumJson = JSONObject(sumBody)
            val extract = sumJson.optString("extract")
            if (extract.isBlank()) return@withContext null
            RealtimeToolResult(
                toolName = "Live Wikipedia ($wikiLang)",
                summary = "Live Web Knowledge: $topTitle",
                rawContext = "LIVE RETRIEVED WIKIPEDIA SUMMARY for '$topTitle': $extract"
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun weatherFallbackError(reason: String) = RealtimeToolResult(
        toolName = "Open-Meteo Live Weather",
        summary = "Weather lookup failed ($reason)",
        rawContext = "LIVE WEATHER LOOKUP FAILED: $reason. Inform the user clearly that live weather could not be retrieved right now."
    )

    private fun newsFallbackError(reason: String) = RealtimeToolResult(
        toolName = "Live Headlines",
        summary = "News lookup failed ($reason)",
        rawContext = "LIVE NEWS LOOKUP FAILED: $reason. Inform the user clearly that live headlines could not be retrieved right now."
    )

    private fun isWeatherQuery(q: String): Boolean =
        listOf("weather", "temperature", "forecast", "मौसम", "तापमान", "हवामान", "पाऊस", "rain").any { q.contains(it) }

    private fun isNewsQuery(q: String): Boolean =
        listOf("news", "headlines", "latest update", "बातमी", "बातम्या", "समाचार", "ताज्या", "tech updates").any { q.contains(it) }

    private fun isTimeDateQuery(q: String): Boolean =
        listOf("time", "date", "today", "समय", "तारीख", "वेळ", "आजची तारीख", "किती वाजले").any { q.contains(it) }

    private fun isSearchOrCurrentInfoQuery(q: String): Boolean =
        listOf("search", "look up", "wikipedia", "latest", "current", "माहिती", "शोध", "खोजो").any { q.contains(it) }

    private fun extractCityFromQuery(query: String): String {
        val regex = Regex("(?i)(?:weather|temperature|forecast|in|at|for)\\s+([A-Za-z\\s]{2,30})")
        val match = regex.findAll(query).lastOrNull()?.groupValues?.getOrNull(1)?.trim()
        if (!match.isNullOrBlank()) return match
        return when {
            query.contains("pune", true) || query.contains("पुणे") -> "Pune"
            query.contains("delhi", true) || query.contains("दिल्ली") -> "New Delhi"
            query.contains("bengaluru", true) || query.contains("bangalore", true) -> "Bengaluru"
            query.contains("nagpur", true) || query.contains("नागपूर") -> "Nagpur"
            else -> "Mumbai"
        }
    }

    private fun describeWmoCode(code: Int): String = when (code) {
        0 -> "Clear sky"
        1, 2, 3 -> "Partly cloudy"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Drizzle"
        61, 63, 65 -> "Rain"
        71, 73, 75 -> "Snow"
        80, 81, 82 -> "Rain showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Moderate conditions"
    }
}
