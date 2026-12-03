package com.kgyms.app.viewmodel.member

import android.util.Log
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import com.google.firebase.database.ValueEventListener
import com.kgyms.app.data.repository.ChatMessageDto
import com.kgyms.app.data.repository.BobChatRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    // Never write an unauthenticated session into a shared Firebase demo account.
    private val uid: String = repository.currentUid ?: "guest-${UUID.randomUUID()}"
    private var listener: ValueEventListener? = null
    private var activeRequest: Job? = null
    private var receivedInitialSnapshot = false
    private var welcomeStarted = false

    init {
        listener = repository.observeHistory(uid, ::onHistoryUpdated)
        if (listener == null) {
            showWelcome(INITIAL_WELCOME)
            _statusMessage.value = "Không tải được lịch sử chat. Tin nhắn mới có thể chưa được lưu."
        }
    }

    private fun onHistoryUpdated(remoteMessages: List<ChatMessageDto>) {
        if (!receivedInitialSnapshot) {
            receivedInitialSnapshot = true
            if (remoteMessages.isEmpty()) {
                showWelcome(INITIAL_WELCOME)
                return
            }
        }

        // Giữ tin nhắn lạc quan trên giao diện cho tới khi Firebase xác nhận đã lưu.
        val pending = _messages.value.filter { it.id.startsWith(LOCAL_ID_PREFIX) }
            .filterNot { local ->
                remoteMessages.any { remote ->
                    remote.text == local.text &&
                        remote.isMessageFromUser == local.isMessageFromUser &&
                        kotlin.math.abs(remote.timestamp - local.timestamp) < PENDING_MATCH_WINDOW_MS
                }
            }
        _messages.value = (remoteMessages + pending).distinctBy { it.id }.sortedBy { it.timestamp }
    }

    private fun showWelcome(text: String) {
        if (welcomeStarted) return
        welcomeStarted = true
        val localWelcome = ChatMessageDto(
            id = "$LOCAL_ID_PREFIX${UUID.randomUUID()}",
            text = text,
            sender = "bot",
            isUser = false,
            timestamp = System.currentTimeMillis()
        )
        _messages.value = listOf(localWelcome)
        viewModelScope.launch {
            repository.saveMessage(uid, text, isUser = false)?.let { saved ->
                _messages.value = _messages.value.map { if (it.id == localWelcome.id) saved else it }
            }
        }
    }

    fun sendMessage(userText: String) {
        val messageText = userText.trim()
        if (messageText.isEmpty() || _isLoading.value) return

        activeRequest = viewModelScope.launch {
            _isLoading.value = true
            _statusMessage.value = null
            val conversationBeforeMessage = _messages.value
                .filterNot { it.id.startsWith(LOCAL_ID_PREFIX) }
                .takeLast(MAX_HISTORY_MESSAGES)
            val localUserMessage = ChatMessageDto(
                id = "$LOCAL_ID_PREFIX${UUID.randomUUID()}",
                text = messageText,
                sender = "user",
                isUser = true,
                timestamp = System.currentTimeMillis()
            )
            _messages.value = _messages.value + localUserMessage

            try {
                launch {
                    repository.saveMessage(uid, messageText, isUser = true)
                }
                val replyText = generateGeminiResponse(messageText, conversationBeforeMessage)

                val localBotMessage = ChatMessageDto(
                    id = "$LOCAL_ID_PREFIX${UUID.randomUUID()}",
                    text = replyText,
                    sender = "bot",
                    isUser = false,
                    timestamp = System.currentTimeMillis()
                )
                _messages.value = _messages.value + localBotMessage
                launch {
                    repository.saveMessage(uid, replyText, isUser = false)?.let { saved ->
                        replaceMessage(localBotMessage.id, saved)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Failed to send chat message", error)
                _messages.value = _messages.value.filterNot { it.id == localUserMessage.id }
                _messages.value = _messages.value + ChatMessageDto(
                    id = "$LOCAL_ID_PREFIX${UUID.randomUUID()}",
                    text = "Bob gặp sự cố khi gửi tin nhắn. Bạn thử lại nhé.",
                    sender = "bot",
                    isUser = false,
                    timestamp = System.currentTimeMillis()
                )
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun replaceMessage(localId: String, savedMessage: ChatMessageDto) {
        _messages.value = _messages.value.map { if (it.id == localId) savedMessage else it }
    }

    private suspend fun generateGeminiResponse(
        currentQuestion: String,
        conversationHistory: List<ChatMessageDto>
    ): String {
        calculateQuickMath(currentQuestion)?.let { answer ->
            Log.d(TAG, "Answered a basic arithmetic question locally")
            return answer
        }

        val normalizedQuestion = currentQuestion
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()
        if (normalizedQuestion in GREETINGS) {
            return "Chào bạn! Bob luôn sẵn sàng hỗ trợ tại KgyMs. Bạn muốn hỏi về lịch tập, bài tập hay gói hội viên?"
        }

        val requestStartedAt = SystemClock.elapsedRealtime()
        return try {
            val currentTime = SimpleDateFormat("HH:mm, dd/MM/yyyy", Locale.forLanguageTag("vi-VN")).format(Date())
            val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = MODEL_NAME,
                systemInstruction = content {
                    text(
                        "Bạn là Bob, trợ lý AI đa dụng trong ứng dụng KgyMs. " +
                            "Hãy cố gắng trả lời các câu hỏi phổ thông về học tập, khoa học, toán, lịch sử, công nghệ, đời sống, viết lách " +
                            "và cả phòng gym; không giới hạn câu trả lời vào chủ đề KgyMs. " +
                            "Trả lời bằng ngôn ngữ người dùng đang dùng, mặc định là tiếng Việt; giải thích rõ ràng, đúng trọng tâm " +
                            "và điều chỉnh độ dài theo câu hỏi. " +
                            "Nếu không chắc, hãy nói rõ phần chưa chắc thay vì bịa thông tin. Bạn không có quyền truy cập internet trực tiếp " +
                            "hay dữ liệu riêng của tài khoản, lịch tập và thanh toán nếu chúng chưa được đưa vào hội thoại; hãy nói rõ giới hạn đó. " +
                            "Với chủ đề sức khỏe và tập luyện, không chẩn đoán bệnh hoặc khuyến khích tiếp tục tập khi đang đau. " +
                            "Thời gian hiện tại trên thiết bị: $currentTime."
                    )
                }
            )

            val history = conversationHistory.map { message ->
                content(role = if (message.isMessageFromUser) "user" else "model") {
                    text(message.text)
                }
            }
            val response = model.startChat(history = history).sendMessage(currentQuestion)
            Log.d(
                TAG,
                "Gemini response completed in ${SystemClock.elapsedRealtime() - requestStartedAt}ms " +
                    "(history=${history.size})"
            )
            response.text?.takeIf { it.isNotBlank() }
                ?: "Bob chưa tạo được câu trả lời. Bạn thử hỏi lại nhé."
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e(TAG, "Gemini request failed after ${SystemClock.elapsedRealtime() - requestStartedAt}ms", error)
            "Bob đang không kết nối được với dịch vụ AI. Bạn thử lại sau nhé."
        }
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
        viewModelScope.launch {
            activeRequest?.cancelAndJoin()
            activeRequest = null
            _isLoading.value = false
            if (!repository.clearHistory(uid)) {
                _statusMessage.value = "Không xóa được lịch sử. Kiểm tra kết nối rồi thử lại nhé."
                return@launch
            }
            _messages.value = emptyList()
            _statusMessage.value = null
            welcomeStarted = false
            showWelcome("Xin chào! Lịch sử trò chuyện đã được làm mới. Bạn có thể hỏi Bob về KgyMs hoặc các kiến thức chung như học tập, toán, khoa học và công nghệ.")
        }
    }

    override fun onCleared() {
        repository.removeListener(uid, listener)
        super.onCleared()
    }

    private companion object {
        const val TAG = "BOB_CHAT_VM"
        const val MODEL_NAME = "gemini-4-hydrogen"
        const val MAX_HISTORY_MESSAGES = 15
        const val LOCAL_ID_PREFIX = "local-"
        const val PENDING_MATCH_WINDOW_MS = 30_000L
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
