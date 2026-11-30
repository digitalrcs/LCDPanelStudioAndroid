package com.digitalrcs.lcdpanel;

import static org.junit.Assert.*;

import android.graphics.Color;
import android.view.*;
import android.widget.*;
import androidx.test.core.app.ActivityScenario;
import org.junit.Test;

public class LetterColorDialogTest {
  @Test
  public void selectionAndCancelLeaveOriginalUnchanged() {
    try (ActivityScenario<MainActivity> scene = ActivityScenario.launch(MainActivity.class)) {
      scene.onActivity(
          a -> {
            TextColors original = new TextColors(5);
            LetterColorDialog d =
                new LetterColorDialog(
                    a,
                    "Hello",
                    original,
                    2,
                    5,
                    Color.WHITE,
                    Color.BLACK,
                    c -> fail("Cancel must not commit"));
            d.open(a);
            View root = d.getWindow().getDecorView();
            assertTrue(
                (d.getWindow().getAttributes().flags
                        & WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
                    != 0);
            assertFalse(hasEditor(root));
            click(root, "Red");
            assertNull(d.draft.foreground[0]);
            assertEquals(Integer.valueOf(0xffff4545), d.draft.foreground[2]);
            // Closing the parent cancels its draft regardless of modified selection.
            d.cancel();
            for (Integer color : original.foreground) assertNull(color);
          });
    }
  }

  @Test
  public void paginatedSelectionCommitsOnlyChosenLetter() {
    try (ActivityScenario<MainActivity> scene = ActivityScenario.launch(MainActivity.class)) {
      scene.onActivity(
          a -> {
            String text = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ01234567";
            TextColors[] result = {null};
            LetterColorDialog d =
                new LetterColorDialog(
                    a,
                    text,
                    new TextColors(text.length()),
                    0,
                    0,
                    Color.WHITE,
                    Color.BLACK,
                    c -> result[0] = c);
            d.open(a);
            View root = d.getWindow().getDecorView();
            click(root, "Clear selection");
            click(root, "Next");
            click(root, "E");
            click(root, "Color letter backgrounds");
            click(root, "Blue");
            click(root, "Apply colors");
            assertNotNull(result[0]);
            for (int i = 0; i < text.length(); i++) {
              assertNull(result[0].foreground[i]);
              assertEquals(i == 30 ? Integer.valueOf(0xff43b6ff) : null, result[0].background[i]);
            }
          });
    }
  }

  @Test
  public void unicodeRainbowAndResetKeepGraphemesTogether() {
    try (ActivityScenario<MainActivity> scene = ActivityScenario.launch(MainActivity.class)) {
      scene.onActivity(
          a -> {
            String text = "A\uD83D\uDE00e\u0301";
            TextColors[] result = {null};
            LetterColorDialog d =
                new LetterColorDialog(
                    a,
                    text,
                    new TextColors(text.length()),
                    0,
                    0,
                    Color.WHITE,
                    Color.BLACK,
                    c -> result[0] = c);
            d.open(a);
            View root = d.getWindow().getDecorView();
            click(root, "Rainbow");
            assertEquals(d.draft.foreground[1], d.draft.foreground[2]);
            assertEquals(d.draft.foreground[3], d.draft.foreground[4]);
            assertNotEquals(d.draft.foreground[0], d.draft.foreground[1]);
            click(root, "Color letter backgrounds");
            click(root, "Yellow");
            click(root, "Reset colors");
            click(root, "Apply colors");
            for (int i = 0; i < text.length(); i++) {
              assertNull(result[0].foreground[i]);
              assertNull(result[0].background[i]);
            }
          });
    }
  }

  private static boolean hasEditor(View v) {
    if (v instanceof EditText) return true;
    if (v instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++)
        if (hasEditor(((ViewGroup) v).getChildAt(i))) return true;
    return false;
  }

  private static TextView find(View v, String text) {
    if (v instanceof TextView && ((TextView) v).getText().toString().equals(text))
      return (TextView) v;
    if (v instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
        TextView found = find(((ViewGroup) v).getChildAt(i), text);
        if (found != null) return found;
      }
    return null;
  }

  private static void click(View root, String text) {
    TextView v = find(root, text);
    assertNotNull(text, v);
    v.performClick();
  }
}
