package com.rumpinzx.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.rumpinzx.app.AppViewModel
import com.rumpinzx.app.data.LyricLine
import com.rumpinzx.app.data.LyricsApi
import com.rumpinzx.app.player.PlayerController

@Composable
fun NowPlayingScreen(vm: AppViewModel, onClose: () -> Unit) {
    val s = PlayerController.state.collectAsState().value
    val track = s.current
    var tab by remember { mutableIntStateOf(0) } // 0 cover, 1 lirik, 2 antrean
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }

    if (track == null) { LaunchedEffect(Unit) { onClose() }; return }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.KeyboardArrowDown, "Tutup") }
            Spacer(Modifier.weight(1f))
            Text("Sedang diputar", color = TextDim)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(48.dp))
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (tab) {
                0 -> Cover(track.coverUrl, 300.dp)
                1 -> LyricsView(track.title, track.artist, s.positionMs)
                else -> QueueView(s.queue.map { it.title to it.artist }, s.currentIndex)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(track.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(track.artist, color = TextDim, maxLines = 1)
            }
            val fav = vm.isFavorite(track)
            IconButton(onClick = { vm.toggleFavorite(track) }) {
                Icon(if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favorit", tint = if (fav) Neon else TextDim)
            }
        }

        val duration = s.durationMs.coerceAtLeast(1)
        Slider(
            value = if (dragging) dragValue else (s.positionMs.toFloat() / duration).coerceIn(0f, 1f),
            onValueChange = { dragging = true; dragValue = it },
            onValueChangeFinished = { PlayerController.seekTo((dragValue * duration).toLong()); dragging = false },
            colors = SliderDefaults.colors(thumbColor = Neon, activeTrackColor = Neon, inactiveTrackColor = Surface2)
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmtTime(if (dragging) (dragValue * duration).toLong() else s.positionMs), color = TextDim, fontSize = 12.sp)
            Text(fmtTime(s.durationMs), color = TextDim, fontSize = 12.sp)
        }

        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { PlayerController.toggleShuffle() }) {
                Icon(Icons.Filled.Shuffle, "Acak", tint = if (s.shuffle) Neon else TextDim)
            }
            IconButton(onClick = { PlayerController.previous() }, modifier = Modifier.size(52.dp)) { Icon(Icons.Filled.SkipPrevious, "Sebelumnya", modifier = Modifier.size(36.dp)) }
            FilledIconButton(
                onClick = { PlayerController.togglePlay() }, modifier = Modifier.size(68.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Neon, contentColor = Color.Black)
            ) {
                if (s.isBuffering) CircularProgressIndicator(Modifier.size(28.dp), color = Color.Black, strokeWidth = 3.dp)
                else Icon(if (s.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Putar/Jeda", modifier = Modifier.size(36.dp))
            }
            IconButton(onClick = { PlayerController.next() }, modifier = Modifier.size(52.dp)) { Icon(Icons.Filled.SkipNext, "Berikutnya", modifier = Modifier.size(36.dp)) }
            IconButton(onClick = { PlayerController.cycleRepeat() }) {
                Icon(
                    if (s.repeat == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat, "Ulangi",
                    tint = if (s.repeat != Player.REPEAT_MODE_OFF) Neon else TextDim
                )
            }
        }

        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            listOf("Cover", "Lirik", "Antrean").forEachIndexed { i, label ->
                SegmentedButton(
                    selected = tab == i, onClick = { tab = i },
                    shape = SegmentedButtonDefaults.itemShape(i, 3),
                    colors = SegmentedButtonDefaults.colors(activeContainerColor = Neon, activeContentColor = Color.Black)
                ) { Text(label) }
            }
        }
    }
}

@Composable
private fun LyricsView(title: String, artist: String, positionMs: Long) {
    var lines by remember { mutableStateOf<List<LyricLine>?>(null) }
    LaunchedEffect(title, artist) {
        lines = null
        lines = LyricsApi.fetch(title, artist)
    }
    val data = lines
    when {
        data == null -> CircularProgressIndicator(color = Neon)
        data.isEmpty() -> Text("Lirik tidak tersedia untuk lagu ini", color = TextDim, textAlign = TextAlign.Center)
        else -> {
            val synced = data.first().timeMs >= 0
            val active = if (synced) data.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0) else -1
            val state = rememberLazyListState()
            LaunchedEffect(active) { if (active >= 0) state.animateScrollToItem((active - 2).coerceAtLeast(0)) }
            LazyColumn(state = state, modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                itemsIndexed(data) { i, l ->
                    Text(
                        l.text, textAlign = TextAlign.Center,
                        fontSize = if (i == active) 22.sp else 18.sp,
                        fontWeight = if (i == active) FontWeight.Bold else FontWeight.Normal,
                        color = if (!synced || i == active) Color.White else TextDim,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueView(items: List<Pair<String, String>>, currentIndex: Int) {
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(items) { i, (title, artist) ->
            Row(
                Modifier.fillMaxWidth().clickable { PlayerController.skipToIndex(i) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, maxLines = 1, color = if (i == currentIndex) Neon else Color.White)
                    Text(artist, maxLines = 1, color = TextDim, fontSize = 12.sp)
                }
                IconButton(onClick = { PlayerController.removeFromQueue(i) }) { Icon(Icons.Filled.Close, "Hapus dari antrean", tint = TextDim) }
            }
        }
    }
}
