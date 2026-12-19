package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.SharedAnimationEngine;
import dev.aetheria.client.common.UiBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;

public class AetheriaSkinScreen extends Screen {
    public static volatile boolean bypassOnce = false;
    private final Screen parent;
    private final SharedAnimationEngine.Flip3DState partFlip = new SharedAnimationEngine.Flip3DState();
    private final SharedAnimationEngine.SeesawTiltState headerSeesaw = new SharedAnimationEngine.SeesawTiltState();
    private long lastNs = System.nanoTime();

    public AetheriaSkinScreen(Screen parent) {
        super(Component.literal("Aetheria Skin Customization"));
        this.parent = parent;
    }
    @Override public boolean isPauseScreen() { return true; }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        long now = System.nanoTime(); float dt = Math.min(0.05F, Math.max(0.001F, (now - lastNs) / 1_000_000_000.0F)); lastNs = now;
        partFlip.step(dt);
        headerSeesaw.step(dt);
        Minecraft mc = Minecraft.getInstance();
        AetheriaScreenHelper.drawBackdrop(g, mc, this.width, this.height, mx, my);
        handleFrame(McBridge.draw(g, mc), mc, mx, my, false);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean dbl) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (handleFrame(McBridge.draw(null, Minecraft.getInstance()), Minecraft.getInstance(), (int) event.x(), (int) event.y(), true)) return true;
        }
        return super.mouseClicked(event, dbl);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) { Minecraft.getInstance().options.save(); Minecraft.getInstance().gui.setScreen(parent); return true; }
        return super.keyPressed(event);
    }

    private boolean handleFrame(UiBridge.UiDraw u, Minecraft mc, int mx, int my, boolean click) {
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        int pw = Math.min(540, this.width - 20), ph = Math.min(310, this.height - 20);
        int px = (this.width - pw) / 2, py = (this.height - ph) / 2;

        if (!click) {
            u.drawSoftShadow(px, py, pw, ph, 10);
            u.drawGlassCard(px, py, pw, ph, 10, ClientState.withAlpha(ClientState.getThemePanelRgb(), 232), ClientState.getThemeBorder());
            if (mc.player != null) {
                u.drawGlassCard(px + 14, py + 46, 130, ph - 60, 8, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                u.drawPaperdoll(px + 20, py + 54, px + 138, py + ph - 22, 60, mx, my);
            }
        }

        boolean tilt = !click && headerSeesaw.push(u, px + pw * 0.5F, py + 17.0F);
        try {
            if (!click) {
                u.drawRoundedRect(px + 1, py + 1, pw - 2, 34, 9, ClientState.getThemeHeaderBg());
                u.text("SKIN CUSTOMIZATION", px + 14, py + 14, ClientState.UI_TEXT, false);
            }
            if (AetheriaScreenHelper.drawBtn(u, px + pw - 62, py + 8, 52, 18, "Done", accent, accentFg, mx, my, click)) {
                headerSeesaw.tap(mx, px + pw * 0.5F, pw * 0.5F); mc.options.save(); mc.gui.setScreen(parent); return true;
            }
            if (AetheriaScreenHelper.drawBtn(u, px + pw - 126, py + 8, 58, 18, "Vanilla", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, mx, my, click)) {
                headerSeesaw.tap(mx, px + pw * 0.5F, pw * 0.5F); bypassOnce = true; mc.gui.setScreen(new SkinCustomizationScreen(parent, mc.options)); return true;
            }
        } finally {
            headerSeesaw.pop(u, tilt);
        }

        PlayerModelPart[] parts = PlayerModelPart.values();
        int gx = px + (mc.player != null ? 156 : 16), gw = pw - (mc.player != null ? 170 : 32);
        int colW = (gw - 8) / 2, bh = 28, gap = 8;

        for (int i = 0; i < parts.length; i++) {
            PlayerModelPart p = parts[i];
            int bx = gx + (i % 2) * (colW + 8), by = py + 46 + (i / 2) * (bh + gap);
            boolean on = mc.options.isModelPartEnabled(p);
            String k = "sk_" + p.getId();
            boolean flip = !click && partFlip.isFlipping(k);
            float ft = partFlip.progress(k);
            int fg = flip && ft >= 0.45F ? partFlip.flippedGlowColor(ft) : (on ? accent : ClientState.UI_TEXT_MUTED);
            String label = p.getName().getString() + ": " + (on ? "ON" : "OFF");
            if (flip) u.pushTransformMatrix(bx + colW * 0.5F, by + bh * 0.5F, 0.0F, Math.max(0.12F, Math.abs((float) Math.cos(ft * Math.PI))), 1.0F);
            try {
                if (AetheriaScreenHelper.drawBtn(u, bx, by, colW, bh, label, on ? ClientState.withAlpha(fg, 42) : ClientState.getThemeCardBg(), fg, mx, my, click)) {
                    partFlip.trigger(k); mc.options.setModelPart(p, !on); mc.options.save(); return true;
                }
            } finally { if (flip) u.popTransform(); }
        }

        int armY = py + 46 + ((parts.length + 1) / 2) * (bh + gap);
        HumanoidArm arm = mc.options.mainHand().get();
        if (AetheriaScreenHelper.drawBtn(u, gx, armY, gw, bh, "Main Hand: " + arm.caption().getString(), ClientState.getThemeCardBg(), ClientState.UI_TEXT, mx, my, click)) {
            mc.options.mainHand().set(arm == HumanoidArm.RIGHT ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
            mc.options.save(); return true;
        }
        return false;
    }
}