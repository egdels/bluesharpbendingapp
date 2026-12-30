package de.schliweb.bluesharpbendingapp.model
/*
 * Copyright (c) 2023 Christian Kierdorf
 *
 * Permission is hereby granted, free of charge, to any person obtaining a
 * copy of this software and associated documentation files (the "Software"),
 * to deal in the Software without restriction, including without limitation
 * the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or
 * sell copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 *
 */

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.schliweb.bluesharpbendingapp.model.harmonica.AbstractHarmonica
import de.schliweb.bluesharpbendingapp.utils.basicpitch.MultiPitchEngine
import de.schliweb.bluesharpbendingapp.utils.basicpitch.NcnnBasicPitchModelRunner
import android.util.Log
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Runs the Basic Pitch model with the source-built, reduced NCNN library on a device or emulator
 * (android/app/ncnn.gradle builds it for every ABI).
 */
@RunWith(AndroidJUnit4::class)
class BasicPitchOnDeviceTest {

    @Test
    fun basicPitchDetectsCMajorBlowChord() {
        val harp = AbstractHarmonica.create(AbstractHarmonica.KEY.C, AbstractHarmonica.TUNE.RICHTER)
        MultiPitchEngine.createBasicPitch(harp).use { engine ->
            assertEquals(
                "NCNN or the model could not be loaded",
                MultiPitchEngine.Engine.BASIC_PITCH,
                engine.selectedEngine(),
            )
            val sampleRate = 44100
            val result = engine.process(chord(sampleRate), sampleRate.toDouble(), 0.0)
            val labels = result.mapping().labels()
            assertTrue("expected 1B, 2B, 3B in $labels", labels.containsAll(listOf("1B", "2B", "3B")))
            assertEquals(MultiPitchEngine.Engine.BASIC_PITCH, result.engineUsed())
        }
    }

    /**
     * The network is used from threads that end, as the app does when the microphone is restarted.
     * The OpenMP runtime of the NDK aborts the process when a library that uses it is called again
     * after the last thread that called it has ended, so NcnnNet keeps one thread for all calls.
     */
    @Test
    fun basicPitchSurvivesThreadsThatEnd() {
        val harp = AbstractHarmonica.create(AbstractHarmonica.KEY.C, AbstractHarmonica.TUNE.RICHTER)
        val audio = chord(44100)
        MultiPitchEngine.createBasicPitch(harp).use { engine ->
            assertEquals(MultiPitchEngine.Engine.BASIC_PITCH, engine.selectedEngine())
            repeat(3) {
                var labels: List<String> = emptyList()
                val thread = Thread { labels = engine.process(audio, 44100.0, 0.0).mapping().labels() }
                thread.start()
                thread.join()
                Thread.sleep(300)
                assertTrue("expected 1B, 2B, 3B in $labels", labels.containsAll(listOf("1B", "2B", "3B")))
            }
        }
    }

    /** Logs how long one analysis of a 2 s window takes on this device (tag BasicPitchOnDevice). */
    @Test
    fun logsTheInferenceTime() {
        val harp = AbstractHarmonica.create(AbstractHarmonica.KEY.C, AbstractHarmonica.TUNE.RICHTER)
        val audio = chord(2 * 44100)
        MultiPitchEngine.createBasicPitch(harp).use { engine ->
            assertEquals(MultiPitchEngine.Engine.BASIC_PITCH, engine.selectedEngine())
            repeat(3) { engine.process(audio, 44100.0, 0.0) }
            val millis = List(15) {
                val start = System.nanoTime()
                engine.process(audio, 44100.0, 0.0)
                (System.nanoTime() - start) / 1e6
            }.sorted()
            Log.i(
                "BasicPitchOnDevice",
                "2 s window: median %.1f ms, min %.1f ms, max %.1f ms".format(
                    millis[millis.size / 2], millis.first(), millis.last()),
            )
            assertTrue(millis[millis.size / 2] > 0)
        }
    }

    /**
     * With more than one thread the native library computes some convolutions in bands
     * (native/ncnn-bridge/band_convolution.h). That must not change a single value.
     */
    @Test
    fun theThreadCountDoesNotChangeTheNumbers() {
        // A chord with a sweep on top, so that the pictures are not the same in every row.
        val audio = DoubleArray(3 * 22050) { i ->
            val t = i / 22050.0
            0.3 * sin(2 * PI * 261.63 * t) + 0.2 * sin(2 * PI * 392.0 * t) +
                0.2 * sin(2 * PI * (300 + 500 * t) * t)
        }
        val expected = NcnnBasicPitchModelRunner.fromBundledModel(1).use { it.run(audio, 22050.0) }
        for (threads in 2..4) {
            val actual = NcnnBasicPitchModelRunner.fromBundledModel(threads).use { it.run(audio, 22050.0) }
            assertEquals("note, $threads threads", 0f, largestDifference(expected.note(), actual.note()), 0f)
            assertEquals("onset, $threads threads", 0f, largestDifference(expected.onset(), actual.onset()), 0f)
            assertEquals(
                "contour, $threads threads", 0f, largestDifference(expected.contour(), actual.contour()), 0f)
        }
        assertTrue(expected.note().any { row -> row.any { it > 0.5f } })
    }

    /** Logs the time of one model window for 1 to 4 threads (tag BasicPitchOnDevice). */
    @Test
    fun logsTheTimeOfOneWindowByThreadCount() {
        val audio = chord(44100).let { c -> DoubleArray(22050) { c[it * 2] } }
        for (threads in 1..4) {
            NcnnBasicPitchModelRunner.fromBundledModel(threads).use { runner ->
                repeat(3) { runner.run(audio, 22050.0) }
                val millis = List(15) {
                    val start = System.nanoTime()
                    runner.run(audio, 22050.0)
                    (System.nanoTime() - start) / 1e6
                }.sorted()
                Log.i(
                    "BasicPitchOnDevice",
                    "one window, %d threads: median %.1f ms, min %.1f ms, max %.1f ms".format(
                        threads, millis[millis.size / 2], millis.first(), millis.last()),
                )
            }
        }
    }

    private fun largestDifference(a: Array<FloatArray>, b: Array<FloatArray>): Float {
        assertEquals(a.size, b.size)
        var largest = 0f
        for (i in a.indices) {
            assertEquals(a[i].size, b[i].size)
            for (j in a[i].indices) {
                largest = maxOf(largest, abs(a[i][j] - b[i][j]))
            }
        }
        return largest
    }

    private fun chord(samples: Int): DoubleArray {
        val freqs = doubleArrayOf(261.63, 329.63, 392.00)
        return DoubleArray(samples) { i ->
            val t = i.toDouble() / 44100
            freqs.sumOf { f -> (1..6).sumOf { k -> sin(2 * PI * f * k * t) / k } } / 8
        }
    }
}
