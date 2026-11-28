package com.digitalrcs.lcdpanel;

import static org.junit.Assert.*;
import static org.junit.Assume.*;

import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.util.*;
import org.junit.Test;

public class OnlineIntegrationTest {
  @Test
  public void downloadAndVerifyPublishedArtworkAndApk() throws Exception {
    assumeTrue(
        "Explicit online integration only",
        InstrumentationRegistry.getArguments().getString("online", "").equals("true"));
    android.content.Context context =
        InstrumentationRegistry.getInstrumentation().getTargetContext();
    File root = new File(context.getCacheDir(), "online-test-" + UUID.randomUUID());
    ReleaseDownloads.Asset asset = ReleaseDownloads.artwork();
    File zip = ReleaseDownloads.download(asset, root, p -> {});
    LibraryStore store = new LibraryStore(root);
    int count = store.install(zip, p -> {});
    assertEquals(843, count);
    List<LibraryStore.Item> items = store.load();
    assertEquals(count, items.size());
    int loaded = 0;
    for (LibraryStore.Item item : items) {
      byte[] bytes;
      try (InputStream in = new FileInputStream(item.image())) {
        bytes = Artwork.read(in, 30_000_000);
      }
      Artwork a = Artwork.image(bytes, 96, 20, 0);
      assertEquals(96, a.width);
      loaded++;
    }
    assertEquals(843, loaded);
    ReleaseDownloads.Release release = ReleaseDownloads.latest("0.0.0", true);
    assertNotNull(release);
    File apk = ReleaseDownloads.download(release.apk, new File(root, "apk"), p -> {});
    assertEquals(release.apk.size, apk.length());
    assertEquals(release.apk.sha256.toLowerCase(Locale.ROOT), ReleaseDownloads.hash(apk));
    // A release APK must never be accepted as an update for the separately signed debug package.
    assertThrows(Exception.class, () -> UpdateInstaller.validate(context, apk, release.tag));
  }
}
