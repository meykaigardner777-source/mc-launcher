package dev.aetheria.client.mixin;

import dev.aetheria.client.PlayerHeadCache;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerInfo.class)
public class PlayerInfoMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true, require = 0)
    private void aetheria$overrideInfoSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        PlayerInfo self = (PlayerInfo) (Object) this;
        String name = null;
        try {
            Object prof = self.getProfile();
            if (prof != null) {
                try { name = String.valueOf(prof.getClass().getMethod("name").invoke(prof)); }
                catch (Throwable t) { name = String.valueOf(prof.getClass().getMethod("getName").invoke(prof)); }
            }
        } catch (Throwable ignored) {}
        if (name != null) {
            Identifier customTex = PlayerHeadCache.getCustomSkinTex(name);
            if (customTex != null && cir.getReturnValue() != null) {
                PlayerSkin orig = cir.getReturnValue();
                PlayerModelType model = PlayerHeadCache.isCustomSkinSlim(name) ? PlayerModelType.SLIM : PlayerModelType.CLASSIC;
                cir.setReturnValue(PlayerSkin.insecure(new ClientAsset.ResourceTexture(customTex, customTex), orig.cape(), orig.elytra(), model));
            }
        }
    }
}