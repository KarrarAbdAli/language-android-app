package com.karrarabdali.languages.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.LocalProgressStore
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.models.*

/// A word list by topic: every word as a picture card in groups. Tap a card to hear the word.
@Composable
fun WordListScreen(entry: WordListEntry) {
    val store = LocalCourseStore.current
    Column(Modifier.fillMaxSize()) {
        ScreenBar(entry.title)
        Box(Modifier.weight(1f)) {
            AsyncContent(entry.id, load = { store.wordList(entry.id) }) { list ->
                CourseScript(list.level) { WordListBody(list) }
            }
        }
    }
}

@Composable
fun WordListBody(list: WordList) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    var group by remember(list.id) { mutableIntStateOf(0) }
    var selected by remember(list.id) { mutableStateOf<String?>(null) }
    // What the learner searches for, in Polish or in the translation.
    var query by remember(list.id) { mutableStateOf("") }

    val searching = fold(query).isNotEmpty()

    // Every word of the list that matches the search, each once.
    val found: List<Word> = remember(query, list, store.lang) {
        val q = fold(query)
        val seen = mutableSetOf<String>()
        list.groups.flatMap { it.items }.filter { word ->
            if (!seen.add(word.w)) return@filter false
            fold(Markup.plain(word.w)).contains(q) || fold(word.t(store.lang)).contains(q) || fold(word.t("en")).contains(q)
        }
    }

    DisposableEffect(Unit) { onDispose { Speaker.stop() } }

    Column(Modifier.fillMaxSize().paperBackground()) {
        ScriptChips(Modifier.padding(horizontal = 16.dp).padding(top = 4.dp))
        SearchField(query, { query = it }, T("wl.find"), Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        if (list.groups.size > 1 && !searching) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().background(Theme.paper).horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                list.groups.forEachIndexed { i, g ->
                    val on = group == i
                    Column(
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (on) Theme.ink else Theme.card)
                            .border(1.dp, if (on) Color.Transparent else Theme.hair, CircleShape)
                            .tappable { group = i }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        RichText(g.title, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = if (on) Theme.card else Theme.ink)
                        Text(g.t(store.lang), style = Type.caption2, color = (if (on) Theme.card else Theme.ink).copy(alpha = 0.75f))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Theme.hair))
        }
        if (searching || group < list.groups.size) {
            val words = if (searching) found else list.groups[group].items
            val seen = words.count { progress.progress.words["w:${list.id}:${it.w}"] != null }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row {
                        if (searching) {
                            Text(T("wl.found", n = words.size), style = Type.subheadline, color = Theme.inkSoft)
                        } else {
                            Text(T("{n} words", n = words.size) + " · " + T("tap to listen"), style = Type.subheadline, color = Theme.inkSoft, modifier = Modifier.weight(1f))
                            Text(
                                T("{n} heard", n = seen), style = Type.subheadline, fontWeight = FontWeight.SemiBold,
                                color = if (seen == words.size) Theme.good else Theme.inkSoft,
                            )
                        }
                    }
                }
                itemsIndexed(words, key = { i, w -> "${if (searching) -1 else group}:$i:${w.w}" }) { _, word ->
                    WordCard(word, selected = selected == word.w, heard = progress.progress.words["w:${list.id}:${word.w}"] != null) {
                        selected = word.w
                        Speaker.say(word.say ?: word.w, voice = store.voice)
                        progress.heard(list = list.id, word = word.w)
                    }
                }
            }
        }
    }
}

/// Lower case without accents, and ł as l, so "zolty" finds "żółty".
fun fold(text: String): String = text.withoutSpecialLetters.lowercase().trim()

/// A search field like the one SwiftUI's .searchable puts under the title.
@Composable
fun SearchField(text: String, onChange: (String) -> Unit, prompt: String, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().background(Theme.ink.copy(alpha = 0.06f), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Icon(symbol("magnifyingglass"), null, tint = Theme.inkSoft, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) Text(prompt, style = Type.body, color = Theme.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                text, onChange, singleLine = true,
                textStyle = Type.body.copy(color = Theme.ink).let { if (Arabic.has(text)) courseField(it) else it },
                cursorBrush = SolidColor(Theme.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (text.isNotEmpty()) {
            // as the system search field's clear button; a screen reader clears the text with its own editing
            Box(Modifier.size(28.dp).clip(CircleShape).tappable { onChange("") }.clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
                Icon(symbol("xmark.circle.fill"), null, tint = Theme.inkSoft, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/// A word's picture card: the picture, the word with its gender, its forms and meaning.
@Composable
fun WordCard(word: Word, selected: Boolean = false, heard: Boolean = false, tap: () -> Unit) {
    val store = LocalCourseStore.current
    val shape = RoundedCornerShape(18.dp)
    val sayHint = T("Says the word")
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(3.dp, shape, ambientColor = Color.Black.copy(alpha = 0.05f), spotColor = Color.Black.copy(alpha = 0.05f))
            .clip(shape)
            .background(if (selected) Theme.tintSun else Theme.card)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) Theme.sun else Theme.hair, shape)
            .tappable(onClick = tap)
            .semantics(mergeDescendants = true) { onClick(sayHint) { tap(); true } },
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            WordPicture(word.card, Modifier.matchParentSize())
            if (heard) {
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).background(Color.White, CircleShape)) {
                    Icon(symbol("checkmark.circle.fill"), null, tint = Theme.good, modifier = Modifier.fillMaxSize())
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                RichText(word.w, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold), color = Theme.ink, modifier = Modifier.weight(1f, fill = false))
                word.k.gender?.let { GenderMark(it.rawValue, size = 13.dp) }
                if (word.a != null) ArticleTag(word.a, word.plural == true)
            }
            Rom(word.rom, size = 13.sp)
            word.f?.let { RichText(it, style = Type.caption, color = Theme.inkSoft, maxLines = 2) }
            Text(word.gloss(store.lang), style = Type.footnote, color = Theme.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
            word.hint?.only(store.lang)?.let { Box(Modifier.padding(top = 4.dp)) { HintLine(it) } }
        }
    }
}

/// English: the article said before a noun, as a small tag next to it ("a", "an", "no a/an", "plural"),
/// so the word itself stays clean. Polish shows the gender mark in the same place.
@Composable
fun ArticleTag(article: String?, plural: Boolean = false) {
    val none = article.isNullOrEmpty()
    val text = if (plural) T("art.plural") else if (none) T("art.none") else article!!
    Text(
        text, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Theme.inkSoft,
        modifier = Modifier.border(1.dp, Theme.inkSoft.copy(alpha = 0.4f), CircleShape).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/// The other country's word: "US: sidewalk" under pavement, or "UK: pavement" with the American accent.
fun otherWord(us: String?, alt: String?): String? = when {
    us != null -> T("US: {w}", mapOf("w" to us))
    alt != null -> T("UK: {w}", mapOf("w" to alt))
    else -> null
}

/// The line under a word: its translation, and the other country's word. A translation that only says
/// the word again (English words read in English) is left out.
fun wordGloss(word: String, translation: String, us: String?, alt: String?): String {
    val same = listOfNotNull(Markup.plain(word), us, alt).any { translation.repeats(it) }
    return listOfNotNull(translation.takeUnless { same }, otherWord(us, alt)).joinToString(" · ")
}

fun Word.gloss(lang: String): String = wordGloss(w, t(lang), us, alt)
fun SceneItem.gloss(lang: String): String = wordGloss(w, t(lang), us, alt)
