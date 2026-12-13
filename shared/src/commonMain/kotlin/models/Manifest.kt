package com.karrarabdali.languages.models

import kotlinx.serialization.Serializable

/// manifest.json: every file of this API version with its size and hash, and the packs to download
/// for offline use. Read it first. schema/manifest.schema.json.
@Serializable
data class Manifest(
    val v: Int,
    /// "v1"
    val api: String,
    /// Where asset paths start, relative to the manifest's own address (or a full URL).
    val assetBase: String,
    /// Every JSON file, relative to the API folder.
    val files: Map<String, FileEntry>,
    /// Every picture, symbol and recording the files name.
    val assets: Map<String, FileEntry>,
    /// Per course: core (needed by every level), A1 ... C2, and audio.
    val packs: Map<String, Map<String, Pack>>,
)

@Serializable
data class FileEntry(
    val bytes: Int,
    /// First 16 hex digits of the file's SHA-1. A new hash means a new file.
    val hash: String,
)

@Serializable
data class Pack(
    /// Download size of the whole pack.
    val bytes: Int,
    val files: List<String>,
    val assets: List<String>,
)
