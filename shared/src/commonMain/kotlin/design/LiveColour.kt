package com.karrarabdali.languages.design

import com.karrarabdali.languages.models.FormEnding

/// What colours the learner's own text: word forms to their tag (v, m, f, n, pl) and the forms with
/// a coloured ending. Keys are lowercase. (The rest of LiveColour comes with the writing lessons.)
data class TextColours(
    val tags: Map<String, String> = emptyMap(),
    val ends: Map<String, List<FormEnding>> = emptyMap(),
)
