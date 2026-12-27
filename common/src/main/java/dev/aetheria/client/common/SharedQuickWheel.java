package dev.aetheria.client.common;

public final class SharedQuickWheel {
    public interface Actions {
        void toggleFullbright();
        void addQuickWaypoint();
        void openWorldMap();
        void cycleProfile();
        void toggleLightOverlay();
        void toggleChunkBorders();
        void launchMeteor();
        void openMenu();
        void close();
    }

    private static final String[][] SLICES = {
        {"Fullbright", "fullbright", "Toggle max brightness"},
        {"+ Quick WP", "waypoints", "Drop waypoint at XYZ"},
        {"Worldmap", "minimap", "Open interactive 3D map"},
        {"Cycle Prof", "scoreboard", "Next HUD profile"},
        {"Light X", "light_level", "Mob spawn light overlay"},
        {"Chunks", "chunk_coords", "Toggle 3D chunk grid"},
        {"Meteor", "skybox", "Launch Sky Studio meteor"},
        {"Aetheria", "settings", "Open Aetheria Client menu"}
    };

    private int hoveredIdx = -1;
    private final long openedNs = System.nanoTime();
    private long lastNs = System.nanoTime();
    private final SharedAnimationEngine.HoverScaleHelper hoverScale = new SharedAnimationEngine.HoverScaleHelper();

    public void render(UiBridge.UiDraw g, int sw, int sh, int mx, int my) {
        long now = System.nanoTime();
        float dt = Math.min(0.05F, Math.max(0.001F, (now - lastNs) / 1_000_000_000.0F));
        lastNs = now;

        float openT = SharedAnimationEngine.animsEnabled() ? Math.min(1.0F, (now - openedNs) / 140_000_000.0F) : 1.0F;
        float ease = SharedAnimationEngine.easeOutCubic(openT);
        int cx = sw / 2, cy = sh / 2;
        int accent = ClientState.getAccentColor();

        double dx = mx - cx, dy = my - cy, dist = Math.hypot(dx, dy);
        if (dist >= 22.0) {
            double ang = (Math.toDegrees(Math.atan2(dy, dx)) + 360.0 + 90.0 + 22.5) % 360.0;
            hoveredIdx = Math.max(0, Math.min(7, (int) (ang / 45.0)));
        } else {
            hoveredIdx = -1;
        }

        g.fill(0, 0, sw, sh, ClientState.scaleAlpha(0x6605060B, ease));
        int ringR = Math.round(92.0F * (0.70F + 0.30F * ease));
        g.drawCircleFilled(cx, cy, ringR + 24, ClientState.scaleAlpha(0xAA090B12, ease));
        g.drawCircle(cx, cy, ringR + 24, 1, ClientState.scaleAlpha(ClientState.UI_BORDER, ease));

        for (int i = 0; i < 8; i++) {
            double aRad = Math.toRadians(i * 45.0 - 90.0);
            int sx = cx + (int) Math.round(Math.cos(aRad) * ringR);
            int sy = cy + (int) Math.round(Math.sin(aRad) * ringR);
            boolean sel = (i == hoveredIdx);
            float hSc = hoverScale.scaleFor("qw_" + i, sel, dt, 1.12F);
            int bw = 72, bh = 28;
            int bx = sx - bw / 2, by = sy - bh / 2;
            boolean p = SharedAnimationEngine.HoverScaleHelper.push(g, sx, sy, hSc);
            try {
                g.drawSoftShadow(bx, by, bw, bh, 7);
                g.drawGlassCard(bx, by, bw, bh, 7, sel ? ClientState.withAlpha(accent, 65) : 0xEB131622, sel ? accent : ClientState.UI_BORDER);
                g.drawModIcon(SLICES[i][1], bx + 6, by + 6, 0.9F, sel ? accent : ClientState.UI_TEXT_MUTED);
                g.text(SLICES[i][0], bx + 24, by + 10, sel ? 0xFFFFFFFF : ClientState.UI_TEXT, false);
            } finally {
                SharedAnimationEngine.HoverScaleHelper.pop(g, p);
            }
        }

        g.drawCircleFilled(cx, cy, 34, 0xEE0D0F18);
        g.drawCircle(cx, cy, 34, 1, hoveredIdx >= 0 ? accent : ClientState.UI_BORDER);
        String cTitle = hoveredIdx >= 0 ? SLICES[hoveredIdx][0] : "QUICK";
        String cSub = hoveredIdx >= 0 ? SLICES[hoveredIdx][2] : "Release to run";
        g.text(cTitle, cx - g.textWidth(cTitle) / 2, cy - 8, hoveredIdx >= 0 ? accent : ClientState.UI_TEXT, false);
        g.text(cSub, cx - g.textWidth(cSub) / 2, cy + 4, ClientState.UI_TEXT_DIM, false);
    }

    public void executeHovered(Actions actions) {
        if (actions == null) return;
        switch (hoveredIdx) {
            case 0 -> actions.toggleFullbright();
            case 1 -> actions.addQuickWaypoint();
            case 2 -> actions.openWorldMap();
            case 3 -> actions.cycleProfile();
            case 4 -> actions.toggleLightOverlay();
            case 5 -> actions.toggleChunkBorders();
            case 6 -> actions.launchMeteor();
            case 7 -> actions.openMenu();
            default -> actions.close();
        }
    }
}