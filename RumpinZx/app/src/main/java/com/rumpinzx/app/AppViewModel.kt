package com.rumpinzx.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseUser
import com.rumpinzx.app.data.*
import com.rumpinzx.app.player.PlayerController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {

    // ---- Auth ----
    var user by mutableStateOf<FirebaseUser?>(AuthRepository.currentUser); private set
    var authLoading by mutableStateOf(false); private set
    var authError by mutableStateOf<String?>(null)

    // ---- Katalog ----
    var popular by mutableStateOf<List<Track>>(emptyList()); private set
    var albums by mutableStateOf<List<Album>>(emptyList()); private set
    var recommendations by mutableStateOf<List<Track>>(emptyList()); private set
    var selectedCategory by mutableStateOf<Category?>(null); private set
    var categoryTracks by mutableStateOf<List<Track>>(emptyList()); private set
    var loading by mutableStateOf(false); private set

    var searchResults by mutableStateOf<List<Track>>(emptyList()); private set
    var searching by mutableStateOf(false); private set

    var albumTracks by mutableStateOf<List<Track>>(emptyList()); private set

    // ---- Data pengguna ----
    var favorites by mutableStateOf<List<Track>>(emptyList()); private set
    var history by mutableStateOf<List<Track>>(emptyList()); private set
    var playlists by mutableStateOf<List<Playlist>>(emptyList()); private set
    var onWaitlist by mutableStateOf(false); private set

    var message by mutableStateOf<String?>(null)

    // ---- Pengaturan ----
    private val prefs = app.getSharedPreferences("rumpinzx", Context.MODE_PRIVATE)
    var sleepEndsAt by mutableStateOf(0L); private set
    private var sleepJob: Job? = null

    init {
        PlayerController.onTrackStarted = { t ->
            val uid = user?.uid
            if (uid != null) viewModelScope.launch {
                runCatching { UserRepository.addHistory(uid, t) }
                runCatching { history = UserRepository.history(uid) }
            }
        }
        if (user != null) onSignedIn()
    }

    private fun onSignedIn() {
        user = AuthRepository.currentUser
        loadHome()
        loadUserData()
    }

    private fun fail(e: Throwable, fallback: String) {
        message = e.message?.takeIf { it.isNotBlank() } ?: fallback
    }

    // ================= Auth =================
    fun login(email: String, password: String) = authAction { AuthRepository.login(email, password) }
    fun register(name: String, email: String, password: String) =
        authAction { AuthRepository.register(name, email, password) }
    fun googleLogin(context: Context) = authAction { AuthRepository.loginWithGoogle(context) }

    private fun authAction(block: suspend () -> Unit) {
        authLoading = true
        authError = null
        viewModelScope.launch {
            try {
                block()
                onSignedIn()
            } catch (e: Exception) {
                authError = e.message ?: "Gagal masuk"
            } finally {
                authLoading = false
            }
        }
    }

    fun resetPassword(email: String) {
        if (email.isBlank()) { message = "Isi email dulu"; return }
        viewModelScope.launch {
            try { AuthRepository.resetPassword(email); message = "Email reset password dikirim" }
            catch (e: Exception) { fail(e, "Gagal mengirim email") }
        }
    }

    fun logout() {
        PlayerController.stopAndClear()
        AuthRepository.logout()
        user = null
        favorites = emptyList(); history = emptyList(); playlists = emptyList()
        recommendations = emptyList()
    }

    // ================= Katalog =================
    fun loadHome() {
        viewModelScope.launch {
            loading = true
            try {
                popular = JamendoApi.popular()
                albums = JamendoApi.albums()
            } catch (e: Exception) { fail(e, "Gagal memuat katalog") }
            loading = false
            loadRecommendations()
        }
    }

    private suspend fun loadRecommendations() {
        try {
            val seeds = (history + favorites).map { it.artist }.distinct().take(3)
            val known = (history + favorites).map { it.id }.toSet()
            recommendations = if (seeds.isEmpty()) popular.shuffled().take(12)
            else seeds.flatMap { JamendoApi.search(it, 10) }.filter { it.id !in known }.distinctBy { it.id }.shuffled().take(20)
        } catch (_: Exception) { recommendations = popular.take(12) }
    }

    fun selectCategory(c: Category?) {
        selectedCategory = c
        categoryTracks = emptyList()
        if (c == null) return
        viewModelScope.launch {
            loading = true
            try { categoryTracks = JamendoApi.byCategory(c) } catch (e: Exception) { fail(e, "Gagal memuat kategori") }
            loading = false
        }
    }

    fun search(q: String) {
        if (q.isBlank()) { searchResults = emptyList(); return }
        viewModelScope.launch {
            searching = true
            try { searchResults = JamendoApi.search(q) } catch (e: Exception) { fail(e, "Pencarian gagal") }
            searching = false
        }
    }

    fun loadAlbum(id: String) {
        albumTracks = emptyList()
        viewModelScope.launch {
            try { albumTracks = JamendoApi.albumTracks(id) } catch (e: Exception) { fail(e, "Gagal memuat album") }
        }
    }

    // ================= Data pengguna =================
    private fun loadUserData() {
        val uid = user?.uid ?: return
        viewModelScope.launch {
            try {
                favorites = UserRepository.favorites(uid)
                history = UserRepository.history(uid)
                playlists = UserRepository.playlists(uid)
                onWaitlist = UserRepository.isOnWaitlist(uid)
                loadRecommendations()
            } catch (e: Exception) { fail(e, "Gagal memuat data akun") }
        }
    }

    fun isFavorite(t: Track) = favorites.any { it.id == t.id }

    fun toggleFavorite(t: Track) {
        val uid = user?.uid ?: return
        val fav = !isFavorite(t)
        favorites = if (fav) listOf(t) + favorites else favorites.filter { it.id != t.id }
        viewModelScope.launch {
            try { UserRepository.setFavorite(uid, t, fav) } catch (e: Exception) { fail(e, "Gagal menyimpan favorit"); loadUserData() }
        }
    }

    fun clearHistory() {
        val uid = user?.uid ?: return
        viewModelScope.launch {
            try { UserRepository.clearHistory(uid); history = emptyList(); message = "Riwayat dihapus" }
            catch (e: Exception) { fail(e, "Gagal menghapus riwayat") }
        }
    }

    fun createPlaylist(name: String, firstTrack: Track? = null) {
        val uid = user?.uid ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            try {
                val id = UserRepository.createPlaylist(uid, name)
                if (firstTrack != null) UserRepository.savePlaylistTracks(uid, id, listOf(firstTrack))
                playlists = UserRepository.playlists(uid)
                message = "Playlist \"${name.trim()}\" dibuat"
            } catch (e: Exception) { fail(e, "Gagal membuat playlist") }
        }
    }

    fun addToPlaylist(p: Playlist, t: Track) {
        val uid = user?.uid ?: return
        if (p.tracks.any { it.id == t.id }) { message = "Sudah ada di ${p.name}"; return }
        updatePlaylistTracks(uid, p, p.tracks + t, "Ditambahkan ke ${p.name}")
    }

    fun removeFromPlaylist(p: Playlist, t: Track) {
        val uid = user?.uid ?: return
        updatePlaylistTracks(uid, p, p.tracks.filter { it.id != t.id }, "Dihapus dari ${p.name}")
    }

    private fun updatePlaylistTracks(uid: String, p: Playlist, tracks: List<Track>, ok: String) {
        playlists = playlists.map { if (it.id == p.id) it.copy(tracks = tracks) else it }
        viewModelScope.launch {
            try { UserRepository.savePlaylistTracks(uid, p.id, tracks); message = ok }
            catch (e: Exception) { fail(e, "Gagal menyimpan playlist"); loadUserData() }
        }
    }

    fun renamePlaylist(p: Playlist, name: String) {
        val uid = user?.uid ?: return
        if (name.isBlank()) return
        playlists = playlists.map { if (it.id == p.id) it.copy(name = name.trim()) else it }
        viewModelScope.launch { runCatching { UserRepository.renamePlaylist(uid, p.id, name) } }
    }

    fun deletePlaylist(p: Playlist) {
        val uid = user?.uid ?: return
        playlists = playlists.filter { it.id != p.id }
        viewModelScope.launch {
            try { UserRepository.deletePlaylist(uid, p.id); message = "Playlist dihapus" }
            catch (e: Exception) { fail(e, "Gagal menghapus playlist"); loadUserData() }
        }
    }

    fun joinPremiumWaitlist() {
        val uid = user?.uid ?: return
        viewModelScope.launch {
            try { UserRepository.joinWaitlist(uid); onWaitlist = true; message = "Kamu masuk daftar tunggu Premium" }
            catch (e: Exception) { fail(e, "Gagal mendaftar") }
        }
    }

    // ================= Sleep timer =================
    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) { sleepEndsAt = 0; message = "Sleep timer dimatikan"; return }
        sleepEndsAt = System.currentTimeMillis() + minutes * 60_000L
        message = "Musik berhenti dalam $minutes menit"
        sleepJob = viewModelScope.launch {
            delay(minutes * 60_000L)
            if (PlayerController.state.value.isPlaying) PlayerController.togglePlay()
            sleepEndsAt = 0
        }
    }
}
