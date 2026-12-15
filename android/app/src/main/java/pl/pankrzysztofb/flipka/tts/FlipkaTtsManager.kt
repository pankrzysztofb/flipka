package pl.pankrzysztofb.flipka.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class TtsVoiceInfo(
    val id: String,
    val displayName: String,
    val languageTag: String
)

class FlipkaTtsManager(context: Context) {

    private var tts: TextToSpeech? = null
    private var isReady = false

    private val _availableVoices = MutableStateFlow<List<TtsVoiceInfo>>(emptyList())
    val availableVoices: StateFlow<List<TtsVoiceInfo>> = _availableVoices.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _warningMessage = MutableStateFlow<String?>(null)
    val warningMessage: StateFlow<String?> = _warningMessage.asStateFlow()

    private var currentLangTag: String = "pl-PL"

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _isSpeaking.value = false
                    }
                })
                refreshVoicesForLanguage(currentLangTag)
            } else {
                isReady = false
                _warningMessage.value = "Syntezator mowy Androida jest niedostępny na tym urządzeniu."
            }
        }
    }

    fun refreshVoicesForLanguage(langTag: String): List<TtsVoiceInfo> {
        currentLangTag = langTag.ifBlank { "pl-PL" }
        val engine = tts
        if (!isReady || engine == null) {
            _availableVoices.value = emptyList()
            return emptyList()
        }

        val prefix = currentLangTag.lowercase(Locale.ROOT).substringBefore('-')
        val allVoices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val usableVoices = allVoices.filter { !it.isNetworkConnectionRequired || it.locale != null }
        val matching = usableVoices.filter { voice ->
            voice.locale?.language?.lowercase(Locale.ROOT) == prefix
        }.sortedWith(
            compareBy<Voice> { it.isNetworkConnectionRequired }
                .thenByDescending { it.quality }
                .thenBy { it.name }
        )

        val chosenList = if (matching.isNotEmpty()) {
            _warningMessage.value = null
            matching
        } else {
            _warningMessage.value = if (allVoices.isNotEmpty()) {
                "Brak zainstalowanego głosu dla $currentLangTag — używam domyślnego."
            } else {
                null
            }
            usableVoices.take(25)
        }

        val mapped = chosenList.map { voice ->
            val localeLabel = voice.locale?.toLanguageTag().orEmpty()
            val cleanName = formatVoiceDisplayName(voice)
            TtsVoiceInfo(
                id = voice.name,
                displayName = if (localeLabel.isNotBlank()) "$cleanName ($localeLabel)" else cleanName,
                languageTag = localeLabel
            )
        }
        _availableVoices.value = mapped
        return mapped
    }

    private fun formatVoiceDisplayName(voice: Voice): String {
        val raw = voice.name
        val offlineTag = if (voice.isNetworkConnectionRequired) "online" else "offline"
        val shortId = raw.substringAfterLast('#').ifBlank { raw }
        return "$shortId · $offlineTag"
    }

    fun speak(
        text: String,
        langTag: String,
        rate: Float,
        slow: Boolean = false,
        preferredVoiceId: String? = null
    ): Boolean {
        val engine = tts ?: return false
        if (!isReady || text.isBlank()) return false

        stop()

        val effectiveLang = langTag.ifBlank { "pl-PL" }
        val locale = Locale.forLanguageTag(effectiveLang)

        var voiceApplied = false
        if (!preferredVoiceId.isNullOrBlank()) {
            val match = runCatching {
                engine.voices?.firstOrNull { it.name == preferredVoiceId }
            }.getOrNull()
            if (match != null) {
                engine.voice = match
                voiceApplied = true
            }
        }
        if (!voiceApplied) {
            engine.language = locale
        }

        val effectiveRate = if (slow) {
            maxOf(0.55f, rate * 0.72f)
        } else {
            rate.coerceIn(0.5f, 1.5f)
        }
        engine.setSpeechRate(effectiveRate)
        engine.setPitch(1.0f)

        val utteranceId = UUID.randomUUID().toString()
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        return result == TextToSpeech.SUCCESS
    }

    fun stop() {
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        isReady = false
    }
}
