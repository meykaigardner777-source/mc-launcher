package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.common.SharedPauseScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.function.Consumer;

public class AetheriaPauseScreen extends Screen {
    private final SharedPauseScreen pauseUi;
    private final boolean editorMode;

    public AetheriaPauseScreen() { this(false); }
    public AetheriaPauseScreen(boolean editorMode) {
        super(Component.literal(editorMode ? "Aetheria Pause Editor" : "Aetheria Pause"));
        this.editorMode = editorMode;
        this.pauseUi = new SharedPauseScreen(editorMode);
    }
    @Override public boolean isInputCaptured() { return pauseUi.isCapturingInput(); }
    @Override public boolean isPauseScreen() { return !editorMode; }

    private Screen openReflectiveScreen(Minecraft mc, String... classNames) {
        for (String clsName : classNames) {
            try {
                Class<?> cls = Class.forName(clsName);
                for (Constructor<?> c : cls.getConstructors()) {
                    Class<?>[] pt = c.getParameterTypes();
                    if (pt.length == 3 && Screen.class.isAssignableFrom(pt[0]) && pt[1] == Options.class) {
                        if (pt[2].isAssignableFrom(mc.getLanguageManager().getClass())) {
                            return (Screen) c.newInstance(AetheriaPauseScreen.this, mc.options, mc.getLanguageManager());
                        }
                    } else if (pt.length == 2 && Screen.class.isAssignableFrom(pt[0]) && pt[1] == Options.class) {
                        return (Screen) c.newInstance(AetheriaPauseScreen.this, mc.options);
                    } else if (pt.length == 2 && Screen.class.isAssignableFrom(pt[0]) && pt[1] == Minecraft.class) {
                        return (Screen) c.newInstance(AetheriaPauseScreen.this, mc);
                    } else if (pt.length == 3 && Screen.class.isAssignableFrom(pt[0]) && pt[1] == Minecraft.class && pt[2] == Options.class) {
                        return (Screen) c.newInstance(AetheriaPauseScreen.this, mc, mc.options);
                    } else if (pt.length == 1 && Screen.class.isAssignableFrom(pt[0])) {
                        return (Screen) c.newInstance(AetheriaPauseScreen.this);
                    }
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private SharedPauseScreen.HostActions actions(Minecraft mc) {
        return new SharedPauseScreen.HostActions() {
            @Override public void resumeGame() { mc.gui.setScreen(null); }
            @Override public void openModMenu() { mc.gui.setScreen(new ModMenuScreen()); }
            @Override public void openModMenuTab(String tab) { mc.gui.setScreen(new ModMenuScreen(null, tab)); }
            @Override public void openHudEditor() { mc.gui.setScreen(new HudEditorScreen()); }
            @Override public void openWorldMap() { mc.gui.setScreen(new WorldMapScreen()); }
            @Override public void openWaypoints() { mc.gui.setScreen(new ModMenuScreen(null, "waypoints")); }
            @Override public void openOptions() { if (dev.aetheria.client.common.ClientConfig.get().getBool("ui_custom_options", true)) mc.gui.setScreen(new AetheriaOptionsScreen(AetheriaPauseScreen.this)); else { AetheriaOptionsScreen.bypassOnce = true; mc.gui.setScreen(new OptionsScreen(AetheriaPauseScreen.this, mc.options, false)); } }
            @Override public void openVideoSettings() {
                dev.aetheria.client.common.ClientConfig cfg = dev.aetheria.client.common.ClientConfig.get();
                if (cfg.getBool("ui_video_prefer_sodium", false) && AetheriaScreenHelper.isSodiumLoaded()) { Screen s = AetheriaScreenHelper.createSodiumVideoScreen(AetheriaPauseScreen.this); if (s != null) { mc.gui.setScreen(s); return; } }
                if (cfg.getBool("ui_custom_video", true)) { mc.gui.setScreen(new AetheriaVideoSettingsScreen(AetheriaPauseScreen.this)); return; }
                AetheriaVideoSettingsScreen.bypassOnce = true;
                Screen s = AetheriaScreenHelper.createSodiumVideoScreen(AetheriaPauseScreen.this);
                if (s == null) s = openReflectiveScreen(mc, "net.minecraft.client.gui.screens.options.VideoSettingsScreen");
                mc.gui.setScreen(s != null ? s : new OptionsScreen(AetheriaPauseScreen.this, mc.options, false));
            }
            @Override public void openSoundSettings() {
                if (dev.aetheria.client.common.ClientConfig.get().getBool("ui_custom_sound", true)) { mc.gui.setScreen(new AetheriaSoundScreen(AetheriaPauseScreen.this)); return; }
                AetheriaSoundScreen.bypassOnce = true;
                Screen s = openReflectiveScreen(mc, "net.minecraft.client.gui.screens.options.SoundOptionsScreen");
                mc.gui.setScreen(s != null ? s : new OptionsScreen(AetheriaPauseScreen.this, mc.options, false));
            }
            @Override public void openControls() {
                if (dev.aetheria.client.common.ClientConfig.get().getBool("ui_custom_controls", true)) { mc.gui.setScreen(new AetheriaControlsScreen(AetheriaPauseScreen.this)); return; }
                AetheriaControlsScreen.bypassOnce = true;
                Screen s = openReflectiveScreen(mc, "net.minecraft.client.gui.screens.options.controls.ControlsScreen", "net.minecraft.client.gui.screens.options.controls.KeyBindsScreen");
                mc.gui.setScreen(s != null ? s : new OptionsScreen(AetheriaPauseScreen.this, mc.options, false));
            }
            @Override public void openLanguage() {
                Screen s = openReflectiveScreen(mc, "net.minecraft.client.gui.screens.options.LanguageSelectScreen");
                mc.gui.setScreen(s != null ? s : new OptionsScreen(AetheriaPauseScreen.this, mc.options, false));
            }
            @Override public void openSkinCustomization() {
                if (dev.aetheria.client.common.ClientConfig.get().getBool("ui_custom_skin", true)) { mc.gui.setScreen(new AetheriaSkinScreen(AetheriaPauseScreen.this)); return; }
                AetheriaSkinScreen.bypassOnce = true;
                Screen s = openReflectiveScreen(mc, "net.minecraft.client.gui.screens.options.SkinCustomizationScreen");
                mc.gui.setScreen(s != null ? s : new OptionsScreen(AetheriaPauseScreen.this, mc.options, false));
            }
            @Override public void openResourcePacks() {
                try {
                    Class<?> cls = Class.forName("net.minecraft.client.gui.screens.packs.PackSelectionScreen");
                    Object repo = mc.getResourcePackRepository();
                    Path dir = mc.getResourcePackDirectory();
                    Consumer<Object> apply = r -> {
                        try { mc.options.getClass().getMethod("updateResourcePacks", repo.getClass()).invoke(mc.options, r); } catch (Throwable ignored) {}
                        mc.gui.setScreen(AetheriaPauseScreen.this);
                    };
                    for (Constructor<?> c : cls.getConstructors()) {
                        Class<?>[] pt = c.getParameterTypes();
                        if (pt.length == 4 && pt[0].isAssignableFrom(repo.getClass()) && pt[1] == Consumer.class && pt[2] == Path.class && pt[3] == Component.class) {
                            mc.gui.setScreen((Screen) c.newInstance(repo, apply, dir, Component.translatable("resourcePack.title")));
                            return;
                        }
                    }
                } catch (Throwable ignored) {}
                openOptions();
            }
            @Override public void openServerList() { mc.gui.setScreen(new AetheriaServerListScreen(AetheriaPauseScreen.this)); }
            @Override public void openAdvancements() {
                try {
                    if (mc.player != null && mc.player.connection != null) {
                        Class<?> cls = Class.forName("net.minecraft.client.gui.screens.advancements.AdvancementsScreen");
                        Object advMgr = mc.player.connection.getAdvancements();
                        for (Constructor<?> c : cls.getConstructors()) {
                            if (c.getParameterCount() == 2) { mc.gui.setScreen((Screen) c.newInstance(advMgr, AetheriaPauseScreen.this)); return; }
                            if (c.getParameterCount() == 1) { mc.gui.setScreen((Screen) c.newInstance(advMgr)); return; }
                        }
                    }
                } catch (Throwable ignored) {}
                openOptions();
            }
            @Override public void openStats() {
                try {
                    if (mc.player != null) {
                        Class<?> cls = Class.forName("net.minecraft.client.gui.screens.achievement.StatsScreen");
                        Object stats = mc.player.getStats();
                        for (Constructor<?> c : cls.getConstructors()) {
                            if (c.getParameterCount() == 2 && Screen.class.isAssignableFrom(c.getParameterTypes()[0])) {
                                mc.gui.setScreen((Screen) c.newInstance(AetheriaPauseScreen.this, stats));
                                return;
                            }
                        }
                    }
                } catch (Throwable ignored) {}
                openOptions();
            }
            @Override public void openToLan() {
                if (mc.getSingleplayerServer() == null) return;
                Screen s = openReflectiveScreen(mc, "net.minecraft.client.gui.screens.ShareToLanScreen");
                if (s != null) mc.gui.setScreen(s);
            }
            @Override public void exitEditor() {
                mc.gui.setScreen(mc.level != null ? new AetheriaPauseScreen(false) : new ModMenuScreen(null, "pause_screen"));
            }
            @Override public void disconnect() {
                boolean isSp = mc.getSingleplayerServer() != null;
                Screen target = isSp ? new AetheriaTitleScreen(false) : new AetheriaServerListScreen(new AetheriaTitleScreen(false));
                try {
                    if (mc.level != null) {
                        boolean discCalled = false;
                        for (Method m : mc.level.getClass().getMethods()) {
                            if ("disconnect".equals(m.getName()) && m.getParameterCount() == 1 && m.getParameterTypes()[0] == Component.class) {
                                m.invoke(mc.level, Component.literal("Disconnected"));
                                discCalled = true; break;
                            }
                        }
                        if (!discCalled) {
                            for (Method m : mc.level.getClass().getMethods()) {
                                if ("disconnect".equals(m.getName()) && m.getParameterCount() == 0) { m.invoke(mc.level); break; }
                            }
                        }
                    }
                } catch (Throwable ignored) {}
                try {
                    if (isSp) {
                        for (Method m : mc.getClass().getMethods()) {
                            if ("disconnectWithSavingScreen".equals(m.getName()) && m.getParameterCount() == 0) {
                                m.invoke(mc); return;
                            }
                        }
                    }
                    for (Method m : mc.getClass().getMethods()) {
                        if ("disconnect".equals(m.getName()) && m.getParameterCount() == 3 && m.getParameterTypes()[0] == Screen.class) {
                            m.invoke(mc, target, Boolean.FALSE, Boolean.FALSE); return;
                        }
                    }
                    for (Method m : mc.getClass().getMethods()) {
                        if ("disconnect".equals(m.getName()) && m.getParameterCount() == 2 && m.getParameterTypes()[0] == Screen.class) {
                            m.invoke(mc, target, Boolean.FALSE); return;
                        }
                    }
                    for (Method m : mc.getClass().getMethods()) {
                        if ("disconnect".equals(m.getName()) && m.getParameterCount() == 1 && m.getParameterTypes()[0] == Screen.class) {
                            m.invoke(mc, target); return;
                        }
                    }
                    for (Method m : mc.getClass().getMethods()) {
                        if ("disconnect".equals(m.getName()) && m.getParameterCount() == 0) { m.invoke(mc); break; }
                    }
                } catch (Throwable ignored) {}
                mc.gui.setScreen(target);
            }
        };
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY();
        Minecraft mc = Minecraft.getInstance();
        pauseUi.render(McBridge.draw(g, mc), McBridge.data(mc), this.width, this.height, mx, my);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean dbl) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            Minecraft mc = Minecraft.getInstance();
            if (pauseUi.mouseClicked(McBridge.draw(null, mc), McBridge.data(mc), this.width, this.height, event.x(), event.y(), actions(mc))) return true;
        }
        return super.mouseClicked(event, dbl);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return (event.button() == InputConstants.MOUSE_BUTTON_LEFT && pauseUi.mouseDragged(event.x(), event.y())) || super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        return (event.button() == InputConstants.MOUSE_BUTTON_LEFT && pauseUi.mouseReleased()) || super.mouseReleased(event);
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        return pauseUi.mouseScrolled(sy) || super.mouseScrolled(mx, my, sx, sy);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        Minecraft mc = Minecraft.getInstance();
        boolean ctrl = InputConstants.isKeyDown(mc.getWindow(), InputConstants.KEY_LCONTROL) || InputConstants.isKeyDown(mc.getWindow(), InputConstants.KEY_RCONTROL);
        if (pauseUi.keyPressedCode(event.key(), ctrl, McBridge.draw(null, mc), actions(mc))) return true;
        if (event.key() == InputConstants.KEY_ESCAPE) {
            mc.gui.setScreen(editorMode ? (mc.level != null ? new AetheriaPauseScreen(false) : new ModMenuScreen(null, "pause_screen")) : null);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean charTyped(CharacterEvent event) {
        String s = event.codepointAsString();
        return (s != null && s.length() == 1 && pauseUi.charTyped(s.charAt(0))) || super.charTyped(event);
    }
}