package com.kgyms.app.ui.member

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.AtomicFile
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.kgyms.app.data.model.EmptyProfile
import com.kgyms.app.viewmodel.profile.AvatarUiState
import com.kgyms.app.viewmodel.profile.AvatarViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

internal val LocalMemberAvatar = staticCompositionLocalOf<MemberAvatarState?> { null }

/** Chỉ được cấp ở luồng chạy thật; preview và test giữ ảnh trên máy. */
internal val LocalAvatarModel = staticCompositionLocalOf<AvatarViewModel?> { null }

/** Ảnh hiển thị và cache trên máy, tách theo UID. Việc upload do [AvatarViewModel] đảm nhận. */
@Stable
internal class MemberAvatarState(
    private val context: Context,
    private val scope: CoroutineScope,
    private val nameState: MutableState<String>,
    private val account: MemberAccountState? = null,
    private val remote: AvatarViewModel? = null,
) {
    var name: String
        get() = nameState.value
        set(value) { nameState.value = value }
    val initials: String get() = memberInitials(name).ifBlank { "?" }
    val editable: Boolean get() = true
    val hasAvatar: Boolean get() = editable && avatarUri != null
    var bitmap by mutableStateOf<ImageBitmap?>(null)
        private set
    var avatarUri by mutableStateOf<String?>(null)
        private set
    private var localBusy by mutableStateOf(true)
    private var localFailed by mutableStateOf(false)
    private var remoteState by mutableStateOf(AvatarUiState())
    val busy: Boolean get() = localBusy || remoteState.busy
    val failed: Boolean get() = localFailed || remoteState.failed
    private val file by lazy {
        val filename = account?.uid?.let { "member_avatar_" + com.kgyms.app.data.model.memberAccountKey(it) + ".image" }
            ?: "member_sample_avatar.image"
        AtomicFile(File(context.filesDir, filename))
    }
    /** Link của ảnh đang cache, để biết khi nào máy chủ có ảnh khác. */
    private val urlFile by lazy { File(file.baseFile.path + ".url") }

    suspend fun restore() {
        try {
            val restored = withContext(Dispatchers.IO) {
                // AtomicFile recovers an interrupted write before decoding the small local image.
                try {
                    file.openRead().use { /* recover and close before URI decoding */ }
                    decodeMemberAvatar(context, Uri.fromFile(file.baseFile))
                } catch (_: Exception) { null }
            }
            bitmap = restored?.asImageBitmap()
            avatarUri = if (restored != null) Uri.fromFile(file.baseFile).toString() else null
        } finally { localBusy = false }
    }

    /** Đồng bộ với máy chủ và áp dụng mọi thay đổi vào cache; chạy đến khi composition bị huỷ. */
    suspend fun observeRemote() {
        val model = remote ?: return
        model.sync(withContext(Dispatchers.IO) {
            if (bitmap != null && urlFile.exists()) urlFile.readText() else ""
        })
        model.uiState.collect { state ->
            val change = state.change
            if (change != null && change !== remoteState.change) {
                localBusy = true
                try { store(change.image, change.url) }
                catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (error: Exception) {
                    android.util.Log.e("KgyMsAvatar", "Avatar cache failed", error)
                    localFailed = true
                } finally { localBusy = false }
            }
            remoteState = state
        }
    }

    /** Ghi (hoặc xoá, khi [image] null) ảnh cache rồi cập nhật màn hình. */
    private suspend fun store(image: ByteArray?, url: String) {
        val next = withContext(Dispatchers.IO) {
            if (image == null) {
                file.delete()
                urlFile.delete()
                check(!file.baseFile.exists()) { "Avatar could not be removed" }
                null
            } else {
                var output: java.io.FileOutputStream? = null
                try {
                    output = file.startWrite()
                    output.write(image)
                    file.finishWrite(output)
                } catch (error: Exception) {
                    file.failWrite(output)
                    throw error
                }
                urlFile.writeText(url)
                decodeMemberAvatar(context, Uri.fromFile(file.baseFile)) ?: throw IOException("Unreadable avatar")
            }
        }
        bitmap = next?.asImageBitmap()
        avatarUri = if (next != null) Uri.fromFile(file.baseFile).toString() else null
    }

    /** The shell owns this job, so leaving Edit/Profile does not cancel an import. */
    fun select(uri: String?) {
        if (busy) return
        if (uri == null && remote != null) return remote.remove()
        localBusy = true
        localFailed = false
        scope.launch {
            try {
                // Thu nhỏ về tối đa 384px trước khi lưu hoặc upload.
                val image = if (uri == null) null else withContext(Dispatchers.IO) {
                    val decoded = decodeMemberAvatar(context, Uri.parse(uri))
                        ?: throw IOException("Unreadable avatar")
                    val format = if (decoded.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                    java.io.ByteArrayOutputStream().also {
                        if (!decoded.compress(format, 88, it)) throw IOException("Avatar encoding failed")
                    }.toByteArray()
                }
                // Với tài khoản thật, cache chỉ đổi sau khi máy chủ nhận ảnh (xem observeRemote).
                if (image != null && remote != null) remote.upload(image) else store(image, "")
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.e("KgyMsAvatar", "Avatar update failed", error)
                localFailed = true
            } finally { localBusy = false }
        }
    }
}

@Composable
internal fun rememberMemberAvatarState(initialName: String = ""): MemberAvatarState {
    val account = LocalMemberAccount.current
    val remote = LocalAvatarModel.current
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val name = rememberSaveable(account?.uid) { mutableStateOf(initialName) }
    val state = remember(context, scope, account?.uid) { MemberAvatarState(context, scope, name, account, remote) }
    LaunchedEffect(state) {
        state.restore()
        state.observeRemote()
    }
    LaunchedEffect(initialName, account?.uid) { if (account != null) state.name = initialName }
    return state
}
