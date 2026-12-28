package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.TitleBgEngine;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.SharedModMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;

public class ModMenuScreen extends Screen {
    private final SharedModMenu menu;
    public ModMenuScreen() { this(null, "all"); }
    public ModMenuScreen(String initialModId) { this(initialModId, "all"); }
    public ModMenuScreen(String initialModId, String initialTab) { super(Component.literal("Aetheria Client")); this.menu = new SharedModMenu(initialModId, initialTab); }
    @Override public boolean isInputCaptured() { return menu.isCapturingInput(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void removed() { McBridge.syncTextInput(Minecraft.getInstance(), this, false); super.removed(); }
    @Override public void onClose() { McBridge.syncTextInput(Minecraft.getInstance(), this, false); ClientConfig.get().save(); super.onClose(); }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ClientConfig cfg = ClientConfig.get();
            float parX = cfg.getBool("title_bg_parallax", true) ? (((mx / (float) Math.max(1, this.width)) - 0.5F) * 2.0F) : 0.0F;
            float parY = cfg.getBool("title_bg_parallax", true) ? (((my / (float) Math.max(1, this.height)) - 0.5F) * 2.0F) : 0.0F;
            TitleBgEngine.draw(g, mc, cfg.getString("title_bg_style", "mc_panorama"),
                this.width, this.height, parX, parY, ClientState.getAccentColor(),
                cfg.getDouble("title_bg_speed", 1.0),
                Math.max(0.28, cfg.getDouble("title_bg_blur", 0.0)),
                Math.max(0.28, cfg.getDouble("title_bg_dim", 0.18)),
                cfg.getString("title_panorama_preset", "vanilla"));
        }
        McBridge.syncTextInput(mc, this, menu.isCapturingTextInput());
        menu.render(McBridge.draw(g, mc), this.width, this.height, mx, my);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean dbl) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            Minecraft mc = Minecraft.getInstance();
            boolean hit = menu.mouseClicked(McBridge.draw(null, mc), this.width, this.height, event.x(), event.y(), new SharedModMenu.Actions() {
                @Override public void openHudEditor() { mc.gui.setScreen(new HudEditorScreen(ModMenuScreen.this)); }
                @Override public void openTitleEditor() { mc.gui.setScreen(new AetheriaTitleScreen(true)); }
                @Override public void openPauseEditor() { mc.gui.setScreen(new AetheriaPauseScreen(true)); }
                @Override public void openWorldMap() { mc.gui.setScreen(new WorldMapScreen()); }
                @Override public void closeMenu() { TitleBgEngine.triggerTransition(-12.0F, 8.0F); mc.gui.setScreen(null); }
            }); McBridge.syncTextInput(mc, this, menu.isCapturingTextInput()); if (hit) return true;
        }
        return super.mouseClicked(event, dbl);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) { return (event.button() == InputConstants.MOUSE_BUTTON_LEFT && menu.mouseDragged(event.x(), event.y())) || super.mouseDragged(event, dx, dy); }
    @Override public boolean mouseReleased(MouseButtonEvent event) { return (event.button() == InputConstants.MOUSE_BUTTON_LEFT && menu.mouseReleased()) || super.mouseReleased(event); }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) { return menu.mouseScrolled(sy) || super.mouseScrolled(mx, my, sx, sy); }
    @Override public boolean keyPressed(KeyEvent event) { boolean ctrl = event.hasControlDown() || InputConstants.isKeyDown(InputConstants.KEY_LCONTROL) || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
                if (menu.keyPressedCode(event.key(), ctrl) || menu.keyPressed(event.key() == InputConstants.KEY_BACKSPACE, event.key() == InputConstants.KEY_ESCAPE)) return true;
        if (event.key() == InputConstants.KEY_ESCAPE && menu.handleEscape()) return true;
        int mKey = ClientState.nameToGlfwKey(ClientConfig.get().menuKey, InputConstants.KEY_RSHIFT);
        int wpKey = ClientState.nameToGlfwKey(ClientConfig.get().getString("ctl_waypoints_key", "B"), InputConstants.KEY_B);
        if (!menu.isCapturingInput() && (event.key() == mKey || event.key() == wpKey)) {
            ClientConfig.get().save();
            Minecraft.getInstance().gui.setScreen(null);
            return true;
        }
        return super.keyPressed(event); }
    @Override public boolean charTyped(CharacterEvent event) { int cp = event.codepoint(); if (cp >= 32 && cp != 127 && cp <= 0xFFFF && menu.charTyped((char) cp)) return true; return super.charTyped(event); }
}