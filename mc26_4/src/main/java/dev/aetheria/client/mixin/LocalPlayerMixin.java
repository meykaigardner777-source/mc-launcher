package dev.aetheria.client.mixin;

import dev.aetheria.client.DamageNumbersEngine;
import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {
    @Unique private boolean aetheria$critGuard = false;

    @Inject(method = "crit", at = @At("HEAD"), require = 0)
    private void aetheria$critMult(Entity target, CallbackInfo ci) {
        if (aetheria$critGuard) return;
        if (target != null) DamageNumbersEngine.markPlayerCrit(target.getId());
        int mult = (int) Math.round(ClientConfig.get().getDouble("part_crit_mult", 1.0));
        if (mult > 1) {
            aetheria$critGuard = true;
            try {
                LocalPlayer self = (LocalPlayer) (Object) this;
                for (int i = 1; i < Math.min(5, mult); i++) self.crit(target);
            } finally {
                aetheria$critGuard = false;
            }
        }
    }

    @Inject(method = "magicCrit", at = @At("HEAD"), require = 0)
    private void aetheria$magicCritMult(Entity target, CallbackInfo ci) {
        if (aetheria$critGuard) return;
        int mult = (int) Math.round(ClientConfig.get().getDouble("part_crit_mult", 1.0));
        if (mult > 1) {
            aetheria$critGuard = true;
            try {
                LocalPlayer self = (LocalPlayer) (Object) this;
                for (int i = 1; i < Math.min(5, mult); i++) self.magicCrit(target);
            } finally {
                aetheria$critGuard = false;
            }
        }
    }
}