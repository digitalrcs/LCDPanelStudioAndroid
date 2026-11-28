package com.digitalrcs.lcdpanel;

import java.util.regex.*;

/** Ordering for published stable releases and our numbered preview channel. */
public final class ReleaseVersion implements Comparable<ReleaseVersion> {
  private static final Pattern PATTERN =
      Pattern.compile("^v?(\\d{1,6})\\.(\\d{1,6})\\.(\\d{1,6})(?:-preview\\.(\\d{1,6}))?$");
  private final int major, minor, patch, preview;

  private ReleaseVersion(Matcher m) {
    major = Integer.parseInt(m.group(1));
    minor = Integer.parseInt(m.group(2));
    patch = Integer.parseInt(m.group(3));
    preview = m.group(4) == null ? Integer.MAX_VALUE : Integer.parseInt(m.group(4));
  }

  public static ReleaseVersion parse(String tag) {
    Matcher m = PATTERN.matcher(tag);
    return m.matches() ? new ReleaseVersion(m) : null;
  }

  public boolean isPreview() {
    return preview != Integer.MAX_VALUE;
  }

  @Override
  public int compareTo(ReleaseVersion other) {
    int[] a = {major, minor, patch, preview},
        b = {other.major, other.minor, other.patch, other.preview};
    for (int i = 0; i < a.length; i++) {
      int c = Integer.compare(a[i], b[i]);
      if (c != 0) return c;
    }
    return 0;
  }
}
