package dev.aetheria.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.aetheria.client.ResourcePackHelper;
import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public class ScreenEffectRendererMixin {
    @Unique private static boolean aetheria$firePushed = false;

    @Inject(method = "submitFire", at = @At("HEAD"), require = 0)
    private static void aetheria$lowFirePre(PoseStack ps, SubmitNodeCollector snc, TextureAtlasSprite sp, CallbackInfo ci) {
        aetheria$firePushed = false;
        ClientConfig cfg = ClientConfig.get();
        if (cfg.getBool("pvp_low_fire", true) && (cfg.getBool("pvp_low_fire_override_rp", true) || !ResourcePackHelper.hasCustomFire())) {
            ps.pushPose();
            ps.translate(0.0, cfg.getDouble("pvp_low_fire_offset", -0.32), 0.0);
            aetheria$firePushed = true;
        }
    }

    @Inject(method = "submitFire", at = @At("RETURN"), require = 0)
    private static void aetheria$lowFirePost(PoseStack ps, SubmitNodeCollector snc, TextureAtlasSprite sp, CallbackInfo ci) {
        if (aetheria$firePushed) {
            ps.popPose();
            aetheria$firePushed = false;
        }
    }
}