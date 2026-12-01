package com.gamecore.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.gamecore.actions.playback.ActionsGestureBridge
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * The optional accessibility service that plays recorded single-finger gestures.
 *
 * This is the fallback for devices without Shizuku, and it is deliberately a *second* service rather
 * than a flag on [QuickTriggerAccessibilityService]. The two capabilities are unrelated — one reads
 * volume keys, the other dispatches gestures — and bundling them would make a user who wants only the
 * volume shortcut grant touch injection as well. Android lets each be enabled separately, so they are.
 *
 * The service subscribes to no accessibility events (`actions_playback_accessibility.xml` declares no
 * event types) and cannot retrieve window content. It has exactly one capability: `canPerformGestures`.
 * [ActionsGestureBridge] uses it to dispatch one stroke at a time and refuses any sequence that needs
 * more than one finger; the substitution of sequential taps for a real multi-touch gesture is not made
 * anywhere in this feature.
 */
@AndroidEntryPoint
class ActionsPlaybackAccessibilityService : AccessibilityService() {

    @Inject
    lateinit var bridge: ActionsGestureBridge

    override fun onServiceConnected() {
        super.onServiceConnected()
        bridge.attach(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        bridge.detach(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        bridge.detach(this)
        super.onDestroy()
    }

    /** Required by the base class. No event types are declared, so nothing arrives here. */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    /** Nothing is spoken, vibrated or drawn, so there is no feedback to interrupt. */
    override fun onInterrupt() = Unit
}
