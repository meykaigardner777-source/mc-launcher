package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.ServerListBridge;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.SharedTitleScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;

public class AetheriaTitleScreen extends Screen {
    private final SharedTitleScreen titleUi;
    public AetheriaTitleScreen() { this(false); }
    public AetheriaTitleScreen(boolean editorMode) { super(Component.literal("Aetheria Title")); this.titleUi = new SharedTitleScreen(editorMode); }
    @Override public boolean isInputCaptured() { return titleUi.isCapturingInput(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void removed() { McBridge.syncTextInput(Minecraft.getInstance(), this, false); super.removed(); }

    private SharedTitleScreen.HostActions actions(Minecraft mc) {
        return new SharedTitleScreen.HostActions() {
            @Override public void openSingleplayer() { mc.gui.setScreen(new SelectWorldScreen(AetheriaTitleScreen.this)); }
            @Override public void openMultiplayer() {
                if (ClientConfig.get().getBool("ui_custom_servers", true)) {
                    mc.gui.setScreen(new AetheriaServerListScreen(AetheriaTitleScreen.this));
                } else {
                    mc.gui.setScreen(new JoinMultiplayerScreen(AetheriaTitleScreen.this));
                }
            }
            @Override public void joinServer(String address) {
                ServerListBridge.connect(AetheriaTitleScreen.this, mc, address, this::openMultiplayer);
            }
            @Override public void openRealms() {
                try { mc.gui.setScreen((Screen) Class.forName("com.mojang.realmsclient.RealmsMainScreen").getConstructor(Screen.class).newInstance(AetheriaTitleScreen.this)); }
                catch (Throwable ignored) { openMultiplayer(); }
            }
            @Override public void openOptions() { mc.gui.setScreen(new OptionsScreen(AetheriaTitleScreen.this, mc.options)); }
            @Override public void openClientMenu() { mc.gui.setScreen(new ModMenuScreen()); }
            @Override public void openHudEditor() { mc.gui.setScreen(new HudEditorScreen(AetheriaTitleScreen.this)); }
            @Override public void quitGame() { mc.gui.setScreen(new ConfirmScreen(b -> { if (b) mc.stop(); else mc.gui.setScreen(AetheriaTitleScreen.this); }, Component.literal("Quit Game"), Component.literal("Exit Minecraft?"))); }
            @Override public void exitEditor() { mc.gui.setScreen(mc.level != null ? new ModMenuScreen(null, "title_screen") : new AetheriaTitleScreen(false)); }
        };
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY(); McBridge.syncTextInput(Minecraft.getInstance(), this, titleUi.isCapturingInput()); titleUi.render(McBridge.draw(g, Minecraft.getInstance()), this.width, this.height, mx, my); }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean dbl) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && titleUi.mouseClicked(McBridge.draw(null, Minecraft.getInstance()), this.width, this.height, event.x(), event.y(), actions(Minecraft.getInstance()))) return true;
        return super.mouseClicked(event, dbl);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) { return (event.button() == InputConstants.MOUSE_BUTTON_LEFT && titleUi.mouseDragged(event.x(), event.y())) || super.mouseDragged(event, dx, dy); }
    @Override public boolean mouseReleased(MouseButtonEvent event) { return (event.button() == InputConstants.MOUSE_BUTTON_LEFT && titleUi.mouseReleased()) || super.mouseReleased(event); }
    @Override public boolean keyPressed(KeyEvent event) { return titleUi.keyPressedCode(event.key()) || titleUi.keyPressed(event.key() == InputConstants.KEY_BACKSPACE, event.key() == InputConstants.KEY_ESCAPE, actions(Minecraft.getInstance())) || super.keyPressed(event); }
    @Override public boolean charTyped(CharacterEvent event) { int cp = event.codepoint(); return (cp >= 32 && cp != 127 && cp <= 0xFFFF && titleUi.charTyped((char) cp)) || super.charTyped(event); }
}