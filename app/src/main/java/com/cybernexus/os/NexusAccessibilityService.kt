package com.cybernexus.os

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Privacy-first foundation only.
 * Does not read window text, inspect node trees, capture screenshots,
 * perform gestures, click controls, or transmit accessibility events.
 * The service is inactive until the user explicitly enables it in Android Settings.
 */
class NexusAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally no-op: no screen content or event data is collected.
    }

    override fun onInterrupt() {
        // No ongoing interaction to interrupt.
    }
}