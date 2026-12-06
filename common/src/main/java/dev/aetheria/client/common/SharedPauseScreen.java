package dev.aetheria.client.common;

import java.util.*;

public class SharedPauseScreen {
    public interface HostActions {
        void resumeGame();
        void openModMenu();
        void openHudEditor();
        void openWorldMap();
        void openWaypoints();
        void openOptions();
        void openAdvancements();
        void openServerList();
        void disconnect();
    }

    private final long openedNs = System.nanoTime();
    private long lastFrameNs = System.nanoTime();
    private float frameDt = 0.016F;
    private final Map<String, Float> hoverAnim = new HashMap<String, Float>();

    public void render(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, int mx, int my) {
        long now = System.nanoTime();
        frameDt = Math.min(0.05F, Math.max(0.001F, (now - lastFrameNs) / 1_000_000_000.0F));
        lastFrameNs = now;

        ClientConfig cfg = ClientConfig.get();
        boolean anim = cfg.getBool("ui_animations", true);
        float openT = anim ? Math.min(1.0F, (now - openedNs) / 160_000_000.0F) : 1.0F;
        float ease = 1.0F - (float) Math.pow(1.0F - openT, 3);
        double pauseScale = Math.max(0.65, Math.min(1.45, cfg.getDouble("ui_pause_scale", 1.0)));
        float scale = (0.94F + 0.06F * ease) * (float) pauseScale;

        int umx = (int) Math.round((mx - sw / 2.0) / Math.max(0.4, scale) + sw / 2.0);
        int umy = (int) Math.round((my - sh / 2.0) / Math.max(0.4, scale) + sh / 2.0);

        g.fill(0, 0, sw, sh, ClientState.withAlpha(0xFF05060A, Math.round(145 * ease)));
        if (Math.abs(scale - 1.0F) > 0.002F) {
            g.pushTransform((sw / 2.0F) * (1.0F - scale), (sh / 2.0F) * (1.0F - scale), scale);
            handleFrame(g, d, sw, sh, umx, umy, false, null);
            g.popTransform();
        } else {
            handleFrame(g, d, sw, sh, umx, umy, false, null);
        }
    }

    public boolean mouseClicked(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, double mx, double my, HostActions actions) {
        double ps = Math.max(0.65, Math.min(1.45, ClientConfig.get().getDouble("ui_pause_scale", 1.0)));
        int umx = (int) Math.round((mx - sw / 2.0) / ps + sw / 2.0);
        int umy = (int) Math.round((my - sh / 2.0) / ps + sh / 2.0);
        return handleFrame(g, d, sw, sh, umx, umy, true, actions);
    }

    private float animHover(String key, boolean hov) {
        Float p = hoverAnim.get(key);
        float cur = p != null ? p.floatValue() : 0.0F;
        cur = ClientConfig.get().getBool("ui_animations", true) ? (cur + ((hov ? 1.0F : 0.0F) - cur) * Math.min(1.0F, frameDt * 16.0F)) : (hov ? 1.0F : 0.0F);
        hoverAnim.put(key, Float.valueOf(cur));
        return cur;
    }

    private boolean handleFrame(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, int mx, int my, boolean click, HostActions actions) {
        ClientConfig cfg = ClientConfig.get();
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        int rad = Math.max(4, Math.min(18, (int) Math.round(cfg.getDouble("ui_menu_rounding", 8.0))));

        int pw = Math.min(316, sw - 24), ph = 278;
        int px = (sw - pw) / 2, py = (sh - ph) / 2;

        if (!click) {
            g.drawGlassCard(px, py, pw, ph, rad, ClientState.withAlpha(ClientState.getThemePanelRgb(), 240), ClientState.getThemeBorder());
            g.drawRoundedRect(px + 1, py + 1, pw - 2, 42, Math.max(2, rad - 1), ClientState.getThemeHeaderBg());
            g.fill(px + 1, py + 43, px + pw - 1, py + 44, ClientState.getThemeBorder());

            String title = "AETHERIA PAUSE";
            g.text(title, px + 14, py + 11, ClientState.UI_TEXT, false);
            String loc = d.hasWorld() ? (d.isSingleplayer() ? "Singleplayer" : d.serverIp()) : "In World";
            String stats = d.fps() + " FPS  \u2022  " + (d.isSingleplayer() ? "Local" : (d.pingMs() + "ms"));
            g.text(trimText(g, loc + "  \u2022  " + stats, pw - 86), px + 14, py + 25, ClientState.UI_TEXT_MUTED, false);

            g.drawRoundedRect(px + pw - 68, py + 12, 54, 18, 4, ClientState.withAlpha(accent, 38));
            String prf = cfg.activeProfile.toUpperCase();
            g.text(prf, px + pw - 68 + (54 - g.textWidth(prf)) / 2, py + 17, accent, false);
        }

        int bx = px + 14, bw = pw - 28, halfW = (bw - 8) / 2, y = py + 52;

        // Primary Resume
        if (drawBtn(g, "ps_res", bx, y, bw, 26, Math.max(3, rad / 2), "Back to Game", accent, accentFg, true, mx, my, click)) {
            if (actions != null) actions.resumeGame(); return true;
        }
        y += 32;

        // Mod Menu + Edit HUD
        if (drawBtn(g, "ps_mod", bx, y, halfW, 24, Math.max(3, rad / 2), "Aetheria Menu", 0xFF1B1F30, ClientState.UI_TEXT, false, mx, my, click)) {
            if (actions != null) actions.openModMenu(); return true;
        }
        if (drawBtn(g, "ps_hud", bx + halfW + 8, y, bw - halfW - 8, 24, Math.max(3, rad / 2), "Edit HUD", 0xFF1B1F30, ClientState.UI_TEXT, false, mx, my, click)) {
            if (actions != null) actions.openHudEditor(); return true;
        }
        y += 30;

        // Worldmap + Waypoints
        if (drawBtn(g, "ps_map", bx, y, halfW, 24, Math.max(3, rad / 2), "Worldmap", 0xFF161924, ClientState.UI_TEXT, false, mx, my, click)) {
            if (actions != null) actions.openWorldMap(); return true;
        }
        if (drawBtn(g, "ps_wp", bx + halfW + 8, y, bw - halfW - 8, 24, Math.max(3, rad / 2), "Waypoints", 0xFF161924, ClientState.UI_TEXT, false, mx, my, click)) {
            if (actions != null) actions.openWaypoints(); return true;
        }
        y += 30;

        // Options + Advancements/Servers
        if (drawBtn(g, "ps_opt", bx, y, halfW, 24, Math.max(3, rad / 2), "MC Options...", 0xFF161924, ClientState.UI_TEXT, false, mx, my, click)) {
            if (actions != null) actions.openOptions(); return true;
        }
        String rLbl = d.isSingleplayer() ? "Advancements" : "Switch Server";
        if (drawBtn(g, "ps_right", bx + halfW + 8, y, bw - halfW - 8, 24, Math.max(3, rad / 2), rLbl, 0xFF161924, ClientState.UI_TEXT, false, mx, my, click)) {
            if (actions != null) { if (d.isSingleplayer()) actions.openAdvancements(); else actions.openServerList(); }
            return true;
        }
        y += 34;

        // Quick Toggles Strip
        if (!click) {
            g.text("QUICK TOGGLES", bx, y, ClientState.UI_TEXT_DIM, false);
        }
        y += 12;
        int qGap = 4, qw = (bw - qGap * 3) / 4;
        boolean fb = cfg.getBool("util_fullbright", false);
        if (drawBtn(g, "ps_qfb", bx, y, qw, 20, 4, "Bright", fb ? ClientState.withAlpha(accent, 48) : 0xFF141620, fb ? accent : ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
            cfg.setOption("util_fullbright", Boolean.valueOf(!fb)); return true;
        }
        boolean ts = cfg.getBool("pvp_togglesprint", true);
        if (drawBtn(g, "ps_qts", bx + (qw + qGap), y, qw, 20, 4, "Sprint", ts ? ClientState.withAlpha(accent, 48) : 0xFF141620, ts ? accent : ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
            cfg.setOption("pvp_togglesprint", Boolean.valueOf(!ts)); return true;
        }
        ClientConfig.HudModule mm = cfg.hudModules.get("minimap");
        boolean mmOn = mm != null && mm.enabled;
        if (drawBtn(g, "ps_qmm", bx + (qw + qGap) * 2, y, qw, 20, 4, "Map", mmOn ? ClientState.withAlpha(accent, 48) : 0xFF141620, mmOn ? accent : ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
            if (mm != null) cfg.toggleModule(mm); return true;
        }
        if (drawBtn(g, "ps_qpr", bx + (qw + qGap) * 3, y, bw - (qw + qGap) * 3, 20, 4, "Prof >", 0xFF141620, ClientState.UI_TEXT, false, mx, my, click)) {
            cfg.cycleProfilePreset(); return true;
        }
        y += 28;

        // Disconnect
        String discTxt = d.isSingleplayer() ? "Save & Quit to Title" : "Disconnect";
        if (drawBtn(g, "ps_disc", bx, y, bw, 24, Math.max(3, rad / 2), discTxt, 0xFF36171C, 0xFFFCA5A5, false, mx, my, click)) {
            if (actions != null) actions.disconnect(); return true;
        }
        return false;
    }

    private String trimText(UiBridge.UiDraw g, String s, int maxW) {
        if (s == null || g.textWidth(s) <= maxW) return s == null ? "" : s;
        String t = s;
        while (t.length() > 3 && g.textWidth(t + "..") > maxW) t = t.substring(0, t.length() - 1);
        return t + "..";
    }

    private boolean drawBtn(UiBridge.UiDraw g, String id, int x, int y, int w, int h, int rad, String txt, int bg, int fg, boolean solidAccent, int mx, int my, boolean click) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        if (!click) {
            int col = ClientState.lerpColor(bg, ClientState.brightenArgb(bg, solidAccent ? -20 : 18), animHover(id, hov));
            g.drawGlassCard(x, y, w, h, rad, col, solidAccent ? bg : ClientState.getThemeBorder());
            g.text(txt, x + (w - g.textWidth(txt)) / 2, y + (h - 7) / 2, fg, false);
        }
        if (hov && click) { g.playClickSound(); return true; }
        return false;
    }
}