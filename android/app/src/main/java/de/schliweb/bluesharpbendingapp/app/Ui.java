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

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import de.schliweb.bluesharpbendingapp.R;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Small things all screens need. The screens are built in code from the platform's own views. */
final class Ui {

  private static final Handler MAIN = new Handler(Looper.getMainLooper());

  private Ui() {}

  /** Runs on the thread of the screen: at once if this is it, else as soon as it is free. */
  static void onMain(Runnable task) {
    if (Looper.myLooper() == Looper.getMainLooper()) {
      task.run();
    } else {
      MAIN.post(task);
    }
  }

  /** The dialogs that are open, by the activity that showed them. */
  private static final Map<Activity, List<Dialog>> DIALOGS = new WeakHashMap<>();

  /** Shows a dialog and remembers it, so that it can be closed with its activity. */
  static AlertDialog show(Activity activity, AlertDialog.Builder builder) {
    return show(activity, builder.create());
  }

  /** Shows a dialog and remembers it, so that it can be closed with its activity. */
  static AlertDialog show(Activity activity, AlertDialog dialog) {
    List<Dialog> open = DIALOGS.computeIfAbsent(activity, key -> new ArrayList<>());
    open.removeIf(each -> !each.isShowing());
    open.add(dialog);
    dialog.show();
    return dialog;
  }

  /**
   * Closes the dialogs of an activity that ends. A dialog that outlives its activity has lost its
   * window, and what it would do belongs to an activity that is gone.
   */
  static void closeDialogs(Activity activity) {
    List<Dialog> open = DIALOGS.remove(activity);
    if (open != null) {
      for (Dialog each : open) {
        if (each.isShowing()) {
          each.dismiss();
        }
      }
    }
  }

  static int dp(Context context, float dp) {
    return Math.round(dp * context.getResources().getDisplayMetrics().density);
  }

  static TextView text(Context context, CharSequence words, boolean isSmall) {
    TextView view = new TextView(context);
    view.setTextSize(isSmall ? 14 : 16);
    view.setTextColor(context.getColor(isSmall ? R.color.muted : R.color.text));
    view.setLineSpacing(0, 1.15f);
    view.setText(words);
    return view;
  }

  /** The line a part of a screen begins with: a screen reader can jump to it. */
  static TextView heading(Context context, CharSequence words) {
    TextView view = text(context, words, true);
    view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
    view.setAccessibilityHeading(true);
    return view;
  }

  /**
   * A sign in a circle. It has no words, so it is given some for who listens instead of looking.
   */
  static ImageButton round(Context context, int sign, CharSequence says) {
    ImageButton button = new ImageButton(context);
    button.setImageResource(sign);
    button.setImageTintList(ColorStateList.valueOf(context.getColor(R.color.accent)));
    button.setBackgroundResource(R.drawable.round_button);
    button.setScaleType(ImageView.ScaleType.CENTER);
    button.setContentDescription(says);
    button.setTooltipText(says);
    return button;
  }

  /** The one thing a screen is there for. */
  static Button filled(Context context, CharSequence words) {
    Button button = new Button(context);
    button.setText(words);
    button.setAllCaps(false);
    button.setTextSize(16);
    button.setTextColor(context.getColor(R.color.on_brand));
    button.setBackgroundResource(R.drawable.filled_button);
    button.setStateListAnimator(null);
    button.setMinHeight(dp(context, 52));
    button.setMinimumHeight(dp(context, 52));
    button.setPadding(dp(context, 24), 0, dp(context, 24), 0);
    return button;
  }

  /** Everything else that can be pressed: words in the app's colour, nothing around them. */
  static Button quiet(Context context, CharSequence words) {
    Button button = new Button(context);
    button.setText(words);
    button.setAllCaps(false);
    button.setTextSize(16);
    button.setTextColor(context.getColor(R.color.accent));
    button.setBackgroundResource(R.drawable.plain_button);
    button.setStateListAnimator(null);
    button.setMinHeight(dp(context, 48));
    button.setMinimumHeight(dp(context, 48));
    button.setMinWidth(dp(context, 48));
    button.setMinimumWidth(dp(context, 48));
    button.setPadding(dp(context, 16), 0, dp(context, 16), 0);
    return button;
  }

  /** A field with a line around it. */
  static EditText boxed(EditText field) {
    Context context = field.getContext();
    field.setBackgroundResource(R.drawable.input);
    field.setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12));
    field.setMinHeight(dp(context, 52));
    field.setMinimumHeight(dp(context, 52));
    field.setTextSize(16);
    return field;
  }

  /** A group on a ground of its own, with round corners. */
  static LinearLayout card(Context context) {
    LinearLayout card = column(context);
    card.setBackgroundResource(R.drawable.card);
    card.setPadding(dp(context, 16), dp(context, 8), dp(context, 16), dp(context, 8));
    return card;
  }

  static LinearLayout column(Context context) {
    LinearLayout column = new LinearLayout(context);
    column.setOrientation(LinearLayout.VERTICAL);
    return column;
  }

  /** A line of a form: what it is about at the start, what is set at the end. */
  static LinearLayout row(Context context, CharSequence label, View control) {
    LinearLayout row = new LinearLayout(context);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(dp(context, 52));
    TextView name = text(context, label, false);
    name.setLabelFor(control.getId());
    if (control instanceof Spinner) {
      // A list is as wide as its longest entry and would leave the label no room: the two share
      // the line in fixed parts, so that the values of all lines stand below each other.
      row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2));
      row.addView(
          control, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 3));
    } else {
      row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
      row.addView(
          control,
          new LinearLayout.LayoutParams(
              ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }
    return row;
  }

  /** A bar that fills with the app's colour, with round ends. */
  static ProgressBar progress(Context context) {
    float round = dp(context, 4);
    GradientDrawable track = new GradientDrawable();
    track.setColor(context.getColor(R.color.soft));
    track.setCornerRadius(round);
    GradientDrawable done = new GradientDrawable();
    done.setColor(context.getColor(R.color.brand));
    done.setCornerRadius(round);
    LayerDrawable both =
        new LayerDrawable(
            new Drawable[] {track, new ClipDrawable(done, Gravity.START, ClipDrawable.HORIZONTAL)});
    both.setId(0, android.R.id.background);
    both.setId(1, android.R.id.progress);
    ProgressBar bar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
    bar.setProgressDrawable(both);
    bar.setMax(100);
    return bar;
  }

  /**
   * Whether the screen is wider than high and low, as a phone that lies on its side: there is
   * little height then, and the screens spend it differently.
   */
  static boolean isFlat(Context context) {
    android.util.DisplayMetrics screen = context.getResources().getDisplayMetrics();
    return screen.widthPixels > screen.heightPixels && screen.heightPixels < dp(context, 520);
  }

  static LinearLayout.LayoutParams wide() {
    return new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
  }

  static LinearLayout.LayoutParams wide(Context context, int topDp) {
    LinearLayout.LayoutParams how = wide();
    how.topMargin = dp(context, topDp);
    return how;
  }

  /**
   * A screen that is read from top to bottom: it scrolls, keeps room to the sides and does not grow
   * wider than a page, so that it also reads well on a tablet.
   */
  static ScrollView page(LinearLayout column) {
    Context context = column.getContext();
    int edge = dp(context, 16);
    column.setPadding(edge, edge, edge, edge);
    int width = Math.min(context.getResources().getDisplayMetrics().widthPixels, dp(context, 640));
    FrameLayout centred = new FrameLayout(context);
    centred.addView(
        column,
        new FrameLayout.LayoutParams(
            width, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
    ScrollView scroll = new ScrollView(context);
    scroll.setFillViewport(true);
    scroll.addView(
        centred,
        new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    return scroll;
  }
}
