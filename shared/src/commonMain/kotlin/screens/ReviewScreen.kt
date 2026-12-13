package com.karrarabdali.languages.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.LocalProgressStore
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.models.*
import com.karrarabdali.languages.quiz.OptionButton
import com.karrarabdali.languages.quiz.OptionState
import com.karrarabdali.languages.quiz.QuizResult
import kotlin.random.Random

/// Opens the daily review of a level.
data class ReviewLink(val level: Level)

/// The daily review, as on the website: ten words from the level's scenes, the ones missed first.
/// Each is a close-up from its scene with four words of that scene to choose from.
@Composable
fun ReviewScreen(link: ReviewLink) {
    val store = LocalCourseStore.current
    Column(Modifier.fillMaxSize()) {
        ScreenBar(T("Daily review"))
        Box(Modifier.weight(1f)) {
            AsyncContent(link.level.rawValue, load = {
                val level = store.course?.levels?.firstOrNull { it.id == link.level }
                val out = mutableListOf<SceneUnit>()
                for (entry in level?.vocabulary ?: emptyList()) {
                    if (entry.open && entry.id != "alphabet") store.scene(entry.id)?.let { out.add(it) }
                }
                out.toList()
            }) { scenes ->
                ReviewBody(scenes)
            }
        }
    }
}

/// A word to name: its scene, its index there, and the four choices (indexes in the same scene).
data class ReviewRound(val scene: Int, val item: Int, val options: List<Int>)

@Composable
fun ReviewBody(scenes: List<SceneUnit>) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    var rounds by remember { mutableStateOf<List<ReviewRound>>(emptyList()) }
    var step by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<Int?>(null) }

    val stars = run {
        val share = if (rounds.isEmpty()) 0.0 else right.toDouble() / rounds.size
        if (share >= 0.9) 3 else if (share >= 0.6) 2 else 1
    }

    // Ten words: missed ones first, then new ones, then the ones known well (as in the scene games).
    fun deal() {
        val pool = scenes.indices.flatMap { s -> scenes[s].items.indices.map { s to it } }
        val scored = pool.shuffled().map { (s, i) ->
            val box = progress.box(scenes[s].id, scenes[s].items[i].w)
            val priority = box?.let { if (it == 0) -1.0 else it.toDouble() } ?: 0.0
            (s to i) to priority + Random.nextDouble(0.0, 0.9)
        }
        rounds = scored.sortedBy { it.second }.take(REVIEW_SIZE).map { it.first }.shuffled().map { (s, i) ->
            val items = scenes[s].items
            // not a word that is in the close-up too, and no word twice
            val seen = mutableSetOf(Markup.plain(items[i].w))
            val others = items.indices
                .filter { it != i && !items[i].shows(items[it]) }
                .shuffled()
                .filter { seen.add(Markup.plain(items[it].w)) }
                .take(3)
            ReviewRound(s, i, (listOf(i) + others).shuffled())
        }
        step = 0
        right = 0
        picked = null
    }

    fun answer(i: Int, r: ReviewRound) {
        if (picked != null) return
        val scene = scenes[r.scene]
        val ok = i == r.item
        picked = i
        if (ok) right += 1
        progress.mark(scene.id, scene.items[r.item].w, ok)
        Speaker.say(scene.items[r.item].w, voice = store.voice)
    }

    fun state(i: Int, r: ReviewRound): OptionState {
        val p = picked ?: return OptionState.Idle
        if (i == r.item) return OptionState.Right
        return if (i == p) OptionState.Wrong else OptionState.Dim
    }

    LaunchedEffect(Unit) { if (rounds.isEmpty()) deal() }
    DisposableEffect(Unit) { onDispose { Speaker.stop() } }

    Box(Modifier.fillMaxSize().paperBackground().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            // on a tablet or a wide window the answers stay a readable width, as in the lessons
            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(20.dp).navigationBarsPadding().animateContentSize(),
        ) {
            when {
                scenes.isEmpty() -> EmptyNote(T("There are no scenes to review in this level yet."))
                rounds.isNotEmpty() && step >= rounds.size -> QuizResult(right, rounds.size, stars, again = ::deal)
                step < rounds.size -> {
                    val r = rounds[step]
                    val scene = scenes[r.scene]
                    val item = scene.items[r.item]
                    Text(T("Ten words from your scenes. The ones you missed come first."), style = Type.subheadline, color = Theme.inkSoft)
                    ProgressBar(step.toDouble() / rounds.size, tone = scene.level.tone, height = 8.dp)
                    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                        key(step) { Loupe(scene.img, item, size = 190.dp, tone = scene.level.tone, ring = true) }
                    }
                    Text(
                        T("Word {n} of {total}", mapOf("total" to rounds.size), n = step + 1) + " · " + T("What is this?"),
                        style = Type.headline, color = Theme.ink,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        r.options.forEachIndexed { k, i ->
                            OptionButton(state(i, r), enabled = picked == null, action = { answer(i, r) }) {
                                Box(
                                    Modifier.size(24.dp).background(Theme.ink.copy(alpha = 0.06f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("${k + 1}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Theme.inkSoft)
                                }
                                Spacer(Modifier.width(12.dp))
                                RichText(scene.items[i].w, style = Type.body.copy(fontWeight = FontWeight.SemiBold))
                            }
                        }
                    }
                    picked?.let { p ->
                        val slots = mapOf("w" to item.w, "tr" to item.t(store.lang))
                        val ok = p == r.item
                        RoundFeedback(
                            right = ok,
                            text = Markup.plain(if (ok) T("Yes! {w} means {tr}.", slots) else T("This is {w} ({tr}).", slots)),
                            last = step + 1 >= rounds.size,
                        ) {
                            picked = null
                            step += 1
                        }
                    }
                }
            }
        }
    }
}

private const val REVIEW_SIZE = 10
