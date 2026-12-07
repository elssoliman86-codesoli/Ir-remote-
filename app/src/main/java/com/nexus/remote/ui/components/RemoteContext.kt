package com.nexus.remote.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.nexus.remote.domain.ButtonId
import com.nexus.remote.domain.IrProfile

/** Subtle vibration feedback, switchable in settings. */
class Haptics(private val view: View, private val enabled: Boolean) {
    fun tick() {
        if (enabled) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    fun confirm() {
        if (!enabled) return
        val type = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
        view.performHapticFeedback(type)
    }
}

/** UI-wide preferences every key needs: haptics and hold-to-repeat. */
class UiPrefs(val haptics: Haptics, val holdRepeat: Boolean)

val LocalUiPrefs = staticCompositionLocalOf<UiPrefs> { error("UiPrefs not provided") }

/**
 * What a remote layout needs from the outside world. Layouts never talk to the IR hardware directly:
 * they ask [press], and the view model turns that into a real transmission.
 */
class RemoteActions(
    val profile: IrProfile?,
    val accent: Color,
    val scale: Float,
    val press: (button: ButtonId, isRepeat: Boolean) -> Unit,
    val unavailable: (ButtonId) -> Unit,
    /** Presses a button that has no logical id, by its label (e.g. "Netflix"). */
    val pressExtra: (label: String, isRepeat: Boolean) -> Unit = { _, _ -> }
) {
    fun has(button: ButtonId): Boolean {
        val c = profile?.commands ?: return false
        if (button == ButtonId.POWER) return c.containsKey(ButtonId.POWER) || c.containsKey(ButtonId.POWER_ON) || c.containsKey(ButtonId.POWER_OFF)
        return c.containsKey(button)
    }
    fun hasAny(vararg buttons: ButtonId): Boolean = buttons.any { has(it) }
}

val LocalRemote = staticCompositionLocalOf<RemoteActions> { error("RemoteActions not provided") }
