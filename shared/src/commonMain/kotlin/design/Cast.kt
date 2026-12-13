package com.karrarabdali.languages.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/// How each person in a dialogue looks: the side of the chat, a badge of one or two letters and a
/// colour. They are given in the order people first speak, so two people never share a badge
/// (Klientka "Kl", Kelnerka "Ke") or a colour.
class Cast(names: List<String>, private val tones: List<Color>) {
    data class Look(val right: Boolean, val badge: String, val color: Color)

    private val looks = mutableMapOf<String, Look>()
    private val fallback: Color = tones.last()

    init {
        val order = names.distinct()
        for ((i, name) in order.withIndex()) {
            val first = name.take(1).uppercase()
            val clash = order.any { it != name && it.take(1).uppercase() == first }
            val badge = if (clash) first + name.drop(1).take(1).lowercase() else first
            looks[name] = Look(right = i % 2 == 1, badge = badge, color = tones[i % (tones.size - 1)])
        }
    }

    operator fun get(name: String): Look = looks[name] ?: Look(false, name.take(1).uppercase(), fallback)
}

/// A cast in the theme's colours (violet, leaf, sky, teal, accent), as Cast.tones in the iOS app.
@Composable
fun rememberCast(names: List<String>): Cast {
    val tones = listOf(Theme.violet, Theme.leaf, Theme.sky, Theme.teal, Theme.accent, Theme.inkSoft)
    return Cast(names, tones)
}

/// The round badge beside a chat bubble.
@Composable
fun SpeakerBadge(look: Cast.Look, size: Dp = 30.dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(size).background(look.color, CircleShape).clearAndSetSemantics { },
    ) {
        Text(
            look.badge, color = Color.White, fontWeight = FontWeight.Bold,
            fontSize = (size.value * (if (look.badge.length > 1) 0.4f else 0.47f)).sp,
        )
    }
}
