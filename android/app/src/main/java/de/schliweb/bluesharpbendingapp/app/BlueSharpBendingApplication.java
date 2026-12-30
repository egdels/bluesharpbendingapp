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
package de.schliweb.bluesharpbendingapp.app;

import android.app.Application;
import de.schliweb.bluesharpbendingapp.model.microphone.android.MicrophoneAndroid;
import de.schliweb.bluesharpbendingapp.service.SharedPreferencesSettingsStore;
import de.schliweb.bluesharpbendingapp.utils.LoggingContext;
import de.schliweb.bluesharpbendingapp.utils.LoggingUtils;

/**
 * The application: holds its parts for the life of the process, so that they outlive an activity
 * that is created anew, for instance when the device is turned.
 */
public class BlueSharpBendingApplication extends Application {

  private final AttachableMainWindow mainWindow = new AttachableMainWindow();
  private AppGraph graph;

  @Override
  public void onCreate() {
    super.onCreate();
    LoggingContext.setComponent("BlueSharpBendingApplication");
    LoggingUtils.logAppStartup("BlueSharp Bending Application");
    graph =
        new AppGraph(
            this, new SharedPreferencesSettingsStore(this), mainWindow, new MicrophoneAndroid());
  }

  /** The application's parts. */
  AppGraph graph() {
    return graph;
  }

  /** The window the controllers show their results in: the activity while there is one. */
  AttachableMainWindow mainWindow() {
    return mainWindow;
  }
}
