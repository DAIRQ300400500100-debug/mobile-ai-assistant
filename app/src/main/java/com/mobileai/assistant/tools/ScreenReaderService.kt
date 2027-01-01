package com.mobileai.assistant.tools

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.atomic.AtomicReference

/**
 * OPTIONAL accessibility service that exposes a *snapshot* of the current screen's
 * text and clickable elements to the assistant, and can perform the global actions
 * (back / home / lock) on request.
 *
 * Transparency rules implemented here:
 *  - Nothing is captured unless the user explicitly asks ("اقرأ الشاشة" / a Claude tool call).
 *  - Only the currently visible hierarchy is read; no history is stored.
 *  - Text is never written to disk and never uploaded except as part of the user's
 *    own command to the AI provider.
 *  - The service is off by default; it must be enabled in system settings.
 */
class ScreenReaderService : AccessibilityService() {

    private val latestPackage = AtomicReference<String?>(null)

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceInfo = serviceInfo?.apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            notificationTimeout = 300
        }
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.packageName?.toString()?.let { latestPackage.set(it) }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** Depth-limited snapshot of visible text and actionable nodes. */
    fun snapshot(maxNodes: Int = 80): List<ScreenNode> {
        val root: AccessibilityNodeInfo = rootInActiveWindow ?: return emptyList()
        val out = mutableListOf<ScreenNode>()
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || out.size >= maxNodes || depth > 25) return
            val text = (node.text ?: node.contentDescription)?.toString()?.trim().orEmpty()
            val actionable = node.isClickable || node.isEditable || node.isCheckable
            if (text.isNotEmpty() || actionable) {
                out += ScreenNode(
                    text = text,
                    role = roleOf(node),
                    clickable = node.isClickable,
                    editable = node.isEditable,
                    bounds = node.boundsInScreen(),
                    id = node.viewIdResourceName?.substringAfterLast('/') ?: ""
                )
            }
            for (i in 0 until node.childCount) walk(node.getChild(i), depth + 1)
        }
        walk(root, 0)
        return out
    }

    private fun roleOf(n: AccessibilityNodeInfo): String = when {
        n.className?.contains("EditText") == true -> "text_field"
        n.isCheckable -> "checkbox"
        n.isClickable -> "button"
        n.className?.contains("ImageView") == true -> "image"
        else -> "text"
    }

    private fun AccessibilityNodeInfo.boundsInScreen(): String {
        val r = android.graphics.Rect()
        getBoundsInScreen(r)
        return "${r.left},${r.top},${r.right},${r.bottom}"
    }

    /** Clicks the first visible node whose text/description matches [label] (Arabic-normalized). */
    fun clickByText(label: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = com.mobileai.assistant.util.Arabic.normalize(label)
        val matches = root.findAccessibilityNodeInfosByText(label)
        for (n in matches) {
            val t = com.mobileai.assistant.util.Arabic.normalize((n.text ?: n.contentDescription ?: "").toString())
            if (t.contains(target) || target.contains(t)) {
                var node: AccessibilityNodeInfo? = n
                while (node != null) {
                    if (node.isClickable) { node.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
                    node = node.parent
                }
            }
        }
        return false
    }

    /** Focuses an editable field and sets its text (used for composing messages / searches). */
    fun setTextInFocusedField(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val field = findFirstEditable(root) ?: return false
        val args = android.os.Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) findFirstEditable(node.getChild(i))?.let { return it }
        return null
    }

    fun globalAction(action: Int): Boolean = performGlobalAction(action)

    data class ScreenNode(
        val text: String,
        val role: String,
        val clickable: Boolean,
        val editable: Boolean,
        val bounds: String,
        val id: String
    )

    companion object {
        @Volatile
        var instance: ScreenReaderService? = null
            private set

        fun isRunning(): Boolean = instance != null

        fun isEnabled(ctx: android.content.Context): Boolean {
            val expected = "${ctx.packageName}/${ScreenReaderService::class.java.name}"
            val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val sp = TextUtils.SimpleStringSplitter(':').apply { setString(enabled) }
            var found = false
            while (sp.hasNext()) if (sp.next().equals(expected, true)) { found = true; break }
            return found
        }

        const val ACTION_READ = "com.mobileai.assistant.READ_SCREEN"
    }
}
