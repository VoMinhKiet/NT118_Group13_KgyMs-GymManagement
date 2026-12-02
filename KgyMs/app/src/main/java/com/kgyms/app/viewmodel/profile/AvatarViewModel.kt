package com.kgyms.app.viewmodel.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.repository.AvatarRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** Ảnh đã đổi trên máy chủ mà cache trên máy cần áp dụng. [url] rỗng = đã gỡ ảnh. */
class AvatarChange(val url: String, val image: ByteArray?)

data class AvatarUiState(
    val busy: Boolean = false,
    val failed: Boolean = false,
    val change: AvatarChange? = null,
)

class AvatarViewModel(
    private val uid: String,
    private val repository: AvatarRepository = AvatarRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(AvatarUiState())
    val uiState: StateFlow<AvatarUiState> = _uiState.asStateFlow()

    private var syncJob: Job? = null

    /** Lấy ảnh mới nếu link trên máy chủ khác [cachedUrl] (ví dụ đổi ảnh ở máy khác). */
    fun sync(cachedUrl: String) {
        if (_uiState.value.busy) return
        // Đồng bộ nền: mất mạng thì giữ ảnh đang có, không báo lỗi.
        run(reportFailure = false) {
            val url = repository.avatarUrl(uid)
            if (url == cachedUrl) null
            else AvatarChange(url, if (url.isBlank()) null else repository.download(url))
        }
    }

    fun upload(image: ByteArray) = run { AvatarChange(repository.upload(uid, image), image) }

    fun remove() = run {
        repository.remove(uid)
        AvatarChange("", null)
    }

    private fun run(reportFailure: Boolean = true, block: suspend () -> AvatarChange?) {
        if (_uiState.value.busy) return
        // Đồng bộ nền không khoá nút đổi ảnh.
        if (reportFailure) {
            // Huỷ lượt đồng bộ đang dở để ảnh cũ không ghi đè ảnh vừa chọn.
            syncJob?.cancel()
            _uiState.update { it.copy(busy = true, failed = false) }
        }
        val job = viewModelScope.launch {
            try {
                // Mất mạng thì lệnh ghi Firebase không tự trả về, nên cần giới hạn thời gian.
                val change = withTimeout(TIMEOUT_MS) { block() }
                _uiState.update { it.copy(busy = false, change = change ?: it.change) }
            } catch (exception: kotlinx.coroutines.TimeoutCancellationException) {
                _uiState.update { it.copy(busy = false, failed = reportFailure) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _uiState.update { it.copy(busy = false, failed = reportFailure) }
            }
        }
        if (!reportFailure) syncJob = job
    }

    private companion object {
        const val TIMEOUT_MS = 45_000L
    }
}
