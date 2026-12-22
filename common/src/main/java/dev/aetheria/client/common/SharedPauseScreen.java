package dev.aetheria.client.common;

import java.text.SimpleDateFormat;
import java.util.*;

public class SharedPauseScreen {
    public interface HostActions {
        void resumeGame();
        void openModMenu();
        void openHudEditor();
        void openWorldMap();
        void openWaypoints();
        void openOptions();
        default void openVideoSettings() { openOptions(); }
        default void openSoundSettings() { openOptions(); }
        default void openControls() { openOptions(); }
        default void openLanguage() { openOptions(); }
        default void openResourcePacks() { openOptions(); }
        default void openSkinCustomization() { openOptions(); }
        void openAdvancements();
        default void openStats() { openOptions(); }
        default void openToLan() {}
        void openServerList();
        void disconnect();
        default void exitEditor() { resumeGame(); }
    }

    private static final SimpleDateFormat CLOCK_FMT = new SimpleDateFormat("HH:mm:ss");
    private static final SimpleDateFormat DATE_FMT = new SimpleDateFormat("MMM dd, yyyy");

    private final boolean editorMode;
    private final Deque<Map<String, double[]>> undoStack = new ArrayDeque<Map<String, double[]>>();
    private final Deque<Map<String, double[]>> redoStack = new ArrayDeque<Map<String, double[]>>();
    private boolean catalogOpen = false;
    private String selectedId = "resume", draggingId = null, resizingId = null;
    private double dragStartMx = 0, dragStartMy = 0, dragOrigX = 0, dragOrigY = 0, resizeStartScale = 1.0, resizeStartX = 0;
    private int lastSw = 854, lastSh = 480;
    private long lastCacheMs = 0L;
    private String cachedTime = "00:00:00", cachedDate = "";

    private final long openedNs = System.nanoTime();
    private long lastFrameNs = System.nanoTime();
    private float frameDt = 0.016F;
    private final Map<String, Float> hoverAnim = new HashMap<String, Float>();

    private final SharedAnimationEngine.PushbackState catalogPushback = new SharedAnimationEngine.PushbackState();
    private final SharedAnimationEngine.SeesawTiltState toolbarSeesaw = new SharedAnimationEngine.SeesawTiltState();
    private final SharedAnimationEngine.SeesawTiltState quickStripSeesaw = new SharedAnimationEngine.SeesawTiltState();
    private final SharedAnimationEngine.Flip3DState chipFlip = new SharedAnimationEngine.Flip3DState();
    private final SharedAnimationEngine.SlotReelState profReel = new SharedAnimationEngine.SlotReelState();
    private final SharedAnimationEngine.KebabPopoverState headerKebab = new SharedAnimationEngine.KebabPopoverState();
    private final SharedCommandPalette cmdPalette = new SharedCommandPalette();

    public SharedPauseScreen() { this(false); }
    public SharedPauseScreen(boolean editorMode) {
        this.editorMode = editorMode;
        headerKebab.setItems(Arrays.asList(
            new SharedAnimationEngine.KebabItem("pk_menu", "Aetheria Menu", "fov_indicator", 0xFF22D3EE),
            new SharedAnimationEngine.KebabItem("pk_hud", "Edit HUD", "hotbar", 0xFF10B981),
            new SharedAnimationEngine.KebabItem("pk_map", "Worldmap", "minimap", 0xFFA855F7),
            new SharedAnimationEngine.KebabItem("pk_wp", "Waypoints", "waypoints", 0xFFF59E0B),
            new SharedAnimationEngine.KebabItem("pk_cmd", "Cmd Palette (Ctrl+K)", "crosshair", 0xFFFFFFFF)
        ));
    }

    public boolean isCapturingInput() { return cmdPalette.isOpen(); }

    private SharedCommandPalette.Host cmdHost(HostActions actions) {
        return new SharedCommandPalette.Host() {
            @Override public void openModConfig(String modId) { if (actions != null) actions.openModMenu(); }
            @Override public void openMenuTab(String tab, String subTab) { if ("waypoints".equals(tab) && actions != null) actions.openWaypoints(); else if (actions != null) actions.openModMenu(); }
            @Override public void openHudEditor() { if (actions != null) actions.openHudEditor(); }
            @Override public void openWorldMap() { if (actions != null) actions.openWorldMap(); }
            @Override public void openTitleEditor() { if (actions != null) actions.openModMenu(); }
            @Override public void openPauseEditor() { if (actions != null) actions.openModMenu(); }
            @Override public void closeAll() { if (actions != null) actions.resumeGame(); }
        };
    }

    private void refreshClock() {
        long now = System.currentTimeMillis();
        if (now - lastCacheMs < 500L) return;
        lastCacheMs = now;
        Date d = new Date(now);
        cachedTime = CLOCK_FMT.format(d);
        cachedDate = DATE_FMT.format(d);
    }

    public void render(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, int mx, int my) {
        this.lastSw = Math.max(1, sw); this.lastSh = Math.max(1, sh);
        refreshClock();
        long now = System.nanoTime();
        frameDt = Math.min(0.05F, Math.max(0.001F, (now - lastFrameNs) / 1_000_000_000.0F));
        lastFrameNs = now;

        catalogPushback.setOpen(catalogOpen);
        catalogPushback.step(frameDt);
        toolbarSeesaw.step(frameDt);
        quickStripSeesaw.step(frameDt);
        chipFlip.step(frameDt);
        profReel.step(frameDt);
        headerKebab.step(frameDt);

        ClientConfig cfg = ClientConfig.get();
        if (cfg.pauseWidgets.isEmpty()) cfg.resetPauseLayout();
        boolean anim = cfg.getBool("ui_animations", true);
        float openT = (anim && !editorMode) ? Math.min(1.0F, (now - openedNs) / 150_000_000.0F) : 1.0F;
        float ease = 1.0F - (float) Math.pow(1.0F - openT, 3);
        double pauseScale = editorMode ? 1.0 : Math.max(0.65, Math.min(1.45, cfg.getDouble("ui_pause_scale", 1.0)));
        float scale = (float) pauseScale;

        int umx = (int) Math.round((mx - sw / 2.0) / Math.max(0.4, scale) + sw / 2.0);
        int umy = (int) Math.round((my - sh / 2.0) / Math.max(0.4, scale) + sh / 2.0);

        double bgDim = Math.max(0.0, Math.min(0.90, cfg.getDouble("ui_pause_bg_dim", 0.55)));
        g.fill(0, 0, sw, sh, ClientState.withAlpha(0xFF05060A, Math.round((float) (bgDim * 255.0 * ease))));

        if (Math.abs(scale - 1.0F) > 0.002F) {
            g.pushTransform((sw / 2.0F) * (1.0F - scale), (sh / 2.0F) * (1.0F - scale), scale);
            renderStage(g, d, sw, sh, umx, umy);
            g.popTransform();
        } else {
            renderStage(g, d, sw, sh, umx, umy);
        }
        cmdPalette.render(g, sw, sh, mx, my, cmdHost(null));
    }

    private void renderStage(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, int mx, int my) {
        ClientConfig cfg = ClientConfig.get();
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();

        if (editorMode) {
            int stepX = Math.max(18, sw / 40), stepY = Math.max(18, sh / 40);
            for (int gx = stepX; gx < sw; gx += stepX) g.fill(gx, 0, gx + 1, sh, 0x0CFFFFFF);
            for (int gy = stepY; gy < sh; gy += stepY) g.fill(0, gy, sw, gy + 1, 0x0CFFFFFF);
            g.fill(sw / 2, 0, sw / 2 + 1, sh, 0x26FFFFFF);
            g.fill(0, sh / 2, sw, sh / 2 + 1, 0x26FFFFFF);
        }

        catalogPushback.pushBackground(g, 0, 0, sw, sh);
        for (ClientConfig.TitleWidget pw : cfg.pauseWidgets.values()) {
            if (!pw.enabled) continue;
            renderWidget(g, d, pw, sw, sh, mx, my, accent, accentFg);
            if (editorMode) {
                int[] b = getWidgetBounds(pw, sw, sh);
                boolean sel = pw.id.equals(selectedId);
                boolean hov = mx >= b[0] && mx <= b[0] + b[2] && my >= b[1] && my <= b[1] + b[3];
                if (sel) {
                    g.drawRoundedOutline(b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4, pw.borderRadius + 2, 2, "solid", accent, accent);
                    g.drawCircleFilled(b[0] + b[2] + 1, b[1] + b[3] + 1, 4, accent);
                    int cx = b[0] + b[2] - 3, cy = b[1] - 4;
                    g.drawCircleFilled(cx, cy, 5, 0xFFEF4444); g.text("x", cx - 2, cy - 4, 0xFFFFFFFF, false);
                } else if (hov) {
                    g.drawRoundedOutline(b[0] - 1, b[1] - 1, b[2] + 2, b[3] + 2, pw.borderRadius + 1, 1, "solid", ClientState.UI_BORDER_HOV, ClientState.UI_BORDER_HOV);
                }
            }
        }
        catalogPushback.popBackground(g);
        if (catalogPushback.isActive()) g.fill(0, 0, sw, sh, (catalogPushback.backdropDimAlpha() << 24) | 0x05060B);

        if (!editorMode && SharedAnimationEngine.isMenuMode("kebab")) {
            ClientConfig.TitleWidget hdr = cfg.pauseWidgets.get("header_card");
            if (hdr != null && hdr.enabled) {
                int[] hb = getWidgetBounds(hdr, sw, sh);
                headerKebab.renderOrClick(g, hb[0] + hb[2] - 24, hb[1] + 9, 16, 18, 138, true, mx, my, false, accent, hdr.borderRadius);
            }
        }

        if (editorMode) {
            if (catalogOpen) renderCatalogPopup(g, sw, sh, mx, my, false, accent, accentFg);
            drawEditorToolbar(g, sw, mx, my, false, null, accent, accentFg);
        }
    }

    public boolean mouseClicked(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, double mx, double my, HostActions actions) {
        if (cmdPalette.isOpen()) return cmdPalette.mouseClicked(g, sw, sh, mx, my, cmdHost(actions));
        this.lastSw = Math.max(1, sw); this.lastSh = Math.max(1, sh);
        ClientConfig cfg = ClientConfig.get();
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        double ps = editorMode ? 1.0 : Math.max(0.65, Math.min(1.45, cfg.getDouble("ui_pause_scale", 1.0)));
        int umx = (int) Math.round((mx - sw / 2.0) / ps + sw / 2.0);
        int umy = (int) Math.round((my - sh / 2.0) / ps + sh / 2.0);

        if (!editorMode && SharedAnimationEngine.isMenuMode("kebab")) {
            ClientConfig.TitleWidget hdr = cfg.pauseWidgets.get("header_card");
            if (hdr != null && hdr.enabled) {
                int[] hb = getWidgetBounds(hdr, sw, sh);
                String kPick = headerKebab.renderOrClick(g, hb[0] + hb[2] - 24, hb[1] + 9, 16, 18, 138, true, umx, umy, true, accent, hdr.borderRadius);
                if (kPick != null) {
                    if ("pk_menu".equals(kPick) && actions != null) actions.openModMenu();
                    else if ("pk_hud".equals(kPick) && actions != null) actions.openHudEditor();
                    else if ("pk_map".equals(kPick) && actions != null) actions.openWorldMap();
                    else if ("pk_wp".equals(kPick) && actions != null) actions.openWaypoints();
                    else if ("pk_cmd".equals(kPick)) cmdPalette.toggle();
                    return true;
                }
            }
        }

        if (editorMode) {
            if (drawEditorToolbar(g, sw, umx, umy, true, actions, accent, accentFg)) return true;
            if (catalogOpen) {
                if (renderCatalogPopup(g, sw, sh, umx, umy, true, accent, accentFg)) return true;
                catalogOpen = false; return true;
            }
            ClientConfig.TitleWidget sel = cfg.pauseWidgets.get(selectedId);
            if (sel != null && sel.enabled) {
                int[] b = getWidgetBounds(sel, sw, sh);
                if (Math.hypot(umx - (b[0] + b[2] - 3), umy - (b[1] - 4)) <= 7.0) {
                    g.playClickSound(); sel.enabled = false; cfg.save(); return true;
                }
                if (Math.hypot(umx - (b[0] + b[2] + 1), umy - (b[1] + b[3] + 1)) <= 8.0) {
                    pushUndo(); resizingId = sel.id; dragStartMx = umx; resizeStartX = umx; resizeStartScale = sel.scale; return true;
                }
            }
            List<ClientConfig.TitleWidget> list = new ArrayList<ClientConfig.TitleWidget>(cfg.pauseWidgets.values());
            for (int i = list.size() - 1; i >= 0; i--) {
                ClientConfig.TitleWidget pw = list.get(i); if (!pw.enabled) continue;
                int[] b = getWidgetBounds(pw, sw, sh);
                if (umx >= b[0] - 2 && umx <= b[0] + b[2] + 4 && umy >= b[1] - 2 && umy <= b[1] + b[3] + 4) {
                    selectedId = pw.id; pushUndo(); draggingId = pw.id; dragStartMx = umx; dragStartMy = umy; dragOrigX = pw.x; dragOrigY = pw.y; return true;
                }
            }
            return false;
        }

        List<ClientConfig.TitleWidget> list = new ArrayList<ClientConfig.TitleWidget>(cfg.pauseWidgets.values());
        for (int i = list.size() - 1; i >= 0; i--) {
            ClientConfig.TitleWidget pw = list.get(i); if (!pw.enabled) continue;
            int[] b = getWidgetBounds(pw, sw, sh);
            if (umx >= b[0] && umx <= b[0] + b[2] && umy >= b[1] && umy <= b[1] + b[3]) {
                if (handleWidgetClick(g, d, pw, b, umx, umy, actions)) return true;
            }
        }
        return false;
    }

    private boolean handleWidgetClick(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig.TitleWidget pw, int[] bounds, int mx, int my, HostActions actions) {
        if ("header_card".equals(pw.id) || "pause_clock".equals(pw.id) || "pause_player".equals(pw.id) || "pause_note".equals(pw.id)) return false;
        ClientConfig cfg = ClientConfig.get();
        if ("quick_toggles".equals(pw.id)) {
            double localX = (mx - bounds[0]) / Math.max(0.4, pw.scale);
            int qw = (280 - 12) / 4;
            int idx = (int) (localX / (qw + 4));
            quickStripSeesaw.tap(mx, bounds[0] + bounds[2] * 0.5F, bounds[2] * 0.5F);
            g.playClickSound();
            if (idx == 0) { cfg.setOption("util_fullbright", Boolean.valueOf(!cfg.getBool("util_fullbright", false))); chipFlip.trigger("qc_0"); }
            else if (idx == 1) { cfg.setOption("pvp_togglesprint", Boolean.valueOf(!cfg.getBool("pvp_togglesprint", true))); chipFlip.trigger("qc_1"); }
            else if (idx == 2) { ClientConfig.HudModule mm = cfg.hudModules.get("minimap"); if (mm != null) cfg.toggleModule(mm); chipFlip.trigger("qc_2"); }
            else { cfg.cycleProfilePreset(); profReel.spin("qc_3"); chipFlip.trigger("qc_3"); }
            return true;
        }
        g.playClickSound();
        if (actions == null) return true;
        if ("resume".equals(pw.id)) actions.resumeGame();
        else if ("client_menu".equals(pw.id)) actions.openModMenu();
        else if ("edit_hud".equals(pw.id)) actions.openHudEditor();
        else if ("worldmap".equals(pw.id)) actions.openWorldMap();
        else if ("waypoints".equals(pw.id)) actions.openWaypoints();
        else if ("mc_options".equals(pw.id)) actions.openOptions();
        else if ("video_settings".equals(pw.id)) actions.openVideoSettings();
        else if ("sound_settings".equals(pw.id)) actions.openSoundSettings();
        else if ("controls".equals(pw.id)) actions.openControls();
        else if ("language".equals(pw.id)) actions.openLanguage();
        else if ("resource_packs".equals(pw.id)) actions.openResourcePacks();
        else if ("skin_cust".equals(pw.id)) actions.openSkinCustomization();
        else if ("advancements".equals(pw.id)) actions.openAdvancements();
        else if ("stats".equals(pw.id)) actions.openStats();
        else if ("open_lan".equals(pw.id)) { if (d.isSingleplayer()) actions.openToLan(); }
        else if ("server_switcher".equals(pw.id)) actions.openServerList();
        else if ("disconnect".equals(pw.id)) actions.disconnect();
        return true;
    }

    public boolean mouseDragged(double mx, double my) {
        if (!editorMode) return false;
        ClientConfig cfg = ClientConfig.get();
        if (resizingId != null) {
            ClientConfig.TitleWidget pw = cfg.pauseWidgets.get(resizingId); if (pw == null) return false;
            pw.scale = Math.max(0.5, Math.min(2.0, Math.round((resizeStartScale + (mx - resizeStartX) / 120.0) * 20.0) / 20.0));
            return true;
        }
        if (draggingId != null) {
            ClientConfig.TitleWidget pw = cfg.pauseWidgets.get(draggingId); if (pw == null) return false;
            double nx = dragOrigX + (mx - dragStartMx) / Math.max(1.0, lastSw), ny = dragOrigY + (my - dragStartMy) / Math.max(1.0, lastSh);
            if (cfg.getBool("hud_snap_grid", true)) { nx = Math.round(nx * 40.0) / 40.0; ny = Math.round(ny * 40.0) / 40.0; }
            pw.x = Math.max(0.02, Math.min(0.98, nx)); pw.y = Math.max(0.03, Math.min(0.97, ny));
            return true;
        }
        return false;
    }

    public boolean mouseReleased() {
        if (!editorMode) return false;
        if (draggingId != null || resizingId != null) { draggingId = null; resizingId = null; ClientConfig.get().save(); return true; }
        return false;
    }

    public boolean mouseScrolled(double sy) {
        return cmdPalette.isOpen() && cmdPalette.mouseScrolled(sy);
    }

    public boolean keyPressedCode(int keyCode, HostActions actions) { return keyPressedCode(keyCode, false, null, actions); }
    public boolean keyPressedCode(int keyCode, boolean ctrlDown, UiBridge.UiDraw g, HostActions actions) {
        if (!editorMode && ((ctrlDown && keyCode == 75) || cmdPalette.isOpen())) {
            return cmdPalette.keyPressed(keyCode, ctrlDown, g, cmdHost(actions));
        }
        if (!editorMode) {
            if (keyCode == 256 && headerKebab.isOpen()) { headerKebab.close(); return true; }
            return false;
        }
        if (keyCode == 256) {
            if (catalogOpen) { catalogOpen = false; return true; }
            ClientConfig.get().save();
            if (actions != null) actions.exitEditor();
            return true;
        }
        if (selectedId != null) {
            ClientConfig.TitleWidget pw = ClientConfig.get().pauseWidgets.get(selectedId); if (pw == null) return false;
            double stepX = 1.0 / lastSw, stepY = 1.0 / lastSh;
            if (keyCode == 262) pw.x = Math.min(0.98, pw.x + stepX);
            else if (keyCode == 263) pw.x = Math.max(0.02, pw.x - stepX);
            else if (keyCode == 264) pw.y = Math.min(0.97, pw.y + stepY);
            else if (keyCode == 265) pw.y = Math.max(0.03, pw.y - stepY);
            else return false;
            ClientConfig.get().save(); return true;
        }
        return false;
    }

    public boolean charTyped(char ch) {
        return cmdPalette.isOpen() && cmdPalette.charTyped(ch);
    }

    private float animHover(String key, boolean hov) {
        Float p = hoverAnim.get(key);
        float cur = p != null ? p.floatValue() : 0.0F;
        cur = ClientConfig.get().getBool("ui_animations", true) ? (cur + ((hov ? 1.0F : 0.0F) - cur) * Math.min(1.0F, frameDt * 16.0F)) : (hov ? 1.0F : 0.0F);
        hoverAnim.put(key, Float.valueOf(cur));
        return cur;
    }

    private int[] getWidgetBounds(ClientConfig.TitleWidget pw, int sw, int sh) {
        int baseW = 136, baseH = 22;
        if ("header_card".equals(pw.id)) { baseW = 280; baseH = 38; }
        else if ("resume".equals(pw.id) || "disconnect".equals(pw.id)) { baseW = 280; baseH = 24; }
        else if ("quick_toggles".equals(pw.id)) { baseW = 280; baseH = 24; }
        else if ("pause_clock".equals(pw.id) || "pause_player".equals(pw.id)) { baseW = 148; baseH = 28; }
        else if ("pause_note".equals(pw.id)) { baseW = 220; baseH = 22; }
        int w = (int) Math.round(baseW * pw.scale), h = (int) Math.round(baseH * pw.scale);
        int x = (int) Math.round(pw.x * sw) - w / 2, y = (int) Math.round(pw.y * sh) - h / 2;
        return new int[]{Math.max(4, Math.min(sw - w - 4, x)), Math.max(4, Math.min(sh - h - 4, y)), w, h, baseW, baseH};
    }

    private void renderWidget(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig.TitleWidget pw, int sw, int sh, int mx, int my, int accent, int accentFg) {
        int[] b = getWidgetBounds(pw, sw, sh);
        int x = b[0], y = b[1], w = b[2], h = b[3], bw = b[4], bh = b[5];
        boolean nonBtn = "header_card".equals(pw.id) || "quick_toggles".equals(pw.id) || "pause_clock".equals(pw.id) || "pause_player".equals(pw.id) || "pause_note".equals(pw.id);
        boolean hov = !editorMode && !nonBtn && mx >= x && mx <= x + w && my >= y && my <= y + h;
        ClientConfig cfg = ClientConfig.get();

        g.pushTransform(x, y, (float) pw.scale);
        boolean stripTilt = "quick_toggles".equals(pw.id) && quickStripSeesaw.push(g, bw * 0.5F, bh * 0.5F);
        try {
            int rawBg = ClientState.parseHexColor(pw.bgColor, 0xFF151927);
            if (!nonBtn) rawBg = ClientState.lerpColor(rawBg, ClientState.brightenArgb(rawBg, 18), animHover("pw_" + pw.id, hov));
            int bg = ClientState.scaleAlpha(rawBg, pw.opacity);
            int baseTxt = pw.chroma ? ClientState.getChromaColor(1.2, 0.85, 45.0, pw.x, pw.y) : ClientState.parseHexColor(pw.textColor, 0xFFF4F4F5);
            int txt = ClientState.scaleAlpha(baseTxt, pw.textOpacity);
            int brdBase = pw.chroma ? baseTxt : ClientState.parseHexColor(pw.borderColor, ClientState.getThemeBorder());
            if (hov) brdBase = accent;
            int bwThick = pw.showBorder ? Math.max(1, Math.min(3, pw.borderWidth)) : 0;

            if (!"quick_toggles".equals(pw.id)) {
                g.drawGlassCard(0, 0, bw, bh, pw.borderRadius, bwThick, "solid", bg, brdBase, brdBase);
            }

            if ("header_card".equals(pw.id)) {
                SharedAnimationEngine.drawBrandLogo(g, 10, 6, true, accent, txt); g.text("PAUSE", 86, 9, ClientState.scaleAlpha(ClientState.UI_TEXT_MUTED, pw.textOpacity), false);
                String loc = d.hasWorld() ? (d.isSingleplayer() ? "Singleplayer" : d.serverIp()) : "Paused";
                String stats = d.fps() + " FPS  \u2022  " + (d.isSingleplayer() ? "Local" : (d.pingMs() + "ms"));
                g.text(trimText(g, loc + "  \u2022  " + stats, bw - 102), 12, 22, ClientState.scaleAlpha(ClientState.UI_TEXT_MUTED, pw.textOpacity), false);
                g.drawRoundedRect(bw - 82, 10, 52, 18, 4, ClientState.withAlpha(accent, 40));
                String prf = cfg.activeProfile.toUpperCase();
                g.text(prf, bw - 82 + (52 - g.textWidth(prf)) / 2, 15, accent, false);
            } else if ("quick_toggles".equals(pw.id)) {
                g.drawGlassCard(0, 0, bw, bh, pw.borderRadius, bwThick, "solid", ClientState.scaleAlpha(rawBg, pw.opacity * 0.65), brdBase, brdBase);
                int qGap = 4, qw = (bw - 8 - qGap * 3) / 4;
                boolean fb = cfg.getBool("util_fullbright", false);
                drawToggleChip(g, "qc_0", 4, 3, qw, bh - 6, "Bright", fb, accent);
                boolean ts = cfg.getBool("pvp_togglesprint", true);
                drawToggleChip(g, "qc_1", 4 + (qw + qGap), 3, qw, bh - 6, "Sprint", ts, accent);
                ClientConfig.HudModule mm = cfg.hudModules.get("minimap");
                boolean mmOn = mm != null && mm.enabled;
                drawToggleChip(g, "qc_2", 4 + (qw + qGap) * 2, 3, qw, bh - 6, "Map", mmOn, accent);
                drawToggleChip(g, "qc_3", 4 + (qw + qGap) * 3, 3, bw - 8 - (qw + qGap) * 3, bh - 6, "Prof >", false, accent);
            } else if ("pause_clock".equals(pw.id)) {
                g.text(cachedTime, 10, 6, txt, pw.shadow);
                g.text(cachedDate, 10, 16, ClientState.scaleAlpha(ClientState.UI_TEXT_DIM, pw.textOpacity), false);
            } else if ("pause_player".equals(pw.id)) {
                boolean isMsa = "msa".equalsIgnoreCase(g.currentAccountType());
                if (g.supportsPlayerHead()) {
                    g.drawPlayerHead(g.currentUsername(), g.currentUuid(), 5, (bh - 16) / 2, 16);
                } else {
                    g.drawCircleFilled(13, bh / 2, 6, ClientState.withAlpha(isMsa ? 0xFF10B981 : accent, 60));
                    g.drawCircleFilled(13, bh / 2, 3, isMsa ? 0xFF10B981 : 0xFFF59E0B);
                }
                g.text(g.currentUsername(), 24, 6, txt, pw.shadow);
                g.text(isMsa ? "Microsoft (MSA)" : "Offline Alt", 24, 16, ClientState.scaleAlpha(ClientState.UI_TEXT_DIM, pw.textOpacity), false);
            } else if ("pause_note".equals(pw.id)) {
                String lbl = (pw.customText != null && !pw.customText.isEmpty()) ? pw.customText : "Aetheria Client";
                g.text(lbl, (bw - g.textWidth(lbl)) / 2, (bh - 8) / 2, txt, pw.shadow);
            } else {
                String lbl = getButtonLabel(pw, d);
                int finalTxt = ("open_lan".equals(pw.id) && !d.isSingleplayer() && !editorMode) ? ClientState.UI_TEXT_DIM : txt;
                g.text(lbl, (bw - g.textWidth(lbl)) / 2, (bh - 8) / 2, finalTxt, pw.shadow);
            }
        } finally {
            quickStripSeesaw.pop(g, stripTilt);
            g.popTransform();
        }
    }

    private void drawToggleChip(UiBridge.UiDraw g, String key, int x, int y, int w, int h, String txt, boolean on, int accent) {
        boolean flip = chipFlip.isFlipping(key);
        float ft = chipFlip.progress(key);
        int col = flip && ft >= 0.45F ? chipFlip.flippedGlowColor(ft) : (on ? accent : ClientState.UI_TEXT_MUTED);
        float sx = flip ? Math.max(0.10F, Math.abs((float) Math.cos(ft * Math.PI))) : 1.0F;
        float rOff = "qc_3".equals(key) ? profReel.textReelOffsetY("qc_3", 12) : 0.0F;
        if (flip) g.pushTransformMatrix(x + w * 0.5F, y + h * 0.5F, 0.0F, sx, 1.0F);
        try {
            if (flip && ft >= 0.45F) g.drawGlowOrb(x + w * 0.5F, y + h * 0.5F, 11.0F, col, 0.65F);
            g.drawGlassCard(x, y, w, h, 4, on ? ClientState.withAlpha(col, 48) : 0xFF141620, on || flip ? col : ClientState.getThemeBorder());
            g.text(txt, x + (w - g.textWidth(txt)) / 2, y + (h - 7) / 2 + Math.round(rOff), col, false);
        } finally {
            if (flip) g.popTransform();
        }
    }

    private String getButtonLabel(ClientConfig.TitleWidget pw, UiBridge.HudData d) {
        if (pw.customText != null && !pw.customText.isEmpty()) return pw.customText;
        if ("resume".equals(pw.id)) return "Back to Game";
        if ("client_menu".equals(pw.id)) return "Aetheria Menu";
        if ("edit_hud".equals(pw.id)) return "Edit HUD";
        if ("worldmap".equals(pw.id)) return "Worldmap";
        if ("waypoints".equals(pw.id)) return "Waypoints";
        if ("mc_options".equals(pw.id)) return "Options...";
        if ("video_settings".equals(pw.id)) return "Video Settings";
        if ("sound_settings".equals(pw.id)) return "Music & Sounds";
        if ("controls".equals(pw.id)) return "Controls / Binds";
        if ("language".equals(pw.id)) return "Language";
        if ("resource_packs".equals(pw.id)) return "Resource Packs";
        if ("skin_cust".equals(pw.id)) return "Skin Custom...";
        if ("advancements".equals(pw.id)) return "Advancements";
        if ("stats".equals(pw.id)) return "Statistics";
        if ("open_lan".equals(pw.id)) return d.isSingleplayer() ? "Open to LAN" : "LAN (SP Only)";
        if ("server_switcher".equals(pw.id)) return "Switch Server";
        if ("disconnect".equals(pw.id)) return d.isSingleplayer() ? "Save & Quit to Title" : "Disconnect";
        return pw.label;
    }

    private void pushUndo() {
        Map<String, double[]> snap = new LinkedHashMap<String, double[]>();
        for (ClientConfig.TitleWidget tw : ClientConfig.get().pauseWidgets.values()) snap.put(tw.id, new double[]{tw.x, tw.y, tw.scale, tw.enabled ? 1.0 : 0.0});
        undoStack.push(snap); while (undoStack.size() > 25) undoStack.removeLast(); redoStack.clear();
    }
    private void applySnap(Map<String, double[]> snap) {
        for (Map.Entry<String, double[]> e : snap.entrySet()) {
            ClientConfig.TitleWidget tw = ClientConfig.get().pauseWidgets.get(e.getKey());
            if (tw != null) { tw.x = e.getValue()[0]; tw.y = e.getValue()[1]; tw.scale = e.getValue()[2]; tw.enabled = e.getValue()[3] > 0.5; }
        }
        ClientConfig.get().save();
    }
    private void undo() {
        if (undoStack.isEmpty()) return;
        Map<String, double[]> cur = new LinkedHashMap<String, double[]>();
        for (ClientConfig.TitleWidget tw : ClientConfig.get().pauseWidgets.values()) cur.put(tw.id, new double[]{tw.x, tw.y, tw.scale, tw.enabled ? 1.0 : 0.0});
        redoStack.push(cur); applySnap(undoStack.pop());
    }
    private void redo() {
        if (redoStack.isEmpty()) return;
        Map<String, double[]> cur = new LinkedHashMap<String, double[]>();
        for (ClientConfig.TitleWidget tw : ClientConfig.get().pauseWidgets.values()) cur.put(tw.id, new double[]{tw.x, tw.y, tw.scale, tw.enabled ? 1.0 : 0.0});
        undoStack.push(cur); applySnap(redoStack.pop());
    }
    private boolean drawEditorToolbar(UiBridge.UiDraw g, int sw, int mx, int my, boolean click, HostActions actions, int accent, int accentFg) {
        int barW = 326, bx = sw / 2 - barW / 2, by = 6, bh = 20;
        if (click && (mx < bx || mx > bx + barW || my < by || my > by + bh)) return false;
        boolean tilt = !click && toolbarSeesaw.push(g, bx + barW * 0.5F, by + bh * 0.5F);
        try {
            if (!click) g.drawRoundedRect(bx, by, barW, bh, 5, 0xDC09090B);
            int active = 0; for (ClientConfig.TitleWidget pw : ClientConfig.get().pauseWidgets.values()) if (pw.enabled) active++;
            if (miniBtn(g, bx + 4, by + 2, 92, 16, "Widgets (" + active + "/" + ClientConfig.get().pauseWidgets.size() + ")", 0xFF181822, ClientState.UI_TEXT, mx, my, click)) { toolbarSeesaw.tap(mx, bx + barW * 0.5F, barW * 0.5F); catalogOpen = !catalogOpen; return true; }
            if (miniBtn(g, bx + 100, by + 2, 36, 16, "Undo", 0xFF181822, undoStack.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, mx, my, click)) { toolbarSeesaw.tap(mx, bx + barW * 0.5F, barW * 0.5F); undo(); return true; }
            if (miniBtn(g, bx + 139, by + 2, 36, 16, "Redo", 0xFF181822, redoStack.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, mx, my, click)) { toolbarSeesaw.tap(mx, bx + barW * 0.5F, barW * 0.5F); redo(); return true; }
            if (miniBtn(g, bx + 178, by + 2, 54, 16, "Reset", 0xFF28181B, ClientState.UI_TEXT_MUTED, mx, my, click)) { toolbarSeesaw.tap(mx, bx + barW * 0.5F, barW * 0.5F); pushUndo(); ClientConfig.get().resetPauseLayout(); ClientConfig.get().save(); return true; }
            if (miniBtn(g, bx + 236, by + 2, 86, 16, "Done Editing", accent, accentFg, mx, my, click)) { toolbarSeesaw.tap(mx, bx + barW * 0.5F, barW * 0.5F); ClientConfig.get().save(); catalogOpen = false; if (actions != null) actions.exitEditor(); return true; }
            return false;
        } finally {
            toolbarSeesaw.pop(g, tilt);
        }
    }

    private boolean renderCatalogPopup(UiBridge.UiDraw g, int sw, int sh, int mx, int my, boolean click, int accent, int accentFg) {
        int pw = Math.min(430, sw - 20), ph = Math.min(295, sh - 40), px = (sw - pw) / 2, py = Math.max(30, (sh - ph) / 2);
        if (click && (mx < px || mx > px + pw || my < py || my > py + ph)) return false;
        if (!click) {
            g.drawGlassCard(px, py, pw, ph, 6, 0xF20D0D14, accent);
            g.text("Pause Screen Widget Catalog (" + ClientConfig.get().pauseWidgets.size() + " Widgets)", px + 12, py + 9, ClientState.UI_TEXT, false);
        }
        if (miniBtn(g, px + pw - 24, py + 6, 18, 16, "x", 0xFF28181B, 0xFFFFFFFF, mx, my, click)) { catalogOpen = false; return true; }
        List<ClientConfig.TitleWidget> list = new ArrayList<ClientConfig.TitleWidget>(ClientConfig.get().pauseWidgets.values());
        int colW = (pw - 26) / 2;
        for (int i = 0; i < list.size(); i++) {
            ClientConfig.TitleWidget w = list.get(i);
            int col = i % 2, row = i / 2;
            int wx = px + 10 + col * (colW + 6), wy = py + 28 + row * 23;
            if (wy + 20 > py + ph - 6) break;
            if (!click) {
                g.drawGlassCard(wx, wy, colW, 20, 4, 0xFF14141D, w.enabled ? accent : 0);
                g.text(trimText(g, w.label, colW - 44), wx + 6, wy + 6, ClientState.UI_TEXT, false);
            }
            if (miniBtn(g, wx + colW - 36, wy + 2, 32, 16, w.enabled ? "ON" : "OFF", w.enabled ? accent : 0xFF23232E, w.enabled ? accentFg : ClientState.UI_TEXT_MUTED, mx, my, click)) {
                w.enabled = !w.enabled; ClientConfig.get().save(); return true;
            }
        }
        return true;
    }

    private boolean miniBtn(UiBridge.UiDraw g, int x, int y, int w, int h, String txt, int bg, int fg, int mx, int my, boolean click) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        if (!click) { g.drawRoundedRect(x, y, w, h, 4, hov ? ClientState.brightenArgb(bg, 18) : bg); g.text(txt, x + (w - g.textWidth(txt)) / 2, y + (h - 7) / 2, fg, false); }
        if (hov && click) { g.playClickSound(); return true; } return false;
    }

    private String trimText(UiBridge.UiDraw g, String s, int maxW) {
        if (s == null || g.textWidth(s) <= maxW) return s == null ? "" : s;
        String t = s;
        while (t.length() > 3 && g.textWidth(t + "..") > maxW) t = t.substring(0, t.length() - 1);
        return t + "..";
    }
}