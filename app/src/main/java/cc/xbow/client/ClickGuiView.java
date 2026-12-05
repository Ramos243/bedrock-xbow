package cc.xbow.client;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import cc.xbow.core.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Click GUI in the Arsenal "Crimson Glass" theme. Closed: a small launcher button (touches pass through
 * everywhere else). Open: Combat panel with the Xbow Cart card, expandable settings, live state line and
 * an EXECUTAR button when Trigger = Button.
 */
final class ClickGuiView extends View {
    // ArsenalTheme.java
    static final int BG = 0xFF0A0608, PANEL = 0xFF140C0E, ELEV = 0xFF1C1214, HOVER = 0xFF26181A, HAIR = 0xFF3A1F22,
            ACCENT = 0xFFE11D48, SOFT = 0xFF7F1D2D, GLOW = 0x40E11D48, TXT = 0xFFF5E8EA, TXT2 = 0xFFA8878D,
            DIM = 0xFF5A3E42, DIV = 0xFF251619;

    private interface Action { void run(float x); }
    private static final class Region {
        final RectF r; final Action tap; final Action drag;
        Region(RectF r, Action tap, Action drag) { this.r = r; this.tap = tap; this.drag = drag; }
    }

    private final XbowCartModule module;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Region> regions = new ArrayList<>();
    private final float d;
    private final int slop;
    private boolean open, expanded;
    private float scroll, maxScroll, downX, downY, lastY;
    private boolean scrolling;
    private Region active;
    private final RectF launcher = new RectF(), panel = new RectF();

    ClickGuiView(Context c, XbowCartModule module) {
        super(c);
        this.module = module;
        d = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setClickable(false);
    }

    void setOpen(boolean o) { open = o; invalidate(); }

    // ---------------------------------------------------------------------------------- touch
    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                boolean hitLauncher = launcher.contains(x, y);
                boolean hitPanel = open && panel.contains(x, y);
                if (!hitLauncher && !hitPanel) return false;      // let the game receive the touch
                downX = x; downY = y; lastY = y; scrolling = false; active = null;
                if (hitPanel) for (Region r : regions) if (r.r.contains(x, y)) { active = r; break; }
                return true;
            }
            case MotionEvent.ACTION_MOVE -> {
                if (active != null && active.drag != null) { active.drag.run(x); invalidate(); return true; }
                if (Math.abs(y - downY) > slop) scrolling = true;
                if (scrolling && open) {
                    scroll = Math.max(0, Math.min(maxScroll, scroll - (y - lastY)));
                    lastY = y; invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP -> {
                if (!scrolling) {
                    if (launcher.contains(downX, downY)) open = !open;
                    else if (active != null && active.tap != null) active.tap.run(x);
                    invalidate();
                }
                active = null;
                return true;
            }
            default -> { return true; }
        }
    }

    // ---------------------------------------------------------------------------------- draw
    @Override protected void onDraw(Canvas c) {
        regions.clear();
        float w = getWidth(), h = getHeight();
        drawLauncher(c, w, h);
        drawHud(c, w);
        if (!open) { panel.setEmpty(); return; }

        float pw = Math.min(w - 24 * d, 380 * d), ph = Math.min(h - 24 * d, 540 * d);
        panel.set((w - pw) / 2f, (h - ph) / 2f, (w + pw) / 2f, (h + ph) / 2f);
        fill(c, panel, PANEL, 12 * d);
        stroke(c, panel, HAIR, 12 * d);

        // header
        float hy = panel.top, hh = 40 * d;
        p.setColor(ACCENT); c.drawRoundRect(panel.left + 12 * d, hy + 12 * d, panel.left + 16 * d, hy + hh - 10 * d, 2 * d, 2 * d, p);
        text(c, "COMBAT", panel.left + 24 * d, hy + hh / 2f + 5 * d, 14, TXT, true);
        RectF close = new RectF(panel.right - 40 * d, hy, panel.right, hy + hh);
        text(c, "\u00D7", close.centerX() - 5 * d, hy + hh / 2f + 7 * d, 22, TXT2, false);
        regions.add(new Region(close, x -> open = false, null));
        divider(c, panel.left, panel.right, hy + hh);

        // footer height reserved for status / button
        boolean btn = module.trigger.is("Button");
        float fh = (btn ? 92 : 52) * d;
        RectF body = new RectF(panel.left, hy + hh, panel.right, panel.bottom - fh);

        c.save();
        c.clipRect(body);
        float y = body.top + 10 * d - scroll;
        float cardX = body.left + 10 * d, cardR = body.right - 10 * d;

        // module card
        RectF card = new RectF(cardX, y, cardR, y + 54 * d);
        fill(c, card, module.isEnabled() ? 0xFF2A1218 : ELEV, 8 * d);
        if (module.isEnabled()) stroke(c, card, SOFT, 8 * d);
        text(c, module.name, card.left + 14 * d, card.top + 23 * d, 14, TXT, true);
        text(c, ellipsize(module.description, 36), card.left + 14 * d, card.top + 42 * d, 10, TXT2, false);
        RectF chev = new RectF(card.right - 44 * d, card.top, card.right, card.bottom);
        text(c, expanded ? "\u25B2" : "\u25BC", chev.centerX() - 6 * d, chev.centerY() + 5 * d, 12, TXT2, false);
        RectF pill = new RectF(card.right - 92 * d, card.centerY() - 10 * d, card.right - 50 * d, card.centerY() + 10 * d);
        drawSwitch(c, pill, module.isEnabled());
        regions.add(new Region(chev, x -> expanded = !expanded, null));
        regions.add(new Region(new RectF(card.left, card.top, pill.right + 4 * d, card.bottom), x -> module.toggle(), null));
        y = card.bottom + 8 * d;

        if (expanded) {
            for (Setting s : module.settings()) {
                if (!s.isVisible()) continue;
                RectF row = new RectF(cardX + 6 * d, y, cardR - 6 * d, y + 40 * d);
                fill(c, row, PANEL, 6 * d);
                if (s instanceof BooleanSetting b) {
                    text(c, b.name, row.left + 10 * d, row.centerY() + 5 * d, 12, TXT, false);
                    RectF sw = new RectF(row.right - 50 * d, row.centerY() - 9 * d, row.right - 10 * d, row.centerY() + 9 * d);
                    drawSwitch(c, sw, b.isOn());
                    regions.add(new Region(row, x -> b.toggle(), null));
                } else if (s instanceof ChoiceSetting ch) {
                    text(c, ch.name, row.left + 10 * d, row.centerY() + 5 * d, 12, TXT, false);
                    RectF v = new RectF(row.right - 110 * d, row.top + 7 * d, row.right - 8 * d, row.bottom - 7 * d);
                    fill(c, v, HOVER, 6 * d);
                    textCentered(c, ch.get(), v, 11, ACCENT);
                    regions.add(new Region(row, x -> ch.next(), null));
                } else if (s instanceof DoubleSetting ds) {
                    row.bottom = row.top + 52 * d;
                    fill(c, row, PANEL, 6 * d);
                    text(c, ds.name, row.left + 10 * d, row.top + 20 * d, 12, TXT, false);
                    String val = fmt(ds);
                    float tw = measure(val, 11);
                    text(c, val, row.right - 10 * d - tw, row.top + 20 * d, 11, ACCENT, false);
                    float tx0 = row.left + 12 * d, tx1 = row.right - 12 * d, ty = row.top + 38 * d;
                    p.setColor(DIV); c.drawRoundRect(tx0, ty - 2 * d, tx1, ty + 2 * d, 2 * d, 2 * d, p);
                    float f = (float) ((ds.getValue() - ds.min) / (ds.max - ds.min));
                    p.setColor(ACCENT); c.drawRoundRect(tx0, ty - 2 * d, tx0 + (tx1 - tx0) * f, ty + 2 * d, 2 * d, 2 * d, p);
                    p.setColor(TXT); c.drawCircle(tx0 + (tx1 - tx0) * f, ty, 6 * d, p);
                    Action set = x -> { float k = Math.max(0, Math.min(1, (x - tx0) / (tx1 - tx0))); ds.set(ds.min + k * (ds.max - ds.min)); };
                    RectF hit = new RectF(row.left, row.top + 24 * d, row.right, row.bottom);
                    regions.add(new Region(hit, set, set));
                }
                y = row.bottom + 5 * d;
            }
        }
        maxScroll = Math.max(0, (y + scroll) - body.bottom + 10 * d);
        c.restore();

        // footer: live status
        float fy = panel.bottom - fh;
        divider(c, panel.left, panel.right, fy);
        String st = "estado: " + module.state().name().toLowerCase(Locale.ROOT);
        text(c, st, panel.left + 14 * d, fy + 20 * d, 11, module.state() == XbowCartState.IDLE ? TXT2 : ACCENT, true);
        String info = Loader.status();
        text(c, ellipsize(info, 46), panel.left + 14 * d, fy + 38 * d, 10, Loader.nativeOk() ? TXT2 : DIM, false);
        if (btn) {
            RectF b = new RectF(panel.left + 14 * d, fy + 46 * d, panel.right - 14 * d, panel.bottom - 10 * d);
            fill(c, b, module.isEnabled() ? ACCENT : SOFT, 8 * d);
            textCentered(c, "EXECUTAR", b, 13, TXT);
            regions.add(new Region(b, x -> module.buttonPressed = true, null));
        }
    }

    private void drawLauncher(Canvas c, float w, float h) {
        float s = 40 * d;
        launcher.set(w - s - 10 * d, 64 * d, w - 10 * d, 64 * d + s);
        p.setColor(module.state() == XbowCartState.IDLE ? ELEV : ACCENT);
        c.drawRoundRect(launcher, 10 * d, 10 * d, p);
        stroke(c, launcher, HAIR, 10 * d);
        textCentered(c, "A", launcher, 16, TXT);
    }

    private void drawHud(Canvas c, float w) {
        if (module.state() == XbowCartState.IDLE || open) return;
        String t = "XBOW  " + module.state().name();
        float tw = measure(t, 12) + 20 * d;
        RectF r = new RectF((w - tw) / 2f, 10 * d, (w + tw) / 2f, 36 * d);
        fill(c, r, 0xCC140C0E, 8 * d);
        stroke(c, r, SOFT, 8 * d);
        textCentered(c, t, r, 12, ACCENT);
    }

    // ---------------------------------------------------------------------------------- draw utils
    private void drawSwitch(Canvas c, RectF r, boolean on) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(on ? ACCENT : HOVER);
        c.drawRoundRect(r, r.height() / 2f, r.height() / 2f, p);
        p.setColor(TXT);
        float cx = on ? r.right - r.height() / 2f : r.left + r.height() / 2f;
        c.drawCircle(cx, r.centerY(), r.height() / 2f - 3 * d, p);
    }
    private void fill(Canvas c, RectF r, int color, float rad) { p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawRoundRect(r, rad, rad, p); }
    private void stroke(Canvas c, RectF r, int color, float rad) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d); p.setColor(color); c.drawRoundRect(r, rad, rad, p); p.setStyle(Paint.Style.FILL);
    }
    private void divider(Canvas c, float x0, float x1, float y) { p.setStyle(Paint.Style.FILL); p.setColor(DIV); c.drawRect(x0, y, x1, y + d, p); }
    private void text(Canvas c, String s, float x, float y, float sp, int color, boolean bold) {
        p.setStyle(Paint.Style.FILL); p.setColor(color); p.setTextSize(sp * d);
        p.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        c.drawText(s, x, y, p);
    }
    private void textCentered(Canvas c, String s, RectF r, float sp, int color) {
        p.setStyle(Paint.Style.FILL); p.setColor(color); p.setTextSize(sp * d); p.setTypeface(Typeface.DEFAULT_BOLD);
        float tw = p.measureText(s);
        c.drawText(s, r.centerX() - tw / 2f, r.centerY() + sp * d * 0.35f, p);
    }
    private float measure(String s, float sp) { p.setTextSize(sp * d); p.setTypeface(Typeface.DEFAULT); return p.measureText(s); }
    private static String ellipsize(String s, int max) { return s.length() <= max ? s : s.substring(0, max - 1) + "\u2026"; }
    private static String fmt(DoubleSetting s) {
        return s.step >= 1 ? String.valueOf((long) Math.round(s.getValue())) : String.format(Locale.ROOT, "%.3f", s.getValue());
    }
}
