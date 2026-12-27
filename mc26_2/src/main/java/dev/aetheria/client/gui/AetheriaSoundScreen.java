package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.common.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

public class AetheriaSoundScreen extends Screen {
    public static volatile boolean bypassOnce = false;
    private final Screen parent;
    private final SharedScrollPhysics scrollPhys = new SharedScrollPhysics();
    private final SharedAnimationEngine.FoldDownController foldDown = new SharedAnimationEngine.FoldDownController();
    private final SharedAnimationEngine.SmoothSliderController sliderCtrl = new SharedAnimationEngine.SmoothSliderController();
    private final SharedAnimationEngine.HoverScaleHelper hoverScale = new SharedAnimationEngine.HoverScaleHelper();
    private final SharedAnimationEngine.SpringToggleController toggleCtrl = new SharedAnimationEngine.SpringToggleController();
    private long lastFrameNs = System.nanoTime();
    private float frameDt = 0.016F;
    private SoundSource draggingSrc = null;
    private int dragX = 0, dragW = 100;

    public AetheriaSoundScreen(Screen parent) {
        super(Component.literal("Aetheria Sound Settings"));
        this.parent = parent;
        foldDown.trigger();
    }
    @Override public boolean isPauseScreen() { return true; }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY();
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        frameDt = Math.min(0.05F, Math.max(0.001F, (now - lastFrameNs) / 1_000_000_000.0F));
        lastFrameNs = now;
        scrollPhys.step(frameDt, ClientConfig.get().cachedScrollPhysics && ClientConfig.get().cachedUiAnims);
        toggleCtrl.stepAll(frameDt);
        AetheriaScreenHelper.drawBackdrop(g, mc, this.width, this.height, mx, my);
        handleFrame(McBridge.draw(g, mc), mc, mx, my, false);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean dbl) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (handleFrame(McBridge.draw(null, Minecraft.getInstance()), Minecraft.getInstance(), (int) event.x(), (int) event.y(), true)) return true;
        }
        return super.mouseClicked(event, dbl);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingSrc != null) { applyVol(Minecraft.getInstance(), draggingSrc, (int) event.x()); return true; }
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingSrc != null) {
            draggingSrc = null;
            Minecraft mc = Minecraft.getInstance();
            mc.options.save();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(McBridge.soundHolder(SoundEvents.UI_BUTTON_CLICK)));
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scrollPhys.onWheel(sy, ClientConfig.get().cachedScrollPhysics && ClientConfig.get().cachedUiAnims);
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) { Minecraft.getInstance().options.save(); Minecraft.getInstance().gui.setScreen(parent); return true; }
        return super.keyPressed(event);
    }

    private void applyVol(Minecraft mc, SoundSource src, int mx) {
        double pct = Math.max(0.0, Math.min(1.0, (mx - dragX) / (double) Math.max(1, dragW)));
        double snapped = Math.round(pct * 20.0) / 20.0;
        mc.options.getSoundSourceOptionInstance(src).set(Double.valueOf(snapped));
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
        int pw = Math.min(540, this.width - 20), ph = Math.min(360, this.height - 20);
        int px = (this.width - pw) / 2, py = (this.height - ph) / 2;

        if (!click) {
            u.drawSoftShadow(px, py, pw, ph, 10);
            u.drawGlassCard(px, py, pw, ph, 10, ClientState.withAlpha(ClientState.getThemePanelRgb(), 232), ClientState.getThemeBorder());
            u.drawRoundedRect(px + 1, py + 1, pw - 2, 34, 9, ClientState.getThemeHeaderBg());
            u.text("MUSIC & SOUNDS", px + 14, py + 14, ClientState.UI_TEXT, false);
        }
        if (drawScaledBtn(u, "snd_done", px + pw - 62, py + 8, 52, 18, "Done", accent, accentFg, mx, my, click)) {
            mc.options.save(); mc.gui.setScreen(parent); return true;
        }
        if (drawScaledBtn(u, "snd_van", px + pw - 126, py + 8, 58, 18, "Vanilla", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, mx, my, click)) {
            bypassOnce = true; mc.gui.setScreen(new SoundOptionsScreen(parent, mc.options)); return true;
        }
        if (drawScaledBtn(u, "snd_rst", px + pw - 190, py + 8, 58, 18, "Reset", 0xFF28181D, ClientState.UI_TEXT_MUTED, mx, my, click)) {
            for (SoundSource s : SoundSource.values()) mc.options.getSoundSourceOptionInstance(s).set(Double.valueOf(1.0));
            mc.options.save(); return true;
        }

        SoundSource[] sources = SoundSource.values();
        int listY = py + 42, listH = ph - 50, rowH = 36, gap = 6, rw = pw - 28;
        int totalH = (sources.length + 2) * (rowH + gap);
        scrollPhys.setMaxScroll(Math.max(0, totalH - listH));
        int curS = scrollPhys.posInt();
        if (!click) u.enableScissor(px + 10, listY, px + pw - 10, listY + listH);

        int ry = listY - curS;
        for (int i = 0; i < sources.length; i++) {
            SoundSource src = sources[i];
            int ph0 = foldDown.pushedHeight(i, rowH);
            if (ry + ph0 >= listY && ry <= listY + listH && (!click || (my >= listY && my <= listY + listH))) {
                boolean fPushed = !click && foldDown.pushFold(u, px + 12, ry, rowH, i);
                try {
                    double v = mc.options.getSoundSourceOptionInstance(src).get().doubleValue();
                    int tx = px + 24, tw = rw - 24, ty = ry + 25;
                    String sKey = "snd_" + src.getName();
                    if (!click) {
                        u.drawGlassCard(px + 12, ry, rw, rowH, 6, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                        String name = src.getName().substring(0, 1).toUpperCase() + src.getName().substring(1).replace('_', ' ');
                        u.text(name + " Volume", px + 22, ry + 7, ClientState.UI_TEXT, false);
                        String vt = v <= 0.005 ? "OFF" : (Math.round(v * 100.0) + "%");
                        u.text(vt, px + 12 + rw - u.textWidth(vt) - 10, ry + 7, v <= 0.005 ? ClientState.UI_TEXT_DIM : accent, false);
                        double visPct = sliderCtrl.stepVisualPct(sKey, v, frameDt);
                        boolean hov = src == draggingSrc || (mx >= tx - 4 && mx <= tx + tw + 4 && my >= ty - 7 && my <= ty + 11);
                        float bT = sliderCtrl.stepBubble(sKey, hov, frameDt);
                        u.drawRoundedRect(tx, ty, tw, 4, 2, ClientState.UI_BORDER);
                        int fw = (int) Math.round(tw * visPct);
                        if (fw > 2) u.drawRoundedRect(tx, ty, fw, 4, 2, accent);
                        u.drawCircleFilled(tx + fw, ty + 2, hov ? 5 : 4, 0xFFFFFFFF);
                        sliderCtrl.drawValueBubble(u, tx + fw, ty, vt, bT, accent, accentFg);
                        foldDown.drawFoldCrease(u, px + 12, ry, rw, rowH, i);
                    } else if (mx >= tx - 4 && mx <= tx + tw + 4 && my >= ty - 7 && my <= ty + 11) {
                        draggingSrc = src; dragX = tx; dragW = tw; applyVol(mc, src, mx); return true;
                    }
                } finally { if (fPushed) u.popTransform(); }
            }
            ry += ph0 + gap;
        }

        if (ry + rowH >= listY && ry <= listY + listH && (!click || (my >= listY && my <= listY + listH))) {
            boolean sub = Boolean.TRUE.equals(mc.options.showSubtitles().get());
            int swX = px + 12 + rw - 52, swY = ry + 9, swW = 40, swH = 18;
            boolean hov = mx >= swX && mx <= swX + swW && my >= swY && my <= swY + swH;
            if (!click) {
                u.drawGlassCard(px + 12, ry, rw, rowH, 6, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                u.text("Show Subtitles", px + 22, ry + 14, ClientState.UI_TEXT, false);
                float hSc = hoverScale.scaleFor("snd_sub_sw", hov, frameDt, 1.05F);
                toggleCtrl.drawToggleSwitch(u, "snd_sub", swX, swY, swW, swH, sub, accent, accentFg, hov, hSc, frameDt);
            } else if (hov) {
                u.playClickSound(); mc.options.showSubtitles().set(Boolean.valueOf(!sub)); mc.options.save(); return true;
            }
        }
        ry += rowH + gap;

        OptionInstance<Object> dirOpt = AetheriaScreenHelper.findOption(mc.options, "directionalAudio");
        if (dirOpt != null && ry + rowH >= listY && ry <= listY + listH && (!click || (my >= listY && my <= listY + listH))) {
            boolean da = Boolean.TRUE.equals(dirOpt.get());
            int swX = px + 12 + rw - 52, swY = ry + 9, swW = 40, swH = 18;
            boolean hov = mx >= swX && mx <= swX + swW && my >= swY && my <= swY + swH;
            if (!click) {
                u.drawGlassCard(px + 12, ry, rw, rowH, 6, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                u.text("Directional Audio (HRTF)", px + 22, ry + 14, ClientState.UI_TEXT, false);
                float hSc = hoverScale.scaleFor("snd_da_sw", hov, frameDt, 1.05F);
                toggleCtrl.drawToggleSwitch(u, "snd_da", swX, swY, swW, swH, da, accent, accentFg, hov, hSc, frameDt);
            } else if (hov) {
                u.playClickSound(); dirOpt.set(Boolean.valueOf(!da)); mc.options.save(); return true;
            }
        }
        if (!click) {
            SharedAnimationEngine.drawScrollBlurOverlay(u, scrollPhys.velocity(), ClientConfig.get().cachedScrollPhysics, px + 10, listY, pw - 20, listH);
            u.disableScissor();
            scrollPhys.drawThumb(u, px + pw - 10, listY, 4, listH, totalH, ClientState.UI_BORDER, accent);
        }
        return false;
    }
}