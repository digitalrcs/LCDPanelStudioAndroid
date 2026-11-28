package com.digitalrcs.lcdpanel;

import java.util.*;

/** Bounded structural GIF reader; decoding remains Android's job. */
public final class GifInfo {
  public final int width, height;
  public final List<Integer> delays;

  private GifInfo(int w, int h, List<Integer> delays) {
    width = w;
    height = h;
    this.delays = delays;
  }

  public static GifInfo read(byte[] data) {
    if (data.length < 14
        || data.length > 8_000_000
        || !(new String(data, 0, 6, java.nio.charset.StandardCharsets.US_ASCII)
            .matches("GIF8[79]a")))
      throw new IllegalArgumentException("Invalid GIF header or size");
    int w = Protocol.u16(data, 6), h = Protocol.u16(data, 8);
    if (w < 1 || h < 1 || w > 4096 || h > 4096)
      throw new IllegalArgumentException("GIF dimensions exceed limits");
    int p = 13;
    if ((data[10] & 128) != 0) p += 3 * (1 << ((data[10] & 7) + 1));
    List<Integer> delays = new ArrayList<>();
    int delay = 100;
    while (p < data.length) {
      int tag = data[p++] & 255;
      if (tag == 59) {
        if (delays.isEmpty()) throw new IllegalArgumentException("GIF has no frames");
        return new GifInfo(w, h, delays);
      }
      if (tag == 33) {
        need(data, p, 1);
        int kind = data[p++] & 255;
        if (kind == 249) {
          need(data, p, 6);
          if (data[p] != 4 || data[p + 5] != 0)
            throw new IllegalArgumentException("Invalid GIF control block");
          int value = Protocol.u16(data, p + 2);
          delay = value == 0 ? 100 : Math.max(20, Math.min(60000, value * 10));
          p += 6;
        } else p = skip(data, p);
      } else if (tag == 44) {
        need(data, p, 9);
        int x = Protocol.u16(data, p),
            y = Protocol.u16(data, p + 2),
            fw = Protocol.u16(data, p + 4),
            fh = Protocol.u16(data, p + 6),
            flags = data[p + 8] & 255;
        p += 9;
        if (fw < 1 || fh < 1 || x + fw > w || y + fh > h)
          throw new IllegalArgumentException("Invalid GIF frame bounds");
        if ((flags & 128) != 0) p += 3 * (1 << ((flags & 7) + 1));
        need(data, p, 1);
        int codeSize = data[p++] & 255;
        if (codeSize < 2 || codeSize > 8)
          throw new IllegalArgumentException("Invalid GIF code size");
        p = skip(data, p);
        delays.add(delay);
        delay = 100;
        if (delays.size() > 400 || (long) w * h * delays.size() > 40_000_000)
          throw new IllegalArgumentException("GIF is too large; use up to 400 small frames");
      } else throw new IllegalArgumentException("Invalid GIF block");
    }
    throw new IllegalArgumentException("Incomplete GIF");
  }

  private static int skip(byte[] b, int p) {
    while (true) {
      need(b, p, 1);
      int n = b[p++] & 255;
      if (n == 0) return p;
      need(b, p, n);
      p += n;
    }
  }

  private static void need(byte[] b, int p, int n) {
    if (p < 0 || p + n > b.length) throw new IllegalArgumentException("Truncated GIF");
  }
}
