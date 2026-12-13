package com.karrarabdali.languages.lessons

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.design.EmptyNote
import com.karrarabdali.languages.models.*
import com.karrarabdali.languages.screens.ScreenBar

/// Opens the grammar lab of a scene.
data class UnitGrammarLink(val unit: String, val title: String)

/// Coming to Android next, ported from the iOS app's file of the same name.
@Composable
fun UnitGrammarScreen(link: UnitGrammarLink) {
    val store = LocalCourseStore.current
    Column(Modifier.fillMaxSize()) {
        ScreenBar(link.title)
        EmptyNote("This screen is coming to Android next.", symbol = "sparkles")
    }
}

/// The grammar lab of a picture scene, as on the website's scene page: rules with examples to hear,
/// a lab to try them, then a practice round. Coming to Android next.
@Composable
fun UnitGrammarView(scene: SceneUnit) {
    EmptyNote("This screen is coming to Android next.", symbol = "sparkles")
}
