package dev.aetheria.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class AetheriaCleanFont {
    private AetheriaCleanFont() {}

    public static int width(Minecraft mc, String txt) {
        if (txt == null || txt.isEmpty() || mc == null || mc.font == null) return 0;
        return mc.font.width(txt);
    }

    public static void draw(GuiGraphicsExtractor g, Minecraft mc, String txt, int x, int y, int argb, boolean shadow) {
        if (g == null || mc == null || mc.font == null || txt == null || txt.isEmpty() || ((argb >>> 24) & 0xFF) == 0) return;
        g.text(mc.font, txt, x, y, argb, shadow);
    }
}