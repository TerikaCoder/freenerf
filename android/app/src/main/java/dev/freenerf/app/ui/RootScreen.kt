package dev.freenerf.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freenerf.app.AppContainer
import dev.freenerf.app.net.formatSshWorkspaceLabel
import dev.freenerf.app.update.AppRelease
import dev.freenerf.app.update.UpdateManager
import dev.freenerf.app.ui.components.FileBrowserDialog
import dev.freenerf.app.ui.theme.AppLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Three top-level sections, the same split the terminal app uses: Chat is the
 * live conversation, Sessions is history and Settings is the settings centre.
 *
 * The shell is adaptive: a navigation rail on larger screens, a bottom bar on
 * phones, or an optional swipe-in drawer. ViewModels are hoisted so switching
 * section never recreates a screen or reloads its data.
 */
private enum class Section(val key: String, val label: String, val icon: ImageVector) {
    Chat("chat", "Chat", Icons.AutoMirrored.Filled.Chat),
    Sessions("sessions", "Sessions", Icons.Filled.History),
    Settings("settings", "Settings", Icons.Filled.Settings),
}

@Composable
fun RootScreen(container: AppContainer, updateManager: UpdateManager) {
    container.nativeError?.let { error ->
        NativeErrorScreen(error)
        return
    }

    var section by rememberSaveable { mutableStateOf(Section.Chat.key) }
    var settingsCategoryRequest by rememberSaveable { mutableIntStateOf(-1) }
    var settingsNavigationRequest by rememberSaveable { mutableIntStateOf(0) }
    var showModelBrowser by rememberSaveable { mutableStateOf(false) }
    var showWorkspaceChooser by rememberSaveable { mutableStateOf(false) }
    var showWorkspaceBrowser by rememberSaveable { mutableStateOf(false) }
    var workspaceError by rememberSaveable { mutableStateOf<String?>(null) }
    val chat: ChatViewModel = viewModel(factory = ChatViewModel.Factory(container))
    val sessions: SessionsViewModel = viewModel(factory = SessionsViewModel.Factory(container))
    val settings by container.settings.collectAsStateWithLifecycle()
    val sessionState by sessions.state.collectAsStateWithLifecycle()
    val chatState by chat.state.collectAsStateWithLifecycle()
    val updateState by updateManager.state.collectAsStateWithLifecycle()
    val internetAvailable by container.internetConnectivity.isOnline.collectAsStateWithLifecycle()
    val providerUnavailable by container.providerUnavailable.collectAsStateWithLifecycle()
    var providerRecovered by rememberSaveable { mutableStateOf(false) }
    var providerOutageSeen by rememberSaveable { mutableStateOf(false) }
    val pending by container.permissions.current.collectAsStateWithLifecycle()
    val stateHolder = rememberSaveableStateHolder()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(providerUnavailable) {
        if (providerUnavailable) {
            providerOutageSeen = true
            providerRecovered = false
        } else if (providerOutageSeen) {
            providerOutageSeen = false
            providerRecovered = true
        }
    }

    LaunchedEffect(providerRecovered) {
        if (providerRecovered) {
            delay(5_000)
            providerRecovered = false
        }
    }

    LaunchedEffect(providerUnavailable, internetAvailable, settings.provider) {
        if (!providerUnavailable) return@LaunchedEffect
        while (true) {
            delay(60_000)
            if (!internetAvailable) continue
            try {
                container.testProviderEndpoint(settings.provider)
                container.markProviderResponding()
                providerRecovered = true
                break
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep the warning visible and retry on the next minute.
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val drawerNavigation = settings.drawerNavigation
        val useRail = maxWidth >= AppLayout.navigationRailBreakpoint && !drawerNavigation

        LaunchedEffect(drawerNavigation) {
            if (!drawerNavigation) drawerState.close()
        }

        LaunchedEffect(drawerState.isOpen) {
            if (drawerState.isOpen) sessions.refresh()
        }

        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = drawerNavigation,
            drawerContent = {
                if (drawerNavigation) {
                    ModalDrawerSheet(
                        modifier = Modifier.widthIn(min = 260.dp, max = 360.dp).fillMaxWidth(0.35f),
                        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        NavigationDrawerContent(
                            sessions = sessionState.sessions,
                            currentSessionId = chatState.sessionId,
                            selectedSection = section,
                            onNewSession = {
                                chat.startNew()
                                section = Section.Chat.key
                                scope.launch { drawerState.close() }
                            },
                            onShowAllSessions = {
                                section = Section.Sessions.key
                                scope.launch { drawerState.close() }
                            },
                            onOpenSession = { id ->
                                chat.openSession(id)
                                section = Section.Chat.key
                                scope.launch { drawerState.close() }
                            },
                            onOpenSettings = {
                                section = Section.Settings.key
                                scope.launch { drawerState.close() }
                            },
                            onBrowseModels = {
                                showModelBrowser = true
                                scope.launch { drawerState.close() }
                            },
                            onOpenPermissions = {
                                settingsCategoryRequest = 4
                                settingsNavigationRequest++
                                section = Section.Settings.key
                                scope.launch { drawerState.close() }
                            },
                            onChooseWorkspace = {
                                showWorkspaceChooser = true
                                scope.launch { drawerState.close() }
                            },
                            workspaceMode = settings.workspaceMode,
                        )
                    }
                }
            },
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    if (!internetAvailable) {
                        OfflineBanner()
                    } else if (providerUnavailable) {
                        ProviderUnavailableBanner()
                    } else if (providerRecovered) {
                        ProviderRecoveredBanner()
                    }
                },
                bottomBar = {
                    if (!useRail && !drawerNavigation) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            tonalElevation = 0.dp,
                        ) {
                            Section.entries.forEach { entry ->
                                NavigationBarItem(
                                    selected = section == entry.key,
                                    onClick = { section = entry.key },
                                    icon = { Icon(entry.icon, contentDescription = entry.label) },
                                    label = { Text(entry.label) },
                                )
                            }
                        }
                    }
                },
            ) { padding ->
                Row(Modifier.fillMaxSize().padding(padding)) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            header = {
                                Spacer(Modifier.height(12.dp))
                                Box(
                                    Modifier
                                        .size(48.dp)
                                        .background(
                                            MaterialTheme.colorScheme.primaryContainer,
                                            MaterialTheme.shapes.large,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "F",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                                Spacer(Modifier.height(20.dp))
                            },
                        ) {
                            Section.entries.forEach { entry ->
                                NavigationRailItem(
                                    selected = section == entry.key,
                                    onClick = { section = entry.key },
                                    icon = { Icon(entry.icon, contentDescription = entry.label) },
                                    label = { Text(entry.label) },
                                )
                            }
                        }
                        Box(
                            Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        )
                    }

                    Box(Modifier.weight(1f)) {
                        stateHolder.SaveableStateProvider(section) {
                            when (section) {
                                Section.Sessions.key -> SessionsScreen(
                                    container = container,
                                    viewModel = sessions,
                                    onOpenSession = { id ->
                                        chat.openSession(id)
                                        section = Section.Chat.key
                                    },
                                    onNewSession = {
                                        chat.startNew()
                                        section = Section.Chat.key
                                    },
                                    showNavigationDrawer = drawerNavigation,
                                    onOpenNavigation = { scope.launch { drawerState.open() } },
                                )
                                Section.Settings.key -> SettingsScreen(
                                    container = container,
                                    updateManager = updateManager,
                                    onWorkspaceChanged = { section = Section.Chat.key },
                                    showNavigationDrawer = drawerNavigation,
                                    onOpenNavigation = { scope.launch { drawerState.open() } },
                                    reserveSystemNavigationInset = useRail || drawerNavigation,
                                    requestedCategory = settingsCategoryRequest,
                                    navigationRequest = settingsNavigationRequest,
                                )
                                else -> ChatScreen(
                                    container = container,
                                    viewModel = chat,
                                    onOpenSessions = { section = Section.Sessions.key },
                                    showNavigationDrawer = drawerNavigation,
                                    reserveSystemNavigationInset = useRail || drawerNavigation,
                                    onOpenNavigation = { scope.launch { drawerState.open() } },
                                    onBrowseModels = { showModelBrowser = true },
                                    onOpenPermissions = {
                                        settingsCategoryRequest = 4
                                        settingsNavigationRequest++
                                        section = Section.Settings.key
                                    },
                                    onChooseWorkspace = { showWorkspaceChooser = true },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pending?.let { approval ->
        ApprovalDialog(approval) { approved -> container.permissions.answer(approved) }
    }

    when {
        updateState.error != null -> AlertDialog(
            onDismissRequest = updateManager::dismissError,
            title = { Text("Update problem") },
            text = { Text(updateState.error.orEmpty()) },
            confirmButton = {
                TextButton(onClick = updateManager::dismissError) { Text("OK") }
            },
        )
        updateState.downloading -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Downloading FreeNerf ${updateState.downloadingVersion.orEmpty()}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val percent = updateState.downloadPercent
                    if (percent == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("Downloading update…")
                    } else {
                        LinearProgressIndicator(
                            progress = { percent / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "$percent% · ${formatBytes(updateState.downloadedBytes)} of " +
                                formatBytes(updateState.totalBytes),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {},
        )
        updateState.showPendingReminder && updateState.pendingInstallFile != null ->
            PendingUpdateDialog(
                version = updateState.pendingVersionName ?: "new version",
                message = updateState.message,
                onInstall = updateManager::installPendingUpdate,
                onLater = updateManager::dismissPendingReminder,
            )
        updateState.showAvailableReminder && updateState.availableRelease != null ->
            updateState.availableRelease?.let { release ->
            ReleaseUpdateDialog(
                release = release,
                onUpdate = updateManager::startDownload,
                onSkip = updateManager::skipAvailableUpdate,
            )
            }
    }

    if (showModelBrowser) {
        ModelBrowserDialog(
            container = container,
            initialProvider = settings.provider,
            onDismiss = { showModelBrowser = false },
            onPick = { provider, model ->
                container.applySettings(
                    container.settings.value.copy(
                        models = container.settings.value.models + (provider to model),
                    ),
                )
                showModelBrowser = false
            },
        )
    }

    if (showWorkspaceChooser) {
        AlertDialog(
            onDismissRequest = { showWorkspaceChooser = false },
            title = { Text("Choose workspace") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    NavigationDrawerItem(
                        label = {
                            Column {
                                Text("Android device")
                                Text(
                                    container.workspace.absolutePath,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        selected = settings.workspaceMode == "android",
                        onClick = {
                            showWorkspaceChooser = false
                            showWorkspaceBrowser = true
                        },
                        icon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                    )
                    NavigationDrawerItem(
                        label = {
                            Column {
                                Text("SSH workspace")
                                Text(
                                    if (settings.sshConfigured) {
                                        formatSshWorkspaceLabel(
                                            settings.sshUser,
                                            settings.sshRemoteDir,
                                        )
                                    } else {
                                        "Configure a host in Settings → SSH"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        selected = settings.workspaceMode == "ssh",
                        onClick = {
                            showWorkspaceChooser = false
                            if (settings.sshEnabled && settings.sshConfigured) {
                                container.applySettings(
                                    container.settings.value.copy(workspaceMode = "ssh"),
                                )
                            } else {
                                settingsCategoryRequest = 6
                                settingsNavigationRequest++
                                section = Section.Settings.key
                            }
                        },
                        icon = { Icon(Icons.Filled.Terminal, contentDescription = null) },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showWorkspaceChooser = false }) { Text("Close") }
            },
        )
    }

    if (showWorkspaceBrowser) {
        FileBrowserDialog(
            onPickFolder = { folder ->
                container.setWorkspace(folder.absolutePath)
                    .onSuccess {
                        container.applySettings(
                            container.settings.value.copy(workspaceMode = "android"),
                        )
                        showWorkspaceBrowser = false
                    }
                    .onFailure { workspaceError = it.message ?: "Could not switch workspace" }
            },
            onPickFile = {},
            onDismiss = { showWorkspaceBrowser = false },
            startDirectory = container.workspace,
        )
    }

    workspaceError?.let { message ->
        AlertDialog(
            onDismissRequest = { workspaceError = null },
            title = { Text("Workspace could not be changed") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { workspaceError = null }) { Text("OK") }
            },
        )
    }
}

@Composable
private fun ReleaseUpdateDialog(
    release: AppRelease,
    onUpdate: () -> Unit,
    onSkip: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text("FreeNerf ${release.version} is available") },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(release.title, style = MaterialTheme.typography.titleSmall)
                Text("What’s new", style = MaterialTheme.typography.labelLarge)
                Text(
                    release.changelog,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "APK · ${formatBytes(release.apkSize)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onUpdate) { Text("Update") }
        },
        dismissButton = {
            TextButton(onClick = onSkip) { Text("Skip") }
        },
    )
}

@Composable
private fun PendingUpdateDialog(
    version: String,
    message: String?,
    onInstall: () -> Unit,
    onLater: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text("Update ready to install") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("FreeNerf $version has been downloaded.")
                Text(
                    message ?: "Install it to finish updating FreeNerf.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onInstall) { Text("Install") }
        },
        dismissButton = {
            TextButton(onClick = onLater) { Text("Later") }
        },
    )
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> "%.1f MB".format(bytes / (1024f * 1024f))
}

@Composable
private fun NavigationDrawerContent(
    sessions: List<org.json.JSONObject>,
    currentSessionId: String?,
    selectedSection: String,
    onNewSession: () -> Unit,
    onShowAllSessions: () -> Unit,
    onOpenSession: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onBrowseModels: () -> Unit,
    onOpenPermissions: () -> Unit,
    onChooseWorkspace: () -> Unit,
    workspaceMode: String,
) {
    Column(
        Modifier.fillMaxHeight().padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "F",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Text("FreeNerf", style = MaterialTheme.typography.titleMedium)
        }
        FilledTonalButton(
            onClick = onNewSession,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.width(10.dp))
            Text("New session")
        }
        NavigationDrawerItem(
            label = { Text("All sessions") },
            selected = selectedSection == Section.Sessions.key,
            onClick = onShowAllSessions,
            icon = { Icon(Icons.Filled.History, contentDescription = null) },
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Text(
            "RECENT",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 28.dp, top = 14.dp, bottom = 4.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
        ) {
            if (sessions.isEmpty()) {
                Text(
                    "No sessions yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                )
            } else {
                sessions.take(8).forEach { session ->
                    val id = session.optString("id")
                    NavigationDrawerItem(
                        label = {
                            Text(
                                session.optString("title").ifBlank { "Untitled session" },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        selected = id == currentSessionId,
                        onClick = { onOpenSession(id) },
                        icon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        NavigationDrawerItem(
            label = { Text("Browse models") },
            selected = false,
            onClick = onBrowseModels,
            icon = { Icon(Icons.Filled.Search, contentDescription = null) },
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        NavigationDrawerItem(
            label = { Text("Permissions") },
            selected = false,
            onClick = onOpenPermissions,
            icon = { Icon(Icons.Filled.Lock, contentDescription = null) },
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        NavigationDrawerItem(
            label = { Text("Workspace: ${if (workspaceMode == "ssh") "SSH" else "Android"}") },
            selected = false,
            onClick = onChooseWorkspace,
            icon = { Icon(Icons.Filled.Folder, contentDescription = null) },
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        NavigationDrawerItem(
            label = { Text("Settings") },
            selected = selectedSection == Section.Settings.key,
            onClick = onOpenSettings,
            icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

@Composable
private fun OfflineBanner() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "No internet connection",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "Check Wi-Fi or mobile data. Online features may be unavailable.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun ProviderUnavailableBanner() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("AI provider is not responding", style = MaterialTheme.typography.titleSmall)
                Text(
                    "The request will retry every 10 seconds. Provider status is checked every minute.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun ProviderRecoveredBanner() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.large,
    ) {
        Text(
            "AI provider is responding again",
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

@Composable
private fun NativeErrorScreen(message: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(
            Icons.Filled.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(48.dp),
        )
        Text("The agent runtime could not start", style = MaterialTheme.typography.titleMedium)
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(
            "This build supports arm64-v8a devices. Reinstall the app if the problem persists.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
