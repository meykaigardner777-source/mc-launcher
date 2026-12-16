package dev.aetheria.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

public final class AetheriaCleanFont {
    private static final Identifier ATLAS_TEX = Identifier.fromNamespaceAndPath("aetheria", "clean_font_unicode_4x");
    private static final int TEX_W = 2048, TEX_H = 1024, CELL = 64, COLS = 32, MAX_CELLS = (TEX_W / CELL) * (TEX_H / CELL);
    private static final int[] MC_COLORS = {
        0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
        0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };

    private static final class Glyph {
        final int idx, advW, drawW;
        Glyph(int idx, int advW, int drawW) { this.idx = idx; this.advW = advW; this.drawW = drawW; }
    }

    private static final Glyph[] ASCII_FAST = new Glyph[128];
    private static final Map<Integer, Glyph> GLYPHS = new HashMap<Integer, Glyph>();
    private static BufferedImage atlasImg;
    private static Graphics2D atlasG2;
    private static Font mainFont, emojiFont;
    private static FontMetrics mainFm, emojiFm;
    private static DynamicTexture dynTex;
    private static int nextSlot = 0, cellTopPad = 6, dirtyUploads = 0;
    private static boolean init = false, failed = false;

    private AetheriaCleanFont() {}

    static void enableLinearFilter(DynamicTexture tex) {
        try {
            Object cache = RenderSystem.getSamplerCache();
            Object linear = cache.getClass().getMethod("getClampToEdge", FilterMode.class).invoke(cache, FilterMode.LINEAR);
            for (Class<?> c = tex.getClass(); c != null; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (f.getType().isAssignableFrom(linear.getClass())) {
                        f.setAccessible(true);
                        f.set(tex, linear);
                        return;
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static synchronized void ensureInit(Minecraft mc) {
        if (init || failed || mc == null) return;
        init = true;
        try {
            atlasImg = new BufferedImage(TEX_W, TEX_H, BufferedImage.TYPE_INT_ARGB);
            atlasG2 = atlasImg.createGraphics();
            atlasG2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            atlasG2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            atlasG2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            atlasG2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

            mainFont = new Font("Segoe UI", Font.PLAIN, 32);
            if (!"Segoe UI".equalsIgnoreCase(mainFont.getFamily())) mainFont = new Font(Font.SANS_SERIF, Font.PLAIN, 32);
            emojiFont = new Font("Segoe UI Emoji", Font.PLAIN, 28);
            if (!emojiFont.getFamily().toLowerCase().contains("emoji")) emojiFont = new Font(Font.DIALOG, Font.PLAIN, 28);

            mainFm = atlasG2.getFontMetrics(mainFont);
            emojiFm = atlasG2.getFontMetrics(emojiFont);
            cellTopPad = 6;

            NativeImage ni = new NativeImage(NativeImage.Format.RGBA, TEX_W, TEX_H, false);
            dynTex = new DynamicTexture(() -> "aetheria_clean_font_unicode_4x", ni);
            enableLinearFilter(dynTex);
            mc.getTextureManager().register(ATLAS_TEX, dynTex);

            for (int c = 32; c <= 126; c++) bakeCodePoint(c, false);
            bakeCodePoint('\u00b0', false);
            bakeCodePoint('\u2022', false);
            uploadFull();
        } catch (Throwable t) {
            failed = true;
        }
    }

    private static Glyph bakeCodePoint(int cp, boolean uploadNow) {
        Glyph existing = GLYPHS.get(Integer.valueOf(cp));
        if (existing != null) return existing;
        if (nextSlot >= MAX_CELLS - 1 || atlasG2 == null) return null;

        String str = new String(Character.toChars(cp));
        Font f = mainFont.canDisplay(cp) ? mainFont : (emojiFont.canDisplay(cp) ? emojiFont : mainFont);
        FontMetrics fm = (f == emojiFont) ? emojiFm : mainFm;
        int idx = nextSlot++;
        int col = idx % COLS, row = idx / COLS;
        int ox = col * CELL, oy = row * CELL;
        int adv4 = Math.max(4, Math.min(CELL - 6, fm.stringWidth(str)));
        int adv1 = Math.max(1, Math.round(adv4 / 4.0F));
        int drawW = Math.max(2, Math.min(15, (int) Math.ceil((adv4 + 4) / 4.0)));

        atlasG2.setFont(f);
        atlasG2.setColor(Color.WHITE);
        atlasG2.drawString(str, ox + 2, oy + 6 + fm.getAscent());

        Glyph g = new Glyph(idx, adv1, drawW);
        if (cp >= 0 && cp < 128) ASCII_FAST[cp] = g;
        GLYPHS.put(Integer.valueOf(cp), g);

        if (uploadNow && dynTex != null && dynTex.getPixels() != null) {
            NativeImage ni = dynTex.getPixels();
            for (int py = oy; py < oy + CELL; py++) {
                for (int px = ox; px < ox + CELL; px++) {
                    ni.setPixel(px, py, atlasImg.getRGB(px, py));
                }
            }
            if (++dirtyUploads <= 8) dynTex.upload();
            else dynTex.upload();
        }
        return g;
    }

    private static void uploadFull() {
        if (dynTex == null || dynTex.getPixels() == null) return;
        NativeImage ni = dynTex.getPixels();
        for (int y = 0; y < TEX_H; y++) {
            for (int x = 0; x < TEX_W; x++) ni.setPixel(x, y, atlasImg.getRGB(x, y));
        }
        dynTex.upload();
    }

    public static int width(Minecraft mc, String txt) {
        if (txt == null || txt.isEmpty()) return 0;
        ensureInit(mc);
        if (failed) return mc.font.width(txt);
        int w = 0;
        for (int i = 0; i < txt.length(); ) {
            int cp = txt.codePointAt(i);
            int cc = Character.charCount(cp);
            if (cp == '\u00a7' && i + cc < txt.length()) { i += cc + 1; continue; }
            Glyph gl = (cp >= 0 && cp < 128) ? ASCII_FAST[cp] : GLYPHS.get(Integer.valueOf(cp));
            if (gl == null) gl = bakeCodePoint(cp, true);
            w += (gl != null) ? gl.advW : mc.font.width(new String(Character.toChars(cp)));
            i += cc;
        }
        return w;
    }

    public static void draw(GuiGraphicsExtractor g, Minecraft mc, String txt, int x, int y, int argb, boolean shadow) {
        if (g == null || txt == null || txt.isEmpty() || ((argb >>> 24) & 0xFF) == 0) return;
        ensureInit(mc);
        if (failed) { g.text(mc.font, txt, x, y, argb, shadow); return; }
        int alpha = (argb >>> 24) & 0xFF, curCol = argb;
        int shCol = ((Math.max(0, alpha / 3) & 0xFF) << 24);
        int cx = x, dy = y - 2;
        for (int i = 0; i < txt.length(); ) {
            int cp = txt.codePointAt(i);
            int cc = Character.charCount(cp);
            if (cp == '\u00a7' && i + cc < txt.length()) {
                char code = Character.toLowerCase(txt.charAt(i + cc));
                int hex = "0123456789abcdef".indexOf(code);
                if (hex >= 0) curCol = (alpha << 24) | MC_COLORS[hex];
                else if (code == 'r') curCol = argb;
                i += cc + 1;
                continue;
            }
            Glyph gl = (cp >= 0 && cp < 128) ? ASCII_FAST[cp] : GLYPHS.get(Integer.valueOf(cp));
            if (gl == null) gl = bakeCodePoint(cp, true);
            if (gl == null) {
                String chStr = new String(Character.toChars(cp));
                g.text(mc.font, chStr, cx, y, curCol, shadow);
                cx += mc.font.width(chStr);
                i += cc;
                continue;
            }
            float u = (gl.idx % COLS) * CELL, v = (gl.idx / COLS) * CELL + cellTopPad;
            int dw = gl.drawW, uW = dw * 4;
            if (cp != ' ') {
                if (shadow) g.blit(RenderPipelines.GUI_TEXTURED, ATLAS_TEX, cx + 1, dy + 1, u, v, dw, 11, uW, 44, TEX_W, TEX_H, shCol);
                g.blit(RenderPipelines.GUI_TEXTURED, ATLAS_TEX, cx, dy, u, v, dw, 11, uW, 44, TEX_W, TEX_H, curCol);
            }
            cx += gl.advW;
            i += cc;
        }
    }
}