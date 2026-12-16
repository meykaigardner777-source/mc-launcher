package dev.aetheria.client;

import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.SharedChatCoordPicker;
import dev.aetheria.client.common.UiBridge;
import dev.aetheria.client.mixin.ChatComponentAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.GuiMessage;

import java.util.ArrayList;
import java.util.List;

public final class ChatCoordBridge {
    private static final SharedChatCoordPicker PICKER = new SharedChatCoordPicker();
    private static int lastSyncedCount = -1;
    private static boolean searchOpen = false;
    private static String searchQuery = "";
    private static final List<String> SEARCH_MATCHES = new ArrayList<String>();

    private ChatCoordBridge() {}

    public static SharedChatCoordPicker picker() { return PICKER; }
    public static boolean isSearchOpen() { return searchOpen; }
    public static void toggleSearch() { searchOpen = !searchOpen; if (!searchOpen) searchQuery = ""; }

    public static void syncFromChatComponent(Minecraft mc) {
        if (mc == null || mc.gui == null || mc.gui.hud == null) return;
        try {
            Object chat = mc.gui.hud.getChat();
            if (chat instanceof ChatComponentAccessor acc) {
                List<GuiMessage> msgs = acc.aetheria$getAllMessages();
                if (msgs == null || msgs.size() == lastSyncedCount) return;
                lastSyncedCount = msgs.size();
                String selfName = mc.getUser() != null ? mc.getUser().getName() : "";
                int limit = Math.min(40, msgs.size());
                for (int i = 0; i < limit; i++) {
                    GuiMessage gm = msgs.get(i);
                    if (gm != null && gm.content() != null) {
                        ClientState.processIncomingChat(gm.content().getString(), selfName, true);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    public static void renderSearchOverlay(UiBridge.UiDraw u, Minecraft mc, int sw, int sh, int mx, int my) {
        if (!searchOpen) return;
        SEARCH_MATCHES.clear();
        try {
            Object chat = mc.gui.hud.getChat();
            if (chat instanceof ChatComponentAccessor acc && acc.aetheria$getAllMessages() != null) {
                String q = searchQuery.trim().toLowerCase();
                for (GuiMessage gm : acc.aetheria$getAllMessages()) {
                    if (gm == null || gm.content() == null) continue;
                    String raw = gm.content().getString().replaceAll("\\u00a7.", "");
                    if (q.isEmpty() || raw.toLowerCase().contains(q)) {
                        SEARCH_MATCHES.add(raw);
                        if (SEARCH_MATCHES.size() >= 8) break;
                    }
                }
            }
        } catch (Throwable ignored) {}

        int accent = ClientState.getAccentColor();
        int pw = Math.min(360, sw - 20), ph = 32 + Math.max(1, SEARCH_MATCHES.size()) * 14, px = 8, py = 8;
        u.drawGlassCard(px, py, pw, ph, 6, 0xEE0D0F18, accent);
        u.drawGlassCard(px + 6, py + 5, pw - 34, 18, 4, ClientState.UI_INPUT, accent);
        String disp = searchQuery.isEmpty() ? "Search chat history (Ctrl+F)..." : (searchQuery + "_");
        u.text(disp, px + 11, py + 10, searchQuery.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
        u.drawGlassCard(px + pw - 24, py + 6, 16, 16, 4, 0xFF3B1A1E, 0xFF7F1D1D);
        u.text("x", px + pw - 19, py + 10, 0xFFFFFFFF, false);

        if (SEARCH_MATCHES.isEmpty()) {
            u.text("No matching messages.", px + 10, py + 28, ClientState.UI_TEXT_DIM, false);
        } else {
            for (int i = 0; i < SEARCH_MATCHES.size(); i++) {
                int ry = py + 27 + i * 14;
                boolean hov = mx >= px + 6 && mx <= px + pw - 6 && my >= ry - 1 && my <= ry + 12;
                if (hov) u.drawRoundedRect(px + 6, ry - 1, pw - 12, 13, 3, 0x22FFFFFF);
                String line = SEARCH_MATCHES.get(i);
                while (line.length() > 4 && u.textWidth(line) > pw - 20) line = line.substring(0, line.length() - 1);
                u.text(line, px + 10, ry + 1, hov ? accent : ClientState.UI_TEXT_MUTED, false);
            }
        }
    }

    public static boolean clickSearchOverlay(UiBridge.UiDraw u, int sw, double mx, double my) {
        if (!searchOpen) return false;
        int pw = Math.min(360, sw - 20), ph = 32 + Math.max(1, SEARCH_MATCHES.size()) * 14, px = 8, py = 8;
        if (mx < px || mx > px + pw || my < py || my > py + ph) return false;
        if (mx >= px + pw - 24 && mx <= px + pw - 8 && my >= py + 6 && my <= py + 22) {
            u.playClickSound(); toggleSearch(); return true;
        }
        for (int i = 0; i < SEARCH_MATCHES.size(); i++) {
            int ry = py + 27 + i * 14;
            if (my >= ry - 1 && my <= ry + 12) {
                u.playClickSound();
                u.setClipboardText(SEARCH_MATCHES.get(i));
                return true;
            }
        }
        return true;
    }

    public static boolean keySearchOverlay(boolean isBackspace, boolean isEscape) {
        if (!searchOpen) return false;
        if (isEscape) { toggleSearch(); return true; }
        if (isBackspace && searchQuery.length() > 0) { searchQuery = searchQuery.substring(0, searchQuery.length() - 1); return true; }
        return true;
    }

    public static boolean charSearchOverlay(char ch) {
        if (!searchOpen) return false;
        if (ch >= 32 && ch != 127 && searchQuery.length() < 32) searchQuery += ch;
        return true;
    }
}