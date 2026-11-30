package com.corelearnly.brain.feature.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * Speech to text on the phone. Prefers Android's on-device recognizer (no
 * audio leaves the phone); falls back to the default recognizer asked to
 * prefer offline. Keeps listening across pauses until the user taps Stop,
 * so a long dump isn't cut off at the first breath.
 */
class SpeechSession(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onSegment: (String) -> Unit,
    private val onEnd: (error: String?) -> Unit,
) {
    private var recognizer: SpeechRecognizer? = null
    private var active = false
    private var onDevice = true

    fun start() {
        active = true
        listen()
    }

    /** Stop after what was said so far is recognized. */
    fun stop() {
        active = false
        recognizer?.stopListening()
    }

    fun cancel() {
        active = false
        recognizer?.destroy()
        recognizer = null
    }

    private fun create(): SpeechRecognizer =
        if (onDevice && Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context))
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        else SpeechRecognizer.createSpeechRecognizer(context).also { onDevice = false }

    private fun listen() {
        recognizer?.destroy()
        val r = create()
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onPartialResults(b: Bundle) {
                b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPartial)
            }
            override fun onResults(b: Bundle) {
                b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(onSegment)
                onPartial("")
                if (active) listen() else finish(null)
            }
            override fun onError(error: Int) {
                when {
                    // The on-device model lacks this language: use the regular recognizer.
                    onDevice && (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                        error == SpeechRecognizer.ERROR_SERVER || error == SpeechRecognizer.ERROR_CLIENT) -> { onDevice = false; listen() }
                    // A pause with nothing said: keep listening while the user hasn't stopped.
                    active && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) -> listen()
                    error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> finish(null)
                    error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> finish("Brain needs the microphone permission to listen.")
                    error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> finish("The phone’s speech recognizer is busy. Try again.")
                    else -> finish("Couldn’t hear that (speech error $error). Try again, or type it.")
                }
            }
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rms: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L),
        )
    }

    private fun finish(error: String?) {
        active = false
        recognizer?.destroy()
        recognizer = null
        onEnd(error)
    }
}

@Stable
class VoiceState {
    var listening by mutableStateOf(false)
    var tidying by mutableStateOf(false)
    var partial by mutableStateOf("")
    /** Everything heard in this session, segment by segment. */
    var heard by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
    internal var start: () -> Unit = {}
    internal var stop: () -> Unit = {}
    fun toggle() = if (listening) stop() else start()
}

/**
 * Voice for any screen: tap to listen, tap again to stop. When it stops, the
 * heard text is tidied (Gemini Nano where available, rules otherwise) and
 * handed to [onText] for the user to review. Asks for the microphone once.
 */
@Composable
fun rememberVoice(onText: (String) -> Unit): VoiceState {
    val context = LocalContext.current
    val state = remember { VoiceState() }
    val deliver by rememberUpdatedState(onText)
    val session = remember {
        SpeechSession(
            context,
            onPartial = { state.partial = it },
            onSegment = { state.heard = listOf(state.heard, it).filter(String::isNotBlank).joinToString(" ") },
            onEnd = { err ->
                state.listening = false
                state.error = err
                val heard = state.heard
                state.heard = ""
                if (heard.isNotBlank()) {
                    state.tidying = true
                    Tidier.tidy(context, heard) { text ->
                        state.tidying = false
                        deliver(text)
                    }
                }
            },
        )
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { state.error = null; state.listening = true; session.start() }
        else state.error = "Brain needs the microphone to listen. You can allow it in Settings › Apps › Brain."
    }
    state.start = {
        state.error = null
        if (!SpeechRecognizer.isRecognitionAvailable(context)) state.error = "This phone has no speech recognizer."
        else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            state.listening = true
            session.start()
        } else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
    state.stop = { session.stop() }
    DisposableEffect(Unit) { onDispose { session.cancel() } }
    return state
}
