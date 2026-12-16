package dev.aetheria.client.mixin;

import dev.aetheria.client.SkyboxEngine;
import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
public class FogRendererMixin {
    @Inject(method = "computeFogColor", at = @At("RETURN"), require = 0)
    private void aetheria$skyHorizonFog(Camera camera, float partialTicks, ClientLevel level, int renderDistance, float darkenWorldAmount, Vector4f fogColor, CallbackInfo ci) {
        if (!ClientConfig.get().getBool("sky_enabled", false)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null && !mc.player.isUnderWater() && !mc.player.isInLava()) {
            SkyboxEngine.applyFogColor(fogColor);
        }
    }
}