package dev.aetheria.client.common;

public final class SharedQuickWheel {
    public interface Actions {
        void executeAction(String actionId);
        void close();
    }

    private static final String[][] ACTION_DEFS = {
        {"fullbright",    "Fullbright",   "fullbright",   "Toggle max brightness",     "util_fullbright"},
        {"quick_wp",      "+ Quick WP",   "waypoints",    "Drop waypoint at XYZ",      ""},
        {"worldmap",      "Worldmap",     "minimap",      "Open interactive 3D map",   ""},
        {"cycle_prof",    "Cycle Prof",   "scoreboard",   "Next HUD profile",          ""},
        {"light_overlay", "Light X",      "light_level",  "Mob spawn light overlay",   "vis_light_overlay"},
        {"chunk_borders", "Chunks",       "chunk_coords", "Toggle 3D chunk grid",      "vis_chunk_borders"},
        {"meteor",        "Meteor",       "skybox",       "Launch Sky Studio meteor",  ""},
        {"mod_menu",      "Aetheria",     "settings",     "Open Aetheria Client menu", ""},
        {"hud_editor",    "Edit HUD",     "hotbar",       "Drag & resize HUD modules", ""},
        {"waypoints",     "Waypoints",    "waypoints",    "Open Waypoints manager",    ""},
        {"skybox",        "Sky Studio",   "skybox",       "Open Sky Studio",           "sky_enabled"},
        {"clouds",        "3D Clouds",    "ambient_fx",   "Toggle 3D volumetric clouds","amb_clouds_enabled"},
        {"togglesprint",  "ToggleSprint", "togglesprint", "Toggle auto-sprint",        "pvp_togglesprint"},
        {"freelook",      "FreeLook",     "freelook",     "Toggle FreeLook feature",   "util_freelook"},
        {"hitboxes",      "Hitboxes",     "hitboxes",     "Toggle 3D entity hitboxes", "hb_enabled"},
        {"block_outline", "Block Box",    "block_outline","Toggle custom block outline","bo_enabled"},
        {"none",          "Empty",        "all",          "No action bound",           ""}
    };

    private static final String[] DEFAULT_SLOTS = {
        "fullbright", "quick_wp", "worldmap", "cycle_prof",
        "light_overlay", "chunk_borders", "meteor", "mod_menu"
    };

    private int hoveredIdx = -1;
    private final long openedNs = System.nanoTime();
    private long lastNs = System.nanoTime();
    private final SharedAnimationEngine.HoverScaleHelper hoverScale = new SharedAnimationEngine.HoverScaleHelper();

    private static String[] findActionDef(String id) {
        if (id != null) {
            for (int i = 0; i < ACTION_DEFS.length; i++) {
                if (ACTION_DEFS[i][0].equalsIgnoreCase(id)) return ACTION_DEFS[i];
            }
        }
        return ACTION_DEFS[ACTION_DEFS.length - 1];
    }

    private String slotActionId(int idx) {
        ClientConfig cfg = ClientConfig.get();
        String def = DEFAULT_SLOTS[idx % DEFAULT_SLOTS.length];
        return cfg.getString("wheel_slot_" + idx, def);
    }

    public void render(UiBridge.UiDraw g, int sw, int sh, int mx, int my) {
        long now = System.nanoTime();
        float dt = Math.min(0.05F, Math.max(0.001F, (now - lastNs) / 1_000_000_000.0F));
        lastNs = now;

        ClientConfig cfg = ClientConfig.get();
        float openT = SharedAnimationEngine.animsEnabled() ? Math.min(1.0F, (now - openedNs) / 150_000_000.0F) : 1.0F;
        float ease = SharedAnimationEngine.easeOutCubic(openT);
        int cx = sw / 2, cy = sh / 2;
        int accent = ClientState.getAccentColor();

        float wScale = (float) Math.max(0.70, Math.min(1.40, cfg.getDouble("wheel_scale", 1.0)));
        float baseR = (float) Math.max(70.0, Math.min(150.0, cfg.getDouble("wheel_radius", 106.0)));
        float dimAmt = (float) Math.max(0.0, Math.min(0.85, cfg.getDouble("wheel_dim", 0.45)));
        boolean showDots = cfg.getBool("wheel_show_toggles", true);
        boolean toggleMode = cfg.getBool("wheel_toggle_mode", false);

        double dx = (mx - cx) / wScale, dy = (my - cy) / wScale, dist = Math.hypot(dx, dy);
        if (dist >= 22.0) {
            double ang = (Math.toDegrees(Math.atan2(dy, dx)) + 360.0 + 90.0 + 22.5) % 360.0;
            hoveredIdx = Math.max(0, Math.min(7, (int) (ang / 45.0)));
        } else {
            hoveredIdx = -1;
        }

        int dimAlpha = Math.round(dimAmt * 255.0F * ease);
        if (dimAlpha > 0) g.fill(0, 0, sw, sh, (dimAlpha << 24) | 0x040509);

        g.pushTransform(cx * (1.0F - wScale), cy * (1.0F - wScale), wScale);
        try {
            int ringR = Math.round(baseR * (0.72F + 0.28F * ease));
            g.drawCircleFilled(cx, cy, ringR + 30, ClientState.scaleAlpha(0x9C090B12, ease));
            g.drawCircle(cx, cy, ringR + 30, 1, ClientState.scaleAlpha(ClientState.UI_BORDER, ease));
            g.drawCircle(cx, cy, Math.max(36, ringR - 36), 1, ClientState.scaleAlpha(0x28FFFFFF, ease));

            if (hoveredIdx >= 0) {
                double hRad = Math.toRadians(hoveredIdx * 45.0 - 90.0);
                int hx = cx + (int) Math.round(Math.cos(hRad) * Math.max(24, ringR - 14));
                int hy = cy + (int) Math.round(Math.sin(hRad) * Math.max(24, ringR - 14));
                g.drawLine(cx, cy, hx, hy, 2, ClientState.withAlpha(accent, 145));
            }

            for (int i = 0; i < 8; i++) {
                String[] def = findActionDef(slotActionId(i));
                double aRad = Math.toRadians(i * 45.0 - 90.0);
                int sx = cx + (int) Math.round(Math.cos(aRad) * ringR);
                int sy = cy + (int) Math.round(Math.sin(aRad) * ringR);
                boolean sel = (i == hoveredIdx);
                String optKey = def[4];
                boolean isEmpty = "none".equals(def[0]);
                boolean isOn = !optKey.isEmpty() && cfg.getBool(optKey, false);

                float hSc = hoverScale.scaleFor("qw_" + i, sel && !isEmpty, dt, 1.12F);
                int bw = 80, bh = 28;
                int bx = sx - bw / 2, by = sy - bh / 2;
                boolean p = SharedAnimationEngine.HoverScaleHelper.push(g, sx, sy, hSc);
                try {
                    g.drawSoftShadow(bx, by, bw, bh, 7);
                    int bg = sel ? ClientState.lerpColor(0xEE141824, accent, 0.28F) : (isOn ? 0xEE142126 : 0xEB121520);
                    int brd = sel ? accent : (isOn ? 0xFF10B981 : ClientState.UI_BORDER);
                    g.drawGlassCard(bx, by, bw, bh, 7, bg, brd);
                    g.drawModIcon(def[2], bx + 6, by + 6, 0.9F, isEmpty ? ClientState.UI_TEXT_DIM : (sel ? accent : (isOn ? 0xFF34D399 : ClientState.UI_TEXT_MUTED)));
                    g.text(def[1], bx + 23, by + 10, isEmpty ? ClientState.UI_TEXT_DIM : (sel ? 0xFFFFFFFF : ClientState.UI_TEXT), false);
                    if (showDots && !optKey.isEmpty()) {
                        g.drawCircleFilled(bx + bw - 6, by + 6, 2, isOn ? 0xFF10B981 : 0xFF52525B);
                    }
                } finally {
                    SharedAnimationEngine.HoverScaleHelper.pop(g, p);
                }
            }

            g.drawCircleFilled(cx, cy, 38, 0xF00B0D16);
            g.drawCircle(cx, cy, 38, 1, hoveredIdx >= 0 ? accent : ClientState.UI_BORDER);
            String[] hovDef = hoveredIdx >= 0 ? findActionDef(slotActionId(hoveredIdx)) : null;
            String cTitle = hovDef != null ? hovDef[1] : "QUICK";
            String cSub = hovDef != null ? hovDef[3] : (toggleMode ? "Click or 1-8" : "Release or 1-8");
            g.text(cTitle, cx - g.textWidth(cTitle) / 2, cy - 9, hoveredIdx >= 0 ? accent : ClientState.UI_TEXT, false);
            g.text(cSub, cx - g.textWidth(cSub) / 2, cy + 4, ClientState.UI_TEXT_DIM, false);
        } finally {
            g.popTransform();
        }
    }

    public void executeIndex(int idx, Actions actions) {
        this.hoveredIdx = idx;
        executeHovered(actions);
    }

    public void executeHovered(Actions actions) {
        if (actions == null) return;
        if (hoveredIdx < 0 || hoveredIdx >= 8) {
            actions.close();
            return;
        }
        String actionId = slotActionId(hoveredIdx);
        if ("none".equalsIgnoreCase(actionId)) actions.close();
        else actions.executeAction(actionId);
    }
}