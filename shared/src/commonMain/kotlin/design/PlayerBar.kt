package com.karrarabdali.languages.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.ReadAlong
import com.karrarabdali.languages.data.Speed
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.models.SceneItem

/// The player of a lesson, like the mini player in Music: what is playing, back, play or pause,
/// forward and the speed. Floating, it sits over the content at the bottom of the screen; with
/// `floating = false` it is a card in the content, as at the top of a story.
@Composable
fun PlayerBar(
    player: ReadAlong,
    title: String,
    subtitle: String? = null,
    tone: Color = Theme.accent,
    floating: Boolean = true,
    /// Shown above the controls in the same card: the meaning of a tapped word.
    top: @Composable () -> Unit = {},
) {
    var pace by remember { mutableStateOf(Speed.current) }
    val shape = RoundedCornerShape(24.dp)
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .padding(horizontal = if (floating) 12.dp else 0.dp)
            .padding(bottom = if (floating) 4.dp else 0.dp)
            .shadow(if (floating) 10.dp else 3.dp, shape, spotColor = Color.Black.copy(alpha = if (floating) 0.25f else 0.1f))
            .background(if (floating) Theme.card.copy(alpha = 0.97f) else Theme.card, shape)
            .border(1.dp, Theme.hair, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        top()
        ProgressBar(player.fraction, tone = tone, height = 4.dp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                // Some languages need more room ("Закрийте і скажіть: 17 слів"): wrap onto a second line.
                Text(title, style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = Type.caption, color = Theme.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            TransportButton("backward.fill", T("Back")) { player.previous() }
            PressScale(onClick = { player.toggle() }, label = if (player.isPlaying) T("Pause") else T("Play")) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(52.dp).shadow(6.dp, CircleShape, spotColor = tone).background(tone, CircleShape),
                ) {
                    AnimatedContent(player.isPlaying, transitionSpec = { (scaleIn() + fadeIn()) togetherWith fadeOut() }) { playing ->
                        Icon(symbol(if (playing) "pause.fill" else "play.fill"), null, tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                }
            }
            TransportButton("forward.fill", T("Next")) { player.next() }
            PressScale(
                onClick = {
                    pace = pace.next
                    Speed.current = pace
                    player.speedChanged()
                },
                label = T("Speed"),
                value = pace.label,
                modifier = Modifier.padding(start = 4.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(width = 52.dp, height = 32.dp).background(Theme.ink.copy(alpha = 0.08f), CircleShape),
                ) {
                    Text(pace.label, style = badge(14.sp), color = Theme.ink, maxLines = 1)
                }
            }
        }
    }
}

/// A back or forward button of the player.
@Composable
fun TransportButton(symbol: String, label: String, action: () -> Unit) {
    PressScale(onClick = action, label = label) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            Icon(symbol(symbol), null, tint = Theme.ink, modifier = Modifier.size(24.dp))
        }
    }
}

/// A button that shrinks a little while pressed.
@Composable
fun PressScale(
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    shape: Shape = CircleShape,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier
            .scale(if (pressed) 0.9f else 1f)
            .clip(shape)
            .clickable(source, null, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                if (value != null) stateDescription = value
            },
    ) { content() }
}

/// A magnifier on one word of a scene: the thing itself, close up, in a round lens with its number,
/// like the magnifier beside the scene on the website.
@Composable
fun Loupe(
    img: String,
    item: SceneItem?,
    number: Int? = null,
    size: Dp = 72.dp,
    tone: Color = Theme.accent,
    /// A ring on the thing the word names: in a quiz the close-up can slide away from it at an edge.
    ring: Boolean = false,
) {
    Box(Modifier.semantics { invisibleToUser() }) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .shadow(6.dp, CircleShape)
                .border(2.dp, tone, CircleShape)
                .padding(2.dp)
                .clip(CircleShape)
                .background(Theme.card)
                .border(3.dp, Color.White, CircleShape),
        ) {
            Box(Modifier.matchParentSize().background(Theme.ink.copy(alpha = 0.06f)))
            AnimatedContent(item to number, transitionSpec = { (scaleIn(initialScale = 1.4f) + fadeIn()) togetherWith fadeOut() }) { (shown, _) ->
                if (shown != null) {
                    SceneCrop(img, shown, ring = ring, modifier = Modifier.size(size).clip(CircleShape))
                } else {
                    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                        Icon(symbol("magnifyingglass"), null, tint = Theme.inkSoft, modifier = Modifier.size(size * 0.36f))
                    }
                }
            }
        }
        if (number != null) {
            Box(Modifier.align(Alignment.BottomEnd).offset(x = 6.dp, y = 4.dp)) { NumberBadge(number, Theme.sun, size * 0.4f) }
        }
    }
}
