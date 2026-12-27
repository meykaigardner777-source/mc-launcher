package dev.aetheria.client.mixin;

import dev.aetheria.client.McBridge;
import dev.aetheria.client.common.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class HudMixin {
    @Unique private boolean aetheria$hotbarPushed = false;
    @Unique private boolean aetheria$actionPushed = false;

    @Inject(method = "extractVignette", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$noVignette(GuiGraphicsExtractor g, Entity e, CallbackInfo ci) {
        if (ClientConfig.get().getBool("vis_no_vignette", false)) ci.cancel();
    }

    @Inject(method = "extractPortalOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$noPortalOverlay(GuiGraphicsExtractor g, float alpha, CallbackInfo ci) {
        if (ClientConfig.get().getBool("vis_no_portal_overlay", false)) ci.cancel();
    }

    @Inject(method = "extractSpyglassOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$noSpyglass(GuiGraphicsExtractor g, float scopeScale, CallbackInfo ci) {
        if (ClientConfig.get().getBool("vis_no_spyglass", false)) ci.cancel();
    }

    @Inject(method = "extractTextureOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$noPumpkin(GuiGraphicsExtractor g, Identifier tex, float alpha, CallbackInfo ci) {
        if (ClientConfig.get().getBool("vis_no_pumpkin", false) && tex != null && tex.getPath().contains("pumpkin")) ci.cancel();
    }

        @Inject(method = "extractOverlayMessage(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$actionPre(GuiGraphicsExtractor g, CallbackInfo ci) {
        aetheria$actionPushed = false;
        ClientConfig cfg = ClientConfig.get();
        if (cfg.getBool("actionbar_hide", false)) { ci.cancel(); return; }
        double sc = Math.max(0.6, Math.min(1.4, cfg.getDouble("actionbar_scale", 1.0)));
        double yOff = cfg.getDouble("actionbar_y_offset", 0.0);
        if (g != null && (Math.abs(sc - 1.0) > 0.01 || Math.abs(yOff) > 0.5)) {
            Minecraft mc = Minecraft.getInstance();
            int sw = mc != null && mc.getWindow() != null ? mc.getWindow().getGuiScaledWidth() : 854;
            int sh = mc != null && mc.getWindow() != null ? mc.getWindow().getGuiScaledHeight() : 480;
            float fsc = (float) sc;
            g.pose().pushMatrix();
            g.pose().translate(sw * 0.5F * (1.0F - fsc), (float) yOff + (sh - 68.0F) * (1.0F - fsc));
            g.pose().scale(fsc, fsc);
            aetheria$actionPushed = true;
        }
    }

    @Inject(method = "extractOverlayMessage(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("RETURN"), require = 0)
    private void aetheria$actionPost(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (aetheria$actionPushed && g != null) { g.pose().popMatrix(); aetheria$actionPushed = false; }
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("TAIL"), require = 0)
    private void aetheria$renderHud(GuiGraphicsExtractor g, CallbackInfo ci) { McBridge.renderInGame(g); }

    @Inject(method = "extractCrosshair(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$cancelCrosshair(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (ClientState.shouldCancelVanillaCrosshair()) ci.cancel();
    }

    @Inject(method = "extractEffects(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$cancelEffects(GuiGraphicsExtractor g, CallbackInfo ci) {
        ClientConfig cfg = ClientConfig.get(); ClientConfig.HudModule pot = cfg.hudModules.get("potions");
        if (pot != null && pot.enabled && cfg.getBool("potions_hide_vanilla", true)) ci.cancel();
    }

    @Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$cancelScoreboardDisplay(GuiGraphicsExtractor g, Objective obj, CallbackInfo ci) {
        ClientConfig cfg = ClientConfig.get(); ClientConfig.HudModule sb = cfg.hudModules.get("scoreboard");
        if (sb != null && sb.enabled && cfg.getBool("sb_hide_vanilla", true)) ci.cancel();
    }

    @Inject(method = "extractScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$cancelScoreboardExtract(GuiGraphicsExtractor g, CallbackInfo ci) {
        ClientConfig cfg = ClientConfig.get(); ClientConfig.HudModule sb = cfg.hudModules.get("scoreboard");
        if (sb != null && sb.enabled && cfg.getBool("sb_hide_vanilla", true)) ci.cancel();
    }

    @Inject(method = "extractHotbarAndDecorations(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), require = 0)
    private void aetheria$hotbarPre(GuiGraphicsExtractor g, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance(); ClientConfig.HudModule hb = ClientConfig.get().hudModules.get("hotbar");
        if (hb == null || !hb.enabled) return;
        if (Math.abs(hb.x - 0.5) <= 0.002 && Math.abs(hb.y - 1.0) <= 0.002 && Math.abs(hb.scale - 1.0) <= 0.01) return;
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        int[] b = SharedHudRenderer.getModulePixelBounds(McBridge.draw(g, mc), McBridge.data(mc), hb, sw, sh, false);
        float sc = (float) Math.max(0.25, Math.min(4.0, hb.scale));
        g.pose().pushMatrix(); g.pose().translate(b[0], b[1]); g.pose().scale(sc, sc); g.pose().translate(-(sw / 2.0F - 91.0F), -(sh - 22.0F));
        aetheria$hotbarPushed = true;
    }

    @Inject(method = "extractHotbarAndDecorations(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("RETURN"), require = 0)
    private void aetheria$hotbarPost(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (aetheria$hotbarPushed) { g.pose().popMatrix(); aetheria$hotbarPushed = false; }
    }
}