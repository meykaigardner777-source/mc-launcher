package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.common.SharedPauseScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Method;

public class AetheriaPauseScreen extends Screen {
    private final SharedPauseScreen pauseUi = new SharedPauseScreen();

    public AetheriaPauseScreen() { super(Component.literal("Aetheria Pause")); }
    @Override public boolean isPauseScreen() { return true; }

    private SharedPauseScreen.HostActions actions(Minecraft mc) {
        return new SharedPauseScreen.HostActions() {
            @Override public void resumeGame() { mc.gui.setScreen(null); }
            @Override public void openModMenu() { mc.gui.setScreen(new ModMenuScreen()); }
            @Override public void openHudEditor() { mc.gui.setScreen(new HudEditorScreen()); }
            @Override public void openWorldMap() { mc.gui.setScreen(new WorldMapScreen()); }
            @Override public void openWaypoints() { mc.gui.setScreen(new ModMenuScreen(null, "waypoints")); }
            @Override public void openOptions() { mc.gui.setScreen(new OptionsScreen(AetheriaPauseScreen.this, mc.options, false)); }
            @Override public void openServerList() { mc.gui.setScreen(new AetheriaServerListScreen(AetheriaPauseScreen.this)); }
            @Override public void openAdvancements() {
                try {
                    if (mc.player != null && mc.player.connection != null) {
                        Class<?> cls = Class.forName("net.minecraft.client.gui.screens.advancements.AdvancementsScreen");
                        Object advMgr = mc.player.connection.getClass().getMethod("getAdvancements").invoke(mc.player.connection);
                        for (java.lang.reflect.Constructor<?> c : cls.getConstructors()) {
                            if (c.getParameterCount() == 2) { mc.gui.setScreen((Screen) c.newInstance(advMgr, AetheriaPauseScreen.this)); return; }
                            if (c.getParameterCount() == 1) { mc.gui.setScreen((Screen) c.newInstance(advMgr)); return; }
                        }
                    }
                } catch (Throwable ignored) {}
                openOptions();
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

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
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

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            Minecraft.getInstance().gui.setScreen(null);
            return true;
        }
        return super.keyPressed(event);
    }
}
