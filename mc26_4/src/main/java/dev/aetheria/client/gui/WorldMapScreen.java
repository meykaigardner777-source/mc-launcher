package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.SharedWorldMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class WorldMapScreen extends Screen {
    private final SharedWorldMap map = new SharedWorldMap();

    public WorldMapScreen() { super(Component.literal("Aetheria Worldmap")); }
    @Override public boolean isInputCaptured() { return map.isCapturingInput(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void removed() { McBridge.syncTextInput(Minecraft.getInstance(), this, false); super.removed(); }

    private SharedWorldMap.Actions actions(Minecraft mc) {
        return new SharedWorldMap.Actions() {
            @Override public void openMinimapSettings() { mc.gui.setScreen(new ModMenuScreen("minimap", "world")); }
            @Override public void closeMap() { mc.gui.setScreen(null); }
        };
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY();
        Minecraft mc = Minecraft.getInstance();
        McBridge.syncTextInput(mc, this, map.isCapturingInput());
        map.render(McBridge.draw(g, mc), McBridge.data(mc), this.width, this.height, mx, my);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean dbl) {
        int btn = event.button() == InputConstants.MOUSE_BUTTON_LEFT ? 0
                : (event.button() == InputConstants.MOUSE_BUTTON_RIGHT ? 1
                : (event.button() == InputConstants.MOUSE_BUTTON_MIDDLE ? 2 : -1));
        if (btn >= 0) {
            Minecraft mc = Minecraft.getInstance();
            boolean hit = map.mouseClicked(McBridge.draw(null, mc), McBridge.data(mc), this.width, this.height, event.x(), event.y(), btn, actions(mc)); McBridge.syncTextInput(mc, this, map.isCapturingInput()); if (hit) return true;
        }
        return super.mouseClicked(event, dbl);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        Minecraft mc = Minecraft.getInstance();
        return map.mouseDragged(McBridge.draw(null, mc), event.x(), event.y()) || super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        Minecraft mc = Minecraft.getInstance();
        return map.mouseReleased(McBridge.draw(null, mc), McBridge.data(mc), this.width, this.height, event.x(), event.y(), event.button()) || super.mouseReleased(event);
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        Minecraft mc = Minecraft.getInstance();
        return map.mouseScrolled(McBridge.draw(null, mc), sy) || super.mouseScrolled(mx, my, sx, sy);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        Minecraft mc = Minecraft.getInstance();
        boolean ctrl = event.hasControlDown() || InputConstants.isKeyDown(InputConstants.KEY_LCONTROL) || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
        if (map.keyPressedCode(event.key(), ctrl, McBridge.draw(null, mc), actions(mc))) return true;
        if (map.keyPressed(event.key() == InputConstants.KEY_BACKSPACE, event.key() == InputConstants.KEY_ESCAPE, event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER, McBridge.data(mc), McBridge.draw(null, mc))) return true;
        int mapKey = ClientState.nameToGlfwKey(ClientConfig.get().getString("ctl_worldmap_key", "M"), InputConstants.KEY_M);
        if (event.key() == InputConstants.KEY_ESCAPE || (!map.isCapturingInput() && event.key() == mapKey)) {
            mc.gui.setScreen(null);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean charTyped(CharacterEvent event) {
        int cp = event.codepoint();
        if (cp >= 32 && cp != 127 && cp <= 0xFFFF && map.charTyped((char) cp)) return true;
        return super.charTyped(event);
    }
}