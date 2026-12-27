package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.gui.AetheriaScreenHelper;
import dev.aetheria.client.gui.AetheriaVideoSettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;

@Mixin(VideoSettingsScreen.class)
public class VideoSettingsScreenMixin {
    @Inject(method = "init", at = @At("TAIL"), require = 0)
    private void aetheria$customVideo(CallbackInfo ci) {
        if (AetheriaVideoSettingsScreen.bypassOnce) { AetheriaVideoSettingsScreen.bypassOnce = false; return; }
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("ui_custom_video", true) && !(cfg.getBool("ui_video_prefer_sodium", false) && AetheriaScreenHelper.isSodiumLoaded())) return;
        Screen parent = null;
        try {
            for (Class<?> c = VideoSettingsScreen.class; c != null; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Screen.class.isAssignableFrom(f.getType())) { f.setAccessible(true); Object v = f.get(this); if (v instanceof Screen s && s != (Object) this) { parent = s; break; } }
                }
                if (parent != null) break;
            }
        } catch (Throwable ignored) {}
        final Screen p = parent;
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.gui.screen() instanceof VideoSettingsScreen) {
                if (cfg.getBool("ui_video_prefer_sodium", false) && AetheriaScreenHelper.isSodiumLoaded()) {
                    Screen sod = AetheriaScreenHelper.createSodiumVideoScreen(p);
                    if (sod != null) { mc.gui.setScreen(sod); return; }
                }
                if (cfg.getBool("ui_custom_video", true)) mc.gui.setScreen(new AetheriaVideoSettingsScreen(p));
            }
        });
    }
}