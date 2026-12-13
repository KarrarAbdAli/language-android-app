package com.karrarabdali.languages.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember

/// The desktop's back: Alt+Left and the mouse's back button go back a screen, as in a browser.
/// The window passes those to `DesktopBack.goBack()`; the newest enabled handler takes it.
@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) {
    val handler = remember { DesktopBack.Handler() }
    SideEffect {
        handler.enabled = enabled
        handler.onBack = onBack
    }
    DisposableEffect(handler) {
        DesktopBack.handlers.add(handler)
        onDispose { DesktopBack.handlers.remove(handler) }
    }
}

object DesktopBack {
    class Handler {
        var enabled = false
        var onBack: () -> Unit = {}
    }

    internal val handlers = mutableListOf<Handler>()

    /// Goes back a screen. False when there is nowhere to go back to.
    fun goBack(): Boolean {
        val handler = handlers.lastOrNull { it.enabled } ?: return false
        handler.onBack()
        return true
    }
}
