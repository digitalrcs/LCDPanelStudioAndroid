package com.digitalrcs.lcdpanel;

import static org.junit.Assert.*;

import java.io.*;
import java.util.*;
import org.junit.Test;

public class ProtocolTest {
  private static byte[] hex(String s) {
    byte[] b = new byte[s.length() / 2];
    for (int i = 0; i < b.length; i++)
      b[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
    return b;
  }

  private static final byte[] GOLDEN = hex("AA55FFFF08000100C1030A00D403");

  @Test
  public void queryMatchesWindowsVector() {
    assertArrayEquals(GOLDEN, Protocol.frame(1, 3, Protocol.tlv(10)));
  }

  @Test
  public void frameSequenceAndChecksumWrap() {
    byte[] f = Protocol.frame(65535, 2, new byte[8000]);
    assertEquals(65535, Protocol.u16(f, 6));
    assertEquals(Protocol.checksum(f, f.length - 2), Protocol.u16(f, f.length - 2));
    assertThrows(IllegalArgumentException.class, () -> Protocol.frame(1, 2, new byte[8001]));
  }

  @Test
  public void everyNotificationSplit() {
    for (int p = 0; p <= GOLDEN.length; p++) {
      Protocol.Decoder d = new Protocol.Decoder();
      List<byte[]> found = d.feed(Arrays.copyOfRange(GOLDEN, 0, p));
      found.addAll(d.feed(Arrays.copyOfRange(GOLDEN, p, GOLDEN.length)));
      assertEquals(1, found.size());
      assertArrayEquals(GOLDEN, found.get(0));
      assertEquals(0, d.buffered());
    }
  }

  @Test
  public void corruptedAndNoisyFramesRecover() {
    byte[] bad = GOLDEN.clone();
    bad[bad.length - 1] ^= 1;
    Protocol.Decoder d = new Protocol.Decoder();
    List<byte[]> out = new ArrayList<>();
    for (byte b : Protocol.join(Protocol.bytes(0, 170, 0, 85, 1), bad, GOLDEN, GOLDEN))
      out.addAll(d.feed(new byte[] {b}));
    assertEquals(2, out.size());
    assertArrayEquals(GOLDEN, out.get(0));
  }

  @Test
  public void invalidFrameLengthRecovers() {
    for (int n : new int[] {3, 65535}) {
      Protocol.Decoder d = new Protocol.Decoder();
      assertEquals(
          1, d.feed(Protocol.join(Protocol.bytes(170, 85, 0, 0, n, n >> 8), GOLDEN)).size());
    }
  }

  @Test
  public void boundedDecoderAndMinimumFrame() {
    Protocol.Decoder d = new Protocol.Decoder();
    d.feed(new byte[100_000]);
    assertTrue(d.buffered() < 6);
    assertEquals(1, d.feed(hex("AA55FFFF040001000182")).size());
    assertEquals(0, d.feed(hex("AA55FFFF040001008182")).size());
  }

  @Test
  public void tlvLengthBoundaries() {
    for (int n : new int[] {0, 1, 127, 128, 255, 256, 960, 65535}) {
      byte[] b = new byte[n];
      new Random(n).nextBytes(b);
      byte[] t = Protocol.tlv(19, b);
      assertArrayEquals(b, Protocol.fields(t).get(0).value);
      assertEquals(19, Protocol.fields(t).get(0).tag);
    }
    assertArrayEquals(hex("138180"), Arrays.copyOf(Protocol.tlv(19, new byte[128]), 3));
    assertArrayEquals(hex("13820001"), Arrays.copyOf(Protocol.tlv(19, new byte[256]), 4));
    assertThrows(IllegalArgumentException.class, () -> Protocol.tlv(1, new byte[65536]));
  }

  @Test
  public void malformedFieldsRejected() {
    for (byte[] b :
        new byte[][] {hex("0A"), hex("0A81"), hex("0A8200"), hex("0A0201"), hex("0A83")})
      assertThrows(IllegalArgumentException.class, () -> Protocol.fields(b));
  }

  @Test
  public void rasterPaletteAndRowsMatchWindows() {
    byte[] b = Protocol.raster(3, 2, hex("FF00000000FFFF00000000FFFF00000000FF"));
    assertEquals(1, b[14]);
    assertArrayEquals(hex("FF00000000FF"), Arrays.copyOfRange(b, 15, 21));
    assertEquals(2, b[21]);
    assertEquals(5, b[22]);
  }

  @Test
  public void paletteThresholdsAndRawRgb() {
    for (int colors : new int[] {1, 2, 3, 4, 5, 16, 17, 256, 257}) {
      byte[] rgb = new byte[colors * 3];
      for (int i = 0; i < colors; i++) {
        rgb[i * 3] = (byte) i;
        rgb[i * 3 + 1] = (byte) (i >> 8);
      }
      byte[] out = Protocol.raster(colors, 1, rgb);
      assertEquals(
          colors <= 2 ? 1 : colors <= 4 ? 2 : colors <= 16 ? 4 : colors <= 256 ? 8 : 24, out[14]);
      if (colors == 257) assertArrayEquals(rgb, Arrays.copyOfRange(out, 15, out.length));
    }
  }

  @Test
  public void uploadPartsReassembleExactly() {
    for (int length : new int[] {1, 959, 960, 961, 1920, 62736, 120123}) {
      byte[] resource = new byte[length];
      new Random(length).nextBytes(resource);
      List<byte[]> packets = Protocol.program(resource, 96, 20, 60, true);
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      int count = (length + 959) / 960;
      assertEquals(count + 3, packets.size());
      for (int n = 0; n < count; n++)
        for (Protocol.Field f : Protocol.fields(packets.get(n + 2))) {
          if (f.tag == 18) {
            assertEquals(count, Protocol.u16(f.value, 0));
            assertEquals(n, Protocol.u16(f.value, 2));
            assertEquals(960, Protocol.u16(f.value, 4));
          }
          if (f.tag == 19) out.write(f.value, 0, f.value.length);
        }
      assertArrayEquals(resource, out.toByteArray());
    }
  }

  @Test
  public void temporaryAndSavedDestinations() {
    for (boolean temporary : new boolean[] {true, false})
      for (int slot : new int[] {0, 60, 89}) {
        List<byte[]> p = Protocol.program(new byte[] {1}, 96, 20, slot, temporary);
        for (Protocol.Field f : Protocol.fields(p.get(0))) {
          if (f.tag == 12) assertEquals(temporary ? 126 : slot, f.value[0]);
          if (f.tag == 9) assertEquals(temporary ? 0 : 1, f.value[0]);
        }
        assertArrayEquals(
            Protocol.tlv(24, 2, temporary ? 126 : slot, 0, 0, 255, 255), p.get(p.size() - 1));
      }
  }

  @Test
  public void invalidProgramRejected() {
    assertThrows(
        IllegalArgumentException.class, () -> Protocol.program(new byte[0], 96, 20, 0, true));
    assertThrows(
        IllegalArgumentException.class,
        () -> Protocol.program(new byte[8_000_001], 96, 20, 0, true));
    assertThrows(
        IllegalArgumentException.class, () -> Protocol.program(new byte[] {1}, 96, 20, 90, false));
    assertThrows(
        IllegalArgumentException.class, () -> Protocol.program(new byte[] {1}, 0, 20, 0, false));
  }

  @Test
  public void clockUsesLocalCalendar() {
    Calendar c = new GregorianCalendar(2026, 10, 27, 13, 14, 15);
    c.set(Calendar.MILLISECOND, 789);
    assertArrayEquals(hex("05091A000B1B0D0E0F1503"), Protocol.clock(c));
  }
}
