package dev.aetheria.client;

import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.SharedChatCoordPicker;
import dev.aetheria.client.mixin.ChatComponentAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.GuiMessage;

import java.util.List;

public final class ChatCoordBridge {
    private static final SharedChatCoordPicker PICKER = new SharedChatCoordPicker();
    private static int lastSyncedCount = -1;

    private ChatCoordBridge() {}

    public static SharedChatCoordPicker picker() { return PICKER; }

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
}