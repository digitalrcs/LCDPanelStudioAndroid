package com.digitalrcs.lcdpanel;

import static org.junit.Assert.*;

import org.junit.Test;

public class ReleaseVersionTest {
  @Test
  public void numericOrderingAndStablePromotion() {
    assertTrue(ReleaseVersion.parse("v0.10.0").compareTo(ReleaseVersion.parse("0.9.99")) > 0);
    assertTrue(
        ReleaseVersion.parse("0.2.0").compareTo(ReleaseVersion.parse("0.2.0-preview.99")) > 0);
    assertTrue(
        ReleaseVersion.parse("0.2.0-preview.10").compareTo(ReleaseVersion.parse("0.2.0-preview.2"))
            > 0);
    assertEquals(0, ReleaseVersion.parse("v1.2.3").compareTo(ReleaseVersion.parse("1.2.3")));
  }

  @Test
  public void rejectsNonAppTagsAndMalformedVersions() {
    for (String s :
        new String[] {
          "artwork-v1",
          "v1.2",
          "latest",
          "1.2.3-beta",
          "1.2.3-preview.x",
          "1.2.3.4",
          "1.2.3/evil",
          "9999999999.0.0"
        }) assertNull(s, ReleaseVersion.parse(s));
  }
}
