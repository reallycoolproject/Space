package app.space.mobile.ui.components

import android.content.Context
import android.os.Build
import android.media.MediaRecorder
import android.net.Uri
import java.io.File

class VoiceRecorderController(context: Context) {
    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0

    val isRecording: Boolean
        get() = recorder != null

    fun elapsedDurationMs(): Long =
        if (recorder == null) 0L else (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)

    fun normalizedAmplitude(): Int =
        ((recorder?.maxAmplitude ?: 0) * 100 / 32_767).coerceIn(0, 100)

    fun start() {
        check(recorder == null) { "A voice recording is already active." }
        val file = File.createTempFile("space-voice-", ".m4a", appContext.cacheDir)
        val newRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(appContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        try {
            newRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            newRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            newRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            newRecorder.setAudioEncodingBitRate(96_000)
            newRecorder.setAudioSamplingRate(44_100)
            newRecorder.setOutputFile(file.absolutePath)
            newRecorder.prepare()
            newRecorder.start()
            recorder = newRecorder
            outputFile = file
            startedAtMs = System.currentTimeMillis()
        } catch (error: Exception) {
            newRecorder.release()
            file.delete()
            throw error
        }
    }

    fun finish(): Pair<Uri, Long> {
        val active = recorder ?: error("No voice recording is active.")
        val file = outputFile ?: error("Voice recording file is missing.")
        val duration = elapsedDurationMs()
        try {
            active.stop()
        } catch (error: RuntimeException) {
            file.delete()
            throw IllegalStateException("Recording was too short to save.", error)
        } finally {
            active.reset()
            active.release()
            recorder = null
            outputFile = null
        }
        if (!file.isFile || file.length() == 0L) {
            file.delete()
            throw IllegalStateException("The recording did not contain playable audio.")
        }
        return Uri.fromFile(file) to duration
    }

    fun cancel() {
        recorder?.let {
            runCatching { it.stop() }
            it.reset()
            it.release()
        }
        recorder = null
        outputFile?.delete()
        outputFile = null
    }
}
