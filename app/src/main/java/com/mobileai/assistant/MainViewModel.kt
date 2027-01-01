package com.mobileai.assistant

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mobileai.assistant.ai.AssistantEngine
import com.mobileai.assistant.data.Prefs
import com.mobileai.assistant.data.Provider
import com.mobileai.assistant.tools.DeviceTools
import com.mobileai.assistant.tools.PermissionItem
import com.mobileai.assistant.tools.Permissions
import com.mobileai.assistant.voice.SpeechRecognizerManager
import com.mobileai.assistant.voice.Speaker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Role { USER, ASSISTANT }

data class Message(
    val id: Long = System.nanoTime(),
    val role: Role,
    val text: String,
    val usedLocal: Boolean = false,
    val isError: Boolean = false
)

enum class ListeningState { IDLE, LISTENING, THINKING, SPEAKING }

data class UiState(
    val messages: List<Message> = emptyList(),
    val listening: ListeningState = ListeningState.IDLE,
    val partial: String = "",
    val provider: Provider = Provider.GROQ,
    val hasApiKey: Boolean = false,
    val apiKey: String = "",
    val language: String = "ar",
    val voiceOutput: Boolean = true,
    val continuous: Boolean = false,
    val wakeWord: Boolean = false,
    val backgroundService: Boolean = false,
    val model: String = Provider.GROQ.defaultModel,
    val permissions: List<PermissionItem> = emptyList(),
    val snackbar: String? = null
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = Prefs(app)
    private val tools = DeviceTools(app)
    private val engine = AssistantEngine(prefs, tools)
    private val speaker = Speaker(app)
    val recognizer = SpeechRecognizerManager(app)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        refreshSettings()
        _state.update {
            it.copy(
                messages = listOf(
                    Message(role = Role.ASSISTANT, text = greeting(prefs.language))
                )
            )
        }
    }

    fun greeting(lang: String) = if (lang == "ar")
        "أهلًا! أنا المساعد. اضغط على الميكروفون واتكلم، أو اكتب أمرك تحت.\nالأوامر المحلية (كشاف، صوت، بطارية...) شغالة مجانًا بدون إنترنت."
    else "Hi! Tap the mic and speak, or type below.\nOffline commands (flashlight, volume, battery...) work for free."

    fun refreshSettings() {
        val lang = prefs.language
        val currentProvider = Provider.byId(prefs.provider)
        val key = prefs.keyFor(currentProvider.id)
        _state.update {
            it.copy(
                provider = currentProvider,
                hasApiKey = key.isNotBlank(),
                apiKey = key,
                language = lang,
                voiceOutput = prefs.voiceOutput,
                continuous = prefs.continuousListening,
                wakeWord = prefs.wakeWord,
                backgroundService = prefs.isServiceEnabled,
                model = prefs.model,
                permissions = Permissions.checklist(getApplication())
            )
        }
    }

    // ---------------------------------------------------------------- settings actions

    fun setProvider(p: Provider) {
        prefs.provider = p.id
        refreshSettings()
    }

    fun saveApiKey(key: String) {
        prefs.setKeyFor(prefs.provider, key)
        refreshSettings()
        _state.update { it.copy(snackbar = if (key.isBlank()) "تم حذف المفتاح" else "تم حفظ المفتاح ✓") }
    }

    fun setLanguage(l: String) { prefs.language = l; refreshSettings() }
    fun setVoice(v: Boolean) { prefs.voiceOutput = v; if (!v) speaker.stop(); refreshSettings() }
    fun setContinuous(v: Boolean) { prefs.continuousListening = v; refreshSettings() }
    fun setWakeWord(v: Boolean) { prefs.wakeWord = v; refreshSettings() }
    fun setBackgroundService(enabled: Boolean) {
        prefs.isServiceEnabled = enabled
        refreshSettings()
        if (enabled) {
            AssistantForegroundService.startService(getApplication())
        } else {
            AssistantForegroundService.stopService(getApplication())
        }
    }
    fun setModel(m: String) { prefs.model = m; refreshSettings() }
    fun snackbarHandled() = _state.update { it.copy(snackbar = null) }

    // ---------------------------------------------------------------- voice

    fun startListening() {
        if (_state.value.listening == ListeningState.LISTENING) { stopListening(); return }
        speaker.stop()
        _state.update { it.copy(listening = ListeningState.LISTENING, partial = "") }
        recognizer.start(_state.value.language, object : SpeechRecognizerManager.Callback {
            override fun onReady() = Unit
            override fun onPartial(text: String) = _state.update { it.copy(partial = text) }
            override fun onFinal(text: String) {
                _state.update { it.copy(partial = "") }
                submit(text)
            }
            override fun onError(message: String) {
                _state.update { it.copy(listening = ListeningState.IDLE, partial = "", snackbar = message) }
            }
            override fun onEnd() {
                if (_state.value.listening == ListeningState.LISTENING)
                    _state.update { it.copy(listening = ListeningState.IDLE) }
            }
        })
    }

    fun onMicDenied() {
        _state.update {
            it.copy(
                listening = ListeningState.IDLE,
                snackbar = if (it.language == "ar")
                    "محتاج صلاحية الميكروفون عشان تسمعك. تقدر تكتب أمرك تحت، أو تفعّلها من الإعدادات."
                else "Microphone permission is needed for voice. You can type instead, or enable it in Settings."
            )
        }
    }

    fun stopListening() {
        recognizer.stop()
        _state.update { it.copy(listening = ListeningState.IDLE, partial = "") }
    }

    fun submit(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        _state.update {
            it.copy(
                messages = it.messages + Message(role = Role.USER, text = trimmed),
                listening = ListeningState.THINKING,
                partial = ""
            )
        }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Default) { engine.handle(trimmed) }
            _state.update {
                it.copy(
                    messages = it.messages + Message(role = Role.ASSISTANT, text = outcome.reply, usedLocal = outcome.usedLocal, isError = outcome.error),
                    listening = ListeningState.IDLE
                )
            }
            if (prefs.voiceOutput) {
                _state.update { it.copy(listening = ListeningState.SPEAKING) }
                speaker.speak(outcome.reply)
                speaker.awaitDone(timeoutMs = 15_000)
            }
            _state.update { it.copy(listening = ListeningState.IDLE) }
            if (prefs.continuousListening && !outcome.error) {
                kotlinx.coroutines.delay(350)
                _state.value.let { if (it.listening == ListeningState.IDLE) startListening() }
            }
        }
    }

    fun speakAgain(text: String) { speaker.speak(text) }

    fun clearChat() {
        _state.update { it.copy(messages = listOf(Message(role = Role.ASSISTANT, text = greeting(prefs.language)))) }
    }

    override fun onCleared() {
        recognizer.release()
        speaker.shutdown()
        super.onCleared()
    }
}
