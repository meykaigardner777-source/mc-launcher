package dev.aetheria.client.mixin;

import dev.aetheria.client.PlayerHeadCache;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
public class AbstractClientPlayerMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true, require = 0)
    private void aetheria$overridePlayerSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        AbstractClientPlayer self = (AbstractClientPlayer) (Object) this;
        String name = self.getName().getString();
        Identifier customTex = PlayerHeadCache.getCustomSkinTex(name);
        if (customTex != null && cir.getReturnValue() != null) {
            PlayerSkin orig = cir.getReturnValue();
            PlayerModelType model = PlayerHeadCache.isCustomSkinSlim(name) ? PlayerModelType.SLIM : PlayerModelType.CLASSIC;
            cir.setReturnValue(PlayerSkin.insecure(new ClientAsset.ResourceTexture(customTex, customTex), orig.cape(), orig.elytra(), model));
        }
    }
}