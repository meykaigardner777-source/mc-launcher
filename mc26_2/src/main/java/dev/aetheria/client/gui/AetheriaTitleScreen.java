package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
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

import java.lang.reflect.Method;

public class AetheriaTitleScreen extends Screen {
    private final SharedTitleScreen titleUi;
    public AetheriaTitleScreen() { this(false); }
    public AetheriaTitleScreen(boolean editorMode) { super(Component.literal("Aetheria Title")); this.titleUi = new SharedTitleScreen(editorMode); }
    @Override public boolean isPauseScreen() { return false; }

    private SharedTitleScreen.HostActions actions(Minecraft mc) {
        return new SharedTitleScreen.HostActions() {
            @Override public void openSingleplayer() { mc.gui.setScreen(new SelectWorldScreen(AetheriaTitleScreen.this)); }
            @Override public void openMultiplayer() { mc.gui.setScreen(new JoinMultiplayerScreen(AetheriaTitleScreen.this)); }
            @SuppressWarnings({"unchecked", "rawtypes"})
            @Override public void joinServer(String address) {
                if (address == null || address.trim().isEmpty()) { openMultiplayer(); return; }
                String clean = address.trim();
                try {
                    Class<?> addrCls = Class.forName("net.minecraft.client.multiplayer.resolver.ServerAddress");
                    Object srvAddr = addrCls.getMethod("parseString", String.class).invoke(null, clean);
                    Class<?> dataCls = Class.forName("net.minecraft.client.multiplayer.ServerData");
                    Class<?> typeCls = Class.forName("net.minecraft.client.multiplayer.ServerData$Type");
                    Object otherType = Enum.valueOf((Class<Enum>) typeCls, "OTHER");
                    Object srvData = dataCls.getConstructor(String.class, String.class, typeCls).newInstance(clean, clean, otherType);
                    Class<?> connCls = Class.forName("net.minecraft.client.gui.screens.ConnectScreen");
                    for (Method m : connCls.getMethods()) {
                        if (!"startConnecting".equals(m.getName())) continue;
                        Class<?>[] pt = m.getParameterTypes();
                        if (pt.length == 6) { m.invoke(null, AetheriaTitleScreen.this, mc, srvAddr, srvData, Boolean.FALSE, null); return; }
                        if (pt.length == 5) { m.invoke(null, AetheriaTitleScreen.this, mc, srvAddr, srvData, Boolean.FALSE); return; }
                        if (pt.length == 4) { m.invoke(null, AetheriaTitleScreen.this, mc, srvAddr, srvData); return; }
                    }
                } catch (Throwable ignored) {}
                openMultiplayer();
            }
            @Override public void openRealms() {
                try { mc.gui.setScreen((Screen) Class.forName("com.mojang.realmsclient.RealmsMainScreen").getConstructor(Screen.class).newInstance(AetheriaTitleScreen.this)); }
                catch (Throwable ignored) { mc.gui.setScreen(new JoinMultiplayerScreen(AetheriaTitleScreen.this)); }
            }
            @Override public void openOptions() { mc.gui.setScreen(new OptionsScreen(AetheriaTitleScreen.this, mc.options, false)); }
            @Override public void openClientMenu() { mc.gui.setScreen(new ModMenuScreen()); }
            @Override public void quitGame() { mc.gui.setScreen(new ConfirmScreen(b -> { if (b) mc.stop(); else mc.gui.setScreen(AetheriaTitleScreen.this); }, Component.literal("Quit Game"), Component.literal("Exit Minecraft?"))); }
            @Override public void exitEditor() { mc.gui.setScreen(new AetheriaTitleScreen(false)); }
        };
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) { titleUi.render(McBridge.draw(g, Minecraft.getInstance()), this.width, this.height, mx, my); }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean dbl) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && titleUi.mouseClicked(McBridge.draw(null, Minecraft.getInstance()), this.width, this.height, event.x(), event.y(), actions(Minecraft.getInstance()))) return true;
        return super.mouseClicked(event, dbl);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) { return (event.button() == InputConstants.MOUSE_BUTTON_LEFT && titleUi.mouseDragged(event.x(), event.y())) || super.mouseDragged(event, dx, dy); }
    @Override public boolean mouseReleased(MouseButtonEvent event) { return (event.button() == InputConstants.MOUSE_BUTTON_LEFT && titleUi.mouseReleased()) || super.mouseReleased(event); }
    @Override public boolean keyPressed(KeyEvent event) { return titleUi.keyPressedCode(event.key()) || titleUi.keyPressed(event.key() == InputConstants.KEY_BACKSPACE, event.key() == InputConstants.KEY_ESCAPE) || super.keyPressed(event); }
    @Override public boolean charTyped(CharacterEvent event) { String s = event.codepointAsString(); return (s != null && s.length() == 1 && titleUi.charTyped(s.charAt(0))) || super.charTyped(event); }
}