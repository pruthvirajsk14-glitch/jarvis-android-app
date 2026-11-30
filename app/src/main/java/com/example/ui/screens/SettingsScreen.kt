package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.JarvisLanguage
import com.example.data.TtsProviderMode
import com.example.data.UserProfile
import com.example.ui.JarvisViewModel
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisCrimson
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisDeepBlack
import com.example.ui.theme.JarvisEmerald
import com.example.ui.theme.JarvisOutlineBlue
import com.example.ui.theme.JarvisSurfaceNavy
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: JarvisViewModel,
    userEmail: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isSynthesizingVoice by viewModel.voiceEngine.isSynthesizingVoice.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val activeProvider by viewModel.voiceEngine.activeProviderLabel.collectAsStateWithLifecycle()
    val voiceStatusMessage by viewModel.voiceEngine.voiceStatusMessage.collectAsStateWithLifecycle()
    val elevenLabsReady = remember { viewModel.voiceEngine.isElevenLabsKeyConfigured() }

    var voiceIdDraft by remember(settings.voiceId) { mutableStateOf(settings.voiceId) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                Text("JARVIS CONFIGURATION", style = MaterialTheme.typography.headlineSmall, color = JarvisCyan)
                Text(
                    text = "Signed in as ${userEmail.ifBlank { "Authenticated User" }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Language Selection
        item {
            SettingsCard("MULTILINGUAL COMMUNICATION") {
                Text(
                    text = "Select automatic language detection or force a response language:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    JarvisLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.selectedLanguage == lang,
                            onClick = { viewModel.setLanguage(lang) },
                            label = { Text(lang.code.uppercase(), style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = JarvisCyan.copy(alpha = 0.22f),
                                selectedLabelColor = JarvisCyan
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Voice ID & TTS Provider
        item {
            SettingsCard("VOICE & ELEVENLABS CONFIGURATION") {
                OutlinedTextField(
                    value = voiceIdDraft,
                    onValueChange = { voiceIdDraft = it },
                    label = { Text("ElevenLabs Voice ID") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_id_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.setVoiceId(voiceIdDraft) },
                        colors = ButtonDefaults.buttonColors(containerColor = JarvisCyan, contentColor = JarvisDeepBlack),
                        modifier = Modifier.testTag("save_voice_id_button")
                    ) {
                        Text("Apply Voice ID")
                    }
                    OutlinedButton(
                        onClick = {
                            voiceIdDraft = UserProfile.DEFAULT_VOICE_ID
                            viewModel.setVoiceId(UserProfile.DEFAULT_VOICE_ID)
                        }
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Default")
                    }
                }

                Text("TTS Provider Mode", style = MaterialTheme.typography.labelMedium, color = JarvisCyan)
                TtsProviderMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.ttsProviderMode == mode,
                        onClick = { viewModel.setTtsProviderMode(mode) },
                        label = { Text(mode.label, style = MaterialTheme.typography.bodyMedium) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = String.format(Locale.US, "Speech Speed: %.2fx", settings.speechSpeed),
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = settings.speechSpeed,
                    onValueChange = { viewModel.setSpeechSpeed(it) },
                    valueRange = 0.6f..1.6f,
                    colors = SliderDefaults.colors(thumbColor = JarvisCyan, activeTrackColor = JarvisCyan)
                )

                Text(
                    text = "Speech Volume: ${(settings.speechVolume * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = settings.speechVolume,
                    onValueChange = { viewModel.setSpeechVolume(it) },
                    valueRange = 0.0f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = JarvisCyan, activeTrackColor = JarvisCyan)
                )

                Text("Test Voice Output (Unified Voice ID: ${settings.voiceId})", style = MaterialTheme.typography.labelMedium, color = JarvisCyan)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.testVoice("en") }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.RecordVoiceOver, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("EN")
                    }
                    OutlinedButton(onClick = { viewModel.testVoice("hi") }, modifier = Modifier.weight(1f)) {
                        Text("हिन्दी")
                    }
                    OutlinedButton(onClick = { viewModel.testVoice("mr") }, modifier = Modifier.weight(1f)) {
                        Text("मराठी")
                    }
                }
                if (isSynthesizingVoice || isSpeaking) {
                    Surface(
                        color = JarvisOutlineBlue.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isSynthesizingVoice) {
                                    CircularProgressIndicator(
                                        color = JarvisCyan,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .testTag("settings_voice_loading")
                                    )
                                    Text(
                                        text = "Synthesizing ElevenLabs voice...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = JarvisCyan
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = null,
                                        tint = JarvisEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Playing via $activeProvider",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = JarvisEmerald
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { viewModel.stopVoiceActivity() },
                                modifier = Modifier.testTag("settings_stop_voice_button")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = "Stop voice playback", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop")
                            }
                        }
                    }
                }
                if (!voiceStatusMessage.isNullOrBlank()) {
                    Text(
                        text = voiceStatusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisAmber
                    )
                }
            }
        }

        // Wake-Word & Conversation Settings
        item {
            SettingsCard("WAKE-WORD & CONVERSATION") {
                SettingToggleRow(
                    title = "Wake-Word Mode (\"Hey Jarvis\")",
                    subtitle = "Listen passively for Hey Jarvis to trigger commands hands-free.",
                    checked = settings.wakeWordEnabled,
                    onCheckedChange = { viewModel.setWakeWordEnabled(it) }
                )
                SettingToggleRow(
                    title = "Continuous Conversation",
                    subtitle = "Automatically re-arm microphone after Jarvis finishes speaking.",
                    checked = settings.continuousMode,
                    onCheckedChange = { viewModel.setContinuousMode(it) }
                )
            }
        }

        // AI Model Configuration
        item {
            SettingsCard("AI MODEL CONFIGURATION") {
                val models = listOf(
                    "gemini-3.8-flash" to "Gemini 3.8 Flash (Recommended)",
                    "gemini-3.5-flash-lite" to "Gemini 3.5 Flash-Lite (Ultra Fast)",
                    "gemini-4-argon" to "Gemini 4 Argon (Deep Reasoning)"
                )
                models.forEach { (id, label) ->
                    FilterChip(
                        selected = settings.aiModelName == id,
                        onClick = { viewModel.setAiModel(id) },
                        label = { Text(label) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // API Configuration Status
        item {
            SettingsCard("API & PROVIDER STATUS") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = JarvisEmerald)
                    Text("Firebase AI Logic + App Check: Provisioned", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = if (elevenLabsReady) Icons.Default.CheckCircle else Icons.Default.Info,
                        contentDescription = null,
                        tint = if (elevenLabsReady) JarvisEmerald else JarvisAmber
                    )
                    Text(
                        text = if (elevenLabsReady) {
                            "ElevenLabs API Key: Configured via Secrets"
                        } else {
                            "ElevenLabs API Key: Not set (using Android Multilingual TTS fallback). Add ELEVENLABS_API_KEY in AI Studio Secrets for custom voice ${UserProfile.DEFAULT_VOICE_ID}."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (elevenLabsReady) MaterialTheme.colorScheme.onSurface else JarvisAmber
                    )
                }
            }
        }

        // Privacy, Memory & Account
        item {
            SettingsCard("PRIVACY, MEMORY & ACCOUNT") {
                SettingToggleRow(
                    title = "Personal Memory System",
                    subtitle = "Allow Jarvis to save and use personal preferences & project context.",
                    checked = settings.memoryEnabled,
                    onCheckedChange = { viewModel.setMemoryEnabled(it) }
                )
                OutlinedButton(
                    onClick = { viewModel.clearConversationHistory() },
                    modifier = Modifier.fillMaxWidth().testTag("clear_history_button")
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, tint = JarvisAmber)
                    Spacer(Modifier.width(6.dp))
                    Text("Clear Conversation History", color = JarvisAmber)
                }
                Button(
                    onClick = {
                        viewModel.stopVoiceActivity()
                        signOutJarvisUser(credentialManager, scope)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisCrimson),
                    modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Sign Out")
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = JarvisSurfaceNavy),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
            .border(1.dp, JarvisOutlineBlue, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = JarvisCyan)
            content()
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
