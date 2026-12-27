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
    private final SharedAnimationEngine.SpringToggleController toggleCtrl = new SharedAnimationEngine.SpringToggleController();
    private final SharedAnimationEngine.HoverScaleHelper hoverScale = new SharedAnimationEngine.HoverScaleHelper();
    private final SharedAnimationEngine.FoldDownController foldDown = new SharedAnimationEngine.FoldDownController();
    private long lastNs = System.nanoTime();
    private float frameDt = 0.016F;

    public AetheriaSkinScreen(Screen parent) {
        super(Component.literal("Aetheria Skin Customization"));
        this.parent = parent;
        foldDown.trigger(8);
    }
    @Override public boolean isPauseScreen() { return true; }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY();
        long now = System.nanoTime();
        frameDt = Math.min(0.05F, Math.max(0.001F, (now - lastNs) / 1_000_000_000.0F));
        lastNs = now;
        toggleCtrl.stepAll(frameDt);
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

    private boolean drawScaledBtn(UiBridge.UiDraw u, String key, int x, int y, int w, int h, String txt, int bg, int fg, int mx, int my, boolean click) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        if (!click) {
            float sc = hoverScale.scaleFor(key, hov, frameDt, 1.05F);
            boolean p = SharedAnimationEngine.HoverScaleHelper.push(u, x + w * 0.5F, y + h * 0.5F, sc);
            try { return AetheriaScreenHelper.drawBtn(u, x, y, w, h, txt, bg, fg, mx, my, false); }
            finally { SharedAnimationEngine.HoverScaleHelper.pop(u, p); }
        }
        return AetheriaScreenHelper.drawBtn(u, x, y, w, h, txt, bg, fg, mx, my, true);
    }

    private boolean handleFrame(UiBridge.UiDraw u, Minecraft mc, int mx, int my, boolean click) {
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        int pw = Math.min(540, this.width - 20), ph = Math.min(310, this.height - 20);
        int px = (this.width - pw) / 2, py = (this.height - ph) / 2;

        if (!click) {
            u.drawSoftShadow(px, py, pw, ph, 10);
            u.drawGlassCard(px, py, pw, ph, 10, ClientState.withAlpha(ClientState.getThemePanelRgb(), 232), ClientState.getThemeBorder());
            u.drawRoundedRect(px + 1, py + 1, pw - 2, 34, 9, ClientState.getThemeHeaderBg());
            u.text("SKIN CUSTOMIZATION", px + 14, py + 14, ClientState.UI_TEXT, false);
            if (mc.player != null) {
                u.drawGlassCard(px + 14, py + 46, 130, ph - 60, 8, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                u.drawPaperdoll(px + 20, py + 54, px + 138, py + ph - 22, 60, mx, my);
            }
        }

        if (drawScaledBtn(u, "sk_done", px + pw - 62, py + 8, 52, 18, "Done", accent, accentFg, mx, my, click)) {
            mc.options.save(); mc.gui.setScreen(parent); return true;
        }
        if (drawScaledBtn(u, "sk_van", px + pw - 126, py + 8, 58, 18, "Vanilla", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, mx, my, click)) {
            bypassOnce = true; mc.gui.setScreen(new SkinCustomizationScreen(parent, mc.options)); return true;
        }

        PlayerModelPart[] parts = PlayerModelPart.values();
        int gx = px + (mc.player != null ? 156 : 16), gw = pw - (mc.player != null ? 170 : 32);
        int colW = (gw - 8) / 2, bh = 28, gap = 8;

        for (int i = 0; i < parts.length; i++) {
            PlayerModelPart p = parts[i];
            int bx = gx + (i % 2) * (colW + 8), by = py + 46 + (i / 2) * (bh + gap);
            boolean on = mc.options.isModelPartEnabled(p);
            boolean hov = mx >= bx && mx <= bx + colW && my >= by && my <= by + bh;
            if (!click) {
                boolean fPushed = foldDown.pushFold(u, bx, by, bh, i / 2);
                float sc = hoverScale.scaleFor("sk_" + p.getId(), hov, frameDt, 1.04F);
                boolean sPushed = SharedAnimationEngine.HoverScaleHelper.push(u, bx + colW * 0.5F, by + bh * 0.5F, sc);
                try {
                    u.drawGlassCard(bx, by, colW, bh, 6, hov ? ClientState.getThemeCardHoverBg() : ClientState.getThemeCardBg(), hov ? accent : ClientState.getThemeBorder());
                    u.text(p.getName().getString(), bx + 10, by + 10, on ? ClientState.UI_TEXT : ClientState.UI_TEXT_MUTED, false);
                    toggleCtrl.drawToggleSwitch(u, "sk_" + p.getId(), bx + colW - 44, by + 5, 36, 18, on, accent, accentFg, hov, 1.0F, frameDt);
                } finally {
                    SharedAnimationEngine.HoverScaleHelper.pop(u, sPushed);
                    if (fPushed) u.popTransform();
                }
            } else if (hov) {
                u.playClickSound();
                mc.options.setModelPart(p, !on); mc.options.save(); return true;
            }
        }

        int armY = py + 46 + ((parts.length + 1) / 2) * (bh + gap);
        HumanoidArm arm = mc.options.mainHand().get();
        if (drawScaledBtn(u, "sk_arm", gx, armY, gw, bh, "Main Hand: " + arm.caption().getString(), ClientState.getThemeCardBg(), ClientState.UI_TEXT, mx, my, click)) {
            mc.options.mainHand().set(arm == HumanoidArm.RIGHT ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
            mc.options.save(); return true;
        }
        return false;
    }
}