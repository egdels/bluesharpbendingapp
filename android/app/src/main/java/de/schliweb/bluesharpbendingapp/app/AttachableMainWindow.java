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

/*
 * MIT License
 *
 * Copyright (c) 2025 Christian Kierdorf
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

import de.schliweb.bluesharpbendingapp.view.AndroidSettingsView;
import de.schliweb.bluesharpbendingapp.view.HarpSettingsView;
import de.schliweb.bluesharpbendingapp.view.HarpView;
import de.schliweb.bluesharpbendingapp.view.MainWindow;
import de.schliweb.bluesharpbendingapp.view.MicrophoneSettingsView;
import de.schliweb.bluesharpbendingapp.view.NoteSettingsView;
import de.schliweb.bluesharpbendingapp.view.TrainingView;

/**
 * The {@link MainWindow} of the dependency graph on Android. The graph lives as long as the process
 * and is built once; the activity, which is the real window, comes and goes (rotation, recreation)
 * and attaches itself here while it exists.
 *
 * <p>Without a window attached no view is active and the getters return null. The getters are also
 * called from the audio thread, so the current window is read once per call.
 */
final class AttachableMainWindow implements MainWindow {

  private volatile MainWindow window;

  /** Makes the given window the current one. */
  public void attach(MainWindow window) {
    this.window = window;
  }

  /**
   * Detaches the given window if it is still the current one. A destroyed activity may be told so
   * after its successor has attached; it must not detach the successor.
   */
  public void detach(MainWindow window) {
    if (this.window == window) {
      this.window = null;
    }
  }

  @Override
  public HarpSettingsView getHarpSettingsView() {
    MainWindow w = window;
    return w == null ? null : w.getHarpSettingsView();
  }

  @Override
  public HarpView getHarpView() {
    MainWindow w = window;
    return w == null ? null : w.getHarpView();
  }

  @Override
  public MicrophoneSettingsView getMicrophoneSettingsView() {
    MainWindow w = window;
    return w == null ? null : w.getMicrophoneSettingsView();
  }

  @Override
  public boolean isHarpSettingsViewActive() {
    MainWindow w = window;
    return w != null && w.isHarpSettingsViewActive();
  }

  @Override
  public boolean isHarpViewActive() {
    MainWindow w = window;
    return w != null && w.isHarpViewActive();
  }

  @Override
  public boolean isMicrophoneSettingsViewActive() {
    MainWindow w = window;
    return w != null && w.isMicrophoneSettingsViewActive();
  }

  @Override
  public boolean isTrainingViewActive() {
    MainWindow w = window;
    return w != null && w.isTrainingViewActive();
  }

  @Override
  public void open() {
    MainWindow w = window;
    if (w != null) {
      w.open();
    }
  }

  @Override
  public boolean isNoteSettingsViewActive() {
    MainWindow w = window;
    return w != null && w.isNoteSettingsViewActive();
  }

  @Override
  public NoteSettingsView getNoteSettingsView() {
    MainWindow w = window;
    return w == null ? null : w.getNoteSettingsView();
  }

  @Override
  public TrainingView getTrainingView() {
    MainWindow w = window;
    return w == null ? null : w.getTrainingView();
  }

  @Override
  public AndroidSettingsView getAndroidSettingsView() {
    MainWindow w = window;
    return w == null ? null : w.getAndroidSettingsView();
  }

  @Override
  public boolean isAndroidSettingsViewActive() {
    MainWindow w = window;
    return w != null && w.isAndroidSettingsViewActive();
  }
}
