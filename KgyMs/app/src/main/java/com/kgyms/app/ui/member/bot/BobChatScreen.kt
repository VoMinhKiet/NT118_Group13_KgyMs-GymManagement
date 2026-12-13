package com.kgyms.app.ui.member.bot

import android.content.Intent
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.ui.member.LocalMemberAccount
import com.kgyms.app.ui.member.MemberDesignAppearance
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.viewmodel.member.ChatViewModel
import com.kgyms.app.ui.member.MemberTextButton as TextButton
import com.kgyms.app.ui.member.MemberIconButton as IconButton

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun BobChatSheet(
    onDismissRequest: () -> Unit,
    accountUid: String? = LocalMemberAccount.current?.uid,
) {
    MemberDesignAppearance {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            BobChatScreen(
                onHome = onDismissRequest,
                modifier = Modifier.fillMaxSize(),
                viewModel = bobChatViewModel(accountUid),
            )
        }
    }
}

@Composable
fun BobChatScreen(
    onHome: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: ChatViewModel = bobChatViewModel(LocalMemberAccount.current?.uid)
) {
    var userInput by rememberSaveable(viewModel) { mutableStateOf("") }
    val messages by viewModel.messages.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isHistoryLoading by viewModel.isHistoryLoading.collectAsState()
    val isClearing by viewModel.isClearing.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val historyWarning by viewModel.historyWarning.collectAsState()
    val failedRequest by viewModel.failedRequest.collectAsState()
    val canSend = userInput.isNotBlank() && !isLoading && !isClearing && !isHistoryLoading
    val send = { if (viewModel.sendMessage(userInput)) userInput = "" }
    val listState = rememberLazyListState()
    var showClearDialog by rememberSaveable(viewModel) { mutableStateOf(false) }

    // Tự động cuộn xuống tin nhắn mới nhất
    LaunchedEffect(messages.lastOrNull()?.id, messages.size, isLoading) {
        if (messages.isNotEmpty() || isLoading) {
            val lastIndex = if (isLoading) messages.size else messages.lastIndex
            listState.animateScrollToItem(lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
            .padding(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onHome) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = tr("Về trang chủ", "Back to home"),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BobAvatar(40.dp, BobOrange, ink = Color.White)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Bob",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = tr("Bạn đồng hành tập luyện · KgyMs", "Your training buddy · KgyMs"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }
            }

            // Nút xóa lịch sử chat
            IconButton(onClick = { showClearDialog = true }, enabled = !isClearing) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = tr("Xóa lịch sử", "Clear history"),
                    tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
        Spacer(modifier = Modifier.height(16.dp))

        // Chat list
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(messages, key = { it.id }) { message ->
                val isUser = message.isMessageFromUser
                val uriHandler = LocalUriHandler.current
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isUser) BobOrange else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (isUser) AnnotatedString(message.text) else parseMarkdown(message.text),
                                modifier = Modifier.padding(12.dp),
                                color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp
                            )
                        }

                        if (!isUser) {
                            message.searchEntryPointHtml
                                ?.takeIf(String::isNotBlank)
                                ?.let { SearchSuggestions(it) }

                            val sources = message.groundingSources.distinctBy { it.uri }
                                .filter { it.uri.startsWith("https://") || it.uri.startsWith("http://") }
                            if (sources.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = tr("Nguồn tham khảo", "Sources"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    sources.forEach { source ->
                                        Text(
                                            text = source.title.ifBlank { source.uri },
                                            color = BobOrange,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.clickable {
                                                runCatching { uriHandler.openUri(source.uri) }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (isLoading) {
                item {
                    Text(
                        text = tr("Bob đang suy nghĩ...", "Bob is thinking..."),
                        color = BobOrange,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val visibleStatus = when {
            isClearing -> tr("Đang xóa lịch sử…", "Clearing history…")
            isHistoryLoading -> tr("Đang tải lịch sử…", "Loading history…")
            else -> statusMessage
        }
        listOfNotNull(visibleStatus, historyWarning.takeUnless { isClearing }).forEach { message ->
            Text(
                text = message,
                color = if (isClearing || isHistoryLoading) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        if (failedRequest != null && !isClearing && !isLoading) {
            TextButton(onClick = viewModel::retryReply) {
                Text(tr("Thử trả lời lại", "Retry reply"))
            }
        }

        // Input row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = userInput,
                onValueChange = { userInput = it },
                placeholder = { Text(tr("Nhắn gì đó cho Bob...", "Message Bob...")) },
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                singleLine = true,
                enabled = !isClearing,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = { send() }
                )
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = send,
                enabled = canSend,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(
                        if (canSend) BobOrange
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = tr("Gửi", "Send"),
                    tint = if (canSend) Color.White
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // Dialog xác nhận xóa lịch sử
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(tr("Xóa lịch sử trò chuyện", "Clear chat history")) },
            text = { Text(tr("Bạn có chắc chắn muốn xóa toàn bộ lịch sử trò chuyện với Bob không?", "Are you sure you want to delete your entire chat history with Bob?")) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearHistory()
                        showClearDialog = false
                    }
                ) {
                    Text(tr("Xóa", "Delete"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(tr("Hủy", "Cancel"))
                }
            }
        )
    }
}

@Composable
private fun bobChatViewModel(accountUid: String?): ChatViewModel = viewModel(
    key = accountUid?.let { "bob-account-$it" } ?: "bob-guest",
    factory = ChatViewModel.factory(accountUid),
)

@Composable
private fun SearchSuggestions(renderedHtml: String) {
    AndroidView(
        modifier = Modifier
            .fillMaxWidth()
            .height(88.dp)
            .clip(RoundedCornerShape(12.dp)),
        factory = { viewContext ->
            WebView(viewContext).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val uri = request?.url ?: return true
                        if (request.isForMainFrame && request.hasGesture() &&
                            (uri.scheme == "https" || uri.scheme == "http")
                        ) {
                            runCatching {
                                viewContext.startActivity(
                                    Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
                                )
                            }
                        }
                        return true
                    }
                }
                tag = renderedHtml
                loadDataWithBaseURL("https://www.google.com", renderedHtml, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            if (webView.tag != renderedHtml) {
                webView.tag = renderedHtml
                webView.loadDataWithBaseURL("https://www.google.com", renderedHtml, "text/html", "UTF-8", null)
            }
        },
        onRelease = { it.destroy() }
    )
}

fun parseMarkdown(text: String): AnnotatedString {
    val builder = AnnotatedString.Builder()
    var start = 0
    for (match in boldText.findAll(text)) {
        builder.append(text.substring(start, match.range.first))
        builder.pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
        builder.append(match.groupValues[1])
        builder.pop()
        start = match.range.last + 1
    }
    builder.append(text.substring(start))
    return builder.toAnnotatedString()
}

private val boldText = Regex("\\*\\*(.+?)\\*\\*")
