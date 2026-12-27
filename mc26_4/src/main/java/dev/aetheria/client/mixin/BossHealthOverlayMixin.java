package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BossHealthOverlay.class)
public class BossHealthOverlayMixin {
    @Unique private boolean aetheria$bossPushed = false;

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$bossPre(GuiGraphicsExtractor g, CallbackInfo ci) {
        aetheria$bossPushed = false;
        ClientConfig cfg = ClientConfig.get();
        if (cfg.getBool("boss_hide", false)) { ci.cancel(); return; }
        double sc = Math.max(0.5, Math.min(1.5, cfg.getDouble("boss_scale", 1.0)));
        double yOff = cfg.getDouble("boss_y_offset", 0.0);
        if (g != null && (Math.abs(sc - 1.0) > 0.01 || Math.abs(yOff) > 0.5)) {
            Minecraft mc = Minecraft.getInstance();
            int sw = mc != null && mc.getWindow() != null ? mc.getWindow().getGuiScaledWidth() : 854;
            float fsc = (float) sc;
            g.pose().pushMatrix();
            g.pose().translate(sw * 0.5F * (1.0F - fsc), (float) yOff);
            g.pose().scale(fsc, fsc);
            aetheria$bossPushed = true;
        }
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"), require = 0)
    private void aetheria$bossPost(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (aetheria$bossPushed && g != null) {
            g.pose().popMatrix();
            aetheria$bossPushed = false;
        }
    }
}