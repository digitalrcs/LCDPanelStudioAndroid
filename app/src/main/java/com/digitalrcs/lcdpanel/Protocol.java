package com.digitalrcs.lcdpanel;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Independent port of LCD Panel Studio's observed wire format. All IDs are zero-based. */
public final class Protocol {
  private Protocol() {}

  public static int u16(byte[] b, int p) {
    return (b[p] & 255) | ((b[p + 1] & 255) << 8);
  }

  public static void put16(byte[] b, int p, int n) {
    if (n < 0 || n > 65535) throw new IllegalArgumentException("16-bit value out of range");
    b[p] = (byte) n;
    b[p + 1] = (byte) (n >> 8);
  }

  public static byte[] bytes(int... values) {
    byte[] b = new byte[values.length];
    for (int i = 0; i < b.length; i++) b[i] = (byte) values[i];
    return b;
  }

  public static byte[] join(byte[]... arrays) {
    ByteArrayOutputStream o = new ByteArrayOutputStream();
    for (byte[] a : arrays) o.write(a, 0, a.length);
    return o.toByteArray();
  }

  public static int checksum(byte[] b, int length) {
    int sum = 0;
    for (int i = 0; i < length; i++) sum += b[i] & 255;
    return sum & 65535;
  }

  public static byte[] frame(int seq, int cls, byte[] payload) {
    if (payload.length > 8000) throw new IllegalArgumentException("Command too large");
    byte[] b = new byte[payload.length + 12];
    b[0] = (byte) 0xaa;
    b[1] = 0x55;
    b[2] = b[3] = (byte) 255;
    put16(b, 4, b.length - 6);
    put16(b, 6, seq);
    b[8] = (byte) 0xc1;
    b[9] = (byte) cls;
    System.arraycopy(payload, 0, b, 10, payload.length);
    put16(b, b.length - 2, checksum(b, b.length - 2));
    return b;
  }

  public static byte[] tlv(int tag, int... values) {
    return tlv(tag, bytes(values));
  }

  public static byte[] tlv(int tag, byte[] data) {
    int n = data.length;
    if (n > 65535) throw new IllegalArgumentException("Field too large");
    return join(
        bytes(tag), n < 128 ? bytes(n) : n < 256 ? bytes(129, n) : bytes(130, n, n >> 8), data);
  }

  public static final class Field {
    public final int tag;
    public final byte[] value;

    Field(int t, byte[] v) {
      tag = t;
      value = v;
    }
  }

  public static List<Field> fields(byte[] b) {
    List<Field> out = new ArrayList<>();
    int p = 0;
    while (p < b.length) {
      if (p + 2 > b.length) throw new IllegalArgumentException("Truncated field");
      int tag = b[p++] & 255, n = b[p++] & 255;
      if (n == 129) {
        if (p >= b.length) throw new IllegalArgumentException("Truncated length");
        n = b[p++] & 255;
      } else if (n == 130) {
        if (p + 2 > b.length) throw new IllegalArgumentException("Truncated length");
        n = u16(b, p);
        p += 2;
      } else if (n > 130) throw new IllegalArgumentException("Invalid length marker");
      if (p + n > b.length) throw new IllegalArgumentException("Truncated value");
      out.add(new Field(tag, Arrays.copyOfRange(b, p, p + n)));
      p += n;
    }
    return out;
  }

  public static final class Decoder {
    private final byte[] buffer = new byte[8192];
    private int count;

    public void clear() {
      count = 0;
    }

    public int buffered() {
      return count;
    }

    private void discard(int n) {
      System.arraycopy(buffer, n, buffer, 0, count - n);
      count -= n;
    }

    public List<byte[]> feed(byte[] input) {
      List<byte[]> out = new ArrayList<>();
      for (byte b : input) {
        buffer[count++] = b;
        while (count >= 2) {
          if ((buffer[0] & 255) != 170 || buffer[1] != 85) {
            discard(1);
            continue;
          }
          if (count < 6) break;
          int n = u16(buffer, 4) + 6;
          if (n < 10 || n > 8192) {
            discard(1);
            continue;
          }
          if (count < n) break;
          if ((buffer[8] & 128) != 0 && (n < 12 || checksum(buffer, n - 2) != u16(buffer, n - 2))) {
            discard(1);
            continue;
          }
          out.add(Arrays.copyOf(buffer, n));
          discard(n);
        }
      }
      return out;
    }
  }

  public static byte[] raster(int width, int height, byte[] rgb) {
    if (width < 1 || width > 4096 || height < 1 || height > 512 || rgb.length != width * height * 3)
      throw new IllegalArgumentException("Invalid raster dimensions");
    LinkedHashMap<Integer, Integer> palette = new LinkedHashMap<>();
    for (int i = 0; i < rgb.length; i += 3) {
      int c = ((rgb[i] & 255) << 16) | ((rgb[i + 1] & 255) << 8) | (rgb[i + 2] & 255);
      if (!palette.containsKey(c)) palette.put(c, palette.size());
      if (palette.size() > 256) break;
    }
    int bits =
        palette.size() <= 2
            ? 1
            : palette.size() <= 4 ? 2 : palette.size() <= 16 ? 4 : palette.size() <= 256 ? 8 : 24;
    int stride = (width * bits + 7) / 8, palBytes = bits == 24 ? 0 : 3 * (1 << bits);
    byte[] out = new byte[15 + palBytes + stride * height];
    System.arraycopy("YSTP01".getBytes(StandardCharsets.US_ASCII), 0, out, 0, 6);
    put16(out, 6, width);
    put16(out, 8, height);
    put16(out, 10, 1);
    put16(out, 12, width);
    out[14] = (byte) bits;
    if (bits == 24) {
      System.arraycopy(rgb, 0, out, 15, rgb.length);
      return out;
    }
    for (Map.Entry<Integer, Integer> entry : palette.entrySet()) {
      int p = 15 + entry.getValue() * 3, c = entry.getKey();
      out[p] = (byte) (c >> 16);
      out[p + 1] = (byte) (c >> 8);
      out[p + 2] = (byte) c;
    }
    for (int y = 0; y < height; y++)
      for (int x = 0; x < width; x++) {
        int p = (y * width + x) * 3,
            c = ((rgb[p] & 255) << 16) | ((rgb[p + 1] & 255) << 8) | (rgb[p + 2] & 255);
        out[15 + palBytes + y * stride + x * bits / 8] |= (byte) (palette.get(c) << (x * bits % 8));
      }
    return out;
  }

  public static List<byte[]> program(
      byte[] resource, int width, int height, int slot, boolean temporary) {
    if (slot < 0
        || slot > 89
        || width < 1
        || width > 512
        || height < 1
        || height > 512
        || resource.length < 1
        || resource.length > 8_000_000)
      throw new IllegalArgumentException("Invalid program size or slot");
    int id = temporary ? 126 : slot, storage = temporary ? 0 : 1;
    byte[] region = new byte[9];
    put16(region, 4, width);
    put16(region, 6, height);
    List<byte[]> out = new ArrayList<>();
    out.add(
        join(
            tlv(8, 0, id),
            tlv(9, storage),
            tlv(12, id),
            temporary ? tlv(28, 0, 2, 3, 0) : tlv(28, 0, 0, 1, 0, 3, 0),
            tlv(13, 0),
            tlv(29, region)));
    out.add(
        join(
            tlv(9, storage),
            tlv(12, id),
            tlv(13, 0),
            tlv(14, 0),
            tlv(20, 1, 9, 3),
            tlv(17, 0, 1, 0, 10)));
    int count = (resource.length + 959) / 960;
    for (int i = 0; i < count; i++) {
      byte[] part = new byte[7];
      put16(part, 0, count);
      put16(part, 2, i);
      put16(part, 4, 960);
      out.add(
          join(
              tlv(9, storage),
              tlv(12, id),
              tlv(13, 0),
              tlv(14, 0),
              tlv(18, part),
              tlv(
                  19,
                  Arrays.copyOfRange(
                      resource, i * 960, Math.min(resource.length, (i + 1) * 960)))));
    }
    out.add(tlv(24, 2, id, 0, 0, 255, 255));
    return out;
  }

  public static byte[] clock(Calendar c) {
    byte[] b = new byte[9];
    put16(b, 0, c.get(Calendar.YEAR) - 2000);
    b[2] = (byte) (c.get(Calendar.MONTH) + 1);
    b[3] = (byte) c.get(Calendar.DAY_OF_MONTH);
    b[4] = (byte) c.get(Calendar.HOUR_OF_DAY);
    b[5] = (byte) c.get(Calendar.MINUTE);
    b[6] = (byte) c.get(Calendar.SECOND);
    put16(b, 7, c.get(Calendar.MILLISECOND));
    return tlv(5, b);
  }
}
