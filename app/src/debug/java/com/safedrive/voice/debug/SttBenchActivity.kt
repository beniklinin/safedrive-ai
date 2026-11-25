package com.safedrive.voice.debug

import android.content.Intent
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.safedrive.voice.stt.Pcm
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * DEBUG BUILD ONLY. STT comparison bench (#27): runs each car recording through the phone's own
 * speech recognizer (the one the app uses), fed from the file (Android 13+ EXTRA_AUDIO_SOURCE),
 * and writes google.json for backend/eval/stt/report.ts.
 *
 *   adb push <recordings>/. /sdcard/Android/data/com.safedrive/files/stt/
 *   (open "SafeDrive STT Bench", tap "הרצה")
 *   adb pull /sdcard/Android/data/com.safedrive/files/stt/google.json backend/eval/stt/results/
 *
 * Test sentences only, never real messages. Transcripts are not logged.
 */
class SttBenchActivity : ComponentActivity() {

    @Serializable
    private data class Row(val file: String, val text: String, val ms: Long, val error: Int? = null)

    private var status by mutableStateOf("")

    private val dir: File by lazy { File(getExternalFilesDir(null), "stt").apply { mkdirs() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        status = intro()
        setContent {
            Column(Modifier.fillMaxSize().background(Color(0xFF121212)).padding(16.dp).verticalScroll(rememberScrollState())) {
                Button(onClick = { run() }) { Text("הרצה") }
                Text(status, color = Color.White, modifier = Modifier.padding(top = 12.dp))
            }
        }
    }

    private fun recordings(): List<File> =
        dir.listFiles { f -> Regex("""^(\d{2}[AaBb]|[Nn]\d)\.[a-zA-Z0-9]+$""").matches(f.name) }?.sortedBy { it.name }.orEmpty()

    private fun intro(): String =
        if (Build.VERSION.SDK_INT < 33) "צריך Android 13 ומעלה (הזנת אודיו מקובץ)."
        else "${recordings().size} הקלטות ב-${dir.absolutePath}"

    private fun run() {
        if (Build.VERSION.SDK_INT < 33) return
        lifecycleScope.launch {
            val files = recordings()
            val rows = mutableListOf<Row>()
            for ((i, f) in files.withIndex()) {
                status = "${i + 1}/${files.size}: ${f.name}"
                val pcm = withContext(Dispatchers.IO) { decodeTo16kMono(f) }
                rows += recognize(f.name, pcm)
            }
            val out = File(dir, "google.json")
            out.writeText(Json { prettyPrint = true }.encodeToString(rows))
            val failed = rows.count { it.error != null }
            status = "סיום: ${rows.size} קבצים, $failed שגיאות.\n${out.absolutePath}"
        }
    }

    /** Recognizes 16 kHz mono PCM from a file descriptor with the default recognizer (as the app does). */
    private suspend fun recognize(name: String, pcm: ByteArray): Row = suspendCancellableCoroutine { cont ->
        val raw = File(cacheDir, "stt-input.pcm").apply { writeBytes(pcm) }
        val pfd = ParcelFileDescriptor.open(raw, ParcelFileDescriptor.MODE_READ_ONLY)
        val r = SpeechRecognizer.createSpeechRecognizer(this)
        val started = System.currentTimeMillis()
        fun finish(row: Row) {
            r.destroy()
            pfd.close()
            raw.delete()
            if (cont.isActive) cont.resume(row)
        }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                finish(Row(name, text, System.currentTimeMillis() - started))
            }

            override fun onError(error: Int) {
                // NO_MATCH / SPEECH_TIMEOUT on a noise clip = nothing invented: an empty transcript.
                val silent = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                finish(Row(name, "", System.currentTimeMillis() - started, if (silent) null else error))
            }

            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL")
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pfd)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, Pcm.TARGET_RATE)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1),
        )
        cont.invokeOnCancellation { r.cancel() }
    }

    /** Any format the phone can decode (m4a, wav, mp3, ...) → 16 kHz mono 16-bit little-endian PCM. */
    private fun decodeTo16kMono(file: File): ByteArray {
        val extractor = MediaExtractor().apply { setDataSource(file.absolutePath) }
        val track = (0 until extractor.trackCount).first {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
        }
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()
        val pcm = ByteArrayOutputStream()
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        while (!outputDone) {
            if (!inputDone) {
                val inIndex = codec.dequeueInputBuffer(10_000)
                if (inIndex >= 0) {
                    val size = extractor.readSampleData(codec.getInputBuffer(inIndex)!!, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val outIndex = codec.dequeueOutputBuffer(info, 10_000)
            when {
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    rate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                }
                outIndex >= 0 -> {
                    val buf = codec.getOutputBuffer(outIndex)!!
                    val bytes = ByteArray(info.size)
                    buf.position(info.offset)
                    buf.get(bytes)
                    pcm.write(bytes)
                    codec.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }
        }
        codec.stop()
        codec.release()
        extractor.release()
        val raw = pcm.toByteArray()
        val shorts = ShortArray(raw.size / 2)
        java.nio.ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
        return Pcm.toBytes(Pcm.resample(Pcm.toMono(shorts, channels), rate))
    }
}
