package dev.aetheria.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;

public final class AetheriaIcons {
    private static final Identifier ATLAS_TEX = Identifier.fromNamespaceAndPath("aetheria", "mod_icons_128_v2");
    private static final int CELL = 64, COLS = 8, ROWS = 4;
    private static final int ATLAS_W = CELL * COLS, ATLAS_H = CELL * ROWS;

    private static final int ICON_CROSSHAIR   = 0;
    private static final int ICON_ZOOM        = 1;
    private static final int ICON_EYE         = 2;
    private static final int ICON_SUN         = 3;
    private static final int ICON_PULSE       = 4;
    private static final int ICON_FLAME       = 5;
    private static final int ICON_SHIELD      = 6;
    private static final int ICON_PLAYER      = 7;
    private static final int ICON_CUBE        = 8;
    private static final int ICON_BREAK       = 9;
    private static final int ICON_CHAT        = 10;
    private static final int ICON_BARS        = 11;
    private static final int ICON_WAVE        = 12;
    private static final int ICON_SIGNAL      = 13;
    private static final int ICON_CLOCK       = 14;
    private static final int ICON_KEYS        = 15;
    private static final int ICON_SWORD       = 16;
    private static final int ICON_SPRINT      = 17;
    private static final int ICON_POTION      = 18;
    private static final int ICON_PIN         = 19;
    private static final int ICON_BOARD       = 20;
    private static final int ICON_SPARKLE     = 21;
    private static final int ICON_GRID        = 22;
    private static final int ICON_STAR        = 23;
    private static final int ICON_HOME        = 24;
    private static final int ICON_PAUSE       = 25;
    private static final int ICON_THEMES      = 26;
    private static final int ICON_GEAR        = 27;
    private static final int ICON_CHECK       = 28;
    private static final int ICON_CROSS       = 29;
    private static final int ICON_CHEVRON     = 30;
    private static final int ICON_MUSIC       = 31;

    private static boolean init = false, failed = false;

    private AetheriaIcons() {}

    private static synchronized void ensureInit(Minecraft mc) {
        if (init || failed || mc == null) return;
        init = true;
        try {
            BufferedImage bi = new BufferedImage(ATLAS_W, ATLAS_H, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = bi.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setColor(Color.WHITE);

            for (int idx = 0; idx <= ICON_MUSIC; idx++) {
                int ox = (idx % COLS) * CELL;
                int oy = (idx / COLS) * CELL;
                Graphics2D ig = (Graphics2D) g.create(ox, oy, CELL, CELL);
                ig.scale(0.5, 0.5);
                ig.setColor(Color.WHITE);
                drawVectorIcon(ig, idx);
                ig.dispose();
            }
            g.dispose();

            try (NativeImage ni = new NativeImage(NativeImage.Format.RGBA, ATLAS_W, ATLAS_H, false)) {
                for (int y = 0; y < ATLAS_H; y++) for (int x = 0; x < ATLAS_W; x++) ni.setPixel(x, y, bi.getRGB(x, y));
                AetheriaTextures.replace(mc, ATLAS_TEX, "aetheria_mod_icons_128_v2", ni, true, null);
            }
        } catch (Throwable t) {
            failed = true;
        }
    }

    private static void drawVectorIcon(Graphics2D g, int idx) {
        BasicStroke thick = new BasicStroke(9.5F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        BasicStroke med = new BasicStroke(7.5F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        g.setStroke(thick);

        switch (idx) {
            case ICON_CROSSHAIR -> {
                g.draw(new Ellipse2D.Double(30, 30, 68, 68));
                g.fill(new Ellipse2D.Double(57, 57, 14, 14));
                g.drawLine(64, 14, 64, 38);
                g.drawLine(64, 90, 64, 114);
                g.drawLine(14, 64, 38, 64);
                g.drawLine(90, 64, 114, 64);
            }
            case ICON_ZOOM -> {
                g.draw(new Ellipse2D.Double(22, 22, 62, 62));
                g.setStroke(new BasicStroke(12.0F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine(76, 76, 108, 108);
            }
            case ICON_EYE -> {
                Path2D p = new Path2D.Double();
                p.moveTo(14, 64);
                p.quadTo(64, 22, 114, 64);
                p.quadTo(64, 106, 14, 64);
                g.draw(p);
                g.fill(new Ellipse2D.Double(49, 49, 30, 30));
            }
            case ICON_SUN -> {
                g.fill(new Ellipse2D.Double(42, 42, 44, 44));
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI * 0.25;
                    g.draw(new Line2D.Double(64 + Math.cos(a) * 32, 64 + Math.sin(a) * 32, 64 + Math.cos(a) * 48, 64 + Math.sin(a) * 48));
                }
            }
            case ICON_PULSE -> {
                g.draw(new RoundRectangle2D.Double(16, 24, 96, 80, 18, 18));
                g.setStroke(med);
                Path2D p = new Path2D.Double();
                p.moveTo(26, 68); p.lineTo(44, 68); p.lineTo(54, 42); p.lineTo(70, 88); p.lineTo(82, 58); p.lineTo(102, 58);
                g.draw(p);
            }
            case ICON_FLAME -> {
                Path2D p = new Path2D.Double();
                p.moveTo(64, 14);
                p.curveTo(94, 42, 106, 64, 98, 90);
                p.curveTo(90, 110, 38, 110, 30, 90);
                p.curveTo(22, 66, 42, 44, 64, 14);
                g.fill(p);
            }
            case ICON_SHIELD -> {
                Path2D p = new Path2D.Double();
                p.moveTo(64, 16);
                p.lineTo(104, 30);
                p.lineTo(104, 64);
                p.quadTo(102, 98, 64, 114);
                p.quadTo(26, 98, 24, 64);
                p.lineTo(24, 30);
                p.closePath();
                g.draw(p);
                g.drawLine(64, 34, 64, 92);
            }
            case ICON_PLAYER -> {
                g.fill(new Ellipse2D.Double(46, 16, 36, 36));
                g.fill(new RoundRectangle2D.Double(34, 58, 60, 42, 16, 16));
                g.setStroke(new BasicStroke(13.0F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine(48, 92, 48, 112);
                g.drawLine(80, 92, 80, 112);
            }
            case ICON_CUBE -> {
                g.draw(new RoundRectangle2D.Double(20, 20, 88, 88, 12, 12));
                g.setStroke(med);
                g.draw(new RoundRectangle2D.Double(42, 42, 44, 44, 8, 8));
            }
            case ICON_BREAK -> {
                g.draw(new RoundRectangle2D.Double(20, 20, 88, 88, 14, 14));
                g.setStroke(med);
                Path2D p = new Path2D.Double();
                p.moveTo(26, 26); p.lineTo(58, 52); p.lineTo(52, 74); p.lineTo(84, 96);
                g.draw(p);
                g.drawLine(58, 52, 92, 40);
            }
            case ICON_CHAT -> {
                Path2D p = new Path2D.Double();
                p.moveTo(24, 24);
                p.lineTo(104, 24);
                p.quadTo(114, 24, 114, 34);
                p.lineTo(114, 80);
                p.quadTo(114, 90, 104, 90);
                p.lineTo(52, 90);
                p.lineTo(30, 110);
                p.lineTo(34, 90);
                p.lineTo(24, 90);
                p.quadTo(14, 90, 14, 80);
                p.lineTo(14, 34);
                p.quadTo(14, 24, 24, 24);
                p.closePath();
                g.draw(p);
                g.drawLine(36, 48, 92, 48);
                g.drawLine(36, 68, 74, 68);
            }
            case ICON_BARS -> {
                g.fill(new RoundRectangle2D.Double(18, 72, 22, 38, 6, 6));
                g.fill(new RoundRectangle2D.Double(53, 46, 22, 64, 6, 6));
                g.fill(new RoundRectangle2D.Double(88, 20, 22, 90, 6, 6));
            }
            case ICON_WAVE -> {
                Path2D p = new Path2D.Double();
                p.moveTo(16, 94); p.lineTo(44, 52); p.lineTo(68, 80); p.lineTo(112, 28);
                g.draw(p);
                g.fill(new Ellipse2D.Double(102, 20, 16, 16));
            }
            case ICON_SIGNAL -> {
                g.fill(new RoundRectangle2D.Double(16, 84, 18, 26, 5, 5));
                g.fill(new RoundRectangle2D.Double(42, 64, 18, 46, 5, 5));
                g.fill(new RoundRectangle2D.Double(68, 42, 18, 68, 5, 5));
                g.fill(new RoundRectangle2D.Double(94, 20, 18, 90, 5, 5));
            }
            case ICON_CLOCK -> {
                g.draw(new Ellipse2D.Double(18, 18, 92, 92));
                g.drawLine(64, 34, 64, 64);
                g.drawLine(64, 64, 88, 76);
            }
            case ICON_KEYS -> {
                g.setStroke(med);
                g.draw(new RoundRectangle2D.Double(47, 22, 34, 34, 8, 8));
                g.draw(new RoundRectangle2D.Double(10, 66, 34, 34, 8, 8));
                g.draw(new RoundRectangle2D.Double(47, 66, 34, 34, 8, 8));
                g.draw(new RoundRectangle2D.Double(84, 66, 34, 34, 8, 8));
            }
            case ICON_SWORD -> {
                g.setStroke(new BasicStroke(11.0F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine(24, 104, 104, 24);
                g.drawLine(32, 70, 58, 96);
            }
            case ICON_SPRINT -> {
                g.setStroke(new BasicStroke(11.0F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                Path2D p1 = new Path2D.Double();
                p1.moveTo(22, 92); p1.lineTo(54, 64); p1.lineTo(22, 36);
                g.draw(p1);
                Path2D p2 = new Path2D.Double();
                p2.moveTo(64, 92); p2.lineTo(96, 64); p2.lineTo(64, 36);
                g.draw(p2);
            }
            case ICON_POTION -> {
                g.fill(new RoundRectangle2D.Double(48, 14, 32, 16, 6, 6));
                g.draw(new RoundRectangle2D.Double(30, 38, 68, 74, 28, 28));
                g.fill(new Arc2D.Double(38, 52, 52, 52, 180, 180, Arc2D.CHORD));
            }
            case ICON_PIN -> {
                Path2D p = new Path2D.Double();
                p.moveTo(64, 114);
                p.curveTo(26, 76, 26, 56, 26, 50);
                p.curveTo(26, 26, 44, 16, 64, 16);
                p.curveTo(84, 16, 102, 26, 102, 50);
                p.curveTo(102, 56, 102, 76, 64, 114);
                p.closePath();
                g.draw(p);
                g.fill(new Ellipse2D.Double(50, 36, 28, 28));
            }
            case ICON_BOARD -> {
                g.draw(new RoundRectangle2D.Double(20, 18, 88, 92, 14, 14));
                g.setStroke(med);
                g.drawLine(38, 42, 90, 42);
                g.drawLine(38, 64, 90, 64);
                g.drawLine(38, 86, 74, 86);
            }
            case ICON_GRID -> {
                g.draw(new RoundRectangle2D.Double(18, 18, 38, 38, 10, 10));
                g.draw(new RoundRectangle2D.Double(72, 18, 38, 38, 10, 10));
                g.draw(new RoundRectangle2D.Double(18, 72, 38, 38, 10, 10));
                g.draw(new RoundRectangle2D.Double(72, 72, 38, 38, 10, 10));
            }
            case ICON_STAR -> {
                Path2D p = new Path2D.Double();
                for (int i = 0; i < 10; i++) {
                    double a = -Math.PI * 0.5 + i * Math.PI * 0.2;
                    double r = (i % 2 == 0) ? 46.0 : 20.0;
                    double px = 64.0 + Math.cos(a) * r, py = 66.0 + Math.sin(a) * r;
                    if (i == 0) p.moveTo(px, py); else p.lineTo(px, py);
                }
                p.closePath();
                g.draw(p);
            }
            case ICON_HOME -> {
                Path2D roof = new Path2D.Double();
                roof.moveTo(16, 62); roof.lineTo(64, 20); roof.lineTo(112, 62);
                g.draw(roof);
                g.draw(new RoundRectangle2D.Double(30, 56, 68, 52, 10, 10));
                g.fill(new RoundRectangle2D.Double(54, 78, 20, 30, 4, 4));
            }
            case ICON_PAUSE -> {
                g.fill(new RoundRectangle2D.Double(30, 24, 24, 80, 10, 10));
                g.fill(new RoundRectangle2D.Double(74, 24, 24, 80, 10, 10));
            }
            case ICON_THEMES -> {
                g.draw(new Ellipse2D.Double(18, 18, 92, 92));
                g.fill(new Ellipse2D.Double(40, 42, 16, 16));
                g.fill(new Ellipse2D.Double(72, 42, 16, 16));
                g.fill(new Ellipse2D.Double(56, 72, 18, 18));
            }
            case ICON_GEAR -> {
                g.draw(new Ellipse2D.Double(36, 36, 56, 56));
                g.fill(new Ellipse2D.Double(52, 52, 24, 24));
                g.setStroke(new BasicStroke(12.0F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI * 0.25;
                    g.draw(new Line2D.Double(64 + Math.cos(a) * 34, 64 + Math.sin(a) * 34, 64 + Math.cos(a) * 48, 64 + Math.sin(a) * 48));
                }
            }
            case ICON_CHECK -> {
                g.setStroke(new BasicStroke(16.0F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                Path2D p = new Path2D.Double();
                p.moveTo(24, 68); p.lineTo(52, 96); p.lineTo(104, 34);
                g.draw(p);
            }
            case ICON_CROSS -> {
                g.setStroke(new BasicStroke(16.0F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine(30, 30, 98, 98);
                g.drawLine(98, 30, 30, 98);
            }
            case ICON_CHEVRON -> {
                g.setStroke(new BasicStroke(15.0F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                Path2D p = new Path2D.Double();
                p.moveTo(24, 46); p.lineTo(64, 86); p.lineTo(104, 46);
                g.draw(p);
            }
            case ICON_MUSIC -> {
                g.setStroke(new BasicStroke(10.0F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.fill(new Ellipse2D.Double(22, 82, 26, 22));
                g.fill(new Ellipse2D.Double(78, 74, 26, 22));
                g.drawLine(46, 92, 46, 30);
                g.drawLine(102, 84, 102, 22);
                g.drawLine(46, 30, 102, 22);
            }
            default -> {
                Path2D p = new Path2D.Double();
                p.moveTo(64, 16); p.lineTo(108, 64); p.lineTo(64, 112); p.lineTo(20, 64); p.closePath();
                g.draw(p);
                g.fill(new Ellipse2D.Double(52, 52, 24, 24));
            }
        }
    }

    private static int resolveIndex(String modId) {
        String id = modId == null ? "" : modId;
        if ("glyph_check".equals(id)) return ICON_CHECK;
        if ("glyph_cross".equals(id)) return ICON_CROSS;
        if ("glyph_chevron".equals(id)) return ICON_CHEVRON;
        if ("all".equals(id)) return ICON_GRID;
        if ("favorites".equals(id)) return ICON_STAR;
        if ("home".equals(id)) return ICON_HOME;
        if ("pause".equals(id)) return ICON_PAUSE;
        if ("themes".equals(id)) return ICON_THEMES;
        if ("settings".equals(id)) return ICON_GEAR;
        if ("crosshair".equals(id)) return ICON_CROSSHAIR;
        if ("zoom".equals(id) || "zoom_indicator".equals(id) || "fov_mod".equals(id) || "fov_indicator".equals(id)) return ICON_ZOOM;
        if ("freelook".equals(id) || "waila_entity".equals(id)) return ICON_EYE;
        if ("fullbright".equals(id) || "gamma_level".equals(id) || "world_env".equals(id) || "skybox".equals(id)) return ICON_SUN;
        if ("hurtcam".equals(id) || "view_bobbing".equals(id) || "low_hp_vignette".equals(id)) return ICON_PULSE;
        if ("low_fire".equals(id) || "particles".equals(id)) return ICON_FLAME;
        if ("totem_mod".equals(id)) return ICON_SPARKLE;
        if ("viewmodel".equals(id) || "paperdoll".equals(id)) return ICON_PLAYER;
        if ("hit_color".equals(id) || "hitboxes".equals(id) || "block_outline".equals(id) || "shulker_tips".equals(id)) return ICON_CUBE;
        if ("block_break".equals(id) || "waila_block".equals(id) || "durability".equals(id)) return ICON_BREAK;
        if ("chat_mod".equals(id) || "music_lyrics".equals(id)) return ICON_CHAT;
        if ("music_player".equals(id) || "music_player_mod".equals(id)) return ICON_MUSIC;
        if ("nametags".equals(id)) return ICON_PLAYER;
        if ("custom_clouds".equals(id)) return ICON_SUN;
        if ("quick_wheel".equals(id)) return ICON_THEMES;
        if ("inv_scale".equals(id)) return ICON_GRID;
        if ("fps".equals(id) || "ram_usage".equals(id) || "cpu_load".equals(id) || "gc_monitor".equals(id)) return ICON_BARS;
        if ("frametime_graph".equals(id) || "ping_graph".equals(id) || "cps_graph".equals(id)) return ICON_WAVE;
        if ("ping".equals(id) || "server_tps".equals(id) || "packet_counter".equals(id) || "server_ip".equals(id) || "player_count".equals(id)) return ICON_SIGNAL;
        if ("session".equals(id) || "total_playtime".equals(id) || "clock".equals(id) || "stopwatch".equals(id) || "countdown".equals(id) || "day_count".equals(id) || "villager_timer".equals(id) || "moon_phase".equals(id) || "weather".equals(id)) return ICON_CLOCK;
        if ("keystrokes".equals(id) || "mouse_visualizer".equals(id)) return ICON_KEYS;
        if ("hit_kill_fx".equals(id) || "cps".equals(id) || "combo".equals(id) || "reach".equals(id) || "hit_accuracy".equals(id) || "attack_charge".equals(id) || "kill_counter".equals(id) || "damage_numbers".equals(id)) return ICON_SWORD;
        if ("togglesprint".equals(id) || "sprint_reset".equals(id) || "speedometer".equals(id) || "elytra_guide".equals(id)) return ICON_SPRINT;
        if ("potions".equals(id) || "potion_count".equals(id) || "heal_count".equals(id) || "saturation".equals(id) || "oxygen".equals(id) || "pearl_cd".equals(id) || "totem_count".equals(id) || "pvp_supplies".equals(id)) return ICON_POTION;
        if ("coords".equals(id) || "chunk_coords".equals(id) || "compass".equals(id) || "minimap".equals(id) || "waypoints".equals(id) || "spawn_dist".equals(id) || "death_loc".equals(id) || "biome".equals(id) || "light_level".equals(id) || "slime_chunk".equals(id) || "y_alert".equals(id)) return ICON_PIN;
        if ("scoreboard".equals(id) || "inv_space".equals(id) || "mini_inventory".equals(id) || "hotbar".equals(id) || "bw_resources".equals(id) || "uhc_border".equals(id) || "watermark".equals(id) || "bossbar_mod".equals(id)) return ICON_BOARD;
        return ICON_SPARKLE;
    }

    public static void draw(GuiGraphicsExtractor g, Minecraft mc, String modId, int x, int y, float scale, int col) {
        if (g == null || mc == null) return;
        ensureInit(mc);
        if (failed) return;
        int idx = resolveIndex(modId);
        float u = (idx % COLS) * CELL;
        float v = (idx / COLS) * CELL;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.blit(GuiPipeline.TEXTURED, ATLAS_TEX, 0, 0, u, v, 16, 16, CELL, CELL, ATLAS_W, ATLAS_H, col);
        g.pose().popMatrix();
    }

    public static void drawGlyph(GuiGraphicsExtractor g, Minecraft mc, String glyphId, float cx, float cy, float size, float rotRad, int col) {
        if (g == null || mc == null || ((col >>> 24) & 0xFF) == 0) return;
        ensureInit(mc);
        if (failed) return;
        int idx = resolveIndex(glyphId);
        float u = (idx % COLS) * CELL;
        float v = (idx / COLS) * CELL;
        float sc = size / 16.0F;
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        if (Math.abs(rotRad) > 0.0001F) g.pose().rotate(rotRad);
        g.pose().scale(sc, sc);
        g.blit(GuiPipeline.TEXTURED, ATLAS_TEX, -8, -8, u, v, 16, 16, CELL, CELL, ATLAS_W, ATLAS_H, col);
        g.pose().popMatrix();
    }
}