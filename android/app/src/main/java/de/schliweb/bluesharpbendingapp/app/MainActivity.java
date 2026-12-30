package de.schliweb.bluesharpbendingapp.app;

/*
 * Copyright (c) 2023 Christian Kierdorf
 *
 * Permission is hereby granted, free of charge, to any person obtaining a
 * copy of this software and associated documentation files (the “Software”),
 * to deal in the Software without restriction, including without limitation
 * the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or
 * sell copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED “AS IS”, WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 *
 */

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.WindowManager;
import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.view.MarginLayoutParamsCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.snackbar.Snackbar;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.controller.*;
import de.schliweb.bluesharpbendingapp.databinding.ActivityMainBinding;
import de.schliweb.bluesharpbendingapp.favorites.FavoriteManager;
import de.schliweb.bluesharpbendingapp.model.MainModel;
import de.schliweb.bluesharpbendingapp.model.harmonica.AbstractHarmonica;
import de.schliweb.bluesharpbendingapp.view.*;
import de.schliweb.bluesharpbendingapp.view.android.*;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;

/**
 * MainActivity is the primary Activity for the application. It handles the main business logic and
 * user interface interactions. This class extends AppCompatActivity and implements interfaces
 * MainWindow and AndroidSettingsHandler for enhanced functionality.
 *
 * <p>Responsibilities: - Manages and initializes necessary components such as microphone, model,
 * and controllers. - Handles Android activity lifecycle events and permissions. - Provides fragment
 * navigation using Navigation Component. - Configures and handles behavior for both app bar
 * visibility and screen locking. - Persists and restores the application's model state across
 * sessions.
 *
 * <p>Key Functionalities: - Permission Request: Ensures proper handling of RECORD_AUDIO permission
 * for microphone functionality. - Fragment Interaction: Observes and configures behaviors for
 * various fragments such as SettingsFragment, HarpFragment, AboutFragment, and TrainingFragment. -
 * Model Persistence: Reads and saves the application model state to local storage. - Training,
 * Settings, and UI Management: Provides specific handlers for UI elements like training views,
 * settings, and other configuration parameters. - App Bar Control: Provides methods to dynamically
 * show and hide the app bar based on user interactions and conditions.
 *
 * <p>Implements: - MainWindow: Facilitates communication with the Main Controller. -
 * AndroidSettingsHandler: Allows interaction for dynamic settings updates specific to Android
 * requirements.
 *
 * <p>Activity Lifecycle: - onCreate(Bundle savedInstanceState): Initializes the Activity and sets
 * up the components. - onOptionsItemSelected(MenuItem item): Handles user selections from the
 * options menu and navigates to respective fragments or functionalities. - onTouchEvent(MotionEvent
 * e): Handles touch interactions, toggling app bar visibility under certain conditions.
 *
 * <p>Permission Validation: - Checks for RECORD_AUDIO permissions required for the app's
 * microphone-based functionalities and requests them if not granted.
 *
 * <p>Navigation: - Configured using the Navigation UI library to allow smooth transitions between
 * different fragments.
 */
@Slf4j
@SuppressWarnings("deprecation")
public class MainActivity extends AppCompatActivity implements MainWindow {

  /**
   * Indicates whether the necessary permissions have been granted. This variable is used to track
   * the current state of required permissions within the application, which may include runtime
   * permissions such as camera, microphone, or storage access.
   *
   * <p>Default value is set to false; it is updated based on the outcome of permission requests or
   * checks at runtime.
   */
  private volatile boolean permissionGranted = false;

  /**
   * Asks for the microphone permission. When it is granted, the microphone is started by {@link
   * #onResume()}, which runs after the system dialog closes. When it is refused and the system will
   * not ask again, the user is pointed to the system settings.
   */
  protected final ActivityResultLauncher<String> requestPermissionLauncher =
      registerForActivityResult(
          new ActivityResultContracts.RequestPermission(), this::onPermissionResult);

  /**
   * Configuration object for managing the behavior of the app's AppBar. Ensures proper navigation
   * and UI behavior within the MainActivity. Typically used to define top-level destinations and
   * control navigation up actions.
   */
  private AppBarConfiguration appBarConfiguration;

  /**
   * Represents the currently selected view fragment in the application. This field is used to keep
   * track of the active fragment displayed in the application, enabling specific behaviors and
   * operations depending on the fragment type.
   */
  private volatile FragmentView selectedFragmentView;

  /**
   * Manages the view handler for the Harp settings screen of the application. Controls the
   * interactions and configurations related to the Harp settings UI. Responsible for displaying,
   * updating, and handling user actions within the Harp settings view.
   */
  @Inject /* package */ HarpSettingsViewHandler harpSettingsViewHandler;

  /**
   * Manages the behavior and representation of the harp view component within the application. This
   * variable is responsible for handling updates, interactions, and rendering related to the harp
   * view, ensuring seamless integration within the user interface.
   */
  @Inject /* package */ HarpViewHandler harpViewHandler;

  /**
   * Manages the MicrophoneSettingsViewHandler, which handles the user interface and interactions
   * related to the microphone settings within the application.
   *
   * <p>This variable serves as a link between the `MainActivity` and the `MicrophoneSettingsView`
   * component, facilitating operations such as retrieving the microphone settings view, checking
   * its state, and controlling its behavior.
   */
  @Inject /* package */ MicrophoneSettingsViewHandler microphoneSettingsViewHandler;

  /**
   * Indicates whether the app bar is currently hidden.
   *
   * <p>This variable is used to track the visibility state of the app bar in the application. It is
   * set to true when the app bar is hidden (e.g., via the {@code hideAppBar()} method) and false
   * when the app bar is visible (e.g., via the {@code unHideAppBar()} method).
   */
  private boolean isAppBarHidden = false;

  /** Manual toggle flag to hide/show the favorites FAB bar. */
  private boolean favoritesBarManuallyHidden = true;

  /**
   * The NoteSettingsViewHandler instance responsible for managing and handling the behavior and
   * interactions of the note settings view within the application.
   */
  @Inject /* package */ NoteSettingsViewHandler noteSettingsViewHandler;

  /**
   * The TrainingViewHandler instance responsible for managing and handling the training view within
   * the MainActivity. This field provides the necessary functionality to interact with and control
   * elements specific to the training view, such as rendering, lifecycle management, and user
   * inputs.
   */
  @Inject /* package */ TrainingViewHandler trainingViewHandler;

  /**
   * Represents the handler responsible for managing Android-specific settings within the
   * application. This field is used to encapsulate and manipulate settings related to the Android
   * framework, such as configurations, preferences, and runtime behavioral adjustments.
   *
   * <p>The AndroidSettingsHandler interacts with other components of the application to provide a
   * centralized management solution for Android-related settings, ensuring consistency and reducing
   * redundancy in managing these settings across the application.
   *
   * <p>This property can be accessed and modified using the associated getter and setter methods.
   */
  @Inject /* package */ AndroidSettingsHandler androidSettingsHandler;

  /**
   * The main controller of the application. This controller is responsible for coordinating the
   * interaction between the different parts of the application, handling user input, and updating
   * the application's state. It acts as a central hub for application logic and manages the flow of
   * data.
   */
  @Inject /* package */ MainController mainController;

  /** Favorite manager for saving and toggling favorites. */
  @Inject /* package */ FavoriteManager favoriteManager;

  /** Access to current selected key and tune indices. */
  @Inject /* package */ MainModel model;

  /**
   * Initializes the main activity, setting up the user interface, managing permissions, configuring
   * fragments, and initializing application settings.
   *
   * @param savedInstanceState If the activity is being re-initialized after previously being shut
   *     down, this bundle contains the most recent data supplied in onSaveInstanceState. Otherwise,
   *     it is null.
   */
  @Override
  protected void onCreate(@Nullable Bundle savedInstanceState) {
    // Handle the splash screen transition.
    SplashScreen.installSplashScreen(this);
    super.onCreate(savedInstanceState);
    // Enable edge-to-edge to ensure proper inset handling on Android 15+ and backport on older
    // versions
    EdgeToEdge.enable(this);

    permissionGranted = hasMicrophonePermission();
    // Ask once per start, not again after every rotation.
    if (!permissionGranted && savedInstanceState == null) {
      if (shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
        showPermissionInformation();
      } else {
        requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
      }
    }

    // The dependency graph is built once by the application; this activity is its window for as
    // long as it exists.
    BlueSharpBendingApplication app = (BlueSharpBendingApplication) getApplication();
    app.attachMainWindow(this);
    app.getAppComponent().inject(this);

    FragmentViewModel viewModel = new ViewModelProvider(this).get(FragmentViewModel.class);
    viewModel
        .getSelectedFragmentView()
        .observe(
            this,
            item -> {
              // Perform an action with the latest item data.
              this.selectedFragmentView = item;
              if (item.getInstance() instanceof SettingsFragment settingsFragment) {
                settingsFragment.setHarpSettingsViewHandler(harpSettingsViewHandler);
                settingsFragment.setMicrophoneSettingsViewHandler(microphoneSettingsViewHandler);
                settingsFragment.setNoteSettingsViewHandler(noteSettingsViewHandler);
                settingsFragment.setAndroidSettingsViewHandler(screenLockHandler());
                harpSettingsViewHandler.initKeyList();
                harpSettingsViewHandler.initTuneList();
                harpSettingsViewHandler.initShowChordSetting();
                microphoneSettingsViewHandler.initAlgorithmList();
                microphoneSettingsViewHandler.initMicrophoneList();
                microphoneSettingsViewHandler.initConfidenceList();
                microphoneSettingsViewHandler.initChordConfidenceList();
                microphoneSettingsViewHandler.initChordEngineList();
                noteSettingsViewHandler.initConcertPitchList();
                noteSettingsViewHandler.initNotationList();
                androidSettingsHandler.initLockScreen();
              }
              if (item.getInstance() instanceof HarpFragment) {
                harpViewHandler.initNotes();
              }
              if (item.getInstance() instanceof TrainingFragment trainingFragment) {
                trainingFragment.setTrainingViewHandler(trainingViewHandler);
                trainingViewHandler.initTrainingContainer();
                trainingViewHandler.initTrainingList();
                trainingViewHandler.initPrecisionList();
              }
              // Update favorites visibility/content on fragment changes
              refreshFavoriteFabs();
              handleLookScreen();
            });

    ActivityMainBinding binding = ActivityMainBinding.inflate(getLayoutInflater());
    setContentView(binding.getRoot());

    setSupportActionBar(binding.toolbar);

    // Setup Favorites toggle FAB
    android.view.View toggleFab = findViewById(R.id.favorites_toggle_fab);
    if (toggleFab != null) {
      toggleFab.setOnClickListener(
          v -> {
            favoritesBarManuallyHidden = !favoritesBarManuallyHidden;
            refreshFavoriteFabs();
          });
    }

    // Initialize favorites favorites-FAB bar
    refreshFavoriteFabs();

    // Apply bottom system insets to keep FABs above the navigation bar
    applyBottomInsetMargins();

    NavHostFragment navhostFragment =
        (NavHostFragment)
            getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment_content_main);
    assert navhostFragment != null;
    NavController navController = navhostFragment.getNavController();
    appBarConfiguration = new AppBarConfiguration.Builder(navController.getGraph()).build();
    // Use toolbar-based setup to avoid deprecated Activity-based setup
    NavigationUI.setupWithNavController(binding.toolbar, navController, appBarConfiguration);
    // The microphone is started in onResume.
  }

  private boolean hasMicrophonePermission() {
    return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
        == PackageManager.PERMISSION_GRANTED;
  }

  private void onPermissionResult(boolean isGranted) {
    permissionGranted = isGranted;
    if (!isGranted && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
      // The system did not or will not show its dialog any more: only the settings can help.
      showPermissionDenied();
    }
  }

  /**
   * Wraps the settings handler so that the keep-screen-on flag follows the switch at once; it used
   * to change only when the settings were left.
   */
  private AndroidSettingsHandler screenLockHandler() {
    return new AndroidSettingsHandler() {
      @Override
      public void handleLockScreenSelection(int lockScreenIndex) {
        androidSettingsHandler.handleLockScreenSelection(lockScreenIndex);
        handleLookScreen();
      }

      @Override
      public void initLockScreen() {
        androidSettingsHandler.initLockScreen();
      }
    };
  }

  /**
   * Returns the active fragment if it is of the given type, otherwise null. The controllers call
   * the getters also from the audio thread, where the view may have changed since they checked.
   */
  @Nullable
  private <T> T activeView(Class<T> type) {
    FragmentView view = selectedFragmentView;
    Object instance = view == null ? null : view.getInstance();
    return type.isInstance(instance) ? type.cast(instance) : null;
  }

  @Override
  @Nullable
  public TrainingView getTrainingView() {
    return activeView(TrainingView.class);
  }

  @Override
  @Nullable
  public AndroidSettingsView getAndroidSettingsView() {
    return activeView(AndroidSettingsView.class);
  }

  @Override
  public boolean isAndroidSettingsViewActive() {
    return activeView(SettingsFragment.class) != null;
  }

  /**
   * Hides the application's primary app bar (ActionBar) if it is currently visible.
   *
   * <p>This method checks if the `ActionBar` instance is not null and, if so, calls the `hide()`
   * method to make it invisible. The internal state of the activity is adjusted by setting the
   * `isAppBarHidden` flag to true to track the visibility of the app bar. This method is typically
   * used to create a more immersive UI experience.
   */
  protected void hideAppBar() {
    ActionBar supportActionBar = getSupportActionBar();
    if (supportActionBar != null) {
      supportActionBar.hide();
      isAppBarHidden = true;
    }
  }

  /**
   * Restores the application's primary app bar (ActionBar) visibility if it is hidden.
   *
   * <p>This method checks if the `ActionBar` instance is not null and, if so, calls the `show()`
   * method to make it visible. The internal state of the activity is updated by setting the
   * `isAppBarHidden` flag to false to reflect the current visibility of the app bar. This method is
   * typically used to revert to a standard UI configuration after an immersive experience.
   */
  private void unHideAppBar() {
    ActionBar supportActionBar = getSupportActionBar();
    if (supportActionBar != null) {
      supportActionBar.show();
      isAppBarHidden = false;
    }
  }

  /**
   * Handles touch events for the activity. This method toggles the visibility of the app bar based
   * on certain conditions and the type of touch event. Specifically, it checks if the harp view or
   * training view is active, and if the touch event corresponds to the action
   * "MotionEvent.ACTION_UP".
   *
   * <p>If the app bar is currently hidden, it un-hides the app bar. Otherwise, it hides the app
   * bar.
   *
   * @param e The MotionEvent object containing details of the touch event. This includes
   *     information such as the type of action (e.g., ACTION_DOWN, ACTION_UP), the position of the
   *     touch, etc.
   * @return A boolean indicating whether the event was handled. Always returns true in this
   *     implementation.
   */
  @Override
  public boolean onTouchEvent(MotionEvent e) {
    if (e.getAction() == MotionEvent.ACTION_UP) {
      if (isAppBarHidden) {
        unHideAppBar();
      } else {
        hideAppBar();
      }
    }
    return true;
  }

  /**
   * Explains why the microphone is needed, after the user refused it once, and offers to ask again.
   * The dialog used to offer only "Proceed anyway": whoever had refused once was never asked again
   * and was left with a harp view that did not react.
   */
  private void showPermissionInformation() {
    new AlertDialog.Builder(this)
        .setTitle(R.string.permission_information_title)
        .setMessage(R.string.permission_information_message)
        .setCancelable(false)
        .setPositiveButton(
            R.string.permission_request_button,
            (dialog, which) -> requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO))
        .setNegativeButton(
            R.string.permission_information_button_label, (dialog, which) -> dialog.cancel())
        .show();
  }

  /**
   * Tells the user that the microphone is blocked and offers the way to the system settings of this
   * app, where it can be allowed. Returning from there, {@link #onResume()} starts the microphone.
   */
  private void showPermissionDenied() {
    if (isFinishing() || isDestroyed()) {
      return;
    }
    new AlertDialog.Builder(this)
        .setTitle(R.string.permission_information_title)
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
                log.warn("No settings activity found", e);
              }
            })
        .setNegativeButton(
            R.string.permission_information_button_label, (dialog, which) -> dialog.cancel())
        .show();
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    // Inflate the menu; this adds items to the action bar if it is present.
    getMenuInflater().inflate(R.menu.menu_main, menu);
    return true;
  }

  /** Refreshes the favorites FAB bar (mini FABs) at the bottom overlay. */
  private void refreshFavoriteFabs() {
    try {
      android.view.View bar = findViewById(R.id.favorites_fab_bar);
      android.widget.LinearLayout container = findViewById(R.id.favorites_fab_container);
      android.widget.ImageButton toggle = null;
      android.view.View toggleView = findViewById(R.id.favorites_toggle_fab);
      if (toggleView instanceof android.widget.ImageButton) {
        toggle = (android.widget.ImageButton) toggleView;
      }
      if (bar == null || container == null) return;

      boolean canShow = isHarpViewActive();
      // Toggle FAB visibility follows canShow
      if (toggleView != null) {
        toggleView.setVisibility(canShow ? android.view.View.VISIBLE : android.view.View.GONE);
      }

      // Only show favorites FABs in HarpView and when AppBar is visible
      if (!canShow) {
        bar.setVisibility(android.view.View.GONE);
        container.removeAllViews();
        return;
      }

      // If manually hidden, keep bar gone and update toggle icon/text, then exit
      if (favoritesBarManuallyHidden) {
        bar.setVisibility(android.view.View.GONE);
        container.removeAllViews();
        if (toggleView != null) {
          if (toggle != null) toggle.setImageResource(R.drawable.ic_star_outline);
          toggleView.setContentDescription(getString(R.string.favs_toggle_show));
          toggleView.setTooltipText(getString(R.string.favs_toggle_show));
        }
        return;
      }

      container.removeAllViews();
      // Update toggle to indicate it can hide now
      if (toggleView != null) {
        if (toggle != null) toggle.setImageResource(R.drawable.ic_star_filled);
        toggleView.setContentDescription(getString(R.string.favs_toggle_hide));
        toggleView.setTooltipText(getString(R.string.favs_toggle_hide));
      }

      // Common spacing for vertical stack (8dp)
      int spacingPx = (int) (8f * getResources().getDisplayMetrics().density);

      java.util.List<de.schliweb.bluesharpbendingapp.favorites.Favorite> list =
          favoriteManager.load();
      if (list != null) {
        for (de.schliweb.bluesharpbendingapp.favorites.Favorite f : list) {
          ExtendedFloatingActionButton fav = new ExtendedFloatingActionButton(this);
          String label = buildFavoriteLabel(f);
          fav.setText(label);
          fav.setIcon(
              androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_star_filled));
          fav.setContentDescription(label);

          fav.setTooltipText(label);

          fav.setOnClickListener(v -> applyFavorite(f));
          fav.setOnLongClickListener(
              v -> {
                showFavoriteContextMenu(f);
                return true;
              });
          {
            android.widget.LinearLayout.LayoutParams lp =
                new android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = spacingPx;
            fav.setLayoutParams(lp);
          }
          container.addView(fav);
        }
      }

      // Add the action button at the bottom (after listing all favorites). Always show it, but
      // change label based on current state.
      try {
        String[] tunes = AbstractHarmonica.getSupportedTunes();
        String[] keys = AbstractHarmonica.getSupporterKeys();
        String tuningId = tunes[model.getStoredTuneIndex()];
        String key = keys[model.getStoredKeyIndex()];
        Integer holes = 10; // app defaults to 10 holes
        boolean alreadyFavorite = favoriteManager.isCurrentFavorite(tuningId, null, key, holes);

        ExtendedFloatingActionButton add = new ExtendedFloatingActionButton(this);
        if (alreadyFavorite) {
          add.setText(getString(R.string.favs_delete));
          add.setIcon(
              androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_star_filled));
          add.setContentDescription(getString(R.string.favs_delete));
          add.setTooltipText(getString(R.string.favs_delete));
        } else {
          add.setText(getString(R.string.favs_add));
          add.setIcon(
              androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_star_outline));
          add.setContentDescription(getString(R.string.favs_add));
          add.setTooltipText(getString(R.string.favs_add));
        }
        // Toggle action performs add/remove based on current state
        add.setOnClickListener(v -> handleFavoriteToggle());

        {
          android.widget.LinearLayout.LayoutParams lp =
              new android.widget.LinearLayout.LayoutParams(
                  android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                  android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
          lp.bottomMargin = spacingPx;
          add.setLayoutParams(lp);
        }

        container.addView(add);
      } catch (Exception ignored) {
        // If anything goes wrong resolving state, still try to show a default "add" button
        ExtendedFloatingActionButton add = new ExtendedFloatingActionButton(this);
        add.setText(getString(R.string.favs_add));
        add.setIcon(
            androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_star_outline));
        add.setContentDescription(getString(R.string.favs_add));
        add.setTooltipText(getString(R.string.favs_add));
        add.setOnClickListener(v -> handleFavoriteToggle());
        android.widget.LinearLayout.LayoutParams lp =
            new android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = spacingPx;
        add.setLayoutParams(lp);
        container.addView(add);
      }

      // After all EFABs are added, normalize widths so they are all the same
      container.post(
          () -> {
            int childCount = container.getChildCount();
            int maxWidth = 0;
            for (int i = 0; i < childCount; i++) {
              android.view.View child = container.getChildAt(i);
              // Ensure measure has occurred; if width is 0, measure explicitly
              if (child.getMeasuredWidth() == 0) {
                int wSpec =
                    android.view.View.MeasureSpec.makeMeasureSpec(
                        0, android.view.View.MeasureSpec.UNSPECIFIED);
                int hSpec =
                    android.view.View.MeasureSpec.makeMeasureSpec(
                        0, android.view.View.MeasureSpec.UNSPECIFIED);
                child.measure(wSpec, hSpec);
              }
              maxWidth = Math.max(maxWidth, child.getMeasuredWidth());
            }
            if (maxWidth > 0) {
              for (int i = 0; i < childCount; i++) {
                android.view.View child = container.getChildAt(i);
                android.view.ViewGroup.LayoutParams lp = child.getLayoutParams();
                lp.width = maxWidth;
                child.setLayoutParams(lp);
              }
            }
            // Ensure the bottom-most view (last child) hugs the bottom without extra spacing
            if (childCount > 0) {
              android.view.View last = container.getChildAt(childCount - 1);
              if (last.getLayoutParams() instanceof android.widget.LinearLayout.LayoutParams) {
                android.widget.LinearLayout.LayoutParams lastLp =
                    (android.widget.LinearLayout.LayoutParams) last.getLayoutParams();
                lastLp.bottomMargin = 0; // align with toggle height
                last.setLayoutParams(lastLp);
              }
            }
          });

      bar.setVisibility(android.view.View.VISIBLE);
    } catch (Exception e) {
      log.warn("Failed to refresh favorite FABs", e);
    }
  }

  /** Applies the selected favorite by setting tuning and key accordingly. */
  private void applyFavorite(de.schliweb.bluesharpbendingapp.favorites.Favorite f) {
    try {
      // Resolve indexes for tuning and key
      String[] tunes = AbstractHarmonica.getSupportedTunes();
      String[] keys = AbstractHarmonica.getSupporterKeys();
      int tuneIndex = indexOf(tunes, f.tuningId, model.getStoredTuneIndex());
      int keyIndex = indexOf(keys, f.key, model.getStoredKeyIndex());

      // Apply via handlers to update model and persist
      harpSettingsViewHandler.handleTuneSelection(tuneIndex);
      harpSettingsViewHandler.handleKeySelection(keyIndex);

      // Ensure HarpView is visible
      if (!isHarpViewActive()) {
        androidx.navigation.Navigation.findNavController(this, R.id.nav_host_fragment_content_main)
            .navigate(R.id.action_to_HarpFragment);
        // Do not call initNotes immediately; wait for HarpFragment to become active
      } else {
        // Harp view already active: clear and init immediately
        if (getHarpView() instanceof HarpFragment harpFragment) {
          harpFragment.clearForFavorites();
        }
        harpViewHandler.initNotes();
      }

      // Refresh favorite FABs so the action button reflects the new state
      refreshFavoriteFabs();

    } catch (Exception e) {
      log.warn("Failed to apply favorite", e);
    }
  }

  private static int indexOf(String[] arr, String value, int def) {
    if (arr == null || value == null) return def;
    String needle = value.trim();
    for (int i = 0; i < arr.length; i++) {
      String hay = arr[i] != null ? arr[i].trim() : null;
      if (hay != null && hay.equalsIgnoreCase(needle)) return i;
    }
    return def;
  }

  private String buildFavoriteLabel(de.schliweb.bluesharpbendingapp.favorites.Favorite f) {
    if (f.label != null && !f.label.isEmpty()) return f.label;
    String tune = f.tuningId != null ? f.tuningId : "";
    String key = f.key != null ? f.key : "";
    return tune + " • " + key;
  }

  /** Shows a simple context menu for a favorite (Rename/Delete). */
  private void showFavoriteContextMenu(de.schliweb.bluesharpbendingapp.favorites.Favorite f) {
    try {
      CharSequence[] items =
          new CharSequence[] {getString(R.string.favs_rename), getString(R.string.favs_delete)};
      new AlertDialog.Builder(this)
          .setTitle(getString(R.string.favs_manage))
          .setItems(
              items,
              (dialog, which) -> {
                if (which == 0) {
                  promptRenameFavorite(f);
                } else if (which == 1) {
                  confirmDeleteFavorite(f);
                }
              })
          .show();
    } catch (Exception e) {
      log.warn("Failed to show favorite context menu", e);
    }
  }

  private void promptRenameFavorite(de.schliweb.bluesharpbendingapp.favorites.Favorite f) {
    try {
      final android.widget.EditText input = new android.widget.EditText(this);
      input.setInputType(
          android.text.InputType.TYPE_CLASS_TEXT
              | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
      input.setText(f.label != null ? f.label : buildFavoriteLabel(f));
      input.setSelection(input.getText().length());
      new AlertDialog.Builder(this)
          .setTitle(getString(R.string.favs_rename))
          .setView(input)
          .setPositiveButton(
              android.R.string.ok,
              (d, w) -> {
                String newLabel = input.getText() != null ? input.getText().toString().trim() : "";
                favoriteManager.rename(f.id, newLabel);
                refreshFavoriteFabs();
              })
          .setNegativeButton(android.R.string.cancel, null)
          .show();
    } catch (Exception e) {
      log.warn("Failed to prompt rename favorite", e);
    }
  }

  private void confirmDeleteFavorite(de.schliweb.bluesharpbendingapp.favorites.Favorite f) {
    try {
      new AlertDialog.Builder(this)
          .setTitle(getString(R.string.favs_delete))
          .setMessage(getString(R.string.favs_delete_confirm))
          .setPositiveButton(
              android.R.string.ok,
              (d, w) -> {
                favoriteManager.remove(f.id);
                refreshFavoriteFabs();
              })
          .setNegativeButton(android.R.string.cancel, null)
          .show();
    } catch (Exception e) {
      log.warn("Failed to confirm delete favorite", e);
    }
  }

  /**
   * Applies system bottom insets to the floating views (toggle FAB and favorites bar) so they do
   * not overlap the system navigation bar.
   */
  private void applyBottomInsetMargins() {
    // Read base margins from resources so we can tweak placement without code changes
    final int barBaseBottom =
        getResources().getDimensionPixelSize(R.dimen.favorites_bar_bottom_margin);
    final int toggleBaseBottom =
        getResources().getDimensionPixelSize(R.dimen.favorites_toggle_bottom_margin);
    final int baseHorizontal =
        getResources().getDimensionPixelSize(R.dimen.favorites_horizontal_margin);

    android.view.View bar = findViewById(R.id.favorites_fab_bar);
    final android.view.View toggleRef = findViewById(R.id.favorites_toggle_fab);
    if (bar != null) {
      ViewCompat.setOnApplyWindowInsetsListener(
          bar,
          (v, insets) -> {
            Insets sb = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            int bottom = sb.bottom;
            int end = sb.right; // on some devices, nav bar can sit on the right in landscape

            // Determine toggle width to leave space so the bar sits just left of the toggle
            int toggleWidth = 0;
            if (toggleRef != null) {
              if (toggleRef.getMeasuredWidth() == 0) {
                int wSpec =
                    android.view.View.MeasureSpec.makeMeasureSpec(
                        0, android.view.View.MeasureSpec.UNSPECIFIED);
                int hSpec =
                    android.view.View.MeasureSpec.makeMeasureSpec(
                        0, android.view.View.MeasureSpec.UNSPECIFIED);
                toggleRef.measure(wSpec, hSpec);
              }
              toggleWidth = toggleRef.getMeasuredWidth();
            }

            android.view.ViewGroup.MarginLayoutParams lp =
                (android.view.ViewGroup.MarginLayoutParams) v.getLayoutParams();
            lp.bottomMargin = barBaseBottom + bottom;
            // Set end margin (RTL-aware) = horizontal margin + system inset + toggle width +
            // spacing
            int extraGap = baseHorizontal; // gap between bar and toggle
            MarginLayoutParamsCompat.setMarginEnd(
                lp, baseHorizontal + end + toggleWidth + extraGap);
            v.setLayoutParams(lp);
            return insets;
          });
    }
    // Apply insets for the toggle FAB, with its own base bottom margin to allow slightly lower
    // placement
    if (toggleRef != null) {
      ViewCompat.setOnApplyWindowInsetsListener(
          toggleRef,
          (v, insets) -> {
            Insets sb = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            int bottom = sb.bottom;
            int end = sb.right;
            android.view.ViewGroup.MarginLayoutParams lp =
                (android.view.ViewGroup.MarginLayoutParams) v.getLayoutParams();
            lp.bottomMargin = toggleBaseBottom + bottom;
            MarginLayoutParamsCompat.setMarginEnd(lp, baseHorizontal + end);
            v.setLayoutParams(lp);
            return insets;
          });
    }
  }

  /**
   * Handles selection of action bar menu items. Based on the item selected, performs specific
   * actions such as navigation or updating the app state. The method also ensures the current model
   * is saved before handling any navigation.
   *
   * @param item The selected menu item from the action bar. Provides details about the selected
   *     action including its ID.
   * @return A boolean indicating whether the event was successfully handled. Returns true if the
   *     action was processed, otherwise defer to the superclass implementation.
   */
  @Override
  public boolean onOptionsItemSelected(@NonNull MenuItem item) {
    // Handle action bar item clicks here. The action bar will
    // automatically handle clicks on the Home/Up button, so long
    // as you specify a parent activity in AndroidManifest.xml.
    int id = item.getItemId();

    if (id == R.id.action_settings) {
      Navigation.findNavController(this, R.id.nav_host_fragment_content_main)
          .navigate(R.id.action_to_SettingsFragment);
      return true;
    }
    if (id == R.id.action_about) {
      Navigation.findNavController(this, R.id.nav_host_fragment_content_main)
          .navigate(R.id.action_to_AboutFragment);
      return true;
    }
    if (id == R.id.action_harp) {
      Navigation.findNavController(this, R.id.nav_host_fragment_content_main)
          .navigate(R.id.action_to_HarpFragment);
      return true;
    }
    if (id == R.id.action_training) {
      Navigation.findNavController(this, R.id.nav_host_fragment_content_main)
          .navigate(R.id.action_to_TrainingFragment);
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  /**
   * Handles the navigation when the "Up" button in the app bar is pressed. This method navigates up
   * in the application's navigation hierarchy. It attempts to handle the navigation by delegating
   * to the NavigationUI utility, passing the NavController and the app's AppBarConfiguration. If
   * the navigation cannot be handled by the NavigationUI, it delegates the navigation behavior to
   * the superclass.
   *
   * @return A boolean indicating whether the navigation event was successfully handled. Returns
   *     true if the navigation was handled, otherwise returns the result of the superclass
   *     implementation.
   */
  @Override
  public boolean onSupportNavigateUp() {
    NavController navController =
        Navigation.findNavController(this, R.id.nav_host_fragment_content_main);
    return navController.navigateUp() || super.onSupportNavigateUp();
  }

  /** Toggle current tuning+key as favorite and show a Snackbar with result. */
  private void handleFavoriteToggle() {
    try {
      String[] tunes = AbstractHarmonica.getSupportedTunes();
      String[] keys = AbstractHarmonica.getSupporterKeys();
      String tuningId = tunes[model.getStoredTuneIndex()];
      String key = keys[model.getStoredKeyIndex()];
      // Holes currently fixed to 10 in app; keep null to use default later or pass 10
      Integer holes = 10;
      // Built-in tunings: no tuningHash
      de.schliweb.bluesharpbendingapp.favorites.Favorite created =
          favoriteManager.toggle(tuningId, null, key, holes, null);
      if (created != null) {
        Snackbar.make(
                findViewById(android.R.id.content),
                getString(R.string.favs_saved),
                Snackbar.LENGTH_SHORT)
            .show();
      } else {
        Snackbar.make(
                findViewById(android.R.id.content),
                getString(R.string.favs_removed),
                Snackbar.LENGTH_SHORT)
            .show();
      }
      // Refresh favorites UI (chips + fab bar)
      refreshFavoriteFabs();
    } catch (Exception e) {
      // Be defensive to avoid crashes in UI; log at least
      log.warn("Favorite toggle failed", e);
    }
  }

  @Override
  @Nullable
  public HarpSettingsView getHarpSettingsView() {
    return activeView(HarpSettingsView.class);
  }

  @Override
  @Nullable
  public HarpView getHarpView() {
    return activeView(HarpView.class);
  }

  @Override
  @Nullable
  public MicrophoneSettingsView getMicrophoneSettingsView() {
    return activeView(MicrophoneSettingsView.class);
  }

  @Override
  public boolean isHarpSettingsViewActive() {
    return activeView(SettingsFragment.class) != null;
  }

  @Override
  public boolean isHarpViewActive() {
    return activeView(HarpFragment.class) != null;
  }

  @Override
  public boolean isMicrophoneSettingsViewActive() {
    return activeView(SettingsFragment.class) != null;
  }

  @Override
  public boolean isTrainingViewActive() {
    return activeView(TrainingFragment.class) != null;
  }

  @Override
  public void open() {
    // no need on android
  }

  @Override
  public void onDestroy() {
    super.onDestroy();
    // The microphone was stopped and the model stored in onPause.
    ((BlueSharpBendingApplication) getApplication()).detachMainWindow(this);
  }

  @Override
  public boolean isNoteSettingsViewActive() {
    return activeView(SettingsFragment.class) != null;
  }

  @Override
  @Nullable
  public NoteSettingsView getNoteSettingsView() {
    return activeView(NoteSettingsView.class);
  }

  /**
   * Starts the microphone if the permission is granted. The permission is checked here every time,
   * because it can change while the activity is paused.
   */
  @Override
  protected void onResume() {
    // Refresh UI that may depend on favorites
    refreshFavoriteFabs();
    super.onResume();
    // Check again: the permission may have been granted in the system dialog or in the system
    // settings while this activity was paused.
    permissionGranted = hasMicrophonePermission();
    if (permissionGranted) {
      mainController.start();
    }
  }

  /** Stops the microphone, so nothing is recorded in the background, and stores the model. */
  @Override
  protected void onPause() {
    super.onPause();
    // Always: this also stores the model.
    mainController.stop();
  }

  /** Keeps the screen on, or lets it time out, according to the setting in the model. */
  private void handleLookScreen() {
    if (model.getStoredLockScreenIndex() > 0) {
      getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    } else {
      getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
  }
}
