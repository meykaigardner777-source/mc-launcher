package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.gui.AetheriaSoundScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;

@Mixin(SoundOptionsScreen.class)
public class SoundOptionsScreenMixin {
    @Inject(method = "init", at = @At("TAIL"), require = 0)
    private void aetheria$customSound(CallbackInfo ci) {
        if (AetheriaSoundScreen.bypassOnce) { AetheriaSoundScreen.bypassOnce = false; return; }
        if (!ClientConfig.get().getBool("ui_custom_sound", true)) return;
        Screen parent = null;
        try {
            for (Class<?> c = SoundOptionsScreen.class; c != null; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Screen.class.isAssignableFrom(f.getType())) { f.setAccessible(true); Object v = f.get(this); if (v instanceof Screen s && s != (Object) this) { parent = s; break; } }
                }
                if (parent != null) break;
            }
        } catch (Throwable ignored) {}
        final Screen p = parent;
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> { if (mc.gui.screen() instanceof SoundOptionsScreen) mc.gui.setScreen(new AetheriaSoundScreen(p)); });
    }
}