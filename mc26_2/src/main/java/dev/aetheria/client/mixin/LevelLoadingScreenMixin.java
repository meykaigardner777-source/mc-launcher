package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.gui.AetheriaLoadingOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;

@Mixin(LevelLoadingScreen.class)
public class LevelLoadingScreenMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria(GuiGraphicsExtractor g, CallbackInfo ci) {
        int mx = g.mouseX(), my = g.mouseY();
        if (!ClientConfig.get().getBool("ui_custom_loading", true)) return;
        float pct = -1.0F;
        try {
            for (Field f : LevelLoadingScreen.class.getDeclaredFields()) {
                if (f.getType() == float.class) {
                    f.setAccessible(true);
                    float val = f.getFloat(this);
                    if (val >= 0.0F && val <= 1.0F) { pct = val; break; }
                }
            }
        } catch (Throwable ignored) {}
        String sub = pct >= 0.0F ? ("Generating & loading terrain (" + Math.round(pct * 100.0F) + "%)") : "Loading world...";
        AetheriaLoadingOverlay.render(g, (Screen) (Object) this, "AETHERIA WORLD LOADING", sub, pct, mx, my, false);
        ci.cancel();
    }
}