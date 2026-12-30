package de.schliweb.bluesharpbendingapp.view.android;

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

import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentActivity;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.view.HarpViewNoteElement;
import lombok.Setter;

/**
 * Represents a UI element that handles displaying and updating specific note-related information
 * within an Android application. This class is implemented to manage visual updates for a note's
 * display, including modifying its background and text appearance to reflect cent adjustments.
 *
 * <p>This class provides methods to clear visual indications of adjustments or update the note's
 * display based on cent values in a musical context. It ensures that all visual changes occur on
 * the UI thread to properly modify UI components.
 *
 * <p>Implements the {@code HarpViewNoteElement} interface.
 */
public class TrainingViewNoteElementAndroid implements HarpViewNoteElement {

  /**
   * A TextView used to display the current musical note and its associated pitch offset (cents).
   * This TextView is formatted dynamically to display the note in bold and larger font size, along
   * with the pitch offset in a distinct monospace style and adjusted size. It is intended to
   * represent pitch accuracy feedback during training sessions.
   */
  private final TextView noteTextView;

  /**
   * Holds a reference to the associated FragmentActivity. This variable is initialized in the
   * constructor of the containing class by retrieving the context of a provided TextView and
   * casting it to a FragmentActivity. Used to manage and interact with the activity context where
   * the containing class operates.
   */
  private final FragmentActivity activity;

  /**
   * Represents the name of the note displayed within the associated TextView.
   *
   * <p>This variable stores the textual representation of the note, which may be used for display
   * and formatting purposes. It is expected to be dynamically updated based on the application's
   * context and the current musical note being processed.
   */
  @Setter private volatile String noteName;

  /**
   * Constructor for the TrainingViewNoteElementAndroid class. This initializes the noteTextView and
   * the associated activity context.
   *
   * @param textView The TextView instance used to display the note element.
   */
  private TrainingViewNoteElementAndroid(TextView textView) {
    this.noteTextView = textView;
    this.activity = (FragmentActivity) textView.getContext();
  }

  /**
   * Returns the element that belongs to the given {@code TextView}, creating it on first use.
   *
   * <p>The element is kept as a tag of the view, so it lives exactly as long as the view. A static
   * registry kept the views of every destroyed fragment, and through them the activity, alive.
   *
   * @param textView the training note view
   * @return the element of that view
   */
  @NonNull
  public static TrainingViewNoteElementAndroid getInstance(@NonNull TextView textView) {
    Object tag = textView.getTag(R.id.note_element_tag);
    if (tag instanceof TrainingViewNoteElementAndroid element) {
      return element;
    }
    TrainingViewNoteElementAndroid element = new TrainingViewNoteElementAndroid(textView);
    textView.setTag(R.id.note_element_tag, element);
    return element;
  }

  @Override
  public void clear() {
    // Execute on UI thread since we're modifying UI elements
    activity.runOnUiThread(
        () -> {
          TextViewUtils.clearTextViewLine(noteTextView);
          TextViewUtils.updateTextViewCent(noteTextView, noteName, 0);
        });
  }

  @Override
  public void update(double cents) {
    activity.runOnUiThread(
        () -> {
          TextViewUtils.updateEnlargedTextViewLine(noteTextView, cents);
          TextViewUtils.updateTextViewCent(noteTextView, noteName, cents);
        });
  }
}
