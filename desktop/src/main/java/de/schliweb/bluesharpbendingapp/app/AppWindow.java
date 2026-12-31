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

import de.schliweb.bluesharpbendingapp.favorites.Favorite;
import de.schliweb.bluesharpbendingapp.view.AndroidSettingsView;
import de.schliweb.bluesharpbendingapp.view.HarpSettingsView;
import de.schliweb.bluesharpbendingapp.view.HarpView;
import de.schliweb.bluesharpbendingapp.view.MainWindow;
import de.schliweb.bluesharpbendingapp.view.MicrophoneSettingsView;
import de.schliweb.bluesharpbendingapp.view.NoteSettingsView;
import de.schliweb.bluesharpbendingapp.view.TrainingView;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * The window: a top line with the four screens and the favourites, and below it the screen that is
 * chosen. Dialogs are sheets over all of it. Built in code from plain JavaFX parts; how it looks is
 * in app.css.
 */
final class AppWindow implements MainWindow {

  /** The screens. */
  enum Page {
    HARP("main.harp"),
    TRAINING("main.training"),
    SETTINGS("main.settings"),
    ABOUT("main.about");

    final String title;

    Page(String title) {
      this.title = title;
    }

    String id() {
      return "nav-" + name().toLowerCase(java.util.Locale.ROOT);
    }
  }

  private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");

  /** Everything the window shows, the screens below and the sheets above. */
  final StackPane root = new StackPane();

  private final StackPane content = new StackPane();
  private final Map<Page, Button> tabs = new EnumMap<>(Page.class);
  private final MenuButton favoritesMenu = new MenuButton(Texts.get("main.favorites"));

  private AppGraph graph;
  private Favorites favorites;
  private volatile HarpScreen harp;
  private volatile TrainingScreen training;
  private volatile SettingsScreen settings;
  private AboutScreen about;
  private volatile Page page = Page.HARP;

  AppWindow() {
    root.getStyleClass().add("window");
    HBox top = new HBox(4);
    top.getStyleClass().add("top-line");
    top.setAlignment(Pos.CENTER_LEFT);
    for (Page each : Page.values()) {
      Button tab = new Button(Texts.get(each.title));
      tab.setId(each.id());
      tab.getStyleClass().add("tab");
      tab.setOnAction(event -> show(each));
      tabs.put(each, tab);
      top.getChildren().add(tab);
    }
    Region air = new Region();
    HBox.setHgrow(air, Priority.ALWAYS);
    favoritesMenu.setId("favorites-menu");
    favoritesMenu.getStyleClass().add("favorites-menu");
    favoritesMenu.setOnShowing(event -> fillFavoritesMenu());
    top.getChildren().addAll(air, favoritesMenu);

    BorderPane main = new BorderPane();
    main.getStyleClass().add("main");
    main.setTop(top);
    main.setCenter(content);
    root.getChildren().add(main);
  }

  /**
   * Gives the window the parts of the app and builds its screens.
   *
   * @param graph the parts of the app
   */
  void attach(AppGraph graph) {
    this.graph = graph;
    favorites = new Favorites(root, graph, this::favoriteApplied);
    harp = new HarpScreen();
    training = new TrainingScreen(graph.training());
    settings = new SettingsScreen(graph.harp(), graph.microphone(), graph.harp());
    about = new AboutScreen(root);
    fillFavoritesMenu();
  }

  // ---- The screens

  /** Shows a screen and has the controllers fill it. */
  void show(Page next) {
    if (graph == null) {
      return;
    }
    if (page == Page.TRAINING && next != Page.TRAINING) {
      training.leave();
    }
    page = next;
    for (Map.Entry<Page, Button> tab : tabs.entrySet()) {
      tab.getValue().pseudoClassStateChanged(CURRENT, tab.getKey() == next);
    }
    Node screen;
    switch (next) {
      case TRAINING -> {
        screen = training.root;
        graph.training().initTrainingList();
        graph.training().initPrecisionList();
        graph.training().initTrainingContainer();
      }
      case SETTINGS -> {
        screen = settings.root;
        graph.microphone().initMicrophoneList();
        graph.microphone().initAlgorithmList();
        graph.microphone().initConfidenceList();
        graph.microphone().initChordConfidenceList();
        graph.microphone().initChordEngineList();
        graph.harp().initKeyList();
        graph.harp().initTuneList();
        graph.harp().initShowChordSetting();
        graph.harp().initConcertPitchList();
        graph.harp().initNotationList();
      }
      case ABOUT -> screen = about.root;
      default -> {
        screen = harp.root;
        graph.harp().initNotes();
      }
    }
    content.getChildren().setAll(screen);
  }

  /** The screen that is shown. */
  Page page() {
    return page;
  }

  // ---- The favourites

  /** The menu lists the favourites, to change to one with a click, and leads to their sheet. */
  private void fillFavoritesMenu() {
    favoritesMenu.getItems().clear();
    if (favorites == null) {
      return;
    }
    List<Favorite> list = favorites.all();
    int place = 0;
    for (Favorite favorite : list) {
      MenuItem item = new MenuItem(Favorites.label(favorite));
      item.setId("favorites-menu-" + place++);
      item.setMnemonicParsing(false);
      item.setOnAction(event -> favorites.apply(favorite));
      favoritesMenu.getItems().add(item);
    }
    if (!list.isEmpty()) {
      favoritesMenu.getItems().add(new SeparatorMenuItem());
    }
    MenuItem manage = new MenuItem(Texts.get("favorites.title"));
    manage.setId("favorites-menu-manage");
    manage.setOnAction(event -> favorites.manage());
    favoritesMenu.getItems().add(manage);
  }

  /** The harp was changed to a favourite: it is shown, with the new notes. */
  private void favoriteApplied() {
    show(Page.HARP);
  }

  // ---- For tests

  Favorites favorites() {
    return favorites;
  }

  MenuButton favoritesMenu() {
    fillFavoritesMenu();
    return favoritesMenu;
  }

  Button tab(Page page) {
    return tabs.get(page);
  }

  HarpScreen harpScreen() {
    return harp;
  }

  TrainingScreen trainingScreen() {
    return training;
  }

  SettingsScreen settingsScreen() {
    return settings;
  }

  AboutScreen aboutScreen() {
    return about;
  }

  // ---- The window of the shared code

  @Override
  public void open() {
    Ui.onFx(() -> show(Page.HARP));
  }

  @Override
  public HarpView getHarpView() {
    return harp;
  }

  @Override
  public boolean isHarpViewActive() {
    return page == Page.HARP;
  }

  @Override
  public TrainingView getTrainingView() {
    return training;
  }

  @Override
  public boolean isTrainingViewActive() {
    return page == Page.TRAINING;
  }

  @Override
  public HarpSettingsView getHarpSettingsView() {
    return settings;
  }

  @Override
  public boolean isHarpSettingsViewActive() {
    return page == Page.SETTINGS;
  }

  @Override
  public MicrophoneSettingsView getMicrophoneSettingsView() {
    return settings;
  }

  @Override
  public boolean isMicrophoneSettingsViewActive() {
    return page == Page.SETTINGS;
  }

  @Override
  public NoteSettingsView getNoteSettingsView() {
    return settings;
  }

  @Override
  public boolean isNoteSettingsViewActive() {
    return page == Page.SETTINGS;
  }

  // The settings of the Android app are not for the desktop.

  @Override
  public AndroidSettingsView getAndroidSettingsView() {
    return null;
  }

  @Override
  public boolean isAndroidSettingsViewActive() {
    return false;
  }
}
