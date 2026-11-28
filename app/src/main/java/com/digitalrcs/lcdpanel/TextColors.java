package com.digitalrcs.lcdpanel;

import java.text.BreakIterator;
import java.util.*;

/** UTF-16 style arrays, with selections expanded to grapheme boundaries. */
public final class TextColors {
  public final Integer[] foreground, background;

  public TextColors(int length) {
    foreground = new Integer[length];
    background = new Integer[length];
  }

  public TextColors copy() {
    TextColors c = new TextColors(foreground.length);
    System.arraycopy(foreground, 0, c.foreground, 0, foreground.length);
    System.arraycopy(background, 0, c.background, 0, background.length);
    return c;
  }

  public TextColors edit(int start, int removed, int inserted) {
    if (start < 0 || removed < 0 || inserted < 0 || start + removed > foreground.length)
      throw new IllegalArgumentException("Invalid text edit");
    TextColors c = new TextColors(foreground.length - removed + inserted);
    for (Integer[][] pair :
        new Integer[][][] {{foreground, c.foreground}, {background, c.background}}) {
      System.arraycopy(pair[0], 0, pair[1], 0, start);
      System.arraycopy(
          pair[0], start + removed, pair[1], start + inserted, foreground.length - start - removed);
    }
    return c;
  }

  public static int[] range(String text, int start, int end) {
    int length = text.length();
    start = Math.max(0, Math.min(length, start));
    end = Math.max(0, Math.min(length, end));
    if (start > end) {
      int swap = start;
      start = end;
      end = swap;
    }
    if (length == 0) return new int[] {0, 0};
    BreakIterator it = BreakIterator.getCharacterInstance(Locale.ROOT);
    it.setText(text);
    if (start == end) {
      if (start == length) start = it.preceding(length);
      else if (!it.isBoundary(start)) start = it.preceding(start);
      end = it.following(start);
    } else {
      if (!it.isBoundary(start)) start = it.preceding(start);
      if (!it.isBoundary(end)) end = it.following(end);
    }
    return new int[] {start, end};
  }

  public void apply(String text, int start, int end, Integer color, boolean backgrounds) {
    check(text);
    int[] r = range(text, start, end);
    Arrays.fill(backgrounds ? background : foreground, r[0], r[1], color);
  }

  public void reset(String text, int start, int end) {
    apply(text, start, end, null, false);
    apply(text, start, end, null, true);
  }

  public void rainbow(String text, int start, int end) {
    check(text);
    int[] r = range(text, start, end);
    int[] palette = {
      0xffff4545, 0xffffa43a, 0xffffe54f, 0xff65e4ba, 0xff43b6ff, 0xffbb82ff, 0xffff70cb
    };
    BreakIterator it = BreakIterator.getCharacterInstance(Locale.ROOT);
    it.setText(text);
    int index = 0;
    for (int p = r[0]; p < r[1]; ) {
      int next = it.following(p);
      Arrays.fill(foreground, p, next, palette[index++ % palette.length]);
      p = next;
    }
  }

  public void check(String text) {
    if (text.length() != foreground.length)
      throw new IllegalArgumentException("Text colors do not match message");
  }
}
