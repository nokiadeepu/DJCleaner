package com.dj.cleaner

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {
    private lateinit var stText: TextView
    private lateinit var stBar: ProgressBar
    private lateinit var ramText: TextView
    private lateinit var ramBar: ProgressBar
    private lateinit var perms: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        title = "DJ Cleaner"
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 32) }

        col.addView(TextView(this).apply { text = "DJ Cleaner"; textSize = 28f; setTypeface(null, Typeface.BOLD) })
        stText = TextView(this); stBar = bar()
        ramText = TextView(this); ramBar = bar()
        perms = TextView(this).apply { textSize = 13f; setPadding(0, 16, 0, 8) }
        col.addView(stText); col.addView(stBar); col.addView(ramText); col.addView(ramBar); col.addView(perms)

        col.addView(btn("1) All-files permission do") { Perm.openAllFiles(this) })
        col.addView(btn("2) Usage access permission do") { Perm.openUsage(this) })
        col.addView(btn("3) Auto-click service ON karo (Accessibility)") { Perm.openAccess(this) })

        col.addView(TextView(this).apply { text = "\nFeatures"; textSize = 20f; setTypeface(null, Typeface.BOLD) })
        col.addView(btn("🧹 Junk Cleaner") { open("JUNK") })
        col.addView(btn("📦 Large Files") { open("LARGE") })
        col.addView(btn("🗂 Duplicate Files") { open("DUP") })
        col.addView(btn("📱 App Manager (Storage)") { open("APPS") })
        col.addView(btn("🌐 Background Data Analysis + STOP") { open("BG") })
        col.addView(btn("⚡ Clear Cache of ALL Apps") { open("CACHE") })

        setContentView(ScrollView(this).apply { addView(col) })
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun bar() = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 100
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun refresh() {
        val sf = StatFs(Environment.getDataDirectory().path)
        val tot = sf.totalBytes; val used = tot - sf.availableBytes
        stBar.progress = (used * 100 / tot).toInt()
        stText.text = "\nStorage: ${fmt(used)} / ${fmt(tot)}"

        val mi = ActivityManager.MemoryInfo()
        getSystemService(ActivityManager::class.java).getMemoryInfo(mi)
        val ru = mi.totalMem - mi.availMem
        ramBar.progress = (ru * 100 / mi.totalMem).toInt()
        ramText.text = "RAM: ${fmt(ru)} / ${fmt(mi.totalMem)}"

        fun t(ok: Boolean) = if (ok) "✅" else "❌"
        perms.text = "All-files ${t(Perm.allFiles())}   Usage access ${t(Perm.usage(this))}   Auto-click ${t(Perm.access())}"
    }

    private fun btn(label: String, f: () -> Unit) = Button(this).apply { text = label; setOnClickListener { f() } }

    private fun open(mode: String) = startActivity(Intent(this, ListScreen::class.java).putExtra("mode", mode))
}
