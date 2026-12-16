package dev.aetheria.client.mixin;

import dev.aetheria.client.SkyboxEngine;
import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public class FogRendererMixin {
    @Inject(method = "computeFogColor", at = @At("RETURN"), require = 0)
    private void aetheria$skyHorizonFog(CallbackInfoReturnable<Vector4f> cir) {
        if (!ClientConfig.get().getBool("sky_enabled", false)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null && !mc.player.isUnderWater() && !mc.player.isInLava()) {
            SkyboxEngine.applyFogColor(cir.getReturnValue());
        }
    }
}