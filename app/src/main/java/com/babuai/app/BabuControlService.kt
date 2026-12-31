package com.babuai.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

class BabuControlService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.getStringExtra("action").orEmpty()
        val value = intent?.getStringExtra("value").orEmpty()
        val root = rootInActiveWindow
        val ok = when (action) {
            "tap" -> root?.let { clickText(it, value) } ?: false
            "type" -> root?.let { setFocusedText(it, value) } ?: false
            "scroll_down" -> root?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) ?: false
            "scroll_up" -> root?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) ?: false
            "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
            else -> false
        }
        Toast.makeText(this, if (ok) "BABU: action ki koshish ki" else "BABU: control nahi ho paya; screen ya permission check karein", Toast.LENGTH_SHORT).show()
        stopSelf(startId)
        return START_NOT_STICKY
    }

    private fun clickText(node: AccessibilityNodeInfo, wanted: String): Boolean {
        val needle = wanted.trim().lowercase()
        if (needle.isBlank()) return false
        val candidates = node.findAccessibilityNodeInfosByText(wanted)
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