package com.digitalrcs.lcdpanel;

import android.graphics.*;
import android.util.Base64;
import java.io.*;
import org.json.*;

/** The Windows .lcdpanel schema, with fonts substituted by Android equivalents. */
public final class PanelProject {
  public int width = 96, height = 20, size = 16, speed = 6, tab, fit;
  public String text = "",
      foreground = "#65E4BA",
      background = "#000000",
      font = "monospace",
      playlist = "1,2,3";
  public boolean scroll = true, bold = true, pixelArt;
  public byte[] drawing, media;
  public String mediaExtension = ".png";
  public TextColors colors = new TextColors(0);

  public JSONObject json() throws Exception {
    JSONObject j = new JSONObject();
    j.put("Version", 1);
    j.put("Width", width);
    j.put("Height", height);
    j.put("Text", text);
    j.put("Font", font);
    j.put("Size", String.valueOf(size));
    j.put("Color", foreground);
    j.put("Background", background);
    j.put("Bold", bold);
    j.put("Scroll", scroll);
    j.put("Speed", speed);
    j.put("Tab", tab);
    j.put("Fit", fit);
    j.put("PixelArt", pixelArt);
    j.put("Playlist", playlist);
    j.put("Drawing", Base64.encodeToString(drawing, Base64.NO_WRAP));
    if (media != null) j.put("Media", Base64.encodeToString(media, Base64.NO_WRAP));
    j.put("MediaExtension", mediaExtension);
    j.put("CharacterColors", colorsJson(colors));
    return j;
  }

  public static PanelProject parse(JSONObject j) throws Exception {
    PanelProject p = new PanelProject();
    p.width = j.getInt("Width");
    p.height = j.getInt("Height");
    if (j.optInt("Version", 1) != 1
        || p.width < 1
        || p.width > 512
        || p.height < 1
        || p.height > 512) throw new IOException("Unsupported project dimensions or version");
    p.text = j.optString("Text", "");
    if (p.text.length() > 500) throw new IOException("Project text exceeds 500 characters");
    p.size = Integer.parseInt(j.optString("Size", "16"));
    p.speed = j.optInt("Speed", 6);
    if (p.size < 4 || p.size > 128 || p.speed < 1 || p.speed > 11)
      throw new IOException("Invalid project font size or speed");
    p.foreground = j.optString("Color", "#65E4BA");
    p.background = j.optString("Background", "#000000");
    color(p.foreground);
    color(p.background);
    p.bold = j.optBoolean("Bold", true);
    p.scroll = j.optBoolean("Scroll", true);
    p.fit = j.optInt("Fit", 0);
    p.tab = j.optInt("Tab", 0);
    if (p.fit < 0 || p.fit > 2) p.fit = 0;
    if (p.tab < 0 || p.tab > 2) p.tab = 0;
    p.font = j.optString("Font", "monospace");
    p.playlist = j.optString("Playlist", "1,2,3");
    p.pixelArt = j.optBoolean("PixelArt");
    p.drawing = Base64.decode(j.getString("Drawing"), Base64.DEFAULT);
    if (p.drawing.length != p.width * p.height * 3)
      throw new IOException("Project drawing dimensions do not match");
    if (j.has("Media") && !j.isNull("Media")) {
      p.media = Base64.decode(j.getString("Media"), Base64.DEFAULT);
      if (p.media.length < 1 || p.media.length > 30_000_000)
        throw new IOException("Project media exceeds 30 MB");
    }
    p.mediaExtension = j.optString("MediaExtension", ".png");
    if (!p.mediaExtension.toLowerCase(java.util.Locale.ROOT).matches("\\.(gif|png|jpg|jpeg|bmp)"))
      throw new IOException("Unsupported project image type");
    p.colors = colors(j.optJSONArray("CharacterColors"), p.text.length());
    return p;
  }

  public static JSONArray colorsJson(TextColors colors) throws Exception {
    JSONArray a = new JSONArray();
    for (int i = 0; i < colors.foreground.length; i++) {
      if (colors.foreground[i] == null && colors.background[i] == null) {
        a.put(JSONObject.NULL);
        continue;
      }
      JSONObject c = new JSONObject();
      if (colors.foreground[i] != null) c.put("Foreground", hex(colors.foreground[i]));
      if (colors.background[i] != null) c.put("Background", hex(colors.background[i]));
      a.put(c);
    }
    return a;
  }

  public static TextColors colors(JSONArray a, int length) throws Exception {
    TextColors c = new TextColors(length);
    if (a == null) return c;
    if (a.length() != length) throw new IOException("Character colors do not match project text");
    for (int i = 0; i < length; i++) {
      if (a.isNull(i)) continue;
      JSONObject v = a.getJSONObject(i);
      if (!v.isNull("Foreground") && v.has("Foreground"))
        c.foreground[i] = color(v.getString("Foreground"));
      if (!v.isNull("Background") && v.has("Background"))
        c.background[i] = color(v.getString("Background"));
    }
    return c;
  }

  private static int color(String c) {
    if (!c.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Invalid project color");
    return Color.parseColor(c);
  }

  private static String hex(int c) {
    return String.format(java.util.Locale.ROOT, "#%06X", c & 0xffffff);
  }

  public Bitmap drawingBitmap() {
    int[] pixels = new int[width * height];
    for (int i = 0; i < pixels.length; i++)
      pixels[i] =
          0xff000000
              | ((drawing[i * 3] & 255) << 16)
              | ((drawing[i * 3 + 1] & 255) << 8)
              | (drawing[i * 3 + 2] & 255);
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
  }
}
