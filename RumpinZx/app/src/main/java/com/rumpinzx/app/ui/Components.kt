package com.rumpinzx.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.rumpinzx.app.AppViewModel
import com.rumpinzx.app.data.Album
import com.rumpinzx.app.data.Playlist
import com.rumpinzx.app.data.Track
import com.rumpinzx.app.player.PlayerController

fun fmtTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
fun Cover(url: String, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.size(size).clip(RoundedCornerShape(8.dp)).background(Surface2)
    )
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)
    )
}

/** Satu baris lagu dengan tombol favorit dan menu (putar berikutnya, antrean, playlist). */
@Composable
fun TrackRow(
    track: Track,
    vm: AppViewModel,
    onPlay: () -> Unit,
    playlist: Playlist? = null
) {
    var menu by remember { mutableStateOf(false) }
    var showPlaylists by remember { mutableStateOf(false) }
    val current = PlayerController.state.collectAsState().value.current
    val active = current?.id == track.id

    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Cover(track.coverUrl, 52.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (active) Neon else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = TextDim, style = MaterialTheme.typography.bodySmall
            )
        }
        val fav = vm.isFavorite(track)
        IconButton(onClick = { vm.toggleFavorite(track) }) {
            Icon(
                if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favorit",
                tint = if (fav) Neon else TextDim
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Menu", tint = TextDim) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Putar berikutnya") }, onClick = { PlayerController.playNext(track); vm.message = "Diputar berikutnya"; menu = false })
                DropdownMenuItem(text = { Text("Tambah ke antrean") }, onClick = { PlayerController.addToQueue(track); vm.message = "Ditambahkan ke antrean"; menu = false })
                DropdownMenuItem(text = { Text("Tambah ke playlist") }, onClick = { showPlaylists = true; menu = false })
                if (playlist != null) {
                    DropdownMenuItem(text = { Text("Hapus dari playlist") }, onClick = { vm.removeFromPlaylist(playlist, track); menu = false })
                }
            }
        }
    }
    if (showPlaylists) AddToPlaylistDialog(vm, track) { showPlaylists = false }
}

@Composable
fun AddToPlaylistDialog(vm: AppViewModel, track: Track, onDismiss: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface2,
        title = { Text(if (creating) "Playlist baru" else "Tambah ke playlist") },
        text = {
            if (creating) {
                OutlinedTextField(name, { name = it }, label = { Text("Nama playlist") }, singleLine = true)
            } else {
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    item {
                        TextButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, null); Spacer(Modifier.width(8.dp)); Text("Playlist baru") }
                    }
                    items(vm.playlists, key = { it.id }) { p ->
                        Text(
                            "${p.name} · ${p.tracks.size} lagu",
                            modifier = Modifier.fillMaxWidth().clickable { vm.addToPlaylist(p, track); onDismiss() }.padding(vertical = 12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (creating) TextButton(onClick = { vm.createPlaylist(name, track); onDismiss() }, enabled = name.isNotBlank()) { Text("Buat") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
fun TrackCard(track: Track, onClick: () -> Unit) {
    Column(Modifier.width(140.dp).clickable(onClick = onClick)) {
        Cover(track.coverUrl, 140.dp)
        Spacer(Modifier.height(6.dp))
        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextDim, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun AlbumCard(album: Album, onClick: () -> Unit) {
    Column(Modifier.width(140.dp).clickable(onClick = onClick)) {
        Cover(album.coverUrl, 140.dp)
        Spacer(Modifier.height(6.dp))
        Text(album.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        Text(album.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextDim, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun MiniPlayer(onOpen: () -> Unit) {
    val s = PlayerController.state.collectAsState().value
    val t = s.current ?: return
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp)).background(Surface2).clickable(onClick = onOpen)
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(t.coverUrl, 44.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextDim, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = { PlayerController.previous() }) { Icon(Icons.Filled.SkipPrevious, "Sebelumnya") }
            if (s.isBuffering) CircularProgressIndicator(Modifier.size(24.dp), color = Neon, strokeWidth = 2.dp)
            else IconButton(onClick = { PlayerController.togglePlay() }) {
                Icon(if (s.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Putar/Jeda", tint = Neon)
            }
            IconButton(onClick = { PlayerController.next() }) { Icon(Icons.Filled.SkipNext, "Berikutnya") }
        }
        LinearProgressIndicator(
            progress = { if (s.durationMs > 0) s.positionMs.toFloat() / s.durationMs else 0f },
            modifier = Modifier.fillMaxWidth().height(2.dp), color = Neon, trackColor = Surface1
        )
    }
}

@Composable
fun PlayShuffleRow(tracks: List<Track>) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = { PlayerController.playQueue(tracks, 0) }, enabled = tracks.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(containerColor = Neon, contentColor = androidx.compose.ui.graphics.Color.Black)
        ) { Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("Putar") }
        OutlinedButton(onClick = { PlayerController.playQueue(tracks.shuffled(), 0) }, enabled = tracks.isNotEmpty()) {
            Icon(Icons.Filled.Shuffle, null); Spacer(Modifier.width(4.dp)); Text("Acak")
        }
    }
}

@Composable
fun EmptyHint(text: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = TextDim)
    }
}
