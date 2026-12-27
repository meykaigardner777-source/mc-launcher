package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.SkyboxEngine;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.SharedQuickWheel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class QuickWheelScreen extends Screen {
    private final SharedQuickWheel wheel = new SharedQuickWheel();
    private final int wheelKeyCode;
    private boolean executed = false;

    public QuickWheelScreen(int wheelKeyCode) {
        super(Component.literal("Aetheria Quick Wheel"));
        this.wheelKeyCode = wheelKeyCode;
    }

    @Override public boolean isPauseScreen() { return false; }

    private SharedQuickWheel.Actions actions(Minecraft mc) {
        return new SharedQuickWheel.Actions() {
            @Override public void toggleFullbright() {
                ClientConfig c = ClientConfig.get();
                boolean nv = !c.getBool("util_fullbright", false);
                c.setOption("util_fullbright", Boolean.valueOf(nv));
                ClientState.triggerToast("Fullbright: " + (nv ? "ON" : "OFF"));
                mc.gui.setScreen(null);
            }
            @Override public void addQuickWaypoint() {
                if (mc.player != null && mc.level != null) {
                    int x = mc.player.blockPosition().getX(), y = mc.player.blockPosition().getY(), z = mc.player.blockPosition().getZ();
                    ClientConfig.get().addWaypointAt("Quick WP #" + (ClientConfig.get().waypoints.size() + 1), x, y, z, mc.level.dimension().identifier().toString(), McBridge.data(mc).worldKey());
                    ClientState.triggerToast("+ Waypoint saved (" + x + ", " + y + ", " + z + ")");
                }
                mc.gui.setScreen(null);
            }
            @Override public void openWorldMap() { mc.gui.setScreen(new WorldMapScreen()); }
            @Override public void cycleProfile() {
                ClientConfig.get().cycleProfilePreset();
                ClientState.triggerToast("Profile: " + ClientConfig.get().activeProfile);
                mc.gui.setScreen(null);
            }
            @Override public void toggleLightOverlay() {
                ClientConfig c = ClientConfig.get();
                boolean nv = !c.getBool("vis_light_overlay", false);
                c.setOption("vis_light_overlay", Boolean.valueOf(nv));
                ClientState.triggerToast("Light Overlay: " + (nv ? "ON" : "OFF"));
                mc.gui.setScreen(null);
            }
            @Override public void toggleChunkBorders() {
                ClientConfig c = ClientConfig.get();
                boolean nv = !c.getBool("vis_chunk_borders", false);
                c.setOption("vis_chunk_borders", Boolean.valueOf(nv));
                ClientState.triggerToast("Chunk Borders: " + (nv ? "ON" : "OFF"));
                mc.gui.setScreen(null);
            }
            @Override public void launchMeteor() {
                SkyboxEngine.spawnManualMeteor();
                ClientState.triggerToast("Meteor launched!");
                mc.gui.setScreen(null);
            }
            @Override public void openMenu() { mc.gui.setScreen(new ModMenuScreen()); }
            @Override public void close() { mc.gui.setScreen(null); }
        };
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isWindowActive()) {
            executed = true;
            mc.gui.setScreen(null);
            return;
        }
        if (!executed && wheelKeyCode > 0 && !InputConstants.isKeyDown(wheelKeyCode)) {
            executed = true;
            McBridge.draw(null, mc).playClickSound();
            wheel.executeHovered(actions(mc));
            return;
        }
        wheel.render(McBridge.draw(g, mc), this.width, this.height, g.mouseX(), g.mouseY());
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean dbl) {
        Minecraft mc = Minecraft.getInstance();
        if (!executed && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            executed = true;
            McBridge.draw(null, mc).playClickSound();
            wheel.executeHovered(actions(mc));
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            executed = true;
            mc.gui.setScreen(null);
            return true;
        }
        return super.mouseClicked(event, dbl);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.key() == InputConstants.KEY_ESCAPE) {
            executed = true;
            mc.gui.setScreen(null);
            return true;
        }
        if (!executed && event.key() >= InputConstants.KEY_1 && event.key() <= InputConstants.KEY_8) {
            executed = true;
            McBridge.draw(null, mc).playClickSound();
            wheel.executeIndex(event.key() - InputConstants.KEY_1, actions(mc));
            return true;
        }
        return super.keyPressed(event);
    }
}