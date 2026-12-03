package com.kgyms.app.ui.member.chat

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.data.model.ChatMessage
import com.kgyms.app.data.model.ChatMessageType
import com.kgyms.app.ui.components.ExerciseVideoDialog
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.viewmodel.chat.ChatViewModel
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_VIDEO_MS = 60_000L
private const val MAX_VIDEO_BYTES = 30L * 1024 * 1024
private const val MAX_IMAGE_SIDE = 1600

private val images = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

/** Màn chat toàn màn hình giữa [uid] và người còn lại trong cuộc trò chuyện. */
@Composable
fun ChatDialog(uid: String, conversationId: String, peerName: String, onDismiss: () -> Unit) {
    val model: ChatViewModel = viewModel(key = "chat:$uid:$conversationId") { ChatViewModel(conversationId) }
    val state by model.state.collectAsState()
    val context = LocalContext.current
    val list = rememberLazyListState()
    var attaching by remember { mutableStateOf(false) }
    var confirmMedia by remember { mutableStateOf<ActivityResultContracts.PickVisualMedia.VisualMediaType?>(null) }
    var playing by remember { mutableStateOf<String?>(null) }

    val tooBig = tr("Video tối đa 60 giây và 30 MB.", "Videos are limited to 60 seconds and 30 MB.")
    val unreadable = tr("Không đọc được tệp này.", "Could not read this file.")
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.sendImage { withContext(Dispatchers.IO) { compress(context, uri) } }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val info = videoInfo(context, uri)
        when {
            info == null -> model.onError(unreadable)
            info.first > MAX_VIDEO_BYTES || info.second > MAX_VIDEO_MS -> model.onError(tooBig)
            else -> model.sendVideo(info.first) { checkNotNull(context.contentResolver.openInputStream(uri)) }
        }
    }

    LaunchedEffect(conversationId) { model.open() }
    LaunchedEffect(state.messages.lastOrNull()?.id) {
        if (state.messages.isNotEmpty()) {
            list.scrollToItem(state.messages.lastIndex)
            model.markRead()
        }
    }

    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize().testTag("chat_screen"), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text(tr("Đóng", "Close")) }
                    Column(Modifier.weight(1f)) {
                        Text(peerName.ifBlank { tr("Trò chuyện", "Chat") }, fontWeight = FontWeight.Bold)
                        Text(tr("Chỉ hai bạn xem được trong ứng dụng", "Only the two of you can see this in the app"),
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider()
                LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), list,
                    verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                    items(state.messages, key = { it.id }) { message ->
                        Bubble(message, mine = message.senderUid == uid, model) { playing = message.url }
                    }
                }
                if (state.isOpening || state.isSending) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.uploadPercent?.let { Text(tr("Đang tải video: $it%", "Uploading video: $it%"), Modifier.padding(horizontal = 12.dp)) }
                state.error?.let { Text(it, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.error) }
                if (state.canSend) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            TextButton(onClick = { attaching = true }, enabled = !state.isSending,
                                modifier = Modifier.testTag("chat_attach")) { Text("+", fontSize = 22.sp) }
                            DropdownMenu(attaching, { attaching = false }) {
                                DropdownMenuItem({ Text(tr("Gửi ảnh", "Photo")) }, {
                                    attaching = false; confirmMedia = ActivityResultContracts.PickVisualMedia.ImageOnly
                                })
                                DropdownMenuItem({ Text(tr("Gửi video (tối đa 60 giây)", "Video (60s max)")) }, {
                                    attaching = false; confirmMedia = ActivityResultContracts.PickVisualMedia.VideoOnly
                                })
                            }
                        }
                        OutlinedTextField(state.draft, model::onDraft, Modifier.weight(1f).testTag("chat_input"),
                            placeholder = { Text(tr("Nhắn tin…", "Message…")) }, maxLines = 4)
                        TextButton(onClick = model::sendText, enabled = !state.isSending && state.draft.isNotBlank(),
                            modifier = Modifier.testTag("chat_send")) { Text(tr("Gửi", "Send")) }
                    }
                } else if (!state.isOpening) {
                    Text(tr("Chỉ xem lại được: gói đã hết hạn hoặc huấn luyện viên đã đổi.",
                        "Read only: the package ended or the trainer changed."), Modifier.fillMaxWidth().padding(16.dp))
                }
            }
        }
    }

    confirmMedia?.let { type ->
        AlertDialog(
            onDismissRequest = { confirmMedia = null },
            title = { Text(tr("Lưu ý khi gửi ảnh, video", "Before you share media")) },
            text = { Text(tr("Tệp được lưu trên dịch vụ lưu trữ bên ngoài (Cloudinary). Ai có đường dẫn đều xem được, vì vậy đừng gửi nội dung nhạy cảm.",
                "Files are stored on an external service (Cloudinary). Anyone with the link can view them, so do not send sensitive content.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmMedia = null
                    val picker = if (type == ActivityResultContracts.PickVisualMedia.ImageOnly) imagePicker else videoPicker
                    picker.launch(PickVisualMediaRequest(type))
                }) { Text(tr("Chọn tệp", "Choose")) }
            },
            dismissButton = { TextButton(onClick = { confirmMedia = null }) { Text(tr("Huỷ", "Cancel")) } }
        )
    }
    playing?.let {
        ExerciseVideoDialog(it, tr("Đóng", "Close"), tr("Không phát được video.", "Could not play this video.")) { playing = null }
    }
}

@Composable
private fun Bubble(message: ChatMessage, mine: Boolean, model: ChatViewModel, onPlay: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
        Surface(shape = RoundedCornerShape(16.dp), color = if (mine) colors.primaryContainer else colors.surfaceVariant,
            contentColor = if (mine) colors.onPrimaryContainer else colors.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 280.dp)) {
            when (message.type) {
                ChatMessageType.IMAGE -> RemoteImage(message.url, model)
                ChatMessageType.VIDEO -> Text(tr("▶ Xem video", "▶ Play video"), Modifier.clickable(onClick = onPlay).padding(16.dp))
                else -> Text(linkified(message.text), Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
            }
        }
        Text(message.sentAt, fontSize = 11.sp, color = colors.onSurfaceVariant)
    }
}

private val LINK = Regex("https://\\S+")

/** Link https trong tin nhắn (Meet, Zoom...) bấm mở được. */
private fun linkified(text: String): AnnotatedString = buildAnnotatedString {
    append(text)
    LINK.findAll(text).forEach {
        addLink(LinkAnnotation.Url(it.value, TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))),
            it.range.first, it.range.last + 1)
    }
}

@Composable
private fun RemoteImage(url: String, model: ChatViewModel) {
    val bitmap by produceState(images.get(url), url) {
        if (value == null) value = runCatching {
            val bytes = model.download(url)
            withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
        }.getOrNull()?.also { images.put(url, it) }
    }
    val image = bitmap
    if (image == null) Text(tr("Đang tải ảnh…", "Loading photo…"), Modifier.padding(16.dp))
    else Image(image.asImageBitmap(), tr("Ảnh đã gửi", "Shared photo"), Modifier.widthIn(max = 260.dp))
}

/** Thu nhỏ cạnh dài về tối đa [MAX_IMAGE_SIDE] và nén JPEG. */
private fun compress(context: Context, uri: Uri): ByteArray {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_IMAGE_SIDE) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = checkNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }) {
        "Không đọc được ảnh này."
    }
    return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}

/** (dung lượng byte, thời lượng ms); null nếu không đọc được. */
private fun videoInfo(context: Context, uri: Uri): Pair<Long, Long>? = runCatching {
    val size = context.contentResolver.openAssetFileDescriptor(uri, "r")!!.use { it.length }
    val retriever = MediaMetadataRetriever()
    val duration = try {
        retriever.setDataSource(context, uri)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
    } finally {
        retriever.release()
    }
    (size to duration).takeIf { size > 0 }
}.getOrNull()
