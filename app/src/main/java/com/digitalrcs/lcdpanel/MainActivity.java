package com.digitalrcs.lcdpanel;

import android.Manifest;
import android.app.*;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.location.LocationManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.util.*;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONArray;
import org.json.JSONObject;

public final class MainActivity extends Activity {
  private static final int BG = 0xff101719,
      CARD = 0xff1c272b,
      INK = 0xffedf5f2,
      MUTED = 0xff9cafb2,
      MINT = 0xff65e4ba;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private Future<?> task;
  private boolean busy, destroyed, scanning;
  private PanelConnection panel;
  private BluetoothLeScanner scanner;
  private ScanCallback scanCallback;
  private final LinkedHashMap<String, BluetoothDevice> devices = new LinkedHashMap<>();
  private LinearLayout root, content, deviceList, footer;
  private TextView status, connectionLabel, dimensionLabel;
  private ProgressBar progress;
  private Button cancel;
  private PixelView preview;
  private EditText message,
      foreground,
      background,
      fontSize,
      speed,
      slot,
      playlist,
      minutes,
      home,
      away;
  private Switch scrolling, temporary;
  private Spinner fit;
  private SeekBar brightness;
  private EditText dimensionW, dimensionH;
  private final ArrayList<View> pages = new ArrayList<>();
  private final ArrayList<Button> tabs = new ArrayList<>();
  private int tab = 0, editorTab = 0, width = 96, height = 20;
  private Artwork artwork;
  private Bitmap drawing;
  private byte[] imageBytes;
  private TextColors textColors = new TextColors(0);
  private EditText letterColor;
  private OnlineFeatures online;
  private Switch boldText;
  private Spinner textFont;
  private JSONObject projectToExport;
  private final Runnable stopScanTask = () -> stopScan(true);

  interface Work {
    void run() throws Exception;
  }

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    panel =
        new PanelConnection(
            () -> ui(() -> connectionLabel.setText("Disconnected · reconnect to send")));
    online = new OnlineFeatures(this);
    build();
    restoreDraft();
    showTab(0);
    adaptLayout();
    status("Ready to create. Connect a panel when you want to send.");
    restoreUpdateRecovery();
    online.initialize();
  }

  private void build() {
    root = column();
    root.setPadding(dp(18), dp(10), dp(18), dp(10));
    root.setBackgroundColor(BG);
    root.setOnApplyWindowInsetsListener(
        (v, insets) -> {
          v.setPadding(
              dp(18) + insets.getSystemWindowInsetLeft(),
              dp(10) + insets.getSystemWindowInsetTop(),
              dp(18) + insets.getSystemWindowInsetRight(),
              dp(10) + insets.getSystemWindowInsetBottom());
          return insets;
        });
    setContentView(root);
    root.addView(label("DIGITALRCS  /  ANDROID", 11, MINT));
    root.addView(label("LCD Panel Studio", 27, INK));
    connectionLabel = label("Offline studio · tap to connect", 13, MUTED);
    root.addView(connectionLabel);
    connectionLabel.setOnClickListener(v -> showTab(5));
    preview = new PixelView(this);
    preview.setBitmap(blank(width, height));
    LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, dp(110));
    pp.setMargins(0, dp(14), 0, 0);
    root.addView(preview, pp);
    dimensionLabel = label("96 × 20 pixels · preview", 12, MUTED);
    root.addView(dimensionLabel);
    HorizontalScrollView nav = new HorizontalScrollView(this);
    nav.setHorizontalScrollBarEnabled(false);
    LinearLayout row = row();
    String[] names = {"Text", "Image", "Draw", "Saved", "Panel", "Connect", "Library", "Updates"};
    for (int i = 0; i < names.length; i++) {
      final int n = i;
      Button b = button(names[i], () -> showTab(n));
      b.setMinWidth(dp(68));
      tabs.add(b);
      row.addView(b);
    }
    nav.addView(row);
    root.addView(nav);
    ScrollView scroll = new ScrollView(this);
    scroll.setFillViewport(true);
    content = column();
    scroll.addView(content);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    pages.add(textPage());
    pages.add(imagePage());
    pages.add(drawPage());
    pages.add(savedPage());
    pages.add(panelPage());
    pages.add(connectPage());
    pages.add(online.libraryPage());
    pages.add(online.updatesPage());
    footer = column();
    footer.setPadding(0, dp(8), 0, 0);
    temporary = new Switch(this);
    temporary.setText("Temporary preview");
    temporary.setChecked(true);
    footer.addView(temporary);
    footer.addView(label("Program 1–90 · saved uploads and playback", 11, MUTED));
    LinearLayout dest = row();
    slot = input("Program 1–90", "61", true);
    dest.addView(slot, new LinearLayout.LayoutParams(0, dp(48), 1));
    Button send = button("Send to panel", this::send);
    send.setTextColor(BG);
    send.setBackgroundTintList(android.content.res.ColorStateList.valueOf(MINT));
    dest.addView(send, new LinearLayout.LayoutParams(0, dp(48), 2));
    footer.addView(dest);
    temporary.setOnCheckedChangeListener((v, b) -> slot.setEnabled(!busy));
    progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    progress.setMax(100);
    footer.addView(progress, new LinearLayout.LayoutParams(-1, dp(5)));
    LinearLayout stateRow = row();
    status = label("Ready", 12, MUTED);
    stateRow.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
    cancel = button("Cancel", this::cancelWork);
    cancel.setVisibility(View.GONE);
    stateRow.addView(cancel);
    footer.addView(stateRow);
    root.addView(footer);
    preview.changed =
        () -> {
          drawing = preview.bitmap().copy(Bitmap.Config.ARGB_8888, true);
          artwork = Artwork.still(drawing);
        };
  }

  private LinearLayout textPage() {
    LinearLayout p =
        page(
            "A message, made for your panel",
            "Render a still message or a looping scroll. Colors use #RRGGBB.");
    message = input("Your message", "HELLO, ANDROID!", false);
    message.setMaxLines(3);
    message.setFilters(new InputFilter[] {new InputFilter.LengthFilter(500)});
    message.setSelectAllOnFocus(false);
    textColors = new TextColors(message.length());
    message.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          public void onTextChanged(CharSequence s, int start, int before, int count) {
            textColors = textColors.edit(start, before, count);
          }

          public void afterTextChanged(Editable e) {
            updateTextSpans();
          }
        });
    p.addView(message);
    LinearLayout colors = row();
    foreground = input("Text color", "#65E4BA", false);
    background = input("Background", "#000000", false);
    colors.addView(labeled("Text color", foreground), weight());
    colors.addView(labeled("Background", background), weight());
    p.addView(colors);
    LinearLayout sizes = row();
    fontSize = input("Font size (pixels)", "16", true);
    speed = input("Speed 1–11", "6", true);
    sizes.addView(labeled("Font size · pixels", fontSize), weight());
    sizes.addView(labeled("Scroll speed · 1–11", speed), weight());
    p.addView(sizes);
    textFont = new Spinner(this);
    textFont.setAdapter(
        new ArrayAdapter<>(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            new String[] {"Monospace", "Sans serif", "Serif"}));
    p.addView(textFont);
    boldText = new Switch(this);
    boldText.setText("Bold text");
    boldText.setChecked(true);
    p.addView(boldText);
    scrolling = new Switch(this);
    scrolling.setText("Scroll from right to left");
    scrolling.setChecked(true);
    p.addView(scrolling);
    p.addView(button("Update preview", () -> prepare(false)));
    p.addView(button("Save design to phone", this::saveDesign));
    p.addView(label("Color selected letters", 18, INK));
    p.addView(
        label(
            "Select part of the message, or place the cursor on a letter. At the end, the last"
                + " letter is used.",
            13,
            MUTED));
    letterColor = input("Selected-letter color", "#FF4545", false);
    p.addView(letterColor);
    p.addView(button("Choose letter color…", () -> chooseColor(letterColor)));
    p.addView(button("Apply to letters", () -> applyLetters(0)));
    p.addView(button("Apply to backgrounds", () -> applyLetters(1)));
    p.addView(button("Rainbow letters", () -> applyLetters(2)));
    p.addView(button("Use defaults for selection", () -> applyLetters(3)));
    p.addView(
        button(
            "Select all letters",
            () -> {
              message.requestFocus();
              message.selectAll();
            }));
    return p;
  }

  private LinearLayout imagePage() {
    LinearLayout p =
        page(
            "Your artwork, on the panel",
            "Import images, animated GIFs, or a video up to 15 seconds. Panel-sized GIFs are"
                + " preserved; other artwork is resized to fit.");
    fit = new Spinner(this);
    fit.setAdapter(
        new ArrayAdapter<>(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            new String[] {"Fit · keep whole image", "Fill · crop edges", "Stretch"}));
    p.addView(fit);
    p.addView(
        button(
            "Choose video (up to 15 seconds)",
            () ->
                startActivityForResult(
                    new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .setType("video/*")
                        .addCategory(Intent.CATEGORY_OPENABLE),
                    22)));
    p.addView(button("Browse downloadable artwork", () -> showTab(6)));
    p.addView(
        button(
            "Choose image or GIF",
            () -> {
              Intent i =
                  new Intent(Intent.ACTION_OPEN_DOCUMENT)
                      .setType("image/*")
                      .addCategory(Intent.CATEGORY_OPENABLE);
              startActivityForResult(i, 20);
            }));
    p.addView(button("Update preview", () -> prepare(false)));
    p.addView(button("Save design to phone", this::saveDesign));
    p.addView(
        label(
            "Artwork is imported using Android’s file picker. No photo-library permission or"
                + " account is needed.",
            13,
            MUTED));
    return p;
  }

  private LinearLayout drawPage() {
    LinearLayout p =
        page(
            "A tiny canvas, endless possibilities",
            "Draw directly on the panel preview above. Turn sideways for finer control; return to"
                + " portrait to send. Black acts as an eraser.");
    LinearLayout palette = row();
    int[] colors = {
      0xff65e4ba, Color.WHITE, Color.RED, Color.YELLOW, Color.BLUE, Color.MAGENTA, Color.BLACK
    };
    String[] labels = {"Mint", "White", "Red", "Yellow", "Blue", "Pink", "Erase"};
    HorizontalScrollView swatches = new HorizontalScrollView(this);
    for (int i = 0; i < colors.length; i++) {
      final int c = colors[i];
      Button b = button(labels[i], () -> preview.color = c);
      b.setTextColor(c == Color.BLACK ? INK : c);
      palette.addView(b);
    }
    swatches.addView(palette);
    p.addView(swatches);
    LinearLayout actions = row();
    actions.addView(button("Undo stroke", () -> preview.undo()), weight());
    actions.addView(
        button(
            "Clear canvas",
            () ->
                new AlertDialog.Builder(this)
                    .setTitle("Clear drawing?")
                    .setMessage("You can undo this while the drawing stays open.")
                    .setNegativeButton("Keep", null)
                    .setPositiveButton("Clear", (d, w) -> preview.clear())
                    .show()),
        weight());
    p.addView(actions);
    p.addView(button("Save design to phone", this::saveDesign));
    p.addView(
        button(
            "Export drawing as PNG",
            () ->
                startActivityForResult(
                    new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .setType("image/png")
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .putExtra(Intent.EXTRA_TITLE, "Panel-drawing.png"),
                    21)));
    return p;
  }

  private LinearLayout savedPage() {
    LinearLayout p =
        page(
            "Your pocket collection",
            "Saved designs work offline and stay on this phone until you delete them or uninstall"
                + " the app.");
    p.addView(button("Open saved design", this::openSaved));
    p.addView(
        button(
            "Open .lcdpanel project",
            () ->
                startActivityForResult(
                    new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .setType("*/*")
                        .addCategory(Intent.CATEGORY_OPENABLE),
                    32)));
    p.addView(
        button(
            "Export .lcdpanel project",
            () ->
                safe(
                    () -> {
                      projectToExport = captureProject().json();
                      startActivityForResult(
                          new Intent(Intent.ACTION_CREATE_DOCUMENT)
                              .setType("application/json")
                              .addCategory(Intent.CATEGORY_OPENABLE)
                              .putExtra(Intent.EXTRA_TITLE, "My-design.lcdpanel"),
                          33);
                    })));
    p.addView(button("Save current preview", this::saveDesign));
    p.addView(
        label(
            "Imported artwork and rendered messages are saved as ready-to-send designs. Text"
                + " editing settings are also recovered when you reopen the app.",
            13,
            MUTED));
    return p;
  }

  private LinearLayout panelPage() {
    LinearLayout p =
        page(
            "Make the panel your own",
            "Commands below act on the connected panel. Program numbers range from 1 to 90. Stored"
                + " artwork cannot be read back.");
    brightness = new SeekBar(this);
    brightness.setMax(15);
    brightness.setProgress(10);
    brightness.setContentDescription("Brightness 0 to 15");
    p.addView(brightness);
    p.addView(
        button(
            "Apply brightness",
            () -> command("Brightness accepted", Protocol.tlv(6, 0, brightness.getProgress()))));
    LinearLayout power = row();
    power.addView(
        button("Screen on", () -> command("Screen on accepted", Protocol.tlv(4, 0, 1))), weight());
    power.addView(
        button("Screen off", () -> command("Screen off accepted", Protocol.tlv(4, 0, 0))),
        weight());
    p.addView(power);
    LinearLayout playback = row();
    playback.addView(
        button("Pause", () -> command("Pause accepted", Protocol.tlv(24, 1, 0, 255))), weight());
    playback.addView(
        button("Resume", () -> command("Resume accepted", Protocol.tlv(24, 0, 0, 255))), weight());
    p.addView(playback);
    p.addView(
        button(
            "Play selected program",
            () ->
                safe(
                    () ->
                        command(
                            "Playback accepted",
                            Protocol.tlv(24, 2, number(slot, 1, 90) - 1, 0, 0, 255, 255)))));
    p.addView(
        button(
            "Play all saved programs",
            () -> command("Playback accepted", Protocol.tlv(54, 0, 255))));
    playlist = input("Playlist, e.g. 1, 4, 61", "1, 2, 3", false);
    p.addView(playlist);
    p.addView(
        button(
            "Play this playlist",
            () ->
                safe(
                    () -> {
                      String[] tokens = playlist.getText().toString().split(",", -1);
                      if (tokens.length > 90)
                        throw new IllegalArgumentException("Choose at most 90 programs");
                      byte[] b = new byte[tokens.length + 2];
                      b[0] = 2;
                      HashSet<Integer> seen = new HashSet<>();
                      for (int i = 0; i < tokens.length; i++) {
                        int n = Integer.parseInt(tokens[i].trim());
                        if (n < 1 || n > 90 || !seen.add(n))
                          throw new IllegalArgumentException(
                              "Use distinct program numbers from 1 to 90");
                        b[i + 2] = (byte) (n - 1);
                      }
                      command("Playlist accepted", Protocol.tlv(54, b));
                    })));
    p.addView(
        button(
            "Delete selected program…",
            () ->
                safe(
                    () -> {
                      int n = number(slot, 1, 90);
                      new AlertDialog.Builder(this)
                          .setTitle("Delete program " + n + "?")
                          .setMessage(
                              "This cannot be undone. Designs saved on your phone are kept.")
                          .setNegativeButton("Keep", null)
                          .setPositiveButton(
                              "Delete",
                              (d, v) ->
                                  command(
                                      "Deletion acknowledged; storage cannot be verified",
                                      Protocol.tlv(8, 0, n - 1)))
                          .show();
                    })));
    p.addView(
        button(
            "Show clock · sync phone time",
            () ->
                run(
                    "Setting clock",
                    () -> {
                      panel.command(Protocol.clock(Calendar.getInstance()));
                      panel.command(Protocol.tlv(51, 0, 0));
                    })));
    minutes = input("Countdown minutes (1–15359)", "5", true);
    p.addView(minutes);
    p.addView(
        button(
            "Start countdown",
            () ->
                safe(
                    () -> {
                      int n = number(minutes, 1, 15359);
                      command("Countdown accepted", Protocol.tlv(51, 1, 0, n / 60, n % 60, 0));
                    })));
    p.addView(
        button("Start stopwatch", () -> command("Stopwatch accepted", Protocol.tlv(51, 2, 0))));
    LinearLayout scores = row();
    home = input("Home score", "0", true);
    away = input("Away score", "0", true);
    scores.addView(home, weight());
    scores.addView(away, weight());
    p.addView(scores);
    p.addView(
        button(
            "Show scoreboard",
            () ->
                safe(
                    () -> {
                      int h = number(home, 0, 9999), a = number(away, 0, 9999);
                      command("Scoreboard accepted", Protocol.tlv(51, 3, 0, h, h >> 8, a, a >> 8));
                    })));
    p.addView(
        button(
            "Panel microphone visualizer",
            () -> command("Microphone mode accepted", Protocol.tlv(51, 4, 128))));
    p.addView(
        button(
            "Color cycle", () -> command("Color cycle accepted", Protocol.tlv(51, 5, 0, 0, 100))));
    p.addView(
        button(
            "Orientation…",
            () ->
                new AlertDialog.Builder(this)
                    .setTitle("Panel orientation")
                    .setItems(
                        new String[] {"0°", "90°", "180°", "270°"},
                        (d, n) -> command("Orientation accepted", Protocol.tlv(47, n)))
                    .show()));
    p.addView(
        label(
            "Native tools depend on your panel firmware. Acknowledgment means the command was"
                + " accepted; check the physical display.",
            13,
            MUTED));
    p.addView(
        button(
            "Read current playlist",
            () ->
                run(
                    "Reading playlist",
                    () -> {
                      byte[] data = panel.query(54);
                      StringBuilder list = new StringBuilder();
                      for (int i = 2; i < data.length; i++) {
                        if (i > 2) list.append(", ");
                        list.append((data[i] & 255) + 1);
                      }
                      ui(
                          () ->
                              new AlertDialog.Builder(this)
                                  .setTitle("Panel playlist")
                                  .setMessage(
                                      list.length() == 0
                                          ? "No playlist entries reported. This is not a"
                                              + " stored-program inventory."
                                          : list.toString())
                                  .setPositiveButton("Close", null)
                                  .show());
                    })));
    p.addView(
        button(
            "Delete all 90 stored programs…",
            () ->
                new AlertDialog.Builder(this)
                    .setTitle("Delete all stored programs?")
                    .setMessage(
                        "Programs 1–90, including preloaded artwork in those slots, will be"
                            + " deleted. This cannot be undone. Your phone library is kept.")
                    .setNegativeButton("Keep programs", null)
                    .setPositiveButton(
                        "Delete all 90",
                        (d, w) -> {
                          byte[] ids = new byte[91];
                          for (int i = 0; i < 90; i++) ids[i + 1] = (byte) i;
                          command(
                              "Deletion acknowledged; storage cannot be verified",
                              Protocol.tlv(8, ids));
                        })
                    .show()));
    p.addView(label("Firmware games", 18, INK));
    String[] games = {
      "Game 1",
      "Game 2",
      "Start / resume game",
      "Pause game",
      "Exit game",
      "← Left",
      "↑ Up",
      "↓ Down",
      "Right →"
    };
    int[] controls = {128, 129, 115, 112, 101, 37, 38, 40, 39};
    for (int i = 0; i < games.length; i++) {
      final int value = controls[i];
      p.addView(button(games[i], () -> command("Game control accepted", Protocol.tlv(48, value))));
    }
    return p;
  }

  private LinearLayout connectPage() {
    LinearLayout p =
        page(
            "Connect your panel",
            "Power the panel and close any other phone or Windows app connected to it. Tap Scan,"
                + " then select your panel.");
    p.addView(button("Scan for panels", this::scan));
    p.addView(button("Artwork library", () -> showTab(6)));
    p.addView(button("Application updates", () -> showTab(7)));
    p.addView(
        button(
            "Disconnect",
            () -> {
              stopScan(false);
              panel.close();
              connectionLabel.setText("Offline studio · tap to connect");
              status("Disconnected");
            }));
    deviceList = column();
    p.addView(deviceList);
    p.addView(label("Offline canvas size", 16, INK));
    LinearLayout dimensions = row();
    dimensionW = input("Width", "96", true);
    dimensionH = input("Height", "20", true);
    dimensions.addView(dimensionW, weight());
    dimensions.addView(dimensionH, weight());
    p.addView(dimensions);
    p.addView(
        button(
            "Apply canvas size",
            () ->
                safe(
                    () -> {
                      if (panel.isReady())
                        throw new IllegalArgumentException(
                            "Connected panel dimensions are detected automatically");
                      int w = number(dimensionW, 1, 512), h = number(dimensionH, 1, 512);
                      new AlertDialog.Builder(this)
                          .setTitle("Change canvas size?")
                          .setMessage(
                              "The current drawing and image preview will be cleared. Saved designs"
                                  + " are kept.")
                          .setNegativeButton("Keep", null)
                          .setPositiveButton("Change", (d, v) -> resize(w, h))
                          .show();
                    })));
    p.addView(
        button(
            "Bluetooth settings",
            () -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))));
    p.addView(
        button(
            "App permissions",
            () ->
                startActivity(
                    new Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())))));
    p.addView(
        label(
            "LCD Panel Studio "
                + online.version()
                + " · DigitalRCS.com\n"
                + "Independent Android controller. Compatible protocol: FFF0 / FFF1 / FFF2. Keep"
                + " the app in the foreground during transfers.",
            13,
            MUTED));
    return p;
  }

  private void adaptLayout() {
    boolean wide =
        getResources().getConfiguration().orientation
            == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    root.getChildAt(0).setVisibility(wide ? View.GONE : View.VISIBLE);
    root.getChildAt(1).setVisibility(wide ? View.GONE : View.VISIBLE);
    dimensionLabel.setVisibility(wide ? View.GONE : View.VISIBLE);
    preview.getLayoutParams().height = dp(wide ? 120 : 110);
    for (int i = 0; i < 3; i++) footer.getChildAt(i).setVisibility(wide ? View.GONE : View.VISIBLE);
    root.requestLayout();
  }

  @Override
  public void onConfigurationChanged(android.content.res.Configuration config) {
    super.onConfigurationChanged(config);
    adaptLayout();
  }

  private void showTab(int n) {
    if (busy) return;
    if (tab == 2 && preview.bitmap() != null)
      drawing = preview.bitmap().copy(Bitmap.Config.ARGB_8888, true);
    tab = n;
    if (n <= 2) editorTab = n;
    content.removeAllViews();
    content.addView(pages.get(n));
    for (int i = 0; i < tabs.size(); i++) {
      tabs.get(i).setTextColor(i == n ? MINT : MUTED);
      tabs.get(i).setTypeface(null, i == n ? Typeface.BOLD : Typeface.NORMAL);
    }
    preview.editable = n == 2;
    if (n == 2) {
      if (drawing == null) drawing = blank(width, height);
      preview.setBitmap(drawing);
      artwork = Artwork.still(drawing);
    }
    preview.invalidate();
  }

  private Work preparation(java.util.function.Consumer<Artwork> done) {
    final int w = width, h = height, source = tab;
    final Bitmap pixels = source == 2 ? preview.bitmap().copy(Bitmap.Config.ARGB_8888, true) : null;
    final byte[] data = imageBytes;
    final int mode = fit.getSelectedItemPosition();
    final Artwork current = artwork;
    final String text = message.getText().toString();
    final TextColors styles = textColors.copy();
    final boolean bold = boldText.isChecked();
    final String family =
        new String[] {"monospace", "sans-serif", "serif"}[textFont.getSelectedItemPosition()];
    final boolean scroll = scrolling.isChecked();
    final int size = source == 0 ? number(fontSize, 4, 128) : 16,
        rate = source == 0 ? number(speed, 1, 11) : 6;
    final int fg = source == 0 ? parseColor(foreground) : 0,
        bg = source == 0 ? parseColor(background) : 0;
    return () -> {
      Artwork a;
      if (source == 0)
        a = Artwork.text(text, size, fg, bg, scroll, rate, w, h, styles, family, bold);
      else if (source == 1) {
        if (data == null) throw new IllegalArgumentException("Choose an image or GIF first");
        a = Artwork.image(data, w, h, mode);
      } else if (source == 2) a = Artwork.still(pixels);
      else {
        if (current == null) throw new IllegalArgumentException("Create or open a design first");
        a = current;
      }
      if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
      ui(
          () -> {
            artwork = a;
            preview.setArtwork(a);
            dimensionLabel.setText(
                a.width
                    + " × "
                    + a.height
                    + " pixels · "
                    + String.format(Locale.US, "%,d", a.resource.length)
                    + " bytes");
          });
      done.accept(a);
    };
  }

  private void prepare(boolean unused) {
    safe(
        () -> {
          Work work = preparation(a -> {});
          run("Preparing preview", work);
        });
  }

  private void send() {
    safe(
        () -> {
          if (!panel.isReady())
            throw new IllegalArgumentException("Open Connect and choose a panel first");
          boolean temp = temporary.isChecked();
          int destination = temp ? 60 : number(slot, 1, 90) - 1;
          Work prepare =
              preparation(
                  a -> {
                    try {
                      if (a.width != panel.width || a.height != panel.height)
                        throw new IllegalArgumentException(
                            "Design size differs from the connected panel. Recreate it at the"
                                + " detected size.");
                      List<byte[]> packets =
                          Protocol.program(a.resource, a.width, a.height, destination, temp);
                      ui(() -> progress.setIndeterminate(false));
                      panel.upload(
                          packets,
                          p ->
                              ui(
                                  () -> {
                                    progress.setProgress(p);
                                    status("Sending · " + p + "%");
                                  }));
                    } catch (Exception e) {
                      throw new CompletionException(e);
                    }
                  });
          Runnable start = () -> run("Preparing and sending", prepare);
          if (temp) start.run();
          else
            new AlertDialog.Builder(this)
                .setTitle("Replace program " + (destination + 1) + "?")
                .setMessage(
                    "Any existing design in this panel slot will be replaced. Its current contents"
                        + " cannot be read back.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Send", (d, v) -> start.run())
                .show();
        });
  }

  private void saveDesign() {
    safe(
        () -> {
          JSONObject editor = captureProject().json();
          Artwork[] prepared = new Artwork[1];
          Work work = preparation(a -> prepared[0] = a);
          run(
              "Preparing design",
              work,
              () -> {
                EditText name = input("Design name", "My panel design", false);
                new AlertDialog.Builder(this)
                    .setTitle("Save on this phone")
                    .setView(name)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton(
                        "Save",
                        (dialog, which) -> {
                          String title = name.getText().toString().trim();
                          run(
                              "Saving design",
                              () -> {
                                JSONObject json = artworkJson(prepared[0]);
                                json.put("name", title.isEmpty() ? "Untitled" : title);
                                json.put("project", editor);
                                File dir = new File(getFilesDir(), "designs");
                                if (!dir.isDirectory() && !dir.mkdirs())
                                  throw new IOException("Cannot create design folder");
                                atomicWrite(
                                    new File(dir, UUID.randomUUID() + ".json"),
                                    json.toString()
                                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
                              });
                        })
                    .show();
              });
        });
  }

  private JSONObject artworkJson(Artwork a) throws Exception {
    JSONObject json = new JSONObject();
    json.put("width", a.width);
    json.put("height", a.height);
    json.put("resource", Base64.encodeToString(a.resource, Base64.NO_WRAP));
    ByteArrayOutputStream png = new ByteArrayOutputStream();
    a.preview.compress(Bitmap.CompressFormat.PNG, 100, png);
    json.put("preview", Base64.encodeToString(png.toByteArray(), Base64.NO_WRAP));
    return json;
  }

  private Artwork artworkFromJson(JSONObject json) throws Exception {
    int w = json.getInt("width"), h = json.getInt("height");
    if (w < 1 || w > 512 || h < 1 || h > 512) throw new IOException("Invalid design dimensions");
    byte[] resource = Base64.decode(json.getString("resource"), Base64.DEFAULT),
        png = Base64.decode(json.getString("preview"), Base64.DEFAULT);
    if (resource.length < 1 || resource.length > 8_000_000)
      throw new IOException("Invalid design size");
    BitmapFactory.Options options = new BitmapFactory.Options();
    options.inJustDecodeBounds = true;
    BitmapFactory.decodeByteArray(png, 0, png.length, options);
    if (options.outWidth != w || options.outHeight != h)
      throw new IOException("Invalid design preview size");
    Bitmap bitmap = BitmapFactory.decodeByteArray(png, 0, png.length);
    if (bitmap == null) throw new IOException("Invalid design preview");
    return new Artwork(w, h, resource, bitmap);
  }

  private void openSaved() {
    File[] files =
        new File(getFilesDir(), "designs").listFiles((dir, name) -> name.endsWith(".json"));
    if (files == null || files.length == 0) {
      status("No saved designs yet. Create a design, then save it here.");
      return;
    }
    Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
    String[] names = new String[files.length];
    run(
        "Reading saved designs",
        () -> {
          for (int i = 0; i < files.length; i++) {
            try {
              names[i] = readDesign(files[i]).optString("name", "Untitled");
            } catch (Exception e) {
              names[i] = "Unreadable design";
            }
          }
        },
        () -> {
          new AlertDialog.Builder(this)
              .setTitle("Saved designs")
              .setItems(
                  names,
                  (dialog, index) -> {
                    new AlertDialog.Builder(this)
                        .setTitle(names[index])
                        .setNegativeButton("Cancel", null)
                        .setNeutralButton(
                            "Delete…",
                            (d, w) ->
                                new AlertDialog.Builder(this)
                                    .setTitle("Delete saved design?")
                                    .setMessage(names[index])
                                    .setNegativeButton("Keep", null)
                                    .setPositiveButton(
                                        "Delete",
                                        (q, x) ->
                                            status(
                                                files[index].delete()
                                                    ? "Design deleted"
                                                    : "Could not delete design"))
                                    .show())
                        .setPositiveButton("Open", (d, w) -> loadSaved(files[index]))
                        .show();
                  })
              .show();
        });
  }

  private void loadSaved(File file) {
    Artwork[] art = new Artwork[1], media = new Artwork[1];
    PanelProject[] project = new PanelProject[1];
    boolean connected = panel.isReady();
    int w = width, h = height;
    run(
        "Opening design",
        () -> {
          JSONObject json = readDesign(file);
          art[0] = artworkFromJson(json);
          if (json.has("project")) {
            project[0] = PanelProject.parse(json.getJSONObject("project"));
            if (connected && (project[0].width != w || project[0].height != h))
              throw new IOException("Disconnect before opening a design with different dimensions");
            if (project[0].media != null)
              media[0] =
                  Artwork.image(
                      project[0].media, project[0].width, project[0].height, project[0].fit);
          }
        },
        () -> {
          if (project[0] != null) applyProject(project[0], media[0]);
          else editorTab = -1;
          artwork = art[0];
          preview.setArtwork(art[0]);
          dimensionLabel.setText(art[0].width + " × " + art[0].height + " pixels · saved design");
        });
  }

  private JSONObject readDesign(File file) throws Exception {
    try (InputStream in = new FileInputStream(file)) {
      return new JSONObject(
          new String(Artwork.read(in, 60_000_000), java.nio.charset.StandardCharsets.UTF_8));
    }
  }

  private void scan() {
    if (busy) return;
    String[] permissions =
        Build.VERSION.SDK_INT >= 31
            ? new String[] {
              Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT
            }
            : new String[] {Manifest.permission.ACCESS_FINE_LOCATION};
    for (String permission : permissions)
      if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
        requestPermissions(permissions, 10);
        return;
      }
    safe(
        () -> {
          BluetoothManager manager = getSystemService(BluetoothManager.class);
          BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
          if (adapter == null)
            throw new IllegalArgumentException(
                "This device has no Bluetooth adapter; offline editing is still available");
          if (!adapter.isEnabled()) {
            startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), 11);
            return;
          }
          if (Build.VERSION.SDK_INT < 31
              && !getSystemService(LocationManager.class)
                  .isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            status(
                "On Android 8–11, enable Location in system settings to scan for Bluetooth"
                    + " devices.");
            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
            return;
          }
          stopScan(false);
          devices.clear();
          deviceList.removeAllViews();
          scanner = adapter.getBluetoothLeScanner();
          if (scanner == null) throw new IOException("Bluetooth scanner unavailable");
          scanCallback =
              new ScanCallback() {
                @Override
                public void onScanResult(int type, ScanResult result) {
                  ui(
                      () -> {
                        if (!scanning) return;
                        ScanRecord record = result.getScanRecord();
                        String name = record == null ? null : record.getDeviceName();
                        boolean service =
                            record != null
                                && record.getServiceUuids() != null
                                && record
                                    .getServiceUuids()
                                    .contains(new ParcelUuid(PanelConnection.SERVICE));
                        if (!service
                            && (name == null
                                || !(name.toUpperCase(Locale.ROOT).startsWith("YS")
                                    || name.toUpperCase(Locale.ROOT).startsWith("TL")))) return;
                        String address = result.getDevice().getAddress();
                        if (devices.containsKey(address)) return;
                        devices.put(address, result.getDevice());
                        String title =
                            (name == null ? "Compatible panel" : name)
                                + " · "
                                + result.getRssi()
                                + " dBm\n"
                                + address;
                        deviceList.addView(button(title, () -> connect(result.getDevice())));
                      });
                }

                @Override
                public void onScanFailed(int error) {
                  ui(
                      () -> {
                        stopScan(false);
                        status(
                            "Bluetooth scan failed (" + error + "). Wait a moment and try again.");
                      });
                }
              };
          scanning = true;
          scanner.startScan(
              null,
              new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),
              scanCallback);
          main.postDelayed(stopScanTask, 8000);
          status("Scanning for panels…");
        });
  }

  private void stopScan(boolean report) {
    main.removeCallbacks(stopScanTask);
    if (scanning && scanner != null && scanCallback != null) {
      try {
        scanner.stopScan(scanCallback);
      } catch (SecurityException ignored) {
      }
    }
    scanning = false;
    if (report)
      status(
          devices.isEmpty()
              ? "No panels found. Check power, permissions, and other connected apps."
              : "Select a panel above to connect.");
  }

  private void connect(BluetoothDevice device) {
    stopScan(false);
    run(
        "Connecting to panel",
        () -> {
          panel.connect(getApplicationContext(), device);
          ui(
              () -> {
                if (width != panel.width || height != panel.height)
                  resize(panel.width, panel.height);
                brightness.setProgress(Math.min(15, panel.brightness));
                connectionLabel.setText("Connected · " + panel.width + " × " + panel.height);
              });
        });
  }

  @Override
  public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
    super.onRequestPermissionsResult(request, permissions, results);
    if (request == 10) {
      for (int result : results)
        if (result != PackageManager.PERMISSION_GRANTED) {
          status("Bluetooth permission denied. Use App permissions on Connect to allow scanning.");
          return;
        }
      if (results.length > 0) scan();
    }
  }

  @Override
  protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (request == 30) {
      if (getPackageManager().canRequestPackageInstalls()) online.install();
      else status("Install permission was not granted. Your downloaded update is kept.");
      return;
    }
    if (request == 11) {
      if (result == RESULT_OK) scan();
      return;
    }
    if (result != RESULT_OK || data == null || data.getData() == null) return;
    Uri uri = data.getData();
    if (request == 22) {
      int w = width, h = height, mode = fit.getSelectedItemPosition();
      Artwork[] a = new Artwork[1];
      run(
          "Converting video",
          () -> a[0] = Artwork.video(this, uri, w, h, mode),
          () -> useImported(a[0].resource, a[0]));
    }
    if (request == 32) {
      PanelProject[] project = new PanelProject[1];
      Artwork[] media = new Artwork[1];
      boolean connected = panel.isReady();
      int w = width, h = height;
      run(
          "Opening project",
          () -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
              project[0] =
                  PanelProject.parse(
                      new JSONObject(
                          new String(
                              Artwork.read(in, 45_000_000),
                              java.nio.charset.StandardCharsets.UTF_8)));
            }
            if (connected && (project[0].width != w || project[0].height != h))
              throw new IOException(
                  "Disconnect before opening a project with different dimensions");
            if (project[0].media != null)
              media[0] =
                  Artwork.image(
                      project[0].media, project[0].width, project[0].height, project[0].fit);
          },
          () -> {
            applyProject(project[0], media[0]);
            if (tab == 0) prepare(false);
          });
    }
    if (request == 33) {
      JSONObject json = projectToExport;
      projectToExport = null;
      if (json != null)
        run(
            "Exporting project",
            () -> {
              try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("Cannot write project");
                out.write(json.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
              }
            });
    }
    if (request == 20) {
      int w = width, h = height, mode = fit.getSelectedItemPosition();
      run(
          "Importing artwork",
          () -> {
            byte[] b;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
              b = Artwork.read(in, 30_000_000);
            }
            Artwork a = Artwork.image(b, w, h, mode);
            ui(
                () -> {
                  imageBytes = b;
                  artwork = a;
                  preview.setArtwork(a);
                  dimensionLabel.setText(w + " × " + h + " pixels · imported artwork");
                });
          });
    }
    if (request == 21) {
      Bitmap b = drawing == null ? preview.bitmap() : drawing;
      run(
          "Exporting PNG",
          () -> {
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
              if (out == null || !b.compress(Bitmap.CompressFormat.PNG, 100, out))
                throw new IOException("Cannot write PNG");
            }
          });
    }
  }

  private void command(String title, byte[] payload) {
    run(title, () -> panel.command(payload));
  }

  void run(String title, Work work) {
    run(title, work, () -> {});
  }

  void run(String title, Work work, Runnable success) {
    if (busy) return;
    stopScan(false);
    busy = true;
    enable(root, false);
    preview.editable = false;
    cancel.setVisibility(View.VISIBLE);
    cancel.setEnabled(true);
    progress.setIndeterminate(true);
    status(title + "…");
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    task =
        worker.submit(
            () -> {
              String outcome = title + " complete";
              boolean completed = false;
              try {
                work.run();
                ReleaseDownloads.cancelled();
                completed = true;
              } catch (Exception e) {
                Throwable cause = e;
                while (cause.getCause() != null) cause = cause.getCause();
                outcome =
                    cause instanceof InterruptedException
                            || cause instanceof CancellationException
                            || cause instanceof InterruptedIOException
                        ? "Cancelled. Reconnect and resend the full design if a transfer was"
                            + " started."
                        : cause instanceof TimeoutException
                            ? "Panel timed out. Check power, move closer, then reconnect."
                            : "Could not finish: "
                                + (cause.getMessage() == null
                                    ? cause.getClass().getSimpleName()
                                    : cause.getMessage());
              } finally {
                String result = outcome;
                boolean ok = completed;
                ui(
                    () -> {
                      busy = false;
                      task = null;
                      enable(root, true);
                      slot.setEnabled(true);
                      preview.editable = tab == 2;
                      progress.setIndeterminate(false);
                      cancel.setVisibility(View.GONE);
                      getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                      if (!panel.isReady())
                        connectionLabel.setText("Offline studio · tap to connect");
                      status(result);
                      if (ok) success.run();
                    });
              }
            });
  }

  private void cancelWork() {
    if (task != null) {
      task.cancel(true);
      panel.close();
      status("Cancelling…");
    }
  }

  private void enable(View view, boolean value) {
    view.setEnabled(value);
    if (view instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++)
        enable(((ViewGroup) view).getChildAt(i), value);
  }

  void ui(Runnable r) {
    main.post(
        () -> {
          if (!destroyed) r.run();
        });
  }

  void safe(Work w) {
    try {
      w.run();
    } catch (Exception e) {
      status(e.getMessage() == null ? "Check your entries" : e.getMessage());
    }
  }

  void status(String text) {
    if (status != null) status.setText(text);
  }

  private void resize(int w, int h) {
    width = w;
    height = h;
    drawing = blank(w, h);
    imageBytes = null;
    artwork = null;
    preview.setBitmap(drawing);
    dimensionW.setText(String.valueOf(w));
    dimensionH.setText(String.valueOf(h));
    dimensionLabel.setText(w + " × " + h + " pixels · preview");
  }

  private static Bitmap blank(int w, int h) {
    Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    b.eraseColor(Color.BLACK);
    return b;
  }

  private int parseColor(EditText field) {
    String s = field.getText().toString().trim();
    if (!s.matches("#[0-9a-fA-F]{6}"))
      throw new IllegalArgumentException("Enter colors as #RRGGBB, for example #65E4BA");
    return Color.parseColor(s);
  }

  private int number(EditText field, int min, int max) {
    try {
      int n = Integer.parseInt(field.getText().toString().trim());
      if (n >= min && n <= max) return n;
    } catch (NumberFormatException ignored) {
    }
    throw new IllegalArgumentException(field.getHint() + ": enter " + min + " to " + max);
  }

  private LinearLayout labeled(String title, View view) {
    LinearLayout box = column();
    box.addView(label(title, 12, MUTED));
    box.addView(view);
    return box;
  }

  LinearLayout column() {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    return l;
  }

  LinearLayout row() {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.HORIZONTAL);
    l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  private LinearLayout.LayoutParams weight() {
    return new LinearLayout.LayoutParams(0, -2, 1);
  }

  LinearLayout page(String title, String description) {
    LinearLayout p = column();
    p.setPadding(0, dp(10), 0, dp(12));
    p.addView(label(title, 19, INK));
    p.addView(label(description, 13, MUTED));
    return p;
  }

  TextView label(String text, int size, int color) {
    TextView v = new TextView(this);
    v.setText(text);
    v.setTextSize(size);
    v.setTextColor(color);
    v.setPadding(0, dp(3), 0, dp(6));
    return v;
  }

  EditText input(String hint, String value, boolean numeric) {
    EditText v = new EditText(this);
    v.setHint(hint);
    v.setContentDescription(hint);
    v.setText(value);
    v.setTextColor(INK);
    v.setTextSize(15);
    v.setSingleLine(true);
    v.setSelectAllOnFocus(true);
    if (numeric) v.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    v.setMinimumHeight(dp(48));
    return v;
  }

  Button button(String text, Runnable action) {
    Button b = new Button(this);
    b.setText(text);
    b.setTextSize(13);
    b.setAllCaps(false);
    b.setTextColor(INK);
    b.setMinHeight(dp(48));
    b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(CARD));
    b.setOnClickListener(v -> action.run());
    return b;
  }

  int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  private void atomicWrite(File file, byte[] data) throws IOException {
    AtomicFile atomic = new AtomicFile(file);
    FileOutputStream out = null;
    try {
      out = atomic.startWrite();
      out.write(data);
      atomic.finishWrite(out);
    } catch (IOException e) {
      atomic.failWrite(out);
      throw e;
    }
  }

  private void restoreDraft() {
    android.content.SharedPreferences prefs = getPreferences(0);
    message.setText(prefs.getString("message", "HELLO, ANDROID!"));
    try {
      textColors =
          PanelProject.colors(new JSONArray(prefs.getString("textColors", "[]")), message.length());
    } catch (Exception ignored) {
      textColors = new TextColors(message.length());
    }
    updateTextSpans();
    boldText.setChecked(prefs.getBoolean("bold", true));
    textFont.setSelection(Math.max(0, Math.min(2, prefs.getInt("font", 0))));
    foreground.setText(prefs.getString("foreground", "#65E4BA"));
    background.setText(prefs.getString("background", "#000000"));
    fontSize.setText(prefs.getString("fontSize", "16"));
    speed.setText(prefs.getString("speed", "6"));
    scrolling.setChecked(prefs.getBoolean("scroll", true));
    width = Math.max(1, Math.min(512, prefs.getInt("width", 96)));
    height = Math.max(1, Math.min(512, prefs.getInt("height", 20)));
    dimensionW.setText(String.valueOf(width));
    dimensionH.setText(String.valueOf(height));
    drawing = BitmapFactory.decodeFile(new File(getFilesDir(), "drawing.png").getPath());
    if (drawing == null || drawing.getWidth() != width || drawing.getHeight() != height)
      drawing = blank(width, height);
    preview.setBitmap(drawing);
    dimensionLabel.setText(width + " × " + height + " pixels · preview");
  }

  int canvasWidth() {
    return width;
  }

  int canvasHeight() {
    return height;
  }

  int fitMode() {
    return fit.getSelectedItemPosition();
  }

  void downloadProgress(String title, int percent) {
    ui(
        () -> {
          progress.setIndeterminate(false);
          progress.setProgress(percent);
          status(title + " · " + percent + "%");
        });
  }

  void useImported(byte[] data, Artwork a) {
    imageBytes = data;
    artwork = a;
    showTab(1);
    preview.setArtwork(a);
    dimensionLabel.setText(
        a.width + " × " + a.height + " pixels · " + a.resource.length + " bytes");
  }

  private void chooseColor(EditText target) {
    String[] colors = {
      "#FF4545", "#FFA43A", "#FFE54F", "#65E4BA", "#43B6FF", "#BB82FF", "#FF70CB", "#FFFFFF",
      "#000000"
    };
    new AlertDialog.Builder(this)
        .setTitle("Choose a color")
        .setItems(
            new String[] {
              "Red", "Orange", "Yellow", "Mint", "Blue", "Purple", "Pink", "White", "Black"
            },
            (d, i) -> target.setText(colors[i]))
        .setNegativeButton("Cancel", null)
        .show();
  }

  private void applyLetters(int mode) {
    safe(
        () -> {
          String text = message.getText().toString();
          int start = message.getSelectionStart(), end = message.getSelectionEnd();
          if (mode == 2) textColors.rainbow(text, start, end);
          else if (mode == 3) textColors.reset(text, start, end);
          else textColors.apply(text, start, end, parseColor(letterColor), mode == 1);
          updateTextSpans();
          prepare(false);
        });
  }

  private void updateTextSpans() {
    Editable e = message.getText();
    for (android.text.style.ForegroundColorSpan span :
        e.getSpans(0, e.length(), android.text.style.ForegroundColorSpan.class)) e.removeSpan(span);
    for (android.text.style.BackgroundColorSpan span :
        e.getSpans(0, e.length(), android.text.style.BackgroundColorSpan.class)) e.removeSpan(span);
    for (int i = 0; i < textColors.foreground.length; i++) {
      if (textColors.foreground[i] != null)
        e.setSpan(
            new android.text.style.ForegroundColorSpan(textColors.foreground[i]),
            i,
            i + 1,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      if (textColors.background[i] != null)
        e.setSpan(
            new android.text.style.BackgroundColorSpan(textColors.background[i]),
            i,
            i + 1,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
  }

  private PanelProject captureProject() throws Exception {
    PanelProject p = new PanelProject();
    p.width = width;
    p.height = height;
    p.text = message.getText().toString();
    p.size = number(fontSize, 4, 128);
    p.speed = number(speed, 1, 11);
    parseColor(foreground);
    parseColor(background);
    p.foreground = foreground.getText().toString().trim();
    p.background = background.getText().toString().trim();
    p.colors = textColors.copy();
    p.bold = boldText.isChecked();
    p.font = new String[] {"monospace", "sans-serif", "serif"}[textFont.getSelectedItemPosition()];
    p.scroll = scrolling.isChecked();
    p.fit = fit.getSelectedItemPosition();
    p.playlist = playlist.getText().toString();
    p.tab = editorTab >= 0 ? editorTab : 0;
    p.drawing = Artwork.rgb(drawing == null ? blank(width, height) : drawing);
    p.media = imageBytes;
    if (editorTab < 0 && artwork != null) {
      p.width = artwork.width;
      p.height = artwork.height;
      p.drawing = Artwork.rgb(artwork.preview);
      p.tab = 1;
      if (artwork.resource[0] == 'G') p.media = artwork.resource;
      else {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        artwork.preview.compress(Bitmap.CompressFormat.PNG, 100, out);
        p.media = out.toByteArray();
      }
    }
    if (p.media != null) {
      if (p.media.length > 3 && p.media[0] == 'G' && p.media[1] == 'I') p.mediaExtension = ".gif";
      else if (p.media.length > 2 && (p.media[0] & 255) == 255 && (p.media[1] & 255) == 216)
        p.mediaExtension = ".jpg";
      else if (p.media.length > 2 && p.media[0] == 'B' && p.media[1] == 'M')
        p.mediaExtension = ".bmp";
      else p.mediaExtension = ".png";
    }
    return p;
  }

  private void applyProject(PanelProject p, Artwork media) {
    width = p.width;
    height = p.height;
    dimensionW.setText(String.valueOf(width));
    dimensionH.setText(String.valueOf(height));
    message.setText(p.text);
    textColors = p.colors;
    updateTextSpans();
    foreground.setText(p.foreground);
    background.setText(p.background);
    fontSize.setText(String.valueOf(p.size));
    speed.setText(String.valueOf(p.speed));
    scrolling.setChecked(p.scroll);
    boldText.setChecked(p.bold);
    String family = p.font.toLowerCase(Locale.ROOT);
    textFont.setSelection(
        family.equals("sans-serif") || family.contains("arial")
            ? 1
            : family.equals("serif") || family.contains("times") ? 2 : 0);
    fit.setSelection(p.fit);
    playlist.setText(p.playlist);
    drawing = p.drawingBitmap();
    imageBytes = p.media;
    artwork = media;
    showTab(p.tab);
    if (p.tab == 2) {
      artwork = Artwork.still(drawing);
      preview.setBitmap(drawing);
    } else if (media != null) preview.setArtwork(media);
    else preview.setBitmap(blank(width, height));
    dimensionLabel.setText(width + " × " + height + " pixels · project");
  }

  void saveUpdateRecovery() throws Exception {
    saveDraft();
    JSONObject project = captureProject().json();
    atomicWrite(
        new File(getFilesDir(), "update-recovery.lcdpanel"),
        project.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  private void restoreUpdateRecovery() {
    File recovery = new File(getFilesDir(), "update-recovery.lcdpanel");
    if (!recovery.isFile()) return;
    PanelProject[] project = new PanelProject[1];
    Artwork[] media = new Artwork[1];
    run(
        "Recovering design after update",
        () -> {
          try (InputStream in = new FileInputStream(recovery)) {
            project[0] =
                PanelProject.parse(
                    new JSONObject(
                        new String(
                            Artwork.read(in, 45_000_000),
                            java.nio.charset.StandardCharsets.UTF_8)));
          }
          if (project[0].media != null)
            media[0] =
                Artwork.image(
                    project[0].media, project[0].width, project[0].height, project[0].fit);
        },
        () -> {
          applyProject(project[0], media[0]);
          recovery.delete();
          if (tab == 0) prepare(false);
        });
  }

  @Override
  protected void onPause() {
    super.onPause();
    saveDraft();
  }

  private void saveDraft() {
    try {
      getPreferences(0)
          .edit()
          .putString("textColors", PanelProject.colorsJson(textColors).toString())
          .putBoolean("bold", boldText.isChecked())
          .putInt("font", textFont.getSelectedItemPosition())
          .apply();
    } catch (Exception ignored) {
    }
    getPreferences(0)
        .edit()
        .putString("message", message.getText().toString())
        .putString("foreground", foreground.getText().toString())
        .putString("background", background.getText().toString())
        .putString("fontSize", fontSize.getText().toString())
        .putString("speed", speed.getText().toString())
        .putBoolean("scroll", scrolling.isChecked())
        .putInt("width", width)
        .putInt("height", height)
        .apply();
    if (drawing != null)
      try {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        drawing.compress(Bitmap.CompressFormat.PNG, 100, out);
        atomicWrite(new File(getFilesDir(), "drawing.png"), out.toByteArray());
      } catch (IOException ignored) {
      }
  }

  @Override
  protected void onStop() {
    super.onStop();
    stopScan(false);
    if (busy) cancelWork();
  }

  @Override
  protected void onDestroy() {
    destroyed = true;
    online.close();
    stopScan(false);
    if (task != null) task.cancel(true);
    panel.close();
    worker.shutdownNow();
    main.removeCallbacksAndMessages(null);
    super.onDestroy();
  }
}
