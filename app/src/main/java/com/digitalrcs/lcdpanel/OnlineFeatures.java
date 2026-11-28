package com.digitalrcs.lcdpanel;

import android.app.AlertDialog;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.provider.Settings;
import android.text.*;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Library and update screens, with downloads on the Activity's serialized worker. */
final class OnlineFeatures {
  private final MainActivity host;
  private final LibraryStore store;
  private final ExecutorService startup = Executors.newSingleThreadExecutor();
  private List<LibraryStore.Item> library = new ArrayList<>();
  private LinearLayout grid;
  private TextView catalogStatus, updateStatus;
  private EditText search;
  private Spinner kind;
  private Switch previewChannel;
  private int page, generation;
  private ReleaseDownloads.Release newest;
  private File pendingApk;
  private String pendingTag;

  OnlineFeatures(MainActivity host) {
    this.host = host;
    store = new LibraryStore(host.getFilesDir());
  }

  LinearLayout libraryPage() {
    LinearLayout p =
        host.page(
            "Artwork library",
            "The same collection as Windows. Download once, then browse and use it offline."
                + " Downloads do not send anything to your panel.");
    p.addView(host.button("Download / refresh artwork", this::downloadLibrary));
    catalogStatus = host.label("Loading installed library…", 13, 0xff9cafb2);
    p.addView(catalogStatus);
    search = host.input("Search title or artwork ID", "", false);
    p.addView(search);
    kind = new Spinner(host);
    kind.setAdapter(
        new ArrayAdapter<>(
            host,
            android.R.layout.simple_spinner_dropdown_item,
            new String[] {"All artwork", "Animated GIFs", "Still images"}));
    p.addView(kind);
    LinearLayout nav = host.row();
    nav.addView(
        host.button(
            "Previous page",
            () -> {
              if (page > 0) page--;
              render();
            }));
    nav.addView(
        host.button(
            "Next page",
            () -> {
              page++;
              render();
            }));
    p.addView(nav);
    grid = host.column();
    p.addView(grid);
    search.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          public void onTextChanged(CharSequence s, int start, int before, int count) {
            page = 0;
            render();
          }

          public void afterTextChanged(Editable e) {}
        });
    kind.setOnItemSelectedListener(
        new android.widget.AdapterView.OnItemSelectedListener() {
          public void onItemSelected(
              android.widget.AdapterView<?> p, View v, int position, long id) {
            page = 0;
            render();
          }

          public void onNothingSelected(android.widget.AdapterView<?> p) {}
        });
    p.addView(
        host.button(
            "Artwork attribution",
            () ->
                host.run(
                    "Reading attribution",
                    () -> {
                      File active = store.active();
                      if (active == null) throw new IOException("Download the library first");
                      String text;
                      try (InputStream in =
                          new FileInputStream(new File(active, "ATTRIBUTION.txt"))) {
                        text =
                            new String(
                                Artwork.read(in, 2_000_000),
                                java.nio.charset.StandardCharsets.UTF_8);
                      }
                      final String content = text;
                      host.ui(
                          () ->
                              new AlertDialog.Builder(host)
                                  .setTitle("Artwork attribution")
                                  .setMessage(content)
                                  .setPositiveButton("Close", null)
                                  .show());
                    })));
    return p;
  }

  LinearLayout updatesPage() {
    LinearLayout p =
        host.page(
            "Application updates",
            "Download verified updates from the Android GitHub releases. Android asks you to"
                + " approve installation; your saved designs and artwork library stay in place.");
    p.addView(host.label("Installed: " + version(), 16, 0xffedf5f2));
    Switch automatic = new Switch(host);
    automatic.setText("Check for updates at startup");
    automatic.setChecked(host.getPreferences(0).getBoolean("startupUpdates", true));
    automatic.setOnCheckedChangeListener(
        (b, value) -> host.getPreferences(0).edit().putBoolean("startupUpdates", value).apply());
    p.addView(automatic);
    previewChannel = new Switch(host);
    previewChannel.setText("Include preview releases");
    previewChannel.setChecked(
        host.getPreferences(0).getBoolean("previewUpdates", version().contains("preview")));
    previewChannel.setOnCheckedChangeListener(
        (b, value) -> {
          host.getPreferences(0).edit().putBoolean("previewUpdates", value).apply();
          generation++;
          newest = null;
          updateStatus.setText("Channel changed. Check again for available updates.");
        });
    p.addView(previewChannel);
    updateStatus = host.label("Not checked yet", 14, 0xff9cafb2);
    p.addView(updateStatus);
    p.addView(host.button("Check for new version", () -> check(false)));
    p.addView(host.button("Download and install update", this::downloadUpdate));
    p.addView(host.button("Install downloaded update", this::install));
    p.addView(
        host.button(
            "Open Android releases",
            () ->
                host.startActivity(
                    new Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/" + ReleaseDownloads.APP + "/releases")))));
    p.addView(
        host.label(
            "Internet is used only for GitHub update checks and artwork downloads. Editing and"
                + " panel control still work offline. Debug builds cannot install release APKs over"
                + " themselves.",
            13,
            0xff9cafb2));
    return p;
  }

  void initialize() {
    startup.submit(
        () -> {
          try {
            List<LibraryStore.Item> items = store.load();
            host.ui(
                () -> {
                  library = items;
                  render();
                });
          } catch (Exception e) {
            host.ui(() -> catalogStatus.setText("Library unavailable: " + e.getMessage()));
          }
        });
    if (host.getPreferences(0).getBoolean("startupUpdates", true)) check(true);
    String file = host.getPreferences(0).getString("pendingUpdateFile", "");
    String tag = host.getPreferences(0).getString("pendingUpdateTag", "");
    if (file.matches("[a-f0-9-]{36}-LCDPanelStudio-Android-[0-9A-Za-z.\\-]+\\.apk")) {
      File candidate = new File(new File(host.getCacheDir(), "updates"), file);
      ReleaseVersion pendingVersion = ReleaseVersion.parse(tag);
      ReleaseVersion installedVersion = ReleaseVersion.parse(version());
      if (pendingVersion != null
          && installedVersion != null
          && pendingVersion.compareTo(installedVersion) <= 0) {
        candidate.delete();
        host.getPreferences(0)
            .edit()
            .remove("pendingUpdateFile")
            .remove("pendingUpdateTag")
            .apply();
      } else if (candidate.isFile()) {
        pendingApk = candidate;
        pendingTag = tag;
      }
    }
  }

  String version() {
    try {
      return host.getPackageManager().getPackageInfo(host.getPackageName(), 0).versionName;
    } catch (Exception e) {
      return "0.0.0";
    }
  }

  private void render() {
    if (grid == null) return;
    List<LibraryStore.Item> filtered = new ArrayList<>();
    for (LibraryStore.Item item : library)
      if (item.matches(search.getText().toString(), kind.getSelectedItemPosition()))
        filtered.add(item);
    int pages = Math.max(1, (filtered.size() + 23) / 24);
    page = Math.max(0, Math.min(page, pages - 1));
    catalogStatus.setText(
        library.isEmpty()
            ? "No artwork installed yet. Download the collection above."
            : filtered.size()
                + " matches · "
                + library.size()
                + " installed · page "
                + (page + 1)
                + " of "
                + pages);
    grid.removeAllViews();
    for (int i = page * 24; i < Math.min(filtered.size(), (page + 1) * 24); i += 2) {
      LinearLayout row = host.row();
      for (int j = i; j < Math.min(i + 2, filtered.size()) && j < (page + 1) * 24; j++) {
        LibraryStore.Item item = filtered.get(j);
        LinearLayout card = host.column();
        card.setPadding(host.dp(6), host.dp(5), host.dp(6), host.dp(10));
        ImageView image = new ImageView(host);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setBackgroundColor(0xff050a0c);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 2;
        image.setImageBitmap(
            BitmapFactory.decodeFile(new File(item.directory, item.thumbnail).getPath(), o));
        image.setContentDescription(item.title);
        card.addView(image, new LinearLayout.LayoutParams(-1, host.dp(65)));
        card.addView(host.label(item.title + " · #" + item.id, 13, 0xffedf5f2));
        card.addView(
            host.label(
                item.width
                    + " × "
                    + item.height
                    + " · "
                    + (item.frames > 1 ? item.frames + " frames" : "Still"),
                11,
                0xff9cafb2));
        if (!item.author.isEmpty()) card.addView(host.label(item.author, 11, 0xff9cafb2));
        card.addView(host.button("Use artwork", () -> load(item)));
        row.addView(card, new LinearLayout.LayoutParams(0, -2, 1));
      }
      grid.addView(row);
    }
  }

  private void load(LibraryStore.Item item) {
    final Artwork[] art = new Artwork[1];
    final byte[][] bytes = new byte[1][];
    int w = host.canvasWidth(), h = host.canvasHeight(), fit = host.fitMode();
    host.run(
        "Loading artwork",
        () -> {
          if (!ReleaseDownloads.hash(item.image()).equalsIgnoreCase(item.sha))
            throw new IOException("Artwork checksum mismatch; download the library again");
          try (InputStream in = new FileInputStream(item.image())) {
            bytes[0] = Artwork.read(in, 30_000_000);
          }
          art[0] = Artwork.image(bytes[0], w, h, fit);
        },
        () -> host.useImported(bytes[0], art[0]));
  }

  private void downloadLibrary() {
    host.run(
        "Downloading artwork collection",
        () -> {
          File zip =
              ReleaseDownloads.download(
                  ReleaseDownloads.artwork(),
                  new File(host.getCacheDir(), "artwork-downloads"),
                  p -> host.downloadProgress("Downloading artwork", p));
          try {
            store.install(zip, p -> host.downloadProgress("Verifying artwork", p));
            List<LibraryStore.Item> loaded = store.load();
            host.ui(
                () -> {
                  library = loaded;
                  page = 0;
                  render();
                });
          } finally {
            zip.delete();
          }
        });
  }

  private void check(boolean background) {
    boolean previews = previewChannel.isChecked();
    int request = ++generation;
    String current = version();
    if (background) {
      startup.submit(
          () -> {
            try {
              ReleaseDownloads.Release r = ReleaseDownloads.latest(current, previews);
              host.ui(
                  () -> {
                    if (request == generation) showRelease(r, true);
                  });
            } catch (Exception e) {
              host.ui(
                  () -> {
                    if (request == generation)
                      updateStatus.setText(
                          "Startup check unavailable. You can retry here: " + e.getMessage());
                  });
            }
          });
    } else {
      ReleaseDownloads.Release[] result = new ReleaseDownloads.Release[1];
      host.run(
          "Checking for updates",
          () -> result[0] = ReleaseDownloads.latest(current, previews),
          () -> {
            if (request == generation) showRelease(result[0], false);
          });
    }
  }

  private void showRelease(ReleaseDownloads.Release release, boolean background) {
    newest = release;
    updateStatus.setText(
        release == null
            ? "You have the newest version in this channel."
            : "Available: "
                + release.tag
                + " · "
                + String.format(Locale.US, "%.1f MB", release.apk.size / 1_000_000.0));
    if (background && release != null)
      host.status("Update " + release.tag + " available — open Updates.");
  }

  private void downloadUpdate() {
    if (newest == null) {
      host.status("Check for a new version first.");
      return;
    }
    if (host.getPackageName().endsWith(".debug")) {
      host.status("Use the signed release app for in-app updates. Debug data is separate.");
      return;
    }
    ReleaseDownloads.Release release = newest;
    File[] downloaded = new File[1];
    host.run(
        "Downloading update",
        () -> {
          File apk =
              ReleaseDownloads.download(
                  release.apk,
                  new File(host.getCacheDir(), "updates"),
                  p -> host.downloadProgress("Downloading update", p));
          try {
            UpdateInstaller.validate(host, apk, release.tag);
            downloaded[0] = apk;
          } catch (Exception e) {
            apk.delete();
            throw e;
          }
        },
        () -> {
          pendingApk = downloaded[0];
          pendingTag = release.tag;
          host.getPreferences(0)
              .edit()
              .putString("pendingUpdateFile", pendingApk.getName())
              .putString("pendingUpdateTag", pendingTag)
              .apply();
          new AlertDialog.Builder(host)
              .setTitle("Update verified")
              .setMessage(release.tag + " is ready. Save your work and open Android’s installer?")
              .setNegativeButton("Later", null)
              .setPositiveButton("Install", (d, w) -> install())
              .show();
        });
  }

  void install() {
    if (pendingApk == null || !pendingApk.isFile()) {
      host.status("Download an update first.");
      return;
    }
    host.safe(
        () -> {
          UpdateInstaller.validate(host, pendingApk, pendingTag);
          if (!host.getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(host)
                .setTitle("Allow app updates")
                .setMessage(
                    "Android requires permission for LCD Panel Studio to open downloaded APKs."
                        + " Enable ‘Allow from this source’, then return here.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton(
                    "Open settings",
                    (d, w) ->
                        host.startActivityForResult(
                            new Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + host.getPackageName())),
                            30))
                .show();
            return;
          }
          host.saveUpdateRecovery();
          UpdateInstaller.launch(host, pendingApk);
        });
  }

  void close() {
    startup.shutdownNow();
  }
}
