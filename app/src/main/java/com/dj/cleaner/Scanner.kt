package com.dj.cleaner

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.ConnectivityManager
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import java.io.File
import java.security.MessageDigest

object Scanner {
    private val junkExt = setOf("apk", "tmp", "temp", "log", "bak", "crdownload", "part", "thumb")

    private fun root(): File = Environment.getExternalStorageDirectory()

    private fun walk(): Sequence<File> {
        val r = root()
        return r.walkTopDown().onEnter { !(it.name == "Android" && it.parentFile == r) }
    }

    fun junk(): List<Row> {
        val out = ArrayList<Row>()
        for (f in walk()) {
            try {
                if (f.isFile) {
                    val ext = f.extension.lowercase()
                    if (ext in junkExt || f.path.contains("/.thumbnails/")) {
                        out.add(Row(f.name, f.parent ?: "", f.path, f.length()))
                    }
                } else if (f.isDirectory && f != root() && f.list()?.isEmpty() == true) {
                    out.add(Row(f.name + "/", "Empty folder: " + f.path, f.path, 0))
                }
            } catch (_: Exception) {}
        }
        return out.sortedByDescending { it.size }
    }

    fun large(min: Long = 50L * 1024 * 1024): List<Row> =
        walk().filter { it.isFile && it.length() >= min }
            .map { Row(it.name, it.parent ?: "", it.path, it.length()) }
            .sortedByDescending { it.size }.take(300).toList()

    fun dups(): List<Row> {
        val bySize = HashMap<Long, MutableList<File>>()
        for (f in walk()) {
            if (f.isFile && f.length() >= 100 * 1024) bySize.getOrPut(f.length()) { ArrayList() }.add(f)
        }
        val out = ArrayList<Row>()
        for ((size, list) in bySize) {
            if (list.size < 2) continue
            val byHash = HashMap<String, MutableList<File>>()
            for (f in list) {
                val h = try { md5(f) } catch (_: Exception) { continue }
                byHash.getOrPut(h) { ArrayList() }.add(f)
            }
            for (g in byHash.values) {
                if (g.size < 2) continue
                for (i in 1 until g.size) {
                    out.add(Row(g[i].name, "Duplicate of: " + g[0].path, g[i].path, size))
                }
            }
        }
        return out.sortedByDescending { it.size }
    }

    private fun md5(f: File): String {
        val md = MessageDigest.getInstance("MD5")
        f.inputStream().use { s ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = s.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun label(ctx: Context, a: ApplicationInfo) = a.loadLabel(ctx.packageManager).toString()

    private fun isUser(a: ApplicationInfo) =
        (a.flags and ApplicationInfo.FLAG_SYSTEM) == 0 || (a.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0

    fun apps(ctx: Context): List<Row> {
        val ssm = ctx.getSystemService(StorageStatsManager::class.java)
        val out = ArrayList<Row>()
        for (a in ctx.packageManager.getInstalledApplications(0)) {
            if (!isUser(a) || a.packageName == ctx.packageName) continue
            try {
                val s = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, a.packageName, Process.myUserHandle())
                val total = s.appBytes + s.dataBytes + s.cacheBytes
                out.add(Row(label(ctx, a), "App ${fmt(s.appBytes)} • Data ${fmt(s.dataBytes)} • Cache ${fmt(s.cacheBytes)}",
                    a.packageName, total))
            } catch (_: Exception) {}
        }
        return out.sortedByDescending { it.size }
    }

    fun cache(ctx: Context): List<Row> {
        val ssm = ctx.getSystemService(StorageStatsManager::class.java)
        val out = ArrayList<Row>()
        for (a in ctx.packageManager.getInstalledApplications(0)) {
            if (a.packageName == ctx.packageName) continue
            if (ctx.packageManager.getLaunchIntentForPackage(a.packageName) == null) continue
            try {
                val s = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, a.packageName, Process.myUserHandle())
                if (s.cacheBytes > 100 * 1024) {
                    out.add(Row(label(ctx, a), "Cache: " + fmt(s.cacheBytes), a.packageName, s.cacheBytes))
                }
            } catch (_: Exception) {}
        }
        return out.sortedByDescending { it.size }
    }

    /** Last 7 days; background = NetworkStats.Bucket.STATE_DEFAULT, foreground = STATE_FOREGROUND */
    fun bgData(ctx: Context): List<Row> {
        val nsm = ctx.getSystemService(NetworkStatsManager::class.java)
        val end = System.currentTimeMillis()
        val start = end - 7L * 24 * 3600 * 1000
        val out = ArrayList<Row>()
        for (a in ctx.packageManager.getInstalledApplications(0)) {
            if (a.packageName == ctx.packageName) continue
            if (ctx.packageManager.getLaunchIntentForPackage(a.packageName) == null) continue
            var bg = 0L
            var fg = 0L
            for (type in listOf(ConnectivityManager.TYPE_MOBILE, ConnectivityManager.TYPE_WIFI)) {
                try {
                    val st = nsm.queryDetailsForUid(type, null, start, end, a.uid)
                    val b = NetworkStats.Bucket()
                    while (st.hasNextBucket()) {
                        st.getNextBucket(b)
                        val t = b.rxBytes + b.txBytes
                        if (b.state == NetworkStats.Bucket.STATE_FOREGROUND) fg += t else bg += t
                    }
                    st.close()
                } catch (_: Exception) {}
            }
            if (bg > 0) {
                out.add(Row(label(ctx, a), "Background: ${fmt(bg)}  •  Foreground: ${fmt(fg)}", a.packageName, bg, fg))
            }
        }
        return out.sortedByDescending { it.size }
    }
}
