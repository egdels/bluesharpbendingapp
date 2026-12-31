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

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.controller.AndroidSettingsHandler;
import de.schliweb.bluesharpbendingapp.favorites.Favorite;
import de.schliweb.bluesharpbendingapp.utils.LoggingUtils;
import de.schliweb.bluesharpbendingapp.utils.Manual;
import de.schliweb.bluesharpbendingapp.view.AndroidSettingsView;
import de.schliweb.bluesharpbendingapp.view.HarpSettingsView;
import de.schliweb.bluesharpbendingapp.view.HarpView;
import de.schliweb.bluesharpbendingapp.view.MainWindow;
import de.schliweb.bluesharpbendingapp.view.MicrophoneSettingsView;
import de.schliweb.bluesharpbendingapp.view.NoteSettingsView;
import de.schliweb.bluesharpbendingapp.view.TrainingView;
import java.util.List;

/**
 * The app's one activity. Under a top line of its own it shows one of four screens: the harp,
 * training, the settings or about the app. The screens are built in code from the platform's views;
 * the activity is the window the controllers of the shared code show their results in.
 */
public final class MainActivity extends Activity implements MainWindow {

  /** The screens, in the order of the menu. */
  enum Page {
    HARP(R.string.app_name),
    TRAINING(R.string.action_training),
    SETTINGS(R.string.action_settings),
    ABOUT(R.string.action_about);

    final int title;

    Page(int title) {
      this.title = title;
    }
  }

  private static final String STATE_PAGE = "page";
  private static final String STATE_EXPLAINING = "explaining";
  private static final int REQUEST_MICROPHONE = 1;
  private static final int GROUP_PAGES = 0;
  private static final int GROUP_FAVORITES = 1;
  private static final int GROUP_MANAGE = 2;
  static final int MENU_MANAGE_FAVORITES = 101;
  static final int MENU_FIRST_FAVORITE = 1000;

  private BlueSharpBendingApplication application;
  private AppGraph graph;
  private Favorites favorites;

  private LinearLayout top;
  private TextView title;
  private ImageButton back;
  private FrameLayout content;

  private Page page = Page.HARP;
  private Object backCallback;
  private AlertDialog explanation;

  // The controllers ask for these from their own threads.
  private volatile HarpScreen harp;
  private volatile TrainingScreen training;
  private volatile SettingsScreen settings;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    application = (BlueSharpBendingApplication) getApplication();
    graph = application.graph();
    application.mainWindow().attach(this);
    favorites = new Favorites(this, graph, this::favoriteApplied);

    setContentView(build());
    if (savedInstanceState != null) {
      page = pageNamed(savedInstanceState.getString(STATE_PAGE));
    }
    show(page);

    if (savedInstanceState != null && savedInstanceState.getBoolean(STATE_EXPLAINING)) {
      // The explanation was open when the activity was created anew, e.g. by turning the device.
      explainMicrophone();
    }
    if (!hasMicrophonePermission() && savedInstanceState == null) {
      if (shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
        explainMicrophone();
      } else {
        askForMicrophone();
      }
    }
  }

  @Override
  protected void onSaveInstanceState(Bundle outState) {
    super.onSaveInstanceState(outState);
    outState.putString(STATE_PAGE, page.name());
    outState.putBoolean(STATE_EXPLAINING, explanation != null && explanation.isShowing());
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (hasMicrophonePermission()) {
      graph.main().start();
    }
  }

  @Override
  protected void onPause() {
    super.onPause();
    graph.main().stop();
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    TrainingScreen left = training;
    if (left != null && isFinishing()) {
      left.leave();
    }
    Ui.closeDialogs(this);
    application.mainWindow().detach(this);
  }

  // ---- The window: a top line and room for one screen

  private View build() {
    LinearLayout root = Ui.column(this);
    root.setBackgroundColor(getColor(R.color.screen));

    top = new LinearLayout(this);
    top.setOrientation(LinearLayout.HORIZONTAL);
    top.setGravity(Gravity.CENTER_VERTICAL);
    // On a low screen the top line is as low as its buttons.
    int above = Ui.isFlat(this) ? 0 : Ui.dp(this, 4);
    top.setPadding(Ui.dp(this, 16), above, Ui.dp(this, 12), above);
    top.setMinimumHeight(Ui.dp(this, Ui.isFlat(this) ? 48 : 56));
    back = Ui.round(this, R.drawable.ic_back, getString(R.string.action_back));
    back.setOnClickListener(v -> show(Page.HARP));
    LinearLayout.LayoutParams backAt =
        new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
    backAt.setMarginEnd(Ui.dp(this, 12));
    top.addView(back, backAt);
    title = Ui.text(this, "", false);
    title.setTextSize(20);
    title.setSingleLine();
    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    title.setAccessibilityHeading(true);
    top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    ImageButton more = Ui.round(this, R.drawable.ic_more, getString(R.string.action_menu));
    more.setOnClickListener(this::showMenu);
    top.addView(more, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
    root.addView(top, Ui.wide());

    content = new FrameLayout(this);
    root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

    // The app draws up to the edges of the display; it keeps clear of the system's bars itself.
    root.setOnApplyWindowInsetsListener(
        (view, insets) -> {
          keepClear(view, insets);
          return insets;
        });
    return root;
  }

  @SuppressWarnings("deprecation") // the way of the systems before Android 11
  private static void keepClear(View view, WindowInsets insets) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      Insets bars =
          insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
      view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
    } else {
      view.setPadding(
          insets.getSystemWindowInsetLeft(),
          insets.getSystemWindowInsetTop(),
          insets.getSystemWindowInsetRight(),
          insets.getSystemWindowInsetBottom());
    }
  }

  private void showMenu(View anchor) {
    menu(anchor).show();
  }

  /**
   * The menu of the top line: the screens, then the favourites to change to with one touch, then
   * the dialog that saves the harp that is set as a favourite and renames and deletes them.
   */
  PopupMenu menu(View anchor) {
    PopupMenu menu = new PopupMenu(this, anchor);
    Page[] pages = Page.values();
    for (int i = 0; i < pages.length; i++) {
      menu.getMenu().add(GROUP_PAGES, i, i, pages[i].title);
    }
    // A star marks the favourites, which a touch changes the harp to, among the screens.
    List<Favorite> list = favorites.all();
    int order = pages.length;
    for (int i = 0; i < list.size(); i++) {
      menu.getMenu()
          .add(
              GROUP_FAVORITES,
              MENU_FIRST_FAVORITE + i,
              order++,
              "\u2605 " + Favorites.label(list.get(i)));
    }
    menu.getMenu().add(GROUP_MANAGE, MENU_MANAGE_FAVORITES, order, R.string.favs_manage);
    menu.getMenu().setGroupDividerEnabled(true);
    menu.setOnMenuItemClickListener(
        item -> {
          int id = item.getItemId();
          if (id == MENU_MANAGE_FAVORITES) {
            favorites.manage();
          } else if (id >= MENU_FIRST_FAVORITE) {
            favorites.apply(list.get(id - MENU_FIRST_FAVORITE));
          } else {
            show(pages[id]);
          }
          return true;
        });
    return menu;
  }

  /** The harp was changed to a favourite: it is shown, with the new notes. */
  private void favoriteApplied() {
    if (page != Page.HARP) {
      show(Page.HARP);
    } else {
      graph.harp().initNotes();
    }
  }

  /** The favourites and what can be done with them; for tests. */
  Favorites favorites() {
    return favorites;
  }

  private static Page pageNamed(String name) {
    for (Page each : Page.values()) {
      if (each.name().equals(name)) {
        return each;
      }
    }
    return Page.HARP;
  }

  /** The screen that is shown. */
  /** What is written in the top line; for tests. */
  CharSequence titleLine() {
    return title.getText();
  }

  Page page() {
    return page;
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

  /** Whether the top line is shown; for tests. */
  boolean showsTopLine() {
    return top.getVisibility() == View.VISIBLE;
  }

  /** The sign in the top line that opens the menu; for tests. */
  View menuButton() {
    return top.getChildAt(top.getChildCount() - 1);
  }

  /** The room of the screen that is shown; for tests. */
  FrameLayout content() {
    return content;
  }

  /**
   * Shows a screen in place of the one that is shown, and tells the controllers so, which fill it
   * with what is stored.
   */
  void show(Page next) {
    TrainingScreen trainingBefore = training;
    if (trainingBefore != null) {
      trainingBefore.leave();
    }
    harp = null;
    training = null;
    settings = null;
    content.removeAllViews();
    page = next;
    title.setText(next.title);
    back.setVisibility(next == Page.HARP ? View.GONE : View.VISIBLE);
    top.setVisibility(View.VISIBLE);

    switch (next) {
      case HARP -> {
        // On a low screen the harp's line (tuning, key, what is played) is written into the top
        // line, beside the name of the app.
        HarpScreen screen =
            new HarpScreen(
                this,
                this::toggleTopLine,
                line -> {
                  if (page == Page.HARP) {
                    title.setText(
                        line.length() == 0
                            ? getString(Page.HARP.title)
                            : getString(Page.HARP.title) + "   " + line);
                  }
                });
        harp = screen;
        content.addView(screen.root);
        graph.harp().initNotes();
      }
      case TRAINING -> {
        TrainingScreen screen = new TrainingScreen(this, graph.training());
        training = screen;
        content.addView(screen.root);
        graph.training().initTrainingContainer();
        graph.training().initTrainingList();
        graph.training().initPrecisionList();
      }
      case SETTINGS -> {
        SettingsScreen screen =
            new SettingsScreen(
                this, graph.harp(), graph.microphone(), graph.harp(), keepScreenOnHandler());
        settings = screen;
        content.addView(screen.root);
        graph.harp().initKeyList();
        graph.harp().initTuneList();
        graph.harp().initShowChordSetting();
        graph.microphone().initAlgorithmList();
        graph.microphone().initMicrophoneList();
        graph.microphone().initConfidenceList();
        graph.microphone().initChordConfidenceList();
        graph.microphone().initChordEngineList();
        graph.harp().initConcertPitchList();
        graph.harp().initNotationList();
        graph.main().initLockScreen();
      }
      case ABOUT -> content.addView(new AboutScreen(this).root);
    }
    keepScreenOnIfSet();
    listenForBack();
  }

  /** A touch beside the notes takes the top line away, for more room, and brings it back. */
  private void toggleTopLine() {
    top.setVisibility(top.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
  }

  // ---- Back: from another screen to the harp, from the harp out of the app

  private void listenForBack() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
      return; // onBackPressed is asked
    }
    OnBackInvokedDispatcher dispatcher = getOnBackInvokedDispatcher();
    if (page == Page.HARP) {
      if (backCallback != null) {
        dispatcher.unregisterOnBackInvokedCallback((OnBackInvokedCallback) backCallback);
        backCallback = null;
      }
    } else if (backCallback == null) {
      OnBackInvokedCallback callback = () -> show(Page.HARP);
      dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
      backCallback = callback;
    }
  }

  // Only the systems before Android 13 ask this way; the newer ones call what listenForBack
  // has registered with the platform's own dispatcher.
  @Override
  @SuppressLint("GestureBackNavigation")
  @SuppressWarnings("deprecation")
  public void onBackPressed() {
    if (page != Page.HARP) {
      show(Page.HARP);
    } else {
      super.onBackPressed();
    }
  }

  // ---- The screen stays on if that is set

  private AndroidSettingsHandler keepScreenOnHandler() {
    return new AndroidSettingsHandler() {
      @Override
      public void handleLockScreenSelection(int lockScreenIndex) {
        graph.main().handleLockScreenSelection(lockScreenIndex);
        keepScreenOnIfSet();
      }

      @Override
      public void initLockScreen() {
        graph.main().initLockScreen();
      }
    };
  }

  private void keepScreenOnIfSet() {
    if (graph.model().getStoredLockScreenIndex() > 0) {
      getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    } else {
      getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
  }

  // ---- The microphone: asked for at the start, explained if it was refused

  private boolean hasMicrophonePermission() {
    return checkSelfPermission(Manifest.permission.RECORD_AUDIO)
        == PackageManager.PERMISSION_GRANTED;
  }

  private void askForMicrophone() {
    requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, REQUEST_MICROPHONE);
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
    super.onRequestPermissionsResult(requestCode, permissions, results);
    if (requestCode != REQUEST_MICROPHONE) {
      return;
    }
    boolean isGranted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
    if (!isGranted && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
      tellMicrophoneIsBlocked();
    }
  }

  private void explainMicrophone() {
    explanation =
        Ui.show(
            this,
            new AlertDialog.Builder(this)
                .setTitle(R.string.permission_microphone_title)
                .setMessage(R.string.permission_information_message)
                .setCancelable(false)
                .setPositiveButton(
                    R.string.permission_request_button, (dialog, which) -> askForMicrophone())
                .setNegativeButton(
                    R.string.permission_information_button_label,
                    (dialog, which) -> dialog.cancel())
                .setNeutralButton(R.string.about_privacy_policy, null));
    // The text refers to the privacy policy: it is one touch away, and the question stays open.
    explanation
        .getButton(DialogInterface.BUTTON_NEUTRAL)
        .setOnClickListener(v -> AboutScreen.show(this, Manual.PRIVACY));
  }

  private void tellMicrophoneIsBlocked() {
    if (isFinishing() || isDestroyed()) {
      return;
    }
    Ui.show(
        this,
        new AlertDialog.Builder(this)
            .setTitle(R.string.permission_denied_title)
            .setMessage(R.string.permission_denied_message)
            .setPositiveButton(
                R.string.permission_settings_button,
                (dialog, which) -> {
                  Intent intent =
                      new Intent(
                          Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                          Uri.fromParts("package", getPackageName(), null));
                  try {
                    startActivity(intent);
                  } catch (ActivityNotFoundException e) {
                    LoggingUtils.logWarning("No settings activity found", e.getMessage());
                  }
                })
            .setNegativeButton(
                R.string.permission_information_button_label, (dialog, which) -> dialog.cancel()));
  }

  // ---- The window of the shared code

  @Override
  public void open() {
    // The system opens the activity.
  }

  @Override
  public HarpView getHarpView() {
    return harp;
  }

  @Override
  public boolean isHarpViewActive() {
    return harp != null;
  }

  @Override
  public TrainingView getTrainingView() {
    return training;
  }

  @Override
  public boolean isTrainingViewActive() {
    return training != null;
  }

  @Override
  public HarpSettingsView getHarpSettingsView() {
    return settings;
  }

  @Override
  public boolean isHarpSettingsViewActive() {
    return settings != null;
  }

  @Override
  public MicrophoneSettingsView getMicrophoneSettingsView() {
    return settings;
  }

  @Override
  public boolean isMicrophoneSettingsViewActive() {
    return settings != null;
  }

  @Override
  public NoteSettingsView getNoteSettingsView() {
    return settings;
  }

  @Override
  public boolean isNoteSettingsViewActive() {
    return settings != null;
  }

  @Override
  public AndroidSettingsView getAndroidSettingsView() {
    return settings;
  }

  @Override
  public boolean isAndroidSettingsViewActive() {
    return settings != null;
  }
}
