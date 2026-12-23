package com.karrarabdali.languages.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.CourseStore
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.design.*
import com.karrarabdali.languages.lessons.*
import com.karrarabdali.languages.models.ExamEntry
import com.karrarabdali.languages.models.UnitEntry
import com.karrarabdali.languages.models.WordListEntry

/// The app: four tabs, as on the website's course page. Every tab starts with the level cards.
@Composable
fun RootView() {
    val store = LocalCourseStore.current
    var tab by rememberSaveable { mutableStateOf(Tab.Vocabulary) }

    when (val phase = store.phase) {
        CourseStore.Phase.Loading -> Column(
            Modifier.fillMaxSize().paperBackground(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            CircularProgressIndicator(color = Theme.accent)
            Text(T("Loading the course"), style = Type.subheadline, color = Theme.inkSoft)
        }
        is CourseStore.Phase.Failed -> Box(Modifier.fillMaxSize().paperBackground().safeDrawingPadding()) {
            var server by remember { mutableStateOf(false) }
            Unavailable(T("Can't reach the course"), "wifi.exclamationmark", phase.message) {
                PrimaryButton(T("Try again"), Modifier.widthIn(max = 260.dp)) { store.reload() }
                SecondaryButton("Server address", Modifier.widthIn(max = 260.dp)) { server = true }
            }
            if (server) ServerSheet { server = false }
        }
        // a new course or accent starts the tabs afresh, so no screen keeps the last course's files
        CourseStore.Phase.Ready -> key(store.code, store.accent) {
            // the first launch asks which language to learn and which the learner speaks
            if (!store.chosen) LanguagePicker(first = true) {}
            // Each tab keeps its own stack of screens, as each iOS tab has its own NavigationStack.
            val stacks = remember { Tab.entries.associateWith { Navigator() } }
            val nav = stacks.getValue(tab)
            val choose = { t: Tab -> if (t == tab) nav.stack.clear() else tab = t }
            val page = @Composable {
                CompositionLocalProvider(LocalNavigator provides nav) {
                    TabRoot(tab.title()) {
                        when (tab) {
                            Tab.Vocabulary -> VocabularyTab()
                            Tab.Grammar -> GrammarTab()
                            Tab.Skills -> SkillsTab()
                            Tab.Exams -> ExamsTab()
                        }
                    }
                }
            }
            // inside a scene, list, lesson or exam the tabs step aside to give the picture and the work room
            val tabsShown = nav.stack.isEmpty()
            BoxWithConstraints(Modifier.fillMaxSize().paperBackground()) {
                if (maxWidth >= 840.dp) {
                    // a wide window (a desktop, a tablet held sideways): the tabs in a rail on the left
                    Row(Modifier.fillMaxSize()) {
                        if (tabsShown) {
                            NavigationRail(
                                containerColor = Theme.card,
                                modifier = Modifier.fillMaxHeight(),
                                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
                            ) {
                                Spacer(Modifier.height(12.dp))
                                for (t in Tab.entries) {
                                    NavigationRailItem(
                                        selected = t == tab,
                                        onClick = { choose(t) },
                                        icon = { Icon(symbol(t.symbol), null) },
                                        label = { Text(t.title(), fontSize = 12.sp, maxLines = 1) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = Theme.accent,
                                            selectedTextColor = Theme.accent,
                                            indicatorColor = Theme.accent.copy(alpha = 0.12f),
                                            unselectedIconColor = Theme.inkSoft,
                                            unselectedTextColor = Theme.inkSoft,
                                        ),
                                    )
                                }
                            }
                            Box(Modifier.width(1.dp).fillMaxHeight().background(Theme.hair))
                        }
                        Box(Modifier.weight(1f).fillMaxHeight()) { page() }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f)) { page() }
                        if (tabsShown) {
                            NavigationBar(containerColor = Theme.card, tonalElevation = 0.dp) {
                                for (t in Tab.entries) {
                                    NavigationBarItem(
                                        selected = t == tab,
                                        onClick = { choose(t) },
                                        icon = { Icon(symbol(t.symbol), null) },
                                        label = { Text(t.title(), fontSize = 11.sp, maxLines = 1) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Theme.accent,
                                            selectedTextColor = Theme.accent,
                                            indicatorColor = Theme.accent.copy(alpha = 0.12f),
                                            unselectedIconColor = Theme.inkSoft,
                                            unselectedTextColor = Theme.inkSoft,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

enum class Tab(val symbol: String) {
    Vocabulary("photo.on.rectangle.angled"),
    Grammar("textformat.abc"),
    Skills("ear.badge.waveform"),
    Exams("checkmark.seal");

    fun title(): String = when (this) {
        Vocabulary -> T("Vocabulary")
        Grammar -> T("Grammar")
        Skills -> T("Skills")
        Exams -> T("Exams")
    }
}

/// One tab: its own stack of screens, the level cards, then the tab's content. Every screen a tab
/// opens is listed here, so links only carry the entry they open.
@Composable
fun TabRoot(title: String, content: @Composable () -> Unit) {
    val nav = LocalNavigator.current
    var settings by remember { mutableStateOf(false) }
    BackHandler(enabled = nav.stack.isNotEmpty()) { nav.pop() }
    AnimatedContent(
        targetState = nav.stack.lastOrNull(),
        transitionSpec = {
            val forward = nav.stack.size >= nav.lastSize
            nav.lastSize = nav.stack.size
            if (forward) (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 6 } + fadeOut())
            else (slideInHorizontally { -it / 6 } + fadeIn()) togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
        },
        modifier = Modifier.fillMaxSize(),
    ) { link ->
        Box(Modifier.fillMaxSize().paperBackground()) {
            when (link) {
                null -> Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
                    ) {
                        Text(title, style = Type.largeTitle, color = Theme.ink, modifier = Modifier.weight(1f).semantics { heading() })
                        IconCircle("gearshape", T("Settings")) { settings = true }
                    }
                    Box(Modifier.weight(1f)) { content() }
                }
                is UnitEntry -> UnitScreen(link)
                is WordListEntry -> WordListScreen(link)
                is LessonLink -> LessonScreen(link)
                is UnitGrammarLink -> UnitGrammarScreen(link)
                is ExamEntry -> ExamScreen(link)
                is ReviewLink -> ReviewScreen(link)
                else -> {}
            }
        }
    }
    if (settings) SettingsSheet { settings = false }
}

/// A round icon button for a bar: settings, close, back.
@Composable
fun IconCircle(symbol: String, label: String, size: Dp = 44.dp, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(size).clip(CircleShape).tappable(label = label, onClick = onClick),
    ) {
        Icon(symbol(symbol), null, tint = Theme.ink, modifier = Modifier.size(24.dp))
    }
}

/// The bar at the top of a screen a tab opened: back, the title, and the screen's own buttons.
@Composable
fun ScreenBar(title: String, actions: @Composable RowScope.() -> Unit = {}) {
    val nav = LocalNavigator.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().background(Theme.paper).statusBarsPadding().height(52.dp).padding(horizontal = 4.dp),
    ) {
        IconCircle("chevron.left", T("Back")) { nav.pop() }
        Text(
            title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink, maxLines = 1,
            // an Arabic title too stands beside the back button
            textAlign = TextAlign.Left, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() },
        )
        actions()
    }
}

/// A tab's stack of open screens, as a SwiftUI NavigationStack's path: each screen is the link
/// that opened it (a UnitEntry, a LessonLink ...), and RootView's TabRoot draws the one on top.
class Navigator {
    val stack: SnapshotStateList<Any> = mutableStateListOf()
    internal var lastSize = 0

    fun push(link: Any) {
        stack.add(link)
    }

    fun pop() {
        if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
    }
}

val LocalNavigator = compositionLocalOf { Navigator() }

/// Opens the screen for `value` when tapped, as SwiftUI's NavigationLink(value:).
@Composable
fun NavigationLink(value: Any, modifier: Modifier = Modifier, enabled: Boolean = true, fill: Boolean = false, content: @Composable () -> Unit) {
    val nav = LocalNavigator.current
    Box(modifier.tappable(enabled = enabled) { nav.push(value) }, propagateMinConstraints = fill) { content() }
}

/// Opens a lesson: its id and title, for the screen to load it.
data class LessonLink(val id: String, val title: String)

/// The scrolling page of a tab: the level cards scroll away, the chips stay pinned under the title.
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TabPage(chips: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        item { LevelStrip() }
        if (chips != null) {
            stickyHeader {
                Box(Modifier.fillMaxWidth().background(Theme.paper).padding(vertical = 8.dp)) { chips() }
            }
        }
        item {
            Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 30.dp)) { content() }
        }
    }
}

/// A grid that is one column on a phone and more on a tablet. With `even`, the cards of a row are
/// as tall as the tallest one (a `NavigationLink` around a card then needs `fill`).
@Composable
fun CardGrid(minimum: Dp = 300.dp, spacing: Dp = 16.dp, count: Int, even: Boolean = false, item: @Composable (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = maxOf(1, ((maxWidth + spacing) / (minimum + spacing)).toInt())
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            for (start in 0 until count step columns) {
                val level = even && columns > 1
                Row(if (level) Modifier.height(IntrinsicSize.Min) else Modifier, horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    for (i in start until start + columns) {
                        Box(if (level) Modifier.weight(1f).fillMaxHeight() else Modifier.weight(1f), propagateMinConstraints = level) { if (i < count) item(i) }
                    }
                }
            }
        }
    }
}

/// Android's back button and gesture; the desktop has the back arrow only.
@Composable
expect fun BackHandler(enabled: Boolean = true, onBack: () -> Unit)
