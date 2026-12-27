package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(OptionInstance.class)
public class OptionInstanceMixin {
    @Inject(method = "get", at = @At("RETURN"), cancellable = true, require = 0)
    private void aetheria$optOverrides(CallbackInfoReturnable<Object> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) return;
        if ((Object) this == mc.options.gamma()) {
            ClientConfig cfg = ClientConfig.get();
            if (mc.level != null && cfg.getBool("util_fullbright", false)) {
                cir.setReturnValue(Double.valueOf(cfg.getDouble("util_fullbright_level", 12.0)));
            }
        } else if ((Object) this == mc.options.framerateLimit()) {
            if (mc.getWindow() != null && !mc.isWindowActive() && ClientConfig.get().getBool("perf_unfocused_fps", true)) {
                cir.setReturnValue(Integer.valueOf(30));
            }
        } else if ((Object) this == mc.options.getSoundSourceOptionInstance(SoundSource.MASTER)) {
            if (mc.getWindow() != null && !mc.isWindowActive() && ClientConfig.get().getBool("perf_mute_unfocused", false)) {
                cir.setReturnValue(Double.valueOf(0.0));
            }
        } else if ((Object) this == mc.options.cloudStatus()) {
            ClientConfig cfg = ClientConfig.get();
            if (mc.level != null && cfg.getBool("amb_enabled", true) && cfg.getBool("amb_clouds_enabled", true) && cfg.getBool("amb_cloud_hide_vanilla", true)) {
                cir.setReturnValue(net.minecraft.client.CloudStatus.OFF);
            }
        }
    }
}