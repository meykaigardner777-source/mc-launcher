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
    private final SharedAnimationEngine.SeesawTiltState headerSeesaw = new SharedAnimationEngine.SeesawTiltState();
    private long lastFrameNs = System.nanoTime();
    private SoundSource draggingSrc = null;
    private int dragX = 0, dragW = 100;

    public AetheriaSoundScreen(Screen parent) {
        super(Component.literal("Aetheria Sound Settings"));
        this.parent = parent;
        foldDown.trigger();
    }
    @Override public boolean isPauseScreen() { return true; }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime(); float dt = Math.min(0.05F, Math.max(0.001F, (now - lastFrameNs) / 1_000_000_000.0F)); lastFrameNs = now;
        scrollPhys.step(dt, ClientConfig.get().cachedScrollPhysics && ClientConfig.get().cachedUiAnims);
        headerSeesaw.step(dt);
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
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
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

    private boolean handleFrame(UiBridge.UiDraw u, Minecraft mc, int mx, int my, boolean click) {
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        int pw = Math.min(540, this.width - 20), ph = Math.min(360, this.height - 20);
        int px = (this.width - pw) / 2, py = (this.height - ph) / 2;

        if (!click) {
            u.drawSoftShadow(px, py, pw, ph, 10);
            u.drawGlassCard(px, py, pw, ph, 10, ClientState.withAlpha(ClientState.getThemePanelRgb(), 232), ClientState.getThemeBorder());
        }

        boolean tilt = !click && headerSeesaw.push(u, px + pw * 0.5F, py + 17.0F);
        try {
            if (!click) {
                u.drawRoundedRect(px + 1, py + 1, pw - 2, 34, 9, ClientState.getThemeHeaderBg());
                u.text("MUSIC & SOUNDS", px + 14, py + 14, ClientState.UI_TEXT, false);
            }
            if (AetheriaScreenHelper.drawBtn(u, px + pw - 62, py + 8, 52, 18, "Done", accent, accentFg, mx, my, click)) {
                headerSeesaw.tap(mx, px + pw * 0.5F, pw * 0.5F); mc.options.save(); mc.gui.setScreen(parent); return true;
            }
            if (AetheriaScreenHelper.drawBtn(u, px + pw - 126, py + 8, 58, 18, "Vanilla", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, mx, my, click)) {
                headerSeesaw.tap(mx, px + pw * 0.5F, pw * 0.5F); bypassOnce = true; mc.gui.setScreen(new SoundOptionsScreen(parent, mc.options)); return true;
            }
            if (AetheriaScreenHelper.drawBtn(u, px + pw - 190, py + 8, 58, 18, "Reset", 0xFF28181D, ClientState.UI_TEXT_MUTED, mx, my, click)) {
                headerSeesaw.tap(mx, px + pw * 0.5F, pw * 0.5F);
                for (SoundSource s : SoundSource.values()) mc.options.getSoundSourceOptionInstance(s).set(Double.valueOf(1.0));
                mc.options.save(); return true;
            }
        } finally {
            headerSeesaw.pop(u, tilt);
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
                    if (!click) {
                        u.drawGlassCard(px + 12, ry, rw, rowH, 6, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                        String name = src.getName().substring(0, 1).toUpperCase() + src.getName().substring(1).replace('_', ' ');
                        u.text(name + " Volume", px + 22, ry + 7, ClientState.UI_TEXT, false);
                        String vt = v <= 0.005 ? "OFF" : (Math.round(v * 100.0) + "%");
                        u.text(vt, px + 12 + rw - u.textWidth(vt) - 10, ry + 7, v <= 0.005 ? ClientState.UI_TEXT_DIM : accent, false);
                        u.drawRoundedRect(tx, ty, tw, 4, 2, ClientState.UI_BORDER);
                        int fw = (int) Math.round(tw * v);
                        if (fw > 2) u.drawRoundedRect(tx, ty, fw, 4, 2, accent);
                        u.drawCircleFilled(tx + fw, ty + 2, 4, 0xFFFFFFFF);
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
            if (!click) { u.drawGlassCard(px + 12, ry, rw, rowH, 6, ClientState.getThemeCardBg(), ClientState.getThemeBorder()); u.text("Show Subtitles", px + 22, ry + 14, ClientState.UI_TEXT, false); }
            if (AetheriaScreenHelper.drawBtn(u, px + 12 + rw - 76, ry + 8, 66, 20, sub ? "ON" : "OFF", sub ? ClientState.withAlpha(accent, 45) : 0xFF1C1E2B, sub ? accent : ClientState.UI_TEXT, mx, my, click)) {
                mc.options.showSubtitles().set(Boolean.valueOf(!sub)); mc.options.save(); return true;
            }
        }
        ry += rowH + gap;

        OptionInstance<Object> dirOpt = AetheriaScreenHelper.findOption(mc.options, "directionalAudio");
        if (dirOpt != null && ry + rowH >= listY && ry <= listY + listH && (!click || (my >= listY && my <= listY + listH))) {
            boolean da = Boolean.TRUE.equals(dirOpt.get());
            if (!click) { u.drawGlassCard(px + 12, ry, rw, rowH, 6, ClientState.getThemeCardBg(), ClientState.getThemeBorder()); u.text("Directional Audio (HRTF)", px + 22, ry + 14, ClientState.UI_TEXT, false); }
            if (AetheriaScreenHelper.drawBtn(u, px + 12 + rw - 76, ry + 8, 66, 20, da ? "ON" : "OFF", da ? ClientState.withAlpha(accent, 45) : 0xFF1C1E2B, da ? accent : ClientState.UI_TEXT, mx, my, click)) {
                dirOpt.set(Boolean.valueOf(!da)); mc.options.save(); return true;
            }
        }
        if (!click) { u.disableScissor(); scrollPhys.drawThumb(u, px + pw - 10, listY, 4, listH, totalH, ClientState.UI_BORDER, accent); }
        return false;
    }
}