package dev.aetheria.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.ServerListBridge;
import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.UiBridge;
import dev.aetheria.client.gui.AetheriaTitleScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;

@Mixin(DisconnectedScreen.class)
public class DisconnectedScreenMixin {
    @Unique private static boolean aetheria$autoReconnect = false;
    @Unique private long aetheria$openedMs = 0L;

    @Unique
    private Screen aetheria$parent() {
        try {
            for (Field f : DisconnectedScreen.class.getDeclaredFields()) {
                if (Screen.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    Object v = f.get(this);
                    if (v instanceof Screen s && s != (Object) this) return s;
                }
            }
        } catch (Throwable ignored) {}
        return new AetheriaTitleScreen(false);
    }

    @Inject(method = "init", at = @At("TAIL"), require = 0)
    private void aetheria$onInit(CallbackInfo ci) {
        aetheria$openedMs = System.currentTimeMillis();
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void aetheria(GuiGraphicsExtractor g, CallbackInfo ci) {
        int mx = g.mouseX(), my = g.mouseY();
        String addr = ServerListBridge.lastServerAddress;
        if (addr == null || addr.isEmpty()) return;
        if (aetheria$openedMs == 0L) aetheria$openedMs = System.currentTimeMillis();

        Minecraft mc = Minecraft.getInstance();
        Screen scr = (Screen) (Object) this;
        UiBridge.UiDraw u = McBridge.draw(g, mc);
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        int bw = 276, bh = 28, bx = (scr.width - bw) / 2, by = 14;

        if (aetheria$autoReconnect) {
            long remMs = Math.max(0L, 5000L - (System.currentTimeMillis() - aetheria$openedMs));
            if (remMs == 0L) {
                aetheria$openedMs = System.currentTimeMillis() + 999999L;
                ServerListBridge.connect(aetheria$parent(), mc, addr, null);
                return;
            }
        }

        u.drawGlassCard(bx, by, bw, bh, 7, 0xE60B0D14, accent);
        boolean rHov = mx >= bx + 6 && mx <= bx + 116 && my >= by + 5 && my <= by + 23;
        u.drawGlassCard(bx + 6, by + 5, 110, 18, 4, rHov ? ClientState.brightenArgb(accent, -18) : accent, accent);
        String rLbl = "Reconnect Now";
        u.text(rLbl, bx + 6 + (110 - u.textWidth(rLbl)) / 2, by + 10, accentFg, false);

        boolean aHov = mx >= bx + 122 && mx <= bx + bw - 6 && my >= by + 5 && my <= by + 23;
        String aLbl = aetheria$autoReconnect
            ? ("Auto: " + ClientState.formatFixed1((5000L - Math.min(5000L, System.currentTimeMillis() - aetheria$openedMs)) / 1000.0) + "s")
            : "Auto-Reconnect: OFF";
        u.drawGlassCard(bx + 122, by + 5, bw - 128, 18, 4, aetheria$autoReconnect ? ClientState.withAlpha(accent, 44) : (aHov ? 0xFF1F2433 : 0xFF161822), aetheria$autoReconnect ? accent : ClientState.UI_BORDER);
        u.text(aLbl, bx + 122 + ((bw - 128) - u.textWidth(aLbl)) / 2, by + 10, aetheria$autoReconnect ? accent : ClientState.UI_TEXT, false);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$clickReconnectBar(MouseButtonEvent event, boolean dbl, CallbackInfoReturnable<Boolean> cir) {
        String addr = ServerListBridge.lastServerAddress;
        if (addr == null || addr.isEmpty() || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return;
        Screen scr = (Screen) (Object) this;
        int bw = 276, bx = (scr.width - bw) / 2, by = 14;
        double mx = event.x(), my = event.y();
        Minecraft mc = Minecraft.getInstance();
        if (mx >= bx + 6 && mx <= bx + 116 && my >= by + 5 && my <= by + 23) {
            McBridge.draw(null, mc).playClickSound();
            ServerListBridge.connect(aetheria$parent(), mc, addr, null);
            cir.setReturnValue(Boolean.TRUE);
        } else if (mx >= bx + 122 && mx <= bx + bw - 6 && my >= by + 5 && my <= by + 23) {
            McBridge.draw(null, mc).playClickSound();
            aetheria$autoReconnect = !aetheria$autoReconnect;
            aetheria$openedMs = System.currentTimeMillis();
            cir.setReturnValue(Boolean.TRUE);
        }
    }
}