package dev.aetheria.client.common;

import java.util.*;

public final class SharedCommandPalette {
    public interface Host {
        void openModConfig(String modId);
        void openMenuTab(String tab, String subTab);
        void openHudEditor();
        void openWorldMap();
        void openTitleEditor();
        void openPauseEditor();
        void closeAll();
    }

    private static final class CmdItem {
        final String id, title, category, subtitle, iconId;
        final Runnable exec;
        CmdItem(String id, String title, String category, String subtitle, String iconId, Runnable exec) {
            this.id = id; this.title = title; this.category = category; this.subtitle = subtitle; this.iconId = iconId; this.exec = exec;
        }
    }

    private boolean open = false;
    private float openT = 0.0F;
    private String query = "";
    private int selectedIdx = 0;
    private long lastNs = System.nanoTime();
    private final SharedAnimationEngine.FoldDownController fold = new SharedAnimationEngine.FoldDownController();
    private final SharedAnimationEngine.HoverScaleHelper hoverScale = new SharedAnimationEngine.HoverScaleHelper();
    private final SharedAnimationEngine.TextFieldGlowController inputGlow = new SharedAnimationEngine.TextFieldGlowController();
    private final SharedScrollPhysics scroll = new SharedScrollPhysics();

    public boolean isOpen() { return open; }
    public void toggle() {
        open = !open;
        if (open) { query = ""; selectedIdx = 0; fold.trigger(10); scroll.reset(); }
    }
    public void close() { open = false; }

    private List<CmdItem> buildFiltered(UiBridge.UiDraw g, Host host) {
        List<CmdItem> all = new ArrayList<CmdItem>();
        ClientConfig cfg = ClientConfig.get();

        all.add(new CmdItem("act_hud", "Open HUD Layout Editor", "Action", "Drag & resize all in-game HUD modules", "hotbar", () -> { if (host != null) host.openHudEditor(); }));
        all.add(new CmdItem("act_map", "Open Worldmap & 3D Diorama", "Action", "Interactive map, structures & waypoints", "minimap", () -> { if (host != null) host.openWorldMap(); }));
        all.add(new CmdItem("act_wp_here", "Add Waypoint at Current XYZ", "Action", "Save current coordinates immediately", "waypoints", () -> {
            cfg.addWaypointAt("Quick WP #" + (cfg.waypoints.size() + 1), ClientState.getPlayerX(), ClientState.getPlayerY(), ClientState.getPlayerZ(), ClientState.getPlayerDim(), ClientState.getCurrentWorldKey());
            if (g != null) g.triggerToastMsg("+ Waypoint saved!");
        }));
        all.add(new CmdItem("act_fb", "Toggle Fullbright", "Action", "Instant max brightness toggle", "fullbright", () -> cfg.setOption("util_fullbright", Boolean.valueOf(!cfg.getBool("util_fullbright", false)))));
        all.add(new CmdItem("act_prof", "Cycle HUD Profile (" + cfg.activeProfile + ")", "Action", "Switch between PvP / Survival / SMP / Minimal / Cinematic", "scoreboard", cfg::cycleProfilePreset));
                all.add(new CmdItem("act_meteor", "Launch Shooting Star (Sky Studio)", "Action", "Trigger a meteor streak across the sky", "skybox", () -> { if (g != null) g.spawnPreviewMeteor(); }));
        all.add(new CmdItem("act_clouds", (cfg.getBool("amb_clouds_enabled", true) ? "Disable" : "Enable") + " Multi-Layered Clouds", "Action", "Toggle 3D volumetric multi-layer clouds", "ambient_fx", () -> cfg.setOption("amb_clouds_enabled", Boolean.valueOf(!cfg.getBool("amb_clouds_enabled", true)))));
        all.add(new CmdItem("act_hitsnd", (cfg.getBool("pvp_hit_sound", false) ? "Disable" : "Enable") + " Custom Hit Sounds", "Action", "Toggle combo-pitched melee hit chime", "hit_kill_fx", () -> cfg.setOption("pvp_hit_sound", Boolean.valueOf(!cfg.getBool("pvp_hit_sound", false)))));
        all.add(new CmdItem("act_title_ed", "Edit Homescreen Layout", "Screen", "Drag & scale 20 title screen widgets", "watermark", () -> { if (host != null) host.openTitleEditor(); }));
        all.add(new CmdItem("act_pause_ed", "Edit Pause Screen Layout", "Screen", "Drag & scale 22 pause screen widgets", "watermark", () -> { if (host != null) host.openPauseEditor(); }));

        all.add(new CmdItem("tab_sky", "Sky Studio (Custom Skybox)", "Page", "Aurora, End sky, stars, Milky Way & live 360° preview", "skybox", () -> { if (host != null) host.openMenuTab("skybox", ""); }));
        all.add(new CmdItem("tab_wp", "Waypoints Manager", "Page", "Manage, share & customize world waypoints", "waypoints", () -> { if (host != null) host.openMenuTab("waypoints", ""); }));
        all.add(new CmdItem("tab_home", "Homescreen & 3D Panorama", "Page", "Customize title screen background & 20 widgets", "watermark", () -> { if (host != null) host.openMenuTab("title_screen", ""); }));
        all.add(new CmdItem("tab_pause", "Pause (ESC) Screen Settings", "Page", "Customize ESC screen scale, dim & widgets", "watermark", () -> { if (host != null) host.openMenuTab("pause_screen", ""); }));
        all.add(new CmdItem("tab_acc", "Account Manager (MSA & Alts)", "Page", "Switch Microsoft or offline accounts", "paperdoll", () -> { if (host != null) host.openMenuTab("accounts", ""); }));
        all.add(new CmdItem("tab_prof", "HUD Profiles & Export", "Page", "PvP, Survival, SMP, Minimal, Cinematic", "scoreboard", () -> { if (host != null) host.openMenuTab("profiles", ""); }));
        all.add(new CmdItem("tab_themes", "Themes, Animations & UI Scale", "Settings", "Themes, Minimal/Smooth animations & clickGUI scale", "fov_indicator", () -> { if (host != null) host.openMenuTab("ui_engine", "themes"); }));
        all.add(new CmdItem("tab_keys", "Keybinds & Controls", "Settings", "Configure hotkeys across all client features", "keystrokes", () -> { if (host != null) host.openMenuTab("ui_engine", "controls"); }));

        for (ClientConfig.HudModule m : cfg.hudModules.values()) {
            final String mid = m.id;
            all.add(new CmdItem("tog_" + mid, (m.enabled ? "Disable " : "Enable ") + m.label, "Toggle HUD", m.desc, mid, () -> cfg.toggleModule(m)));
            all.add(new CmdItem("cfg_" + mid, "Configure " + m.label, "Config", "Open settings for " + m.label, mid, () -> { if (host != null) host.openModConfig(mid); }));
        }
        String[][] coreMods = {
            {"crosshair","Crosshair"},{"zoom","Optical Zoom"},{"freelook","FreeLook 360"},{"fullbright","Fullbright"},
            {"low_fire","Low Fire"},{"low_shield","Low Shield"},{"totem_mod","Totem Tweaks"},{"hit_kill_fx","Hit & Kill FX"},{"bossbar_mod","Bossbar & Actionbar"},{"viewmodel","Hand / Viewmodel"},{"hit_color","Hit Colorizer"},
            {"hitboxes","Custom Hitboxes"},{"block_break","Block Break FX"},{"block_outline","Block Outline"},{"ambient_fx","Ambient Effects"},
            {"world_env","Time & Weather"},{"particles","Particles"},{"chat_mod","Chat & Coords"},{"skybox","Sky Studio"}
        };
        for (String[] cm : coreMods) {
            final String cid = cm[0];
            all.add(new CmdItem("cfgc_" + cid, "Configure " + cm[1], "Mod", "Open " + cm[1] + " settings", cid, () -> { if (host != null) host.openModConfig(cid); }));
        }

        String q = query.trim().toLowerCase();
        if (q.isEmpty()) return all.subList(0, Math.min(24, all.size()));
        List<CmdItem> out = new ArrayList<CmdItem>();
        for (CmdItem c : all) {
            if (c.title.toLowerCase().contains(q) || c.category.toLowerCase().contains(q) || c.subtitle.toLowerCase().contains(q)) {
                out.add(c);
                if (out.size() >= 32) break;
            }
        }
        return out;
    }

    public void render(UiBridge.UiDraw g, int sw, int sh, int mx, int my, Host host) {
        long now = System.nanoTime();
        float dt = Math.min(0.05F, Math.max(0.001F, (now - lastNs) / 1_000_000_000.0F));
        lastNs = now;

        float target = open ? 1.0F : 0.0F;
        if (SharedAnimationEngine.animsEnabled()) {
            openT += (target - openT) * Math.min(1.0F, dt * 16.0F * SharedAnimationEngine.animSpeed());
            if (Math.abs(target - openT) < 0.002F) openT = target;
        } else {
            openT = target;
        }
        if (openT <= 0.01F) return;

        scroll.step(dt, SharedAnimationEngine.animsEnabled());
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        float ease = SharedAnimationEngine.easeOutCubic(Math.min(1.0F, openT));
        float sc = 0.90F + 0.10F * ease;

        g.fill(0, 0, sw, sh, ClientState.scaleAlpha(0x92040509, openT));
        int pw = Math.min(460, sw - 28), ph = Math.min(310, sh - 36);
        int px = (sw - pw) / 2, py = Math.max(18, (sh - ph) / 2 - 10);

        g.pushTransform((px + pw * 0.5F) * (1.0F - sc), (py + ph * 0.5F) * (1.0F - sc), sc);
        try {
            g.drawSoftShadow(px, py, pw, ph, 12);
            g.drawGlassCard(px, py, pw, ph, 10, ClientState.scaleAlpha(0xF50E1018, openT), ClientState.scaleAlpha(accent, openT));

            inputGlow.drawInputBox(g, "cmd_q", px + 10, py + 10, pw - 20, 26, 7, true, accent, dt);
            String disp = query.isEmpty() ? "Type a command, mod, or page... (Up/Down + Enter)" : (query + "_");
            g.text(disp, px + 18, py + 19, query.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
            String badge = "Ctrl+K";
            int bw = g.textWidth(badge) + 10;
            g.drawRoundedRect(px + pw - bw - 16, py + 15, bw, 16, 4, ClientState.withAlpha(accent, 40));
            g.text(badge, px + pw - bw - 11, py + 19, accent, false);

            List<CmdItem> items = buildFiltered(g, host);
            if (selectedIdx >= items.size()) selectedIdx = Math.max(0, items.size() - 1);

            int listY = py + 44, listH = ph - 54, rowH = 30, gap = 4, rw = pw - 24;
            int totalH = 0;
            for (int i = 0; i < items.size(); i++) totalH += fold.pushedHeight(i, rowH) + gap;
            scroll.setMaxScroll(Math.max(0, totalH - listH));
            int curS = scroll.posInt();

            g.enableScissor(px + 8, listY, px + pw - 8, listY + listH);
            if (items.isEmpty()) {
                g.text("No matching commands or modules.", px + 18, listY + 14, ClientState.UI_TEXT_MUTED, false);
            }
            int ry = listY - curS;
            for (int i = 0; i < items.size(); i++) {
                CmdItem it = items.get(i);
                int pushedH = fold.pushedHeight(i, rowH);
                if (ry + pushedH >= listY && ry <= listY + listH) {
                    boolean sel = (i == selectedIdx);
                    boolean hov = mx >= px + 10 && mx <= px + 10 + rw && my >= Math.max(listY, ry) && my <= Math.min(listY + listH, ry + pushedH);
                    if (hov && open) selectedIdx = i;
                    float hSc = hoverScale.scaleFor("cmd_" + it.id, hov, dt, 1.025F);
                    boolean hPushed = SharedAnimationEngine.HoverScaleHelper.push(g, px + 10 + rw * 0.5F, ry + rowH * 0.5F, hSc);
                    boolean fPushed = fold.pushFold(g, px + 10, ry, rowH, i);
                    try {
                        g.drawGlassCard(px + 10, ry, rw, rowH, 6, sel ? 0xFF1B1F2E : (hov ? 0xFF171A26 : 0xFF12141D), sel ? accent : ClientState.UI_BORDER);
                        if (g.supportsModIcons()) g.drawModIcon(it.iconId, px + 17, ry + 7, 0.9F, sel ? accent : ClientState.UI_TEXT_MUTED);
                        g.text(it.title, px + 38, ry + 6, sel ? 0xFFFFFFFF : ClientState.UI_TEXT, false);
                        g.text(it.subtitle, px + 38, ry + 17, ClientState.UI_TEXT_DIM, false);
                        int cw = g.textWidth(it.category) + 10;
                        g.drawRoundedRect(px + 10 + rw - cw - 8, ry + 7, cw, 16, 4, sel ? accent : 0xFF1C2030);
                        g.text(it.category, px + 10 + rw - cw - 3, ry + 11, sel ? accentFg : ClientState.UI_TEXT_MUTED, false);
                        fold.drawFoldCrease(g, px + 10, ry, rw, rowH, i);
                    } finally {
                        if (fPushed) g.popTransform();
                        SharedAnimationEngine.HoverScaleHelper.pop(g, hPushed);
                    }
                }
                ry += pushedH + gap;
            }
            SharedAnimationEngine.drawScrollBlurOverlay(g, scroll.velocity(), ClientConfig.get().cachedScrollPhysics, px + 8, listY, pw - 16, listH);
            g.disableScissor();
            scroll.drawThumb(g, px + pw - 9, listY, 3, listH, totalH, ClientState.UI_BORDER, accent);
        } finally {
            g.popTransform();
        }
    }

    public boolean mouseClicked(UiBridge.UiDraw g, int sw, int sh, double mx, double my, Host host) {
        if (!open) return false;
        int pw = Math.min(460, sw - 28), ph = Math.min(310, sh - 36);
        int px = (sw - pw) / 2, py = Math.max(18, (sh - ph) / 2 - 10);
        if (mx < px || mx > px + pw || my < py || my > py + ph) { close(); return true; }

        List<CmdItem> items = buildFiltered(g, host);
        int listY = py + 44, listH = ph - 54, rowH = 30, gap = 4, rw = pw - 24;
        int ry = listY - scroll.posInt();
        for (int i = 0; i < items.size(); i++) {
            int ph0 = fold.pushedHeight(i, rowH);
            if (mx >= px + 10 && mx <= px + 10 + rw && my >= Math.max(listY, ry) && my <= Math.min(listY + listH, ry + ph0)) {
                if (g != null) g.playClickSound();
                close();
                items.get(i).exec.run();
                return true;
            }
            ry += ph0 + gap;
        }
        return true;
    }

    public boolean mouseScrolled(double sy) {
        if (!open || sy == 0.0) return false;
        scroll.onWheel(sy, SharedAnimationEngine.animsEnabled());
        return true;
    }

    public boolean keyPressed(int keyCode, boolean ctrlDown, UiBridge.UiDraw g, Host host) {
        if (ctrlDown && ClientState.isKey(keyCode, "K", 75)) { toggle(); return true; }
        if (!open) return false;
        if (ClientState.isKey(keyCode, "ESCAPE", 256)) { close(); return true; }
        if (ClientState.isKey(keyCode, "BACKSPACE", 259) && query.length() > 0) {
            query = ctrlDown ? ClientState.deleteLastWord(query) : query.substring(0, query.length() - 1);
            selectedIdx = 0; fold.trigger(10); scroll.reset(); return true;
        }
        List<CmdItem> items = buildFiltered(g, host);
        if (ClientState.isKey(keyCode, "DOWN", 264) && !items.isEmpty()) { selectedIdx = (selectedIdx + 1) % items.size(); return true; }
        if (ClientState.isKey(keyCode, "UP", 265) && !items.isEmpty()) { selectedIdx = (selectedIdx - 1 + items.size()) % items.size(); return true; }
        if ((ClientState.isKey(keyCode, "ENTER", 257) || ClientState.isKey(keyCode, "KP_ENTER", 335)) && !items.isEmpty()) {
            CmdItem chosen = items.get(Math.max(0, Math.min(items.size() - 1, selectedIdx)));
            if (g != null) g.playClickSound();
            close();
            chosen.exec.run();
            return true;
        }
        return true;
    }

    public boolean charTyped(char ch) {
        if (!open) return false;
        if (ch >= 32 && ch != 127 && query.length() < 32) {
            query += ch; selectedIdx = 0; fold.trigger(10); scroll.reset();
        }
        return true;
    }
}