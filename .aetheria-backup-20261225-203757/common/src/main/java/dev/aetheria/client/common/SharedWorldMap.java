package dev.aetheria.client.common;

import java.util.*;

public class SharedWorldMap {
    public interface Actions {
        void openMinimapSettings();
        void closeMap();
    }

    private static final String[] QUICK_WP_PRESETS = {"Base", "Home", "Portal", "Loot", "Farm"};
    private static final String[] LIGHT_LABELS = {"World", "Day", "Sunset", "Night"};
    private static final double DIORAMA_ENTER_BPP = 0.72;
    private static final double DIORAMA_DEFAULT_DIST = 56.0;
    private static final double DIORAMA_MAX_AUTO_DIST = 245.0;
    private static final double DIORAMA_MAX_MANUAL_DIST = 320.0;
    private static final double DIORAMA_DEFAULT_PITCH = 25.0;
    private static final double DIORAMA_FOV = 60.0;

    private boolean initialized = false, wpPopupOpen = false, seedPopupOpen = false, bgSlotPopupOpen = false, gotoPopupOpen = false;
    private long bgSavedFlashUntilMs = 0L;
    private String bgSavedFlashText = "";
    private int dragBtn = -1;
    private boolean showWaypoints = true, cutawayEnabled = false;
    private int cutawayY = 72;
    private String selectedWpId = null;
    private int dioramaPolicy = 0;
    private int lightMode = 0;
    private String quickWpName = "", seedInputBuf = "", gotoInputBuf = "";

    private double centerX = 0.0, centerZ = 0.0, blocksPerPx = 1.0;
    private double smoothCx = 0.0, smoothCz = 0.0, smoothBpp = 1.0;
    private double targetY = 64.0, smoothTargetY = 64.0;
    private double camYaw = 35.0, smoothCamYaw = 35.0;
    private double camPitch = DIORAMA_DEFAULT_PITCH, smoothCamPitch = DIORAMA_DEFAULT_PITCH;
    private double camDist = DIORAMA_DEFAULT_DIST, smoothCamDist = DIORAMA_DEFAULT_DIST;
    private float dioramaBlend = 0.0F;

    private long lastFrameNs = System.nanoTime();
    private int lastSw = 854, lastSh = 480;
    private double dragStartMx = 0.0, dragStartMy = 0.0, dragStartCx = 0.0, dragStartCz = 0.0;
    private double dragStartYaw = 35.0, dragStartPitch = DIORAMA_DEFAULT_PITCH;
    private double grabAnchorX = 0.0, grabAnchorZ = 0.0, grabPlaneY = 64.0;
    private double inertiaVx = 0.0, inertiaVz = 0.0;
    private long lastDragNs = 0L;
    private boolean dragMovedSignificant = false;

    private final SharedAnimationEngine.SeesawTiltState topBarSeesaw = new SharedAnimationEngine.SeesawTiltState();
    private final SharedAnimationEngine.GooeyMenuState mapGooeyFab = new SharedAnimationEngine.GooeyMenuState();
    private final SharedAnimationEngine.ButtonPanelMorph popupMorph = new SharedAnimationEngine.ButtonPanelMorph();
    private final SharedCommandPalette cmdPalette = new SharedCommandPalette();

    public SharedWorldMap() {
        mapGooeyFab.setItems(Arrays.asList(
            new SharedAnimationEngine.KebabItem("gm_wp", "+ Quick WP", "waypoints", 0xFF22D3EE),
            new SharedAnimationEngine.KebabItem("gm_goto", "GoTo X/Z", "coords", 0xFF10B981),
            new SharedAnimationEngine.KebabItem("gm_seed", "World Seed", "slime_chunk", 0xFFA855F7),
            new SharedAnimationEngine.KebabItem("gm_3d", "Toggle 3D/2D", "minimap", 0xFFF59E0B),
            new SharedAnimationEngine.KebabItem("gm_cmd", "Cmd (Ctrl+K)", "crosshair", 0xFFFFFFFF)
        ));
    }

    private SharedCommandPalette.Host cmdHost(Actions actions) {
        return new SharedCommandPalette.Host() {
            @Override public void openModConfig(String modId) { if (actions != null) actions.openMinimapSettings(); }
            @Override public void openMenuTab(String tab, String subTab) { if (actions != null) actions.openMinimapSettings(); }
            @Override public void openHudEditor() { if (actions != null) actions.closeMap(); }
            @Override public void openWorldMap() {}
            @Override public void openTitleEditor() {}
            @Override public void openPauseEditor() {}
            @Override public void closeAll() { if (actions != null) actions.closeMap(); }
        };
    }

    private boolean isDioramaActive(UiBridge.UiDraw g) {
        if (g == null || !g.supports3dDiorama()) return false;
        if (dioramaPolicy == 1) return true;
        if (dioramaPolicy == 2) return false;
        return blocksPerPx <= DIORAMA_ENTER_BPP;
    }

    private double[] cursorToGroundOffset(double mx, double my, int sw, int sh, double yawDeg, double pitchDeg, double dist, double targetYVal, double planeY) {
        double yr = Math.toRadians(yawDeg), pr = Math.toRadians(pitchDeg);
        double fx = Math.sin(yr) * Math.cos(pr), fy = -Math.sin(pr), fz = -Math.cos(yr) * Math.cos(pr);
        double rx = Math.cos(yr), rz = Math.sin(yr);
        double ux = Math.sin(yr) * Math.sin(pr), uy = Math.cos(pr), uz = -Math.cos(yr) * Math.sin(pr);

        double tanHalf = Math.tan(Math.toRadians(DIORAMA_FOV) * 0.5);
        double aspect = sw / (double) Math.max(1, sh);
        double ndcX = 2.0 * (mx / (double) Math.max(1, sw)) - 1.0;
        double ndcY = 1.0 - 2.0 * (my / (double) Math.max(1, sh));

        double rdx = fx + rx * (ndcX * tanHalf * aspect) + ux * (ndcY * tanHalf);
        double rdy = fy + uy * (ndcY * tanHalf);
        double rdz = fz + rz * (ndcX * tanHalf * aspect) + uz * (ndcY * tanHalf);
        if (rdy > -0.04) rdy = -0.04;

        double camOffY = targetYVal - fy * dist;
        double t = (planeY - camOffY) / rdy;
        t = Math.max(1.0, Math.min(dist * 4.5, t));
        return new double[] { -fx * dist + t * rdx, -fz * dist + t * rdz };
    }

    public void render(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, int mx, int my) {
        this.lastSw = Math.max(1, sw);
        this.lastSh = Math.max(1, sh);
        if (!initialized && d.hasWorld()) {
            centerX = d.posX(); centerZ = d.posZ();
            smoothCx = centerX; smoothCz = centerZ; smoothBpp = blocksPerPx;
            camYaw = (d.yaw() + 180.0) % 360.0;
            smoothCamYaw = camYaw;
            targetY = Math.max(0.0, d.posY());
            smoothTargetY = targetY;
            initialized = true;
        }
        ClientConfig cfg = ClientConfig.get();
        long nowNs = System.nanoTime();
        float dt = Math.min(0.05F, Math.max(0.001F, (nowNs - lastFrameNs) / 1_000_000_000.0F));
        lastFrameNs = nowNs;

        topBarSeesaw.step(dt);
        mapGooeyFab.step(dt);
        popupMorph.step(dt);

        if (dragBtn < 0 && (Math.abs(inertiaVx) > 0.08 || Math.abs(inertiaVz) > 0.08)) {
            centerX += inertiaVx * dt;
            centerZ += inertiaVz * dt;
            double damp = Math.pow(0.03, dt);
            inertiaVx *= damp;
            inertiaVz *= damp;
            if (Math.abs(inertiaVx) < 0.08) inertiaVx = 0.0;
            if (Math.abs(inertiaVz) < 0.08) inertiaVz = 0.0;
        }

        boolean want3d = isDioramaActive(g);
        if (want3d && d.hasWorld()) {
            int sy = g.getSurfaceYAt((int) Math.floor(centerX), (int) Math.floor(centerZ), d.y());
            targetY = sy + 1.0;
        }

        boolean anim = cfg.getBool("ui_animations", true);
        float k = anim ? Math.min(1.0F, dt * (dragBtn >= 0 ? 28.0F : 15.0F)) : 1.0F;
        if (dragBtn == 0) {
            smoothCx = centerX;
            smoothCz = centerZ;
        } else {
            smoothCx += (centerX - smoothCx) * k;
            smoothCz += (centerZ - smoothCz) * k;
        }
        smoothBpp += (blocksPerPx - smoothBpp) * k;
        smoothTargetY += (targetY - smoothTargetY) * Math.min(1.0F, dt * 8.0F);
        smoothCamYaw += shortestAngleDiff(smoothCamYaw, camYaw) * k;
        smoothCamPitch += (camPitch - smoothCamPitch) * k;
        smoothCamDist += (camDist - smoothCamDist) * k;
        dioramaBlend += ((want3d ? 1.0F : 0.0F) - dioramaBlend) * Math.min(1.0F, dt * 8.0F);

        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        g.fill(0, 0, sw, sh, 0xFF07080D);

        boolean render3d = g.supports3dDiorama() && dioramaBlend > 0.03F;
        double effPitch = 89.5 - (89.5 - smoothCamPitch) * dioramaBlend;
        double effDist = Math.max(8.0, smoothCamDist);
        boolean movingCam = dragBtn >= 0 || Math.abs(inertiaVx) > 0.1 || Math.abs(inertiaVz) > 0.1
                || Math.abs(centerX - smoothCx) > 0.25 || Math.abs(centerZ - smoothCz) > 0.25
                || Math.abs(camYaw - smoothCamYaw) > 0.3 || Math.abs(camPitch - smoothCamPitch) > 0.2 || Math.abs(camDist - smoothCamDist) > 0.3;

        if (!render3d || !g.drawWorldDiorama(0, 0, sw, sh, smoothCx, smoothTargetY, smoothCz, smoothCamYaw, effPitch, effDist, DIORAMA_FOV, lightMode, movingCam, cutawayEnabled ? cutawayY : Integer.MAX_VALUE)) {
            render3d = false;
            g.drawWorldMapTiles(0, 0, sw, sh, smoothCx, smoothCz, smoothBpp);
        }

        if (!render3d && cfg.getBool("worldmap_chunk_grid", false) && blocksPerPx <= 1.5) {
            double leftW = centerX - (sw * 0.5) * blocksPerPx, topW = centerZ - (sh * 0.5) * blocksPerPx;
            int firstCx = (int) Math.floor(leftW / 16.0) * 16;
            int firstCz = (int) Math.floor(topW / 16.0) * 16;
            for (int wx = firstCx; wx <= leftW + sw * blocksPerPx; wx += 16) {
                int sx = (int) Math.round(sw * 0.5 + (wx - centerX) / blocksPerPx);
                g.fill(sx, 0, sx + 1, sh, 0x14FFFFFF);
            }
            for (int wz = firstCz; wz <= topW + sh * blocksPerPx; wz += 16) {
                int sy = (int) Math.round(sh * 0.5 + (wz - centerZ) / blocksPerPx);
                g.fill(0, sy, sw, sy + 1, 0x14FFFFFF);
            }
        }

        String hoverTooltip = null;
        String wKey = d.worldKey();
        int[] hoveredBlock = render3d ? g.pickDioramaBlock(sw, sh, mx, my, smoothCx, smoothTargetY, smoothCz, smoothCamYaw, effPitch, effDist, DIORAMA_FOV) : null;

        if (cfg.getBool("minimap_structures", true)) {
            List<ClientState.StructurePin> structs = ClientState.getVisibleStructures(d.dimensionId(), wKey);
            for (int i = 0; i < structs.size(); i++) {
                ClientState.StructurePin sp = structs.get(i);
                int[] sc = projectWorldPoint(g, sp.x + 0.5, g.getSurfaceYAt(sp.x, sp.z, d.y()) + 2.0, sp.z + 0.5, sw, sh, render3d, effPitch, effDist);
                if (sc == null) continue;
                int sx = sc[0], sy = sc[1];
                if (sx < -24 || sx > sw + 24 || sy < -24 || sy > sh + 24) continue;
                String sKey = ClientState.structureKey(sp, wKey);
                boolean looted = cfg.isStructureLooted(sKey);
                boolean visited = cfg.isStructureVisited(sKey);
                boolean hov = Math.abs(mx - sx) <= 10 && Math.abs(my - sy) <= 10;
                int col = SharedHudRenderer.structureColor(sp.type);
                int ringCol = looted ? 0x8852525B : (visited ? 0xFF22D3EE : (hov ? 0xFFFFFFFF : ClientState.withAlpha(col, 190)));

                g.drawCircleFilled(sx, sy, 9, looted ? 0xB809090B : 0xE209090B);
                g.drawCircle(sx, sy, 9, 1, ringCol);
                if (g.supportsStructureIcons()) {
                    g.drawStructureIcon(sp.type, sx - 6, sy - 6, 0.75F, looted);
                } else {
                    g.drawCircleFilled(sx, sy, 3, looted ? 0xFF71717A : col);
                }
                if (looted) g.drawCircleFilled(sx + 7, sy - 7, 3, 0xFF10B981);
                else if (visited) g.drawCircleFilled(sx + 7, sy - 7, 2, 0xFF22D3EE);

                if (blocksPerPx <= 1.35 || hov) {
                    int nw = g.textWidth(sp.name);
                    g.drawRoundedRect(sx - nw / 2 - 4, sy + 10, nw + 8, 11, 4, 0xB809090B);
                    g.text(sp.name, sx - nw / 2, sy + 12, looted ? 0xFF71717A : 0xFFF4F4F5, false);
                }
                if (hov) {
                    long dist = Math.round(Math.hypot(sp.x - d.posX(), sp.z - d.posZ()));
                    String state = looted ? "LOOTED" : (visited ? "Visited" : (sp.fromSeed ? "Seed" : "Scanned"));
                    hoverTooltip = sp.name + " (" + sp.x + ", " + sp.z + ")  " + dist + "m [" + state + "]  LClick=Looted | RClick=WP";
                }
            }
        }

        if (showWaypoints) {
            boolean sync = cfg.getBool("wp_nether_sync", true);
            for (int i = 0; i < cfg.waypoints.size(); i++) {
                ClientConfig.Waypoint wp = cfg.waypoints.get(i);
                double[] pos = ClientState.resolveWaypointCoords(wp, d.dimensionId(), sync);
                if (pos == null) continue;
                int[] sc = projectWorldPoint(g, pos[0] + 0.5, pos[1] + 1.5, pos[2] + 0.5, sw, sh, render3d, effPitch, effDist);
                if (sc == null) continue;
                int sx = sc[0], sy = sc[1];
                if (sx < -24 || sx > sw + 24 || sy < -24 || sy > sh + 24) continue;
                int wc = ClientState.parseHexColor(wp.color, 0xFF22D3EE);
                if (render3d) g.drawLine(sx, sy, sx, Math.max(0, sy - 16), 1, ClientState.withAlpha(wc, 165));
                g.drawCircleFilled(sx, sy, 5, 0xDD09090B);
                g.drawCircleFilled(sx, sy, 4, wc);
                int nw = g.textWidth(wp.name) + 8;
                g.drawGlassCard(sx - nw / 2, sy + 6, nw, 12, 4, 0xC409090B, ClientState.withAlpha(wc, 165));
                g.text(wp.name, sx - nw / 2 + 4, sy + 8, 0xFFF4F4F5, false);
                if (Math.abs(mx - sx) <= 8 && Math.abs(my - sy) <= 8) {
                    long dist = Math.round(Math.hypot(pos[0] - d.posX(), pos[2] - d.posZ()));
                    boolean hideC = wp.hideCoords || cfg.getBool("wp_hide_coords", false);
                    hoverTooltip = "WP: " + wp.name + (hideC ? " (***, ***, ***)  " : (" (" + Math.round(pos[0]) + ", " + wp.y + ", " + Math.round(pos[2]) + ")  ")) + dist + "m";
                }
            }
        }

        if (d.hasWorld()) {
            int[] pSc = projectWorldPoint(g, d.posX(), d.posY() + 1.2, d.posZ(), sw, sh, render3d, effPitch, effDist);
            if (pSc != null) {
                int px = pSc[0], py = pSc[1];
                double relYaw = render3d ? (d.yaw() - smoothCamYaw) : d.yaw();
                double rad = Math.toRadians(relYaw + 90.0);
                g.drawLine(px, py, px + (int) Math.round(Math.cos(rad) * 12.0), py + (int) Math.round(Math.sin(rad) * 12.0), 2, accent);
                g.drawCircleFilled(px, py, 5, 0xFF09090B);
                g.drawCircleFilled(px, py, 3, 0xFFFFFFFF);
            }
        }

        if (render3d && hoveredBlock != null && hoverTooltip == null) {
            String bName = g.getDioramaBlockName(hoveredBlock[0], hoveredBlock[1], hoveredBlock[2]);
            hoverTooltip = "Block: " + (bName.isEmpty() ? "Terrain" : bName) + " (" + hoveredBlock[0] + ", " + hoveredBlock[1] + ", " + hoveredBlock[2] + ")  RClick=WP";
        }

        drawOrHandleTopBar(g, d, sw, sh, mx, my, false, null, accent, accentFg, render3d, hoveredBlock);
        if (wpPopupOpen) drawOrHandleQuickWpBar(g, d, sw, mx, my, false, accent, accentFg);
        if (selectedWpId != null) drawOrHandleSelectedWpBar(g, sw, mx, my, false, accent, accentFg);
        if (seedPopupOpen) drawOrHandleSeedBar(g, d, sw, mx, my, false, accent, accentFg);
        if (gotoPopupOpen) drawOrHandleGotoBar(g, sw, mx, my, false, accent, accentFg);
        if (bgSlotPopupOpen) drawOrHandleBgSlotModal(g, d, sw, sh, mx, my, false, accent, accentFg);

        long altUp = Math.round(smoothCamDist * Math.sin(Math.toRadians(effPitch)));
        String hint = render3d
            ? String.format("DIORAMA 3D (%.0f\u00b0 | %dm up) | LDrag/WASD=Grab Pan | RDrag/QE=Orbit | MidDrag/\u2191\u2193=Tilt | Scroll=Zoom", Double.valueOf(smoothCamPitch), Long.valueOf(altUp))
            : ("Drag=Pan | Scroll=Zoom in for 3D Diorama (" + String.format("%.2fx", Double.valueOf(1.0 / blocksPerPx)) + ") | LClick Struct=Looted | RClick=Quick WP");
        int hw = g.textWidth(hint) + 16;
        g.drawGlassCard(8, sh - 24, Math.min(sw - 168, hw), 18, 6, 0xD009090B, ClientState.UI_BORDER);
        g.text(trimText(g, hint, Math.min(sw - 182, hw - 16)), 16, sh - 19, ClientState.UI_TEXT_MUTED, false);

        int sby = sh - 24;
        if (!render3d) {
            int scaleMeters = pickNiceScaleMeters(blocksPerPx);
            int scalePx = Math.max(24, (int) Math.round(scaleMeters / blocksPerPx));
            String scaleTxt = scaleMeters + "m";
            int sbx = sw - scalePx - 96;
            g.drawGlassCard(sbx - 8, sby, scalePx + 16, 18, 6, 0xD009090B, ClientState.UI_BORDER);
            g.fill(sbx, sby + 12, sbx + scalePx, sby + 14, accent);
            g.fill(sbx, sby + 9, sbx + 1, sby + 14, accent);
            g.fill(sbx + scalePx - 1, sby + 9, sbx + scalePx, sby + 14, accent);
            g.text(scaleTxt, sbx + (scalePx - g.textWidth(scaleTxt)) / 2, sby + 3, ClientState.UI_TEXT, false);
        } else {
            String camBadge = String.format("%.0f\u00b0 | %dm up", Double.valueOf(camPitch), Long.valueOf(Math.round(camDist * Math.sin(Math.toRadians(camPitch)))));
            int cbw = g.textWidth(camBadge) + 14;
            g.drawGlassCard(sw - cbw - 88, sby, cbw, 18, 6, 0xD009090B, accent);
            g.text(camBadge, sw - cbw - 81, sby + 5, ClientState.UI_TEXT, false);
        }

        boolean showGooey = SharedAnimationEngine.isMenuMode("gooey");
        int zShift = showGooey ? 32 : 0;
        btn(g, sw - 48 - zShift, sby, 18, 18, "+", 0xFF161622, ClientState.UI_TEXT, mx, my, false);
        btn(g, sw - 26 - zShift, sby, 18, 18, "-", 0xFF161622, ClientState.UI_TEXT, mx, my, false);

        if (showGooey) {
            mapGooeyFab.renderOrClick(g, sw - 22, sh - 18, 12, 10, true, mx, my, false, accent, accentFg);
        }

        if (SharedChatFeatures.isShareModalOpen()) SharedChatFeatures.renderShareModal(g, d, sw, sh, mx, my);
        else if (cmdPalette.isOpen()) cmdPalette.render(g, sw, sh, mx, my, cmdHost(null));
        else if (hoverTooltip != null) {
            int tw = g.textWidth(hoverTooltip) + 14;
            int tx = Math.max(8, Math.min(sw - tw - 8, mx + 12));
            int ty = Math.max(36, Math.min(sh - 28, my - 12));
            g.drawGlassCard(tx, ty, tw, 16, 6, 0xF0121219, accent);
            g.text(hoverTooltip, tx + 7, ty + 4, ClientState.UI_TEXT, false);
        }
    }

    private int[] projectWorldPoint(UiBridge.UiDraw g, double wx, double wy, double wz, int sw, int sh, boolean render3d, double effPitch, double effDist) {
        if (!render3d) {
            return new int[]{
                (int) Math.round(sw * 0.5 + (wx - smoothCx) / smoothBpp),
                (int) Math.round(sh * 0.5 + (wz - smoothCz) / smoothBpp)
            };
        }
        double yr = Math.toRadians(smoothCamYaw), pr = Math.toRadians(effPitch);
        double fx = Math.sin(yr) * Math.cos(pr), fy = -Math.sin(pr), fz = -Math.cos(yr) * Math.cos(pr);
        double rx = Math.cos(yr), rz = Math.sin(yr);
        double ux = Math.sin(yr) * Math.sin(pr), uy = Math.cos(pr), uz = -Math.cos(yr) * Math.sin(pr);

        double cx = smoothCx - fx * effDist;
        double cy = smoothTargetY - fy * effDist;
        double cz = smoothCz - fz * effDist;

        double dx = wx - cx, dy = wy - cy, dz = wz - cz;
        double camFwd = dx * fx + dy * fy + dz * fz;
        if (camFwd <= 0.5) return null;
        double camRight = dx * rx + dz * rz;
        double camUp = dx * ux + dy * uy + dz * uz;
        double tanHalf = Math.tan(Math.toRadians(DIORAMA_FOV) * 0.5);
        double halfH = sh * 0.5;
        int sx = (int) Math.round(sw * 0.5 + (camRight / (camFwd * tanHalf)) * halfH);
        int sy = (int) Math.round(sh * 0.5 - (camUp / (camFwd * tanHalf)) * halfH);
        return new int[]{sx, sy};
    }

    private double shortestAngleDiff(double from, double to) {
        return ((to - from) % 360.0 + 540.0) % 360.0 - 180.0;
    }

    private String trimText(UiBridge.UiDraw g, String s, int maxW) {
        if (s == null || g.textWidth(s) <= maxW) return s == null ? "" : s;
        String t = s;
        while (t.length() > 3 && g.textWidth(t + "..") > maxW) t = t.substring(0, t.length() - 1);
        return t + "..";
    }

    private int pickNiceScaleMeters(double bpp) {
        int[] steps = {16, 32, 64, 128, 256, 512, 1024};
        for (int i = 0; i < steps.length; i++) if (steps[i] / bpp >= 46.0) return steps[i];
        return 1024;
    }

    public boolean mouseClicked(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, double mx, double my, int btn, Actions actions) {
        if (cmdPalette.isOpen()) return cmdPalette.mouseClicked(g, sw, sh, mx, my, cmdHost(actions));
        if (SharedChatFeatures.isShareModalOpen()) {
            return SharedChatFeatures.mouseClickedShareModal(g, d, sw, sh, mx, my, btn);
        }
        this.lastSw = Math.max(1, sw);
        this.lastSh = Math.max(1, sh);
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        boolean showGooey = SharedAnimationEngine.isMenuMode("gooey");
        if (btn == 0 && showGooey) {
            String fabPick = mapGooeyFab.renderOrClick(g, sw - 22, sh - 18, 12, 10, true, (int) mx, (int) my, true, accent, accentFg);
            if (fabPick != null) {
                if ("gm_wp".equals(fabPick)) {
                    wpPopupOpen = !wpPopupOpen; seedPopupOpen = false; gotoPopupOpen = false;
                    if (wpPopupOpen) popupMorph.openFrom(sw - 40, sh - 40, 24, 24, 12); else popupMorph.close();
                } else if ("gm_goto".equals(fabPick)) {
                    gotoPopupOpen = !gotoPopupOpen; wpPopupOpen = false; seedPopupOpen = false;
                    if (gotoPopupOpen) popupMorph.openFrom(sw - 40, sh - 40, 24, 24, 12); else popupMorph.close();
                } else if ("gm_seed".equals(fabPick)) {
                    seedPopupOpen = !seedPopupOpen; wpPopupOpen = false; gotoPopupOpen = false;
                    if (seedPopupOpen) { seedInputBuf = ClientConfig.get().getWorldSeed(d.worldKey()); popupMorph.openFrom(sw - 40, sh - 40, 24, 24, 12); }
                    else popupMorph.close();
                } else if ("gm_3d".equals(fabPick)) {
                    dioramaPolicy = (dioramaPolicy + 1) % 3;
                    if (dioramaPolicy == 1) { camPitch = DIORAMA_DEFAULT_PITCH; camDist = DIORAMA_DEFAULT_DIST; }
                } else if ("gm_cmd".equals(fabPick)) {
                    cmdPalette.toggle();
                }
                return true;
            }
        }

        boolean render3d = g.supports3dDiorama() && dioramaBlend > 0.03F;
        double effPitch = 89.5 - (89.5 - smoothCamPitch) * dioramaBlend;
        int[] hoveredBlock = render3d ? g.pickDioramaBlock(sw, sh, (int) mx, (int) my, smoothCx, smoothTargetY, smoothCz, smoothCamYaw, effPitch, smoothCamDist, DIORAMA_FOV) : null;

        if (btn == 0 && drawOrHandleTopBar(g, d, sw, sh, (int) mx, (int) my, true, actions, accent, accentFg, render3d, hoveredBlock)) {
            return true;
        }
        int sby = sh - 24;
        int zShift = showGooey ? 32 : 0;
        if (btn == 0 && btn(g, sw - 48 - zShift, sby, 18, 18, "+", 0, 0, (int) mx, (int) my, true)) { mouseScrolled(g, 1.0); return true; }
        if (btn == 0 && btn(g, sw - 26 - zShift, sby, 18, 18, "-", 0, 0, (int) mx, (int) my, true)) { mouseScrolled(g, -1.0); return true; }
        if (btn == 0 && wpPopupOpen && drawOrHandleQuickWpBar(g, d, sw, (int) mx, (int) my, true, accent, accentFg)) {
            return true;
        }
        if (btn == 0 && seedPopupOpen && drawOrHandleSeedBar(g, d, sw, (int) mx, (int) my, true, accent, accentFg)) { return true; }
        if (btn == 0 && gotoPopupOpen && drawOrHandleGotoBar(g, sw, (int) mx, (int) my, true, accent, accentFg)) { return true; }
        if (btn == 0 && bgSlotPopupOpen && drawOrHandleBgSlotModal(g, d, sw, sh, (int) mx, (int) my, true, accent, accentFg)) { return true; }
        if (btn == 0 && selectedWpId != null && drawOrHandleSelectedWpBar(g, sw, (int) mx, (int) my, true, accent, accentFg)) { return true; }

        ClientConfig cfg = ClientConfig.get();
        if (cfg.getBool("minimap_structures", true) && (btn == 0 || btn == 1)) {
            String wKey = d.worldKey();
            List<ClientState.StructurePin> structs = ClientState.getVisibleStructures(d.dimensionId(), wKey);
            for (int i = structs.size() - 1; i >= 0; i--) {
                ClientState.StructurePin sp = structs.get(i);
                int[] sc = projectWorldPoint(g, sp.x + 0.5, g.getSurfaceYAt(sp.x, sp.z, d.y()) + 2.0, sp.z + 0.5, sw, sh, render3d, effPitch, smoothCamDist);
                if (sc == null) continue;
                if (Math.abs(mx - sc[0]) <= 10 && Math.abs(my - sc[1]) <= 10) {
                    g.playClickSound();
                    if (btn == 0) {
                        cfg.toggleStructureLooted(ClientState.structureKey(sp, wKey));
                    } else if (d.hasWorld()) {
                        int wy = g.getSurfaceYAt(sp.x, sp.z, d.y());
                        cfg.addWaypointAt(sp.name, sp.x, wy, sp.z, d.dimensionId(), wKey);
                        if (!cfg.waypoints.isEmpty()) {
                            cfg.waypoints.get(cfg.waypoints.size() - 1).color = ClientState.toHexColor(SharedHudRenderer.structureColor(sp.type));
                            cfg.save();
                        }
                    }
                    return true;
                }
            }
        }

        if (showWaypoints && btn == 0) {
            boolean sync = cfg.getBool("wp_nether_sync", true);
            for (int i = cfg.waypoints.size() - 1; i >= 0; i--) {
                ClientConfig.Waypoint wp = cfg.waypoints.get(i);
                double[] pos = ClientState.resolveWaypointCoords(wp, d.dimensionId(), sync);
                if (pos == null) continue;
                int[] sc = projectWorldPoint(g, pos[0] + 0.5, pos[1] + 1.5, pos[2] + 0.5, sw, sh, render3d, effPitch, smoothCamDist);
                if (sc != null && Math.abs(mx - sc[0]) <= 10 && Math.abs(my - sc[1]) <= 10) {
                    g.playClickSound();
                    selectedWpId = wp.id;
                    return true;
                }
            }
        }
        selectedWpId = null;
        wpPopupOpen = false; gotoPopupOpen = false;
        seedPopupOpen = false;
        bgSlotPopupOpen = false;
        popupMorph.close();
        dragBtn = btn;
        dragMovedSignificant = false;
        dragStartMx = mx; dragStartMy = my;
        dragStartCx = centerX; dragStartCz = centerZ;
        dragStartYaw = camYaw; dragStartPitch = camPitch;
        inertiaVx = 0.0; inertiaVz = 0.0;
        lastDragNs = System.nanoTime();

        if (btn == 0 && (isDioramaActive(g) || dioramaBlend > 0.1F)) {
            grabPlaneY = hoveredBlock != null ? (hoveredBlock[1] + 0.5) : smoothTargetY;
            double[] off = cursorToGroundOffset(mx, my, sw, sh, smoothCamYaw, effPitch, smoothCamDist, smoothTargetY, grabPlaneY);
            grabAnchorX = centerX + off[0];
            grabAnchorZ = centerZ + off[1];
        }
        return true;
    }

    public boolean mouseDragged(UiBridge.UiDraw g, double mx, double my) {
        if (dragBtn < 0) return false;
        double dx = mx - dragStartMx, dy = my - dragStartMy;
        if (Math.hypot(dx, dy) > 4.0) dragMovedSignificant = true;

        if (dragBtn == 1) {
            if (isDioramaActive(g) || dioramaBlend > 0.1F) {
                camYaw = (dragStartYaw + dx * 0.45) % 360.0;
                return true;
            }
        } else if (dragBtn == 2) {
            if (isDioramaActive(g) || dioramaBlend > 0.1F) {
                camPitch = Math.max(10.0, Math.min(89.0, dragStartPitch + dy * 0.30));
                return true;
            }
        } else if (dragBtn == 0) {
            long nowNs = System.nanoTime();
            double dt = Math.max(0.004, Math.min(0.08, (nowNs - lastDragNs) / 1_000_000_000.0));
            lastDragNs = nowNs;
            double prevX = centerX, prevZ = centerZ;
            if (isDioramaActive(g) || dioramaBlend > 0.1F) {
                double effPitch = 89.5 - (89.5 - smoothCamPitch) * dioramaBlend;
                double[] off = cursorToGroundOffset(mx, my, lastSw, lastSh, smoothCamYaw, effPitch, smoothCamDist, smoothTargetY, grabPlaneY);
                centerX = grabAnchorX - off[0];
                centerZ = grabAnchorZ - off[1];
            } else {
                centerX = dragStartCx - dx * blocksPerPx;
                centerZ = dragStartCz - dy * blocksPerPx;
            }
            double ivx = Math.max(-400.0, Math.min(400.0, (centerX - prevX) / dt));
            double ivz = Math.max(-400.0, Math.min(400.0, (centerZ - prevZ) / dt));
            inertiaVx = inertiaVx * 0.45 + ivx * 0.55;
            inertiaVz = inertiaVz * 0.45 + ivz * 0.55;
            return true;
        }
        return false;
    }

    public boolean mouseReleased(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, double mx, double my, int btn) {
        if (dragBtn >= 0) {
            boolean wasRightClick = (dragBtn == 1 && !dragMovedSignificant);
            if (dragBtn == 0 && (System.nanoTime() - lastDragNs) > 90_000_000L) {
                inertiaVx = 0.0; inertiaVz = 0.0;
            }
            dragBtn = -1;
            if (wasRightClick && d.hasWorld()) {
                g.playClickSound();
                ClientConfig cfg = ClientConfig.get();
                boolean render3d = g.supports3dDiorama() && dioramaBlend > 0.03F;
                int wx, wy, wz;
                if (render3d) {
                    double effPitch = 89.5 - (89.5 - smoothCamPitch) * dioramaBlend;
                    int[] hit = g.pickDioramaBlock(sw, sh, (int) mx, (int) my, smoothCx, smoothTargetY, smoothCz, smoothCamYaw, effPitch, smoothCamDist, DIORAMA_FOV);
                    if (hit != null) { wx = hit[0]; wy = hit[1] + 1; wz = hit[2]; }
                    else { wx = (int) Math.round(centerX); wy = g.getSurfaceYAt(wx, (int) Math.round(centerZ), d.y()); wz = (int) Math.round(centerZ); }
                } else {
                    wx = (int) Math.round(centerX + (mx - sw * 0.5) * blocksPerPx);
                    wz = (int) Math.round(centerZ + (my - sh * 0.5) * blocksPerPx);
                    wy = g.getSurfaceYAt(wx, wz, d.y());
                }
                cfg.addWaypointAt("Map WP #" + (cfg.waypoints.size() + 1), wx, wy, wz, d.dimensionId(), d.worldKey());
            }
            return true;
        }
        return false;
    }

    public boolean mouseScrolled(double scrollY) { return mouseScrolled(null, scrollY); }

    public boolean mouseScrolled(UiBridge.UiDraw g, double scrollY) {
        if (cmdPalette.isOpen()) return cmdPalette.mouseScrolled(scrollY);
        if (SharedChatFeatures.isShareModalOpen()) return SharedChatFeatures.mouseScrolledShareModal(scrollY);
        if (scrollY == 0) return false;
        boolean can3d = g != null && g.supports3dDiorama();
        if (can3d && dioramaPolicy != 2 && (blocksPerPx <= DIORAMA_ENTER_BPP || dioramaPolicy == 1)) {
            if (scrollY > 0) {
                camDist = Math.max(8.0, camDist * 0.85);
            } else {
                double nextDist = camDist * 1.18;
                if (dioramaPolicy == 0 && nextDist > DIORAMA_MAX_AUTO_DIST) {
                    blocksPerPx = DIORAMA_ENTER_BPP * 1.15;
                    camDist = DIORAMA_DEFAULT_DIST;
                } else {
                    camDist = Math.min(dioramaPolicy == 0 ? DIORAMA_MAX_AUTO_DIST : DIORAMA_MAX_MANUAL_DIST, nextDist);
                }
            }
            return true;
        }
        double factor = scrollY > 0 ? 0.80 : 1.24;
        double nextBpp = Math.max(0.20, Math.min(32.0, blocksPerPx * factor));
        if (can3d && dioramaPolicy == 0 && blocksPerPx > DIORAMA_ENTER_BPP && nextBpp <= DIORAMA_ENTER_BPP) {
            blocksPerPx = DIORAMA_ENTER_BPP;
            camDist = DIORAMA_DEFAULT_DIST;
            camPitch = DIORAMA_DEFAULT_PITCH;
            return true;
        }
        blocksPerPx = nextBpp;
        return true;
    }

    public boolean keyPressedCode(int keyCode) { return keyPressedCode(keyCode, false, null, null); }
    public boolean keyPressedCode(int keyCode, boolean ctrlDown, UiBridge.UiDraw g, Actions actions) {
        if ((ctrlDown && keyCode == 75) || cmdPalette.isOpen()) {
            return cmdPalette.keyPressed(keyCode, ctrlDown, g, cmdHost(actions));
        }
        if (wpPopupOpen || seedPopupOpen || gotoPopupOpen) return false;
        double panStep = Math.max(2.0, camDist * 0.14);
        double yr = Math.toRadians(camYaw);
        double fwdX = Math.sin(yr), fwdZ = -Math.cos(yr);
        double rightX = Math.cos(yr), rightZ = Math.sin(yr);
        if (keyCode == 87) { centerX += fwdX * panStep; centerZ += fwdZ * panStep; return true; }
        if (keyCode == 83) { centerX -= fwdX * panStep; centerZ -= fwdZ * panStep; return true; }
        if (keyCode == 68) { centerX += rightX * panStep; centerZ += rightZ * panStep; return true; }
        if (keyCode == 65) { centerX -= rightX * panStep; centerZ -= rightZ * panStep; return true; }
        if (keyCode == 81 || keyCode == 263) { camYaw = (camYaw - 10.0) % 360.0; return true; }
        if (keyCode == 69 || keyCode == 262) { camYaw = (camYaw + 10.0) % 360.0; return true; }
        if (keyCode == 265) { camPitch = Math.min(89.0, camPitch + 4.0); return true; }
        if (keyCode == 264) { camPitch = Math.max(10.0, camPitch - 4.0); return true; }
        return false;
    }

    public boolean keyPressed(boolean isBackspace, boolean isEscape, boolean isEnter, UiBridge.HudData d) {
        return keyPressed(isBackspace, isEscape, isEnter, d, null);
    }
    public boolean keyPressed(boolean isBackspace, boolean isEscape, boolean isEnter, UiBridge.HudData d, UiBridge.UiDraw g) {
        if (cmdPalette.isOpen()) return cmdPalette.keyPressed(isEscape ? 256 : (isBackspace ? 259 : (isEnter ? 257 : 0)), false, g, cmdHost(null));
        if (SharedChatFeatures.isShareModalOpen()) return SharedChatFeatures.keyPressedShareModal(isBackspace, isEscape, isEnter, g);
        if (gotoPopupOpen) {
            if (isEscape) { gotoPopupOpen = false; popupMorph.close(); return true; }
            if (isBackspace && gotoInputBuf.length() > 0) { gotoInputBuf = gotoInputBuf.substring(0, gotoInputBuf.length() - 1); return true; }
            if (isEnter) { applyGotoCoords(); return true; }
            return true;
        }
        if (seedPopupOpen) {
            if (isEscape) { seedPopupOpen = false; popupMorph.close(); return true; }
            if (isBackspace && seedInputBuf.length() > 0) { seedInputBuf = seedInputBuf.substring(0, seedInputBuf.length() - 1); return true; }
            if (isEnter) {
                ClientConfig.get().setWorldSeed(d.worldKey(), seedInputBuf.trim());
                seedPopupOpen = false; popupMorph.close();
                return true;
            }
            return true;
        }
        if (!wpPopupOpen) return false;
        if (isEscape) { wpPopupOpen = false; popupMorph.close(); return true; }
        if (isBackspace && quickWpName.length() > 0) { quickWpName = quickWpName.substring(0, quickWpName.length() - 1); return true; }
        if (isEnter && d.hasWorld()) {
            ClientConfig.get().addWaypointAt(quickWpName.trim(), d.x(), d.y(), d.z(), d.dimensionId(), d.worldKey());
            quickWpName = ""; wpPopupOpen = false; popupMorph.close(); return true;
        }
        return true;
    }

    public boolean charTyped(char ch) {
        if (cmdPalette.isOpen()) return cmdPalette.charTyped(ch);
        if (SharedChatFeatures.isShareModalOpen()) return SharedChatFeatures.charTypedShareModal(ch);
        if (gotoPopupOpen) { if (((ch >= '0' && ch <= '9') || ch == '-' || ch == ' ' || ch == ',') && gotoInputBuf.length() < 28) gotoInputBuf += ch; return true; }
        if (seedPopupOpen) {
            if (ch >= 32 && ch != 127 && seedInputBuf.length() < 32) seedInputBuf += ch;
            return true;
        }
        if (!wpPopupOpen) return false;
        if (ch >= 32 && ch != 127 && quickWpName.length() < 24) quickWpName += ch;
        return true;
    }

    private void applyGotoCoords() {
        String[] parts = gotoInputBuf.trim().replace(',', ' ').split("\\s+");
        if (parts.length >= 2) {
            try {
                centerX = Double.parseDouble(parts[0]);
                centerZ = Double.parseDouble(parts.length >= 3 ? parts[2] : parts[1]);
                inertiaVx = 0.0; inertiaVz = 0.0;
                gotoPopupOpen = false; popupMorph.close();
            } catch (Exception ignored) {}
        }
    }

    private boolean drawOrHandleGotoBar(UiBridge.UiDraw g, int sw, int mx, int my, boolean click, int accent, int accentFg) {
        int pw = Math.min(340, sw - 20), px = (sw - pw) / 2, py = 36, ph = 38;
        int[] mr = popupMorph.isVisible() ? popupMorph.interpolateRect(px, py, pw, ph, 8) : new int[]{px, py, pw, ph, 8};
        if (click && (mx < px || mx > px + pw || my < py || my > py + ph)) return false;
        if (!click) {
            g.drawGlassCard(mr[0], mr[1], mr[2], mr[3], mr[4], 0xEC101018, accent);
            if (popupMorph.contentAlpha() < 0.25F) return false;
            g.enableScissor(mr[0], mr[1], mr[0] + mr[2], mr[1] + mr[3]);
        }
        int inW = pw - 104;
        if (!click) {
            g.drawGlassCard(px + 8, py + 9, inW, 20, 5, ClientState.UI_INPUT, accent);
            String shown = gotoInputBuf.isEmpty() ? "Enter X Z (e.g. 0 0)..." : (gotoInputBuf + "_");
            g.text(shown, px + 14, py + 15, gotoInputBuf.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
        }
        if (btn(g, px + 12 + inW, py + 9, 40, 20, "0,0", 0xFF1E1E28, ClientState.UI_TEXT, mx, my, click)) {
            centerX = 0.0; centerZ = 0.0; inertiaVx = 0.0; inertiaVz = 0.0; gotoPopupOpen = false; popupMorph.close(); if (!click) g.disableScissor(); return true;
        }
        if (btn(g, px + 56 + inW, py + 9, 40, 20, "Go", accent, accentFg, mx, my, click)) {
            applyGotoCoords(); if (!click) g.disableScissor(); return true;
        }
        if (!click) g.disableScissor();
        return true;
    }

    private boolean drawOrHandleSelectedWpBar(UiBridge.UiDraw g, int sw, int mx, int my, boolean click, int accent, int accentFg) {
        ClientConfig cfg = ClientConfig.get();
        ClientConfig.Waypoint wp = null;
        for (int i = 0; i < cfg.waypoints.size(); i++) if (selectedWpId.equals(cfg.waypoints.get(i).id)) { wp = cfg.waypoints.get(i); break; }
        if (wp == null) { selectedWpId = null; return false; }
        int pw = Math.min(430, sw - 20), px = (sw - pw) / 2, py = 36, ph = 30;
        if (click && (mx < px || mx > px + pw || my < py || my > py + ph)) return false;
        int col = ClientState.parseHexColor(wp.color, accent);
        if (!click) {
            g.drawGlassCard(px, py, pw, ph, 7, 0xEE10121A, col);
            g.drawCircleFilled(px + 14, py + 15, 4, col);
            g.text(trimText(g, wp.name + " (" + wp.x + "," + wp.y + "," + wp.z + ")", pw - 196), px + 24, py + 11, ClientState.UI_TEXT, false);
        }
        int rx = px + pw - 8;
        if (btn(g, rx - 30, py + 6, 30, 18, "Del", 0xFF3B1A1E, 0xFFFFFFFF, mx, my, click)) { cfg.removeWaypoint(wp.id); selectedWpId = null; return true; }
        rx -= 34;
        if (btn(g, rx - 38, py + 6, 38, 18, "Color", 0xFF1E2232, ClientState.UI_TEXT, mx, my, click)) { cfg.cycleWaypointColor(wp); return true; }
        rx -= 42;
        if (btn(g, rx - 46, py + 6, 46, 18, "Share", accent, accentFg, mx, my, click)) { SharedChatFeatures.openShareModal(wp); return true; }
        rx -= 50;
        if (btn(g, rx - 42, py + 6, 42, 18, wp.enabled ? "Hide" : "Show", 0xFF1E2232, ClientState.UI_TEXT_MUTED, mx, my, click)) { wp.enabled = !wp.enabled; cfg.save(); return true; }
        rx -= 46;
        if (btn(g, rx - 28, py + 6, 28, 18, "TP", 0xFF182A24, 0xFF6EE7B7, mx, my, click)) { g.sendChatMessage("/tp @s " + wp.x + " " + wp.y + " " + wp.z); return true; }
        return true;
    }

    private boolean drawOrHandleBgSlotModal(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, int mx, int my, boolean click, int accent, int accentFg) {
        int pw = Math.min(430, sw - 24), ph = 204, px = (sw - pw) / 2, py = (sh - ph) / 2;
        if (click && (mx < px || mx > px + pw || my < py || my > py + ph)) { bgSlotPopupOpen = false; return true; }
        if (!click) {
            g.drawSoftShadow(px, py, pw, ph, 10);
            g.drawGlassCard(px, py, pw, ph, 10, 0xF20D0F18, accent);
            g.text("Custom Title Backgrounds (5/5 Slots Full)", px + 14, py + 12, ClientState.UI_TEXT, false);
            g.text("Pick a slot to replace with your current 3D Diorama location", px + 14, py + 24, ClientState.UI_TEXT_MUTED, false);
        }
        if (btn(g, px + pw - 24, py + 8, 16, 16, "x", 0xFF3B1A1E, 0xFFFFFFFF, mx, my, click)) { bgSlotPopupOpen = false; return true; }

        String[] slots = g.getCustomBgSlots();
        int ry = py + 42;
        for (int i = 0; i < 5; i++) {
            String info = (slots != null && i < slots.length && slots[i] != null && !slots[i].isEmpty()) ? slots[i] : "Empty Slot";
            if (!click) {
                g.drawGlassCard(px + 12, ry, pw - 24, 26, 5, 0xFF151824, ClientState.UI_BORDER);
                g.text((i + 1) + ". " + trimText(g, info, pw - 190), px + 20, ry + 9, ClientState.UI_TEXT, false);
            }
            if (btn(g, px + pw - 156, ry + 4, 48, 18, "Use", 0xFF1C2333, ClientState.UI_TEXT, mx, my, click)) {
                ClientConfig.get().setOption("title_bg_style", "custom_bg_" + (i + 1));
                bgSlotPopupOpen = false; return true;
            }
            if (btn(g, px + pw - 104, ry + 4, 58, 18, "Replace", accent, accentFg, mx, my, click)) {
                double ePitch = 89.5 - (89.5 - smoothCamPitch) * dioramaBlend;
                String autoName = d.dimensionId().replace("minecraft:", "") + " (" + (int) Math.round(smoothCx) + ", " + (int) Math.round(smoothCz) + ")";
                g.saveDioramaAsTitleBg(i, autoName, smoothCx, smoothTargetY, smoothCz, smoothCamYaw, ePitch, smoothCamDist, lightMode);
                bgSavedFlashText = "BG #" + (i + 1) + "!";
                bgSavedFlashUntilMs = System.currentTimeMillis() + 2200L;
                bgSlotPopupOpen = false; return true;
            }
            if (btn(g, px + pw - 42, ry + 4, 24, 18, "Del", 0xFF3B1A1E, 0xFFFFFFFF, mx, my, click)) {
                g.deleteCustomBgSlot(i); return true;
            }
            ry += 30;
        }
        return true;
    }

    private boolean drawOrHandleSeedBar(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int mx, int my, boolean click, int accent, int accentFg) {
        int pw = Math.min(440, sw - 20), px = (sw - pw) / 2, py = 36, ph = 38;
        int[] mr = popupMorph.isVisible() ? popupMorph.interpolateRect(px, py, pw, ph, 8) : new int[]{px, py, pw, ph, 8};
        if (click && (mx < px || mx > px + pw || my < py || my > py + ph)) return false;
        if (!click) {
            g.drawGlassCard(mr[0], mr[1], mr[2], mr[3], mr[4], 0xEC101018, accent);
            if (popupMorph.contentAlpha() < 0.25F) return false;
            g.enableScissor(mr[0], mr[1], mr[0] + mr[2], mr[1] + mr[3]);
        }

        int inW = pw - 166;
        if (!click) {
            g.drawGlassCard(px + 8, py + 9, inW, 20, 5, ClientState.UI_INPUT, accent);
            String shown = seedInputBuf.isEmpty() ? "Type multiplayer seed (numeric or text)..." : (seedInputBuf + "_");
            g.text(shown, px + 14, py + 15, seedInputBuf.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
        }
        if (btn(g, px + 12 + inW, py + 9, 44, 20, "Paste", 0xFF1E1E28, ClientState.UI_TEXT, mx, my, click)) {
            String clip = g.clipboardText();
            if (clip != null) seedInputBuf = clip.trim();
            if (!click) g.disableScissor();
            return true;
        }
        if (btn(g, px + 60 + inW, py + 9, 48, 20, "Apply", accent, accentFg, mx, my, click)) {
            ClientConfig.get().setWorldSeed(d.worldKey(), seedInputBuf.trim());
            seedPopupOpen = false; popupMorph.close();
            if (!click) g.disableScissor();
            return true;
        }
        if (btn(g, px + 112 + inW, py + 9, 46, 20, "Clear", 0xFF3B1A1E, 0xFFFFFFFF, mx, my, click)) {
            seedInputBuf = "";
            ClientConfig.get().setWorldSeed(d.worldKey(), "");
            seedPopupOpen = false; popupMorph.close();
            if (!click) g.disableScissor();
            return true;
        }
        if (!click) g.disableScissor();
        return true;
    }

    private boolean drawOrHandleQuickWpBar(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int mx, int my, boolean click, int accent, int accentFg) {
        int pw = Math.min(430, sw - 20), px = (sw - pw) / 2, py = 36, ph = 46;
        int[] mr = popupMorph.isVisible() ? popupMorph.interpolateRect(px, py, pw, ph, 8) : new int[]{px, py, pw, ph, 8};
        if (click && (mx < px || mx > px + pw || my < py || my > py + ph)) return false;
        if (!click) {
            g.drawGlassCard(mr[0], mr[1], mr[2], mr[3], mr[4], 0xEC101018, accent);
            if (popupMorph.contentAlpha() < 0.25F) return false;
            g.enableScissor(mr[0], mr[1], mr[0] + mr[2], mr[1] + mr[3]);
        }

        int inW = pw - 166;
        if (!click) {
            g.drawGlassCard(px + 8, py + 6, inW, 18, 5, ClientState.UI_INPUT, accent);
            g.text(quickWpName.isEmpty() ? "Type quick waypoint name..." : (quickWpName + "_"), px + 14, py + 11, quickWpName.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
        }
        if (btn(g, px + 12 + inW, py + 6, 70, 18, "At Player", accent, accentFg, mx, my, click)) {
            if (d.hasWorld()) {
                ClientConfig.get().addWaypointAt(quickWpName.trim(), d.x(), d.y(), d.z(), d.dimensionId(), d.worldKey());
                quickWpName = ""; wpPopupOpen = false; popupMorph.close();
            }
            if (!click) g.disableScissor();
            return true;
        }
        if (btn(g, px + 86 + inW, py + 6, 72, 18, "At Center", 0xFF1E1E28, ClientState.UI_TEXT, mx, my, click)) {
            if (d.hasWorld()) {
                int wx = (int) Math.round(centerX), wz = (int) Math.round(centerZ);
                int wy = g.getSurfaceYAt(wx, wz, d.y());
                ClientConfig.get().addWaypointAt(quickWpName.trim(), wx, wy, wz, d.dimensionId(), d.worldKey());
                quickWpName = ""; wpPopupOpen = false; popupMorph.close();
            }
            if (!click) g.disableScissor();
            return true;
        }
        int cx0 = px + 8;
        for (int i = 0; i < QUICK_WP_PRESETS.length; i++) {
            String pre = QUICK_WP_PRESETS[i]; int bw = g.textWidth(pre) + 12;
            if (btn(g, cx0, py + 27, bw, 14, pre, 0xFF181822, ClientState.UI_TEXT_MUTED, mx, my, click)) { quickWpName = pre; if (!click) g.disableScissor(); return true; }
            cx0 += bw + 4;
        }
        if (!click) g.disableScissor();
        return true;
    }

    private boolean drawOrHandleTopBar(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, int mx, int my, boolean click, Actions actions, int accent, int accentFg, boolean render3d, int[] hoveredBlock) {
        int barW = Math.min(835, sw - 12), bx = (sw - barW) / 2, by = 8, bh = 24;
        if (click && (mx < bx || mx > bx + barW || my < by || my > by + bh)) return false;

        boolean tilt = !click && topBarSeesaw.push(g, bx + barW * 0.5F, by + bh * 0.5F);
        try {
            ClientConfig cfg = ClientConfig.get();
            int curWx = (render3d && hoveredBlock != null) ? hoveredBlock[0] : (int) Math.round(centerX + (mx - sw * 0.5) * blocksPerPx);
            int curWz = (render3d && hoveredBlock != null) ? hoveredBlock[2] : (int) Math.round(centerZ + (my - sh * 0.5) * blocksPerPx);
            String coordStr = (render3d && hoveredBlock != null) ? ("X:" + curWx + " Y:" + hoveredBlock[1] + " Z:" + curWz) : ("X:" + curWx + " Z:" + curWz);

            int btnsWidth = g.supports3dDiorama() ? (render3d ? (cutawayEnabled ? 748 : 708) : 538) : 494;
            if (!click) {
                g.drawGlassCard(bx, by, barW, bh, 8, 0xDC09090B, ClientState.UI_BORDER);
                String info = (render3d ? "3D " : "MAP ") + coordStr + " [" + ClientState.getActiveSeedMode() + "]";
                int maxInfoW = Math.max(40, barW - btnsWidth);
                while (info.length() > 6 && g.textWidth(info) > maxInfoW) info = info.substring(0, info.length() - 1);
                g.text(info, bx + 9, by + 8, ClientState.UI_TEXT_MUTED, false);
            }

            int rx = bx + barW - 6, y0 = by + 4;
            if (btn(g, rx - 34, y0, 34, 16, "Close", 0xFF3B1A1E, 0xFFFFFFFF, mx, my, click)) { topBarSeesaw.tap(mx, bx + barW * 0.5F, barW * 0.5F); if (actions != null) actions.closeMap(); return true; }
            rx -= 37;
            if (btn(g, rx - 26, y0, 26, 16, "Cfg", 0xFF1E1E28, ClientState.UI_TEXT, mx, my, click)) { topBarSeesaw.tap(mx, bx + barW * 0.5F, barW * 0.5F); if (actions != null) actions.openMinimapSettings(); return true; }
            rx -= 29;
            if (btn(g, rx - 42, y0, 42, 16, "Center", accent, accentFg, mx, my, click)) {
                topBarSeesaw.tap(mx, bx + barW * 0.5F, barW * 0.5F);
                if (d.hasWorld()) {
                    centerX = d.posX(); centerZ = d.posZ();
                    inertiaVx = 0.0; inertiaVz = 0.0;
                    camPitch = DIORAMA_DEFAULT_PITCH;
                    camDist = DIORAMA_DEFAULT_DIST;
                    camYaw = (d.yaw() + 180.0) % 360.0;
                }
                return true;
            }
            rx -= 45;
            if (g.supports3dDiorama()) {
                String dLbl = dioramaPolicy == 1 ? "3D:ON" : (dioramaPolicy == 2 ? "2D" : "3D:Auto");
                if (btn(g, rx - 46, y0, 46, 16, dLbl, (render3d || dioramaPolicy == 1) ? accent : 0xFF1A1A24, (render3d || dioramaPolicy == 1) ? accentFg : ClientState.UI_TEXT_MUTED, mx, my, click)) {
                    topBarSeesaw.tap(mx, bx + barW * 0.5F, barW * 0.5F);
                    dioramaPolicy = (dioramaPolicy + 1) % 3;
                    if (dioramaPolicy == 1) {
                        camPitch = DIORAMA_DEFAULT_PITCH;
                        camDist = DIORAMA_DEFAULT_DIST;
                    }
                    return true;
                }
                rx -= 49;
                if (render3d) {
                    boolean flash = System.currentTimeMillis() < bgSavedFlashUntilMs;
                    String sbTxt = flash ? bgSavedFlashText : "Set BG";
                    if (btn(g, rx - 58, y0, 58, 16, sbTxt, flash ? 0xFF10B981 : (bgSlotPopupOpen ? accent : 0xFF1F2937), flash ? 0xFF042F2E : (bgSlotPopupOpen ? accentFg : ClientState.UI_TEXT), mx, my, click)) {
                        topBarSeesaw.tap(mx, bx + barW * 0.5F, barW * 0.5F);
                        double ePitch = 89.5 - (89.5 - smoothCamPitch) * dioramaBlend;
                        String autoName = d.dimensionId().replace("minecraft:", "") + " (" + (int) Math.round(smoothCx) + ", " + (int) Math.round(smoothCz) + ")";
                        int savedSlot = g.saveDioramaAsTitleBg(-1, autoName, smoothCx, smoothTargetY, smoothCz, smoothCamYaw, ePitch, smoothCamDist, lightMode);
                        if (savedSlot >= 0) {
                            bgSavedFlashText = "BG #" + (savedSlot + 1) + "!";
                            bgSavedFlashUntilMs = System.currentTimeMillis() + 2200L;
                        } else {
                            bgSlotPopupOpen = true; wpPopupOpen = false; seedPopupOpen = false;
                        }
                        return true;
                    }
                    rx -= 61;
                    if (cutawayEnabled) {
                        if (btn(g, rx - 18, y0, 18, 16, "+", 0xFF1C2333, ClientState.UI_TEXT, mx, my, click)) { cutawayY = Math.min(256, cutawayY + 4); return true; }
                        rx -= 20;
                        if (btn(g, rx - 18, y0, 18, 16, "-", 0xFF1C2333, ClientState.UI_TEXT, mx, my, click)) { cutawayY = Math.max(-64, cutawayY - 4); return true; }
                        rx -= 20;
                    }
                    String cutLbl = cutawayEnabled ? ("Y:" + cutawayY) : "Slice";
                    if (btn(g, rx - 42, y0, 42, 16, cutLbl, cutawayEnabled ? accent : 0xFF1C2333, cutawayEnabled ? accentFg : ClientState.UI_TEXT, mx, my, click)) {
                        cutawayEnabled = !cutawayEnabled;
                        if (cutawayEnabled && d.hasWorld()) cutawayY = d.y() + 8;
                        return true;
                    }
                    rx -= 45;
                    if (btn(g, rx - 48, y0, 48, 16, LIGHT_LABELS[lightMode], 0xFF1C2333, ClientState.UI_TEXT, mx, my, click)) {
                        lightMode = (lightMode + 1) % LIGHT_LABELS.length;
                        return true;
                    }
                    rx -= 51;
                }
            }
            if (btn(g, rx - 36, y0, 36, 16, "Seed", seedPopupOpen ? accent : 0xFF1E293B, seedPopupOpen ? accentFg : ClientState.UI_TEXT, mx, my, click)) {
                topBarSeesaw.tap(mx, bx + barW * 0.5F, barW * 0.5F);
                seedPopupOpen = !seedPopupOpen;
                if (seedPopupOpen) { wpPopupOpen = false; gotoPopupOpen = false; seedInputBuf = cfg.getWorldSeed(d.worldKey()); popupMorph.openFrom(rx - 36, y0, 36, 16, 5); }
                else popupMorph.close();
                return true;
            }
            rx -= 39;
            if (btn(g, rx - 34, y0, 34, 16, "+ WP", wpPopupOpen ? accent : 0xFF1E293B, wpPopupOpen ? accentFg : ClientState.UI_TEXT, mx, my, click)) {
                topBarSeesaw.tap(mx, bx + barW * 0.5F, barW * 0.5F);
                wpPopupOpen = !wpPopupOpen;
                if (wpPopupOpen) { seedPopupOpen = false; gotoPopupOpen = false; popupMorph.openFrom(rx - 34, y0, 34, 16, 5); }
                else popupMorph.close();
                return true;
            }
            rx -= 37;
            boolean slimeOn = cfg.getBool("minimap_slime", false);
            if (btn(g, rx - 44, y0, 44, 16, "Slm:" + (slimeOn ? "ON" : "OFF"), slimeOn ? 0xFF163B25 : 0xFF1A1A24, slimeOn ? 0xFF4ADE80 : ClientState.UI_TEXT_DIM, mx, my, click)) { cfg.setOption("minimap_slime", Boolean.valueOf(!slimeOn)); return true; }
            rx -= 47;
            boolean gridOn = cfg.getBool("worldmap_chunk_grid", false);
            if (btn(g, rx - 46, y0, 46, 16, "Grid:" + (gridOn ? "ON" : "OFF"), gridOn ? ClientState.withAlpha(accent, 45) : 0xFF1A1A24, gridOn ? ClientState.UI_TEXT : ClientState.UI_TEXT_DIM, mx, my, click)) { cfg.setOption("worldmap_chunk_grid", Boolean.valueOf(!gridOn)); return true; }
            rx -= 49;
            boolean hideLoot = cfg.getBool("minimap_hide_looted", false);
            if (btn(g, rx - 48, y0, 48, 16, hideLoot ? "Loot:Hid" : "Loot:Shw", hideLoot ? 0xFF2B181E : 0xFF1A1A24, ClientState.UI_TEXT_MUTED, mx, my, click)) { cfg.setOption("minimap_hide_looted", Boolean.valueOf(!hideLoot)); return true; }
            rx -= 51;
            boolean stOn = cfg.getBool("minimap_structures", true);
            if (btn(g, rx - 44, y0, 44, 16, "Str:" + (stOn ? "ON" : "OFF"), stOn ? 0xFF162C25 : 0xFF1A1A24, stOn ? 0xFF6EE7B7 : ClientState.UI_TEXT_DIM, mx, my, click)) { cfg.setOption("minimap_structures", Boolean.valueOf(!stOn)); return true; }
            rx -= 47;
            if (btn(g, rx - 40, y0, 40, 16, "WP:" + (showWaypoints ? "ON" : "OFF"), showWaypoints ? ClientState.withAlpha(accent, 45) : 0xFF1A1A24, ClientState.UI_TEXT, mx, my, click)) { showWaypoints = !showWaypoints; return true; }
            return false;
        } finally {
            topBarSeesaw.pop(g, tilt);
        }
    }

    private boolean btn(UiBridge.UiDraw g, int x, int y, int w, int h, String txt, int bg, int fg, int mx, int my, boolean click) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        if (!click) { g.drawGlassCard(x, y, w, h, 5, hov ? ClientState.brightenArgb(bg, 18) : bg, ClientState.UI_BORDER); g.text(txt, x + (w - g.textWidth(txt)) / 2, y + 4, fg, false); }
        if (hov && click) { g.playClickSound(); return true; }
        return false;
    }
}