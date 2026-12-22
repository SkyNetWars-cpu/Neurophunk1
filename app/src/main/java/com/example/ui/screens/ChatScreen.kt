package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.InferenceBackendMode
import com.example.data.db.ChatMessageEntity
import com.example.domain.engine.ThinkingParser
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberSecondary
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoFontFamily
import com.example.ui.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: MainViewModel,
    onOpenPrompts: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val runtime by viewModel.runtimeState.collectAsStateWithLifecycle()
    val speechState by viewModel.speechState.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val summaries by viewModel.summaries.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val prompts by viewModel.prompts.collectAsStateWithLifecycle()
    val contextUsage by viewModel.contextUsage.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
    val routingHint by viewModel.lastRoutingHint.collectAsStateWithLifecycle()
    val thinkingDurationsMs by viewModel.thinkingDurationsMs.collectAsStateWithLifecycle()
    val liveThinkingMs by viewModel.liveThinkingMs.collectAsStateWithLifecycle()
    val feedbackRules by viewModel.feedbackRules.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()

    var inputText by rememberSaveable { mutableStateOf("") }
    var showSessionsSheet by remember { mutableStateOf(false) }
    var showContextSheet by remember { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }
    var showBackendMenu by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, streamingText.length) {
        if (messages.isNotEmpty() || streamingText.isNotEmpty()) {
            listState.animateScrollToItem((messages.size + if (streamingText.isNotEmpty()) 1 else 0).coerceAtLeast(1) - 1)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.speech.startListening { recognized ->
                inputText = if (inputText.isBlank()) recognized else "$inputText $recognized"
            }
        } else {
            viewModel.postToast("Нет разрешения на микрофон для голосового ввода.")
        }
    }

    val personaProfiles = remember(prompts) {
        prompts.filter { it.level == "persona" }
    }
    val activeProfileTitle = personaProfiles.firstOrNull { it.profileId == settings.activeProfileId }?.title ?: "General"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            title = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        val statusColor = when {
                            runtime.isGenerating -> AmberSecondary
                            runtime.isModelLoaded -> EmeraldSuccess
                            settings.backendMode == InferenceBackendMode.EXTERNAL_SERVER -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val statusText = when {
                            runtime.isGenerating -> "Генерация"
                            runtime.isModelLoaded -> runtime.loadedModelName.take(12)
                            settings.backendMode == InferenceBackendMode.EXTERNAL_SERVER -> "Сервер"
                            else -> "Офлайн"
                        }
                        StatusPill(
                            label = statusText,
                            color = statusColor,
                            modifier = Modifier.clickable { onOpenModels() },
                        )
                    }
                    Text(
                        text = "$activeProfileTitle • ${runtime.lastTokensPerSecond.let { if (it > 0f) "%.1f tok/s".format(it) else runtime.activeBackendLabel }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = { showSessionsSheet = true },
                    modifier = Modifier.testTag("chat_sessions_button"),
                ) {
                    Icon(Icons.Default.History, contentDescription = "История сессий")
                }
                IconButton(
                    onClick = { viewModel.createNewSession() },
                    modifier = Modifier.testTag("chat_new_session_button"),
                ) {
                    Icon(Icons.Default.AddComment, contentDescription = "Новая сессия")
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("chat_settings_button"),
                ) {
                    Icon(Icons.Default.Tune, contentDescription = "Настройки")
                }
            },
        )

        // Compact control bar: Backend switch, Profile switch, Context fill meter
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box {
                        FilterChip(
                            selected = false,
                            onClick = { showBackendMenu = true },
                            label = {
                                Text(
                                    when (settings.backendMode) {
                                        InferenceBackendMode.AUTO -> "Авто"
                                        InferenceBackendMode.LOCAL_GGUF -> "GGUF CPU"
                                        InferenceBackendMode.EXTERNAL_SERVER -> "Сервер PC"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            modifier = Modifier.testTag("chat_backend_chip"),
                        )
                        DropdownMenu(expanded = showBackendMenu, onDismissRequest = { showBackendMenu = false }) {
                            InferenceBackendMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            when (mode) {
                                                InferenceBackendMode.AUTO -> "Авто (локальная или сервер)"
                                                InferenceBackendMode.LOCAL_GGUF -> "Локальная GGUF (llama.cpp)"
                                                InferenceBackendMode.EXTERNAL_SERVER -> "Внешний сервер (HTTP/SSE)"
                                            }
                                        )
                                    },
                                    onClick = {
                                        viewModel.setBackendMode(mode)
                                        showBackendMenu = false
                                    }
                                )
                            }
                        }
                    }

                    Box {
                        FilterChip(
                            selected = false,
                            onClick = { showProfileMenu = true },
                            label = {
                                Text(
                                    activeProfileTitle.take(14),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                )
                            },
                            modifier = Modifier.testTag("chat_profile_chip"),
                        )
                        DropdownMenu(expanded = showProfileMenu, onDismissRequest = { showProfileMenu = false }) {
                            personaProfiles.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text(p.title) },
                                    onClick = {
                                        viewModel.setProfile(p.profileId)
                                        showProfileMenu = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Редактор промптов…") },
                                onClick = {
                                    showProfileMenu = false
                                    onOpenPrompts()
                                }
                            )
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    IconButton(
                        onClick = { viewModel.compressCurrentSession(auto = false) },
                        modifier = Modifier.testTag("chat_compress_button"),
                    ) {
                        Icon(
                            Icons.Default.Compress,
                            contentDescription = "Сжать контекст",
                            tint = if (contextUsage.needsCompression) AmberSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (summaries.isNotEmpty()) {
                        IconButton(
                            onClick = { viewModel.restoreSessionArchive() },
                            modifier = Modifier.testTag("chat_restore_archive_button"),
                        ) {
                            Icon(
                                Icons.Default.Restore,
                                contentDescription = "Восстановить архив",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                // Context fill bar (tap to open Context Memory & Periodic Compression controls)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .minimumInteractiveComponentSize()
                        .clickable { showContextSheet = true }
                        .padding(vertical = 4.dp)
                        .testTag("chat_context_bar"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "CTX ${contextUsage.totalTokens}/${contextUsage.maxContextTokens}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (contextUsage.needsCompression) AmberSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LinearProgressIndicator(
                        progress = { contextUsage.fillRatio.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = when {
                            contextUsage.fillRatio >= 0.9f -> CoralError
                            contextUsage.needsCompression -> AmberSecondary
                            else -> MaterialTheme.colorScheme.primary
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                    if (summaries.isNotEmpty()) {
                        Text(
                            text = "архив: ${summaries.sumOf { it.compressedMessageCount }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    } else if (settings.autoCompressEveryMessages > 0) {
                        Text(
                            text = "авто: /${settings.autoCompressEveryMessages}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = routingHint.isNotBlank()) {
            Text(
                text = "Маршрутизация: $routingHint",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Message stream
        if (messages.isEmpty() && streamingText.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                EmptyStateCard(
                    icon = Icons.Default.Terminal,
                    title = "Локальная станция готова",
                    subtitle = "Загрузите GGUF-модель во вкладке «Модели», подключите llama-server/Ollama или используйте локальные команды: «Запомни: …», «Покажи память», «Найди в памяти: …».",
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(messages, key = { it.id }) { msg ->
                    ChatBubble(
                        message = msg,
                        thinkingDurationMs = thinkingDurationsMs[msg.id],
                        onSpeak = {
                            val spoken = if (msg.role == "assistant") ThinkingParser.stripThinking(msg.content) else msg.content
                            viewModel.speech.speak(spoken.ifBlank { msg.content }, settings.ttsSpeed)
                        },
                        onStopSpeak = { viewModel.speech.stopSpeaking() },
                        isSpeaking = speechState.isSpeaking,
                    )
                }
                if (streamingText.isNotEmpty()) {
                    item(key = "streaming") {
                        val parsedLive = remember(streamingText) {
                            ThinkingParser.split(streamingText, isStreaming = true)
                        }
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(spring()),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = if (parsedLive.isThinkingInProgress) "РАЗМЫШЛЕНИЕ…" else "ГЕНЕРАЦИЯ…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (parsedLive.isThinkingInProgress) MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.primary,
                                )
                                if (parsedLive.hasThinking && parsedLive.thinking.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    ReasoningBox(
                                        thinkingText = parsedLive.thinking,
                                        isThinkingInProgress = parsedLive.isThinkingInProgress,
                                        durationMs = liveThinkingMs.takeIf { it > 0L },
                                    )
                                }
                                if (parsedLive.answer.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(text = parsedLive.answer, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick command chips + Deep Thinking toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val deepOn = settings.deepThinkingEnabled
            Surface(
                shape = RoundedCornerShape(50),
                color = if (deepOn) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (deepOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { viewModel.toggleDeepThinking() }
                    .testTag("chat_deep_thinking_toggle"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Psychology,
                        contentDescription = "Глубокое размышление",
                        modifier = Modifier.size(16.dp),
                        tint = if (deepOn) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (deepOn) "Глубокое размышление: ВКЛ" else "Глубокое размышление",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (deepOn) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (deepOn) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            listOf(
                "Запомни: " to "Запомни",
                "Покажи память" to "Память",
                "Найди в памяти: " to "Поиск в памяти",
                "Восстанови старый контекст" to "Вернуть архив",
            ).forEach { (cmd, label) ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.clickable {
                        if (cmd.endsWith(" ")) inputText = cmd else viewModel.sendMessage(cmd)
                    },
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Input bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = {
                        if (speechState.isListening) {
                            viewModel.speech.stopListening()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                viewModel.speech.startListening { recognized ->
                                    inputText = if (inputText.isBlank()) recognized else "$inputText $recognized"
                                }
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    modifier = Modifier.testTag("chat_voice_button"),
                ) {
                    Icon(
                        imageVector = if (speechState.isListening) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = "Голосовой ввод",
                        tint = if (speechState.isListening) CoralError else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Сообщение или команда…", style = MaterialTheme.typography.bodyMedium) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field"),
                    maxLines = 4,
                    shape = MaterialTheme.shapes.large,
                )

                if (runtime.isGenerating) {
                    IconButton(
                        onClick = { viewModel.stopGeneration() },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .testTag("chat_stop_button"),
                    ) {
                        Icon(
                            Icons.Default.Stop,
                            contentDescription = "Остановить генерацию",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                } else {
                    IconButton(
                        onClick = {
                            val toSend = inputText
                            inputText = ""
                            viewModel.sendMessage(toSend)
                        },
                        enabled = inputText.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (inputText.isNotBlank()) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                            .testTag("chat_send_button"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Отправить",
                            tint = if (inputText.isNotBlank()) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showSessionsSheet) {
        ModalBottomSheet(onDismissRequest = { showSessionsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("История сессий", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = {
                        viewModel.createNewSession()
                        showSessionsSheet = false
                    }) {
                        Text("+ Новая")
                    }
                }
                Spacer(Modifier.height(8.dp))
                sessions.forEach { sess ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable {
                                viewModel.selectSession(sess.id)
                                showSessionsSheet = false
                            },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = sess.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onClick = { viewModel.deleteSession(sess.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Удалить сессию", tint = CoralError)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showContextSheet) {
        ModalBottomSheet(onDismissRequest = { showContextSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Контекстная память и сжатие", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Активно: ${messages.size} сообщ. • CTX ${contextUsage.totalTokens}/${contextUsage.maxContextTokens}" +
                        if (summaries.isNotEmpty()) " • В архиве: ${summaries.sumOf { it.compressedMessageCount }}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { viewModel.compressCurrentSession(auto = false) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sheet_compress_now_button"),
                    ) {
                        Icon(Icons.Default.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Сжать сейчас")
                    }
                    if (summaries.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { viewModel.restoreSessionArchive() },
                            modifier = Modifier.testTag("sheet_restore_archive_button"),
                        ) {
                            Text("Вернуть архив")
                        }
                    }
                }

                Text(
                    text = if (settings.autoCompressEveryMessages <= 0) "Периодическое сжатие: только по порогу CTX"
                    else "Периодическое сжатие: каждые ${settings.autoCompressEveryMessages} сообщ.",
                    style = MaterialTheme.typography.labelMedium,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(0 to "Выкл", 6 to "6", 10 to "10", 16 to "16", 24 to "24").forEach { (count, label) ->
                        FilterChip(
                            selected = settings.autoCompressEveryMessages == count,
                            onClick = { viewModel.setAutoCompressEveryMessages(count) },
                            label = { Text(label) },
                        )
                    }
                }

                Text("Оставлять свежих сообщений: ${settings.keepRecentMessages}", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = settings.keepRecentMessages.toFloat(),
                    onValueChange = { viewModel.setKeepRecentMessages(it.toInt()) },
                    valueRange = 2f..20f,
                    steps = 17,
                )

                val latestSum = summaries.firstOrNull()
                if (latestSum != null) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Последняя сводка (${latestSum.compressedMessageCount} сообщ.)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                            if (latestSum.goal.isNotBlank()) Text("Цель: ${latestSum.goal}", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (latestSum.decisions.isNotBlank()) Text("Правила/решения: ${latestSum.decisions.replace('\n', ' ')}", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                val activeRules = feedbackRules.filter { it.isActive }.take(5)
                if (activeRules.isNotEmpty()) {
                    Text("Активные правила и запреты (${activeRules.size}):", style = MaterialTheme.typography.labelMedium)
                    activeRules.forEach { rule ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "• ${rule.correctionRule}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onClick = { viewModel.deleteFeedbackRule(rule.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Удалить правило", tint = CoralError, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                val activeMems = memories.filter { !it.isArchived }.take(4)
                if (activeMems.isNotEmpty()) {
                    Text("Записи памяти в контексте (${activeMems.size}):", style = MaterialTheme.typography.labelMedium)
                    activeMems.forEach { mem ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "• [${mem.category}] ${mem.content}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onClick = { viewModel.deleteMemory(mem.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Удалить запись памяти", tint = CoralError, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun ReasoningBox(
    thinkingText: String,
    isThinkingInProgress: Boolean,
    durationMs: Long? = null,
) {
    // Auto-expanded while the model is thinking; automatically collapses into one line once done.
    var userToggled by remember { mutableStateOf<Boolean?>(null) }
    val expanded = if (isThinkingInProgress) true else (userToggled ?: false)

    LaunchedEffect(isThinkingInProgress) {
        if (!isThinkingInProgress) {
            userToggled = false
        }
    }

    val headerLabel = when {
        isThinkingInProgress -> "Рассуждает…"
        durationMs != null && durationMs > 0L -> "Рассуждения • %.1f с".format(durationMs / 1000f)
        else -> "Рассуждения"
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.36f),
        border = BorderStroke(
            1.dp,
            if (isThinkingInProgress) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring())
            .testTag("reasoning_box"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable(enabled = !isThinkingInProgress) {
                        userToggled = !expanded
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("reasoning_toggle_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Psychology,
                    contentDescription = "Рассуждения модели",
                    modifier = Modifier.size(16.dp),
                    tint = if (isThinkingInProgress) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = headerLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = if (isThinkingInProgress) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!isThinkingInProgress) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Свернуть рассуждения" else "Показать рассуждения",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    text = thinkingText,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessageEntity,
    thinkingDurationMs: Long? = null,
    onSpeak: () -> Unit,
    onStopSpeak: () -> Unit,
    isSpeaking: Boolean,
) {
    val isUser = message.role == "user"
    val isTool = message.role == "tool"
    val isSystem = message.role == "system"
    val parsed = remember(message.content, message.role) {
        if (message.role == "assistant") ThinkingParser.split(message.content, isStreaming = false)
        else null
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 330.dp)
                .animateContentSize(spring()),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp,
            ),
            color = when {
                isUser -> MaterialTheme.colorScheme.primaryContainer
                isTool -> MaterialTheme.colorScheme.surfaceContainerLowest
                isSystem -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                1.dp,
                when {
                    isUser -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    isTool -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                    isSystem -> AmberSecondary.copy(alpha = 0.4f)
                    else -> MaterialTheme.colorScheme.outline
                }
            ),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when {
                            isUser -> "ВЫ"
                            isTool -> message.modelLabel.ifBlank { "ИНСТРУМЕНТ" }.uppercase()
                            isSystem -> "RUNTIME"
                            else -> message.modelLabel.ifBlank { "АССИСТЕНТ" }.uppercase()
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isUser -> MaterialTheme.colorScheme.primary
                            isTool -> MaterialTheme.colorScheme.tertiary
                            isSystem -> AmberSecondary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    if (!isUser && message.tokensPerSecond > 0f) {
                        Text(
                            text = "%.1f tok/s".format(message.tokensPerSecond),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (parsed != null && parsed.hasThinking && parsed.thinking.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    ReasoningBox(
                        thinkingText = parsed.thinking,
                        isThinkingInProgress = false,
                        durationMs = thinkingDurationMs,
                    )
                }
                val bodyText = if (parsed != null && parsed.hasThinking) parsed.answer else message.content
                if (bodyText.isNotEmpty() || parsed?.hasThinking != true) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = bodyText,
                        style = if (isTool) MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
                        else MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (message.role == "assistant") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        IconButton(onClick = { if (isSpeaking) onStopSpeak() else onSpeak() }) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Озвучить",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
