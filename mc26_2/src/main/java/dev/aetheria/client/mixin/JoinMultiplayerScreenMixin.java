package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.gui.AetheriaServerListScreen;
import dev.aetheria.client.gui.AetheriaTitleScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;

@Mixin(JoinMultiplayerScreen.class)
public class JoinMultiplayerScreenMixin {
    @Unique private boolean aetheria$redirecting = false;

    @Unique
    private static Screen aetheria$extractLastScreen(Object obj) {
        try {
            for (Field f : obj.getClass().getDeclaredFields()) {
                if (Screen.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    Object v = f.get(obj);
                    if (v instanceof Screen s && s != obj) return s;
                }
            }
        } catch (Throwable ignored) {}
        return new AetheriaTitleScreen(false);
    }

    // Run at TAIL so JoinMultiplayerScreen fully initializes its serverSelectionList/servers (no NPEs)
    @Inject(method = "init", at = @At("TAIL"), require = 0)
    private void aetheria$customServerList(CallbackInfo ci) {
        if (AetheriaServerListScreen.bypassOnce) {
            AetheriaServerListScreen.bypassOnce = false;
            aetheria$redirecting = false;
            return;
        }
        if (ClientConfig.get().getBool("ui_custom_servers", true)) {
            aetheria$redirecting = true;
            Minecraft mc = Minecraft.getInstance();
            Screen parent = aetheria$extractLastScreen(this);
            mc.execute(() -> {
                if (mc.gui.screen() instanceof JoinMultiplayerScreen) {
                    mc.gui.setScreen(new AetheriaServerListScreen(parent));
                }
            });
        } else {
            aetheria$redirecting = false;
        }
    }

    // Prevent 1-frame vanilla flicker during handoff
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$suppressFlicker(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        if (aetheria$redirecting && ClientConfig.get().getBool("ui_custom_servers", true)) {
            if (g != null) g.fill(0, 0, ((Screen) (Object) this).width, ((Screen) (Object) this).height, 0xFF07080D);
            ci.cancel();
        }
    }
}