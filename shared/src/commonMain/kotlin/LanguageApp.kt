package com.karrarabdali.languages

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.karrarabdali.languages.data.CourseStore
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.LocalProgressStore
import com.karrarabdali.languages.data.ProgressStore
import com.karrarabdali.languages.design.CourseScript
import com.karrarabdali.languages.design.LocalDark
import com.karrarabdali.languages.design.Theme
import com.karrarabdali.languages.screens.RootView

/// The app, the same on Android and the desktop: the course store and the learner's progress for
/// every screen, the website's colours, and the root view. As LanguageApp.swift in the iOS app.
@Composable
fun LanguageApp() {
    val store = remember { CourseStore() }
    // each course keeps its own progress (progress-pl.json, progress-en.json)
    val progress = remember(store.code) { ProgressStore(store.code) }
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalDark provides dark) {
        val colors = if (dark) darkColorScheme(primary = Theme.accent, background = Theme.paper, surface = Theme.card, onSurface = Theme.ink, onBackground = Theme.ink)
        else lightColorScheme(primary = Theme.accent, background = Theme.paper, surface = Theme.card, onSurface = Theme.ink, onBackground = Theme.ink)
        MaterialTheme(colorScheme = colors) {
            // a right-to-left base language (Arabic) mirrors the layout; Polish text still reads left to right
            val rtl = store.catalog?.baseLanguages?.firstOrNull { it.code == store.lang }?.dir == "rtl"
            CompositionLocalProvider(
                LocalCourseStore provides store,
                LocalProgressStore provides progress,
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                // an Arabic course brings its own font, its vowel marks and its Latin letters
                CourseScript(store.level) { RootView() }
            }
        }
    }
    LaunchedEffect(Unit) { store.reload() }
}
