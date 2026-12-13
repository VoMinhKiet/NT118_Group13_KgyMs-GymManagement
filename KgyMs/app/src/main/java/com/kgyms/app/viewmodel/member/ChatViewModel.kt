package com.kgyms.app.viewmodel.member

import android.util.Log
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.database.ValueEventListener
import com.kgyms.app.data.repository.ChatGroundingSource
import com.kgyms.app.data.repository.ChatMessageDto
import com.kgyms.app.data.repository.BobChatRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.math.BigDecimal
import java.math.MathContext
import java.util.Date
import java.util.Locale
import java.util.UUID

class ChatViewModel(
    private val repository: BobChatRepository = BobChatRepository(),
    private val uid: String? = repository.currentUid,
) : ViewModel() {

    private val _messages = MutableStateFlow<List<ChatMessageDto>>(emptyList())
    val messages: StateFlow<List<ChatMessageDto>> = _messages.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    private val _isHistoryLoading = MutableStateFlow(uid != null)
    val isHistoryLoading: StateFlow<Boolean> = _isHistoryLoading.asStateFlow()
    private val _isClearing = MutableStateFlow(false)
    val isClearing: StateFlow<Boolean> = _isClearing.asStateFlow()
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()
    private val _historyWarning = MutableStateFlow<String?>(null)
    val historyWarning: StateFlow<String?> = _historyWarning.asStateFlow()
    private val failedMessage = MutableStateFlow<ChatMessageDto?>(null)
    val failedRequest: StateFlow<ChatMessageDto?> = failedMessage.asStateFlow()

    private var listener: ValueEventListener? = null
    private var activeRequest: Job? = null
    private var remoteMessages = emptyList<ChatMessageDto>()
    private val pendingMessages = linkedMapOf<String, ChatMessageDto>()
    private val savedMessageIds = mutableSetOf<String>()
    private var welcome: ChatMessageDto? = null
    private var receivedHistory = false
    private var historyReadFailed = false
    private var historyVersion = 0
    private var lastMessageTimestamp = 0L
    private var googleSearchRetryAfter = 0L

    init {
        showWelcome(INITIAL_WELCOME)
        listener = uid?.let { repository.observeHistory(it, ::onHistoryUpdated, ::onHistoryUnavailable) }
        if (uid != null) {
            if (listener == null) {
                onHistoryUnavailable()
            } else {
                viewModelScope.launch {
                    delay(INITIAL_HISTORY_WAIT_MILLIS)
                    _isHistoryLoading.value = false
                }
            }
        }
    }

    private fun onHistoryUpdated(messages: List<ChatMessageDto>) {
        _isHistoryLoading.value = false
        if (!receivedHistory) {
            receivedHistory = true
            if (messages.any { it.id !in pendingMessages }) welcome = null
        }
        remoteMessages = messages
        lastMessageTimestamp = maxOf(lastMessageTimestamp, messages.lastOrNull()?.timestamp ?: 0)
        messages.forEach { message ->
            if (savedMessageIds.remove(message.id)) pendingMessages.remove(message.id)
        }
        if (_isClearing.value) return
        if (messages.isEmpty() && pendingMessages.isEmpty() && welcome == null) {
            showWelcome(INITIAL_WELCOME)
        } else {
            publishHistory()
        }
    }

    private fun onHistoryUnavailable() {
        _isHistoryLoading.value = false
        historyReadFailed = true
        _historyWarning.value = HISTORY_READ_WARNING
    }

    private fun publishHistory() {
        _messages.value = listOfNotNull(welcome) + (remoteMessages + pendingMessages.values)
            .distinctBy { it.id }
            .sortedBy { it.timestamp }
    }

    private fun showWelcome(text: String) {
        welcome = ChatMessageDto(
            id = UUID.randomUUID().toString(),
            text = text,
            sender = "bot",
            isUser = false,
            timestamp = System.currentTimeMillis()
        )
        publishHistory()
    }

    private fun addMessage(message: ChatMessageDto) {
        pendingMessages[message.id] = message
        publishHistory()
        val accountUid = uid ?: return
        val version = historyVersion
        viewModelScope.launch {
            val saved = repository.saveMessage(accountUid, message)
            if (version != historyVersion) return@launch
            when {
                !saved -> _historyWarning.value = "Một số tin nhắn chỉ được giữ trong phiên này."
                remoteMessages.any { it.id == message.id } -> pendingMessages.remove(message.id)
                else -> savedMessageIds.add(message.id)
            }
        }
    }

    private fun nextMessageTimestamp(): Long {
        lastMessageTimestamp = maxOf(System.currentTimeMillis(), lastMessageTimestamp + 1)
        return lastMessageTimestamp
    }

    fun sendMessage(userText: String): Boolean {
        val messageText = userText.trim()
        if (messageText.isEmpty() || _isLoading.value || _isClearing.value || _isHistoryLoading.value) return false

        val message = ChatMessageDto(
            id = UUID.randomUUID().toString(),
            text = messageText,
            sender = "user",
            isUser = true,
            senderIsUser = true,
            timestamp = nextMessageTimestamp()
        )
        requestReply(message, saveUserMessage = true)
        return true
    }

    fun retryReply() {
        if (_isLoading.value || _isClearing.value) return
        failedMessage.value?.let { requestReply(it, saveUserMessage = false) }
    }

    private fun requestReply(message: ChatMessageDto, saveUserMessage: Boolean) {
        _isLoading.value = true
        activeRequest = viewModelScope.launch {
            _statusMessage.value = null
            failedMessage.value = null
            try {
                if (saveUserMessage) addMessage(message)
                val history = _messages.value.filterNot { it.id == welcome?.id || it.id == message.id }
                val reply = withTimeoutOrNull(REPLY_TIMEOUT_MILLIS) {
                    generateGeminiResponse(message.text, history)
                }
                if (reply == null) {
                    failedMessage.value = message
                    _statusMessage.value = "Bob phản hồi quá lâu. Bạn có thể thử lại."
                    return@launch
                }
                currentCoroutineContext().ensureActive()

                val localBotMessage = ChatMessageDto(
                    id = UUID.randomUUID().toString(),
                    text = reply.text,
                    sender = "bot",
                    isUser = false,
                    senderIsUser = false,
                    timestamp = nextMessageTimestamp(),
                    groundingSources = reply.groundingSources,
                    searchEntryPointHtml = reply.searchEntryPointHtml
                )
                addMessage(localBotMessage)
            } catch (cancelled: CancellationException) {
                if (_isClearing.value) failedMessage.value = message
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Failed to send chat message", error)
                failedMessage.value = message
                _statusMessage.value = userFacingAiError(error)
            } finally {
                _isLoading.value = false
            }
        }
    }

    private suspend fun generateGeminiResponse(
        currentQuestion: String,
        conversationHistory: List<ChatMessageDto>
    ): GeneratedChatReply {
        answerBobDateTime(currentQuestion)?.let { answer ->
            Log.d(TAG, "Answered a date/time question locally without calling Gemini")
            return GeneratedChatReply(text = answer)
        }

        calculateQuickMath(currentQuestion)?.let { answer ->
            Log.d(TAG, "Answered a basic arithmetic question locally")
            return GeneratedChatReply(text = answer)
        }

        val normalizedQuestion = currentQuestion.lowercase(Locale.ROOT)
            .trim().trimEnd('!', '.', '?').trimEnd().replace(Regex("\\s+"), " ")
        if (normalizedQuestion in GREETINGS) {
            return GeneratedChatReply(
                text = if (normalizedQuestion in ENGLISH_GREETINGS) {
                    "Hi! I'm Bob. How can I help?"
                } else {
                    "Chào bạn! Bob có thể giúp gì cho bạn?"
                }
            )
        }

        val requestStartedAt = SystemClock.elapsedRealtime()
        val currentTime = SimpleDateFormat(
            "HH:mm, EEEE dd/MM/yyyy z",
            Locale.forLanguageTag("vi-VN")
        ).format(Date())
        val needsGoogleSearch = shouldUseGoogleSearch(currentQuestion)
        val useGoogleSearch = needsGoogleSearch && requestStartedAt >= googleSearchRetryAfter
        val history = buildBobPrompt(conversationHistory, currentQuestion).map { turn ->
            content(role = if (turn.fromUser) "user" else "model") {
                text(turn.text)
            }
        }
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            systemInstruction = content {
                text(
                    "Bạn là Bob, trợ lý AI đa dụng trong ứng dụng KgyMs. " +
                        "Hãy cố gắng trả lời các câu hỏi phổ thông về học tập, khoa học, toán, lịch sử, công nghệ, đời sống, viết lách " +
                        "và cả phòng gym; không giới hạn câu trả lời vào chủ đề KgyMs. " +
                        "Trả lời bằng ngôn ngữ người dùng đang dùng, mặc định là tiếng Việt; giải thích rõ ràng, đúng trọng tâm " +
                        "và điều chỉnh độ dài theo câu hỏi. " +
                        "Nếu không chắc, hãy nói rõ phần chưa chắc thay vì bịa thông tin. Bạn có thể dùng Google Search để kiểm tra " +
                        "thông tin công khai mới nhất khi câu hỏi cần dữ liệu cập nhật; hãy ưu tiên thông tin có nguồn đáng tin cậy, " +
                        "phân biệt điều đã kiểm chứng với kiến thức nền, và không bịa nguồn. Bạn không có quyền truy cập dữ liệu riêng " +
                        "của tài khoản, lịch tập và thanh toán nếu chúng chưa được đưa vào hội thoại; hãy nói rõ giới hạn đó. " +
                        "Với chủ đề sức khỏe và tập luyện, không chẩn đoán bệnh hoặc khuyến khích tiếp tục tập khi đang đau. " +
                        "Ngày, thứ và giờ hiện tại theo múi giờ thiết bị: $currentTime. " +
                        "Nếu được hỏi về thời gian hiện tại, hãy dùng đúng mốc này, không tự ước lượng."
                )
            },
            tools = if (useGoogleSearch) {
                listOf(Tool.googleSearch())
            } else {
                emptyList()
            }
        )

        try {
            val response = model.generateContent(history)
            val replyText = response.text?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Gemini returned an empty response")
            val grounding = response.candidates.firstOrNull()?.groundingMetadata
            val sources = grounding?.groundingChunks.orEmpty()
                .mapNotNull { chunk ->
                    val web = chunk.web ?: return@mapNotNull null
                    val uri = web.uri?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                        ?: return@mapNotNull null
                    ChatGroundingSource(title = web.title.orEmpty().ifBlank { uri }, uri = uri)
                }
                .distinctBy { it.uri }
            Log.d(
                TAG,
                "Gemini response completed in ${SystemClock.elapsedRealtime() - requestStartedAt}ms " +
                    "(history=${history.size}, webSources=${sources.size})"
            )
            val safeReplyText = if (needsGoogleSearch && sources.isEmpty() &&
                grounding?.searchEntryPoint?.renderedContent.isNullOrBlank()
            ) {
                "Bob chưa có nguồn web để xác minh thông tin mới nhất. " +
                    "Câu trả lời dưới đây dựa trên kiến thức nền và có thể đã cũ:\n\n$replyText"
            } else {
                replyText
            }
            return GeneratedChatReply(
                text = safeReplyText,
                groundingSources = sources,
                searchEntryPointHtml = grounding?.searchEntryPoint?.renderedContent
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e(
                TAG,
                "Gemini request failed after ${SystemClock.elapsedRealtime() - requestStartedAt}ms " +
                    "(model=$MODEL_NAME, type=${error::class.java.simpleName})",
                error
            )
            if (useGoogleSearch && isQuotaError(error)) {
                googleSearchRetryAfter = SystemClock.elapsedRealtime() + GOOGLE_SEARCH_COOLDOWN_MILLIS
                Log.w(TAG, "Google Search quota unavailable; retrying once without Search")
                return generateGeminiResponse(
                    currentQuestion = currentQuestion,
                    conversationHistory = conversationHistory
                )
            }
            throw error
        }
    }

    private fun isQuotaError(error: Throwable): Boolean =
        generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .any { message ->
                val details = message.lowercase(Locale.ROOT)
                "429" in details || "resource_exhausted" in details || "quota" in details
            }

    private fun userFacingAiError(error: Exception): String {
        val details = generateSequence(error as Throwable?) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase(Locale.ROOT)
        return when {
            "app check" in details || "appcheck" in details ->
                "Bob chưa kết nối được vì Firebase từ chối xác thực ứng dụng."
            "403" in details || "permission_denied" in details ->
                "Firebase từ chối yêu cầu của Bob (403)."
            "404" in details || "genai config not found" in details || "api not configured" in details ->
                "Bob chưa kết nối được với cấu hình AI của KgyMs."
            "429" in details || "quota" in details ->
                "Dịch vụ AI đang hết hạn mức. Bạn có thể thử lại sau."
            "timeout" in details || "network" in details || "connection" in details ->
                "Không kết nối được dịch vụ AI. Kiểm tra mạng rồi thử lại."
            "empty response" in details -> "Bob chưa tạo được câu trả lời. Bạn có thể thử lại hoặc đổi cách hỏi."
            else -> "Bob gặp lỗi khi trả lời. Bạn có thể thử lại."
        }
    }

    private fun shouldUseGoogleSearch(question: String): Boolean {
        val normalized = normalizeBobQuestion(question)
        val words = " $normalized "
        return WEB_SEARCH_INTENTS.any { " $it " in words } ||
            normalized.startsWith("ai la ") ||
            " la ai " in words ||
            normalized.startsWith("who is ")
    }

    private data class GeneratedChatReply(
        val text: String,
        val groundingSources: List<ChatGroundingSource> = emptyList(),
        val searchEntryPointHtml: String? = null
    )

    private fun calculateQuickMath(question: String): String? {
        val expression = question.trim()
            .replace(Regex("\\s+cộng\\s+", RegexOption.IGNORE_CASE), " + ")
            .replace(Regex("\\s+trừ\\s+", RegexOption.IGNORE_CASE), " - ")
            .replace(Regex("\\s+nhân\\s+", RegexOption.IGNORE_CASE), " * ")
            .replace(Regex("\\s+chia\\s+", RegexOption.IGNORE_CASE), " / ")
        val match = QUICK_MATH_REGEX.matchEntire(expression) ?: return null
        val left = match.groupValues[1].replace(',', '.').toBigDecimalOrNull() ?: return null
        val operator = match.groupValues[2]
        val right = match.groupValues[3].replace(',', '.').toBigDecimalOrNull() ?: return null

        if (operator in setOf("/", "÷") && right.compareTo(BigDecimal.ZERO) == 0) {
            return "Không thể chia cho 0."
        }

        val result = try {
            when (operator) {
                "+" -> left.add(right)
                "-" -> left.subtract(right)
                "*", "×" -> left.multiply(right)
                "/", "÷" -> left.divide(right, MathContext.DECIMAL64)
                else -> return null
            }
        } catch (_: ArithmeticException) {
            return null
        }
        return "Kết quả là ${result.stripTrailingZeros().toPlainString()}."
    }

    fun clearHistory() {
        if (_isClearing.value) return
        _isClearing.value = true
        viewModelScope.launch {
            try {
                activeRequest?.cancelAndJoin()
                activeRequest = null
                _isLoading.value = false
                if (uid != null && !repository.clearHistory(uid)) {
                    _statusMessage.value = "Không xóa được lịch sử. Kiểm tra kết nối rồi thử lại nhé."
                    publishHistory()
                    return@launch
                }
                historyVersion++
                remoteMessages = emptyList()
                pendingMessages.clear()
                savedMessageIds.clear()
                _historyWarning.value = HISTORY_READ_WARNING.takeIf { historyReadFailed }
                failedMessage.value = null
                _statusMessage.value = null
                showWelcome("Xin chào! Lịch sử trò chuyện đã được làm mới. Bạn có thể hỏi Bob về KgyMs hoặc các kiến thức chung như học tập, toán, khoa học và công nghệ.")
            } finally {
                _isClearing.value = false
            }
        }
    }

    override fun onCleared() {
        uid?.let { repository.removeListener(it, listener) }
    }

    companion object {
        internal fun factory(accountUid: String?) = viewModelFactory {
            initializer { ChatViewModel(uid = accountUid) }
        }

        private const val TAG = "BOB_CHAT_VM"
        private const val MODEL_NAME = "gemini-4-hydrogen"
        private const val INITIAL_HISTORY_WAIT_MILLIS = 1_500L
        private const val REPLY_TIMEOUT_MILLIS = 60_000L
        private const val GOOGLE_SEARCH_COOLDOWN_MILLIS = 300_000L
        private const val HISTORY_READ_WARNING = "Không tải được lịch sử trò chuyện."
        private val WEB_SEARCH_INTENTS = setOf(
            "tong thong", "thu tuong", "president", "prime minister", "election", "elections",
            "news", "tin tuc", "moi nhat", "hien nay", "hien tai", "cap nhat", "latest", "most recent",
            "gia hom nay", "price today", "stock price", "exchange rate", "ty gia", "thoi tiet",
            "weather", "lich thi dau", "ket qua hom nay", "khi nao ra", "release date"
        )
        val QUICK_MATH_REGEX = Regex(
            "^\\s*([+-]?\\d+(?:[.,]\\d+)?)\\s*([+\\-*/×÷])\\s*" +
                "([+-]?\\d+(?:[.,]\\d+)?)\\s*(?:=)?\\s*" +
                "(?:(?:bằng\\s*(?:mấy|bao nhiêu))|(?:là\\s*(?:bao nhiêu|mấy))|bằng|là)?\\s*[?!.]*\\s*$",
            RegexOption.IGNORE_CASE
        )
        const val INITIAL_WELCOME = "Xin chào! Tôi là **Bob**, trợ lý AI của KgyMs. Bạn có thể hỏi về phòng tập hoặc các kiến thức chung như học tập, toán, khoa học, công nghệ và đời sống."
        private val ENGLISH_GREETINGS = setOf("hi", "hello", "hey")
        private val GREETINGS = setOf("chào", "chào bạn", "xin chào", "alo", "lô", "chao", "lo") + ENGLISH_GREETINGS
    }
}
