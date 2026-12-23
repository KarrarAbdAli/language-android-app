package com.karrarabdali.languages.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.*
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.models.*
import com.karrarabdali.languages.quiz.OptionButton
import com.karrarabdali.languages.quiz.OptionState
import com.karrarabdali.languages.quiz.QuizResult
import kotlinx.coroutines.delay

// The Arabic alphabet page: a letter with its shapes in a word, and the game "Find the letter", as on the
// website (learn.js pageAlphabet). The page itself is `AlphabetScreen`.

enum class AlphabetPart { Letters, Game }

/// The example word with its letter in the accent colour, still joined to the letters round it.
fun markedArabicLetter(word: String, letter: String, accent: Color): AnnotatedString = buildAnnotatedString {
    val cut = Arabic.around(Markup.plain(word), letter)
    if (cut == null) {
        append(Markup.plain(word))
    } else {
        append(cut.first)
        append(cut.second)
        addStyle(SpanStyle(color = accent), cut.first.length, cut.first.length + cut.second.length)
        append(cut.third)
    }
}

/// The chosen letter: big, with its name, how it sounds, its shapes in a word and a word that uses it.
@Composable
fun ArabicLetterHero(letter: Letter?, intro: String, modifier: Modifier = Modifier) {
    val store = LocalCourseStore.current
    Box(modifier.fillMaxWidth().heightIn(min = 132.dp).background(Theme.tintSun).padding(16.dp), contentAlignment = Alignment.Center) {
        if (letter == null) {
            Text(intro, style = Type.callout, color = Theme.ink, modifier = Modifier.fillMaxWidth())
            return@Box
        }
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(letter.l, fontSize = 50.sp, fontWeight = FontWeight.Bold, color = Theme.accent, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 64.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(letter.name, style = Type.headline, color = Theme.ink)
                        // the name in Latin letters always: it is what the learner calls the letter
                        letter.rom?.let { Text(it, style = Type.body, color = Theme.inkSoft) }
                    }
                    Text(letter.sound(store.lang), style = Type.footnote, color = Theme.ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (letter.card != PictureCard.None) {
                    val shape = RoundedCornerShape(18.dp)
                    WordPicture(
                        letter.card,
                        Modifier.size(92.dp).clip(shape).border(1.dp, Theme.hair, shape).semantics { contentDescription = Markup.plain(letter.w) },
                    )
                }
            }
            LetterShapes(letter.l)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                SpeakButton(letter.w, size = 34.dp)
                Text(markedArabicLetter(letter.w, letter.l, Theme.accent), style = display(24.sp, FontWeight.Bold), color = Theme.ink)
                Text(letter.t(store.lang), style = Type.subheadline, color = Theme.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
    }
}

/// A letter alone, first, in the middle and last, from the right. A letter that never joins the next one has two.
@Composable
private fun LetterShapes(letter: String) {
    val shapes = remember(letter) { Arabic.shapes(letter) }
    if (shapes.isEmpty()) return
    CourseDirection {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            for (shape in shapes) {
                val round = RoundedCornerShape(14.dp)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f).clip(round).background(Theme.card).border(1.dp, Theme.hair, round).padding(horizontal = 4.dp, vertical = 5.dp),
                ) {
                    Text(shape.text, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                    Text(
                        when (shape.key) {
                            "alpha.first" -> T("alpha.first")
                            "alpha.middle" -> T("alpha.middle")
                            "alpha.last" -> T("alpha.last")
                            else -> T("alpha.alone")
                        },
                        style = Type.caption, color = Theme.inkSoft, maxLines = 1,
                    )
                }
            }
        }
    }
    if (Arabic.neverJoins(letter)) Text(T("alpha.noJoin"), style = Type.footnote, color = Theme.inkSoft)
}

/// "Find the letter": hear a letter's name and pick it from four. Letters with the same shape and other dots
/// stand side by side.
@Composable
fun LetterGame(unit: AlphabetUnit) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    val rounds = remember(unit.id) { WordRounds() }
    var picked by remember(unit.id) { mutableStateOf<Letter?>(null) }
    val letters = unit.letters
    val target = rounds.target?.let { letters[it] }

    fun start() {
        // missed letters first, then new ones, as in the word games
        val scored = letters.indices.map { i -> i to ((progress.box(unit.id, letters[i].l)?.let { if (it == 0) -1.0 else it.toDouble() } ?: 0.0) + kotlin.random.Random.nextDouble(0.0, 0.9)) }
        picked = null
        rounds.start(scored.sortedBy { it.second }.take(WordRounds.size).map { it.first }.shuffled())
    }
    LaunchedEffect(unit.id) { start() }
    LaunchedEffect(target) {
        if (target == null) return@LaunchedEffect
        delay(300)
        Speaker.say(target.name, store.voice)
    }
    val options = remember(target) {
        if (target == null) return@remember emptyList()
        val pool = letters.filter { it != target }
        val twins = pool.filter { it.l in Arabic.twins(target.l) }.shuffled()
        ((twins + pool.filter { it !in twins }.shuffled()).take(3) + target).shuffled()
    }

    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(16.dp).navigationBarsPadding(),
        ) {
            BlockTitle(T("alpha.gameTitle"), "ear")
            Text(T("alpha.gameDesc"), style = Type.subheadline, color = Theme.inkSoft)
            if (rounds.done) {
                QuizResult(rounds.right, rounds.total, rounds.stars, ::start)
            } else if (target != null) {
                ProgressBar(rounds.step.toDouble() / maxOf(rounds.total, 1), tone = unit.level.tone, height = 8.dp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SpeakButton(target.name, size = 56.dp)
                    Text(T("alpha.which"), style = display(20.sp, FontWeight.Bold), color = Theme.ink)
                }
                for (row in options.chunked(2)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (o in row) {
                            val chosen = picked
                            val state = if (chosen == null) OptionState.Idle else if (o == target) OptionState.Right else if (o == chosen) OptionState.Wrong else OptionState.Dim
                            OptionButton(state, enabled = chosen == null, modifier = Modifier.weight(1f), action = {
                                picked = o
                                val right = o == target
                                val slots = mapOf<String, Any>("l" to target.l, "name" to target.name, "w" to target.w, "t" to target.t(store.lang))
                                rounds.answer(right, if (right) T("alpha.yes", slots) else T("alpha.no", slots))
                                progress.mark(unit.id, target.l, right)
                                Speaker.say(target.w, store.voice)
                            }) {
                                Text(o.l, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Theme.ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
                rounds.result?.let { right ->
                    RoundFeedback(right, rounds.note, rounds.last) {
                        picked = null
                        rounds.next()
                        if (rounds.done) progress.finishGame(SceneGame.Find.rawValue, unit.id, rounds.stars)
                    }
                }
            }
        }
    }
}
