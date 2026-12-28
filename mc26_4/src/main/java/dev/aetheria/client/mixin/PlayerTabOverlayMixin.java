package dev.aetheria.client.mixin;

import dev.aetheria.client.AetheriaCleanFont;
import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import dev.aetheria.client.common.ClientState;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerTabOverlay.class)
public class PlayerTabOverlayMixin {
    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true, require = 0)
    private void aetheria$customTabName(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
        if (info == null || cir.getReturnValue() == null) return;
        Minecraft mc = Minecraft.getInstance();
        String selfName = (mc != null && mc.getUser() != null) ? mc.getUser().getName() : "";
        String pName = null;
        try {
            Object prof = info.getProfile();
            if (prof != null) {
                try { pName = String.valueOf(prof.getClass().getMethod("name").invoke(prof)); }
                catch (Throwable t) { pName = String.valueOf(prof.getClass().getMethod("getName").invoke(prof)); }
            }
        } catch (Throwable ignored) {}
        if (pName == null || pName.isEmpty() || "null".equals(pName)) return;
        String disp = ClientState.resolveDisplayName(pName, selfName);
        if (!disp.equals(pName)) {
            ClientConfig cfg = ClientConfig.get();
            boolean isSelf = !selfName.isEmpty() && pName.equalsIgnoreCase(selfName);
            if (isSelf && cfg.getBool("nt_self_custom", false)) {
                int col = ClientState.parseHexColor(cfg.getString("nt_self_color", "#ffffff"), 0xFFFFFFFF) & 0x00FFFFFF;
                cir.setReturnValue(Component.literal(disp).withStyle(s -> s.withColor(col)));
            } else {
                cir.setReturnValue(Component.literal(disp));
            }
        }
    }
    @Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$numericPing(GuiGraphicsExtractor g, int slotWidth, int xo, int yo, PlayerInfo info, CallbackInfo ci) {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("tab_numeric_ping", true) || g == null || info == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.font == null) return;

        int ms = info.getLatency();
        String txt = ms < 0 ? "?" : (cfg.getBool("tab_ping_suffix", true) ? (ms + "ms") : String.valueOf(ms));
        int col;
        if (ms < 0) col = 0xFF71717A;
        else if (ms == 0) col = 0xFF22D3EE;
        else if (ms < 80) col = 0xFF10B981;
        else if (ms < 160) col = 0xFFFACC15;
        else if (ms < 250) col = 0xFFF97316;
        else col = 0xFFEF4444;

        boolean clean = cfg.getBool("ui_clean_font", true);
        int tw = clean ? AetheriaCleanFont.width(mc, txt) : mc.font.width(txt);
        float sc = Math.max(0.55F, Math.min(0.75F, 14.5F / Math.max(1, tw)));
        float drawX = xo + slotWidth - 1.0F - tw * sc;
        float drawY = yo + 1.5F;

        g.pose().pushMatrix();
        g.pose().translate(drawX, drawY);
        g.pose().scale(sc, sc);
        if (clean) AetheriaCleanFont.draw(g, mc, txt, 0, 0, col, true);
        else g.text(mc.font, txt, 0, 0, col, true);
        g.pose().popMatrix();
        ci.cancel();
    }
}