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

import java.util.function.IntConsumer;
import javafx.scene.control.ComboBox;

/**
 * One of several, chosen from a list that drops down. It tells only what the user chooses: what the
 * app itself puts into it, when a screen is filled, is no choice.
 */
final class Choice {

  final ComboBox<String> view = new ComboBox<>();
  private boolean isFilling;

  /**
   * Creates a choice.
   *
   * @param id the name to find it by
   * @param onChosen is given the place of what the user has chosen
   */
  Choice(String id, IntConsumer onChosen) {
    view.setId(id);
    view.getStyleClass().add("choice");
    view.setVisibleRowCount(12);
    view.getSelectionModel()
        .selectedIndexProperty()
        .addListener(
            (property, before, now) -> {
              if (!isFilling && now.intValue() >= 0) {
                onChosen.accept(now.intValue());
              }
            });
  }

  /** Sets what there is to choose from, and keeps what was chosen where it still fits. */
  void offer(String[] values) {
    isFilling = true;
    try {
      int chosen = view.getSelectionModel().getSelectedIndex();
      view.getItems().setAll(values == null ? new String[0] : values);
      if (chosen >= 0 && chosen < view.getItems().size()) {
        view.getSelectionModel().select(chosen);
      }
    } finally {
      isFilling = false;
    }
  }

  /** Shows what is chosen, without telling anyone. */
  void choose(int index) {
    isFilling = true;
    try {
      if (index >= 0 && index < view.getItems().size()) {
        view.getSelectionModel().select(index);
      }
    } finally {
      isFilling = false;
    }
  }

  /** The place of what is chosen; -1 if nothing is. */
  int chosen() {
    return view.getSelectionModel().getSelectedIndex();
  }

  /** Chooses as the user would; for tests. */
  void chooseAsUser(int index) {
    view.getSelectionModel().select(index);
  }
}
