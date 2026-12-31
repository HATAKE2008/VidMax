@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)
package com.vidmax.player.ui.screen

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
import androidx.core.app.ActivityCompat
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
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import com.vidmax.player.ui.theme.AppFonts
import com.vidmax.player.ui.theme.AppTheme
import com.vidmax.player.ui.theme.VidMaxMotion
import com.vidmax.player.ui.theme.vidmaxBounceClickable
import com.vidmax.player.ui.theme.vidmaxPressScale
import com.vidmax.player.ui.theme.withAmoledHierarchy
import com.vidmax.player.utils.AppLocale
import com.vidmax.player.utils.StorageAccess
import com.vidmax.player.utils.UpdateChecker
import com.vidmax.player.viewmodel.DarkMode
import com.vidmax.player.viewmodel.LibraryViewModel
import com.vidmax.player.viewmodel.PlayerEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    "storage" -> R.drawable.ic_tabler_shield_lock
    "updates" -> R.drawable.ic_tabler_refresh
    else -> R.drawable.ic_tabler_info_circle
}

@Composable
private fun iconBadgeColors(categoryKey: String): Pair<Color, Color> {
    val c = MaterialTheme.colorScheme
    return when (categoryKey) {
        "appearance", "about" -> c.primaryContainer to c.onPrimaryContainer
        "playback", "audio" -> c.secondaryContainer to c.onSecondaryContainer
        "gestures", "updates" -> c.tertiaryContainer to c.onTertiaryContainer
        else -> c.surfaceContainerHigh to c.primary
    }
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

    // Live permission states re-checked every ON_RESUME
    val settingsActivity = remember(context) { context as? ComponentActivity }
    var permTick by remember { mutableIntStateOf(0) }
    DisposableEffect(settingsActivity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permTick++
        }
        settingsActivity?.lifecycle?.addObserver(observer)
        onDispose { settingsActivity?.lifecycle?.removeObserver(observer) }
    }
    val hasMediaAccess = remember(context, permTick) {
        StorageAccess.hasMediaPermissions(context)
    }
    val hasFullAccess = remember(context, permTick) {
        StorageAccess.hasFullStorageAccess(context)
    }
    var hasNotifAccess by remember(context, permTick) {
        mutableStateOf(StorageAccess.hasNotificationPermission(context))
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifAccess = granted || StorageAccess.hasNotificationPermission(context)
    }

    val appPrefs = remember { context.getSharedPreferences("AppPrefs", Context.MODE_PRIVATE) }
    val vidmaxPrefs = remember { context.getSharedPreferences("vidmax_settings", Context.MODE_PRIVATE) }
    var backupTick by remember { mutableIntStateOf(0) }
    var showSpeedButton by remember(backupTick) { mutableStateOf(vidmaxPrefs.getBoolean("show_speed_button", true)) }
    var showLoopButton by remember(backupTick) { mutableStateOf(vidmaxPrefs.getBoolean("show_loop_button", true)) }
    var showZoomButtons by remember(backupTick) { mutableStateOf(vidmaxPrefs.getBoolean("show_zoom_buttons", true)) }
    var showExtraButtons by remember(backupTick) { mutableStateOf(vidmaxPrefs.getBoolean("show_extra_buttons", true)) }
    var updateNotifications by remember { mutableStateOf(appPrefs.getBoolean("update_notifications", true)) }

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
    var doubleTapSeekSeconds by remember(backupTick) { mutableIntStateOf(vidmaxPrefs.getInt("double_tap_seek_seconds", 10)) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateChecker.CheckResult?>(null) }
    val scope = rememberCoroutineScope()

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

    // Font changer state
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

    // Backup & Restore (SAF)
    var isBackingUp by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null || isBackingUp) return@rememberLauncherForActivityResult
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
            Toast.makeText(context, if (ok) exportOkMsg else exportFailMsg, Toast.LENGTH_SHORT).show()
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

    // Search blobs
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val appearanceBlob = listOf(
        stringResource(R.string.sett_header_appearance),
        stringResource(R.string.theme_color_theme),
        stringResource(R.string.sett_amoled_title),
        stringResource(R.string.sett_amoled_sub),
        stringResource(R.string.theme_dynamic),
        AppTheme.entries.joinToString(" ") { it.displayName },
        stringResource(R.string.sett_ui_style_title),
        stringResource(R.string.sett_ui_style_glass),
        stringResource(R.string.sett_ui_style_normal),
        stringResource(R.string.language_title),
        stringResource(R.string.sett_add_font),
        "theme color amoled oled dynamic font dark light system glass liquid normal blur interface style"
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
        stringResource(R.string.perm_media_title),
        stringResource(R.string.perm_notif_title),
        "storage files access permissions notifications"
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

    // Dynamic home category subtitles
    val liveAppearanceSummary = buildString {
        append(
            if (currentTheme == AppTheme.Dynamic) stringResource(R.string.theme_dynamic)
            else currentTheme.displayName
        )
        append(" · ")
        append(darkModeDisplayName(darkMode))
        if (isCurrentlyDark && amoledMode) {
            append(" · AMOLED")
        }
        if (deviceSupportsGlass) {
            append(" · ")
            append(
                if (glassEffectEnabled) stringResource(R.string.sett_ui_style_glass)
                else stringResource(R.string.sett_ui_style_normal)
            )
        }
    }
    val liveAudioSummary = buildString {
        val parts = mutableListOf<String>()
        if (audioBoost) parts.add(stringResource(R.string.sett_summary_boost_on))
        if (skipSilence) parts.add(stringResource(R.string.sett_summary_skip_silence_on))
        if (parts.isEmpty()) append(stringResource(R.string.sett_nav_audio_sub))
        else append(parts.joinToString(" · "))
    }

    // Page navigation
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
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    // Reset collapsed app bar when changing pages
    LaunchedEffect(safePage) {
        scrollBehavior.state.heightOffset = 0f
        scrollBehavior.state.contentOffset = 0f
    }

    val colors = MaterialTheme.colorScheme
    val topBarColors = TopAppBarDefaults.topAppBarColors(
        containerColor = colors.background,
        scrolledContainerColor = colors.surfaceContainerLow,
        titleContentColor = colors.onBackground,
    )

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .imePadding(),
        containerColor = colors.background,
        topBar = {
            if (safePage == "home") {
                LargeTopAppBar(
                    title = {
                        Text(
                            text = pageTitle,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        FilledTonalIconButton(
                            onClick = onBack,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colors.surfaceContainerHigh,
                                contentColor = colors.onSurface
                            ),
                            modifier = Modifier.padding(start = 8.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_arrow_left),
                                contentDescription = stringResource(R.string.sett_cd_back),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    colors = topBarColors,
                    scrollBehavior = scrollBehavior
                )
            } else {
                MediumTopAppBar(
                    title = {
                        Text(
                            text = pageTitle,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        FilledTonalIconButton(
                            onClick = { currentPage = "home" },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colors.surfaceContainerHigh,
                                contentColor = colors.onSurface
                            ),
                            modifier = Modifier.padding(start = 8.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_arrow_left),
                                contentDescription = stringResource(R.string.sett_cd_back),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    colors = topBarColors,
                    scrollBehavior = scrollBehavior
                )
            }
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = safePage,
            transitionSpec = {
                val enteringSub = targetState != "home" && initialState == "home"
                val exitingToHome = targetState == "home" && initialState != "home"
                when {
                    enteringSub -> VidMaxMotion.coverSlide(forward = true)
                    exitingToHome -> VidMaxMotion.coverSlide(forward = false)
                    else -> VidMaxMotion.scaleFade()
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            label = "settingsPageTransition"
        ) { page ->
            when (page) {
                "home" -> SettingsPage {
                    item {
                        VidMaxSearchBar(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            placeholder = stringResource(R.string.sett_search_hint),
                        )
                    }
                    if (searchQuery.isBlank()) {
                        item { SettingsSectionHeader(stringResource(R.string.sett_nav_group_look)) }
                        item {
                            SettingsGroupCard {
                                SettingsNavRow(
                                    title = stringResource(R.string.sett_header_appearance),
                                    subtitle = liveAppearanceSummary,
                                    iconRes = iconForPage("appearance"),
                                    categoryKey = "appearance",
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
                                    categoryKey = "playback",
                                    onClick = { currentPage = "playback" }
                                )
                                SettingsNavRow(
                                    title = stringResource(R.string.sett_header_gestures),
                                    subtitle = stringResource(R.string.sett_nav_gestures_sub),
                                    iconRes = iconForPage("gestures"),
                                    categoryKey = "gestures",
                                    onClick = { currentPage = "gestures" }
                                )
                                SettingsNavRow(
                                    title = stringResource(R.string.sett_header_audio),
                                    subtitle = liveAudioSummary,
                                    iconRes = iconForPage("audio"),
                                    categoryKey = "audio",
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
                                    categoryKey = "library",
                                    onClick = { currentPage = "library" }
                                )
                                SettingsNavRow(
                                    title = stringResource(R.string.sett_page_storage_backup),
                                    subtitle = stringResource(R.string.sett_nav_storage_sub),
                                    iconRes = iconForPage("storage"),
                                    categoryKey = "storage",
                                    onClick = { currentPage = "storage" }
                                )
                            }
                        }
                        item { SettingsSectionHeader(stringResource(R.string.sett_nav_group_app)) }
                        item {
                            SettingsGroupCard {
                                SettingsNavRow(
                                    title = stringResource(R.string.sett_header_updates),
                                    subtitle = installedVersion,
                                    iconRes = iconForPage("updates"),
                                    categoryKey = "updates",
                                    onClick = { currentPage = "updates" }
                                )
                                SettingsNavRow(
                                    title = stringResource(R.string.sett_page_about),
                                    subtitle = stringResource(R.string.sett_nav_about_sub),
                                    iconRes = iconForPage("about"),
                                    categoryKey = "about",
                                    onClick = { currentPage = "about" }
                                )
                            }
                        }
                    } else if (matchedHits.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = colors.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 36.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(colors.surfaceContainerHigh),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_search),
                                            contentDescription = null,
                                            tint = colors.onSurfaceVariant,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = stringResource(R.string.sett_search_no_results),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = stringResource(R.string.sett_search_no_results_sub),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(top = 6.dp)
                                    )
                                    Spacer(modifier = Modifier.height(20.dp))
                                    OutlinedButton(
                                        onClick = { searchQuery = "" },
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, colors.outlineVariant)
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_x),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.comp_search_clear))
                                    }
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
                                matchedHits.forEach { hit ->
                                    SettingsNavRow(
                                        title = hit.title,
                                        subtitle = hit.subtitle,
                                        iconRes = iconForPage(hit.page),
                                        categoryKey = hit.page,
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
                        val availableThemes = remember {
                            AppTheme.entries.filter {
                                !it.isDynamic || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                            }
                        }
                        val initialThemeIndex = remember {
                            availableThemes.indexOf(currentTheme).coerceAtLeast(0)
                        }
                        val themeListState = rememberLazyListState(
                            initialFirstVisibleItemIndex = (initialThemeIndex - 1).coerceAtLeast(0)
                        )
                        val activeThemeName = if (currentTheme == AppTheme.Dynamic) {
                            stringResource(R.string.theme_dynamic)
                        } else {
                            currentTheme.displayName
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.theme_color_theme),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurfaceVariant
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = colors.primaryContainer.copy(alpha = 0.65f)
                                ) {
                                    Text(
                                        text = activeThemeName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            LazyRow(
                                state = themeListState,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(vertical = 4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(availableThemes, key = { it.name }) { theme ->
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
                                categoryKey = "appearance",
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
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_amoled_title),
                                subtitle = stringResource(R.string.sett_amoled_sub),
                                iconRes = R.drawable.ic_tabler_moon,
                                categoryKey = "appearance",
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
                                categoryKey = "appearance",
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
                                categoryKey = "playback",
                                checked = resumePlayback,
                                onCheckedChange = { viewModel.setResumePlayback(it) }
                            )
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_autorotate_title),
                                subtitle = stringResource(R.string.sett_autorotate_sub),
                                iconRes = R.drawable.ic_tabler_device_mobile_rotated,
                                categoryKey = "playback",
                                checked = autoRotate,
                                onCheckedChange = { viewModel.setAutoRotate(it) }
                            )
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_minimalist_title),
                                subtitle = stringResource(R.string.sett_minimalist_sub),
                                iconRes = R.drawable.ic_tabler_minimize,
                                categoryKey = "playback",
                                checked = minimalistPlayer,
                                onCheckedChange = { viewModel.setMinimalistPlayer(it) }
                            )
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_bgplay_title),
                                subtitle = stringResource(R.string.sett_bgplay_sub),
                                iconRes = R.drawable.ic_tabler_player_play,
                                categoryKey = "playback",
                                checked = bgPlayEnabled,
                                onCheckedChange = { on ->
                                    bgPlayEnabled = on
                                    vidmaxPrefs.edit().putBoolean("bg_play_enabled", on).apply()
                                }
                            )
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_autohide_title),
                                subtitle = stringResource(R.string.sett_autohide_sub),
                                iconRes = R.drawable.ic_tabler_dots_vertical,
                                categoryKey = "playback",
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
                                categoryKey = "playback",
                                selected = currentEngine == PlayerEngine.EXO,
                                onClick = { viewModel.setPlayerEngine(PlayerEngine.EXO) }
                            )
                            SettingsRadioRow(
                                title = stringResource(R.string.sett_engine_mpv_title),
                                subtitle = stringResource(R.string.sett_engine_mpv_sub),
                                iconRes = R.drawable.ic_tabler_cpu,
                                categoryKey = "playback",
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
                                categoryKey = "playback",
                                checked = showSpeedButton,
                                onCheckedChange = { on ->
                                    showSpeedButton = on
                                    vidmaxPrefs.edit().putBoolean("show_speed_button", on).apply()
                                }
                            )
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_loop_title),
                                subtitle = stringResource(R.string.sett_loop_sub),
                                iconRes = R.drawable.ic_tabler_repeat,
                                categoryKey = "playback",
                                checked = showLoopButton,
                                onCheckedChange = { on ->
                                    showLoopButton = on
                                    vidmaxPrefs.edit().putBoolean("show_loop_button", on).apply()
                                }
                            )
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_zoom_title),
                                subtitle = stringResource(R.string.sett_zoom_sub),
                                iconRes = R.drawable.ic_tabler_aspect_ratio,
                                categoryKey = "playback",
                                checked = showZoomButtons,
                                onCheckedChange = { on ->
                                    showZoomButtons = on
                                    vidmaxPrefs.edit().putBoolean("show_zoom_buttons", on).apply()
                                }
                            )
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_extra_title),
                                subtitle = stringResource(R.string.sett_extra_sub),
                                iconRes = R.drawable.ic_tabler_apps,
                                categoryKey = "playback",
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
                                categoryKey = "gestures",
                                checked = brightnessGesture,
                                onCheckedChange = { on ->
                                    brightnessGesture = on
                                    vidmaxPrefs.edit().putBoolean("gesture_brightness_enabled", on).apply()
                                }
                            )
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_gesture_volume_title),
                                subtitle = stringResource(R.string.sett_gesture_volume_sub),
                                iconRes = R.drawable.ic_tabler_volume,
                                categoryKey = "gestures",
                                checked = volumeGesture,
                                onCheckedChange = { on ->
                                    volumeGesture = on
                                    vidmaxPrefs.edit().putBoolean("gesture_volume_enabled", on).apply()
                                }
                            )
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_pinch_title),
                                subtitle = stringResource(R.string.sett_pinch_sub),
                                iconRes = R.drawable.ic_tabler_zoom_in,
                                categoryKey = "gestures",
                                checked = pinchZoomEnabled,
                                onCheckedChange = { on ->
                                    pinchZoomEnabled = on
                                    vidmaxPrefs.edit().putBoolean("pinch_zoom_enabled", on).apply()
                                }
                            )
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_hseek_title),
                                subtitle = stringResource(R.string.sett_hseek_sub),
                                iconRes = R.drawable.ic_tabler_player_skip_forward,
                                categoryKey = "gestures",
                                checked = horizontalSeekGesture,
                                onCheckedChange = { on ->
                                    horizontalSeekGesture = on
                                    vidmaxPrefs.edit().putBoolean("gesture_horizontal_seek_enabled", on).apply()
                                }
                            )
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_dtap_indicator_title),
                                subtitle = stringResource(R.string.sett_dtap_indicator_sub),
                                iconRes = R.drawable.ic_tabler_aspect_ratio,
                                categoryKey = "gestures",
                                checked = showDoubleTapIndicator,
                                onCheckedChange = { on ->
                                    showDoubleTapIndicator = on
                                    vidmaxPrefs.edit().putBoolean("show_double_tap_indicator", on).apply()
                                }
                            )
                            SettingsGroupSegmented(
                                title = stringResource(R.string.sett_dtap_seek_title),
                                subtitle = stringResource(R.string.sett_dtap_seek_sub),
                                iconRes = R.drawable.ic_tabler_hand_click,
                                categoryKey = "gestures",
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
                                categoryKey = "audio",
                                checked = audioBoost,
                                onCheckedChange = { viewModel.setAudioBoost(it) }
                            )
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_skipsilence_title),
                                subtitle = stringResource(R.string.sett_skipsilence_sub),
                                iconRes = R.drawable.ic_tabler_music,
                                categoryKey = "audio",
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
                                categoryKey = "library",
                                checked = musicPlayerEnabled,
                                onCheckedChange = { viewModel.setMusicPlayerEnabled(it) }
                            )
                            SettingsGroupToggle(
                                title = stringResource(R.string.sett_local_title),
                                subtitle = stringResource(R.string.sett_local_sub),
                                iconRes = R.drawable.ic_tabler_folder,
                                categoryKey = "library",
                                checked = localMode,
                                onCheckedChange = { viewModel.setLocalMode(it) }
                            )
                        }
                    }
                }

                "storage" -> SettingsPage {
                    item { SettingsSectionHeader(stringResource(R.string.onboarding_section_permissions)) }
                    item {
                        SettingsGroupCard {
                            SettingsGroupItem(
                                title = stringResource(R.string.perm_media_title),
                                subtitle = stringResource(R.string.perm_media_desc),
                                iconRes = R.drawable.ic_tabler_movie,
                                categoryKey = "storage",
                                trailing = { PermissionStatusPill(granted = hasMediaAccess) },
                                onClick = { StorageAccess.openAppDetailsSettings(context) }
                            )
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                SettingsGroupItem(
                                    title = stringResource(R.string.sett_storage_all_title),
                                    subtitle = if (hasFullAccess) {
                                        stringResource(R.string.sett_storage_enabled_sub)
                                    } else {
                                        stringResource(R.string.sett_storage_allow_sub)
                                    },
                                    iconRes = R.drawable.ic_tabler_folder_open,
                                    categoryKey = "storage",
                                    trailing = { PermissionStatusPill(granted = hasFullAccess) },
                                    onClick = {
                                        if (!hasFullAccess) {
                                            StorageAccess.openAllFilesAccessSettings(context)
                                        } else {
                                            permTick++
                                            Toast.makeText(
                                                context,
                                                StorageAccess.statusText(context),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                SettingsGroupItem(
                                    title = stringResource(R.string.perm_notif_title),
                                    subtitle = stringResource(R.string.perm_notif_desc),
                                    iconRes = R.drawable.ic_tabler_bell,
                                    categoryKey = "storage",
                                    trailing = { PermissionStatusPill(granted = hasNotifAccess) },
                                    onClick = {
                                        if (hasNotifAccess) {
                                            StorageAccess.openNotificationSettings(context)
                                        } else {
                                            val requestedBefore = vidmaxPrefs.getBoolean("notif_perm_requested", false)
                                            val canAsk = settingsActivity?.let {
                                                ActivityCompat.shouldShowRequestPermissionRationale(
                                                    it, Manifest.permission.POST_NOTIFICATIONS
                                                )
                                            } ?: true
                                            if (requestedBefore && !canAsk) {
                                                StorageAccess.openNotificationSettings(context)
                                            } else {
                                                vidmaxPrefs.edit().putBoolean("notif_perm_requested", true).apply()
                                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                        }
                                    }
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
                                categoryKey = "storage",
                                trailing = { SettingsChevron() },
                                enabled = !isBackingUp,
                                onClick = { exportLauncher.launch("VidMax-settings-backup.json") }
                            )
                            SettingsGroupItem(
                                title = stringResource(R.string.sett_import_title),
                                subtitle = stringResource(R.string.sett_import_sub),
                                iconRes = R.drawable.ic_tabler_folder_open,
                                categoryKey = "storage",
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
                                categoryKey = "updates",
                                checked = updateNotifications,
                                onCheckedChange = { on ->
                                    updateNotifications = on
                                    appPrefs.edit().putBoolean("update_notifications", on).apply()
                                }
                            )
                            SettingsGroupItem(
                                title = stringResource(R.string.sett_check_updates_title),
                                subtitle = if (isCheckingUpdate) {
                                    stringResource(R.string.sett_checking_updates)
                                } else {
                                    installedVersion
                                },
                                iconRes = R.drawable.ic_tabler_brand_github,
                                categoryKey = "updates",
                                trailing = {
                                    if (isCheckingUpdate) {
                                        LoadingIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = colors.primary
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
                        // Clean Material 3 App Identity Hero Card
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = colors.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.app_logo),
                                    contentDescription = "VidMax logo",
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "VidMax",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.onSurface
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.primaryContainer)
                                            .padding(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = "v${BuildConfig.VERSION_NAME}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.onPrimaryContainer
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.secondaryContainer)
                                            .padding(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = "MIT License",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.onSecondaryContainer
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.sett_about_license),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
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
                    color = colors.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteCustomFont(fontId)
                    pendingDeleteFont = null
                }) {
                    Text(
                        text = stringResource(R.string.sett_remove_font_confirm),
                        color = colors.error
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

// ── Page scaffold ─────────────────────────────────────────────────────────────

@Composable
private fun SettingsPage(
    content: LazyListScope.() -> Unit
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1100.dp)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

// ── Permission Status Pill ────────────────────────────────────────────────────

@Composable
private fun PermissionStatusPill(granted: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (granted) colors.primary.copy(alpha = 0.16f) else colors.errorContainer)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = stringResource(
                if (granted) R.string.perm_badge_granted else R.string.perm_badge_off
            ),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (granted) colors.primary else colors.onErrorContainer
        )
    }
}

// ── Luxury Miniature Theme Preview Card ──────────────────────────────────────

@Composable
private fun AppThemePreviewItem(
    theme: AppTheme,
    isSelected: Boolean,
    isDark: Boolean,
    isAmoled: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val previewScheme = remember(theme, isDark, isAmoled, context) {
        val base = when {
            theme.isDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            isDark -> theme.getDarkColorScheme()
            else -> theme.getLightColorScheme()
        }
        if (isDark && isAmoled) base.withAmoledHierarchy() else base
    }
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) colors.primary else colors.outlineVariant.copy(alpha = 0.45f),
        animationSpec = VidMaxMotion.ColorGlideSpec,
        label = "themePreviewBorder"
    )
    val cardBgColor by animateColorAsState(
        targetValue = if (isSelected) colors.primaryContainer.copy(alpha = 0.28f) else colors.surfaceContainerLow,
        animationSpec = VidMaxMotion.ColorGlideSpec,
        label = "themePreviewCardBg"
    )
    val interactionSource = remember { MutableInteractionSource() }
    val label = if (theme == AppTheme.Dynamic) {
        stringResource(R.string.theme_dynamic)
    } else {
        theme.displayName
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(92.dp)
            .vidmaxPressScale(
                interactionSource = interactionSource,
                pressedScale = 0.96f,
                pressedAlpha = 0.92f
            )
            .clip(RoundedCornerShape(22.dp))
            .background(cardBgColor)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(22.dp)
            )
            .selectable(
                selected = isSelected,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(previewScheme.background)
                .border(
                    width = 0.75.dp,
                    color = previewScheme.outlineVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Miniature top bar with active check badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.58f)
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(previewScheme.surfaceContainerHigh)
                    )
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(previewScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check),
                                contentDescription = null,
                                tint = previewScheme.onPrimary,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(previewScheme.tertiary)
                        )
                    }
                }

                // Hero accent card with play/accent pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(previewScheme.primaryContainer)
                        .border(
                            width = 0.5.dp,
                            color = previewScheme.primary.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.72f)
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(previewScheme.onPrimaryContainer.copy(alpha = 0.35f))
                        )
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .height(12.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(previewScheme.primary, previewScheme.secondary)
                                    )
                                )
                        )
                    }
                }

                // Bottom nav bar + crisp primary / secondary / tertiary dots
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(previewScheme.surfaceContainer)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(previewScheme.primary)
                        )
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(previewScheme.secondary)
                        )
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(previewScheme.tertiary)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) colors.primary else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 2.dp)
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
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(104.dp)
            .vidmaxPressScale(interactionSource = interactionSource, pressedScale = 0.96f)
            .clip(RoundedCornerShape(18.dp))
            .selectable(
                selected = isSelected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.surfaceContainer
                )
                .border(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(18.dp)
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
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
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
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(18.dp)
                )
                .vidmaxBounceClickable(enabled = !isBusy, role = Role.Button, pressedScale = 0.96f, onClick = onClick),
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
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
        )
    }
}

// ── M3 Expressive Segmented Grouped Cards (24.dp outer, 6.dp inner, 2.dp gap) ─

@Composable
private fun SettingsGroupCard(
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp)),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        content()
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    iconRes: Int,
    categoryKey: String = "default",
    highlightTerms: List<String> = emptyList(),
    onClick: () -> Unit
) {
    SettingsGroupItem(
        title = title,
        subtitle = subtitle,
        iconRes = iconRes,
        categoryKey = categoryKey,
        trailing = { SettingsChevron() },
        highlightTerms = highlightTerms,
        onClick = onClick
    )
}

@Composable
private fun SettingsIcon(iconRes: Int, categoryKey: String = "default") {
    val (bg, fg) = iconBadgeColors(categoryKey)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(21.dp),
            tint = fg
        )
    }
}

@Composable
private fun SettingsChevron() {
    Icon(
        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_chevron_right),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp)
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
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = subtitleText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 17.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun SettingsGroupToggle(
    title: String,
    subtitle: String,
    iconRes: Int,
    categoryKey: String = "default",
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .vidmaxPressScale(
                interactionSource = interactionSource,
                pressedScale = 0.985f,
                pressedAlpha = 0.93f,
                enabled = enabled
            )
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .toggleable(
                value = checked,
                enabled = enabled,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIcon(iconRes, categoryKey)
        Spacer(modifier = Modifier.width(16.dp))
        SettingsRowText(title, subtitle, Modifier.weight(1f))
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            thumbContent = if (checked) {
                {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check),
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize)
                    )
                }
            } else null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedIconColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        )
    }
}

@Composable
private fun SettingsGroupItem(
    title: String,
    subtitle: String,
    iconRes: Int,
    categoryKey: String = "default",
    trailing: @Composable () -> Unit,
    enabled: Boolean = true,
    highlightTerms: List<String> = emptyList(),
    onClick: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(
                if (onClick != null && enabled) {
                    Modifier.vidmaxPressScale(
                        interactionSource = interactionSource,
                        pressedScale = 0.985f,
                        pressedAlpha = 0.93f
                    )
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .then(
                if (onClick != null && enabled) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIcon(iconRes, categoryKey)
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
    categoryKey: String = "default",
    selected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .vidmaxPressScale(
                interactionSource = interactionSource,
                pressedScale = 0.985f,
                pressedAlpha = 0.93f
            )
            .clip(RoundedCornerShape(6.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                else MaterialTheme.colorScheme.surfaceContainer
            )
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIcon(iconRes, categoryKey)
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
    categoryKey: String = "default",
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    optionEnabled: (Int) -> Boolean = { true }
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingsIcon(iconRes, categoryKey)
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
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            val isSelected = index == selectedIndex
            val isOptionEnabled = optionEnabled(index)
            SegmentedButton(
                selected = isSelected,
                onClick = { onSelect(index) },
                enabled = isOptionEnabled,
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size)
            ) {
                Text(
                    text = option,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
    context: Context,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                context.startActivity(intent)
            }
        },
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ── Section header ────────────────────────────────────────────────────────────

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 2.dp)
    )
}
