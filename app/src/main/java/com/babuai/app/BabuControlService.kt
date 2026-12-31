package com.babuai.app

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

class BabuControlService : AccessibilityService() {
    companion object {
        @Volatile private var active: BabuControlService? = null
        fun perform(action: String, value: String = ""): Boolean {
            val service = active ?: return false
            return service.execute(action, value)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        active = this
    }

    override fun onDestroy() {
        if (active === this) active = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    private fun execute(action: String, value: String): Boolean {
        val root = rootInActiveWindow
        val ok = when (action) {
            "tap" -> root?.let { clickText(it, value) } ?: false
            "type" -> root?.let { setFocusedText(it, value) } ?: false
            "scroll_down" -> root?.let { scroll(it, AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) } ?: false
            "scroll_up" -> root?.let { scroll(it, AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) } ?: false
            "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
            else -> false
        }
        Toast.makeText(this, if (ok) "BABU: action kiya gaya" else "BABU: control nahi ho paya; screen check karein", Toast.LENGTH_SHORT).show()
        return ok
    }

    private fun scroll(node: AccessibilityNodeInfo, action: Int): Boolean {
        if (node.isScrollable && node.isEnabled && node.performAction(action)) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (scroll(child, action)) return true
        }
        return false
    }

    private fun clickText(node: AccessibilityNodeInfo, wanted: String): Boolean {
        val needle = wanted.trim()
        if (needle.isBlank()) return false
        val candidates = node.findAccessibilityNodeInfosByText(needle)
        for (candidate in candidates) {
            var current: AccessibilityNodeInfo? = candidate
            while (current != null) {
                if (current.isClickable && current.isEnabled) return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                current = current.parent
            }
        }
        return false
    }

    private fun setFocusedText(node: AccessibilityNodeInfo, value: String): Boolean {
        if (node.isFocused && node.isEditable && node.isEnabled) {
            val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
            return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (setFocusedText(child, value)) return true
        }
        return false
    }
}
