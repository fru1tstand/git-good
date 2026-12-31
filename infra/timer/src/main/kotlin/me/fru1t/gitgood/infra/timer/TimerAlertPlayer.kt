package me.fru1t.gitgood.infra.timer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern

/** Plays media-channel audio chimes and haptic waveforms when rest completes or on settings preview. */
interface TimerAlertPlayer {
  fun playRestCompleteAlert(preferences: UserPreferences)
  fun playChime(sound: ChimeSound, volume: Float)
  fun playVibration(pattern: VibratePattern, intensity: VibrateIntensity)
}

@Singleton
class AndroidTimerAlertPlayer @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val dispatcherProvider: DispatcherProvider,
) : TimerAlertPlayer {
  private val scope = CoroutineScope(SupervisorJob() + dispatcherProvider.default)

  override fun playRestCompleteAlert(preferences: UserPreferences) {
    playVibration(preferences.vibratePattern, preferences.vibrateIntensity)
    playChime(preferences.chimeSound, preferences.chimeVolume)
  }

  override fun playChime(sound: ChimeSound, volume: Float) {
    val clampedVolume = volume.coerceIn(0f, 1f)
    if (sound != ChimeSound.NONE && clampedVolume > 0f) {
      playMediaChime(sound, clampedVolume)
    }
  }

  override fun playVibration(pattern: VibratePattern, intensity: VibrateIntensity) {
    if (pattern == VibratePattern.NONE) return
    triggerVibration(pattern, intensity)
  }

  internal fun triggerVibration(pattern: VibratePattern, intensity: VibrateIntensity) {
    if (pattern == VibratePattern.NONE) return
    runCatching {
      val vibrator = resolveVibrator() ?: return@runCatching
      if (!vibrator.hasVibrator()) return@runCatching
      val timings = waveformTimings(pattern)
      if (timings.isEmpty()) return@runCatching
      val amplitude = if (vibrator.hasAmplitudeControl()) {
        waveformAmplitude(intensity)
      } else {
        VibrationEffect.DEFAULT_AMPLITUDE
      }
      val amplitudes = IntArray(timings.size) { index ->
        if (index % 2 == 1) amplitude else 0
      }
      val effect = VibrationEffect.createWaveform(timings, amplitudes, -1)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val attrs = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)
        vibrator.vibrate(effect, attrs)
      } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(effect)
      }
    }
  }

  private fun resolveVibrator(): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
      @Suppress("DEPRECATION")
      context.getSystemService(Vibrator::class.java)
    }

  private fun playMediaChime(sound: ChimeSound, volume: Float) {
    scope.launch {
      runCatching {
        val pcm = synthesizeChimePcm(sound, volume)
        val bufferSizeBytes = pcm.size * 2
        val audioAttributes = AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()
        val audioFormat = AudioFormat.Builder()
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setSampleRate(SAMPLE_RATE_HZ)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build()
        val track = AudioTrack.Builder()
          .setAudioAttributes(audioAttributes)
          .setAudioFormat(audioFormat)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .setBufferSizeInBytes(bufferSizeBytes)
          .build()
        try {
          track.write(pcm, 0, pcm.size)
          track.play()
          val durationMs = (pcm.size * 1_000L) / SAMPLE_RATE_HZ + RELEASE_PADDING_MS
          delay(durationMs)
        } finally {
          runCatching { track.stop() }
          track.release()
        }
      }
    }
  }

  companion object {
    private const val SAMPLE_RATE_HZ = 22_050
    private const val RELEASE_PADDING_MS = 50L

    internal fun waveformTimings(pattern: VibratePattern): LongArray = when (pattern) {
      VibratePattern.SINGLE -> longArrayOf(0L, 250L)
      VibratePattern.DOUBLE -> longArrayOf(0L, 180L, 120L, 180L)
      VibratePattern.TRIPLE -> longArrayOf(0L, 140L, 100L, 140L, 100L, 140L)
      VibratePattern.PULSE -> longArrayOf(0L, 100L, 80L, 100L, 80L, 250L)
      VibratePattern.NONE -> LongArray(0)
    }

    internal fun waveformAmplitude(intensity: VibrateIntensity): Int = when (intensity) {
      VibrateIntensity.LIGHT -> 85
      VibrateIntensity.MEDIUM -> 170
      VibrateIntensity.STRONG -> 255
    }

    internal fun synthesizeChimePcm(sound: ChimeSound, volume: Float): ShortArray {
      val (freqHz, harmonicHz, durationMs) = when (sound) {
        ChimeSound.DEFAULT_CHIME -> Triple(880.0, 1320.0, 320)
        ChimeSound.BELL -> Triple(1046.5, 2093.0, 420)
        ChimeSound.BEEP -> Triple(800.0, 800.0, 200)
        ChimeSound.SOFT_TONE -> Triple(523.25, 659.25, 360)
        ChimeSound.NONE -> Triple(0.0, 0.0, 0)
      }
      val totalSamples = (SAMPLE_RATE_HZ * durationMs) / 1_000
      if (totalSamples <= 0) return ShortArray(0)
      val clampedVolume = volume.coerceIn(0f, 1f)
      return ShortArray(totalSamples) { i ->
        val t = i.toDouble() / SAMPLE_RATE_HZ
        val progress = i.toDouble() / totalSamples
        val envelope = exp(-4.0 * progress)
        val wave = 0.7 * sin(2.0 * PI * freqHz * t) + 0.3 * sin(2.0 * PI * harmonicHz * t)
        val sample = (wave * envelope * clampedVolume * Short.MAX_VALUE).toInt()
        sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
      }
    }
  }
}
