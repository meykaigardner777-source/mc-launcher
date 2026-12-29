package dev.aetheria.client.common;

import java.text.SimpleDateFormat;
import java.util.*;

public final class SharedHudRenderer {
    public static final int XHAIR_GRID_SIZE = 15;
    public static final String DEFAULT_CUSTOM_PIXELS =
        "000000000000000000000000000000000000000000000" +
        "000000000000000000000010000000000000010000000" +
        "000000000000000000011000110000000000000000000" +
        "000000010000000000000010000000000000000000000" +
        "000000000000000000000000000000000000000000000";
    public static final String DEFAULT_TARGET_CUSTOM_PIXELS =
        "000000000000000000000000000000000000000000000" +
        "000000000000000000010010010000000001010100000" +
        "000000000000000000011010110000000000000000000" +
        "000001010100000000010010010000000000000000000" +
        "000000000000000000000000000000000000000000000";

    private static final SimpleDateFormat CLOCK_12 = new SimpleDateFormat("hh:mm a"), CLOCK_12S = new SimpleDateFormat("hh:mm:ss a");
    private static final SimpleDateFormat CLOCK_24 = new SimpleDateFormat("HH:mm"), CLOCK_24S = new SimpleDateFormat("HH:mm:ss");
    private static long lastClockSec = -1L, lastSysCacheMs = 0L, lastDurSec = -1L, lastHudAnimNs = System.nanoTime();
    private static boolean lastClock24 = false, lastClockSecFlag = false, prevSprintState = false;
    private static String cachedClockStr = "", cachedRamStr = "RAM: --", cachedCpuStr = "CPU: --", cachedGcStr = "GC: --", cachedDurStr = "00:00";
    private static final Map<String, Float> KEY_FADE = new HashMap<String, Float>();

    private static int prevHotbarSlot = -1, prevCombo = 0;
    private static String prevToast = "";
    private static float toastFoldT = 0.0F, comboPopT = 0.0F;
    private static final SharedAnimationEngine.SlidingTabBar hotbarPill = new SharedAnimationEngine.SlidingTabBar(false);
    private static final SharedAnimationEngine.SpringToggleController hudToggleMorph = new SharedAnimationEngine.SpringToggleController();

    // Music Visualizer Peaks & Lyrics Animation State
    private static final float[] VIZ_PEAKS = new float[32];
    private static int lastLyricIdx = -999;
    private static String lastLyricStr = "";
    private static float lyricAnimT = 1.0F;

    private SharedHudRenderer() {}

    public static void renderInGame(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh) {
        long nowNs = System.nanoTime();
        float dt = Math.min(0.05F, Math.max(0.001F, (nowNs - lastHudAnimNs) / 1_000_000_000.0F));
        lastHudAnimNs = nowNs;

        ClientState.recordFrameSample(d.fps());
        ClientState.tickComboTimeout();
        if (d.hasWorld()) {
            ClientState.updatePlayerPos(d.x(), d.y(), d.z(), d.dimensionId(), d.worldKey());
            ClientState.sampleTelemetry(d.pingMs(), d.worldTime(), d.posX(), d.posY(), d.posZ(), d.yaw(), d.pitch(), d.health());
        }

        ClientConfig cfg = ClientConfig.get();
        boolean hudAnims = cfg.cachedHudAnims && cfg.cachedUiAnims;
        if (hudAnims) {
            hudToggleMorph.stepAll(dt);
            if (comboPopT > 0.0F) comboPopT = Math.max(0.0F, comboPopT - dt * 4.5F);
        }
        if (lyricAnimT < 1.0F) lyricAnimT = Math.min(1.0F, lyricAnimT + dt * 4.2F);

        renderLowHpVignette(g, d, cfg, sw, sh);
        renderKillFlashOverlay(g, cfg, sw, sh);
        if (!d.isF1Hidden()) {
            renderWaypointsInWorld(g, d, cfg, sw, sh);
            renderCrosshair(g, d, sw, sh);
            renderAppleSkinHungerOverlay(g, d, cfg, sw, sh);
            renderHotbarAnimations(g, d, cfg, sw, sh, hudAnims);
            renderPingAboveHotbar(g, d, cfg, sw, sh);
            renderLowDurabilityBanner(g, sw);
            renderToastBanner(g, sw, dt, hudAnims);
        }

        if (hudAnims && d.hasWorld()) {
            boolean spr = d.isSprinting();
            if (spr != prevSprintState) { prevSprintState = spr; hudToggleMorph.triggerIconMorph("togglesprint"); }
            int cmb = ClientState.getComboCount();
            if (cmb != prevCombo) { prevCombo = cmb; if (cmb > 0) comboPopT = 1.0F; }
        }

        boolean globalShadow = cfg.cachedHudShadow;
        for (ClientConfig.HudModule m : cfg.hudModules.values()) {
            if (!m.enabled || "hotbar".equals(m.id) || "low_hp_vignette".equals(m.id) || "chat_box".equals(m.id)) continue;
            if (m.hideInF1 && d.isF1Hidden()) continue;
            if (m.hideInChat && d.isChatOpen()) continue;
            if (m.hideInInventory && d.isInventoryOpen()) continue;
            if (m.hideInF3 && d.isF3Open()) continue;
            if ("togglesprint".equals(m.id) && cfg.getBool("togglesprint_hide_hud", false)) continue;
            if ("saturation".equals(m.id) && "appleskin".equalsIgnoreCase(cfg.getString("saturation_style", "appleskin"))) continue;
            if (("minimap".equals(m.id) || "waypoints".equals(m.id)) && ClientState.isServerSafeRestricted()) continue;
            renderModule(g, d, m, sw, sh, globalShadow && m.shadow, false);
        }
    }

    private static void renderHotbarAnimations(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig cfg, int sw, int sh, boolean hudAnims) {
        if (!d.hasWorld()) return;
        int slot = Math.max(0, Math.min(8, d.selectedHotbarSlot()));
        ClientConfig.HudModule hb = cfg.hudModules.get("hotbar");
        boolean hbEnabled = hb != null && hb.enabled;
        boolean customHb = hbEnabled && (Math.abs(hb.x - 0.5) > 0.002 || Math.abs(hb.y - 1.0) > 0.002 || Math.abs(hb.scale - 1.0) > 0.01);
        int hbX = sw / 2 - 91, hbY = sh - 22;
        float sc = 1.0F;
        if (customHb) {
            int[] b = getModulePixelBounds(g, d, hb, sw, sh);
            hbX = b[0]; hbY = b[1]; sc = (float) Math.max(0.25, Math.min(4.0, hb.scale));
        }
        int accent = ClientState.getAccentColor();

        if (hbEnabled && cfg.getBool("hotbar_custom_bg", false)) {
            int bgCol = ClientState.scaleAlpha(ClientState.parseHexColor(hb.bgColor, 0xFF09090B), cfg.cachedGlobalOpacity >= 0 ? cfg.cachedGlobalOpacity : hb.opacity);
            int brdCol = hb.border ? ClientState.parseHexColor(hb.borderColor, accent) : ClientState.withAlpha(accent, 90);
            int rad = cfg.cachedGlobalRound >= 0 ? cfg.cachedGlobalRound : Math.max(2, Math.min(10, hb.borderRadius));
            g.drawGlassCard(hbX - 2, hbY - 2, Math.round(182 * sc) + 4, Math.round(22 * sc) + 4, rad, bgCol, brdCol);
        }

        String selStyle = hbEnabled ? cfg.getString("hotbar_sel_style", "pill") : (hudAnims ? "pill" : "off");
        float slotX = hbX + (1.0F + slot * 20.0F) * sc;
        float slotW = 20.0F * sc;
        float slotH = 20.0F * sc;
        if ("pill".equalsIgnoreCase(selStyle) && hudAnims) {
            hotbarPill.updateTarget("slot_" + slot, slotX, hbY, slotW, slotH, 0.016F);
            if (prevHotbarSlot != slot) prevHotbarSlot = slot;
            hotbarPill.renderPillAndNotch(g, accent, Math.round(4.0F * sc));
        } else if ("underline".equalsIgnoreCase(selStyle)) {
            g.drawRoundedRect(Math.round(slotX + 2 * sc), Math.round(hbY + slotH - 2), Math.max(4, Math.round(slotW - 4 * sc)), 2, 1, accent);
        } else if ("box".equalsIgnoreCase(selStyle)) {
            g.drawRoundedOutline(Math.round(slotX), hbY, Math.round(slotW), Math.round(slotH), Math.round(3.0F * sc), 1, "solid", accent, accent);
        }

        if (hbEnabled && cfg.getBool("hotbar_slot_numbers", false)) {
            float nSc = Math.max(0.45F, sc * 0.62F);
            for (int i = 0; i < 9; i++) {
                float sx = hbX + (2.5F + i * 20.0F) * sc;
                g.pushTransform(sx, hbY + 2.0F * sc, nSc);
                try { g.text(String.valueOf(i + 1), 0, 0, i == slot ? accent : 0xAAFFFFFF, true); }
                finally { g.popTransform(); }
            }
        }

        if (hbEnabled && cfg.getBool("hotbar_attack_bar", false)) {
            float atk = Math.max(0.0F, Math.min(1.0F, d.attackCooldownPct()));
            if (atk < 0.99F) {
                g.drawProgressBar(hbX, hbY - 4, Math.round(182 * sc), 2, 1, atk, 0x66000000, accent);
            }
        }

        if (hbEnabled && cfg.getBool("hotbar_held_info", false)) {
            String hName = d.heldItemName();
            if (hName != null && !hName.isEmpty()) {
                String dur = d.heldToolDurability();
                String info = (dur != null && !dur.endsWith("--") && dur.contains(": "))
                    ? (hName + " (" + dur.substring(dur.lastIndexOf(": ") + 2) + ")")
                    : hName;
                int iw = g.textWidth(info) + 12;
                int ix = hbX + Math.round(91 * sc) - iw / 2;
                int iy = hbY - (d.showSurvivalBars() ? 38 : 18);
                g.drawGlassCard(ix, iy, iw, 13, 4, 0xB809090B, ClientState.withAlpha(accent, 110));
                g.text(info, ix + 6, iy + 3, 0xFFF4F4F5, true);
            }
        }
    }

    private static void renderWaypointsInWorld(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig cfg, int sw, int sh) {
        if (!d.hasWorld() || !cfg.cachedWpMarkers || cfg.waypoints.isEmpty()) return;
        boolean anyWp = false;
        for (int i = 0; i < cfg.waypoints.size(); i++) if (cfg.waypoints.get(i).enabled) { anyWp = true; break; }
        if (!anyWp) return;
        String globalStyle = cfg.cachedWpStyle.toLowerCase();
        boolean netherSync = cfg.cachedWpNetherSync, showDist = cfg.cachedWpShowDist;
        boolean beam = cfg.cachedWpBeacon, offscreen = cfg.cachedWpOffscreen;

        double camX = d.camX(), camY = d.camY(), camZ = d.camZ();
        double yawRad = Math.toRadians(d.camYaw()), pitchRad = Math.toRadians(d.camPitch());
        double cosP = Math.cos(pitchRad), sinP = Math.sin(pitchRad), sinY = Math.sin(yawRad), cosY = Math.cos(yawRad);
        double fx = -sinY * cosP, fy = -sinP, fz = cosY * cosP, rx = -cosY, rz = -sinY, ux = -sinY * sinP, uy = cosP, uz = cosY * sinP;
        double effFov = Math.max(10.0, d.fovDegrees() / Math.max(1.0F, ClientState.getSmoothedZoomDivisor()));
        double tanHalf = Math.tan(Math.toRadians(effFov) * 0.5), halfH = sh * 0.5;
        String curDim = d.dimensionId();
        boolean proxFade = cfg.cachedWpProxFade;
        boolean declutter = cfg.cachedWpDeclutter;
        List<int[]> placedBoxes = declutter ? new ArrayList<int[]>() : null;

        for (int i = 0; i < cfg.waypoints.size(); i++) {
            ClientConfig.Waypoint wp = cfg.waypoints.get(i);
            String style = (wp.style != null && !wp.style.isEmpty() && !"global".equalsIgnoreCase(wp.style)) ? wp.style.toLowerCase() : globalStyle;
            int wpRad = Math.max(0, Math.min(20, wp.borderRadius));
            double[] pos = ClientState.resolveWaypointCoords(wp, curDim, netherSync);
            if (pos == null) continue;
            double dx = (pos[0] + 0.5) - camX, dy = (pos[1] + 1.1) - camY, dz = (pos[2] + 0.5) - camZ;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz), camFwd = dx * fx + dy * fy + dz * fz;
            double camRight = dx * rx + dz * rz, camUp = dx * ux + dy * uy + dz * uz;
            int col = ClientState.parseHexColor(wp.color, 0xFF22D3EE);
            String label = wp.name + (pos[3] == 1.0 ? " (OW)" : (pos[3] == 2.0 ? " (N)" : ""));
            String distStr = showDist ? (Math.round(dist) + "m") : "";

            if (camFwd > 0.35) {
                double fadeAlpha = (proxFade && dist < 5.5) ? Math.max(0.22, (dist - 1.2) / 4.3) : 1.0;
                double sx = (sw * 0.5) + (camRight / (camFwd * tanHalf)) * halfH, sy = (sh * 0.5) - (camUp / (camFwd * tanHalf)) * halfH;
                if (placedBoxes != null) {
                    int isx = (int) Math.round(sx), isy = (int) Math.round(sy);
                    for (int pass = 0; pass < 5; pass++) {
                        boolean clash = false;
                        for (int p = 0; p < placedBoxes.size(); p++) {
                            int[] pb = placedBoxes.get(p);
                            if (Math.abs(isx - pb[0]) < 86 && Math.abs(isy - pb[1]) < 17) { clash = true; break; }
                        }
                        if (!clash) break;
                        isy -= 18;
                    }
                    sy = isy;
                    placedBoxes.add(new int[]{isx, isy});
                }
                col = ClientState.scaleAlpha(col, fadeAlpha);
                if (sx >= -30 && sx <= sw + 30 && sy >= -30 && sy <= sh + 30) {
                    float wpScale = (float) Math.max(0.4, Math.min(2.5, wp.scale * cfg.cachedWpScale)); g.pushTransform((float) sx, (float) sy, wpScale);
                    try {
                        if ("beacon".equals(style) || (beam && "lunar".equals(style))) {
                            int beamH = "beacon".equals(style) ? 140 : Math.max(22, Math.min(95, (int) Math.round(800.0 / Math.max(8.0, dist))));
                            g.fill(-1, -beamH, 1, -10, ClientState.withAlpha(col, "beacon".equals(style) ? 150 : 95));
                            g.fill(-2, -beamH + 8, 2, -10, ClientState.withAlpha(col, 40));
                        }
                        if ("dot".equals(style)) {
                            g.drawCircleFilled(0, 0, 5, ClientState.withAlpha(col, 70)); g.drawCircleFilled(0, 0, 3, col);
                            String txt = distStr.isEmpty() ? label : (label + " " + distStr); int tw = g.textWidth(txt) + 10;
                            g.drawGlassCard(-tw / 2, -18, tw, 13, Math.min(wpRad, 6), 0xA809090B, ClientState.withAlpha(col, 160));
                            g.text(txt, -tw / 2 + 5, -15, 0xFFF4F4F5, true);
                        } else if ("block".equals(style)) {
                            String txt = distStr.isEmpty() ? label : (label + " [" + distStr + "]"); int tw = g.textWidth(txt) + 12;
                            g.drawGlassCard(-tw / 2, -22, tw, 14, wpRad, 0xB809090B, col); g.text(txt, -tw / 2 + 6, -19, 0xFFF4F4F5, true);
                        } else {
                            String full = distStr.isEmpty() ? label : (label + "  " + distStr);
                            int dw = distStr.isEmpty() ? 0 : g.textWidth(distStr), pw = 18 + g.textWidth(full) + 8;
                            g.drawGlassCard(-pw / 2, -9, pw, 17, wpRad, 2, "solid", 0xD009090B, col, col);
                            g.drawRoundedRect(-pw / 2 + 3, -6, 11, 11, Math.min(wpRad, 5), col); g.fill(-pw / 2 + 7, -2, -pw / 2 + 10, 1, 0xFF09090B);
                            g.text(label, -pw / 2 + 18, -4, 0xFFF4F4F5, true);
                            if (!distStr.isEmpty()) g.text(distStr, pw / 2 - dw - 6, -4, col, false);
                        }
                    } finally { g.popTransform(); }
                    continue;
                }
            }
            if (offscreen) {
                double ang = Math.atan2(-camUp, camRight), edgeR = Math.min(sw, sh) * 0.43;
                int px = (int) Math.round(sw * 0.5 + Math.cos(ang) * edgeR), py = (int) Math.round(sh * 0.5 + Math.sin(ang) * edgeR);
                String arrow = (Math.abs(Math.cos(ang)) > Math.abs(Math.sin(ang))) ? (Math.cos(ang) > 0 ? ">" : "<") : (Math.sin(ang) > 0 ? "v" : "^");
                String tag = arrow + " " + wp.name + (distStr.isEmpty() ? "" : (" " + distStr)); int pw = g.textWidth(tag) + 14;
                int bx = Math.max(6, Math.min(sw - pw - 6, px - pw / 2)), by = Math.max(6, Math.min(sh - 18, py - 7));
                g.drawGlassCard(bx, by, pw, 14, 6, 0x9009090B, ClientState.withAlpha(col, 160));
                g.drawCircleFilled(bx + 6, by + 7, 2, col); g.text(tag, bx + 11, by + 3, 0xFFD4D4D8, false);
            }
        }
    }

    private static void renderAppleSkinHungerOverlay(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig cfg, int sw, int sh) {
        ClientConfig.HudModule m = cfg.hudModules.get("saturation");
        if (m == null || !m.enabled || !d.hasWorld() || !d.showSurvivalBars()) return;
        if (!"appleskin".equalsIgnoreCase(cfg.getString("saturation_style", "appleskin"))) return;
        float sat = d.saturation(); if (sat <= 0.01F) return;
        int alpha = cfg.getBool("saturation_glint", true) ? (175 + Math.round(65.0F * (0.5F + 0.5F * (float) Math.sin(System.currentTimeMillis() / 220.0)))) : 235;
        int gold = ClientState.withAlpha(0xFFFFD166, alpha);
        ClientConfig.HudModule hb = cfg.hudModules.get("hotbar");
        boolean customHb = hb != null && hb.enabled && (Math.abs(hb.x - 0.5) > 0.002 || Math.abs(hb.y - 1.0) > 0.002 || Math.abs(hb.scale - 1.0) > 0.01);
        int rightEdge = sw / 2 + 91, y = sh - 39;
        if (customHb) { int[] b = getModulePixelBounds(g, d, hb, sw, sh); g.pushTransform(b[0], b[1], (float) Math.max(0.25, Math.min(4.0, hb.scale))); rightEdge = 182; y = -17; }
        try {
            for (int i = 0; i < 10; i++) {
                float rem = sat - i * 2.0F; if (rem <= 0.0F) break;
                int sx = rightEdge - i * 8 - 9;
                if (rem >= 2.0F) g.drawBorder(sx, y, 9, 9, gold);
                else { g.fill(sx + 4, y, sx + 9, y + 1, gold); g.fill(sx + 4, y + 8, sx + 9, y + 9, gold); g.fill(sx + 8, y + 1, sx + 9, y + 8, gold); }
            }
        } finally { if (customHb) g.popTransform(); }
    }

    private static void renderToastBanner(UiBridge.UiDraw g, int sw, float dt, boolean hudAnims) {
        String msg = ClientState.getToastBanner();
        if (msg == null || msg.isEmpty()) { prevToast = ""; toastFoldT = 0.0F; return; }
        if (!msg.equals(prevToast)) { prevToast = msg; toastFoldT = hudAnims ? 0.05F : 1.0F; }
        else if (hudAnims && toastFoldT < 1.0F) toastFoldT = Math.min(1.0F, toastFoldT + dt * 6.5F);
        int accent = ClientState.getAccentColor();
        int w = g.textWidth(msg) + 20, x = (sw - w) / 2, y = 6;
        boolean doFold = hudAnims;
        float sy = doFold ? Math.max(0.15F, (float) Math.sin(toastFoldT * Math.PI * 0.5)) : 1.0F;
        if (doFold) g.pushTransform(0.0F, y * (1.0F - sy), 1.0F, sy);
        try {
            g.drawGlassCard(x, y, w, 16, 6, 0xD8090B12, accent);
            g.text(msg, x + 10, y + 4, accent, true);
        } finally {
            if (doFold) g.popTransform();
        }
    }

    private static void renderLowDurabilityBanner(UiBridge.UiDraw g, int sw) {
        String msg = ClientState.getLowDurabilityBanner();
        if (msg == null || msg.isEmpty()) return;
        int w = g.textWidth(msg) + 20, x = (sw - w) / 2, y = 26;
        boolean pulse = ((System.currentTimeMillis() / 220L) % 2L) == 0L;
        g.drawGlassCard(x, y, w, 18, 6, 0xD82A0D12, pulse ? 0xFFEF4444 : 0xFFF59E0B);
        g.text(msg, x + 10, y + 5, 0xFFFCA5A5, true);
    }

    private static void renderKillFlashOverlay(UiBridge.UiDraw g, ClientConfig cfg, int sw, int sh) {
        if (!cfg.getBool("pvp_kill_flash", true)) return;
        float kf = ClientState.getKillFlashAlpha();
        if (kf <= 0.01F) return;
        int rgb = ClientState.getKillFlashColor();
        int a1 = Math.max(4, Math.min(145, Math.round(kf * 130.0F)));
        int a2 = Math.max(2, Math.min(80, Math.round(kf * 65.0F)));
        int c1 = (a1 << 24) | rgb, c2 = (a2 << 24) | rgb;
        g.fill(0, 0, sw, 5, c1); g.fill(0, sh - 5, sw, sh, c1);
        g.fill(0, 5, 5, sh - 5, c1); g.fill(sw - 5, 5, sw, sh - 5, c1);
        g.fill(5, 5, sw - 5, 11, c2); g.fill(5, sh - 11, sw - 5, sh - 5, c2);
        g.fill(5, 11, 11, sh - 11, c2); g.fill(sw - 11, 11, sw - 5, sh - 11, c2);
    }

    private static void renderLowHpVignette(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig cfg, int sw, int sh) {
        ClientConfig.HudModule m = cfg.hudModules.get("low_hp_vignette");
        if (m == null || !m.enabled || !d.hasWorld() || d.health() > 7.0F) return;
        int a = Math.max(10, Math.min(110, Math.round((30 + (0.5F + 0.5F * (float) Math.sin(System.currentTimeMillis() / 180.0)) * 45) * (float) m.opacity)));
        int col = ClientState.withAlpha(0xFFEF4444, a);
        g.fill(0, 0, sw, 6, col); g.fill(0, sh - 6, sw, sh, col); g.fill(0, 6, 6, sh - 6, col); g.fill(sw - 6, 6, sw, sh - 6, col);
    }

    public static int[] getBaseBoxSize(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig.HudModule m) { return getBaseBoxSize(g, d, m, false); }
    public static int[] getBaseBoxSize(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig.HudModule m, boolean editorPreview) {
        int px = Math.max(1, Math.min(24, m.paddingX)), py = Math.max(1, Math.min(24, m.paddingY)), w, h;
        if ("hotbar".equals(m.id)) return new int[]{182, 22};
        if ("chat_box".equals(m.id)) return editorPreview ? new int[]{196, 72} : new int[]{0, 0};
        if ("music_player".equals(m.id)) {
            ClientConfig cfg = ClientConfig.get();
            if (!editorPreview && (!cfg.getBool("music_enabled", true) || (cfg.getBool("music_auto_hide", true) && !g.musicActive()))) return new int[]{0, 0};
            boolean compact = cfg.getBool("music_compact", false);
            w = compact ? 164 : 196;
            h = compact ? 36 : 56;
        } else if ("music_lyrics".equals(m.id)) {
            ClientConfig cfg = ClientConfig.get();
            boolean hasLyr = g.musicHasLyrics() && !g.musicCurrentLyricLine().isEmpty();
            if (!editorPreview && (!cfg.getBool("music_enabled", true) || !cfg.getBool("lyrics_enabled", true) || (cfg.getBool("lyrics_auto_hide", true) && !hasLyr))) {
                return new int[]{0, 0};
            }
            int linesMode = 3;
            try { linesMode = Integer.parseInt(cfg.getString("lyrics_lines", "3")); } catch (Exception ignored) {}
            boolean showTitle = cfg.getBool("lyrics_show_title", true);
            int maxTw = 156;
            if (hasLyr) {
                maxTw = Math.max(maxTw, g.textWidth(g.musicCurrentLyricLine()) + 20);
                if (linesMode >= 3) {
                    maxTw = Math.max(maxTw, g.textWidth(g.musicPrevLyricLine(1)) + 16);
                    maxTw = Math.max(maxTw, g.textWidth(g.musicNextLyricLine(1)) + 16);
                }
            }
            w = Math.min(340, Math.max(176, maxTw + px * 2));
            h = (linesMode == 1 ? 18 : (linesMode >= 5 ? 64 : 42)) + (showTitle ? 12 : 0) + py * 2;
        } else if ("scoreboard".equals(m.id)) {
            String title = d.scoreboardTitle(); String[] lines = d.scoreboardLines();
            if ((lines == null || lines.length == 0) && !editorPreview) return new int[]{0, 0};
            if (title == null || title.isEmpty()) title = "Aetheria";
            if (lines == null || lines.length == 0) lines = new String[]{"Online\t42", "Kills\t12", "Ping\t24ms"};
            boolean hideNum = ClientConfig.get().getBool("sb_hide_numbers", false);
            int maxW = g.textWidth(title) + 12;
            for (int i = 0; i < lines.length; i++) {
                String r = lines[i] == null ? "" : lines[i]; int tab = r.indexOf('\t');
                String left = tab >= 0 ? r.substring(0, tab) : r, right = tab >= 0 ? r.substring(tab + 1) : "";
                int rw = g.textWidth(left) + (!hideNum && !right.isEmpty() ? g.textWidth(right) + 14 : 0);
                if (rw > maxW) maxW = rw;
            }
            w = Math.max(78, maxW + px * 2); h = 14 + lines.length * 10 + py * 2;
        } else if ("keystrokes".equals(m.id)) {
            ClientConfig cfg = ClientConfig.get();
            w = 64 + px * 2; h = 38 + (cfg.getBool("keystrokes_cps", true) ? 16 : 0) + (cfg.getBool("keystrokes_space", true) ? 14 : 0) + (cfg.getBool("keystrokes_mods", false) ? 14 : 0) + py * 2;
        } else if ("armor".equals(m.id) && g.supportsItemIcons() && !"text".equalsIgnoreCase(ClientConfig.get().getString("armor_style", "hotbar_slots")) && !ClientConfig.get().getBool("armor_text_mode", false)) {
            ClientConfig cfg = ClientConfig.get();
            String aStyle = cfg.getString("armor_style", "hotbar_slots");
            boolean hotbarSlots = "hotbar_slots".equalsIgnoreCase(aStyle);
            boolean horiz = hotbarSlots || "durability_bar".equalsIgnoreCase(aStyle) || "horizontal".equalsIgnoreCase(aStyle) || cfg.getBool("armor_horizontal", false);
            boolean showTxt = cfg.getBool("armor_show_text", true);
            boolean hideFull = cfg.getBool("armor_hide_full", false);
            boolean showEmpty = hotbarSlots && (cfg.getBool("armor_show_empty", false) || editorPreview);
            String[] slots = resolveArmorAndHeldReadouts(d, cfg.getBool("armor_show_held", false));
            int count = 0, maxTxtW = 0;
            for (int i = 0; i < slots.length; i++) {
                boolean emptySlot = (slots[i] == null);
                if (emptySlot && (!showEmpty || i >= 4)) continue;
                if (!emptySlot && hideFull && "100%".equals(slots[i])) {
                    if (!showEmpty || i >= 4) continue;
                }
                count++;
                if (showTxt && !emptySlot && !slots[i].isEmpty()) maxTxtW = Math.max(maxTxtW, g.textWidth(slots[i]));
            }
            if (count == 0) { if (!editorPreview) return new int[]{0, 0}; w = g.textWidth("Armor HUD") + px * 2; h = 10 + py * 2; }
            else if (hotbarSlots) {
                int cellW = showTxt && maxTxtW > 0 ? Math.max(21, maxTxtW + 4) : 21;
                w = count * cellW + 1 + px * 2;
                h = 20 + (showTxt && maxTxtW > 0 ? 10 : 0) + py * 2;
            } else if (horiz) {
                int cellW = showTxt && maxTxtW > 0 ? Math.max(18, maxTxtW + 4) : 18;
                w = count * cellW - 2 + px * 2;
                h = (showTxt && maxTxtW > 0 ? 25 : 16) + ("durability_bar".equalsIgnoreCase(aStyle) ? 3 : 0) + py * 2;
            } else {
                w = 16 + (showTxt && maxTxtW > 0 ? (4 + maxTxtW) : 0) + px * 2;
                h = count * 17 - 1 + py * 2;
            }
        } else if ("potions".equals(m.id)) {
            String[] pots = d.activePotions();
            if (!editorPreview && ClientConfig.get().getBool("potions_auto_hide", true) && (pots == null || pots.length == 0 || "No Potions".equals(pots[0]))) return new int[]{0, 0};
            if (pots == null || pots.length == 0 || "No Potions".equals(pots[0])) pots = editorPreview ? new String[]{"Speed 1:24", "Strength II 0:45"} : new String[]{"Potions: Empty"};
            String pStyle = ClientConfig.get().getString("potions_style", "vanilla_timer");
            if ("vanilla_timer".equalsIgnoreCase(pStyle)) {
                w = pots.length * 25 - 1 + px * 2;
                h = 24 + py * 2;
            } else {
                boolean showIcon = ClientConfig.get().getBool("potions_show_icon", true);
                int maxW = 60; for (String p : pots) maxW = Math.max(maxW, textWidthSpaced(g, p, m.letterSpacing) + (showIcon ? 12 : 0));
                w = maxW + px * 2; h = (pots.length - 1) * 14 + 9 + py * 2;
            }
        } else if ("pearl_cd".equals(m.id) && !editorPreview && ClientConfig.get().getBool("pearl_auto_hide", true) && ClientState.getPearlCooldownSec() <= 0.0) {
            return new int[]{0, 0};
        } else if ("shield_cd".equals(m.id) && !editorPreview && ClientConfig.get().getBool("shield_auto_hide", true) && ClientState.getShieldCooldownSec() <= 0.0) {
            return new int[]{0, 0};
        } else if ("pvp_supplies".equals(m.id)) {
            boolean compact = ClientConfig.get().getBool("pvp_supplies_compact", false);
            int cellW = compact ? 18 : 22;
            w = 5 * cellW + px * 2;
            h = (compact ? 18 : 20) + py * 2;
        } else if ("reach".equals(m.id) && ClientConfig.get().getBool("reach_graph", false)) {
            w = 122; h = 44;
        } else if ("compass".equals(m.id) && ClientConfig.get().getBool("compass_bar_mode", false)) {
            w = Math.max(120, Math.min(280, (int) Math.round(ClientConfig.get().getDouble("compass_bar_width", 180.0)))) + px * 2;
            h = 26 + py * 2;
        } else if ("target_hud".equals(m.id)) {
            if (!editorPreview && (d.targetName() == null || d.targetName().isEmpty() || d.targetHealth() <= 0.0F)) return new int[]{0, 0};
            w = 132; h = 38;
        } else if ("ping".equals(m.id)) { w = textWidthSpaced(g, getFormattedLines(d, m)[0], m.letterSpacing) + 10 + px * 2; h = 7 + py * 2; }
        else if ("frametime_graph".equals(m.id) || "ping_graph".equals(m.id) || "cps_graph".equals(m.id)) { w = 110; h = 42; }
        else if ("mouse_visualizer".equals(m.id)) { w = 54; h = 54; }
        else if ("minimap".equals(m.id)) { int msz = Math.max(60, Math.min(180, (int) Math.round(ClientConfig.get().getDouble("minimap_size", 96.0)))); w = msz; h = msz; }
        else if ("mini_inventory".equals(m.id)) {
            if (g.supportsItemIcons()) {
                boolean showHb = ClientConfig.get().getBool("mini_inv_show_hotbar", false);
                w = 9 * 18 - 1 + px * 2;
                h = (showHb ? (4 * 18 + 3) : (3 * 18 - 1)) + py * 2;
            } else {
                w = 90 + px * 2; h = 24 + py * 2;
            }
        }
        else if ("paperdoll".equals(m.id)) { w = 56; h = 76; }
        else if ("ram_usage".equals(m.id) || "attack_charge".equals(m.id) || ("saturation".equals(m.id) && "bar".equalsIgnoreCase(ClientConfig.get().getString("saturation_style", "appleskin")))) {
            String[] lines = getFormattedLines(d, m); int maxW = 70; for (String ln : lines) maxW = Math.max(maxW, textWidthSpaced(g, ln, m.letterSpacing));
            w = maxW + px * 2; h = (lines.length - 1) * 10 + 15 + py * 2;
        } else {
            String[] lines = getFormattedLines(d, m); int maxW = 0; for (String ln : lines) maxW = Math.max(maxW, textWidthSpaced(g, ln, m.letterSpacing));
            w = Math.max(24, maxW + px * 2); h = Math.max(11, (lines.length - 1) * 10 + 7 + py * 2);
        }
        if (m.width > 0) w = Math.max(24, m.width);
        if (m.height > 0) h = Math.max(12, m.height);
        return new int[]{w, h};
    }

    public static int[] getModulePixelBounds(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig.HudModule m, int sw, int sh) { return getModulePixelBounds(g, d, m, sw, sh, false); }
    public static int[] getModulePixelBounds(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig.HudModule m, int sw, int sh, boolean editorPreview) {
        return computeBoundsFromBase(getBaseBoxSize(g, d, m, editorPreview), m, sw, sh);
    }
    private static int[] computeBoundsFromBase(int[] base, ClientConfig.HudModule m, int sw, int sh) {
        if (base[0] <= 0 || base[1] <= 0) return new int[]{0, 0, 0, 0};
        double sc = Math.max(0.25, Math.min(4.0, m.scale));
        int scaledW = (int) Math.round(base[0] * sc), scaledH = (int) Math.round(base[1] * sc);
        int ax = (int) Math.round(m.x * sw), ay = (int) Math.round(m.y * sh);
        String anc = m.anchor == null ? "top-left" : m.anchor;
        if (anc.endsWith("-center") || "center".equals(anc)) ax -= scaledW / 2; else if (anc.endsWith("-right")) ax -= scaledW;
        if (anc.startsWith("mid-") || "center".equals(anc)) ay -= scaledH / 2; else if (anc.startsWith("bottom-")) ay -= scaledH;
        return new int[]{ax + m.margin, ay + m.margin, scaledW, scaledH};
    }

    public static void renderModule(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig.HudModule m, int sw, int sh, boolean shadow, boolean editorPreview) {
        int[] base = getBaseBoxSize(g, d, m, editorPreview);
        if (base[0] <= 0 || base[1] <= 0) return;
        int[] bounds = computeBoundsFromBase(base, m, sw, sh);
        int boxW = base[0], boxH = base[1]; float scale = (float) Math.max(0.25, Math.min(4.0, m.scale));
        int baseTextCol = m.chroma ? ClientState.getChromaColor(m.chromaSpeed, m.chromaSat, m.chromaAngle, m.x, m.y) : ClientState.parseHexColor(m.color, 0xFFFFFFFF);
        int textCol = ClientState.scaleAlpha(baseTextCol, m.textOpacity);
        double gRad = ClientConfig.get().cachedGlobalRound, gOpac = ClientConfig.get().cachedGlobalOpacity;
        int rad = gRad >= 0 ? (int) Math.round(gRad) : Math.max(0, Math.min(30, m.borderRadius));
        int px = Math.max(1, Math.min(24, m.paddingX)), py = Math.max(1, Math.min(24, m.paddingY));

        g.pushTransform(bounds[0], bounds[1], scale);
        try {
            if ("chat_box".equals(m.id)) { if (editorPreview) { g.drawGlassCard(0, 0, boxW, boxH, 5, 2, "solid", 0xB809090B, ClientState.getAccentColor(), ClientState.getAccentColor()); g.text("CHAT BOX (MOVABLE)", 8, 8, 0xFFF4F4F5, true); g.text("[Player]: Hello world!", 8, 28, ClientState.UI_TEXT_MUTED, false); g.text("[Tip]: Drag or scroll to scale", 8, 42, ClientState.UI_TEXT_DIM, false); } return; }
            if ("hotbar".equals(m.id)) {
                if (editorPreview) {
                    g.drawGlassCard(0, 0, boxW, boxH, 5, 2, "solid", 0xB809090B, ClientState.getAccentColor(), ClientState.getAccentColor());
                    for (int s = 0; s < 9; s++) g.drawBorder(2 + s * 20, 2, 18, 18, s == 0 ? 0xFFFFFFFF : 0x44FFFFFF);
                    g.text("HOTBAR HUD", 62, 7, 0xFFF4F4F5, true);
                }
                return;
            }
            boolean skipMinimapBox = "minimap".equals(m.id) && !"square".equalsIgnoreCase(ClientConfig.get().getString("minimap_shape", "circle"));
            int bgCol = (m.bg && !skipMinimapBox) ? ClientState.scaleAlpha(ClientState.parseHexColor(m.bgColor, 0xFF09090B), gOpac >= 0 ? gOpac : m.opacity) : 0;
            int brdCol = (m.border && !skipMinimapBox) ? (m.chroma ? baseTextCol : ClientState.parseHexColor(m.borderColor, 0xFF27272A)) : 0;
            int brdCol2 = (m.border && !skipMinimapBox) ? (m.chroma ? ClientState.getChromaColor(m.chromaSpeed, m.chromaSat, m.chromaAngle, Math.min(1.0, m.x + 0.15), m.y) : ClientState.parseHexColor(m.borderColor2, brdCol)) : 0;
            if (!skipMinimapBox && (m.bg || m.border)) {
                if (m.shadow && m.bg) g.drawSoftShadow(0, 0, boxW, boxH, rad, m.dropShadowX, m.dropShadowY, Math.max(4, m.blurRadius / 2), 0x42000000);
                g.drawGlassCard(0, 0, boxW, boxH, rad, m.border ? Math.max(1, m.borderWidth) : 0, m.borderStyle, bgCol, brdCol, brdCol2);
            }

            if ("music_player".equals(m.id)) renderMusicPlayerHud(g, px, py, boxW, boxH, textCol, shadow, editorPreview);
            else if ("music_lyrics".equals(m.id)) renderMusicLyricsHud(g, px, py, boxW, boxH, textCol, shadow, editorPreview);
            else if ("scoreboard".equals(m.id)) renderScoreboard(g, d, px, py, boxW, textCol, shadow);
            else if ("keystrokes".equals(m.id)) renderKeystrokes(g, d, px, py, boxW, textCol, shadow, rad);
            else if ("armor".equals(m.id) && g.supportsItemIcons() && !"text".equalsIgnoreCase(ClientConfig.get().getString("armor_style", "hotbar_slots")) && !ClientConfig.get().getBool("armor_text_mode", false)) renderArmorIcons(g, d, m, px, py, textCol, shadow, editorPreview, rad);
            else if ("potions".equals(m.id)) renderPotionHud(g, d, m, px, py, boxW, textCol, shadow, rad);
            else if ("ping".equals(m.id)) renderPingHud(g, d, m, px, py, textCol, shadow);
            else if ("saturation".equals(m.id) && editorPreview && "appleskin".equalsIgnoreCase(ClientConfig.get().getString("saturation_style", "appleskin"))) g.text("Hunger Overlay", px, py, 0xFFFFD166, shadow);
            else if ("paperdoll".equals(m.id)) { /* screen-space 3D model drawn after popTransform */ }
            else if ("pvp_supplies".equals(m.id)) renderPvpSupplies(g, d, px, py, textCol, shadow, editorPreview);
            else if ("compass".equals(m.id) && ClientConfig.get().getBool("compass_bar_mode", false)) renderCompassBar(g, d, px, py, boxW, boxH, textCol, shadow);
            else if ("reach".equals(m.id) && ClientConfig.get().getBool("reach_graph", false)) {
                float[] hist = ClientState.getReachHistory();
                boolean empty = editorPreview && ClientState.getMaxReach() <= 0.01;
                if (empty) hist = new float[]{2.4F, 2.7F, 2.85F, 2.95F, 2.6F, 2.92F, 2.98F, 2.88F, 2.75F, 2.94F};
                String hdr = empty ? "R:2.94 A:2.82 M:2.98" : ("R:" + ClientState.formatFixed2(ClientState.getLastReach()) + " A:" + ClientState.formatFixed2(ClientState.getAvgReach()) + " M:" + ClientState.formatFixed2(ClientState.getMaxReach()));
                drawTextSpaced(g, hdr, px, py, textCol, shadow, m.letterSpacing);
                g.drawSparkline(px, py + 11, boxW - px * 2, boxH - py * 2 - 11, hist, hist.length, 4.5F, textCol, ClientState.withAlpha(textCol, 40));
            }
            else if ("frametime_graph".equals(m.id)) { float[] hist = ClientState.getFrametimeHistory(); drawTextSpaced(g, String.format("FT %.1f | Tk %.1f", Float.valueOf(hist.length > 0 ? hist[hist.length - 1] : 0.0F), Float.valueOf(ClientState.getLastTickMs())), px, py, textCol, shadow, m.letterSpacing); g.drawSparkline(px, py + 11, boxW - px * 2, boxH - py * 2 - 11, hist, hist.length, 40.0F, textCol, ClientState.withAlpha(textCol, 40)); }
            else if ("ping_graph".equals(m.id)) { float[] hist = ClientState.getPingHistory(); drawTextSpaced(g, "Ping " + d.pingMs() + "ms", px, py, textCol, shadow, m.letterSpacing); g.drawSparkline(px, py + 11, boxW - px * 2, boxH - py * 2 - 11, hist, hist.length, 250.0F, textCol, ClientState.withAlpha(textCol, 40)); }
            else if ("cps_graph".equals(m.id)) { float[] hist = ClientState.getCpsHistory(); drawTextSpaced(g, "CPS " + (ClientState.getLeftCps() + ClientState.getRightCps()), px, py, textCol, shadow, m.letterSpacing); g.drawSparkline(px, py + 11, boxW - px * 2, boxH - py * 2 - 11, hist, hist.length, 20.0F, textCol, ClientState.withAlpha(textCol, 40)); }
            else if ("mouse_visualizer".equals(m.id)) renderMouseVisualizer(g, boxW, boxH, textCol);
            else if ("minimap".equals(m.id)) renderMinimap(g, d, boxW, boxH, textCol);
            else if ("mini_inventory".equals(m.id)) renderMiniInventory(g, px, py, rad);
            else if ("target_hud".equals(m.id)) renderTargetHud(g, d, px, py, boxW, boxH, textCol, shadow, editorPreview);
            else if ("ram_usage".equals(m.id) || "attack_charge".equals(m.id) || ("saturation".equals(m.id) && "bar".equalsIgnoreCase(ClientConfig.get().getString("saturation_style", "appleskin")))) {
                String[] lines = getFormattedLines(d, m); for (int i = 0; i < lines.length; i++) drawTextSpaced(g, lines[i], px, py + i * 10, textCol, shadow, m.letterSpacing);
                g.drawProgressBar(px, boxH - py - 4, boxW - px * 2, 4, 2, getBarPercent(d, m.id), 0x33FFFFFF, "saturation".equals(m.id) ? 0xFFFFD166 : textCol);
            } else {
                String[] lines = getFormattedLines(d, m);
                float popY = (!editorPreview && "combo".equals(m.id) && comboPopT > 0.01F) ? (-3.0F * (float) Math.sin(comboPopT * Math.PI)) : 0.0F;
                for (int i = 0; i < lines.length; i++) drawTextSpaced(g, lines[i], (boxW - textWidthSpaced(g, lines[i], m.letterSpacing)) / 2, py + i * 10 + Math.round(popY), textCol, shadow, m.letterSpacing);
            }
        } finally { g.popTransform(); }
        if ("paperdoll".equals(m.id)) g.drawPaperdoll(bounds[0] + 2, bounds[1] + 2, bounds[0] + bounds[2] - 2, bounds[1] + bounds[3] - 2, Math.max(18, (int) Math.round(Math.min(bounds[2], bounds[3]) * 0.44)), 0.0F, 0.0F);
    }

    private static void renderMusicPlayerHud(UiBridge.UiDraw g, int px, int py, int boxW, int boxH, int textCol, boolean shadow, boolean editorPreview) {
        ClientConfig cfg = ClientConfig.get();
        int accent = ClientState.getAccentColor();
        boolean active = g.musicActive();
        boolean playing = active ? g.musicPlaying() : editorPreview;
        String title = active ? g.musicTitle() : "Aetheria Synthwave";
        String artist = active ? g.musicArtist() : "Demo Visualizer";
        if (title == null || title.isEmpty()) title = "No Track";
        String fullTitle = (artist == null || artist.isEmpty()) ? title : (title + " - " + artist);
        boolean compact = cfg.getBool("music_compact", false);
        boolean vizChroma = cfg.getBool("music_viz_chroma", false);
        String vizStyle = cfg.getString("music_viz_style", "bars");
        int bars = Math.max(8, Math.min(32, (int) Math.round(cfg.getDouble("music_viz_bars", 20.0))));

        // Play indicator dot + Title
        g.drawCircleFilled(px + 3, py + 4, 3, playing ? 0xFF10B981 : 0xFFF59E0B);
        int txtMaxW = boxW - px * 2 - 12;
        String drawTitle = fullTitle;
        if (g.textWidth(fullTitle) > txtMaxW) {
            String padded = fullTitle + "   •   " + fullTitle;
            int shift = (int) ((System.currentTimeMillis() / 180L) % Math.max(1, fullTitle.length() + 7));
            String sub = padded.substring(Math.min(padded.length() - 1, shift));
            while (sub.length() > 3 && g.textWidth(sub) > txtMaxW) sub = sub.substring(0, sub.length() - 1);
            drawTitle = sub;
        }
        g.text(drawTitle, px + 10, py, textCol, shadow);

        // Spectrum Bars / Wave / Mirror / Dots
        float[] spec = active ? g.musicSpectrum(bars) : null;
        int vizY = py + 11;
        int vizH = compact ? (boxH - py - vizY) : Math.max(12, boxH - py - 24);
        int vizW = boxW - px * 2;
        if (!"off".equalsIgnoreCase(vizStyle) && vizW > 8 && vizH > 4) {
            int barStep = Math.max(2, vizW / bars);
            int barW = Math.max(1, barStep - 1);
            double tSec = System.currentTimeMillis() / 1000.0;
            for (int i = 0; i < bars; i++) {
                float v = (spec != null && i < spec.length) ? spec[i]
                    : (playing ? (float) Math.max(0.08, Math.min(1.0, 0.38 + 0.35 * Math.sin(tSec * 5.0 + i * 0.55) + 0.25 * Math.cos(tSec * 8.2 - i * 0.9))) : 0.08F);
                v = Math.max(0.05F, Math.min(1.0F, v));
                if (v > VIZ_PEAKS[i]) VIZ_PEAKS[i] = v;
                else VIZ_PEAKS[i] = Math.max(v, VIZ_PEAKS[i] - 0.015F);

                int col = vizChroma ? ClientState.getChromaColor(1.4, 0.85, 45.0, i / (double) bars, 0.5)
                    : ClientState.lerpColor(accent, 0xFFFFFFFF, v * 0.35F);
                int bx = px + i * barStep;
                if (bx + barW > px + vizW) break;
                int bh = Math.max(1, Math.round(v * vizH));

                if ("mirror".equalsIgnoreCase(vizStyle)) {
                    int midY = vizY + vizH / 2;
                    int halfH = Math.max(1, bh / 2);
                    g.fill(bx, midY - halfH, bx + barW, midY + halfH, col);
                } else if ("dots".equalsIgnoreCase(vizStyle)) {
                    int dy = vizY + vizH - bh;
                    g.fill(bx, dy, bx + barW, dy + Math.min(2, vizH), col);
                    g.fill(bx, vizY + vizH - 1, bx + barW, vizY + vizH, ClientState.scaleAlpha(col, 0.35));
                } else if ("wave".equalsIgnoreCase(vizStyle)) {
                    int py0 = vizY + vizH - bh;
                    if (i > 0) {
                        float pv = (spec != null && (i - 1) < spec.length) ? spec[i - 1] : v;
                        int prevY = vizY + vizH - Math.max(1, Math.round(Math.max(0.05F, Math.min(1.0F, pv)) * vizH));
                        g.drawLine(bx - barStep + barW / 2, prevY, bx + barW / 2, py0, 2, col);
                    }
                    g.fill(bx, py0, bx + barW, vizY + vizH, ClientState.scaleAlpha(col, 0.25));
                } else {
                    g.fill(bx, vizY + vizH - bh, bx + barW, vizY + vizH, col);
                    int pkY = vizY + vizH - Math.max(1, Math.round(VIZ_PEAKS[i] * vizH));
                    if (pkY < vizY + vizH - bh) g.fill(bx, pkY, bx + barW, pkY + 1, 0xCCFFFFFF);
                }
            }
        }

        if (!compact && cfg.getBool("music_show_progress", true)) {
            long pos = active ? g.musicPositionMs() : 78000L;
            long dur = active ? g.musicDurationMs() : 195000L;
            float pct = dur > 0 ? Math.max(0.0F, Math.min(1.0F, pos / (float) dur)) : 0.0F;
            int barY = boxH - py - 4;
            String tStr = formatMsShort(pos) + (dur > 0 ? ("/" + formatMsShort(dur)) : "");
            int tw = g.textWidth(tStr);
            g.drawProgressBar(px, barY, Math.max(24, boxW - px * 2 - tw - 6), 3, 1, pct, 0x33FFFFFF, accent);
            g.pushTransform(boxW - px - tw * 0.72F, barY - 2, 0.72F);
            try { g.text(tStr, 0, 0, ClientState.UI_TEXT_MUTED, false); } finally { g.popTransform(); }
        }
    }

    private static void renderMusicLyricsHud(UiBridge.UiDraw g, int px, int py, int boxW, int boxH, int textCol, boolean shadow, boolean editorPreview) {
        ClientConfig cfg = ClientConfig.get();
        int accent = ClientState.getAccentColor();
        boolean hasLyr = g.musicHasLyrics() && !g.musicCurrentLyricLine().isEmpty();
        int idx = hasLyr ? g.musicLyricLineIndex() : 0;
        String curLine = hasLyr ? g.musicCurrentLyricLine() : (editorPreview ? "\u266A Dancing through the neon sky \u266A" : "");
        if (curLine.isEmpty()) return;

        if (idx != lastLyricIdx || !curLine.equals(lastLyricStr)) {
            lastLyricIdx = idx;
            lastLyricStr = curLine;
            lyricAnimT = 0.02F;
        }

        int linesMode = 3;
        try { linesMode = Integer.parseInt(cfg.getString("lyrics_lines", "3")); } catch (Exception ignored) {}
        String anim = cfg.getString("lyrics_anim", "karaoke").toLowerCase();
        String align = cfg.getString("lyrics_align", "center").toLowerCase();
        boolean chroma = cfg.getBool("lyrics_chroma", false);
        boolean glow = cfg.getBool("lyrics_glow", true);
        boolean dimInactive = cfg.getBool("lyrics_dim_inactive", true);
        boolean showTitle = cfg.getBool("lyrics_show_title", true);
        int activeCol = chroma ? ClientState.getChromaColor(1.4, 0.85, 45.0, 0.5, 0.5)
            : ClientState.parseHexColor(cfg.getString("lyrics_active_color", "#ffffff"), textCol);
        int inactiveCol = ClientState.parseHexColor(cfg.getString("lyrics_inactive_color", "#a1a1aa"), 0xFFA1A1AA);
        if (dimInactive) inactiveCol = ClientState.scaleAlpha(inactiveCol, 0.62);

        float ease = SharedAnimationEngine.easeOutCubic(lyricAnimT);
        float lineProg = hasLyr ? g.musicLyricLineProgress() : ((System.currentTimeMillis() % 3200L) / 3200.0F);

        int yCursor = py;
        if (showTitle) {
            String hdr = hasLyr ? (g.musicTitle() + (g.musicArtist().isEmpty() ? "" : (" - " + g.musicArtist()))) : "Aetheria Lyrics Preview";
            while (hdr.length() > 4 && g.textWidth(hdr) > (boxW - px * 2) * 1.2) hdr = hdr.substring(0, hdr.length() - 1);
            g.pushTransform(alignedX(g, hdr, px, boxW, align, 0.72F), yCursor, 0.72F);
            try { g.text(hdr, 0, 0, ClientState.withAlpha(accent, 210), shadow); } finally { g.popTransform(); }
            yCursor += 12;
        }

        String p2 = hasLyr ? g.musicPrevLyricLine(2) : "";
        String p1 = hasLyr ? g.musicPrevLyricLine(1) : (editorPreview ? "Shadows fade beneath the moonlight" : "");
        String n1 = hasLyr ? g.musicNextLyricLine(1) : (editorPreview ? "Chasing echoes in the starlight" : "");
        String n2 = hasLyr ? g.musicNextLyricLine(2) : "";

        float glideOff = "glide".equals(anim) ? ((1.0F - ease) * 9.0F) : 0.0F;
        if (linesMode >= 5) {
            drawLyricLineRow(g, p2, px, Math.round(yCursor + glideOff), boxW, align, inactiveCol, shadow, 0.85F);
            yCursor += 12;
        }
        if (linesMode >= 3) {
            drawLyricLineRow(g, p1, px, Math.round(yCursor + glideOff), boxW, align, inactiveCol, shadow, 0.88F);
            yCursor += 13;
        }

        // Active Lyric Line with selected animation
        int ay = Math.round(yCursor + glideOff);
        String dispCur = curLine;
        if ("typewriter".equals(anim)) {
            int chars = Math.max(1, Math.min(curLine.length(), Math.round(curLine.length() * Math.min(1.0F, lineProg * 1.15F + 0.08F))));
            dispCur = curLine.substring(0, chars);
        }
        float popSc = "pop".equals(anim) ? (1.0F + 0.14F * (1.0F - ease)) : 1.0F;
        float alphaMul = "fade".equals(anim) ? Math.max(0.15F, ease) : 1.0F;
        int drawAx = alignedX(g, dispCur, px, boxW, align, popSc);
        int curTw = g.textWidth(dispCur);

        if (glow) {
            g.drawRoundedRect(Math.max(px - 2, drawAx - 6), ay - 2, Math.min(boxW - px * 2 + 4, curTw + 12), 13, 4, ClientState.scaleAlpha(accent, 0.16 * alphaMul));
        }

        if ("karaoke".equals(anim) && curTw > 4) {
            int baseUnfilled = ClientState.scaleAlpha(inactiveCol, 0.85);
            g.text(dispCur, drawAx, ay, baseUnfilled, shadow);
            int sweepW = Math.max(2, Math.round(curTw * Math.max(0.0F, Math.min(1.0F, lineProg))));
            g.enableScissor(drawAx - 1, ay - 2, drawAx + sweepW, ay + 12);
            try {
                g.text(dispCur, drawAx, ay, chroma ? activeCol : accent, shadow);
            } finally {
                g.disableScissor();
            }
        } else if (Math.abs(popSc - 1.0F) > 0.005F) {
            float pivX = drawAx + curTw * 0.5F;
            g.pushTransformMatrix(pivX, ay + 4.5F, 0.0F, popSc, popSc);
            try { g.text(dispCur, drawAx, ay, ClientState.scaleAlpha(activeCol, alphaMul), shadow); }
            finally { g.popTransform(); }
        } else {
            g.text(dispCur, drawAx, ay, ClientState.scaleAlpha(activeCol, alphaMul), shadow);
        }
        yCursor += 14;

        if (linesMode >= 3) {
            drawLyricLineRow(g, n1, px, Math.round(yCursor + glideOff), boxW, align, inactiveCol, shadow, 0.88F);
            yCursor += 12;
        }
        if (linesMode >= 5) {
            drawLyricLineRow(g, n2, px, Math.round(yCursor + glideOff), boxW, align, inactiveCol, shadow, 0.85F);
        }
    }

    private static int alignedX(UiBridge.UiDraw g, String txt, int px, int boxW, String align, float scale) {
        int tw = Math.round(g.textWidth(txt) * scale);
        if ("left".equals(align)) return px;
        if ("right".equals(align)) return Math.max(px, boxW - px - tw);
        return Math.max(px, (boxW - tw) / 2);
    }

    private static void drawLyricLineRow(UiBridge.UiDraw g, String txt, int px, int y, int boxW, String align, int col, boolean shadow, float sc) {
        if (txt == null || txt.isEmpty()) return;
        int ax = alignedX(g, txt, px, boxW, align, sc);
        if (Math.abs(sc - 1.0F) > 0.01F) {
            g.pushTransform(ax, y, sc);
            try { g.text(txt, 0, 0, col, shadow); } finally { g.popTransform(); }
        } else {
            g.text(txt, ax, y, col, shadow);
        }
    }

    private static String formatMsShort(long ms) {
        long s = Math.max(0L, ms / 1000L);
        long m = s / 60L, sec = s % 60L;
        return m + ":" + (sec < 10 ? "0" : "") + sec;
    }

    private static void renderScoreboard(UiBridge.UiDraw g, UiBridge.HudData d, int px, int py, int boxW, int textCol, boolean shadow) {
        String title = d.scoreboardTitle(); String[] lines = d.scoreboardLines();
        if (title == null || title.isEmpty()) title = "Aetheria";
        if (lines == null || lines.length == 0) lines = new String[]{"Online\t42", "Kills\t12", "Ping\t24ms"};
        boolean hideNum = ClientConfig.get().getBool("sb_hide_numbers", false);
        g.text(title, Math.max(px, (boxW - g.textWidth(title)) / 2), py, textCol, shadow);
        g.fill(px, py + 10, boxW - px, py + 11, 0x33FFFFFF);
        int y = py + 14;
        for (int i = 0; i < lines.length; i++) {
            String row = lines[i] == null ? "" : lines[i]; int tab = row.indexOf('\t');
            String left = tab >= 0 ? row.substring(0, tab) : row, right = tab >= 0 ? row.substring(tab + 1) : "";
            g.text(left, px, y, textCol, shadow);
            if (!hideNum && !right.isEmpty()) g.text(right, boxW - px - g.textWidth(right), y, 0xFFFF5555, shadow);
            y += 10;
        }
    }

    private static void renderPvpSupplies(UiBridge.UiDraw g, UiBridge.HudData d, int px, int py, int textCol, boolean shadow, boolean editorPreview) {
        String[] keys = {"totem", "apple", "pearl", "arrow", "xp"};
        String[] fallbacks = {"T", "G", "P", "A", "X"};
        int[] demoCounts = {2, 16, 8, 64, 32};
        boolean compact = ClientConfig.get().getBool("pvp_supplies_compact", false);
        int cellW = compact ? 18 : 22;
        boolean pulseWarn = ((System.currentTimeMillis() / 260L) % 2L) == 0L;

        for (int i = 0; i < keys.length; i++) {
            int cx = px + i * cellW;
            int cnt = d.countItem(keys[i]);
            if (editorPreview && cnt == 0 && d.usedSlots() == 0) cnt = demoCounts[i];
            boolean emptyTotemWarn = !editorPreview && "totem".equals(keys[i]) && cnt > 0 && !d.hasOffhandTotem();
            if (!compact) {
                int cellBrd = emptyTotemWarn ? (pulseWarn ? 0xFFEF4444 : 0xFFF59E0B) : 0x26FFFFFF;
                g.drawGlassCard(cx, py, 20, 20, 4, 0x3809090B, cellBrd);
            }
            int ix = cx + (compact ? 0 : 2), iy = py + (compact ? 0 : 2);
            if (g.supportsItemIcons()) g.drawNamedItemIcon(keys[i], ix, iy);
            else g.text(fallbacks[i], ix + 4, iy + 4, textCol, shadow);
            String s = String.valueOf(cnt);
            int col = cnt == 0 ? 0xFF71717A : (emptyTotemWarn ? (pulseWarn ? 0xFFEF4444 : 0xFFF59E0B) : textCol);
            float sc = 0.68F;
            int tw = Math.round(g.textWidth(s) * sc);
            g.pushTransform(ix + 16 - tw, iy + 11, sc);
            try { g.text(s, 0, 0, col, true); }
            finally { g.popTransform(); }
        }
    }

    private static void renderCompassBar(UiBridge.UiDraw g, UiBridge.HudData d, int px, int py, int boxW, int boxH, int textCol, boolean shadow) {
        ClientConfig cfg = ClientConfig.get();
        int barW = boxW - px * 2;
        int midX = px + barW / 2;
        float yaw = ((d.yaw() % 360.0F) + 360.0F) % 360.0F;

        g.fill(px, py + 11, px + barW, py + 12, 0x38FFFFFF);
        g.fill(midX - 1, py + 9, midX + 2, py + 14, ClientState.withAlpha(textCol, 220));

        for (int deg = 0; deg < 360; deg += 15) {
            float diff = ((deg - yaw) % 360.0F + 540.0F) % 360.0F - 180.0F;
            if (Math.abs(diff) <= 84.0F) {
                int sx = midX + Math.round((diff / 85.0F) * (barW * 0.48F));
                boolean card = (deg % 90 == 0);
                boolean inter = (deg % 45 == 0);
                g.fill(sx, py + (card ? 9 : (inter ? 10 : 11)), sx + 1, py + (card ? 14 : 13), card ? 0xBBFFFFFF : 0x55FFFFFF);
            }
        }

        String[] dirs = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        for (int i = 0; i < dirs.length; i++) {
            float targetYaw = i * 45.0F;
            float diff = ((targetYaw - yaw) % 360.0F + 540.0F) % 360.0F - 180.0F;
            if (Math.abs(diff) <= 82.0F) {
                int sx = midX + Math.round((diff / 85.0F) * (barW * 0.48F));
                g.text(dirs[i], sx - g.textWidth(dirs[i]) / 2, py + 1, (i % 2 == 0) ? textCol : ClientState.UI_TEXT_MUTED, shadow);
            }
        }

        String focusedLabel = null;
        int focusedCol = textCol;
        float bestAbsDiff = 9.0F;

        if (cfg.getBool("compass_show_wps", true)) {
            boolean sync = cfg.getBool("wp_nether_sync", true);
            for (int i = 0; i < cfg.waypoints.size(); i++) {
                ClientConfig.Waypoint wp = cfg.waypoints.get(i);
                double[] pos = ClientState.resolveWaypointCoords(wp, d.dimensionId(), sync);
                if (pos == null) continue;
                double angDeg = Math.toDegrees(Math.atan2(-(pos[0] + 0.5 - d.posX()), pos[2] + 0.5 - d.posZ()));
                float diff = (float) (((angDeg - yaw) % 360.0 + 540.0) % 360.0 - 180.0);
                if (Math.abs(diff) <= 82.0F) {
                    int sx = midX + Math.round((diff / 85.0F) * (barW * 0.48F));
                    int wc = ClientState.parseHexColor(wp.color, 0xFF22D3EE);
                    g.drawCircleFilled(sx, py + 14, 3, 0xCC09090B);
                    g.drawCircleFilled(sx, py + 14, 2, wc);
                    if (Math.abs(diff) < bestAbsDiff) {
                        bestAbsDiff = Math.abs(diff);
                        long dist = Math.round(Math.hypot(pos[0] - d.posX(), pos[2] - d.posZ()));
                        focusedLabel = wp.name + " " + dist + "m";
                        focusedCol = wc;
                    }
                }
            }
        }

        if (cfg.getBool("compass_show_structs", false)) {
            List<ClientState.StructurePin> structs = ClientState.getVisibleStructures(d.dimensionId(), d.worldKey());
            for (int i = 0; i < structs.size(); i++) {
                ClientState.StructurePin sp = structs.get(i);
                double dist = Math.hypot(sp.x - d.posX(), sp.z - d.posZ());
                if (dist > 1200.0) continue;
                double angDeg = Math.toDegrees(Math.atan2(-(sp.x - d.posX()), sp.z - d.posZ()));
                float diff = (float) (((angDeg - yaw) % 360.0 + 540.0) % 360.0 - 180.0);
                if (Math.abs(diff) <= 82.0F) {
                    int sx = midX + Math.round((diff / 85.0F) * (barW * 0.48F));
                    int sc = structureColor(sp.type);
                    g.drawCircleFilled(sx, py + 14, 2, sc);
                    if (Math.abs(diff) < bestAbsDiff) {
                        bestAbsDiff = Math.abs(diff);
                        focusedLabel = sp.name + " " + Math.round(dist) + "m";
                        focusedCol = sc;
                    }
                }
            }
        }

        if (focusedLabel == null) {
            int degInt = ((Math.round(yaw) % 360) + 360) % 360;
            focusedLabel = degInt + "\u00b0";
            focusedCol = ClientState.UI_TEXT_MUTED;
        }
        float lsc = 0.72F;
        int lw = Math.round(g.textWidth(focusedLabel) * lsc);
        g.pushTransform(midX - lw * 0.5F, py + 18, lsc);
        try { g.text(focusedLabel, 0, 0, focusedCol, shadow); }
        finally { g.popTransform(); }
    }

    private static void renderPingHud(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig.HudModule m, int px, int py, int textCol, boolean shadow) {
        int ms = d.pingMs(); boolean sp = d.isSingleplayer() && ms == 0;
        g.drawCircleFilled(px + 3, py + 3, 3, sp ? 0xFF10B981 : (ms < 80 ? 0xFF10B981 : (ms < 160 ? 0xFFF59E0B : 0xFFEF4444)));
        drawTextSpaced(g, getFormattedLines(d, m)[0], px + 10, py, textCol, shadow, m.letterSpacing);
    }

    private static String[] resolveArmorAndHeldReadouts(UiBridge.HudData d, boolean includeHeld) {
        String[] base = d.armorSlotReadouts();
        if (!includeHeld) return base;
        String[] out = new String[6];
        for (int i = 0; i < Math.min(4, base.length); i++) out[i] = base[i];
        String main = d.heldToolDurability();
        if (main != null && !main.endsWith("--") && main.contains(": ")) {
            String v = main.substring(main.lastIndexOf(": ") + 2);
            out[4] = formatHeldShort(v);
        }
        String off = d.offhandDurability();
        if (off != null && !off.endsWith("--") && off.contains(": ")) {
            String v = off.substring(off.lastIndexOf(": ") + 2);
            out[5] = formatHeldShort(v);
        }
        return out;
    }

    private static String formatHeldShort(String raw) {
        if (!ClientConfig.get().getBool("armor_percent", true)) return raw;
        float p = parseArmorPct(raw);
        return p >= 0.0F ? (Math.round(p * 100.0F) + "%") : raw;
    }

    private static void renderArmorIcons(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig.HudModule m, int px, int py, int textCol, boolean shadow, boolean editorPreview, int rad) {
        ClientConfig cfg = ClientConfig.get();
        String[] slots = resolveArmorAndHeldReadouts(d, cfg.getBool("armor_show_held", false));
        String aStyle = cfg.getString("armor_style", "hotbar_slots");
        boolean hotbarSlots = "hotbar_slots".equalsIgnoreCase(aStyle);
        boolean durBar = "durability_bar".equalsIgnoreCase(aStyle);
        boolean horiz = hotbarSlots || durBar || "horizontal".equalsIgnoreCase(aStyle) || cfg.getBool("armor_horizontal", false);
        boolean showTxt = cfg.getBool("armor_show_text", true);
        boolean lowAlert = cfg.getBool("armor_low_alert", true);
        boolean hideFull = cfg.getBool("armor_hide_full", false);
        boolean showEmpty = hotbarSlots && (cfg.getBool("armor_show_empty", false) || editorPreview);

        int maxTxtW = 0, count = 0;
        for (int i = 0; i < slots.length; i++) {
            boolean emptySlot = (slots[i] == null);
            if (emptySlot && (!showEmpty || i >= 4)) continue;
            if (!emptySlot && hideFull && "100%".equals(slots[i])) {
                if (!showEmpty || i >= 4) continue;
            }
            count++;
            if (showTxt && !emptySlot && !slots[i].isEmpty()) maxTxtW = Math.max(maxTxtW, g.textWidth(slots[i]));
        }
        if (count == 0) { if (editorPreview) g.text("Armor HUD", px, py, textCol, shadow); return; }

        int idx = 0;
        if (hotbarSlots) {
            int cellW = showTxt && maxTxtW > 0 ? Math.max(21, maxTxtW + 4) : 21;
            int slotRad = Math.min(rad, 4);
            int baseBg = ClientState.parseHexColor(m.bgColor, 0xFF0E1017);
            double gOp = cfg.cachedGlobalOpacity;
            double effOp = gOp >= 0.0 ? gOp : Math.max(0.55, m.opacity);
            for (int i = 0; i < slots.length; i++) {
                boolean emptySlot = (slots[i] == null);
                if (emptySlot && (!showEmpty || i >= 4)) continue;
                boolean hiddenByFull = !emptySlot && hideFull && "100%".equals(slots[i]);
                if (hiddenByFull && (!showEmpty || i >= 4)) continue;

                int slotX = px + idx * cellW + (cellW - 20) / 2;
                String readout = (emptySlot || hiddenByFull) ? "" : slots[i];
                float pct = parseArmorPct(readout);
                boolean low = lowAlert && pct >= 0.0F && pct < 0.15F;
                boolean flash = low && ((System.currentTimeMillis() / 280) % 2 == 0);
                int cellBg = ClientState.scaleAlpha(baseBg, effOp);
                int cellBrd = flash ? 0xFFEF4444 : (m.border ? ClientState.parseHexColor(m.borderColor, 0xFF52525B) : 0xCC52525B);
                g.drawGlassCard(slotX, py, 20, 20, slotRad, cellBg, cellBrd);
                g.fill(slotX + 2, py + 1, slotX + 18, py + 2, 0x22FFFFFF);
                if (!emptySlot && !hiddenByFull) {
                    g.drawArmorSlot(i, slotX + 2, py + 2);
                    if (pct >= 0.0F) {
                        int barCol = pct > 0.5F ? 0xFF10B981 : (pct > 0.2F ? 0xFFF59E0B : 0xFFEF4444);
                        g.drawProgressBar(slotX + 2, py + 17, 16, 2, 1, pct, 0x88000000, barCol);
                    }
                    if (showTxt && !readout.isEmpty()) {
                        int col = flash ? 0xFFEF4444 : textCol;
                        g.text(readout, slotX + (20 - g.textWidth(readout)) / 2, py + 22, col, shadow);
                    }
                } else if (editorPreview) {
                    String[] lbls = {"H", "C", "L", "B"};
                    g.text(lbls[i % 4], slotX + 7, py + 6, 0x88A1A1AA, false);
                }
                idx++;
            }
        } else if (horiz) {
            int cellW = showTxt && maxTxtW > 0 ? Math.max(18, maxTxtW + 4) : 18;
            for (int i = 0; i < slots.length; i++) {
                if (slots[i] == null || (hideFull && "100%".equals(slots[i]))) continue;
                int ix = px + idx * cellW + (cellW - 16) / 2;
                g.drawArmorSlot(i, ix, py);
                float pct = parseArmorPct(slots[i]);
                boolean low = lowAlert && pct >= 0.0F && pct < 0.15F;
                int col = (low && ((System.currentTimeMillis() / 280) % 2 == 0)) ? 0xFFEF4444 : textCol;
                if (durBar && pct >= 0.0F) {
                    int barCol = pct > 0.5F ? 0xFF10B981 : (pct > 0.2F ? 0xFFF59E0B : 0xFFEF4444);
                    g.drawProgressBar(ix, py + 16, 16, 2, 1, pct, 0x55000000, barCol);
                }
                if (showTxt && !slots[i].isEmpty()) g.text(slots[i], px + idx * cellW + (cellW - g.textWidth(slots[i])) / 2, py + (durBar ? 20 : 18), col, shadow);
                idx++;
            }
        } else {
            for (int i = 0; i < slots.length; i++) {
                if (slots[i] == null || (hideFull && "100%".equals(slots[i]))) continue;
                int iy = py + idx * 17;
                g.drawArmorSlot(i, px, iy);
                float pct = parseArmorPct(slots[i]);
                boolean low = lowAlert && pct >= 0.0F && pct < 0.15F;
                int col = (low && ((System.currentTimeMillis() / 280) % 2 == 0)) ? 0xFFEF4444 : textCol;
                if (showTxt && !slots[i].isEmpty()) g.text(slots[i], px + 20, iy + 5, col, shadow);
                idx++;
            }
        }
    }
    private static float parseArmorPct(String s) {
        if (s == null || s.isEmpty()) return -1.0F;
        try {
            if (s.endsWith("%")) return Math.max(0.0F, Math.min(1.0F, Float.parseFloat(s.substring(0, s.length() - 1)) / 100.0F));
            int sl = s.indexOf('/');
            if (sl > 0) return Math.max(0.0F, Math.min(1.0F, Float.parseFloat(s.substring(0, sl)) / Math.max(1.0F, Float.parseFloat(s.substring(sl + 1)))));
        } catch (Exception ignored) {}
        return -1.0F;
    }

    private static float getBarPercent(UiBridge.HudData d, String id) {
        if ("ram_usage".equals(id)) { Runtime rt = Runtime.getRuntime(); return (float) (rt.totalMemory() - rt.freeMemory()) / (float) Math.max(1L, rt.maxMemory()); }
        if ("saturation".equals(id)) return Math.max(0.0F, Math.min(1.0F, d.saturation() / 20.0F));
        return Math.max(0.0F, Math.min(1.0F, d.attackCooldownPct()));
    }

    private static void renderPotionHud(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig.HudModule m, int px, int py, int boxW, int textCol, boolean shadow, int rad) {
        String[] pots = d.activePotions();
        boolean empty = (pots == null || pots.length == 0 || "No Potions".equals(pots[0]));
        ClientConfig cfg = ClientConfig.get();
        String pStyle = cfg.getString("potions_style", "vanilla_timer");
        boolean blink = cfg.getBool("potions_blink", true), showIcon = cfg.getBool("potions_show_icon", true);
        boolean vanTimer = "vanilla_timer".equalsIgnoreCase(pStyle);

        if (vanTimer) {
            if (empty) pots = new String[]{"Speed 1:24", "Strength II 0:45"};
            int potRad = Math.min(rad, 4);
            int baseBg = ClientState.parseHexColor(m.bgColor, 0xFF09090B);
            double gOp = cfg.cachedGlobalOpacity;
            double effOp = gOp >= 0.0 ? gOp : m.opacity;
            int potBg = m.bg ? ClientState.scaleAlpha(baseBg, Math.max(0.35, effOp)) : 0x5509090B;
            for (int i = 0; i < pots.length; i++) {
                String pot = pots[i];
                int tx = px + i * 25;
                boolean flash = blink && (pot.contains(" 0:0") || pot.contains(" 0:00")) && ((System.currentTimeMillis() / 250) % 2 == 0);
                int potBrd = (m.border || flash) ? (flash ? 0xFFEF4444 : ClientState.parseHexColor(m.borderColor, 0xFF27272A)) : 0;
                g.drawGlassCard(tx, py, 24, 24, potRad, potBg, potBrd);
                if (g.supportsPotionIcons() && !empty) {
                    g.drawPotionIcon(i, tx + 3, py + 3, 18);
                } else {
                    g.drawRoundedRect(tx + 4, py + 4, 16, 16, 3, flash ? 0xFFEF4444 : 0xFF38BDF8);
                }
                if (cfg.getBool("potions_timers", true)) {
                    int sp = pot.lastIndexOf(' ');
                    String timer = (sp >= 0 && sp + 1 < pot.length()) ? pot.substring(sp + 1) : pot;
                    int tw = g.textWidth(timer);
                    float sc = 0.65F;
                    float drawX = tx + 23.0F - tw * sc;
                    float drawY = py + 23.0F - 8.0F * sc;
                    g.pushTransform(drawX, drawY, sc);
                    try {
                        g.text(timer, 0, 0, flash ? 0xFFEF4444 : 0xFFFFFFFF, true);
                    } finally {
                        g.popTransform();
                    }
                }
            }
            return;
        }

        if (empty) { g.text("Potions: Empty", px, py + 1, ClientState.UI_TEXT_MUTED, shadow); return; }
        boolean cards = "cards".equalsIgnoreCase(pStyle);
        for (int i = 0; i < pots.length; i++) {
            String pot = pots[i]; int lineY = py + i * 14;
            boolean flash = blink && (pot.contains(" 0:0") || pot.contains(" 0:00")) && ((System.currentTimeMillis() / 250) % 2 == 0);
            if (cards) g.drawRoundedRect(px - 2, lineY - 1, boxW - px * 2 + 4, 12, 4, 0x28FFFFFF);
            if (showIcon && !"vanilla".equalsIgnoreCase(pStyle)) {
                if (g.supportsPotionIcons()) g.drawPotionIcon(i, px, lineY, 10);
                else g.drawRoundedRect(px, lineY + 1, 8, 8, 2, flash ? 0xFFEF4444 : 0xFFA1A1AA);
            }
            g.text(pot, (showIcon && !"vanilla".equalsIgnoreCase(pStyle)) ? px + 13 : px, lineY + 1, flash ? 0xFFEF4444 : textCol, shadow);
        }
    }

    private static void renderKeystrokes(UiBridge.UiDraw g, UiBridge.HudData d, int px, int py, int boxW, int textCol, boolean shadow, int parentRad) {
        ClientConfig cfg = ClientConfig.get(); boolean showCps = cfg.getBool("keystrokes_cps", true), showSpace = cfg.getBool("keystrokes_space", true), showMods = cfg.getBool("keystrokes_mods", false);
        int keyRad = Math.min(6, parentRad / 2), kw = 20, kh = 18, gap = 2, startX = (boxW - (kw * 3 + gap * 2)) / 2, y = py;
        drawKeyBox(g, startX + kw + gap, y, kw, kh, keyRad, "W", d.isMoveW(), textCol, shadow); y += kh + gap;
        drawKeyBox(g, startX, y, kw, kh, keyRad, "A", d.isMoveA(), textCol, shadow); drawKeyBox(g, startX + kw + gap, y, kw, kh, keyRad, "S", d.isMoveS(), textCol, shadow); drawKeyBox(g, startX + (kw + gap) * 2, y, kw, kh, keyRad, "D", d.isMoveD(), textCol, shadow); y += kh + gap;
        int fullW = kw * 3 + gap * 2;
        if (showCps) { int mw = (fullW - gap) / 2; drawKeyBox(g, startX, y, mw, 14, keyRad, "L:" + ClientState.getLeftCps(), ClientState.isLeftDown(), textCol, shadow); drawKeyBox(g, startX + mw + gap, y, fullW - mw - gap, 14, keyRad, "R:" + ClientState.getRightCps(), ClientState.isRightDown(), textCol, shadow); y += 16; }
        if (showSpace) { drawKeyBox(g, startX, y, fullW, 12, keyRad, "---", d.isJumpDown(), textCol, shadow); y += 14; }
        if (showMods) { int mw = (fullW - gap) / 2; drawKeyBox(g, startX, y, mw, 12, keyRad, "SPR", d.isSprinting(), textCol, shadow); drawKeyBox(g, startX + mw + gap, y, fullW - mw - gap, 12, keyRad, "SNK", d.isSneaking(), textCol, shadow); }
    }

    private static void drawKeyBox(UiBridge.UiDraw g, int x, int y, int w, int h, int rad, String label, boolean pressed, int textCol, boolean shadow) {
        String k = label.startsWith("L:") ? "LMB" : (label.startsWith("R:") ? "RMB" : label);
        Float prev = KEY_FADE.get(k);
        float prevVal = prev != null ? prev.floatValue() : (pressed ? 1.0F : 0.0F);
        float target = pressed ? 1.0F : 0.0F;
        float cur = prevVal + (target - prevVal) * 0.35F;
        if (Math.abs(target - cur) < 0.005F) cur = target;
        if (prev == null || Math.abs(cur - prevVal) > 0.0005F) KEY_FADE.put(k, Float.valueOf(cur));
        int bg = ClientState.lerpColor(0x44000000, ClientState.withAlpha(textCol, 200), cur);
        int brd = ClientState.lerpColor(0x33FFFFFF, textCol, cur);
        int fg = cur > 0.55F ? 0xFF09090B : textCol;
        if (ClientConfig.get().cachedHudAnims && cur > 0.02F) {
            float sc = 1.0F - cur * 0.055F;
            g.pushTransformMatrix(x + w * 0.5F, y + h * 0.5F, 0.0F, sc, sc);
            try { g.drawGlassCard(x, y, w, h, rad, bg, brd); g.text(label, x + (w - g.textWidth(label)) / 2, y + (h - 7) / 2, fg, shadow && cur <= 0.55F); }
            finally { g.popTransform(); }
        } else {
            g.drawGlassCard(x, y, w, h, rad, bg, brd);
            g.text(label, x + (w - g.textWidth(label)) / 2, y + (h - 7) / 2, fg, shadow && cur <= 0.55F);
        }
    }

    private static void renderMouseVisualizer(UiBridge.UiDraw g, int w, int h, int textCol) {
        int cx = w / 2, cy = h / 2, r = Math.min(w, h) / 2 - 6;
        g.drawCircle(cx, cy, r, 1, 0x44FFFFFF); g.fill(cx - r, cy, cx + r, cy + 1, 0x22FFFFFF); g.fill(cx, cy - r, cx + 1, cy + r, 0x22FFFFFF);
        g.drawCircleFilled(cx + Math.round(ClientState.getMouseVelX() * (r - 3)), cy + Math.round(ClientState.getMouseVelY() * (r - 3)), 3, textCol);
    }

    private static void renderPingAboveHotbar(UiBridge.UiDraw g, UiBridge.HudData d, ClientConfig cfg, int sw, int sh) {
        if (!d.hasWorld() || !cfg.getBool("ping_above_hotbar", false)) return;
        int ms = d.pingMs();
        String txt = ms + "ms";
        int col = ms <= 0 ? 0xFF10B981 : (ms < 80 ? 0xFF10B981 : (ms < 160 ? 0xFFF59E0B : 0xFFEF4444));
        int tw = g.textWidth(txt);
        ClientConfig.HudModule hb = cfg.hudModules.get("hotbar");
        boolean customHb = hb != null && hb.enabled && (Math.abs(hb.x - 0.5) > 0.002 || Math.abs(hb.y - 1.0) > 0.002 || Math.abs(hb.scale - 1.0) > 0.01);
        if (customHb) {
            int[] b = getModulePixelBounds(g, d, hb, sw, sh);
            g.pushTransform(b[0], b[1], (float) Math.max(0.25, Math.min(4.0, hb.scale)));
            try { g.text(txt, 91 - tw / 2, d.showSurvivalBars() ? -29 : -11, col, true); }
            finally { g.popTransform(); }
        } else {
            int y = d.showSurvivalBars() ? (sh - 51) : (sh - 33);
            g.text(txt, (sw - tw) / 2, y, col, true);
        }
    }

    public static int structureColor(String type) {
        if ("village".equals(type)) return 0xFFFACC15;
        if ("monument".equals(type)) return 0xFF22D3EE;
        if ("fortress".equals(type)) return 0xFFEF4444;
        if ("bastion".equals(type)) return 0xFFF97316;
        if ("stronghold".equals(type)) return 0xFF10B981;
        if ("mansion".equals(type)) return 0xFFA855F7;
        if ("ancient_city".equals(type)) return 0xFF06B6D4;
        if ("trial_chamber".equals(type)) return 0xFFEA580C;
        if ("end_city".equals(type)) return 0xFFD946EF;
        return 0xFFF4F4F5;
    }

    private static void renderMinimap(UiBridge.UiDraw g, UiBridge.HudData d, int w, int h, int textCol) {
        ClientConfig cfg = ClientConfig.get();
        int pad = 4, mapSz = Math.max(48, Math.min(w, h) - pad * 2);
        int mx0 = (w - mapSz) / 2, my0 = (h - mapSz) / 2, cx = w / 2, cy = h / 2, r = mapSz / 2;
        boolean circle = !"square".equalsIgnoreCase(cfg.getString("minimap_shape", "circle"));
        double zoom = Math.max(0.5, Math.min(3.0, cfg.getDouble("minimap_zoom", 1.0)));

        if (circle) g.drawCircleFilled(cx, cy, r, 0xFF0A0D14);
        else g.drawRoundedRect(mx0, my0, mapSz, mapSz, 8, 0xFF0A0D14);
        g.drawMinimapTerrain(mx0, my0, mapSz, circle, zoom);
        if (circle) {
            g.drawCircle(cx, cy, r, 2, 0xCC18181E);
            g.drawCircle(cx, cy, r - 1, 1, ClientState.withAlpha(textCol, 130));
        } else {
            g.drawRoundedOutline(mx0, my0, mapSz, mapSz, 8, 2, "solid", ClientState.withAlpha(textCol, 130), 0xCC18181E);
        }

        double pxPerBlock = (mapSz / (128.0 / zoom));
        double yRad = Math.toRadians(d.yaw()), cosY = Math.cos(yRad), sinY = Math.sin(yRad);

        if (cfg.getBool("minimap_structures", true)) {
            List<ClientState.StructurePin> structs = ClientState.getVisibleStructures(d.dimensionId(), d.worldKey());
            for (int i = 0; i < structs.size(); i++) {
                ClientState.StructurePin sp = structs.get(i);
                double dx = sp.x - d.posX(), dz = sp.z - d.posZ();
                int rx = (int) Math.round(-(dx * cosY + dz * sinY) * pxPerBlock);
                int rz = (int) Math.round((dx * sinY - dz * cosY) * pxPerBlock);
                if (circle) {
                    double len = Math.hypot(rx, rz);
                    if (len > r - 6) { rx = (int) Math.round(rx * (r - 6) / len); rz = (int) Math.round(rz * (r - 6) / len); }
                } else {
                    rx = Math.max(-r + 6, Math.min(r - 6, rx)); rz = Math.max(-r + 6, Math.min(r - 6, rz));
                }
                String sKey = ClientState.structureKey(sp, d.worldKey());
                boolean looted = cfg.isStructureLooted(sKey);
                int sc = structureColor(sp.type);
                if (g.supportsStructureIcons()) {
                    g.drawCircleFilled(cx + rx, cy + rz, 6, 0xD809090B);
                    g.drawCircle(cx + rx, cy + rz, 6, 1, looted ? 0x8852525B : ClientState.withAlpha(sc, 160));
                    g.drawStructureIcon(sp.type, cx + rx - 4, cy + rz - 4, 0.50F, looted);
                    if (looted) g.drawCircleFilled(cx + rx + 4, cy + rz - 4, 2, 0xFF10B981);
                } else {
                    g.drawCircleFilled(cx + rx, cy + rz, 4, 0xD809090B);
                    g.drawCircleFilled(cx + rx, cy + rz, 3, looted ? 0xFF52525B : sc);
                }
            }
        }

        boolean sync = cfg.getBool("wp_nether_sync", true);
        for (int i = 0; i < cfg.waypoints.size(); i++) {
            double[] pos = ClientState.resolveWaypointCoords(cfg.waypoints.get(i), d.dimensionId(), sync);
            if (pos == null) continue;
            double dx = pos[0] - d.posX(), dz = pos[2] - d.posZ();
            int rx = (int) Math.round(-(dx * cosY + dz * sinY) * pxPerBlock);
            int rz = (int) Math.round((dx * sinY - dz * cosY) * pxPerBlock);
            if (circle) {
                double len = Math.hypot(rx, rz);
                if (len > r - 5) { rx = (int) Math.round(rx * (r - 5) / len); rz = (int) Math.round(rz * (r - 5) / len); }
            } else {
                rx = Math.max(-r + 5, Math.min(r - 5, rx)); rz = Math.max(-r + 5, Math.min(r - 5, rz));
            }
            int wc = ClientState.parseHexColor(cfg.waypoints.get(i).color, 0xFF22D3EE);
            g.drawCircleFilled(cx + rx, cy + rz, 4, 0xDD09090B);
            g.drawCircleFilled(cx + rx, cy + rz, 3, wc);
        }

        int nx = cx + (int) Math.round(sinY * (r - 2));
        int ny = cy + (int) Math.round(cosY * (r - 2));
        g.drawCircleFilled(nx, ny, 5, 0xE609090B);
        g.drawCircle(nx, ny, 5, 1, 0x88EF4444);
        g.text("N", nx - 2, ny - 4, 0xFFEF4444, false);

        g.drawLine(cx - 3, cy + 2, cx, cy - 4, 1, 0xFF09090B);
        g.drawLine(cx + 3, cy + 2, cx, cy - 4, 1, 0xFF09090B);
        g.drawCircleFilled(cx, cy, 3, 0xEE09090B);
        g.drawCircleFilled(cx, cy, 2, 0xFFFFFFFF);
        g.fill(cx, cy - 5, cx + 1, cy - 2, textCol);

        if (cfg.getBool("minimap_coords", true)) {
            String cTxt = d.x() + " " + d.y() + " " + d.z();
            int cw = g.textWidth(cTxt) + 8;
            int cyPill = my0 + mapSz - 11;
            g.drawRoundedRect(cx - cw / 2, cyPill, cw, 11, 5, 0xCC09090B);
            g.text(cTxt, cx - cw / 2 + 4, cyPill + 2, 0xFFF4F4F5, false);
        }
    }
    private static void renderMiniInventory(UiBridge.UiDraw g, int px, int py, int rad) {
        if (!g.supportsItemIcons()) {
            g.text("Inventory", px, py, ClientState.UI_TEXT, true);
            return;
        }
        int slotRad = Math.min(rad, 3);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int sx = px + col * 18, sy = py + row * 18;
                g.drawGlassCard(sx, sy, 17, 17, slotRad, 0x5509090B, 0x26FFFFFF);
                g.drawInventorySlot(9 + row * 9 + col, sx + 1, sy + 1);
            }
        }
        if (ClientConfig.get().getBool("mini_inv_show_hotbar", false)) {
            int hy = py + 3 * 18 + 4;
            for (int col = 0; col < 9; col++) {
                int sx = px + col * 18;
                g.drawGlassCard(sx, hy, 17, 17, slotRad, 0x6609090B, 0x38FFFFFF);
                g.drawInventorySlot(col, sx + 1, hy + 1);
            }
        }
    }

    private static void renderTargetHud(UiBridge.UiDraw g, UiBridge.HudData d, int px, int py, int boxW, int boxH, int textCol, boolean shadow, boolean editorPreview) {
        String realName = (d.targetName() != null && !d.targetName().isEmpty()) ? d.targetName() : (editorPreview ? "Player" : "");
        String dispName = realName.isEmpty() ? "" : ClientState.resolveDisplayName(realName, g.currentUsername());
        float hp = (d.targetName() != null && !d.targetName().isEmpty()) ? d.targetHealth() : 16.0F, maxHp = Math.max(1.0F, (d.targetName() != null && !d.targetName().isEmpty()) ? d.targetMaxHealth() : 20.0F);
        double dist = (d.targetName() != null && !d.targetName().isEmpty()) ? d.targetDistance() : 3.2;
        int tx = px;
        if (g.supportsPlayerHead() && !realName.isEmpty()) {
            g.drawPlayerHead(realName, "", px, py + 1, 18);
            tx += 22;
        }
        g.text(dispName, tx, py, textCol, shadow); g.text((ClientState.formatFixed1(hp) + " HP  " + ClientState.formatFixed1(dist) + "m"), tx, py + 10, ClientState.UI_TEXT_MUTED, shadow);
        float pct = Math.max(0.0F, Math.min(1.0F, hp / maxHp));
        g.drawProgressBar(px, boxH - py - 5, boxW - px * 2, 5, 2, pct, 0x33FFFFFF, pct > 0.5F ? 0xFF10B981 : (pct > 0.25F ? 0xFFF59E0B : 0xFFEF4444));
    }

    private static void renderCrosshair(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh) {
        if (d.hasWorld() && !d.isFirstPerson()) return;
        ClientConfig cfg = ClientConfig.get(); String style = cfg.cachedXhairStyle; if ("vanilla".equalsIgnoreCase(style)) return;
        int size = Math.max(1, (int) Math.round(cfg.getDouble("pvp_xhair_size", 6.0))), gap = Math.max(0, (int) Math.round(cfg.getDouble("pvp_xhair_gap", 2.0))), thick = Math.max(1, Math.min(4, (int) Math.round(cfg.getDouble("pvp_xhair_thick", 1.0))));
        int col = ClientState.parseHexColor(cfg.getString("pvp_xhair_color", "#ffffff"), 0xFFFFFFFF); boolean useTargetCustom = false;
        if (cfg.getBool("pvp_xhair_target", true)) {
            boolean autoReach = cfg.getBool("pvp_xhair_target_auto_reach", true);
            double range = autoReach ? -1.0 : Math.max(1.0, cfg.getDouble("pvp_xhair_target_range", 12.0));
            if (cfg.getBool("pvp_xhair_target_players_only", true) ? d.targetPlayerInView(range) : d.targetEntityInView(range)) {
                col = ClientState.parseHexColor(cfg.getString("pvp_xhair_target_color", "#ef4444"), 0xFFEF4444);
                String tStyle = cfg.getString("pvp_xhair_target_style", "same");
                if ("custom".equalsIgnoreCase(tStyle)) { style = "custom"; useTargetCustom = true; } else if (!"same".equalsIgnoreCase(tStyle)) style = tStyle;
            }
        }
        int cx = sw / 2, cy = sh / 2;
        drawCrosshairShape(g, cx, cy, style, size, gap, thick, col, useTargetCustom);
        String atkMode = cfg.getString("pvp_xhair_atk_ind", "bar");
        if (!"none".equalsIgnoreCase(atkMode) && d.hasWorld()) {
            float atkPct = Math.max(0.0F, Math.min(1.0F, d.attackCooldownPct()));
            if (cfg.getBool("pvp_xhair_atk_always", false) || atkPct < 0.99F) {
                int atkCol = ClientState.parseHexColor(cfg.getString("pvp_xhair_atk_color", "#ffffff"), 0xFFFFFFFF), ay = cy + gap + size + 5;
                if ("dot".equalsIgnoreCase(atkMode)) g.drawCircleFilled(cx, ay + 2, Math.max(1, Math.round(atkPct * 3.0F)), atkPct >= 0.99F ? 0xFF10B981 : atkCol);
                else g.drawProgressBar(cx - 8, ay, 16, 2, 1, atkPct, 0x55000000, atkPct >= 0.99F ? 0xFF10B981 : atkCol);
            }
        }
    }

    public static void drawCrosshairShape(UiBridge.UiDraw g, int cx, int cy, String style, int size, int gap, int thick, int col) { drawCrosshairShape(g, cx, cy, style, size, gap, thick, col, false); }
    public static void drawCrosshairShape(UiBridge.UiDraw g, int cx, int cy, String style, int size, int gap, int thick, int col, boolean useTargetCustom) {
        if ("vanilla".equalsIgnoreCase(style)) return;
        if ("custom".equalsIgnoreCase(style)) {
            ClientConfig cfg = ClientConfig.get();
            drawCustomPixelCrosshair(g, cx, cy, cfg.getString(useTargetCustom ? "pvp_xhair_target_custom_pixels" : "pvp_xhair_custom_pixels", useTargetCustom ? DEFAULT_TARGET_CUSTOM_PIXELS : DEFAULT_CUSTOM_PIXELS), Math.max(1, Math.min(3, (int) Math.round(cfg.getDouble("pvp_xhair_pixel_scale", 1.0)))), col);
            return;
        }
        size = Math.max(1, size); gap = Math.max(0, gap); thick = Math.max(1, Math.min(4, thick)); int halfT = thick / 2;
        if ("dot".equalsIgnoreCase(style)) g.fill(cx - halfT - 1, cy - halfT - 1, cx - halfT + thick + 1, cy - halfT + thick + 1, col);
        else if ("circle".equalsIgnoreCase(style)) g.drawCircle(cx, cy, Math.max(2, size), thick, col);
        else if ("t_shape".equalsIgnoreCase(style)) { g.fill(cx - gap - size, cy - halfT, cx - gap, cy - halfT + thick, col); g.fill(cx + gap + thick, cy - halfT, cx + gap + thick + size, cy - halfT + thick, col); g.fill(cx - halfT, cy + gap + thick, cx - halfT + thick, cy + gap + thick + size, col); }
        else if ("x_cross".equalsIgnoreCase(style)) { g.drawLine(cx - gap - size, cy - gap - size, cx - gap, cy - gap, thick, col); g.drawLine(cx + gap + 1, cy - gap - size, cx + gap + 1 + size, cy - gap, thick, col); g.drawLine(cx - gap - size, cy + gap + 1 + size, cx - gap, cy + gap + 1, thick, col); g.drawLine(cx + gap + 1, cy + gap + 1 + size, cx + gap + 1 + size, cy + gap + 1, thick, col); }
        else if ("arrows".equalsIgnoreCase(style) || "chevron".equalsIgnoreCase(style)) { int s = Math.max(2, size / 2 + 1); g.drawLine(cx - gap - s, cy - s, cx - gap, cy, thick, col); g.drawLine(cx - gap - s, cy + s, cx - gap, cy, thick, col); g.drawLine(cx + gap + s, cy - s, cx + gap, cy, thick, col); g.drawLine(cx + gap + s, cy + s, cx + gap, cy, thick, col); }
        else { g.fill(cx - gap - size, cy - halfT, cx - gap, cy - halfT + thick, col); g.fill(cx + gap + thick, cy - halfT, cx + gap + thick + size, cy - halfT + thick, col); g.fill(cx - halfT, cy - gap - size, cx - halfT + thick, cy - gap, col); g.fill(cx - halfT, cy + gap + thick, cx - halfT + thick, cy + gap + thick + size, col); }
    }

    public static void drawCustomPixelCrosshair(UiBridge.UiDraw g, int cx, int cy, String pixels, int scale, int col) {
        if (pixels == null || pixels.isEmpty()) return;
        int n = XHAIR_GRID_SIZE, half = n / 2, sc = Math.max(1, Math.min(3, scale)), off = sc / 2, len = Math.min(pixels.length(), n * n);
        for (int idx = 0; idx < len; idx++) if (pixels.charAt(idx) == '1') g.fill(cx + ((idx % n) - half) * sc - off, cy + ((idx / n) - half) * sc - off, cx + ((idx % n) - half) * sc - off + sc, cy + ((idx / n) - half) * sc - off + sc, col);
    }

    private static void refreshSysStringsIfNeeded(boolean throttle) {
        long now = System.currentTimeMillis();
        if (throttle && now - lastSysCacheMs < 500L) return;
        lastSysCacheMs = now;
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L), maxMb = Math.max(1L, rt.maxMemory() / (1024L * 1024L));
        cachedRamStr = "RAM: " + usedMb + "/" + maxMb + "MB (" + Math.round((usedMb * 100.0) / maxMb) + "%)";
        cachedCpuStr = "CPU: " + rt.availableProcessors() + " Cores | " + Thread.activeCount() + " Thr";
        cachedGcStr = ClientState.getGcSummary();
    }

    private static String[] getFormattedLines(UiBridge.HudData d, ClientConfig.HudModule m) {
        ClientConfig cfg = ClientConfig.get(); String id = m.id; String[] raw;
        boolean throttle = cfg.cachedPerfThrottle;
        if ("fps".equals(id)) { String l1 = (cfg.getBool("fps_show_label", true) ? "FPS: " : "") + d.fps(); raw = cfg.getBool("fps_detailed", false) ? new String[]{l1, "Min " + ClientState.getMinFps() + " | 1% " + ClientState.getOnePercentLowFps()} : new String[]{l1}; }
        else if ("armor".equals(id)) { String arm = d.armorStatus(); raw = cfg.getBool("armor_text_mode", false) ? new String[]{arm} : ((arm == null || arm.isEmpty()) ? new String[]{"Armor: None"} : arm.split(" \\| ")); }
        else if ("potions".equals(id)) { String[] pots = d.activePotions(); raw = (pots == null || pots.length == 0) ? new String[]{"No Potions"} : pots; }
        else if ("ram_usage".equals(id)) { refreshSysStringsIfNeeded(throttle); raw = new String[]{cachedRamStr}; }
        else if ("cpu_load".equals(id)) { refreshSysStringsIfNeeded(throttle); raw = new String[]{cachedCpuStr}; }
        else if ("gc_monitor".equals(id)) { refreshSysStringsIfNeeded(throttle); raw = new String[]{cachedGcStr}; }
        else if ("ping".equals(id)) { int pms = d.pingMs(); raw = new String[]{cfg.getBool("ping_number_only", false) ? (pms + "ms") : ((d.isSingleplayer() && pms == 0) ? "Ping: Local" : ("Ping: " + pms + "ms"))}; }
        else if ("server_tps".equals(id)) raw = new String[]{("TPS: " + ClientState.formatFixed1(ClientState.getEstimatedTps()) + " (" + Math.round(ClientState.getEstimatedTickMs()) + "ms)")};
        else if ("packet_counter".equals(id)) raw = new String[]{"Tick: " + (d.worldTime() % 1000L) + " | " + ClientState.formatFixed1(ClientState.getEstimatedTps()) + "/s"};
        else if ("session".equals(id)) raw = new String[]{"Session: " + formatDuration((System.currentTimeMillis() - ClientState.START_TIME_MS) / 1000L)};
        else if ("total_playtime".equals(id)) raw = new String[]{"Playtime: " + formatDuration((System.currentTimeMillis() - ClientState.START_TIME_MS) / 1000L)};
        else if ("clock".equals(id)) raw = new String[]{getClockString(cfg.getBool("clock_24h", false), cfg.getBool("clock_seconds", false))};
        else if ("stopwatch".equals(id)) raw = new String[]{"SW: " + ClientState.getStopwatchText()};
        else if ("countdown".equals(id)) raw = new String[]{ClientState.getCountdownText()};
        else if ("chunk_updates".equals(id)) raw = new String[]{"Chunks: " + (d.x() >> 4) + "," + (d.z() >> 4)};
        else if ("entity_counter".equals(id)) raw = new String[]{"Entities: " + d.renderedEntities() + "/" + d.totalEntities()};
        else if ("cps".equals(id)) raw = new String[]{"CPS: " + ClientState.getLeftCps() + " | " + ClientState.getRightCps()};
        else if ("combo".equals(id)) { int c = ClientState.getComboCount(); raw = new String[]{c > 0 ? (c + " Combo") : "No Combo"}; }
        else if ("reach".equals(id)) {
            double dist = ClientState.getLastReach();
            double timeoutMs = cfg.getDouble("reach_timeout_sec", 5.0) * 1000.0;
            if (timeoutMs > 0.0 && ClientState.getLastHitAgeMs() > timeoutMs) dist = 0.0;
            if (cfg.getBool("reach_live_hover", true)) {
                double live = d.targetEntityDistance(6.0);
                if (live > 0.0) dist = live;
            }
            String num = ClientState.formatFixed2(dist);
            raw = new String[]{cfg.getBool("reach_compact", false) ? (num + " b") : ("Reach: " + num + " blocks")};
        }
        else if ("hit_accuracy".equals(id)) raw = new String[]{"Accuracy: " + ClientState.getHitAccuracyPct() + "%"};
        else if ("sprint_reset".equals(id)) raw = new String[]{d.isSprinting() ? "Sprint: Reset Ready" : "Sprint: Idle"};
        else if ("durability".equals(id)) raw = new String[]{d.heldToolDurability(), d.offhandDurability()};
        else if ("potion_count".equals(id)) raw = new String[]{"Potions: " + d.countItem("potion")};
        else if ("heal_count".equals(id)) raw = new String[]{"GApples: " + d.countItem("apple")};
        else if ("arrow_count".equals(id)) raw = new String[]{"Arrows: " + d.countItem("arrow")};
        else if ("totem_count".equals(id)) raw = new String[]{"Totems: " + d.countItem("totem")};
        else if ("kill_counter".equals(id)) raw = new String[]{"K: " + ClientState.getKills() + " | D: " + ClientState.getDeaths()};
        else if ("pearl_cd".equals(id)) { double sec = ClientState.getPearlCooldownSec(); raw = new String[]{sec > 0.0 ? ("Pearl: " + ClientState.formatFixed1(sec) + "s") : "Pearl: Ready"}; }
        else if ("shield_cd".equals(id)) { double sec = ClientState.getShieldCooldownSec(); raw = new String[]{sec > 0.0 ? ("Shield: " + ClientState.formatFixed1(sec) + "s") : "Shield: Ready"}; }
        else if ("attack_charge".equals(id)) raw = new String[]{"Attack: " + Math.round(d.attackCooldownPct() * 100.0F) + "%"};
        else if ("togglesprint".equals(id)) raw = new String[]{ClientState.isToggleSneaking() ? "[Sneaking (Toggled)]" : (d.isSprinting() ? "[Sprinting]" : (d.isSneaking() ? "[Sneaking]" : "[Walking]"))};
        else if ("speedometer".equals(id)) { String unit = cfg.getString("speed_unit", "bps"); double bps = ClientState.getSpeedBps(); raw = "kmh".equalsIgnoreCase(unit) ? new String[]{(ClientState.formatFixed1(bps * 3.6) + " km/h")} : ("mph".equalsIgnoreCase(unit) ? new String[]{(ClientState.formatFixed1(bps * 2.23694) + " mph")} : new String[]{(ClientState.formatFixed2(bps) + " b/s")}); }
        else if ("coords".equals(id)) { boolean compact = cfg.getBool("coords_compact", false), facing = cfg.getBool("coords_facing", true), nether = cfg.getBool("coords_nether", true); String face = facing ? (" [" + d.facing() + "]") : "", main = compact ? (d.x() + " " + d.y() + " " + d.z() + face) : ("XYZ: " + d.x() + ", " + d.y() + ", " + d.z() + face); raw = nether ? new String[]{main, "Nether: " + (d.x() / 8) + ", " + (d.z() / 8)} : new String[]{main}; }
        else if ("chunk_coords".equals(id)) raw = new String[]{"Chunk: " + (d.x() >> 4) + ", " + (d.y() >> 4) + ", " + (d.z() >> 4)};
        else if ("compass".equals(id)) { int deg = ((Math.round(d.yaw()) % 360) + 360) % 360; raw = new String[]{cfg.getBool("compass_degrees", true) ? (d.facing() + " (" + deg + "\u00b0)") : d.facing()}; }
        else if ("biome".equals(id)) raw = new String[]{"Biome: " + d.biome()};
        else if ("light_level".equals(id)) raw = new String[]{"Light: B" + d.blockLight() + " / S" + d.skyLight()};
        else if ("slime_chunk".equals(id)) raw = new String[]{isSlimeChunk(d.x() >> 4, d.z() >> 4) ? "Slime Chunk: YES" : "Slime Chunk: No"};
        else if ("day_count".equals(id)) { long tod = d.worldTime() % 24000L; raw = new String[]{"Day " + d.dayCount() + String.format(" (%02d:%02d)", Integer.valueOf((int) (((tod / 1000L) + 6L) % 24L)), Integer.valueOf((int) ((tod % 1000L) * 60L / 1000L)))}; }
        else if ("moon_phase".equals(id)) { String[] phases = {"Full", "Waning Gibbous", "Last Qtr", "Waning Cres", "New", "Waxing Cres", "First Qtr", "Waxing Gibbous"}; raw = new String[]{"Moon: " + phases[Math.abs(d.moonPhase()) % phases.length]}; }
        else if ("weather".equals(id)) raw = new String[]{"Weather: " + d.weather()};
        else if ("waypoints".equals(id)) raw = new String[]{ClientState.getNearestWaypointText(d.x(), d.y(), d.z(), d.dimensionId())};
        else if ("spawn_dist".equals(id)) raw = new String[]{ClientState.getSpawnDistance(d.x(), d.z())};
        else if ("death_loc".equals(id)) raw = new String[]{"Death: " + ClientState.getLastDeathCoords(d.x(), d.z())};
        else if ("y_alert".equals(id)) { int y = d.y(); raw = new String[]{(y >= -64 && y <= -50) ? "Diamond Zone (Y" + y + ")" : ((y >= 12 && y <= 18) ? "Debris Zone (Y" + y + ")" : "Y-Level: " + y)}; }
        else if ("saturation".equals(id)) raw = new String[]{("Sat: " + ClientState.formatFixed1(d.saturation()) + " | Food: " + d.foodLevel())};
        else if ("oxygen".equals(id)) raw = new String[]{"Air: " + Math.max(0, Math.round(d.airSupply() / 20.0F)) + "s"};
        else if ("elytra_guide".equals(id)) raw = new String[]{("Pitch: " + ClientState.formatFixed1(d.pitch()) + "\u00b0 (Opt \u00b140\u00b0)")};
        else if ("villager_timer".equals(id)) { long tod = d.worldTime() % 24000L; raw = new String[]{(tod >= 2000L && tod <= 9000L) ? "Restock: Window Open" : "Restock: Closed"}; }
        else if ("waila_block".equals(id)) raw = new String[]{"Block: " + d.lookingAtBlock()};
        else if ("waila_entity".equals(id)) raw = new String[]{"Entity: " + d.lookingAtEntity()};
        else if ("inv_space".equals(id)) raw = new String[]{"Slots: " + d.usedSlots() + " used / " + d.freeSlots() + " free"};
        else if ("mini_inventory".equals(id)) raw = new String[]{"Bag: " + d.usedSlots() + "/36 | Free " + d.freeSlots()};
        else if ("server_ip".equals(id)) raw = new String[]{d.serverIp() == null || d.serverIp().isEmpty() ? "Singleplayer" : d.serverIp()};
        else if ("player_count".equals(id)) raw = new String[]{"Players: " + d.onlinePlayers() + "/" + d.maxPlayers()};
        else if ("bw_resources".equals(id)) raw = new String[]{"I:" + d.countItem("iron") + " G:" + d.countItem("gold") + " D:" + d.countItem("diamond") + " E:" + d.countItem("emerald")};
        else if ("uhc_border".equals(id)) raw = new String[]{"Dist 0,0: " + Math.round(Math.hypot(d.x(), d.z())) + "m"};
        else if ("zoom_indicator".equals(id)) raw = new String[]{ClientState.isZooming() ? ("Zoom: " + ClientState.formatFixed1(ClientState.getSmoothedZoomDivisor()) + "x") : "Zoom: 1.0x"};
        else if ("gamma_level".equals(id)) raw = new String[]{"Gamma: " + Math.round(d.gammaPercent()) + "%"};
        else if ("fov_indicator".equals(id)) raw = new String[]{"FOV: " + Math.round(d.fovDegrees())};
        else if ("speedrun_splits".equals(id)) raw = new String[]{"Split: " + ClientState.getSplitText()};
        else if ("pickup_feed".equals(id)) raw = ClientState.getRecentPickups();
        else if ("chat_mentions".equals(id)) raw = ClientState.getChatMentions();
        else if ("watermark".equals(id)) raw = new String[]{m.customText == null || m.customText.isEmpty() ? "Aetheria Client" : m.customText};
        else raw = new String[]{m.label != null ? m.label : id};
        String pre = m.prefix == null ? "" : m.prefix, suf = m.suffix == null ? "" : m.suffix;
        String[] out = new String[raw.length];
        for (int i = 0; i < raw.length; i++) out[i] = applyBrackets(pre + (raw[i] == null ? "" : raw[i]) + suf, m.bracketStyle);
        return out;
    }

    private static String applyBrackets(String s, String style) {
        if ("square".equalsIgnoreCase(style)) return "[" + s + "]"; if ("round".equalsIgnoreCase(style)) return "(" + s + ")";
        if ("angle".equalsIgnoreCase(style)) return "<" + s + ">"; if ("curly".equalsIgnoreCase(style)) return "{" + s + "}"; return s;
    }
    private static String getClockString(boolean use24h, boolean showSec) {
        long sec = System.currentTimeMillis() / 1000L;
        if (sec != lastClockSec || use24h != lastClock24 || showSec != lastClockSecFlag) {
            lastClockSec = sec; lastClock24 = use24h; lastClockSecFlag = showSec;
            cachedClockStr = (use24h ? (showSec ? CLOCK_24S : CLOCK_24) : (showSec ? CLOCK_12S : CLOCK_12)).format(new Date(sec * 1000L));
        }
        return cachedClockStr;
    }
    private static String formatDuration(long totalSec) { if (totalSec != lastDurSec) { lastDurSec = totalSec; long h = totalSec / 3600L, m = (totalSec % 3600L) / 60L, s = totalSec % 60L; cachedDurStr = h > 0L ? String.format("%d:%02d:%02d", Long.valueOf(h), Long.valueOf(m), Long.valueOf(s)) : String.format("%02d:%02d", Long.valueOf(m), Long.valueOf(s)); } return cachedDurStr; }
    private static boolean isSlimeChunk(int cx, int cz) { long seed = ClientState.hasActiveSeed() ? ClientState.getActiveSeed() : 0L; return new Random((seed + ((long) cx * cx * 0x4c1906L) + ((long) cx * 0x5ac0dbL) + ((long) cz * cz * 0x4307a7L) + ((long) cz * 0x5f24fL)) ^ 0x3ad8025fL).nextInt(10) == 0; }
    private static int textWidthSpaced(UiBridge.UiDraw g, String s, int spacing) { return (s == null || s.isEmpty()) ? 0 : (spacing <= 0 ? g.textWidth(s) : (g.textWidth(s) + (s.length() - 1) * spacing)); }
    private static void drawTextSpaced(UiBridge.UiDraw g, String s, int x, int y, int col, boolean shadow, int spacing) {
        if (s == null || s.isEmpty()) return; if (spacing <= 0) { g.text(s, x, y, col, shadow); return; }
        int cx = x; for (int i = 0; i < s.length(); i++) { String ch = s.substring(i, i + 1); g.text(ch, cx, y, col, shadow); cx += g.textWidth(ch) + spacing; }
    }
}