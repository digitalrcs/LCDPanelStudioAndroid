package com.digitalrcs.lcdpanel;

import static org.junit.Assert.*;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import androidx.test.core.app.ActivityScenario;
import java.util.Arrays;
import org.junit.Test;

@SuppressWarnings("deprecation")
public class StudioTest {
  @Test
  public void testGridDoesNotDimPreviewOnRedraw() {
    androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        .runOnMainSync(
            () -> {
              PixelView view =
                  new PixelView(
                      androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                          .getTargetContext());
              Bitmap source = Bitmap.createBitmap(96, 20, Bitmap.Config.ARGB_8888);
              source.eraseColor(Color.RED);
              view.setBitmap(source);
              view.editable = true;
              view.layout(0, 0, 984, 224);
              Bitmap rendered = Bitmap.createBitmap(984, 224, Bitmap.Config.ARGB_8888);
              Canvas canvas = new Canvas(rendered);
              view.draw(canvas);
              view.draw(canvas);
              assertEquals(Color.RED, rendered.getPixel(17, 17));
            });
  }

  @Test
  public void testGifDictionaryResetsAndAllPaletteColors() {
    byte[] rgb = new byte[128 * 128 * 3];
    new java.util.Random(42).nextBytes(rgb);
    byte[] data = GifEncoder.encode(128, 128, Arrays.asList(rgb), 100);
    Movie movie = Movie.decodeByteArray(data, 0, data.length);
    assertNotNull(movie);
    Bitmap bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
    movie.setTime(0);
    movie.draw(new Canvas(bitmap), 0, 0);
    for (int y = 0; y < 128; y++)
      for (int x = 0; x < 128; x++) {
        int p = (y * 128 + x) * 3;
        int expected =
            Color.rgb(
                ((rgb[p] & 255) >> 5) * 255 / 7,
                ((rgb[p + 1] & 255) >> 5) * 255 / 7,
                ((rgb[p + 2] & 255) >> 6) * 255 / 3);
        assertEquals(expected, bitmap.getPixel(x, y));
      }
    byte[] solid = GifEncoder.encode(96, 20, Arrays.asList(new byte[5760]), 100);
    assertTrue("Repeated pixels should compress", solid.length < 1100);
  }

  @Test
  public void testGifPixelColorsAndTiming() {
    byte[] red = new byte[5760], blue = new byte[5760];
    for (int p = 0; p < red.length; p += 3) {
      red[p] = (byte) 255;
      blue[p + 2] = (byte) 255;
    }
    byte[] data = GifEncoder.encode(96, 20, Arrays.asList(red, blue), 80);
    Movie movie = Movie.decodeByteArray(data, 0, data.length);
    assertNotNull(movie);
    assertEquals(160, movie.duration());
    Bitmap b = Bitmap.createBitmap(96, 20, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    movie.setTime(0);
    movie.draw(c, 0, 0);
    assertEquals(Color.RED, b.getPixel(95, 19));
    movie.setTime(120);
    movie.draw(c, 0, 0);
    assertEquals(Color.BLUE, b.getPixel(95, 19));
  }

  @Test
  public void testTextRendersAndGifDecodes() {
    Artwork still = Artwork.text("HELLO", 16, Color.WHITE, Color.BLACK, false, 6, 96, 20);
    assertEquals(96, still.width);
    assertEquals('Y', still.resource[0]);
    boolean found = false;
    for (byte b : Artwork.rgb(still.preview)) if (b != 0) found = true;
    assertTrue(found);
    Artwork scroll = Artwork.text("ANDROID", 16, Color.CYAN, Color.BLACK, true, 6, 96, 20);
    Movie movie = Movie.decodeByteArray(scroll.resource, 0, scroll.resource.length);
    assertNotNull(movie);
    assertEquals(96, movie.width());
    assertTrue(movie.duration() > 0);
  }

  @Test
  public void testPanelSizedGifPreserved() {
    byte[] b = GifEncoder.encode(96, 20, Arrays.asList(new byte[5760], new byte[5760]), 100);
    Artwork a = Artwork.image(b, 96, 20, 0);
    assertTrue(Arrays.equals(b, a.resource));
    Artwork resized = Artwork.image(b, 48, 20, 0);
    assertEquals(48, resized.width);
    assertEquals(2, GifInfo.read(resized.resource).delays.size());
  }

  @Test
  public void testImageFitAndStretch() {
    Bitmap b = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
    b.eraseColor(Color.RED);
    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
    b.compress(Bitmap.CompressFormat.PNG, 100, out);
    Artwork fit = Artwork.image(out.toByteArray(), 96, 20, 0),
        stretch = Artwork.image(out.toByteArray(), 96, 20, 2);
    assertEquals(Color.BLACK, fit.preview.getPixel(0, 0));
    assertEquals(Color.RED, fit.preview.getPixel(48, 10));
    assertEquals(Color.RED, stretch.preview.getPixel(0, 0));
  }

  @Test
  public void testNavigationAndOfflineSend() throws Throwable {
    try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
      scenario.onActivity(
          activity -> {
            ViewGroup root = activity.findViewById(android.R.id.content);
            for (String name :
                new String[] {"Image", "Draw", "Saved", "Panel", "Connect", "Text"}) {
              Button b = findButton(root, name);
              assertNotNull(name, b);
              assertTrue(b.performClick());
            }
            findButton(root, "Send to panel").performClick();
            assertTrue(hasText(root, "Open Connect and choose a panel first"));
          });
    }
  }

  private Button findButton(View v, String text) {
    if (v instanceof Button && ((Button) v).getText().toString().equals(text)) return (Button) v;
    if (v instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
        Button b = findButton(((ViewGroup) v).getChildAt(i), text);
        if (b != null) return b;
      }
    return null;
  }

  private boolean hasText(View v, String text) {
    if (v instanceof TextView && ((TextView) v).getText().toString().equals(text)) return true;
    if (v instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++)
        if (hasText(((ViewGroup) v).getChildAt(i), text)) return true;
    return false;
  }
}
