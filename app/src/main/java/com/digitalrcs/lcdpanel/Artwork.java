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
    return text(text, size, color, background, scroll, speed, w, h, new TextColors(text.length()));
  }

  public static Artwork text(
      String text,
      int size,
      int color,
      int background,
      boolean scroll,
      int speed,
      int w,
      int h,
      TextColors styles) {
    return text(text, size, color, background, scroll, speed, w, h, styles, "monospace", true);
  }

  public static Artwork text(
      String text,
      int size,
      int color,
      int background,
      boolean scroll,
      int speed,
      int w,
      int h,
      TextColors styles,
      String font,
      boolean bold) {
    styles.check(text);
    if (text.length() > 500) throw new IllegalArgumentException("Keep messages to 500 characters");
    Paint p = new Paint();
    p.setAntiAlias(false);
    p.setTypeface(Typeface.create(font, bold ? Typeface.BOLD : Typeface.NORMAL));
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
    drawText(pc, text, Math.max(0, (w - tw) / 2f), baseline, p, styles, color, background);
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
      drawText(c, text, w - i * step, baseline, p, styles, color, background);
      frames.add(rgb(frame));
    }
    frame.recycle();
    return new Artwork(
        w, h, GifEncoder.encode(w, h, frames, Math.max(30, 140 - speed * 10)), preview);
  }

  private static void drawText(
      Canvas canvas,
      String text,
      float x,
      float baseline,
      Paint paint,
      TextColors styles,
      int foreground,
      int background) {
    java.text.BreakIterator it = java.text.BreakIterator.getCharacterInstance(Locale.ROOT);
    it.setText(text);
    Paint.FontMetrics metrics = paint.getFontMetrics();
    for (int start = it.first(), end = it.next();
        end != java.text.BreakIterator.DONE;
        start = end, end = it.next()) {
      float advance = paint.measureText(text, start, end);
      if (styles.background[start] != null) {
        paint.setColor(styles.background[start]);
        canvas.drawRect(x, baseline + metrics.top, x + advance, baseline + metrics.bottom, paint);
      }
      paint.setColor(styles.foreground[start] == null ? foreground : styles.foreground[start]);
      canvas.drawText(text, start, end, x, baseline, paint);
      x += advance;
    }
  }

  public static Artwork image(byte[] data, int w, int h, int fit) {
    if (data.length >= 10 && data[0] == 'G' && data[1] == 'I' && data[2] == 'F') {
      GifInfo info = GifInfo.read(data);
      int gw = info.width, gh = info.height;
      Movie movie = Movie.decodeByteArray(data, 0, data.length);
      if (movie == null) throw new IllegalArgumentException("Cannot decode this GIF");
      Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
      Canvas canvas = new Canvas(b);
      canvas.drawColor(Color.BLACK);
      movie.setTime(0);
      drawMovie(canvas, movie, w, h, fit);
      if (gw == w && gh == h) return new Artwork(w, h, data, b);
      if ((long) w * h * info.delays.size() > 6_000_000)
        throw new IllegalArgumentException("Resized animation is too large");
      List<byte[]> frames = new ArrayList<>();
      int elapsed = 0;
      Bitmap frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
      Canvas fc = new Canvas(frame);
      for (int delay : info.delays) {
        if (Thread.currentThread().isInterrupted())
          throw new java.util.concurrent.CancellationException();
        fc.drawColor(Color.BLACK);
        movie.setTime(Math.min(Math.max(0, movie.duration() - 1), elapsed + 1));
        drawMovie(fc, movie, w, h, fit);
        frames.add(rgb(frame));
        elapsed += delay;
      }
      frame.recycle();
      return new Artwork(w, h, GifEncoder.encode(w, h, frames, info.delays), b);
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

  private static void drawMovie(Canvas canvas, Movie movie, int w, int h, int fit) {
    float scale =
        fit == 1
            ? Math.max((float) w / movie.width(), (float) h / movie.height())
            : Math.min((float) w / movie.width(), (float) h / movie.height());
    float dw = fit == 2 ? w : movie.width() * scale, dh = fit == 2 ? h : movie.height() * scale;
    int save = canvas.save();
    canvas.translate((w - dw) / 2, (h - dh) / 2);
    canvas.scale(dw / movie.width(), dh / movie.height());
    movie.draw(canvas, 0, 0);
    canvas.restoreToCount(save);
  }

  static Bitmap fitBitmap(Bitmap source, int w, int h, int fit) {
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
    return b;
  }

  public static Artwork video(
      android.content.Context context, android.net.Uri uri, int w, int h, int fit)
      throws Exception {
    android.media.MediaMetadataRetriever reader = new android.media.MediaMetadataRetriever();
    try {
      reader.setDataSource(context, uri);
      String duration =
          reader.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
      long ms = duration == null ? 0 : Long.parseLong(duration);
      if (ms < 1 || ms > 15000)
        throw new IllegalArgumentException("Choose a video no longer than 15 seconds");
      int count = (int) ((ms + 99) / 100);
      if ((long) w * h * count > 6_000_000)
        throw new IllegalArgumentException(
            "Video is too large at this panel size; shorten the clip");
      List<byte[]> frames = new ArrayList<>();
      Bitmap preview = null;
      for (int i = 0; i < count; i++) {
        ReleaseDownloads.cancelled();
        Bitmap source =
            android.os.Build.VERSION.SDK_INT >= 27
                ? reader.getScaledFrameAtTime(
                    i * 100000L,
                    android.media.MediaMetadataRetriever.OPTION_CLOSEST,
                    Math.max(w, 512),
                    Math.max(h, 512))
                : reader.getFrameAtTime(
                    i * 100000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST);
        if (source == null) throw new IOException("Android could not decode this video frame");
        Bitmap b = fitBitmap(source, w, h, fit);
        source.recycle();
        frames.add(rgb(b));
        if (preview == null) preview = b;
        else b.recycle();
      }
      return new Artwork(w, h, GifEncoder.encode(w, h, frames, 100), preview);
    } finally {
      reader.release();
    }
  }
}
