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
package de.schliweb.bluesharpbendingapp.utils.ncnn;

import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * One network loaded into NCNN, through the bridge in {@code native/ncnn-bridge}. A model is two
 * files: {@code <name>.ncnn.param} describes the layers, {@code <name>.ncnn.bin} holds the weights.
 * The converter names the inputs {@code in0}, {@code in1}, ... and the outputs {@code out0}, {@code
 * out1}, ... in the order the model declared them.
 *
 * <p>Any thread may load, run and close a network; the work itself is done on one thread that lives
 * as long as the process, one call after the other. On Android NCNN's worker threads come from the
 * OpenMP runtime, which shuts down when the last thread that used it ends and does not survive
 * being started a second time - it stops the process. With every call on the same thread, that
 * thread is the only one the runtime ever sees and it never ends. All arithmetic is single
 * precision, on the CPU.
 */
public final class NcnnNet implements AutoCloseable {

  /** One input tensor: its values, channel by channel and row by row, and its shape. */
  public static final class Input {
    final float[] values;
    final int channels;
    final int height;
    final int width;

    private Input(float[] values, int channels, int height, int width) {
      int expected = Math.max(1, channels) * Math.max(1, height) * width;
      if (width <= 0 || values.length != expected) {
        throw new IllegalArgumentException(
            "input has " + values.length + " values, expected " + expected);
      }
      this.values = values;
      this.channels = channels;
      this.height = height;
      this.width = width;
    }

    /** A vector. */
    public static Input vector(float[] values) {
      return new Input(values, 0, 0, values.length);
    }

    /** A matrix of {@code rows} rows, row by row. */
    public static Input matrix(float[] values, int rows, int columns) {
      return new Input(values, 0, rows, columns);
    }

    /** A tensor of {@code channels} planes, plane by plane. */
    public static Input planes(float[] values, int channels, int height, int width) {
      return new Input(values, channels, height, width);
    }
  }

  /** The one thread that talks to NCNN, see the class comment. */
  private static final ExecutorService NCNN_THREAD =
      Executors.newSingleThreadExecutor(
          task -> {
            Thread thread = new Thread(task, "ncnn");
            thread.setDaemon(true);
            return thread;
          });

  /** Touched only on {@link #NCNN_THREAD}. */
  private long handle;

  private NcnnNet(long handle) {
    this.handle = handle;
  }

  /**
   * Loads a model from the contents of its two files.
   *
   * @param param contents of the {@code .ncnn.param} file
   * @param bin contents of the {@code .ncnn.bin} file
   * @param threads worker threads one run may use, at least 1
   * @throws IOException if the two do not make a model, or the native library cannot be unpacked
   * @throws UnsatisfiedLinkError if the native library is missing or cannot be loaded
   */
  public static NcnnNet fromBytes(byte[] param, byte[] bin, int threads) throws IOException {
    if (param == null || bin == null) {
      throw new IllegalArgumentException("param and bin must not be null");
    }
    NcnnLibrary.loadIfNeeded();
    long handle = onNcnnThread(() -> nativeLoadMemory(param, bin, Math.max(1, threads)));
    if (handle == 0) {
      throw new IOException("Not a valid NCNN model");
    }
    return new NcnnNet(handle);
  }

  /**
   * Runs the network once.
   *
   * @param inputs the inputs in the model's order
   * @param outputNames names of the outputs to fetch
   * @return the values of each requested output, flattened channel by channel and row by row
   * @throws IllegalStateException if the network is closed or lacks an input or output
   */
  public float[][] run(Input[] inputs, String[] outputNames) {
    float[][] values = new float[inputs.length][];
    int[] dims = new int[inputs.length * 3];
    for (int i = 0; i < inputs.length; i++) {
      values[i] = inputs[i].values;
      dims[i * 3] = inputs[i].channels;
      dims[i * 3 + 1] = inputs[i].height;
      dims[i * 3 + 2] = inputs[i].width;
    }
    float[][] out =
        onNcnnThread(
            () -> {
              if (handle == 0) {
                throw new IllegalStateException("NcnnNet is closed");
              }
              return nativeRun(handle, values, dims, outputNames);
            });
    if (out == null) {
      throw new IllegalStateException("NCNN returned no result");
    }
    return out;
  }

  /** Frees the native network. Waits for runs in flight; calling it twice is harmless. */
  @Override
  public void close() {
    onNcnnThread(
        () -> {
          if (handle != 0) {
            nativeDestroy(handle);
            handle = 0;
          }
          return null;
        });
  }

  /**
   * Runs {@code call} on {@link #NCNN_THREAD} and waits for it, also when the calling thread is
   * interrupted meanwhile: the call is short, and its result or its failure belongs to the caller.
   * The interruption is kept for the caller to see.
   */
  private static <T> T onNcnnThread(Callable<T> call) {
    Future<T> future = NCNN_THREAD.submit(call);
    boolean interrupted = false;
    try {
      while (true) {
        try {
          return future.get();
        } catch (InterruptedException e) {
          interrupted = true;
        } catch (ExecutionException e) {
          Throwable cause = e.getCause();
          if (cause instanceof RuntimeException runtime) {
            throw runtime;
          }
          if (cause instanceof Error error) {
            throw error;
          }
          throw new IllegalStateException(cause);
        }
      }
    } finally {
      if (interrupted) {
        Thread.currentThread().interrupt();
      }
    }
  }

  private static native long nativeLoadMemory(byte[] param, byte[] bin, int threads);

  private static native void nativeDestroy(long handle);

  private static native float[][] nativeRun(
      long handle, float[][] inputs, int[] inputDims, String[] outputNames);
}
