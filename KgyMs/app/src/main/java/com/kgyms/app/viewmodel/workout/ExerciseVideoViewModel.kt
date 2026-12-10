package com.kgyms.app.viewmodel.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.repository.ExerciseVideoRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import java.net.URI

internal enum class ExerciseVideoStatus { Loading, Available, Missing, Offline, Error }

internal data class ExerciseVideoGuide(val status: ExerciseVideoStatus, val url: String? = null)

internal data class ExerciseVideoCatalog(
    val urls: Map<String, String>? = null,
    val connected: Boolean? = null,
    val failed: Boolean = false,
) {
    fun guide(exerciseId: String, externalUrl: String? = null): ExerciseVideoGuide {
        val url = usableUrl(urls?.get(exerciseId)) ?: usableUrl(externalUrl)
        return when {
            connected == false -> ExerciseVideoGuide(ExerciseVideoStatus.Offline)
            url != null -> ExerciseVideoGuide(ExerciseVideoStatus.Available, url)
            failed -> ExerciseVideoGuide(ExerciseVideoStatus.Error)
            urls == null -> ExerciseVideoGuide(ExerciseVideoStatus.Loading)
            else -> ExerciseVideoGuide(ExerciseVideoStatus.Missing)
        }
    }

    private fun usableUrl(value: String?): String? = value?.trim()?.takeIf {
        runCatching { URI(it) }.getOrNull()?.let { uri ->
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        } == true
    }
}

/** Phía hội viên: chỉ đọc link video theo id bài tập. */
class ExerciseVideoViewModel(
    repository: ExerciseVideoRepository = ExerciseVideoRepository(),
) : ViewModel() {
    internal val catalog = combine(
        repository.observeVideos().map { ExerciseVideoCatalog(urls = it) }
            .onStart { emit(ExerciseVideoCatalog()) }
            .catch { emit(ExerciseVideoCatalog(failed = true)) },
        repository.observeConnection().map<Boolean, Boolean?> { it }
            .onStart { emit(null) }.catch { emit(null) },
    ) { links, connected -> links.copy(connected = connected) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), ExerciseVideoCatalog())
}
