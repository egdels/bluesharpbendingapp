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
import android.util.Log
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI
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

    private fun chord(samples: Int): DoubleArray {
        val freqs = doubleArrayOf(261.63, 329.63, 392.00)
        return DoubleArray(samples) { i ->
            val t = i.toDouble() / 44100
            freqs.sumOf { f -> (1..6).sumOf { k -> sin(2 * PI * f * k * t) / k } } / 8
        }
    }
}
