package dev.aetheria.client.common;

import java.util.*;

public final class SharedChatFeatures {
    public interface ChatHost {
        void insertIntoChatInput(String text);
        void sendOrRun(String text);
        void openChatModSettings();
    }

    private static final String[] EMOJI_CATS = {"Faces", "Combat", "Nature", "Symbols"};
    private static final String[][] EMOJIS = {
        {"\u263A", "\uD83D\uDE04", "\uD83D\uDE0E", "\uD83D\uDE02", "\uD83D\uDE2D", "\uD83D\uDE21", "\uD83E\uDD14", "\uD83D\uDC4D", "\uD83D\uDC4B", "\uD83D\uDC40"},
        {"\u2694", "\uD83D\uDEE1", "\uD83D\uDC80", "\uD83D\uDD25", "\u26A1", "\uD83D\uDCAF", "\uD83D\uDC51", "\uD83C\uDFC6", "\uD83D\uDCA5", "\u2620"},
        {"\uD83C\uDF38", "\uD83C\uDF40", "\u2600", "\uD83C\uDF19", "\u2744", "\uD83C\uDF0A", "\uD83D\uDC8E", "\uD83C\uDF32", "\uD83E\uDD8B", "\uD83D\uDC3E"},
        {"\u2764", "\u2605", "\u2728", "\u2714", "\u2718", "\u26A0", "\u279C", "\u2022", "\u266A", "\u221E"}
    };

    private static boolean emojiPickerOpen = false, movingChat = false;
    private static int emojiCatIdx = 0;
    private static double dragStartMx = 0, dragStartMy = 0, dragOrigX = 0.008, dragOrigY = 0.915;

    private static final SharedAnimationEngine.CardExpandTransition emojiExpand = new SharedAnimationEngine.CardExpandTransition();
    private static final SharedAnimationEngine.SlidingTabBar emojiTabPill = new SharedAnimationEngine.SlidingTabBar(false);
    private static final SharedAnimationEngine.TextFieldGlowController shareInputGlow = new SharedAnimationEngine.TextFieldGlowController();
    private static final SharedAnimationEngine.HoverScaleHelper hoverScale = new SharedAnimationEngine.HoverScaleHelper();
    private static float chatFrameDt = 0.016F, shareFrameDt = 0.016F;

    private static ClientConfig.Waypoint shareTargetWp = null;
    private static String shareRecipient = "", shareSearch = "", shareStatusMsg = "";
    private static boolean shareSearchFocused = false, shareIncludeName = true, shareIncludeDim = true, sharePublicMode = false;
    private static long shareStatusUntilMs = 0L, lastShareAnimNs = System.nanoTime(), lastChatAnimNs = System.nanoTime();
    private static final SharedScrollPhysics sharePlayerScroll = new SharedScrollPhysics();

    private SharedChatFeatures() {}

    public static boolean isEmojiPickerOpen() { return emojiPickerOpen; }
    public static void closeEmojiPicker() { emojiPickerOpen = false; emojiExpand.close(); }
    public static boolean isShareModalOpen() { return shareTargetWp != null; }
    public static boolean isShareInputFocused() { return shareTargetWp != null && shareSearchFocused; }

    public static void openShareModal(ClientConfig.Waypoint wp) {
        shareTargetWp = wp;
        shareSearchFocused = false;
        shareSearch = "";
        shareStatusMsg = "";
        sharePlayerScroll.reset();
    }

    public static void closeShareModal() {
        shareTargetWp = null;
        shareSearchFocused = false;
    }

    public static String buildSharePayload(ClientConfig.Waypoint wp) {
        if (wp == null) return "";
        StringBuilder sb = new StringBuilder();
        if (shareIncludeName && wp.name != null && !wp.name.isEmpty()) {
            sb.append("[WP: ").append(wp.name).append("] ");
        }
        sb.append("X: ").append(wp.x).append(", Y: ").append(wp.y).append(", Z: ").append(wp.z);
        if (shareIncludeDim && wp.dimension != null && !wp.dimension.isEmpty()) {
            sb.append(" (").append(wp.dimension.replace("minecraft:", "").replace('_', ' ')).append(")");
        }
        return sb.toString();
    }

    public static void renderShareModal(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, int mx, int my) {
        if (shareTargetWp == null) return;
        long now = System.nanoTime();
        float dt = Math.min(0.05F, Math.max(0.001F, (now - lastShareAnimNs) / 1_000_000_000.0F));
        lastShareAnimNs = now;
        shareFrameDt = dt;
        sharePlayerScroll.step(dt, ClientConfig.get().cachedUiAnims);
        handleShareModalFrame(g, d, sw, sh, mx, my, false);
    }

    public static boolean mouseClickedShareModal(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, double mx, double my, int btn) {
        if (shareTargetWp == null) return false;
        if (btn != 0) return true;
        return handleShareModalFrame(g, d, sw, sh, (int) mx, (int) my, true);
    }

    public static boolean mouseScrolledShareModal(double scrollY) {
        if (shareTargetWp == null || scrollY == 0.0) return false;
        sharePlayerScroll.onWheel(scrollY, ClientConfig.get().cachedUiAnims);
        return true;
    }

    public static boolean keyPressedShareModal(boolean isBackspace, boolean isEscape, boolean isEnter, UiBridge.UiDraw g) {
        if (shareTargetWp == null) return false;
        if (isEscape) { closeShareModal(); return true; }
        if (shareSearchFocused) {
            if (isBackspace && shareSearch.length() > 0) {
                shareSearch = shareSearch.substring(0, shareSearch.length() - 1);
                sharePlayerScroll.reset();
                return true;
            }
            if (isEnter && !shareSearch.trim().isEmpty()) {
                shareRecipient = shareSearch.trim();
                sharePublicMode = false;
                dispatchShare(g, shareRecipient);
                return true;
            }
            return true;
        }
        return false;
    }

    public static boolean charTypedShareModal(char ch) {
        if (shareTargetWp == null || !shareSearchFocused) return false;
        if (ch >= 33 && ch <= 126 && shareSearch.length() < 20) {
            shareSearch += ch;
            sharePlayerScroll.reset();
        }
        return true;
    }

    private static void dispatchShare(UiBridge.UiDraw g, String targetPlayer) {
        if (shareTargetWp == null || g == null) return;
        String payload = buildSharePayload(shareTargetWp);
        if (sharePublicMode || "__PUBLIC__".equals(targetPlayer)) {
            g.sendChatMessage(payload);
            closeShareModal();
        } else {
            String rec = targetPlayer == null ? "" : targetPlayer.trim();
            if (rec.isEmpty()) {
                shareStatusMsg = "Click a player from the list to send /msg!";
                shareStatusUntilMs = System.currentTimeMillis() + 2200L;
                return;
            }
            g.sendChatMessage("/msg " + rec + " " + payload);
            closeShareModal();
        }
    }

    private static boolean handleShareModalFrame(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, int mx, int my, boolean click) {
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        int pw = Math.min(430, sw - 20), ph = Math.min(316, sh - 20);
        int px = (sw - pw) / 2, py = (sh - ph) / 2;
        if (click && (mx < px || mx > px + pw || my < py || my > py + ph)) {
            closeShareModal();
            return true;
        }

        int wpCol = ClientState.parseHexColor(shareTargetWp.color, accent);
        if (!click) {
            g.fill(0, 0, sw, sh, 0x82000000);
            g.drawSoftShadow(px, py, pw, ph, 10);
            g.drawGlassCard(px, py, pw, ph, 10, 0xF510121A, accent);
            g.drawCircleFilled(px + 18, py + 17, 5, wpCol);
            g.text("Share Waypoint: " + shareTargetWp.name, px + 28, py + 13, ClientState.UI_TEXT, false);
        }
        if (miniBtn(g, px + pw - 24, py + 9, 16, 16, "x", 0xFF3B1A1E, 0xFFFFFFFF, mx, my, click)) {
            closeShareModal(); return true;
        }

        int sy = py + 34, inW = pw - 144;
        boolean sHov = mx >= px + 12 && mx <= px + 12 + inW && my >= sy && my <= sy + 20;
        if (!click) {
            shareInputGlow.drawInputBox(g, "share_search", px + 12, sy, inW, 20, 5, shareSearchFocused, accent, shareFrameDt);
            String disp = shareSearch.isEmpty() ? (shareSearchFocused ? "_" : "Search online players (or type username)...") : (shareSearch + (shareSearchFocused ? "_" : ""));
            g.text(trim(g, disp, inW - 24), px + 18, sy + 6, shareSearch.isEmpty() && !shareSearchFocused ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
            if (!shareSearch.isEmpty()) g.drawVectorGlyph("glyph_cross", px + 12 + inW - 9.0F, sy + 10.0F, 7.0F, 0.0F, ClientState.UI_TEXT_MUTED);
        } else if (sHov) {
            g.playClickSound();
            if (!shareSearch.isEmpty() && mx >= px + 12 + inW - 18) { shareSearch = ""; sharePlayerScroll.reset(); }
            shareSearchFocused = true; return true;
        } else {
            shareSearchFocused = false;
        }

        if (miniBtn(g, px + 16 + inW, sy, 116, 20, "Send Public Chat", sharePublicMode ? accent : 0xFF182230, sharePublicMode ? accentFg : ClientState.UI_TEXT, mx, my, click)) {
            sharePublicMode = true; dispatchShare(g, "__PUBLIC__"); return true;
        }

        List<String> players = new ArrayList<String>();
        String self = g.currentUsername();
        String q = shareSearch.trim().toLowerCase();
        String[] raw = (d != null) ? d.onlinePlayerNames() : null;
        if ((raw == null || raw.length == 0) && g != null) raw = g.onlinePlayerNames();
        if (raw != null) {
            for (int i = 0; i < raw.length; i++) {
                String pn = raw[i];
                if (pn == null || pn.isEmpty() || pn.equalsIgnoreCase(self)) continue;
                if (!q.isEmpty() && !pn.toLowerCase().contains(q)) continue;
                players.add(pn);
            }
        }
        boolean showManual = !q.isEmpty() && !players.contains(shareSearch.trim());

        if (!click) {
            g.text("Online Players (" + players.size() + ")", px + 14, py + 58, ClientState.UI_TEXT_MUTED, false);
        }
        int listY = py + 69, listH = ph - 155, rowH = 28, gap = 4, rw = pw - 32;
        int totalRows = players.size() + (showManual ? 1 : 0);
        int totalH = Math.max(0, totalRows * (rowH + gap) - gap);
        sharePlayerScroll.setMaxScroll(Math.max(0, totalH - listH));
        int curS = sharePlayerScroll.posInt();

        if (!click) g.enableScissor(px + 10, listY, px + pw - 10, listY + listH);
        if (!click && totalRows == 0) {
            g.text("No other online players visible (Singleplayer / empty server).", px + 18, listY + 14, ClientState.UI_TEXT_MUTED, false);
            g.text("Type a username above or click 'Send Public Chat'!", px + 18, listY + 28, ClientState.UI_TEXT_DIM, false);
        }

        int rIdx = 0;
        if (showManual) {
            String manualName = shareSearch.trim();
            int ry = listY + (rIdx++) * (rowH + gap) - curS;
            if (ry + rowH >= listY && ry <= listY + listH) {
                if (!click) {
                    g.drawGlassCard(px + 12, ry, rw, rowH, 5, 0xFF171A26, accent);
                    g.drawPlayerHead(manualName, "", px + 18, ry + 6, 16);
                    g.text("Custom: " + manualName, px + 40, ry + 10, ClientState.UI_TEXT, false);
                }
                if (miniBtn(g, px + 12 + rw - 74, ry + 5, 68, 18, "Send /msg", accent, accentFg, mx, my, click)) {
                    sharePublicMode = false; shareRecipient = manualName; dispatchShare(g, manualName); return true;
                }
            }
        }

        for (int i = 0; i < players.size(); i++) {
            String pn = players.get(i);
            int ry = listY + (rIdx++) * (rowH + gap) - curS;
            if (ry + rowH < listY || ry > listY + listH) continue;
            boolean sel = !sharePublicMode && pn.equalsIgnoreCase(shareRecipient);
            boolean hov = mx >= px + 12 && mx <= px + 12 + rw && my >= Math.max(listY, ry) && my <= Math.min(listY + listH, ry + rowH);
            if (!click) {
                g.drawGlassCard(px + 12, ry, rw, rowH, 5, sel ? 0xFF1D2232 : (hov ? 0xFF191C28 : 0xFF141620), sel ? accent : ClientState.UI_BORDER);
                g.drawPlayerHead(pn, "", px + 18, ry + 6, 16);
                g.text(pn, px + 40, ry + 10, sel ? accent : ClientState.UI_TEXT, false);
            }
            if (miniBtn(g, px + 12 + rw - 74, ry + 5, 68, 18, "Send /msg", sel ? accent : 0xFF1E2638, sel ? accentFg : ClientState.UI_TEXT, mx, my, click)) {
                sharePublicMode = false; shareRecipient = pn; dispatchShare(g, pn); return true;
            }
            if (click && hov) {
                g.playClickSound(); sharePublicMode = false; shareRecipient = pn; return true;
            }
        }
        if (!click) {
            g.disableScissor();
            sharePlayerScroll.drawThumb(g, px + pw - 12, listY, 4, listH, totalH, ClientState.UI_BORDER, accent);
        }

        int oy = py + ph - 80;
        if (miniBtn(g, px + 12, oy, 118, 18, "Name: " + (shareIncludeName ? "ON" : "OFF"), shareIncludeName ? ClientState.withAlpha(accent, 42) : 0xFF181A24, ClientState.UI_TEXT, mx, my, click)) {
            shareIncludeName = !shareIncludeName; return true;
        }
        if (miniBtn(g, px + 136, oy, 134, 18, "Dimension: " + (shareIncludeDim ? "ON" : "OFF"), shareIncludeDim ? ClientState.withAlpha(accent, 42) : 0xFF181A24, ClientState.UI_TEXT, mx, my, click)) {
            shareIncludeDim = !shareIncludeDim; return true;
        }

        int pvy = py + ph - 56;
        String cmdPrev = sharePublicMode ? buildSharePayload(shareTargetWp) : ("/msg " + (shareRecipient.trim().isEmpty() ? "<pick player>" : shareRecipient.trim()) + " " + buildSharePayload(shareTargetWp));
        if (!click) {
            g.drawGlassCard(px + 12, pvy, pw - 24, 20, 5, 0xFF0C0E14, ClientState.UI_BORDER);
            g.text(trim(g, cmdPrev, pw - 36), px + 18, pvy + 6, accent, false);
            if (System.currentTimeMillis() < shareStatusUntilMs && !shareStatusMsg.isEmpty()) {
                g.text(shareStatusMsg, px + 14, py + ph - 22, 0xFFFCA5A5, false);
            }
        }

        if (miniBtn(g, px + pw - 190, py + ph - 30, 82, 22, "Copy Text", 0xFF1E2232, ClientState.UI_TEXT, mx, my, click)) {
            g.setClipboardText(buildSharePayload(shareTargetWp));
            shareStatusMsg = "Copied!"; shareStatusUntilMs = System.currentTimeMillis() + 1800L;
            return true;
        }
        if (miniBtn(g, px + pw - 102, py + ph - 30, 90, 22, "Send /msg", accent, accentFg, mx, my, click)) {
            dispatchShare(g, shareRecipient);
            return true;
        }
        return true;
    }

    private static int getBarX(int sw) {
        ClientConfig.HudModule cb = ClientConfig.get().hudModules.get("chat_box");
        int x = cb != null ? (int) Math.round(cb.x * sw) : 4;
        return Math.max(4, Math.min(Math.max(4, sw - 280), x));
    }

    public static void renderChatScreenOverlay(UiBridge.UiDraw g, int sw, int sh, int mx, int my) {
        long now = System.nanoTime();
        float dt = Math.min(0.05F, Math.max(0.001F, (now - lastChatAnimNs) / 1_000_000_000.0F));
        lastChatAnimNs = now;
        chatFrameDt = dt;
        emojiExpand.step(dt);
        handleChatScreenOverlay(g, sw, sh, mx, my, false, null);
    }

    public static boolean mouseClickedChatScreenOverlay(UiBridge.UiDraw g, int sw, int sh, double mx, double my, int btn, ChatHost host) {
        if (btn != 0) return false;
        return handleChatScreenOverlay(g, sw, sh, (int) mx, (int) my, true, host);
    }

    public static boolean mouseDraggedChatScreenOverlay(int sw, int sh, double mx, double my) {
        if (!movingChat) return false;
        ClientConfig cfg = ClientConfig.get();
        ClientConfig.HudModule cb = cfg.hudModules.get("chat_box");
        if (cb != null) {
            cb.x = Math.max(0.0, Math.min(0.85, dragOrigX + (mx - dragStartMx) / Math.max(1.0, sw)));
            cb.y = Math.max(0.15, Math.min(0.95, dragOrigY + (my - dragStartMy) / Math.max(1.0, sh)));
        }
        return true;
    }

    public static boolean mouseReleasedChatScreenOverlay() {
        if (movingChat) {
            movingChat = false;
            ClientConfig.get().save();
            return true;
        }
        return false;
    }

    private static boolean handleChatScreenOverlay(UiBridge.UiDraw g, int sw, int sh, int mx, int my, boolean click, ChatHost host) {
        ClientConfig cfg = ClientConfig.get();
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        int bx = getBarX(sw), by = sh - 34;

        if (emojiPickerOpen || emojiExpand.isActive()) {
            int epW = 244, epH = 92, epX = Math.max(4, Math.min(sw - epW - 4, bx)), epY = by - epH - 4;
            int[] mr = emojiExpand.interpolateRect(epX, epY, epW, epH, 6);
            if (!click) {
                g.drawSoftShadow(mr[0], mr[1], mr[2], mr[3], mr[4]);
                g.drawGlassCard(mr[0], mr[1], mr[2], mr[3], mr[4], 0xEE0D0F18, accent);
                if (emojiExpand.contentAlpha() > 0.2F) g.enableScissor(mr[0], mr[1], mr[0] + mr[2], mr[1] + mr[3]);
            }
            if (click || emojiExpand.contentAlpha() > 0.2F) {
                int tx = epX + 6;
                if (!click) emojiTabPill.renderPillAndNotch(g, accent, 4);
                for (int c = 0; c < EMOJI_CATS.length; c++) {
                    boolean sel = (c == emojiCatIdx);
                    int expPx = emojiTabPill.expandPixels("ec_" + c, sel, chatFrameDt, 4);
                    int tw = g.textWidth(EMOJI_CATS[c]) + 10 + expPx;
                    if (sel && !click) emojiTabPill.updateTarget("ec_" + c, tx, epY + 5, tw, 15, chatFrameDt);
                    if (miniBtn(g, tx, epY + 5, tw, 15, EMOJI_CATS[c], sel ? 0x00000000 : 0xFF181A24, sel ? accent : ClientState.UI_TEXT_MUTED, mx, my, click)) {
                        emojiCatIdx = c; if (!click) g.disableScissor(); return true;
                    }
                    tx += tw + 3;
                }
                String[] list = EMOJIS[emojiCatIdx];
                for (int i = 0; i < list.length; i++) {
                    int col = i % 5, row = i / 5;
                    int ex = epX + 8 + col * 46, ey = epY + 25 + row * 30;
                    if (miniBtn(g, ex, ey, 42, 26, list[i], 0xFF161822, ClientState.UI_TEXT, mx, my, click)) {
                        if (host != null) host.insertIntoChatInput(list[i]);
                        if (!click) g.disableScissor();
                        return true;
                    }
                }
            }
            if (!click && emojiExpand.contentAlpha() > 0.2F) g.disableScissor();
            if (click && mx >= epX && mx <= epX + epW && my >= epY && my <= epY + epH) return true;
            if (click && (mx < bx || mx > sw - 10 || my < by || my > by + 17)) { emojiPickerOpen = false; emojiExpand.close(); }
        }

        int cx = bx;
        if (cfg.getBool("chat_buttons_enabled", true)) {
            for (int i = 1; i <= 3; i++) {
                if (!cfg.getBool("chat_btn" + i + "_en", true)) continue;
                String lbl = cfg.getString("chat_btn" + i + "_label", "Btn" + i);
                String cmd = cfg.getString("chat_btn" + i + "_cmd", "");
                String key = cfg.getString("chat_btn" + i + "_key", "NONE");
                String full = ("NONE".equalsIgnoreCase(key) || key.isEmpty()) ? lbl : (lbl + " [" + key + "]");
                int bw = Math.max(36, Math.min(115, g.textWidth(full) + 12));
                if (cx + bw > sw - 120) break;
                if (miniBtn(g, cx, by, bw, 17, trim(g, full, bw - 6), 0xDC141622, ClientState.UI_TEXT, mx, my, click)) {
                    if (host != null && !cmd.isEmpty()) {
                        if (cmd.endsWith(" ")) host.insertIntoChatInput(cmd);
                        else host.sendOrRun(cmd);
                    }
                    return true;
                }
                cx += bw + 4;
            }
        }

        if (cfg.getBool("chat_emojis", true)) {
            int ew = 52;
            if (miniBtn(g, cx, by, ew, 17, "\u263A Emoji", emojiPickerOpen ? accent : 0xDC141622, emojiPickerOpen ? accentFg : ClientState.UI_TEXT, mx, my, click)) {
                emojiPickerOpen = !emojiPickerOpen;
                if (emojiPickerOpen) emojiExpand.openFrom(cx, by, ew, 17, 4); else emojiExpand.close();
                return true;
            }
            cx += ew + 4;
        }

        int mw = 46;
        boolean mHov = mx >= cx && mx <= cx + mw && my >= by && my <= by + 17;
        if (!click) {
            float sc = hoverScale.scaleFor("ch_move", mHov, chatFrameDt, 1.05F);
            boolean p = SharedAnimationEngine.HoverScaleHelper.push(g, cx + mw * 0.5F, by + 8.5F, sc);
            try {
                g.drawGlassCard(cx, by, mw, 17, 4, movingChat ? accent : (mHov ? 0xE81E2230 : 0xDC141622), movingChat ? accent : ClientState.UI_BORDER);
                g.text("Move", cx + (mw - g.textWidth("Move")) / 2, by + 5, movingChat ? accentFg : ClientState.UI_TEXT_MUTED, false);
            } finally { SharedAnimationEngine.HoverScaleHelper.pop(g, p); }
        } else if (mHov) {
            g.playClickSound();
            ClientConfig.HudModule cb = cfg.hudModules.get("chat_box");
            if (cb != null) {
                movingChat = true; dragStartMx = mx; dragStartMy = my; dragOrigX = cb.x; dragOrigY = cb.y;
            }
            return true;
        }
        cx += mw + 4;

        if (miniBtn(g, cx, by, 28, 17, "Cfg", 0xDC141622, ClientState.UI_TEXT_MUTED, mx, my, click)) {
            if (host != null) host.openChatModSettings();
            return true;
        }
        return false;
    }

    private static boolean miniBtn(UiBridge.UiDraw g, int x, int y, int w, int h, String txt, int bg, int fg, int mx, int my, boolean click) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        if (!click) {
            float sc = hoverScale.scaleFor("cfb_" + txt + "_" + x, hov, chatFrameDt, 1.05F);
            boolean p = SharedAnimationEngine.HoverScaleHelper.push(g, x + w * 0.5F, y + h * 0.5F, sc);
            try {
                if ((bg >>> 24) > 2) g.drawGlassCard(x, y, w, h, 4, hov ? ClientState.brightenArgb(bg, 18) : bg, hov ? ClientState.getAccentColor() : ClientState.UI_BORDER);
                g.text(txt, x + (w - g.textWidth(txt)) / 2, y + (h - 7) / 2, fg, false);
            } finally { SharedAnimationEngine.HoverScaleHelper.pop(g, p); }
        }
        if (hov && click) { g.playClickSound(); return true; }
        return false;
    }

    private static String trim(UiBridge.UiDraw g, String s, int maxW) {
        if (s == null || g.textWidth(s) <= maxW) return s == null ? "" : s;
        String t = s;
        while (t.length() > 3 && g.textWidth(t + "..") > maxW) t = t.substring(0, t.length() - 1);
        return t + "..";
    }
}