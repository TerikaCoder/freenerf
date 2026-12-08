package dev.freenerf.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.freenerf.app.AppContainer
import dev.freenerf.app.BuildConfig
import dev.freenerf.app.LauncherIconManager
import dev.freenerf.app.net.compactSshPath
import dev.freenerf.app.net.formatSshWorkspaceLabel
import dev.freenerf.app.R
import dev.freenerf.app.data.AppSettings
import dev.freenerf.app.data.InstructionDocument
import dev.freenerf.app.storage.StorageAccess
import dev.freenerf.app.update.UpdateManager
import dev.freenerf.app.ui.components.FileBrowserDialog
import dev.freenerf.app.ui.components.SshTerminalDialog
import dev.freenerf.app.ui.components.SshDirectoryPickerDialog
import dev.freenerf.app.ui.theme.parseHexColor
import dev.freenerf.app.ui.theme.themeAccentColor
import dev.freenerf.app.ui.theme.AppLayout
import dev.freenerf.app.ui.theme.AppSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.graphics.BitmapFactory
import org.json.JSONObject
import org.json.JSONArray
import java.io.IOException
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private data class SettingsCategory(
    val label: String,
    val summary: String,
    val icon: ImageVector,
)

private data class GitHubContributor(
    val login: String,
    val displayName: String,
    val profileUrl: String,
    val avatarUrl: String,
    val contributions: Int,
    val role: String,
    val bio: String,
    val socialLinks: List<GitHubSocialLink> = emptyList(),
    val profileLoaded: Boolean = false,
    val profileError: String = "",
)

private data class GitHubSocialLink(val label: String, val url: String)

private data class GitHubReleaseDetails(
    val tag: String,
    val title: String,
    val changelog: String,
    val url: String,
)

private data class GitHubReleaseGroup(
    val repository: String,
    val releases: List<GitHubReleaseDetails>,
    val error: String? = null,
)

private data class GitHubAboutInfo(
    val description: String,
    val upstreamDescription: String,
    val owner: String,
    val ownerAvatarUrl: String,
    val contributors: List<GitHubContributor>,
    val installedRelease: GitHubReleaseDetails,
    val releaseHistory: List<GitHubReleaseGroup>,
)

private val SETTINGS_CATEGORIES = listOf(
    SettingsCategory("General", "Generation, behavior and updates", Icons.Filled.Tune),
    SettingsCategory("Appearance", "Theme Studio, app icon, palette", Icons.Filled.Palette),
    SettingsCategory("Providers", "API keys, endpoint and provider", Icons.Filled.Cloud),
    SettingsCategory("Models", "Browse every model", Icons.Filled.Search),
    SettingsCategory("Permissions", "What the agent may do", Icons.Filled.Lock),
    SettingsCategory("AI Instructions", "System prompt, skills & knowledge", Icons.Filled.Code),
    SettingsCategory("Workspace", "Folder, storage and imports", Icons.Filled.FolderOpen),
    SettingsCategory("SSH", "Remote host and credentials", Icons.Filled.Terminal),
    SettingsCategory("About", "Version, tools and privacy", Icons.Filled.Info),
)
private val DEVELOPER_SETTINGS_CATEGORY =
    SettingsCategory("Developer options", "Advanced and experimental tools", Icons.Filled.Terminal)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    updateManager: UpdateManager,
    onWorkspaceChanged: () -> Unit,
    showNavigationDrawer: Boolean,
    onOpenNavigation: () -> Unit,
    reserveSystemNavigationInset: Boolean = false,
    requestedCategory: Int = -1,
    navigationRequest: Int = 0,
    modifier: Modifier = Modifier,
) {
    val settings by container.settings.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val stateHolder = rememberSaveableStateHolder()
    var selectedCategory by rememberSaveable { mutableIntStateOf(-1) }
    var developerOptionsUnlocked by remember { mutableStateOf(false) }
    val visibleCategories = remember(developerOptionsUnlocked) {
        if (developerOptionsUnlocked) SETTINGS_CATEGORIES + DEVELOPER_SETTINGS_CATEGORY
        else SETTINGS_CATEGORIES
    }

    LaunchedEffect(navigationRequest) {
        if (requestedCategory >= 0) selectedCategory = requestedCategory
    }

    fun notify(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }

    fun apply(updated: AppSettings, message: String? = null) {
        container.applySettings(updated)
        if (message != null) notify(message)
    }

    val category = visibleCategories.getOrNull(selectedCategory)
    BackHandler(enabled = selectedCategory >= 0) {
        selectedCategory = -1
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (category != null) {
                        IconButton(onClick = { selectedCategory = -1 }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to settings")
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            category?.label ?: "Settings",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            category?.summary ?: "Make FreeNerf work the way you do",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    if (showNavigationDrawer) {
                        IconButton(onClick = onOpenNavigation) {
                            Icon(Icons.Filled.Menu, contentDescription = "Open navigation menu")
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .then(if (reserveSystemNavigationInset) Modifier.navigationBarsPadding() else Modifier),
        ) {
            AnimatedContent(
                targetState = selectedCategory,
                modifier = Modifier
                    .widthIn(max = AppLayout.expandedContentWidth)
                    .fillMaxWidth()
                    .fillMaxSize()
                    .align(Alignment.TopCenter),
                label = "settings_category_navigation",
                transitionSpec = {
                    if (targetState == -1) {
                        (slideInHorizontally(
                            initialOffsetX = { -it / 8 },
                            animationSpec = tween(220),
                        ) + fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(
                                targetOffsetX = { it / 8 },
                                animationSpec = tween(160),
                            ) + fadeOut(tween(120)))
                    } else {
                        (slideInHorizontally(
                            initialOffsetX = { it / 8 },
                            animationSpec = tween(220),
                        ) + fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(
                                targetOffsetX = { -it / 8 },
                                animationSpec = tween(160),
                            ) + fadeOut(tween(120)))
                    }
                },
            ) { destination ->
                if (destination == -1) {
                    SettingsHome(settings, visibleCategories) { selectedCategory = it }
                } else {
                    stateHolder.SaveableStateProvider("settings-$destination") {
                        when (destination) {
                            0 -> GeneralTab(settings, updateManager, ::apply)
                            1 -> AppearanceTab(settings, ::apply, ::notify)
                            2 -> ProvidersTab(container, settings, ::apply, ::notify)
                            3 -> ModelsTab(container, settings, ::apply, ::notify)
                            4 -> PermissionsTab(settings, ::apply)
                            5 -> AiInstructionsTab(container, settings, ::apply, ::notify)
                            6 -> WorkspaceTab(
                                container = container,
                                settings = settings,
                                notify = ::notify,
                                onWorkspaceChanged = onWorkspaceChanged,
                                apply = ::apply,
                            )
                            7 -> SshTab(container, settings, ::apply, ::notify)
                            8 -> AboutTab(container, updateManager) {
                                developerOptionsUnlocked = true
                                selectedCategory = SETTINGS_CATEGORIES.size
                            }
                            SETTINGS_CATEGORIES.size -> DeveloperOptionsTab(
                                container = container,
                                settings = settings,
                                apply = ::apply,
                            )
                            else -> SettingsHome(settings, visibleCategories) {
                                selectedCategory = it
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsHome(
    settings: AppSettings,
    categories: List<SettingsCategory>,
    onOpenCategory: (Int) -> Unit,
) {
    ScrollPage {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Column(
                Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Your AI workspace",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    "${AppSettings.PROVIDER_LABELS[settings.provider] ?: settings.provider}  ·  " +
                        settings.modelFor(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Personalize your colours, tune your model, and control how " +
                        "FreeNerf works in your project.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                )
            }
        }
        Text(
            "PREFERENCES",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column {
                categories.forEachIndexed { index, category ->
                    SettingsCategoryRow(category) { onOpenCategory(index) }
                    if (index != categories.lastIndex) {
                        HorizontalDivider(Modifier.padding(start = 72.dp, end = 16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCategoryRow(category: SettingsCategory, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                category.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(category.label, style = MaterialTheme.typography.titleSmall)
            Text(
                category.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ----------------------------------------------------------------------
// Shared building blocks
// ----------------------------------------------------------------------

@Composable
private fun SettingCard(
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.padding(AppSpacing.standard),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.compact),
        ) {
            if (title != null) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    description: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = AppSpacing.xSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun ScrollPage(content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .widthIn(max = AppLayout.expandedContentWidth)
                .fillMaxWidth()
                .fillMaxHeight()
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = if (maxWidth >= AppLayout.navigationRailBreakpoint) 24.dp else 16.dp,
                    vertical = AppSpacing.standard,
                ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.compact),
            content = content,
        )
    }
}

// ----------------------------------------------------------------------
// General
// ----------------------------------------------------------------------

@Composable
private fun GeneralTab(
    settings: AppSettings,
    updateManager: UpdateManager,
    apply: (AppSettings, String?) -> Unit,
) {
    val updateState by updateManager.state.collectAsStateWithLifecycle()
    var temperature by remember(settings.temperature) { mutableFloatStateOf(settings.temperature) }
    var maxTokens by remember(settings.maxTokens) { mutableStateOf(settings.maxTokens.toString()) }
    var maxSteps by remember(settings.maxSteps) { mutableStateOf(settings.maxSteps.toString()) }

    ScrollPage {
        SettingCard("Generation") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Temperature", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "%.2f".format(temperature),
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = temperature,
                onValueChange = { temperature = it },
                valueRange = 0f..2f,
                steps = 19,
                onValueChangeFinished = {
                    apply(settings.copy(temperature = temperature), null)
                },
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val tokenField: @Composable (Modifier) -> Unit = { fieldModifier ->
                    OutlinedTextField(
                        value = maxTokens,
                        onValueChange = { maxTokens = it.filter(Char::isDigit) },
                        modifier = fieldModifier,
                        label = { Text("Max tokens") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                val stepField: @Composable (Modifier) -> Unit = { fieldModifier ->
                    OutlinedTextField(
                        value = maxSteps,
                        onValueChange = { maxSteps = it.filter(Char::isDigit) },
                        modifier = fieldModifier,
                        label = { Text("Max steps") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                if (maxWidth < 480.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                        tokenField(Modifier.fillMaxWidth())
                        stepField(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                        tokenField(Modifier.weight(1f))
                        stepField(Modifier.weight(1f))
                    }
                }
            }
            Button(
                onClick = {
                    apply(
                        settings.copy(
                            maxTokens = maxTokens.toIntOrNull()?.coerceIn(1, 32768)
                                ?: settings.maxTokens,
                            maxSteps = maxSteps.toIntOrNull()?.coerceIn(1, 100)
                                ?: settings.maxSteps,
                        ),
                        "Generation settings saved",
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save") }
        }

        SettingCard("Behaviour") {
            SwitchRow(
                title = "Stream responses",
                description = "Show tokens as they arrive. Gemini replies arrive complete.",
                checked = settings.streaming,
                onCheckedChange = { apply(settings.copy(streaming = it), null) },
            )
        }

        SettingCard("Session") {
            InfoRow("Provider", AppSettings.PROVIDER_LABELS[settings.provider] ?: settings.provider)
            InfoRow("Model", settings.modelFor())
            InfoRow("Permission mode", AppSettings.permissionLabel(settings.permissionMode))
        }

        SettingCard("App updates") {
            SwitchRow(
                title = "Auto update",
                description = "Check for the newest stable release when the app opens.",
                checked = settings.autoCheckForUpdates,
                onCheckedChange = {
                    apply(settings.copy(autoCheckForUpdates = it), null)
                },
            )
            HorizontalDivider()
            updateState.availableRelease?.let { release ->
                Text(
                    "FreeNerf ${release.version} is available",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    release.changelog,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = updateManager::startDownload,
                    enabled = !updateState.downloading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Download and install ${release.version}")
                }
                HorizontalDivider()
            }
            OutlinedButton(
                onClick = { updateManager.checkForUpdates() },
                enabled = !updateState.checking && !updateState.downloading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (updateState.checking) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(AppSpacing.small))
                    Text("Checking for updates…")
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.size(AppSpacing.small))
                    Text("Check for update")
                }
            }
            updateState.message?.let { message ->
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            updateState.error?.let { error ->
                Text(
                    error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun AiInstructionsTab(
    container: AppContainer,
    settings: AppSettings,
    apply: (AppSettings, String?) -> Unit,
    notify: (String) -> Unit,
) {
    var prompt by remember(settings.customPrompt) { mutableStateOf(settings.customPrompt) }
    var showInstructionManager by remember { mutableStateOf(false) }

    ScrollPage {
        SettingCard("Extra system instructions") {
            Text(
                "Add guidance that should be included with every agent request.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("System prompt") },
                minLines = 5,
                maxLines = 12,
            )
            Button(
                onClick = {
                    apply(settings.copy(customPrompt = prompt), "AI instructions saved")
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save instructions") }
        }

        SettingCard("Skills & knowledge") {
            Text(
                "Add named Markdown files with project knowledge, reusable workflows, " +
                    "or extra guidance. Their contents are added to the agent instructions " +
                    "for every new request.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { showInstructionManager = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Description, contentDescription = null)
                Spacer(Modifier.size(AppSpacing.small))
                Text("Manage skills & knowledge")
            }
        }

        if (showInstructionManager) {
            InstructionLibraryDialog(
                container = container,
                onDismiss = { showInstructionManager = false },
                notify = notify,
            )
        }
    }
}

private data class InstructionDraft(
    val id: String?,
    val name: String,
    val markdown: String,
)

@Composable
private fun InstructionLibraryDialog(
    container: AppContainer,
    onDismiss: () -> Unit,
    notify: (String) -> Unit,
) {
        val scope = rememberCoroutineScope()
        var documents by remember { mutableStateOf<List<InstructionDocument>>(emptyList()) }
        var loading by remember { mutableStateOf(true) }
        var saving by remember { mutableStateOf(false) }
        var refresh by remember { mutableIntStateOf(0) }
        var error by remember { mutableStateOf<String?>(null) }
        var draft by remember { mutableStateOf<InstructionDraft?>(null) }
        var deleteTarget by remember { mutableStateOf<InstructionDocument?>(null) }
        val picker = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                saving = true
                error = null
                scope.launch {
                    try {
                        container.importInstructionDocument(uri)
                        refresh++
                        notify("Imported Markdown instructions")
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        error = failure.message ?: "Could not import this Markdown file."
                    } finally {
                        saving = false
                    }
                }
            }
        }

        LaunchedEffect(refresh) {
            loading = true
            error = null
            try {
                documents = container.instructionDocuments()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.message ?: "Could not load Markdown instruction files."
            } finally {
                loading = false
            }
        }

        AlertDialog(
            onDismissRequest = {
                if (!saving && draft == null && deleteTarget == null) onDismiss()
            },
            title = {
                Text(if (draft == null) "Skills & knowledge" else "Edit Markdown file")
            },
            text = {
                if (draft != null) {
                    val current = draft!!
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 500.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.small),
                    ) {
                        Text(
                            "Give this file a name and write its guidance in Markdown. " +
                                "It will be included in the agent's instructions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = current.name,
                            onValueChange = { draft = current.copy(name = it) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Name") },
                            placeholder = { Text("e.g. Project conventions") },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = current.markdown,
                            onValueChange = { draft = current.copy(markdown = it) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Markdown instructions") },
                            placeholder = { Text("# Guidance\n\nWrite instructions or project knowledge…") },
                            minLines = 10,
                            maxLines = 16,
                        )
                        error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error)
                        }
                    }
                } else {
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.small),
                    ) {
                        Text(
                            "These private Markdown files are appended to the system instructions " +
                                "for every agent request on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error)
                        }
                        when {
                            loading -> Box(
                                Modifier.fillMaxWidth().weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                            documents.isEmpty() -> Box(
                                Modifier.fillMaxWidth().weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "No skills or knowledge files yet.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            else -> LazyColumn(
                                Modifier.fillMaxWidth().weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                items(documents, key = { it.id }) { document ->
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(
                                            Modifier.weight(1f).clickable {
                                                draft = InstructionDraft(
                                                    document.id,
                                                    document.name,
                                                    document.markdown,
                                                )
                                                error = null
                                            }.padding(vertical = 8.dp),
                                        ) {
                                            Text(
                                                document.name,
                                                style = MaterialTheme.typography.titleSmall,
                                            )
                                            Text(
                                                document.markdown.lineSequence()
                                                    .firstOrNull(String::isNotBlank)
                                                    ?: "Markdown file",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                draft = InstructionDraft(
                                                    document.id,
                                                    document.name,
                                                    document.markdown,
                                                )
                                                error = null
                                            },
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit ${document.name}")
                                        }
                                        IconButton(onClick = { deleteTarget = document }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete ${document.name}")
                                        }
                                    }
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (draft == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            enabled = !saving,
                            onClick = { picker.launch(arrayOf("text/markdown", "text/plain", "application/octet-stream")) },
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null)
                            Spacer(Modifier.size(4.dp))
                            Text("Import")
                        }
                        TextButton(
                            onClick = {
                                draft = InstructionDraft(id = null, name = "", markdown = "")
                                error = null
                            },
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.size(4.dp))
                            Text("Add file")
                        }
                    }
                } else {
                    Button(
                        enabled = !saving && draft!!.name.isNotBlank(),
                        onClick = {
                            val current = draft ?: return@Button
                            saving = true
                            error = null
                            scope.launch {
                                try {
                                    container.saveInstructionDocument(
                                        current.id,
                                        current.name,
                                        current.markdown,
                                    )
                                    draft = null
                                    refresh++
                                    notify("Markdown instructions saved")
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (failure: Exception) {
                                    error = failure.message ?: "Could not save this Markdown file."
                                } finally {
                                    saving = false
                                }
                            }
                        },
                    ) {
                        if (saving) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.size(8.dp))
                        }
                        Text("Save")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        if (draft != null) {
                            draft = null
                            error = null
                        } else {
                            onDismiss()
                        }
                    },
                ) { Text(if (draft != null) "Cancel" else "Close") }
            },
        )

        deleteTarget?.let { document ->
            AlertDialog(
                onDismissRequest = { deleteTarget = null },
                title = { Text("Delete ${document.name}?") },
                text = { Text("This Markdown file will be removed from this device.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            scope.launch {
                                try {
                                    container.deleteInstructionDocument(document.id)
                                    deleteTarget = null
                                    refresh++
                                    notify("Deleted ${document.name}")
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (failure: Exception) {
                                    deleteTarget = null
                                    error = failure.message ?: "Could not delete this file."
                                }
                            }
                        },
                    ) { Text("Delete") }
                },
                dismissButton = {
                    TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
                },
            )
        }
    }

// ----------------------------------------------------------------------
// Appearance / Theme Studio
// ----------------------------------------------------------------------

@Composable
private fun AppearanceTab(
    settings: AppSettings,
    apply: (AppSettings, String?) -> Unit,
    notify: (String) -> Unit,
) {
    val context = LocalContext.current
    ScrollPage {
        SettingCard("Theme Studio") {
            Text(
                "The app follows Material You. Pick a mode, a brand accent, or let " +
                    "Android derive the palette from your wallpaper.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.small),
            ) {
                AppSettings.THEME_MODES.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { apply(settings.copy(themeMode = mode), null) },
                        label = {
                            Text(mode.replaceFirstChar { it.uppercase() })
                        },
                    )
                }
            }
            HorizontalDivider()
            SwitchRow(
                title = "Dynamic colour",
                description = "Use the Android 12+ wallpaper palette.",
                checked = settings.dynamicColor,
                onCheckedChange = { apply(settings.copy(dynamicColor = it), null) },
            )
            SwitchRow(
                title = "Pure black surfaces",
                description = "AMOLED-friendly background. Disables dynamic colour.",
                checked = settings.amoledBlack,
                onCheckedChange = { apply(settings.copy(amoledBlack = it), null) },
            )
            SwitchRow(
                title = "Navigation drawer",
                description = "Replace the bottom bar with a swipe-in menu for sessions and settings.",
                checked = settings.drawerNavigation,
                onCheckedChange = { apply(settings.copy(drawerNavigation = it), null) },
            )
            HorizontalDivider()
            Text(
                "Contrast",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.small),
            ) {
                AppSettings.CONTRAST_LEVELS.forEach { level ->
                    FilterChip(
                        selected = settings.themeContrast == level,
                        onClick = { apply(settings.copy(themeContrast = level), null) },
                        label = { Text(AppSettings.contrastLabel(level)) },
                    )
                }
            }
            Text(
                "Stretches the generated palette away from the mid tones: higher " +
                    "contrast darkens text and lightens containers.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider()
            Text(
                "Brand accent",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = AppSpacing.xSmall),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppSettings.THEME_ACCENTS.forEach { accent ->
                    val selected = settings.themeAccent == accent
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            apply(
                                settings.copy(
                                    themeAccent = accent,
                                    // A preset replaces a custom hex accent; the
                                    // custom colour wins in the theme lookup.
                                    customAccent = "",
                                    dynamicColor = false,
                                ),
                                null,
                            )
                        },
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .background(themeAccentColor(accent), CircleShape)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = CircleShape,
                                ),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            AppSettings.accentLabel(accent),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }

        SettingCard("App icon") {
            Text(
                "Choose a launcher icon using one of FreeNerf's theme colours. " +
                    "The lightning mark stays in every preset.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.standard),
            ) {
                AppSettings.LAUNCHER_ICONS.forEach { accent ->
                    val iconResource = when (accent) {
                        "violet" -> R.drawable.ic_launcher_violet
                        "ocean" -> R.drawable.ic_launcher_ocean
                        "amber" -> R.drawable.ic_launcher_amber
                        "rose" -> R.drawable.ic_launcher_rose
                        "graphite" -> R.drawable.ic_launcher_graphite
                        else -> R.drawable.ic_launcher
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (settings.launcherIcon == accent) 3.dp else 1.dp,
                                    color = if (settings.launcherIcon == accent) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = CircleShape,
                                )
                                .clickable(role = Role.RadioButton) {
                                    try {
                                        LauncherIconManager.applyPreset(context, accent)
                                        apply(
                                            settings.copy(launcherIcon = accent),
                                            "${AppSettings.accentLabel(accent)} app icon applied",
                                        )
                                    } catch (error: Exception) {
                                        notify(
                                            "Could not change the app icon: " +
                                                (error.message ?: "Unknown error"),
                                        )
                                    }
                                }
                        ) {
                            Image(
                                painter = painterResource(iconResource),
                                contentDescription =
                                    "${AppSettings.accentLabel(accent)} lightning app icon" +
                                        if (settings.launcherIcon == accent) ", selected" else "",
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Text(
                            AppSettings.accentLabel(accent),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (settings.launcherIcon == accent) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
            Text(
                "Your launcher may take a moment to refresh the app-drawer icon.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SettingCard("Launcher icon limitation") {
            Text(
                "The colour presets above change FreeNerf's actual launcher icon and keep " +
                    "the lightning mark. Android does not let an installed app replace its " +
                    "launcher icon with an arbitrary uploaded image; doing that would only " +
                    "create a separate home-screen shortcut, so FreeNerf will not add one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SettingCard("Custom accent") {
            Text(
                "Type any hex colour (#RRGGBB) and the whole palette is derived " +
                    "from it, like the CLI Theme Studio. The presets stay available.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            var hex by remember(settings.customAccent) { mutableStateOf(settings.customAccent) }
            val parsed = parseHexColor(hex)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = hex,
                    onValueChange = { hex = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Hex colour") },
                    placeholder = { Text("#2E7D4F") },
                    singleLine = true,
                    isError = hex.isNotBlank() && parsed == null,
                    leadingIcon = {
                        Box(
                            Modifier
                                .size(20.dp)
                                .background(
                                    parsed ?: MaterialTheme.colorScheme.outlineVariant,
                                    CircleShape,
                                ),
                        )
                    },
                )
                Button(
                    enabled = parsed != null,
                    onClick = {
                        apply(
                            settings.copy(customAccent = hex.trim(), dynamicColor = false),
                            "Custom accent applied",
                        )
                    },
                ) { Text("Apply") }
            }
            if (hex.isNotBlank() && parsed == null) {
                Text(
                    "Use six hex digits, for example #2E7D4F.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (settings.customAccent.isNotBlank()) {
                TextButton(
                    onClick = {
                        hex = ""
                        apply(settings.copy(customAccent = ""), "Preset accent restored")
                    },
                ) { Text("Remove custom accent") }
            }
        }

        SettingCard("Preview") {
            Text(
                "Freenerf",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "Assistant messages, tables and code blocks use these roles.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.small),
            ) {
                Button(onClick = {}) { Text("Primary") }
                OutlinedButton(onClick = {}) { Text("Secondary") }
            }
            // The live roles this seed just produced, so a palette change is
            // visible without leaving the picker.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "primary" to MaterialTheme.colorScheme.primary,
                    "container" to MaterialTheme.colorScheme.primaryContainer,
                    "tertiary" to MaterialTheme.colorScheme.tertiary,
                    "surface" to MaterialTheme.colorScheme.surfaceContainerHighest,
                ).forEach { (label, color) ->
                    Column(Modifier.weight(1f)) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(color),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// Providers
// ----------------------------------------------------------------------

@Composable
private fun ProvidersTab(
    container: AppContainer,
    settings: AppSettings,
    apply: (AppSettings, String?) -> Unit,
    notify: (String) -> Unit,
) {
    val provider = settings.provider
    val context = LocalContext.current
    var apiKey by remember(provider) { mutableStateOf("") }
    var model by remember(provider, settings.models) { mutableStateOf(settings.modelFor(provider)) }
    var baseUrl by remember(provider, settings.baseUrls) {
        mutableStateOf(settings.baseUrls[provider].orEmpty())
    }
    var browser by remember { mutableStateOf(false) }
    var keepAliveIntervalText by remember(settings.keepAliveIntervalMinutes) {
        mutableStateOf(settings.keepAliveIntervalMinutes.toString())
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            apply(
                container.settings.value.copy(keepFreeLlmServerWarm = true),
                "FreeLLMAPI keep-alive enabled",
            )
        } else {
            notify("Allow notifications to show the keep-alive status")
        }
    }

    ScrollPage {
        SettingCard("Provider") {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.small),
            ) {
                AppSettings.PROVIDERS.forEach { option ->
                    FilterChip(
                        selected = provider == option,
                        onClick = {
                            apply(settings.copy(provider = option), null)
                            apiKey = ""
                        },
                        label = { Text(AppSettings.PROVIDER_SHORT[option] ?: option) },
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (settings.hasKey(provider)) "API key configured" else "No API key yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (settings.hasKey(provider)) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                if (settings.hasKey(provider)) {
                    TextButton(onClick = {
                        container.setApiKey(provider, "")
                        notify("API key removed")
                    }) { Text("Remove") }
                }
            }
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("New API key") },
                placeholder = { Text("Paste a key, then Save key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
            )
            Button(
                onClick = {
                    if (apiKey.isBlank()) {
                        notify("Enter a key first")
                    } else {
                        container.setApiKey(provider, apiKey.trim())
                        apiKey = ""
                        notify("API key saved")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save key") }
        }

        SettingCard("Model") {
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Model id") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = { browser = true }) {
                        Icon(Icons.Filled.Search, contentDescription = "Browse models")
                    }
                },
            )
            TextButton(onClick = { browser = true }) { Text("Browse every model") }
        }

        SettingCard("Base URL") {
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Custom base URL (optional)") },
                placeholder = { Text("Empty — uses ${settings.urlHint(provider)}") },
                singleLine = true,
            )
            Text(
                "Leave this empty to use the provider's official endpoint. " +
                    "Only fill it for a proxy or a local server.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    val nextModel = model.trim().ifBlank {
                        AppSettings.DEFAULT_MODELS[provider] ?: ""
                    }
                    val urls = if (baseUrl.isBlank()) {
                        settings.baseUrls - provider
                    } else {
                        settings.baseUrls + (provider to baseUrl.trim())
                    }
                    apply(
                        settings.copy(
                            models = settings.models + (provider to nextModel),
                            baseUrls = urls,
                        ),
                        "Provider settings saved",
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save provider") }
        }

        SettingCard("FreeLLMAPI") {
            SwitchRow(
                title = "Keep server warm",
                description = "Send a lightweight request every ${settings.keepAliveIntervalMinutes} minutes.",
                checked = settings.keepFreeLlmServerWarm,
                onCheckedChange = { enabled ->
                    if (
                        enabled &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS,
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        apply(
                            settings.copy(keepFreeLlmServerWarm = enabled),
                            if (enabled) "FreeLLMAPI keep-alive enabled"
                            else "FreeLLMAPI keep-alive disabled",
                        )
                    }
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = keepAliveIntervalText,
                    onValueChange = { value ->
                        if (value.length <= 2 && value.all(Char::isDigit)) {
                            keepAliveIntervalText = value
                        }
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text("Interval in minutes") },
                    supportingText = { Text("Choose 1–60 minutes") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                TextButton(
                    onClick = {
                        val interval = keepAliveIntervalText.toIntOrNull()
                        if (interval == null || interval !in 1..60) {
                            notify("Enter an interval from 1 to 60 minutes")
                        } else {
                            apply(
                                container.settings.value.copy(
                                    keepAliveIntervalMinutes = interval,
                                ),
                                "Keep-alive interval set to $interval minutes",
                            )
                        }
                    },
                ) {
                    Text("Save")
                }
            }
            Text(
                "Keeps the configured FreeLLMAPI server from sleeping while enabled. " +
                    "Android shows an ongoing notification; power-saving modes can delay " +
                    "checks, and Android may limit long-running background services.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (browser) {
        ModelBrowserDialog(
            container = container,
            initialProvider = provider,
            onDismiss = { browser = false },
            onPick = { pickedProvider, pickedModel ->
                apply(
                    settings.copy(
                        provider = pickedProvider,
                        models = settings.models + (pickedProvider to pickedModel),
                    ),
                    "Model: $pickedModel",
                )
                browser = false
                model = pickedModel
            },
        )
    }
}

// ----------------------------------------------------------------------
// Models (one tab per provider, full catalog)
// ----------------------------------------------------------------------

@Composable
private fun ModelsTab(
    container: AppContainer,
    settings: AppSettings,
    apply: (AppSettings, String?) -> Unit,
    notify: (String) -> Unit,
) {
    var index by rememberSaveable {
        mutableStateOf(AppSettings.PROVIDERS.indexOf(settings.provider).coerceAtLeast(0))
    }
    val provider = AppSettings.PROVIDERS[index]
    var query by remember { mutableStateOf("") }
    var models by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var testingEndpoint by remember { mutableStateOf(false) }
    var endpointStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(provider, reload) {
        loading = true
        error = null
        endpointStatus = null
        try {
            models = container.fetchModels(provider, "", reload > 0)
            loading = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = failure.message ?: "Could not load models"
            loading = false
        }
    }

    val filtered = remember(models, query) {
        if (query.isBlank()) {
            models
        } else {
            val needle = query.lowercase()
            models.filter {
                it.optString("id").lowercase().contains(needle) ||
                    it.optString("name").lowercase().contains(needle)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.standard, vertical = AppSpacing.small),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.small),
        ) {
            AppSettings.PROVIDERS.forEachIndexed { position, id ->
                FilterChip(
                    selected = index == position,
                    onClick = { index = position },
                    label = { Text(AppSettings.PROVIDER_SHORT[id] ?: id) },
                )
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.standard, vertical = AppSpacing.small),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.small),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Filter models") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) },
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                OutlinedButton(
                    onClick = {
                        testingEndpoint = true
                        endpointStatus = null
                        scope.launch {
                            try {
                                val count = container.testProviderEndpoint(provider)
                                endpointStatus = true to when (count) {
                                    0 -> "Endpoint connected; it returned no models."
                                    1 -> "Endpoint connected; 1 model available."
                                    else -> "Endpoint connected; $count models available."
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                endpointStatus = false to
                                    (failure.message ?: "Endpoint test failed.")
                            } finally {
                                testingEndpoint = false
                            }
                        }
                    },
                    enabled = !testingEndpoint,
                    modifier = Modifier.padding(start = AppSpacing.small),
                ) {
                    if (testingEndpoint) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Test endpoint")
                    }
                }
                IconButton(onClick = { reload++ }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh catalog")
                }
            }
        }
        endpointStatus?.let { (success, message) ->
            val background = if (success) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
            }
            val foreground = if (success) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onErrorContainer
            }
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.standard),
                color = background,
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = foreground,
                    modifier = Modifier.padding(AppSpacing.compact),
                )
            }
        }
        Text(
            "Current: ${settings.modelFor(provider)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(6.dp))
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Loading every ${AppSettings.PROVIDER_LABELS[provider] ?: provider} model…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "Could not load models",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        error ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { reload++ }) { Text("Retry") }
                }
            }

            filtered.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No models matched.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(filtered, key = { it.optString("id") }) { model ->
                    val id = model.optString("id")
                    val name = model.optString("name")
                    val context = model.optLong("context_length", 0)
                    val selected = settings.modelFor(provider) == id
                    androidx.compose.material3.ListItem(
                        headlineContent = {
                            Text(
                                id,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        supportingContent = {
                            Text(
                                buildString {
                                    if (name.isNotBlank() && name != id) append(name)
                                    if (context > 0) {
                                        if (isNotEmpty()) append(" · ")
                                        append("${context / 1000}k ctx")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        trailingContent = if (selected) {
                            {
                                Text(
                                    "current",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.clickable {
                            apply(
                                settings.copy(
                                    provider = provider,
                                    models = settings.models + (provider to id),
                                ),
                                "Model: $id",
                            )
                            notify("${AppSettings.PROVIDER_SHORT[provider] ?: provider} → $id")
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// Permissions
// ----------------------------------------------------------------------

@Composable
private fun PermissionsTab(settings: AppSettings, apply: (AppSettings, String?) -> Unit) {
    ScrollPage {
        SettingCard("Permission mode") {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.small),
            ) {
                AppSettings.PERMISSION_MODES.forEach { mode ->
                    FilterChip(
                        selected = settings.permissionMode == mode,
                        onClick = { apply(settings.copy(permissionMode = mode), null) },
                        label = { Text(AppSettings.permissionLabel(mode)) },
                    )
                }
            }
            Text(
                when (settings.permissionMode) {
                    "denied" -> "Read-only: writes, shell, SSH and network tools are refused."
                    "full" -> "Everything runs without asking. Use only in trusted workspaces."
                    else -> "Reads run freely; writes, shell and SSH pause for approval."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SettingCard("Hard blocks") {
            Text(
                "In every mode the runtime refuses recursive deletion of /, ~, ., *, " +
                    ".git or .freenerf, disk formatting, shutdown, fork bombs and piping " +
                    "remote content into a shell.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ----------------------------------------------------------------------
// Workspace
// ----------------------------------------------------------------------

@Composable
private fun WorkspaceTab(
    container: AppContainer,
    settings: AppSettings,
    notify: (String) -> Unit,
    onWorkspaceChanged: () -> Unit,
    apply: (AppSettings, String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showBrowser by remember { mutableStateOf(false) }
    var showSshDirectoryPicker by remember { mutableStateOf(false) }
    var storageGranted by remember { mutableStateOf(container.hasStorageAccess()) }

    // Granting All files access happens in the system settings app; re-read the
    // real state when the user comes back instead of showing a stale value.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                storageGranted = container.hasStorageAccess()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val importFolder = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) { container.mirror.importTree(uri) }
                notify(
                    result.fold(
                        { "Imported $it file(s) into the workspace" },
                        { "Import failed: ${it.message}" },
                    ),
                )
            }
        }
    }
    val exportFolder = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) { container.mirror.exportTree(uri) }
                notify(
                    result.fold(
                        { "Exported $it file(s)" },
                        { "Export failed: ${it.message}" },
                    ),
                )
            }
        }
    }
    val importConfig = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) { container.mirror.readText(uri) }
                    .getOrElse { error ->
                        notify("Could not read config: ${error.message}")
                        return@launch
                    }
                container.importLegacyConfig(text, settings).fold(
                    { notify("Imported legacy configuration and keys") },
                    { notify("Config import failed: ${it.message}") },
                )
            }
        }
    }
    val importDatabases = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val result = container.importLegacyDatabasesFromUris(uris)
                notify(
                    if (result != null) {
                        "Imported legacy databases: ${result.optString("imported")}"
                    } else {
                        "Legacy database import failed"
                    },
                )
            }
        }
    }

    ScrollPage {
        SettingCard("Workspace type") {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.small),
            ) {
                FilterChip(
                    selected = settings.workspaceMode != "ssh",
                    onClick = {
                        apply(settings.copy(workspaceMode = "android"), null)
                    },
                    label = { Text("Android folder") },
                )
                FilterChip(
                    selected = settings.workspaceMode == "ssh",
                    onClick = {
                        if (settings.sshEnabled && settings.sshConfigured) {
                            apply(settings.copy(workspaceMode = "ssh"), null)
                        } else {
                            notify("Enable and configure SSH in Settings → SSH first")
                        }
                    },
                    label = { Text("SSH folder") },
                )
            }
            Text(
                "Choose where the agent reads and edits files. Android folders use " +
                    "device storage; SSH folders use the remote host.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SettingCard("Current workspace") {
            if (settings.workspaceMode == "ssh") {
                Text(
                    formatSshWorkspaceLabel(settings.sshUser, settings.sshRemoteDir),
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    "The agent works in this remote directory. Browse to choose a different folder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = {
                        if (settings.sshEnabled && settings.sshConfigured) {
                            showSshDirectoryPicker = true
                        } else {
                            notify("Enable and configure SSH in Settings → SSH first")
                        }
                    },
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null)
                    Spacer(Modifier.size(6.dp))
                    Text("Choose remote folder")
                }
            } else {
                Text(
                    container.workspace.absolutePath,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    "The agent may read and write only inside this folder. Pick any folder " +
                        "under /sdcard to work on real device files.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showBrowser = true }) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null)
                        Spacer(Modifier.size(6.dp))
                        Text("Choose folder")
                    }
                    OutlinedButton(
                        onClick = {
                            container.setWorkspace("").fold(
                                {
                                    apply(settings.copy(workspaceMode = "android"), null)
                                    notify("Workspace: ${it.absolutePath}")
                                    onWorkspaceChanged()
                                },
                                { notify("Could not use the private folder: ${it.message}") },
                            )
                        },
                    ) { Text("App-private") }
                }
            }
        }

        SettingCard("Storage permission") {
            InfoRow(
                "All files access",
                if (storageGranted) "granted" else "not granted",
            )
            Text(
                "Needed to use folders in /sdcard as the workspace. Android 11+ " +
                    "uses All files access; older versions use the storage permission.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = {
                    val intent = StorageAccess.requestIntent(context)
                    if (intent != null) {
                        runCatching { context.startActivity(intent) }
                            .onFailure { notify("Open Settings → Apps → Freenerf to grant access") }
                    } else {
                        notify("Grant storage permission from the device settings")
                    }
                    storageGranted = container.hasStorageAccess()
                },
            ) { Text("Grant file access") }
        }

        SettingCard("Import / export") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { importFolder.launch(null) }) {
                    Text("Import folder")
                }
                OutlinedButton(onClick = { exportFolder.launch(null) }) {
                    Text("Export folder")
                }
            }
            Text(
                "Copies a folder into or out of the current workspace. Handy for " +
                    "app-private workspaces.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SettingCard("Legacy data") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { importConfig.launch(arrayOf("*/*")) }) {
                    Text("Import config")
                }
                OutlinedButton(onClick = { importDatabases.launch(arrayOf("*/*")) }) {
                    Text("Import databases")
                }
            }
            Text(
                "Imports the terminal app's config.json and session/task databases. " +
                    "Existing data is backed up first.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SettingCard("Data directory") {
            InfoRow("Workspace", File(container.workspace.absolutePath).name)
            InfoRow("Stored sessions", "inside .freenerf/")
        }
    }

    if (showBrowser) {
        FileBrowserDialog(
            onPickFolder = { folder ->
                showBrowser = false
                container.setWorkspace(folder.absolutePath).fold(
                    {
                        apply(container.settings.value.copy(workspaceMode = "android"), null)
                        notify("Workspace: ${it.name}")
                        onWorkspaceChanged()
                    },
                    { notify("Cannot use this folder: ${it.message}") },
                )
            },
            onPickFile = { file ->
                showBrowser = false
                val parent = file.parentFile ?: file
                container.setWorkspace(parent.absolutePath).fold(
                    {
                        apply(container.settings.value.copy(workspaceMode = "android"), null)
                        notify("Workspace: ${parent.name} (${file.name} selected)")
                        onWorkspaceChanged()
                    },
                    { notify("Cannot use ${parent.absolutePath}: ${it.message}") },
                )
            },
            onDismiss = { showBrowser = false },
            startDirectory = StorageAccess.roots(context)
                .firstOrNull { it.isDirectory && it.absolutePath.startsWith("/storage") },
        )
    }

    if (showSshDirectoryPicker) {
        SshDirectoryPickerDialog(
            initialPath = settings.sshRemoteDir,
            loadDirectory = container::listSshDirectories,
            onSelect = { selected ->
                apply(
                    settings.copy(
                        sshRemoteDir = selected,
                        workspaceMode = "ssh",
                    ),
                    null,
                )
                showSshDirectoryPicker = false
                notify("SSH workspace set to ${formatSshWorkspaceLabel(settings.sshUser, selected)}")
                onWorkspaceChanged()
            },
            onDismiss = { showSshDirectoryPicker = false },
        )
    }
}

// ----------------------------------------------------------------------
// SSH
// ----------------------------------------------------------------------

@Composable
private fun SshTab(
    container: AppContainer,
    settings: AppSettings,
    apply: (AppSettings, String?) -> Unit,
    notify: (String) -> Unit,
) {
    var host by remember(settings.sshHost) { mutableStateOf(settings.sshHost) }
    var port by remember(settings.sshPort) { mutableStateOf(settings.sshPort.toString()) }
    var user by remember(settings.sshUser) { mutableStateOf(settings.sshUser) }
    var remoteDir by remember(settings.sshRemoteDir) { mutableStateOf(settings.sshRemoteDir) }
    var password by remember { mutableStateOf("") }
    var privateKey by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }
    var showSecrets by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var showDirectoryPicker by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun saveSsh() {
        val updated = settings.copy(
            sshHost = host.trim(),
            sshPort = port.toIntOrNull()?.coerceIn(1, 65535) ?: 22,
            sshUser = user.trim(),
            sshRemoteDir = remoteDir.trim(),
        )
        apply(updated, null)
        container.saveSshSecrets(
            password = password.ifBlank { settings.sshPassword },
            key = privateKey.ifBlank { settings.sshKey },
            passphrase = passphrase.ifBlank { settings.sshPassphrase },
        )
        password = ""
        privateKey = ""
        passphrase = ""
    }

    ScrollPage {
        SettingCard("Remote host") {
            SwitchRow(
                title = "Use SSH",
                description = "Adds ssh_exec, ssh_read_file, ssh_write_file and " +
                    "ssh_list_files tools to the agent.",
                checked = settings.sshEnabled,
                onCheckedChange = {
                    apply(settings.copy(sshEnabled = it), null)
                },
            )
            HorizontalDivider()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    modifier = Modifier.weight(2f),
                    label = { Text("Host") },
                    placeholder = { Text("192.168.1.10") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it.filter(Char::isDigit) },
                    modifier = Modifier.weight(1f),
                    label = { Text("Port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            OutlinedTextField(
                value = user,
                onValueChange = { user = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("User") },
                placeholder = { Text("u0_a123") },
                singleLine = true,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = remoteDir,
                    onValueChange = { remoteDir = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Remote workspace") },
                    placeholder = { Text("Choose a remote folder") },
                    singleLine = true,
                )
                OutlinedButton(
                    onClick = {
                        saveSsh()
                        showDirectoryPicker = true
                    },
                ) { Text("Browse") }
            }
        }

        SettingCard("Authentication") {
            Text(
                if (settings.sshPassword.isNotBlank() || settings.sshKey.isNotBlank()) {
                    "Credentials are stored encrypted in the Android Keystore."
                } else {
                    "Use a password or paste a private key. Credentials never leave the device."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Password") },
                placeholder = {
                    Text(
                        if (settings.sshPassword.isNotBlank()) "Saved — type to replace"
                        else "SSH password",
                    )
                },
                singleLine = true,
                visualTransformation = if (showSecrets) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(onClick = { showSecrets = !showSecrets }) {
                        Icon(
                            if (showSecrets) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = "Toggle visibility",
                        )
                    }
                },
            )
            OutlinedTextField(
                value = privateKey,
                onValueChange = { privateKey = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Private key (PEM, optional)") },
                placeholder = {
                    Text(
                        if (settings.sshKey.isNotBlank()) "Saved — paste to replace"
                        else "-----BEGIN OPENSSH PRIVATE KEY-----",
                    )
                },
                minLines = 3,
                maxLines = 6,
            )
            OutlinedTextField(
                value = passphrase,
                onValueChange = { passphrase = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Key passphrase (optional)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
            )
        }

        SettingCard("Connection") {
            InfoRow(
                "Target",
                if (host.isBlank()) "not configured"
                else formatSshWorkspaceLabel(user, remoteDir.ifBlank { "~" }),
            )
            InfoRow("Remote dir", compactSshPath(remoteDir.ifBlank { "~" }))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        saveSsh()
                        notify("SSH settings saved")
                    },
                ) { Text("Save") }
                OutlinedButton(
                    enabled = !testing,
                    onClick = {
                        saveSsh()
                        testing = true
                        status = "Connecting…"
                        scope.launch {
                            status = container.testSsh()
                            testing = false
                        }
                    },
                ) { Text(if (testing) "Testing…" else "Test connection") }
                if (settings.sshPassword.isNotBlank() || settings.sshKey.isNotBlank()) {
                    TextButton(
                        onClick = {
                            container.saveSshSecrets("", "", "")
                            notify("SSH credentials removed")
                        },
                    ) { Text("Clear") }
                }
            }
            status?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = if (it.startsWith("Connected")) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        SettingCard("Agent tools") {
            Text(
                "With SSH enabled the agent can run any command on the remote host, " +
                    "read and write remote files, and list remote directories. Every " +
                    "ssh_exec call still goes through the permission policy, so it " +
                    "asks for approval unless you chose Full access.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showDirectoryPicker) {
        SshDirectoryPickerDialog(
            initialPath = remoteDir,
            loadDirectory = container::listSshDirectories,
            onSelect = { selected ->
                remoteDir = selected
                saveSsh()
                showDirectoryPicker = false
                notify("SSH workspace set to $selected")
            },
            onDismiss = { showDirectoryPicker = false },
        )
    }

}

// ----------------------------------------------------------------------
// Developer options
// ----------------------------------------------------------------------

@Composable
private fun DeveloperOptionsTab(
    container: AppContainer,
    settings: AppSettings,
    apply: (AppSettings, String?) -> Unit,
) {
    var showTerminal by remember { mutableStateOf(false) }
    var showTerminalCommands by remember { mutableStateOf(false) }

    ScrollPage {
        SettingCard("Scoped SSH terminal") {
            Text(
                "Experimental SFTP terminal. Commands remain confined to the configured SSH " +
                    "workspace; file changes require confirmation.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                enabled = settings.sshEnabled && settings.sshConfigured,
                onClick = { showTerminalCommands = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Tune, contentDescription = null)
                Spacer(Modifier.size(AppSpacing.small))
                Text("Manage terminal commands (${settings.sshTerminalCommands.size})")
            }
            Button(
                enabled = settings.sshEnabled && settings.sshConfigured,
                onClick = { showTerminal = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Terminal, contentDescription = null)
                Spacer(Modifier.size(AppSpacing.small))
                Text("Open scoped SSH terminal")
            }
        }
    }

    if (showTerminalCommands) {
        TerminalCommandsDialog(
            settings = settings,
            apply = apply,
            onDismiss = { showTerminalCommands = false },
        )
    }

    if (showTerminal) {
        SshTerminalDialog(
            container = container,
            initialDirectory = settings.sshRemoteDir.trim(),
            enabledCommands = settings.sshTerminalCommands,
            onDismiss = { showTerminal = false },
        )
    }
}

@Composable
private fun TerminalCommandsDialog(
    settings: AppSettings,
    apply: (AppSettings, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Terminal commands") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "Add or remove supported operations. This list cannot enable arbitrary " +
                        "remote shell commands.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(AppSpacing.small))
                Text("Enabled", style = MaterialTheme.typography.titleSmall)
                settings.sshTerminalCommands.sorted().forEach { commandName ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            commandName,
                            modifier = Modifier.weight(1f),
                            fontFamily = FontFamily.Monospace,
                        )
                        IconButton(
                            onClick = {
                                apply(
                                    settings.copy(
                                        sshTerminalCommands =
                                            settings.sshTerminalCommands - commandName,
                                    ),
                                    null,
                                )
                            },
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove $commandName")
                        }
                    }
                }
                if (settings.sshTerminalCommands.isEmpty()) {
                    Text(
                        "No file operations enabled. help and clear remain available.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.size(AppSpacing.small))
                Text("Available to add", style = MaterialTheme.typography.titleSmall)
                AppSettings.SSH_TERMINAL_COMMANDS
                    .filterNot { it in settings.sshTerminalCommands }
                    .forEach { commandName ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                commandName,
                                modifier = Modifier.weight(1f),
                                fontFamily = FontFamily.Monospace,
                            )
                            IconButton(
                                onClick = {
                                    apply(
                                        settings.copy(
                                            sshTerminalCommands =
                                                settings.sshTerminalCommands + commandName,
                                        ),
                                        null,
                                    )
                                },
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Add $commandName")
                            }
                        }
                    }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

// ----------------------------------------------------------------------
// About
// ----------------------------------------------------------------------

@Composable
private fun AboutTab(
    container: AppContainer,
    updateManager: UpdateManager,
    onDeveloperUnlocked: () -> Unit,
) {
    var info by remember { mutableStateOf<JSONObject?>(null) }
    var github by remember { mutableStateOf<GitHubAboutInfo?>(null) }
    var githubError by remember { mutableStateOf<String?>(null) }
    var selectedContributor by remember { mutableStateOf<GitHubContributor?>(null) }
    var contributorProfiles by remember { mutableStateOf<Map<String, GitHubContributor>>(emptyMap()) }
    var profileLoading by remember { mutableStateOf(false) }
    var showReleaseHistory by remember { mutableStateOf(false) }
    var iconTapCount by rememberSaveable { mutableIntStateOf(0) }
    var showDeveloperPasswordDialog by remember { mutableStateOf(false) }
    var developerPassword by remember { mutableStateOf("") }
    var developerPasswordError by remember { mutableStateOf(false) }
    val updateState by updateManager.state.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current

    fun openContributor(contributor: GitHubContributor) {
        selectedContributor = contributorProfiles[contributor.login] ?: contributor
    }

    LaunchedEffect(selectedContributor?.login) {
        val contributor = selectedContributor ?: return@LaunchedEffect
        if (contributor.profileLoaded) return@LaunchedEffect
        profileLoading = true
        try {
            val (profile, socialAccounts) = coroutineScope {
                val profileRequest = async(Dispatchers.IO) {
                    readGitHubObject("$GITHUB_API_ROOT/users/${contributor.login}")
                }
                val socialRequest = async(Dispatchers.IO) {
                    try {
                        readGitHubArray("$GITHUB_API_ROOT/users/${contributor.login}/social_accounts")
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                }
                profileRequest.await() to socialRequest.await()
            }
            val links = buildGitHubSocialLinks(profile, socialAccounts)
            val updated = contributor.copy(
                displayName = profile.optString("name").trim().ifBlank { contributor.login },
                avatarUrl = profile.optString("avatar_url").trim()
                    .takeIf { it.startsWith("https://avatars.githubusercontent.com/") }
                    ?: contributor.avatarUrl,
                bio = profile.optString("bio").trim(),
                socialLinks = links,
                profileLoaded = true,
            )
            contributorProfiles = contributorProfiles + (updated.login to updated)
            selectedContributor = updated
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            val updated = contributor.copy(
                profileLoaded = true,
                profileError = failure.message ?: "GitHub profile details could not be loaded.",
            )
            contributorProfiles = contributorProfiles + (updated.login to updated)
            selectedContributor = updated
        } finally {
            profileLoading = false
        }
    }

    LaunchedEffect(Unit) {
        if (updateState.availableRelease == null && !updateState.checking) {
            updateManager.checkForUpdates()
        }
        info = container.appInfo()
        try {
            github = fetchGitHubAboutInfo()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            githubError = failure.message ?: "GitHub project details could not be loaded."
        }
    }

    ScrollPage {
        if (selectedContributor != null) {
            ContributorProfilePage(
                contributor = selectedContributor!!,
                loading = profileLoading,
                onBack = { selectedContributor = null },
                onOpenUrl = { uriHandler.openUri(it) },
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = MaterialTheme.shapes.extraLarge,
            ) {
            Row(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher),
                    contentDescription = "FreeNerf app icon",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(MaterialTheme.shapes.large)
                        .clickable {
                            iconTapCount += 1
                            if (iconTapCount >= 10) {
                                iconTapCount = 0
                                showDeveloperPasswordDialog = true
                                developerPasswordError = false
                            }
                        },
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "FreeNerf",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shape = CircleShape,
                    ) {
                        Text(
                            "VERSION ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                    Text(
                        github?.description?.takeIf { it.isNotBlank() } ?: ABOUT_DESCRIPTION,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.86f),
                    )
                }
            }
        }

        updateState.availableRelease?.let { release ->
            SettingCard("Update available") {
                Text(
                    "${release.title} · ${release.tag}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    release.changelog,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = updateManager::startDownload,
                    enabled = !updateState.downloading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Download and install ${release.version}")
                }
                TextButton(onClick = { uriHandler.openUri(release.releaseUrl) }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("View update release")
                }
            }
        }

        SettingCard("Version changelog · ${BuildConfig.VERSION_NAME}") {
            val release = github?.installedRelease
            if (release == null) {
                Text(
                    githubError ?: "Loading installed version release notes…",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (githubError != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "${release.title} · ${release.tag}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    release.changelog,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { uriHandler.openUri(release.url) }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("View installed version release")
                }
            }
            OutlinedButton(
                onClick = { showReleaseHistory = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Code, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Browse all version changelogs")
            }
        }

        SettingCard("Project on GitHub") {
            val contributorInfo = github
            GitHubProfileRow(
                login = github?.owner ?: "IAmTerika",
                detail = "Fork owner and maintainer",
                avatarUrl = github?.ownerAvatarUrl.orEmpty(),
                onClick = {
                    openContributor(
                        contributorInfo?.contributors?.firstOrNull { it.login == "IAmTerika" }
                            ?: emptyGitHubProfile("IAmTerika", "Fork owner and maintainer"),
                    )
                },
            )
            GitHubProfileRow(
                login = "TerikaCoder",
                detail = "Original FreeNerf creator",
                avatarUrl = contributorInfo?.contributors?.firstOrNull { it.login == "TerikaCoder" }?.avatarUrl.orEmpty(),
                onClick = {
                    openContributor(
                        contributorInfo?.contributors?.firstOrNull { it.login == "TerikaCoder" }
                            ?: emptyGitHubProfile("TerikaCoder", "Original FreeNerf creator and upstream author"),
                    )
                },
            )
            TextButton(onClick = { uriHandler.openUri(GITHUB_REPOSITORY_URL) }) {
                Icon(Icons.Filled.Code, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Open FreeNerf repository")
            }
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(8.dp))
                Text(
                    contributorInfo?.let { "Project contributors · ${it.contributors.size}" } ?: "Project contributors",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            if (contributorInfo == null) {
                Text(
                    githubError ?: "Loading contributor list…",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (githubError != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (contributorInfo.contributors.isEmpty()) {
                Text(
                    "No public contributors were listed by GitHub.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                ) {
                    items(contributorInfo.contributors, key = { it.login }) { contributor ->
                        GitHubProfileRow(
                            login = contributor.login,
                            detail = "${contributor.role} · ${contributor.contributions} contributions",
                            avatarUrl = contributor.avatarUrl,
                            onClick = { openContributor(contributor) },
                        )
                    }
                }
            }
            HorizontalDivider()
            Text(
                "Original project: TerikaCoder/freenerf",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                github?.upstreamDescription
                    ?: "The original repository is preserved as the upstream project.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Development credit: TerikaCoder, IAmTerika, and GitHub Copilot (AI coding assistant).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { uriHandler.openUri(GITHUB_UPSTREAM_REPOSITORY_URL) }) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Open original repository")
            }
        }

        SettingCard("Providers") {
            AppSettings.PROVIDERS.forEach { provider ->
                InfoRow(AppSettings.PROVIDER_LABELS[provider] ?: provider, settingsModel(info, provider))
            }
        }

        SettingCard("Privacy") {
            Text(
                "API keys and SSH credentials are encrypted with a key held by the " +
                    "Android Keystore. They are never written to the session database " +
                    "or logs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            }
        }
    }

    if (showReleaseHistory) {
        AlertDialog(
            onDismissRequest = { showReleaseHistory = false },
            title = { Text("Release changelogs") },
            text = {
                val releaseGroups = github?.releaseHistory.orEmpty()
                if (releaseGroups.isEmpty()) {
                    Text(githubError ?: "Loading release history…")
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(releaseGroups, key = { it.repository }) { group ->
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(group.repository, style = MaterialTheme.typography.titleSmall)
                                if (group.error != null) {
                                    Text(
                                        "Could not load releases: ${group.error}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                } else if (group.releases.isEmpty()) {
                                    Text(
                                        "No public releases were found.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    group.releases.forEach { release ->
                                        HorizontalDivider()
                                        Text(
                                            "${release.title} · ${release.tag}",
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        Text(
                                            release.changelog,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        TextButton(onClick = { uriHandler.openUri(release.url) }) {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                                            Spacer(Modifier.size(8.dp))
                                            Text("Open release")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReleaseHistory = false }) { Text("Close") }
            },
        )
    }

    if (showDeveloperPasswordDialog) {
        AlertDialog(
            onDismissRequest = {
                showDeveloperPasswordDialog = false
                developerPassword = ""
            },
            title = { Text("Developer access") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = developerPassword,
                        onValueChange = {
                            developerPassword = it
                            developerPasswordError = false
                        },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = developerPasswordError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    if (developerPasswordError) {
                        Text(
                            "Incorrect password.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (matchesDeveloperUnlockPassword(developerPassword.toCharArray())) {
                            developerPassword = ""
                            showDeveloperPasswordDialog = false
                            onDeveloperUnlocked()
                        } else {
                            developerPassword = ""
                            developerPasswordError = true
                        }
                    },
                ) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDeveloperPasswordDialog = false
                        developerPassword = ""
                    },
                ) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ContributorProfilePage(
    contributor: GitHubContributor,
    loading: Boolean,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val avatar by produceState<ImageBitmap?>(initialValue = null, key1 = contributor.avatarUrl) {
        value = withContext(Dispatchers.IO) { loadGitHubAvatar(contributor.avatarUrl) }
    }

    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text("Back to About")
        }
        Surface(
            modifier = Modifier.size(72.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ) {
            if (avatar != null) {
                Image(
                    bitmap = avatar!!,
                    contentDescription = "${contributor.login} GitHub avatar",
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(36.dp))
                }
            }
        }
        Text(
            contributor.displayName.ifBlank { contributor.login },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "@${contributor.login} · ${contributor.role}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        HorizontalDivider()
        when {
            loading -> Text(
                "Loading public GitHub profile…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            contributor.profileError.isNotBlank() -> Text(
                contributor.profileError,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            contributor.bio.isBlank() -> Text(
                "No public GitHub bio is available.",
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> Text(
                "\"${contributor.bio}\"",
                style = MaterialTheme.typography.bodyLarge,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider()
        Text("Public links", style = MaterialTheme.typography.titleMedium)
        if (loading) {
            Text(
                "Checking GitHub for public social links…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            contributor.socialLinks.forEach { link ->
                GitHubSocialLinkRow(link = link, onClick = { onOpenUrl(link.url) })
            }
            if (contributor.socialLinks.isEmpty() && contributor.profileError.isBlank()) {
                Text(
                    "No public social links are listed on this GitHub profile.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        GitHubSocialLinkRow(
            link = GitHubSocialLink("GitHub profile", contributor.profileUrl),
            onClick = { onOpenUrl(contributor.profileUrl) },
        )
    }
}

@Composable
private fun GitHubSocialLinkRow(link: GitHubSocialLink, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            link.label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        Icon(
            Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = "Open ${link.label}",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun GitHubProfileRow(
    login: String,
    detail: String,
    avatarUrl: String,
    onClick: () -> Unit,
) {
    val avatar by produceState<ImageBitmap?>(initialValue = null, key1 = avatarUrl) {
        value = withContext(Dispatchers.IO) { loadGitHubAvatar(avatarUrl) }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            modifier = Modifier.size(42.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.tertiaryContainer,
        ) {
            if (avatar != null) {
                Image(
                    bitmap = avatar!!,
                    contentDescription = "$login GitHub avatar",
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("@$login", style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = "Open $login on GitHub",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun loadGitHubAvatar(url: String): ImageBitmap? {
    if (url.isBlank()) return null
    val parsed = runCatching { URL(url) }.getOrNull() ?: return null
    if (parsed.protocol != "https" || parsed.host != "avatars.githubusercontent.com") return null
    val connection = parsed.openConnection() as? HttpURLConnection ?: return null
    connection.connectTimeout = GITHUB_TIMEOUT_MS
    connection.readTimeout = GITHUB_TIMEOUT_MS
    return try {
        if (connection.responseCode !in 200..299 || connection.contentLengthLong > 2 * 1024 * 1024) {
            null
        } else {
            connection.inputStream.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
        }
    } catch (_: Exception) {
        null
    } finally {
        connection.disconnect()
    }
}

private suspend fun fetchGitHubAboutInfo(): GitHubAboutInfo = coroutineScope {
    val repository = async(Dispatchers.IO) {
        readGitHubObject("$GITHUB_API_ROOT/repos/IAmTerika/freenerf")
    }
    val upstreamRepository = async(Dispatchers.IO) {
        readGitHubObject("$GITHUB_API_ROOT/repos/TerikaCoder/freenerf")
    }
    val contributors = async(Dispatchers.IO) {
        readGitHubArray("$GITHUB_API_ROOT/repos/IAmTerika/freenerf/contributors?per_page=100")
    }
    val release = async(Dispatchers.IO) {
        readGitHubObject(
            "$GITHUB_API_ROOT/repos/IAmTerika/freenerf/releases/tags/v${BuildConfig.VERSION_NAME}",
        )
    }
    val upstreamContributors = async(Dispatchers.IO) {
        readGitHubArray("$GITHUB_API_ROOT/repos/TerikaCoder/freenerf/contributors?per_page=100")
    }
    val forkReleaseHistory = async(Dispatchers.IO) {
        fetchGitHubReleaseGroup("IAmTerika/freenerf")
    }
    val upstreamReleaseHistory = async(Dispatchers.IO) {
        fetchGitHubReleaseGroup("TerikaCoder/freenerf")
    }

    val repositoryJson = repository.await()
    val upstreamRepositoryJson = upstreamRepository.await()
    val owner = repositoryJson.optJSONObject("owner")
        ?: throw IOException("GitHub did not return repository owner details.")
    val contributorArray = contributors.await()
    val upstreamContributorArray = upstreamContributors.await()
    val contributorCounts = linkedMapOf<String, Int>()
    val avatarUrls = linkedMapOf<String, String>()
    listOf(contributorArray, upstreamContributorArray).forEach { array ->
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val login = item.optString("login").trim()
            if (!login.matches(Regex("[A-Za-z0-9-]+"))) continue
            contributorCounts[login] = (contributorCounts[login] ?: 0) + item.optInt("contributions")
            item.optString("avatar_url").trim()
                .takeIf { it.startsWith("https://avatars.githubusercontent.com/") }
                ?.let { avatarUrls.putIfAbsent(login, it) }
        }
    }
    contributorCounts.putIfAbsent("IAmTerika", 0)
    contributorCounts.putIfAbsent("TerikaCoder", 0)
    val contributorList = contributorCounts.map { (login, contributionCount) ->
        GitHubContributor(
            login = login,
            displayName = login,
            profileUrl = "https://github.com/$login",
            avatarUrl = avatarUrls[login].orEmpty(),
            contributions = contributionCount,
            role = aboutRole(login),
            bio = "",
        )
    }

    val releaseJson = release.await()
    val releaseUrl = releaseJson.optString("html_url").trim()
        .takeIf { it.startsWith("https://github.com/IAmTerika/freenerf/releases/") }
        ?: throw IOException("GitHub returned an invalid release link.")

    GitHubAboutInfo(
        description = repositoryJson.optString("description").trim(),
        upstreamDescription = upstreamRepositoryJson.optString("description").trim()
            .ifBlank { "Original FreeNerf project repository." },
        owner = owner.optString("login").ifBlank { "IAmTerika" },
        ownerAvatarUrl = owner.optString("avatar_url").trim()
            .takeIf { it.startsWith("https://avatars.githubusercontent.com/") }
            .orEmpty(),
        contributors = contributorList,
        installedRelease = GitHubReleaseDetails(
            tag = releaseJson.optString("tag_name"),
            title = releaseJson.optString("name").ifBlank { "FreeNerf release" },
            changelog = releaseJson.optString("body")
                .trim()
                .ifBlank { "No changelog was provided for this release." },
            url = releaseUrl,
        ),
        releaseHistory = listOf(
            forkReleaseHistory.await(),
            upstreamReleaseHistory.await(),
        ),
    )
}

private suspend fun fetchGitHubReleaseGroup(repository: String): GitHubReleaseGroup {
    return try {
        val releases = withContext(Dispatchers.IO) {
            readGitHubArray("$GITHUB_API_ROOT/repos/$repository/releases?per_page=100")
        }
        val details = buildList {
            for (index in 0 until releases.length()) {
                val item = releases.optJSONObject(index) ?: continue
                val url = item.optString("html_url").trim()
                    .takeIf { it.startsWith("https://github.com/$repository/releases/") }
                    ?: continue
                add(
                    GitHubReleaseDetails(
                        tag = item.optString("tag_name").trim(),
                        title = item.optString("name").trim().ifBlank { "FreeNerf release" },
                        changelog = item.optString("body").trim()
                            .ifBlank { "No changelog was provided for this release." },
                        url = url,
                    ),
                )
            }
        }
        GitHubReleaseGroup(repository = repository, releases = details)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        GitHubReleaseGroup(
            repository = repository,
            releases = emptyList(),
            error = failure.message ?: "GitHub request failed.",
        )
    }
}

private fun aboutRole(login: String): String = when (login.lowercase()) {
    "iamterika" -> "Fork owner and maintainer"
    "terikacoder" -> "Original FreeNerf creator and upstream author"
    else -> "FreeNerf contributor"
}

private fun buildGitHubSocialLinks(
    profile: JSONObject,
    socialAccounts: JSONArray?,
): List<GitHubSocialLink> = buildList {
    val seen = mutableSetOf<String>()
    fun addLink(label: String, rawUrl: String) {
        val url = validExternalUrl(rawUrl) ?: return
        if (seen.add(url.trimEnd('/').lowercase())) {
            add(GitHubSocialLink(label = label, url = url))
        }
    }

    addLink("Website / blog", profile.optString("blog").trim())
    profile.optString("twitter_username").trim()
        .takeIf { it.matches(Regex("[A-Za-z0-9_]{1,15}")) }
        ?.let { addLink("X · @$it", "https://x.com/$it") }

    if (socialAccounts != null) {
        for (index in 0 until socialAccounts.length()) {
            val account = socialAccounts.optJSONObject(index) ?: continue
            val url = account.optString("url").trim()
            val provider = account.optString("provider").trim()
            addLink(socialProviderLabel(provider, url), url)
        }
    }
}

private fun socialProviderLabel(provider: String, rawUrl: String): String {
    val label = when (provider.lowercase()) {
        "generic", "" -> {
            val host = validExternalUrl(rawUrl)?.let { java.net.URI(it).host }
                .orEmpty()
                .removePrefix("www.")
                .substringBefore('.')
            host.replaceFirstChar { it.uppercase() }.ifBlank { "Social profile" }
        }
        "twitter" -> "X / Twitter"
        "linkedin" -> "LinkedIn"
        "youtube" -> "YouTube"
        "instagram" -> "Instagram"
        "facebook" -> "Facebook"
        "tiktok" -> "TikTok"
        "mastodon" -> "Mastodon"
        else -> provider.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
    return label
}

private fun emptyGitHubProfile(login: String, role: String) = GitHubContributor(
    login = login,
    displayName = login,
    profileUrl = "https://github.com/$login",
    avatarUrl = "",
    contributions = 0,
    role = role,
    bio = "",
)

private fun validExternalUrl(value: String): String? {
    if (value.isBlank()) return null
    val normalized = if (value.matches(Regex("^[A-Za-z][A-Za-z0-9+.-]*:.*"))) {
        value
    } else {
        "https://$value"
    }
    val uri = runCatching { java.net.URI(normalized) }.getOrNull() ?: return null
    return normalized.takeIf { uri.scheme in setOf("https", "http") && !uri.host.isNullOrBlank() }
}

private fun readGitHubObject(url: String): JSONObject = JSONObject(readGitHubResponse(url))

private fun readGitHubArray(url: String): JSONArray = JSONArray(readGitHubResponse(url))

private fun readGitHubResponse(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = GITHUB_TIMEOUT_MS
    connection.readTimeout = GITHUB_TIMEOUT_MS
    connection.requestMethod = "GET"
    connection.setRequestProperty("Accept", "application/vnd.github+json")
    connection.setRequestProperty("User-Agent", "FreeNerf-Android")
    connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
    try {
        val response = connection.responseCode
        if (response !in 200..299) {
            throw IOException("GitHub API request failed (HTTP $response).")
        }
        val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val output = StringBuilder()
            val buffer = CharArray(GITHUB_RESPONSE_LIMIT + 1)
            while (output.length <= GITHUB_RESPONSE_LIMIT) {
                val count = reader.read(buffer, 0, minOf(buffer.size, GITHUB_RESPONSE_LIMIT + 1 - output.length))
                if (count < 0) break
                output.append(buffer, 0, count)
            }
            if (output.length > GITHUB_RESPONSE_LIMIT) {
                throw IOException("GitHub returned an oversized project response.")
            }
            output.toString()
        }
        return body
    } finally {
        connection.disconnect()
    }
}

private const val GITHUB_API_ROOT = "https://api.github.com"
private const val GITHUB_TIMEOUT_MS = 8_000
private const val GITHUB_RESPONSE_LIMIT = 256 * 1024
private const val GITHUB_REPOSITORY_URL = "https://github.com/IAmTerika/freenerf"
private const val GITHUB_UPSTREAM_REPOSITORY_URL = "https://github.com/TerikaCoder/freenerf"
private const val ABOUT_DESCRIPTION =
    "An autonomous, multi-provider AI coding agent that plans tasks, uses tools, " +
        "and verifies its work across Android, Termux, Linux and macOS."

private fun settingsModel(info: JSONObject?, provider: String): String {
    val providers = info?.optJSONArray("providers") ?: return "—"
    for (index in 0 until providers.length()) {
        val item = providers.optJSONObject(index) ?: continue
        if (item.optString("kind") == provider || item.optString("id") == provider) {
            return item.optString("default_model").ifBlank { "—" }
        }
    }
    return "—"
}
