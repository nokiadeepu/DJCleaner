package com.dj.cleaner

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

/**
 * Ye service Settings -> App info screen khol kar buttons apne aap dabati hai.
 * Android kisi normal app ko doosri app ka cache clear / force stop karne nahi deta,
 * isliye ye automation tareeqa use hota hai.
 */
class DjAccess : AccessibilityService() {

    class Step(val keys: List<String>, val toggle: Boolean = false)

    enum class Mode(val steps: List<Step>) {
        STOP(listOf(
            Step(listOf("Force stop", "Force Stop", "ज़बरदस्ती रोकें", "ज़बरन रोकें", "जबरन रोकें")),
            Step(listOf("OK", "Force stop", "ठीक है"))
        )),
        CACHE(listOf(
            Step(listOf("Storage & cache", "Storage and cache", "Storage usage", "Storage", "स्टोरेज")),
            Step(listOf("Clear cache", "कैश साफ़ करें", "कैश साफ करें", "कैश हटाएं"))
        )),
        BGDATA(listOf(
            Step(listOf("Mobile data & Wi-Fi", "Mobile data usage", "Data usage", "Mobile data")),
            Step(listOf("Background data"), toggle = true)
        ))
    }

    companion object {
        var instance: DjAccess? = null
    }

    private val h = Handler(Looper.getMainLooper())
    private val queue = ArrayList<String>()
    private var mode = Mode.STOP
    private var cur = ""
    private var step = 0
    private var ticks = 0
    private var total = 0
    private var busy = false
    private var back: Intent? = null

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun run(pkgs: List<String>, m: Mode, returnTo: Intent) {
        if (busy || pkgs.isEmpty()) return
        queue.clear(); queue.addAll(pkgs)
        mode = m; total = pkgs.size; back = returnTo; busy = true
        next()
    }

    private fun next() {
        if (queue.isEmpty()) {
            busy = false
            Toast.makeText(this, "DJ Cleaner: Done ✔", Toast.LENGTH_SHORT).show()
            back?.let { startActivity(it) }
            return
        }
        cur = queue.removeAt(0); step = 0; ticks = 0
        Toast.makeText(this, "DJ Cleaner ${total - queue.size}/$total", Toast.LENGTH_SHORT).show()
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$cur"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        h.postDelayed({ tick() }, 1300)
    }

    private fun tick() {
        ticks++
        val steps = mode.steps
        val root = rootInActiveWindow
        if (root != null) {
            val n = findNode(root, steps[step].keys)
            if (n != null) {
                val row = clickable(n)
                if (steps[step].toggle) {
                    val sw = findSwitch(row) ?: findSwitch(row?.parent)
                    if (sw != null && sw.isChecked) (row ?: n).performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    step++
                } else if (row != null && !row.isEnabled) {
                    // button disabled (e.g. app already stopped) -> skip this app
                    step = steps.size
                } else {
                    (row ?: n).performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    step++
                }
                ticks = 0
                if (step >= steps.size) { h.postDelayed({ next() }, 900); return }
            }
        }
        if (ticks > 14) { next(); return }   // is app par kuch nahi mila, aage badho
        h.postDelayed({ tick() }, 600)
    }

    private fun findNode(root: AccessibilityNodeInfo, keys: List<String>): AccessibilityNodeInfo? {
        for (k in keys) {
            for (n in root.findAccessibilityNodeInfosByText(k)) {
                if (n.text?.toString()?.trim().equals(k, ignoreCase = true)) return n
            }
        }
        return null
    }

    private fun clickable(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var c = n
        while (c != null && !c.isClickable) c = c.parent
        return c
    }

    private fun findSwitch(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.className?.toString()?.contains("Switch") == true || n.isCheckable) return n
        for (i in 0 until n.childCount) findSwitch(n.getChild(i))?.let { return it }
        return null
    }
}
