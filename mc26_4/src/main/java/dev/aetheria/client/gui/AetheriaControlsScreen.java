package dev.aetheria.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.common.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.*;

public class AetheriaControlsScreen extends Screen {
    public static volatile boolean bypassOnce = false;
    private final Screen parent;
    private final SharedScrollPhysics scrollPhys = new SharedScrollPhysics();
    private final SharedAnimationEngine.FoldDownController foldDown = new SharedAnimationEngine.FoldDownController();
    private final SharedAnimationEngine.SmoothSliderController sliderCtrl = new SharedAnimationEngine.SmoothSliderController();
    private final SharedAnimationEngine.TextFieldGlowController inputGlow = new SharedAnimationEngine.TextFieldGlowController();
    private final SharedAnimationEngine.HoverScaleHelper hoverScale = new SharedAnimationEngine.HoverScaleHelper();
    private long lastFrameNs = System.nanoTime();
    private float frameDt = 0.016F;
    private String search = "";
    private boolean searchFocused = false, draggingSens = false;
    private KeyMapping listeningKey = null;

    public AetheriaControlsScreen(Screen parent) {
        super(Component.literal("Aetheria Controls"));
        this.parent = parent;
        foldDown.trigger();
    }
    @Override public boolean isInputCaptured() { return searchFocused || listeningKey != null; }
    @Override public boolean isPauseScreen() { return true; }
    @Override public void removed() { McBridge.syncTextInput(Minecraft.getInstance(), this, false); super.removed(); }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY();
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        frameDt = Math.min(0.05F, Math.max(0.001F, (now - lastFrameNs) / 1_000_000_000.0F));
        lastFrameNs = now;
        scrollPhys.step(frameDt, ClientConfig.get().cachedScrollPhysics && ClientConfig.get().cachedUiAnims);
        McBridge.syncTextInput(mc, this, searchFocused);
        AetheriaScreenHelper.drawBackdrop(g, mc, this.width, this.height, mx, my);
        handleFrame(McBridge.draw(g, mc), mc, mx, my, false);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean dbl) {
        Minecraft mc = Minecraft.getInstance();
        if (listeningKey != null) {
            listeningKey.setKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));
            KeyMapping.resetMapping();
            listeningKey = null;
            mc.options.save();
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (handleFrame(McBridge.draw(null, mc), mc, (int) event.x(), (int) event.y(), true)) return true;
        }
        return super.mouseClicked(event, dbl);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingSens) {
            int pw = Math.min(580, this.width - 20), px = (this.width - pw) / 2;
            int tx = px + 24, tw = pw - 52;
            double pct = Math.max(0.0, Math.min(1.0, (event.x() - tx) / (double) Math.max(1, tw)));
            Minecraft.getInstance().options.sensitivity().set(Double.valueOf(pct));
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingSens) { draggingSens = false; Minecraft.getInstance().options.save(); return true; }
        return super.mouseReleased(event);
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scrollPhys.onWheel(sy, ClientConfig.get().cachedScrollPhysics && ClientConfig.get().cachedUiAnims);
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (listeningKey != null) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                listeningKey.setKey(InputConstants.UNKNOWN);
            } else {
                listeningKey.setKey(InputConstants.Type.KEYBOARD.getOrCreate(event.key()));
            }
            KeyMapping.resetMapping();
            listeningKey = null;
            mc.options.save();
            return true;
        }
        if (searchFocused) {
            if (event.key() == InputConstants.KEY_ESCAPE) { searchFocused = false; search = ""; scrollPhys.reset(); return true; }
            if (event.key() == InputConstants.KEY_BACKSPACE && search.length() > 0) { search = search.substring(0, search.length() - 1); scrollPhys.reset(); foldDown.trigger(); return true; }
        }
        if (event.key() == InputConstants.KEY_ESCAPE) { mc.options.save(); mc.gui.setScreen(parent); return true; }
        return super.keyPressed(event);
    }

    @Override public boolean charTyped(CharacterEvent event) {
        if (searchFocused) {
            int cp = event.codepoint();
            if (cp >= 32 && cp != 127 && cp <= 0xFFFF && search.length() < 28) {
                search += (char) cp; scrollPhys.reset(); foldDown.trigger(); return true;
            }
        }
        return super.charTyped(event);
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
        int pw = Math.min(580, this.width - 20), ph = Math.min(370, this.height - 20);
        int px = (this.width - pw) / 2, py = (this.height - ph) / 2;

        if (!click) {
            u.drawSoftShadow(px, py, pw, ph, 10);
            u.drawGlassCard(px, py, pw, ph, 10, ClientState.withAlpha(ClientState.getThemePanelRgb(), 232), ClientState.getThemeBorder());
            u.drawRoundedRect(px + 1, py + 1, pw - 2, 34, 9, ClientState.getThemeHeaderBg());
            u.text("CONTROLS & KEYBINDS", px + 14, py + 14, ClientState.UI_TEXT, false);
        }
        if (drawScaledBtn(u, "ctl_done", px + pw - 62, py + 8, 52, 18, "Done", accent, accentFg, mx, my, click)) {
            mc.options.save(); mc.gui.setScreen(parent); return true;
        }
        if (drawScaledBtn(u, "ctl_van", px + pw - 126, py + 8, 58, 18, "Vanilla", 0xFF1A1D2B, ClientState.UI_TEXT_MUTED, mx, my, click)) {
            bypassOnce = true; mc.gui.setScreen(new ControlsScreen(parent, mc.options)); return true;
        }
        int sbX = px + 150, sbW = pw - 284;
        boolean sHov = mx >= sbX && mx <= sbX + sbW && my >= py + 8 && my <= py + 26;
        if (!click) {
            inputGlow.drawInputBox(u, "ctl_search", sbX, py + 8, sbW, 18, 5, searchFocused, accent, frameDt);
            u.text(search.isEmpty() ? (searchFocused ? "_" : "Search keybinds...") : (search + (searchFocused ? "_" : "")), sbX + 6, py + 13, search.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
        } else if (sHov) { u.playClickSound(); searchFocused = true; return true; }
        else searchFocused = false;

        int fy = py + 42, tx = px + 24, tw = pw - 52, ty = fy + 25;
        double sens = mc.options.sensitivity().get().doubleValue();
        if (!click) {
            u.drawGlassCard(px + 12, fy, pw - 24, 36, 6, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
            u.text("Mouse Sensitivity", px + 22, fy + 7, ClientState.UI_TEXT, false);
            String sensTxt = Math.round(sens * 200.0) + "%";
            u.text(sensTxt, px + pw - 54, fy + 7, accent, false);
            double visPct = sliderCtrl.stepVisualPct("ctl_sens", sens, frameDt);
            boolean hov = draggingSens || (mx >= tx - 4 && mx <= tx + tw + 4 && my >= ty - 7 && my <= ty + 11);
            float bT = sliderCtrl.stepBubble("ctl_sens", hov, frameDt);
            u.drawRoundedRect(tx, ty, tw, 4, 2, ClientState.UI_BORDER);
            int fw = (int) Math.round(tw * visPct);
            if (fw > 2) u.drawRoundedRect(tx, ty, fw, 4, 2, accent);
            u.drawCircleFilled(tx + fw, ty + 2, hov ? 5 : 4, 0xFFFFFFFF);
            sliderCtrl.drawValueBubble(u, tx + fw, ty, sensTxt, bT, accent, accentFg);
        } else if (mx >= tx - 4 && mx <= tx + tw + 4 && my >= ty - 7 && my <= ty + 11) {
            u.playClickSound(); draggingSens = true;
            mc.options.sensitivity().set(Double.valueOf(Math.max(0.0, Math.min(1.0, (mx - tx) / (double) Math.max(1, tw)))));
            return true;
        }

        List<KeyMapping> shown = new ArrayList<KeyMapping>();
        String q = search.trim().toLowerCase();
        Map<String, Integer> keyCounts = new HashMap<String, Integer>();
        for (KeyMapping km : mc.options.keyMappings) {
            String kn = km.saveString();
            keyCounts.put(kn, Integer.valueOf(keyCounts.getOrDefault(kn, Integer.valueOf(0)).intValue() + 1));
            String disp = Component.translatable(km.getName()).getString();
            if (q.isEmpty() || disp.toLowerCase().contains(q) || km.getTranslatedKeyMessage().getString().toLowerCase().contains(q)) {
                shown.add(km);
            }
        }

        int listY = py + 84, listH = ph - 92, rowH = 28, gap = 4, rw = pw - 28;
        int totalH = 0;
        for (int i = 0; i < shown.size(); i++) totalH += foldDown.pushedHeight(i, rowH) + gap;
        scrollPhys.setMaxScroll(Math.max(0, totalH - listH));
        int curS = scrollPhys.posInt();
        if (!click) u.enableScissor(px + 10, listY, px + pw - 10, listY + listH);

        int ry = listY - curS;
        for (int i = 0; i < shown.size(); i++) {
            KeyMapping km = shown.get(i);
            int ph0 = foldDown.pushedHeight(i, rowH);
            if (ry + ph0 >= listY && ry <= listY + listH && (!click || (my >= listY && my <= listY + listH))) {
                boolean fPushed = !click && foldDown.pushFold(u, px + 12, ry, rowH, i);
                try {
                    boolean listen = (km == listeningKey);
                    boolean conflict = !km.isUnbound() && keyCounts.getOrDefault(km.saveString(), Integer.valueOf(0)).intValue() > 1;
                    String kLabel = listen ? "> PRESS KEY <" : km.getTranslatedKeyMessage().getString();
                    if (!click) {
                        u.drawGlassCard(px + 12, ry, rw, rowH, 5, ClientState.getThemeCardBg(), listen ? accent : ClientState.getThemeBorder());
                        u.text(Component.translatable(km.getName()).getString(), px + 22, ry + 10, ClientState.UI_TEXT, false);
                    }
                    if (drawScaledBtn(u, "kb_" + i, px + 12 + rw - 144, ry + 4, 88, 20, kLabel, listen ? accent : (conflict ? 0xFF3B1A1E : 0xFF1A1D2B), listen ? accentFg : (conflict ? 0xFFFCA5A5 : ClientState.UI_TEXT), mx, my, click)) {
                        listeningKey = km; return true;
                    }
                    if (drawScaledBtn(u, "kbr_" + i, px + 12 + rw - 52, ry + 4, 44, 20, "Reset", 0xFF1A1A24, ClientState.UI_TEXT_MUTED, mx, my, click)) {
                        km.setKey(km.getDefaultKey()); KeyMapping.resetMapping(); mc.options.save(); return true;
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
}