package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.gui.AetheriaServerListScreen;
import dev.aetheria.client.gui.AetheriaTitleScreen;
import net.minecraft.client.Minecraft;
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

    @Inject(method = "init", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$customServerList(CallbackInfo ci) {
        if (AetheriaServerListScreen.bypassOnce) {
            AetheriaServerListScreen.bypassOnce = false;
            return;
        }
        if (ClientConfig.get().getBool("ui_custom_servers", true)) {
            Minecraft mc = Minecraft.getInstance();
            Screen parent = aetheria$extractLastScreen(this);
            mc.execute(() -> {
                if (mc.gui.screen() instanceof JoinMultiplayerScreen) {
                    mc.gui.setScreen(new AetheriaServerListScreen(parent));
                }
            });
            ci.cancel();
        }
    }
}