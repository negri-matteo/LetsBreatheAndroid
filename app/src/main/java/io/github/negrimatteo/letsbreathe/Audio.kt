package io.github.negrimatteo.letsbreathe

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Suoni generati in tempo reale. Tutto il lavoro audio gira su un thread dedicato:
 * i suoni chiesti uno dopo l'altro si mettono in coda, come sull'iPhone.
 * `play` e `stop` ritornano subito.
 */
object ToneGenerator {
    private const val SAMPLE_RATE = 44100
    private val executor = Executors.newSingleThreadExecutor { Thread(it, "ToneGenerator").apply { isDaemon = true } }
    /** Cresce a ogni stop: i suoni in coda da prima vengono scartati. */
    private val generation = AtomicInteger(0)
    private var track: AudioTrack? = null

    private fun trackOrCreate(): AudioTrack {
        track?.let { return it }
        val minBuffer = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val created = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(max(minBuffer, SAMPLE_RATE / 5 * 2))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = created
        return created
    }

    /** `bell = true` produce un suono più morbido con decadimento, usato per i cambi fase. */
    fun play(frequency: Int, duration: Double = 0.15, bell: Boolean = false) {
        val gen = generation.get()
        executor.execute {
            if (gen != generation.get()) return@execute
            val samples = render(frequency, duration, bell)
            val t = runCatching { trackOrCreate() }.getOrNull() ?: return@execute
            if (t.playState != AudioTrack.PLAYSTATE_PLAYING) t.play()
            t.write(samples, 0, samples.size)
        }
    }

    fun stop() {
        generation.incrementAndGet()
        executor.execute {
            track?.let {
                it.pause()
                it.flush()
            }
        }
    }

    private fun render(frequency: Int, duration: Double, bell: Boolean): ShortArray {
        val count = (SAMPLE_RATE * duration).toInt()
        val out = ShortArray(count)
        val freq = frequency.toDouble()
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            // fade in/out per evitare "click"
            val fadeIn = min(1.0, t / if (bell) 0.004 else 0.01)
            val fadeOut = max(0.0, min(1.0, (duration - t) / 0.02))
            val fundamental = sin(2 * PI * freq * t)
            val body = if (bell) {
                val overtone = sin(4 * PI * freq * t)
                (fundamental + 0.35 * overtone) * exp(-t * 7) * 0.3
            } else {
                fundamental * 0.4
            }
            out[i] = (body * fadeIn * fadeOut * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}

/** Vibrazione al cambio fase e a fine sessione. */
object Haptics {
    private var vibrator: Vibrator? = null

    fun init(context: Context) {
        vibrator = if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    fun phaseChange() {
        val v = vibrator ?: return
        if (Build.VERSION.SDK_INT >= 29) v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        else v.vibrate(VibrationEffect.createOneShot(25, 120))
    }

    fun success() {
        val v = vibrator ?: return
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 40, 80, 60), intArrayOf(0, 200, 0, 255), -1))
    }
}
