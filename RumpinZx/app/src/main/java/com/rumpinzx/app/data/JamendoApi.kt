package com.rumpinzx.app.data

import com.rumpinzx.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Katalog musik legal: Jamendo (lisensi Creative Commons, streaming resmi lewat API).
 * Butuh JAMENDO_CLIENT_ID di local.properties.
 */
object JamendoApi {
    private const val BASE = "https://api.jamendo.com/v3.0"

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private suspend fun get(path: String, params: String): JSONObject = withContext(Dispatchers.IO) {
        require(BuildConfig.JAMENDO_CLIENT_ID.isNotBlank()) {
            "JAMENDO_CLIENT_ID belum diisi di local.properties"
        }
        val url = URL("$BASE/$path/?client_id=${BuildConfig.JAMENDO_CLIENT_ID}&format=json&$params")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        try {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    private fun parseTracks(json: JSONObject): List<Track> {
        val arr = json.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<Track>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val audio = o.optString("audio")
            if (audio.isBlank() || !o.optBoolean("audiodownload_allowed", true) && audio.isBlank()) continue
            out += Track(
                id = o.getString("id"),
                title = o.optString("name"),
                artist = o.optString("artist_name"),
                album = o.optString("album_name"),
                albumId = o.optString("album_id"),
                coverUrl = o.optString("album_image").ifBlank { o.optString("image") },
                audioUrl = audio,
                durationSec = o.optInt("duration"),
                licenseUrl = o.optString("license_ccurl")
            )
        }
        return out
    }

    suspend fun byCategory(c: Category, limit: Int = 30, offset: Int = 0): List<Track> {
        val p = StringBuilder("limit=$limit&offset=$offset&order=popularity_week&audioformat=mp32&imagesize=400")
        if (c.tags.isNotBlank()) p.append("&fuzzytags=${enc(c.tags.replace(',', '+'))}")
        if (c.search.isNotBlank()) p.append("&search=${enc(c.search)}")
        return parseTracks(get("tracks", p.toString()))
    }

    suspend fun popular(limit: Int = 30): List<Track> =
        parseTracks(get("tracks", "limit=$limit&order=popularity_month&audioformat=mp32&imagesize=400"))

    suspend fun search(query: String, limit: Int = 40): List<Track> =
        parseTracks(get("tracks", "limit=$limit&search=${enc(query)}&audioformat=mp32&imagesize=400"))

    suspend fun similarByTag(tags: String, limit: Int = 20): List<Track> =
        parseTracks(get("tracks", "limit=$limit&fuzzytags=${enc(tags)}&order=popularity_total&audioformat=mp32&imagesize=400"))

    suspend fun albums(limit: Int = 20): List<Album> {
        val json = get("albums", "limit=$limit&order=popularity_month&imagesize=400")
        val arr = json.optJSONArray("results") ?: return emptyList()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Album(o.getString("id"), o.optString("name"), o.optString("artist_name"), o.optString("image"))
        }
    }

    suspend fun albumTracks(albumId: String): List<Track> {
        val json = get("albums/tracks", "id=$albumId&audioformat=mp32&imagesize=400")
        val arr = json.optJSONArray("results") ?: return emptyList()
        if (arr.length() == 0) return emptyList()
        val album = arr.getJSONObject(0)
        val cover = album.optString("image")
        val name = album.optString("name")
        val artist = album.optString("artist_name")
        val tracks = album.optJSONArray("tracks") ?: return emptyList()
        return (0 until tracks.length()).mapNotNull {
            val o = tracks.getJSONObject(it)
            val audio = o.optString("audio")
            if (audio.isBlank()) null else Track(
                id = o.getString("id"), title = o.optString("name"), artist = artist,
                album = name, albumId = albumId, coverUrl = cover, audioUrl = audio,
                durationSec = o.optInt("duration"), licenseUrl = o.optString("license_ccurl")
            )
        }
    }
}
