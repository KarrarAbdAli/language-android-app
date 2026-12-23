package com.karrarabdali.languages.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.design.*
import kotlinx.coroutines.launch

/// The steps of the language screen.
enum class PickStep { Learn, Speak, Accent }

/// The language the learner learns, the language they speak, and the accent where a course has more
/// than one (English: British or American), each with its flag. It opens by itself on the first launch
/// and later from Settings. The website (learn.js languageSheet) and the iOS app have the same screen.
@Composable
fun LanguagePicker(first: Boolean = false, start: PickStep = PickStep.Learn, onClose: () -> Unit) {
    val store = LocalCourseStore.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(start) }
    var course by remember { mutableStateOf(store.code) }
    var lang by remember { mutableStateOf(store.lang) }
    var accent by remember { mutableStateOf(store.accent) }
    // each course's accents, read from its course.json when it is picked
    val accents = remember { mutableStateMapOf<String, List<String>>().apply { store.course?.accents?.let { put(store.code, it) } } }
    var busy by remember { mutableStateOf(false) }
    val steps = if (accents[course] == null) listOf(PickStep.Learn, PickStep.Speak) else PickStep.entries.toList()
    val at = steps.indexOf(step).coerceAtLeast(0)
    val last = at == steps.size - 1

    fun next() = scope.launch {
        if (step == PickStep.Learn && accents[course] == null) {
            busy = true
            store.accents(course)?.let { accents[course] = it }
            busy = false
        }
        val now = if (accents[course] == null) listOf(PickStep.Learn, PickStep.Speak) else PickStep.entries.toList()
        val i = now.indexOf(step)
        if (i < now.size - 1) {
            val nextStep = now[i + 1]
            if (nextStep == PickStep.Speak) {
                val ok = store.languages(course).map { it.code }
                if (lang !in ok) ok.firstOrNull()?.let { lang = it }
            }
            if (nextStep == PickStep.Accent) {
                val list = accents[course].orEmpty()
                if (accent !in list) accent = list.firstOrNull()
            }
            step = nextStep
            return@launch
        }
        Speaker.stop()
        store.choose(course, lang, if (accents[course] == null) null else accent)
        onClose()
    }

    Dialog(
        onDismissRequest = { if (!first) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !first, dismissOnClickOutside = false),
    ) {
        Column(Modifier.fillMaxSize().background(Theme.paper).safeDrawingPadding()) {
            Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp)) {
                if (!first) TextButton(onClose, Modifier.align(Alignment.CenterStart)) { Text(T("Cancel"), color = Theme.accent, fontSize = 17.sp) }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .widthIn(max = 720.dp).align(Alignment.CenterHorizontally).padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                StepDots(steps.size, at)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        when (step) {
                            PickStep.Learn -> T("lp.learnTitle")
                            PickStep.Speak -> T("lp.speakTitle")
                            PickStep.Accent -> if (course == "es") T("lp.accentTitle.es") else T("lp.accentTitle")
                        },
                        style = display(30.sp), color = Theme.ink,
                    )
                    Text(
                        when (step) {
                            PickStep.Learn -> T("lp.learnLede")
                            PickStep.Speak -> T("lp.speakLede")
                            PickStep.Accent -> if (course == "es") T("lp.accentLede.es") else T("lp.accentLede")
                        },
                        style = Type.callout, color = Theme.inkSoft,
                    )
                }
                AnimatedContent(step, transitionSpec = { fadeIn() togetherWith fadeOut() }) { s ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (s) {
                            PickStep.Learn -> for (info in store.catalog?.courses.orEmpty()) {
                                val name = info.name(store.lang)
                                val sub = listOfNotNull(name.takeIf { it != info.native }, if (info.ready) T("lp.levels") else T("soon")).joinToString(" · ")
                                val flag = if (info.code == store.code) store.accent?.let { regionOf(it) } ?: info.flag else info.flag
                                ChoiceCard(course == info.code, info.ready, big = true, onPick = { course = info.code }) {
                                    LanguageFlag(flag, info.native, 46.dp)
                                    TwoLines(info.native, sub)
                                }
                            }
                            PickStep.Speak -> {
                                val ok = store.languages(course).map { it.code }.toSet()
                                for (base in store.catalog?.baseLanguages.orEmpty()) {
                                    val can = base.code in ok
                                    val sub = when {
                                        !can && base.ready -> T("lp.notYet")
                                        !can -> T("soon")
                                        base.name == base.native -> null
                                        else -> base.name
                                    }
                                    ChoiceCard(lang == base.code, can, onPick = { lang = base.code }) {
                                        LanguageFlag(base.flag, base.native, 34.dp)
                                        TwoLines(base.native, sub)
                                    }
                                }
                            }
                            PickStep.Accent -> {
                                val list = accents[course].orEmpty()
                                for (tag in list) {
                                    ChoiceCard(accent == tag, true, big = true, onPick = { accent = tag }) {
                                        LanguageFlag(regionOf(tag), tag, 46.dp)
                                        TwoLines(accentName(tag), accentPlace(tag))
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    for (tag in list) {
                                        SecondaryButton(T("lp.hear", mapOf("accent" to accentName(tag))), Modifier.weight(1f), symbol = "play.fill") {
                                            Speaker.say(SAMPLES[tag.take(2)] ?: "", tag)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).align(Alignment.CenterHorizontally)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                if (at > 0) SecondaryButton(T("lp.back"), Modifier.width(120.dp)) { step = steps[at - 1] }
                Spacer(Modifier.weight(1f))
                PrimaryButton(
                    if (!last) T("lp.continue") else if (first) T("lp.start") else T("lp.save"),
                    Modifier.widthIn(min = 180.dp).width(200.dp),
                    enabled = !busy,
                ) { next() }
            }
        }
    }
}

/// The same sentence in both accents, so the difference is the voice alone.
private val SAMPLES = mapOf(
    "en" to "Hello! Would you like a glass of water? It is on the table.",
    "es" to "¡Hola! ¿Quieres un vaso de agua? Está en la mesa.",
)

/// "en-GB" -> "gb", the flag of an accent.
fun regionOf(tag: String): String? = tag.split("-").getOrNull(1)?.lowercase()

/// "British", "American": an accent's name.
fun accentName(tag: String): String = when (tag) {
    "en-GB" -> T("accent.en-GB")
    "en-US" -> T("accent.en-US")
    "es-ES" -> T("accent.es-ES")
    "es-419" -> T("accent.es-419")
    else -> tag
}

/// What an accent brings: its voice and its words.
fun accentPlace(tag: String): String? = when (tag) {
    "en-GB" -> T("lp.where.en-GB")
    "en-US" -> T("lp.where.en-US")
    "es-ES" -> T("lp.where.es-ES")
    "es-419" -> T("lp.where.es-419")
    else -> null
}

@Composable
private fun RowScope.TwoLines(top: String, bottom: String?) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(top, style = Type.headline, color = Theme.ink)
        if (!bottom.isNullOrEmpty()) Text(bottom, style = Type.subheadline, color = Theme.inkSoft)
    }
}

/// One choice as a card: the flag, the names, and a tick when it is the one picked.
@Composable
private fun ChoiceCard(selected: Boolean, enabled: Boolean, big: Boolean = false, onPick: () -> Unit, label: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f).clip(shape)
            .background(if (selected) Theme.accent.copy(alpha = 0.08f) else Theme.card)
            .border(if (selected) 2.dp else 1.dp, if (selected) Theme.accent else Theme.hair, shape)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onPick)
            .semantics { this.selected = selected }
            .heightIn(min = if (big) 78.dp else 60.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        label()
        Icon(
            symbol(if (selected) "checkmark.circle.fill" else "circle"), null,
            tint = if (selected) Theme.accent else Theme.hair, modifier = Modifier.size(24.dp),
        )
    }
}

/// Where the learner is in the steps.
@Composable
private fun StepDots(count: Int, at: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 0 until count) {
            val width by animateDpAsState(if (i == at) 34.dp else 22.dp)
            Box(
                Modifier.width(width).height(6.dp).clip(CircleShape)
                    .background(if (i == at) Theme.accent else if (i < at) Theme.accent.copy(alpha = 0.45f) else Theme.hair),
            )
        }
    }
}

/// A language's flag ("pl" is 🇵🇱), or its first letter in a circle where no one flag stands for it
/// (Arabic: ع, not the ا of its article).
@Composable
fun LanguageFlag(code: String?, native: String, size: Dp = 30.dp) {
    // "ar" is the language here; as a country code it would be Argentina
    val emoji = if (code == "ar") null else flagEmoji(code)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (emoji != null) {
            Text(emoji, fontSize = (size.value * 0.78f).sp)
        } else {
            val letter = (if (native.startsWith("ال")) native.drop(2) else native).take(1)
            Box(Modifier.matchParentSize().clip(CircleShape).background(Theme.tintSun), contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(letter, fontSize = (size.value * 0.5f).sp, fontWeight = FontWeight.Bold, color = Theme.ink)
                }
            }
        }
    }
}

/// "pl" -> 🇵🇱, from the two regional indicator letters.
fun flagEmoji(code: String?): String? {
    if (code == "419") return "🌎" // Latin America: no one flag stands for it
    if (code == null || code.length != 2) return null
    val sb = StringBuilder()
    for (c in code.uppercase()) {
        if (c !in 'A'..'Z') return null
        val cp = 0x1F1E6 + (c - 'A')
        sb.append(Char(0xD83C)).append(Char(0xDDE6 + (cp - 0x1F1E6)))
    }
    return sb.toString()
}
