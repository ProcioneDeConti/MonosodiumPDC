package one.proci.e621.ui.screens.settings

import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import one.proci.e621.ui.components.RainbowSpinner
import android.app.KeyguardManager
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Person
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import kotlinx.coroutines.launch
import one.proci.e621.BuildConfig
import one.proci.e621.R
import one.proci.e621.data.model.Rating
import one.proci.e621.data.repository.RateLimitInfo
import one.proci.e621.data.repository.UpdateCheckStatus
import one.proci.e621.data.settings.DarkSurfaceStyle
import one.proci.e621.data.settings.ThemePreference
import one.proci.e621.data.settings.UserSettings
import one.proci.e621.data.util.ImageCacheLimits
import one.proci.e621.data.util.VideoPlaybackSpeeds
import one.proci.e621.ui.screens.eula.EulaReadOnlyDialog
import one.proci.e621.ui.screens.whatsnew.WhatsNewDialog
import one.proci.e621.ui.theme.AccentPresets
import one.proci.e621.ui.theme.CardShape
import one.proci.e621.ui.theme.ChipShape
import one.proci.e621.ui.theme.PillShape

/** Fixed regardless of the user's accent color - a beta badge should always read as gold, not blend in. */
private val BetaGold = Color(0xFFFFD700)

// Fixed update-status shield colors, same reasoning as BetaGold above - these are status
// indicators (like a traffic light), not decorative UI, so they shouldn't shift with the accent color.
private val UpdateStatusGreen = Color(0xFF4CAF50)
private val UpdateStatusAmber = Color(0xFFFFC107)
private val UpdateStatusPurple = Color(0xFF9C27B0)

/** One sub-page of Settings; [key] is the nav argument in `settings/{page}`. */
enum class SettingsPage(val key: String, val titleRes: Int, val icon: ImageVector) {
    ACCOUNT("account", R.string.settings_page_account, Icons.Filled.Person),
    CONTENT("content", R.string.settings_page_content, Icons.Filled.FilterList),
    APPEARANCE("appearance", R.string.settings_page_appearance, Icons.Filled.Palette),
    MEDIA("media", R.string.settings_page_media, Icons.Filled.PermMedia),
    BACKUP("backup", R.string.settings_page_backup, Icons.Filled.Backup),
    ABOUT("about", R.string.settings_page_about, Icons.Filled.Info),
    ;

    companion object {
        fun fromKey(key: String?): SettingsPage? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Settings is split into an index ([page] == null) listing [SettingsPage]s, and one screen per
 * page. Both are this composable so the launchers, dialogs and snackbar stay shared code.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    page: SettingsPage?,
    onOpenPage: (SettingsPage) -> Unit,
    settings: UserSettings,
    isSyncing: Boolean,
    updateCheckStatus: UpdateCheckStatus,
    rateLimitInfo: RateLimitInfo?,
    onCheckForUpdate: () -> Unit,
    onBack: () -> Unit,
    onSaveAccount: suspend (username: String, apiKey: String) -> AccountSaveOutcome,
    onSetAdultModeEnabled: (Boolean) -> Unit,
    onSetRatingEnabled: (Rating, Boolean) -> Unit,
    onSaveBlacklist: (String) -> Unit,
    onImportBlacklist: suspend () -> Result<String>,
    onPushBlacklist: suspend (String) -> Result<Unit>,
    onTestBlacklist: suspend (postRef: String, blacklistText: String) -> Result<BlacklistTestResult>,
    onSetAccentColor: (Int?) -> Unit,
    onSetThemePreference: (ThemePreference) -> Unit,
    onSetSurfaceStyle: (DarkSurfaceStyle) -> Unit,
    onSetImageCacheLimitMb: (Int) -> Unit,
    onSetVideoLoopEnabled: (Boolean) -> Unit,
    onSetVideoPlaybackSpeed: (Float) -> Unit,
    onSetVideoAutoplayEnabled: (Boolean) -> Unit,
    onSetOpenPostsExpanded: (Boolean) -> Unit,
    onSetDownloadLocationUri: (String?) -> Unit,
    onSetCloudBackupEnabled: (Boolean) -> Unit,
    onPermanentlyDisableE6ai: () -> Unit,
    onExportBackupJson: (password: String?) -> String,
    onIsBackupEncrypted: (fileContents: String) -> Boolean,
    onImportBackup: suspend (fileContents: String, password: String?) -> Result<Unit>,
    modifier: Modifier = Modifier,
) {
    var username by remember(settings.username) { mutableStateOf(settings.username) }
    var apiKey by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var blacklist by remember(settings.blacklist) { mutableStateOf(settings.blacklist) }
    var showEulaDialog by remember { mutableStateOf(false) }
    var showWhatsNewDialog by remember { mutableStateOf(false) }
    // 0 = closed, 1 = first confirmation, 2 = final confirmation
    var e6aiDisableStep by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val savedMessage = stringResource(R.string.settings_saved)
    val authSuccessMessage = stringResource(R.string.settings_auth_success)
    val authFailedTemplate = stringResource(R.string.settings_auth_failed)
    val importedMessage = stringResource(R.string.settings_blacklist_imported, settings.site.displayName)
    val pushedMessage = stringResource(R.string.settings_blacklist_pushed, settings.site.displayName)
    val syncFailedTemplate = stringResource(R.string.settings_blacklist_sync_failed)
    val cacheClearedMessage = stringResource(R.string.settings_cache_cleared)

    var showExportDialog by remember { mutableStateOf(false) }
    var pendingExportPassword by remember { mutableStateOf<String?>(null) }
    var pendingImportContent by remember { mutableStateOf<String?>(null) }
    val exportedMessage = stringResource(R.string.settings_backup_exported)
    val exportFailedTemplate = stringResource(R.string.settings_backup_export_failed)
    val importedSettingsMessage = stringResource(R.string.settings_backup_imported)
    val importFailedTemplate = stringResource(R.string.settings_backup_import_failed)
    val invalidFileMessage = stringResource(R.string.settings_backup_invalid_file)
    // Snapshotted once rather than observed live - if the user sets a lock screen while this
    // screen happens to be open, the warning updating a beat late is a non-issue.
    val isDeviceSecure = remember {
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val password = pendingExportPassword
        pendingExportPassword = null
        if (uri != null) {
            scope.launch {
                runCatching {
                    val payload = onExportBackupJson(password?.ifEmpty { null })
                    context.contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                        ?: error("Could not open output stream")
                }.fold(
                    onSuccess = { snackbarHostState.showSnackbar(exportedMessage) },
                    onFailure = { e -> snackbarHostState.showSnackbar(String.format(exportFailedTemplate, e.message ?: e.toString())) },
                )
            }
        }
    }

    val importPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val content = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: error("Could not open input stream")
                }.getOrElse { e ->
                    snackbarHostState.showSnackbar(String.format(importFailedTemplate, e.message ?: e.toString()))
                    return@launch
                }
                val encrypted = runCatching { onIsBackupEncrypted(content) }.getOrElse {
                    snackbarHostState.showSnackbar(invalidFileMessage)
                    return@launch
                }
                if (encrypted) {
                    pendingImportContent = content
                } else {
                    onImportBackup(content, null).fold(
                        onSuccess = { snackbarHostState.showSnackbar(importedSettingsMessage) },
                        onFailure = { e -> snackbarHostState.showSnackbar(String.format(importFailedTemplate, e.message ?: e.toString())) },
                    )
                }
            }
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            MediumFlexibleTopAppBar(
                scrollBehavior = scrollBehavior,
                title = { Text(stringResource(page?.titleRes ?: R.string.settings)) },
                subtitle = if (page != null) ({ Text(stringResource(R.string.settings)) }) else null,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (page == null) {
                SettingsIndex(settings = settings, onOpenPage = onOpenPage)
                CreditsFooter()
            }

            if (page == SettingsPage.CONTENT) {
            SettingsSection(stringResource(R.string.settings_adult_mode), titleTrailing = {
                Switch(checked = settings.adultModeEnabled, onCheckedChange = onSetAdultModeEnabled)
            }) {
                Text(
                    stringResource(R.string.settings_adult_mode_disclaimer),
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            }

            if (page == SettingsPage.ACCOUNT) {
            SettingsSection(null) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(R.string.settings_username, settings.site.displayName)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(stringResource(R.string.settings_api_key)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.settings_api_key_help),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.settings_api_key_get_link, settings.site.apiHost),
                    style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.Underline),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { uriHandler.openUri("${settings.site.webBaseUrl}/api_keys") },
                )
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        stringResource(R.string.settings_api_key_warning),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Button(onClick = {
                    scope.launch {
                        val message = when (val outcome = onSaveAccount(username, apiKey)) {
                            AccountSaveOutcome.Saved -> savedMessage
                            AccountSaveOutcome.Authenticated -> authSuccessMessage
                            is AccountSaveOutcome.AuthFailed -> String.format(authFailedTemplate, outcome.message)
                        }
                        snackbarHostState.showSnackbar(message)
                    }
                }) {
                    Text(stringResource(R.string.settings_save))
                }
            }
            }

            if (page == SettingsPage.ACCOUNT) {
                SourceLoginsSection()
            }

            if (page == SettingsPage.APPEARANCE) {
            SettingsSection(null) {
                Text(
                    stringResource(R.string.settings_theme),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ThemePreferenceSelector(current = settings.themePreference, onSelect = onSetThemePreference)

                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.settings_surface_style),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SurfaceStyleSelector(current = settings.surfaceStyle, onSelect = onSetSurfaceStyle)

                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.settings_accent_color),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AccentColorPicker(currentColor = settings.accentColor, onSelect = onSetAccentColor)
            }
            }

            if (page == SettingsPage.MEDIA) {
            SettingsSection(stringResource(R.string.settings_cache)) {
                Text(
                    stringResource(R.string.settings_cache_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                var cacheUsageBytes by remember { mutableLongStateOf(0L) }
                @OptIn(DelicateCoilApi::class)
                LaunchedEffect(Unit) {
                    cacheUsageBytes = SingletonImageLoader.get(context).diskCache?.size ?: 0L
                }
                Text(
                    stringResource(R.string.settings_cache_usage, formatCacheSize((cacheUsageBytes / (1024 * 1024)).toInt())),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                CacheLimitSlider(
                    currentMb = settings.imageCacheLimitMb,
                    onLimitChanged = onSetImageCacheLimitMb,
                )
                OutlinedButton(onClick = {
                    @OptIn(DelicateCoilApi::class)
                    SingletonImageLoader.get(context).apply {
                        diskCache?.clear()
                        memoryCache?.clear()
                    }
                    cacheUsageBytes = 0L
                    scope.launch { snackbarHostState.showSnackbar(cacheClearedMessage) }
                }) {
                    Text(stringResource(R.string.settings_cache_clear))
                }
            }

            RecoveredFilesSection(snackbarHostState)

            SettingsSection(stringResource(R.string.settings_downloads)) {
                Text(
                    stringResource(R.string.settings_downloads_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val downloadLocationUri = settings.downloadLocationUri
                val defaultLocationLabel = stringResource(R.string.settings_downloads_default_location)
                val downloadFolderLabel = remember(downloadLocationUri) {
                    downloadLocationUri
                        ?.let { uriString -> DocumentFile.fromTreeUri(context, Uri.parse(uriString))?.name }
                        ?: defaultLocationLabel
                }
                Text(
                    stringResource(R.string.settings_downloads_current_location, downloadFolderLabel),
                    style = MaterialTheme.typography.bodyLarge,
                )

                val folderPickerLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocumentTree(),
                ) { uri ->
                    if (uri != null) {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                        )
                        onSetDownloadLocationUri(uri.toString())
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { folderPickerLauncher.launch(null) }) {
                        Text(stringResource(R.string.settings_downloads_choose_folder))
                    }
                    if (downloadLocationUri != null) {
                        OutlinedButton(onClick = { onSetDownloadLocationUri(null) }) {
                            Text(stringResource(R.string.settings_downloads_reset))
                        }
                    }
                }
            }

            SettingsSection(stringResource(R.string.settings_viewer)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.settings_viewer_open_expanded),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                    )
                    Switch(checked = settings.openPostsExpanded, onCheckedChange = onSetOpenPostsExpanded)
                }
            }

            SettingsSection(stringResource(R.string.settings_video)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.settings_video_autoplay), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = settings.videoAutoplayEnabled, onCheckedChange = onSetVideoAutoplayEnabled)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.settings_video_loop), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = settings.videoLoopEnabled, onCheckedChange = onSetVideoLoopEnabled)
                }
                VideoSpeedSlider(
                    currentSpeed = settings.videoPlaybackSpeed,
                    onSpeedChanged = onSetVideoPlaybackSpeed,
                )
            }
            }

            if (page == SettingsPage.CONTENT) {
            SettingsSection(stringResource(R.string.settings_content)) {
                // Without 18+ Mode, content is locked to safe regardless of what's stored here.
                RatingRow(
                    label = stringResource(R.string.settings_rating_safe),
                    checked = !settings.adultModeEnabled || Rating.SAFE in settings.enabledRatings,
                    enabled = settings.adultModeEnabled,
                    onCheckedChange = { onSetRatingEnabled(Rating.SAFE, it) },
                )
                RatingRow(
                    label = stringResource(R.string.settings_rating_questionable),
                    checked = settings.adultModeEnabled && Rating.QUESTIONABLE in settings.enabledRatings,
                    enabled = settings.adultModeEnabled,
                    onCheckedChange = { onSetRatingEnabled(Rating.QUESTIONABLE, it) },
                )
                RatingRow(
                    label = stringResource(R.string.settings_rating_explicit),
                    checked = settings.adultModeEnabled && Rating.EXPLICIT in settings.enabledRatings,
                    enabled = settings.adultModeEnabled,
                    onCheckedChange = { onSetRatingEnabled(Rating.EXPLICIT, it) },
                )
            }

            SettingsSection(stringResource(R.string.settings_blacklist)) {
                Text(
                    stringResource(R.string.settings_blacklist_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Capped height so a long blacklist can't push the rest of the settings screen
                // off-screen; the field scrolls internally once its content exceeds that height.
                OutlinedTextField(
                    value = blacklist,
                    onValueChange = { blacklist = it },
                    placeholder = { Text(stringResource(R.string.settings_blacklist_placeholder)) },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp),
                )
                Button(onClick = {
                    onSaveBlacklist(blacklist)
                    scope.launch { snackbarHostState.showSnackbar(savedMessage) }
                }) {
                    Text(stringResource(R.string.settings_save))
                }

                Text(
                    stringResource(R.string.settings_blacklist_sync_hint, settings.site.displayName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        enabled = settings.isAuthenticated && !isSyncing,
                        onClick = {
                            scope.launch {
                                onImportBlacklist().fold(
                                    onSuccess = { imported ->
                                        blacklist = imported
                                        snackbarHostState.showSnackbar(importedMessage)
                                    },
                                    onFailure = { e -> snackbarHostState.showSnackbar(formatSyncFailed(syncFailedTemplate, e)) },
                                )
                            }
                        },
                    ) {
                        Text(stringResource(R.string.settings_blacklist_import, settings.site.displayName))
                    }
                    OutlinedButton(
                        enabled = settings.isAuthenticated && !isSyncing,
                        onClick = {
                            scope.launch {
                                onPushBlacklist(blacklist).fold(
                                    onSuccess = { snackbarHostState.showSnackbar(pushedMessage) },
                                    onFailure = { e -> snackbarHostState.showSnackbar(formatSyncFailed(syncFailedTemplate, e)) },
                                )
                            }
                        },
                    ) {
                        Text(stringResource(R.string.settings_blacklist_push, settings.site.displayName))
                    }
                    if (isSyncing) {
                        RainbowSpinner(modifier = Modifier.size(24.dp))
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                BlacklistTester(blacklistText = blacklist, onTest = onTestBlacklist)
            }
            }

            if (page == SettingsPage.BACKUP) {
            SettingsSection(null) {
                Text(
                    stringResource(R.string.settings_backup_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { showExportDialog = true }) {
                        Text(stringResource(R.string.settings_backup_export))
                    }
                    OutlinedButton(onClick = { importPickerLauncher.launch(arrayOf("application/json", "*/*")) }) {
                        Text(stringResource(R.string.settings_backup_import))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_cloud_backup), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.settings_cloud_backup_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = settings.cloudBackupEnabled, onCheckedChange = onSetCloudBackupEnabled)
                }
                if (settings.cloudBackupEnabled && !isDeviceSecure) {
                    Text(
                        stringResource(R.string.settings_cloud_backup_no_lock_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            }

            if (page == SettingsPage.CONTENT) {
                SeenPostsSection()
            }

            if (page == SettingsPage.CONTENT) {
            SettingsSection(stringResource(R.string.settings_e6ai_section)) {
                if (settings.e6aiPermanentlyDisabled) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Text(
                            stringResource(R.string.settings_e6ai_disabled_state),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else {
                    Text(
                        stringResource(R.string.settings_e6ai_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { e6aiDisableStep = 1 },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_e6ai_disable_button))
                    }
                }
            }
            }

            if (page == SettingsPage.ABOUT) {
            SettingsSection(stringResource(R.string.settings_legal)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.eula_agreed_label), style = MaterialTheme.typography.bodyLarge)
                }
                OutlinedButton(onClick = { showEulaDialog = true }) {
                    Text(stringResource(R.string.eula_read_again))
                }
            }

            SettingsSection(stringResource(R.string.settings_updates)) {
                OutlinedButton(onClick = { showWhatsNewDialog = true }) {
                    Text(stringResource(R.string.settings_whats_new))
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    UpdateStatusShield(updateCheckStatus)
                    OutlinedButton(onClick = onCheckForUpdate, enabled = updateCheckStatus !is UpdateCheckStatus.Checking) {
                        Text(stringResource(R.string.settings_check_updates))
                    }
                }

                when (val status = updateCheckStatus) {
                    is UpdateCheckStatus.Checking -> Text(
                        stringResource(R.string.update_status_checking),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    is UpdateCheckStatus.UpToDate -> Text(
                        stringResource(R.string.update_status_up_to_date, status.currentVersion),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    is UpdateCheckStatus.Error -> Text(
                        status.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    is UpdateCheckStatus.UpdateAvailable -> Text(
                        stringResource(R.string.update_status_available, status.latestVersion),
                        style = MaterialTheme.typography.bodySmall,
                        color = UpdateStatusPurple,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable { uriHandler.openUri(status.releaseUrl) },
                    )
                    UpdateCheckStatus.Idle -> Unit
                }

                rateLimitInfo?.let { info ->
                    Text(
                        text = stringResource(
                            if (info.fromServer) R.string.update_checks_remaining else R.string.update_checks_remaining_estimated,
                            info.remaining,
                            info.limit,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(
                    stringResource(R.string.settings_check_updates_hint),
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            CreditsFooter()
            }
        }
    }

    if (showEulaDialog) {
        EulaReadOnlyDialog(onDismiss = { showEulaDialog = false })
    }

    if (e6aiDisableStep == 1) {
        AlertDialog(
            onDismissRequest = { e6aiDisableStep = 0 },
            icon = { Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.settings_e6ai_dialog1_title)) },
            text = {
                Text(
                    stringResource(R.string.settings_e6ai_dialog1_body),
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                TextButton(onClick = { e6aiDisableStep = 2 }) {
                    Text(stringResource(R.string.settings_e6ai_dialog1_continue), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { e6aiDisableStep = 0 }) { Text(stringResource(R.string.dialog_cancel)) }
            },
        )
    }

    if (e6aiDisableStep == 2) {
        AlertDialog(
            onDismissRequest = { e6aiDisableStep = 0 },
            icon = { Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = {
                Text(
                    stringResource(R.string.settings_e6ai_dialog2_title),
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    stringResource(R.string.settings_e6ai_dialog2_body),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onPermanentlyDisableE6ai()
                    e6aiDisableStep = 0
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.settings_e6ai_done)) }
                }) {
                    Text(stringResource(R.string.settings_e6ai_dialog2_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { e6aiDisableStep = 0 }) { Text(stringResource(R.string.dialog_cancel)) }
            },
        )
    }

    if (showWhatsNewDialog) {
        WhatsNewDialog(onDismiss = { showWhatsNewDialog = false })
    }

    if (showExportDialog) {
        ExportBackupDialog(
            onDismiss = { showExportDialog = false },
            onConfirm = { password ->
                pendingExportPassword = password
                showExportDialog = false
                exportLauncher.launch("e621_backup.json")
            },
        )
    }

    val importContent = pendingImportContent
    if (importContent != null) {
        ImportBackupPasswordDialog(
            onDismiss = { pendingImportContent = null },
            // Returns an error message to show inline (dialog stays open) on failure, or null on
            // success (dialog dismisses) - the success snackbar is shown from here, not returned.
            onSubmit = { password ->
                onImportBackup(importContent, password).fold(
                    onSuccess = {
                        pendingImportContent = null
                        snackbarHostState.showSnackbar(importedSettingsMessage)
                        null
                    },
                    onFailure = { e -> e.message ?: e.toString() },
                )
            },
        )
    }
}

/**
 * Password is optional (blank = export unencrypted, with the account's API key in plain text -
 * [warningVisible] below makes sure that trade-off is seen, not just defaulted into).
 */
@Composable
private fun ExportBackupDialog(onDismiss: () -> Unit, onConfirm: (password: String?) -> Unit) {
    var encrypt by remember { mutableStateOf(true) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val mismatch = encrypt && password.isNotEmpty() && confirmPassword.isNotEmpty() && password != confirmPassword
    val canConfirm = if (encrypt) password.isNotEmpty() && password == confirmPassword else true

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_backup_export)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = encrypt, onCheckedChange = { encrypt = it })
                    Text(stringResource(R.string.settings_backup_encrypt_checkbox), style = MaterialTheme.typography.bodyMedium)
                }
                if (encrypt) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.settings_backup_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text(stringResource(R.string.settings_backup_confirm_password)) },
                        singleLine = true,
                        isError = mismatch,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (mismatch) {
                        Text(
                            stringResource(R.string.settings_backup_password_mismatch),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                } else {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            stringResource(R.string.settings_backup_plaintext_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canConfirm, onClick = { onConfirm(if (encrypt) password else null) }) {
                Text(stringResource(R.string.settings_backup_export))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_close)) }
        },
    )
}

/** Retries in place on a wrong password (rather than dismissing) - re-picking the file just to try again would be needlessly punishing. */
@Composable
private fun ImportBackupPasswordDialog(onDismiss: () -> Unit, onSubmit: suspend (password: String) -> String?) {
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun submit() {
        if (password.isEmpty() || submitting) return
        submitting = true
        scope.launch {
            error = onSubmit(password)
            submitting = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_backup_import_password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    label = { Text(stringResource(R.string.settings_backup_password)) },
                    singleLine = true,
                    isError = error != null,
                    enabled = !submitting,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            if (submitting) {
                RainbowSpinner(modifier = Modifier.size(20.dp))
            } else {
                TextButton(enabled = password.isNotEmpty(), onClick = ::submit) {
                    Text(stringResource(R.string.settings_backup_unlock))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_close)) }
        },
    )
}

/**
 * Green/yellow/red/purple traffic-light-style indicator for [UpdateCheckStatus], each with an
 * inner glyph (check/clock/x/plus) so the state doesn't rely on color alone. Purple additionally
 * gets a gold outline (layering the outlined glyph, slightly larger, behind the filled one) to
 * read as distinctly "special" against the other three flat-colored states.
 */
@Composable
private fun UpdateStatusShield(status: UpdateCheckStatus, modifier: Modifier = Modifier) {
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(28.dp)) {
        when (status) {
            UpdateCheckStatus.Idle -> {
                Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
            }
            UpdateCheckStatus.Checking -> {
                Icon(Icons.Filled.Shield, contentDescription = null, tint = UpdateStatusAmber, modifier = Modifier.size(24.dp))
                Icon(Icons.Filled.Schedule, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
            }
            is UpdateCheckStatus.UpToDate -> {
                Icon(Icons.Filled.Shield, contentDescription = null, tint = UpdateStatusGreen, modifier = Modifier.size(24.dp))
                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
            is UpdateCheckStatus.Error -> {
                Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(24.dp))
                Icon(Icons.Filled.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
            }
            is UpdateCheckStatus.UpdateAvailable -> {
                Icon(Icons.Outlined.Shield, contentDescription = null, tint = BetaGold, modifier = Modifier.size(28.dp))
                Icon(Icons.Filled.Shield, contentDescription = null, tint = UpdateStatusPurple, modifier = Modifier.size(20.dp))
                Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
            }
        }
    }
}

@Composable
private fun CreditsFooter() {
    val uriHandler = LocalUriHandler.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            buildAnnotatedString {
                append(stringResource(R.string.settings_credits_version, BuildConfig.VERSION_NAME))
                append(" ")
                withStyle(SpanStyle(color = BetaGold, fontWeight = FontWeight.Bold)) {
                    append(stringResource(R.string.settings_credits_beta))
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.settings_credits_copyright, BuildConfig.BUILD_TIME),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.settings_credits_handle),
            style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.Underline),
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.clickable { uriHandler.openUri("https://t.me/ProcioneDeConti") },
        )
    }
}

@Composable
private fun SettingsSection(
    title: String?,
    titleTrailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, CardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Single-section pages pass null: the top bar already names the page.
        if (title == null) {
            Unit
        } else if (titleTrailing != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                titleTrailing()
            }
        } else {
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
        content()
    }
}

/**
 * Deleted-post recovery's on-device copies (RecoveredStore): their size and a clear button. Kept
 * apart from the image cache - unlike it, these can't be fetched again once their sources die.
 */
@Composable
private fun RecoveredFilesSection(snackbarHostState: androidx.compose.material3.SnackbarHostState) {
    val scope = rememberCoroutineScope()
    val thumbs by one.proci.e621.data.recovery.RecoveredStore.thumbs.collectAsState()
    var sizeBytes by remember { mutableLongStateOf(0L) }
    LaunchedEffect(thumbs) { sizeBytes = one.proci.e621.data.recovery.RecoveredStore.sizeBytes() }
    val count = thumbs.values.sumOf { m -> m.values.count { it.hasCopy } }
    var confirming by remember { mutableStateOf(false) }
    val clearedMessage = stringResource(R.string.settings_recovered_cleared)
    SettingsSection(stringResource(R.string.settings_recovered)) {
        Text(
            stringResource(R.string.settings_recovered_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            androidx.compose.ui.res.pluralStringResource(
                R.plurals.settings_recovered_usage, count, count,
                android.text.format.Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, sizeBytes),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            enabled = sizeBytes > 0,
            onClick = {
                if (!confirming) {
                    confirming = true
                } else {
                    confirming = false
                    scope.launch {
                        one.proci.e621.data.recovery.RecoveredStore.clearAll()
                        sizeBytes = 0
                        snackbarHostState.showSnackbar(clearedMessage)
                    }
                }
            },
        ) {
            Text(
                stringResource(if (confirming) R.string.settings_recovered_clear_confirm else R.string.settings_recovered_clear),
                color = if (confirming) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified,
            )
        }
    }
}

/** Seen-post tracking: how opened posts show in search results, plus a count and a clear button. */
@Composable
private fun SeenPostsSection() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val store = remember(context) { (context.applicationContext as one.proci.e621.E621Application).seenPostsStore }
    val mode by store.mode.collectAsState()
    val seen by store.seen.collectAsState()
    val count = seen.values.sumOf { it.size }

    SettingsSection(stringResource(R.string.seen_settings_title)) {
        Text(
            stringResource(R.string.seen_settings_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SegmentedSelector(
            options = listOf(
                one.proci.e621.data.settings.SeenMode.DIM to stringResource(R.string.seen_mode_dim),
                one.proci.e621.data.settings.SeenMode.HIDE to stringResource(R.string.seen_mode_hide),
                one.proci.e621.data.settings.SeenMode.OFF to stringResource(R.string.seen_mode_off),
            ),
            current = mode,
            onSelect = store::setMode,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                androidx.compose.ui.res.pluralStringResource(R.plurals.seen_count, count, count),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = store::clear, enabled = count > 0) {
                Text(stringResource(R.string.seen_clear))
            }
        }
    }
}

/** The Settings landing page: one tappable row per [SettingsPage], grouped in a single card. */
@Composable
private fun SettingsIndex(settings: UserSettings, onOpenPage: (SettingsPage) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        SettingsPage.entries.forEachIndexed { i, page ->
            if (i > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 72.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
            }
            val summary = when (page) {
                SettingsPage.ACCOUNT -> stringResource(R.string.settings_page_account_summary, settings.site.displayName)
                SettingsPage.CONTENT -> stringResource(R.string.settings_page_content_summary)
                SettingsPage.APPEARANCE -> stringResource(R.string.settings_page_appearance_summary)
                SettingsPage.MEDIA -> stringResource(R.string.settings_page_media_summary)
                SettingsPage.BACKUP -> stringResource(R.string.settings_page_backup_summary)
                SettingsPage.ABOUT -> stringResource(R.string.settings_page_about_summary, BuildConfig.VERSION_NAME)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenPage(page) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        page.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(page.titleRes), style = MaterialTheme.typography.titleMedium)
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatSyncFailed(template: String, e: Throwable): String =
    String.format(template, e.message ?: e.toString())

private fun formatCacheSize(mb: Int, unlimitedLabel: String = "Unlimited"): String = when {
    mb == ImageCacheLimits.UNLIMITED -> unlimitedLabel
    mb >= 1000 -> "%.1f GB".format(mb / 1000.0)
    else -> "$mb MB"
}

@Composable
private fun CacheLimitSlider(currentMb: Int, onLimitChanged: (Int) -> Unit) {
    // The slider works in discrete indices rather than raw MB, since its rightmost position is
    // the "Unlimited" sentinel rather than another numeric step. Local state mirrors the drag
    // position live; the setting itself is only committed (and the image cache resized) once the
    // user releases the thumb, not on every intermediate value.
    var sliderIndex by remember(currentMb) { mutableFloatStateOf(ImageCacheLimits.indexForMb(currentMb).toFloat()) }
    val steps = ImageCacheLimits.lastIndex - 1
    val unlimitedLabel = stringResource(R.string.settings_cache_unlimited)

    Column {
        Text(
            stringResource(
                R.string.settings_cache_limit_value,
                formatCacheSize(ImageCacheLimits.mbForIndex(sliderIndex.toInt()), unlimitedLabel),
            ),
            style = MaterialTheme.typography.bodyLarge,
        )
        Slider(
            value = sliderIndex,
            onValueChange = { sliderIndex = it },
            onValueChangeFinished = {
                onLimitChanged(ImageCacheLimits.mbForIndex(Math.round(sliderIndex)))
            },
            valueRange = 0f..ImageCacheLimits.lastIndex.toFloat(),
            steps = steps,
        )
    }
}

private fun formatSpeed(speed: Float): String =
    if (speed == speed.toLong().toFloat()) "${speed.toLong()}x" else "${speed}x"

@Composable
private fun VideoSpeedSlider(currentSpeed: Float, onSpeedChanged: (Float) -> Unit) {
    // Same discrete-index-with-live-local-state approach as CacheLimitSlider: the setting itself
    // only commits once the user releases the thumb, not on every intermediate drag value.
    var sliderIndex by remember(currentSpeed) {
        mutableFloatStateOf(VideoPlaybackSpeeds.indexForSpeed(currentSpeed).toFloat())
    }

    Column {
        Text(
            stringResource(R.string.settings_video_speed_value, formatSpeed(VideoPlaybackSpeeds.speedForIndex(sliderIndex.toInt()))),
            style = MaterialTheme.typography.bodyLarge,
        )
        Slider(
            value = sliderIndex,
            onValueChange = { sliderIndex = it },
            onValueChangeFinished = {
                onSpeedChanged(VideoPlaybackSpeeds.speedForIndex(Math.round(sliderIndex)))
            },
            valueRange = 0f..VideoPlaybackSpeeds.lastIndex.toFloat(),
            steps = VideoPlaybackSpeeds.lastIndex - 1,
        )
    }
}

@Composable
private fun RatingRow(label: String, checked: Boolean, enabled: Boolean = true, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BlacklistTester(
    blacklistText: String,
    onTest: suspend (String, String) -> Result<BlacklistTestResult>,
) {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<BlacklistTestResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Text(
        stringResource(R.string.settings_blacklist_tester_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            placeholder = { Text(stringResource(R.string.settings_blacklist_tester_placeholder)) },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Button(
            enabled = input.isNotBlank() && !testing,
            onClick = {
                testing = true
                error = null
                result = null
                scope.launch {
                    onTest(input, blacklistText).fold(
                        onSuccess = { result = it },
                        onFailure = { e -> error = e.message ?: e.toString() },
                    )
                    testing = false
                }
            },
        ) {
            if (testing) RainbowSpinner(Modifier.size(18.dp)) else Text(stringResource(R.string.settings_blacklist_tester_run))
        }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    result?.let { r ->
        val bg = if (r.hidden) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ChipShape)
                .background(bg)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(
                    if (r.hidden) R.string.settings_blacklist_tester_hidden else R.string.settings_blacklist_tester_visible,
                    r.postId,
                ),
                fontWeight = FontWeight.Bold,
            )
            r.matchedLines.forEach { line ->
                Text("• $line", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

/** System / Light / Dark segmented selector for [ThemePreference]. */
@Composable
private fun ThemePreferenceSelector(current: ThemePreference, onSelect: (ThemePreference) -> Unit) {
    SegmentedSelector(
        options = listOf(
            ThemePreference.SYSTEM to stringResource(R.string.settings_theme_system),
            ThemePreference.LIGHT to stringResource(R.string.settings_theme_light),
            ThemePreference.DARK to stringResource(R.string.settings_theme_dark),
        ),
        current = current,
        onSelect = onSelect,
    )
}

/** Charcoal / OLED / Navy / Warm selector for [DarkSurfaceStyle]. */
@Composable
private fun SurfaceStyleSelector(current: DarkSurfaceStyle, onSelect: (DarkSurfaceStyle) -> Unit) {
    SegmentedSelector(
        options = listOf(
            DarkSurfaceStyle.CHARCOAL to stringResource(R.string.settings_surface_charcoal),
            DarkSurfaceStyle.OLED to stringResource(R.string.settings_surface_oled),
            DarkSurfaceStyle.NAVY to stringResource(R.string.settings_surface_navy),
            DarkSurfaceStyle.WARM to stringResource(R.string.settings_surface_warm),
        ),
        current = current,
        onSelect = onSelect,
    )
}

@Composable
private fun <T> SegmentedSelector(options: List<Pair<T, String>>, current: T, onSelect: (T) -> Unit) {
    Row(
        modifier = Modifier
            .padding(top = 8.dp)
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        options.forEach { (pref, label) ->
            val selected = pref == current
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(pref) }
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentColorPicker(currentColor: Int?, onSelect: (Int?) -> Unit) {
    var customHex by remember(currentColor) {
        mutableStateOf(currentColor?.let { "#%06X".format(0xFFFFFF and it) } ?: "")
    }
    var customError by remember { mutableStateOf(false) }

    Column {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ColorSwatch(
                background = MaterialTheme.colorScheme.surfaceVariant,
                selected = currentColor == null,
                onClick = { onSelect(null) },
            ) {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = stringResource(
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                            R.string.settings_accent_wallpaper
                        } else {
                            R.string.settings_accent_default
                        },
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            AccentPresets.forEach { preset ->
                ColorSwatch(
                    background = preset,
                    selected = currentColor == preset.toArgb(),
                    onClick = { onSelect(preset.toArgb()) },
                )
            }
        }

        if (currentColor == null) {
            // The "auto" swatch means wallpaper colors on Android 12+, and the default blue before that.
            val wallpaper = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
            Text(
                stringResource(if (wallpaper) R.string.settings_accent_wallpaper_hint else R.string.settings_accent_default_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = customHex,
                onValueChange = { customHex = it; customError = false },
                label = { Text(stringResource(R.string.settings_accent_custom_hex)) },
                singleLine = true,
                isError = customError,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = {
                val parsed = parseHexColor(customHex)
                if (parsed != null) {
                    customError = false
                    onSelect(parsed)
                } else {
                    customError = true
                }
            }) {
                Text(stringResource(R.string.settings_accent_custom_apply))
            }
        }
        if (customError) {
            Text(
                stringResource(R.string.settings_accent_custom_invalid),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun ColorSwatch(
    background: Color,
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit = {},
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(background)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = { content() },
    )
}

private fun parseHexColor(input: String): Int? {
    val hex = input.trim().removePrefix("#")
    if (hex.length != 6 && hex.length != 8) return null
    return try {
        android.graphics.Color.parseColor("#${if (hex.length == 6) "FF$hex" else hex}")
    } catch (e: IllegalArgumentException) {
        null
    }
}
