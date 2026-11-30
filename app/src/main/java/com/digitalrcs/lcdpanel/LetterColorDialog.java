package com.digitalrcs.lcdpanel;

import android.app.*;
import android.graphics.Color;
import android.text.*;
import android.text.style.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.text.BreakIterator;
import java.util.*;
import java.util.function.Consumer;

/** A separate, non-editable color workspace: selection never summons the IME. */
final class LetterColorDialog extends Dialog {
  private final String text;
  final TextColors draft;
  final ArrayList<Integer> starts = new ArrayList<>();
  final boolean[] selected;
  private final int foreground, background;
  private final LinearLayout letters;
  private final TextView preview, summary, pageLabel;
  private int page;
  private boolean backgrounds;
  private static final int PAGE_SIZE = 30;
  private static final int[] PALETTE = {
    0xffff4545,
    0xffffa43a,
    0xffffe54f,
    0xff65e4ba,
    0xff43b6ff,
    0xffbb82ff,
    0xffff70cb,
    Color.WHITE,
    Color.BLACK
  };
  private static final String[] NAMES = {
    "Red", "Orange", "Yellow", "Mint", "Blue", "Purple", "Pink", "White", "Black"
  };

  LetterColorDialog(
      Activity host,
      String text,
      TextColors styles,
      int start,
      int end,
      int foreground,
      int background,
      Consumer<TextColors> accept) {
    super(host);
    this.text = text;
    this.draft = styles.copy();
    this.foreground = foreground;
    this.background = background;
    BreakIterator it = BreakIterator.getCharacterInstance(Locale.ROOT);
    it.setText(text);
    for (int p = it.first(); p != BreakIterator.DONE; p = it.next()) starts.add(p);
    selected = new boolean[Math.max(0, starts.size() - 1)];
    int[] range = TextColors.range(text, start, end);
    for (int i = 0; i < selected.length; i++)
      selected[i] = start == end || (starts.get(i) < range[1] && starts.get(i + 1) > range[0]);
    for (int i = 0; i < selected.length; i++)
      if (selected[i]) {
        page = i / PAGE_SIZE;
        break;
      }
    requestWindowFeature(Window.FEATURE_NO_TITLE);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
    getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    LinearLayout root = column();
    root.setPadding(dp(16), dp(16), dp(16), dp(12));
    root.setBackgroundColor(0xff101719);
    root.addView(label("Color letters", 22));
    ScrollView scroll = new ScrollView(host);
    LinearLayout body = column();
    scroll.addView(body);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    body.addView(
        label("Tap letters to select or deselect them, then tap a color. No typing needed.", 14));
    preview = label("", 22);
    preview.setPadding(dp(8), dp(12), dp(8), dp(12));
    body.addView(preview);
    summary = label("", 14);
    body.addView(summary);
    LinearLayout selection = row();
    selection.addView(
        button(
            "Select all",
            () -> {
              Arrays.fill(selected, true);
              render();
            }),
        weight());
    selection.addView(
        button(
            "Clear selection",
            () -> {
              Arrays.fill(selected, false);
              render();
            }),
        weight());
    body.addView(selection);
    letters = column();
    body.addView(letters);
    LinearLayout pages = row();
    pages.addView(
        button(
            "Previous",
            () -> {
              if (page > 0) page--;
              render();
            }),
        weight());
    pageLabel = label("", 14);
    pages.addView(pageLabel, weight());
    pages.addView(
        button(
            "Next",
            () -> {
              if ((page + 1) * PAGE_SIZE < selected.length) page++;
              render();
            }),
        weight());
    body.addView(pages);
    Switch target = new Switch(host);
    target.setText("Color letter backgrounds");
    target.setTextColor(Color.WHITE);
    target.setOnCheckedChangeListener((b, on) -> backgrounds = on);
    body.addView(target);
    for (int r = 0; r < 3; r++) {
      LinearLayout colors = row();
      for (int c = 0; c < 3; c++) {
        int index = r * 3 + c;
        Button swatch =
            button(
                NAMES[index],
                () -> {
                  apply(PALETTE[index]);
                  render();
                });
        swatch.setTextColor(PALETTE[index] == Color.BLACK ? Color.WHITE : PALETTE[index]);
        colors.addView(swatch, weight());
      }
      body.addView(colors);
    }
    // Exact custom colors without opening a keyboard.
    body.addView(button("Custom color…", this::customColor));
    LinearLayout effects = row();
    effects.addView(
        button(
            "Rainbow",
            () -> {
              int n = 0;
              for (int i = 0; i < selected.length; i++)
                if (selected[i])
                  draft.apply(text, starts.get(i), starts.get(i + 1), PALETTE[n++ % 7], false);
              render();
            }),
        weight());
    effects.addView(
        button(
            "Reset colors",
            () -> {
              for (int i = 0; i < selected.length; i++)
                if (selected[i]) draft.reset(text, starts.get(i), starts.get(i + 1));
              render();
            }),
        weight());
    body.addView(effects);
    LinearLayout actions = row();
    actions.addView(button("Cancel", this::cancel), weight());
    actions.addView(
        button(
            "Apply colors",
            () -> {
              accept.accept(draft);
              dismiss();
            }),
        weight());
    root.addView(actions);
    setContentView(root);
    render();
  }

  void open(Activity host) {
    View focus = host.getCurrentFocus();
    if (focus != null) {
      host.getSystemService(InputMethodManager.class)
          .hideSoftInputFromWindow(focus.getWindowToken(), 0);
      focus.clearFocus();
    }
    show();
    getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
  }

  private void apply(int color) {
    for (int i = 0; i < selected.length; i++)
      if (selected[i]) draft.apply(text, starts.get(i), starts.get(i + 1), color, backgrounds);
  }

  private void render() {
    SpannableString colored = new SpannableString(text);
    int count = 0;
    for (int i = 0; i < text.length(); i++) {
      if (draft.foreground[i] != null)
        colored.setSpan(new ForegroundColorSpan(draft.foreground[i]), i, i + 1, 0);
      if (draft.background[i] != null)
        colored.setSpan(new BackgroundColorSpan(draft.background[i]), i, i + 1, 0);
    }
    preview.setTextColor(foreground);
    preview.setBackgroundColor(background);
    preview.setText(colored);
    letters.removeAllViews();
    LinearLayout line = null;
    for (int i = page * PAGE_SIZE; i < Math.min(selected.length, (page + 1) * PAGE_SIZE); i++) {
      if ((i % PAGE_SIZE) % 5 == 0) {
        line = row();
        letters.addView(line);
      }
      final int index = i;
      String glyph = text.substring(starts.get(i), starts.get(i + 1));
      Button letter =
          button(
              glyph.equals(" ") ? "␣" : glyph.equals("\n") ? "↵" : glyph,
              () -> {
                selected[index] = !selected[index];
                render();
              });
      letter.setAllCaps(false);
      letter.setMinWidth(0);
      letter.setMinimumWidth(0);
      letter.setPadding(0, 0, 0, 0);
      letter.setSelected(selected[i]);
      letter.setTextColor(selected[i] ? Color.BLACK : Color.WHITE);
      letter.setBackgroundTintList(
          android.content.res.ColorStateList.valueOf(selected[i] ? 0xff65e4ba : 0xff34464a));
      letter.setContentDescription(
          "Letter " + (i + 1) + ": " + glyph + (selected[i] ? ", selected" : ", not selected"));
      line.addView(letter, weight());
    }
    for (boolean s : selected) if (s) count++;
    summary.setText(
        count
            + " of "
            + selected.length
            + " letters selected"
            + (count == 0 ? " · select letters first" : " · highlighted in mint"));
    pageLabel.setText(
        "Page " + (page + 1) + " / " + Math.max(1, (selected.length + PAGE_SIZE - 1) / PAGE_SIZE));
  }

  private void customColor() {
    LinearLayout body = column();
    body.setPadding(dp(20), 0, dp(20), 0);
    TextView sample = label("", 20);
    body.addView(sample);
    int[] rgb = {255, 69, 69};
    Runnable update =
        () -> {
          int color = Color.rgb(rgb[0], rgb[1], rgb[2]);
          sample.setText(String.format(Locale.ROOT, "#%06X", color & 0xffffff));
          sample.setBackgroundColor(color);
          sample.setTextColor(rgb[0] + rgb[1] + rgb[2] > 380 ? Color.BLACK : Color.WHITE);
        };
    for (int i = 0; i < 3; i++) {
      int channel = i;
      body.addView(label(new String[] {"Red", "Green", "Blue"}[i], 16));
      SeekBar slider = new SeekBar(getContext());
      slider.setMax(255);
      slider.setProgress(rgb[i]);
      slider.setContentDescription(new String[] {"Red", "Green", "Blue"}[i] + " intensity");
      slider.setOnSeekBarChangeListener(
          new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {}

            public void onStopTrackingTouch(SeekBar s) {}

            public void onProgressChanged(SeekBar s, int value, boolean user) {
              rgb[channel] = value;
              update.run();
            }
          });
      body.addView(slider);
    }
    update.run();
    AlertDialog picker =
        new AlertDialog.Builder(getContext())
            .setTitle("Custom color")
            .setView(body)
            .setNegativeButton("Cancel", null)
            .setPositiveButton(
                "Use color",
                (d, w) -> {
                  apply(Color.rgb(rgb[0], rgb[1], rgb[2]));
                  render();
                })
            .create();
    picker.getWindow().addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
    picker.show();
  }

  private LinearLayout column() {
    LinearLayout v = new LinearLayout(getContext());
    v.setOrientation(LinearLayout.VERTICAL);
    return v;
  }

  private LinearLayout row() {
    LinearLayout v = new LinearLayout(getContext());
    v.setOrientation(LinearLayout.HORIZONTAL);
    return v;
  }

  private LinearLayout.LayoutParams weight() {
    return new LinearLayout.LayoutParams(0, -2, 1);
  }

  private int dp(int value) {
    return Math.round(value * getContext().getResources().getDisplayMetrics().density);
  }

  private TextView label(String text, int size) {
    TextView v = new TextView(getContext());
    v.setText(text);
    v.setTextSize(size);
    v.setTextColor(Color.WHITE);
    return v;
  }

  private Button button(String text, Runnable action) {
    Button b = new Button(getContext());
    b.setText(text);
    b.setAllCaps(false);
    b.setMinHeight(dp(48));
    b.setOnClickListener(v -> action.run());
    return b;
  }
}
