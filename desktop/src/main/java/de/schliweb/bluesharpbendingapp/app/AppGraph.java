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

import de.schliweb.bluesharpbendingapp.controller.HarpController;
import de.schliweb.bluesharpbendingapp.controller.MainController;
import de.schliweb.bluesharpbendingapp.controller.MicrophoneController;
import de.schliweb.bluesharpbendingapp.controller.TrainingController;
import de.schliweb.bluesharpbendingapp.favorites.FavoriteManager;
import de.schliweb.bluesharpbendingapp.favorites.FileFavoritesStorage;
import de.schliweb.bluesharpbendingapp.model.MainModel;
import de.schliweb.bluesharpbendingapp.model.microphone.Microphone;
import de.schliweb.bluesharpbendingapp.service.ModelStorageService;
import de.schliweb.bluesharpbendingapp.service.SettingsStore;
import de.schliweb.bluesharpbendingapp.utils.LoggingUtils;
import de.schliweb.bluesharpbendingapp.view.MainWindow;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * The parts of the app and how they hang together: the model, what stores it, the controllers of
 * the shared code and the favourites. Put together by hand, once, when the app starts.
 */
final class AppGraph {

  /** The settings file of the versions before the settings moved to the preferences. */
  private static final String LEGACY_SETTINGS_FILE = "Model.tmp";

  static final String FAVORITES_FILE = "favorites_v1.json";

  private final MainModel model;
  private final HarpController harp;
  private final TrainingController training;
  private final MicrophoneController microphone;
  private final MainController main;
  private final FavoriteManager favorites;

  /**
   * Puts the parts together.
   *
   * @param directories where the app keeps its files
   * @param settings where the settings are stored
   * @param window the window the controllers show their results in
   * @param input the microphone
   */
  AppGraph(
      AppDirectories directories, SettingsStore settings, MainWindow window, Microphone input) {
    ModelStorageService storage =
        new ModelStorageService(settings, directories.legacyDir().resolve(LEGACY_SETTINGS_FILE));
    model = storage.readModel();

    // One worker, which ends when it has nothing to do, so that an idle app holds no thread.
    ThreadPoolExecutor worker =
        new ThreadPoolExecutor(
            1,
            1,
            60L,
            TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(),
            task -> {
              Thread thread = new Thread(task, "controller-worker");
              thread.setDaemon(true);
              return thread;
            });
    worker.allowCoreThreadTimeOut(true);
    ExecutorService executor = worker;

    Path favoritesFile = directories.dataDir().resolve(FAVORITES_FILE);
    migrateLegacyFavorites(directories.legacyDir(), favoritesFile);
    favorites = new FavoriteManager(new FileFavoritesStorage(favoritesFile), executor);
    harp = new HarpController(model, storage, window, executor);
    training = new TrainingController(model, storage, window, executor);
    microphone = new MicrophoneController(model, storage, window, input, harp, training);
    harp.setMicrophoneController(microphone);
    main = new MainController(model, window, storage, microphone, favorites);
  }

  /**
   * Copies the favourites of the versions up to 3.9, which kept them in a directory in the home
   * folder, to where they are kept now. Does nothing if there are favourites there already.
   *
   * @param legacyDirectory the old directory; may be null
   * @param target the file the favourites are kept in now
   */
  static void migrateLegacyFavorites(Path legacyDirectory, Path target) {
    if (legacyDirectory == null || Files.exists(target)) {
      return;
    }
    Path legacy = legacyDirectory.resolve(FAVORITES_FILE);
    if (!Files.isRegularFile(legacy)) {
      return;
    }
    try {
      Files.createDirectories(target.getParent());
      Files.copy(legacy, target);
      LoggingUtils.logDebug("Favorites migrated", legacy + " -> " + target);
    } catch (IOException e) {
      LoggingUtils.logError("Failed to migrate favorites", e);
    }
  }

  MainModel model() {
    return model;
  }

  HarpController harp() {
    return harp;
  }

  TrainingController training() {
    return training;
  }

  MicrophoneController microphone() {
    return microphone;
  }

  MainController main() {
    return main;
  }

  FavoriteManager favorites() {
    return favorites;
  }
}
