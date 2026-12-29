package dev.aetheria.client.mixin;

import dev.aetheria.client.McBridge;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @Shadow @Final private List<GuiMessage> allMessages;
    @Shadow private void refreshTrimmedMessages() {}

    @Unique private static final SimpleDateFormat AETHERIA_CHAT_TIME = new SimpleDateFormat("HH:mm");
    @Unique private String aetheria$lastRawMsg = "";
    @Unique private long aetheria$lastMsgMs = 0L, aetheria$lastGgMs = 0L;
    @Unique private int aetheria$dupCount = 1;
    @Unique private boolean aetheria$chatPushed = false;

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;ILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At("HEAD"), require = 0)
    private void aetheria$moveChatPre(GuiGraphicsExtractor g, Font font, int ticks, ChatComponent.DisplayMode mode, boolean focused, CallbackInfo ci) {
        aetheria$chatPushed = false;
        ClientConfig.HudModule cb = ClientConfig.get().hudModules.get("chat_box");
        if (cb == null || !cb.enabled || g == null) return;
        if (Math.abs(cb.x - 0.003) <= 0.003 && Math.abs(cb.y - 0.780) <= 0.003 && Math.abs(cb.scale - 1.0) <= 0.01) return;
        Minecraft mc = Minecraft.getInstance();
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        float sc = (float) Math.max(0.40, Math.min(2.0, cb.scale));
        float defAnchorX = 0.003F * sw;
        float defAnchorY = 0.780F * sh;
        float targetX = (float) (cb.x * sw);
        float targetY = (float) (cb.y * sh);
        g.pose().pushMatrix();
        g.pose().translate(targetX, targetY);
        g.pose().scale(sc, sc);
        g.pose().translate(-defAnchorX, -defAnchorY);
        aetheria$chatPushed = true;
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;ILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At("RETURN"), require = 0)
    private void aetheria$moveChatPost(GuiGraphicsExtractor g, Font font, int ticks, ChatComponent.DisplayMode mode, boolean focused, CallbackInfo ci) {
        if (aetheria$chatPushed && g != null) { g.pose().popMatrix(); aetheria$chatPushed = false; }
    }

    @ModifyVariable(
        method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
        at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0
    )
    private Component aetheria$enhanceChatMessage(Component contents) {
        if (contents == null) return null;
        ClientConfig cfg = ClientConfig.get();
        Minecraft mc = Minecraft.getInstance();
        String selfName = (mc != null && mc.getUser() != null) ? mc.getUser().getName() : "";
        if (cfg.getBool("nt_self_custom", false) || cfg.getBool("nt_nick_others", false)) {
            String[] online = McBridge.data(mc).onlinePlayerNames();
            net.minecraft.network.chat.MutableComponent rebuilt = Component.empty();
            contents.visitUnbounded((style, part) -> {
                String rep = ClientState.rewriteChatText(part, selfName, online);
                rebuilt.append(Component.literal(rep).withStyle(style));
                return java.util.Optional.empty();
            }, net.minecraft.network.chat.Style.EMPTY);
            contents = rebuilt;
        }
        String raw = contents.getString();

        boolean mentioned = ClientState.processIncomingChat(raw, selfName, false);
        if (mentioned && cfg.getBool("chat_mention_sound", true) && mc != null && mc.getSoundManager() != null) {
            try { mc.getSoundManager().play(SimpleSoundInstance.forUI(McBridge.soundHolder(SoundEvents.EXPERIENCE_ORB_PICKUP), 1.15F, 1.0F)); } catch (Throwable ignored) {}
        }

        if (cfg.getBool("chat_autogg", false) && mc != null && mc.player != null && mc.player.connection != null) {
            String low = raw.toLowerCase();
            if (!low.contains(":") && !low.contains("<") && (low.contains("1st killer") || low.contains("winner") || low.contains("victory!") || low.contains("game over!") || low.contains("you won!"))) {
                long nowGg = System.currentTimeMillis();
                if (nowGg - aetheria$lastGgMs > 12000L) {
                    aetheria$lastGgMs = nowGg;
                    String ggTxt = cfg.getString("chat_autogg_msg", "gg").trim();
                    if (!ggTxt.isEmpty()) mc.player.connection.sendChat(ggTxt);
                }
            }
        }

        long now = System.currentTimeMillis();
        boolean isDup = false;
        if (cfg.getBool("chat_compact", true) && !raw.isEmpty() && raw.equals(aetheria$lastRawMsg)
                && (now - aetheria$lastMsgMs) < 15000L && !allMessages.isEmpty()) {
            allMessages.remove(0);
            aetheria$dupCount++;
            refreshTrimmedMessages();
            isDup = true;
        } else {
            aetheria$lastRawMsg = raw;
            aetheria$dupCount = 1;
        }
        aetheria$lastMsgMs = now;

        Component out = contents;
        if (mentioned && cfg.getBool("chat_mention_highlight", true)) {
            out = Component.literal("\u00a7e\u2605 \u00a7r").append(out);
        }
        if (cfg.getBool("chat_timestamps", false)) {
            out = Component.literal("\u00a77[" + AETHERIA_CHAT_TIME.format(new Date(now)) + "] \u00a7r").append(out);
        }
        if (isDup) {
            out = out.copy().append(Component.literal(" \u00a77[x" + aetheria$dupCount + "]"));
        }
        return out;
    }
}