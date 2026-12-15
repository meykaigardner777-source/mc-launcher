package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin {
    @Inject(method = "shouldShowName", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$suppressVanillaPlayerNametag(Entity entity, double distSq, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Player && ClientConfig.get().getBool("vis_nametags", false)) {
            cir.setReturnValue(Boolean.FALSE);
        }
    }
}