package com.example.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class VoiceRecorderHelper(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMillis: Long = 0L

    fun startRecording(): Boolean {
        stopAndDiscard()
        val dir = File(context.filesDir, "voice_notes").apply { mkdirs() }
        val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
        return try {
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96_000)
                setAudioSamplingRate(44_100)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            outputFile = file
            startTimeMillis = System.currentTimeMillis()
            true
        } catch (_: Exception) {
            recorder?.release()
            recorder = null
            outputFile = null
            false
        }
    }

    fun stopAndSave(): Pair<String, Int>? {
        val file = outputFile ?: return null
        val durationSec = (((System.currentTimeMillis() - startTimeMillis) / 1000L).toInt()).coerceAtLeast(1)
        return try {
            recorder?.stop()
            recorder?.release()
            recorder = null
            outputFile = null
            Uri.fromFile(file).toString() to durationSec
        } catch (_: Exception) {
            recorder?.release()
            recorder = null
            file.delete()
            outputFile = null
            null
        }
    }

    fun stopAndDiscard() {
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        outputFile?.delete()
        outputFile = null
    }
}

data class VoicePlaybackState(
    val playingMessageId: String? = null,
    val progress: Float = 0f
)

class VoicePlayerHelper(private val context: Context, private val scope: CoroutineScope) {
    private var player: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(VoicePlaybackState())
    val state: StateFlow<VoicePlaybackState> = _state.asStateFlow()

    fun togglePlay(messageId: String, uriString: String) {
        if (_state.value.playingMessageId == messageId) {
            stop()
            return
        }
        stop()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(context, Uri.parse(uriString))
                prepare()
                start()
                setOnCompletionListener {
                    stop()
                }
            }
            player = mp
            _state.value = VoicePlaybackState(playingMessageId = messageId, progress = 0f)
            progressJob = scope.launch(Dispatchers.Main) {
                while (player != null && _state.value.playingMessageId == messageId) {
                    val p = player ?: break
                    val dur = p.duration.coerceAtLeast(1)
                    val cur = p.currentPosition
                    _state.value = VoicePlaybackState(
                        playingMessageId = messageId,
                        progress = (cur.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    )
                    delay(120)
                }
            }
        } catch (_: Exception) {
            stop()
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        _state.value = VoicePlaybackState()
    }
}
