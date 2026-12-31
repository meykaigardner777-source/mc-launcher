package dev.aetheria.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import dev.aetheria.client.SkyboxEngine;
import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.MoonPhase;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public class SkyRendererMixin {
    @Unique private boolean aetheria$sunsetPushed = false;
    @Unique private boolean aetheria$sunPushed = false;
    @Unique private boolean aetheria$moonPushed = false;

    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void aetheria$extractCustomSky(ClientLevel level, float partialTick, Camera camera, SkyRenderState state, CallbackInfo ci) {
        if (ClientConfig.get().getBool("sky_enabled", false)) {
            SkyboxEngine.preload(Minecraft.getInstance());
        }
        SkyboxEngine.onExtractSkyState(level, state);
    }

    @Inject(method = "render(Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lnet/minecraft/client/renderer/state/level/SkyRenderState;)V", at = @At("HEAD"), require = 0)
    private void aetheria$forceCustomSkyState(GpuBufferSlice skyBuffer, SkyRenderState state, CallbackInfo ci) {
        if (state != null && ClientConfig.get().getBool("sky_enabled", false)) {
            state.skyColor = SkyboxEngine.currentZenithVec3fc();
        }
    }

    @Inject(method = "renderSunMoonAndStars(Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/blaze3d/vertex/PoseStack;FFFLnet/minecraft/world/level/MoonPhase;FF)V", at = @At("HEAD"), require = 0)
    private void aetheria$horizonLayersOverworld(RenderPass renderPass, PoseStack poseStack, float sunAngle, float moonAngle, float starAngle, MoonPhase moonPhase, float starBrightness, float rainBrightness, CallbackInfo ci) {
        SkyboxEngine.renderHorizonLayers(renderPass, poseStack, false, starAngle, starBrightness);
    }

    @Inject(method = "renderEndSky(Lcom/mojang/renderpearl/api/commands/RenderPass;)V", at = @At("RETURN"), require = 0)
    private void aetheria$horizonAndStarsEnd(RenderPass renderPass, CallbackInfo ci) {
        SkyboxEngine.renderHorizonLayers(renderPass, null, true, 0.0F, 1.0F);
    }

    @Inject(method = "renderSunriseAndSunset(Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/blaze3d/vertex/PoseStack;FLorg/joml/Vector4fc;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$customSunsetPre(RenderPass renderPass, PoseStack poseStack, float sunAngle, Vector4fc color, CallbackInfo ci) {
        aetheria$sunsetPushed = false;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        if (!cfg.getBool("sky_sunset_show", true)) { ci.cancel(); return; }
        float sp = (float) Math.max(0.4, Math.min(2.5, cfg.getDouble("sky_sunset_spread", 1.1)));
        if (Math.abs(sp - 1.0F) > 0.02F) {
            poseStack.pushPose();
            poseStack.scale(sp, 1.0F, sp);
            aetheria$sunsetPushed = true;
        }
    }

    @Inject(method = "renderSunriseAndSunset(Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/blaze3d/vertex/PoseStack;FLorg/joml/Vector4fc;)V", at = @At("RETURN"), require = 0)
    private void aetheria$customSunsetPost(RenderPass renderPass, PoseStack poseStack, float sunAngle, Vector4fc color, CallbackInfo ci) {
        if (aetheria$sunsetPushed) { poseStack.popPose(); aetheria$sunsetPushed = false; }
    }

    @Inject(method = "renderSun(Lcom/mojang/renderpearl/api/commands/RenderPass;FLcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$customSunPre(RenderPass renderPass, float rainBrightness, PoseStack poseStack, CallbackInfo ci) {
        aetheria$sunPushed = false;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        if (!cfg.getBool("sky_sun_show", true) || (cfg.getBool("sky_img_enabled", false) && cfg.getBool("sky_img_hide_celestials", false))) {
            ci.cancel();
            return;
        }
        float sc = (float) Math.max(0.25, Math.min(4.0, cfg.getDouble("sky_sun_scale", 1.15)));
        if (Math.abs(sc - 1.0F) > 0.02F) {
            poseStack.pushPose();
            poseStack.scale(sc, 1.0F, sc);
            aetheria$sunPushed = true;
        }
        boolean forceSquare = cfg.getBool("sky_square_sun", true);
        SkyboxEngine.renderCelestialOverlay(renderPass, poseStack, true, rainBrightness, forceSquare);
        if (forceSquare) {
            if (aetheria$sunPushed) { poseStack.popPose(); aetheria$sunPushed = false; }
            ci.cancel();
        }
    }

    @Inject(method = "renderSun(Lcom/mojang/renderpearl/api/commands/RenderPass;FLcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("RETURN"), require = 0)
    private void aetheria$customSunPost(RenderPass renderPass, float rainBrightness, PoseStack poseStack, CallbackInfo ci) {
        if (aetheria$sunPushed) { poseStack.popPose(); aetheria$sunPushed = false; }
    }

    @Inject(method = "renderMoon(Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/world/level/MoonPhase;FLcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$customMoonPre(RenderPass renderPass, MoonPhase phase, float rainBrightness, PoseStack poseStack, CallbackInfo ci) {
        aetheria$moonPushed = false;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        if (!cfg.getBool("sky_moon_show", true) || (cfg.getBool("sky_img_enabled", false) && cfg.getBool("sky_img_hide_celestials", false))) {
            ci.cancel();
            return;
        }
        float sc = (float) Math.max(0.25, Math.min(4.0, cfg.getDouble("sky_moon_scale", 1.20)));
        if (Math.abs(sc - 1.0F) > 0.02F) {
            poseStack.pushPose();
            poseStack.scale(sc, 1.0F, sc);
            aetheria$moonPushed = true;
        }
        SkyboxEngine.renderCelestialOverlay(renderPass, poseStack, false, rainBrightness, false);
    }

    @Inject(method = "renderMoon(Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/world/level/MoonPhase;FLcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("RETURN"), require = 0)
    private void aetheria$customMoonPost(RenderPass renderPass, MoonPhase phase, float rainBrightness, PoseStack poseStack, CallbackInfo ci) {
        if (aetheria$moonPushed) { poseStack.popPose(); aetheria$moonPushed = false; }
    }

    @Inject(method = "renderStars(Lcom/mojang/renderpearl/api/commands/RenderPass;FLcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$customStars(RenderPass renderPass, float starBrightness, PoseStack poseStack, CallbackInfo ci) {
        if (SkyboxEngine.shouldOverrideVanillaStars()) {
            ci.cancel();
        }
    }
}