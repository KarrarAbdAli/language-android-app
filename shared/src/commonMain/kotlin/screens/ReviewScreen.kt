package com.karrarabdali.languages.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.design.EmptyNote
import com.karrarabdali.languages.models.*
import com.karrarabdali.languages.screens.ScreenBar

/// Opens the daily review of a level.
data class ReviewLink(val level: Level)

/// Coming to Android next, ported from the iOS app's file of the same name.
@Composable
fun ReviewScreen(link: ReviewLink) {
    val store = LocalCourseStore.current
    Column(Modifier.fillMaxSize()) {
        ScreenBar(store.levelName(link.level))
        EmptyNote("This screen is coming to Android next.", symbol = "sparkles")
    }
}
