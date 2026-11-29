package com.rumpinzx.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Lirik dari LRCLIB (layanan lirik terbuka, tanpa API key). Hasil bisa kosong bila lagu tidak ada. */
object LyricsApi {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    suspend fun fetch(title: String, artist: String): List<LyricLine> = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://lrclib.net/api/search?track_name=${enc(title)}&artist_name=${enc(artist)}")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            conn.setRequestProperty("User-Agent", "RumpinZx/1.0")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val arr = JSONArray(body)
            if (arr.length() == 0) return@withContext emptyList()
            val o = arr.getJSONObject(0)
            val synced = o.optString("syncedLyrics")
            if (synced.isNotBlank() && synced != "null") parseLrc(synced)
            else o.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
                ?.lines()?.map { LyricLine(-1, it) } ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun parseLrc(lrc: String): List<LyricLine> {
        val re = Regex("""\[(\d+):(\d+(?:\.\d+)?)](.*)""")
        return lrc.lines().mapNotNull { line ->
            val m = re.matchEntire(line.trim()) ?: return@mapNotNull null
            val ms = (m.groupValues[1].toLong() * 60_000 + (m.groupValues[2].toDouble() * 1000).toLong())
            LyricLine(ms, m.groupValues[3].trim())
        }
    }
}
