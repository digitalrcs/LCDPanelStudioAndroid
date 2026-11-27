package com.digitalrcs.lcdpanel;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.ArrayDeque;

/** Touch canvas with per-stroke undo and a nearest-neighbor preview. */
public final class PixelView extends View {
  private Bitmap bitmap;
  private Movie movie;
  private long animationStart;
  private final Paint paint = new Paint();
  private final ArrayDeque<Bitmap> undo = new ArrayDeque<>();
  private final RectF rect = new RectF();
  private int previousX = -1, previousY = -1;
  public boolean editable;
  public int color = Color.CYAN;
  public Runnable changed;

  public PixelView(Context c) {
    super(c);
    setContentDescription("Panel pixel canvas. Drag to draw when the Draw tab is selected.");
    setLayerType(View.LAYER_TYPE_SOFTWARE, null);
  }

  public Bitmap bitmap() {
    return bitmap;
  }

  public void setBitmap(Bitmap b) {
    movie = null;
    bitmap = b.copy(Bitmap.Config.ARGB_8888, true);
    undo.clear();
    invalidate();
  }

  public void setArtwork(Artwork artwork) {
    setBitmap(artwork.preview);
    if (artwork.resource.length > 6
        && artwork.resource[0] == 'G'
        && artwork.resource[1] == 'I'
        && artwork.resource[2] == 'F') {
      movie = Movie.decodeByteArray(artwork.resource, 0, artwork.resource.length);
      animationStart = android.os.SystemClock.uptimeMillis();
    }
    invalidate();
  }

  public void clear() {
    if (bitmap == null) return;
    remember();
    bitmap.eraseColor(Color.BLACK);
    invalidate();
    notifyChanged();
  }

  public void undo() {
    if (!undo.isEmpty()) {
      bitmap = undo.pop();
      invalidate();
      notifyChanged();
    }
  }

  private void remember() {
    undo.push(bitmap.copy(Bitmap.Config.ARGB_8888, true));
    if (undo.size() > 20) undo.removeLast().recycle();
  }

  private void notifyChanged() {
    if (changed != null) changed.run();
  }

  @Override
  protected void onDraw(Canvas c) {
    super.onDraw(c);
    c.drawColor(Color.rgb(5, 10, 12));
    if (bitmap == null) return;
    float scale =
        Math.min((getWidth() - 24f) / bitmap.getWidth(), (getHeight() - 24f) / bitmap.getHeight());
    float w = bitmap.getWidth() * scale, h = bitmap.getHeight() * scale;
    rect.set(
        (getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
    paint.setFilterBitmap(false);
    paint.setAlpha(255);
    c.drawBitmap(bitmap, null, rect, paint);
    if (movie != null && !editable) {
      int duration = Math.max(1, movie.duration());
      movie.setTime((int) ((android.os.SystemClock.uptimeMillis() - animationStart) % duration));
      int saved = c.save();
      c.translate(rect.left, rect.top);
      c.scale(scale, scale);
      paint.setColor(Color.BLACK);
      c.drawRect(0, 0, bitmap.getWidth(), bitmap.getHeight(), paint);
      movie.draw(c, 0, 0);
      c.restoreToCount(saved);
      if (isShown()) postInvalidateDelayed(33);
    }
    if (editable && scale >= 6) {
      paint.setColor(0x335e7c81);
      paint.setStrokeWidth(1);
      for (int x = 0; x <= bitmap.getWidth(); x++)
        c.drawLine(rect.left + x * scale, rect.top, rect.left + x * scale, rect.bottom, paint);
      for (int y = 0; y <= bitmap.getHeight(); y++)
        c.drawLine(rect.left, rect.top + y * scale, rect.right, rect.top + y * scale, paint);
    }
  }

  @Override
  public boolean onTouchEvent(android.view.MotionEvent e) {
    if (!editable || bitmap == null) return false;
    int action = e.getActionMasked();
    if (action == MotionEvent.ACTION_DOWN) {
      if (!rect.contains(e.getX(), e.getY())) return false;
      remember();
      getParent().requestDisallowInterceptTouchEvent(true);
      previousX = previousY = -1;
    }
    if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
      int
          x =
              Math.max(
                  0,
                  Math.min(
                      bitmap.getWidth() - 1,
                      (int) ((e.getX() - rect.left) * bitmap.getWidth() / rect.width()))),
          y =
              Math.max(
                  0,
                  Math.min(
                      bitmap.getHeight() - 1,
                      (int) ((e.getY() - rect.top) * bitmap.getHeight() / rect.height())));
      Paint p = new Paint();
      p.setColor(color);
      p.setStrokeWidth(1);
      Canvas c = new Canvas(bitmap);
      if (previousX >= 0) c.drawLine(previousX + .5f, previousY + .5f, x + .5f, y + .5f, p);
      bitmap.setPixel(x, y, color);
      previousX = x;
      previousY = y;
      invalidate();
    }
    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
      getParent().requestDisallowInterceptTouchEvent(false);
      previousX = previousY = -1;
      notifyChanged();
      performClick();
    }
    return true;
  }

  @Override
  public boolean performClick() {
    super.performClick();
    return true;
  }
}
