package com.karrarabdali.languages.models

import kotlinx.serialization.Serializable

/// catalog.json: every course, base language and level. schema/catalog.schema.json.
@Serializable
data class Catalog(
    val v: Int,
    val baseLanguages: List<BaseLanguage>,
    val courses: List<CourseInfo>,
    val levels: List<LevelInfo>,
)

/// A language the course can be explained in.
@Serializable
data class BaseLanguage(
    val code: String,
    val name: String,
    val native: String,
    /// The flag shown with it in pickers (ISO 3166, "gb"); none for Arabic, which shows its first letter.
    val flag: String? = null,
    /// "ltr" or "rtl"
    val dir: String,
    val ready: Boolean,
) {
    val id: String get() = code
}

/// A language that can be learned.
@Serializable
data class CourseInfo(
    val code: String,
    val name: Localized,
    val native: String,
    val flag: String? = null,
    val ready: Boolean,
    /// The base languages the course is ready for; without it, every ready one.
    val bases: List<String>? = null,
) {
    val id: String get() = code
}

@Serializable
data class LevelInfo(
    val id: Level,
    val name: Localized,
)
