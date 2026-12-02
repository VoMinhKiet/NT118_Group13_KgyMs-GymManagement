package com.kgyms.app.ui.components

import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

data class VideoLabels(val fullscreen: String, val exitFullscreen: String, val paused: String, val error: String)

/** Phát ngay tại chỗ; chỉ phóng to khi bấm nút. Chạm vào video để tạm dừng hoặc phát tiếp. */
@Composable
fun InlineExerciseVideo(url: String, labels: VideoLabels, modifier: Modifier = Modifier) {
    var fullscreen by rememberSaveable(url) { mutableStateOf(false) }
    // Vị trí đang xem, để chuyển qua lại toàn màn hình không phải xem lại từ đầu.
    var position by rememberSaveable(url) { mutableIntStateOf(0) }
    Box(modifier.background(Color.Black)) {
        if (!fullscreen) {
            VideoSurface(url, position, { position = it }, labels, labels.fullscreen) { fullscreen = true }
        }
    }
    if (fullscreen) {
        Dialog(
            onDismissRequest = { fullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
                VideoSurface(url, position, { position = it }, labels, labels.exitFullscreen) { fullscreen = false }
            }
        }
    }
}

@Composable
private fun VideoSurface(
    url: String,
    startAt: Int,
    onPosition: (Int) -> Unit,
    labels: VideoLabels,
    toggleLabel: String,
    onToggle: () -> Unit,
) {
    var loading by remember(url) { mutableStateOf(true) }
    var failed by remember(url) { mutableStateOf(false) }
    var paused by remember(url) { mutableStateOf(false) }
    var view by remember(url) { mutableStateOf<VideoView?>(null) }
    Box(
        Modifier.fillMaxSize().clickable {
            view?.let {
                if (it.isPlaying) { it.pause(); paused = true } else { it.start(); paused = false }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        if (failed) Text(labels.error, Modifier.padding(16.dp), color = Color.White)
        else {
            AndroidView(
                factory = { context ->
                    VideoView(context).apply {
                        setOnPreparedListener {
                            loading = false
                            if (startAt > 0) seekTo(startAt)
                            start()
                        }
                        setOnCompletionListener { paused = true }
                        setOnErrorListener { _, _, _ -> failed = true; true }
                        setVideoPath(url)
                        view = this
                    }
                },
                onRelease = {
                    if (it.currentPosition > 0) onPosition(it.currentPosition)
                    it.stopPlayback()
                },
            )
            if (loading) CircularProgressIndicator()
            else if (paused) Text(labels.paused, color = Color.White)
        }
        TextButton(
            onClick = {
                view?.let { if (it.currentPosition > 0) onPosition(it.currentPosition) }
                onToggle()
            },
            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                .background(Color.Black.copy(alpha = 0.6f)).testTag("exercise_fullscreen"),
        ) { Text(toggleLabel, color = Color.White) }
    }
}
