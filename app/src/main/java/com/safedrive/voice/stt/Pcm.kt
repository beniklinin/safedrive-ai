package com.safedrive.voice.stt

/**
 * Converts decoded audio to what the speech recognizer takes from a file: 16 kHz, mono, 16-bit
 * (for the STT comparison bench, #27). Pure, so it is unit-tested on the JVM.
 */
object Pcm {
    const val TARGET_RATE = 16_000

    /** Interleaved 16-bit samples with [channels] channels → mono, by averaging the channels. */
    fun toMono(interleaved: ShortArray, channels: Int): ShortArray {
        require(channels >= 1)
        if (channels == 1) return interleaved
        val frames = interleaved.size / channels
        return ShortArray(frames) { f ->
            var sum = 0
            for (c in 0 until channels) sum += interleaved[f * channels + c]
            (sum / channels).toShort()
        }
    }

    /** Linear-interpolation resampling of mono 16-bit audio from [fromRate] to [toRate]. */
    fun resample(mono: ShortArray, fromRate: Int, toRate: Int = TARGET_RATE): ShortArray {
        require(fromRate > 0 && toRate > 0)
        if (fromRate == toRate || mono.isEmpty()) return mono
        val outSize = (mono.size.toLong() * toRate / fromRate).toInt()
        val step = fromRate.toDouble() / toRate
        return ShortArray(outSize) { i ->
            val pos = i * step
            val i0 = pos.toInt().coerceAtMost(mono.size - 1)
            val i1 = (i0 + 1).coerceAtMost(mono.size - 1)
            val frac = pos - i0
            (mono[i0] + (mono[i1] - mono[i0]) * frac).toInt().toShort()
        }
    }

    /** Little-endian 16-bit bytes, as the recognizer reads them from the file descriptor. */
    fun toBytes(samples: ShortArray): ByteArray {
        val out = ByteArray(samples.size * 2)
        samples.forEachIndexed { i, s ->
            out[2 * i] = (s.toInt() and 0xFF).toByte()
            out[2 * i + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
        }
        return out
    }
}
