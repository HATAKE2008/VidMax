package com.vidmax.player

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge // 🔥 Edge to Edge ইম্পোর্ট
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.vidmax.player.ui.permission.OnboardingSetupScreen
import com.vidmax.player.ui.player.PlayerActivity
import com.vidmax.player.ui.screen.MainScreen
import com.vidmax.player.ui.screen.SplashScreen
import com.vidmax.player.ui.theme.AppFonts
import com.vidmax.player.ui.theme.VidMaxTheme
import com.vidmax.player.utils.StorageAccess
import com.vidmax.player.viewmodel.DarkMode
import com.vidmax.player.viewmodel.LibraryViewModel
import dagger.hilt.android.AndroidEntryPoint // 🔥 এই ইমপোর্টটি যুক্ত করা হলো

@AndroidEntryPoint // 🔥 Hilt-কে কাজ করানোর জন্য এই লাইনটি অত্যন্ত জরুরি
class MainActivity : AppCompatActivity() {

  private val libraryViewModel: LibraryViewModel by viewModels()
  private lateinit var permissionLauncher: ActivityResultLauncher<Array<String>>

  override fun onCreate(savedInstanceState: Bundle?) {
    // 🔥 System splash (core-splashscreen): logo shows instantly on cold start
    // and postSplashScreenTheme switches to Theme.VidMax.NoActionBar automatically.
    installSplashScreen()

    enableEdgeToEdge()

    super.onCreate(savedInstanceState)

    permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            permissions ->
          val allGranted = permissions.entries.all { it.value }
          libraryViewModel.setPermissionGranted(allGranted)
        }

    val hasPermission: Boolean = checkStoragePermissions()
    libraryViewModel.setPermissionGranted(hasPermission)

    setContent {
      val currentTheme by libraryViewModel.appTheme.collectAsState()
      val permission by libraryViewModel.hasPermission.collectAsState()
      
      // 🔥 রিয়েল-টাইম ডার্ক মোড এবং অ্যামোলেড মোডের স্টেট
      val darkMode by libraryViewModel.darkMode.collectAsState()
      val amoledMode by libraryViewModel.amoledMode.collectAsState()
      val glassEffectEnabled by libraryViewModel.glassEffectEnabled.collectAsState()

      // Font changer — resolves the selected (built-in or imported) font family
      val appFontId by libraryViewModel.appFontId.collectAsState()
      val appFontFamily = remember(appFontId) {
        AppFonts.resolveFontFamily(this@MainActivity, appFontId)
      }

      // ডার্ক মোড লজিক ক্যালকুলেট করা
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

      // 🔥 রিয়েল-টাইম থিম ভ্যালু পাস করা হচ্ছে
      VidMaxTheme(
          appTheme = currentTheme,
          useDarkTheme = useDarkTheme,
          amoledMode = amoledMode,
          useGlassEffect = glassEffectEnabled,
          appFontFamily = appFontFamily
      ) {
        val vidmaxPrefs = remember { getSharedPreferences("vidmax_settings", MODE_PRIVATE) }
        val introEnabled = remember { vidmaxPrefs.getBoolean("show_startup_intro", true) }
        var showSplash by rememberSaveable { mutableStateOf(savedInstanceState == null && introEnabled) }
        // First-launch onboarding: shown until completed AND storage is granted.
        // Reappears if storage access is later revoked (real state, not a pref flag).
        var onboardingCompleted by remember {
          mutableStateOf(vidmaxPrefs.getBoolean("onboarding_completed", false))
        }

        if (showSplash) {
          SplashScreen(onSplashFinished = { showSplash = false })
        } else {
          // স্প্ল্যাশ শেষ হলে পারমিশন চেক করে মেইন অ্যাপে যাবে
          if (permission && onboardingCompleted) {
            MainScreen(
                viewModel = libraryViewModel,
                onVideoClick = { videos, index ->
                  if (videos.isNotEmpty()) {
                    val safeIndex = index.coerceIn(0, videos.size - 1)
                    val paths = videos.mapNotNull { it.path.takeIf { p -> p.isNotEmpty() } }
                    if (paths.isNotEmpty()) {
                      val clickedPath = videos[safeIndex].path
                      val resolvedIndex = paths.indexOf(clickedPath).takeIf { it >= 0 } ?: 0
                      libraryViewModel.setRecentlyPlayedVideo(videos[safeIndex].title, videos[safeIndex].path)
                      PlayerActivity.start(this@MainActivity, paths, resolvedIndex)
                    }
                  }
                })
          } else {
            // Setup screen: direct system flows, no intermediate "Allow Now" dialog.
            OnboardingSetupScreen(
                viewModel = libraryViewModel,
                mediaGranted = permission,
                onStorageAction = { requestStorageAccessDirect() },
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
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) ==
          PackageManager.PERMISSION_GRANTED &&
          ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) ==
              PackageManager.PERMISSION_GRANTED
    } else {
      ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) ==
          PackageManager.PERMISSION_GRANTED
    }
  }

  private fun requestStoragePermissions() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      permissionLauncher.launch(
          arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO))
    } else {
      permissionLauncher.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE))
    }
  }

  /**
   * Direct storage-access flow for the onboarding screen (no intermediate
   * VidMax confirmation dialog):
   * 1. Media runtime permission missing → request it directly.
   * 2. Media granted but Android 11+ All-files access missing → open the
   *    system All-files access page directly.
   * 3. Older Android versions need nothing beyond the runtime permission.
   */
  private fun requestStorageAccessDirect() {
    if (!checkStoragePermissions()) {
      requestStoragePermissions()
      return
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        !StorageAccess.hasFullStorageAccess(this)) {
      StorageAccess.openAllFilesAccessSettings(this)
    }
  }

  override fun onResume() {
    super.onResume()
    // Sync the REAL permission state both ways so a revoked grant
    // immediately returns the user to onboarding (no stale "granted").
    libraryViewModel.setPermissionGranted(checkStoragePermissions())
  }
}
