package dev.aetheria.client.common;

import java.text.SimpleDateFormat;
import java.util.*;

public class SharedTitleScreen {
    public interface HostActions {
        void openSingleplayer();
        void openMultiplayer();
        void openRealms();
        void openOptions();
        void openClientMenu();
        default void openHudEditor() {}
        void quitGame();
        void exitEditor();
        default void joinServer(String address) { openMultiplayer(); }
    }

    public static final String[][] BG_PRESETS = {
        {"mc_panorama", "1. MC 3D Panorama"},
        {"3d_overworld", "2. 3D Overworld Voxel"},
        {"3d_nether", "3. 3D Nether Cavern"},
        {"3d_end", "4. 3D The End Void"},
        {"3d_sky_islands", "5. 3D Sky Islands"},
        {"3d_prism_field", "6. 3D Prism Field"},
        {"3d_aurora_peaks", "7. 3D Aurora Peaks"},
        {"3d_voxel_sunset", "8. Synthwave Horizon"},
        {"waves", "9. Silk Neon Waves"},
        {"starfield", "10. Deep Space Nebula"},
        {"grid", "11. Neon Grid"},
        {"embers", "12. Volcanic Embers"},
        {"aurora", "13. Northern Aurora"},
        {"mc_deepdark", "14. MC: Deep Dark Sculk"},
        {"mc_daynight", "15. MC: Celestial Sky"},
        {"custom_bg_1", "16. Custom Diorama #1"},
        {"custom_bg_2", "17. Custom Diorama #2"},
        {"custom_bg_3", "18. Custom Diorama #3"},
        {"custom_bg_4", "19. Custom Diorama #4"},
        {"custom_bg_5", "20. Custom Diorama #5"}
    };

    private static final SimpleDateFormat CLOCK_FMT = new SimpleDateFormat("HH:mm:ss");
    private static final SimpleDateFormat DATE_FMT = new SimpleDateFormat("MMM dd, yyyy");

    private final Deque<Map<String, double[]>> undoStack = new ArrayDeque<Map<String, double[]>>();
    private final Deque<Map<String, double[]>> redoStack = new ArrayDeque<Map<String, double[]>>();
    private boolean editorMode, catalogOpen = false, accountOpen = false, serverOpen = false, accInputFocused = false;
    private int srvInputFocus = 0;
    private String selectedId = "logo", draggingId = null, resizingId = null, accInput = "", srvNameInput = "", srvAddrInput = "";
    private double dragStartMx = 0, dragStartMy = 0, dragOrigX = 0, dragOrigY = 0, resizeStartScale = 1.0, resizeStartX = 0;
    private float parX = 0.0F, parY = 0.0F;
    private int lastSw = 854, lastSh = 480;
    private long lastCacheMs = 0L;
    private final long openedNs = System.nanoTime();
    private long lastFrameNs = System.nanoTime();
    private float frameDt = 0.016F;
    private final Map<String, Float> hoverAnim = new HashMap<String, Float>();
    private String cachedTime = "00:00:00", cachedDate = "", cachedRam = "RAM --";

    private final SharedAnimationEngine.CardExpandTransition popupExpand = new SharedAnimationEngine.CardExpandTransition();
    private final SharedAnimationEngine.TextFieldGlowController inputGlow = new SharedAnimationEngine.TextFieldGlowController();
    private final SharedAnimationEngine.HoverScaleHelper hoverScale = new SharedAnimationEngine.HoverScaleHelper();
    private final SharedAnimationEngine.FoldDownController listFold = new SharedAnimationEngine.FoldDownController();

    public boolean isCapturingInput() { return accInputFocused || srvInputFocus != 0; }
    public SharedTitleScreen() { this(false); }
    public SharedTitleScreen(boolean editorMode) {
        this.editorMode = editorMode;
    }

    private void refreshCachedText() {
        long now = System.currentTimeMillis();
        if (now - lastCacheMs < 500L) return;
        lastCacheMs = now;
        Date d = new Date(now);
        cachedTime = CLOCK_FMT.format(d);
        cachedDate = DATE_FMT.format(d);
        Runtime rt = Runtime.getRuntime();
        long used = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
        long max = Math.max(1L, rt.maxMemory() / (1024L * 1024L));
        cachedRam = used + "/" + max + "MB (" + Math.round((used * 100.0) / max) + "%)";
    }

    private float animHover(String key, boolean hov) {
        Float p = hoverAnim.get(key);
        float cur = p != null ? p.floatValue() : 0.0F;
        cur = ClientConfig.get().getBool("ui_animations", true)
            ? (cur + ((hov ? 1.0F : 0.0F) - cur) * Math.min(1.0F, frameDt * 18.0F))
            : (hov ? 1.0F : 0.0F);
        hoverAnim.put(key, Float.valueOf(cur));
        return cur;
    }

    public void render(UiBridge.UiDraw g, int sw, int sh, int mx, int my) {
        this.lastSw = Math.max(1, sw); this.lastSh = Math.max(1, sh);
        long nowNs = System.nanoTime();
        frameDt = Math.min(0.05F, Math.max(0.001F, (nowNs - lastFrameNs) / 1_000_000_000.0F));
        lastFrameNs = nowNs;

        popupExpand.step(frameDt);

        ClientConfig cfg = ClientConfig.get();
        if (cfg.getBool("title_bg_parallax", true)) {
            float targetPx = ((mx / (float) this.lastSw) - 0.5F) * 2.0F;
            float targetPy = ((my / (float) this.lastSh) - 0.5F) * 2.0F;
            parX += (targetPx - parX) * Math.min(1.0F, frameDt * 9.0F);
            parY += (targetPy - parY) * Math.min(1.0F, frameDt * 9.0F);
        } else {
            parX = 0.0F; parY = 0.0F;
        }

        refreshCachedText();
        if (cfg.titleWidgets.isEmpty()) cfg.resetTitleLayout();
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();

        String st = cfg.getString("title_bg_style", "mc_panorama").toLowerCase();
        double speed = cfg.getDouble("title_bg_speed", 1.0);
        double blur = cfg.getDouble("title_bg_blur", 0.0);
        double dim = Math.max(0.0, Math.min(0.85, cfg.getDouble("title_bg_dim", 0.18)));
        String panoPreset = cfg.getString("title_panorama_preset", "vanilla");
        g.drawTitleBackground(st, sw, sh, parX, parY, accent, speed, blur, dim, panoPreset);

        if (editorMode) {
            int stepX = Math.max(18, sw / 40), stepY = Math.max(18, sh / 40);
            for (int gx = stepX; gx < sw; gx += stepX) g.fill(gx, 0, gx + 1, sh, 0x0CFFFFFF);
            for (int gy = stepY; gy < sh; gy += stepY) g.fill(0, gy, sw, gy + 1, 0x0CFFFFFF);
            g.fill(sw / 2, 0, sw / 2 + 1, sh, 0x26FFFFFF);
            g.fill(0, sh / 2, sw, sh / 2 + 1, 0x26FFFFFF);
        }

        boolean anim = cfg.getBool("ui_animations", true) && !editorMode;
        float openT = anim ? Math.min(1.0F, (nowNs - openedNs) / 220_000_000.0F) : 1.0F;
        float openEase = 1.0F - (float) Math.pow(1.0F - openT, 3);
        float uiScale = 1.0F;
        if (Math.abs(uiScale - 1.0F) > 0.002F) {
            g.pushTransform((sw / 2.0F) * (1.0F - uiScale), (sh / 2.0F) * (1.0F - uiScale) + (1.0F - openEase) * 8.0F, uiScale);
        }

        int idx = 0;
        for (ClientConfig.TitleWidget tw : cfg.titleWidgets.values()) {
            if (!tw.enabled) continue;
            float wEase = anim ? SharedAnimationEngine.easeOutCubic(Math.max(0.0F, Math.min(1.0F, ((nowNs - openedNs) / 1_000_000.0F - idx * 12.0F) / 180.0F))) : 1.0F;
            renderWidget(g, tw, sw, sh, mx, my, accent, accentFg, wEase);
            if (editorMode) {
                int[] b = getWidgetBounds(tw, sw, sh);
                boolean sel = tw.id.equals(selectedId);
                boolean hov = mx >= b[0] && mx <= b[0] + b[2] && my >= b[1] && my <= b[1] + b[3];
                if (sel) {
                    g.drawRoundedOutline(b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4, tw.borderRadius + 2, 2, "solid", accent, accent);
                    g.drawCircleFilled(b[0] + b[2] + 1, b[1] + b[3] + 1, 4, accent);
                    int cx = b[0] + b[2] - 3, cy = b[1] - 4;
                    g.drawCircleFilled(cx, cy, 5, 0xFFEF4444); g.text("x", cx - 2, cy - 4, 0xFFFFFFFF, false);
                } else if (hov) {
                    g.drawRoundedOutline(b[0] - 1, b[1] - 1, b[2] + 2, b[3] + 2, tw.borderRadius + 1, 1, "solid", ClientState.UI_BORDER_HOV, ClientState.UI_BORDER_HOV);
                }
            }
            idx++;
        }

        if (Math.abs(uiScale - 1.0F) > 0.002F) g.popTransform();
        if (accountOpen || serverOpen || catalogOpen) g.fill(0, 0, sw, sh, 0x5505060B);

        if (!editorMode && accountOpen) renderAccountPopup(g, sw, sh, mx, my, false, accent, accentFg);
        if (!editorMode && serverOpen) renderServerPopup(g, sw, sh, mx, my, false, accent, accentFg, null);
        if (editorMode) {
            if (catalogOpen) renderCatalogPopup(g, sw, sh, mx, my, false, accent, accentFg);
            drawEditorToolbar(g, sw, mx, my, false, null, accent, accentFg);
        }
    }

    public boolean mouseClicked(UiBridge.UiDraw g, int sw, int sh, double mx, double my, HostActions actions) {
        this.lastSw = Math.max(1, sw); this.lastSh = Math.max(1, sh);
        ClientConfig cfg = ClientConfig.get();
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        int ix = (int) mx, iy = (int) my;

        if (editorMode) {
            if (drawEditorToolbar(g, sw, ix, iy, true, actions, accent, accentFg)) return true;
            if (catalogOpen) {
                if (renderCatalogPopup(g, sw, sh, ix, iy, true, accent, accentFg)) return true;
                catalogOpen = false; popupExpand.close(); return true;
            }
            ClientConfig.TitleWidget sel = cfg.titleWidgets.get(selectedId);
            if (sel != null && sel.enabled) {
                int[] b = getWidgetBounds(sel, sw, sh);
                if (Math.hypot(mx - (b[0] + b[2] - 3), my - (b[1] - 4)) <= 7.0) {
                    g.playClickSound(); sel.enabled = false; cfg.save(); return true;
                }
                if (Math.hypot(mx - (b[0] + b[2] + 1), my - (b[1] + b[3] + 1)) <= 8.0) {
                    pushUndo(); resizingId = sel.id; resizeStartX = mx; resizeStartScale = sel.scale; return true;
                }
            }
            List<ClientConfig.TitleWidget> list = new ArrayList<ClientConfig.TitleWidget>(cfg.titleWidgets.values());
            for (int i = list.size() - 1; i >= 0; i--) {
                ClientConfig.TitleWidget tw = list.get(i); if (!tw.enabled) continue;
                int[] b = getWidgetBounds(tw, sw, sh);
                if (ix >= b[0] - 2 && ix <= b[0] + b[2] + 4 && iy >= b[1] - 2 && iy <= b[1] + b[3] + 4) {
                    selectedId = tw.id; pushUndo(); draggingId = tw.id; dragStartMx = mx; dragStartMy = my; dragOrigX = tw.x; dragOrigY = tw.y; return true;
                }
            }
            return false;
        }

        if (accountOpen) {
            if (renderAccountPopup(g, sw, sh, ix, iy, true, accent, accentFg)) return true;
            accountOpen = false; accInputFocused = false; popupExpand.close();
        }
        if (serverOpen) {
            if (renderServerPopup(g, sw, sh, ix, iy, true, accent, accentFg, actions)) return true;
            serverOpen = false; srvInputFocus = 0; popupExpand.close();
        }

        List<ClientConfig.TitleWidget> list = new ArrayList<ClientConfig.TitleWidget>(cfg.titleWidgets.values());
        for (int i = list.size() - 1; i >= 0; i--) {
            ClientConfig.TitleWidget tw = list.get(i); if (!tw.enabled) continue;
            int[] b = getWidgetBounds(tw, sw, sh);
            if (ix >= b[0] && ix <= b[0] + b[2] && iy >= b[1] && iy <= b[1] + b[3]) {
                if (handleWidgetClick(g, tw, b, ix, iy, actions)) return true;
            }
        }
        return false;
    }

    private boolean handleWidgetClick(UiBridge.UiDraw g, ClientConfig.TitleWidget tw, int[] bounds, int mx, int my, HostActions actions) {
        if ("quick_play".equals(tw.id) || "singleplayer".equals(tw.id)) {
            g.playClickSound(); g.triggerBgTransition(14.0F, -6.0F);
            if (actions != null) actions.openSingleplayer(); return true;
        }
        if ("multiplayer".equals(tw.id)) {
            g.playClickSound(); g.triggerBgTransition(22.0F, -10.0F);
            if (actions != null) actions.openMultiplayer(); return true;
        }
        if ("last_server".equals(tw.id)) {
            g.playClickSound();
            double localX = (mx - bounds[0]) / Math.max(0.4, tw.scale);
            double localY = (my - bounds[1]) / Math.max(0.4, tw.scale);
            ClientConfig cfg = ClientConfig.get();
            if (localY >= 21.0) {
                if (localX <= 26.0) { cfg.cycleSelectedServer(-1);  return true; }
                if (localX <= 50.0) { cfg.cycleSelectedServer(1);  return true; }
                if (localX <= 92.0) {
                    serverOpen = !serverOpen; accountOpen = false; srvInputFocus = 0;
                    if (serverOpen) popupExpand.openFrom(bounds[0], bounds[1], bounds[2], bounds[3], tw.borderRadius);
                    else popupExpand.close();
                    return true;
                }
                ClientConfig.ServerEntry sel = cfg.getSelectedServer();
                g.triggerBgTransition(22.0F, -10.0F);
                if (sel != null && actions != null) actions.joinServer(sel.address);
                else if (actions != null) actions.openMultiplayer();
                return true;
            }
            ClientConfig.ServerEntry sel = cfg.getSelectedServer();
            g.triggerBgTransition(22.0F, -10.0F);
            if (sel != null && actions != null) actions.joinServer(sel.address);
            else if (actions != null) actions.openMultiplayer();
            return true;
        }
        if ("realms".equals(tw.id)) { g.playClickSound(); g.triggerBgTransition(14.0F, -6.0F); if (actions != null) actions.openRealms(); return true; }
        if ("options".equals(tw.id)) { g.playClickSound(); g.triggerBgTransition(-14.0F, -6.0F); if (actions != null) actions.openOptions(); return true; }
        if ("client_menu".equals(tw.id)) { g.playClickSound(); g.triggerBgTransition(12.0F, -8.0F); if (actions != null) actions.openClientMenu(); return true; }
        if ("edit_hud".equals(tw.id)) { g.playClickSound(); if (actions != null) actions.openHudEditor(); return true; }
        if ("quit".equals(tw.id)) { g.playClickSound(); if (actions != null) actions.quitGame(); return true; }
        if ("account".equals(tw.id) || "skin_card".equals(tw.id)) {
            g.playClickSound(); accountOpen = !accountOpen; serverOpen = false; accInputFocused = false;
            if (accountOpen) popupExpand.openFrom(bounds[0], bounds[1], bounds[2], bounds[3], tw.borderRadius);
            else popupExpand.close();
            return true;
        }
        return false;
    }

    public boolean mouseDragged(double mx, double my) {
        if (!editorMode) return false;
        ClientConfig cfg = ClientConfig.get();
        if (resizingId != null) {
            ClientConfig.TitleWidget tw = cfg.titleWidgets.get(resizingId); if (tw == null) return false;
            tw.scale = Math.max(0.5, Math.min(2.0, Math.round((resizeStartScale + (mx - resizeStartX) / 120.0) * 20.0) / 20.0));
            return true;
        }
        if (draggingId != null) {
            ClientConfig.TitleWidget tw = cfg.titleWidgets.get(draggingId); if (tw == null) return false;
            double nx = dragOrigX + (mx - dragStartMx) / Math.max(1.0, lastSw), ny = dragOrigY + (my - dragStartMy) / Math.max(1.0, lastSh);
            if (cfg.getBool("hud_snap_grid", true)) { nx = Math.round(nx * 40.0) / 40.0; ny = Math.round(ny * 40.0) / 40.0; }
            tw.x = Math.max(0.02, Math.min(0.98, nx)); tw.y = Math.max(0.03, Math.min(0.97, ny));
            return true;
        }
        return false;
    }

    public boolean mouseReleased() {
        if (!editorMode) return false;
        if (draggingId != null || resizingId != null) { draggingId = null; resizingId = null; ClientConfig.get().save(); return true; }
        return false;
    }

    public boolean keyPressedCode(int keyCode) {
        if (accInputFocused && (ClientState.isKey(keyCode, "ENTER", 257) || ClientState.isKey(keyCode, "KP_ENTER", 335))) {
            if (!accInput.trim().isEmpty()) { ClientConfig.get().addAccount(accInput.trim(), "offline", "Alt"); accInput = ""; }
            return true;
        }
        if (srvInputFocus != 0 && (ClientState.isKey(keyCode, "ENTER", 257) || ClientState.isKey(keyCode, "KP_ENTER", 335))) {
            if (!srvAddrInput.trim().isEmpty()) {
                ClientConfig.get().addServer(srvNameInput.trim(), srvAddrInput.trim());
                srvNameInput = ""; srvAddrInput = ""; srvInputFocus = 0;
            }
            return true;
        }
        if (editorMode && selectedId != null) {
            ClientConfig.TitleWidget tw = ClientConfig.get().titleWidgets.get(selectedId); if (tw == null) return false;
            double stepX = 1.0 / lastSw, stepY = 1.0 / lastSh;
            if (ClientState.isKey(keyCode, "RIGHT", 262)) tw.x = Math.min(0.98, tw.x + stepX);
            else if (ClientState.isKey(keyCode, "LEFT", 263)) tw.x = Math.max(0.02, tw.x - stepX);
            else if (ClientState.isKey(keyCode, "DOWN", 264)) tw.y = Math.min(0.97, tw.y + stepY);
            else if (ClientState.isKey(keyCode, "UP", 265)) tw.y = Math.max(0.03, tw.y - stepY);
            else return false;
            ClientConfig.get().save(); return true;
        }
        return false;
    }

    public boolean keyPressed(boolean isBackspace, boolean isEscape) { return keyPressed(isBackspace, isEscape, null); }
    public boolean keyPressed(boolean isBackspace, boolean isEscape, HostActions actions) {
        if (accInputFocused) {
            if (isBackspace && accInput.length() > 0) { accInput = accInput.substring(0, accInput.length() - 1); return true; }
            if (isEscape) { accInputFocused = false; return true; }
        }
        if (srvInputFocus != 0) {
            if (isBackspace) {
                if (srvInputFocus == 1 && srvNameInput.length() > 0) srvNameInput = srvNameInput.substring(0, srvNameInput.length() - 1);
                else if (srvInputFocus == 2 && srvAddrInput.length() > 0) srvAddrInput = srvAddrInput.substring(0, srvAddrInput.length() - 1);
                return true;
            }
            if (isEscape) { srvInputFocus = 0; return true; }
        }
        if (isEscape) {
            if (catalogOpen) { catalogOpen = false; popupExpand.close(); return true; }
            if (accountOpen) { accountOpen = false; popupExpand.close(); return true; }
            if (serverOpen) { serverOpen = false; popupExpand.close(); return true; }
            if (editorMode) { editorMode = false; ClientConfig.get().save(); if (actions != null) actions.exitEditor(); return true; }
        }
        return false;
    }

    public boolean charTyped(char ch) {
        if (accInputFocused) { if (ch >= 33 && ch <= 126 && accInput.length() < 16) accInput += ch; return true; }
        if (srvInputFocus == 1) { if (ch >= 32 && ch != 127 && srvNameInput.length() < 24) srvNameInput += ch; return true; }
        if (srvInputFocus == 2) { if (ch >= 33 && ch <= 126 && srvAddrInput.length() < 48) srvAddrInput += ch; return true; }
        return false;
    }

    private int[] getWidgetBounds(ClientConfig.TitleWidget tw, int sw, int sh) {
        int baseW = 164, baseH = 22;
        if ("logo".equals(tw.id)) { baseW = 216; baseH = 44; }
        else if ("quick_play".equals(tw.id)) { baseW = 164; baseH = 26; }
        else if ("options".equals(tw.id) || "client_menu".equals(tw.id)) { baseW = 80; baseH = 22; }
        else if ("edit_hud".equals(tw.id)) { baseW = 88; baseH = 22; }
        else if ("last_server".equals(tw.id)) { baseW = 172; baseH = 38; }
        else if ("account".equals(tw.id) || "clock".equals(tw.id) || "fps_badge".equals(tw.id)
              || "skin_card".equals(tw.id) || "system_info".equals(tw.id)) { baseW = 148; baseH = 28; }
        else if ("profile_pill".equals(tw.id) || "version_badge".equals(tw.id) || "session_timer".equals(tw.id)
              || "mod_count".equals(tw.id) || "waypoint_count".equals(tw.id)) { baseW = "profile_pill".equals(tw.id) ? 156 : 134; baseH = 20; }
        else if ("custom_note".equals(tw.id)) { baseW = 220; baseH = 22; }
        int w = (int) Math.round(baseW * tw.scale), h = (int) Math.round(baseH * tw.scale);
        int x = (int) Math.round(tw.x * sw) - w / 2, y = (int) Math.round(tw.y * sh) - h / 2;
        return new int[]{Math.max(4, Math.min(sw - w - 4, x)), Math.max(4, Math.min(sh - h - 4, y)), w, h, baseW, baseH};
    }

    private boolean isClickable(String id) {
        return "quick_play".equals(id) || "singleplayer".equals(id) || "multiplayer".equals(id)
            || "realms".equals(id) || "options".equals(id) || "client_menu".equals(id) || "edit_hud".equals(id)
            || "quit".equals(id) || "account".equals(id) || "last_server".equals(id) || "skin_card".equals(id);
    }

    private void renderWidget(UiBridge.UiDraw g, ClientConfig.TitleWidget tw, int sw, int sh, int mx, int my, int accent, int accentFg, float wEase) {
        int[] b = getWidgetBounds(tw, sw, sh);
        int x = b[0], y = b[1], w = b[2], h = b[3], bw = b[4], bh = b[5];
        boolean clickable = !editorMode && isClickable(tw.id);
        boolean hov = clickable && mx >= x && mx <= x + w && my >= y && my <= y + h;
        float ht = clickable ? animHover("tw_" + tw.id, hov) : 0.0F;
        float hScale = (float) tw.scale * (1.0F + ht * 0.055F);
        float shiftX = (w - bw * hScale) * 0.5F;
        float shiftY = (h - bh * hScale) * 0.5F + (1.0F - wEase) * 6.0F;
        ClientConfig cfg = ClientConfig.get();

        g.pushTransform(x + shiftX, y + shiftY, hScale);
        try {
            int rawBg = ClientState.parseHexColor(tw.bgColor, 0xFF121219);
            if (ht > 0.01F) rawBg = ClientState.lerpColor(rawBg, ClientState.brightenArgb(rawBg, "quick_play".equals(tw.id) ? -18 : 20), ht);
            int bg = ClientState.scaleAlpha(rawBg, tw.opacity * wEase);
            int baseTxt = tw.chroma ? ClientState.getChromaColor(1.2, 0.85, 45.0, tw.x, tw.y) : ClientState.parseHexColor(tw.textColor, 0xFFF4F4F5);
            int txt = ClientState.scaleAlpha(baseTxt, tw.textOpacity * wEase);
            int brdBase = tw.chroma ? baseTxt : ClientState.parseHexColor(tw.borderColor, ClientState.UI_BORDER);
            if (ht > 0.01F && !"quick_play".equals(tw.id)) {
                brdBase = ClientState.lerpColor(brdBase, "quit".equals(tw.id) ? 0xFFEF4444 : accent, ht);
            }
            brdBase = ClientState.scaleAlpha(brdBase, wEase);
            int bwThick = (tw.showBorder || ht > 0.25F) ? Math.max(1, Math.min(3, tw.borderWidth)) : 0;

            if (tw.shadow) g.drawSoftShadow(0, 0, bw, bh, tw.borderRadius);
            g.drawGlassCard(0, 0, bw, bh, tw.borderRadius, bwThick, "solid", bg, brdBase, brdBase);

            if ("logo".equals(tw.id)) {
                if (tw.customText != null && !tw.customText.isEmpty() && !"Aetheria Client".equalsIgnoreCase(tw.customText)) {
                    g.text(tw.customText, (bw - g.textWidth(tw.customText)) / 2, 11, txt, tw.shadow);
                } else {
                    int logoW = 24 + g.textWidth("A E T H E R I A");
                    SharedAnimationEngine.drawBrandLogo(g, (bw - logoW) / 2, 6, false, tw.chroma ? txt : accent, txt);
                }
                String sub = cfg.activeProfile.toUpperCase() + " \u2022 MC " + g.mcVersion();
                g.text(sub, (bw - g.textWidth(sub)) / 2, 28, ClientState.scaleAlpha(tw.chroma ? txt : accent, wEase), tw.shadow);
            } else if ("quick_play".equals(tw.id)) {
                String lbl = (tw.customText != null && !tw.customText.isEmpty()) ? tw.customText : "PLAY MINECRAFT";
                g.text(lbl, (bw - g.textWidth(lbl)) / 2, (bh - 8) / 2, txt, tw.shadow);
            } else if ("account".equals(tw.id) || "skin_card".equals(tw.id)) {
                boolean isMsa = "msa".equalsIgnoreCase(g.currentAccountType());
                if (g.supportsPlayerHead()) {
                    g.drawPlayerHead(g.currentUsername(), g.currentUuid(), 5, (bh - 16) / 2, 16);
                } else {
                    g.drawCircleFilled(13, bh / 2, 6, ClientState.withAlpha(isMsa ? 0xFF10B981 : accent, Math.round(60 * wEase)));
                    g.drawCircleFilled(13, bh / 2, 3, ClientState.scaleAlpha(isMsa ? 0xFF10B981 : 0xFFF59E0B, wEase));
                }
                g.text(ClientState.resolveDisplayName(g.currentUsername(), g.currentUsername()), 24, 6, txt, tw.shadow);
                String sub = isMsa ? "Microsoft (MSA)" : "Offline Alt";
                g.text(sub, 24, 16, ClientState.scaleAlpha(ClientState.UI_TEXT_DIM, tw.textOpacity * wEase), false);
            } else if ("clock".equals(tw.id)) {
                g.text(cachedTime, 10, 6, txt, tw.shadow);
                g.text(cachedDate, 10, 16, ClientState.scaleAlpha(ClientState.UI_TEXT_DIM, tw.textOpacity * wEase), false);
            } else if ("fps_badge".equals(tw.id)) {
                g.text("FPS: " + g.liveFps(), 10, 6, txt, tw.shadow);
                g.text(cachedRam, 10, 16, ClientState.scaleAlpha(ClientState.UI_TEXT_DIM, tw.textOpacity * wEase), false);
            } else if ("profile_pill".equals(tw.id)) {
                if (g.supportsPlayerHead()) g.drawPlayerHead(g.currentUsername(), g.currentUuid(), 5, (bh - 14) / 2, 14);
                String lbl = cfg.activeProfile.toUpperCase() + " \u2022 " + ClientState.resolveDisplayName(g.currentUsername(), g.currentUsername());
                int tx = g.supportsPlayerHead() ? 23 : (bw - g.textWidth(lbl)) / 2;
                g.text(trimText(g, lbl, bw - tx - 6), tx, (bh - 8) / 2, txt, tw.shadow);
            } else if ("version_badge".equals(tw.id)) {
                String lbl = "Aetheria 1.2 \u2022 " + g.mcVersion();
                g.text(lbl, (bw - g.textWidth(lbl)) / 2, (bh - 8) / 2, txt, tw.shadow);
            } else if ("last_server".equals(tw.id)) {
                ClientConfig.ServerEntry srv = cfg.getSelectedServer();
                String sName = srv != null ? srv.name : "No Servers";
                ServerPinger.PingInfo spi = srv != null ? ServerPinger.get(srv.address) : null;
                boolean srvUp = spi != null && spi.onlineFlag;
                int dotCol = srv == null ? 0xFF71717A : (srvUp ? (spi.pingMs < 90 ? 0xFF10B981 : 0xFFFACC15) : (spi != null && spi.pinging ? 0xFFF59E0B : 0xFFEF4444));
                String pingTag = srvUp ? (" [" + spi.online + " | " + spi.pingMs + "ms]") : "";
                float reelOff = 0.0F;
                g.drawCircleFilled(10, 10, 3, ClientState.scaleAlpha(dotCol, wEase));
                g.text(trimText(g, sName + pingTag, bw - 22), 18, 6 + Math.round(reelOff), txt, tw.shadow);
                g.drawRoundedRect(6, 21, 18, 12, 3, ClientState.scaleAlpha(0xFF1C1C26, wEase)); g.text("<", 13, 23, ClientState.scaleAlpha(ClientState.UI_TEXT_MUTED, wEase), false);
                g.drawRoundedRect(27, 21, 18, 12, 3, ClientState.scaleAlpha(0xFF1C1C26, wEase)); g.text(">", 34, 23, ClientState.scaleAlpha(ClientState.UI_TEXT_MUTED, wEase), false);
                g.drawRoundedRect(49, 21, 40, 12, 3, ClientState.scaleAlpha(0xFF1C1C26, wEase)); g.text("Servers", 53, 23, ClientState.scaleAlpha(ClientState.UI_TEXT_MUTED, wEase), false);
                g.drawRoundedRect(93, 21, bw - 99, 12, 3, ClientState.scaleAlpha(accent, wEase));
                String jLbl = "JOIN"; g.text(jLbl, 93 + ((bw - 99) - g.textWidth(jLbl)) / 2, 23, ClientState.scaleAlpha(accentFg, wEase), false);
            } else if ("session_timer".equals(tw.id)) {
                long s = (System.currentTimeMillis() - ClientState.START_TIME_MS) / 1000L;
                String lbl = String.format("Uptime %02d:%02d:%02d", Long.valueOf(s / 3600L), Long.valueOf((s % 3600L) / 60L), Long.valueOf(s % 60L));
                g.text(lbl, (bw - g.textWidth(lbl)) / 2, (bh - 8) / 2, txt, tw.shadow);
            } else if ("mod_count".equals(tw.id)) {
                int en = 0; for (ClientConfig.HudModule hm : cfg.hudModules.values()) if (hm.enabled) en++;
                String lbl = "HUD Mods: " + en + "/" + cfg.hudModules.size();
                g.text(lbl, (bw - g.textWidth(lbl)) / 2, (bh - 8) / 2, txt, tw.shadow);
            } else if ("waypoint_count".equals(tw.id)) {
                String lbl = "Waypoints: " + cfg.waypoints.size() + " Saved";
                g.text(lbl, (bw - g.textWidth(lbl)) / 2, (bh - 8) / 2, txt, tw.shadow);
            } else if ("system_info".equals(tw.id)) {
                g.text("CPU: " + Runtime.getRuntime().availableProcessors() + " Cores", 10, 6, txt, tw.shadow);
                g.text(cachedRam, 10, 16, ClientState.scaleAlpha(ClientState.UI_TEXT_DIM, tw.textOpacity * wEase), false);
            } else if ("custom_note".equals(tw.id)) {
                String lbl = (tw.customText != null && !tw.customText.isEmpty()) ? tw.customText : "Welcome to Aetheria Client";
                g.text(lbl, (bw - g.textWidth(lbl)) / 2, (bh - 8) / 2, txt, tw.shadow);
            } else {
                String lbl = "singleplayer".equals(tw.id) ? "Singleplayer" : "multiplayer".equals(tw.id) ? "Multiplayer"
                    : "realms".equals(tw.id) ? "Minecraft Realms" : "options".equals(tw.id) ? "Options"
                    : "client_menu".equals(tw.id) ? "Client Menu" : "edit_hud".equals(tw.id) ? "Edit HUD" : "Quit (ESC)";
                int finalTxt = "quit".equals(tw.id) ? ClientState.lerpColor(txt, ClientState.scaleAlpha(0xFFFCA5A5, wEase), ht) : txt;
                g.text(lbl, (bw - g.textWidth(lbl)) / 2, (bh - 8) / 2, finalTxt, tw.shadow);
            }
        } finally { g.popTransform(); }
    }

    private String trimText(UiBridge.UiDraw g, String s, int maxW) {
        if (s == null || g.textWidth(s) <= maxW) return s == null ? "" : s;
        String t = s;
        while (t.length() > 3 && g.textWidth(t + "..") > maxW) t = t.substring(0, t.length() - 1);
        return t + "..";
    }

    private void pushUndo() {
        Map<String, double[]> snap = new LinkedHashMap<String, double[]>();
        for (ClientConfig.TitleWidget tw : ClientConfig.get().titleWidgets.values()) snap.put(tw.id, new double[]{tw.x, tw.y, tw.scale, tw.enabled ? 1.0 : 0.0});
        undoStack.push(snap); while (undoStack.size() > 25) undoStack.removeLast(); redoStack.clear();
    }
    private void applySnap(Map<String, double[]> snap) {
        for (Map.Entry<String, double[]> e : snap.entrySet()) {
            ClientConfig.TitleWidget tw = ClientConfig.get().titleWidgets.get(e.getKey());
            if (tw != null) { tw.x = e.getValue()[0]; tw.y = e.getValue()[1]; tw.scale = e.getValue()[2]; tw.enabled = e.getValue()[3] > 0.5; }
        }
        ClientConfig.get().save();
    }
    private void undo() {
        if (undoStack.isEmpty()) return;
        Map<String, double[]> cur = new LinkedHashMap<String, double[]>();
        for (ClientConfig.TitleWidget tw : ClientConfig.get().titleWidgets.values()) cur.put(tw.id, new double[]{tw.x, tw.y, tw.scale, tw.enabled ? 1.0 : 0.0});
        redoStack.push(cur); applySnap(undoStack.pop());
    }
    private void redo() {
        if (redoStack.isEmpty()) return;
        Map<String, double[]> cur = new LinkedHashMap<String, double[]>();
        for (ClientConfig.TitleWidget tw : ClientConfig.get().titleWidgets.values()) cur.put(tw.id, new double[]{tw.x, tw.y, tw.scale, tw.enabled ? 1.0 : 0.0});
        undoStack.push(cur); applySnap(redoStack.pop());
    }
    private boolean drawEditorToolbar(UiBridge.UiDraw g, int sw, int mx, int my, boolean click, HostActions actions, int accent, int accentFg) {
        int barW = 324, bx = sw / 2 - barW / 2, by = 6, bh = 20;
        if (click && (mx < bx || mx > bx + barW || my < by || my > by + bh)) return false;
        if (!click) g.drawRoundedRect(bx, by, barW, bh, 5, 0xCC09090B);
        int active = 0; for (ClientConfig.TitleWidget tw : ClientConfig.get().titleWidgets.values()) if (tw.enabled) active++;
        if (miniBtn(g, bx + 4, by + 2, 90, 16, "Widgets (" + active + "/" + ClientConfig.get().titleWidgets.size() + ")", 0xFF181822, ClientState.UI_TEXT, mx, my, click)) {
            catalogOpen = !catalogOpen;
            if (catalogOpen) { listFold.trigger(10); popupExpand.openFrom(bx + 4, by + 2, 90, 16, 4); } else popupExpand.close();
            return true;
        }
        if (miniBtn(g, bx + 98, by + 2, 36, 16, "Undo", 0xFF181822, undoStack.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, mx, my, click)) { undo(); return true; }
        if (miniBtn(g, bx + 137, by + 2, 36, 16, "Redo", 0xFF181822, redoStack.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, mx, my, click)) { redo(); return true; }
        if (miniBtn(g, bx + 176, by + 2, 54, 16, "Reset", 0xFF28181B, ClientState.UI_TEXT_MUTED, mx, my, click)) { pushUndo(); ClientConfig.get().resetTitleLayout(); ClientConfig.get().save(); return true; }
        if (miniBtn(g, bx + 234, by + 2, 86, 16, "Done Editing", accent, accentFg, mx, my, click)) { editorMode = false; catalogOpen = false; ClientConfig.get().save(); if (actions != null) actions.exitEditor(); return true; }
        return false;
    }

    private boolean renderServerPopup(UiBridge.UiDraw g, int sw, int sh, int mx, int my, boolean click, int accent, int accentFg, HostActions actions) {
        int pw = Math.min(340, sw - 20), ph = Math.min(260, sh - 50), px = Math.max(10, (sw - pw) / 2), py = Math.max(28, (sh - ph) / 2);
        int[] mr = popupExpand.isActive() ? popupExpand.interpolateRect(px, py, pw, ph, 8) : new int[]{px, py, pw, ph, 8};
        if (click && (mx < px || mx > px + pw || my < py || my > py + ph)) return false;
        ClientConfig cfg = ClientConfig.get();
        if (!click) {
            g.drawGlassCard(mr[0], mr[1], mr[2], mr[3], mr[4], 0xF20D0D14, accent);
            if (popupExpand.contentAlpha() < 0.25F) return false;
            g.enableScissor(mr[0], mr[1], mr[0] + mr[2], mr[1] + mr[3]);
            g.text("Saved Servers (" + cfg.savedServers.size() + ")", px + 10, py + 9, ClientState.UI_TEXT, false);
        }
        if (miniBtn(g, px + pw - 96, py + 6, 70, 16, "Browser", 0xFF1C2030, ClientState.UI_TEXT, mx, my, click)) {
            serverOpen = false; g.triggerBgTransition(22.0F, -10.0F); if (actions != null) actions.openMultiplayer(); if (!click) g.disableScissor(); return true;
        }
        if (miniBtn(g, px + pw - 22, py + 6, 16, 16, "x", 0xFF28181B, 0xFFFFFFFF, mx, my, click)) { serverOpen = false; srvInputFocus = 0; popupExpand.close(); if (!click) g.disableScissor(); return true; }

        int iy = py + 28, nW = 100, aW = pw - 178;
        boolean nHov = mx >= px + 10 && mx <= px + 10 + nW && my >= iy && my <= iy + 18;
        boolean aHov = mx >= px + 14 + nW && mx <= px + 14 + nW + aW && my >= iy && my <= iy + 18;
        if (!click) {
            inputGlow.drawInputBox(g, "ts_srv_n", px + 10, iy, nW, 18, 4, srvInputFocus == 1, accent, frameDt);
            g.text(srvNameInput.isEmpty() ? (srvInputFocus == 1 ? "_" : "Name...") : trimText(g, srvNameInput + (srvInputFocus == 1 ? "_" : ""), nW - 10), px + 15, iy + 5, srvNameInput.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
            inputGlow.drawInputBox(g, "ts_srv_a", px + 14 + nW, iy, aW, 18, 4, srvInputFocus == 2, accent, frameDt);
            g.text(srvAddrInput.isEmpty() ? (srvInputFocus == 2 ? "_" : "Server IP (e.g. play.server.net)...") : trimText(g, srvAddrInput + (srvInputFocus == 2 ? "_" : ""), aW - 10), px + 19 + nW, iy + 5, srvAddrInput.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
        } else if (nHov) { srvInputFocus = 1; return true; }
        else if (aHov) { srvInputFocus = 2; return true; }
        else srvInputFocus = 0;

        if (miniBtn(g, px + pw - 58, iy, 48, 18, "+ Add", accent, accentFg, mx, my, click)) {
            if (!srvAddrInput.trim().isEmpty()) {
                cfg.addServer(srvNameInput.trim(), srvAddrInput.trim());
                g.addGameServer(srvNameInput.trim(), srvAddrInput.trim());
                srvNameInput = ""; srvAddrInput = "";
            }
            if (!click) g.disableScissor();
            return true;
        }

        int ry = iy + 24;
        for (int i = 0; i < cfg.savedServers.size() && ry + 22 <= py + ph - 10; i++) {
            ClientConfig.ServerEntry s = cfg.savedServers.get(i);
            boolean sel = (i == cfg.selectedServerIndex);
            if (!click) {
                g.drawGlassCard(px + 10, ry, pw - 20, 20, 4, 0xFF151722, sel ? accent : ClientState.UI_BORDER);
                g.text(trimText(g, s.name + "  \u2022  " + s.address, pw - 118), px + 16, ry + 6, sel ? accent : ClientState.UI_TEXT, false);
            }
            if (miniBtn(g, px + pw - 96, ry + 2, 42, 16, "Join", accent, accentFg, mx, my, click)) {
                cfg.selectedServerIndex = i; cfg.save(); serverOpen = false; g.triggerBgTransition(22.0F, -10.0F);
                if (actions != null) actions.joinServer(s.address);
                if (!click) g.disableScissor();
                return true;
            }
            if (miniBtn(g, px + pw - 50, ry + 2, 34, 16, "Del", 0xFF3B1A1E, 0xFFFFFFFF, mx, my, click)) {
                cfg.removeServer(s.id); g.removeGameServer(s.address); if (!click) g.disableScissor(); return true;
            }
            ry += 23;
        }
        if (!click) g.disableScissor();
        return true;
    }

    private boolean renderAccountPopup(UiBridge.UiDraw g, int sw, int sh, int mx, int my, boolean click, int accent, int accentFg) {
        int pw = Math.min(310, sw - 20), ph = Math.min(250, sh - 50), px = Math.max(10, (sw - pw) / 2), py = Math.max(28, (sh - ph) / 2);
        int[] mr = popupExpand.isActive() ? popupExpand.interpolateRect(px, py, pw, ph, 6) : new int[]{px, py, pw, ph, 6};
        if (click && (mx < px || mx > px + pw || my < py || my > py + ph)) return false;
        ClientConfig cfg = ClientConfig.get();
        if (!click) {
            g.drawRoundedRect(mr[0], mr[1], mr[2], mr[3], mr[4], 0xEE0D0D14);
            if (popupExpand.contentAlpha() < 0.25F) return false;
            g.enableScissor(mr[0], mr[1], mr[0] + mr[2], mr[1] + mr[3]);
            g.text("Account Switcher (" + g.currentUsername() + ")", px + 10, py + 9, ClientState.UI_TEXT, false);
        }
        if (miniBtn(g, px + pw - 96, py + 6, 70, 16, "Sync MSA", 0xFF1A2E28, 0xFF6EE7B7, mx, my, click)) {
            MicrosoftAuth.syncFromLauncherAsync(null); if (!click) g.disableScissor(); return true;
        }
        if (miniBtn(g, px + pw - 22, py + 6, 16, 16, "x", 0xFF28181B, 0xFFFFFFFF, mx, my, click)) { accountOpen = false; accInputFocused = false; popupExpand.close(); if (!click) g.disableScissor(); return true; }
        int iy = py + 28, inW = pw - 78;
        boolean inHov = mx >= px + 10 && mx <= px + 10 + inW && my >= iy && my <= iy + 18;
        if (!click) {
            inputGlow.drawInputBox(g, "ts_acc", px + 10, iy, inW, 18, 5, accInputFocused, accent, frameDt);
            g.text(accInput.isEmpty() ? (accInputFocused ? "_" : "Type offline alt username...") : (accInput + (accInputFocused ? "_" : "")), px + 16, iy + 5, accInput.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
        } else if (inHov) { accInputFocused = true; return true; } else accInputFocused = false;
        if (miniBtn(g, px + pw - 62, iy, 52, 18, "+ Alt", accent, accentFg, mx, my, click)) {
            if (!accInput.trim().isEmpty()) { cfg.addAccount(accInput.trim(), "offline", "Alt"); g.switchAccount(accInput.trim(), "", "", "offline"); accInput = ""; }
            if (!click) g.disableScissor();
            return true;
        }
        int ry = iy + 24;
        for (int i = 0; i < cfg.accounts.size() && ry + 22 <= py + ph - 18; i++) {
            ClientConfig.AccountEntry a = cfg.accounts.get(i);
            boolean cur = a.name.equalsIgnoreCase(g.currentUsername());
            boolean isMsa = "msa".equalsIgnoreCase(a.type);
            if (!click) {
                g.drawGlassCard(px + 10, ry, pw - 20, 20, 4, 0xFF15151E, cur ? accent : 0);
                g.text((isMsa ? "[MSA] " : "[ALT] ") + a.name, px + 16, ry + 6, cur ? accent : (isMsa ? 0xFF6EE7B7 : ClientState.UI_TEXT), false);
            }
            if (miniBtn(g, px + pw - 80, ry + 2, 42, 16, cur ? "Active" : "Use", cur ? accent : 0xFF1E293B, cur ? accentFg : ClientState.UI_TEXT, mx, my, click)) {
                cfg.activeAccountId = a.id; cfg.save(); g.switchAccount(a.name, a.uuid, a.accessToken, a.type); if (!click) g.disableScissor(); return true;
            }
            if (miniBtn(g, px + pw - 34, ry + 2, 20, 16, "Del", 0xFF3B1A1E, 0xFFFFFFFF, mx, my, click)) { cfg.removeAccount(a.id); if (!click) g.disableScissor(); return true; }
            ry += 23;
        }
        if (!click) {
            String msg = !MicrosoftAuth.statusMsg.isEmpty() ? MicrosoftAuth.statusMsg : "For full Microsoft OAuth login, open Client Menu > Accounts";
            g.text(msg.length() > 54 ? msg.substring(0, 52) + ".." : msg, px + 10, py + ph - 13, ClientState.UI_TEXT_DIM, false);
            g.disableScissor();
        }
        return true;
    }

    private boolean renderCatalogPopup(UiBridge.UiDraw g, int sw, int sh, int mx, int my, boolean click, int accent, int accentFg) {
        int pw = Math.min(410, sw - 20), ph = Math.min(270, sh - 40), px = (sw - pw) / 2, py = Math.max(30, (sh - ph) / 2);
        int[] mr = popupExpand.isActive() ? popupExpand.interpolateRect(px, py, pw, ph, 6) : new int[]{px, py, pw, ph, 6};
        if (click && (mx < px || mx > px + pw || my < py || my > py + ph)) return false;
        if (!click) {
            g.drawRoundedRect(mr[0], mr[1], mr[2], mr[3], mr[4], 0xEE0D0D14);
            if (popupExpand.contentAlpha() < 0.25F) return false;
            g.enableScissor(mr[0], mr[1], mr[0] + mr[2], mr[1] + mr[3]);
            g.text("Title Widget Catalog (" + ClientConfig.get().titleWidgets.size() + " Widgets)", px + 12, py + 9, ClientState.UI_TEXT, false);
        }
        if (miniBtn(g, px + pw - 24, py + 6, 18, 16, "x", 0xFF28181B, 0xFFFFFFFF, mx, my, click)) { catalogOpen = false; popupExpand.close(); if (!click) g.disableScissor(); return true; }
        List<ClientConfig.TitleWidget> list = new ArrayList<ClientConfig.TitleWidget>(ClientConfig.get().titleWidgets.values());
        int colW = (pw - 26) / 2;
        for (int i = 0; i < list.size(); i++) {
            ClientConfig.TitleWidget tw = list.get(i);
            int col = i % 2, row = i / 2;
            int wx = px + 10 + col * (colW + 6), wy = py + 28 + row * 23;
            if (wy + 20 > py + ph - 6) break;
            if (!click) {
                g.drawGlassCard(wx, wy, colW, 20, 4, 0xFF14141D, tw.enabled ? accent : 0);
                g.text(tw.label, wx + 6, wy + 6, ClientState.UI_TEXT, false);
            }
            if (miniBtn(g, wx + colW - 36, wy + 2, 32, 16, tw.enabled ? "ON" : "OFF", tw.enabled ? accent : 0xFF23232E, tw.enabled ? accentFg : ClientState.UI_TEXT_MUTED, mx, my, click)) {
                tw.enabled = !tw.enabled; ClientConfig.get().save(); if (!click) g.disableScissor(); return true;
            }
        }
        if (!click) g.disableScissor();
        return true;
    }

    private boolean miniBtn(UiBridge.UiDraw g, int x, int y, int w, int h, String txt, int bg, int fg, int mx, int my, boolean click) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        if (!click) {
            float sc = hoverScale.scaleFor("tsm_" + txt + "_" + x, hov, frameDt, 1.05F);
            boolean p = SharedAnimationEngine.HoverScaleHelper.push(g, x + w * 0.5F, y + h * 0.5F, sc);
            try { g.drawRoundedRect(x, y, w, h, 4, hov ? ClientState.brightenArgb(bg, 18) : bg); g.text(txt, x + (w - g.textWidth(txt)) / 2, y + (h - 7) / 2, fg, false); }
            finally { SharedAnimationEngine.HoverScaleHelper.pop(g, p); }
        }
        if (hov && click) { g.playClickSound(); return true; } return false;
    }
}