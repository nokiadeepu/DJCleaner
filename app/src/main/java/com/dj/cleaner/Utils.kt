package com.dj.cleaner

import android.app.Activity
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Process
import android.provider.Settings

class Row(val title: String, val sub: String, val key: String, val size: Long, val extra: Long = 0)

fun fmt(b: Long): String {
    if (b < 1024) return "$b B"
    val u = arrayOf("KB", "MB", "GB", "TB")
    var v = b.toDouble()
    var i = -1
    while (v >= 1024 && i < 3) { v /= 1024; i++ }
    return String.format("%.1f %s", v, u[i])
}

object Perm {
    fun allFiles() = Environment.isExternalStorageManager()

    fun openAllFiles(c: Activity) {
        try {
            c.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:" + c.packageName)))
        } catch (e: Exception) {
            c.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }

    @Suppress("DEPRECATION")
    fun usage(c: Context): Boolean {
        val a = c.getSystemService(AppOpsManager::class.java)
        return a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) ==
            AppOpsManager.MODE_ALLOWED
    }

    fun openUsage(c: Activity) = c.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))

    fun access() = DjAccess.instance != null

    fun openAccess(c: Activity) = c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
}
