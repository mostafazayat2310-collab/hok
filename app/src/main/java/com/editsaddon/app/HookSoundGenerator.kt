package com.editsaddon.app

import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

object HookSoundGenerator {

    private const val SAMPLE_RATE = 44100

    fun generateHookSfxWav(outputFile: File, sfxIndex: Int): Boolean {
        if (sfxIndex == 0) return false

        val durationSec = when (sfxIndex) {
            1 -> 2.4
            2 -> 2.0
            3 -> 0.9
            else -> 1.4
        }

        val numSamples = (SAMPLE_RATE * durationSec).toInt()
        val pcmData = ShortArray(numSamples)
        val rng = Random(42)

        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val sampleVal: Double = when (sfxIndex) {
                1 -> synthesizeTrainHorn(t, durationSec, rng)
                2 -> synthesizeLightningThunder(t, durationSec, rng)
                3 -> synthesizeCameraFlash(t, durationSec, rng)
                else -> synthesizeBassImpact(t)
            }

            val clamped = sampleVal.coerceIn(-1.0, 1.0)
            pcmData[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
        }

        writeWavFile(outputFile, pcmData, SAMPLE_RATE)
        return true
    }

    private fun synthesizeTrainHorn(t: Double, duration: Double, rng: Random): Double {
        val blast1 = if (t in 0.05..0.75) {
            val attack = ((t - 0.05) / 0.06).coerceIn(0.0, 1.0)
            val release = ((0.75 - t) / 0.08).coerceIn(0.0, 1.0)
            attack * release
        } else 0.0

        val blast2 = if (t in 0.92..2.25) {
            val attack = ((t - 0.92) / 0.07).coerceIn(0.0, 1.0)
            val release = ((2.25 - t) / 0.18).coerceIn(0.0, 1.0)
            attack * release
        } else 0.0

        val env = (blast1 * 0.85 + blast2).coerceIn(0.0, 1.0)

        val freqs = doubleArrayOf(293.66, 369.99, 440.0, 523.25)
        var horn = 0.0
        for (f in freqs) {
            val fundamental = sin(2.0 * PI * f * t)
            val harmonic2 = 0.45 * sin(2.0 * PI * f * 2.0 * t)
            val harmonic3 = 0.25 * sin(2.0 * PI * f * 3.0 * t)
            horn += (fundamental + harmonic2 + harmonic3)
        }
        horn = (horn / freqs.size) * env * 0.85

        val chug = sin(2.0 * PI * 55.0 * t) * 0.18 * (1.0 - t / duration)
        val hiss = (rng.nextDouble() * 2.0 - 1.0) * 0.06 * env
        return horn + chug + hiss
    }

    private fun synthesizeLightningThunder(t: Double, duration: Double, rng: Random): Double {
        val snapEnv = if (t < 0.22) exp(-t * 28.0) else 0.0
        val crackle = (rng.nextDouble() * 2.0 - 1.0) * snapEnv * 1.1
        val zapTone = sin(2.0 * PI * (1800.0 - t * 5000.0).coerceAtLeast(120.0) * t) * snapEnv * 0.45

        val thunderEnv = exp(-t * 1.65) * (1.0 - exp(-t * 40.0))
        val subRumble = sin(2.0 * PI * 48.0 * t + 1.5 * sin(2.0 * PI * 11.0 * t)) * thunderEnv * 0.75
        val noiseRumble = (rng.nextDouble() * 2.0 - 1.0) * thunderEnv * 0.55

        return crackle + zapTone + subRumble + noiseRumble
    }

    private fun synthesizeCameraFlash(t: Double, duration: Double, rng: Random): Double {
        val whooshEnv = if (t < 0.22) {
            (t / 0.22) * exp(-(t - 0.18) * 14.0).coerceAtMost(1.0)
        } else {
            exp(-(t - 0.22) * 12.0)
        }
        val whoosh = (rng.nextDouble() * 2.0 - 1.0) * whooshEnv * 0.55

        val popT = t - 0.16
        val pop = if (popT >= 0.0) {
            val popEnv = exp(-popT * 55.0)
            val click = sin(2.0 * PI * 1450.0 * popT) * popEnv * 0.9
            val burst = (rng.nextDouble() * 2.0 - 1.0) * popEnv * 0.85
            click + burst
        } else 0.0

        val chargeWhine = if (t > 0.20) {
            val wEnv = ((t - 0.20) / (duration - 0.20)).coerceIn(0.0, 1.0) * exp(-(t - 0.20) * 3.0)
            sin(2.0 * PI * (2400.0 + t * 2200.0) * t) * wEnv * 0.18
        } else 0.0

        return whoosh + pop + chargeWhine
    }

    private fun synthesizeBassImpact(t: Double): Double {
        val env = exp(-t * 2.6) * (1.0 - exp(-t * 80.0))
        val sweepFreq = 140.0 * exp(-t * 5.0) + 38.0
        return sin(2.0 * PI * sweepFreq * t) * env * 0.95
    }

    private fun writeWavFile(file: File, samples: ShortArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        val totalSize = 36 + dataSize
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }

        val dataBuffer = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) {
            dataBuffer.putShort(s)
        }

        FileOutputStream(file).use { fos ->
            fos.write(header.array())
            fos.write(dataBuffer.array())
        }
    }
}
