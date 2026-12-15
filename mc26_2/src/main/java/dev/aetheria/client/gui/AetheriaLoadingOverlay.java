package dev.aetheria.client.gui;

import dev.aetheria.client.McBridge;
import dev.aetheria.client.TitleBgEngine;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.UiBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

public final class AetheriaLoadingOverlay {
    private AetheriaLoadingOverlay() {}

    public static void render(GuiGraphicsExtractor g, Screen scr, String title, String subtitle, float progress, int mx, int my, boolean showCancel) {
        Minecraft mc = Minecraft.getInstance();
        ClientConfig cfg = ClientConfig.get();
        int sw = scr.width, sh = scr.height;
        int accent = ClientState.getAccentColor();

        float parX = ((mx / (float) Math.max(1, sw)) - 0.5F) * 1.4F;
        float parY = ((my / (float) Math.max(1, sh)) - 0.5F) * 1.4F;
        if (!TitleBgEngine.draw(g, mc, cfg.getString("title_bg_style", "mc_panorama"),
                sw, sh, parX, parY, accent, cfg.getDouble("title_bg_speed", 1.0),
                0.40, 0.45, cfg.getString("title_panorama_preset", "vanilla"))) {
            g.fill(0, 0, sw, sh, 0xFF07080D);
        }

        UiBridge.UiDraw u = McBridge.draw(g, mc);
        int cw = Math.min(340, sw - 24), ch = showCancel ? 104 : 84;
        int cx = (sw - cw) / 2, cy = (sh - ch) / 2;
        u.drawSoftShadow(cx, cy, cw, ch, 10);
        u.drawGlassCard(cx, cy, cw, ch, 10, 0xE60B0D14, accent);
        u.text(title, cx + (cw - u.textWidth(title)) / 2, cy + 16, ClientState.UI_TEXT, false);
        u.text(subtitle, cx + (cw - u.textWidth(subtitle)) / 2, cy + 32, ClientState.UI_TEXT_MUTED, false);

        if (progress >= 0.0F) {
            u.drawProgressBar(cx + 22, cy + 52, cw - 44, 6, 3, progress, 0xFF1A1D29, accent);
        } else {
            int barW = cw - 44, segW = 68;
            long t = System.currentTimeMillis() % 1100L;
            int offset = (int) ((t / 1100.0) * (barW + segW)) - segW;
            u.drawRoundedRect(cx + 22, cy + 52, barW, 6, 3, 0xFF1A1D29);
            int sx = Math.max(cx + 22, cx + 22 + offset);
            int ex = Math.min(cx + 22 + barW, cx + 22 + offset + segW);
            if (ex > sx) u.drawRoundedRect(sx, cy + 52, ex - sx, 6, 3, accent);
        }

        if (showCancel) {
            int bx = cx + cw / 2 - 44, by = cy + 70;
            boolean hov = mx >= bx && mx <= bx + 88 && my >= by && my <= by + 20;
            u.drawGlassCard(bx, by, 88, 20, 5, hov ? 0xFF4C1D24 : 0xFF2B1418, hov ? 0xFFEF4444 : ClientState.UI_BORDER);
            u.text("Cancel", bx + (88 - u.textWidth("Cancel")) / 2, by + 6, 0xFFFFFFFF, false);
        }
    }

    public static boolean clickCancel(Screen scr, double mx, double my) {
        int cw = Math.min(340, scr.width - 24), ch = 104;
        int cx = (scr.width - cw) / 2, cy = (scr.height - ch) / 2;
        int bx = cx + cw / 2 - 44, by = cy + 70;
        return mx >= bx && mx <= bx + 88 && my >= by && my <= by + 20;
    }
}