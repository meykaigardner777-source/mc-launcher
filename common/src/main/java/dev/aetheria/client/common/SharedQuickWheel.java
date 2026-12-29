package dev.aetheria.client.common;

public final class SharedQuickWheel {
    public interface Actions {
        void executeAction(String actionId);
        void close();
    }

    public static final String[][] ACTION_DEFS = {
        {"fullbright",       "Fullbright",   "fullbright",   "Toggle max brightness",        "util_fullbright"},
        {"quick_wp",         "+ Quick WP",   "waypoints",    "Drop waypoint at XYZ",         ""},
        {"worldmap",         "Worldmap",     "minimap",      "Open interactive 3D map",      ""},
        {"cycle_prof",       "Cycle Prof",   "scoreboard",   "Next HUD profile",             ""},
        {"music_play_pause", "Play/Pause",   "music_player", "Toggle Music Play / Pause",    ""},
        {"music_next",       "Next Song",    "music_player", "Skip to next track",           ""},
        {"music_prev",       "Prev Song",    "music_player", "Previous track",               ""},
        {"music_lyrics",     "Show Lyrics",  "music_lyrics", "Toggle Synced Lyrics HUD",     "lyrics_enabled"},
        {"light_overlay",    "Light X",      "light_level",  "Mob spawn light overlay",      "vis_light_overlay"},
        {"chunk_borders",    "Chunks",       "chunk_coords", "Toggle 3D chunk grid",         "vis_chunk_borders"},
        {"shulker_tip",      "Shulker Tip",  "shulker_tips", "Toggle Shulker Tooltips",      "shulker_enabled"},
        {"dmg_nums",         "Dmg Numbers",  "damage_numbers","Toggle Floating Damage Nums", "dmg_enabled"},
        {"nametags",         "Nametags",     "nametags",     "Toggle Clean Nametags",        "vis_nametags"},
        {"meteor",           "Meteor",       "skybox",       "Launch Sky Studio meteor",     ""},
        {"mod_menu",         "Aetheria",     "settings",     "Open Aetheria Client menu",    ""},
        {"hud_editor",       "Edit HUD",     "hotbar",       "Drag & resize HUD modules",    ""},
        {"waypoints",        "Waypoints",    "waypoints",    "Open Waypoints manager",       ""},
        {"skybox",           "Sky Studio",   "skybox",       "Open Sky Studio",              "sky_enabled"},
        {"clouds",           "3D Clouds",    "ambient_fx",   "Toggle 3D volumetric clouds",  "amb_clouds_enabled"},
        {"togglesprint",     "ToggleSprint", "togglesprint", "Toggle auto-sprint",           "pvp_togglesprint"},
        {"freelook",         "FreeLook",     "freelook",     "Toggle FreeLook feature",      "util_freelook"},
        {"hitboxes",         "Hitboxes",     "hitboxes",     "Toggle 3D entity hitboxes",    "hb_enabled"},
        {"block_outline",    "Block Box",    "block_outline","Toggle custom block outline",  "bo_enabled"},
        {"macro_1",          "Macro #1",     "chat_mod",     "Run custom Macro #1",          ""},
        {"macro_2",          "Macro #2",     "chat_mod",     "Run custom Macro #2",          ""},
        {"macro_3",          "Macro #3",     "chat_mod",     "Run custom Macro #3",          ""},
        {"none",             "Empty",        "all",          "No action bound",              ""}
    };

    private static final String[] DEFAULT_SLOTS = {
        "fullbright", "quick_wp", "worldmap", "cycle_prof",
        "music_play_pause", "music_next", "music_lyrics", "mod_menu",
        "light_overlay", "chunk_borders", "meteor", "hud_editor"
    };

    private int hoveredIdx = -1;
    private final long openedNs = System.nanoTime();
    private long lastNs = System.nanoTime();
    private final SharedAnimationEngine.HoverScaleHelper hoverScale = new SharedAnimationEngine.HoverScaleHelper();

    public static String[] findActionDef(String id) {
        if (id != null) {
            for (int i = 0; i < ACTION_DEFS.length; i++) {
                if (ACTION_DEFS[i][0].equalsIgnoreCase(id)) return ACTION_DEFS[i];
            }
        }
        return ACTION_DEFS[ACTION_DEFS.length - 1];
    }

    public static int getSliceCount() {
        String s = ClientConfig.get().getString("wheel_slice_count", "8");
        try {
            int n = Integer.parseInt(s.trim());
            if (n == 4 || n == 6 || n == 8 || n == 10 || n == 12) return n;
        } catch (Exception ignored) {}
        return 8;
    }

    public static String slotActionId(int idx) {
        ClientConfig cfg = ClientConfig.get();
        String def = DEFAULT_SLOTS[idx % DEFAULT_SLOTS.length];
        return cfg.getString("wheel_slot_" + idx, def);
    }

    public static String resolveDisplayLabel(String[] def) {
        if ("macro_1".equals(def[0])) return ClientConfig.get().getString("wheel_macro1_label", "Home");
        if ("macro_2".equals(def[0])) return ClientConfig.get().getString("wheel_macro2_label", "Spawn");
        if ("macro_3".equals(def[0])) return ClientConfig.get().getString("wheel_macro3_label", "GG");
        return def[1];
    }

    public void render(UiBridge.UiDraw g, int sw, int sh, int mx, int my) {
        render(g, sw, sh, mx, my, false);
    }

    public void renderPreview(UiBridge.UiDraw g, int cx, int cy, int mx, int my, float previewScale) {
        long now = System.nanoTime();
        float dt = Math.min(0.05F, Math.max(0.001F, (now - lastNs) / 1_000_000_000.0F));
        lastNs = now;
        renderInternal(g, cx, cy, mx, my, previewScale, dt, 1.0F, true);
    }

    public void render(UiBridge.UiDraw g, int sw, int sh, int mx, int my, boolean preview) {
        long now = System.nanoTime();
        float dt = Math.min(0.05F, Math.max(0.001F, (now - lastNs) / 1_000_000_000.0F));
        lastNs = now;

        ClientConfig cfg = ClientConfig.get();
        float animSpd = (float) Math.max(0.5, Math.min(2.5, cfg.getDouble("wheel_anim_speed", 1.2)));
        float openT = (preview || !SharedAnimationEngine.animsEnabled()) ? 1.0F : Math.min(1.0F, ((now - openedNs) / 150_000_000.0F) * animSpd);
        float ease = SharedAnimationEngine.easeOutCubic(openT);
        float wScale = (float) Math.max(0.70, Math.min(1.40, cfg.getDouble("wheel_scale", 1.0)));
        float dimAmt = (float) Math.max(0.0, Math.min(0.85, cfg.getDouble("wheel_dim", 0.45)));

        int dimAlpha = Math.round(dimAmt * 255.0F * ease);
        if (!preview && dimAlpha > 0) g.fill(0, 0, sw, sh, (dimAlpha << 24) | 0x040509);

        renderInternal(g, sw / 2, sh / 2, mx, my, wScale, dt, ease, preview);
    }

    private void renderInternal(UiBridge.UiDraw g, int cx, int cy, int mx, int my, float wScale, float dt, float ease, boolean preview) {
        ClientConfig cfg = ClientConfig.get();
        int count = getSliceCount();
        float sliceDeg = 360.0F / count;
        String style = cfg.getString("wheel_style", "glass_pills");
        boolean chroma = cfg.getBool("wheel_chroma", false);
        int baseAccent = cfg.getBool("wheel_use_accent", true)
            ? ClientState.getAccentColor()
            : ClientState.parseHexColor(cfg.getString("wheel_color", "#22d3ee"), 0xFF22D3EE);
        int accent = chroma ? ClientState.getChromaColor(1.4, 0.85, 45.0, 0.5, 0.5) : baseAccent;
        double bgOp = Math.max(0.20, Math.min(1.0, cfg.getDouble("wheel_bg_opacity", 0.90)));
        int round = Math.max(0, Math.min(16, (int) Math.round(cfg.getDouble("wheel_rounding", 7.0))));
        float baseR = (float) Math.max(70.0, Math.min(150.0, cfg.getDouble("wheel_radius", 106.0)));
        float deadzone = (float) Math.max(10.0, Math.min(45.0, cfg.getDouble("wheel_deadzone", 22.0)));
        boolean showDots = cfg.getBool("wheel_show_toggles", true);
        boolean showNums = cfg.getBool("wheel_show_numbers", true);
        boolean showIcons = cfg.getBool("wheel_show_icons", true);
        boolean toggleMode = cfg.getBool("wheel_toggle_mode", false);

        double dx = (mx - cx) / wScale, dy = (my - cy) / wScale, dist = Math.hypot(dx, dy);
        if (dist >= deadzone && (!preview || dist <= baseR + 55.0)) {
            double ang = (Math.toDegrees(Math.atan2(dy, dx)) + 360.0 + 90.0 + sliceDeg * 0.5) % 360.0;
            hoveredIdx = Math.max(0, Math.min(count - 1, (int) (ang / sliceDeg)));
        } else {
            hoveredIdx = -1;
        }

        g.pushTransform(cx * (1.0F - wScale), cy * (1.0F - wScale), wScale);
        try {
            int ringR = Math.round(baseR * (0.72F + 0.28F * ease));
            int outerR = ringR + ("compact_icons".equals(style) ? 20 : 32);
            int innerR = Math.max(26, ringR - 34);

            g.drawCircleFilled(cx, cy, outerR, ClientState.scaleAlpha(0xB4090B12, bgOp * ease));
            g.drawCircle(cx, cy, outerR, "neon_hex".equals(style) ? 2 : 1, ClientState.scaleAlpha("neon_hex".equals(style) ? accent : ClientState.UI_BORDER, ease));
            g.drawCircle(cx, cy, innerR, 1, ClientState.scaleAlpha(0x28FFFFFF, ease));

            if ("radial_ring".equals(style)) {
                for (int i = 0; i < count; i++) {
                    double sRad = Math.toRadians((i - 0.5) * sliceDeg - 90.0);
                    int x1 = cx + (int) Math.round(Math.cos(sRad) * (innerR + 2));
                    int y1 = cy + (int) Math.round(Math.sin(sRad) * (innerR + 2));
                    int x2 = cx + (int) Math.round(Math.cos(sRad) * (outerR - 2));
                    int y2 = cy + (int) Math.round(Math.sin(sRad) * (outerR - 2));
                    g.drawLine(x1, y1, x2, y2, 1, ClientState.scaleAlpha(0x2EFFFFFF, ease));
                }
            }

            if (hoveredIdx >= 0) {
                double hRad = Math.toRadians(hoveredIdx * sliceDeg - 90.0);
                int hx = cx + (int) Math.round(Math.cos(hRad) * Math.max(24, ringR - 14));
                int hy = cy + (int) Math.round(Math.sin(hRad) * Math.max(24, ringR - 14));
                g.drawLine(cx, cy, hx, hy, 2, ClientState.withAlpha(accent, 165));
            }

            boolean compactIcons = "compact_icons".equals(style);
            int bw = compactIcons ? 34 : (count >= 10 ? 70 : 80);
            int bh = compactIcons ? 32 : (count >= 10 ? 24 : 28);

            for (int i = 0; i < count; i++) {
                String[] def = findActionDef(slotActionId(i));
                double aRad = Math.toRadians(i * sliceDeg - 90.0);
                int sx = cx + (int) Math.round(Math.cos(aRad) * ringR);
                int sy = cy + (int) Math.round(Math.sin(aRad) * ringR);
                boolean sel = (i == hoveredIdx);
                String optKey = def[4];
                boolean isEmpty = "none".equals(def[0]);
                boolean isOn = !optKey.isEmpty() && cfg.getBool(optKey, false);

                int sliceAcc = chroma ? ClientState.getChromaColor(1.4, 0.85, 45.0, i / (double) count, 0.5) : accent;
                float hSc = hoverScale.scaleFor("qw_" + i, sel && !isEmpty, dt, 1.12F);
                int bx = sx - bw / 2, by = sy - bh / 2;
                boolean p = SharedAnimationEngine.HoverScaleHelper.push(g, sx, sy, hSc);
                try {
                    g.drawSoftShadow(bx, by, bw, bh, round);
                    int baseCard = isOn ? 0xEE142126 : 0xEB121520;
                    int bg = sel ? ClientState.lerpColor(baseCard, sliceAcc, 0.30F) : ClientState.scaleAlpha(baseCard, bgOp);
                    int brd = sel ? sliceAcc : (isOn ? 0xFF10B981 : ("neon_hex".equals(style) ? ClientState.withAlpha(sliceAcc, 120) : ClientState.UI_BORDER));
                    g.drawGlassCard(bx, by, bw, bh, round, bg, brd);

                    String lbl = resolveDisplayLabel(def);
                    if (compactIcons) {
                        if (showIcons) g.drawModIcon(def[2], sx - 7, sy - 7, 0.90F, isEmpty ? ClientState.UI_TEXT_DIM : (sel ? sliceAcc : (isOn ? 0xFF34D399 : ClientState.UI_TEXT)));
                    } else {
                        int tx = bx + 6;
                        if (showIcons) {
                            g.drawModIcon(def[2], bx + 5, by + (bh - 14) / 2, 0.85F, isEmpty ? ClientState.UI_TEXT_DIM : (sel ? sliceAcc : (isOn ? 0xFF34D399 : ClientState.UI_TEXT_MUTED)));
                            tx += 17;
                        }
                        int maxTw = Math.max(20, bw - (tx - bx) - 6);
                        String trimmed = lbl;
                        while (trimmed.length() > 3 && g.textWidth(trimmed) > maxTw) trimmed = trimmed.substring(0, trimmed.length() - 1);
                        g.text(trimmed, tx, by + (bh - 7) / 2, isEmpty ? ClientState.UI_TEXT_DIM : (sel ? 0xFFFFFFFF : ClientState.UI_TEXT), false);
                    }
                    if (showNums && !compactIcons) {
                        String nTag = i < 9 ? String.valueOf(i + 1) : (i == 9 ? "0" : (i == 10 ? "-" : "="));
                        g.text(nTag, bx + 3, by + 2, ClientState.withAlpha(ClientState.UI_TEXT_DIM, 140), false);
                    }
                    if (showDots && !optKey.isEmpty()) {
                        g.drawCircleFilled(bx + bw - 5, by + 5, 2, isOn ? 0xFF10B981 : 0xFF52525B);
                    }
                } finally {
                    SharedAnimationEngine.HoverScaleHelper.pop(g, p);
                }
            }

            int centerR = Math.min(38, innerR - 2);
            g.drawCircleFilled(cx, cy, centerR, ClientState.scaleAlpha(0xF00B0D16, bgOp));
            g.drawCircle(cx, cy, centerR, 1, hoveredIdx >= 0 ? accent : ClientState.UI_BORDER);
            String[] hovDef = hoveredIdx >= 0 ? findActionDef(slotActionId(hoveredIdx)) : null;
            String cTitle = hovDef != null ? resolveDisplayLabel(hovDef) : "QUICK";
            String cSub = hovDef != null ? hovDef[3] : (toggleMode ? "Click or 1-" + count : "Release or 1-" + count);
            if (preview && hovDef == null) cSub = count + " Slices";
            while (cTitle.length() > 3 && g.textWidth(cTitle) > centerR * 2 - 8) cTitle = cTitle.substring(0, cTitle.length() - 1);
            while (cSub.length() > 3 && g.textWidth(cSub) > centerR * 2 - 6) cSub = cSub.substring(0, cSub.length() - 1);
            g.text(cTitle, cx - g.textWidth(cTitle) / 2, cy - 9, hoveredIdx >= 0 ? accent : ClientState.UI_TEXT, false);
            g.text(cSub, cx - g.textWidth(cSub) / 2, cy + 4, ClientState.UI_TEXT_DIM, false);
        } finally {
            g.popTransform();
        }
    }

    public void executeIndex(int idx, Actions actions) {
        int count = getSliceCount();
        if (idx < 0 || idx >= count) return;
        this.hoveredIdx = idx;
        executeHovered(actions);
    }

    public void executeHovered(Actions actions) {
        if (actions == null) return;
        int count = getSliceCount();
        if (hoveredIdx < 0 || hoveredIdx >= count) {
            actions.close();
            return;
        }
        String actionId = slotActionId(hoveredIdx);
        if ("none".equalsIgnoreCase(actionId)) actions.close();
        else actions.executeAction(actionId);
    }
}