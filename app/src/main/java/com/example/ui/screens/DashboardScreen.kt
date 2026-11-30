package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.LanguageDetector
import com.example.data.ConversationMessage
import com.example.data.JarvisLanguage
import com.example.data.PendingActionRequest
import com.example.data.PendingMemorySuggestion
import com.example.ui.FirestoreUiState
import com.example.ui.JarvisViewModel
import com.example.ui.components.JarvisOrbVisualizer
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisCrimson
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisDeepBlack
import com.example.ui.theme.JarvisElectricBlue
import com.example.ui.theme.JarvisEmerald
import com.example.ui.theme.JarvisOutlineBlue
import com.example.ui.theme.JarvisSurfaceElevated
import com.example.ui.theme.JarvisSurfaceNavy

@Composable
fun DashboardScreen(
    viewModel: JarvisViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()
    val isWakeArmed by viewModel.voiceEngine.isWakeArmed.collectAsStateWithLifecycle()
    val isSynthesizingVoice by viewModel.voiceEngine.isSynthesizingVoice.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceEngine.partialTranscript.collectAsStateWithLifecycle()
    val audioLevel by viewModel.voiceEngine.audioLevel.collectAsStateWithLifecycle()
    val activeProvider by viewModel.voiceEngine.activeProviderLabel.collectAsStateWithLifecycle()
    val voiceStatusMessage by viewModel.voiceEngine.voiceStatusMessage.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val streamingResponse by viewModel.streamingResponse.collectAsStateWithLifecycle()
    val pendingAction by viewModel.pendingAction.collectAsStateWithLifecycle()
    val pendingMemory by viewModel.pendingMemorySuggestion.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

    val orbState = viewModel.computeOrbState(
        isListening = isListening,
        isWakeArmed = isWakeArmed,
        isThinking = isThinking,
        isSynthesizingVoice = isSynthesizingVoice,
        isSpeaking = isSpeaking
    )
    var textInput by remember { mutableStateOf("") }
    var showLanguageMenu by remember { mutableStateOf(false) }
    var micPermissionError by remember { mutableStateOf<String?>(null) }
    var pendingStartAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionError = null
            pendingStartAction?.invoke()
        } else {
            micPermissionError = "Microphone permission is required for voice commands."
        }
        pendingStartAction = null
    }

    fun launchWithMicPermission(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            micPermissionError = null
            action()
        } else {
            pendingStartAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val messages = (conversationsState as? FirestoreUiState.Success)?.data.orEmpty()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, streamingResponse) {
        if (messages.isNotEmpty() || streamingResponse.isNotEmpty()) {
            val totalCount = messages.size + if (streamingResponse.isNotEmpty()) 1 else 0
            val target = (totalCount - 1).coerceAtLeast(0)
            listState.animateScrollToItem(target)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
        ) {
            // Top HUD Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "J.A.R.V.I.S.",
                        style = MaterialTheme.typography.headlineSmall,
                        color = JarvisCyan
                    )
                    Text(
                        text = "CPU ${telemetry.cpuLoadPercent}% • RAM ${telemetry.ramPercent}% • $activeProvider",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box {
                        AssistChip(
                            onClick = { showLanguageMenu = true },
                            label = {
                                Text(
                                    text = settings.selectedLanguage.code.uppercase(),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Language,
                                    contentDescription = "Select language",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = JarvisSurfaceNavy,
                                labelColor = JarvisCyan,
                                leadingIconContentColor = JarvisCyan
                            ),
                            modifier = Modifier.testTag("language_selector_chip")
                        )
                        DropdownMenu(
                            expanded = showLanguageMenu,
                            onDismissRequest = { showLanguageMenu = false }
                        ) {
                            JarvisLanguage.entries.forEach { lang ->
                                DropdownMenuItem(
                                    text = { Text("${lang.displayName} (${lang.nativeLabel})") },
                                    onClick = {
                                        viewModel.setLanguage(lang)
                                        showLanguageMenu = false
                                    }
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { viewModel.toggleMicMute() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mic_mute_button")
                    ) {
                        Icon(
                            imageVector = if (settings.micMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = if (settings.micMuted) "Unmute microphone" else "Mute microphone",
                            tint = if (settings.micMuted) JarvisCrimson else JarvisCyan
                        )
                    }

                    if (isSynthesizingVoice || isSpeaking || isListening || isWakeArmed) {
                        IconButton(
                            onClick = { viewModel.stopVoiceActivity() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("stop_voice_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = "Stop speaking or listening",
                                tint = JarvisAmber
                            )
                        }
                    }
                }
            }

            // Central JARVIS Orb & Controls
            JarvisOrbVisualizer(
                orbState = orbState,
                audioLevel = audioLevel,
                micMuted = settings.micMuted,
                onOrbClick = {
                    if (isSynthesizingVoice || isSpeaking || isListening) {
                        viewModel.stopVoiceActivity()
                    } else {
                        launchWithMicPermission { viewModel.startCommandListening() }
                    }
                },
                modifier = Modifier.padding(vertical = 2.dp)
            )

            // Quick Mode Chips (Wake Word & Continuous)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = isWakeArmed || settings.wakeWordEnabled,
                    onClick = {
                        val next = !settings.wakeWordEnabled
                        viewModel.setWakeWordEnabled(next)
                        if (next) {
                            launchWithMicPermission { viewModel.startWakeWordListening() }
                        }
                    },
                    label = { Text("Wake: Hey Jarvis", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Hearing,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = JarvisElectricBlue.copy(alpha = 0.25f),
                        selectedLabelColor = JarvisCyan,
                        selectedLeadingIconColor = JarvisCyan
                    ),
                    modifier = Modifier.testTag("wake_word_chip")
                )
                Spacer(modifier = Modifier.width(8.dp))
                FilterChip(
                    selected = settings.continuousMode,
                    onClick = { viewModel.setContinuousMode(!settings.continuousMode) },
                    label = { Text("Continuous", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = JarvisEmerald.copy(alpha = 0.2f),
                        selectedLabelColor = JarvisEmerald
                    ),
                    modifier = Modifier.testTag("continuous_mode_chip")
                )
            }

            if (partialTranscript.isNotBlank()) {
                Text(
                    text = "\"$partialTranscript\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = JarvisEmerald,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(vertical = 4.dp)
                )
            }

            // Error or Status Banner
            val bannerText = micPermissionError ?: statusMessage ?: voiceStatusMessage
            AnimatedVisibility(visible = !bannerText.isNullOrBlank()) {
                Surface(
                    color = JarvisSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .border(1.dp, JarvisAmber.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = bannerText.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = JarvisAmber,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                micPermissionError = null
                                viewModel.clearStatusMessage()
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss banner", tint = JarvisAmber)
                        }
                    }
                }
            }

            // Pending Action Confirmation Card (Security Rule: Confirm sensitive operations)
            AnimatedVisibility(visible = pendingAction != null) {
                pendingAction?.let { req ->
                    ActionConfirmationCard(
                        request = req,
                        onApprove = { viewModel.confirmPendingAction() },
                        onDeny = { viewModel.dismissPendingAction() }
                    )
                }
            }

            // Pending Memory Suggestion Card
            AnimatedVisibility(visible = pendingMemory != null) {
                pendingMemory?.let { suggestion ->
                    MemorySuggestionCard(
                        suggestion = suggestion,
                        onSave = { viewModel.approvePendingMemory() },
                        onDismiss = { viewModel.dismissPendingMemory() }
                    )
                }
            }

            // Conversation Feed
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(JarvisSurfaceNavy.copy(alpha = 0.55f))
                    .border(1.dp, JarvisOutlineBlue, RoundedCornerShape(16.dp))
            ) {
                when (conversationsState) {
                    is FirestoreUiState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Syncing Jarvis Neural Log...",
                                style = MaterialTheme.typography.labelMedium,
                                color = JarvisCyan
                            )
                        }
                    }
                    is FirestoreUiState.Error -> {
                        val err = (conversationsState as FirestoreUiState.Error).message
                        Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodyMedium,
                                color = JarvisCrimson
                            )
                        }
                    }
                    is FirestoreUiState.Success -> {
                        if (messages.isEmpty() && streamingResponse.isEmpty()) {
                            EmptyConversationPrompt(
                                onPromptSelected = { viewModel.sendUserQuery(it) }
                            )
                        } else {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(messages, key = { it.id }) { message ->
                                    ConversationBubble(
                                        message = message,
                                        onReplayAudio = if (message.role == "jarvis") {
                                            { viewModel.replayMessage(message) }
                                        } else {
                                            null
                                        },
                                        onSaveToMemory = {
                                            val resolvedMemoryLang = LanguageDetector.detectLanguageInfo(
                                                text = message.text,
                                                preferred = JarvisLanguage.AUTO
                                            ).primaryCode
                                            viewModel.saveMemory(
                                                title = message.text.take(48),
                                                content = message.text,
                                                category = "note",
                                                language = resolvedMemoryLang
                                            )
                                        }
                                    )
                                }
                                if (streamingResponse.isNotEmpty()) {
                                    item(key = "streaming_bubble") {
                                        ConversationBubble(
                                            message = ConversationMessage(
                                                id = "streaming",
                                                role = "jarvis",
                                                text = streamingResponse,
                                                language = settings.selectedLanguage.code,
                                                sourceTag = "conversation"
                                            ),
                                            onReplayAudio = null,
                                            onSaveToMemory = null
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick App Shortcuts Strip
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                item {
                    ShortcutChip("Weather", Icons.Default.WbSunny) {
                        viewModel.sendUserQuery("What is the current weather?")
                    }
                }
                item {
                    ShortcutChip("Live News", Icons.Default.Newspaper) {
                        viewModel.sendUserQuery("Tell me today's latest tech news.")
                    }
                }
                item {
                    ShortcutChip("Google", Icons.Default.Search) {
                        viewModel.proposeShortcutAction("OPEN_CHROME")
                    }
                }
                item {
                    ShortcutChip("YouTube", Icons.Default.PlayArrow) {
                        viewModel.proposeShortcutAction("OPEN_YOUTUBE")
                    }
                }
                item {
                    ShortcutChip("WhatsApp", Icons.Default.Public) {
                        viewModel.proposeShortcutAction("OPEN_WHATSAPP")
                    }
                }
                item {
                    ShortcutChip("Spotify", Icons.Default.MusicNote) {
                        viewModel.proposeShortcutAction("OPEN_SPOTIFY")
                    }
                }
            }

            // Text & Voice Command Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    placeholder = {
                        Text(
                            text = "Ask in English, हिन्दी, or मराठी...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = JarvisCyan,
                        unfocusedBorderColor = JarvisOutlineBlue,
                        focusedContainerColor = JarvisSurfaceNavy,
                        unfocusedContainerColor = JarvisSurfaceNavy
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (textInput.isNotBlank()) {
                                viewModel.sendUserQuery(textInput)
                                textInput = ""
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("command_input_field")
                )

                Surface(
                    shape = CircleShape,
                    color = JarvisCyan,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .clickable(enabled = textInput.isNotBlank() && !isThinking) {
                            viewModel.sendUserQuery(textInput)
                            textInput = ""
                        }
                        .testTag("send_command_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send command to Jarvis",
                            tint = JarvisDeepBlack
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyConversationPrompt(
    onPromptSelected: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "JARVIS ONLINE",
            style = MaterialTheme.typography.titleSmall,
            color = JarvisCyan
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Speak or try a multilingual prompt:",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        val samples = listOf(
            "Hello Jarvis, how are you?",
            "Jarvis, आज मौसम कैसा है?",
            "Jarvis, मला आजची बातमी सांग."
        )
        samples.forEach { sample ->
            Surface(
                color = JarvisSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onPromptSelected(sample) }
                    .border(1.dp, JarvisOutlineBlue, RoundedCornerShape(12.dp))
            ) {
                Text(
                    text = sample,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun ConversationBubble(
    message: ConversationMessage,
    onReplayAudio: (() -> Unit)?,
    onSaveToMemory: (() -> Unit)?
) {
    val isJarvis = message.role == "jarvis"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isJarvis) Arrangement.Start else Arrangement.End
    ) {
        Surface(
            color = if (isJarvis) JarvisSurfaceElevated else JarvisElectricBlue.copy(alpha = 0.25f),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isJarvis) 4.dp else 16.dp,
                bottomEnd = if (isJarvis) 16.dp else 4.dp
            ),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .border(
                    width = 1.dp,
                    color = if (isJarvis) JarvisCyan.copy(alpha = 0.35f) else JarvisElectricBlue.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isJarvis) 4.dp else 16.dp,
                        bottomEnd = if (isJarvis) 16.dp else 4.dp
                    )
                )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val headerText = buildString {
                        append(if (isJarvis) "JARVIS" else "YOU")
                        append(" • ")
                        append(message.language.uppercase())
                        if (message.sourceTag == "realtime_tool") {
                            append(" • LIVE DATA")
                        } else if (message.sourceTag == "device_action") {
                            append(" • ACTION")
                        }
                    }
                    Text(
                        text = headerText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isJarvis) JarvisCyan else MaterialTheme.colorScheme.secondary
                    )
                    if (isJarvis) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (onReplayAudio != null) {
                                IconButton(
                                    onClick = onReplayAudio,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("replay_message_audio")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "Replay Jarvis response audio",
                                        tint = JarvisCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (onSaveToMemory != null) {
                                IconButton(
                                    onClick = onSaveToMemory,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("save_message_to_memory")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.BookmarkAdd,
                                        contentDescription = "Save response to Jarvis memory",
                                        tint = JarvisCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (message.toolSummary.isNotBlank()) {
                    Text(
                        text = "Source: ${message.toolSummary}",
                        style = MaterialTheme.typography.labelSmall,
                        color = JarvisEmerald,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun ActionConfirmationCard(
    request: PendingActionRequest,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = JarvisSurfaceElevated),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .border(1.dp, JarvisAmber, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Security, contentDescription = null, tint = JarvisAmber)
                Text(
                    text = "Confirm Action: ${request.title}",
                    style = MaterialTheme.typography.titleMedium,
                    color = JarvisAmber
                )
            }
            Text(
                text = request.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onApprove,
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisEmerald, contentColor = JarvisDeepBlack),
                    modifier = Modifier.testTag("confirm_action_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Authorize")
                }
                OutlinedButton(
                    onClick = onDeny,
                    modifier = Modifier.testTag("deny_action_button")
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
private fun MemorySuggestionCard(
    suggestion: PendingMemorySuggestion,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = JarvisSurfaceElevated),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .border(1.dp, JarvisCyan, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Save to Personal Memory? (${suggestion.category.uppercase()})",
                style = MaterialTheme.typography.labelMedium,
                color = JarvisCyan
            )
            Text(
                text = "${suggestion.title}: ${suggestion.content}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onSave,
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisCyan, contentColor = JarvisDeepBlack)
                ) {
                    Text("Save Memory")
                }
                OutlinedButton(onClick = onDismiss) {
                    Text("Dismiss")
                }
            }
        }
    }
}

@Composable
private fun ShortcutChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    AssistChip(
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = JarvisSurfaceNavy,
            labelColor = MaterialTheme.colorScheme.onSurface,
            leadingIconContentColor = JarvisCyan
        )
    )
}
