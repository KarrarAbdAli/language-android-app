package com.karrarabdali.languages

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.karrarabdali.languages.screens.DesktopBack
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.ptr.IntByReference
import java.awt.Dimension

/// The Windows app: one window showing `LanguageApp`, the same app the Android app shows.
@OptIn(ExperimentalComposeUiApi::class)
fun main() = application {
    val name = System.getProperty("app.name") ?: "Langjoy"
    val state = rememberWindowState(width = 1200.dp, height = 820.dp, position = WindowPosition(Alignment.Center))
    val icon = remember {
        val bytes = Thread.currentThread().contextClassLoader.getResourceAsStream("icon.png")!!.use { it.readAllBytes() }
        BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap())
    }
    Window(
        onCloseRequest = ::exitApplication,
        title = name,
        icon = icon,
        state = state,
        // Alt+Left goes back a screen, as in a browser
        onPreviewKeyEvent = { event ->
            event.type == KeyEventType.KeyDown && event.isAltPressed && event.key == Key.DirectionLeft && DesktopBack.goBack()
        },
    ) {
        LaunchedEffect(Unit) { window.minimumSize = Dimension(720, 560) }
        val dark = isSystemInDarkTheme()
        LaunchedEffect(dark) { TitleBar.match(window, dark) }
        // the mouse's back button goes back a screen too
        Box(Modifier.fillMaxSize().onPointerEvent(PointerEventType.Press) { if (it.button == PointerButton.Back) DesktopBack.goBack() }) {
            LanguageApp()
        }
    }
}

/// Windows draws the title bar itself, light unless asked: in dark mode it is asked to be dark too.
private object TitleBar {
    private interface Dwm : Library {
        fun DwmSetWindowAttribute(hwnd: WinDef.HWND, attribute: Int, value: IntByReference, size: Int): Int
    }

    private const val USE_IMMERSIVE_DARK_MODE = 20
    private val windows = System.getProperty("os.name").lowercase().startsWith("windows")

    fun match(window: ComposeWindow, dark: Boolean) {
        if (!windows) return
        runCatching {
            val dwm = Native.load("dwmapi", Dwm::class.java)
            val hwnd = WinDef.HWND(Native.getWindowPointer(window))
            dwm.DwmSetWindowAttribute(hwnd, USE_IMMERSIVE_DARK_MODE, IntByReference(if (dark) 1 else 0), 4)
        }
    }
}
