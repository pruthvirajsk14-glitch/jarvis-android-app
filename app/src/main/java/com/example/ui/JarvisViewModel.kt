package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.DeviceAutomationManager
import com.example.ai.InstalledAppShortcut
import com.example.ai.JarvisAiEngine
import com.example.ai.JarvisAiStreamEvent
import com.example.ai.RealtimeTools
import com.example.core.SystemTelemetryMonitor
import com.example.core.SystemTelemetrySnapshot
import com.example.data.ConversationMessage
import com.example.data.JarvisLanguage
import com.example.data.JarvisOrbState
import com.example.data.JarvisPreferences
import com.example.data.JarvisRepository
import com.example.data.JarvisSettings
import com.example.data.MemoryItem
import com.example.data.PendingActionRequest
import com.example.data.PendingMemorySuggestion
import com.example.data.TtsProviderMode
import com.example.data.UserProfile
import com.example.voice.JarvisVoiceEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface FirestoreUiState<out T> {
    data object Loading : FirestoreUiState<Nothing>
    data class Success<T>(val data: T) : FirestoreUiState<T>
    data class Error(val message: String) : FirestoreUiState<Nothing>
}

class JarvisViewModel(
    private val app: Application,
    private val repository: JarvisRepository,
    private val currentUserId: String,
    private val displayName: String
) : ViewModel() {

    private val preferences = JarvisPreferences(app)
    private val telemetryMonitor = SystemTelemetryMonitor(app)
    private val realtimeTools = RealtimeTools()
    val automationManager = DeviceAutomationManager(app)
    private val aiEngine = JarvisAiEngine(realtimeTools, automationManager)
    val voiceEngine = JarvisVoiceEngine(app, viewModelScope)

    val settings: StateFlow<JarvisSettings> = preferences.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = JarvisSettings()
        )

    val conversationsState: StateFlow<FirestoreUiState<List<ConversationMessage>>> =
        repository.observeConversations(currentUserId)
            .map<List<ConversationMessage>, FirestoreUiState<List<ConversationMessage>>> {
                FirestoreUiState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing conversations", rootError)
                emit(FirestoreUiState.Error(rootError.message ?: "Failed to load conversation history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = FirestoreUiState.Loading
            )

    val memoriesState: StateFlow<FirestoreUiState<List<MemoryItem>>> =
        repository.observeMemories(currentUserId)
            .map<List<MemoryItem>, FirestoreUiState<List<MemoryItem>>> {
                FirestoreUiState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing memories", rootError)
                emit(FirestoreUiState.Error(rootError.message ?: "Failed to load personal memory"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = FirestoreUiState.Loading
            )

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _streamingResponse = MutableStateFlow("")
    val streamingResponse: StateFlow<String> = _streamingResponse.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _pendingAction = MutableStateFlow<PendingActionRequest?>(null)
    val pendingAction: StateFlow<PendingActionRequest?> = _pendingAction.asStateFlow()

    private val _pendingMemorySuggestion = MutableStateFlow<PendingMemorySuggestion?>(null)
    val pendingMemorySuggestion: StateFlow<PendingMemorySuggestion?> = _pendingMemorySuggestion.asStateFlow()

    private val _telemetry = MutableStateFlow(telemetryMonitor.capture())
    val telemetry: StateFlow<SystemTelemetrySnapshot> = _telemetry.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppShortcut>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppShortcut>> = _installedApps.asStateFlow()

    init {
        viewModelScope.launch {
            val initialSettings = preferences.settingsFlow.first()
            repository.ensureUserProfile(
                displayName = displayName,
                preferredLanguage = initialSettings.selectedLanguage.code,
                voiceId = initialSettings.voiceId,
                memoryEnabled = initialSettings.memoryEnabled
            )
        }
        viewModelScope.launch {
            _installedApps.value = automationManager.listInstalledApps(24)
        }
        viewModelScope.launch {
            while (isActive) {
                _telemetry.value = telemetryMonitor.capture()
                delay(2500L)
            }
        }
    }

    fun computeOrbState(
        isListening: Boolean,
        isWakeArmed: Boolean,
        isThinking: Boolean,
        isSynthesizingVoice: Boolean,
        isSpeaking: Boolean
    ): JarvisOrbState = when {
        isThinking -> JarvisOrbState.THINKING
        isSynthesizingVoice -> JarvisOrbState.SYNTHESIZING
        isListening -> JarvisOrbState.LISTENING
        isSpeaking -> JarvisOrbState.SPEAKING
        isWakeArmed -> JarvisOrbState.WAKE_ARMED
        else -> JarvisOrbState.STANDBY
    }

    fun sendUserQuery(rawText: String, speakResponse: Boolean = true) {
        val query = rawText.trim()
        if (query.isEmpty() || _isThinking.value) return

        viewModelScope.launch {
            _statusMessage.value = null
            _isThinking.value = true
            _streamingResponse.value = ""

            val currentSettings = settings.value
            val userLangInfo = aiEngine.detectLanguageInfo(query, currentSettings.selectedLanguage)

            // Save user message to Firestore
            repository.addConversationMessage(
                role = "user",
                text = query,
                language = userLangInfo.firestoreTag,
                sourceTag = "conversation"
            )

            val currentMemories = (memoriesState.value as? FirestoreUiState.Success)?.data.orEmpty()
            val recentHistory = (conversationsState.value as? FirestoreUiState.Success)?.data.orEmpty()

            try {
                var finalEvent: JarvisAiStreamEvent.Completed? = null
                aiEngine.streamJarvisResponse(
                    userPrompt = query,
                    preferredLanguage = currentSettings.selectedLanguage,
                    modelName = currentSettings.aiModelName,
                    memoryEnabled = currentSettings.memoryEnabled,
                    memories = currentMemories,
                    recentHistory = recentHistory
                ).collect { event ->
                    when (event) {
                        is JarvisAiStreamEvent.Delta -> {
                            _streamingResponse.value = event.accumulatedText
                        }
                        is JarvisAiStreamEvent.Completed -> {
                            finalEvent = event
                        }
                    }
                }

                val completed = finalEvent
                if (completed != null) {
                    repository.addConversationMessage(
                        role = "jarvis",
                        text = completed.finalText,
                        language = completed.firestoreLanguageTag,
                        sourceTag = completed.sourceTag,
                        toolSummary = completed.toolSummary
                    )

                    if (completed.proposedAction != null) {
                        _pendingAction.value = completed.proposedAction
                    }
                    if (completed.proposedMemory != null && currentSettings.memoryEnabled) {
                        _pendingMemorySuggestion.value = completed.proposedMemory
                    }

                    if (speakResponse) {
                        voiceEngine.speak(
                            text = completed.finalText,
                            languageCode = completed.detectedLanguageCode,
                            voiceId = currentSettings.voiceId,
                            providerMode = currentSettings.ttsProviderMode,
                            speed = currentSettings.speechSpeed,
                            volume = currentSettings.speechVolume,
                            onComplete = {
                                if (currentSettings.continuousMode && !currentSettings.micMuted) {
                                    startCommandListening()
                                } else if (currentSettings.wakeWordEnabled && !currentSettings.micMuted) {
                                    startWakeWordListening()
                                }
                            }
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                _statusMessage.value = "Request timed out after 60s. Please retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to process query", e)
                _statusMessage.value = e.localizedMessage ?: "Jarvis AI encountered an error."
            } finally {
                _isThinking.value = false
                _streamingResponse.value = ""
            }
        }
    }

    fun startCommandListening() {
        val currentSettings = settings.value
        if (currentSettings.micMuted) {
            _statusMessage.value = "Microphone is muted. Unmute to listen."
            return
        }
        voiceEngine.startListening(
            language = currentSettings.selectedLanguage,
            wakeWordMode = false,
            onCommand = { spokenText ->
                sendUserQuery(spokenText, speakResponse = true)
            },
            onError = { err ->
                _statusMessage.value = err
            }
        )
    }

    fun startWakeWordListening() {
        val currentSettings = settings.value
        if (currentSettings.micMuted) return
        voiceEngine.startListening(
            language = currentSettings.selectedLanguage,
            wakeWordMode = true,
            onCommand = { spokenText ->
                sendUserQuery(spokenText, speakResponse = true)
            },
            onError = { err ->
                _statusMessage.value = err
            }
        )
    }

    fun stopVoiceActivity() {
        voiceEngine.stopSpeaking()
        voiceEngine.stopListening()
    }

    fun toggleMicMute() {
        viewModelScope.launch {
            val nextMuted = !settings.value.micMuted
            preferences.updateSettings { it.copy(micMuted = nextMuted) }
            if (nextMuted) {
                voiceEngine.stopListening()
            }
        }
    }

    fun setLanguage(language: JarvisLanguage) {
        viewModelScope.launch {
            preferences.updateSettings { it.copy(selectedLanguage = language) }
            repository.updateUserProfilePreferences(
                preferredLanguage = language.code,
                voiceId = settings.value.voiceId,
                memoryEnabled = settings.value.memoryEnabled
            )
        }
    }

    fun setVoiceId(voiceId: String) {
        val clean = voiceId.trim().ifBlank { UserProfile.DEFAULT_VOICE_ID }
        viewModelScope.launch {
            preferences.updateSettings { it.copy(voiceId = clean) }
            repository.updateUserProfilePreferences(
                preferredLanguage = settings.value.selectedLanguage.code,
                voiceId = clean,
                memoryEnabled = settings.value.memoryEnabled
            )
        }
    }

    fun setTtsProviderMode(mode: TtsProviderMode) {
        viewModelScope.launch {
            preferences.updateSettings { it.copy(ttsProviderMode = mode) }
        }
    }

    fun setSpeechSpeed(speed: Float) {
        viewModelScope.launch {
            preferences.updateSettings { it.copy(speechSpeed = speed) }
        }
    }

    fun setSpeechVolume(volume: Float) {
        viewModelScope.launch {
            preferences.updateSettings { it.copy(speechVolume = volume) }
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.updateSettings { it.copy(wakeWordEnabled = enabled) }
            if (!enabled) {
                voiceEngine.stopListening()
            }
        }
    }

    fun setContinuousMode(enabled: Boolean) {
        viewModelScope.launch {
            preferences.updateSettings { it.copy(continuousMode = enabled) }
        }
    }

    fun setAiModel(modelName: String) {
        viewModelScope.launch {
            preferences.updateSettings { it.copy(aiModelName = modelName) }
        }
    }

    fun setMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.updateSettings { it.copy(memoryEnabled = enabled) }
            repository.updateUserProfilePreferences(
                preferredLanguage = settings.value.selectedLanguage.code,
                voiceId = settings.value.voiceId,
                memoryEnabled = enabled
            )
        }
    }

    fun proposeShortcutAction(actionType: String, argument: String = "") {
        _pendingAction.value = automationManager.buildConfirmationRequest(actionType, argument)
    }

    fun confirmPendingAction() {
        val action = _pendingAction.value ?: return
        _pendingAction.value = null
        val result = automationManager.executeAction(action)
        _statusMessage.value = result.fold(
            onSuccess = { it },
            onFailure = { it.localizedMessage ?: "Action failed" }
        )
    }

    fun dismissPendingAction() {
        _pendingAction.value = null
    }

    fun approvePendingMemory() {
        val suggestion = _pendingMemorySuggestion.value ?: return
        _pendingMemorySuggestion.value = null
        saveMemory(
            title = suggestion.title,
            content = suggestion.content,
            category = suggestion.category,
            language = suggestion.language,
            pinned = false
        )
    }

    fun dismissPendingMemory() {
        _pendingMemorySuggestion.value = null
    }

    fun saveMemory(
        title: String,
        content: String,
        category: String = "note",
        language: String = "en",
        pinned: Boolean = false
    ) {
        if (!settings.value.memoryEnabled) {
            _statusMessage.value = "Personal memory is currently disabled in Settings."
            return
        }
        viewModelScope.launch {
            val res = repository.addMemory(title, content, category, language, pinned)
            _statusMessage.value = res.fold(
                onSuccess = { "Saved to Jarvis Memory Vault" },
                onFailure = { it.localizedMessage ?: "Failed to save memory" }
            )
        }
    }

    fun updateMemory(item: MemoryItem) {
        viewModelScope.launch {
            val res = repository.updateMemory(item)
            if (res.isFailure) {
                _statusMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Update failed"
            }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            val res = repository.deleteMemory(memoryId)
            _statusMessage.value = res.fold(
                onSuccess = { "Memory deleted" },
                onFailure = { it.localizedMessage ?: "Delete failed" }
            )
        }
    }

    fun clearConversationHistory() {
        viewModelScope.launch {
            val res = repository.clearConversations()
            _statusMessage.value = res.fold(
                onSuccess = { "Conversation history cleared" },
                onFailure = { it.localizedMessage ?: "Failed to clear history" }
            )
        }
    }

    fun testVoice(languageCode: String) {
        val sample = when (languageCode) {
            "hi" -> "नमस्ते! मैं जार्विस हूँ। आपकी सहायता के लिए तैयार हूँ।"
            "mr" -> "नमस्कार! मी जार्विस आहे. मी तुम्हाला कशी मदत करू शकतो?"
            else -> "Hello! I am Jarvis, online and ready to assist you."
        }
        val current = settings.value
        voiceEngine.speak(
            text = sample,
            languageCode = languageCode,
            voiceId = current.voiceId,
            providerMode = current.ttsProviderMode,
            speed = current.speechSpeed,
            volume = current.speechVolume
        )
    }

    fun replayMessage(message: ConversationMessage) {
        val current = settings.value
        val fallbackLang = when (message.language) {
            "en", "hi", "mr" -> message.language
            else -> aiEngine.detectLanguageCode(message.text, JarvisLanguage.AUTO)
        }
        voiceEngine.speak(
            text = message.text,
            languageCode = fallbackLang,
            voiceId = current.voiceId,
            providerMode = current.ttsProviderMode,
            speed = current.speechSpeed,
            volume = current.speechVolume
        )
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
        voiceEngine.clearVoiceStatus()
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
    }

    private companion object {
        const val TAG = "JarvisViewModel"
    }
}
