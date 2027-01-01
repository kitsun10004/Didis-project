package com.pooks.app.reader

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class TtsState(
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val speed: Float = 1.0f,
    val currentChunkIndex: Int = 0,
    val totalChunks: Int = 0,
    val error: String? = null
)

class TtsReadAloudController(context: Context) {
    private val _state = MutableStateFlow(TtsState())
    val state: StateFlow<TtsState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var chunks: List<String> = emptyList()
    private var initialized = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            initialized = status == TextToSpeech.SUCCESS
            if (initialized) {
                tts?.language = Locale.getDefault()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        val nextIndex = _state.value.currentChunkIndex + 1
                        if (_state.value.isPlaying && nextIndex < chunks.size) {
                            speakChunk(nextIndex)
                        } else if (nextIndex >= chunks.size) {
                            _state.value = _state.value.copy(isPlaying = false, currentChunkIndex = 0)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            error = "Read-aloud paused due to a speech error."
                        )
                    }
                })
                _state.value = _state.value.copy(isReady = true, error = null)
            } else {
                _state.value = _state.value.copy(
                    isReady = false,
                    error = "Text-to-speech is unavailable on this device."
                )
            }
        }
    }

    fun loadText(rawText: String) {
        val cleaned = rawText
            .replace(Regex("\\s+"), " ")
            .trim()
        chunks = if (cleaned.isEmpty()) {
            emptyList()
        } else {
            cleaned.split(Regex("(?<=[.!?])\\s+"))
                .filter { it.isNotBlank() }
                .chunked(3)
                .map { it.joinToString(" ") }
        }
        _state.value = _state.value.copy(
            currentChunkIndex = 0,
            totalChunks = chunks.size,
            error = if (chunks.isEmpty()) "No readable text found in this section." else null
        )
    }

    fun play() {
        if (!initialized || chunks.isEmpty()) return
        _state.value = _state.value.copy(isPlaying = true, error = null)
        speakChunk(_state.value.currentChunkIndex.coerceIn(0, chunks.lastIndex))
    }

    fun pause() {
        tts?.stop()
        _state.value = _state.value.copy(isPlaying = false)
    }

    fun skipNext() {
        if (chunks.isEmpty()) return
        val next = (_state.value.currentChunkIndex + 1).coerceAtMost(chunks.lastIndex)
        _state.value = _state.value.copy(currentChunkIndex = next)
        if (_state.value.isPlaying) speakChunk(next)
    }

    fun skipPrevious() {
        if (chunks.isEmpty()) return
        val prev = (_state.value.currentChunkIndex - 1).coerceAtLeast(0)
        _state.value = _state.value.copy(currentChunkIndex = prev)
        if (_state.value.isPlaying) speakChunk(prev)
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.6f, 2.0f)
        tts?.setSpeechRate(clamped)
        _state.value = _state.value.copy(speed = clamped)
        if (_state.value.isPlaying && chunks.isNotEmpty()) {
            speakChunk(_state.value.currentChunkIndex)
        }
    }

    private fun speakChunk(index: Int) {
        val text = chunks.getOrNull(index) ?: return
        _state.value = _state.value.copy(currentChunkIndex = index)
        tts?.setSpeechRate(_state.value.speed)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "pooks_tts_$index")
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {}
        tts = null
    }
}
