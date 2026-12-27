package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.common.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Constructor;
import java.nio.file.Path;
import java.util.function.Consumer;

public class AetheriaOptionsScreen extends Screen {
    public static volatile boolean bypassOnce = false;
    private final Screen parent;
    private boolean draggingFov = false;
    private final SharedAnimationEngine.FoldDownController foldDown = new SharedAnimationEngine.FoldDownController();
    private final SharedAnimationEngine.SmoothSliderController sliderCtrl = new SharedAnimationEngine.SmoothSliderController();
    private final SharedAnimationEngine.HoverScaleHelper hoverScale = new SharedAnimationEngine.HoverScaleHelper();
    private final SharedAnimationEngine.CardExpandTransition cardExpand = new SharedAnimationEngine.CardExpandTransition();
    private long lastNs = System.nanoTime();
    private float frameDt = 0.016F;

    public AetheriaOptionsScreen(Screen parent) {
        super(Component.literal("Aetheria Options"));
        this.parent = parent;
        foldDown.trigger();
        int[] origin = SharedAnimationEngine.CardExpandTransition.consumePendingOrigin();
        if (origin != null) cardExpand.openFrom(origin[0], origin[1], origin[2], origin[3], 8);
    }
    @Override public boolean isPauseScreen() { return true; }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY();
        long now = System.nanoTime();
        frameDt = Math.min(0.05F, Math.max(0.001F, (now - lastNs) / 1_000_000_000.0F));
        lastNs = now;
        cardExpand.step(frameDt);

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

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingFov) {
            applyFov(Minecraft.getInstance(), (int) event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingFov) { draggingFov = false; Minecraft.getInstance().options.save(); return true; }
        return super.mouseReleased(event);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            Minecraft.getInstance().gui.setScreen(parent);
            return true;
        }
        return super.keyPressed(event);
    }

    private void applyFov(Minecraft mc, int mx) {
        int pw = Math.min(540, this.width - 24), px = (this.width - pw) / 2;
        int tx = px + 24, tw = pw - 48;
        double pct = Math.max(0.0, Math.min(1.0, (mx - tx) / (double) Math.max(1, tw)));
        int val = (int) Math.round(30.0 + pct * 80.0);
        mc.options.fov().set(Integer.valueOf(val));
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
        int pw = Math.min(540, this.width - 24), ph = Math.min(316, this.height - 24);
        int px = (this.width - pw) / 2, py = (this.height - ph) / 2;

        int[] mr = (!click && cardExpand.isAnimating()) ? cardExpand.interpolateRect(px, py, pw, ph, 10) : new int[]{px, py, pw, ph, 10};
        if (!click) {
            u.drawSoftShadow(mr[0], mr[1], mr[2], mr[3], mr[4]);
            u.drawGlassCard(mr[0], mr[1], mr[2], mr[3], mr[4], ClientState.withAlpha(ClientState.getThemePanelRgb(), 232), ClientState.getThemeBorder());
            if (cardExpand.isAnimating() && cardExpand.contentAlpha() < 0.20F) return false;
            u.enableScissor(mr[0], mr[1], mr[0] + mr[2], mr[1] + mr[3]);
        }
        try {
            if (!click) {
                u.drawRoundedRect(px + 1, py + 1, pw - 2, 34, 9, ClientState.getThemeHeaderBg());
                u.text("GAME OPTIONS", px + 14, py + 14, ClientState.UI_TEXT, false);
            }
            if (drawScaledBtn(u, "opt_done", px + pw - 62, py + 8, 52, 18, "Done", accent, accentFg, mx, my, click)) {
                mc.options.save(); mc.gui.setScreen(parent); return true;
            }
            if (drawScaledBtn(u, "opt_van", px + pw - 126, py + 8, 58, 18, "Vanilla", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, mx, my, click)) {
                bypassOnce = true; mc.gui.setScreen(new OptionsScreen(parent, mc.options, false)); return true;
            }

            int fovVal = ((Number) mc.options.fov().get()).intValue();
            int fy = py + 44, tx = px + 24, tw = pw - 48, ty = fy + 26;
            if (!click) {
                u.drawGlassCard(px + 12, fy, pw - 24, 38, 6, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                u.text("Field of View (FOV)", px + 24, fy + 8, ClientState.UI_TEXT, false);
                String fovStr = fovVal == 70 ? "Normal (70)" : (fovVal == 110 ? "Quake Pro (110)" : String.valueOf(fovVal));
                u.text(fovStr, px + pw - 96, fy + 8, accent, false);
                double pct = Math.max(0.0, Math.min(1.0, (fovVal - 30.0) / 80.0));
                double visPct = sliderCtrl.stepVisualPct("opt_fov", pct, frameDt);
                boolean hov = draggingFov || (mx >= tx - 4 && mx <= tx + tw + 4 && my >= ty - 7 && my <= ty + 11);
                float bT = sliderCtrl.stepBubble("opt_fov", hov, frameDt);
                u.drawRoundedRect(tx, ty, tw, 4, 2, ClientState.UI_BORDER);
                int fw = (int) Math.round(tw * visPct);
                if (fw > 2) u.drawRoundedRect(tx, ty, fw, 4, 2, accent);
                u.drawCircleFilled(tx + fw, ty + 2, hov ? 5 : 4, 0xFFFFFFFF);
                sliderCtrl.drawValueBubble(u, tx + fw, ty, String.valueOf(fovVal), bT, accent, accentFg);
            } else if (mx >= tx - 4 && mx <= tx + tw + 4 && my >= ty - 7 && my <= ty + 11) {
                u.playClickSound(); draggingFov = true; applyFov(mc, mx); return true;
            }

            int colW = (pw - 32) / 2, gy = py + 92, bh = 30, gap = 8;
            String[][] items = {
                {"video", "Video Settings..."}, {"sound", "Music & Sounds..."},
                {"controls", "Controls & Keybinds..."}, {"skin", "Skin Customization..."},
                {"packs", "Resource Packs..."}, {"lang", "Language..."},
                {"chat", "Chat Settings..."}, {"aetheria", "Aetheria Client Menu"}
            };
            for (int i = 0; i < items.length; i++) {
                int col = i % 2, row = i / 2;
                int bx = px + 12 + col * (colW + 8), by = gy + row * (bh + gap);
                boolean isAeth = "aetheria".equals(items[i][0]);
                boolean fPushed = !click && foldDown.pushFold(u, bx, by, bh, row);
                try {
                    if (drawScaledBtn(u, "opt_" + items[i][0], bx, by, colW, bh, items[i][1], isAeth ? ClientState.withAlpha(accent, 45) : ClientState.getThemeCardBg(), isAeth ? accent : ClientState.UI_TEXT, mx, my, click)) {
                        SharedAnimationEngine.CardExpandTransition.setPendingOrigin(bx, by, colW, bh);
                        openSubImmediate(mc, items[i][0]);
                        return true;
                    }
                    if (!click) foldDown.drawFoldCrease(u, bx, by, colW, bh, row);
                } finally {
                    if (fPushed) u.popTransform();
                }
            }
            return false;
        } finally {
            if (!click) u.disableScissor();
        }
    }

    private void openSubImmediate(Minecraft mc, String id) {
        ClientConfig cfg = ClientConfig.get();
        if ("video".equals(id)) {
            if (cfg.getBool("ui_video_prefer_sodium", false) && AetheriaScreenHelper.isSodiumLoaded()) {
                Screen s = AetheriaScreenHelper.createSodiumVideoScreen(this);
                if (s != null) { mc.gui.setScreen(s); return; }
            }
            if (cfg.getBool("ui_custom_video", true)) { mc.gui.setScreen(new AetheriaVideoSettingsScreen(this)); return; }
            AetheriaVideoSettingsScreen.bypassOnce = true;
            Screen s = AetheriaScreenHelper.createSodiumVideoScreen(this);
            if (s == null) s = reflectScreen(mc, "net.minecraft.client.gui.screens.options.VideoSettingsScreen");
            if (s != null) mc.gui.setScreen(s);
        } else if ("sound".equals(id)) {
            if (cfg.getBool("ui_custom_sound", true)) { mc.gui.setScreen(new AetheriaSoundScreen(this)); return; }
            AetheriaSoundScreen.bypassOnce = true;
            Screen s = reflectScreen(mc, "net.minecraft.client.gui.screens.options.SoundOptionsScreen");
            if (s != null) mc.gui.setScreen(s);
        } else if ("controls".equals(id)) {
            if (cfg.getBool("ui_custom_controls", true)) { mc.gui.setScreen(new AetheriaControlsScreen(this)); return; }
            AetheriaControlsScreen.bypassOnce = true;
            Screen s = reflectScreen(mc, "net.minecraft.client.gui.screens.options.controls.ControlsScreen");
            if (s != null) mc.gui.setScreen(s);
        } else if ("skin".equals(id)) {
            if (cfg.getBool("ui_custom_skin", true)) { mc.gui.setScreen(new AetheriaSkinScreen(this)); return; }
            AetheriaSkinScreen.bypassOnce = true;
            Screen s = reflectScreen(mc, "net.minecraft.client.gui.screens.options.SkinCustomizationScreen");
            if (s != null) mc.gui.setScreen(s);
        } else if ("lang".equals(id)) {
            Screen s = reflectScreen(mc, "net.minecraft.client.gui.screens.options.LanguageSelectScreen");
            if (s != null) mc.gui.setScreen(s);
        } else if ("chat".equals(id)) {
            Screen s = reflectScreen(mc, "net.minecraft.client.gui.screens.options.ChatOptionsScreen");
            if (s != null) mc.gui.setScreen(s);
        } else if ("packs".equals(id)) {
            try {
                Class<?> cls = Class.forName("net.minecraft.client.gui.screens.packs.PackSelectionScreen");
                Object repo = mc.getResourcePackRepository(); Path dir = mc.getResourcePackDirectory();
                Consumer<Object> apply = r -> { try { mc.options.getClass().getMethod("updateResourcePacks", repo.getClass()).invoke(mc.options, r); } catch (Throwable ignored) {} mc.gui.setScreen(AetheriaOptionsScreen.this); };
                for (Constructor<?> c : cls.getConstructors()) {
                    Class<?>[] pt = c.getParameterTypes();
                    if (pt.length == 4 && pt[0].isAssignableFrom(repo.getClass()) && pt[1] == Consumer.class && pt[2] == Path.class) {
                        mc.gui.setScreen((Screen) c.newInstance(repo, apply, dir, Component.translatable("resourcePack.title"))); return;
                    }
                }
            } catch (Throwable ignored) {}
        } else if ("aetheria".equals(id)) {
            mc.gui.setScreen(new ModMenuScreen());
        }
    }

    private Screen reflectScreen(Minecraft mc, String clsName) {
        try {
            Class<?> cls = Class.forName(clsName);
            for (Constructor<?> c : cls.getConstructors()) {
                Class<?>[] pt = c.getParameterTypes();
                if (pt.length == 3 && Screen.class.isAssignableFrom(pt[0]) && pt[1] == net.minecraft.client.Options.class) return (Screen) c.newInstance(this, mc.options, mc.getLanguageManager());
                if (pt.length == 2 && Screen.class.isAssignableFrom(pt[0]) && pt[1] == net.minecraft.client.Options.class) return (Screen) c.newInstance(this, mc.options);
            }
        } catch (Throwable ignored) {}
        return null;
    }
}