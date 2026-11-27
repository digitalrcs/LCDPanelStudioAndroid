package com.digitalrcs.lcdpanel;

import android.graphics.*;
import java.io.*;
import java.util.*;

public final class Artwork {
  public final int width, height;
  public final byte[] resource;
  public final Bitmap preview;

  public Artwork(int w, int h, byte[] resource, Bitmap preview) {
    width = w;
    height = h;
    this.resource = resource;
    this.preview = preview;
  }

  public static byte[] read(InputStream in, int limit) throws IOException {
    if (in == null) throw new IOException("Cannot open file");
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buffer = new byte[8192];
    int n;
    while ((n = in.read(buffer)) != -1) {
      if (out.size() + n > limit)
        throw new IOException("File is too large (maximum " + limit / 1_000_000 + " MB)");
      out.write(buffer, 0, n);
    }
    return out.toByteArray();
  }

  public static byte[] rgb(Bitmap bitmap) {
    int[] pixels = new int[bitmap.getWidth() * bitmap.getHeight()];
    bitmap.getPixels(pixels, 0, bitmap.getWidth(), 0, 0, bitmap.getWidth(), bitmap.getHeight());
    byte[] b = new byte[pixels.length * 3];
    for (int i = 0; i < pixels.length; i++) {
      b[i * 3] = (byte) (pixels[i] >> 16);
      b[i * 3 + 1] = (byte) (pixels[i] >> 8);
      b[i * 3 + 2] = (byte) pixels[i];
    }
    return b;
  }

  public static Artwork still(Bitmap bitmap) {
    return new Artwork(
        bitmap.getWidth(),
        bitmap.getHeight(),
        Protocol.raster(bitmap.getWidth(), bitmap.getHeight(), rgb(bitmap)),
        bitmap);
  }

  public static Artwork text(
      String text, int size, int color, int background, boolean scroll, int speed, int w, int h) {
    if (text.length() > 500) throw new IllegalArgumentException("Keep messages to 500 characters");
    Paint p = new Paint();
    p.setAntiAlias(false);
    p.setTypeface(Typeface.create("monospace", Typeface.BOLD));
    p.setTextSize(size);
    p.setColor(color);
    int tw = (int) Math.ceil(p.measureText(text));
    if (tw > 3000)
      throw new IllegalArgumentException("Message is too wide; shorten it or reduce the font size");
    Paint.FontMetrics fm = p.getFontMetrics();
    float baseline = (h - fm.bottom - fm.top) / 2;
    Bitmap preview = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    Canvas pc = new Canvas(preview);
    pc.drawColor(background);
    pc.drawText(text, Math.max(0, (w - tw) / 2f), baseline, p);
    if (!scroll) return still(preview);
    int step = Math.max(1, (tw + w + 349) / 350);
    int count = (tw + w) / step + 1;
    if ((long) w * h * count > 6_000_000)
      throw new IllegalArgumentException("Animation too large for this panel; shorten the message");
    ArrayList<byte[]> frames = new ArrayList<>();
    Bitmap frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(frame);
    for (int i = 0; i < count; i++) {
      if (Thread.currentThread().isInterrupted())
        throw new java.util.concurrent.CancellationException();
      c.drawColor(background);
      c.drawText(text, w - i * step, baseline, p);
      frames.add(rgb(frame));
    }
    frame.recycle();
    return new Artwork(
        w, h, GifEncoder.encode(w, h, frames, Math.max(30, 140 - speed * 10)), preview);
  }

  public static Artwork image(byte[] data, int w, int h, int fit) {
    if (data.length >= 10 && data[0] == 'G' && data[1] == 'I' && data[2] == 'F') {
      int gw = Protocol.u16(data, 6), gh = Protocol.u16(data, 8);
      if (gw != w || gh != h)
        throw new IllegalArgumentException(
            "Use a GIF sized "
                + w
                + " × "
                + h
                + " pixels. Resize it before importing to preserve its animation timing.");
      if (data.length > 8_000_000) throw new IllegalArgumentException("GIF exceeds 8 MB");
      Movie movie = Movie.decodeByteArray(data, 0, data.length);
      if (movie == null) throw new IllegalArgumentException("Cannot decode this GIF");
      Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
      Canvas canvas = new Canvas(b);
      canvas.drawColor(Color.BLACK);
      movie.setTime(0);
      movie.draw(canvas, 0, 0);
      return new Artwork(w, h, data, b);
    }
    BitmapFactory.Options options = new BitmapFactory.Options();
    options.inJustDecodeBounds = true;
    BitmapFactory.decodeByteArray(data, 0, data.length, options);
    if (options.outWidth < 1
        || options.outHeight < 1
        || (long) options.outWidth * options.outHeight > 40_000_000)
      throw new IllegalArgumentException("Choose a PNG or JPEG below 40 megapixels");
    options.inJustDecodeBounds = false;
    options.inSampleSize = 1;
    while (options.outWidth / options.inSampleSize > Math.max(w * 2, 1024)
        || options.outHeight / options.inSampleSize > Math.max(h * 2, 1024))
      options.inSampleSize *= 2;
    Bitmap source = BitmapFactory.decodeByteArray(data, 0, data.length, options);
    if (source == null) throw new IllegalArgumentException("Cannot decode this image");
    Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    c.drawColor(Color.BLACK);
    float scale =
        fit == 1
            ? Math.max((float) w / source.getWidth(), (float) h / source.getHeight())
            : Math.min((float) w / source.getWidth(), (float) h / source.getHeight());
    float dw = fit == 2 ? w : source.getWidth() * scale,
        dh = fit == 2 ? h : source.getHeight() * scale;
    c.drawBitmap(
        source,
        null,
        new RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2),
        new Paint(Paint.FILTER_BITMAP_FLAG));
    source.recycle();
    return still(b);
  }
}
