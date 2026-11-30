package com.corelearnly.brain.feature.voice

import android.content.Context
import com.corelearnly.brain.domain.VoiceTidy
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tidies a voice note on the phone. With Gemini Nano (ML Kit's on-device
 * Prompt API, on phones that have it) the note gets punctuation, loses false
 * starts, and a spoken list is split one per line. The model's result is
 * used only if it kept the speaker's words (VoiceTidy.keepsWords); otherwise,
 * and on phones without the model, the rules' result is used. Nothing here
 * classifies: no types, sizes or dates.
 */
object Tidier {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var model: GenerativeModel? = null

    enum class Engine { Model, Rules }

    @Volatile var lastEngine: Engine = Engine.Rules
        private set

    private const val PROMPT = """You tidy a voice note so it can be saved as a to-do capture.
Rules:
- Keep the speaker's own words and language, including Hindi or Hinglish words like "kal" or "parso". Never translate.
- Do not add, summarise, explain or guess anything. Do not add dates, times, amounts or priorities.
- Remove filler words (um, uh, like, you know) and repeated false starts.
- Add punctuation and capital letters.
- If the note lists several separate things to do, put each one on its own line. Otherwise keep it as one line.
- Reply with only the tidied text.

Voice note:
"""

    fun tidy(context: Context, heard: String, done: (String) -> Unit) {
        scope.launch {
            val text = tidyNow(heard)
            withContext(Dispatchers.Main) { done(text) }
        }
    }

    suspend fun tidyNow(heard: String): String {
        val rules = VoiceTidy.rules(heard)
        val fromModel = runCatching {
            val m = model ?: Generation.getClient().also { model = it }
            if (m.checkStatus() != FeatureStatus.AVAILABLE) return@runCatching null
            withTimeoutOrNull(10_000) { m.generateContent(PROMPT + heard) }?.candidates?.firstOrNull()?.text?.trim()
        }.getOrNull()
        val tidied = fromModel
            ?.lines()?.map { it.trim().removePrefix("- ").removePrefix("• ").trim() }?.filter { it.isNotEmpty() }?.joinToString("\n")
            ?.takeIf { VoiceTidy.keepsWords(heard, it) }
        lastEngine = if (tidied != null) Engine.Model else Engine.Rules
        return tidied ?: rules
    }

    /** Whether this phone can tidy with the on-device model (for Settings). */
    suspend fun modelAvailable(): Boolean = runCatching {
        (model ?: Generation.getClient().also { model = it }).checkStatus() == FeatureStatus.AVAILABLE
    }.getOrDefault(false)
}
