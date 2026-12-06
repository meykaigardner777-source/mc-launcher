package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.common.SharedServerList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Method;

public class AetheriaServerListScreen extends Screen {
    public static volatile boolean bypassOnce = false;
    private final Screen parent;
    private final SharedServerList listUi = new SharedServerList();

    public AetheriaServerListScreen(Screen parent) {
        super(Component.literal("Aetheria Server List"));
        this.parent = parent;
    }

    @Override public boolean isPauseScreen() { return false; }

    private SharedServerList.HostActions actions(Minecraft mc) {
        return new SharedServerList.HostActions() {
            @Override public void back() { mc.gui.setScreen(parent != null ? parent : new AetheriaTitleScreen(false)); }
            @Override public void openVanillaList() {
                bypassOnce = true;
                mc.gui.setScreen(new JoinMultiplayerScreen(parent != null ? parent : new AetheriaTitleScreen(false)));
            }
            @SuppressWarnings({"unchecked", "rawtypes"})
            @Override public void joinServer(String address) {
                if (address == null || address.trim().isEmpty()) return;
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
                        if (pt.length == 6) { m.invoke(null, AetheriaServerListScreen.this, mc, srvAddr, srvData, Boolean.FALSE, null); return; }
                        if (pt.length == 5) { m.invoke(null, AetheriaServerListScreen.this, mc, srvAddr, srvData, Boolean.FALSE); return; }
                        if (pt.length == 4) { m.invoke(null, AetheriaServerListScreen.this, mc, srvAddr, srvData); return; }
                    }
                } catch (Throwable ignored) {}
                openVanillaList();
            }
        };
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        Minecraft mc = Minecraft.getInstance();
        listUi.render(McBridge.draw(g, mc), this.width, this.height, mx, my, actions(mc));
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean dbl) {
        int btn = event.button() == InputConstants.MOUSE_BUTTON_LEFT ? 0 : -1;
        if (btn >= 0) {
            Minecraft mc = Minecraft.getInstance();
            if (listUi.mouseClicked(McBridge.draw(null, mc), this.width, this.height, event.x(), event.y(), btn, actions(mc))) return true;
        }
        return super.mouseClicked(event, dbl);
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        return listUi.mouseScrolled(sy) || super.mouseScrolled(mx, my, sx, sy);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (listUi.keyPressed(event.key() == InputConstants.KEY_BACKSPACE, event.key() == InputConstants.KEY_ESCAPE, event.key() == 257 || event.key() == 335, actions(mc))) return true;
        if (event.key() == InputConstants.KEY_ESCAPE) {
            mc.gui.setScreen(parent != null ? parent : new AetheriaTitleScreen(false));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean charTyped(CharacterEvent event) {
        String s = event.codepointAsString();
        return (s != null && s.length() == 1 && listUi.charTyped(s.charAt(0))) || super.charTyped(event);
    }
}