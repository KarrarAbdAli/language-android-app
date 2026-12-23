package com.karrarabdali.languages.models

import kotlinx.serialization.Serializable

/// roles.json: the colour for each job an ending can do, and the gender symbols. The same in every course.
/// schema/roles.schema.json.
@Serializable
data class Roles(
    val v: Int,
    /// Keyed by the role used in markup: {acc:ę}, [m:kot].
    val roles: Map<String, Role>,
    val symbols: Map<String, RoleSymbol>,
)

@Serializable
data class Role(
    val family: String,
    val name: Localized,
    /// The grammar term.
    val term: Localized,
    val color: RoleColor,
    /// A key of `symbols`.
    val symbol: String? = null,
    /// The term in each course language.
    val local: Map<String, String>? = null,
    /// Its name in one course, by the course's code, where a case does another job there (Arabic).
    val nameIn: Map<String, Localized>? = null,
) {
    /// The role's name in a course: its own, else the general one.
    fun nameIn(course: String): Localized = nameIn?.get(course) ?: name
}

@Serializable
data class RoleColor(
    /// #rrggbb
    val light: String,
    val dark: String,
)

@Serializable
data class RoleSymbol(
    val file: String,
    val name: Localized,
)
