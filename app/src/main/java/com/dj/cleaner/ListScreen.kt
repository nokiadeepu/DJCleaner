package com.dj.cleaner

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.io.File

class ListScreen : Activity() {
    private lateinit var mode: String
    private val rows = ArrayList<Row>()
    private lateinit var summary: TextView
    private lateinit var main: Button
    private lateinit var second: Button
    private lateinit var adapter: BaseAdapter

    private val fileMode get() = mode in listOf("JUNK", "LARGE", "DUP")

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        mode = intent.getStringExtra("mode") ?: "JUNK"
        title = mapOf("JUNK" to "Junk Cleaner", "LARGE" to "Large Files", "DUP" to "Duplicate Files",
            "APPS" to "App Manager", "BG" to "Background Data (7 din)", "CACHE" to "Clear App Cache")[mode]

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }
        summary = TextView(this).apply { textSize = 15f; setPadding(0, 0, 0, 8) }
        main = Button(this).apply { visibility = View.GONE }
        second = Button(this).apply { visibility = View.GONE }
        val lv = ListView(this)
        root.addView(summary); root.addView(main); root.addView(second)
        root.addView(lv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

        adapter = object : BaseAdapter() {
            override fun getCount() = rows.size
            override fun getItem(p: Int) = rows[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, v: View?, parent: ViewGroup?): View {
                val r = rows[p]
                val h = LinearLayout(this@ListScreen).apply {
                    orientation = LinearLayout.HORIZONTAL; setPadding(0, 12, 0, 12)
                    gravity = android.view.Gravity.CENTER_VERTICAL
                }
                val t = LinearLayout(this@ListScreen).apply { orientation = LinearLayout.VERTICAL }
                t.addView(TextView(this@ListScreen).apply {
                    text = if (mode == "BG" || mode == "CACHE" || mode == "APPS") r.title else "${r.title}  (${fmt(r.size)})"
                    textSize = 16f; setTypeface(null, Typeface.BOLD)
                })
                t.addView(TextView(this@ListScreen).apply { text = r.sub; textSize = 12f; setTextColor(Color.GRAY) })
                h.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                h.addView(Button(this@ListScreen).apply {
                    text = actionLabel(); isFocusable = false
                    setOnClickListener { itemAction(r) }
                })
                return h
            }
        }
        lv.adapter = adapter
    }

    override fun onResume() { super.onResume(); load() }

    private fun actionLabel() = when (mode) {
        "APPS" -> "Uninstall"; "BG" -> "⛔ Stop"; "CACHE" -> "Clear"; else -> "Delete"
    }

    private fun blocked(msg: String, btn: String, act: () -> Unit) {
        rows.clear(); adapter.notifyDataSetChanged()
        summary.text = msg
        second.visibility = View.GONE
        setMain(btn, act)
    }

    private fun setMain(text: String?, act: (() -> Unit)?) {
        if (text == null) { main.visibility = View.GONE; return }
        main.visibility = View.VISIBLE; main.text = text; main.setOnClickListener { act?.invoke() }
    }

    private fun load() {
        if (fileMode && !Perm.allFiles()) {
            blocked("Storage ka 'All files access' permission chahiye.", "Permission do") { Perm.openAllFiles(this) }; return
        }
        if (!fileMode && !Perm.usage(this)) {
            blocked("'Usage access' permission chahiye.", "Permission do") { Perm.openUsage(this) }; return
        }
        summary.text = "Scanning... (thoda time lag sakta hai)"
        main.visibility = View.GONE; second.visibility = View.GONE
        Thread {
            val r = try {
                when (mode) {
                    "JUNK" -> Scanner.junk()
                    "LARGE" -> Scanner.large()
                    "DUP" -> Scanner.dups()
                    "APPS" -> Scanner.apps(this)
                    "BG" -> Scanner.bgData(this)
                    else -> Scanner.cache(this)
                }
            } catch (e: Exception) { emptyList() }
            runOnUiThread {
                rows.clear(); rows.addAll(r); adapter.notifyDataSetChanged(); setupButtons()
            }
        }.start()
    }

    private fun refreshSummary() {
        val total = rows.sumOf { it.size }
        summary.text = when (mode) {
            "BG" -> "${rows.size} apps ne pichhle 7 din mein background mein data use kiya (total ${fmt(total)})"
            "CACHE" -> "${rows.size} apps ka cache = ${fmt(total)}"
            else -> "${rows.size} items • ${fmt(total)}"
        }
    }

    private fun setupButtons() {
        refreshSummary()
        when (mode) {
            "JUNK", "DUP" -> setMain("Delete All") {
                confirm("${rows.size} items (${fmt(rows.sumOf { it.size })}) delete karein?") {
                    rows.forEach { File(it.key).deleteRecursively() }
                    rows.clear(); adapter.notifyDataSetChanged(); refreshSummary()
                }
            }
            "BG" -> {
                setMain("⛔ STOP ALL Background Apps (1 click)") {
                    withAccess {
                        val l = rows.filter { it.size > 1024 * 1024 }.map { it.key }
                        runAccess(l, DjAccess.Mode.STOP)
                    }
                }
                second.visibility = View.VISIBLE
                second.text = "🚫 Background Data BAND karo (sabhi)"
                second.setOnClickListener {
                    withAccess { runAccess(rows.map { it.key }, DjAccess.Mode.BGDATA) }
                }
            }
            "CACHE" -> setMain("⚡ Clear ALL Cache (1 click)") {
                withAccess { runAccess(rows.map { it.key }, DjAccess.Mode.CACHE) }
            }
            else -> setMain(null, null)
        }
    }

    private fun itemAction(r: Row) {
        when (mode) {
            "APPS" -> startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:" + r.key)))
            "BG" -> withAccess { runAccess(listOf(r.key), DjAccess.Mode.STOP) }
            "CACHE" -> withAccess { runAccess(listOf(r.key), DjAccess.Mode.CACHE) }
            else -> {
                File(r.key).deleteRecursively()
                rows.remove(r); adapter.notifyDataSetChanged(); refreshSummary()
            }
        }
    }

    private fun withAccess(f: () -> Unit) {
        if (Perm.access()) f()
        else AlertDialog.Builder(this)
            .setMessage("Single-click ke liye 'DJ Cleaner' Accessibility service ON karni hogi.")
            .setPositiveButton("Settings kholo") { _, _ -> Perm.openAccess(this) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun runAccess(pkgs: List<String>, m: DjAccess.Mode) {
        if (pkgs.isEmpty()) { Toast.makeText(this, "Kuch karne ko nahi hai", Toast.LENGTH_SHORT).show(); return }
        val back = Intent(this, ListScreen::class.java).putExtra("mode", mode)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        DjAccess.instance?.run(pkgs, m, back)
    }

    private fun confirm(msg: String, ok: () -> Unit) {
        AlertDialog.Builder(this).setMessage(msg)
            .setPositiveButton("Haan") { _, _ -> ok() }
            .setNegativeButton("Nahi", null).show()
    }
}
