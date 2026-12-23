package com.karrarabdali.languages.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.LocalProgressStore
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.models.Arabic
import com.karrarabdali.languages.models.Markup
import com.karrarabdali.languages.models.SceneUnit
import com.karrarabdali.languages.quiz.LetterRow
import com.karrarabdali.languages.quiz.OptionButton
import com.karrarabdali.languages.quiz.OptionState

/// The three word games of a scene, as on the website.
enum class SceneGame(val rawValue: String) {
    Find("find"), Name("name"), Spell("spell");

    val title: String
        get() = when (this) {
            Find -> T("Find it")
            Name -> T("Name it")
            Spell -> T("Spell it")
        }

    val symbol: String
        get() = when (this) {
            Find -> "ear"
            Name -> "eye"
            Spell -> "pencil"
        }

    /// What to do, with the name of the language being learned: "... Polish letters too."
    val how: String
        get() = when (this) {
            Find -> T("Hear a word. Tap its number in the picture.")
            Name -> T("Look at the close-up. Pick the right word.")
            Spell -> T("Hear the word and type it, {lang} letters too.")
        }

    companion object {
        fun from(raw: String): SceneGame = entries.firstOrNull { it.rawValue == raw } ?: Find
    }
}

/// The rounds of a game: eight words, one answer each, then Next.
class WordRounds {
    companion object {
        const val size = 8
    }

    var order by mutableStateOf<List<Int>>(emptyList())
        private set
    var step by mutableIntStateOf(0)
        private set
    /// Answered right this game.
    var right by mutableIntStateOf(0)
        private set
    /// The answer of this round: null while the learner thinks.
    var result by mutableStateOf<Boolean?>(null)
        private set
    /// What to say about the answer: right, or what the word was.
    var note by mutableStateOf("")
        private set
    /// Words answered right in this game: their dots get a green ring.
    var rightItems by mutableStateOf<Set<Int>>(emptySet())
        private set

    val target: Int? get() = if (step < order.size) order[step] else null
    val done: Boolean get() = order.isNotEmpty() && step >= order.size
    val total: Int get() = order.size
    val last: Boolean get() = step + 1 >= order.size

    val stars: Int
        get() {
            val share = if (order.isEmpty()) 0.0 else right.toDouble() / order.size
            return if (share >= 0.9) 3 else if (share >= 0.6) 2 else 1
        }

    fun start(items: List<Int>) {
        order = items
        step = 0
        right = 0
        result = null
        rightItems = emptySet()
    }

    fun answer(ok: Boolean, note: String) {
        val target = target
        if (result != null || target == null) return
        this.note = note
        result = ok
        if (ok) {
            right += 1
            rightItems = rightItems + target
        }
    }

    fun next() {
        if (result == null) return
        step += 1
        result = null
        note = ""
    }
}

/// The three games side by side as chips, with the best stars of each.
@Composable
fun GamePicker(unit: String, selection: SceneGame, onSelect: (SceneGame) -> Unit, tone: Color) {
    val progress = LocalProgressStore.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (game in SceneGame.entries) {
            val on = game == selection
            val color = if (on) Color.White else Theme.ink
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(if (on) Theme.ink else Theme.card)
                    .border(1.dp, if (on) Color.Transparent else Theme.hair, CircleShape)
                    .clickable(role = Role.Tab) { onSelect(game) }
                    .semantics { selected = on }
                    .padding(horizontal = 8.dp),
            ) {
                Icon(symbol(game.symbol), null, tint = color, modifier = Modifier.size(15.dp))
                Text(game.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (progress.gameStars(game.rawValue, unit) > 0) {
                    Icon(symbol("star.fill"), null, tint = if (on) Color.White else Theme.sun, modifier = Modifier.size(10.dp))
                }
            }
        }
    }
}

/// Under the picture during a game: what to do, and the word once it is answered.
@Composable
fun GamePanel(scene: SceneUnit, game: SceneGame, rounds: WordRounds, shown: Boolean, tone: Color, show: () -> Unit, say: () -> Unit) {
    val store = LocalCourseStore.current
    Column {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().background(Theme.card)
                .then(if (LocalScript.current.arabic) Modifier.heightIn(min = 126.dp).padding(vertical = 8.dp) else Modifier.height(96.dp))
                .padding(horizontal = 16.dp),
        ) {
            val t = rounds.target
            if (t != null) {
                val item = scene.items[t]
                val answered = rounds.result != null
                if (game == SceneGame.Find) {
                    Box(Modifier.size(60.dp).background(tone.copy(alpha = 0.14f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(symbol("ear.fill"), null, tint = tone, modifier = Modifier.size(28.dp))
                    }
                } else {
                    Loupe(scene.img, item, size = 72.dp, tone = tone, ring = true)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(prompt(game, rounds), style = Type.caption, fontWeight = FontWeight.SemiBold, color = Theme.inkSoft)
                    if (answered || (game == SceneGame.Find && shown)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            RichText(item.w, style = display(22.sp), color = Theme.ink, maxLines = 1)
                            item.g?.let { GenderMark(it.rawValue, 16.dp) }
                        }
                        if (answered) Rom(item.rom)
                        if (answered) Text(item.t(store.lang), style = Type.subheadline, color = Theme.inkSoft, maxLines = 1)
                    } else if (game == SceneGame.Find) {
                        Text(
                            T("Show the word"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Theme.ink.copy(alpha = 0.08f))
                                .clickable(role = Role.Button, onClick = show).padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    } else {
                        Text(
                            if (game == SceneGame.Name) T("What is this?") else T("Type the word you hear"),
                            fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Theme.ink,
                        )
                    }
                }
                if (game != SceneGame.Name || answered) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(44.dp).clip(CircleShape).background(Theme.accent.copy(alpha = 0.12f))
                            .tappable(label = T("Hear the word again"), onClick = say),
                    ) {
                        Icon(symbol("speaker.wave.2.fill"), null, tint = Theme.accent, modifier = Modifier.size(20.dp))
                    }
                }
            } else {
                Icon(symbol("star.fill"), null, tint = Theme.sun, modifier = Modifier.size(26.dp))
                Text(if (rounds.done) T("Game finished") else game.how, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Theme.ink, modifier = Modifier.weight(1f))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Theme.hair))
    }
}

private fun prompt(game: SceneGame, rounds: WordRounds): String {
    val round = T("Word {n} of {total}", mapOf("total" to rounds.total), n = minOf(rounds.step + 1, rounds.total))
    return when (game) {
        SceneGame.Find -> "$round · " + T("Where is it?")
        SceneGame.Name -> "$round · " + T("Close-up")
        SceneGame.Spell -> "$round · " + T("Hear it, then type it")
    }
}

/// The right or wrong line after an answer, and the button to the next word.
@Composable
fun RoundFeedback(right: Boolean, text: String, last: Boolean, next: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
                .background(if (right) Theme.good.copy(alpha = 0.12f) else Theme.tintSun, RoundedCornerShape(14.dp))
                .padding(12.dp),
        ) {
            Icon(
                symbol(if (right) "checkmark.circle.fill" else "lightbulb.fill"), null,
                tint = if (right) Theme.good else Theme.sun, modifier = Modifier.size(20.dp).padding(top = 1.dp),
            )
            Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
        }
        PrimaryButton(if (last) T("See my score") else T("Next word"), symbol = "arrow.right", onClick = next)
    }
}

/// "Name it": four words from the scene; pick the one in the close-up.
@Composable
fun NameItOptions(scene: SceneUnit, rounds: WordRounds, answer: (Int) -> Unit) {
    var picked by remember { mutableStateOf<Int?>(null) }
    val target = rounds.target
    val options = remember(target, rounds.order) {
        picked = null
        if (target == null) return@remember emptyList()
        // not a word that is in the close-up too, and no word twice
        val items = scene.items
        val seen = mutableSetOf(Markup.plain(items[target].w))
        val others = items.indices
            .filter { it != target && !items[target].shows(items[it]) }
            .shuffled()
            .filter { seen.add(Markup.plain(items[it].w)) }
            .take(3)
        (listOf(target) + others).shuffled()
    }
    fun state(i: Int): OptionState {
        if (rounds.result == null) return OptionState.Idle
        if (i == rounds.target) return OptionState.Right
        return if (i == picked) OptionState.Wrong else OptionState.Dim
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.forEachIndexed { k, i ->
            OptionButton(state(i), enabled = rounds.result == null, action = {
                if (rounds.result == null) {
                    picked = i
                    answer(i)
                }
            }) {
                Box(Modifier.size(24.dp).background(Theme.ink.copy(alpha = 0.06f), CircleShape), contentAlignment = Alignment.Center) {
                    Text("${k + 1}", style = badge(13.sp), color = Theme.inkSoft)
                }
                Spacer(Modifier.width(12.dp))
                RichText(scene.items[i].w, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold), color = Theme.ink)
            }
        }
    }
}

/// "Spell it": type the word heard, with the Polish letters as keys and a hint.
@Composable
fun SpellItBox(scene: SceneUnit, rounds: WordRounds, check: (String) -> Unit) {
    val store = LocalCourseStore.current
    val focus = LocalFocusManager.current
    var text by remember(rounds.target) { mutableStateOf("") }
    var hint by remember(rounds.target) { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    val open = rounds.result == null
    fun submit() {
        val typed = text.trim()
        if (!open || typed.isEmpty()) return
        focus.clearFocus()
        check(typed)
    }
    val stroke = when (rounds.result) {
        true -> Theme.good
        false -> Theme.bad
        null -> if (typing) Theme.accent else Theme.hair
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { if (open) text = it },
                readOnly = !open,
                singleLine = true,
                placeholder = { Text(T("Type the {lang} word"), color = Theme.inkSoft) },
                textStyle = courseField(TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = stroke, unfocusedBorderColor = stroke,
                    focusedContainerColor = Theme.card, unfocusedContainerColor = Theme.card,
                    cursorColor = Theme.accent,
                ),
                modifier = Modifier.weight(1f).onFocusChanged { typing = it.isFocused },
            )
            PrimaryButton(T("Check"), Modifier.width(110.dp), enabled = open && text.isNotBlank(), onClick = { submit() })
        }
        LetterRow { if (open) text += it }
        val t = rounds.target
        if (open && t != null) {
            if (hint) {
                val item = scene.items[t]
                // the letters to type: an Arabic word without its vowel marks
                val word = Arabic.bare(Markup.plain(item.w))
                Text(
                    T("It means \"{tr}\". It starts with {first} and has {n} letters.", mapOf("tr" to item.t(store.lang), "first" to word.take(1).uppercase()), n = word.length),
                    style = Type.subheadline, color = Theme.inkSoft,
                )
            } else {
                Text(
                    T("Hint"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Theme.ink.copy(alpha = 0.08f))
                        .clickable(role = Role.Button) { hint = true }.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/// Without the Polish special letters, for an "almost right" answer: ą→a, ł→l and so on. Arabic: without vowel
/// marks, and any alif for أ إ آ, ه for ة, ي for ى.
val String.withoutSpecialLetters: String
    get() = (if (Arabic.has(this)) Arabic.plainLetters(this) else this).map { plainLetters[it] ?: it }.joinToString("")

private val plainLetters: Map<Char, Char> = buildMap {
    val from = "łŁąćęńóśźżĄĆĘŃÓŚŹŻáàâäãåçčďéèêëěíìîïňñòôöõřšťúùûüůýÿžÁÀÂÄÃÅÇČĎÉÈÊËĚÍÌÎÏŇÑÒÔÖÕŘŠŤÚÙÛÜŮÝŽ"
    val to = "lLacenoszzACENOSZZaaaaaaccdeeeeeiiiinnoooorstuuuuuyyzAAAAAACCDEEEEEIIIINNOOOORSTUUUUUYZ"
    for (i in from.indices) put(from[i], to[i])
}
