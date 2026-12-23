package com.karrarabdali.languages.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.LocalProgressStore
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.lessons.*
import com.karrarabdali.languages.models.*
import com.russhwolf.settings.Settings

// MARK: Vocabulary

@Composable
fun VocabularyTab() {
    val store = LocalCourseStore.current
    var part by rememberSaveable { mutableStateOf(Part.Scenes) }
    TabPage(chips = {
        ChipBar(
            Part.entries, part, { part = it },
            label = { if (it == Part.Scenes) T("Picture scenes") else T("Word lists") },
            symbol = { if (it == Part.Scenes) "photo" else "square.grid.2x2" },
        )
    }) {
        val level = store.currentLevel ?: return@TabPage
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TodayCard(level)
            Text(level.can(store.lang), style = Type.subheadline, color = Theme.inkSoft)
            when (part) {
                Part.Scenes -> CardGrid(minimum = 160.dp, spacing = 14.dp, count = level.vocabulary.size) { i ->
                    val entry = level.vocabulary[i]
                    NavigationLink(entry, enabled = entry.open) { SceneTile(entry, i + 1, level.id.tone) }
                }
                Part.Lists -> {
                    CardGrid(minimum = 160.dp, spacing = 14.dp, count = level.words.size) { i ->
                        val entry = level.words[i]
                        NavigationLink(entry) { WordListTile(entry, level.id.tone) }
                    }
                    if (level.words.isEmpty()) EmptyNote(T("No word lists in this level yet."))
                }
            }
        }
    }
}

enum class Part { Scenes, Lists }

/// A scene in the grid: its picture, number, title and how many of its words were heard.
@Composable
fun SceneTile(entry: UnitEntry, number: Int, tone: Color) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    var unit by remember(entry.id) { mutableStateOf(store.cachedUnit(entry.id)) }
    LaunchedEffect(entry.id) { if (unit == null && entry.open) unit = runCatching { store.unit(entry.id) }.getOrNull() }

    val title = when (val u = unit) {
        is SceneUnit -> u.title
        is AlphabetUnit -> u.title
        null -> entry.title ?: " "
    }
    val subtitle = when (val u = unit) {
        is SceneUnit -> u.t(store.lang)
        is AlphabetUnit -> u.t(store.lang)
        null -> entry.t?.invoke(store.lang) ?: " "
    }
    val fraction = run {
        val s = unit as? SceneUnit
        if (s == null || s.items.isEmpty()) return@run if (progress.sceneDone(entry.id)) 1.0 else 0.0
        if (progress.sceneDone(entry.id)) 1.0 else progress.heardWords(entry.id).size.toDouble() / s.items.size
    }
    Column(Modifier.fillMaxWidth().alpha(if (entry.open) 1f else 0.5f).cardSurface(radius = 18.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f)) {
            if (unit is AlphabetUnit) LetterTile((unit as AlphabetUnit).letters, Modifier.matchParentSize())
            else RemoteImage(store.asset("assets/scenes/${entry.id}-thumb.jpg"), Modifier.matchParentSize())
            Box(Modifier.align(Alignment.TopStart).padding(8.dp)) { NumberBadge(number, tone, size = 28.dp) }
            if (progress.sceneDone(entry.id)) {
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp).background(Color.White, RoundedCornerShape(12.dp))) {
                    Icon(symbol("checkmark.circle.fill"), null, tint = Theme.good, modifier = Modifier.fillMaxSize())
                }
            }
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Theme.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // the English course's titles are English already: no second line saying the same
            Text(if (subtitle.repeats(title)) " " else subtitle, style = Type.footnote, color = Theme.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            ProgressBar(fraction, tone = tone, height = 5.dp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/// The alphabet's tile.
@Composable
fun LetterTile(letters: List<Letter>, modifier: Modifier = Modifier) {
    // three letters of the course, its own letters first ("Ąą Ćć Ęę" in Polish, "Aa Bb Cc" in English)
    val own = letters.filter { it.special == true }
    val sample = (if (own.size >= 3) own else letters).take(3).joinToString(" ") { if (it.l.lowercase() == it.l) it.l else it.l + it.l.lowercase() }
    Box(
        modifier.background(Brush.linearGradient(listOf(Theme.sun, Theme.accent.copy(alpha = 0.8f)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            sample,
            style = TextStyle(
                fontSize = 30.sp, fontWeight = FontWeight.Black, color = Color.White,
                shadow = Shadow(Color.Black.copy(alpha = 0.2f), Offset(0f, 2f), 4f),
            ),
        )
    }
}

/// A word list: a mosaic of its first pictures, the topic and how many words were heard.
@Composable
fun WordListTile(entry: WordListEntry, tone: Color) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    var cards by remember(entry.id) { mutableStateOf<List<PictureCard>>(emptyList()) }
    LaunchedEffect(entry.id) {
        val list = runCatching { store.wordList(entry.id) }.getOrNull() ?: return@LaunchedEffect
        val all = list.groups.flatMap { it.items }.map { it.card }.filter { it != PictureCard.None }
        val paintings = all.filter { it !is PictureCard.Number }
        cards = (if (paintings.size >= 4) paintings else all).take(4)
    }
    Column(Modifier.fillMaxWidth().cardSurface(radius = 18.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f)) {
            if (cards.size >= 4) {
                Column(Modifier.matchParentSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (row in 0..1) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            WordPicture(cards[row * 2], Modifier.weight(1f).fillMaxHeight())
                            WordPicture(cards[row * 2 + 1], Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            } else {
                Box(Modifier.matchParentSize().background(tone.copy(alpha = 0.25f)))
            }
            Text(
                T("{n} words", n = entry.n), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Theme.ink,
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                    .background(Theme.card.copy(alpha = 0.88f), RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(entry.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Theme.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(entry.t(store.lang), style = Type.footnote, color = Theme.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            ProgressBar(progress.listSeen(entry.id).toDouble() / maxOf(entry.n, 1), tone = tone, height = 5.dp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

// MARK: Grammar

@Composable
fun GrammarTab() {
    val store = LocalCourseStore.current
    TabPage {
        val level = store.currentLevel ?: return@TabPage
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(T("Every rule with pictures, coloured endings and a game."), style = Type.subheadline, color = Theme.inkSoft)
            CardGrid(minimum = 320.dp, spacing = 12.dp, count = level.grammar.size, even = true) { i ->
                GrammarRow(level.grammar[i], i + 1, level.id.tone)
            }
        }
    }
}

@Composable
fun GrammarRow(entry: GrammarEntry, number: Int, tone: Color) {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    val name = entry.name(store.lang)
    val link: Any = entry.unit?.let { UnitGrammarLink(it, name) } ?: LessonLink(entry.id, name)
    // A scene's grammar is done or not, as on the website; a grammar lesson also has stars.
    val done = entry.unit?.let { progress.grammarDone(it) } ?: progress.lessonDone(entry.id)
    val stars = if (entry.unit == null) progress.stars(entry.id) else 0
    NavigationLink(link, enabled = entry.open, fill = true) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().alpha(if (entry.open) 1f else 0.5f).card(padding = 14.dp, radius = 18.dp),
        ) {
            NumberBadge(number, tone, size = 36.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Theme.ink)
                RichText(entry.ex, style = Type.subheadline, color = Theme.inkSoft, maxLines = 2)
                if (entry.unit != null) {
                    Box(Modifier.padding(top = 2.dp)) { Pill(T("With a picture scene"), symbol = "photo", tone = Theme.violet) }
                }
            }
            if (stars > 0) StarsView(stars, size = 11.dp)
            Icon(
                symbol(if (done) "checkmark.circle.fill" else "chevron.right"), null,
                tint = if (done) Theme.good else Theme.inkSoft, modifier = Modifier.size(if (done) 24.dp else 20.dp),
            )
        }
    }
}

// MARK: Skills

enum class Skill(val rawValue: String) {
    Listening("listening"), Reading("reading"), Speaking("speaking"), Writing("writing");

    /// "Listening", in the base language.
    val title: String get() = T(rawValue.replaceFirstChar { it.uppercase() })

    val symbol: String
        get() = when (this) {
            Listening -> "headphones"
            Reading -> "book"
            Speaking -> "bubble.left.and.bubble.right"
            Writing -> "pencil.line"
        }

    fun lessons(level: CourseLevel): List<LessonEntry> = when (this) {
        Listening -> level.listening
        Reading -> level.reading
        Speaking -> level.speaking
        Writing -> level.writing
    }
}

@Composable
fun SkillsTab() {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    // kept between launches, as @AppStorage("skill") in the iOS app
    var skill by remember { mutableStateOf(Skill.entries.firstOrNull { it.rawValue == Settings().getString("skill", "") } ?: Skill.Listening) }
    TabPage(chips = {
        ChipBar(Skill.entries, skill, { skill = it; Settings().putString("skill", it.rawValue) }, label = { it.title }, symbol = { it.symbol })
    }) {
        val level = store.currentLevel ?: return@TabPage
        val lessons = skill.lessons(level)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val done = lessons.count { progress.lessonDone(it.id) }
            Row {
                Text(T("{n} lessons", n = lessons.size), style = Type.subheadline, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                Spacer(Modifier.weight(1f))
                Text(T("{n} done", n = done), style = Type.subheadline, color = Theme.inkSoft)
            }
            ProgressBar(if (lessons.isEmpty()) 0.0 else done.toDouble() / lessons.size, tone = level.id.tone, modifier = Modifier.padding(bottom = 6.dp))
            CardGrid(count = lessons.size, even = true) { i ->
                val entry = lessons[i]
                NavigationLink(LessonLink(entry.id, entry.title), enabled = entry.open, fill = true, modifier = Modifier.alpha(if (entry.open) 1f else 0.5f)) {
                    LessonCard(
                        picture = entry.thumb?.let { store.asset(it) },
                        number = i + 1,
                        title = entry.title,
                        subtitle = entry.t(store.lang),
                        about = entry.about?.invoke(store.lang),
                        label = skill.title to skill.symbol,
                        minutes = entry.min,
                        tone = level.id.tone,
                        done = progress.lessonDone(entry.id),
                        stars = progress.stars(entry.id),
                    )
                }
            }
            if (lessons.isEmpty()) EmptyNote(T("No lessons of this kind in this level yet."))
        }
    }
}

// MARK: Exams

@Composable
fun ExamsTab() {
    val store = LocalCourseStore.current
    TabPage {
        val level = store.currentLevel ?: return@TabPage
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                T("Mock exams in the shape of the official certificate exam: timed parts, a score at the end."),
                style = Type.subheadline, color = Theme.inkSoft,
            )
            CardGrid(minimum = 320.dp, spacing = 12.dp, count = level.exams.size, even = true) { i ->
                val entry = level.exams[i]
                NavigationLink(entry, enabled = entry.open, fill = true) {
                    ExamRow(entry.id, entry.title(store.lang), level.id, entry.open)
                }
            }
            if (level.exams.isEmpty()) EmptyNote(T("No mock exams in this level yet."))
            OfficialExams(level.id)
        }
    }
}

/// The State Commission's own papers for one level, under a divider, as rows like our mock exams.
/// Each exam keeps the links to its official files inside it.
/// Their rights are not cleared yet (the website's tools/content/official_exams.py).
@Composable
fun OfficialExams(level: Level) {
    val store = LocalCourseStore.current
    var bank by remember { mutableStateOf<ExamBank?>(null) }
    LaunchedEffect(Unit) { bank = runCatching { store.examBank() }.getOrNull() }
    val b = bank ?: return
    val official = b.official ?: return
    val links = official.links
    if (!links.isNullOrEmpty() && b.official(level).isEmpty()) {
        // a course whose official tests we only link to (IELTS, TOEFL): one card per free page
        val mine = links.filter { it.levels?.contains(level) ?: true }
        if (mine.isEmpty()) return
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OfficialHeader(official, level)
            Text(
                T("These tests are on the official sites and open in a new tab. We link to them and do not copy them."),
                style = Type.footnote, fontWeight = FontWeight.SemiBold, color = Theme.ink,
                modifier = Modifier.fillMaxWidth().background(Theme.ink.copy(alpha = 0.05f), RoundedCornerShape(14.dp)).padding(12.dp),
            )
            CardGrid(minimum = 320.dp, spacing = 12.dp, count = mine.size, even = true) { OfficialLinkCard(mine[it], level) }
        }
        return
    }
    val list = b.official(level)
    // several exam makers (German): one group per maker, adults first
    val makers = list.mapNotNull { it.source?.publisher }.distinct()
    val onSites = (links ?: emptyList()).filter { it.levels?.contains(level) ?: true }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OfficialHeader(official, level)
        if (official.rights != ExamBank.Rights.Approved) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().background(Theme.ink.copy(alpha = 0.05f), RoundedCornerShape(14.dp)).padding(12.dp),
            ) {
                Icon(symbol("exclamationmark.shield"), null, tint = Theme.ink, modifier = Modifier.size(18.dp))
                Text(
                    if (makers.size > 1) T("For review only: the exam makers have not yet given permission to show their tests here. Do not publish them until they do.")
                    else T("For review only: the Commission has not yet given permission to show its papers here. Do not publish them until it does."),
                    style = Type.footnote, fontWeight = FontWeight.SemiBold, color = Theme.ink,
                )
            }
        }
        if (list.isEmpty()) {
            EmptyNote(T("The Commission has published no {level} papers. Official papers start at A2.", mapOf("level" to level.rawValue)))
        }
        if (makers.size > 1) {
            for (maker in makers) {
                val xs = list.filter { it.source?.publisher == maker }.sortedBy { if (it.youth == true) 1 else 0 }
                Text(maker, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Theme.ink, modifier = Modifier.padding(top = 8.dp))
                CardGrid(minimum = 320.dp, spacing = 12.dp, count = xs.size, even = true) { OfficialExamCard(xs[it]) }
            }
        } else {
            val adults = list.filter { it.youth != true }
            val young = list.filter { it.youth == true }
            CardGrid(minimum = 320.dp, spacing = 12.dp, count = adults.size, even = true) { OfficialExamCard(adults[it]) }
            if (young.isNotEmpty()) {
                Text(T("For children and young people"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Theme.ink, modifier = Modifier.padding(top = 8.dp))
                CardGrid(minimum = 320.dp, spacing = 12.dp, count = young.size, even = true) { OfficialExamCard(young[it]) }
            }
        }
        // the maker's tests on screen (Goethe): links, after the papers
        if (onSites.isNotEmpty()) {
            Text(T("On the official sites"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Theme.ink, modifier = Modifier.padding(top = 8.dp))
            CardGrid(minimum = 320.dp, spacing = 12.dp, count = onSites.size, even = true) { OfficialLinkCard(onSites[it], level) }
        }
    }
}

@Composable
private fun OfficialHeader(official: ExamBank.Official, level: Level) {
    val store = LocalCourseStore.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(top = 18.dp).semantics { heading() },
    ) {
        Dash(Modifier.weight(1f))
        Text(T("Official exams").uppercase(), style = Type.caption, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Theme.inkSoft, maxLines = 1)
        Dash(Modifier.weight(1f))
    }
    Text(T("Official {level} exams", mapOf("level" to level.rawValue)), style = display(20.sp, FontWeight.Bold), color = Theme.ink)
    Text(official.about(store.lang), style = Type.subheadline, color = Theme.inkSoft)
}

/// A test maker's free practice page (IELTS, TOEFL): a row like our mock exams that opens the page in
/// the browser. We link to these tests and never copy them.
@Composable
private fun OfficialLinkCard(link: ExamBank.Link, level: Level) {
    val store = LocalCourseStore.current
    val uri = LocalUriHandler.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth().card(padding = 14.dp, radius = 18.dp)
            .tappable(label = link.title(store.lang) + ". " + T("Open the test")) { runCatching { uri.openUri(link.url) } },
    ) {
        Box(Modifier.size(52.dp).background(level.tone.copy(alpha = 0.15f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            Icon(symbol("building.columns.fill"), null, tint = level.tone, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(link.title(store.lang), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Theme.ink)
            link.about?.let { Text(it(store.lang), style = Type.subheadline, color = Theme.inkSoft) }
        }
        Icon(symbol("link"), null, tint = Theme.inkSoft, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Dash(modifier: Modifier) {
    val hair = Theme.hair
    Canvas(modifier.height(2.dp)) {
        drawLine(hair, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = size.height,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
    }
}

/// One exam in the Exams tab, ours or official: its title, the best score, and a chevron. An official
/// paper also says what it is (sample test or past paper). Its official files are inside the exam,
/// so the list stays a list of exams to take.
@Composable
fun ExamRow(id: String, title: String, level: Level, open: Boolean, symbol: String = "checkmark.seal.fill") {
    val progress = LocalProgressStore.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth().alpha(if (open) 1f else 0.5f).card(padding = 14.dp, radius = 18.dp),
    ) {
        Box(Modifier.size(52.dp).background(level.tone.copy(alpha = 0.15f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            Icon(symbol(symbol), null, tint = level.tone, modifier = Modifier.size(28.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Theme.ink)
            val best = progress.examBest(id)
            val band = progress.examBand(id)
            when {
                !open -> Text(T("comingSoon"), style = Type.subheadline, color = Theme.inkSoft)
                band != null -> Text(
                    T(if (band.second == "toefl") "xm.bestScore" else "xm.bestBand", mapOf("n" to ExamBands.text(band.first))),
                    style = Type.subheadline, color = Theme.good,
                )
                best != null -> Text(T("Best: {n}%", n = kotlin.math.round(best * 100).toInt()), style = Type.subheadline, color = Theme.good)
                else -> Text(T("Not taken yet"), style = Type.subheadline, color = Theme.inkSoft)
            }
        }
        Icon(symbol("chevron.right"), null, tint = Theme.inkSoft)
    }
}

/// An official paper in the list: a row like our mock exams.
@Composable
fun OfficialExamCard(entry: ExamBank.Entry) {
    val store = LocalCourseStore.current
    NavigationLink(entry.exam, enabled = entry.open, fill = true) {
        ExamRow(entry.id, entry.title(store.lang), entry.level, entry.open, symbol = "building.columns.fill")
    }
}
