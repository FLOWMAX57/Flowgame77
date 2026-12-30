package com.flowmax.flowdive.voice

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import kotlin.concurrent.thread
import kotlin.math.sqrt

/** 16 kHz mono PCM16 capture. The caller must hold RECORD_AUDIO. */
class Microphone {
    @Volatile private var running = false
    private var worker: Thread? = null

    @SuppressLint("MissingPermission")
    fun start(onChunk: (ByteArray, Float) -> Unit) {
        stop()
        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 6400),
        )
        check(record.state == AudioRecord.STATE_INITIALIZED) { "Microphone unavailable" }
        val echo = if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(record.audioSessionId) else null
        echo?.enabled = true
        running = true
        record.startRecording()
        worker = thread(name = "flow-mic") {
            val buffer = ByteArray(3200) // 100 ms
            while (running) {
                val count = record.read(buffer, 0, buffer.size)
                if (count <= 0) break
                onChunk(buffer.copyOf(count), level(buffer, count))
            }
            echo?.release()
            record.stop()
            record.release()
        }
    }

    fun stop() {
        running = false
        worker?.join(500)
        worker = null
    }

    private fun level(data: ByteArray, count: Int): Float {
        var sum = 0.0
        for (i in 0 until count - 1 step 2) {
            val sample = ((data[i + 1].toInt() shl 8) or (data[i].toInt() and 0xff)).toShort() / 32768.0
            sum += sample * sample
        }
        return (sqrt(sum / (count / 2)) * 4).toFloat().coerceIn(0f, 1f)
    }
}

/** 24 kHz mono PCM16 playback that can be flushed instantly for interruptions. */
class Speaker {
    private val queue = java.util.concurrent.LinkedBlockingQueue<ByteArray>()
    @Volatile private var running = true
    @Volatile var playing = false
        private set

    private val track = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .setAudioFormat(
            AudioFormat.Builder().setSampleRate(24000)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        )
        .setBufferSizeInBytes(9600)
        .build()

    private val worker = thread(name = "flow-speaker") {
        track.play()
        while (running) {
            val chunk = queue.poll(150, java.util.concurrent.TimeUnit.MILLISECONDS)
            playing = chunk != null
            if (chunk != null) track.write(chunk, 0, chunk.size)
        }
    }

    fun play(chunk: ByteArray) {
        queue.offer(chunk)
    }

    fun flush() {
        queue.clear()
        track.pause()
        track.flush()
        track.play()
    }

    fun release() {
        running = false
        queue.clear()
        track.pause()
        worker.join(500)
        track.release()
    }
}
