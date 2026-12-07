package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LightTexture.class)
public class LightTextureMixin {
    @Inject(method = "getBrightness", at = @At("RETURN"), cancellable = true, require = 0)
    private static void aetheria$fullbright(DimensionType dim, int level, CallbackInfoReturnable<Float> cir) {
        if (ClientConfig.get().getBool("util_fullbright", false)) {
            cir.setReturnValue(Float.valueOf(1.0F));
        }
    }
}