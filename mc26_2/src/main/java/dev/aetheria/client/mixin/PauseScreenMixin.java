package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.gui.AetheriaPauseScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;

@Mixin(PauseScreen.class)
public class PauseScreenMixin {
    @Inject(method = "init", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$customPause(CallbackInfo ci) {
        if (!ClientConfig.get().getBool("ui_custom_pause", true)) return;
        boolean showMenu = true;
        try {
            Object r = ((Object) this).getClass().getMethod("showsPauseMenu").invoke(this);
            if (r instanceof Boolean b) showMenu = b.booleanValue();
        } catch (Throwable ignored) {
            try {
                for (Field f : PauseScreen.class.getDeclaredFields()) {
                    if (f.getType() == boolean.class) {
                        f.setAccessible(true);
                        showMenu = f.getBoolean(this);
                        break;
                    }
                }
            } catch (Throwable ignored2) {}
        }
        if (showMenu) {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { if (mc.gui.screen() instanceof PauseScreen) mc.gui.setScreen(new AetheriaPauseScreen()); });
            ci.cancel();
        }
    }
}