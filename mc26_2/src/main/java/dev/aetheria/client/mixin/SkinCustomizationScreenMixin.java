package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.gui.AetheriaSkinScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;

@Mixin(SkinCustomizationScreen.class)
public class SkinCustomizationScreenMixin {
    @Inject(method = "init", at = @At("TAIL"), require = 0)
    private void aetheria$customSkin(CallbackInfo ci) {
        if (AetheriaSkinScreen.bypassOnce) { AetheriaSkinScreen.bypassOnce = false; return; }
        if (!ClientConfig.get().getBool("ui_custom_skin", true)) return;
        Screen parent = null;
        try {
            for (Class<?> c = SkinCustomizationScreen.class; c != null; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Screen.class.isAssignableFrom(f.getType())) { f.setAccessible(true); Object v = f.get(this); if (v instanceof Screen s && s != (Object) this) { parent = s; break; } }
                }
                if (parent != null) break;
            }
        } catch (Throwable ignored) {}
        final Screen p = parent;
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> { if (mc.gui.screen() instanceof SkinCustomizationScreen) mc.gui.setScreen(new AetheriaSkinScreen(p)); });
    }
}