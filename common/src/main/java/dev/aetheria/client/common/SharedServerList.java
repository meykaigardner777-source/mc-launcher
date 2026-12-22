package dev.aetheria.client.common;

import java.util.*;

public class SharedServerList {
    public interface HostActions {
        void back();
        void openVanillaList();
        void joinServer(String address);
    }

    private String searchQuery = "", nameInput = "", addrInput = "", directInput = "";
    private int focusedInput = 0;
    private boolean addFormOpen = false, directFormOpen = false, syncedOnce = false;
    private String editingServerId = null, editingOrigAddr = null, rowKebabServerId = null;
    private int selectedIdx = -1;
    private final SharedScrollPhysics scrollPhys = new SharedScrollPhysics();
    private float parX = 0.0F, parY = 0.0F;
    private int maxScrollPx = 0;
    private final long openedNs = System.nanoTime();
    private long lastFrameNs = System.nanoTime(), lastClickTimeMs = 0L, joinStartMs = 0L;
    private int lastClickedIdx = -1;
    private String joiningAddress = null, joiningName = null;
    private final Map<String, Float> hoverAnim = new HashMap<String, Float>();
    private float frameDt = 0.016F;

    private final SharedAnimationEngine.ButtonPanelMorph formMorph = new SharedAnimationEngine.ButtonPanelMorph();
    private final SharedAnimationEngine.FoldDownController rowFold = new SharedAnimationEngine.FoldDownController();
    private final SharedAnimationEngine.SeesawTiltState headerSeesaw = new SharedAnimationEngine.SeesawTiltState();
    private final SharedAnimationEngine.GlowTrailState rowTrail = new SharedAnimationEngine.GlowTrailState();
    private final SharedAnimationEngine.KebabPopoverState rowKebab = new SharedAnimationEngine.KebabPopoverState();

    public SharedServerList() {
        this.directInput = ClientConfig.get().getString("last_direct_ip", "");
        ServerPinger.pingAll(ClientConfig.get().savedServers, false);
        rowKebab.setItems(Arrays.asList(
            new SharedAnimationEngine.KebabItem("rk_edit", "Edit Server", "chat_mod", 0xFF22D3EE),
            new SharedAnimationEngine.KebabItem("rk_copy", "Copy IP", "scoreboard", 0xFFA1A1AA),
            new SharedAnimationEngine.KebabItem("rk_pin", "Toggle Pin", "waypoints", 0xFFF59E0B),
            new SharedAnimationEngine.KebabItem("rk_up", "Move Up", "togglesprint", 0xFF10B981),
            new SharedAnimationEngine.KebabItem("rk_dn", "Move Down", "speedometer", 0xFF10B981),
            new SharedAnimationEngine.KebabItem("rk_del", "Delete", "low_fire", 0xFFEF4444)
        ));
    }

    public boolean isInputFocused() { return focusedInput != 0; }

    public void render(UiBridge.UiDraw g, int sw, int sh, int mx, int my, HostActions actions) {
        if (!syncedOnce) {
            syncedOnce = true;
            g.syncServerListFromGame();
            ServerPinger.pingAll(ClientConfig.get().savedServers, false);
        }

        long now = System.nanoTime();
        frameDt = Math.min(0.05F, Math.max(0.001F, (now - lastFrameNs) / 1_000_000_000.0F));
        lastFrameNs = now;

        formMorph.step(frameDt);
        headerSeesaw.step(frameDt);
        rowTrail.step(frameDt);
        rowKebab.step(frameDt);

        if (joiningAddress != null) {
            long elapsedMs = System.currentTimeMillis() - joinStartMs;
            if (elapsedMs >= 200L) {
                String addr = joiningAddress;
                joiningAddress = null;
                if (actions != null) actions.joinServer(addr);
                return;
            }
        }

        ClientConfig cfg = ClientConfig.get();
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        boolean anim = cfg.getBool("ui_animations", true);
        scrollPhys.step(frameDt, anim && cfg.cachedScrollPhysics);

        if (cfg.getBool("title_bg_parallax", true)) {
            float targetPx = ((mx / (float) Math.max(1, sw)) - 0.5F) * 2.0F;
            float targetPy = ((my / (float) Math.max(1, sh)) - 0.5F) * 2.0F;
            parX += (targetPx - parX) * Math.min(1.0F, frameDt * 9.0F);
            parY += (targetPy - parY) * Math.min(1.0F, frameDt * 9.0F);
        } else {
            parX = 0.0F; parY = 0.0F;
        }

        float openT = anim ? Math.min(1.0F, (now - openedNs) / 220_000_000.0F) : 1.0F;
        float ease = 1.0F - (float) Math.pow(1.0F - openT, 3);
        float scale = joiningAddress != null
            ? (1.0F + 0.03F * Math.min(1.0F, (System.currentTimeMillis() - joinStartMs) / 200.0F))
            : 1.0F;

        String bgSt = cfg.getString("title_bg_style", "mc_panorama").toLowerCase();
        double speed = cfg.getDouble("title_bg_speed", 1.0);
        double blur = Math.max(0.28, cfg.getDouble("title_bg_blur", 0.0));
        double dim = Math.max(0.32, cfg.getDouble("title_bg_dim", 0.18));
        String panoPreset = cfg.getString("title_panorama_preset", "vanilla");
        if (!g.drawTitleBackground(bgSt, sw, sh, parX, parY, accent, speed, blur, dim, panoPreset)) {
            g.fill(0, 0, sw, sh, ClientState.withAlpha(0xFF06070B, Math.round(220 * ease)));
        } else {
            g.fill(0, 0, sw, sh, ClientState.withAlpha(0xFF05060B, Math.round(75 * ease)));
        }

        float slideY = 0.0F;
        if (Math.abs(scale - 1.0F) > 0.002F || Math.abs(slideY) > 0.5F) {
            g.pushTransform((sw / 2.0F) * (1.0F - scale), (sh / 2.0F) * (1.0F - scale) + slideY, scale);
            handleFrame(g, sw, sh, mx, my, false, actions, accent, accentFg, ease);
            g.popTransform();
        } else {
            handleFrame(g, sw, sh, mx, my, false, actions, accent, accentFg, ease);
        }

        if (joiningAddress != null) {
            float jp = Math.min(1.0F, (System.currentTimeMillis() - joinStartMs) / 200.0F);
            g.fill(0, 0, sw, sh, ClientState.withAlpha(0xFF05060A, Math.round(jp * 195.0F)));
            int cw = 250, ch = 54, cx = (sw - cw) / 2, cy = (sh - ch) / 2;
            g.drawGlassCard(cx, cy, cw, ch, 8, 0xEE10121C, accent);
            String msg = "Connecting to " + (joiningName == null ? joiningAddress : joiningName) + "...";
            g.text(trimText(g, msg, cw - 20), cx + 12, cy + 12, ClientState.UI_TEXT, false);
            g.drawProgressBar(cx + 12, cy + 32, cw - 24, 6, 3, jp, 0x33FFFFFF, accent);
        }
    }

    public boolean mouseClicked(UiBridge.UiDraw g, int sw, int sh, double mx, double my, int btn, HostActions actions) {
        if (joiningAddress != null || btn != 0) return false;
        return handleFrame(g, sw, sh, (int) mx, (int) my, true, actions, ClientState.getAccentColor(), ClientState.getAccentFg(), 1.0F);
    }

    public boolean mouseScrolled(double scrollY) {
        if (scrollY == 0) return false;
        scrollPhys.onWheel(scrollY, ClientConfig.get().cachedScrollPhysics && ClientConfig.get().cachedUiAnims);
        return true;
    }

    public boolean keyPressed(boolean isBackspace, boolean isEscape, boolean isEnter, UiBridge.UiDraw g, HostActions actions) {
        if (isEscape) {
            if (rowKebab.isOpen()) { rowKebab.close(); rowKebabServerId = null; return true; }
            if (focusedInput != 0) { focusedInput = 0; return true; }
            if (addFormOpen) { addFormOpen = false; formMorph.close(); editingServerId = null; editingOrigAddr = null; return true; }
            if (directFormOpen) { directFormOpen = false; formMorph.close(); return true; }
            if (g != null) g.triggerBgTransition(-18.0F, 8.0F);
            return false;
        }
        if (isBackspace) {
            if (focusedInput == 1 && searchQuery.length() > 0) { searchQuery = searchQuery.substring(0, searchQuery.length() - 1); resetScroll(); return true; }
            if (focusedInput == 2 && nameInput.length() > 0) { nameInput = nameInput.substring(0, nameInput.length() - 1); return true; }
            if (focusedInput == 3 && addrInput.length() > 0) { addrInput = addrInput.substring(0, addrInput.length() - 1); return true; }
            if (focusedInput == 4 && directInput.length() > 0) { directInput = directInput.substring(0, directInput.length() - 1); return true; }
        }
        if (isEnter) {
            if (focusedInput == 2 || focusedInput == 3) {
                commitAddOrEdit(g);
                return true;
            }
            if (focusedInput == 4 && !directInput.trim().isEmpty()) {
                String addr = directInput.trim();
                ClientConfig.get().recordDirectIp(addr);
                triggerJoin(addr, addr);
                return true;
            }
        }
        return false;
    }

    public boolean charTyped(char ch) {
        if (focusedInput == 0) return false;
        if (focusedInput == 1 && ch >= 32 && ch != 127 && searchQuery.length() < 32) { searchQuery += ch; resetScroll(); return true; }
        if (focusedInput == 2 && ch >= 32 && ch != 127 && nameInput.length() < 28) { nameInput += ch; return true; }
        if (focusedInput == 3 && ch >= 33 && ch <= 126 && addrInput.length() < 64) { addrInput += ch; return true; }
        if (focusedInput == 4 && ch >= 33 && ch <= 126 && directInput.length() < 64) { directInput += ch; return true; }
        return false;
    }

    private void commitAddOrEdit(UiBridge.UiDraw g) {
        String cleanAddr = addrInput.trim();
        if (cleanAddr.isEmpty()) return;
        String cleanName = nameInput.trim().isEmpty() ? cleanAddr : nameInput.trim();
        ClientConfig cfg = ClientConfig.get();
        if (editingServerId != null) {
            cfg.editServer(editingServerId, cleanName, cleanAddr);
            if (g != null) g.editGameServer(editingOrigAddr, cleanName, cleanAddr);
        } else {
            cfg.addServer(cleanName, cleanAddr);
            if (g != null) g.addGameServer(cleanName, cleanAddr);
        }
        ServerPinger.pingAsync(cleanAddr, true);
        nameInput = ""; addrInput = ""; editingServerId = null; editingOrigAddr = null;
        addFormOpen = false; formMorph.close(); focusedInput = 0;
    }

    private void resetScroll() { scrollPhys.reset(); rowFold.trigger(); }
    private void triggerJoin(String name, String address) {
        this.joiningName = name;
        this.joiningAddress = address;
        this.joinStartMs = System.currentTimeMillis();
    }

    private float animHover(String key, boolean hov) {
        Float p = hoverAnim.get(key);
        float cur = p != null ? p.floatValue() : 0.0F;
        cur = ClientConfig.get().getBool("ui_animations", true) ? (cur + ((hov ? 1.0F : 0.0F) - cur) * Math.min(1.0F, frameDt * 16.0F)) : (hov ? 1.0F : 0.0F);
        hoverAnim.put(key, Float.valueOf(cur));
        return cur;
    }

    private boolean handleFrame(UiBridge.UiDraw g, int sw, int sh, int mx, int my, boolean click, HostActions actions, int accent, int accentFg, float openEase) {
        ClientConfig cfg = ClientConfig.get();
        int menuRad = Math.max(4, Math.min(18, (int) Math.round(cfg.getDouble("ui_menu_rounding", 8.0))));
        int pw = Math.min(640, sw - 24), ph = Math.min(400, sh - 24);
        int px = (sw - pw) / 2, py = (sh - ph) / 2;

        if (!click) {
            g.drawGlassCard(px, py, pw, ph, menuRad, ClientState.withAlpha(ClientState.getThemePanelRgb(), Math.round(218 * openEase)), ClientState.scaleAlpha(ClientState.getThemeBorder(), openEase));
        }

        boolean hdrTilt = !click && headerSeesaw.push(g, px + pw * 0.5F, py + 20.0F);
        try {
            if (!click) {
                g.drawRoundedRect(px + 1, py + 1, pw - 2, 39, Math.max(2, menuRad - 1), ClientState.withAlpha(ClientState.getThemeHeaderBg(), Math.round(228 * openEase)));
                g.fill(px + 1, py + 40, px + pw - 1, py + 41, ClientState.scaleAlpha(ClientState.getThemeBorder(), openEase));
                SharedAnimationEngine.drawBrandLogo(g, px + 10, py + 13, true, accent, ClientState.UI_TEXT); g.text("SERVERS", px + 84, py + 16, ClientState.UI_TEXT_MUTED, false);
            }

            int rx = px + pw - 10;
            if (drawBtn(g, "sl_back", rx - 52, py + 10, 52, 20, 5, "Back", 0xFF28181D, 0xFFFFFFFF, false, mx, my, click)) {
                headerSeesaw.tap(mx, px + pw * 0.5F, pw * 0.5F);
                g.triggerBgTransition(-18.0F, 8.0F);
                if (actions != null) actions.back();
                return true;
            }
            rx -= 58;
            if (drawBtn(g, "sl_van", rx - 60, py + 10, 60, 20, 5, "Vanilla", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                headerSeesaw.tap(mx, px + pw * 0.5F, pw * 0.5F);
                if (actions != null) actions.openVanillaList(); return true;
            }
            rx -= 66;
            if (drawBtn(g, "sl_refr", rx - 56, py + 10, 56, 20, 5, "Refresh", 0xFF1A1D2B, ClientState.UI_TEXT, false, mx, my, click)) {
                headerSeesaw.tap(mx, px + pw * 0.5F, pw * 0.5F);
                g.syncServerListFromGame();
                ServerPinger.pingAll(cfg.savedServers, true);
                return true;
            }
            rx -= 62;
            if (drawBtn(g, "sl_dir", rx - 54, py + 10, 54, 20, 5, "Direct", directFormOpen ? accent : 0xFF1A1D2B, directFormOpen ? accentFg : ClientState.UI_TEXT, directFormOpen, mx, my, click)) {
                headerSeesaw.tap(mx, px + pw * 0.5F, pw * 0.5F);
                directFormOpen = !directFormOpen; addFormOpen = false; editingServerId = null; focusedInput = directFormOpen ? 4 : 0;
                if (directFormOpen) formMorph.openFrom(rx - 54, py + 10, 54, 20, 5); else formMorph.close();
                return true;
            }
            rx -= 60;
            if (drawBtn(g, "sl_add", rx - 66, py + 10, 66, 20, 5, "+ Server", accent, accentFg, true, mx, my, click)) {
                headerSeesaw.tap(mx, px + pw * 0.5F, pw * 0.5F);
                if (addFormOpen && editingServerId == null) { addFormOpen = false; formMorph.close(); focusedInput = 0; }
                else {
                    addFormOpen = true; directFormOpen = false; editingServerId = null; editingOrigAddr = null; nameInput = ""; addrInput = ""; focusedInput = 2;
                    formMorph.openFrom(rx - 66, py + 10, 66, 20, 5);
                }
                return true;
            }

            int sbX = px + 132, sbW = Math.max(70, (rx - 72) - sbX);
            boolean sHov = mx >= sbX && mx <= sbX + sbW && my >= py + 10 && my <= py + 30;
            if (!click) {
                g.drawGlassCard(sbX, py + 10, sbW, 20, 5, ClientState.UI_INPUT, focusedInput == 1 ? accent : (sHov ? ClientState.UI_BORDER_HOV : ClientState.getThemeBorder()));
                String stxt = searchQuery.isEmpty() ? (focusedInput == 1 ? "_" : "Search servers...") : trimText(g, searchQuery + (focusedInput == 1 ? "_" : ""), sbW - 14);
                g.text(stxt, sbX + 7, py + 16, searchQuery.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
            } else if (sHov) { g.playClickSound(); focusedInput = 1; return true; }
        } finally {
            headerSeesaw.pop(g, hdrTilt);
        }

        int listTop = py + 48;
        if (addFormOpen || (formMorph.isVisible() && !directFormOpen)) {
            int fy = listTop, fw = pw - 24;
            int[] mr = formMorph.interpolateRect(px + 12, fy, fw, 34, 6);
            if (!click) {
                g.drawGlassCard(mr[0], mr[1], mr[2], mr[3], mr[4], ClientState.getThemeCardBg(), accent);
                if (formMorph.contentAlpha() > 0.2F) g.enableScissor(mr[0], mr[1], mr[0] + mr[2], mr[1] + mr[3]);
            }
            if (click || formMorph.contentAlpha() > 0.2F) {
                int nW = 136, aW = fw - 234;
                boolean nHov = mx >= px + 18 && mx <= px + 18 + nW && my >= fy + 7 && my <= fy + 27;
                boolean aHov = mx >= px + 24 + nW && mx <= px + 24 + nW + aW && my >= fy + 7 && my <= fy + 27;
                if (!click) {
                    g.drawGlassCard(px + 18, fy + 7, nW, 20, 4, ClientState.UI_INPUT, focusedInput == 2 ? accent : ClientState.getThemeBorder());
                    g.text(nameInput.isEmpty() ? (focusedInput == 2 ? "_" : "Server Name...") : trimText(g, nameInput + (focusedInput == 2 ? "_" : ""), nW - 10), px + 23, fy + 13, nameInput.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
                    g.drawGlassCard(px + 24 + nW, fy + 7, aW, 20, 4, ClientState.UI_INPUT, focusedInput == 3 ? accent : ClientState.getThemeBorder());
                    g.text(addrInput.isEmpty() ? (focusedInput == 3 ? "_" : "Address (e.g. mc.hypixel.net)...") : trimText(g, addrInput + (focusedInput == 3 ? "_" : ""), aW - 10), px + 29 + nW, fy + 13, addrInput.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
                } else if (nHov) { focusedInput = 2; return true; }
                else if (aHov) { focusedInput = 3; return true; }
                if (drawBtn(g, "sl_save_new", px + fw - 66, fy + 7, 68, 20, 4, editingServerId != null ? "Update" : "Save", accent, accentFg, true, mx, my, click)) {
                    commitAddOrEdit(g);
                    if (!click) g.disableScissor();
                    return true;
                }
            }
            if (!click && formMorph.contentAlpha() > 0.2F) g.disableScissor();
            listTop += 40;
        } else if (directFormOpen || (formMorph.isVisible() && !addFormOpen)) {
            int fy = listTop, fw = pw - 24;
            int[] mr = formMorph.interpolateRect(px + 12, fy, fw, 34, 6);
            if (!click) {
                g.drawGlassCard(mr[0], mr[1], mr[2], mr[3], mr[4], ClientState.getThemeCardBg(), accent);
                if (formMorph.contentAlpha() > 0.2F) g.enableScissor(mr[0], mr[1], mr[0] + mr[2], mr[1] + mr[3]);
            }
            if (click || formMorph.contentAlpha() > 0.2F) {
                int dW = fw - 98;
                boolean dHov = mx >= px + 18 && mx <= px + 18 + dW && my >= fy + 7 && my <= fy + 27;
                if (!click) {
                    g.drawGlassCard(px + 18, fy + 7, dW, 20, 4, ClientState.UI_INPUT, focusedInput == 4 ? accent : ClientState.getThemeBorder());
                    g.text(directInput.isEmpty() ? (focusedInput == 4 ? "_" : "Direct Connect IP (e.g. play.server.net)...") : trimText(g, directInput + (focusedInput == 4 ? "_" : ""), dW - 10), px + 23, fy + 13, directInput.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
                } else if (dHov) { focusedInput = 4; return true; }
                if (drawBtn(g, "sl_dir_go", px + fw - 68, fy + 7, 70, 20, 4, "Connect", accent, accentFg, true, mx, my, click)) {
                    if (!directInput.trim().isEmpty()) {
                        String addr = directInput.trim();
                        cfg.recordDirectIp(addr);
                        triggerJoin(addr, addr);
                    }
                    if (!click) g.disableScissor();
                    return true;
                }
            }
            if (!click && formMorph.contentAlpha() > 0.2F) g.disableScissor();
            int recCount = cfg.recentDirectIps.size();
            if (recCount > 0) {
                int rx0 = px + 16, ry0 = fy + 38;
                for (int ri = 0; ri < recCount; ri++) {
                    String rip = cfg.recentDirectIps.get(ri);
                    int rw0 = Math.min(120, g.textWidth(rip) + 12);
                    if (rx0 + rw0 > px + pw - 16) break;
                    if (drawBtn(g, "rdip_" + ri, rx0, ry0, rw0, 15, 4, trimText(g, rip, rw0 - 8), 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                        directInput = rip; focusedInput = 4; return true;
                    }
                    rx0 += rw0 + 4;
                }
                listTop += 20;
            }
            listTop += 40;
        }

        List<ClientConfig.ServerEntry> shown = new ArrayList<ClientConfig.ServerEntry>();
        String q = searchQuery.trim().toLowerCase();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < cfg.savedServers.size(); i++) {
                ClientConfig.ServerEntry s = cfg.savedServers.get(i);
                if ((pass == 0) != s.pinned) continue;
                if (!q.isEmpty() && !s.name.toLowerCase().contains(q) && !s.address.toLowerCase().contains(q)) continue;
                shown.add(s);
            }
        }

        int listH = (py + ph - 10) - listTop, rowH = 50, gap = 6, rw = pw - 32;
        int totalH = 0;
        for (int i = 0; i < shown.size(); i++) totalH += rowFold.pushedHeight(i, rowH) + gap;
        maxScrollPx = Math.max(0, totalH - listH);
        scrollPhys.setMaxScroll(maxScrollPx);
        int curScroll = scrollPhys.posInt();
        if (!click) g.enableScissor(px + 10, listTop, px + pw - 12, listTop + listH);

        if (!click && shown.isEmpty()) {
            g.text("No saved servers. Click '+ Server' or 'Direct' above!", px + 18, listTop + 20, ClientState.UI_TEXT_MUTED, false);
        }

        int kebPopX = 0, kebPopY = 0;
        ClientConfig.ServerEntry kebSrv = null;
        int ry = listTop - curScroll;

        for (int i = 0; i < shown.size(); i++) {
            ClientConfig.ServerEntry s = shown.get(i);
            int pushedH = rowFold.pushedHeight(i, rowH);
            if (ry + pushedH >= listTop && ry <= listTop + listH) {
                boolean sel = (i == selectedIdx);
                boolean hov = mx >= px + 12 && mx <= px + 12 + rw && my >= ry && my <= ry + pushedH;
                float ht = animHover("sc_" + s.id, hov);
                ServerPinger.PingInfo pi = ServerPinger.get(s.address);

                boolean fPushed = !click && rowFold.pushFold(g, px + 12, ry, rowH, i);
                try {
                    if (!click) {
                        int cardBg = ClientState.lerpColor(ClientState.getThemeCardBg(), ClientState.getThemeCardHoverBg(), ht);
                        int brd = sel ? accent : ClientState.lerpColor(ClientState.getThemeBorder(), accent, ht * 0.65F);
                        g.drawGlassCard(px + 12, ry, rw, rowH, Math.max(4, menuRad - 2), ClientState.scaleAlpha(cardBg, 0.88), brd);
                        if (sel || hov) g.drawRoundedRect(px + 14, ry + 7, 3, rowH - 14, 2, accent);

                        if (!g.renderServerIcon(s.address, px + 22, ry + 9, 32)) {
                            g.drawRoundedRect(px + 22, ry + 9, 32, 32, 6, ClientState.withAlpha(accent, 38));
                            String ini = s.name.isEmpty() ? "S" : s.name.substring(0, 1).toUpperCase();
                            g.text(ini, px + 38 - g.textWidth(ini) / 2, ry + 21, accent, false);
                        }

                        g.text(s.name + (s.pinned ? " [PIN]" : "") + "  \u2022  " + s.address, px + 62, ry + 9, ClientState.UI_TEXT, false);
                        String liveMotd = g.getLiveServerMotd(s.address);
                        String motdStr = (liveMotd != null && !liveMotd.isEmpty()) ? liveMotd : (pi != null ? pi.motd : "Waiting...");
                        g.text(trimText(g, motdStr, rw - 165), px + 62, ry + 26, ClientState.UI_TEXT_MUTED, false);

                        String pCount = (pi != null && pi.onlineFlag) ? (pi.online + "/" + pi.max) : "--";
                        String pMs = (pi != null && pi.onlineFlag) ? (pi.pingMs + "ms") : (pi != null && pi.pinging ? "..." : "Off");
                        int pCol = (pi != null && pi.onlineFlag) ? (pi.pingMs < 80 ? 0xFF10B981 : (pi.pingMs < 160 ? 0xFFFACC15 : 0xFFEF4444)) : ClientState.UI_TEXT_DIM;
                        g.drawCircleFilled(px + 12 + rw - 120, ry + 12, 3, pCol);
                        g.text(pMs + "  " + pCount, px + 12 + rw - 112, ry + 8, pCol, false);
                        rowFold.drawFoldCrease(g, px + 12, ry, rw, rowH, i);
                    }

                    int btnRight = px + 12 + rw - 8;
                    if (SharedAnimationEngine.isMenuMode("kebab")) {
                        if (drawBtn(g, "sjoin_" + s.id, btnRight - 72, ry + 24, 46, 18, 4, "Join", accent, accentFg, true, mx, my, click)) {
                            triggerJoin(s.name, s.address);
                            if (!click) g.disableScissor();
                            return true;
                        }
                        int kbX = btnRight - 20, kbY = ry + 24;
                        if (s.id.equals(rowKebabServerId)) {
                            kebPopX = kbX; kebPopY = kbY; kebSrv = s;
                        } else {
                            boolean kHov = mx >= kbX && mx <= kbX + 18 && my >= kbY && my <= kbY + 18;
                            if (!click) {
                                g.drawGlassCard(kbX, kbY, 18, 18, 4, kHov ? 0xFF20222E : 0xFF161822, kHov ? accent : ClientState.UI_BORDER);
                                g.drawCircleFilled(kbX + 9, kbY + 5, 1, ClientState.UI_TEXT);
                                g.drawCircleFilled(kbX + 9, kbY + 9, 1, ClientState.UI_TEXT);
                                g.drawCircleFilled(kbX + 9, kbY + 13, 1, ClientState.UI_TEXT);
                            } else if (kHov) {
                                g.playClickSound();
                                rowKebabServerId = s.id;
                                rowKebab.setOpen(true);
                                return true;
                            }
                        }
                    } else {
                        if (drawBtn(g, "sdel_" + s.id, btnRight - 28, ry + 24, 28, 18, 4, "Del", 0xFF3B1A1E, 0xFFFFFFFF, false, mx, my, click)) {
                            cfg.removeServer(s.id); g.removeGameServer(s.address); if (!click) g.disableScissor(); return true;
                        }
                        if (drawBtn(g, "sjoin_" + s.id, btnRight - 74, ry + 24, 42, 18, 4, "Join", accent, accentFg, true, mx, my, click)) {
                            triggerJoin(s.name, s.address); if (!click) g.disableScissor(); return true;
                        }
                        if (drawBtn(g, "sedit_" + s.id, btnRight - 108, ry + 24, 30, 18, 4, "Edit", 0xFF1E2232, ClientState.UI_TEXT, false, mx, my, click)) {
                            addFormOpen = true; directFormOpen = false; editingServerId = s.id; editingOrigAddr = s.address;
                            nameInput = s.name; addrInput = s.address; focusedInput = 2; formMorph.openFrom(btnRight - 108, ry + 24, 30, 18, 4);
                            if (!click) g.disableScissor(); return true;
                        }
                        if (drawBtn(g, "spin_" + s.id, btnRight - 128, ry + 24, 16, 18, 4, s.pinned ? "*" : ".", 0xFF1A1D2B, s.pinned ? accent : ClientState.UI_TEXT_DIM, false, mx, my, click)) {
                            s.pinned = !s.pinned; cfg.save(); if (!click) g.disableScissor(); return true;
                        }
                        if (drawBtn(g, "sdown_" + s.id, btnRight - 148, ry + 24, 16, 18, 4, "v", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                            int rIdx = cfg.savedServers.indexOf(s);
                            if (rIdx >= 0 && rIdx + 1 < cfg.savedServers.size()) {
                                ClientConfig.ServerEntry o = cfg.savedServers.get(rIdx + 1);
                                Collections.swap(cfg.savedServers, rIdx, rIdx + 1); cfg.save(); g.swapGameServers(s.address, o.address);
                            }
                            if (!click) g.disableScissor(); return true;
                        }
                        if (drawBtn(g, "sup_" + s.id, btnRight - 168, ry + 24, 16, 18, 4, "^", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                            int rIdx = cfg.savedServers.indexOf(s);
                            if (rIdx > 0) {
                                ClientConfig.ServerEntry o = cfg.savedServers.get(rIdx - 1);
                                Collections.swap(cfg.savedServers, rIdx, rIdx - 1); cfg.save(); g.swapGameServers(s.address, o.address);
                            }
                            if (!click) g.disableScissor(); return true;
                        }
                        if (drawBtn(g, "scpy_" + s.id, btnRight - 204, ry + 24, 32, 18, 4, "Copy", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                            g.setClipboardText(s.address); ClientState.triggerToast("Copied " + s.address); if (!click) g.disableScissor(); return true;
                        }
                    }

                    if (click && hov && !rowKebab.isOpen()) {
                        g.playClickSound();
                        rowTrail.moveTo(px + 20, ry + rowH * 0.5F, accent);
                        long nowMs = System.currentTimeMillis();
                        if (i == lastClickedIdx && (nowMs - lastClickTimeMs) < 380L) {
                            triggerJoin(s.name, s.address);
                            return true;
                        }
                        lastClickedIdx = i; lastClickTimeMs = nowMs; selectedIdx = i; focusedInput = 0;
                        return true;
                    }
                } finally {
                    if (fPushed) g.popTransform();
                }
            }
            ry += pushedH + gap;
        }
        if (!click) {
            rowTrail.render(g);
            g.disableScissor();
        }
        if (kebSrv != null) {
            String pick = rowKebab.renderOrClick(g, kebPopX, kebPopY, 18, 18, 118, true, mx, my, click, accent, menuRad);
            if (!rowKebab.isOpen()) rowKebabServerId = null;
            if (click && pick != null) {
                if ("rk_edit".equals(pick)) {
                    addFormOpen = true; directFormOpen = false;
                    editingServerId = kebSrv.id; editingOrigAddr = kebSrv.address;
                    nameInput = kebSrv.name; addrInput = kebSrv.address; focusedInput = 2;
                    formMorph.openFrom(kebPopX - 40, kebPopY, 60, 20, 5);
                } else if ("rk_copy".equals(pick)) {
                    g.setClipboardText(kebSrv.address);
                    ClientState.triggerToast("Copied " + kebSrv.address);
                } else if ("rk_pin".equals(pick)) {
                    kebSrv.pinned = !kebSrv.pinned; cfg.save();
                } else if ("rk_up".equals(pick)) {
                    int rIdx = cfg.savedServers.indexOf(kebSrv);
                    if (rIdx > 0) {
                        ClientConfig.ServerEntry o = cfg.savedServers.get(rIdx - 1);
                        Collections.swap(cfg.savedServers, rIdx, rIdx - 1); cfg.save();
                        g.swapGameServers(kebSrv.address, o.address);
                    }
                } else if ("rk_dn".equals(pick)) {
                    int rIdx = cfg.savedServers.indexOf(kebSrv);
                    if (rIdx >= 0 && rIdx + 1 < cfg.savedServers.size()) {
                        ClientConfig.ServerEntry o = cfg.savedServers.get(rIdx + 1);
                        Collections.swap(cfg.savedServers, rIdx, rIdx + 1); cfg.save();
                        g.swapGameServers(kebSrv.address, o.address);
                    }
                } else if ("rk_del".equals(pick)) {
                    cfg.removeServer(kebSrv.id); g.removeGameServer(kebSrv.address);
                }
                rowKebabServerId = null;
                return true;
            }
        }
        if (!click) scrollPhys.drawThumb(g, px + pw - 10, listTop, 4, listH, totalH, ClientState.UI_BORDER, accent);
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
            g.drawRoundedRect(x, y, w, h, rad, ClientState.lerpColor(bg, ClientState.brightenArgb(bg, solidAccent ? -20 : 18), animHover(id, hov)));
            g.text(txt, x + (w - g.textWidth(txt)) / 2, y + (h - 7) / 2, fg, false);
        }
        if (hov && click) { g.playClickSound(); return true; }
        return false;
    }
}