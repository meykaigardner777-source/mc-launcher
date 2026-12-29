package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.MusicEngine;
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

    private void toggleBool(String opt, String label, boolean def) {
        ClientConfig c = ClientConfig.get();
        boolean nv = !c.getBool(opt, def);
        c.setOption(opt, Boolean.valueOf(nv));
        ClientState.triggerToast(label + ": " + (nv ? "ON" : "OFF"));
    }

    private void runMacro(Minecraft mc, int num) {
        ClientConfig c = ClientConfig.get();
        String cmd = c.getString("wheel_macro" + num + "_cmd", "");
        if (!cmd.trim().isEmpty()) {
            McBridge.draw(null, mc).sendChatMessage(ClientState.expandChatEmojis(cmd.trim()));
        }
        mc.gui.setScreen(null);
    }

    private SharedQuickWheel.Actions actions(Minecraft mc) {
        return new SharedQuickWheel.Actions() {
            @Override public void executeAction(String actionId) {
                if ("fullbright".equals(actionId)) {
                    toggleBool("util_fullbright", "Fullbright", false);
                    mc.gui.setScreen(null);
                } else if ("quick_wp".equals(actionId)) {
                    if (mc.player != null && mc.level != null) {
                        int x = mc.player.blockPosition().getX(), y = mc.player.blockPosition().getY(), z = mc.player.blockPosition().getZ();
                        ClientConfig.get().addWaypointAt("Quick WP #" + (ClientConfig.get().waypoints.size() + 1), x, y, z, mc.level.dimension().identifier().toString(), McBridge.data(mc).worldKey());
                        ClientState.triggerToast("+ Waypoint saved (" + x + ", " + y + ", " + z + ")");
                    }
                    mc.gui.setScreen(null);
                } else if ("worldmap".equals(actionId)) {
                    mc.gui.setScreen(new WorldMapScreen());
                } else if ("cycle_prof".equals(actionId)) {
                    ClientConfig.get().cycleProfilePreset();
                    ClientState.triggerToast("Profile: " + ClientConfig.get().activeProfile);
                    mc.gui.setScreen(null);
                } else if ("music_play_pause".equals(actionId)) {
                    MusicEngine.togglePlayPause();
                    mc.gui.setScreen(null);
                } else if ("music_next".equals(actionId)) {
                    MusicEngine.nextTrack();
                    mc.gui.setScreen(null);
                } else if ("music_prev".equals(actionId)) {
                    MusicEngine.prevTrack();
                    mc.gui.setScreen(null);
                } else if ("music_lyrics".equals(actionId)) {
                    toggleBool("lyrics_enabled", "Show Lyrics", true);
                    mc.gui.setScreen(null);
                } else if ("shulker_tip".equals(actionId)) {
                    toggleBool("shulker_enabled", "Shulker Tooltips", true);
                    mc.gui.setScreen(null);
                } else if ("dmg_nums".equals(actionId)) {
                    toggleBool("dmg_enabled", "Damage Numbers", true);
                    mc.gui.setScreen(null);
                } else if ("nametags".equals(actionId)) {
                    toggleBool("vis_nametags", "Clean Nametags", false);
                    mc.gui.setScreen(null);
                } else if ("light_overlay".equals(actionId)) {
                    toggleBool("vis_light_overlay", "Light Overlay", false);
                    mc.gui.setScreen(null);
                } else if ("chunk_borders".equals(actionId)) {
                    toggleBool("vis_chunk_borders", "Chunk Borders", false);
                    mc.gui.setScreen(null);
                } else if ("meteor".equals(actionId)) {
                    SkyboxEngine.spawnManualMeteor();
                    ClientState.triggerToast("Meteor launched!");
                    mc.gui.setScreen(null);
                } else if ("mod_menu".equals(actionId)) {
                    mc.gui.setScreen(new ModMenuScreen());
                } else if ("hud_editor".equals(actionId)) {
                    mc.gui.setScreen(new HudEditorScreen());
                } else if ("waypoints".equals(actionId)) {
                    mc.gui.setScreen(new ModMenuScreen(null, "waypoints"));
                } else if ("skybox".equals(actionId)) {
                    mc.gui.setScreen(new ModMenuScreen("skybox", "skybox"));
                } else if ("clouds".equals(actionId)) {
                    toggleBool("amb_clouds_enabled", "3D Clouds", true);
                    mc.gui.setScreen(null);
                } else if ("togglesprint".equals(actionId)) {
                    toggleBool("pvp_togglesprint", "ToggleSprint", true);
                    mc.gui.setScreen(null);
                } else if ("freelook".equals(actionId)) {
                    toggleBool("util_freelook", "FreeLook", true);
                    mc.gui.setScreen(null);
                } else if ("hitboxes".equals(actionId)) {
                    toggleBool("hb_enabled", "Hitboxes", false);
                    mc.gui.setScreen(null);
                } else if ("block_outline".equals(actionId)) {
                    toggleBool("bo_enabled", "Block Outline", false);
                    mc.gui.setScreen(null);
                } else if ("macro_1".equals(actionId)) {
                    runMacro(mc, 1);
                } else if ("macro_2".equals(actionId)) {
                    runMacro(mc, 2);
                } else if ("macro_3".equals(actionId)) {
                    runMacro(mc, 3);
                } else {
                    mc.gui.setScreen(null);
                }
            }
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
        boolean toggleMode = ClientConfig.get().getBool("wheel_toggle_mode", false);
        if (!toggleMode && !executed && wheelKeyCode > 0 && wheelKeyCode < 512 && !InputConstants.isKeyDown(wheelKeyCode)) {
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
        if (ClientConfig.get().getBool("wheel_toggle_mode", false) && wheelKeyCode > 0 && event.key() == wheelKeyCode) {
            executed = true;
            mc.gui.setScreen(null);
            return true;
        }
        int idx = -1;
        if (event.key() >= InputConstants.KEY_1 && event.key() <= InputConstants.KEY_9) idx = event.key() - InputConstants.KEY_1;
        else if (event.key() == InputConstants.KEY_0) idx = 9;
        else if (event.key() == InputConstants.KEY_MINUS) idx = 10;
        else if (event.key() == InputConstants.KEY_EQUALS) idx = 11;

        if (!executed && idx >= 0 && idx < SharedQuickWheel.getSliceCount()) {
            executed = true;
            McBridge.draw(null, mc).playClickSound();
            wheel.executeIndex(idx, actions(mc));
            return true;
        }
        return super.keyPressed(event);
    }
}