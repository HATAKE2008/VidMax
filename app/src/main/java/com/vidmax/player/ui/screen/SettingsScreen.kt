@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.vidmax.player.ui.screen

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.vidmax.player.BuildConfig
import com.vidmax.player.R
import com.vidmax.player.data.repository.SettingsBackup
import com.vidmax.player.ui.components.LanguageSelectionDialog
import com.vidmax.player.ui.components.UpdateResultDialog
import com.vidmax.player.ui.components.VidMaxSearchBar
import com.vidmax.player.ui.components.darkModeDisplayName
import com.vidmax.player.ui.components.fontDisplayName
import com.vidmax.player.ui.components.isGlassEffectSupported
import com.vidmax.player.ui.theme.AppFonts
import com.vidmax.player.ui.theme.AppTheme
import com.vidmax.player.utils.AppLocale
import com.vidmax.player.utils.StorageAccess
import com.vidmax.player.utils.UpdateChecker
import com.vidmax.player.viewmodel.DarkMode
import com.vidmax.player.viewmodel.LibraryViewModel
import com.vidmax.player.viewmodel.PlayerEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// VidMax Settings: a calm index with search, opening one focused page per
// category (Appearance, Playback, Gestures, Audio, Library, Storage & Backup,
// Updates, About). Every row is a preference the player already reads.
private data class SettingsSearchHit(
    val page: String,
    val title: String,
    val subtitle: String,
    val keywords: String
)

private val SETTINGS_PAGES = setOf(
    "home", "appearance", "playback", "gestures", "audio",
    "library", "storage", "updates", "about"
)

private fun iconForPage(page: String): Int = when (page) {
    "appearance" -> R.drawable.ic_tabler_palette
    "playback" -> R.drawable.ic_tabler_player_play
    "gestures" -> R.drawable.ic_tabler_hand_click
    "audio" -> R.drawable.ic_tabler_volume
    "library" -> R.drawable.ic_tabler_folder
    "storage" -> R.drawable.ic_tabler_server
    "updates" -> R.drawable.ic_tabler_refresh
    else -> R.drawable.ic_tabler_info_circle
}

@Composable
fun SettingsScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit
) {
    val resumePlayback by viewModel.resumePlayback.collectAsState()
    val autoRotate by viewModel.autoRotate.collectAsState()
    val localMode by viewModel.localMode.collectAsState()
    val musicPlayerEnabled by viewModel.musicPlayerEnabled.collectAsState()
    val minimalistPlayer by viewModel.minimalistPlayer.collectAsState()
    val audioBoost by viewModel.audioBoost.collectAsState()
    val currentEngine by viewModel.playerEngine.collectAsState()
    val currentTheme by viewModel.appTheme.collectAsState()
    val darkMode by viewModel.darkMode.collectAsState()
    val amoledMode by viewModel.amoledMode.collectAsState()
    val glassEffectEnabled by viewModel.glassEffectEnabled.collectAsState()
    val deviceSupportsGlass = remember { isGlassEffectSupported() }
    val appLocale by viewModel.appLocale.collectAsState()
    val skipSilence by viewModel.skipSilence.collectAsState()
    var showLanguageDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    // ── Storage Access (All files access) state ──────────────────────
    // Re-checked on every ON_RESUME so returning from system settings
    // immediately reflects the grant without manual refresh.
    val settingsActivity = remember(context) {
        context as? androidx.activity.ComponentActivity
    }
    var fullAccessTick by remember { mutableStateOf(0) }
    DisposableEffect(settingsActivity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) fullAccessTick++
        }
        settingsActivity?.lifecycle?.addObserver(observer)
        onDispose { settingsActivity?.lifecycle?.removeObserver(observer) }
    }
    val hasFullAccess = remember(context, fullAccessTick) {
        StorageAccess.hasFullStorageAccess(context)
    }

    val appPrefs = remember { context.getSharedPreferences("AppPrefs", Context.MODE_PRIVATE) }
    val vidmaxPrefs = remember { context.getSharedPreferences("vidmax_settings", Context.MODE_PRIVATE) }
    // Bumped after a Settings Import so remember{} reads below reload from disk.
    var backupTick by remember { mutableStateOf(0) }
    var showIntro by remember(backupTick) { mutableStateOf(vidmaxPrefs.getBoolean("show_startup_intro", true)) }
    var showSpeedButton by remember(backupTick) { mutableStateOf(vidmaxPrefs.getBoolean("show_speed_button", true)) }
    var showLoopButton by remember(backupTick) { mutableStateOf(vidmaxPrefs.getBoolean("show_loop_button", true)) }
    var showZoomButtons by remember(backupTick) { mutableStateOf(vidmaxPrefs.getBoolean("show_zoom_buttons", true)) }
    var showExtraButtons by remember(backupTick) { mutableStateOf(vidmaxPrefs.getBoolean("show_extra_buttons", true)) }
    var updateNotifications by remember {
        mutableStateOf(appPrefs.getBoolean("update_notifications", true))
    }

    // Prefs the player also reads; these rows mirror the in-player sheet.
    var bgPlayEnabled by remember(backupTick) { mutableStateOf(vidmaxPrefs.getBoolean("bg_play_enabled", false)) }
    var autoHideControls by remember(backupTick) { mutableStateOf(vidmaxPrefs.getBoolean("auto_hide_controls", true)) }
    var brightnessGesture by remember(backupTick) {
        mutableStateOf(vidmaxPrefs.getBoolean("gesture_brightness_enabled", vidmaxPrefs.getBoolean("gesture_vertical_enabled", true)))
    }
    var volumeGesture by remember(backupTick) {
        mutableStateOf(vidmaxPrefs.getBoolean("gesture_volume_enabled", vidmaxPrefs.getBoolean("gesture_vertical_enabled", true)))
    }
    var pinchZoomEnabled by remember(backupTick) { mutableStateOf(vidmaxPrefs.getBoolean("pinch_zoom_enabled", true)) }
    var horizontalSeekGesture by remember(backupTick) { mutableStateOf(vidmaxPrefs.getBoolean("gesture_horizontal_seek_enabled", true)) }
    var showDoubleTapIndicator by remember(backupTick) { mutableStateOf(vidmaxPrefs.getBoolean("show_double_tap_indicator", true)) }
    var doubleTapSeekSeconds by remember(backupTick) { mutableStateOf(vidmaxPrefs.getInt("double_tap_seek_seconds", 10)) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateChecker.CheckResult?>(null) }
    val scope = rememberCoroutineScope()

    // Localized Toast messages (hoisted: stringResource can't run inside launch{}).
    val fontImportedFmt = stringResource(R.string.sett_font_imported)
    val fontImportFail = stringResource(R.string.sett_font_import_fail)
    val exportOkMsg = stringResource(R.string.sett_export_ok)
    val exportFailMsg = stringResource(R.string.sett_export_fail)
    val importOkMsg = stringResource(R.string.sett_import_ok)
    val importInvalidMsg = stringResource(R.string.sett_import_invalid)

    val checkForUpdates: () -> Unit = {
        if (!isCheckingUpdate) {
            isCheckingUpdate = true
            scope.launch {
                val result = UpdateChecker.checkForUpdate()
                isCheckingUpdate = false
                updateResult = result
            }
        }
    }

    val isSystemDark = isSystemInDarkTheme()
    val isCurrentlyDark = when (darkMode) {
        DarkMode.Dark -> true
        DarkMode.Light -> false
        DarkMode.System -> isSystemDark
    }

    // --- Font changer state ---
    val currentFontId by viewModel.appFontId.collectAsState()
    val importedFonts by viewModel.importedFonts.collectAsState()
    var pendingDeleteFont by remember { mutableStateOf<String?>(null) }
    var isImportingFont by remember { mutableStateOf(false) }

    val fontPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isImportingFont = true
            scope.launch {
                val result = viewModel.importCustomFont(uri)
                isImportingFont = false
                val message = result.fold(
                    onSuccess = { fileName -> fontImportedFmt.format(fileName.substringBeforeLast('.')) },
                    onFailure = { it.message ?: fontImportFail }
                )
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ── Backup & Restore (SAF, no storage permission) ──────────────────
    var isBackingUp by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (isBackingUp) return@rememberLauncherForActivityResult
        isBackingUp = true
        scope.launch {
            val ok = runCatching {
                val json = SettingsBackup.buildBackupJson(vidmaxPrefs)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("write")
                }
                true
            }.getOrDefault(false)
            isBackingUp = false
            Toast.makeText(
                context,
                if (ok) exportOkMsg else exportFailMsg,
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result: SettingsBackup.ImportResult = runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val buf = ByteArray(SettingsBackup.MAX_IMPORT_BYTES + 1)
                        var total = 0
                        while (true) {
                            val read = input.read(buf, total, buf.size - total)
                            if (read < 0) break
                            total += read
                            if (total > SettingsBackup.MAX_IMPORT_BYTES) {
                                throw IllegalStateException("too large")
                            }
                        }
                        buf.copyOf(total).toString(Charsets.UTF_8)
                    } ?: throw IllegalStateException("read")
                }
                SettingsBackup.applyBackupJson(vidmaxPrefs, raw)
            }.getOrElse { SettingsBackup.ImportResult.Invalid("read") }
            when (result) {
                is SettingsBackup.ImportResult.Applied -> {
                    viewModel.reloadSettingsFromDisk()
                    backupTick++
                    Toast.makeText(context, importOkMsg, Toast.LENGTH_SHORT).show()
                }
                is SettingsBackup.ImportResult.Invalid -> {
                    Toast.makeText(context, importInvalidMsg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // ── Settings search: matches page titles, summaries and keywords ───
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val appearanceBlob = listOf(
        stringResource(R.string.sett_header_appearance),
        stringResource(R.string.sett_ui_style_title),
        stringResource(R.string.sett_ui_style_glass),
        stringResource(R.string.sett_ui_style_normal),
        stringResource(R.string.sett_amoled_title),
        stringResource(R.string.sett_amoled_sub),
        stringResource(R.string.language_title),
        stringResource(R.string.sett_add_font),
        "theme font dark light system glass liquid normal blur interface style"
    ).joinToString(" ")
    val audioBlob = listOf(
        stringResource(R.string.sett_header_audio),
        stringResource(R.string.sett_volume_boost_title),
        stringResource(R.string.sett_volume_boost_sub),
        stringResource(R.string.sett_skipsilence_title),
        stringResource(R.string.sett_skipsilence_sub),
        "audio sound"
    ).joinToString(" ")
    val engineBlob = listOf(
        stringResource(R.string.sett_header_engine),
        stringResource(R.string.sett_engine_exo_title),
        stringResource(R.string.sett_engine_exo_sub),
        stringResource(R.string.sett_engine_mpv_title),
        stringResource(R.string.sett_engine_mpv_sub),
        "player engine exoplayer mpv"
    ).joinToString(" ")
    val playbackBlob = listOf(
        stringResource(R.string.sett_header_playback),
        stringResource(R.string.sett_resume_title),
        stringResource(R.string.sett_resume_sub),
        stringResource(R.string.sett_autorotate_title),
        stringResource(R.string.sett_autorotate_sub),
        stringResource(R.string.sett_intro_title),
        stringResource(R.string.sett_intro_sub),
        stringResource(R.string.sett_minimalist_title),
        stringResource(R.string.sett_minimalist_sub),
        stringResource(R.string.sett_bgplay_title),
        stringResource(R.string.sett_bgplay_sub),
        stringResource(R.string.sett_autohide_title),
        stringResource(R.string.sett_autohide_sub),
        "playback background"
    ).joinToString(" ")
    val overlayBlob = listOf(
        stringResource(R.string.sett_header_overlay),
        stringResource(R.string.sett_speed_title),
        stringResource(R.string.sett_speed_sub),
        stringResource(R.string.sett_loop_title),
        stringResource(R.string.sett_loop_sub),
        stringResource(R.string.sett_zoom_title),
        stringResource(R.string.sett_zoom_sub),
        stringResource(R.string.sett_extra_title),
        stringResource(R.string.sett_extra_sub),
        "buttons overlay"
    ).joinToString(" ")
    val gesturesBlob = listOf(
        stringResource(R.string.sett_header_gestures),
        stringResource(R.string.sett_gesture_brightness_title),
        stringResource(R.string.sett_gesture_brightness_sub),
        stringResource(R.string.sett_gesture_volume_title),
        stringResource(R.string.sett_gesture_volume_sub),
        stringResource(R.string.sett_pinch_title),
        stringResource(R.string.sett_pinch_sub),
        stringResource(R.string.sett_hseek_title),
        stringResource(R.string.sett_hseek_sub),
        stringResource(R.string.sett_dtap_indicator_title),
        stringResource(R.string.sett_dtap_indicator_sub),
        stringResource(R.string.sett_dtap_seek_title),
        stringResource(R.string.sett_dtap_seek_sub),
        "gestures swipe double tap"
    ).joinToString(" ")
    val libraryBlob = listOf(
        stringResource(R.string.sett_header_library),
        stringResource(R.string.sett_music_title),
        stringResource(R.string.sett_music_sub),
        stringResource(R.string.sett_local_title),
        stringResource(R.string.sett_local_sub),
        "library music local"
    ).joinToString(" ")
    val storageBlob = listOf(
        stringResource(R.string.sett_header_storage),
        stringResource(R.string.sett_storage_all_title),
        stringResource(R.string.sett_storage_enabled_sub),
        stringResource(R.string.sett_storage_perm_sub),
        stringResource(R.string.sett_storage_allow_title),
        stringResource(R.string.sett_storage_allow_sub),
        "storage files access"
    ).joinToString(" ")
    val updatesBlob = listOf(
        stringResource(R.string.sett_header_updates),
        stringResource(R.string.sett_update_notif_title),
        stringResource(R.string.sett_update_notif_sub),
        stringResource(R.string.sett_check_updates_title),
        "VidMax v${BuildConfig.VERSION_NAME}",
        "updates version"
    ).joinToString(" ")
    val backupBlob = listOf(
        stringResource(R.string.sett_header_backup),
        stringResource(R.string.sett_export_title),
        stringResource(R.string.sett_export_sub),
        stringResource(R.string.sett_import_title),
        stringResource(R.string.sett_import_sub),
        "backup restore export import"
    ).joinToString(" ")
    val aboutBlob = listOf(
        stringResource(R.string.sett_about_license),
        "telegram github about HATAKE2008 VidMax open source licence license"
    ).joinToString(" ")
    val searchHits = listOf(
        SettingsSearchHit("appearance", stringResource(R.string.sett_header_appearance), stringResource(R.string.sett_nav_appearance_sub), appearanceBlob),
        SettingsSearchHit("playback", stringResource(R.string.sett_header_playback), stringResource(R.string.sett_nav_playback_sub), playbackBlob + " " + engineBlob + " " + overlayBlob),
        SettingsSearchHit("gestures", stringResource(R.string.sett_header_gestures), stringResource(R.string.sett_nav_gestures_sub), gesturesBlob),
        SettingsSearchHit("audio", stringResource(R.string.sett_header_audio), stringResource(R.string.sett_nav_audio_sub), audioBlob),
        SettingsSearchHit("library", stringResource(R.string.sett_header_library), stringResource(R.string.sett_nav_library_sub), libraryBlob),
        SettingsSearchHit("storage", stringResource(R.string.sett_page_storage_backup), stringResource(R.string.sett_nav_storage_sub), storageBlob + " " + backupBlob),
        SettingsSearchHit("updates", stringResource(R.string.sett_header_updates), stringResource(R.string.sett_nav_updates_sub), updatesBlob),
        SettingsSearchHit("about", stringResource(R.string.sett_page_about), stringResource(R.string.sett_nav_about_sub), aboutBlob)
    )
    val searchWords = searchQuery.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val matchedHits = if (searchWords.isEmpty()) emptyList() else searchHits.filter { hit ->
        val haystack = (hit.title + " " + hit.subtitle + " " + hit.keywords).lowercase()
        searchWords.all { haystack.contains(it) }
    }

    // ── Page navigation (state-based, no extra dependency) ─────────────
    var currentPage by rememberSaveable { mutableStateOf("home") }
    val safePage = if (currentPage in SETTINGS_PAGES) currentPage else "home"
    val pageTitle = when (safePage) {
        "appearance" -> stringResource(R.string.sett_header_appearance)
        "playback" -> stringResource(R.string.sett_header_playback)
        "gestures" -> stringResource(R.string.sett_header_gestures)
        "audio" -> stringResource(R.string.sett_header_audio)
        "library" -> stringResource(R.string.sett_header_library)
        "storage" -> stringResource(R.string.sett_page_storage_backup)
        "updates" -> stringResource(R.string.sett_header_updates)
        "about" -> stringResource(R.string.sett_page_about)
        else -> stringResource(R.string.sett_title)
    }
    BackHandler {
        if (safePage != "home") currentPage = "home" else onBack()
    }

    val installedVersion = stringResource(R.string.sett_installed_version, BuildConfig.VERSION_NAME)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .systemBarsPadding()
                .imePadding()
        ) {
            // ── Top bar: page title + back to Home ─────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { if (safePage == "home") onBack() else currentPage = "home" }) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_arrow_left),
                        contentDescription = stringResource(R.string.sett_cd_back),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pageTitle,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (safePage == "home") {
                        Text(
                            text = "VidMax v${BuildConfig.VERSION_NAME}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            // ── Page content ──────────────────────────────────────────
            when (safePage) {
                "home" -> SettingsPage {
                    item {
                        VidMaxSearchBar(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            placeholder = stringResource(R.string.sett_search_hint)
                        )
                    }
                    if (searchQuery.isBlank()) {
                        item { SettingsSectionHeader(stringResource(R.string.sett_nav_group_look)) }
                        item {
                            SettingsGroupCard {
                                SettingsNavRow(
                                    title = stringResource(R.string.sett_header_appearance),
                                    subtitle = stringResource(R.string.sett_nav_appearance_sub),
                                    iconRes = iconForPage("appearance"),
                                    onClick = { currentPage = "appearance" }
                                )
                            }
                        }
                        item { SettingsSectionHeader(stringResource(R.string.sett_nav_group_player)) }
                        item {
                            SettingsGroupCard {
                                SettingsNavRow(
                                    title = stringResource(R.string.sett_header_playback),
                                    subtitle = stringResource(R.string.sett_nav_playback_sub),
                                    iconRes = iconForPage("playback"),
                                    onClick = { currentPage = "playback" }
                                )
                                SettingsGroupDivider()
                                SettingsNavRow(
                                    title = stringResource(R.string.sett_header_gestures),
                                    subtitle = stringResource(R.string.sett_nav_gestures_sub),
                                    iconRes = iconForPage("gestures"),
                                    onClick = { currentPage = "gestures" }
                                )
                                SettingsGroupDivider()
                                SettingsNavRow(
                                    title = stringResource(R.string.sett_header_audio),
                                    subtitle = stringResource(R.string.sett_nav_audio_sub),
                                    iconRes = iconForPage("audio"),
                                    onClick = { currentPage = "audio" }
                                )
                            }
                        }
                        item { SettingsSectionHeader(stringResource(R.string.sett_nav_group_data)) }
                        item {
                            SettingsGroupCard {
                                SettingsNavRow(
                                    title = stringResource(R.string.sett_header_library),
                                    subtitle = stringResource(R.string.sett_nav_library_sub),
                                    iconRes = iconForPage("library"),
                                    onClick = { currentPage = "library" }
                                )
                                SettingsGroupDivider()
                                SettingsNavRow(
                                    title = stringResource(R.string.sett_page_storage_backup),
                                    subtitle = stringResource(R.string.sett_nav_storage_sub),
                                    iconRes = iconForPage("storage"),
                                    onClick = { currentPage = "storage" }
                                )
                            }
                        }
                        item { SettingsSectionHeader(stringResource(R.string.sett_nav_group_app)) }
                        item {
                            SettingsGroupCard {
                                SettingsNavRow(
                                    title = stringResource(R.string.sett_header_updates),
                                    subtitle = stringResource(R.string.sett_nav_updates_sub),
                                    iconRes = iconForPage("updates"),
                                    onClick = { currentPage = "updates" }
                                )
                                SettingsGroupDivider()
                                SettingsNavRow(
                                    title = stringResource(R.string.sett_page_about),
                                    subtitle = stringResource(R.string.sett_nav_about_sub),
                                    iconRes = iconForPage("about"),
                                    onClick = { currentPage = "about" }
                                )
                            }
                        }
                    } else if (matchedHits.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(horizontal = 24.dp, vertical = 36.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_search),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.sett_search_no_results),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = stringResource(R.string.sett_search_no_results_sub),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 6.dp, start = 8.dp, end = 8.dp)
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                OutlinedButton(
                                    onClick = { searchQuery = "" },
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_x),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.comp_search_clear),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    } else {
                        item {
                            SettingsSectionHeader(
                                title = pluralStringResource(
                                    R.plurals.sett_search_results_count,
                                    matchedHits.size,
                                    matchedHits.size
                                )
                            )
                        }
                        item {
                            SettingsGroupCard {
                                matchedHits.forEachIndexed { index, hit ->
                                    if (index > 0) SettingsGroupDivider()
                                    SettingsNavRow(
                                        title = hit.title,
                                        subtitle = hit.subtitle,
                                        iconRes = iconForPage(hit.page),
                                        highlightTerms = searchWords,
                                        onClick = {
                                            searchQuery = ""
                                            currentPage = hit.page
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                "appearance" -> SettingsPage {
                    item {
                        val darkOptions = listOf(
                            darkModeDisplayName(DarkMode.Dark),
                            darkModeDisplayName(DarkMode.Light),
                            darkModeDisplayName(DarkMode.System)
                        )
                        SettingsSegmentedControl(
                            options = darkOptions,
                            selectedIndex = when (darkMode) {
                                DarkMode.Dark -> 0
                                DarkMode.Light -> 1
                                DarkMode.System -> 2
                            },
                            onSelect = { index ->
                                viewModel.setDarkMode(
                                    when (index) {
                                        0 -> DarkMode.Dark
                                        1 -> DarkMode.Light
                                        else -> DarkMode.System
                                    }
                                )
                            }
                        )
                    }
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(AppTheme.values()) { theme ->
                                if (theme.isDynamic && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@items
                                AppThemePreviewItem(
                                    theme = theme,
                                    isSelected = currentTheme == theme,
                                    isDark = isCurrentlyDark,
                                    isAmoled = amoledMode,
                                    onClick = { viewModel.setAppTheme(theme) }
                                )
                            }
                        }
                    }
                    item {
                        SettingsGroupCard {
                            SettingsGroupSegmented(
                                title = stringResource(R.string.sett_ui_style_title),
                                subtitle = when {
                                    !deviceSupportsGlass -> stringResource(R.string.sett_ui_style_sub_unsupported)
                                    glassEffectEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                                        stringResource(R.string.sett_ui_style_sub_liquid)
                                    glassEffectEnabled -> stringResource(R.string.sett_ui_style_sub_blur)
                                    else -> stringResource(R.string.sett_ui_style_sub_normal)
                                },
                                iconRes = R.drawable.ic_tabler_sparkles,
                                options = listOf(
                                    stringResource(R.string.sett_ui_style_glass),
                                    stringResource(R.string.sett_ui_style_normal)
                                ),
                                selectedIndex = if (deviceSupportsGlass && glassEffectEnabled) 0 else 1,
                                optionEnabled = { index -> index != 0 || deviceSupportsGlass },
                                onSelect = { index ->
                                    if (deviceSupportsGlass) {
                                        viewModel.setGlassEffectEnabled(index == 0)
                                    }
                                }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_amoled_title),
                                subtitle = stringResource(R.string.sett_amoled_sub),
                                iconRes = R.drawable.ic_tabler_moon,
                                checked = amoledMode,
                                enabled = isCurrentlyDark,
                                onCheckedChange = { viewModel.setAmoledMode(it) }
                            )
                        }
                    }
                    item {
                        SettingsGroupCard {
                            SettingsGroupItem(
                                title = stringResource(R.string.language_title),
                                subtitle = AppLocale.displayNameFor(appLocale),
                                iconRes = R.drawable.ic_tabler_language,
                                trailing = { SettingsChevron() },
                                onClick = { showLanguageDialog = true }
                            )
                        }
                    }
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                FontPreviewCard(
                                    sampleText = "Aa Bb",
                                    displayName = fontDisplayName(AppFonts.SYSTEM_DEFAULT),
                                    fontFamily = FontFamily.Default,
                                    isSelected = currentFontId == AppFonts.SYSTEM_DEFAULT,
                                    onClick = { viewModel.setAppFont(AppFonts.SYSTEM_DEFAULT) }
                                )
                            }
                            items(AppFonts.builtInFonts) { font ->
                                FontPreviewCard(
                                    sampleText = "VidMax Aa",
                                    displayName = font.displayName,
                                    fontFamily = AppFonts.resolveFontFamily(context, font.id),
                                    isSelected = currentFontId == font.id,
                                    onClick = { viewModel.setAppFont(font.id) }
                                )
                            }
                            items(importedFonts, key = { it }) { fontId ->
                                FontPreviewCard(
                                    sampleText = "VidMax Aa",
                                    displayName = AppFonts.displayNameFor(fontId),
                                    fontFamily = AppFonts.resolveFontFamily(context, fontId),
                                    isSelected = currentFontId == fontId,
                                    onClick = { viewModel.setAppFont(fontId) },
                                    onDelete = { pendingDeleteFont = fontId }
                                )
                            }
                            item {
                                ImportFontCard(
                                    isBusy = isImportingFont,
                                    onClick = {
                                        fontPickerLauncher.launch(
                                            arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream")
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                "playback" -> SettingsPage {
                    item {
                        SettingsGroupCard {
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_resume_title),
                                subtitle = stringResource(R.string.sett_resume_sub),
                                iconRes = R.drawable.ic_tabler_history,
                                checked = resumePlayback,
                                onCheckedChange = { viewModel.setResumePlayback(it) }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_autorotate_title),
                                subtitle = stringResource(R.string.sett_autorotate_sub),
                                iconRes = R.drawable.ic_tabler_device_mobile_rotated,
                                checked = autoRotate,
                                onCheckedChange = { viewModel.setAutoRotate(it) }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_intro_title),
                                subtitle = stringResource(R.string.sett_intro_sub),
                                iconRes = R.drawable.ic_tabler_rocket,
                                checked = showIntro,
                                onCheckedChange = { on ->
                                    showIntro = on
                                    vidmaxPrefs.edit().putBoolean("show_startup_intro", on).apply()
                                }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_minimalist_title),
                                subtitle = stringResource(R.string.sett_minimalist_sub),
                                iconRes = R.drawable.ic_tabler_minimize,
                                checked = minimalistPlayer,
                                onCheckedChange = { viewModel.setMinimalistPlayer(it) }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_bgplay_title),
                                subtitle = stringResource(R.string.sett_bgplay_sub),
                                iconRes = R.drawable.ic_tabler_player_play,
                                checked = bgPlayEnabled,
                                onCheckedChange = { on ->
                                    bgPlayEnabled = on
                                    vidmaxPrefs.edit().putBoolean("bg_play_enabled", on).apply()
                                }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_autohide_title),
                                subtitle = stringResource(R.string.sett_autohide_sub),
                                iconRes = R.drawable.ic_tabler_dots_vertical,
                                checked = autoHideControls,
                                onCheckedChange = { on ->
                                    autoHideControls = on
                                    vidmaxPrefs.edit().putBoolean("auto_hide_controls", on).apply()
                                }
                            )
                        }
                    }
                    item { SettingsSectionHeader(stringResource(R.string.sett_header_engine)) }
                    item {
                        SettingsGroupCard {
                            SettingsRadioRow(
                                title = stringResource(R.string.sett_engine_exo_title),
                                subtitle = stringResource(R.string.sett_engine_exo_sub),
                                iconRes = R.drawable.ic_tabler_settings,
                                selected = currentEngine == PlayerEngine.EXO,
                                onClick = { viewModel.setPlayerEngine(PlayerEngine.EXO) }
                            )
                            SettingsGroupDivider()
                            SettingsRadioRow(
                                title = stringResource(R.string.sett_engine_mpv_title),
                                subtitle = stringResource(R.string.sett_engine_mpv_sub),
                                iconRes = R.drawable.ic_tabler_settings,
                                selected = currentEngine == PlayerEngine.MPV,
                                onClick = { viewModel.setPlayerEngine(PlayerEngine.MPV) }
                            )
                        }
                    }
                    item { SettingsSectionHeader(stringResource(R.string.sett_header_overlay)) }
                    item {
                        SettingsGroupCard {
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_speed_title),
                                subtitle = stringResource(R.string.sett_speed_sub),
                                iconRes = R.drawable.ic_tabler_gauge,
                                checked = showSpeedButton,
                                onCheckedChange = { on ->
                                    showSpeedButton = on
                                    vidmaxPrefs.edit().putBoolean("show_speed_button", on).apply()
                                }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_loop_title),
                                subtitle = stringResource(R.string.sett_loop_sub),
                                iconRes = R.drawable.ic_tabler_repeat,
                                checked = showLoopButton,
                                onCheckedChange = { on ->
                                    showLoopButton = on
                                    vidmaxPrefs.edit().putBoolean("show_loop_button", on).apply()
                                }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_zoom_title),
                                subtitle = stringResource(R.string.sett_zoom_sub),
                                iconRes = R.drawable.ic_tabler_aspect_ratio,
                                checked = showZoomButtons,
                                onCheckedChange = { on ->
                                    showZoomButtons = on
                                    vidmaxPrefs.edit().putBoolean("show_zoom_buttons", on).apply()
                                }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_extra_title),
                                subtitle = stringResource(R.string.sett_extra_sub),
                                iconRes = R.drawable.ic_tabler_apps,
                                checked = showExtraButtons,
                                onCheckedChange = { on ->
                                    showExtraButtons = on
                                    vidmaxPrefs.edit().putBoolean("show_extra_buttons", on).apply()
                                }
                            )
                        }
                    }
                }

                "gestures" -> SettingsPage {
                    item {
                        SettingsGroupCard {
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_gesture_brightness_title),
                                subtitle = stringResource(R.string.sett_gesture_brightness_sub),
                                iconRes = R.drawable.ic_tabler_brightness,
                                checked = brightnessGesture,
                                onCheckedChange = { on ->
                                    brightnessGesture = on
                                    vidmaxPrefs.edit().putBoolean("gesture_brightness_enabled", on).apply()
                                }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_gesture_volume_title),
                                subtitle = stringResource(R.string.sett_gesture_volume_sub),
                                iconRes = R.drawable.ic_tabler_volume,
                                checked = volumeGesture,
                                onCheckedChange = { on ->
                                    volumeGesture = on
                                    vidmaxPrefs.edit().putBoolean("gesture_volume_enabled", on).apply()
                                }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_pinch_title),
                                subtitle = stringResource(R.string.sett_pinch_sub),
                                iconRes = R.drawable.ic_tabler_zoom_in,
                                checked = pinchZoomEnabled,
                                onCheckedChange = { on ->
                                    pinchZoomEnabled = on
                                    vidmaxPrefs.edit().putBoolean("pinch_zoom_enabled", on).apply()
                                }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_hseek_title),
                                subtitle = stringResource(R.string.sett_hseek_sub),
                                iconRes = R.drawable.ic_tabler_player_skip_forward,
                                checked = horizontalSeekGesture,
                                onCheckedChange = { on ->
                                    horizontalSeekGesture = on
                                    vidmaxPrefs.edit().putBoolean("gesture_horizontal_seek_enabled", on).apply()
                                }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_dtap_indicator_title),
                                subtitle = stringResource(R.string.sett_dtap_indicator_sub),
                                iconRes = R.drawable.ic_tabler_aspect_ratio,
                                checked = showDoubleTapIndicator,
                                onCheckedChange = { on ->
                                    showDoubleTapIndicator = on
                                    vidmaxPrefs.edit().putBoolean("show_double_tap_indicator", on).apply()
                                }
                            )
                            SettingsGroupDivider()
                            SettingsGroupSegmented(
                                title = stringResource(R.string.sett_dtap_seek_title),
                                subtitle = stringResource(R.string.sett_dtap_seek_sub),
                                iconRes = R.drawable.ic_tabler_hand_click,
                                options = listOf("10s", "30s", "60s"),
                                selectedIndex = when (doubleTapSeekSeconds) {
                                    30 -> 1
                                    60 -> 2
                                    else -> 0
                                },
                                onSelect = { index ->
                                    doubleTapSeekSeconds = listOf(10, 30, 60)[index]
                                    vidmaxPrefs.edit().putInt("double_tap_seek_seconds", doubleTapSeekSeconds).apply()
                                }
                            )
                        }
                    }
                }

                "audio" -> SettingsPage {
                    item {
                        SettingsGroupCard {
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_volume_boost_title),
                                subtitle = stringResource(R.string.sett_volume_boost_sub),
                                iconRes = R.drawable.ic_tabler_volume,
                                checked = audioBoost,
                                onCheckedChange = { viewModel.setAudioBoost(it) }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_skipsilence_title),
                                subtitle = stringResource(R.string.sett_skipsilence_sub),
                                iconRes = R.drawable.ic_tabler_music,
                                checked = skipSilence,
                                onCheckedChange = { viewModel.setSkipSilence(it) }
                            )
                        }
                    }
                }

                "library" -> SettingsPage {
                    item {
                        SettingsGroupCard {
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_music_title),
                                subtitle = stringResource(R.string.sett_music_sub),
                                iconRes = R.drawable.ic_tabler_music,
                                checked = musicPlayerEnabled,
                                onCheckedChange = { viewModel.setMusicPlayerEnabled(it) }
                            )
                            SettingsGroupDivider()
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_local_title),
                                subtitle = stringResource(R.string.sett_local_sub),
                                iconRes = R.drawable.ic_tabler_folder,
                                checked = localMode,
                                onCheckedChange = { viewModel.setLocalMode(it) }
                            )
                        }
                    }
                }

                "storage" -> SettingsPage {
                    item {
                        SettingsGroupCard {
                            SettingsGroupItem(
                                title = stringResource(R.string.sett_storage_all_title),
                                subtitle = if (hasFullAccess)
                                    stringResource(R.string.sett_storage_enabled_sub)
                                else
                                    stringResource(R.string.sett_storage_perm_sub),
                                iconRes = R.drawable.ic_tabler_folder_open,
                                trailing = {
                                    if (hasFullAccess) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check),
                                            contentDescription = stringResource(R.string.sett_cd_storage_enabled),
                                            modifier = Modifier.size(22.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        SettingsChevron()
                                    }
                                },
                                onClick = {
                                    if (!hasFullAccess) {
                                        StorageAccess.openAllFilesAccessSettings(context)
                                    } else {
                                        fullAccessTick++
                                        Toast.makeText(
                                            context,
                                            StorageAccess.statusText(context),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                            if (!hasFullAccess) {
                                SettingsGroupDivider()
                                SettingsGroupItem(
                                    title = stringResource(R.string.sett_storage_allow_title),
                                    subtitle = stringResource(R.string.sett_storage_allow_sub),
                                    iconRes = R.drawable.ic_tabler_folder,
                                    trailing = { SettingsChevron() },
                                    onClick = { StorageAccess.openAllFilesAccessSettings(context) }
                                )
                            }
                        }
                    }
                    item { SettingsSectionHeader(stringResource(R.string.sett_header_backup)) }
                    item {
                        SettingsGroupCard {
                            SettingsGroupItem(
                                title = stringResource(R.string.sett_export_title),
                                subtitle = stringResource(R.string.sett_export_sub),
                                iconRes = R.drawable.ic_tabler_share,
                                trailing = { SettingsChevron() },
                                enabled = !isBackingUp,
                                onClick = { exportLauncher.launch("VidMax-settings-backup.json") }
                            )
                            SettingsGroupDivider()
                            SettingsGroupItem(
                                title = stringResource(R.string.sett_import_title),
                                subtitle = stringResource(R.string.sett_import_sub),
                                iconRes = R.drawable.ic_tabler_folder_open,
                                trailing = { SettingsChevron() },
                                onClick = { importLauncher.launch(arrayOf("application/json")) }
                            )
                        }
                    }
                }

                "updates" -> SettingsPage {
                    item {
                        SettingsGroupCard {
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_update_notif_title),
                                subtitle = stringResource(R.string.sett_update_notif_sub),
                                iconRes = R.drawable.ic_tabler_bell,
                                checked = updateNotifications,
                                onCheckedChange = { on ->
                                    updateNotifications = on
                                    appPrefs.edit().putBoolean("update_notifications", on).apply()
                                }
                            )
                            SettingsGroupDivider()
                            SettingsGroupItem(
                                title = stringResource(R.string.sett_check_updates_title),
                                subtitle = if (isCheckingUpdate)
                                    stringResource(R.string.sett_checking_updates)
                                else
                                    installedVersion,
                                iconRes = R.drawable.ic_tabler_brand_github,
                                trailing = {
                                    if (isCheckingUpdate) {
                                        LoadingIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        SettingsChevron()
                                    }
                                },
                                onClick = checkForUpdates
                            )
                        }
                    }
                }

                "about" -> SettingsPage {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SocialLinkButton(
                                iconRes = R.drawable.ic_tabler_brand_telegram,
                                label = "@Hatake2008",
                                url = "https://t.me/Hatake2008",
                                context = context,
                                modifier = Modifier.weight(1f)
                            )
                            SocialLinkButton(
                                iconRes = R.drawable.ic_tabler_brand_github,
                                label = "HATAKE2008",
                                url = "https://github.com/HATAKE2008/VidMax",
                                context = context,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.sett_about_license),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            updateResult?.let { result ->
                UpdateResultDialog(
                    result = result,
                    onDismiss = { updateResult = null },
                    onOpenUrl = { url ->
                        updateResult = null
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        context.startActivity(intent)
                    }
                )
            }

            pendingDeleteFont?.let { fontId ->
                AlertDialog(
                    onDismissRequest = { pendingDeleteFont = null },
                    title = { Text(text = stringResource(R.string.sett_remove_font_title)) },
                    text = {
                        Text(
                            text = stringResource(
                                R.string.sett_remove_font_msg,
                                AppFonts.displayNameFor(fontId)
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            viewModel.deleteCustomFont(fontId)
                            pendingDeleteFont = null
                        }) {
                            Text(
                                text = stringResource(R.string.sett_remove_font_confirm),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingDeleteFont = null }) {
                            Text(text = stringResource(R.string.sett_dialog_cancel))
                        }
                    }
                )
            }

            if (showLanguageDialog) {
                LanguageSelectionDialog(
                    currentTag = appLocale,
                    onSelect = { viewModel.setAppLocale(it) },
                    onDismiss = { showLanguageDialog = false }
                )
            }
        }
    }
}

// ── Page scaffold ─────────────────────────────────────────────────────────────

@Composable
private fun ColumnScope.SettingsPage(
    content: LazyListScope.() -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .fillMaxSize()
            .widthIn(max = 1100.dp)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

// ── Theme Preview Card ────────────────────────────────────────────────────────

@Composable
private fun AppThemePreviewItem(
    theme: AppTheme,
    isSelected: Boolean,
    isDark: Boolean,
    isAmoled: Boolean,
    onClick: () -> Unit
) {
    val bgColor = when {
        isDark && isAmoled -> Color.Black
        isDark -> theme.backgroundDark
        else -> theme.backgroundLight
    }
    val primary = if (isDark) theme.primaryDark else theme.primaryLight
    val secondary = if (isDark) theme.secondaryDark else theme.secondaryLight
    val surfaceColor = when {
        isDark && isAmoled -> Color(0xFF161616)
        isDark -> Color.White.copy(alpha = 0.12f)
        else -> Color.White
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(80.dp)
            .clip(RoundedCornerShape(16.dp))
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(bgColor)
                .border(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(surfaceColor)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(50))
                            .background(primary)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(secondary)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(surfaceColor)
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(primary)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = theme.name,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
            color = if (isSelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
        )
    }
}

// ── Font Preview Card ─────────────────────────────────────────────────────────

@Composable
private fun FontPreviewCard(
    sampleText: String,
    displayName: String,
    fontFamily: FontFamily,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val removeFontCd = stringResource(R.string.sett_cd_remove_font)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(104.dp)
            .clip(RoundedCornerShape(16.dp))
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = sampleText,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            if (onDelete != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .clickable(role = Role.Button) { onDelete() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_x),
                        contentDescription = removeFontCd,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = displayName,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
            color = if (isSelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
        )
    }
}

// ── Import Font Card ──────────────────────────────────────────────────────────

@Composable
private fun ImportFontCard(
    isBusy: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .width(104.dp)
                .height(92.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(16.dp)
                )
                .clickable(enabled = !isBusy, role = Role.Button) { onClick() },
            contentAlignment = Alignment.Center
        ) {
            if (isBusy) {
                LoadingIndicator(
                    modifier = Modifier.size(24.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_plus),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.sett_import_font_hint),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        lineHeight = 14.sp
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.sett_add_font),
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
        )
    }
}

// ── Grouped rows ──────────────────────────────────────────────────────────────

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    iconRes: Int,
    highlightTerms: List<String> = emptyList(),
    onClick: () -> Unit
) {
    SettingsGroupItem(
        title = title,
        subtitle = subtitle,
        iconRes = iconRes,
        trailing = { SettingsChevron() },
        highlightTerms = highlightTerms,
        onClick = onClick
    )
}

@Composable
private fun SettingsGroupCard(
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 4.dp)
    ) {
        content()
    }
}

@Composable
private fun SettingsGroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 72.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    )
}

@Composable
private fun SettingsIcon(iconRes: Int) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsChevron() {
    Icon(
        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_chevron_right),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp)
    )
}

private fun highlightedText(
    text: String,
    terms: List<String>,
    highlightColor: Color
): AnnotatedString {
    if (terms.isEmpty()) return AnnotatedString(text)
    val lower = text.lowercase()
    val ranges = mutableListOf<IntRange>()
    for (term in terms) {
        if (term.isEmpty()) continue
        var index = lower.indexOf(term)
        while (index >= 0) {
            ranges.add(index until index + term.length)
            index = lower.indexOf(term, index + 1)
        }
    }
    if (ranges.isEmpty()) return AnnotatedString(text)
    val merged = mutableListOf<IntRange>()
    for (range in ranges.sortedBy { it.first }) {
        val last = merged.lastOrNull()
        if (last != null && range.first <= last.last + 1) {
            merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
        } else {
            merged.add(range)
        }
    }
    return buildAnnotatedString {
        var cursor = 0
        for (range in merged) {
            if (range.first > cursor) append(text.substring(cursor, range.first))
            withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.SemiBold)) {
                append(text.substring(range.first, range.last + 1))
            }
            cursor = range.last + 1
        }
        if (cursor < text.length) append(text.substring(cursor))
    }
}

@Composable
private fun SettingsRowText(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    highlightTerms: List<String> = emptyList()
) {
    val highlightColor = MaterialTheme.colorScheme.primary
    val titleText = remember(title, highlightTerms, highlightColor) {
        highlightedText(title, highlightTerms, highlightColor)
    }
    val subtitleText = remember(subtitle, highlightTerms, highlightColor) {
        highlightedText(subtitle, highlightTerms, highlightColor)
    }
    Column(modifier = modifier) {
        Text(
            text = titleText,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = subtitleText,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun SettingsGroupToggle(
    title: String,
    subtitle: String,
    iconRes: Int,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIcon(iconRes)
        Spacer(modifier = Modifier.width(16.dp))
        SettingsRowText(title, subtitle, Modifier.weight(1f))
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }
}

@Composable
private fun SettingsGroupItem(
    title: String,
    subtitle: String,
    iconRes: Int,
    trailing: @Composable () -> Unit,
    enabled: Boolean = true,
    highlightTerms: List<String> = emptyList(),
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(
                if (onClick != null && enabled) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIcon(iconRes)
        Spacer(modifier = Modifier.width(16.dp))
        SettingsRowText(
            title = title,
            subtitle = subtitle,
            modifier = Modifier.weight(1f),
            highlightTerms = highlightTerms
        )
        Spacer(modifier = Modifier.width(12.dp))
        trailing()
    }
}

@Composable
private fun SettingsRadioRow(
    title: String,
    subtitle: String,
    iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIcon(iconRes)
        Spacer(modifier = Modifier.width(16.dp))
        SettingsRowText(title, subtitle, Modifier.weight(1f))
        Spacer(modifier = Modifier.width(12.dp))
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = MaterialTheme.colorScheme.primary,
                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
    }
}

@Composable
private fun SettingsGroupSegmented(
    title: String,
    subtitle: String,
    iconRes: Int,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    optionEnabled: (Int) -> Boolean = { true }
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingsIcon(iconRes)
            Spacer(modifier = Modifier.width(16.dp))
            SettingsRowText(title, subtitle, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(12.dp))
        SettingsSegmentedControl(
            options = options,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            optionEnabled = optionEnabled
        )
    }
}

@Composable
private fun SettingsSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    optionEnabled: (Int) -> Boolean = { true }
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(50)
            )
            .clip(RoundedCornerShape(50))
            .selectableGroup()
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = index == selectedIndex
            val isOptionEnabled = optionEnabled(index)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else Color.Transparent
                    )
                    .selectable(
                        selected = isSelected,
                        enabled = isOptionEnabled,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) }
                    )
                    .alpha(if (isOptionEnabled) 1f else 0.42f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = option,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

// ── Social link button ────────────────────────────────────────────────────────

@Composable
private fun SocialLinkButton(
    iconRes: Int,
    label: String,
    url: String,
    context: android.content.Context,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(role = Role.Button) {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    context.startActivity(intent)
                }
            }
            .padding(horizontal = 12.dp, vertical = 16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ── Section header (playhead mark + quiet label) ──────────────────────────────

@Composable
private fun SettingsSectionHeader(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(12.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
