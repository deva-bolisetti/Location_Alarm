package com.deva.locationAlarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.PowerManager
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

internal enum class AlarmTone(val label: String, val detail: String, private val hz: Int, private val decay: Int) {
    PHONE("Phone default", "Follow your phone’s alarm tone", 0, 0),
    SOFT("Soft chime", "Gentle and rounded", 520, 4),
    BELL("Clear bell", "Crisp, with a long decay", 960, 3),
    PULSE("Pulse", "Short repeating beeps", 800, 17),
    BRIGHT("Bright signal", "High and easy to hear", 1250, 6);

    fun wave(): ByteArray {
        require(this != PHONE)
        val rate = 16000
        val length = rate * 6 / 5
        val pcm = ByteBuffer.allocate(44 + length * 2).order(ByteOrder.LITTLE_ENDIAN)
        pcm.put("RIFF".toByteArray()).putInt(pcm.capacity() - 8).put("WAVEfmt ".toByteArray())
        pcm.putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        pcm.put("data".toByteArray()).putInt(length * 2)
        val period = if (this == PULSE) length / 3 else length
        repeat(length) { frame ->
            val sample = frame % period
            val t = sample.toDouble() / rate
            val envelope = minOf(1.0, sample / 120.0, (period - 1 - sample) / 200.0) * exp(-decay * t)
            val phase = 2 * PI * hz * t
            val signal = sin(phase) + if (this == BELL) 0.24 * sin(phase * 2.7) else 0.0
            pcm.putShort((24000 * envelope * signal).toInt().toShort())
        }
        return pcm.array()
    }

    companion object {
        const val KEY = "alarmTone"
        fun parse(name: String?) = entries.find { it.name == name } ?: PHONE
    }
}

internal fun Context.alarmTone() =
    AlarmTone.parse(getSharedPreferences("local", 0).getString(AlarmTone.KEY, null))

private fun Context.phoneTone() =
    RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
        ?: RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_RINGTONE)
        ?: RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_NOTIFICATION)

internal fun Context.hasAlarmTone() = alarmTone() != AlarmTone.PHONE || phoneTone() != null

private class WaveSource(private val bytes: ByteArray) : MediaDataSource() {
    override fun getSize() = bytes.size.toLong()
    override fun close() = Unit
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position !in 0L until bytes.size.toLong()) return -1
        val start = position.toInt()
        val count = minOf(size, bytes.size - start)
        bytes.copyInto(buffer, offset, start, start + count)
        return count
    }
}

internal val alarmAttributes: AudioAttributes by lazy {
    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
}

internal class AlarmPlayback(private val context: Context) {
    private var player: MediaPlayer? = null
    val active get() = player != null

    fun stop() {
        val old = player
        player = null
        old?.release()
    }

    fun play(tone: AlarmTone, preview: Boolean, finished: (Boolean) -> Unit) {
        stop()
        val media = MediaPlayer()
        player = media
        fun end(success: Boolean) {
            if (player !== media) return
            stop()
            finished(success)
        }
        try {
            media.setAudioAttributes(alarmAttributes)
            if (preview) media.setVolume(.25f, .25f)
            else media.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
            if (tone == AlarmTone.PHONE) {
                val uri = context.phoneTone() ?: return end(false)
                media.setDataSource(context, uri)
            } else media.setDataSource(WaveSource(tone.wave()))
            media.isLooping = !preview
            media.setOnPreparedListener { if (player === it) it.start() }
            media.setOnCompletionListener { end(preview) }
            media.setOnErrorListener { _, _, _ -> end(false); true }
            media.prepareAsync()
        } catch (_: IOException) {
            end(false)
        } catch (_: RuntimeException) {
            end(false)
        }
    }
}
