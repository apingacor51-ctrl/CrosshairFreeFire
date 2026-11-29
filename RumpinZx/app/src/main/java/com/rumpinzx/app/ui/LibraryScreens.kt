package com.rumpinzx.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rumpinzx.app.AppViewModel
import com.rumpinzx.app.player.PlayerController

@Composable
fun LibraryScreen(vm: AppViewModel, onPlaylist: (String) -> Unit, onFavorites: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize()) {
        Text("Koleksimu", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(16.dp))
        TabRow(selectedTabIndex = tab, containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = Neon) {
            Tab(tab == 0, { tab = 0 }, text = { Text("Playlist") })
            Tab(tab == 1, { tab = 1 }, text = { Text("Riwayat") })
        }
        if (tab == 0) {
            LazyColumn(Modifier.weight(1f)) {
                item {
                    ListItem(
                        headlineContent = { Text("Lagu Favorit") },
                        supportingContent = { Text("${vm.favorites.size} lagu", color = TextDim) },
                        leadingContent = { Icon(Icons.Filled.Favorite, null, tint = Neon) },
                        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                        modifier = Modifier.clickable(onClick = onFavorites)
                    )
                    ListItem(
                        headlineContent = { Text("Buat playlist baru") },
                        leadingContent = { Icon(Icons.Filled.Add, null, tint = Neon) },
                        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                        modifier = Modifier.clickable { creating = true }
                    )
                }
                items(vm.playlists, key = { it.id }) { p ->
                    ListItem(
                        headlineContent = { Text(p.name) },
                        supportingContent = { Text("${p.tracks.size} lagu", color = TextDim) },
                        leadingContent = { Icon(Icons.Filled.QueueMusic, null, tint = TextDim) },
                        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                        modifier = Modifier.clickable { onPlaylist(p.id) }
                    )
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { vm.clearHistory() }, enabled = vm.history.isNotEmpty()) { Text("Hapus riwayat") }
            }
            LazyColumn(Modifier.weight(1f)) {
                if (vm.history.isEmpty()) item { EmptyHint("Belum ada lagu yang diputar") }
                items(vm.history.size) { i ->
                    TrackRow(vm.history[i], vm, onPlay = { PlayerController.playQueue(vm.history, i) })
                }
            }
        }
    }

    if (creating) AlertDialog(
        onDismissRequest = { creating = false }, containerColor = Surface2,
        title = { Text("Playlist baru") },
        text = { OutlinedTextField(newName, { newName = it }, label = { Text("Nama playlist") }, singleLine = true) },
        confirmButton = {
            TextButton(onClick = { vm.createPlaylist(newName); newName = ""; creating = false }, enabled = newName.isNotBlank()) { Text("Buat") }
        },
        dismissButton = { TextButton(onClick = { creating = false }) { Text("Batal") } }
    )
}

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Kembali") }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), maxLines = 1)
        actions()
    }
}

@Composable
fun FavoritesScreen(vm: AppViewModel, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Lagu Favorit", onBack)
        PlayShuffleRow(vm.favorites)
        LazyColumn {
            if (vm.favorites.isEmpty()) item { EmptyHint("Ketuk ikon hati pada lagu untuk menyimpannya di sini") }
            items(vm.favorites.size) { i ->
                TrackRow(vm.favorites[i], vm, onPlay = { PlayerController.playQueue(vm.favorites, i) })
            }
        }
    }
}

@Composable
fun AlbumScreen(vm: AppViewModel, albumId: String, onBack: () -> Unit) {
    LaunchedEffect(albumId) { vm.loadAlbum(albumId) }
    val tracks = vm.albumTracks
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(tracks.firstOrNull()?.album ?: "Album", onBack)
        if (tracks.isNotEmpty()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(tracks.first().coverUrl, 120.dp)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(tracks.first().album, style = MaterialTheme.typography.titleMedium)
                    Text(tracks.first().artist, color = TextDim)
                    Text("${tracks.size} lagu", color = TextDim, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        PlayShuffleRow(tracks)
        LazyColumn {
            if (tracks.isEmpty()) item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Neon) } }
            items(tracks.size) { i -> TrackRow(tracks[i], vm, onPlay = { PlayerController.playQueue(tracks, i) }) }
        }
    }
}

@Composable
fun PlaylistScreen(vm: AppViewModel, playlistId: String, onBack: () -> Unit) {
    val playlist = vm.playlists.firstOrNull { it.id == playlistId }
    if (playlist == null) { LaunchedEffect(Unit) { onBack() }; return }
    var renaming by remember { mutableStateOf(false) }
    var name by remember(playlist.name) { mutableStateOf(playlist.name) }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(playlist.name, onBack) {
            IconButton(onClick = { renaming = true }) { Icon(Icons.Filled.Edit, "Ganti nama") }
            IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Hapus playlist") }
        }
        PlayShuffleRow(playlist.tracks)
        LazyColumn {
            if (playlist.tracks.isEmpty()) item { EmptyHint("Playlist kosong. Tambahkan lagu lewat menu ⋮ pada lagu.") }
            items(playlist.tracks.size) { i ->
                TrackRow(playlist.tracks[i], vm, onPlay = { PlayerController.playQueue(playlist.tracks, i) }, playlist = playlist)
            }
        }
    }

    if (renaming) AlertDialog(
        onDismissRequest = { renaming = false }, containerColor = Surface2,
        title = { Text("Ganti nama") },
        text = { OutlinedTextField(name, { name = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { vm.renamePlaylist(playlist, name); renaming = false }, enabled = name.isNotBlank()) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = { renaming = false }) { Text("Batal") } }
    )
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false }, containerColor = Surface2,
        title = { Text("Hapus playlist?") },
        text = { Text("\"${playlist.name}\" akan dihapus permanen.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deletePlaylist(playlist); onBack() }) { Text("Hapus", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Batal") } }
    )
}
