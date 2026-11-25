package com.safedrive.voice.stt

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** Audio conversion for the STT bench (#27): mono, 16 kHz, 16-bit little-endian. */
class PcmTest {
    @Test fun stereoIsAveragedToMono() {
        assertArrayEquals(shortArrayOf(150, -50), Pcm.toMono(shortArrayOf(100, 200, -100, 0), 2))
        val mono = shortArrayOf(1, 2, 3)
        assertArrayEquals(mono, Pcm.toMono(mono, 1))
    }

    @Test fun resamplingKeepsDurationAndInterpolates() {
        val oneSecondAt48k = ShortArray(48_000) { (it % 100).toShort() }
        assertEquals(16_000, Pcm.resample(oneSecondAt48k, 48_000).size)
        assertEquals(16_000, Pcm.resample(ShortArray(44_100), 44_100).size) // one second at 44.1 kHz
        assertArrayEquals(shortArrayOf(0, 200), Pcm.resample(shortArrayOf(0, 100, 200, 300), 16_000, 8_000)) // every 2nd
        assertArrayEquals(shortArrayOf(0, 50, 100, 100), Pcm.resample(shortArrayOf(0, 100), 8_000, 16_000)) // midpoints
        val same = shortArrayOf(5, 6)
        assertArrayEquals(same, Pcm.resample(same, 16_000))
    }

    @Test fun bytesAreLittleEndian() {
        assertArrayEquals(byteArrayOf(0x34, 0x12, 0xFF.toByte(), 0xFF.toByte()), Pcm.toBytes(shortArrayOf(0x1234, -1)))
    }
}
