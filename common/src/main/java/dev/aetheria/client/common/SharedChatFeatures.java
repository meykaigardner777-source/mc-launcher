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

    // Waypoint /msg Share Modal State
    private static ClientConfig.Waypoint shareTargetWp = null;
    private static String shareRecipient = "", shareStatusMsg = "";
    private static boolean shareInputFocused = false, shareIncludeName = true, shareIncludeDim = true, sharePublicMode = false;
    private static long shareStatusUntilMs = 0L;

    private SharedChatFeatures() {}

    public static boolean isEmojiPickerOpen() { return emojiPickerOpen; }
    public static boolean isShareModalOpen() { return shareTargetWp != null; }
    public static boolean isShareInputFocused() { return shareTargetWp != null && shareInputFocused; }

    public static void openShareModal(ClientConfig.Waypoint wp) {
        shareTargetWp = wp;
        shareInputFocused = false;
        shareStatusMsg = "";
    }

    public static void closeShareModal() {
        shareTargetWp = null;
        shareInputFocused = false;
    }

    public static String buildSharePayload(ClientConfig.Waypoint wp) {
        if (wp == null) return "";
        StringBuilder sb = new StringBuilder();
        if (shareIncludeName && wp.name != null && !wp.name.isEmpty()) {
            sb.append("[WP: ").append(wp.name).append("] ");
        }
        sb.append("X: ").append(wp.x).append(", Y: ").append(wp.y).append(", Z: ").append(wp.z);
        if (shareIncludeDim && wp.dimension != null && !wp.dimension.isEmpty()) {
            String dimName = wp.dimension.replace("minecraft:", "").replace('_', ' ');
            sb.append(" (").append(dimName).append(")");
        }
        return sb.toString();
    }

    public static void renderShareModal(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, int mx, int my) {
        if (shareTargetWp == null) return;
        handleShareModalFrame(g, d, sw, sh, mx, my, false);
    }

    public static boolean mouseClickedShareModal(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, double mx, double my, int btn) {
        if (shareTargetWp == null) return false;
        if (btn != 0) return true;
        return handleShareModalFrame(g, d, sw, sh, (int) mx, (int) my, true);
    }

    public static boolean keyPressedShareModal(boolean isBackspace, boolean isEscape, boolean isEnter, UiBridge.UiDraw g) {
        if (shareTargetWp == null) return false;
        if (isEscape) { closeShareModal(); return true; }
        if (shareInputFocused) {
            if (isBackspace && shareRecipient.length() > 0) {
                shareRecipient = shareRecipient.substring(0, shareRecipient.length() - 1);
                return true;
            }
            if (isEnter) {
                dispatchShare(g);
                return true;
            }
            return true;
        }
        return false;
    }

    public static boolean charTypedShareModal(char ch) {
        if (shareTargetWp == null || !shareInputFocused) return false;
        if (ch >= 33 && ch <= 126 && shareRecipient.length() < 20) shareRecipient += ch;
        return true;
    }

    private static void dispatchShare(UiBridge.UiDraw g) {
        if (shareTargetWp == null || g == null) return;
        String payload = buildSharePayload(shareTargetWp);
        if (sharePublicMode) {
            g.sendChatMessage(payload);
            shareStatusMsg = "Sent to Public Chat!";
            shareStatusUntilMs = System.currentTimeMillis() + 2000L;
            closeShareModal();
        } else {
            String rec = shareRecipient.trim();
            if (rec.isEmpty()) {
                shareStatusMsg = "Select a player or type a username!";
                shareStatusUntilMs = System.currentTimeMillis() + 2200L;
                return;
            }
            g.sendChatMessage("/msg " + rec + " " + payload);
            shareStatusMsg = "Sent /msg to " + rec + "!";
            shareStatusUntilMs = System.currentTimeMillis() + 2000L;
            closeShareModal();
        }
    }

    private static boolean handleShareModalFrame(UiBridge.UiDraw g, UiBridge.HudData d, int sw, int sh, int mx, int my, boolean click) {
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        int pw = Math.min(410, sw - 20), ph = 228;
        int px = (sw - pw) / 2, py = (sh - ph) / 2;
        if (click && (mx < px || mx > px + pw || my < py || my > py + ph)) {
            closeShareModal();
            return true;
        }

        int wpCol = ClientState.parseHexColor(shareTargetWp.color, accent);
        if (!click) {
            g.fill(0, 0, sw, sh, 0x7A000000);
            g.drawSoftShadow(px, py, pw, ph, 10);
            g.drawGlassCard(px, py, pw, ph, 10, 0xF410121A, accent);
            g.drawCircleFilled(px + 18, py + 17, 5, wpCol);
            g.text("Share Waypoint: " + shareTargetWp.name, px + 28, py + 13, ClientState.UI_TEXT, false);
        }
        if (miniBtn(g, px + pw - 24, py + 9, 16, 16, "x", 0xFF3B1A1E, 0xFFFFFFFF, mx, my, click)) {
            closeShareModal();
            return true;
        }

        // Mode chips: Private /msg vs Public Chat
        int my0 = py + 34;
        if (miniBtn(g, px + 12, my0, 126, 20, "Private (/msg)", !sharePublicMode ? accent : 0xFF181A24, !sharePublicMode ? accentFg : ClientState.UI_TEXT_MUTED, mx, my, click)) {
            sharePublicMode = false; return true;
        }
        if (miniBtn(g, px + 144, my0, 126, 20, "Public Chat (All)", sharePublicMode ? accent : 0xFF181A24, sharePublicMode ? accentFg : ClientState.UI_TEXT_MUTED, mx, my, click)) {
            sharePublicMode = true; shareInputFocused = false; return true;
        }

        // Recipient box & Online players
        int ry = py + 60;
        if (!sharePublicMode) {
            int inW = pw - 24;
            boolean inHov = mx >= px + 12 && mx <= px + 12 + inW && my >= ry && my <= ry + 20;
            if (!click) {
                g.drawGlassCard(px + 12, ry, inW, 20, 5, ClientState.UI_INPUT, shareInputFocused ? accent : (inHov ? ClientState.UI_BORDER_HOV : ClientState.UI_BORDER));
                String disp = shareRecipient.isEmpty() ? (shareInputFocused ? "_" : "Type player name or pick online player below...") : (shareRecipient + (shareInputFocused ? "_" : ""));
                g.text(disp, px + 18, ry + 6, shareRecipient.isEmpty() && !shareInputFocused ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
            } else if (inHov) {
                g.playClickSound(); shareInputFocused = true; return true;
            } else {
                shareInputFocused = false;
            }

            int pyChips = py + 86;
            if (!click) g.text("Online:", px + 12, pyChips + 5, ClientState.UI_TEXT_DIM, false);
            String[] players = d != null ? d.onlinePlayerNames() : new String[0];
            String self = g.currentUsername();
            int cx0 = px + 54, shown = 0;
            for (int i = 0; i < players.length && shown < 10; i++) {
                String pn = players[i];
                if (pn == null || pn.isEmpty() || pn.equalsIgnoreCase(self)) continue;
                int bw = g.textWidth(pn) + 12;
                if (cx0 + bw > px + pw - 12) {
                    if (pyChips > py + 106) break;
                    pyChips += 20; cx0 = px + 12;
                }
                boolean sel = pn.equalsIgnoreCase(shareRecipient);
                if (miniBtn(g, cx0, pyChips, bw, 17, pn, sel ? ClientState.withAlpha(accent, 52) : 0xFF191C28, sel ? accent : ClientState.UI_TEXT, mx, my, click)) {
                    shareRecipient = pn; return true;
                }
                cx0 += bw + 4;
                shown++;
            }
            if (shown == 0 && !click) g.text("Singleplayer / no other players online", px + 54, pyChips + 5, ClientState.UI_TEXT_DIM, false);
        } else if (!click) {
            g.drawGlassCard(px + 12, ry, pw - 24, 42, 6, 0xFF151822, ClientState.UI_BORDER);
            g.text("Broadcasts waypoint coordinates to public server chat.", px + 20, ry + 17, ClientState.UI_TEXT_MUTED, false);
        }

        // Format options
        int oy = py + 132;
        if (miniBtn(g, px + 12, oy, 118, 18, "Name: " + (shareIncludeName ? "ON" : "OFF"), shareIncludeName ? ClientState.withAlpha(accent, 42) : 0xFF181A24, ClientState.UI_TEXT, mx, my, click)) {
            shareIncludeName = !shareIncludeName; return true;
        }
        if (miniBtn(g, px + 136, oy, 134, 18, "Dimension: " + (shareIncludeDim ? "ON" : "OFF"), shareIncludeDim ? ClientState.withAlpha(accent, 42) : 0xFF181A24, ClientState.UI_TEXT, mx, my, click)) {
            shareIncludeDim = !shareIncludeDim; return true;
        }

        // Live Preview
        int pvy = py + 156;
        String cmdPrev = sharePublicMode ? buildSharePayload(shareTargetWp) : ("/msg " + (shareRecipient.trim().isEmpty() ? "<player>" : shareRecipient.trim()) + " " + buildSharePayload(shareTargetWp));
        if (!click) {
            g.drawGlassCard(px + 12, pvy, pw - 24, 24, 5, 0xFF0C0E14, ClientState.UI_BORDER);
            g.text(trim(g, cmdPrev, pw - 36), px + 18, pvy + 8, accent, false);
            if (System.currentTimeMillis() < shareStatusUntilMs && !shareStatusMsg.isEmpty()) {
                g.text(shareStatusMsg, px + 14, py + ph - 22, 0xFFFCA5A5, false);
            }
        }

        // Bottom Buttons
        if (miniBtn(g, px + pw - 190, py + ph - 30, 82, 22, "Copy Text", 0xFF1E2232, ClientState.UI_TEXT, mx, my, click)) {
            g.setClipboardText(buildSharePayload(shareTargetWp));
            shareStatusMsg = "Copied!"; shareStatusUntilMs = System.currentTimeMillis() + 1800L;
            return true;
        }
        if (miniBtn(g, px + pw - 102, py + ph - 30, 90, 22, sharePublicMode ? "Send Chat" : "Send /msg", accent, accentFg, mx, my, click)) {
            dispatchShare(g);
            return true;
        }
        return true;
    }

    // ==================== CHATBOX TOP BAR (3 KEYBIND BUTTONS + EMOJI PICKER + MOVE CHAT) ====================
    private static int getBarX(int sw) {
        ClientConfig.HudModule cb = ClientConfig.get().hudModules.get("chat_box");
        int x = cb != null ? (int) Math.round(cb.x * sw) : 4;
        return Math.max(4, Math.min(Math.max(4, sw - 280), x));
    }

    public static void renderChatScreenOverlay(UiBridge.UiDraw g, int sw, int sh, int mx, int my) {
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
            double nx = dragOrigX + (mx - dragStartMx) / Math.max(1.0, sw);
            double ny = dragOrigY + (my - dragStartMy) / Math.max(1.0, sh);
            cb.x = Math.max(0.0, Math.min(0.85, nx));
            cb.y = Math.max(0.15, Math.min(0.95, ny));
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

        // Emoji Picker Popup above the chat bar
        if (emojiPickerOpen) {
            int epW = 244, epH = 92, epX = Math.max(4, Math.min(sw - epW - 4, bx)), epY = by - epH - 4;
            if (!click) {
                g.drawSoftShadow(epX, epY, epW, epH, 6);
                g.drawGlassCard(epX, epY, epW, epH, 6, 0xEE0D0F18, accent);
            }
            int tx = epX + 6;
            for (int c = 0; c < EMOJI_CATS.length; c++) {
                int tw = g.textWidth(EMOJI_CATS[c]) + 10;
                boolean sel = (c == emojiCatIdx);
                if (miniBtn(g, tx, epY + 5, tw, 15, EMOJI_CATS[c], sel ? ClientState.withAlpha(accent, 48) : 0xFF181A24, sel ? accent : ClientState.UI_TEXT_MUTED, mx, my, click)) {
                    emojiCatIdx = c; return true;
                }
                tx += tw + 3;
            }
            String[] list = EMOJIS[emojiCatIdx];
            for (int i = 0; i < list.length; i++) {
                int col = i % 5, row = i / 5;
                int ex = epX + 8 + col * 46, ey = epY + 25 + row * 30;
                if (miniBtn(g, ex, ey, 42, 26, list[i], 0xFF161822, ClientState.UI_TEXT, mx, my, click)) {
                    if (host != null) host.insertIntoChatInput(list[i]);
                    return true;
                }
            }
            if (click && mx >= epX && mx <= epX + epW && my >= epY && my <= epY + epH) return true;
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
                emojiPickerOpen = !emojiPickerOpen; return true;
            }
            cx += ew + 4;
        }

        int mw = 46;
        boolean mHov = mx >= cx && mx <= cx + mw && my >= by && my <= by + 17;
        if (!click) {
            g.drawGlassCard(cx, by, mw, 17, 4, movingChat ? accent : (mHov ? 0xE81E2230 : 0xDC141622), movingChat ? accent : ClientState.UI_BORDER);
            g.text("Move", cx + (mw - g.textWidth("Move")) / 2, by + 5, movingChat ? accentFg : ClientState.UI_TEXT_MUTED, false);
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
            g.drawGlassCard(x, y, w, h, 4, hov ? ClientState.brightenArgb(bg, 18) : bg, hov ? ClientState.getAccentColor() : ClientState.UI_BORDER);
            g.text(txt, x + (w - g.textWidth(txt)) / 2, y + (h - 7) / 2, fg, false);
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