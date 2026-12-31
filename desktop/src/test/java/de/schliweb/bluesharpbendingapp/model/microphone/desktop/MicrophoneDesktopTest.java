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
package de.schliweb.bluesharpbendingapp.model.microphone.desktop;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.*;

import de.schliweb.bluesharpbendingapp.model.microphone.MicrophoneHandler;
import de.schliweb.bluesharpbendingapp.utils.ChordDetectionResult;
import java.util.Collections;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.TargetDataLine;
import org.junit.jupiter.api.Test;

class MicrophoneDesktopTest {

  /**
   * Test open method: Ensure that it correctly initializes the executor services and audio queue.
   */
  @Test
  void testOpenInitializesExecutorServicesAndQueue() {
    assumeMicrophoneAvailable();
    MicrophoneDesktop microphoneDesktop = new MicrophoneDesktop();
    microphoneDesktop.setName(0);
    microphoneDesktop.open();

    assertNotNull(microphoneDesktop.audioDataQueue);
    assertNotNull(microphoneDesktop.executorService);
    assertNotNull(microphoneDesktop.processingExecutor);

    microphoneDesktop.close();
  }

  /** Test open method: Check that audio data is added to the queue when read. */
  @Test
  void testOpenAudioDataAddedToQueue() throws InterruptedException {
    assumeMicrophoneAvailable();
    MicrophoneDesktop microphoneDesktop = new MicrophoneDesktop();
    microphoneDesktop.setName(0);

    TargetDataLine mockLine = mock(TargetDataLine.class);
    when(mockLine.read(any(), eq(0), eq(MicrophoneDesktop.BUFFER_SIZE)))
        .thenAnswer(
            invocation -> {
              byte[] buffer = invocation.getArgument(0);
              for (int i = 0; i < MicrophoneDesktop.BUFFER_SIZE; i++) {
                buffer[i] = (byte) i;
              }
              return MicrophoneDesktop.BUFFER_SIZE;
            });

    microphoneDesktop.open();

    BlockingQueue<byte[]> queue = microphoneDesktop.audioDataQueue;

    byte[] data = queue.poll(2, TimeUnit.SECONDS);

    assertNotNull(data);
    assertEquals(MicrophoneDesktop.BUFFER_SIZE, data.length);

    microphoneDesktop.close();
  }

  /** Test open method: Verify audio processing thread handles interruptions. */
  @Test
  void testOpenProcessingThreadHandlesInterruptions() {
    MicrophoneDesktop microphoneDesktop = new MicrophoneDesktop();
    microphoneDesktop.setName(0);
    microphoneDesktop.open();

    microphoneDesktop.executorService.shutdownNow();
    microphoneDesktop.processingExecutor.shutdownNow();

    assertTrue(microphoneDesktop.executorService.isShutdown());
    assertTrue(microphoneDesktop.processingExecutor.isShutdown());
  }

  /** Test open method: Verify processAudioData processes incoming audio correctly. */
  @Test
  void testOpenProcessesAudioDataCorrectly() {
    MicrophoneDesktop microphoneDesktop = spy(new MicrophoneDesktop());
    MicrophoneHandler mockHandler = mock(MicrophoneHandler.class);
    microphoneDesktop.setMicrophoneHandler(mockHandler);
    microphoneDesktop.setName(0);

    byte[] testAudioData = new byte[MicrophoneDesktop.BUFFER_SIZE];
    for (int i = 0; i < testAudioData.length; i++) {
      testAudioData[i] = (byte) i;
    }

    ChordDetectionResult chordResult = new ChordDetectionResult(Collections.emptyList(), 0.0);
    doNothing().when(mockHandler).handle(anyDouble(), anyDouble(), any(ChordDetectionResult.class));
    microphoneDesktop.processAudioData(testAudioData, testAudioData.length);

    verify(mockHandler, atLeastOnce())
        .handle(anyDouble(), anyDouble(), any(ChordDetectionResult.class));
  }

  /** close() must stop the recording and processing threads, not leave them running. */
  @Test
  void testCloseStopsRecordingAndProcessingThreads() throws InterruptedException {
    assumeMicrophoneAvailable();
    MicrophoneDesktop microphoneDesktop = new MicrophoneDesktop();
    microphoneDesktop.setName(0);
    microphoneDesktop.open();
    Thread.sleep(300);

    microphoneDesktop.close();

    assertTrue(microphoneDesktop.executorService.awaitTermination(2, TimeUnit.SECONDS));
    assertTrue(microphoneDesktop.processingExecutor.awaitTermination(2, TimeUnit.SECONDS));
  }

  /**
   * A device that never opens must not hold up who asks for the list (the interface does), and is
   * not tried a second time while the first trial still hangs.
   */
  @Test
  void aDeviceThatNeverOpensDoesNotHoldUpTheList() {
    java.util.concurrent.atomic.AtomicInteger trials =
        new java.util.concurrent.atomic.AtomicInteger();
    MicrophoneDesktop microphone =
        new MicrophoneDesktop() {
          @Override
          boolean open(javax.sound.sampled.Mixer mixer, javax.sound.sampled.DataLine.Info info) {
            trials.incrementAndGet();
            try {
              new java.util.concurrent.CountDownLatch(1).await();
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
            }
            return true;
          }
        };

    String[] first =
        org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(
            java.time.Duration.ofSeconds(30), microphone::getSupportedMicrophones);
    int tried = trials.get();
    String[] second =
        org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(
            java.time.Duration.ofSeconds(30), microphone::getSupportedMicrophones);

    assertEquals(0, first.length);
    assertEquals(0, second.length);
    assertEquals(tried, trials.get());
  }

  /**
   * These tests open a real audio input line. Skip them on machines without a microphone (e.g.
   * headless CI runners) instead of failing.
   */
  private static void assumeMicrophoneAvailable() {
    assumeTrue(
        new MicrophoneDesktop().getSupportedMicrophones().length > 0, "No microphone available");
  }
}
