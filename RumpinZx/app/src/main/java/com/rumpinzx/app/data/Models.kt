package com.rumpinzx.app.data

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String,
    val coverUrl: String,
    val audioUrl: String,
    val durationSec: Int,
    val licenseUrl: String = ""
)

data class Album(
    val id: String,
    val name: String,
    val artist: String,
    val coverUrl: String
)

data class Playlist(
    val id: String,
    val name: String,
    val tracks: List<Track>
)

data class LyricLine(val timeMs: Long, val text: String)

data class Category(val label: String, val tags: String, val search: String = "")

val Categories = listOf(
    Category("TikTok", tags = "dance,electronic"),
    Category("Pop", tags = "pop"),
    Category("DJ", tags = "house,club"),
    Category("Remix", tags = "remix"),
    Category("Indonesia", tags = "", search = "indonesia"),
    Category("Barat", tags = "rock,hiphop")
)
