package dev.aetheria.client.gui;

import dev.aetheria.client.McBridge;
import dev.aetheria.client.TitleBgEngine;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.UiBridge;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Method;

public final class AetheriaScreenHelper {
    private AetheriaScreenHelper() {}

    public static void drawBackdrop(GuiGraphicsExtractor g, Minecraft mc, int sw, int sh, int mx, int my) {
        ClientConfig cfg = ClientConfig.get();
        if (mc.level == null) {
            float parX = cfg.getBool("title_bg_parallax", true) ? (((mx / (float) Math.max(1, sw)) - 0.5F) * 2.0F) : 0.0F;
            float parY = cfg.getBool("title_bg_parallax", true) ? (((my / (float) Math.max(1, sh)) - 0.5F) * 2.0F) : 0.0F;
            TitleBgEngine.draw(g, mc, cfg.getString("title_bg_style", "mc_panorama"),
                    sw, sh, parX, parY, ClientState.getAccentColor(),
                    cfg.getDouble("title_bg_speed", 1.0),
                    Math.max(0.28, cfg.getDouble("title_bg_blur", 0.0)),
                    Math.max(0.28, cfg.getDouble("title_bg_dim", 0.18)),
                    cfg.getString("title_panorama_preset", "vanilla"));
        } else {
            if (cfg.getBool("ui_menu_blur", true)) McBridge.draw(g, mc).blurBackground();
            g.fill(0, 0, sw, sh, 0x8805060B);
        }
    }

    public static boolean drawBtn(UiBridge.UiDraw u, int x, int y, int w, int h, String txt, int bg, int fg, int mx, int my, boolean click) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        if (!click) {
            u.drawGlassCard(x, y, w, h, 5, hov ? ClientState.brightenArgb(bg, 18) : bg, hov ? ClientState.getAccentColor() : ClientState.getThemeBorder());
            u.text(txt, x + (w - u.textWidth(txt)) / 2, y + (h - 7) / 2, fg, false);
        }
        if (hov && click) { u.playClickSound(); return true; }
        return false;
    }

    public static boolean isSodiumLoaded() { return FabricLoader.getInstance().isModLoaded("sodium"); }
    public static boolean isIrisLoaded() { return FabricLoader.getInstance().isModLoaded("iris"); }

    public static Screen createSodiumVideoScreen(Screen parent) {
        String[] clsNames = {
            "net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen",
            "net.caffeinemc.mods.sodium.client.gui.SodiumOptionsGUI",
            "me.jellysquid.mods.sodium.client.gui.SodiumOptionsGUI"
        };
        for (String cn : clsNames) {
            try {
                Class<?> cls = Class.forName(cn);
                try {
                    Method m = cls.getMethod("createScreen", Screen.class);
                    Object s = m.invoke(null, parent);
                    if (s instanceof Screen sc) return sc;
                } catch (Throwable ignored) {}
                try {
                    return (Screen) cls.getConstructor(Screen.class).newInstance(parent);
                } catch (Throwable ignored) {}
            } catch (Throwable ignored) {}
        }
        return null;
    }

    public static Screen createIrisShaderScreen(Screen parent) {
        for (String cn : new String[]{"net.irisshaders.iris.gui.screen.ShaderPackScreen", "net.coderbot.iris.gui.screen.ShaderPackScreen"}) {
            try { return (Screen) Class.forName(cn).getConstructor(Screen.class).newInstance(parent); } catch (Throwable ignored) {}
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    public static OptionInstance<Object> findOption(Object options, String... methodNames) {
        if (options == null) return null;
        for (String mn : methodNames) {
            try {
                Object r = options.getClass().getMethod(mn).invoke(options);
                if (r instanceof OptionInstance<?> oi) return (OptionInstance<Object>) oi;
            } catch (Throwable ignored) {}
        }
        return null;
    }
}