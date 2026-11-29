package com.rumpinzx.app.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await

/**
 * Data per pengguna di Firestore:
 * users/{uid}/favorites/{trackId}, users/{uid}/history/{autoId}, users/{uid}/playlists/{playlistId}
 */
object UserRepository {
    private val db get() = FirebaseFirestore.getInstance()
    private fun user(uid: String) = db.collection("users").document(uid)

    private fun Track.toMap(): Map<String, Any> = mapOf(
        "id" to id, "title" to title, "artist" to artist, "album" to album, "albumId" to albumId,
        "coverUrl" to coverUrl, "audioUrl" to audioUrl, "durationSec" to durationSec, "licenseUrl" to licenseUrl
    )

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.toTrack() = Track(
        id = this["id"] as? String ?: "", title = this["title"] as? String ?: "",
        artist = this["artist"] as? String ?: "", album = this["album"] as? String ?: "",
        albumId = this["albumId"] as? String ?: "", coverUrl = this["coverUrl"] as? String ?: "",
        audioUrl = this["audioUrl"] as? String ?: "", durationSec = (this["durationSec"] as? Number)?.toInt() ?: 0,
        licenseUrl = this["licenseUrl"] as? String ?: ""
    )

    // ---- Favorit ----
    suspend fun favorites(uid: String): List<Track> =
        user(uid).collection("favorites").orderBy("addedAt", Query.Direction.DESCENDING).get().await()
            .documents.mapNotNull { it.data?.toTrack() }

    suspend fun setFavorite(uid: String, track: Track, fav: Boolean) {
        val ref = user(uid).collection("favorites").document(track.id)
        if (fav) ref.set(track.toMap() + ("addedAt" to Timestamp.now())).await() else ref.delete().await()
    }

    // ---- Riwayat ----
    suspend fun addHistory(uid: String, track: Track) {
        user(uid).collection("history").add(track.toMap() + ("playedAt" to Timestamp.now())).await()
    }

    suspend fun history(uid: String, limit: Long = 50): List<Track> =
        user(uid).collection("history").orderBy("playedAt", Query.Direction.DESCENDING).limit(limit).get().await()
            .documents.mapNotNull { it.data?.toTrack() }

    suspend fun clearHistory(uid: String) {
        val docs = user(uid).collection("history").get().await().documents
        docs.forEach { it.reference.delete().await() }
    }

    // ---- Daftar tunggu Premium ----
    suspend fun isOnWaitlist(uid: String): Boolean =
        user(uid).get().await().getBoolean("premiumWaitlist") ?: false

    suspend fun joinWaitlist(uid: String) {
        user(uid).set(mapOf("premiumWaitlist" to true), com.google.firebase.firestore.SetOptions.merge()).await()
    }

    // ---- Playlist ----
    suspend fun playlists(uid: String): List<Playlist> =
        user(uid).collection("playlists").orderBy("createdAt").get().await().documents.map { d ->
            @Suppress("UNCHECKED_CAST")
            val list = (d.get("tracks") as? List<Map<String, Any?>>) ?: emptyList()
            Playlist(d.id, d.getString("name") ?: "Playlist", list.map { it.toTrack() })
        }

    suspend fun createPlaylist(uid: String, name: String): String {
        val ref = user(uid).collection("playlists").document()
        ref.set(mapOf("name" to name.trim(), "tracks" to emptyList<Any>(), "createdAt" to Timestamp.now())).await()
        return ref.id
    }

    suspend fun renamePlaylist(uid: String, id: String, name: String) {
        user(uid).collection("playlists").document(id).update("name", name.trim()).await()
    }

    suspend fun deletePlaylist(uid: String, id: String) {
        user(uid).collection("playlists").document(id).delete().await()
    }

    suspend fun savePlaylistTracks(uid: String, id: String, tracks: List<Track>) {
        user(uid).collection("playlists").document(id).update("tracks", tracks.map { it.toMap() }).await()
    }
}
