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
package de.schliweb.bluesharpbendingapp;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import de.schliweb.bluesharpbendingapp.app.AppOnDeviceTest;
import de.schliweb.bluesharpbendingapp.model.BasicPitchOnDeviceTest;
import org.junit.runner.JUnitCore;
import org.junit.runner.Request;
import org.junit.runner.Result;
import org.junit.runner.notification.Failure;

/**
 * Runs the tests that need a device: the native library, which is built for the device's processor,
 * and the app on the real system. Written by hand so that JUnit remains the only thing the tests
 * need. With <code>-e class</code> and the name of one of the classes only that one runs.
 */
public final class OnDevice extends Instrumentation {

  private static final Class<?>[] ALL = {BasicPitchOnDeviceTest.class, AppOnDeviceTest.class};

  /** The running instrumentation, for tests that start the app. */
  private static volatile Instrumentation instance;

  private String only;

  /** Returns the running instrumentation. */
  public static Instrumentation get() {
    return instance;
  }

  @Override
  public void onCreate(Bundle arguments) {
    super.onCreate(arguments);
    instance = this;
    only = arguments == null ? null : arguments.getString("class");
    start();
  }

  @Override
  public void onStart() {
    Class<?>[] classes = ALL;
    if (only != null) {
      for (Class<?> each : ALL) {
        if (each.getName().equals(only) || each.getSimpleName().equals(only)) {
          classes = new Class<?>[] {each};
        }
      }
    }
    Result result = new JUnitCore().run(Request.classes(classes));
    StringBuilder text = new StringBuilder("\n");
    for (Failure failure : result.getFailures()) {
      text.append(failure.getTestHeader()).append('\n').append(failure.getTrace());
    }
    text.append(result.wasSuccessful() ? "OK" : "FAILED")
        .append(": ")
        .append(result.getRunCount())
        .append(" tests, ")
        .append(result.getFailureCount())
        .append(" failed\n");
    Bundle bundle = new Bundle();
    bundle.putString(REPORT_KEY_STREAMRESULT, text.toString());
    finish(result.wasSuccessful() ? Activity.RESULT_OK : Activity.RESULT_CANCELED, bundle);
  }
}
