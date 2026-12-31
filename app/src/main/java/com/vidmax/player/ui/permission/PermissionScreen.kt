@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.vidmax.player.ui.permission

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.vidmax.player.R
import com.vidmax.player.ui.components.LanguageSelectionDialog
import com.vidmax.player.ui.components.darkModeDisplayName
import com.vidmax.player.ui.components.fontDisplayName
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.graphicsLayer
import com.vidmax.player.ui.theme.AppFonts
import com.vidmax.player.ui.theme.AppTheme
import com.vidmax.player.ui.theme.JoyrideBlue
import com.vidmax.player.ui.theme.JoyrideBlueLight
import com.vidmax.player.ui.theme.JoyrideDarkBg
import com.vidmax.player.ui.theme.JoyrideDarkPanel
import com.vidmax.player.ui.theme.JoyrideLightBg
import com.vidmax.player.ui.theme.JoyrideLightSurface
import com.vidmax.player.ui.theme.JoyrideMotion
import com.vidmax.player.ui.theme.joyrideBounceClickable
import com.vidmax.player.ui.theme.joyridePressScale
import com.vidmax.player.ui.theme.rememberJoyrideIdleRockAngle
import com.vidmax.player.utils.AppLocale
import com.vidmax.player.utils.StorageAccess
import com.vidmax.player.viewmodel.DarkMode
import com.vidmax.player.viewmodel.LibraryViewModel
import kotlinx.coroutines.delay

/**
 * Clean Material 3 Expressive welcome & permissions setup screen.
 *
 * Explains exactly why each permission is needed, shows live permission
 * statuses re-checked on every ON_RESUME, animates state transitions and
 * readiness progress, and lets users pick language, theme, and font in M3 sheets.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingSetupScreen(
    viewModel: LibraryViewModel,
    mediaGranted: Boolean,
    onRequestMediaPermission: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onGetStarted: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context as? ComponentActivity }
    val prefs = remember(context) { context.getSharedPreferences("vidmax_settings", Context.MODE_PRIVATE) }

    // Re-sync real permission states every time user returns from system dialogs/settings.
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    val videoGranted = remember(context, mediaGranted, resumeTick) {
        StorageAccess.hasVideoPermission(context)
    }
    val audioGranted = remember(context, mediaGranted, resumeTick) {
        StorageAccess.hasAudioPermission(context)
    }
    val allMediaGranted = mediaGranted || (videoGranted && audioGranted)

    val needsFullAccess = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    val hasFullAccess = remember(context, resumeTick) {
        StorageAccess.hasFullStorageAccess(context)
    }

    val needsNotifPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    var notifGranted by remember(context, resumeTick) {
        mutableStateOf(StorageAccess.hasNotificationPermission(context))
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted || StorageAccess.hasNotificationPermission(context)
    }

    val mediaRequestedBefore = remember(resumeTick) {
        prefs.getBoolean("media_perm_requested", false)
    }
    val mediaPermanentlyDenied = remember(activity, allMediaGranted, mediaRequestedBefore, resumeTick) {
        if (allMediaGranted || !mediaRequestedBefore || activity == null) {
            false
        } else {
            val perms = StorageAccess.requiredMediaPermissions()
            perms.none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
        }
    }

    val totalPermissionSteps = 1 + (if (needsFullAccess) 1 else 0) + (if (needsNotifPerm) 1 else 0)
    val grantedPermissionSteps =
        (if (allMediaGranted) 1 else 0) +
        (if (needsFullAccess && hasFullAccess) 1 else 0) +
        (if (needsNotifPerm && notifGranted) 1 else 0)
    val readinessProgress by animateFloatAsState(
        targetValue = if (totalPermissionSteps > 0) grantedPermissionSteps.toFloat() / totalPermissionSteps.toFloat() else 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow),
        label = "setupProgress"
    )

    // Staggered entrance animation flags
    var showHero by remember { mutableStateOf(false) }
    var showProgress by remember { mutableStateOf(false) }
    var showPermissions by remember { mutableStateOf(false) }
    var showPersonalize by remember { mutableStateOf(false) }
    var showBottomBar by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        showHero = true
        delay(80)
        showProgress = true
        delay(90)
        showPermissions = true
        delay(100)
        showPersonalize = true
        delay(90)
        showBottomBar = true
    }

    val appLocale by viewModel.appLocale.collectAsState()
    val currentFontId by viewModel.appFontId.collectAsState()
    val importedFonts by viewModel.importedFonts.collectAsState()
    val currentTheme by viewModel.appTheme.collectAsState()
    val darkMode by viewModel.darkMode.collectAsState()

    var showLanguageDialog by remember { mutableStateOf(false) }
    var showFontSheet by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }

    val isSystemDark = isSystemInDarkTheme()
    val isCurrentlyDark = when (darkMode) {
        DarkMode.Dark -> true
        DarkMode.Light -> false
        DarkMode.System -> isSystemDark
    }
    val themeSubtitle = buildString {
        append(
            if (currentTheme == AppTheme.Dynamic) stringResource(R.string.theme_dynamic)
            else stringResource(R.string.theme_joyride)
        )
        append(" · ")
        append(darkModeDisplayName(darkMode))
    }

    val colors = MaterialTheme.colorScheme
    val heroRockAngle by rememberJoyrideIdleRockAngle(enabled = true)

    // Joyride WelcomeView breathing radial glow (1600ms reverse)
    val infiniteTransition = rememberInfiniteTransition(label = "welcomeHalo")
    val haloScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(JoyrideMotion.GLOW_PULSE_MS, easing = JoyrideMotion.SmoothstepEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloScale"
    )
    val haloAlpha by infiniteTransition.animateFloat(
        initialValue = 0.20f,
        targetValue = 0.44f,
        animationSpec = infiniteRepeatable(
            animation = tween(JoyrideMotion.GLOW_PULSE_MS, easing = JoyrideMotion.SmoothstepEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloAlpha"
    )
    val haloColors = remember(currentTheme, colors.primary, haloAlpha) {
        if (currentTheme == AppTheme.Joyride) {
            JoyrideMotion.WashColors.map { it.copy(alpha = it.alpha * haloAlpha * 1.45f) } + Color.Transparent
        } else {
            listOf(colors.primary.copy(alpha = haloAlpha), Color.Transparent)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        colors.primaryContainer.copy(alpha = if (isCurrentlyDark) 0.26f else 0.34f),
                        colors.background,
                        colors.background
                    )
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Scrollable main content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 540.dp)
                        .padding(top = 20.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // ── Hero Branding ─────────────────────────────────────────
                    AnimatedVisibility(
                        visible = showHero,
                        enter = fadeIn(tween(JoyrideMotion.REVEAL_MS, easing = JoyrideMotion.GlideEasing)) +
                            scaleIn(initialScale = 0.88f, animationSpec = JoyrideMotion.OvershootReleaseFloatSpec) +
                            slideInVertically(initialOffsetY = { -it / 4 }, animationSpec = tween(JoyrideMotion.REVEAL_MS, easing = JoyrideMotion.GlideEasing))
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(124.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(120.dp)
                                        .graphicsLayer {
                                            scaleX = haloScale
                                            scaleY = haloScale
                                        }
                                        .clip(CircleShape)
                                        .background(Brush.radialGradient(colors = haloColors))
                                )
                                Surface(
                                    shape = RoundedCornerShape(28.dp),
                                    color = colors.surfaceContainerHigh,
                                    tonalElevation = 4.dp,
                                    shadowElevation = 8.dp,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .graphicsLayer { rotationZ = heroRockAngle }
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.app_logo),
                                        contentDescription = "VidMax logo",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(28.dp))
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.onboarding_title),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.onBackground,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.onboarding_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                lineHeight = 20.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // ── Readiness Progress Card ───────────────────────────────
                    AnimatedVisibility(
                        visible = showProgress,
                        enter = fadeIn(tween(JoyrideMotion.REVEAL_MS, easing = JoyrideMotion.GlideEasing)) +
                            slideInVertically(initialOffsetY = { it / 3 }, animationSpec = tween(JoyrideMotion.REVEAL_MS, easing = JoyrideMotion.GlideEasing))
                    ) {
                        val readyColor by animateColorAsState(
                            targetValue = if (allMediaGranted) colors.primaryContainer else colors.surfaceContainerHigh,
                            animationSpec = tween(350),
                            label = "readinessBg"
                        )
                        val readyContent by animateColorAsState(
                            targetValue = if (allMediaGranted) colors.onPrimaryContainer else colors.onSurface,
                            animationSpec = tween(350),
                            label = "readinessFg"
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = readyColor
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (grantedPermissionSteps == totalPermissionSteps) {
                                            stringResource(R.string.onboarding_all_ready)
                                        } else {
                                            stringResource(R.string.onboarding_progress_label)
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = readyContent
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.onboarding_progress_count,
                                            grantedPermissionSteps,
                                            totalPermissionSteps
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (allMediaGranted) colors.onPrimaryContainer else colors.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                LinearProgressIndicator(
                                    progress = { readinessProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape),
                                    color = colors.primary,
                                    trackColor = colors.onSurface.copy(alpha = 0.12f),
                                    strokeCap = StrokeCap.Round
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // ── Permissions Section ───────────────────────────────────
                    AnimatedVisibility(
                        visible = showPermissions,
                        enter = fadeIn(tween(420)) +
                            slideInVertically(initialOffsetY = { it / 4 }, animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OnboardingSectionLabel(
                                iconRes = R.drawable.ic_tabler_shield_lock,
                                title = stringResource(R.string.onboarding_section_permissions)
                            )

                            // 1. Media Library (Videos & Music) — Required
                            PermissionDetailCard(
                                iconRes = R.drawable.ic_tabler_movie,
                                title = stringResource(R.string.perm_media_title),
                                description = stringResource(R.string.perm_media_desc),
                                badgeText = if (allMediaGranted) {
                                    stringResource(R.string.perm_badge_granted)
                                } else {
                                    stringResource(R.string.perm_badge_required)
                                },
                                isGranted = allMediaGranted,
                                isRequired = true,
                                usePrimaryButton = true,
                                actionLabel = if (mediaPermanentlyDenied) {
                                    stringResource(R.string.perm_action_open_app_settings)
                                } else {
                                    stringResource(R.string.perm_media_action)
                                },
                                tags = buildList {
                                    add(
                                        PermissionPurposeTag(
                                            iconRes = R.drawable.ic_tabler_movie,
                                            label = stringResource(R.string.perm_tag_videos),
                                            granted = videoGranted
                                        )
                                    )
                                    add(
                                        PermissionPurposeTag(
                                            iconRes = R.drawable.ic_tabler_music,
                                            label = stringResource(R.string.perm_tag_music),
                                            granted = audioGranted
                                        )
                                    )
                                },
                                onAction = onRequestMediaPermission
                            )

                            // 2. All Files Access — Recommended (Android 11+)
                            if (needsFullAccess) {
                                PermissionDetailCard(
                                    iconRes = R.drawable.ic_tabler_folder_open,
                                    title = stringResource(R.string.perm_all_files_title),
                                    description = stringResource(R.string.perm_all_files_desc),
                                    badgeText = if (hasFullAccess) {
                                        stringResource(R.string.perm_badge_granted)
                                    } else {
                                        stringResource(R.string.perm_badge_recommended)
                                    },
                                    isGranted = hasFullAccess,
                                    isRequired = false,
                                    usePrimaryButton = false,
                                    actionLabel = stringResource(R.string.perm_all_files_action),
                                    tags = listOf(
                                        PermissionPurposeTag(
                                            iconRes = R.drawable.ic_tabler_folder,
                                            label = stringResource(R.string.perm_tag_file_ops),
                                            granted = hasFullAccess
                                        ),
                                        PermissionPurposeTag(
                                            iconRes = R.drawable.ic_tabler_subtitles,
                                            label = stringResource(R.string.perm_tag_subtitles),
                                            granted = hasFullAccess
                                        ),
                                        PermissionPurposeTag(
                                            iconRes = R.drawable.ic_tabler_lock,
                                            label = stringResource(R.string.perm_tag_vault_tools),
                                            granted = hasFullAccess
                                        )
                                    ),
                                    onAction = onRequestAllFilesAccess
                                )
                            }

                            // 3. Notifications — Optional (Android 13+)
                            if (needsNotifPerm) {
                                PermissionDetailCard(
                                    iconRes = R.drawable.ic_tabler_bell,
                                    title = stringResource(R.string.perm_notif_title),
                                    description = stringResource(R.string.perm_notif_desc),
                                    badgeText = if (notifGranted) {
                                        stringResource(R.string.perm_badge_granted)
                                    } else {
                                        stringResource(R.string.perm_badge_optional)
                                    },
                                    isGranted = notifGranted,
                                    isRequired = false,
                                    usePrimaryButton = false,
                                    actionLabel = stringResource(R.string.perm_notif_action),
                                    tags = listOf(
                                        PermissionPurposeTag(
                                            iconRes = R.drawable.ic_tabler_headphones,
                                            label = stringResource(R.string.perm_tag_media_controls),
                                            granted = notifGranted
                                        ),
                                        PermissionPurposeTag(
                                            iconRes = R.drawable.ic_tabler_download,
                                            label = stringResource(R.string.perm_tag_downloads),
                                            granted = notifGranted
                                        )
                                    ),
                                    onAction = {
                                        val requestedBefore = prefs.getBoolean("notif_perm_requested", false)
                                        val canAsk = activity?.let {
                                            ActivityCompat.shouldShowRequestPermissionRationale(
                                                it, Manifest.permission.POST_NOTIFICATIONS
                                            )
                                        } ?: true
                                        if (requestedBefore && !canAsk) {
                                            StorageAccess.openNotificationSettings(context)
                                        } else {
                                            prefs.edit().putBoolean("notif_perm_requested", true).apply()
                                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // ── Personalization Section (M3 Segmented Group) ──────────
                    AnimatedVisibility(
                        visible = showPersonalize,
                        enter = fadeIn(tween(420)) +
                            slideInVertically(initialOffsetY = { it / 4 }, animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OnboardingSectionLabel(
                                iconRes = R.drawable.ic_tabler_palette,
                                title = stringResource(R.string.onboarding_section_personalize)
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(24.dp)),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                PersonalizeGroupRow(
                                    iconRes = R.drawable.ic_tabler_language,
                                    title = stringResource(R.string.language_title),
                                    subtitle = AppLocale.displayNameFor(appLocale),
                                    onClick = { showLanguageDialog = true }
                                )
                                PersonalizeGroupRow(
                                    iconRes = R.drawable.ic_tabler_palette,
                                    title = stringResource(R.string.theme_title),
                                    subtitle = themeSubtitle,
                                    onClick = { showThemeSheet = true }
                                )
                                PersonalizeGroupRow(
                                    iconRes = R.drawable.ic_tabler_typography,
                                    title = stringResource(R.string.font_title),
                                    subtitle = fontDisplayName(currentFontId),
                                    onClick = { showFontSheet = true }
                                )
                            }
                        }
                    }
                }
            }

            // ── Sticky M3 Bottom Action Bar ───────────────────────────────────
            AnimatedVisibility(
                visible = showBottomBar,
                enter = fadeIn(tween(JoyrideMotion.REVEAL_MS, easing = JoyrideMotion.GlideEasing)) +
                    slideInVertically(initialOffsetY = { it / 2 }, animationSpec = tween(JoyrideMotion.REVEAL_MS, easing = JoyrideMotion.GlideEasing))
            ) {
                Surface(
                    color = colors.surfaceContainerLow,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val ctaInteraction = remember { MutableInteractionSource() }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Button(
                            onClick = {
                                if (allMediaGranted) onGetStarted() else onRequestMediaPermission()
                            },
                            interactionSource = ctaInteraction,
                            modifier = Modifier
                                .widthIn(max = 540.dp)
                                .fillMaxWidth()
                                .height(56.dp)
                                .joyridePressScale(
                                    interactionSource = ctaInteraction,
                                    pressedScale = 0.97f,
                                    pressedAlpha = 0.92f
                                ),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            AnimatedContent(
                                targetState = allMediaGranted,
                                transitionSpec = { JoyrideMotion.scaleFade() },
                                label = "ctaLabel"
                            ) { ready ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(
                                            if (ready) R.drawable.ic_tabler_check else R.drawable.ic_tabler_shield_lock
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = if (ready) {
                                            stringResource(R.string.onboarding_get_started)
                                        } else {
                                            stringResource(R.string.onboarding_grant_media_continue)
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        AnimatedVisibility(visible = !allMediaGranted) {
                            Text(
                                text = stringResource(R.string.onboarding_storage_required_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // ── Language Dialog ───────────────────────────────────────────────────────
    if (showLanguageDialog) {
        LanguageSelectionDialog(
            currentTag = appLocale,
            onSelect = { viewModel.setAppLocale(it) },
            onDismiss = { showLanguageDialog = false }
        )
    }

    // ── Font Picker Modal Bottom Sheet ────────────────────────────────────────
    if (showFontSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val systemDefaultLabel = stringResource(R.string.font_system_default)
        val options: List<Pair<String, String>> = buildList {
            add(AppFonts.SYSTEM_DEFAULT to systemDefaultLabel)
            AppFonts.builtInFonts.forEach { add(it.id to it.displayName) }
            importedFonts.forEach { add(it to AppFonts.displayNameFor(it)) }
        }
        ModalBottomSheet(
            onDismissRequest = { showFontSheet = false },
            sheetState = sheetState,
            containerColor = colors.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.font_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(options, key = { it.first }) { (id, name) ->
                        val isSelected = currentFontId == id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isSelected) colors.primaryContainer.copy(alpha = 0.55f)
                                    else colors.surfaceContainer
                                )
                                .joyrideBounceClickable(pressedScale = 0.98f) {
                                    viewModel.setAppFont(id)
                                    showFontSheet = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    viewModel.setAppFont(id)
                                    showFontSheet = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = colors.primary)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface
                                )
                                Text(
                                    text = "VidMax Aa Bb 123",
                                    fontFamily = AppFonts.resolveFontFamily(context, id),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // ── Theme Picker Modal Bottom Sheet (Joyride & Dynamic + Dark/Light/System) ─
    if (showThemeSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val modeOptions = listOf(DarkMode.Dark, DarkMode.Light, DarkMode.System)
        ModalBottomSheet(
            onDismissRequest = { showThemeSheet = false },
            sheetState = sheetState,
            containerColor = colors.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.theme_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface
                    )
                    TextButton(onClick = { showThemeSheet = false }) {
                        Text(text = stringResource(R.string.action_done), fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.theme_appearance),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    modeOptions.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = darkMode == mode,
                            onClick = { viewModel.setDarkMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = modeOptions.size)
                        ) {
                            Text(
                                text = darkModeDisplayName(mode),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.theme_color_theme),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                val dynamicColors = remember(supportsDynamic, isCurrentlyDark, context) {
                    if (supportsDynamic) {
                        if (isCurrentlyDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                    } else null
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    WelcomeThemeOptionCard(
                        title = stringResource(R.string.theme_joyride),
                        subtitle = stringResource(R.string.theme_joyride_sub),
                        canvasColor = if (isCurrentlyDark) JoyrideDarkBg else JoyrideLightBg,
                        panelColor = if (isCurrentlyDark) JoyrideDarkPanel else JoyrideLightSurface,
                        accentBrush = Brush.linearGradient(JoyrideMotion.WashColors.take(3)),
                        accentDot = if (isCurrentlyDark) JoyrideBlue else JoyrideBlueLight,
                        selected = currentTheme == AppTheme.Joyride,
                        enabled = true,
                        onClick = { viewModel.setAppTheme(AppTheme.Joyride) },
                        modifier = Modifier.weight(1f)
                    )
                    WelcomeThemeOptionCard(
                        title = stringResource(R.string.theme_dynamic),
                        subtitle = if (supportsDynamic) {
                            stringResource(R.string.theme_dynamic_sub)
                        } else {
                            stringResource(R.string.theme_dynamic_unsupported)
                        },
                        canvasColor = dynamicColors?.background ?: colors.surfaceContainerHighest,
                        panelColor = dynamicColors?.surfaceContainerHigh ?: colors.surfaceContainer,
                        accentBrush = Brush.linearGradient(
                            listOf(
                                dynamicColors?.primary ?: colors.outline,
                                dynamicColors?.secondary ?: colors.outlineVariant,
                                dynamicColors?.tertiary ?: colors.outline
                            )
                        ),
                        accentDot = dynamicColors?.primary ?: colors.outline,
                        selected = supportsDynamic && currentTheme == AppTheme.Dynamic,
                        enabled = supportsDynamic,
                        onClick = { if (supportsDynamic) viewModel.setAppTheme(AppTheme.Dynamic) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeThemeOptionCard(
    title: String,
    subtitle: String,
    canvasColor: Color,
    panelColor: Color,
    accentBrush: Brush,
    accentDot: Color,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.45f),
        animationSpec = JoyrideMotion.ColorGlideSpec,
        label = "welcomeThemeBorder"
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) colors.primaryContainer.copy(alpha = 0.35f) else colors.surfaceContainer)
            .border(width = if (selected) 2.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(22.dp))
            .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
            .joyrideBounceClickable(enabled = enabled, pressedScale = 0.97f, onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(canvasColor)
                .border(0.6.dp, colors.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .padding(10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(panelColor)
                    )
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(colors.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check),
                                contentDescription = null,
                                tint = colors.onPrimary,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(accentDot)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(accentBrush)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(panelColor)
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (selected) colors.primary else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class PermissionPurposeTag(
    val iconRes: Int,
    val label: String,
    val granted: Boolean
)

@Composable
private fun OnboardingSectionLabel(
    iconRes: Int,
    title: String
) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(iconRes),
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = colors.primary
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PermissionDetailCard(
    iconRes: Int,
    title: String,
    description: String,
    badgeText: String,
    isGranted: Boolean,
    isRequired: Boolean,
    usePrimaryButton: Boolean,
    actionLabel: String,
    tags: List<PermissionPurposeTag>,
    onAction: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val cardColor by animateColorAsState(
        targetValue = if (isGranted) {
            colors.primaryContainer.copy(alpha = 0.36f)
        } else {
            colors.surfaceContainer
        },
        animationSpec = tween(320),
        label = "permCardBg"
    )
    val iconContainerColor by animateColorAsState(
        targetValue = if (isGranted) colors.primary else colors.surfaceContainerHigh,
        animationSpec = tween(320),
        label = "permIconBg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isGranted) colors.onPrimary else colors.primary,
        animationSpec = tween(320),
        label = "permIconTint"
    )
    val badgeBg by animateColorAsState(
        targetValue = when {
            isGranted -> colors.primary.copy(alpha = 0.16f)
            isRequired -> colors.errorContainer.copy(alpha = 0.85f)
            else -> colors.secondaryContainer
        },
        animationSpec = tween(320),
        label = "permBadgeBg"
    )
    val badgeFg by animateColorAsState(
        targetValue = when {
            isGranted -> colors.primary
            isRequired -> colors.onErrorContainer
            else -> colors.onSecondaryContainer
        },
        animationSpec = tween(320),
        label = "permBadgeFg"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isGranted) 1.04f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "permIconScale"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isGranted) Modifier.border(
                    width = 1.dp,
                    color = colors.primary.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(24.dp)
                ) else Modifier
            ),
        shape = RoundedCornerShape(24.dp),
        color = cardColor
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .scale(iconScale)
                        .clip(RoundedCornerShape(14.dp))
                        .background(iconContainerColor),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = isGranted,
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                        label = "permIcon"
                    ) { granted ->
                        Icon(
                            imageVector = ImageVector.vectorResource(
                                if (granted) R.drawable.ic_tabler_circle_check else iconRes
                            ),
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(badgeBg)
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = badgeFg
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }
            }

            if (tags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tags.forEach { tag ->
                        val chipBg = if (tag.granted) {
                            colors.primary.copy(alpha = 0.14f)
                        } else {
                            colors.surfaceContainerHigh
                        }
                        val chipFg = if (tag.granted) colors.primary else colors.onSurfaceVariant
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(chipBg)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(
                                    if (tag.granted) R.drawable.ic_tabler_check else tag.iconRes
                                ),
                                contentDescription = null,
                                tint = chipFg,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = tag.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = chipFg
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = !isGranted) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    if (usePrimaryButton) {
                        Button(
                            onClick = onAction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onAction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonalizeGroupRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(colors.surfaceContainer)
            .joyrideBounceClickable(pressedScale = 0.985f, pressedAlpha = 0.93f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(colors.primaryContainer.copy(alpha = 0.72f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(iconRes),
                contentDescription = null,
                tint = colors.onPrimaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = colors.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_chevron_right),
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}
