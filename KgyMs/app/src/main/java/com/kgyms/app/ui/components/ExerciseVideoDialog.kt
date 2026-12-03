package com.kgyms.app.ui.components

import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/** Phát video bài tập (mp4) bằng VideoView có sẵn của Android. */
@Composable
fun ExerciseVideoDialog(url: String, closeLabel: String, errorLabel: String, onDismiss: () -> Unit) {
    var loading by remember(url) { mutableStateOf(true) }
    var failed by remember(url) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f), contentAlignment = Alignment.Center) {
                if (failed) Text(errorLabel)
                else {
                    AndroidView(
                        factory = { context ->
                            VideoView(context).apply {
                                setMediaController(MediaController(context).also { it.setAnchorView(this) })
                                setOnPreparedListener { loading = false; start() }
                                setOnErrorListener { _, _, _ -> failed = true; true }
                                setVideoPath(url)
                            }
                        },
                        onRelease = { it.stopPlayback() },
                    )
                    if (loading) CircularProgressIndicator()
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(closeLabel) } },
    )
}
