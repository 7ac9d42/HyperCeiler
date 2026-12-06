package android.graphics.drawable;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Rect;

public abstract class Drawable {
    private final Rect bounds = new Rect();
    private boolean visible = true;
    public Object getCallback() { return null; }
    public void setCallback(Object value) { }
    public Rect getBounds() { return bounds; }
    public void setBounds(Rect rect) { setBounds(rect.getLeft(), rect.getTop(), rect.getRight(), rect.getBottom()); }
    public void setBounds(int l, int t, int r, int b) { bounds.set(l, t, r, b); onBoundsChange(bounds); }
    protected void onBoundsChange(Rect rect) { }
    public boolean isVisible() { return visible; }
    public boolean setVisible(boolean value, boolean restart) { boolean changed = visible != value; visible = value; return changed; }
    public void invalidateSelf() { }
    public abstract void draw(Canvas canvas);
    public int getAlpha() { return 255; }
    public void setAlpha(int alpha) { }
    public ColorFilter getColorFilter() { return null; }
    public void setColorFilter(ColorFilter colorFilter) { }
    public int getOpacity() { return -3; }
}
