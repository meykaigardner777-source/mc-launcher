package dev.aetheria.client.common;

import java.util.*;

public final class SharedAnimationEngine {
    public static final String[] ANIM_PRESETS = {"minimal", "smooth"};

    private SharedAnimationEngine() {}

    public static boolean animsEnabled() {
        return ClientConfig.get().cachedUiAnims;
    }

    public static boolean isSmooth() {
        return animsEnabled() && !"minimal".equalsIgnoreCase(ClientConfig.get().cachedAnimPreset);
    }

    public static boolean isMinimal() {
        return animsEnabled() && "minimal".equalsIgnoreCase(ClientConfig.get().cachedAnimPreset);
    }

    public static float animSpeed() {
        return (float) Math.max(0.5, Math.min(2.5, ClientConfig.get().getDouble("ui_anim_speed", 1.0)));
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

    private static float springStep(float[] pv, float target, float dt, float stiffness, float damping) {
        float sdt = Math.min(0.033F, Math.max(0.001F, dt));
        float force = (target - pv[0]) * stiffness - pv[1] * damping;
        pv[1] += force * sdt;
        pv[0] += pv[1] * sdt;
        if (Math.abs(target - pv[0]) < 0.0015F && Math.abs(pv[1]) < 0.015F) {
            pv[0] = target;
            pv[1] = 0.0F;
        }
        return pv[0];
    }

    public static void drawChevron(UiBridge.UiDraw g, float cx, float cy, float size, int dir, int col) {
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

    // 1. Hover Scale (strictly <= 7% / 1.07x)
    public static final class HoverScaleHelper {
        private final Map<String, Float> states = new HashMap<String, Float>();

        public float step(String key, boolean hovered, float dt) {
            float target = hovered ? 1.0F : 0.0F;
            if (!animsEnabled()) {
                states.put(key, Float.valueOf(target));
                return target;
            }
            Float prev = states.get(key);
            float cur = prev != null ? prev.floatValue() : 0.0F;
            float rate = isSmooth() ? 15.0F : 24.0F;
            cur += (target - cur) * Math.min(1.0F, dt * rate * animSpeed());
            if (Math.abs(target - cur) < 0.002F) cur = target;
            states.put(key, Float.valueOf(cur));
            return cur;
        }

        public float scaleFor(String key, boolean hovered, float dt, float desiredMaxScale) {
            float t = step(key, hovered, dt);
            float cap = Math.min(1.07F, Math.max(1.0F, desiredMaxScale));
            if (isMinimal()) cap = Math.min(cap, 1.025F);
            if (!animsEnabled()) cap = 1.0F;
            return 1.0F + (cap - 1.0F) * t;
        }

        public static boolean push(UiBridge.UiDraw g, float cx, float cy, float scale) {
            if (Math.abs(scale - 1.0F) <= 0.002F) return false;
            g.pushTransformMatrix(cx, cy, 0.0F, scale, scale);
            return true;
        }

        public static void pop(UiBridge.UiDraw g, boolean pushed) {
            if (pushed) g.popTransform();
        }
    }

    // 2. Sliding Pill + Floating Notch + Expanding Label (Horizontal & Vertical)
    public static final class SlidingTabBar {
        private final boolean vertical;
        private final float[] px = {0, 0}, py = {0, 0}, pw = {0, 0}, ph = {0, 0};
        private final float[] notchPos = {0, 0}, notchLen = {0, 0};
        private final Map<String, Float> expandMap = new HashMap<String, Float>();
        private boolean init = false;

        public SlidingTabBar(boolean vertical) { this.vertical = vertical; }
        public void reset() { init = false; }

        public float stepExpand(String itemKey, boolean selected, float dt) {
            float target = selected ? 1.0F : 0.0F;
            if (!animsEnabled()) {
                expandMap.put(itemKey, Float.valueOf(target));
                return target;
            }
            Float prev = expandMap.get(itemKey);
            float cur = prev != null ? prev.floatValue() : target;
            float spd = (isSmooth() ? 13.0F : 22.0F) * animSpeed();
            cur += (target - cur) * Math.min(1.0F, dt * spd);
            if (Math.abs(target - cur) < 0.002F) cur = target;
            expandMap.put(itemKey, Float.valueOf(cur));
            return cur;
        }

        public int expandPixels(String itemKey, boolean selected, float dt, int maxExtraPx) {
            float t = stepExpand(itemKey, selected, dt);
            if (isMinimal()) return selected ? Math.max(2, maxExtraPx / 2) : 0;
            return Math.round(t * maxExtraPx);
        }

        public void updateTarget(String activeKey, float tx, float ty, float tw, float th, float dt) {
            if (tw <= 1.0F || th <= 1.0F) return;
            float targetNotchPos = vertical ? (ty + th * 0.5F) : (tx + tw * 0.5F);
            float targetNotchLen = vertical ? Math.max(6.0F, th * 0.56F) : Math.max(10.0F, tw * 0.46F);

            if (!init || !animsEnabled()) {
                px[0] = tx; py[0] = ty; pw[0] = tw; ph[0] = th;
                px[1] = py[1] = pw[1] = ph[1] = 0.0F;
                notchPos[0] = targetNotchPos; notchPos[1] = 0.0F;
                notchLen[0] = targetNotchLen; notchLen[1] = 0.0F;
                init = true;
                return;
            }

            float s = animSpeed();
            if (isMinimal()) {
                float k = Math.min(1.0F, dt * 24.0F * s);
                px[0] += (tx - px[0]) * k;
                py[0] += (ty - py[0]) * k;
                pw[0] += (tw - pw[0]) * k;
                ph[0] += (th - ph[0]) * k;
                notchPos[0] += (targetNotchPos - notchPos[0]) * k;
                notchLen[0] += (targetNotchLen - notchLen[0]) * k;
            } else {
                float stiff = 340.0F * s, damp = 28.0F * (float) Math.sqrt(s);
                springStep(px, tx, dt, stiff, damp);
                springStep(py, ty, dt, stiff, damp);
                springStep(pw, tw, dt, stiff, damp);
                springStep(ph, th, dt, stiff, damp);
                springStep(notchPos, targetNotchPos, dt, 390.0F * s, 26.0F * (float) Math.sqrt(s));
                springStep(notchLen, targetNotchLen, dt, 300.0F * s, 26.0F * (float) Math.sqrt(s));
            }
        }

        public void renderPillAndNotch(UiBridge.UiDraw g, int accent, int radius) {
            if (!init || pw[0] <= 1.0F || ph[0] <= 1.0F) return;
            int ix = Math.round(px[0]), iy = Math.round(py[0]);
            int iw = Math.max(4, Math.round(pw[0])), ih = Math.max(4, Math.round(ph[0]));
            int rad = Math.max(2, Math.min(radius, Math.min(iw, ih) / 2));

            g.drawGlassCard(ix, iy, iw, ih, rad, ClientState.withAlpha(accent, isSmooth() ? 42 : 34), ClientState.withAlpha(accent, isSmooth() ? 140 : 100));

            if (vertical) {
                float velStretch = isSmooth() ? Math.min(8.0F, Math.abs(notchPos[1]) * 0.015F) : 0.0F;
                float nh = Math.min(ih - 2.0F, notchLen[0] + velStretch);
                int nx = ix + 2;
                int ny = Math.round(notchPos[0] - nh * 0.5F);
                int inh = Math.max(4, Math.round(nh));
                if (isSmooth()) g.drawGlowOrb(nx + 1.5F, notchPos[0], 5.5F, accent, 0.42F);
                g.drawRoundedRect(nx, ny, 3, inh, 2, accent);
            } else {
                float velStretch = isSmooth() ? Math.min(14.0F, Math.abs(notchPos[1]) * 0.018F) : 0.0F;
                float nw = Math.min(iw - 4.0F, notchLen[0] + velStretch);
                int nx = Math.round(notchPos[0] - nw * 0.5F);
                int ny = iy + ih - 3;
                int inw = Math.max(6, Math.round(nw));
                if (isSmooth()) g.drawGlowOrb(notchPos[0], ny + 1.0F, 6.0F, accent, 0.42F);
                g.drawRoundedRect(nx, ny, inw, 2, 1, accent);
            }
        }
    }

    // 3. Springy Icon Morph + Bouncy X <-> Check Toggle
    public static final class SpringToggleController {
        private final Map<String, float[]> toggleStates = new HashMap<String, float[]>();
        private final Map<String, float[]> iconBounce = new HashMap<String, float[]>();

        public float stepToggle(String id, boolean on, float dt) {
            float target = on ? 1.0F : 0.0F;
            float[] pv = toggleStates.get(id);
            if (pv == null) {
                pv = new float[]{target, 0.0F};
                toggleStates.put(id, pv);
                return target;
            }
            if (!animsEnabled()) {
                pv[0] = target; pv[1] = 0.0F;
                return target;
            }
            float s = animSpeed();
            if (isMinimal()) {
                pv[0] += (target - pv[0]) * Math.min(1.0F, dt * 22.0F * s);
                if (Math.abs(target - pv[0]) < 0.002F) pv[0] = target;
                pv[1] = 0.0F;
                return pv[0];
            }
            return springStep(pv, target, dt, 380.0F * s, 21.0F * (float) Math.sqrt(s));
        }

        public void triggerIconMorph(String key) {
            if (!animsEnabled()) return;
            iconBounce.put(key, new float[]{0.001F, 1.0F});
        }

        public void stepAll(float dt) {
            if (iconBounce.isEmpty()) return;
            float s = animSpeed();
            Iterator<Map.Entry<String, float[]>> it = iconBounce.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, float[]> e = it.next();
                float[] st = e.getValue();
                st[0] += dt * (isSmooth() ? 2.6F : 4.2F) * s;
                if (st[0] >= 1.0F) it.remove();
            }
        }

        public void drawSpringIcon(UiBridge.UiDraw g, String key, String modId, int x, int y, float baseScale, int color, int accent) {
            float[] st = iconBounce.get(key);
            if (st == null || !animsEnabled()) {
                g.drawModIcon(modId, x, y, baseScale, color);
                return;
            }
            float t = clamp01(st[0]);
            if (isMinimal()) {
                float sc = 1.0F + 0.07F * (float) Math.sin(t * Math.PI);
                float cx = x + 8.0F * baseScale, cy = y + 8.0F * baseScale;
                g.pushTransformMatrix(cx, cy, 0.0F, sc, sc);
                try { g.drawModIcon(modId, x, y, baseScale, color); }
                finally { g.popTransform(); }
                return;
            }
            float dampEnv = (float) Math.exp(-4.2 * t);
            float bounce = 1.0F - 0.28F * dampEnv * (float) Math.cos(t * Math.PI * 2.5);
            float rot = 0.26F * dampEnv * (float) Math.sin(t * Math.PI * 2.0);
            float cx = x + 8.0F * baseScale, cy = y + 8.0F * baseScale;
            if (t < 0.7F) g.drawGlowOrb(cx, cy, 8.5F * baseScale, accent, (1.0F - t / 0.7F) * 0.55F);
            g.pushTransformMatrix(cx, cy, rot, bounce, bounce);
            try {
                int c = ClientState.lerpColor(accent, color, clamp01(t * 1.4F));
                g.drawModIcon(modId, x, y, baseScale, c);
            } finally {
                g.popTransform();
            }
        }

        public void drawToggleSwitch(UiBridge.UiDraw g, String id, int x, int y, int w, int h, boolean on, int accent, int accentFg, boolean hovered, float hoverScale, float dt) {
            float springVal = stepToggle(id, on, dt);
            float tCol = clamp01(springVal);
            float tVisual = Math.max(-0.08F, Math.min(1.08F, springVal));
            float vel = toggleStates.get(id) != null ? Math.abs(toggleStates.get(id)[1]) : 0.0F;
            String style = ClientConfig.get().getString("ui_switch_style", "pill");

            float cxPivot = x + w * 0.5F, cyPivot = y + h * 0.5F;
            boolean scPushed = HoverScaleHelper.push(g, cxPivot, cyPivot, hoverScale);
            try {
                if ("checkbox".equalsIgnoreCase(style)) {
                    int bx = x + w - h;
                    int bg = ClientState.lerpColor(ClientState.UI_INPUT, accent, tCol);
                    int brd = ClientState.lerpColor(hovered ? ClientState.UI_BORDER_HOV : ClientState.UI_BORDER, accent, tCol);
                    g.drawGlassCard(bx, y, h, h, 4, bg, brd);
                    int glyphCol = ClientState.lerpColor(ClientState.UI_TEXT_DIM, accentFg, tCol);
                    drawMorphXCheck(g, bx + h * 0.5F, y + h * 0.5F, Math.max(3.0F, h * 0.24F), tCol, glyphCol);
                    g.text(on ? "ON" : "OFF", x + 2, y + (h - 7) / 2, on ? accent : ClientState.UI_TEXT_DIM, false);
                    return;
                }

                int r = h / 2;
                int trackBg = ClientState.lerpColor(0xFF181B26, accent, tCol);
                int trackBrd = ClientState.lerpColor(hovered ? ClientState.UI_BORDER_HOV : ClientState.UI_BORDER, accent, tCol);
                if (isSmooth() && tCol > 0.15F) {
                    g.drawGlowOrb(x + w * 0.5F, y + h * 0.5F, h * 0.65F, accent, tCol * 0.22F);
                }
                g.drawGlassCard(x, y, w, h, r, trackBg, trackBrd);

                int knobR = Math.max(4, r - 2);
                int minKx = x + 2 + knobR, maxKx = x + w - 2 - knobR;
                float knobX = minKx + (maxKx - minKx) * tVisual;
                float knobY = y + r;

                float stretchX = isSmooth() ? Math.min(1.22F, 1.0F + vel * 0.035F) : 1.0F;
                float stretchY = isSmooth() ? (1.0F / stretchX) : 1.0F;
                g.pushTransformMatrix(knobX, knobY, 0.0F, stretchX, stretchY);
                try {
                    int ikx = Math.round(knobX), iky = Math.round(knobY);
                    g.drawCircleFilled(ikx, iky, knobR, 0xFFFFFFFF);
                    int glyphCol = ClientState.lerpColor(0xFF52525B, accent, tCol);
                    drawMorphXCheck(g, knobX, knobY, Math.max(2.6F, knobR * 0.52F), tCol, glyphCol);
                } finally {
                    g.popTransform();
                }
            } finally {
                HoverScaleHelper.pop(g, scPushed);
            }
        }

        public static void drawMorphXCheck(UiBridge.UiDraw g, float cx, float cy, float sz, float t, int col) {
            float s = Math.max(2.2F, sz);
            float bounce = 1.0F + 0.18F * (float) Math.sin(clamp01(t) * Math.PI);
            float rot = (t > 0.01F && t < 0.99F) ? ((1.0F - t) * 0.35F * (float) Math.sin(t * Math.PI)) : 0.0F;

            float ax0 = lerp(-s * 0.72F, -s * 0.85F, t);
            float ay0 = lerp(-s * 0.72F,  s * 0.05F, t);
            float ax1 = lerp( s * 0.72F, -s * 0.18F, t);
            float ay1 = lerp( s * 0.72F,  s * 0.74F, t);

            float bx0 = lerp(-s * 0.72F, -s * 0.18F, t);
            float by0 = lerp( s * 0.72F,  s * 0.74F, t);
            float bx1 = lerp( s * 0.72F,  s * 0.92F, t);
            float by1 = lerp(-s * 0.72F, -s * 0.65F, t);

            g.pushTransformMatrix(cx, cy, rot, bounce, bounce);
            try {
                g.drawLine(Math.round(cx + ax0), Math.round(cy + ay0), Math.round(cx + ax1), Math.round(cy + ay1), 1, col);
                g.drawLine(Math.round(cx + bx0), Math.round(cy + by0), Math.round(cx + bx1), Math.round(cy + by1), 1, col);
            } finally {
                g.popTransform();
            }
        }

        private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    }

    // 4. 1x1 Row / Card Fold-Down within 0.5s
    public static final class FoldDownController {
        private long startNs = System.nanoTime();
        private int expectedCount = 10;

        public void trigger() { trigger(10); }
        public void trigger(int visibleCount) {
            startNs = System.nanoTime();
            expectedCount = Math.max(1, Math.min(14, visibleCount));
        }

        public float rowProgress(int index) {
            if (!animsEnabled()) return 1.0F;
            float elapsed = (System.nanoTime() - startNs) / 1_000_000_000.0F;
            float speed = animSpeed();
            if (isMinimal()) return easeOutCubic((elapsed * speed) / 0.18F);
            float staggerBudget = 0.26F / speed;
            float itemDur = 0.22F / speed;
            float step = staggerBudget / Math.max(1, expectedCount);
            float delay = Math.min(staggerBudget, index * step);
            return easeOutCubic((elapsed - delay) / Math.max(0.03F, itemDur));
        }

        public int pushedHeight(int index, int fullH) {
            float p = rowProgress(index);
            if (p >= 0.995F || isMinimal()) return fullH;
            return Math.max(2, Math.round(fullH * (0.20F + 0.80F * p)));
        }

        public boolean pushFold(UiBridge.UiDraw g, int x, int y, int fullH, int index) {
            float p = rowProgress(index);
            if (p >= 0.995F) return false;
            if (isMinimal()) {
                g.pushTransform(0.0F, (1.0F - p) * 5.0F, 1.0F, 1.0F);
                return true;
            }
            float sy = Math.max(0.14F, p);
            g.pushTransform(0.0F, y * (1.0F - sy), 1.0F, sy);
            return true;
        }

        public void drawFoldCrease(UiBridge.UiDraw g, int x, int y, int w, int fullH, int index) {
            float p = rowProgress(index);
            if (p >= 0.995F || isMinimal()) return;
            int a = Math.round((1.0F - p) * 95.0F);
            if (a > 3) g.fill(x, y, x + w, y + Math.max(2, fullH / 3), (a << 24));
        }
    }

    // 5. Card Expand Transition (expands panel/screen from clicked rect/point)
    public static final class CardExpandTransition {
        private static boolean hasPending = false;
        private static int pendX, pendY, pendW, pendH;

        public static void setPendingOrigin(int x, int y, int w, int h) {
            hasPending = true;
            pendX = x; pendY = y; pendW = Math.max(16, w); pendH = Math.max(12, h);
        }

        public static int[] consumePendingOrigin() {
            if (!hasPending) return null;
            hasPending = false;
            return new int[]{pendX, pendY, pendW, pendH};
        }

        private boolean open = false;
        private float t = 0.0F;
        private int sx, sy, sw, sh, sr = 8;

        public void openFrom(int bx, int by, int bw, int bh, int br) {
            this.sx = bx; this.sy = by;
            this.sw = Math.max(16, bw); this.sh = Math.max(12, bh);
            this.sr = br;
            this.open = true;
            this.t = animsEnabled() ? 0.02F : 1.0F;
        }

        public void close() {
            this.open = false;
            if (!animsEnabled() || isMinimal()) this.t = 0.0F;
        }

        public void snapClosed() {
            this.open = false;
            this.t = 0.0F;
        }

        public void step(float dt) {
            float target = open ? 1.0F : 0.0F;
            if (!animsEnabled()) { t = target; return; }
            float rate = (isMinimal() ? 22.0F : 13.5F) * animSpeed();
            t += (target - t) * Math.min(1.0F, dt * rate);
            if (Math.abs(target - t) < 0.002F) t = target;
        }

        public boolean isActive() { return open || t > 0.02F; }
        public boolean isAnimating() { return animsEnabled() && t > 0.01F && t < 0.995F; }
        public float progress() { return isSmooth() ? easeOutCubic(t) : clamp01(t); }
        public float contentAlpha() {
            if (!animsEnabled() || isMinimal()) return open ? clamp01(t * 2.0F) : 0.0F;
            return clamp01((t - 0.16F) / 0.72F);
        }

        public int[] interpolateRect(int tx, int ty, int tw, int th, int tr) {
            if (!animsEnabled() || sw <= 0 || sh <= 0) return new int[]{tx, ty, tw, th, tr};
            if (isMinimal()) {
                float e = easeOutCubic(t);
                float sc = 0.94F + 0.06F * e;
                int cw = Math.round(tw * sc), ch = Math.round(th * sc);
                return new int[]{tx + (tw - cw) / 2, ty + (th - ch) / 2, cw, ch, tr};
            }
            float e = easeOutCubic(t);
            return new int[]{
                Math.round(sx + (tx - sx) * e),
                Math.round(sy + (ty - sy) * e),
                Math.round(sw + (tw - sw) * e),
                Math.round(sh + (th - sh) * e),
                Math.round(sr + (tr - sr) * e)
            };
        }
    }

    // 6. Smooth Slider + Floating Value Bubble
    public static final class SmoothSliderController {
        private final Map<String, Float> visualPct = new HashMap<String, Float>();
        private final Map<String, Float> bubbleAlpha = new HashMap<String, Float>();

        public double stepVisualPct(String key, double targetPct, float dt) {
            float target = clamp01((float) targetPct);
            if (!animsEnabled()) {
                visualPct.put(key, Float.valueOf(target));
                return target;
            }
            Float prev = visualPct.get(key);
            float cur = prev != null ? prev.floatValue() : target;
            float rate = (isSmooth() ? 14.0F : 24.0F) * animSpeed();
            cur += (target - cur) * Math.min(1.0F, dt * rate);
            if (Math.abs(target - cur) < 0.001F) cur = target;
            visualPct.put(key, Float.valueOf(cur));
            return cur;
        }

        public float stepBubble(String key, boolean activeOrHovered, float dt) {
            float target = activeOrHovered ? 1.0F : 0.0F;
            if (!animsEnabled()) {
                bubbleAlpha.put(key, Float.valueOf(target));
                return target;
            }
            Float prev = bubbleAlpha.get(key);
            float cur = prev != null ? prev.floatValue() : 0.0F;
            float rate = (isSmooth() ? 14.0F : 24.0F) * animSpeed();
            cur += (target - cur) * Math.min(1.0F, dt * rate);
            if (Math.abs(target - cur) < 0.005F) cur = target;
            bubbleAlpha.put(key, Float.valueOf(cur));
            return cur;
        }

        public void drawValueBubble(UiBridge.UiDraw g, int thumbX, int trackY, String valTxt, float bubbleT, int accent, int accentFg) {
            if (bubbleT <= 0.02F || valTxt == null || valTxt.isEmpty()) return;
            float e = isSmooth() ? easeOutCubic(bubbleT) : bubbleT;
            int bw = Math.max(24, g.textWidth(valTxt) + 12);
            int bh = 15;
            float sc = isSmooth() ? (0.78F + 0.22F * e) : 1.0F;
            int bx = thumbX - bw / 2;
            int by = trackY - bh - 7 - Math.round((1.0F - e) * 3.0F);

            g.pushTransformMatrix(thumbX, by + bh, 0.0F, sc, sc);
            try {
                int bg = ClientState.scaleAlpha(0xF011131C, e);
                int brd = ClientState.scaleAlpha(accent, e);
                g.drawSoftShadow(bx, by, bw, bh, 5);
                g.drawGlassCard(bx, by, bw, bh, 5, bg, brd);
                g.fill(thumbX - 2, by + bh, thumbX + 2, by + bh + 2, brd);
                g.text(valTxt, bx + (bw - g.textWidth(valTxt)) / 2, by + 4, ClientState.scaleAlpha(accent, e), false);
            } finally {
                g.popTransform();
            }
        }
    }

    // 7. Text Field Underline Glow (does NOT change box fill/border color)
    public static final class TextFieldGlowController {
        private final Map<String, Float> focusStates = new HashMap<String, Float>();

        public float stepFocus(String key, boolean focused, float dt) {
            float target = focused ? 1.0F : 0.0F;
            if (!animsEnabled()) {
                focusStates.put(key, Float.valueOf(target));
                return target;
            }
            Float prev = focusStates.get(key);
            float cur = prev != null ? prev.floatValue() : 0.0F;
            float rate = (isSmooth() ? 14.0F : 22.0F) * animSpeed();
            cur += (target - cur) * Math.min(1.0F, dt * rate);
            if (Math.abs(target - cur) < 0.004F) cur = target;
            focusStates.put(key, Float.valueOf(cur));
            return cur;
        }

        public void drawInputBox(UiBridge.UiDraw g, String key, int x, int y, int w, int h, int rad, boolean focused, int accent, float dt) {
            g.drawGlassCard(x, y, w, h, rad, ClientState.UI_INPUT, ClientState.UI_BORDER);
            float ft = stepFocus(key, focused, dt);
            if (ft <= 0.015F) return;

            float e = isSmooth() ? easeOutCubic(ft) : ft;
            float maxHalf = Math.max(4.0F, (w - 8) * 0.5F);
            float curHalf = maxHalf * e;
            float cx = x + w * 0.5F;
            int lx0 = Math.round(cx - curHalf);
            int lx1 = Math.round(cx + curHalf);
            int ly = y + h - 2;

            if (isSmooth()) {
                g.fill(Math.max(x + 2, lx0 - 2), ly - 2, Math.min(x + w - 2, lx1 + 2), ly + 3, ClientState.scaleAlpha(accent, 0.16F * e));
                g.fill(Math.max(x + 2, lx0 - 1), ly - 1, Math.min(x + w - 2, lx1 + 1), ly + 2, ClientState.scaleAlpha(accent, 0.32F * e));
            }
            g.fill(lx0, ly, lx1, ly + 2, ClientState.scaleAlpha(accent, 0.95F * e));
        }
    }

    // 8. Elastic Glide (for upper/top page switches)
    public static final class ElasticGlideState {
        private float offsetX = 0.0F, velX = 0.0F, alphaT = 1.0F;

        public void trigger(int fromIndex, int toIndex) {
            if (!animsEnabled() || fromIndex == toIndex) {
                offsetX = 0.0F; velX = 0.0F; alphaT = 1.0F;
                return;
            }
            int dir = toIndex > fromIndex ? 1 : -1;
            if (isMinimal()) {
                offsetX = dir * 16.0F;
                velX = 0.0F;
                alphaT = 0.55F;
            } else {
                offsetX = dir * 42.0F;
                velX = -dir * 45.0F;
                alphaT = 0.30F;
            }
        }

        public void step(float dt) {
            if (!animsEnabled()) { offsetX = 0.0F; velX = 0.0F; alphaT = 1.0F; return; }
            float s = animSpeed();
            if (isMinimal()) {
                offsetX += (0.0F - offsetX) * Math.min(1.0F, dt * 22.0F * s);
                alphaT = Math.min(1.0F, alphaT + dt * 9.0F * s);
                if (Math.abs(offsetX) < 0.25F) offsetX = 0.0F;
                return;
            }
            float sdt = Math.min(0.033F, Math.max(0.001F, dt));
            float force = (0.0F - offsetX) * (270.0F * s) - velX * (22.0F * (float) Math.sqrt(s));
            velX += force * sdt;
            offsetX += velX * sdt;
            alphaT = Math.min(1.0F, alphaT + sdt * 5.8F * s);
            if (Math.abs(offsetX) < 0.15F && Math.abs(velX) < 1.0F) {
                offsetX = 0.0F; velX = 0.0F;
            }
        }

        public float offsetX() { return offsetX; }
        public float alpha() { return alphaT; }
        public boolean isActive() { return Math.abs(offsetX) > 0.2F || alphaT < 0.99F; }
    }

    // 9. Scroll Motion Blur (slight directional softening while keeping inertial physics)
    public static void drawScrollBlurOverlay(UiBridge.UiDraw g, float velocity, boolean blurEnabled, int x, int y, int w, int h) {
        if (!animsEnabled() || !blurEnabled || !isSmooth()) return;
        float speed = Math.abs(velocity);
        if (speed <= 65.0F) return;
        float norm = Math.min(1.0F, (speed - 65.0F) / 1800.0F);
        int edgeA = Math.round(norm * 36.0F);
        int veilA = Math.round(norm * 14.0F);
        if (veilA > 1) g.fill(x, y, x + w, y + h, (veilA << 24) | 0x090B12);
        if (edgeA > 2) {
            int band = Math.max(8, Math.min(20, h / 10));
            for (int i = 0; i < band; i += 2) {
                int a = Math.max(1, (edgeA * (band - i)) / band);
                g.fill(x, y + i, x + w, y + i + 2, (a << 24) | 0x090B12);
                g.fill(x, y + h - i - 2, x + w, y + h - i, (a << 24) | 0x090B12);
            }
        }
    }
}