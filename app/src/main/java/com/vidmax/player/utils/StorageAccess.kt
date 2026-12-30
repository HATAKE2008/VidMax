package com.vidmax.player.utils

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.vidmax.player.R

/**
 * Full-storage-access and runtime-permission helper.
 *
 * VidMax is NOT distributed via Google Play, so MANAGE_EXTERNAL_STORAGE is
 * used to behave like a proper local video/file manager: direct filesystem
 * moves/renames/deletes without MediaStore consent dialogs, plus
 * MediaStore sync afterwards.
 *
 * - Android 13+ (TIRAMISU): READ_MEDIA_VIDEO + READ_MEDIA_AUDIO + optional POST_NOTIFICATIONS
 * - Android 11–12 (R/S): READ_EXTERNAL_STORAGE + MANAGE_EXTERNAL_STORAGE (All files access)
 * - Android 10 and older: READ_EXTERNAL_STORAGE + WRITE_EXTERNAL_STORAGE
 */
object StorageAccess {

  fun hasVideoPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_MEDIA_VIDEO
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_EXTERNAL_STORAGE
      ) == PackageManager.PERMISSION_GRANTED
    }
  }

  fun hasAudioPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_MEDIA_AUDIO
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_EXTERNAL_STORAGE
      ) == PackageManager.PERMISSION_GRANTED
    }
  }

  fun hasMediaPermissions(context: Context): Boolean {
    return hasVideoPermission(context) && hasAudioPermission(context)
  }

  fun requiredMediaPermissions(): Array<String> {
    return when {
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
        arrayOf(
          Manifest.permission.READ_MEDIA_VIDEO,
          Manifest.permission.READ_MEDIA_AUDIO
        )
      }
      Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q -> {
        arrayOf(
          Manifest.permission.READ_EXTERNAL_STORAGE,
          Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
      }
      else -> {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
      }
    }
  }

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun hasFullStorageAccess(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      Environment.isExternalStorageManager()
    } else {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.WRITE_EXTERNAL_STORAGE
      ) == PackageManager.PERMISSION_GRANTED
    }
  }

  fun statusText(context: Context): String {
    return if (hasFullStorageAccess(context)) {
      context.getString(R.string.storage_full_access_enabled)
    } else {
      context.getString(R.string.storage_full_access_disabled)
    }
  }

  /**
   * Opens the system "All files access" page scoped to VidMax when possible,
   * falling back to the generic list. Never crashes.
   */
  fun openAllFilesAccessSettings(context: Context) {
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching {
          val scoped = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}")
          ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
          context.startActivity(scoped)
        }.onFailure {
          val fallback = Intent(
            Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION
          ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
          context.startActivity(fallback)
        }
      } else {
        openAppDetailsSettings(context)
      }
    }
  }

  /**
   * Opens VidMax's system App Info settings page (used when a runtime
   * permission is permanently denied). Never crashes.
   */
  fun openAppDetailsSettings(context: Context) {
    runCatching {
      val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}")
      ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
      context.startActivity(intent)
    }
  }

  /**
   * Opens VidMax's system Notification settings page, falling back to App Info.
   * Never crashes.
   */
  fun openNotificationSettings(context: Context) {
    runCatching {
      val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
    }.onFailure {
      openAppDetailsSettings(context)
    }
  }
}
