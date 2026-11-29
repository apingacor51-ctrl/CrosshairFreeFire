package com.rumpinzx.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rumpinzx.app.AppViewModel
import com.rumpinzx.app.data.Categories
import com.rumpinzx.app.data.Track
import com.rumpinzx.app.player.PlayerController
import kotlinx.coroutines.delay

@Composable
private fun CategoryChips(vm: AppViewModel) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(Categories) { c ->
            FilterChip(
                selected = vm.selectedCategory == c,
                onClick = { vm.selectCategory(if (vm.selectedCategory == c) null else c) },
                label = { Text(c.label) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Neon, selectedLabelColor = Color.Black)
            )
        }
    }
}

@Composable
private fun TrackShelf(title: String, tracks: List<Track>) {
    if (tracks.isEmpty()) return
    SectionTitle(title)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(tracks.size) { i -> TrackCard(tracks[i]) { PlayerController.playQueue(tracks, i) } }
    }
}

@Composable
fun HomeScreen(vm: AppViewModel, onAlbum: (String) -> Unit) {
    val name = vm.user?.displayName?.substringBefore(' ')?.takeIf { it.isNotBlank() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Text(
                if (name != null) "Halo, $name" else "Halo",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(16.dp)
            )
            CategoryChips(vm)
        }
        val cat = vm.selectedCategory
        if (cat != null) {
            item { SectionTitle(cat.label) ; PlayShuffleRow(vm.categoryTracks) }
            if (vm.loading) item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Neon) } }
            else if (vm.categoryTracks.isEmpty()) item { EmptyHint("Belum ada lagu untuk kategori ini") }
            items(vm.categoryTracks.size) { i ->
                TrackRow(vm.categoryTracks[i], vm, onPlay = { PlayerController.playQueue(vm.categoryTracks, i) })
            }
        } else {
            if (vm.loading && vm.popular.isEmpty()) item {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Neon) }
            }
            item { TrackShelf("Rekomendasi untukmu", vm.recommendations) }
            item { TrackShelf("Populer bulan ini", vm.popular) }
            if (vm.albums.isNotEmpty()) item {
                SectionTitle("Album populer")
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(vm.albums, key = { it.id }) { a -> AlbumCard(a) { onAlbum(a.id) } }
                }
            }
            if (!vm.loading && vm.popular.isEmpty()) item {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyHint("Katalog belum termuat. Periksa koneksi dan JAMENDO_CLIENT_ID.")
                    Button(onClick = { vm.loadHome() }) { Text("Coba lagi") }
                }
            }
        }
    }
}

@Composable
fun SearchScreen(vm: AppViewModel) {
    var query by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        delay(400)
        vm.search(query)
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            query, { query = it }, singleLine = true,
            placeholder = { Text("Cari lagu, artis, atau album") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        )
        if (query.isBlank()) {
            Text("Jelajahi kategori", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(8.dp))
            CategoryChips(vm)
            val cat = vm.selectedCategory
            LazyColumn(Modifier.weight(1f)) {
                if (cat != null) items(vm.categoryTracks.size) { i ->
                    TrackRow(vm.categoryTracks[i], vm, onPlay = { PlayerController.playQueue(vm.categoryTracks, i) })
                }
            }
        } else {
            if (vm.searching) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Neon)
            LazyColumn(Modifier.weight(1f)) {
                if (!vm.searching && vm.searchResults.isEmpty()) item { EmptyHint("Tidak ada hasil untuk \"$query\"") }
                items(vm.searchResults.size) { i ->
                    TrackRow(vm.searchResults[i], vm, onPlay = { PlayerController.playQueue(vm.searchResults, i) })
                }
            }
        }
    }
}
