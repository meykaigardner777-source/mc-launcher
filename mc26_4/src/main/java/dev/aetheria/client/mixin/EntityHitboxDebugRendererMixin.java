package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.util.debug.DebugValueAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityHitboxDebugRenderer.class)
public class EntityHitboxDebugRendererMixin {
    @Inject(method = "emitGizmos", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$suppressVanillaHitboxes(double camX, double camY, double camZ, DebugValueAccess values, Frustum frustum, float partialTicks, CallbackInfo ci) {
        ClientConfig cfg = ClientConfig.get();
        if (cfg.getBool("hb_enabled", false) && !cfg.getBool("hb_only_f3b", false)) {
            ci.cancel();
        }
    }
}