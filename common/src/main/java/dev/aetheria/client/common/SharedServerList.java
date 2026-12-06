package dev.aetheria.client.common;

import java.util.*;

public class SharedServerList {
    public interface HostActions {
        void back();
        void openVanillaList();
        void joinServer(String address);
    }

    private String searchQuery = "", nameInput = "", addrInput = "", directInput = "";
    private int focusedInput = 0; // 0=none, 1=search, 2=name, 3=addr, 4=direct
    private boolean addFormOpen = false, directFormOpen = false;
    private int selectedIdx = -1;
    private float scrollPx = 0.0F, targetScrollPx = 0.0F;
    private int maxScrollPx = 0;
    private final long openedNs = System.nanoTime();
    private long lastFrameNs = System.nanoTime(), lastClickTimeMs = 0L, joinStartMs = 0L;
    private int lastClickedIdx = -1;
    private String joiningAddress = null, joiningName = null;
    private final Map<String, Float> hoverAnim = new HashMap<String, Float>();
    private float frameDt = 0.016F;

    public SharedServerList() {
        ServerPinger.pingAll(ClientConfig.get().savedServers, false);
    }

    public boolean isInputFocused() { return focusedInput != 0; }

    public void render(UiBridge.UiDraw g, int sw, int sh, int mx, int my, HostActions actions) {
        long now = System.nanoTime();
        frameDt = Math.min(0.05F, Math.max(0.001F, (now - lastFrameNs) / 1_000_000_000.0F));
        lastFrameNs = now;

        if (joiningAddress != null) {
            long elapsedMs = System.currentTimeMillis() - joinStartMs;
            if (elapsedMs >= 260L) {
                String addr = joiningAddress;
                joiningAddress = null;
                if (actions != null) actions.joinServer(addr);
                return;
            }
        }

        ClientConfig cfg = ClientConfig.get();
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        boolean anim = cfg.getBool("ui_animations", true);
        if (anim) scrollPx += (targetScrollPx - scrollPx) * Math.min(1.0F, frameDt * 18.0F);
        else scrollPx = targetScrollPx;

        float openT = anim ? Math.min(1.0F, (now - openedNs) / 220_000_000.0F) : 1.0F;
        float ease = 1.0F - (float) Math.pow(1.0F - openT, 3);
        float scale = joiningAddress != null ? (1.0F + 0.04F * Math.min(1.0F, (System.currentTimeMillis() - joinStartMs) / 260.0F)) : (0.94F + 0.06F * ease);

        g.fill(0, 0, sw, sh, ClientState.withAlpha(0xFF06070B, Math.round(215 * ease)));

        if (Math.abs(scale - 1.0F) > 0.002F) {
            g.pushTransform((sw / 2.0F) * (1.0F - scale), (sh / 2.0F) * (1.0F - scale), scale);
            handleFrame(g, sw, sh, mx, my, false, actions, accent, accentFg, ease);
            g.popTransform();
        } else {
            handleFrame(g, sw, sh, mx, my, false, actions, accent, accentFg, ease);
        }

        if (joiningAddress != null) {
            float jp = Math.min(1.0F, (System.currentTimeMillis() - joinStartMs) / 260.0F);
            g.fill(0, 0, sw, sh, ClientState.withAlpha(0xFF05060A, Math.round(jp * 190.0F)));
            int cw = 240, ch = 54, cx = (sw - cw) / 2, cy = (sh - ch) / 2;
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
        targetScrollPx = Math.max(0.0F, Math.min(maxScrollPx, targetScrollPx - (float) (scrollY * 36.0)));
        return true;
    }

    public boolean keyPressed(boolean isBackspace, boolean isEscape, boolean isEnter, HostActions actions) {
        if (isEscape) {
            if (focusedInput != 0) { focusedInput = 0; return true; }
            if (addFormOpen) { addFormOpen = false; return true; }
            if (directFormOpen) { directFormOpen = false; return true; }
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
                if (!addrInput.trim().isEmpty()) {
                    ClientConfig.get().addServer(nameInput.trim(), addrInput.trim());
                    ServerPinger.pingAsync(addrInput.trim(), true);
                    nameInput = ""; addrInput = ""; addFormOpen = false; focusedInput = 0;
                }
                return true;
            }
            if (focusedInput == 4 && !directInput.trim().isEmpty()) {
                triggerJoin(directInput.trim(), directInput.trim());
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

    private void resetScroll() { scrollPx = 0.0F; targetScrollPx = 0.0F; }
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

    private boolean handleFrame(UiBridge.UiDraw g, int sw, int sh, int mx, int my, boolean click, HostActions actions, int accent, int accentFg, float ease) {
        ClientConfig cfg = ClientConfig.get();
        int menuRad = Math.max(4, Math.min(18, (int) Math.round(cfg.getDouble("ui_menu_rounding", 8.0))));
        int pw = Math.min(620, sw - 24), ph = Math.min(390, sh - 24);
        int px = (sw - pw) / 2, py = (sh - ph) / 2;

        if (!click) {
            g.drawGlassCard(px, py, pw, ph, menuRad, ClientState.withAlpha(ClientState.getThemePanelRgb(), 242), ClientState.getThemeBorder());
            g.drawRoundedRect(px + 1, py + 1, pw - 2, 39, Math.max(2, menuRad - 1), ClientState.getThemeHeaderBg());
            g.fill(px + 1, py + 40, px + pw - 1, py + 41, ClientState.getThemeBorder());
            g.text("AETHERIA SERVERS", px + 14, py + 15, ClientState.UI_TEXT, false);
        }

        int rx = px + pw - 10;
        if (drawBtn(g, "sl_back", rx - 56, py + 10, 56, 20, 5, "Back", 0xFF28181D, 0xFFFFFFFF, false, mx, my, click)) {
            if (actions != null) actions.back(); return true;
        }
        rx -= 62;
        if (drawBtn(g, "sl_van", rx - 66, py + 10, 66, 20, 5, "Vanilla", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
            if (actions != null) actions.openVanillaList(); return true;
        }
        rx -= 72;
        if (drawBtn(g, "sl_refr", rx - 58, py + 10, 58, 20, 5, "Refresh", 0xFF1A1D2B, ClientState.UI_TEXT, false, mx, my, click)) {
            ServerPinger.pingAll(cfg.savedServers, true); return true;
        }
        rx -= 64;
        if (drawBtn(g, "sl_dir", rx - 56, py + 10, 56, 20, 5, "Direct", directFormOpen ? accent : 0xFF1A1D2B, directFormOpen ? accentFg : ClientState.UI_TEXT, directFormOpen, mx, my, click)) {
            directFormOpen = !directFormOpen; addFormOpen = false; focusedInput = directFormOpen ? 4 : 0; return true;
        }
        rx -= 62;
        if (drawBtn(g, "sl_add", rx - 68, py + 10, 68, 20, 5, "+ Server", accent, accentFg, true, mx, my, click)) {
            addFormOpen = !addFormOpen; directFormOpen = false; focusedInput = addFormOpen ? 2 : 0; return true;
        }

        // Search Bar
        int sbX = px + 126, sbW = Math.max(70, (rx - 74) - sbX);
        boolean sHov = mx >= sbX && mx <= sbX + sbW && my >= py + 10 && my <= py + 30;
        if (!click) {
            g.drawGlassCard(sbX, py + 10, sbW, 20, 5, ClientState.UI_INPUT, focusedInput == 1 ? accent : (sHov ? ClientState.UI_BORDER_HOV : ClientState.getThemeBorder()));
            String stxt = searchQuery.isEmpty() ? (focusedInput == 1 ? "_" : "Search servers...") : trimText(g, searchQuery + (focusedInput == 1 ? "_" : ""), sbW - 14);
            g.text(stxt, sbX + 7, py + 16, searchQuery.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
        } else if (sHov) { g.playClickSound(); focusedInput = 1; return true; }

        int listTop = py + 48;
        if (addFormOpen) {
            int fy = listTop, fw = pw - 24;
            if (!click) g.drawGlassCard(px + 12, fy, fw, 32, 6, ClientState.getThemeCardBg(), accent);
            int nW = 140, aW = fw - 230;
            boolean nHov = mx >= px + 18 && mx <= px + 18 + nW && my >= fy + 6 && my <= fy + 26;
            boolean aHov = mx >= px + 24 + nW && mx <= px + 24 + nW + aW && my >= fy + 6 && my <= fy + 26;
            if (!click) {
                g.drawGlassCard(px + 18, fy + 6, nW, 20, 4, ClientState.UI_INPUT, focusedInput == 2 ? accent : ClientState.getThemeBorder());
                g.text(nameInput.isEmpty() ? (focusedInput == 2 ? "_" : "Server Name...") : trimText(g, nameInput + (focusedInput == 2 ? "_" : ""), nW - 10), px + 23, fy + 12, nameInput.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
                g.drawGlassCard(px + 24 + nW, fy + 6, aW, 20, 4, ClientState.UI_INPUT, focusedInput == 3 ? accent : ClientState.getThemeBorder());
                g.text(addrInput.isEmpty() ? (focusedInput == 3 ? "_" : "Address (e.g. mc.hypixel.net)...") : trimText(g, addrInput + (focusedInput == 3 ? "_" : ""), aW - 10), px + 29 + nW, fy + 12, addrInput.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
            } else if (nHov) { focusedInput = 2; return true; }
            else if (aHov) { focusedInput = 3; return true; }
            if (drawBtn(g, "sl_save_new", px + fw - 58, fy + 6, 62, 20, 4, "Save", accent, accentFg, true, mx, my, click)) {
                if (!addrInput.trim().isEmpty()) {
                    cfg.addServer(nameInput.trim(), addrInput.trim());
                    ServerPinger.pingAsync(addrInput.trim(), true);
                    nameInput = ""; addrInput = ""; addFormOpen = false; focusedInput = 0;
                }
                return true;
            }
            listTop += 38;
        } else if (directFormOpen) {
            int fy = listTop, fw = pw - 24;
            if (!click) g.drawGlassCard(px + 12, fy, fw, 32, 6, ClientState.getThemeCardBg(), accent);
            int dW = fw - 96;
            boolean dHov = mx >= px + 18 && mx <= px + 18 + dW && my >= fy + 6 && my <= fy + 26;
            if (!click) {
                g.drawGlassCard(px + 18, fy + 6, dW, 20, 4, ClientState.UI_INPUT, focusedInput == 4 ? accent : ClientState.getThemeBorder());
                g.text(directInput.isEmpty() ? (focusedInput == 4 ? "_" : "Direct Connect IP (e.g. play.server.net)...") : trimText(g, directInput + (focusedInput == 4 ? "_" : ""), dW - 10), px + 23, fy + 12, directInput.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
            } else if (dHov) { focusedInput = 4; return true; }
            if (drawBtn(g, "sl_dir_go", px + fw - 66, fy + 6, 70, 20, 4, "Connect", accent, accentFg, true, mx, my, click)) {
                if (!directInput.trim().isEmpty()) triggerJoin(directInput.trim(), directInput.trim());
                return true;
            }
            listTop += 38;
        }

        List<ClientConfig.ServerEntry> shown = new ArrayList<ClientConfig.ServerEntry>();
        String q = searchQuery.trim().toLowerCase();
        for (int i = 0; i < cfg.savedServers.size(); i++) {
            ClientConfig.ServerEntry s = cfg.savedServers.get(i);
            if (!q.isEmpty() && !s.name.toLowerCase().contains(q) && !s.address.toLowerCase().contains(q)) continue;
            shown.add(s);
        }

        int listH = (py + ph - 10) - listTop, rowH = 48, gap = 6, rw = pw - 32;
        int totalH = Math.max(0, shown.size() * (rowH + gap) - gap);
        maxScrollPx = Math.max(0, totalH - listH);
        if (targetScrollPx > maxScrollPx) targetScrollPx = maxScrollPx;
        int curScroll = Math.round(scrollPx);

        if (!click && shown.isEmpty()) {
            g.text("No saved servers. Click '+ Server' above to add your favorite servers!", px + 18, listTop + 20, ClientState.UI_TEXT_MUTED, false);
        }

        long elapsedMs = (System.nanoTime() - openedNs) / 1_000_000L;
        for (int i = 0; i < shown.size(); i++) {
            ClientConfig.ServerEntry s = shown.get(i);
            int baseRy = listTop + i * (rowH + gap) - curScroll;
            if (baseRy + rowH < listTop || baseRy > listTop + listH) continue;

            // Staggered OneClient-style card entrance transition
            float cardT = cfg.getBool("ui_animations", true)
                ? Math.max(0.0F, Math.min(1.0F, (elapsedMs - i * 28L) / 180.0F))
                : 1.0F;
            float cardEase = 1.0F - (float) Math.pow(1.0F - cardT, 3);
            int slideOffY = Math.round((1.0F - cardEase) * 14.0F);
            int ry = baseRy + slideOffY;
            if (ry < listTop || ry + rowH > listTop + listH) continue;

            boolean sel = (i == selectedIdx);
            boolean hov = mx >= px + 12 && mx <= px + 12 + rw && my >= ry && my <= ry + rowH;
            float ht = animHover("sc_" + s.id, hov);
            ServerPinger.PingInfo pi = ServerPinger.get(s.address);

            if (!click) {
                int cardBg = ClientState.lerpColor(ClientState.getThemeCardBg(), ClientState.getThemeCardHoverBg(), ht);
                int brd = sel ? accent : ClientState.lerpColor(ClientState.getThemeBorder(), accent, ht * 0.65F);
                g.drawGlassCard(px + 12, ry, rw, rowH, Math.max(4, menuRad - 2), ClientState.scaleAlpha(cardBg, cardEase), ClientState.scaleAlpha(brd, cardEase));
                if (sel || hov) g.drawRoundedRect(px + 14, ry + 7, 3, rowH - 14, 2, accent);

                // Server initial icon badge
                g.drawRoundedRect(px + 22, ry + 8, 32, 32, 6, ClientState.withAlpha(accent, 38));
                String ini = s.name.isEmpty() ? "S" : s.name.substring(0, 1).toUpperCase();
                g.text(ini, px + 38 - g.textWidth(ini) / 2, ry + 20, accent, false);

                // Title + Address + MOTD
                g.text(s.name + "  \u2022  " + s.address, px + 62, ry + 10, ClientState.UI_TEXT, false);
                String motdStr = pi != null ? pi.motd : "Waiting...";
                g.text(trimText(g, motdStr, rw - 235), px + 62, ry + 26, ClientState.UI_TEXT_MUTED, false);

                // Live ping & player count badge
                String pCount = (pi != null && pi.onlineFlag) ? (pi.online + "/" + pi.max) : "--";
                String pMs = (pi != null && pi.onlineFlag) ? (pi.pingMs + "ms") : (pi != null && pi.pinging ? "..." : "Off");
                int pCol = (pi != null && pi.onlineFlag) ? (pi.pingMs < 80 ? 0xFF10B981 : (pi.pingMs < 160 ? 0xFFFACC15 : 0xFFEF4444)) : ClientState.UI_TEXT_DIM;
                g.drawCircleFilled(px + 12 + rw - 160, ry + 14, 3, pCol);
                g.text(pMs + "  " + pCount, px + 12 + rw - 152, ry + 10, pCol, false);
            }

            int btnRight = px + 12 + rw - 10;
            if (drawBtn(g, "sdel_" + s.id, btnRight - 28, ry + 22, 28, 18, 4, "Del", 0xFF3B1A1E, 0xFFFFFFFF, false, mx, my, click)) {
                cfg.removeServer(s.id); return true;
            }
            if (drawBtn(g, "sjoin_" + s.id, btnRight - 78, ry + 22, 46, 18, 4, "Join", accent, accentFg, true, mx, my, click)) {
                triggerJoin(s.name, s.address); return true;
            }
            if (drawBtn(g, "sdown_" + s.id, btnRight - 98, ry + 22, 16, 18, 4, "v", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                int realIdx = cfg.savedServers.indexOf(s);
                if (realIdx >= 0 && realIdx + 1 < cfg.savedServers.size()) { Collections.swap(cfg.savedServers, realIdx, realIdx + 1); cfg.save(); }
                return true;
            }
            if (drawBtn(g, "sup_" + s.id, btnRight - 116, ry + 22, 16, 18, 4, "^", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                int realIdx = cfg.savedServers.indexOf(s);
                if (realIdx > 0) { Collections.swap(cfg.savedServers, realIdx, realIdx - 1); cfg.save(); }
                return true;
            }

            if (click && hov) {
                g.playClickSound();
                long nowMs = System.currentTimeMillis();
                if (i == lastClickedIdx && (nowMs - lastClickTimeMs) < 380L) {
                    triggerJoin(s.name, s.address);
                    return true;
                }
                lastClickedIdx = i;
                lastClickTimeMs = nowMs;
                selectedIdx = i;
                focusedInput = 0;
                return true;
            }
        }

        if (!click && maxScrollPx > 0) {
            int sbBarX = px + pw - 10, sbBarH = listH;
            g.drawRoundedRect(sbBarX, listTop, 4, sbBarH, 2, ClientState.UI_BORDER);
            int th = Math.max(18, (sbBarH * sbBarH) / Math.max(1, totalH));
            int ty = listTop + (int) Math.round(((sbBarH - th) * (double) curScroll) / Math.max(1, maxScrollPx));
            g.drawRoundedRect(sbBarX, ty, 4, th, 2, accent);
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
            g.drawRoundedRect(x, y, w, h, rad, ClientState.lerpColor(bg, ClientState.brightenArgb(bg, solidAccent ? -20 : 18), animHover(id, hov)));
            g.text(txt, x + (w - g.textWidth(txt)) / 2, y + (h - 7) / 2, fg, false);
        }
        if (hov && click) { g.playClickSound(); return true; }
        return false;
    }
}