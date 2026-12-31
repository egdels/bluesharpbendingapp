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

import de.schliweb.bluesharpbendingapp.model.microphone.Microphone;
import de.schliweb.bluesharpbendingapp.model.microphone.MicrophoneHandler;
import de.schliweb.bluesharpbendingapp.service.SettingsStore;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;

/**
 * The whole app for a test: its window with all screens and the real controllers of the shared
 * code, with a microphone that hears nothing and settings and files that stay in a folder of the
 * test.
 */
final class TestApp {

  /** A microphone that is none. */
  static final class SilentMicrophone implements Microphone {
    volatile boolean isOpen;
    volatile MicrophoneHandler handler;

    @Override
    public void close() {
      isOpen = false;
    }

    @Override
    public String getAlgorithm() {
      return "YIN";
    }

    @Override
    public void setAlgorithm(int storedAlgorithmIndex) {}

    @Override
    public String getName() {
      return "Test";
    }

    @Override
    public void setName(int storedMicrophoneIndex) {}

    @Override
    public String[] getSupportedMicrophones() {
      return new String[] {"Test microphone", "Another microphone"};
    }

    @Override
    public void setConfidence(int confidenceIndex) {}

    @Override
    public void open() {
      isOpen = true;
    }

    @Override
    public void setMicrophoneHandler(MicrophoneHandler handler) {
      this.handler = handler;
    }

    @Override
    public String getConfidence() {
      return "0.7";
    }

    @Override
    public String getChordConfidence() {
      return "0.7";
    }

    @Override
    public void setChordConfidence(int confidenceIndex) {}

    @Override
    public boolean isChordDetectionEnabled() {
      return false;
    }

    @Override
    public void setChordDetectionEnabled(boolean enabled) {}
  }

  /** Settings that are kept in memory. */
  static final class MemorySettings implements SettingsStore {
    final Map<String, String> values = new ConcurrentHashMap<>();

    @Override
    public String get(String key) {
      return values.get(key);
    }

    @Override
    public void put(String key, String value) {
      values.put(key, value);
    }
  }

  final AppWindow window;
  final AppGraph graph;
  final Scene scene;
  final SilentMicrophone microphone = new SilentMicrophone();
  final MemorySettings settings = new MemorySettings();

  private TestApp(Path folder, boolean isDark) {
    window = new AppWindow();
    graph =
        new AppGraph(
            new AppDirectories(
                folder.resolve("data"), folder.resolve("logs"), folder.resolve("legacy")),
            settings,
            window,
            microphone);
    window.attach(graph);
    scene = new Scene(window.root, 980, 680);
    scene.getStylesheets().setAll(MainDesktop.styleSheets(isDark));
    graph.main().start();
  }

  /** Starts the app in English and light. */
  static TestApp start(Path folder) {
    return start(folder, Locale.ENGLISH, false);
  }

  /** Starts the app. */
  static TestApp start(Path folder, Locale language, boolean isDark) {
    TestApp app =
        Fx.call(
            () -> {
              Texts.use(language);
              return new TestApp(folder, isDark);
            });
    Fx.until(() -> app.window.harpScreen().note(1, 0).isVisible());
    return app;
  }

  /** Ends what the app has started. */
  void stop() {
    Fx.run(() -> graph.main().stop());
  }

  /** Shows a screen as a click on its tab does, and waits until the controllers have filled it. */
  void show(AppWindow.Page page) {
    Fx.run(() -> window.tab(page).fire());
    Fx.settle();
    sleep();
    Fx.settle();
  }

  /** Gives the controllers' worker time for what it was handed. */
  static void sleep() {
    try {
      Thread.sleep(150);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  // What scrolls is part of the window only once the window is laid out.
  private Node lookup(String id) {
    window.root.applyCss();
    window.root.layout();
    return window.root.lookup("#" + id);
  }

  /** Something in the window by its name; null if it is not shown. */
  @SuppressWarnings("TypeParameterUnusedInFormals")
  <T extends Node> T find(String id) {
    return Fx.call(
        () -> {
          @SuppressWarnings("unchecked")
          T node = (T) lookup(id);
          return node;
        });
  }

  /** Presses a button by its name. */
  void press(String id) {
    Fx.run(
        () -> {
          Node node = lookup(id);
          if (!(node instanceof Button button)) {
            throw new AssertionError("No button " + id);
          }
          button.fire();
        });
    Fx.settle();
    sleep();
    Fx.settle();
  }

  /** Whether something with that name is shown. */
  boolean shows(String id) {
    return Fx.call(() -> lookup(id) != null);
  }
}
