package com.digitalrcs.lcdpanel;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;

/** Independent GIF writer: RGB332 palette and bounded nine-bit LZW dictionaries. */
public final class GifEncoder {
  private GifEncoder() {}

  public static byte[] encode(int w, int h, List<byte[]> frames, int delayMs) {
    return encode(w, h, frames, java.util.Collections.nCopies(frames.size(), delayMs));
  }

  public static byte[] encode(int w, int h, List<byte[]> frames, List<Integer> delays) {
    if (delays.size() != frames.size()
        || delays.stream().anyMatch(d -> d == null || d < 20 || d > 60000))
      throw new IllegalArgumentException("Invalid animation delays");
    if (w < 1
        || w > 512
        || h < 1
        || h > 512
        || frames.isEmpty()
        || frames.size() > 400
        || (long) w * h * frames.size() > 6_000_000)
      throw new IllegalArgumentException("Animation too large; shorten the message");
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    LinkedHashMap<Integer, Integer> palette = new LinkedHashMap<>();
    for (byte[] frame : frames) {
      if (frame.length != w * h * 3) throw new IllegalArgumentException("Frame dimensions differ");
      for (int p = 0; p < frame.length; p += 3) {
        int color = rgb(frame, p);
        if (!palette.containsKey(color)) palette.put(color, palette.size());
        if (palette.size() > 256) break;
      }
      if (palette.size() > 256) break;
    }
    boolean exact = palette.size() <= 256;
    write(out, "GIF89a".getBytes(StandardCharsets.US_ASCII));
    word(out, w);
    word(out, h);
    write(out, Protocol.bytes(247, 0, 0));
    if (exact) {
      for (int color : palette.keySet()) {
        out.write(color >> 16 & 255);
        out.write(color >> 8 & 255);
        out.write(color & 255);
      }
      for (int c = palette.size(); c < 256; c++) write(out, new byte[3]);
    } else
      for (int c = 0; c < 256; c++) {
        out.write(((c >> 5) & 7) * 255 / 7);
        out.write(((c >> 2) & 7) * 255 / 7);
        out.write((c & 3) * 255 / 3);
      }
    write(out, Protocol.bytes(33, 255, 11));
    write(out, "NETSCAPE2.0".getBytes(StandardCharsets.US_ASCII));
    write(out, Protocol.bytes(3, 1, 0, 0, 0));
    int frameIndex = 0;
    for (byte[] rgb : frames) {
      if (Thread.currentThread().isInterrupted())
        throw new java.util.concurrent.CancellationException();
      if (rgb.length != w * h * 3) throw new IllegalArgumentException("Frame dimensions differ");
      write(out, Protocol.bytes(33, 249, 4, 0));
      word(out, delays.get(frameIndex++) / 10);
      write(out, Protocol.bytes(0, 0, 44));
      word(out, 0);
      word(out, 0);
      word(out, w);
      word(out, h);
      write(out, Protocol.bytes(0, 8));
      Bits bits = new Bits();
      bits.code(256);
      HashMap<Integer, Integer> dictionary = new HashMap<>();
      int next = 258;
      int prefix = exact ? palette.get(rgb(rgb, 0)) : index(rgb, 0);
      for (int p = 3; p < rgb.length; p += 3) {
        int pixel = exact ? palette.get(rgb(rgb, p)) : index(rgb, p);
        int key = (prefix << 8) | pixel;
        Integer match = dictionary.get(key);
        if (match != null) {
          prefix = match;
        } else {
          bits.code(prefix);
          // Reset before code-width growth; small dictionaries compress panel text well.
          if (next < 500) dictionary.put(key, next++);
          else {
            bits.code(256);
            dictionary.clear();
            next = 258;
          }
          prefix = pixel;
        }
      }
      bits.code(prefix);
      bits.code(257);
      byte[] data = bits.finish();
      for (int p = 0; p < data.length; p += 255) {
        int n = Math.min(255, data.length - p);
        out.write(n);
        out.write(data, p, n);
      }
      out.write(0);
    }
    out.write(59);
    return out.toByteArray();
  }

  private static int index(byte[] rgb, int p) {
    return (rgb[p] & 224) | ((rgb[p + 1] & 224) >> 3) | ((rgb[p + 2] & 192) >> 6);
  }

  private static int rgb(byte[] data, int p) {
    return (data[p] & 255) << 16 | (data[p + 1] & 255) << 8 | (data[p + 2] & 255);
  }

  private static void word(ByteArrayOutputStream o, int v) {
    o.write(v & 255);
    o.write(v >> 8);
  }

  private static void write(ByteArrayOutputStream o, byte[] b) {
    o.write(b, 0, b.length);
  }

  private static final class Bits {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    int value, count;

    void code(int n) {
      value |= n << count;
      count += 9;
      while (count >= 8) {
        out.write(value & 255);
        value >>>= 8;
        count -= 8;
      }
    }

    byte[] finish() {
      if (count > 0) out.write(value & 255);
      return out.toByteArray();
    }
  }
}
