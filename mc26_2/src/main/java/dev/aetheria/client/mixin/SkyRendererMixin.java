package dev.aetheria.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.aetheria.client.SkyboxEngine;
import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.MoonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public class SkyRendererMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void aetheria$extractCustomSky(ClientLevel level, float partialTick, Camera camera, SkyRenderState state, CallbackInfo ci) {
        SkyboxEngine.onExtractSkyState(level, state);
    }

    @ModifyVariable(method = "renderSkyDisc", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private int aetheria$customSkyDiscColor(int skyColor) {
        return ClientConfig.get().getBool("sky_enabled", false) ? SkyboxEngine.currentZenithColor() : skyColor;
    }

    @Inject(method = "renderSkyDisc", at = @At("RETURN"), require = 0)
    private void aetheria$horizonLayersOverworld(int skyColor, CallbackInfo ci) {
        SkyboxEngine.renderHorizonLayers(false);
    }

    @Inject(method = "renderEndSky", at = @At("RETURN"), require = 0)
    private void aetheria$horizonAndStarsEnd(CallbackInfo ci) {
        SkyboxEngine.renderHorizonLayers(true);
    }

    @Inject(method = "renderSunriseAndSunset", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$customSunset(PoseStack poseStack, float sunAngle, int color, CallbackInfo ci) {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        if (!cfg.getBool("sky_sunset_show", true)) { ci.cancel(); return; }
        float sp = (float) Math.max(0.4, Math.min(2.5, cfg.getDouble("sky_sunset_spread", 1.1)));
        if (Math.abs(sp - 1.0F) > 0.02F) poseStack.scale(sp, 1.0F, sp);
    }

    @Inject(method = "renderSun", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$customSun(float rainBrightness, PoseStack poseStack, CallbackInfo ci) {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        if (!cfg.getBool("sky_sun_show", true) || (cfg.getBool("sky_img_enabled", false) && cfg.getBool("sky_img_hide_celestials", false))) {
            ci.cancel();
            return;
        }
        float sc = (float) Math.max(0.25, Math.min(4.0, cfg.getDouble("sky_sun_scale", 1.15)));
        if (Math.abs(sc - 1.0F) > 0.02F) poseStack.scale(sc, 1.0F, sc);
        SkyboxEngine.renderCelestialOverlay(poseStack, true, rainBrightness);
    }

    @Inject(method = "renderMoon", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$customMoon(MoonPhase phase, float rainBrightness, PoseStack poseStack, CallbackInfo ci) {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        if (!cfg.getBool("sky_moon_show", true) || (cfg.getBool("sky_img_enabled", false) && cfg.getBool("sky_img_hide_celestials", false))) {
            ci.cancel();
            return;
        }
        float sc = (float) Math.max(0.25, Math.min(4.0, cfg.getDouble("sky_moon_scale", 1.20)));
        if (Math.abs(sc - 1.0F) > 0.02F) poseStack.scale(sc, 1.0F, sc);
        SkyboxEngine.renderCelestialOverlay(poseStack, false, rainBrightness);
    }

    @Inject(method = "renderStars", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$customStars(float starBrightness, PoseStack poseStack, CallbackInfo ci) {
        if (SkyboxEngine.shouldOverrideVanillaStars()) {
            SkyboxEngine.renderCustomSkyLayers(poseStack, starBrightness);
            ci.cancel();
        }
    }
}