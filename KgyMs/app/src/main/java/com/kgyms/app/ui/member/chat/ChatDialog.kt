package com.kgyms.app.ui.member.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import com.kgyms.app.ui.member.memberAccentBrush
import com.kgyms.app.ui.member.profile.LocalProfilePalette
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
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.kgyms.app.ui.member.MemberTextButton as TextButton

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

    val p = LocalProfilePalette.current
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize().testTag("chat_screen"), color = p.background, contentColor = p.text) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                PeerTopBar(peerName.ifBlank { tr("Trò chuyện", "Chat") },
                    tr("Chỉ hai bạn xem được trong ứng dụng", "Only the two of you can see this in the app"), peerName, onDismiss)
                if (state.isOpening || state.isSending) {
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = p.accent, trackColor = p.tint)
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), list,
                        verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                        itemsIndexed(state.messages, key = { _, m -> m.id }) { index, message ->
                            val day = message.sentAt.substringAfter(' ')
                            if (index == 0 || state.messages[index - 1].sentAt.substringAfter(' ') != day) DayLabel(day)
                            Bubble(message, mine = message.senderUid == uid, model) { playing = message.url }
                        }
                    }
                    if (state.messages.isEmpty() && !state.isOpening && state.error == null) {
                        Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PeerAvatar(peerName, 72.dp)
                            Text(tr("Chưa có tin nhắn nào", "No messages yet"), fontWeight = FontWeight.Bold)
                            Text(tr("Hãy gửi lời chào để bắt đầu.", "Say hello to get started."), color = p.muted)
                        }
                    }
                }
                state.uploadPercent?.let {
                    Text(tr("Đang tải video: $it%", "Uploading video: $it%"), Modifier.padding(horizontal = 16.dp), color = p.muted)
                }
                state.error?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = p.danger) }
                if (state.canSend) {
                    Surface(color = p.card, contentColor = p.text, shadowElevation = 8.dp) {
                        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box {
                                FilledTonalIconButton(onClick = { attaching = true }, enabled = !state.isSending,
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = p.tint, contentColor = p.accent),
                                    modifier = Modifier.size(52.dp).testTag("chat_attach")) {
                                    Icon(Icons.Filled.Add, tr("Gửi tệp", "Attach"))
                                }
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
                                placeholder = { Text(tr("Nhắn tin…", "Message…"), color = p.muted) }, maxLines = 4,
                                shape = RoundedCornerShape(26.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = p.text, unfocusedTextColor = p.text, cursorColor = p.accent,
                                    focusedBorderColor = p.accent, unfocusedBorderColor = p.border,
                                    focusedContainerColor = p.background, unfocusedContainerColor = p.background))
                            val ready = !state.isSending && state.draft.isNotBlank()
                            FilledIconButton(onClick = model::sendText, enabled = ready,
                                colors = IconButtonDefaults.filledIconButtonColors(containerColor = p.accent, contentColor = p.background,
                                    disabledContainerColor = p.tint, disabledContentColor = p.muted),
                                modifier = Modifier.size(52.dp).testTag("chat_send")) {
                                Icon(Icons.AutoMirrored.Filled.Send, tr("Gửi", "Send"))
                            }
                        }
                    }
                } else if (!state.isOpening) {
                    Surface(color = p.tint, contentColor = p.text) {
                        Text(tr("Chỉ xem lại được: gói đã hết hạn hoặc huấn luyện viên đã đổi.",
                            "Read only: the package ended or the trainer changed."),
                            Modifier.fillMaxWidth().padding(16.dp), textAlign = TextAlign.Center)
                    }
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
private fun DayLabel(day: String) {
    val p = LocalProfilePalette.current
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(50), color = p.tint, contentColor = p.muted) {
            Text(day, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), fontSize = 12.sp)
        }
    }
}

/** Bong bóng tin nhắn: của mình nằm phải, nền gradient; của người kia nằm trái, nền thẻ. */
@Composable
private fun Bubble(message: ChatMessage, mine: Boolean, model: ChatViewModel, onPlay: () -> Unit) {
    val p = LocalProfilePalette.current
    val shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp,
        bottomStart = if (mine) 20.dp else 6.dp, bottomEnd = if (mine) 6.dp else 20.dp)
    val content = if (mine) Color.White else p.text
    val background = if (mine) Modifier.background(memberAccentBrush(), shape)
    else Modifier.background(p.card, shape).border(1.dp, p.border, shape)

    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
        Box(Modifier.widthIn(max = 280.dp).clip(shape).then(background)) {
            CompositionLocalProvider(LocalContentColor provides content) {
                when (message.type) {
                    ChatMessageType.IMAGE -> RemoteImage(message.url, model)
                    ChatMessageType.VIDEO -> Row(Modifier.clickable(onClick = onPlay).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.PlayArrow, null)
                        Text(tr("Xem video", "Play video"), fontWeight = FontWeight.SemiBold)
                    }
                    else -> Text(linkified(message.text), Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                }
            }
        }
        Text(message.sentAt.substringBefore(' '), Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            fontSize = 11.sp, color = p.muted)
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
