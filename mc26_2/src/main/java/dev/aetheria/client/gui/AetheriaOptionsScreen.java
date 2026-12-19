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
    private final SharedAnimationEngine.SeesawTiltState headerSeesaw = new SharedAnimationEngine.SeesawTiltState();
    private final SharedAnimationEngine.FoldDownController foldDown = new SharedAnimationEngine.FoldDownController();
    private final SharedAnimationEngine.PushbackState pushOut = new SharedAnimationEngine.PushbackState();
    private long lastNs = System.nanoTime();
    private String pendingSub = null;

    public AetheriaOptionsScreen(Screen parent) {
        super(Component.literal("Aetheria Options"));
        this.parent = parent;
        foldDown.trigger();
    }
    @Override public boolean isPauseScreen() { return true; }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        long now = System.nanoTime();
        float dt = Math.min(0.05F, Math.max(0.001F, (now - lastNs) / 1_000_000_000.0F));
        lastNs = now;
        headerSeesaw.step(dt);
        pushOut.step(dt);

        Minecraft mc = Minecraft.getInstance();
        if (pendingSub != null && pushOut.progress() >= 0.85F) {
            String target = pendingSub;
            pendingSub = null;
            pushOut.snap(false);
            openSubImmediate(mc, target);
            return;
        }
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

    private boolean handleFrame(UiBridge.UiDraw u, Minecraft mc, int mx, int my, boolean click) {
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        int pw = Math.min(540, this.width - 24), ph = Math.min(316, this.height - 24);
        int px = (this.width - pw) / 2, py = (this.height - ph) / 2;

        if (!click) pushOut.pushBackground(u, px, py, pw, ph);
        try {
            if (!click) {
                u.drawSoftShadow(px, py, pw, ph, 10);
                u.drawGlassCard(px, py, pw, ph, 10, ClientState.withAlpha(ClientState.getThemePanelRgb(), 232), ClientState.getThemeBorder());
            }

            boolean tilt = !click && headerSeesaw.push(u, px + pw * 0.5F, py + 17.0F);
            try {
                if (!click) {
                    u.drawRoundedRect(px + 1, py + 1, pw - 2, 34, 9, ClientState.getThemeHeaderBg());
                    u.text("GAME OPTIONS", px + 14, py + 14, ClientState.UI_TEXT, false);
                }
                if (AetheriaScreenHelper.drawBtn(u, px + pw - 62, py + 8, 52, 18, "Done", accent, accentFg, mx, my, click)) {
                    headerSeesaw.tap(mx, px + pw * 0.5F, pw * 0.5F);
                    mc.options.save(); mc.gui.setScreen(parent); return true;
                }
                if (AetheriaScreenHelper.drawBtn(u, px + pw - 126, py + 8, 58, 18, "Vanilla", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, mx, my, click)) {
                    headerSeesaw.tap(mx, px + pw * 0.5F, pw * 0.5F);
                    bypassOnce = true; mc.gui.setScreen(new OptionsScreen(parent, mc.options, false)); return true;
                }
            } finally {
                headerSeesaw.pop(u, tilt);
            }

            int fovVal = ((Number) mc.options.fov().get()).intValue();
            int fy = py + 44, tx = px + 24, tw = pw - 48, ty = fy + 26;
            if (!click) {
                u.drawGlassCard(px + 12, fy, pw - 24, 38, 6, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                u.text("Field of View (FOV)", px + 24, fy + 8, ClientState.UI_TEXT, false);
                u.text(fovVal == 70 ? "Normal (70)" : (fovVal == 110 ? "Quake Pro (110)" : String.valueOf(fovVal)), px + pw - 96, fy + 8, accent, false);
                u.drawRoundedRect(tx, ty, tw, 4, 2, ClientState.UI_BORDER);
                double pct = Math.max(0.0, Math.min(1.0, (fovVal - 30.0) / 80.0));
                int fw = (int) Math.round(tw * pct);
                if (fw > 2) u.drawRoundedRect(tx, ty, fw, 4, 2, accent);
                u.drawCircleFilled(tx + fw, ty + 2, 4, 0xFFFFFFFF);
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
                    if (AetheriaScreenHelper.drawBtn(u, bx, by, colW, bh, items[i][1], isAeth ? ClientState.withAlpha(accent, 45) : ClientState.getThemeCardBg(), isAeth ? accent : ClientState.UI_TEXT, mx, my, click)) {
                        if (SharedAnimationEngine.animsEnabled()) {
                            pendingSub = items[i][0];
                            pushOut.setOpen(true);
                        } else {
                            openSubImmediate(mc, items[i][0]);
                        }
                        return true;
                    }
                    if (!click) foldDown.drawFoldCrease(u, bx, by, colW, bh, row);
                } finally {
                    if (fPushed) u.popTransform();
                }
            }
            return false;
        } finally {
            if (!click) pushOut.popBackground(u);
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