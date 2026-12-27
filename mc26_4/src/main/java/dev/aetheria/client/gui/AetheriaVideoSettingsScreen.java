package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.common.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.*;

public class AetheriaVideoSettingsScreen extends Screen {
    public static volatile boolean bypassOnce = false;
    private final Screen parent;
    private final SharedScrollPhysics scrollPhys = new SharedScrollPhysics();
    private final SharedAnimationEngine.FoldDownController foldDown = new SharedAnimationEngine.FoldDownController();
    private final SharedAnimationEngine.SmoothSliderController sliderCtrl = new SharedAnimationEngine.SmoothSliderController();
    private final SharedAnimationEngine.SpringToggleController toggleCtrl = new SharedAnimationEngine.SpringToggleController();
    private final SharedAnimationEngine.HoverScaleHelper hoverScale = new SharedAnimationEngine.HoverScaleHelper();
    private long lastFrameNs = System.nanoTime();
    private float frameDt = 0.016F;
    private String draggingKey = null;
    private int dragX = 0, dragW = 100, dragMin = 0, dragMax = 10;

    public AetheriaVideoSettingsScreen(Screen parent) {
        super(Component.literal("Aetheria Video Settings"));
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
        if (draggingKey != null) { applySlider(Minecraft.getInstance(), draggingKey, (int) event.x()); return true; }
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingKey != null) { draggingKey = null; Minecraft.getInstance().options.save(); return true; }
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

    private void applySlider(Minecraft mc, String key, int mx) {
        double pct = Math.max(0.0, Math.min(1.0, (mx - dragX) / (double) Math.max(1, dragW)));
        int val = (int) Math.round(dragMin + pct * (dragMax - dragMin));
        Options o = mc.options;
        if ("rd".equals(key)) o.renderDistance().set(Integer.valueOf(val));
        else if ("sd".equals(key)) o.simulationDistance().set(Integer.valueOf(val));
        else if ("fps".equals(key)) o.framerateLimit().set(Integer.valueOf(val <= 250 ? (Math.round(val / 10.0F) * 10) : 260));
        else if ("gui".equals(key)) o.guiScale().set(Integer.valueOf(val));
        else if ("gamma".equals(key)) o.gamma().set(Double.valueOf(pct * 1.0));
        else if ("mip".equals(key)) o.mipmapLevels().set(Integer.valueOf(val));
        else if ("ent".equals(key)) o.entityDistanceScaling().set(Double.valueOf(0.5 + pct * 4.5));
        else if ("biome".equals(key)) o.biomeBlendRadius().set(Integer.valueOf(val));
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
        int pw = Math.min(600, this.width - 20), ph = Math.min(370, this.height - 20);
        int px = (this.width - pw) / 2, py = (this.height - ph) / 2;
        Options o = mc.options;

        if (!click) {
            u.drawSoftShadow(px, py, pw, ph, 10);
            u.drawGlassCard(px, py, pw, ph, 10, ClientState.withAlpha(ClientState.getThemePanelRgb(), 232), ClientState.getThemeBorder());
            u.drawRoundedRect(px + 1, py + 1, pw - 2, 34, 9, ClientState.getThemeHeaderBg());
            u.text("VIDEO SETTINGS", px + 14, py + 14, ClientState.UI_TEXT, false);
        }

        int rx = px + pw - 10;
        if (drawScaledBtn(u, "vid_done", rx - 52, py + 8, 52, 18, "Done", accent, accentFg, mx, my, click)) {
            o.save(); mc.gui.setScreen(parent); return true;
        }
        rx -= 58;
        if (drawScaledBtn(u, "vid_van", rx - 58, py + 8, 58, 18, "Vanilla", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, mx, my, click)) {
            bypassOnce = true;
            try { mc.gui.setScreen(new net.minecraft.client.gui.screens.options.VideoSettingsScreen(parent, mc, o)); } catch (Throwable t) {
                Screen s = AetheriaScreenHelper.createSodiumVideoScreen(parent); if (s != null) mc.gui.setScreen(s);
            }
            return true;
        }
        rx -= 64;
        if (AetheriaScreenHelper.isIrisLoaded()) {
            if (drawScaledBtn(u, "vid_iris", rx - 82, py + 8, 82, 18, "Shader Packs", 0xFF1E293B, ClientState.UI_TEXT, mx, my, click)) {
                Screen s = AetheriaScreenHelper.createIrisShaderScreen(this); if (s != null) mc.gui.setScreen(s);
                return true;
            }
            rx -= 88;
        }
        if (AetheriaScreenHelper.isSodiumLoaded()) {
            if (drawScaledBtn(u, "vid_sod", rx - 94, py + 8, 94, 18, "Sodium Video", 0xFF163B25, 0xFF6EE7B7, mx, my, click)) {
                Screen s = AetheriaScreenHelper.createSodiumVideoScreen(this); if (s != null) mc.gui.setScreen(s);
                return true;
            }
        }

        List<String[]> rows = new ArrayList<String[]>();
        rows.add(new String[]{"slider", "rd", "Render Distance", o.renderDistance().get() + " chunks", "2", "32", String.valueOf(o.renderDistance().get())});
        rows.add(new String[]{"slider", "sd", "Simulation Distance", o.simulationDistance().get() + " chunks", "5", "32", String.valueOf(o.simulationDistance().get())});
        int fps = o.framerateLimit().get().intValue();
        rows.add(new String[]{"slider", "fps", "Max Framerate", fps >= 260 ? "Unlimited" : (fps + " FPS"), "10", "260", String.valueOf(fps)});
        rows.add(new String[]{"bool", "vsync", "VSync", Boolean.TRUE.equals(o.enableVsync().get()) ? "ON" : "OFF"});
        rows.add(new String[]{"bool", "fs", "Fullscreen", Boolean.TRUE.equals(o.fullscreen().get()) ? "ON" : "OFF"});
        int gs = o.guiScale().get().intValue();
        rows.add(new String[]{"slider", "gui", "GUI Scale", gs == 0 ? "Auto" : (gs + "x"), "0", "4", String.valueOf(gs)});
        rows.add(new String[]{"slider", "gamma", "Brightness", Math.round(o.gamma().get().doubleValue() * 100.0) + "%", "0", "100", String.valueOf(Math.round(o.gamma().get().doubleValue() * 100.0))});
        rows.add(new String[]{"bool", "bob", "View Bobbing", Boolean.TRUE.equals(o.bobView().get()) ? "ON" : "OFF"});
        rows.add(new String[]{"bool", "ao", "Smooth Lighting", Boolean.TRUE.equals(o.ambientOcclusion().get()) ? "ON" : "OFF"});
        rows.add(new String[]{"cycle", "clouds", "Clouds", String.valueOf(o.cloudStatus().get())});
        rows.add(new String[]{"cycle", "part", "Particles", String.valueOf(o.particles().get())});
        rows.add(new String[]{"slider", "mip", "Mipmap Levels", String.valueOf(o.mipmapLevels().get()), "0", "4", String.valueOf(o.mipmapLevels().get())});
        rows.add(new String[]{"slider", "ent", "Entity Distance", Math.round(o.entityDistanceScaling().get().doubleValue() * 100.0) + "%", "50", "500", String.valueOf(Math.round(o.entityDistanceScaling().get().doubleValue() * 100.0))});
        rows.add(new String[]{"slider", "biome", "Biome Blend", o.biomeBlendRadius().get() + "x", "0", "7", String.valueOf(o.biomeBlendRadius().get())});

        int listY = py + 42, listH = ph - 50, rowH = 36, gap = 6, rw = pw - 28;
        int totalH = 0;
        for (int i = 0; i < rows.size(); i++) totalH += foldDown.pushedHeight(i, rowH) + gap;
        scrollPhys.setMaxScroll(Math.max(0, totalH - listH));
        int curS = scrollPhys.posInt();
        if (!click) u.enableScissor(px + 10, listY, px + pw - 10, listY + listH);

        int ry = listY - curS;
        for (int i = 0; i < rows.size(); i++) {
            String[] r = rows.get(i);
            int ph0 = foldDown.pushedHeight(i, rowH);
            if (ry + ph0 >= listY && ry <= listY + listH && (!click || (my >= listY && my <= listY + listH))) {
                boolean fPushed = !click && foldDown.pushFold(u, px + 12, ry, rowH, i);
                try {
                    if ("slider".equals(r[0])) {
                        int min = Integer.parseInt(r[4]), max = Integer.parseInt(r[5]), val = Integer.parseInt(r[6]);
                        double pct = Math.max(0.0, Math.min(1.0, (val - min) / (double) Math.max(1, max - min)));
                        int tx = px + 24, tw = rw - 24, ty = ry + 25;
                        String sKey = "vid_" + r[1];
                        if (!click) {
                            u.drawGlassCard(px + 12, ry, rw, rowH, 6, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                            u.text(r[2], px + 22, ry + 7, ClientState.UI_TEXT, false);
                            u.text(r[3], px + 12 + rw - u.textWidth(r[3]) - 10, ry + 7, accent, false);
                            double visPct = sliderCtrl.stepVisualPct(sKey, pct, frameDt);
                            boolean hov = r[1].equals(draggingKey) || (mx >= tx - 4 && mx <= tx + tw + 4 && my >= ty - 7 && my <= ty + 11);
                            float bT = sliderCtrl.stepBubble(sKey, hov, frameDt);
                            u.drawRoundedRect(tx, ty, tw, 4, 2, ClientState.UI_BORDER);
                            int fw = (int) Math.round(tw * visPct);
                            if (fw > 2) u.drawRoundedRect(tx, ty, fw, 4, 2, accent);
                            u.drawCircleFilled(tx + fw, ty + 2, hov ? 5 : 4, 0xFFFFFFFF);
                            sliderCtrl.drawValueBubble(u, tx + fw, ty, r[3], bT, accent, accentFg);
                        } else if (mx >= tx - 4 && mx <= tx + tw + 4 && my >= ty - 7 && my <= ty + 11) {
                            u.playClickSound(); draggingKey = r[1]; dragX = tx; dragW = tw; dragMin = min; dragMax = max;
                            applySlider(mc, r[1], mx); return true;
                        }
                    } else if ("bool".equals(r[0])) {
                        boolean on = "ON".equals(r[3]);
                        int swX = px + 12 + rw - 52, swY = ry + 9, swW = 40, swH = 18;
                        boolean hov = mx >= swX && mx <= swX + swW && my >= swY && my <= swY + swH;
                        if (!click) {
                            u.drawGlassCard(px + 12, ry, rw, rowH, 6, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                            u.text(r[2], px + 22, ry + 14, ClientState.UI_TEXT, false);
                            float hSc = hoverScale.scaleFor("vid_sw_" + r[1], hov, frameDt, 1.05F);
                            toggleCtrl.drawToggleSwitch(u, "vid_" + r[1], swX, swY, swW, swH, on, accent, accentFg, hov, hSc, frameDt);
                        } else if (hov) {
                            u.playClickSound(); toggleVideoOpt(mc, r[1]); return true;
                        }
                    } else {
                        if (!click) {
                            u.drawGlassCard(px + 12, ry, rw, rowH, 6, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                            u.text(r[2], px + 22, ry + 14, ClientState.UI_TEXT, false);
                        }
                        if (drawScaledBtn(u, "vid_cyc_" + r[1], px + 12 + rw - 88, ry + 8, 78, 20, r[3], 0xFF1C1E2B, ClientState.UI_TEXT, mx, my, click)) {
                            toggleVideoOpt(mc, r[1]); return true;
                        }
                    }
                    if (!click) foldDown.drawFoldCrease(u, px + 12, ry, rw, rowH, i);
                } finally { if (fPushed) u.popTransform(); }
            }
            ry += ph0 + gap;
        }
        if (!click) {
            SharedAnimationEngine.drawScrollBlurOverlay(u, scrollPhys.velocity(), ClientConfig.get().cachedScrollPhysics, px + 10, listY, pw - 20, listH);
            u.disableScissor();
            scrollPhys.drawThumb(u, px + pw - 10, listY, 4, listH, totalH, ClientState.UI_BORDER, accent);
        }
        return false;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void toggleVideoOpt(Minecraft mc, String key) {
        Options o = mc.options;
        if ("vsync".equals(key)) o.enableVsync().set(Boolean.valueOf(!o.enableVsync().get().booleanValue()));
        else if ("fs".equals(key)) { boolean fs = !o.fullscreen().get().booleanValue(); o.fullscreen().set(Boolean.valueOf(fs)); mc.getWindow().setFullscreen(fs); }
        else if ("bob".equals(key)) o.bobView().set(Boolean.valueOf(!o.bobView().get().booleanValue()));
        else if ("ao".equals(key)) o.ambientOcclusion().set(Boolean.valueOf(!o.ambientOcclusion().get().booleanValue()));
        else if ("clouds".equals(key)) cycleEnumOption((OptionInstance) o.cloudStatus());
        else if ("part".equals(key)) cycleEnumOption((OptionInstance) o.particles());
        o.save();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void cycleEnumOption(OptionInstance<Object> opt) {
        try {
            Object cur = opt.get();
            if (cur instanceof Enum<?> e) {
                Object[] vals = e.getDeclaringClass().getEnumConstants();
                opt.set(vals[(e.ordinal() + 1) % vals.length]);
            }
        } catch (Throwable ignored) {}
    }
}