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

import android.content.Context;
import de.schliweb.bluesharpbendingapp.controller.HarpController;
import de.schliweb.bluesharpbendingapp.controller.MainController;
import de.schliweb.bluesharpbendingapp.controller.MicrophoneController;
import de.schliweb.bluesharpbendingapp.controller.TrainingController;
import de.schliweb.bluesharpbendingapp.favorites.AndroidSharedPreferencesFavoritesStorage;
import de.schliweb.bluesharpbendingapp.favorites.FavoriteManager;
import de.schliweb.bluesharpbendingapp.model.MainModel;
import de.schliweb.bluesharpbendingapp.model.microphone.Microphone;
import de.schliweb.bluesharpbendingapp.service.ModelStorageService;
import de.schliweb.bluesharpbendingapp.service.SettingsStore;
import de.schliweb.bluesharpbendingapp.view.MainWindow;
import java.nio.file.Paths;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * The application's parts, put together by hand: the stored settings, the controllers and what they
 * work with. There is one for the life of the process; the activity comes and goes.
 */
final class AppGraph {

  /** The settings of versions before the settings store, read once if they are still there. */
  private static final String LEGACY_SETTINGS_FILE = "Model.tmp";

  private final MainModel model;
  private final HarpController harp;
  private final TrainingController training;
  private final MicrophoneController microphone;
  private final MainController main;
  private final FavoriteManager favorites;

  /**
   * Puts the parts together.
   *
   * @param context the application
   * @param settings where the settings are stored
   * @param window the window the controllers show their results in
   * @param input the microphone
   */
  AppGraph(Context context, SettingsStore settings, MainWindow window, Microphone input) {
    ModelStorageService storage =
        new ModelStorageService(
            settings, Paths.get(context.getFilesDir().getAbsolutePath(), LEGACY_SETTINGS_FILE));
    model = storage.readModel();
    // One worker, which ends when it has nothing to do, so that an idle app holds no thread.
    ThreadPoolExecutor worker =
        new ThreadPoolExecutor(
            1,
            1,
            60L,
            TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(),
            task -> new Thread(task, "controller-worker"));
    worker.allowCoreThreadTimeOut(true);
    ExecutorService executor = worker;
    favorites =
        new FavoriteManager(new AndroidSharedPreferencesFavoritesStorage(context), executor);
    harp = new HarpController(model, storage, window, executor);
    training = new TrainingController(model, storage, window, executor);
    microphone = new MicrophoneController(model, storage, window, input, harp, training);
    harp.setMicrophoneController(microphone);
    main = new MainController(model, window, storage, microphone, favorites);
  }

  MainModel model() {
    return model;
  }

  /** The harp: its notes, key, tuning, concert pitch and notation. */
  HarpController harp() {
    return harp;
  }

  TrainingController training() {
    return training;
  }

  /** The microphone's settings: algorithm, confidences and chord engine. */
  MicrophoneController microphone() {
    return microphone;
  }

  /** Start and stop, and the setting that keeps the screen on. */
  MainController main() {
    return main;
  }

  FavoriteManager favorites() {
    return favorites;
  }
}
