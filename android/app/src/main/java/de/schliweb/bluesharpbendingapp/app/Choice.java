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
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import de.schliweb.bluesharpbendingapp.R;
import java.util.function.IntConsumer;

/**
 * One of several, in the platform's drop-down list. The list reports every selection, also the one
 * the app itself makes when it shows what is stored; only what the user changes is passed on.
 */
final class Choice {

  final Spinner view;

  private final Context context;
  private final IntConsumer onChosen;
  private int chosen;

  Choice(Context context, IntConsumer onChosen) {
    this.context = context;
    this.onChosen = onChosen;
    view = new Spinner(context);
    view.setId(View.generateViewId());
    view.setMinimumHeight(Ui.dp(context, 48));
    view.setOnItemSelectedListener(
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(AdapterView<?> parent, View item, int position, long id) {
            if (position != chosen) {
              chosen = position;
              Choice.this.onChosen.accept(position);
            }
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {
            // Nothing to pass on.
          }
        });
  }

  /** Sets what there is to choose from. */
  void offer(String[] values) {
    ArrayAdapter<String> adapter =
        new ArrayAdapter<>(
            context,
            android.R.layout.simple_spinner_item,
            values == null ? new String[0] : values) {
          @Override
          public View getView(int position, View reused, ViewGroup parent) {
            // What is chosen stands at the end of the line, next to the arrow.
            View item = super.getView(position, reused, parent);
            if (item instanceof TextView text) {
              text.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
              text.setTextSize(16);
              text.setTextColor(context.getColor(R.color.text));
            }
            return item;
          }
        };
    adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    view.setAdapter(adapter);
    if (chosen < adapter.getCount()) {
      view.setSelection(chosen, false);
    }
  }

  /** Shows what is chosen, without passing it on. */
  void choose(int index) {
    chosen = index;
    if (view.getAdapter() != null && index >= 0 && index < view.getAdapter().getCount()) {
      view.setSelection(index, false);
    }
  }

  int chosen() {
    return chosen;
  }

  int count() {
    return view.getAdapter() == null ? 0 : view.getAdapter().getCount();
  }
}
