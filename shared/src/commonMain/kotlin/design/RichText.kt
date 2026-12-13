package com.karrarabdali.languages.design

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.karrarabdali.languages.data.LocalCourseStore
import com.karrarabdali.languages.models.Markup
import com.russhwolf.settings.Settings

/// Course-language text with its endings and gendered words in their colours from roles.json.
/// Also used for translations and "Why?" notes, which may carry the same marks.
@Composable
fun RichText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.body,
    color: Color = Theme.ink,
    gap: String? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        richText(text, gap), modifier = modifier, style = style, color = color,
        maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    )
}

/// The marked text as styled text: each coloured run in its role's colour and bold.
@Composable
fun richText(text: String, gap: String? = null): AnnotatedString {
    val store = LocalCourseStore.current
    val accent = Theme.accent
    val inkSoft = Theme.inkSoft
    val colours = Markup.runs(text).map { run -> run.role?.let { key -> if (key.isEmpty()) accent else store.role(key)?.composeColor ?: accent } }
    return buildAnnotatedString {
        for ((run, colour) in Markup.runs(text).zip(colours)) {
            val parts = run.text.split("___")
            parts.forEachIndexed { i, part ->
                val piece = Learner.fill(part)
                if (colour != null) withStyle(SpanStyle(color = colour, fontWeight = FontWeight.Bold)) { append(piece) } else append(piece)
                if (i < parts.size - 1) {
                    // An empty gap is a line of underscores: an underline under spaces is not
                    // drawn at the start or end of a line. A filled gap underlines its word.
                    val style = if (gap == null) SpanStyle(color = inkSoft, fontWeight = FontWeight.Bold)
                    else SpanStyle(color = accent, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)
                    withStyle(style) { append(gap ?: "______") }
                }
            }
        }
    }
}

/// The learner's own name, which speaking lessons put where a text says @name.
object Learner {
    val name: String
        get() = Settings().getString("name", "").trim().ifEmpty { "Ty" }

    fun fill(text: String): String = text.replace("@name", name)
}
