package com.kgyms.app.ui.member.workout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.staticCompositionLocalOf
import com.kgyms.app.viewmodel.workout.ExerciseVideoCatalog
import com.kgyms.app.viewmodel.workout.ExerciseVideoViewModel

/** Chỉ được cấp ở luồng chạy thật; preview và test không đọc Firebase. */
internal val LocalExerciseVideos = staticCompositionLocalOf<ExerciseVideoViewModel?> { null }

@Composable
internal fun exerciseVideoCatalog(): ExerciseVideoCatalog =
    LocalExerciseVideos.current?.catalog?.collectAsState()?.value ?: ExerciseVideoCatalog(urls = emptyMap())
