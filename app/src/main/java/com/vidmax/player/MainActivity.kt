package com.vidmax.player

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.vidmax.player.ui.permission.OnboardingSetupScreen
import com.vidmax.player.ui.player.PlayerActivity
import com.vidmax.player.ui.screen.MainScreen
import com.vidmax.player.ui.theme.AppFonts
import com.vidmax.player.ui.theme.VidMaxMotion
import com.vidmax.player.ui.theme.VidMaxTheme
import com.vidmax.player.utils.StorageAccess
import com.vidmax.player.viewmodel.DarkMode
import com.vidmax.player.viewmodel.LibraryViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

  private val libraryViewModel: LibraryViewModel by viewModels()
  private lateinit var permissionLauncher: ActivityResultLauncher<Array<String>>

  override fun onCreate(savedInstanceState: Bundle?) {
    // System splash (core-splashscreen): logo shows instantly on cold start
    // and postSplashScreenTheme switches to Theme.VidMax.NoActionBar automatically.
    installSplashScreen()

    enableEdgeToEdge()

    super.onCreate(savedInstanceState)

    permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
          val granted = checkStoragePermissions()
          libraryViewModel.setPermissionGranted(granted)
        }

    val hasPermission: Boolean = checkStoragePermissions()
    libraryViewModel.setPermissionGranted(hasPermission)

    setContent {
      val currentTheme by libraryViewModel.appTheme.collectAsState()
      val permission by libraryViewModel.hasPermission.collectAsState()

      val darkMode by libraryViewModel.darkMode.collectAsState()
      val amoledMode by libraryViewModel.amoledMode.collectAsState()
      val glassEffectEnabled by libraryViewModel.glassEffectEnabled.collectAsState()

      val appFontId by libraryViewModel.appFontId.collectAsState()
      val appFontFamily = remember(appFontId) {
        AppFonts.resolveFontFamily(this@MainActivity, appFontId)
      }

      val isSystemDark = isSystemInDarkTheme()
      val useDarkTheme = when (darkMode) {
        DarkMode.Dark -> true
        DarkMode.Light -> false
        DarkMode.System -> isSystemDark
      }

      LaunchedEffect(useDarkTheme) {
        val transparent = android.graphics.Color.TRANSPARENT
        val barStyle = if (useDarkTheme) {
          SystemBarStyle.dark(transparent)
        } else {
          SystemBarStyle.light(transparent, transparent)
        }
        enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle
        )
      }

      VidMaxTheme(
          appTheme = currentTheme,
          useDarkTheme = useDarkTheme,
          amoledMode = amoledMode,
          useGlassEffect = glassEffectEnabled,
          appFontFamily = appFontFamily
      ) {
        val vidmaxPrefs = remember { getSharedPreferences("vidmax_settings", MODE_PRIVATE) }
        // First-launch onboarding: shown until completed AND required media permissions are granted.
        // Reappears if media access is later revoked.
        var onboardingCompleted by remember {
          mutableStateOf(vidmaxPrefs.getBoolean("onboarding_completed", false))
        }

        AnimatedContent(
            targetState = permission && onboardingCompleted,
            transitionSpec = { VidMaxMotion.coverSlide(forward = targetState) },
            label = "onboardingToMain"
        ) { showMain ->
          if (showMain) {
            MainScreen(
                viewModel = libraryViewModel,
                onVideoClick = { videos, index ->
                  if (videos.isNotEmpty()) {
                    val safeIndex = index.coerceIn(0, videos.size - 1)
                    val paths = videos.mapNotNull { it.path.takeIf { p -> p.isNotEmpty() } }
                    if (paths.isNotEmpty()) {
                      val clickedPath = videos[safeIndex].path
                      val resolvedIndex = paths.indexOf(clickedPath).takeIf { it >= 0 } ?: 0
                      libraryViewModel.setRecentlyPlayedVideo(
                          videos[safeIndex].title, videos[safeIndex].path)
                      PlayerActivity.start(this@MainActivity, paths, resolvedIndex)
                    }
                  }
                })
          } else {
            OnboardingSetupScreen(
                viewModel = libraryViewModel,
                mediaGranted = permission,
                onRequestMediaPermission = { requestMediaAccessSmart() },
                onRequestAllFilesAccess = {
                  StorageAccess.openAllFilesAccessSettings(this@MainActivity)
                },
                onGetStarted = {
                  vidmaxPrefs.edit().putBoolean("onboarding_completed", true).apply()
                  onboardingCompleted = true
                }
            )
          }
        }
      }
    }
  }

  private fun checkStoragePermissions(): Boolean {
    return StorageAccess.hasMediaPermissions(this)
  }

  /**
   * Requests required media permissions smartly:
   * - On first request or when rationale can be shown, invokes the system dialog.
   * - If the user previously selected "Don't ask again" (no rationale shown on missing perms),
   *   opens VidMax's App Info settings page so the button never silently fails.
   */
  private fun requestMediaAccessSmart() {
    val prefs = getSharedPreferences("vidmax_settings", MODE_PRIVATE)
    val requiredPerms = StorageAccess.requiredMediaPermissions()
    val missingPerms = requiredPerms.filter {
      ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
    }
    if (missingPerms.isEmpty()) {
      libraryViewModel.setPermissionGranted(true)
      return
    }

    val requestedBefore = prefs.getBoolean("media_perm_requested", false)
    val canShowRationale = missingPerms.any {
      ActivityCompat.shouldShowRequestPermissionRationale(this, it)
    }

    if (requestedBefore && !canShowRationale) {
      StorageAccess.openAppDetailsSettings(this)
    } else {
      prefs.edit().putBoolean("media_perm_requested", true).apply()
      permissionLauncher.launch(requiredPerms)
    }
  }

  override fun onResume() {
    super.onResume()
    // Sync real permission state both ways so a revoked grant returns the user to onboarding.
    libraryViewModel.setPermissionGranted(checkStoragePermissions())
  }
}
