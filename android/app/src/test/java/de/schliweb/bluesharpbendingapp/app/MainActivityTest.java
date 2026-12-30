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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.PopupMenu;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.view.MainWindow;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

/** The one activity: which screen it shows, and that it can be created anew. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MainActivityTest {

  private static void idle() {
    Shadows.shadowOf(Looper.getMainLooper()).idle();
  }

  private static ActivityController<MainActivity> start() {
    ActivityController<MainActivity> controller =
        Robolectric.buildActivity(MainActivity.class).setup();
    idle();
    return controller;
  }

  @Test
  public void startsWithTheHarp() {
    MainActivity activity = start().get();

    assertEquals(MainActivity.Page.HARP, activity.page());
    assertTrue(activity.isHarpViewActive());
    assertNotNull(activity.getHarpView());
    assertFalse(activity.isTrainingViewActive());
    assertNull(activity.getTrainingView());
    assertFalse(activity.isHarpSettingsViewActive());
    assertEquals(1, activity.content().getChildCount());
  }

  @Test
  public void theHarpShowsTheNotesOfTheStoredHarp() {
    MainActivity activity = start().get();
    HarpScreen harp = activity.harpScreen();

    for (int channel = 1; channel <= 10; channel++) {
      assertEquals(View.VISIBLE, harp.note(channel, 0).getVisibility());
      assertEquals(View.VISIBLE, harp.note(channel, 1).getVisibility());
      assertFalse(harp.note(channel, 0).name().isEmpty());
    }
    // A Richter harp in C: channel 1 blows C4 and draws D4; nothing is bent three steps there.
    assertEquals("C4", harp.note(1, 0).name());
    assertEquals("D4", harp.note(1, 1).name());
    assertEquals(View.INVISIBLE, harp.note(1, 4).getVisibility());
    assertTrue(harp.infoLine().toString().contains("RICHTER"));
  }

  @Test
  public void everyScreenIsTheOnlyActiveOne() {
    MainActivity activity = start().get();

    activity.show(MainActivity.Page.TRAINING);
    idle();
    assertTrue(activity.isTrainingViewActive());
    assertFalse(activity.isHarpViewActive());
    assertNull(activity.getHarpView());

    activity.show(MainActivity.Page.SETTINGS);
    idle();
    assertTrue(activity.isHarpSettingsViewActive());
    assertTrue(activity.isMicrophoneSettingsViewActive());
    assertTrue(activity.isNoteSettingsViewActive());
    assertTrue(activity.isAndroidSettingsViewActive());
    assertFalse(activity.isTrainingViewActive());

    activity.show(MainActivity.Page.ABOUT);
    idle();
    assertFalse(activity.isHarpSettingsViewActive());
    assertFalse(activity.isHarpViewActive());
    assertEquals(1, activity.content().getChildCount());
  }

  @Test
  public void theSettingsShowWhatIsStored() {
    MainActivity activity = start().get();
    AppGraph graph = ((BlueSharpBendingApplication) activity.getApplication()).graph();

    activity.show(MainActivity.Page.SETTINGS);
    idle();
    SettingsScreen settings = activity.settingsScreen();

    assertTrue(settings.keys().count() > 0);
    assertEquals(graph.model().getStoredKeyIndex(), settings.keys().chosen());
    assertEquals(graph.model().getStoredTuneIndex(), settings.tunes().chosen());
    assertEquals(graph.model().getStoredAlgorithmIndex(), settings.algorithms().chosen());
    assertTrue(settings.chordEngines().count() > 0);
  }

  @Test
  public void aChangedKeyIsStoredAndShownOnTheHarp() {
    MainActivity activity = start().get();
    AppGraph graph = ((BlueSharpBendingApplication) activity.getApplication()).graph();
    activity.show(MainActivity.Page.SETTINGS);
    idle();
    int other = (graph.model().getStoredKeyIndex() + 2) % activity.settingsScreen().keys().count();

    activity.settingsScreen().keys().view.setSelection(other);
    idle();

    assertEquals(other, graph.model().getStoredKeyIndex());
    String before = "C4";
    activity.show(MainActivity.Page.HARP);
    idle();
    assertFalse(before.equals(activity.harpScreen().note(1, 0).name()));
  }

  @Test
  public void backLeadsFromAScreenToTheHarp() {
    MainActivity activity = start().get();
    activity.show(MainActivity.Page.ABOUT);
    idle();

    activity.onBackPressed();
    idle();

    assertEquals(MainActivity.Page.HARP, activity.page());
    assertFalse(activity.isFinishing());
  }

  @Test
  public void aTouchBesideTheNotesHidesTheTopLineAndBringsItBack() {
    MainActivity activity = start().get();
    View harp = activity.harpScreen().root.getChildAt(0);
    assertTrue(activity.showsTopLine());

    harp.performClick();
    assertFalse(activity.showsTopLine());
    harp.performClick();
    assertTrue(activity.showsTopLine());
  }

  @Test
  public void theScreenStaysOnOnlyIfThatIsSet() {
    MainActivity activity = start().get();
    int flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
    assertEquals(0, activity.getWindow().getAttributes().flags & flag);

    activity.show(MainActivity.Page.SETTINGS);
    idle();
    activity.settingsScreen().keepScreenOn().performClick();
    idle();
    assertEquals(flag, activity.getWindow().getAttributes().flags & flag);

    activity.settingsScreen().keepScreenOn().performClick();
    idle();
    assertEquals(0, activity.getWindow().getAttributes().flags & flag);
  }

  private static List<String> titles(PopupMenu menu) {
    List<String> titles = new ArrayList<>();
    for (int i = 0; i < menu.getMenu().size(); i++) {
      titles.add(menu.getMenu().getItem(i).getTitle().toString());
    }
    return titles;
  }

  @Test
  public void theHarpShowsNoFavorites() {
    MainActivity activity = start().get();

    assertEquals(
        "the notes and the large note only", 2, activity.harpScreen().root.getChildCount());
  }

  @Test
  public void theMenuSavesTheHarpAsAFavoriteAndRemovesIt() {
    MainActivity activity = start().get();
    AppGraph graph = ((BlueSharpBendingApplication) activity.getApplication()).graph();
    List<String> before = titles(activity.menu(activity.menuButton()));
    assertTrue(before.contains(activity.getString(R.string.favs_add)));
    assertFalse(before.contains(activity.getString(R.string.favs_manage)));

    activity
        .menu(activity.menuButton())
        .getMenu()
        .performIdentifierAction(MainActivity.MENU_TOGGLE_FAVORITE, 0);
    idle();

    assertEquals(1, graph.favorites().load().size());
    List<String> after = titles(activity.menu(activity.menuButton()));
    assertTrue(after.contains("RICHTER • C"));
    assertTrue(after.contains(activity.getString(R.string.favs_delete)));
    assertTrue(after.contains(activity.getString(R.string.favs_manage)));

    activity
        .menu(activity.menuButton())
        .getMenu()
        .performIdentifierAction(MainActivity.MENU_TOGGLE_FAVORITE, 0);
    idle();
    assertEquals(0, graph.favorites().load().size());
  }

  @Test
  public void aFavoriteInTheMenuChangesTheHarpAndShowsIt() {
    MainActivity activity = start().get();
    AppGraph graph = ((BlueSharpBendingApplication) activity.getApplication()).graph();
    activity
        .menu(activity.menuButton())
        .getMenu()
        .performIdentifierAction(MainActivity.MENU_TOGGLE_FAVORITE, 0);
    int savedKey = graph.model().getStoredKeyIndex();
    graph.harp().handleKeySelection(savedKey + 1);
    activity.show(MainActivity.Page.SETTINGS);
    idle();

    activity
        .menu(activity.menuButton())
        .getMenu()
        .performIdentifierAction(MainActivity.MENU_FIRST_FAVORITE, 0);
    idle();

    assertEquals(savedKey, graph.model().getStoredKeyIndex());
    assertEquals(MainActivity.Page.HARP, activity.page());
    assertEquals("C4", activity.harpScreen().note(1, 0).name());
  }

  @Test
  public void aFavoriteAppliedOnTheHarpShowsTheNewNotesAtOnce() {
    MainActivity activity = start().get();
    AppGraph graph = ((BlueSharpBendingApplication) activity.getApplication()).graph();
    activity
        .menu(activity.menuButton())
        .getMenu()
        .performIdentifierAction(MainActivity.MENU_TOGGLE_FAVORITE, 0);
    graph.harp().handleKeySelection(graph.model().getStoredKeyIndex() + 1);
    graph.harp().initNotes();
    idle();
    assertFalse("C4".equals(activity.harpScreen().note(1, 0).name()));

    activity
        .menu(activity.menuButton())
        .getMenu()
        .performIdentifierAction(MainActivity.MENU_FIRST_FAVORITE, 0);
    idle();

    assertEquals("C4", activity.harpScreen().note(1, 0).name());
  }

  @Test
  public void favoritesAreRenamedAndDeletedFromTheMenu() {
    MainActivity activity = start().get();
    AppGraph graph = ((BlueSharpBendingApplication) activity.getApplication()).graph();
    activity.show(MainActivity.Page.SETTINGS);
    idle();
    activity
        .menu(activity.menuButton())
        .getMenu()
        .performIdentifierAction(MainActivity.MENU_TOGGLE_FAVORITE, 0);
    idle();

    activity
        .menu(activity.menuButton())
        .getMenu()
        .performIdentifierAction(MainActivity.MENU_MANAGE_FAVORITES, 0);
    idle();
    AlertDialog manage = (AlertDialog) ShadowDialog.getLatestDialog();
    assertEquals(1, manage.getListView().getAdapter().getCount());
    assertEquals("RICHTER • C", manage.getListView().getAdapter().getItem(0).toString());
    Shadows.shadowOf(manage.getListView()).performItemClick(0);
    idle();
    AlertDialog what = (AlertDialog) ShadowDialog.getLatestDialog();
    assertEquals(2, what.getListView().getAdapter().getCount());

    // Delete it, with the confirmation.
    Shadows.shadowOf(what.getListView()).performItemClick(1);
    idle();
    ((AlertDialog) ShadowDialog.getLatestDialog())
        .getButton(DialogInterface.BUTTON_POSITIVE)
        .performClick();
    idle();
    assertEquals(0, graph.favorites().load().size());
    assertEquals(MainActivity.Page.SETTINGS, activity.page());
  }

  @Test
  public void recreationKeepsThePartsAndTheScreen() {
    ActivityController<MainActivity> controller = start();
    MainActivity first = controller.get();
    AppGraph graph = ((BlueSharpBendingApplication) first.getApplication()).graph();
    first.show(MainActivity.Page.TRAINING);
    idle();

    controller.recreate();
    idle();
    MainActivity second = controller.get();

    assertNotSame(first, second);
    assertSame(graph, ((BlueSharpBendingApplication) second.getApplication()).graph());
    assertEquals(MainActivity.Page.TRAINING, second.page());
    assertTrue(second.isTrainingViewActive());
  }

  @Test
  public void aDestroyedActivityIsNoLongerTheWindowOfTheControllers() {
    ActivityController<MainActivity> controller = start();
    MainWindow window =
        ((BlueSharpBendingApplication) controller.get().getApplication()).mainWindow();
    assertTrue(window.isHarpViewActive());

    controller.pause().stop().destroy();
    idle();

    assertFalse("no view is active without an activity", window.isHarpViewActive());
    assertNull(window.getHarpView());
  }
}
