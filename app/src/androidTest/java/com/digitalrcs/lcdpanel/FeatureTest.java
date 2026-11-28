package com.digitalrcs.lcdpanel;

import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;
import org.junit.Test;

public class FeatureTest {
  private Context context() {
    return InstrumentationRegistry.getInstrumentation().getTargetContext();
  }

  @Test
  public void selectedTextColorsReachRasterAndScroll() {
    TextColors styles = new TextColors(2);
    styles.apply("AB", 0, 1, Color.RED, false);
    styles.apply("AB", 1, 2, Color.BLUE, false);
    styles.apply("AB", 0, 1, Color.YELLOW, true);
    Artwork still = Artwork.text("AB", 16, Color.GREEN, Color.BLACK, false, 6, 96, 20, styles);
    Set<Integer> found = new HashSet<>();
    for (int y = 0; y < 20; y++)
      for (int x = 0; x < 96; x++) found.add(still.preview.getPixel(x, y));
    assertTrue(found.containsAll(Arrays.asList(Color.RED, Color.BLUE, Color.YELLOW)));
    Artwork scroll = Artwork.text("AB", 16, Color.GREEN, Color.BLACK, true, 6, 96, 20, styles);
    Movie movie = Movie.decodeByteArray(scroll.resource, 0, scroll.resource.length);
    assertNotNull(movie);
    Bitmap b = Bitmap.createBitmap(96, 20, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    movie.setTime(movie.duration() / 2);
    movie.draw(c, 0, 0);
    found.clear();
    for (int y = 0; y < 20; y++) for (int x = 0; x < 96; x++) found.add(b.getPixel(x, y));
    assertTrue(found.contains(Color.RED));
    assertTrue(found.contains(Color.BLUE));
  }

  @Test
  public void smallGifPalettePreservesExactColors() {
    byte[] pixels = new byte[] {0x65, (byte) 0xe4, (byte) 0xba};
    byte[] gif = GifEncoder.encode(1, 1, Arrays.asList(pixels), 100);
    Movie m = Movie.decodeByteArray(gif, 0, gif.length);
    Bitmap b = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
    m.setTime(0);
    m.draw(new Canvas(b), 0, 0);
    assertEquals(0xff65e4ba, b.getPixel(0, 0));
  }

  @Test
  public void gifResizeRetainsFramesColorsAndDelays() {
    byte[] red = new byte[12], blue = new byte[12];
    for (int i = 0; i < 12; i += 3) {
      red[i] = (byte) 255;
      blue[i + 2] = (byte) 255;
    }
    byte[] gif = GifEncoder.encode(2, 2, Arrays.asList(red, blue), Arrays.asList(80, 170));
    Artwork resized = Artwork.image(gif, 4, 4, 2);
    assertEquals(Arrays.asList(80, 170), GifInfo.read(resized.resource).delays);
    Movie m = Movie.decodeByteArray(resized.resource, 0, resized.resource.length);
    Bitmap b = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    m.setTime(0);
    m.draw(c, 0, 0);
    assertEquals(Color.RED, b.getPixel(2, 2));
    m.setTime(120);
    m.draw(c, 0, 0);
    assertEquals(Color.BLUE, b.getPixel(2, 2));
    assertThrows(
        IllegalArgumentException.class, () -> GifInfo.read(Arrays.copyOf(gif, gif.length - 1)));
  }

  @Test
  public void projectRoundTripPreservesEditableColors() throws Exception {
    PanelProject p = new PanelProject();
    p.text = "AB";
    p.colors = new TextColors(2);
    p.colors.apply("AB", 1, 2, 0xff123456, false);
    p.drawing = new byte[96 * 20 * 3];
    p.tab = 0;
    PanelProject restored = PanelProject.parse(new JSONObject(p.json().toString()));
    assertEquals("AB", restored.text);
    assertEquals(Integer.valueOf(0xff123456), restored.colors.foreground[1]);
    assertNull(restored.colors.foreground[0]);
    JSONObject malformed = p.json();
    malformed.put("Width", 0);
    assertThrows(Exception.class, () -> PanelProject.parse(malformed));
  }

  @Test
  public void releaseChannelsAndDownloadValidation() throws Exception {
    JSONArray releases = new JSONArray();
    releases.put(release("v0.3.0-preview.1", true));
    releases.put(release("v0.2.0", false));
    assertEquals("v0.2.0", ReleaseDownloads.select(releases, "0.1.0", false).tag);
    assertEquals("v0.3.0-preview.1", ReleaseDownloads.select(releases, "0.1.0", true).tag);
    assertNull(ReleaseDownloads.select(releases, "0.3.0", true));
    JSONObject invalid = release("v0.2.0", false);
    invalid
        .getJSONArray("assets")
        .getJSONObject(0)
        .put("browser_download_url", "https://evil.example/file.apk");
    final JSONObject badUrl = invalid;
    assertThrows(
        Exception.class, () -> ReleaseDownloads.select(new JSONArray().put(badUrl), "0.1.0", true));
    invalid = release("v0.2.0", false);
    invalid.getJSONArray("assets").getJSONObject(0).put("digest", "sha256:bad");
    final JSONObject malformed = invalid;
    assertThrows(
        Exception.class,
        () -> ReleaseDownloads.select(new JSONArray().put(malformed), "0.1.0", true));
  }

  private JSONObject release(String tag, boolean preview) throws Exception {
    String name = "LCDPanelStudio-Android-" + tag.substring(1) + ".apk";
    return new JSONObject()
        .put("tag_name", tag)
        .put("draft", false)
        .put("prerelease", preview)
        .put(
            "assets",
            new JSONArray()
                .put(
                    new JSONObject()
                        .put("name", name)
                        .put("size", 100)
                        .put("digest", "sha256:" + String.join("", Collections.nCopies(64, "a")))
                        .put(
                            "browser_download_url",
                            "https://github.com/"
                                + ReleaseDownloads.APP
                                + "/releases/download/"
                                + tag
                                + "/"
                                + name)));
  }

  @Test
  public void artworkInstallPreservesPreviousOnCorruptionOrCancellation() throws Exception {
    File root = new File(context().getCacheDir(), "library-test-" + UUID.randomUUID());
    assertTrue(root.mkdir());
    LibraryStore store = new LibraryStore(root);
    File zip = pack(root, false, false);
    assertEquals(1, store.install(zip, p -> {}));
    String active = store.active().getName();
    assertEquals(1, store.load().size());
    assertTrue(store.load().get(0).matches("fixture", 0));
    assertTrue(store.load().get(0).matches("7", 2));
    assertFalse(store.load().get(0).matches("fixture", 1));
    File bad = pack(root, true, false);
    assertThrows(Exception.class, () -> store.install(bad, p -> {}));
    assertEquals(active, store.active().getName());
    File traversal = pack(root, false, true);
    assertThrows(Exception.class, () -> store.install(traversal, p -> {}));
    assertEquals(active, store.active().getName());
    try {
      Thread.currentThread().interrupt();
      assertThrows(Exception.class, () -> store.install(zip, p -> {}));
    } finally {
      Thread.interrupted();
    }
    assertEquals(active, store.active().getName());
  }

  private File pack(File dir, boolean bad, boolean traversal) throws Exception {
    byte[] gif = GifEncoder.encode(1, 1, Arrays.asList(new byte[3]), 100);
    Bitmap b = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    b.compress(Bitmap.CompressFormat.PNG, 100, out);
    byte[] png = out.toByteArray();
    String
        hash = ReleaseDownloads.hex(java.security.MessageDigest.getInstance("SHA-256").digest(gif)),
        thumbHash =
            ReleaseDownloads.hex(java.security.MessageDigest.getInstance("SHA-256").digest(png));
    JSONObject item =
        new JSONObject()
            .put("Id", 7)
            .put("Title", "Fixture")
            .put("Width", 1)
            .put("Height", 1)
            .put("Frames", 1)
            .put("File", "one.gif")
            .put("Thumbnail", "one.png")
            .put("Sha256", bad ? thumbHash : hash)
            .put("ThumbnailSha256", thumbHash);
    File file = new File(dir, UUID.randomUUID() + ".zip");
    try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
      entry(zip, traversal ? "../one.gif" : "one.gif", gif);
      entry(zip, "one.png", png);
      entry(
          zip,
          "manifest.json",
          new JSONArray().put(item).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    return file;
  }

  private void entry(ZipOutputStream out, String name, byte[] data) throws Exception {
    out.putNextEntry(new ZipEntry(name));
    out.write(data);
    out.closeEntry();
  }

  @Test
  public void nonEditorTabsPreserveEditableProject() throws Exception {
    try (androidx.test.core.app.ActivityScenario<MainActivity> scenario =
        androidx.test.core.app.ActivityScenario.launch(MainActivity.class)) {
      scenario.onActivity(
          activity -> {
            try {
              java.lang.reflect.Method tab =
                  MainActivity.class.getDeclaredMethod("showTab", int.class);
              tab.setAccessible(true);
              java.lang.reflect.Field field = MainActivity.class.getDeclaredField("message");
              field.setAccessible(true);
              ((android.widget.EditText) field.get(activity)).setText("Editable colors");
              tab.invoke(activity, 0);
              for (int screen : new int[] {3, 6, 7}) {
                tab.invoke(activity, screen);
                activity.saveUpdateRecovery();
                File recovery = new File(activity.getFilesDir(), "update-recovery.lcdpanel");
                try (InputStream in = new FileInputStream(recovery)) {
                  PanelProject project =
                      PanelProject.parse(
                          new JSONObject(
                              new String(
                                  Artwork.read(in, 1000000),
                                  java.nio.charset.StandardCharsets.UTF_8)));
                  assertEquals(0, project.tab);
                  assertEquals("Editable colors", project.text);
                }
                assertTrue(recovery.delete());
              }
            } catch (Exception e) {
              throw new AssertionError(e);
            }
          });
    }
  }

  @Test
  public void videoFixtureConvertsToTenFrames() throws Exception {
    File f = new File(context().getCacheDir(), "fixture.mp4");
    try (InputStream in =
            InstrumentationRegistry.getInstrumentation()
                .getContext()
                .getAssets()
                .open("video-test.mp4");
        OutputStream out = new FileOutputStream(f)) {
      byte[] b = new byte[8192];
      int n;
      while ((n = in.read(b)) != -1) out.write(b, 0, n);
    }
    android.media.MediaMetadataRetriever metadata = new android.media.MediaMetadataRetriever();
    metadata.setDataSource(f.getAbsolutePath());
    String duration =
        metadata.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
    metadata.release();
    assertEquals("fixture duration", "1000", duration);
    Artwork a = Artwork.video(context(), Uri.fromFile(f), 96, 20, 0);
    assertEquals(10, GifInfo.read(a.resource).delays.size());
    assertEquals(96, a.width);
    assertNotNull(Movie.decodeByteArray(a.resource, 0, a.resource.length));
  }
}
