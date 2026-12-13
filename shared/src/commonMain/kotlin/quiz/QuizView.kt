package com.karrarabdali.languages.quiz

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.design.*
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor

// The questions of every quiz come next (QuestionView, ChoiceView, GapView ...), ported from the
// iOS app's QuizView.swift. These pieces are already used by the scene games.

@Composable
fun QuizResult(right: Int, total: Int, stars: Int, again: () -> Unit) {
    ResultCard(
        stars = stars,
        title = if (stars == 3) T("Excellent!") else if (stars == 2) T("Well done!") else T("Done! Try again for more stars."),
        text = T("{n} of {total} right on the first try", mapOf("total" to total), n = right),
    ) {
        SecondaryButton(T("Try again"), Modifier.widthIn(max = 260.dp), onClick = again)
    }
}

/// The end of a quiz, game or talk: stars, a title, one line, and the buttons for what comes next.
@Composable
fun ResultCard(stars: Int, title: String, text: String, actions: @Composable ColumnScope.() -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth().card(padding = 0.dp).padding(vertical = 24.dp, horizontal = 8.dp),
    ) {
        StarsView(stars, size = 34.dp)
        Text(title, style = display(24.sp), color = Theme.ink, textAlign = TextAlign.Center)
        Text(text, style = Type.subheadline, color = Theme.inkSoft, textAlign = TextAlign.Center)
        actions()
    }
}

/// An answer button: plain, then green if right, red if chosen and wrong.
enum class OptionState { Idle, Right, Wrong, Dim }

@Composable
fun OptionButton(state: OptionState, enabled: Boolean = true, action: () -> Unit, label: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val fill = when (state) {
        OptionState.Right -> Theme.good.copy(alpha = 0.12f)
        OptionState.Wrong -> Theme.bad.copy(alpha = 0.12f)
        else -> Theme.card
    }
    val stroke = when (state) {
        OptionState.Right -> Theme.good
        OptionState.Wrong -> Theme.bad
        else -> Theme.hair
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (state == OptionState.Dim) 0.55f else 1f)
            .clip(shape)
            .background(fill)
            .border(if (state == OptionState.Idle || state == OptionState.Dim) 1.dp else 2.dp, stroke, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = action)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        CompositionLocalProvider(
            LocalTextStyle provides TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
            LocalContentColor provides Theme.ink,
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) { label() }
        }
        when (state) {
            OptionState.Right -> Icon(symbol("checkmark.circle.fill"), null, tint = Theme.good, modifier = Modifier.size(22.dp))
            OptionState.Wrong -> Icon(symbol("xmark.circle.fill"), null, tint = Theme.bad, modifier = Modifier.size(22.dp))
            else -> {}
        }
    }
}

/// Polish letters that many keyboards lack, to tap into a typed answer.
@Composable
fun LetterKeys(onLetter: (String) -> Unit, letters: List<String> = listOf("ą", "ć", "ę", "ł", "ń", "ó", "ś", "ź", "ż")) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (letter in letters) {
            val shape = RoundedCornerShape(8.dp)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 34.dp, height = 38.dp)
                    .clip(shape)
                    .background(Theme.card)
                    .border(1.dp, Theme.hair, shape)
                    .clickable(role = Role.Button) { onLetter(letter) },
            ) {
                Text(letter, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
            }
        }
    }
}
