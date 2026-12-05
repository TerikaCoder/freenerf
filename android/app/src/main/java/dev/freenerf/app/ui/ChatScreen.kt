package dev.freenerf.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.freenerf.app.AppContainer
import dev.freenerf.app.net.formatSshWorkspaceLabel
import dev.freenerf.app.PendingPermission
import dev.freenerf.app.data.AppSettings
import dev.freenerf.app.ui.components.MarkdownText
import dev.freenerf.app.ui.theme.AppLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.graphics.BitmapFactory

/**
 * The Chat tab: the live conversation for the current session. The user's
 * instruction is shown as a "Prompt" block, the agent answers as plain
 * document text, and tool calls are tonal cards. There are no user avatars and
 * no "You" bubbles; history lives in the Sessions tab.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    container: AppContainer,
    viewModel: ChatViewModel,
    onOpenSessions: () -> Unit,
    showNavigationDrawer: Boolean,
    reserveSystemNavigationInset: Boolean,
    onOpenNavigation: () -> Unit,
    onBrowseModels: () -> Unit,
    onOpenPermissions: () -> Unit,
    onChooseWorkspace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by container.settings.collectAsStateWithLifecycle()
    var sshWorkspacePath by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    var input by rememberSaveable { mutableStateOf("") }
    var attachment by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var renameOpen by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    var selectedMessage by remember { mutableStateOf<ChatItem.User?>(null) }
    var editingMessage by remember { mutableStateOf<ChatItem.User?>(null) }
    var messageToDelete by remember { mutableStateOf<ChatItem.User?>(null) }
    var composerBeforeEdit by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    LaunchedEffect(
        settings.workspaceMode,
        settings.sshEnabled,
        settings.sshConfigured,
        settings.sshHost,
        settings.sshPort,
        settings.sshUser,
        settings.sshRemoteDir,
    ) {
        sshWorkspacePath = null
        if (settings.workspaceMode == "ssh" && settings.sshEnabled && settings.sshConfigured) {
            try {
                sshWorkspacePath = container.sshWorkspacePath()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                sshWorkspacePath = null
            }
        }
    }

    val attachmentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                withContext(Dispatchers.IO) { container.mirror.importDocument(uri) }
                    .onSuccess { attachment = it }
            }
        }
    }

    // Only follow the tail while the user is already at the bottom. The check
    // happens inside the effect instead of a derivedState read during
    // composition, so scrolling does not recompose the whole screen on every
    // frame. Scrolling is instant during a stream and animated between turns.
    val lastTextLength = (state.items.lastOrNull() as? ChatItem.Assistant)?.text?.length ?: 0
    LaunchedEffect(state.items.size, lastTextLength, state.busy) {
        if (state.items.isEmpty()) return@LaunchedEffect
        val info = listState.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull()
        val atBottom = last == null || last.index >= info.totalItemsCount - 2
        if (!atBottom) return@LaunchedEffect
        listState.scrollToLatestLine(animated = !state.busy)
    }
    fun followLatestLine() {
        scope.launch {
            val before = listState.layoutInfo
            val last = before.visibleItemsInfo.lastOrNull()
            if (last == null || last.index >= before.totalItemsCount - 2) {
                listState.scrollToLatestLine(animated = false)
            }
        }
    }

    // Small app bar that takes a tonal fill once the conversation scrolls under
    // it, like the M3 web shell. The title stays one line; the status line under
    // it carries a colour-coded dot so a running agent is visible at a glance.
    val appBarScroll = TopAppBarDefaults.pinnedScrollBehavior(
        rememberTopAppBarState(),
    )

    Scaffold(
        modifier = modifier.nestedScroll(appBarScroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (showNavigationDrawer) {
                        IconButton(onClick = onOpenNavigation) {
                            Icon(Icons.Filled.Menu, contentDescription = "Open navigation menu")
                        }
                    }
                },
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SessionTitleText(
                            text = state.title.ifBlank {
                                if (state.items.isEmpty()) "New session" else "Session"
                            },
                            isWorking = state.busy,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .background(
                                        color = if (state.busy) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outline
                                        },
                                        shape = CircleShape,
                                    ),
                            )
                            Text(
                                text = buildString {
                                    if (state.busy) {
                                        append(
                                            state.status.replaceFirstChar { it.uppercase() }
                                                .ifBlank { "Responding" },
                                        )
                                    } else {
                                        append("Ready")
                                    }
                                    append(" · ")
                                    append(
                                        if (settings.workspaceMode == "ssh") {
                                            val path = sshWorkspacePath
                                                ?: settings.sshRemoteDir.ifBlank { "home" }
                                            formatSshWorkspaceLabel(settings.sshUser, path)
                                        } else {
                                            container.workspace.name.ifBlank { "workspace" }
                                        },
                                    )
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                scrollBehavior = appBarScroll,
                actions = {
                    if (!showNavigationDrawer) {
                        IconButton(onClick = onOpenSessions) {
                            Icon(Icons.Filled.History, contentDescription = "Session history")
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Session menu")
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            DropdownMenuItem(
                                text = { Text("Rename session") },
                                enabled = state.sessionId != null,
                                leadingIcon = { Icon(Icons.Filled.Edit, null) },
                                onClick = {
                                    renameText = state.title
                                    renameOpen = true
                                    menuOpen = false
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Clear session") },
                                enabled = state.sessionId != null && !state.busy,
                                leadingIcon = { Icon(Icons.Filled.Delete, null) },
                                onClick = {
                                    confirmClear = true
                                    menuOpen = false
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            Column {
                editingMessage?.let { message ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null)
                            Column(Modifier.weight(1f)) {
                                Text("Editing message", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "Sending will regenerate the AI reply and remove later messages.",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = {
                                    input = composerBeforeEdit
                                    editingMessage = null
                                },
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Cancel editing")
                            }
                        }
                    }
                }
                Composer(
                    value = input,
                    onValueChange = { input = it },
                    busy = state.busy,
                    attachment = attachment,
                    onAttach = { attachmentPicker.launch(arrayOf("*/*")) },
                    onClearAttachment = { attachment = null },
                    onSend = {
                        val text = buildString {
                            append(input.trim())
                            attachment?.let {
                                if (isNotEmpty()) append("\n\n")
                                append("[Attached file: $it]")
                            }
                        }
                        if (text.isNotBlank()) {
                            val editing = editingMessage
                            if (editing != null) {
                                viewModel.editMessage(editing, text)
                            } else {
                                viewModel.send(text)
                            }
                            input = ""
                            attachment = null
                            editingMessage = null
                        }
                    },
                    onStop = viewModel::stop,
                    usage = state.usage,
                    permissionMode = settings.permissionMode,
                    reserveSystemNavigationInset = reserveSystemNavigationInset,
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            AnimatedVisibility(visible = state.error != null) {
                state.error?.let { message ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, top = 8.dp, end = 16.dp),
                    ) {
                        Row(
                            Modifier.padding(start = 16.dp, top = 10.dp, end = 6.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = viewModel::dismissError) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Dismiss error",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
            }

            if (state.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                return@Column
            }

            if (state.items.isEmpty()) {
                Column(
                    Modifier.widthIn(max = AppLayout.expandedContentWidth).fillMaxSize()
                        .align(Alignment.CenterHorizontally),
                ) {
                    SessionStart(
                        workspace = if (settings.workspaceMode == "ssh") {
                            formatSshWorkspaceLabel(
                                settings.sshUser,
                                sshWorkspacePath ?: settings.sshRemoteDir,
                            )
                        } else {
                            container.workspace.name.ifBlank { "your workspace" }
                        },
                        onBrowseModels = onBrowseModels,
                        onOpenPermissions = onOpenPermissions,
                        onChooseWorkspace = onChooseWorkspace,
                    )
                }
                return@Column
            }

            // Reading width is capped on tablets, like the web layout, so
            // long answers stay a comfortable measure instead of full-bleed.
            LazyColumn(
                state = listState,
                modifier = Modifier.widthIn(max = AppLayout.expandedContentWidth).fillMaxSize()
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 20.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(
                    items = state.items,
                    key = { it.id },
                    contentType = { item -> item::class },
                ) { item ->
                    when (item) {
                        is ChatItem.User -> PromptBlock(
                            text = item.text,
                            enabled = !state.busy && state.sessionId != null && item.messageIndex != null,
                            onLongPress = { selectedMessage = item },
                        )
                        is ChatItem.Plan -> AnimatedVisibility(
                            visible = !item.exiting,
                            exit = slideOutVertically(tween(260)) { -it } +
                                shrinkVertically(
                                    animationSpec = tween(260),
                                    shrinkTowards = Alignment.Bottom,
                                ) +
                                fadeOut(tween(220)),
                        ) {
                            TaskProgressCard(item.progress)
                        }
                        is ChatItem.Assistant -> AssistantMessage(item, ::followLatestLine)
                        is ChatItem.Notice -> Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (item.isError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        )
                    }
                }
            }
        }
    }

    if (renameOpen) {
        AlertDialog(
            onDismissRequest = { renameOpen = false },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text("Rename session") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Title") },
                    shape = MaterialTheme.shapes.medium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (renameText.isNotBlank()) viewModel.rename(renameText.trim())
                        renameOpen = false
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameOpen = false }) { Text("Cancel") }
            },
        )
    }

    selectedMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { selectedMessage = null },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text("Message actions") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Edit or rerun this message, or remove it from the conversation.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            composerBeforeEdit = input
                            input = message.text
                            editingMessage = message
                            selectedMessage = null
                        },
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null)
                        Spacer(Modifier.size(10.dp))
                        Text("Edit", modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
                    }
                    TextButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            viewModel.redoMessage(message)
                            selectedMessage = null
                        },
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(Modifier.size(10.dp))
                        Text("Redo", modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
                    }
                    TextButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            messageToDelete = message
                            selectedMessage = null
                        },
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.size(10.dp))
                        Text("Delete", modifier = Modifier.weight(1f), textAlign = TextAlign.Start, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { selectedMessage = null }) { Text("Cancel") }
            },
        )
    }

    messageToDelete?.let { message ->
        AlertDialog(
            onDismissRequest = { messageToDelete = null },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text("Delete this message?") },
            text = {
                Text("This also deletes every later user message and AI reply in this session.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteMessage(message)
                        messageToDelete = null
                    },
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { messageToDelete = null }) { Text("Cancel") }
            },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text("Clear session?") },
            text = { Text("Messages in this session will be deleted. This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearConversation()
                        confirmClear = false
                    },
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            },
        )
    }
}

private suspend fun androidx.compose.foundation.lazy.LazyListState.scrollToLatestLine(
    animated: Boolean,
) {
    var index = layoutInfo.totalItemsCount - 1
    if (index < 0) return
    if (layoutInfo.visibleItemsInfo.none { it.index == index }) {
        scrollToItem(index)
        withFrameNanos { }
        index = layoutInfo.totalItemsCount - 1
        if (index < 0) return
    }
    val item = layoutInfo.visibleItemsInfo.lastOrNull { it.index == index }
    val viewport = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
    val offset = item?.let { (it.size - viewport).coerceAtLeast(0) } ?: 0
    if (animated) animateScrollToItem(index, offset) else scrollToItem(index, offset)
}

@Composable
private fun SessionTitleText(text: String, isWorking: Boolean) {
    val alpha = if (isWorking) {
        val transition = rememberInfiniteTransition(label = "active-session-title")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.42f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "active-session-title-alpha",
        )
        value
    } else {
        1f
    }

    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.alpha(alpha),
    )
}

@Composable
private fun SessionStart(
    workspace: String,
    onBrowseModels: () -> Unit,
    onOpenPermissions: () -> Unit,
    onChooseWorkspace: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(88.dp)
                .background(
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.shapes.extraLarge,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Terminal,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(38.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text("New session", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Choose how FreeNerf should work, then describe a task in $workspace.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp, bottom = 22.dp),
        )
        Text(
            "Set up your session",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(bottom = 8.dp),
        )
        Column(
            Modifier.fillMaxWidth().widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onBrowseModels,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Tune, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Choose model")
            }
            OutlinedButton(
                onClick = onOpenPermissions,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Set tool permissions")
            }
            OutlinedButton(
                onClick = onChooseWorkspace,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Choose workspace")
            }
        }
    }
}

/** The instruction for this turn. A labeled block, not a messaging bubble. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PromptBlock(text: String, enabled: Boolean, onLongPress: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = RoundedCornerShape(
                topStart = 24.dp,
                topEnd = 8.dp,
                bottomEnd = 24.dp,
                bottomStart = 24.dp,
            ),
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth(0.9f)
                .combinedClickable(
                    enabled = enabled,
                    onClick = {},
                    onLongClick = onLongPress,
                ),
        ) {
            Column(
                Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    "YOU",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun AssistantMessage(item: ChatItem.Assistant, onRevealProgress: () -> Unit) {
    var revealedCharacters by rememberSaveable(item.id) {
        mutableIntStateOf(if (item.animateIn) 0 else item.text.length)
    }
    LaunchedEffect(item.id, item.text, item.animateIn) {
        if (!item.animateIn || item.streaming) {
            revealedCharacters = item.text.length
            return@LaunchedEffect
        }
        while (revealedCharacters < item.text.length) {
            val limit = (revealedCharacters + 24).coerceAtMost(item.text.length)
            val nextWordEnd = item.text.indexOf(' ', revealedCharacters + 1)
                .takeIf { it in (revealedCharacters + 1)..limit }
            revealedCharacters = nextWordEnd?.plus(1) ?: limit
            onRevealProgress()
            delay(32)
        }
    }
    val shownText = if (item.animateIn && !item.streaming) {
        item.text.take(revealedCharacters)
    } else {
        item.text
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Box(
                Modifier
                    .size(30.dp)
                    .background(
                        MaterialTheme.colorScheme.secondaryContainer,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                "FreeNerf",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (item.text.isNotBlank()) {
            AnimatedVisibility(
                visible = shownText.isNotBlank(),
                enter = fadeIn(tween(360)),
            ) {
                MarkdownText(
                    shownText,
                    streaming = item.streaming || shownText.length < item.text.length,
                )
            }
        }
        if (item.tools.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (tool in item.tools) ToolCardView(tool)
            }
        }
        if (item.streaming) {
            RespondingPill()
        }
    }
}

@Composable
private fun TaskProgressCard(task: TaskProgressUi) {
    var expanded by rememberSaveable(task.id) { mutableStateOf(false) }
    val color = when (task.status) {
        "failed", "blocked" -> MaterialTheme.colorScheme.error
        "completed" -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.tertiary
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier
                .animateContentSize()
                .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    Icons.Filled.AccountTree,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(18.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        task.title,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        buildString {
                            append(task.status.replace('_', ' '))
                            if (task.totalSteps > 0) {
                                append(" · ${task.doneSteps}/${task.totalSteps} steps")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (task.status == "running") {
                    CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp)
                } else {
                    Text(
                        "${task.progress}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = color,
                    )
                }
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse task plan" else "Expand task plan",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (expanded && task.totalSteps > 0) {
                LinearProgressIndicator(
                    progress = { task.progress / 100f },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    color = color,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
            if (expanded) {
                Column(
                    Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    if (task.description.isNotBlank()) {
                        Text(
                            "Input",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            task.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (task.steps.isNotEmpty()) {
                        Text(
                            "Plan",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    task.steps.forEachIndexed { index, step ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                when (step.status) {
                                    "completed" -> "✓"
                                    "failed" -> "!"
                                    "running" -> "•"
                                    else -> "○"
                                },
                                color = if (step.status == "failed") {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Column {
                                Text(
                                    "${index + 1}. ${step.title}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                if (step.detail.isNotBlank()) {
                                    Text(
                                        step.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    if (task.activity.isNotEmpty()) {
                        Text(
                            "Activity",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        task.activity.takeLast(12).forEach { activity ->
                            Text(
                                activity.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (activity.level == "error") {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                    if (task.toolCalls.isNotEmpty()) {
                        Text(
                            "Tools",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        task.toolCalls.forEach { tool -> ToolCardView(tool) }
                    }
                    if (task.summary.isNotBlank()) {
                        Text(
                            "Result",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            task.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Tonal pill that reports a live turn, matching the web thread's status chip. */
@Composable
private fun RespondingPill() {
    Row(
        Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(13.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
            "Responding",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun ToolCardView(tool: ToolCard) {
    var expanded by remember { mutableStateOf(false) }
    val chevron by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "tool-chevron",
    )
    // The tile carries the outcome: tonal for a running call, error container for
    // a failure, neutral surface with a primary glyph when it succeeded.
    val tileColor = when (tool.status) {
        ToolStatus.Running -> MaterialTheme.colorScheme.tertiaryContainer
        ToolStatus.Completed -> MaterialTheme.colorScheme.surfaceContainerHighest
        ToolStatus.Failed -> MaterialTheme.colorScheme.errorContainer
    }
    val tileTint = when (tool.status) {
        ToolStatus.Running -> MaterialTheme.colorScheme.onTertiaryContainer
        ToolStatus.Completed -> MaterialTheme.colorScheme.primary
        ToolStatus.Failed -> MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .size(32.dp)
                        .background(tileColor, MaterialTheme.shapes.small),
                    contentAlignment = Alignment.Center,
                ) {
                    when (tool.status) {
                        ToolStatus.Running -> CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = tileTint,
                        )
                        ToolStatus.Completed -> Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = "Completed",
                            tint = tileTint,
                            modifier = Modifier.size(17.dp),
                        )
                        ToolStatus.Failed -> Icon(
                            Icons.Filled.Error,
                            contentDescription = "Failed",
                            tint = tileTint,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                Text(
                    text = tool.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (tool.elapsed > 0) {
                    Text(
                        text = "${"%.1f".format(tool.elapsed)}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        modifier = Modifier.rotate(chevron),
                    )
                }
            }
            if (tool.summary.isNotBlank()) {
                Text(
                    text = tool.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (tool.imagePaths.isNotEmpty()) {
                Column(
                    Modifier.padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tool.imagePaths.forEach { path -> GeneratedImagePreview(path) }
                }
            }
            if (
                tool.name == "workspace_diff" &&
                tool.status == ToolStatus.Completed &&
                (tool.output.contains("diff --git ") ||
                    tool.output.contains("Filesystem snapshot diff"))
            ) {
                DiffPreview(tool.output)
            }
            AnimatedVisibility(visible = expanded) {
                Column(Modifier.padding(top = 8.dp)) {
                    if (tool.args.isNotBlank()) {
                        SelectionContainer {
                            Text(
                                text = tool.args,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceContainerHigh,
                                        MaterialTheme.shapes.medium,
                                    )
                                    .horizontalScroll(rememberScrollState())
                                    .padding(10.dp),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    if (tool.output.isNotBlank()) {
                        SelectionContainer {
                            Text(
                                text = tool.output.take(6000),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceContainerHigh,
                                        MaterialTheme.shapes.medium,
                                    )
                                    .horizontalScroll(rememberScrollState())
                                    .padding(10.dp),
                            )
                        }
                    }
                    if (tool.policy.isNotBlank()) {
                        Text(
                            text = "policy: ${tool.policy}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GeneratedImagePreview(path: String) {
    val bitmap = produceState<android.graphics.Bitmap?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) }
    }.value
    if (bitmap != null) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 10.dp),
                ) {
                    Icon(
                        Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        "Generated image",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Generated image",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .clip(MaterialTheme.shapes.medium),
                )
            }
        }
    }
}

@Composable
private fun DiffPreview(diff: String) {
    val added = diff.lineSequence().count { it.startsWith("+") && !it.startsWith("+++") }
    val removed = diff.lineSequence().count { it.startsWith("-") && !it.startsWith("---") }
    val colors = MaterialTheme.colorScheme
    val annotatedDiff = remember(diff, colors.primary, colors.error, colors.secondary) {
        buildAnnotatedString {
            diff.lineSequence().forEach { line ->
                val color = when {
                    line.startsWith("+++") || line.startsWith("---") -> colors.secondary
                    line.startsWith("+") -> colors.primary
                    line.startsWith("-") -> colors.error
                    line.startsWith("@@") -> colors.tertiary
                    else -> colors.onSurfaceVariant
                }
                withStyle(SpanStyle(color = color)) { append(line) }
                append('\n')
            }
        }
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Filled.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    "Workspace changes",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "+$added  -$removed",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.medium,
            ) {
                SelectionContainer {
                    Text(
                        text = annotatedDiff,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Composer(
    value: String,
    onValueChange: (String) -> Unit,
    busy: Boolean,
    attachment: String?,
    onAttach: () -> Unit,
    onClearAttachment: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    usage: Usage,
    permissionMode: String,
    reserveSystemNavigationInset: Boolean,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(
                    if (reserveSystemNavigationInset) {
                        Modifier.navigationBarsPadding()
                    } else {
                        Modifier
                    },
                )
                .imePadding()
                .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
        ) {
            Row(
                Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    if (usage.isEmpty) {
                        "No tokens used yet"
                    } else {
                        "in ${usage.input} · out ${usage.output} · total ${usage.total}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // Mirrors the web composer's mode chip: the active permission
                // mode is always visible next to the field, not buried in menus.
                Text(
                    AppSettings.permissionLabel(permissionMode).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (attachment != null) {
                AssistChip(
                    onClick = onClearAttachment,
                    label = {
                        Text(
                            attachment.substringAfterLast('/'),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingIcon = {
                        Icon(
                            Icons.Filled.Clear,
                            contentDescription = "Remove attachment",
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            // One tonal container owns the field, the attach action and the send
            // FAB. A 2 dp primary ring marks focus, like the web composer.
            val fieldShape = MaterialTheme.shapes.extraLarge
            var composerFocused by remember { mutableStateOf(false) }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = fieldShape,
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .border(
                        width = 2.dp,
                        color = if (composerFocused) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.Transparent
                        },
                        shape = fieldShape,
                    ),
            ) {
                Row(
                    Modifier.padding(4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    IconButton(onClick = onAttach, enabled = !busy) {
                        Icon(Icons.Filled.AttachFile, contentDescription = "Attach file")
                    }
                    OutlinedTextField(
                        value = value,
                        onValueChange = onValueChange,
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { composerFocused = it.isFocused },
                        placeholder = { Text("Describe a task…") },
                        maxLines = 6,
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            disabledBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                        ),
                    )
                    Spacer(Modifier.size(4.dp))
                    if (busy) {
                        FilledTonalIconButton(
                            onClick = onStop,
                            modifier = Modifier.padding(end = 4.dp),
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = "Stop")
                        }
                    } else {
                        FilledIconButton(
                            onClick = onSend,
                            enabled = value.isNotBlank() || attachment != null,
                            shape = CircleShape,
                            modifier = Modifier.padding(end = 4.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ApprovalDialog(pending: PendingPermission, onAnswer: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        shape = MaterialTheme.shapes.extraLarge,
        icon = { Icon(Icons.Filled.Error, contentDescription = null) },
        title = { Text("Allow ${pending.name}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pending.reason.isNotBlank()) {
                    Text(pending.reason, style = MaterialTheme.typography.bodyMedium)
                }
                if (pending.detail.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        SelectionContainer {
                            Text(
                                text = pending.detail,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
                if (pending.policy.isNotBlank()) {
                    Text(
                        "policy: ${pending.policy}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAnswer(true) }) { Text("Allow") }
        },
        dismissButton = {
            TextButton(onClick = { onAnswer(false) }) { Text("Deny") }
        },
    )
}
