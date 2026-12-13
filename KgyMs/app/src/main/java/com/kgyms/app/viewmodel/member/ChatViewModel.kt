package com.kgyms.app.viewmodel.member

import android.util.Log
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.math.BigDecimal
import java.math.MathContext
import java.util.Date
import java.util.Locale
import java.util.UUID

class ChatViewModel(
    private val repository: BobChatRepository = BobChatRepository()
) : ViewModel() {

    private val _messages = MutableStateFlow<List<ChatMessageDto>>(emptyList())
    val messages: StateFlow<List<ChatMessageDto>> = _messages.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    private val _isClearing = MutableStateFlow(false)
    val isClearing: StateFlow<Boolean> = _isClearing.asStateFlow()
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    // Never write an unauthenticated session into a shared Firebase demo account.
    private val uid = repository.currentUid
    private var listener: ValueEventListener? = null
    private var activeRequest: Job? = null
    private var remoteMessages = emptyList<ChatMessageDto>()
    private val pendingMessages = linkedMapOf<String, ChatMessageDto>()
    private val savedMessageIds = mutableSetOf<String>()
    private var welcome: ChatMessageDto? = null
    private var historyVersion = 0
    private var lastMessageTimestamp = 0L
    // Avoid repeating a Google Search request that has already hit the project's quota.
    private var googleSearchUnavailableForSession = false

    init {
        listener = uid?.let { repository.observeHistory(it, ::onHistoryUpdated, ::onHistoryUnavailable) }
        when {
            uid == null -> showWelcome(INITIAL_WELCOME)
            listener == null -> onHistoryUnavailable()
        }
    }

    private fun onHistoryUpdated(messages: List<ChatMessageDto>) {
        remoteMessages = messages
        messages.forEach { message ->
            if (savedMessageIds.remove(message.id)) pendingMessages.remove(message.id)
        }
        if (messages.isEmpty() && pendingMessages.isEmpty() && welcome == null && !_isClearing.value) {
            showWelcome(INITIAL_WELCOME)
        } else {
            publishHistory()
        }
    }

    private fun onHistoryUnavailable() {
        if (_messages.value.isEmpty()) showWelcome(INITIAL_WELCOME)
        _statusMessage.value = "Không tải được lịch sử chat. Tin nhắn mới có thể chưa được lưu."
    }

    private fun publishHistory() {
        _messages.value = (listOfNotNull(welcome) + remoteMessages + pendingMessages.values)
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
                !saved -> if (!_isClearing.value) {
                    _statusMessage.value = "Không lưu được tin nhắn vào lịch sử chat."
                }
                remoteMessages.any { it.id == message.id } -> pendingMessages.remove(message.id)
                else -> savedMessageIds.add(message.id)
            }
        }
    }

    private fun nextMessageTimestamp(): Long {
        lastMessageTimestamp = maxOf(System.currentTimeMillis(), lastMessageTimestamp + 1)
        return lastMessageTimestamp
    }

    fun sendMessage(userText: String) {
        val messageText = userText.trim()
        if (messageText.isEmpty() || _isLoading.value || _isClearing.value) return

        _isLoading.value = true
        activeRequest = viewModelScope.launch {
            _statusMessage.value = null
            val conversationBeforeMessage = _messages.value
                .filterNot { it.id == welcome?.id }
                .takeLast(MAX_HISTORY_MESSAGES)
            val localUserMessage = ChatMessageDto(
                id = UUID.randomUUID().toString(),
                text = messageText,
                sender = "user",
                isUser = true,
                senderIsUser = true,
                timestamp = nextMessageTimestamp()
            )
            try {
                addMessage(localUserMessage)
                val reply = generateGeminiResponse(messageText, conversationBeforeMessage)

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
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Failed to send chat message", error)
                // Keep the user's message visible and show transport failures as status,
                // not as a fake assistant reply that would be saved in chat history.
                _statusMessage.value = userFacingAiError(error)
            } finally {
                _isLoading.value = false
            }
        }
    }

    private suspend fun generateGeminiResponse(
        currentQuestion: String,
        conversationHistory: List<ChatMessageDto>,
        skipGoogleSearch: Boolean = false
    ): GeneratedChatReply {
        answerCurrentDateTime(currentQuestion)?.let { answer ->
            Log.d(TAG, "Answered a date/time question locally without calling Gemini")
            return GeneratedChatReply(text = answer)
        }

        calculateQuickMath(currentQuestion)?.let { answer ->
            Log.d(TAG, "Answered a basic arithmetic question locally")
            return GeneratedChatReply(text = answer)
        }

        val normalizedQuestion = currentQuestion
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()
        if (normalizedQuestion in GREETINGS) {
            return GeneratedChatReply(
                text = "Chào bạn! Bob luôn sẵn sàng hỗ trợ tại KgyMs. Bạn muốn hỏi về lịch tập, bài tập hay gói hội viên?"
            )
        }

        val requestStartedAt = SystemClock.elapsedRealtime()
        val currentTime = SimpleDateFormat(
            "HH:mm, EEEE dd/MM/yyyy z",
            Locale.forLanguageTag("vi-VN")
        ).format(Date())
        val needsGoogleSearch = shouldUseGoogleSearch(currentQuestion)
        val useGoogleSearch = needsGoogleSearch &&
            !skipGoogleSearch &&
            !googleSearchUnavailableForSession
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

        val history = conversationHistory.map { message ->
            content(role = if (message.isMessageFromUser) "user" else "model") {
                text(message.text)
            }
        }
        try {
            val response = model.startChat(history = history).sendMessage(currentQuestion)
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
            val safeReplyText = if (needsGoogleSearch && !useGoogleSearch) {
                "Bob chưa thể xác minh thông tin mới nhất trên web do Google Search đang bị giới hạn. " +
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
                googleSearchUnavailableForSession = true
                Log.w(TAG, "Google Search quota unavailable; retrying once without Search")
                return generateGeminiResponse(
                    currentQuestion = currentQuestion,
                    conversationHistory = conversationHistory,
                    skipGoogleSearch = true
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
        val message = when {
            "app check" in details || "appcheck" in details ->
                "Firebase đã từ chối App Check. Với bản debug, hãy đăng ký debug token của thiết bị trong Firebase Console."
            "403" in details || "permission_denied" in details ->
                "Firebase từ chối yêu cầu (403). Kiểm tra App Check và giới hạn API key trong Firebase/Google Cloud Console."
            "404" in details || "genai config not found" in details || "api not configured" in details ->
                "Firebase AI Logic chưa được bật hoặc chưa cấu hình cho dự án KgyMs."
            "429" in details || "quota" in details ->
                "Dịch vụ AI hoặc Google Search đang hết hạn mức. Tìm kiếm web có thể cần bật billing cho dự án Gemini; kiểm tra hạn mức rồi thử lại."
            "timeout" in details || "network" in details || "connection" in details ->
                "Không kết nối được dịch vụ AI. Kiểm tra mạng rồi thử lại."
            else -> "Bob chưa gọi được dịch vụ AI. Kiểm tra mạng và cấu hình Firebase; xem Logcat với tag $TAG để biết chi tiết."
        }
        return "$message Tin nhắn của bạn vẫn được giữ trong cuộc trò chuyện."
    }

    private fun shouldUseGoogleSearch(question: String): Boolean {
        val normalized = normalizeForIntent(question)
        return WEB_SEARCH_INTENTS.any(normalized::contains) ||
            normalized.startsWith("ai la ") ||
            " la ai" in normalized ||
            normalized.startsWith("who is ") ||
            "latest" in normalized ||
            "most recent" in normalized
    }

    private fun normalizeForIntent(question: String): String =
        Normalizer.normalize(question.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace('đ', 'd')
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    private data class GeneratedChatReply(
        val text: String,
        val groundingSources: List<ChatGroundingSource> = emptyList(),
        val searchEntryPointHtml: String? = null
    )

    private fun answerCurrentDateTime(question: String): String? {
        val normalized = normalizeForIntent(question)

        val asksTime = listOf(
            "may gio", "may h", "gio hien tai", "gio luc nay", "gio la bao nhieu",
            "what time is it", "current time"
        ).any(normalized::contains)
        val asksWeekday = "thu may" in normalized && (
            "hom nay" in normalized || "bay gio" in normalized || "today" in normalized ||
                normalized in setOf(
                    "thu may", "thu may vay", "thu may roi", "thu may the", "cho minh hoi thu may"
                )
            )
        val hasDateWord = "ngay" in normalized || "date" in normalized
        val hasDateQuestionWord = listOf("may", "nao", "bao nhieu", "thang", "what date")
            .any(normalized::contains)
        val asksDate = (hasDateWord && hasDateQuestionWord && (
            "hom nay" in normalized || "bay gio" in normalized || "today" in normalized ||
                normalized.startsWith("ngay ")
            )) || normalized in setOf("ngay hom nay", "ngay thang hom nay")

        if (!asksTime && !asksWeekday && !asksDate) return null

        val now = Date()
        val locale = Locale.forLanguageTag("vi-VN")
        val weekday = SimpleDateFormat("EEEE", locale).format(now)
        val date = SimpleDateFormat("dd/MM/yyyy", locale).format(now)
        val time = SimpleDateFormat("HH:mm", locale).format(now)
        val parts = buildList {
            if (asksWeekday || asksDate) {
                add(
                    when {
                        asksWeekday && asksDate -> "Hôm nay là $weekday, ngày $date"
                        asksWeekday -> "Hôm nay là $weekday"
                        else -> "Hôm nay là ngày $date"
                    }
                )
            }
            if (asksTime) add("bây giờ là $time theo giờ trên thiết bị")
        }
        return parts.joinToString(", ") + "."
    }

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
                    return@launch
                }
                historyVersion++
                remoteMessages = emptyList()
                pendingMessages.clear()
                savedMessageIds.clear()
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

    private companion object {
        const val TAG = "BOB_CHAT_VM"
        const val MODEL_NAME = "gemini-4-hydrogen"
        const val MAX_HISTORY_MESSAGES = 15
        val WEB_SEARCH_INTENTS = setOf(
            "tong thong", "thu tuong", "president", "prime minister", "election", "elections",
            "news", "tin tuc", "moi nhat", "hien nay", "hien tai", "cap nhat", "latest",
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
        val GREETINGS = setOf("chào", "chào bạn", "xin chào", "alo", "lô", "hi", "hello", "hey", "chao", "lo")
    }
}
