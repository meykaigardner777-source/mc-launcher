package dev.aetheria.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Unique private int aetheria$bobIdx = 0;
    @Unique private Matrix4f aetheria$preBobMat = null;
    @Unique private float aetheria$curBobPct = 1.0F;
    @Unique private float aetheria$curRotPct = 1.0F;

    @Inject(method = "renderLevel", at = @At("HEAD"), require = 0)
    private void aetheria$resetBobCounter(DeltaTracker deltaTracker, CallbackInfo ci) {
        aetheria$bobIdx = 0;
    }

    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$noHurtCam(CameraRenderState cameraRenderState, PoseStack poseStack, CallbackInfo ci) {
        ClientConfig cfg = ClientConfig.get();
        if (cfg.getBool("pvp_no_hurtcam", false)) {
            ci.cancel();
            return;
        }
        double factor = cfg.getDouble("pvp_hurtcam_factor", 1.0);
        if (factor <= 0.01) {
            ci.cancel();
        } else if (factor < 0.99) {
            poseStack.scale((float) factor, (float) factor, (float) factor);
        }
    }

    @Unique
    private boolean aetheria$bobPre(PoseStack poseStack) {
        int callIdx = aetheria$bobIdx++;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("vis_min_bobbing", false)) {
            aetheria$preBobMat = null;
            return false;
        }
        boolean isCamera = (callIdx == 0);
        double pct = isCamera ? cfg.getDouble("vis_bob_camera", 0.0) : cfg.getDouble("vis_bob_hand", 0.50);
        aetheria$curBobPct = (float) Math.max(0.0, Math.min(1.0, pct));
        aetheria$curRotPct = (isCamera && cfg.getBool("vis_bob_no_tilt", true)) ? 0.0F : aetheria$curBobPct;
        if (aetheria$curBobPct <= 0.005F && aetheria$curRotPct <= 0.005F) {
            aetheria$preBobMat = null;
            return true;
        }
        aetheria$preBobMat = new Matrix4f(poseStack.last().pose());
        return false;
    }

    @Unique
    private void aetheria$bobPost(PoseStack poseStack) {
        if (aetheria$preBobMat == null) return;
        Matrix4f pre = aetheria$preBobMat;
        aetheria$preBobMat = null;
        if (aetheria$curBobPct >= 0.995F && aetheria$curRotPct >= 0.995F) return;

        Matrix4f post = poseStack.last().pose();
        Vector3f tPre = pre.getTranslation(new Vector3f());
        Vector3f tPost = post.getTranslation(new Vector3f());
        Vector3f sPre = pre.getScale(new Vector3f());
        Quaternionf qPre = pre.getNormalizedRotation(new Quaternionf());
        Quaternionf qPost = post.getNormalizedRotation(new Quaternionf());

        tPre.lerp(tPost, aetheria$curBobPct);
        qPre.slerp(qPost, aetheria$curRotPct);
        post.translationRotateScale(tPre, qPre, sPre);
    }

    @Inject(method = "bobView(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$bobPreModern(CameraRenderState cameraRenderState, PoseStack poseStack, CallbackInfo ci) {
        if (aetheria$bobPre(poseStack)) ci.cancel();
    }

    @Inject(method = "bobView(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
            at = @At("RETURN"), require = 0)
    private void aetheria$bobPostModern(CameraRenderState cameraRenderState, PoseStack poseStack, CallbackInfo ci) {
        aetheria$bobPost(poseStack);
    }

    @Inject(method = "bobView(Lcom/mojang/blaze3d/vertex/PoseStack;F)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$bobPreLegacy(PoseStack poseStack, float partialTick, CallbackInfo ci) {
        if (aetheria$bobPre(poseStack)) ci.cancel();
    }

    @Inject(method = "bobView(Lcom/mojang/blaze3d/vertex/PoseStack;F)V",
            at = @At("RETURN"), require = 0)
    private void aetheria$bobPostLegacy(PoseStack poseStack, float partialTick, CallbackInfo ci) {
        aetheria$bobPost(poseStack);
    }
}