package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.ServerListBridge;
import dev.aetheria.client.common.SharedServerList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;

public class AetheriaServerListScreen extends Screen {
    public static volatile boolean bypassOnce = false;
    private final Screen parent;
    private final SharedServerList listUi = new SharedServerList();

    public AetheriaServerListScreen(Screen parent) {
        super(Component.literal("Aetheria Server List"));
        this.parent = parent;
        ServerListBridge.syncFromGame(Minecraft.getInstance());
    }

    @Override public boolean isInputCaptured() { return listUi.isInputFocused(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void removed() { McBridge.syncTextInput(Minecraft.getInstance(), this, false); super.removed(); }

    private SharedServerList.HostActions actions(Minecraft mc) {
        return new SharedServerList.HostActions() {
            @Override public void back() { mc.gui.setScreen(parent != null ? parent : new AetheriaTitleScreen(false)); }
            @Override public void openVanillaList() {
                bypassOnce = true;
                mc.gui.setScreen(new JoinMultiplayerScreen(parent != null ? parent : new AetheriaTitleScreen(false)));
            }
            @Override public void joinServer(String address) {
                ServerListBridge.connect(AetheriaServerListScreen.this, mc, address, this::openVanillaList);
            }
        };
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY();
        Minecraft mc = Minecraft.getInstance();
        McBridge.syncTextInput(mc, this, listUi.isInputFocused());
        listUi.render(McBridge.draw(g, mc), this.width, this.height, mx, my, actions(mc));
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean dbl) {
        int btn = event.button() == InputConstants.MOUSE_BUTTON_LEFT ? 0 : -1;
        if (btn >= 0) {
            Minecraft mc = Minecraft.getInstance();
            boolean hit = listUi.mouseClicked(McBridge.draw(null, mc), this.width, this.height, event.x(), event.y(), btn, actions(mc)); McBridge.syncTextInput(mc, this, listUi.isInputFocused()); if (hit) return true;
        }
        return super.mouseClicked(event, dbl);
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        return listUi.mouseScrolled(sy) || super.mouseScrolled(mx, my, sx, sy);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        Minecraft mc = Minecraft.getInstance();
        boolean ctrl = event.hasControlDown() || InputConstants.isKeyDown(InputConstants.KEY_LCONTROL) || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
        if (listUi.handleCtrlPaste(event.key(), ctrl, McBridge.draw(null, mc))) return true;
        if (listUi.keyPressed(event.key() == InputConstants.KEY_BACKSPACE, event.key() == InputConstants.KEY_ESCAPE,
                event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER, McBridge.draw(null, mc), actions(mc))) return true;
        if (event.key() == InputConstants.KEY_ESCAPE) {
            mc.gui.setScreen(parent != null ? parent : new AetheriaTitleScreen(false));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean charTyped(CharacterEvent event) {
        int cp = event.codepoint();
        return (cp >= 32 && cp != 127 && cp <= 0xFFFF && listUi.charTyped((char) cp)) || super.charTyped(event);
    }
}