package com.digitalrcs.lcdpanel;

import static org.junit.Assert.*;

import org.junit.Test;

public class TextColorsTest {
  @Test
  public void emptyAndEndCaret() {
    TextColors empty = new TextColors(0);
    empty.apply("", 0, 0, 1, false);
    assertEquals(0, empty.foreground.length);
    TextColors c = new TextColors(2);
    c.apply("ab", 2, 2, 7, false);
    assertNull(c.foreground[0]);
    assertEquals(Integer.valueOf(7), c.foreground[1]);
  }

  @Test
  public void surrogateSelectionExpands() {
    String text = "a👍";
    TextColors c = new TextColors(text.length());
    c.apply(text, 1, 2, 9, false);
    assertNull(c.foreground[0]);
    assertEquals(Integer.valueOf(9), c.foreground[1]);
    assertEquals(c.foreground[1], c.foreground[2]);
    assertArrayEquals(new int[] {1, 3}, TextColors.range(text, 2, 2));
  }

  @Test
  public void foregroundPreservesBackgroundAndResetClearsBoth() {
    TextColors c = new TextColors(2);
    c.apply("ab", 0, 2, 3, true);
    c.apply("ab", 0, 1, 7, false);
    assertEquals(Integer.valueOf(3), c.background[0]);
    c.reset("ab", 0, 1);
    assertNull(c.foreground[0]);
    assertNull(c.background[0]);
    assertEquals(Integer.valueOf(3), c.background[1]);
  }

  @Test
  public void insertionAndReplacementKeepOnlyUnchangedStyles() {
    TextColors c = new TextColors(3);
    c.apply("abc", 0, 3, 7, false);
    TextColors inserted = c.edit(1, 0, 2);
    assertEquals(5, inserted.foreground.length);
    assertNull(inserted.foreground[1]);
    assertNull(inserted.foreground[2]);
    assertEquals(Integer.valueOf(7), inserted.foreground[3]);
    TextColors replaced = c.edit(1, 1, 1);
    assertNull(replaced.foreground[1]);
    assertEquals(Integer.valueOf(7), replaced.foreground[2]);
    TextColors deleted = c.edit(0, 3, 0);
    assertEquals(0, deleted.foreground.length);
  }

  @Test
  public void rainbowUsesWholeClustersAndPreservesBackground() {
    String text = "a👍b";
    TextColors c = new TextColors(text.length());
    c.apply(text, 0, text.length(), 4, true);
    c.rainbow(text, 0, text.length());
    assertEquals(c.foreground[1], c.foreground[2]);
    assertNotEquals(c.foreground[0], c.foreground[1]);
    assertNotEquals(c.foreground[2], c.foreground[3]);
    assertEquals(Integer.valueOf(4), c.background[2]);
  }
}
