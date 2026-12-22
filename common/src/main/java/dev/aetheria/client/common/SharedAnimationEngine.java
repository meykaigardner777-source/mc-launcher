package dev.aetheria.client.common;

import java.util.*;

public final class SharedAnimationEngine {
    public static final String[] MENU_ANIM_MODES = {"off", "pushback", "kebab", "gooey", "fold_down", "btn_panel", "palette"};
    public static final String[] BAR_ANIM_MODES = {"off", "3d_flip", "glow_trail", "particle_gather", "elastic_string", "seesaw_tilt", "slot_reel"};

    private SharedAnimationEngine() {}

    public static boolean animsEnabled() {
        return ClientConfig.get().cachedUiAnims;
    }

    public static float animSpeed() {
        return (float) Math.max(0.5, ClientConfig.get().getDouble("ui_anim_speed", 1.0));
    }

    public static float clamp01(float v) {
        return v < 0.0F ? 0.0F : (v > 1.0F ? 1.0F : v);
    }

    public static float easeOutCubic(float t) {
        float u = 1.0F - clamp01(t);
        return 1.0F - u * u * u;
    }

    public static float easeInOutCubic(float t) {
        t = clamp01(t);
        return t < 0.5F ? 4.0F * t * t * t : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 3) * 0.5F;
    }

    public static String menuMode() {
        String m = ClientConfig.get().cachedMenuAnimMode;
        if (m == null || m.isEmpty() || "smart_mix".equalsIgnoreCase(m)) return "pushback";
        return m.toLowerCase();
    }

    public static String barMode() {
        String m = ClientConfig.get().cachedBarAnimMode;
        if (m == null || m.isEmpty() || "smart_mix".equalsIgnoreCase(m)) return "glow_trail";
        return m.toLowerCase();
    }

    public static boolean isMenuMode(String mode) {
        return animsEnabled() && mode.equalsIgnoreCase(menuMode());
    }

    public static void drawChevron(UiBridge.UiDraw g, float cx, float cy, float size, int dir, int col) {
        // dir: 0 = down, 1 = right, 2 = up
        int ix = Math.round(cx), iy = Math.round(cy);
        int s = Math.max(2, Math.round(size));
        if (dir == 1) {
            g.drawLine(ix - s / 2, iy - s, ix + s / 2, iy, 1, col);
            g.drawLine(ix + s / 2, iy, ix - s / 2, iy + s, 1, col);
        } else if (dir == 2) {
            g.drawLine(ix - s, iy + s / 2, ix, iy - s / 2, 1, col);
            g.drawLine(ix, iy - s / 2, ix + s, iy + s / 2, 1, col);
        } else {
            g.drawLine(ix - s, iy - s / 2, ix, iy + s / 2, 1, col);
            g.drawLine(ix, iy + s / 2, ix + s, iy - s / 2, 1, col);
        }
    }

    public static void drawBrandLogo(UiBridge.UiDraw g, int x, int y, boolean compact, int accent, int textCol) {
        if (compact) {
            int cx = x + 6, cy = y + 6;
            g.drawLine(cx, y + 1, x + 11, cy, 1, accent);
            g.drawLine(x + 11, cy, cx, y + 11, 1, accent);
            g.drawLine(cx, y + 11, x + 1, cy, 1, accent);
            g.drawLine(x + 1, cy, cx, y + 1, 1, accent);
            g.drawLine(cx, y + 3, x + 4, y + 9, 1, textCol);
            g.drawLine(cx, y + 3, x + 8, y + 9, 1, textCol);
            g.fill(x + 4, y + 7, x + 9, y + 8, accent);
            g.text("AETHERIA", x + 15, y + 3, textCol, false);
        } else {
            int cx = x + 9, cy = y + 9;
            g.drawGlowOrb(cx, cy, 10.0F, accent, 0.28F);
            g.drawLine(cx, y + 1, x + 17, cy, 1, accent);
            g.drawLine(x + 17, cy, cx, y + 17, 1, accent);
            g.drawLine(cx, y + 17, x + 1, cy, 1, accent);
            g.drawLine(x + 1, cy, cx, y + 1, 1, accent);
            g.drawLine(cx, y + 4, x + 5, y + 13, 1, textCol);
            g.drawLine(cx, y + 4, x + 13, y + 13, 1, textCol);
            g.fill(x + 6, y + 10, x + 13, y + 11, accent);
            g.text("A E T H E R I A", x + 23, y + 5, textCol, true);
        }
    }

    public static boolean isBarMode(String mode) {
        return animsEnabled() && mode.equalsIgnoreCase(barMode());
    }

    // =========================================================================
    // 1. PUSHBACK: Outgoing page shrinks back & slides right, revealing menu
    // =========================================================================
    public static final class PushbackState {
        private float t = 0.0F;
        private boolean open = false;

        public void setOpen(boolean open) {
            if (!isMenuMode("pushback")) { this.open = false; this.t = 0.0F; return; }
            this.open = open;
        }
        public void snap(boolean open) { this.open = open; this.t = open ? 1.0F : 0.0F; }
        public void step(float dt) {
            if (!isMenuMode("pushback")) { t = 0.0F; open = false; return; }
            float target = open ? 1.0F : 0.0F;
            t += (target - t) * Math.min(1.0F, dt * 13.0F * animSpeed());
            if (Math.abs(target - t) < 0.002F) t = target;
        }
        public boolean isActive() { return isMenuMode("pushback") && t > 0.004F; }
        public float progress() { return easeOutCubic(t); }
        public float outScale() { return 1.0F - 0.11F * progress(); }
        public float outShiftX(int width) { return width * 0.14F * progress(); }
        public float inShiftX(int width) { return -width * 0.07F * (1.0F - progress()); }
        public int backdropDimAlpha() { return Math.round(115.0F * progress()); }

        public void pushBackground(UiBridge.UiDraw g, int cx, int cy, int w, int h) {
            if (!isActive()) return;
            float sc = outScale(), sx = outShiftX(w);
            float px = cx + w * 0.5F, py = cy + h * 0.5F;
            g.pushTransformMatrix(px + sx, py, 0.0F, sc, sc);
        }
        public void popBackground(UiBridge.UiDraw g) {
            if (isActive()) g.popTransform();
        }
    }

    // =========================================================================
    // 2. KEBAB POPOVER: 3 dots fly out & morph into popover action icons
    // =========================================================================
    public static final class KebabItem {
        public final String id, label, iconId;
        public final int color;
        public KebabItem(String id, String label, String iconId, int color) {
            this.id = id; this.label = label; this.iconId = iconId; this.color = color;
        }
    }

    public static final class KebabPopoverState {
        private boolean open = false;
        private float t = 0.0F;
        private final List<KebabItem> items = new ArrayList<KebabItem>();

        public void setItems(List<KebabItem> list) {
            items.clear();
            if (list != null) items.addAll(list);
        }
        public boolean isOpen() { return open; }
        public void toggle() { setOpen(!open); }
        public void close() { setOpen(false); }
        public void setOpen(boolean open) {
            this.open = open;
            if (!animsEnabled()) this.t = open ? 1.0F : 0.0F;
        }
        public void step(float dt) {
            float target = open ? 1.0F : 0.0F;
            if (!animsEnabled()) { t = target; return; }
            t += (target - t) * Math.min(1.0F, dt * 14.0F * animSpeed());
            if (Math.abs(target - t) < 0.002F) t = target;
        }

        public String renderOrClick(UiBridge.UiDraw g, int bx, int by, int bw, int bh, int popW, boolean alignRight,
                                    int mx, int my, boolean click, int accent, int menuRad) {
            boolean bHov = mx >= bx && mx <= bx + bw && my >= by && my <= by + bh;
            if (!click) {
                g.drawGlassCard(bx, by, bw, bh, Math.min(6, bw / 2), open ? ClientState.withAlpha(accent, 42) : (bHov ? 0xFF20222E : 0xFF161822), open || bHov ? accent : ClientState.UI_BORDER);
                float dotFade = 1.0F - clamp01(t * 2.4F);
                if (dotFade > 0.04F) {
                    int dc = ClientState.scaleAlpha(open ? accent : ClientState.UI_TEXT, dotFade);
                    int dcx = bx + bw / 2, dcy = by + bh / 2;
                    g.drawCircleFilled(dcx, dcy - 4, 1, dc);
                    g.drawCircleFilled(dcx, dcy, 1, dc);
                    g.drawCircleFilled(dcx, dcy + 4, 1, dc);
                }
            } else if (bHov) {
                g.playClickSound();
                toggle();
                return "__TOGGLE__";
            }

            if (t <= 0.015F || items.isEmpty()) return null;
            int rowH = 22, pad = 6;
            int popH = pad * 2 + items.size() * rowH;
            int px = alignRight ? (bx + bw - popW) : bx;
            int py = by + bh + 4;
            float e = easeOutCubic(t);
            float popReveal = clamp01((t - 0.12F) / 0.88F);

            if (!click) {
                if (popReveal > 0.02F) {
                    int pwNow = Math.max(bw, Math.round(popW * e));
                    int phNow = Math.max(bh, Math.round(popH * e));
                    int rx = alignRight ? (bx + bw - pwNow) : px;
                    g.drawSoftShadow(rx, py, pwNow, phNow, Math.max(5, menuRad));
                    g.drawGlassCard(rx, py, pwNow, phNow, Math.max(5, menuRad), ClientState.scaleAlpha(0xF010121C, popReveal), ClientState.scaleAlpha(accent, popReveal * 0.85F));
                }
                int dotCx = bx + bw / 2, dotCy = by + bh / 2;
                for (int i = 0; i < items.size(); i++) {
                    KebabItem it = items.get(i);
                    float localT = clamp01((t - i * 0.045F) / 0.78F);
                    float le = easeOutCubic(localT);
                    int iy = py + pad + i * rowH;
                    int targetIx = px + 14, targetIy = iy + rowH / 2;
                    float arc = (float) Math.sin(localT * Math.PI) * (alignRight ? -12.0F : 12.0F);
                    float curX = dotCx + (targetIx - dotCx) * le + arc;
                    float curY = (dotCy + (i - 1) * 4.0F) + (targetIy - (dotCy + (i - 1) * 4.0F)) * le;
                    boolean rHov = open && mx >= px + 4 && mx <= px + popW - 4 && my >= iy && my <= iy + rowH - 2;
                    if (localT > 0.45F) {
                        float rowAlpha = clamp01((localT - 0.45F) / 0.55F);
                        if (rHov) g.drawRoundedRect(px + 4, iy, popW - 8, rowH - 2, 4, ClientState.scaleAlpha(ClientState.withAlpha(accent, 42), rowAlpha));
                        g.text(it.label, px + 26, iy + 6, ClientState.scaleAlpha(rHov ? accent : ClientState.UI_TEXT, rowAlpha), false);
                    }
                    int icCol = it.color != 0 ? it.color : accent;
                    if (localT < 0.55F) {
                        g.drawGlowOrb(curX, curY, 2.0F + localT * 4.0F, icCol, 0.9F);
                    } else {
                        float sc = 0.65F + 0.25F * clamp01((localT - 0.55F) / 0.45F);
                        g.drawModIcon(it.iconId, Math.round(curX - 7 * sc), Math.round(curY - 7 * sc), sc, rHov ? 0xFFFFFFFF : icCol);
                    }
                }
            } else if (open) {
                if (mx < px || mx > px + popW || my < py || my > py + popH) {
                    close();
                    return "__CLOSE__";
                }
                for (int i = 0; i < items.size(); i++) {
                    int iy = py + pad + i * rowH;
                    if (mx >= px + 4 && mx <= px + popW - 4 && my >= iy && my <= iy + rowH - 2) {
                        g.playClickSound();
                        close();
                        return items.get(i).id;
                    }
                }
                return "__CLOSE__";
            }
            return null;
        }
    }

    // =========================================================================
    // 3. GOOEY MENU: Round buttons split off the main circle like liquid drops
    // =========================================================================
    public static final class GooeyMenuState {
        private boolean open = false;
        private float t = 0.0F;
        private final List<KebabItem> items = new ArrayList<KebabItem>();

        public void setItems(List<KebabItem> list) { items.clear(); if (list != null) items.addAll(list); }
        public boolean isOpen() { return open; }
        public void toggle() { open = !open; if (!animsEnabled()) t = open ? 1.0F : 0.0F; }
        public void close() { open = false; if (!animsEnabled()) t = 0.0F; }
        public void step(float dt) {
            float target = open ? 1.0F : 0.0F;
            if (!animsEnabled()) { t = target; return; }
            t += (target - t) * Math.min(1.0F, dt * 13.5F * animSpeed());
            if (Math.abs(target - t) < 0.002F) t = target;
        }

        public String renderOrClick(UiBridge.UiDraw g, int fabX, int fabY, int fabR, int childR, boolean verticalUp,
                                    int mx, int my, boolean click, int accent, int accentFg) {
            boolean fabHov = Math.hypot(mx - fabX, my - fabY) <= fabR + 2;
            int n = items.size();
            if (t > 0.015F && n > 0) {
                for (int i = 0; i < n; i++) {
                    KebabItem it = items.get(i);
                    float localT = clamp01((t - i * 0.055F) / 0.78F);
                    float e = easeOutCubic(localT);
                    float dist = (fabR + childR + 9 + i * (childR * 2 + 8)) * e;
                    float cx = verticalUp ? fabX : (float) (fabX - Math.cos(i * (Math.PI * 0.5 / Math.max(1, n - 1))) * dist);
                    float cy = verticalUp ? (fabY - dist) : (float) (fabY - Math.sin(i * (Math.PI * 0.5 / Math.max(1, n - 1))) * dist);
                    int icx = Math.round(cx), icy = Math.round(cy);
                    boolean cHov = open && Math.hypot(mx - icx, my - icy) <= childR + 3;

                    if (click && cHov) {
                        g.playClickSound();
                        close();
                        return it.id;
                    }
                    if (!click && localT > 0.02F) {
                        int dropBg = cHov ? accent : 0xEE181B26;
                        if (localT < 0.78F) {
                            g.drawGooeyBridge(fabX, fabY, fabR * 0.88F, cx, cy, childR * 0.90F, ClientState.withAlpha(accent, 195));
                        }
                        g.drawCircleFilled(icx, icy, childR + 1, ClientState.withAlpha(accent, cHov ? 230 : 120));
                        g.drawCircleFilled(icx, icy, childR, dropBg);
                        g.drawModIcon(it.iconId, icx - 6, icy - 6, 0.75F, cHov ? accentFg : (it.color != 0 ? it.color : ClientState.UI_TEXT));
                        if (cHov && localT > 0.75F) {
                            int lw = g.textWidth(it.label) + 10;
                            g.drawGlassCard(icx - childR - lw - 6, icy - 8, lw, 16, 5, 0xEC0D0F18, accent);
                            g.text(it.label, icx - childR - lw - 1, icy - 4, ClientState.UI_TEXT, false);
                        }
                    }
                }
            }
            if (!click) {
                g.drawGlowOrb(fabX, fabY, fabR * 1.12F, accent, fabHov || open ? 0.55F : 0.25F);
                g.drawCircleFilled(fabX, fabY, fabR, open ? 0xFF1C2030 : accent);
                g.drawCircle(fabX, fabY, fabR, 1, open ? accent : 0x55FFFFFF);
                String sym = open ? "x" : "+";
                g.text(sym, fabX - g.textWidth(sym) / 2, fabY - 4, open ? accent : accentFg, false);
            } else if (fabHov) {
                g.playClickSound();
                toggle();
                return "__TOGGLE__";
            } else if (open) {
                close();
            }
            return null;
        }
    }

    // =========================================================================
    // 4. FOLD DOWN: Rows unfold down one by one like folded paper (only when fold_down active!)
    // =========================================================================
    public static final class FoldDownController {
        private long startNs = System.nanoTime();
        private boolean forceActive = false;

        public FoldDownController() { this(false); }
        public FoldDownController(boolean forceActive) { this.forceActive = forceActive; }

        private boolean active() {
            return animsEnabled() && (forceActive || "fold_down".equals(menuMode()));
        }

        public void trigger() { startNs = System.nanoTime(); }

        public float rowProgress(int index) {
            if (!active()) return 1.0F;
            float elapsed = (System.nanoTime() - startNs) / 1_000_000_000.0F;
            float delay = Math.min(0.42F, index * 0.036F);
            float dur = 0.24F / animSpeed();
            return clamp01((elapsed - delay) / Math.max(0.04F, dur));
        }

        public int pushedHeight(int index, int fullH) {
            float p = rowProgress(index);
            if (p >= 0.995F) return fullH;
            float e = (float) Math.sin(p * Math.PI * 0.5);
            return Math.max(1, Math.round(fullH * e));
        }

        public boolean pushFold(UiBridge.UiDraw g, int x, int y, int fullH, int index) {
            float p = rowProgress(index);
            if (p >= 0.995F) return false;
            float e = Math.max(0.08F, (float) Math.sin(p * Math.PI * 0.5));
            g.pushTransform(0.0F, y * (1.0F - e), 1.0F, e);
            return true;
        }

        public void drawFoldCrease(UiBridge.UiDraw g, int x, int y, int w, int fullH, int index) {
            float p = rowProgress(index);
            if (p >= 0.995F) return;
            int a = Math.round((1.0F - p) * 105.0F);
            if (a > 3) g.fill(x, y, x + w, y + Math.max(2, fullH / 3), (a << 24));
        }
    }

    // =========================================================================
    // 5. BUTTON TO PANEL: "+ New" button grows smoothly into a full panel
    // =========================================================================
    public static final class ButtonPanelMorph {
        private boolean open = false;
        private float t = 0.0F;
        private int sx, sy, sw, sh, sr;

        public void openFrom(int btnX, int btnY, int btnW, int btnH, int btnR) {
            this.sx = btnX; this.sy = btnY; this.sw = Math.max(12, btnW); this.sh = Math.max(10, btnH); this.sr = btnR;
            this.open = true;
            if (!isMenuMode("btn_panel")) this.t = 1.0F;
        }
        public void close() {
            this.open = false;
            if (!isMenuMode("btn_panel")) this.t = 0.0F;
        }
        public void step(float dt) {
            float target = open ? 1.0F : 0.0F;
            if (!isMenuMode("btn_panel")) { t = target; return; }
            t += (target - t) * Math.min(1.0F, dt * 14.0F * animSpeed());
            if (Math.abs(target - t) < 0.002F) t = target;
        }
        public boolean isVisible() { return open || t > 0.02F; }
        public float contentAlpha() { return !isMenuMode("btn_panel") ? (open ? 1.0F : 0.0F) : clamp01((t - 0.22F) / 0.78F); }

        public int[] interpolateRect(int tx, int ty, int tw, int th, int tr) {
            if (!isMenuMode("btn_panel") || sw <= 0 || sh <= 0) return new int[]{tx, ty, tw, th, tr};
            float e = easeOutCubic(t);
            int cx = Math.round(sx + (tx - sx) * e);
            int cy = Math.round(sy + (ty - sy) * e);
            int cw = Math.round(sw + (tw - sw) * e);
            int ch = Math.round(sh + (th - sh) * e);
            int cr = Math.round(sr + (tr - sr) * e);
            return new int[]{cx, cy, cw, ch, cr};
        }
    }

    // =========================================================================
    // 7. 3D FLIP: Tapped icon flips over in 3D to glowing violet/cyan
    // =========================================================================
    public static final class Flip3DState {
        private final Map<String, Float> timers = new HashMap<String, Float>();

        public void trigger(String key) {
            if (!isBarMode("3d_flip")) return;
            timers.put(key, Float.valueOf(0.001F));
        }
        public void step(float dt) {
            if (timers.isEmpty()) return;
            Iterator<Map.Entry<String, Float>> it = timers.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, Float> e = it.next();
                float nv = e.getValue().floatValue() + dt * 2.5F * animSpeed();
                if (nv >= 1.0F) it.remove();
                else e.setValue(Float.valueOf(nv));
            }
        }
        public boolean isFlipping(String key) { return isBarMode("3d_flip") && timers.containsKey(key); }
        public float progress(String key) { Float f = timers.get(key); return f != null ? f.floatValue() : 1.0F; }
        public int flippedGlowColor(float t) {
            return ClientState.lerpColor(0xFFA855F7, 0xFF22D3EE, clamp01((t - 0.45F) / 0.55F));
        }
        public void drawModIconFlipped(UiBridge.UiDraw g, String key, String modId, int x, int y, float scale, int normalCol) {
            Float f = timers.get(key);
            if (f == null || !isBarMode("3d_flip")) {
                g.drawModIcon(modId, x, y, scale, normalCol);
                return;
            }
            float t = f.floatValue();
            double theta = t * Math.PI;
            float sx = Math.max(0.08F, Math.abs((float) Math.cos(theta)));
            float sy = 1.0F + (float) Math.sin(theta) * 0.14F;
            float cx = x + 8.0F * scale, cy = y + 8.0F * scale;
            boolean backFace = t >= 0.48F;
            int col = backFace ? flippedGlowColor(t) : normalCol;
            if (backFace) g.drawGlowOrb(cx, cy, 9.0F * scale, col, (float) Math.sin(t * Math.PI) * 0.85F);
            g.pushTransformMatrix(cx, cy, 0.0F, sx, sy);
            try { g.drawModIcon(modId, x, y, scale, col); }
            finally { g.popTransform(); }
        }
    }

    // =========================================================================
    // 8. GLOW TRAIL: Glowing comet streaks to new tab leaving a fading tail
    // =========================================================================
    public static final class GlowTrailState {
        private float sx, sy, ex, ey, t = 1.0F, fadeAfter = 0.0F;
        private int col = 0xFF22D3EE;
        private boolean init = false;

        public void syncAnchor(float ax, float ay, int color) {
            this.col = color;
            if (!init) {
                this.sx = ax; this.sy = ay; this.ex = ax; this.ey = ay;
                this.t = 1.0F; this.fadeAfter = 0.0F; this.init = true;
            }
        }
        public void moveTo(float nx, float ny, int color) {
            this.col = color;
            if (!init || !isBarMode("glow_trail")) {
                this.sx = nx; this.sy = ny; this.ex = nx; this.ey = ny;
                this.t = 1.0F; this.fadeAfter = 0.0F; this.init = true;
                return;
            }
            if (Math.hypot(nx - ex, ny - ey) < 2.0F) return;
            float curE = easeOutCubic(t);
            this.sx = this.sx + (this.ex - this.sx) * curE;
            this.sy = this.sy + (this.ey - this.sy) * curE;
            this.ex = nx; this.ey = ny;
            this.t = 0.0F;
            this.fadeAfter = 1.0F;
        }
        public void step(float dt) {
            if (t < 1.0F) t = Math.min(1.0F, t + dt * 4.2F * animSpeed());
            else if (fadeAfter > 0.0F) fadeAfter = Math.max(0.0F, fadeAfter - dt * 3.8F * animSpeed());
        }
        public void render(UiBridge.UiDraw g) {
            if (!init || !isBarMode("glow_trail") || (t >= 1.0F && fadeAfter <= 0.01F)) return;
            int nodes = 12;
            float headT = easeOutCubic(t);
            float dx = ex - sx, dy = ey - sy;
            float arcH = Math.min(16.0F, Math.max(3.0F, (float) Math.hypot(dx, dy) * 0.12F));
            int tailTint = ClientState.brightenArgb(col, 40);
            for (int i = nodes; i >= 0; i--) {
                float u = Math.max(0.0F, headT - i * 0.042F);
                float px = sx + dx * u;
                float py = sy + dy * u - (float) Math.sin(u * Math.PI) * arcH;
                float tailFade = (1.0F - i / (float) (nodes + 1)) * (t < 1.0F ? 1.0F : fadeAfter);
                float rad = (1.5F + (1.0F - i / (float) nodes) * 2.8F);
                int nodeCol = ClientState.lerpColor(col, tailTint, i / (float) nodes);
                g.drawGlowOrb(px, py, rad, nodeCol, tailFade * 0.78F);
            }
        }
    }

    // =========================================================================
    // 9. PARTICLE GATHER: Old button dissolves into particles & reforms on new
    // =========================================================================
    public static final class ParticleGatherState {
        private static final int COLS = 6, ROWS = 3, COUNT = COLS * ROWS;
        private final float[] ox = new float[COUNT], oy = new float[COUNT];
        private final float[] cx = new float[COUNT], cy = new float[COUNT];
        private final float[] tx = new float[COUNT], ty = new float[COUNT];
        private float t = 1.0F;
        private float anchorX, anchorY, anchorW = 24.0F, anchorH = 16.0F;
        private int col1 = 0xFF22D3EE, col2 = 0xFFFFFFFF;
        private boolean hasAnchor = false;

        public void syncAnchor(float x, float y, float w, float h) {
            if (!hasAnchor || (t >= 1.0F && Math.hypot(x - anchorX, y - anchorY) > 1.0F)) {
                anchorX = x; anchorY = y; anchorW = Math.max(8.0F, w); anchorH = Math.max(6.0F, h);
                hasAnchor = true;
            }
        }

        public void transitionTo(float nx, float ny, float nw, float nh, int accentCol) {
            this.col1 = accentCol;
            this.col2 = ClientState.brightenArgb(accentCol, 55);
            if (!hasAnchor || !isBarMode("particle_gather")) {
                anchorX = nx; anchorY = ny; anchorW = Math.max(8.0F, nw); anchorH = Math.max(6.0F, nh);
                hasAnchor = true;
                t = 1.0F;
                return;
            }
            if (Math.hypot((nx + nw * 0.5F) - (anchorX + anchorW * 0.5F), (ny + nh * 0.5F) - (anchorY + anchorH * 0.5F)) < 4.0F) return;

            float sx0 = anchorX, sy0 = anchorY, sw0 = anchorW, sh0 = anchorH;
            anchorX = nx; anchorY = ny; anchorW = Math.max(8.0F, nw); anchorH = Math.max(6.0F, nh);

            int idx = 0;
            for (int r = 0; r < ROWS; r++) {
                float vr = (r + 0.5F) / ROWS;
                for (int c = 0; c < COLS; c++) {
                    float uc = (c + 0.5F) / COLS;
                    ox[idx] = sx0 + sw0 * uc;
                    oy[idx] = sy0 + sh0 * vr;
                    tx[idx] = nx + nw * uc;
                    ty[idx] = ny + nh * vr;
                    float midX = (ox[idx] + tx[idx]) * 0.5F;
                    float midY = (oy[idx] + ty[idx]) * 0.5F;
                    float arc = ((r - 1) * 9.0F) + ((c % 2 == 0) ? -10.0F : 10.0F);
                    cx[idx] = midX + (uc - 0.5F) * 14.0F;
                    cy[idx] = midY + arc;
                    idx++;
                }
            }
            t = 0.0F;
        }

        public void step(float dt) {
            if (t < 1.0F) t = Math.min(1.0F, t + dt * 2.6F * animSpeed());
        }

        public void render(UiBridge.UiDraw g) {
            if (t >= 0.995F || !isBarMode("particle_gather")) return;
            float e = easeInOutCubic(t);
            float inv = 1.0F - e;
            float alpha = (float) Math.sin(t * Math.PI);
            for (int i = 0; i < COUNT; i++) {
                float px = inv * inv * ox[i] + 2.0F * inv * e * cx[i] + e * e * tx[i];
                float py = inv * inv * oy[i] + 2.0F * inv * e * cy[i] + e * e * ty[i];
                g.drawGlowOrb(px, py, 2.0F, (i % 2 == 0) ? col1 : col2, Math.max(0.25F, alpha));
            }
        }
    }

    // =========================================================================
    // 10. ELASTIC STRING: Plucked string over bar with sliding bead
    // =========================================================================
    public static final class ElasticStringState {
        private float barX0, barX1, stringY, tapX, oldBeadX, targetBeadX, beadX;
        private float pluckAge = 10.0F, slideT = 1.0F;
        private int col = 0xFF22D3EE;
        private boolean init = false;

        public void updateBounds(float x0, float x1, float y, float activeCenterX, int color) {
            this.barX0 = x0; this.barX1 = x1; this.stringY = y; this.col = color;
            if (!init) {
                this.beadX = activeCenterX; this.oldBeadX = activeCenterX; this.targetBeadX = activeCenterX;
                this.tapX = activeCenterX; this.init = true;
            }
        }
        public void pluck(float tapAtX, float newBeadX) {
            if (!isBarMode("elastic_string")) {
                this.beadX = newBeadX; this.targetBeadX = newBeadX; this.slideT = 1.0F;
                return;
            }
            this.tapX = tapAtX;
            this.oldBeadX = this.beadX;
            this.targetBeadX = newBeadX;
            this.pluckAge = 0.0F;
            this.slideT = 0.0F;
        }
        public void step(float dt) {
            if (!init) return;
            pluckAge += dt;
            if (slideT < 1.0F) {
                slideT = Math.min(1.0F, slideT + dt * 4.5F * animSpeed());
                beadX = oldBeadX + (targetBeadX - oldBeadX) * easeOutCubic(slideT);
            } else {
                beadX = targetBeadX;
            }
        }
        public void render(UiBridge.UiDraw g) {
            if (!init || barX1 <= barX0 + 8.0F || !isBarMode("elastic_string")) return;
            float amp = (pluckAge < 1.2F) ? (6.5F * (float) Math.exp(-5.0 * pluckAge) * (float) Math.sin(24.0 * pluckAge)) : 0.0F;
            int segs = 18;
            float len = barX1 - barX0;
            float spread = Math.max(18.0F, len * 0.22F);
            int prevX = Math.round(barX0), prevY = Math.round(stringY);
            for (int i = 1; i <= segs; i++) {
                float px = barX0 + (len * i) / segs;
                float edgeEnv = (float) Math.sin((i / (float) segs) * Math.PI);
                float dx = px - (slideT < 1.0F ? beadX : tapX);
                float disp = amp * edgeEnv * (float) Math.exp(-(dx * dx) / (2.0 * spread * spread));
                int nx = Math.round(px), ny = Math.round(stringY + disp);
                g.drawLine(prevX, prevY, nx, ny, 1, ClientState.withAlpha(col, 150));
                prevX = nx; prevY = ny;
            }
            float bdx = beadX - (slideT < 1.0F ? beadX : tapX);
            float bDisp = amp * (float) Math.exp(-(bdx * bdx) / (2.0 * spread * spread));
            g.drawGlowOrb(beadX, stringY + bDisp, 3.2F, col, 0.92F);
        }
    }

    // =========================================================================
    // 11. SEESAW TILT: Bar tilts in 3D toward tapped side, then springs back
    // =========================================================================
    public static final class SeesawTiltState {
        private float side = 0.0F, age = 10.0F;

        public void tap(float tapX, float barCenterX, float barHalfWidth) {
            if (!isBarMode("seesaw_tilt")) return;
            this.side = Math.max(-1.0F, Math.min(1.0F, (tapX - barCenterX) / Math.max(10.0F, barHalfWidth)));
            this.age = 0.0F;
        }
        public void step(float dt) { if (age < 2.0F) age += dt; }
        public float currentAngleRad() {
            if (!isBarMode("seesaw_tilt") || age >= 0.9F) return 0.0F;
            return side * 0.036F * (float) Math.exp(-6.5 * age) * (float) Math.cos(15.5 * age);
        }
        public boolean push(UiBridge.UiDraw g, float pivotX, float pivotY) {
            float ang = currentAngleRad();
            if (Math.abs(ang) < 0.0005F) return false;
            float sx = 1.0F - Math.min(0.03F, Math.abs(ang) * 0.45F);
            g.pushTransformMatrix(pivotX, pivotY, ang, sx, 1.0F);
            return true;
        }
        public void pop(UiBridge.UiDraw g, boolean pushed) { if (pushed) g.popTransform(); }
    }

    // =========================================================================
    // 12. SLOT REEL: Icon spins vertically like a slot reel and lands on active
    // =========================================================================
    public static final class SlotReelState {
        private final Map<String, Float> timers = new HashMap<String, Float>();

        public void spin(String key) {
            if (!isBarMode("slot_reel")) return;
            timers.put(key, Float.valueOf(0.001F));
        }
        public void step(float dt) {
            if (timers.isEmpty()) return;
            Iterator<Map.Entry<String, Float>> it = timers.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, Float> e = it.next();
                float nv = e.getValue().floatValue() + dt * 2.4F * animSpeed();
                if (nv >= 1.0F) it.remove();
                else e.setValue(Float.valueOf(nv));
            }
        }
        public void drawReelingModIcon(UiBridge.UiDraw g, String key, String modId, int x, int y, int boxSz, float scale, int col, int accent) {
            Float f = timers.get(key);
            if (f == null || !isBarMode("slot_reel")) {
                g.drawModIcon(modId, x, y, scale, col);
                return;
            }
            float t = f.floatValue();
            float spinPos = (1.0F - easeOutCubic(t)) * 3.0F * boxSz;
            g.enableScissor(x - 1, y - 1, x + boxSz + 1, y + boxSz + 1);
            try {
                float off = spinPos % boxSz;
                g.drawModIcon(modId, x, Math.round(y + off - boxSz), scale, ClientState.scaleAlpha(accent, 0.55));
                g.drawModIcon(modId, x, Math.round(y + off), scale, col);
                g.drawModIcon(modId, x, Math.round(y + off + boxSz), scale, ClientState.scaleAlpha(accent, 0.45));
            } finally {
                g.disableScissor();
            }
        }
        public float textReelOffsetY(String key, int rowH) {
            Float f = timers.get(key);
            if (f == null || !isBarMode("slot_reel")) return 0.0F;
            return (1.0F - easeOutCubic(f.floatValue())) * rowH * 0.85F;
        }
    }
}