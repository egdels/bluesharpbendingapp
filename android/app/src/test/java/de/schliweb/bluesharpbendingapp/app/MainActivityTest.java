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
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.TextView;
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

  private static final int FIELD = Favorites.FIELD;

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
  public void uprightEveryRowOfTheHarpTakesRoom() {
    HarpScreen harp = start().get().harpScreen();

    // Also the rows no note of a Richter harp in C stands in: upright there is height enough.
    for (int note = -3; note <= 4; note++) {
      assertTrue("row " + note, harp.rowIsShown(note));
    }
  }

  /** A phone on its side is low: rows without a note give their height to the others. */
  @Test
  @Config(sdk = 34, qualifiers = "w800dp-h360dp-land")
  public void onItsSideARowWithoutANoteTakesNoRoom() {
    MainActivity activity = start().get();
    HarpScreen harp = activity.harpScreen();

    assertTrue(harp.rowIsShown(0));
    assertTrue(harp.rowIsShown(1));
    int shown = 0;
    for (int note = -3; note <= 4; note++) {
      shown += harp.rowIsShown(note) ? 1 : 0;
    }
    assertTrue("rows shown: " + shown, shown < 8);
    // The harp's line stands in the top line, beside the name of the app.
    assertTrue(activity.titleLine().toString().contains("Richter"));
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
    assertTrue(harp.infoLine().toString().contains("Richter"));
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

  private static AlertDialog latest() {
    return (AlertDialog) ShadowDialog.getLatestDialog();
  }

  /** Saves the harp that is set through the dialog, under the name that is proposed or another. */
  private static AlertDialog save(MainActivity activity, String name) {
    AlertDialog manage = activity.favorites().manage();
    idle();
    manage.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
    idle();
    AlertDialog ask = latest();
    if (name != null) {
      ((EditText) ((ViewGroup) ask.findViewById(android.R.id.custom)).findViewById(FIELD))
          .setText(name);
    }
    ask.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
    idle();
    return manage;
  }

  @Test
  public void theMenuListsTheFavoritesAndLeadsToTheirDialog() {
    MainActivity activity = start().get();
    List<String> before = titles(activity.menu(activity.menuButton()));
    assertEquals(activity.getString(R.string.favs_manage), before.get(before.size() - 1));
    assertEquals("the four screens and the dialog", 5, before.size());

    save(activity, null).dismiss();

    List<String> after = titles(activity.menu(activity.menuButton()));
    assertTrue(after.toString(), after.contains("\u2605 Richter • C"));
  }

  @Test
  public void theDialogSavesTheHarpUnderTheProposedNameAndStaysOpen() {
    MainActivity activity = start().get();
    AppGraph graph = ((BlueSharpBendingApplication) activity.getApplication()).graph();

    AlertDialog manage = save(activity, null);

    assertTrue("the dialog stays", manage.isShowing());
    assertEquals(1, graph.favorites().load().size());
    assertNull("called by its tuning and key", graph.favorites().load().get(0).label);
    assertEquals(1, activity.favorites().rows().getChildCount());
    assertEquals(
        "saved already: nothing to save",
        View.GONE,
        manage.getButton(DialogInterface.BUTTON_NEUTRAL).getVisibility());
  }

  @Test
  public void aFavoriteCanBeSavedUnderAnotherName() {
    MainActivity activity = start().get();
    AppGraph graph = ((BlueSharpBendingApplication) activity.getApplication()).graph();

    save(activity, "Blues in G");

    assertEquals("Blues in G", graph.favorites().load().get(0).label);
    assertTrue(titles(activity.menu(activity.menuButton())).contains("\u2605 Blues in G"));
  }

  @Test
  public void aFavoriteInTheMenuChangesTheHarpAndShowsIt() {
    MainActivity activity = start().get();
    AppGraph graph = ((BlueSharpBendingApplication) activity.getApplication()).graph();
    save(activity, null).dismiss();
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
  public void aTouchOnAFavoriteInTheDialogChangesTheHarpAtOnce() {
    MainActivity activity = start().get();
    AppGraph graph = ((BlueSharpBendingApplication) activity.getApplication()).graph();
    save(activity, null).dismiss();
    graph.harp().handleKeySelection(graph.model().getStoredKeyIndex() + 1);
    graph.harp().initNotes();
    idle();
    assertFalse("C4".equals(activity.harpScreen().note(1, 0).name()));

    AlertDialog manage = activity.favorites().manage();
    idle();
    assertEquals(
        "another harp is set: it can be saved",
        View.VISIBLE,
        manage.getButton(DialogInterface.BUTTON_NEUTRAL).getVisibility());
    ((ViewGroup) activity.favorites().rows().getChildAt(0)).getChildAt(0).performClick();
    idle();

    assertFalse(manage.isShowing());
    assertEquals("C4", activity.harpScreen().note(1, 0).name());
  }

  @Test
  public void favoritesAreRenamedAndDeletedInTheDialog() {
    MainActivity activity = start().get();
    AppGraph graph = ((BlueSharpBendingApplication) activity.getApplication()).graph();
    AlertDialog manage = save(activity, null);
    ViewGroup row = (ViewGroup) activity.favorites().rows().getChildAt(0);

    // Rename.
    row.getChildAt(1).performClick();
    idle();
    AlertDialog rename = latest();
    ((EditText) ((ViewGroup) rename.findViewById(android.R.id.custom)).findViewById(FIELD))
        .setText("Mine");
    rename.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
    idle();
    assertEquals("Mine", graph.favorites().load().get(0).label);
    row = (ViewGroup) activity.favorites().rows().getChildAt(0);
    assertEquals("Mine", ((TextView) row.getChildAt(0)).getText().toString());

    // Delete, with a question that names the favourite and a button that says what it does.
    row.getChildAt(2).performClick();
    idle();
    AlertDialog delete = latest();
    assertEquals(
        activity.getString(R.string.favs_delete),
        delete.getButton(DialogInterface.BUTTON_POSITIVE).getText().toString());
    delete.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
    idle();

    assertEquals(0, graph.favorites().load().size());
    assertEquals(0, activity.favorites().rows().getChildCount());
    assertTrue(manage.isShowing());
    assertEquals(View.VISIBLE, manage.getButton(DialogInterface.BUTTON_NEUTRAL).getVisibility());
  }

  @Test
  public void anActivityThatEndsTakesItsDialogsWithIt() {
    ActivityController<MainActivity> controller = start();
    AlertDialog manage = controller.get().favorites().manage();
    idle();
    assertTrue(manage.isShowing());

    controller.pause().stop().destroy();
    idle();

    assertFalse(manage.isShowing());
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
