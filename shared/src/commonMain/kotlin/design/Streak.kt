package com.karrarabdali.languages.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.data.LocalProgressStore
import com.karrarabdali.languages.data.ProgressStore
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.models.CourseLevel
import com.karrarabdali.languages.screens.NavigationLink
import com.karrarabdali.languages.screens.ReviewLink
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.DayOfWeek

/// The top of the Vocabulary tab, as on the website: the streak (days in a row and the last seven
/// days) and the daily review of the level's scenes.
@Composable
fun TodayCard(level: CourseLevel) {
    val hasScenes = level.vocabulary.any { it.open && it.id != "alphabet" }
    Column(Modifier.fillMaxWidth().card(padding = 16.dp, radius = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StreakRow()
        if (hasScenes) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Theme.hair))
            NavigationLink(ReviewLink(level.id)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val tone = level.id.tone
                    Box(Modifier.size(42.dp).background(tone.copy(alpha = 0.15f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(symbol("arrow.triangle.2.circlepath"), null, tint = tone, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(T("vocab.reviewCard"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Theme.ink)
                        Text(T("vocab.reviewHow"), style = Type.footnote, color = Theme.inkSoft)
                    }
                    Icon(symbol("chevron.right"), null, tint = Theme.inkSoft, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/// Days in a row with a flame, what to do today, and the last seven days (today outlined). A day
/// counts once something is practised: a word answered, a step, lesson or exam finished.
@Composable
fun StreakRow() {
    val store = LocalCourseStore.current
    val progress = LocalProgressStore.current
    val flame = hex("#D9692A")
    val lit = hex("#B9531B")
    val n = progress.streak
    val today = progress.practisedToday
    val title = if (n > 0) T("{n} days in a row", n = n) else T("Start a streak today")
    val note = if (today) T("Done for today. See you tomorrow!") else if (n > 0) T("Practise today to keep it going.") else T("Learn a little every day.")
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.clearAndSetSemantics { contentDescription = "$title. $note" },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(42.dp).background(if (n > 0) flame.copy(alpha = 0.15f) else Theme.ink.copy(alpha = 0.06f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(symbol("flame.fill"), null, tint = if (n > 0) flame else Theme.inkSoft, modifier = Modifier.size(24.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = display(18.sp), color = Theme.ink)
                Text(note, style = Type.footnote, color = Theme.inkSoft)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            val now = ProgressStore.today()
            for (k in -6..0) {
                val day = now.minus(-k, DateTimeUnit.DAY)
                val on = progress.practised(day)
                val shape = RoundedCornerShape(9.dp)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 32.dp)
                        .background(if (on) lit else Theme.ink.copy(alpha = 0.06f), shape)
                        .then(if (k == 0) Modifier.border(2.dp, Theme.ink, shape) else Modifier),
                ) {
                    Text(narrowWeekday(day, store.lang), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Theme.inkSoft)
                }
            }
        }
    }
}

/// The day's one-letter name in the learner's language: M T W T F S S, П В С Ч П С Н.
fun narrowWeekday(day: LocalDate, lang: String): String {
    val names = when (lang) {
        "uk" -> "ПВСЧПСН"
        "pl" -> "PWŚCPSN"
        "de" -> "MDMDFSS"
        "es" -> "LMXJVSD"
        "fr" -> "LMMJVSD"
        else -> "MTWTFSS"
    }
    val i = DayOfWeek.entries.indexOf(day.dayOfWeek)
    return names[i].toString()
}
