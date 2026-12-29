package dev.aetheria.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.MoonPhase;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.List;

public final class SkyboxEngine {
    private static final Identifier ATLAS_ID = Identifier.fromNamespaceAndPath("aetheria", "skybox_atlas_2048_hd");
    private static final Identifier IMG_TEX_ID = Identifier.fromNamespaceAndPath("aetheria", "skybox_custom_png");
    private static final int ATLAS_W = 2048, ATLAS_H = 1024, CELL = 256, COLS = 8, ROWS = 4;

    private static final int TILE_WHITE      = 0;
    private static final int TILE_HORIZON    = 1;
    private static final int TILE_STAR_SQ    = 2;
    private static final int TILE_STAR_DIA   = 3;
    private static final int TILE_STAR_CROSS = 4;
    private static final int TILE_STAR_AIRY  = 5;
    private static final int TILE_STAR_BURST = 6;
    private static final int TILE_METEOR     = 7;
    private static final int TILE_MW_DUST_A  = 8;
    private static final int TILE_MW_DUST_B  = 9;
    private static final int TILE_AURORA_A   = 10;
    private static final int TILE_AURORA_B   = 11;
    private static final int TILE_SUN_CORONA = 12;
    private static final int TILE_MOON_HALO  = 13;
    private static final int TILE_NEB_CORE   = 14;
    private static final int TILE_PLANET_0   = 16; // Ringed Gas Giant
    private static final int TILE_PLANET_1   = 17; // Cobalt Ocean World
    private static final int TILE_PLANET_2   = 18; // Cratered Crimson Mars
    private static final int TILE_PLANET_3   = 19; // Volcanic Magma Moon
    private static final int TILE_PLANET_4   = 20; // Amethyst Nebula Giant

    private static RenderPipeline SKY_TRANSLUCENT = null;
    private static RenderPipeline SKY_ADDITIVE = null;
    private static TextureResources atlasRes = null, customImgRes = null;
    private static String loadedImgName = "";
    private static GpuSampler linearSampler = null;
    private static boolean initFailed = false, gpuErrorLogged = false;

    private static final class StarPoint {
        final float x, y, z, rx, ry, rz, ux, uy, uz, size, phase;
        final int tile, color;
        final boolean heroFlare;
        StarPoint(float x, float y, float z, float size, float phase, int tile, int color, boolean heroFlare) {
            this.x = x; this.y = y; this.z = z; this.size = size; this.phase = phase; this.tile = tile; this.color = color; this.heroFlare = heroFlare;
            float inv = 1.0F / Math.max(0.001F, (float) Math.sqrt(x * x + y * y + z * z));
            float fx = -x * inv, fy = -y * inv, fz = -z * inv;
            float upX = Math.abs(fy) > 0.95F ? 1.0F : 0.0F, upY = Math.abs(fy) > 0.95F ? 0.0F : 1.0F, upZ = 0.0F;
            float crX = fy * upZ - fz * upY, crY = fz * upX - fx * upZ, crZ = fx * upY - fy * upX;
            float cInv = 1.0F / Math.max(0.001F, (float) Math.sqrt(crX * crX + crY * crY + crZ * crZ));
            this.rx = crX * cInv; this.ry = crY * cInv; this.rz = crZ * cInv;
            this.ux = this.ry * fz - this.rz * fy; this.uy = this.rz * fx - this.rx * fz; this.uz = this.rx * fy - this.ry * fx;
        }
    }

    private static StarPoint[] starField = new StarPoint[0];
    private static double cachedDensity = -1.0, cachedGalaxyTilt = -999.0;
    private static String cachedShape = "", cachedColorMode = "", cachedStarCol = "";
    private static final StarPoint[] GALAXY_BAND = new StarPoint[48];
    private static final StarPoint[] GALAXY_STARS = new StarPoint[650];
    private static final StarPoint[] PLANETS = new StarPoint[3];

    private static final class Meteor {
        float x, y, z, dx, dy, dz, life, maxLife;
    }
    private static final List<Meteor> METEORS = new ArrayList<Meteor>();
    private static final Random RNG = new Random(260209L);
    private static long lastMeteorMs = 0L;

    private static volatile int curZenithRgb = 0xFF3B82F6, curHorizonRgb = 0xFF93C5FD;
    private static volatile float curHorizonBlend = 0.0F;
    private static volatile float rawNightFactor = 0.0F;
    private static volatile boolean curIsEnd = false;

    private SkyboxEngine() {}

    public static void spawnManualMeteor() {
        Meteor m = new Meteor();
        double a = RNG.nextDouble() * Math.PI * 2.0, el = 0.32 + RNG.nextDouble() * 0.50;
        m.x = (float) (Math.cos(a) * Math.cos(el) * 88.0);
        m.y = (float) (Math.sin(el) * 88.0);
        m.z = (float) (Math.sin(a) * Math.cos(el) * 88.0);
        m.dx = (float) ((RNG.nextDouble() - 0.5) * 62.0);
        m.dy = -16.0F - RNG.nextFloat() * 14.0F;
        m.dz = (float) ((RNG.nextDouble() - 0.5) * 62.0);
        m.maxLife = 0.90F + RNG.nextFloat() * 0.45F;
        synchronized (METEORS) {
            if (METEORS.size() > 6) METEORS.remove(0);
            METEORS.add(m);
        }
    }

    public static Path getSkyboxesDir() {
        Path p = FabricLoader.getInstance().getConfigDir().resolve("aetheria").resolve("skyboxes");
        try { Files.createDirectories(p); } catch (Throwable ignored) {}
        return p;
    }

    public static String[] listAvailableImages() {
        Path dir = getSkyboxesDir();
        File[] files = dir.toFile().listFiles((d, name) -> name.toLowerCase().endsWith(".png"));
        if (files == null || files.length == 0) return new String[0];
        String[] out = new String[files.length];
        for (int i = 0; i < files.length; i++) out[i] = files[i].getName();
        Arrays.sort(out);
        return out;
    }

    public static void openSkyboxesFolder() {
        try {
            String p = getSkyboxesDir().toAbsolutePath().toString();
            String os = System.getProperty("os.name", "").toLowerCase();
            if (os.contains("win")) new ProcessBuilder("explorer", p).start();
            else if (os.contains("mac")) new ProcessBuilder("open", p).start();
            else new ProcessBuilder("xdg-open", p).start();
        } catch (Throwable ignored) {}
    }

    public static void preload(Minecraft mc) {
        if (mc == null) return;
        ensureAtlasAndPipelines(mc);
        ClientConfig cfg = ClientConfig.get();
        if (cfg.getBool("sky_img_enabled", false)) {
            ensureCustomImage(mc, cfg.getString("sky_img_file", ""));
        }
    }

    private static RenderPipeline buildSkyPipeline(String name, BlendFunction blend) {
        return RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("aetheria", "pipeline/" + name))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexShader(Identifier.withDefaultNamespace("core/position_tex_color"))
            .withFragmentShader(Identifier.withDefaultNamespace("core/position_tex_color"))
            .withColorTargetState(new ColorTargetState(blend))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false)
            .build();
    }

    private static synchronized void ensureAtlasAndPipelines(Minecraft mc) {
        if (initFailed || mc == null) return;
        try {
            if (SKY_TRANSLUCENT == null) SKY_TRANSLUCENT = buildSkyPipeline("sky_translucent", BlendFunction.TRANSLUCENT);
            if (SKY_ADDITIVE == null) SKY_ADDITIVE = buildSkyPipeline("sky_additive", BlendFunction.LIGHTNING);
            if (linearSampler == null) linearSampler = AetheriaTextures.sampler(true);
            if (atlasRes != null) return;

            BufferedImage bi = new BufferedImage(ATLAS_W, ATLAS_H, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = bi.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

            // Tile 0: Solid White
            g.setColor(Color.WHITE); g.fillRect(0, 0, CELL, CELL);
            // Tile 1: Smooth Horizon Glow Band
            for (int y = 0; y < CELL; y++) {
                float ny = y / (float) (CELL - 1);
                float a = (float) Math.pow(Math.sin(ny * Math.PI), 1.35) * (1.0F - ny * 0.35F);
                int col = (Math.max(0, Math.min(255, Math.round(a * 255.0F))) << 24) | 0x00FFFFFF;
                for (int x = 0; x < CELL; x++) bi.setRGB(CELL + x, y, col);
            }
            // Tiles 2..6: Sharp High-Res Stars (256x256)
            drawRadialGlow(bi, 2 * CELL, 0, CELL, 3.2); g.setColor(Color.WHITE); g.fillRect(2 * CELL + 94, 94, 68, 68);
            drawRadialGlow(bi, 3 * CELL, 0, CELL, 2.9); drawDiamond(g, 3 * CELL, 0);
            drawRadialGlow(bi, 4 * CELL, 0, CELL, 3.0); drawSparkle(g, 4 * CELL, 0);
            drawAiryStar(bi, 5 * CELL, 0);
            drawRadialGlow(bi, 6 * CELL, 0, CELL, 2.6); drawStarburst(g, 6 * CELL, 0);
            // Tile 7: Tapered Directional Meteor Streak (Left tail -> Right bright head)
            drawMeteorStreak(bi, 7 * CELL, 0);

            // Tiles 8 & 9: Proper Milky Way Dust-Lane Nebula Cloud Textures
            drawMilkyWayTile(bi, 0 * CELL, 1 * CELL, 101);
            drawMilkyWayTile(bi, 1 * CELL, 1 * CELL, 307);
            // Tiles 10 & 11: Vertical Ray-Striated Aurora Curtain Ribbons
            drawAuroraCurtain(bi, 2 * CELL, 1 * CELL, 0.0);
            drawAuroraCurtain(bi, 3 * CELL, 1 * CELL, 1.9);
            // Tiles 12 & 13: Dedicated Sun Corona & Moon Halo
            drawSunCorona(bi, 4 * CELL, 1 * CELL);
            drawMoonAureole(bi, 5 * CELL, 1 * CELL);
            // Tile 14: Milky Way Galactic Core Bulge
            drawRadialGlow(bi, 6 * CELL, 1 * CELL, CELL, 1.65);

            // Tiles 16..20: 5 High-Resolution 256x256 Planets (Row 2)
            drawPlanetTile(bi, 0 * CELL, 2 * CELL, 0); // Ringed Gas Giant
            drawPlanetTile(bi, 1 * CELL, 2 * CELL, 1); // Cobalt Ocean Exoplanet
            drawPlanetTile(bi, 2 * CELL, 2 * CELL, 2); // Crimson Cratered World
            drawPlanetTile(bi, 3 * CELL, 2 * CELL, 3); // Volcanic Magma Moon
            drawPlanetTile(bi, 4 * CELL, 2 * CELL, 4); // Amethyst Nebula Giant

            g.dispose();

            NativeImage ni = new NativeImage(NativeImage.Format.RGBA, ATLAS_W, ATLAS_H, false);
            for (int y = 0; y < ATLAS_H; y++) for (int x = 0; x < ATLAS_W; x++) ni.setPixel(x, y, bi.getRGB(x, y));
            try (ni) { atlasRes = AetheriaTextures.replace(mc, ATLAS_ID, "aetheria_skybox_atlas_2048_hd", ni, true, atlasRes); }
        } catch (Throwable t) {
            initFailed = true;
            System.err.println("[Aetheria SkyboxEngine] Init error: " + t);
            t.printStackTrace();
        }
    }

    private static void drawRadialGlow(BufferedImage bi, int ox, int oy, int sz, double falloff) {
        double c = sz * 0.5;
        for (int y = 0; y < sz; y++) {
            for (int x = 0; x < sz; x++) {
                double d = Math.hypot(x + 0.5 - c, y + 0.5 - c) / c;
                if (d >= 1.0) continue;
                double a = Math.pow(1.0 - d, falloff);
                bi.setRGB(ox + x, oy + y, (Math.round((float) (a * 255.0)) << 24) | 0x00FFFFFF);
            }
        }
    }

    private static void drawAiryStar(BufferedImage bi, int ox, int oy) {
        double c = CELL * 0.5;
        for (int y = 0; y < CELL; y++) {
            for (int x = 0; x < CELL; x++) {
                double d = Math.hypot(x + 0.5 - c, y + 0.5 - c) / c;
                if (d >= 1.0) continue;
                double core = Math.exp(-d * d * 24.0);
                double halo = Math.pow(1.0 - d, 3.0) * 0.42;
                double ring = Math.exp(-Math.pow((d - 0.45) * 14.0, 2.0)) * 0.14;
                double a = Math.min(1.0, core + halo + ring);
                bi.setRGB(ox + x, oy + y, (Math.round((float) (a * 255.0)) << 24) | 0x00FFFFFF);
            }
        }
    }

    private static void drawDiamond(Graphics2D g, int ox, int oy) {
        Path2D p = new Path2D.Double();
        p.moveTo(ox + 128, oy + 28); p.lineTo(ox + 228, oy + 128); p.lineTo(ox + 128, oy + 228); p.lineTo(ox + 28, oy + 128); p.closePath();
        g.setColor(new Color(255, 255, 255, 210)); g.fill(p);
        Path2D p2 = new Path2D.Double();
        p2.moveTo(ox + 128, oy + 60); p2.lineTo(ox + 196, oy + 128); p2.lineTo(ox + 128, oy + 196); p2.lineTo(ox + 60, oy + 128); p2.closePath();
        g.setColor(Color.WHITE); g.fill(p2);
    }

    private static void drawSparkle(Graphics2D g, int ox, int oy) {
        g.setColor(new Color(255, 255, 255, 225));
        g.fillRoundRect(ox + 120, oy + 18, 16, 220, 12, 12);
        g.fillRoundRect(ox + 18, oy + 120, 220, 16, 12, 12);
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(ox + 92, oy + 92, 72, 72));
    }

    private static void drawStarburst(Graphics2D g, int ox, int oy) {
        Path2D p = new Path2D.Double();
        p.moveTo(ox + 128, oy + 10);
        p.quadTo(ox + 140, oy + 116, ox + 246, oy + 128);
        p.quadTo(ox + 140, oy + 140, ox + 128, oy + 246);
        p.quadTo(ox + 116, oy + 140, ox + 10, oy + 128);
        p.quadTo(ox + 116, oy + 116, ox + 128, oy + 10);
        p.closePath();
        g.setColor(Color.WHITE); g.fill(p);
    }

    private static void drawMeteorStreak(BufferedImage bi, int ox, int oy) {
        for (int y = 0; y < CELL; y++) {
            double dy = Math.abs((y + 0.5 - CELL * 0.5) / (CELL * 0.5));
            for (int x = 0; x < CELL; x++) {
                double u = x / (double) (CELL - 1); // 0=tail, 1=head
                double width = 0.08 + u * 0.24;
                double vFall = Math.exp(-Math.pow(dy / width, 2.0));
                double head = Math.exp(-Math.pow((u - 0.90) * 14.0, 2.0) - dy * dy * 28.0);
                double tail = Math.pow(u, 1.8) * vFall;
                double a = Math.min(1.0, tail * 0.85 + head);
                int r = 255, g = Math.min(255, (int) (210 + 45 * u)), b = Math.min(255, (int) (140 + 115 * head));
                bi.setRGB(ox + x, oy + y, (Math.round((float) (a * 255.0)) << 24) | (r << 16) | (g << 8) | b);
            }
        }
    }

    private static void drawMilkyWayTile(BufferedImage bi, int ox, int oy, int seed) {
        for (int y = 0; y < CELL; y++) {
            double v = (y + 0.5) / CELL - 0.5;
            double latEnv = Math.exp(-v * v * 14.0);
            for (int x = 0; x < CELL; x++) {
                double u = (x + 0.5) / CELL - 0.5;
                double edgeEnv = Math.exp(-u * u * 5.5) * latEnv;
                double f1 = fbm2(u * 5.5 + seed, v * 6.5 - seed * 0.3, seed);
                double f2 = fbm2(u * 12.0 - seed * 0.7, v * 14.0 + seed * 0.5, seed + 17);
                double dustRift = 1.0 - 0.72 * Math.exp(-Math.pow((v - (f1 - 0.5) * 0.18) * 14.0, 2.0));
                double a = Math.max(0.0, Math.min(1.0, edgeEnv * (0.45 * f1 + 0.55 * f2) * 1.45 * dustRift));
                bi.setRGB(ox + x, oy + y, (Math.round((float) (a * 255.0)) << 24) | 0x00FFFFFF);
            }
        }
    }

    private static void drawAuroraCurtain(BufferedImage bi, int ox, int oy, double phase) {
        for (int y = 0; y < CELL; y++) {
            double ny = 1.0 - (y / (double) (CELL - 1)); // 0=bottom edge, 1=top fade
            double vertEnv = Math.min(1.0, ny / 0.12) * Math.pow(1.0 - ny, 1.85);
            for (int x = 0; x < CELL; x++) {
                double nx = x / (double) (CELL - 1);
                double horizEnv = Math.pow(Math.sin(nx * Math.PI), 0.75);
                double rays = 0.50 + 0.50 * Math.sin(nx * 28.0 + phase + fbm2(nx * 7.0, ny * 2.0, 77) * 4.5);
                double fine = 0.65 + 0.35 * Math.cos(nx * 64.0 - phase * 1.3);
                double a = Math.max(0.0, Math.min(1.0, vertEnv * horizEnv * (0.38 + 0.62 * rays * fine)));
                bi.setRGB(ox + x, oy + y, (Math.round((float) (a * 255.0)) << 24) | 0x00FFFFFF);
            }
        }
    }

    private static void drawSunCorona(BufferedImage bi, int ox, int oy) {
        double c = CELL * 0.5;
        for (int y = 0; y < CELL; y++) {
            for (int x = 0; x < CELL; x++) {
                double dx = (x + 0.5 - c) / c, dy = (y + 0.5 - c) / c;
                double d = Math.hypot(dx, dy);
                if (d >= 1.0) continue;
                double ang = Math.atan2(dy, dx);
                double rays = 0.68 + 0.32 * Math.pow(Math.abs(Math.cos(ang * 4.0)), 3.0);
                double bloom = Math.pow(1.0 - d, 2.1) * rays;
                double ring = Math.exp(-Math.pow((d - 0.36) * 12.0, 2.0)) * 0.25;
                double a = Math.min(1.0, bloom + ring);
                bi.setRGB(ox + x, oy + y, (Math.round((float) (a * 255.0)) << 24) | 0x00FFFFFF);
            }
        }
    }

    private static void drawMoonAureole(BufferedImage bi, int ox, int oy) {
        double c = CELL * 0.5;
        for (int y = 0; y < CELL; y++) {
            for (int x = 0; x < CELL; x++) {
                double d = Math.hypot(x + 0.5 - c, y + 0.5 - c) / c;
                if (d >= 1.0) continue;
                double inner = Math.pow(1.0 - d, 2.6) * 0.78;
                double aureole = Math.exp(-Math.pow((d - 0.54) * 9.5, 2.0)) * 0.26;
                double a = Math.min(1.0, inner + aureole);
                bi.setRGB(ox + x, oy + y, (Math.round((float) (a * 255.0)) << 24) | 0x00FFFFFF);
            }
        }
    }

    private static void drawPlanetTile(BufferedImage bi, int ox, int oy, int kind) {
        double c = CELL * 0.5;
        double planetR = (kind == 0 || kind == 4) ? 0.42 : 0.72;
        double lx = 0.62, ly = -0.45, lz = 0.64;
        double lInv = 1.0 / Math.sqrt(lx * lx + ly * ly + lz * lz);
        lx *= lInv; ly *= lInv; lz *= lInv;

        for (int y = 0; y < CELL; y++) {
            double ny = (y + 0.5 - c) / c;
            for (int x = 0; x < CELL; x++) {
                double nx = (x + 0.5 - c) / c;
                double d = Math.hypot(nx, ny);
                int outCol = 0;

                if (d <= planetR) {
                    double px = nx / planetR, py = ny / planetR;
                    double pz = Math.sqrt(Math.max(0.0, 1.0 - px * px - py * py));
                    double diff = Math.max(0.04, px * lx + py * ly + pz * lz);
                    double rim = Math.pow(1.0 - pz, 2.6);
                    double edgeAa = Math.min(1.0, (planetR - d) * c * 0.6);

                    double r = 180, g = 180, b = 180;
                    if (kind == 0) {
                        double band = Math.sin(py * 16.0 + fbm2(px * 4.0, py * 6.0, 11) * 2.2) * 0.5 + 0.5;
                        r = 188 + band * 56; g = 152 + band * 52; b = 104 + band * 38;
                    } else if (kind == 1) {
                        double swirl = fbm2(px * 5.0, py * 7.0, 29);
                        r = 34 + swirl * 62; g = 128 + swirl * 88; b = 212 + swirl * 43;
                    } else if (kind == 2) {
                        double cr = fbm2(px * 6.5, py * 6.5, 43);
                        boolean iceCap = Math.abs(py) > 0.78 + cr * 0.1;
                        r = iceCap ? 235 : (152 + cr * 78); g = iceCap ? 242 : (64 + cr * 48); b = iceCap ? 252 : (42 + cr * 32);
                    } else if (kind == 3) {
                        double cr = fbm2(px * 7.5, py * 7.5, 61);
                        boolean magma = cr > 0.63 && diff < 0.35;
                        r = magma ? 255 : (52 + cr * 44); g = magma ? 115 : (44 + cr * 36); b = magma ? 24 : (50 + cr * 40);
                        if (magma) diff = 1.0;
                    } else {
                        double sw = fbm2(px * 4.8 + py * 2.0, py * 6.0, 89);
                        r = 124 + sw * 92; g = 52 + sw * 66; b = 205 + sw * 50;
                    }

                    double shade = Math.pow(diff, 0.75) * 0.96 + rim * 0.28 * Math.max(0.15, diff + 0.25);
                    outCol = packArgb(edgeAa, r * shade, g * shade, b * shade);
                }

                // Tilted Planetary Ring for kind 0 & 4
                if (kind == 0 || kind == 4) {
                    double cosR = Math.cos(0.38), sinR = Math.sin(0.38);
                    double rx = nx * cosR + ny * sinR;
                    double ry = (-nx * sinR + ny * cosR) * 3.1;
                    double rd = Math.hypot(rx, ry);
                    boolean inFront = (-nx * sinR + ny * cosR) > 0.0;
                    if (rd > 0.52 && rd < 0.96 && (d > planetR || inFront)) {
                        double ringStripes = 0.55 + 0.45 * Math.sin(rd * 58.0);
                        double ringFade = Math.sin(((rd - 0.52) / 0.44) * Math.PI);
                        double ra = Math.min(0.88, ringFade * ringStripes * 0.85);
                        int rCol = kind == 0
                            ? packArgb(ra, 224 * ringStripes, 196 * ringStripes, 148 * ringStripes)
                            : packArgb(ra, 192 * ringStripes, 132 * ringStripes, 252 * ringStripes);
                        outCol = (outCol == 0) ? rCol : ClientState.lerpColor(outCol, rCol, (float) ra);
                    }
                }
                if (outCol != 0) bi.setRGB(ox + x, oy + y, outCol);
            }
        }
    }

    private static GpuTextureView ensureCustomImage(Minecraft mc, String fileName) {
        if (fileName == null || fileName.isEmpty()) return null;
        if (customImgRes != null && fileName.equals(loadedImgName)) return customImgRes.textureView();
        loadedImgName = fileName;
        Path p = getSkyboxesDir().resolve(fileName);
        if (!Files.exists(p)) return null;
        try (InputStream is = Files.newInputStream(p); NativeImage ni = NativeImage.read(is)) {
            customImgRes = AetheriaTextures.replace(mc, IMG_TEX_ID, "aetheria_sky_png", ni, true, customImgRes);
            return customImgRes != null ? customImgRes.textureView() : null;
        } catch (Throwable ignored) { return null; }
    }

    public static void onExtractSkyState(ClientLevel level, SkyRenderState state) {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false) || level == null || state == null) {
            curHorizonBlend = 0.0F; curIsEnd = false; rawNightFactor = 0.0F;
            return;
        }

        String dim = level.dimension().identifier().toString();
        curIsEnd = "minecraft:the_end".equals(dim);
        if (curIsEnd) {
            rawNightFactor = 1.0F;
            if (cfg.getBool("sky_end_custom", false)) {
                int ec = ClientState.parseHexColor(cfg.getString("sky_end_tint", "#3b0764"), 0xFF3B0764);
                curZenithRgb = ec; curHorizonRgb = ec; curHorizonBlend = 0.85F;
                state.skyColor = argbToVec3f(ec);
            } else curHorizonBlend = 0.0F;
            return;
        }
        if (!"minecraft:overworld".equals(dim)) { curHorizonBlend = 0.0F; rawNightFactor = 0.0F; return; }

        long tod = level.getOverworldClockTime() % 24000L;
        String tm = cfg.getString("vis_time_mode", "vanilla");
        if ("day".equalsIgnoreCase(tm)) tod = 1000L;
        else if ("noon".equalsIgnoreCase(tm)) tod = 6000L;
        else if ("sunset".equalsIgnoreCase(tm)) tod = 12800L;
        else if ("night".equalsIgnoreCase(tm)) tod = 15000L;
        else if ("midnight".equalsIgnoreCase(tm)) tod = 18000L;

        double fadeCurve = Math.max(0.25, Math.min(2.5, cfg.getDouble("sky_fade_curve", 1.0)));
        double sunRad = ((tod / 24000.0) - 0.25) * Math.PI * 2.0;
        double elev = Math.cos(sunRad);
        double dayT = Math.pow(clamp01((elev + 0.15) / 0.55), fadeCurve);
        double sunsetW = Math.pow(Math.max(0.0, 1.0 - Math.abs(elev) / 0.38), fadeCurve);

        int dayZen = scaleRgb(ClientState.parseHexColor(cfg.getString("sky_day_zenith", "#2563eb"), 0xFF2563EB), cfg.getDouble("sky_day_brightness", 1.0));
        int dayHor = scaleRgb(ClientState.parseHexColor(cfg.getString("sky_day_horizon", "#93c5fd"), 0xFF93C5FD), cfg.getDouble("sky_day_brightness", 1.0));
        int nightZen = scaleRgb(ClientState.parseHexColor(cfg.getString("sky_night_zenith", "#050816"), 0xFF050816), cfg.getDouble("sky_night_brightness", 1.0));
        int nightHor = scaleRgb(ClientState.parseHexColor(cfg.getString("sky_night_horizon", "#172554"), 0xFF172554), cfg.getDouble("sky_night_brightness", 1.0));
        int sunSetCol = ClientState.parseHexColor(cfg.getString("sky_sunset_color", "#fb923c"), 0xFFFB923C);

        int zen = ClientState.lerpColor(nightZen, dayZen, (float) dayT);
        int hor = ClientState.lerpColor(nightHor, dayHor, (float) dayT);
        if (cfg.getBool("sky_sunset_show", true) && sunsetW > 0.01) {
            float ssMix = (float) Math.min(0.88, sunsetW * 0.58 * cfg.getDouble("sky_sunset_intensity", 1.15));
            hor = ClientState.lerpColor(hor, sunSetCol, ssMix);
            zen = ClientState.lerpColor(zen, sunSetCol, ssMix * 0.28F);
        }
        if (cfg.getBool("sky_chroma", false)) {
            int ch = ClientState.getChromaColor(cfg.getDouble("sky_chroma_speed", 0.8), 0.78, 45.0, 0.5, 0.5);
            zen = ClientState.lerpColor(zen, ch, 0.55F);
            hor = ClientState.lerpColor(hor, ClientState.brightenArgb(ch, 25), 0.65F);
        }
        if (state.rainBrightness > 0.01F) {
            float keep = (float) Math.max(0.0, Math.min(1.0, cfg.getDouble("sky_rain_dim_override", 0.5)));
            float rainScale = 1.0F - state.rainBrightness * 0.45F * (1.0F - keep);
            zen = scaleRgb(zen, rainScale); hor = scaleRgb(hor, rainScale);
        }

        curZenithRgb = zen; curHorizonRgb = hor;
        curHorizonBlend = (float) Math.max(0.0, Math.min(1.0, cfg.getDouble("sky_horizon_blend", 0.85)));
        state.skyColor = argbToVec3f(zen);

        if (!cfg.getBool("sky_sunset_show", true)) state.sunriseAndSunsetColor = new Vector4f(0.0F, 0.0F, 0.0F, 0.0F);
        else {
            float ssAlpha = state.sunriseAndSunsetColor != null ? state.sunriseAndSunsetColor.w() : 0.0F;
            float outA = Math.max(0.0F, Math.min(1.0F, ssAlpha * (float) cfg.getDouble("sky_sunset_intensity", 1.15)));
            state.sunriseAndSunsetColor = new Vector4f(((sunSetCol >> 16) & 0xFF) / 255.0F, ((sunSetCol >> 8) & 0xFF) / 255.0F, (sunSetCol & 0xFF) / 255.0F, outA);
        }

        float spd = (float) cfg.getDouble("sky_celestial_speed", 1.0);
        if (Math.abs(spd - 1.0F) > 0.01F) { state.sunAngle *= spd; state.moonAngle *= spd; }
        float starSpd = (float) cfg.getDouble("sky_star_spin_speed", 1.0);
        if (Math.abs(starSpd - 1.0F) > 0.01F) state.starAngle *= starSpd;

        String mp = cfg.getString("sky_moon_phase", "vanilla");
        if (!"vanilla".equalsIgnoreCase(mp)) {
            MoonPhase[] phases = MoonPhase.values();
            if ("full".equalsIgnoreCase(mp)) state.moonPhase = phases[0];
            else if ("waning".equalsIgnoreCase(mp)) state.moonPhase = phases[1];
            else if ("quarter".equalsIgnoreCase(mp)) state.moonPhase = phases[2];
            else if ("crescent".equalsIgnoreCase(mp)) state.moonPhase = phases[3];
            else if ("new".equalsIgnoreCase(mp)) state.moonPhase = phases[4];
        }

        rawNightFactor = Math.max((float) (1.0 - dayT), state.starBrightness);
        if (!cfg.getBool("sky_stars_show", true)) {
            state.starBrightness = (cfg.getBool("sky_galaxy_enabled", true) || cfg.getBool("sky_shooting_stars", true) || cfg.getBool("sky_planets_enabled", true)) && rawNightFactor > 0.05F ? 0.02F : 0.0F;
        } else {
            float sb = (float) (Math.max(state.starBrightness, (1.0 - dayT) * 0.95) * cfg.getDouble("sky_star_brightness", 1.35));
            if (cfg.getBool("sky_day_stars", false)) sb = Math.max(sb, (float) cfg.getDouble("sky_day_star_alpha", 0.35));
            state.starBrightness = Math.max(0.0F, Math.min(2.0F, sb));
        }
        synchronized (METEORS) {
            if (!METEORS.isEmpty() && state.starBrightness < 0.04F) state.starBrightness = 0.04F;
        }
    }

    public static void applyFogColor(Vector4f fog) {
        if (fog == null || curHorizonBlend <= 0.01F) return;
        float hr = ((curHorizonRgb >> 16) & 0xFF) / 255.0F;
        float hg = ((curHorizonRgb >> 8) & 0xFF) / 255.0F;
        float hb = (curHorizonRgb & 0xFF) / 255.0F;
        fog.x += (hr - fog.x) * curHorizonBlend;
        fog.y += (hg - fog.y) * curHorizonBlend;
        fog.z += (hb - fog.z) * curHorizonBlend;
    }

    public static Vector3fc currentZenithVec3fc() { return argbToVec3f(curZenithRgb); }
    private static Vector3f argbToVec3f(int argb) { return new Vector3f(((argb >> 16) & 0xFF) / 255.0F, ((argb >> 8) & 0xFF) / 255.0F, (argb & 0xFF) / 255.0F); }

    public static boolean shouldOverrideVanillaStars() {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return false;
        if (!cfg.getBool("sky_stars_show", true)) return true;
        return !"vanilla".equalsIgnoreCase(cfg.getString("sky_star_shape", "diamond"))
            || cfg.getBool("sky_galaxy_enabled", true)
            || cfg.getBool("sky_planets_enabled", true)
            || cfg.getBool("sky_shooting_stars", true)
            || cfg.getBool("sky_day_stars", false)
            || !METEORS.isEmpty();
    }

    private static void ensureStarField(ClientConfig cfg) {
        double dens = Math.max(0.2, Math.min(4.0, cfg.getDouble("sky_star_density", 1.6)));
        String shape = cfg.getString("sky_star_shape", "diamond").toLowerCase();
        String colMode = cfg.getString("sky_star_color_mode", "realistic").toLowerCase();
        String customHex = cfg.getString("sky_star_color", "#e0f2fe");
        if (starField.length > 0 && Math.abs(dens - cachedDensity) < 0.01 && shape.equals(cachedShape) && colMode.equals(cachedColorMode) && customHex.equals(cachedStarCol)) {
            return;
        }
        cachedDensity = dens; cachedShape = shape; cachedColorMode = colMode; cachedStarCol = customHex;
        int count = Math.max(220, Math.min(5200, (int) Math.round(1450 * dens)));
        starField = new StarPoint[count];
        Random rng = new Random(133742L);
        int customRgb = ClientState.parseHexColor(customHex, 0xFFE0F2FE);
        int fixedTile = tileForShape(shape);
        for (int i = 0; i < count; i++) {
            double rx = rng.nextDouble() * 2.0 - 1.0, ry = rng.nextDouble() * 2.0 - 1.0, rz = rng.nextDouble() * 2.0 - 1.0;
            double len = Math.sqrt(rx * rx + ry * ry + rz * rz);
            if (len < 0.01 || len > 1.0) { i--; continue; }
            double inv = 95.0 / len;
            boolean hero = (i % 18 == 0);
            float mag = (float) Math.pow(rng.nextDouble(), 2.2); // Astronomical power-law magnitude
            float sz = hero ? (0.70F + mag * 0.55F) : (0.24F + mag * 0.52F);
            float ph = rng.nextFloat() * 6.283F;
            int tile = fixedTile >= 0 ? (hero && fixedTile != TILE_STAR_CROSS ? TILE_STAR_BURST : fixedTile) : (2 + rng.nextInt(5));
            int col = 0xFFFFFFFF;
            if ("custom".equals(colMode)) col = customRgb;
            else if ("realistic".equals(colMode)) {
                double rPick = rng.nextDouble();
                col = rPick < 0.24 ? 0xFF7DD3FC : (rPick < 0.44 ? 0xFFFDE047 : (rPick < 0.58 ? 0xFFFDBA74 : (rPick < 0.68 ? 0xFFE9D5FF : 0xFFFFFFFF)));
            }
            starField[i] = new StarPoint((float) (rx * inv), (float) (ry * inv), (float) (rz * inv), sz, ph, tile, col, hero);
        }
    }

    private static void ensureGalaxyAndPlanets(ClientConfig cfg) {
        double tiltDeg = cfg.getDouble("sky_galaxy_tilt", 38.0);
        if (GALAXY_BAND[0] != null && Math.abs(tiltDeg - cachedGalaxyTilt) < 0.05) return;
        cachedGalaxyTilt = tiltDeg;
        double tilt = Math.toRadians(tiltDeg);
        float cosT = (float) Math.cos(tilt), sinT = (float) Math.sin(tilt);
        Random rng = new Random(90125L);
        for (int i = 0; i < GALAXY_BAND.length; i++) {
            double ang = (i / (double) GALAXY_BAND.length) * Math.PI * 2.0;
            float lx = (float) Math.cos(ang) * 96.0F, lz = (float) Math.sin(ang) * 96.0F;
            float bulge = (float) Math.exp(-Math.pow((ang - 1.2) * 1.4, 2.0));
            GALAXY_BAND[i] = new StarPoint(lx, lz * sinT, lz * cosT, 18.0F + bulge * 8.0F, (float) Math.max(0.0, Math.min(1.0, 0.35 + bulge * 0.65)), (i % 2 == 0) ? TILE_MW_DUST_A : TILE_MW_DUST_B, 0xFFFFFFFF, bulge > 0.55F);
        }
        for (int i = 0; i < GALAXY_STARS.length; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0;
            double spread = (rng.nextGaussian() * 0.14);
            double lx = Math.cos(ang) * 94.5;
            double ly = spread * 94.5;
            double lz = Math.sin(ang) * 94.5;
            double ry = ly * cosT + lz * sinT;
            double rz = -ly * sinT + lz * cosT;
            double len = Math.sqrt(lx * lx + ry * ry + rz * rz);
            double inv = 94.5 / Math.max(0.1, len);
            int col = rng.nextDouble() < 0.3 ? 0xFFE0F2FE : (rng.nextDouble() < 0.5 ? 0xFFFDE68A : 0xFFE9D5FF);
            GALAXY_STARS[i] = new StarPoint((float) (lx * inv), (float) (ry * inv), (float) (rz * inv), 0.22F + rng.nextFloat() * 0.25F, rng.nextFloat() * 6.28F, TILE_STAR_AIRY, col, false);
        }
        // 3 Dramatic Sky Planets positioned cleanly across the dome
        PLANETS[0] = makeSpherePoint(42.0, 34.0, 91.0F, 9.5F, TILE_PLANET_0);  // Ringed Gas Giant
        PLANETS[1] = makeSpherePoint(210.0, 26.0, 91.0F, 6.4F, TILE_PLANET_1); // Cobalt Ocean World
        PLANETS[2] = makeSpherePoint(312.0, 44.0, 91.0F, 5.2F, TILE_PLANET_2); // Crimson Cratered / Magma World
    }

    private static StarPoint makeSpherePoint(double azDeg, double elDeg, float radius, float size, int tile) {
        double az = Math.toRadians(azDeg), el = Math.toRadians(elDeg);
        float x = (float) (Math.cos(az) * Math.cos(el) * radius);
        float y = (float) (Math.sin(el) * radius);
        float z = (float) (Math.sin(az) * Math.cos(el) * radius);
        return new StarPoint(x, y, z, size, 0.0F, tile, 0xFFFFFFFF, false);
    }

    private static int tileForShape(String shape) {
        if ("square".equals(shape)) return TILE_STAR_SQ;
        if ("diamond".equals(shape)) return TILE_STAR_DIA;
        if ("cross".equals(shape)) return TILE_STAR_CROSS;
        if ("circle".equals(shape)) return TILE_STAR_AIRY;
        if ("starburst".equals(shape)) return TILE_STAR_BURST;
        return -1;
    }

    private static float u0(int tile) { return (tile % COLS) / (float) COLS; }
    private static float u1(int tile) { return ((tile % COLS) + 1) / (float) COLS; }
    private static float v0(int tile) { return (tile / COLS) / (float) ROWS; }
    private static float v1(int tile) { return ((tile / COLS) + 1) / (float) ROWS; }

    public static void renderHorizonLayers(RenderPass pass, boolean isEnd) { renderHorizonLayers(pass, null, isEnd); }
    public static void renderHorizonLayers(RenderPass pass, PoseStack poseStack, boolean isEnd) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        if (pass == null || initFailed || atlasRes == null || SKY_TRANSLUCENT == null) return;

        Matrix4f worldCamMat = new Matrix4f(RenderSystem.getModelViewMatrixCopy());
        if (poseStack != null) worldCamMat.mul(poseStack.last().pose());

        if (cfg.getBool("sky_img_enabled", false)) {
            GpuTextureView imgView = customImgRes != null && cfg.getString("sky_img_file", "").equals(loadedImgName) ? customImgRes.textureView() : null;
            if (imgView != null) {
                Matrix4f imgMat = new Matrix4f(worldCamMat);
                float rotDeg = (float) ((System.currentTimeMillis() / 1000.0) * cfg.getDouble("sky_img_speed", 0.25) * 4.0);
                imgMat.rotateY((float) Math.toRadians(rotDeg));
                imgMat.rotateX((float) Math.toRadians(cfg.getDouble("sky_img_tilt", 0.0)));
                int tint = ClientState.scaleAlpha(ClientState.parseHexColor(cfg.getString("sky_img_tint", "#ffffff"), 0xFFFFFFFF), cfg.getDouble("sky_img_alpha", 0.85));
                try (ByteBufferBuilder imgAlloc = new ByteBufferBuilder(16384)) {
                    BufferBuilder bb = new BufferBuilder(imgAlloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    int segs = 24;
                    float r = 98.0F, h = 76.0F;
                    for (int s = 0; s < segs; s++) {
                        float su0 = s / (float) segs, su1 = (s + 1) / (float) segs;
                        double a0 = su0 * Math.PI * 2.0, a1 = su1 * Math.PI * 2.0;
                        float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r;
                        float x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
                        addSkyQuadDouble(bb, x0, -h, z0, x1, -h, z1, x1, h, z1, x0, h, z0, su0, 1.0F, su1, 0.0F, tint);
                    }
                    drawMesh(pass, imgMat, bb.build(), imgView, SKY_TRANSLUCENT);
                }
            }
        }

        try (ByteBufferBuilder alloc = new ByteBufferBuilder(128 * 1024)) {
            BufferBuilder bb = new BufferBuilder(alloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            boolean any = false;
            double nowSec = System.currentTimeMillis() / 1000.0;

            if (!isEnd) {
                int zCol = 0xFF000000 | (curZenithRgb & 0x00FFFFFF);
                float r = 99.0F;
                int segs = 20;
                for (int s = 0; s < segs; s++) {
                    double a0 = (s / (double) segs) * Math.PI * 2.0, a1 = ((s + 1) / (double) segs) * Math.PI * 2.0;
                    addSkyQuadDouble(bb,
                        (float) Math.cos(a0) * r, -18.0F, (float) Math.sin(a0) * r,
                        (float) Math.cos(a1) * r, -18.0F, (float) Math.sin(a1) * r,
                        (float) Math.cos(a1) * r, 96.0F, (float) Math.sin(a1) * r,
                        (float) Math.cos(a0) * r, 96.0F, (float) Math.sin(a0) * r,
                        u0(TILE_WHITE), v0(TILE_WHITE), u1(TILE_WHITE), v1(TILE_WHITE), zCol);
                }
                addSkyQuadDouble(bb, -r, 96.0F, -r, r, 96.0F, -r, r, 96.0F, r, -r, 96.0F, r,
                    u0(TILE_WHITE), v0(TILE_WHITE), u1(TILE_WHITE), v1(TILE_WHITE), zCol);
                any = true;
            } else if (cfg.getBool("sky_end_custom", false)) {
                int eTint = ClientState.scaleAlpha(ClientState.parseHexColor(cfg.getString("sky_end_tint", "#3b0764"), 0xFF3B0764), 0.80);
                float r = 98.0F;
                int segs = 20;
                for (int s = 0; s < segs; s++) {
                    double a0 = (s / (double) segs) * Math.PI * 2.0, a1 = ((s + 1) / (double) segs) * Math.PI * 2.0;
                    addSkyQuadDouble(bb,
                        (float) Math.cos(a0) * r, -90.0F, (float) Math.sin(a0) * r,
                        (float) Math.cos(a1) * r, -90.0F, (float) Math.sin(a1) * r,
                        (float) Math.cos(a1) * r, 90.0F, (float) Math.sin(a1) * r,
                        (float) Math.cos(a0) * r, 90.0F, (float) Math.sin(a0) * r,
                        u0(TILE_WHITE), v0(TILE_WHITE), u1(TILE_WHITE), v1(TILE_WHITE), eTint);
                }
                addSkyQuadDouble(bb, -r, 90.0F, -r, r, 90.0F, -r, r, 90.0F, r, -r, 90.0F, r,
                    u0(TILE_WHITE), v0(TILE_WHITE), u1(TILE_WHITE), v1(TILE_WHITE), eTint);
                any = true;
            }

            double gradStr = cfg.getDouble("sky_dome_grad", 0.75);
            if (gradStr > 0.04) {
                int hCol = ClientState.scaleAlpha(curHorizonRgb, gradStr * 0.90);
                int segs = 24;
                float r = 97.0F;
                for (int s = 0; s < segs; s++) {
                    double a0 = (s / (double) segs) * Math.PI * 2.0, a1 = ((s + 1) / (double) segs) * Math.PI * 2.0;
                    addSkyQuadDouble(bb,
                        (float) Math.cos(a0) * r, -16.0F, (float) Math.sin(a0) * r,
                        (float) Math.cos(a1) * r, -16.0F, (float) Math.sin(a1) * r,
                        (float) Math.cos(a1) * r, 60.0F, (float) Math.sin(a1) * r,
                        (float) Math.cos(a0) * r, 60.0F, (float) Math.sin(a0) * r,
                        u0(TILE_HORIZON), v1(TILE_HORIZON), u1(TILE_HORIZON), v0(TILE_HORIZON), hCol);
                }
                any = true;
            }

            if (any) drawMesh(pass, worldCamMat, bb.build(), atlasRes.textureView(), SKY_TRANSLUCENT);
        }

        // Render Ray-Striated Aurora Curtains in Additive Pass
        boolean showAurora = cfg.getBool("sky_aurora_enabled", false)
            && (isEnd || cfg.getBool("sky_aurora_always", false) || rawNightFactor > 0.05F);
        if (showAurora) {
            try (ByteBufferBuilder aurAlloc = new ByteBufferBuilder(32768)) {
                BufferBuilder bb = new BufferBuilder(aurAlloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                double nowSec = System.currentTimeMillis() / 1000.0;
                int aCol1 = ClientState.parseHexColor(cfg.getString("sky_aurora_col1", "#10b981"), 0xFF10B981);
                int aCol2 = ClientState.parseHexColor(cfg.getString("sky_aurora_col2", "#a855f7"), 0xFFA855F7);
                float nightMul = (isEnd || cfg.getBool("sky_aurora_always", false)) ? 1.0F : Math.min(1.0F, rawNightFactor * 1.4F);
                float aAlpha = (float) Math.min(1.0, cfg.getDouble("sky_aurora_alpha", 0.55) * 1.25 * nightMul);
                double aSpd = cfg.getDouble("sky_aurora_speed", 1.0);
                float aH = (float) (44.0 * cfg.getDouble("sky_aurora_height", 0.45));
                int segs = 36;
                for (int layer = 0; layer < 2; layer++) {
                    int tile = (layer == 0) ? TILE_AURORA_A : TILE_AURORA_B;
                    double baseAz = layer == 0 ? -2.4 : 0.7;
                    float baseR = layer == 0 ? 84.0F : 90.0F;
                    float baseY = layer == 0 ? 18.0F : 25.0F;
                    float layerAlpha = layer == 0 ? aAlpha : (aAlpha * 0.76F);
                    for (int s = 0; s < segs; s++) {
                        double f0 = s / (double) segs, f1 = (s + 1) / (double) segs;
                        double a0 = baseAz + f0 * 3.4, a1 = baseAz + f1 * 3.4;
                        float r0 = baseR + (float) Math.sin(f0 * 9.0 + nowSec * aSpd * 1.1 + layer) * 8.0F;
                        float r1 = baseR + (float) Math.sin(f1 * 9.0 + nowSec * aSpd * 1.1 + layer) * 8.0F;
                        float y0 = baseY + (float) Math.cos(f0 * 6.0 - nowSec * aSpd * 0.8) * 5.0F;
                        float y1 = baseY + (float) Math.cos(f1 * 6.0 - nowSec * aSpd * 0.8) * 5.0F;
                        float su0 = u0(tile) + (u1(tile) - u0(tile)) * (float) f0;
                        float su1 = u0(tile) + (u1(tile) - u0(tile)) * (float) f1;
                        int col = ClientState.scaleAlpha(ClientState.lerpColor(aCol1, aCol2, (float) (0.5 + 0.5 * Math.sin(f0 * 4.5 + nowSec * 0.4 + layer))), layerAlpha * (float) Math.sin(f0 * Math.PI));
                        addSkyQuadDouble(bb,
                            (float) Math.cos(a0) * r0, y0, (float) Math.sin(a0) * r0,
                            (float) Math.cos(a1) * r1, y1, (float) Math.sin(a1) * r1,
                            (float) Math.cos(a1) * r1, y1 + aH, (float) Math.sin(a1) * r1,
                            (float) Math.cos(a0) * r0, y0 + aH, (float) Math.sin(a0) * r0,
                            su0, v1(tile), su1, v0(tile), col);
                    }
                }
                drawMesh(pass, worldCamMat, bb.build(), atlasRes.textureView(), SKY_ADDITIVE);
            }
        }

        if (isEnd) renderCustomSkyLayers(pass, new PoseStack(), 1.0F);
    }

    public static void renderCelestialOverlay(RenderPass pass, PoseStack poseStack, boolean isSun, float rainBrightness) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        if (isSun && (!cfg.getBool("sky_sun_show", true) || (cfg.getBool("sky_img_enabled", false) && cfg.getBool("sky_img_hide_celestials", false)))) return;
        if (!isSun && (!cfg.getBool("sky_moon_show", true) || (cfg.getBool("sky_img_enabled", false) && cfg.getBool("sky_img_hide_celestials", false)))) return;

        double haloAmt = cfg.getDouble(isSun ? "sky_sun_halo" : "sky_moon_halo", isSun ? 0.55 : 0.45);
        if (haloAmt <= 0.02 || pass == null || initFailed || atlasRes == null || SKY_ADDITIVE == null) return;

        int col = ClientState.parseHexColor(cfg.getString(isSun ? "sky_sun_color" : "sky_moon_color", isSun ? "#fffbeb" : "#e2e8f0"), isSun ? 0xFFFFFBEB : 0xFFE2E8F0);
        float alpha = (float) Math.max(0.0, Math.min(1.0, haloAmt * (1.0F - rainBrightness * 0.65F)));
        int outerCol = ClientState.scaleAlpha(col, alpha * 0.78);
        int coreCol = ClientState.scaleAlpha(ClientState.lerpColor(col, 0xFFFFFFFF, 0.45F), alpha);
        float y = isSun ? 99.6F : -99.6F;
        float rOuter = isSun ? 66.0F : 46.0F, rCore = isSun ? 32.0F : 22.0F;
        int tile = isSun ? TILE_SUN_CORONA : TILE_MOON_HALO;

        Matrix4f mat = new Matrix4f(RenderSystem.getModelViewMatrixCopy()).mul(poseStack.last().pose());
        try (ByteBufferBuilder alloc = new ByteBufferBuilder(4096)) {
            BufferBuilder bb = new BufferBuilder(alloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            addSkyQuadDouble(bb, -rOuter, y, -rOuter, rOuter, y, -rOuter, rOuter, y, rOuter, -rOuter, y, rOuter, u0(tile), v0(tile), u1(tile), v1(tile), outerCol);
            addSkyQuadDouble(bb, -rCore, y, -rCore, rCore, y, -rCore, rCore, y, rCore, -rCore, y, rCore, u0(tile), v0(tile), u1(tile), v1(tile), coreCol);
            drawMesh(pass, mat, bb.build(), atlasRes.textureView(), SKY_ADDITIVE);
        }
    }

    public static void renderCustomSkyLayers(RenderPass pass, PoseStack poseStack, float starBrightness) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        if (pass == null || initFailed || atlasRes == null || SKY_ADDITIVE == null || SKY_TRANSLUCENT == null) return;

        float effStarBri = curIsEnd ? 1.0F : starBrightness;
        boolean dayStars = cfg.getBool("sky_day_stars", false);
        boolean showStars = cfg.getBool("sky_stars_show", true) && (curIsEnd || dayStars || rawNightFactor > 0.04F) && effStarBri > 0.01F;
        boolean showGalaxy = cfg.getBool("sky_galaxy_enabled", true) && (curIsEnd || rawNightFactor > 0.04F || dayStars) && effStarBri > 0.01F;
        boolean showPlanets = cfg.getBool("sky_planets_enabled", true) && (curIsEnd || rawNightFactor > 0.05F || dayStars);
        boolean showMeteors = cfg.getBool("sky_shooting_stars", true) || !METEORS.isEmpty();
        if (!showStars && !showGalaxy && !showPlanets && !showMeteors) return;

        if (showStars) ensureStarField(cfg);
        if (showGalaxy || showPlanets) ensureGalaxyAndPlanets(cfg);

        Matrix4f starMat = new Matrix4f(RenderSystem.getModelViewMatrixCopy());
        if (poseStack != null) starMat.mul(poseStack.last().pose());

        // 1. Render Planets in Translucent pass so day/night sphere terminators look crisp & solid
        if (showPlanets) {
            float pScale = (float) Math.max(0.5, Math.min(2.5, cfg.getDouble("sky_planet_scale", 1.15)));
            double pAlpha = cfg.getDouble("sky_planet_alpha", 0.92) * (curIsEnd ? 1.0 : Math.min(1.0, Math.max(dayStars ? 0.45 : 0.0, rawNightFactor * 1.4)));
            if (pAlpha > 0.04) {
                String preset = cfg.getString("sky_preset", "midnight_nebula");
                int p2Tile = "blood_moon".equals(preset) ? TILE_PLANET_3 : ("synthwave".equals(preset) || "supernova".equals(preset) ? TILE_PLANET_4 : TILE_PLANET_2);
                try (ByteBufferBuilder plAlloc = new ByteBufferBuilder(4096)) {
                    BufferBuilder pbb = new BufferBuilder(plAlloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    for (int i = 0; i < PLANETS.length; i++) {
                        StarPoint pl = PLANETS[i];
                        if (pl == null) continue;
                        int tile = (i == 2) ? p2Tile : pl.tile;
                        int col = ClientState.scaleAlpha(0xFFFFFFFF, pAlpha);
                        addBillboardQuad(pbb, pl, pl.size * pScale, u0(tile), v0(tile), u1(tile), v1(tile), col);
                    }
                    drawMesh(pass, starMat, pbb.build(), atlasRes.textureView(), SKY_TRANSLUCENT);
                }
            }
        }

        // 2. Render Milky Way, Galactic Micro-Stars, Starfield & Tapered Meteors in Additive Pass
        int allocSize = Math.max(128 * 1024, (showStars ? starField.length * 420 : 16384) + (showGalaxy ? GALAXY_STARS.length * 360 : 0) + 32768);
        try (ByteBufferBuilder atlasAlloc = new ByteBufferBuilder(allocSize)) {
            BufferBuilder bb = new BufferBuilder(atlasAlloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            boolean any = false;
            double nowSec = System.currentTimeMillis() / 1000.0;

            if (showGalaxy) {
                int gCol1 = ClientState.parseHexColor(cfg.getString("sky_galaxy_col1", "#7c3aed"), 0xFF7C3AED);
                int gCol2 = ClientState.parseHexColor(cfg.getString("sky_galaxy_col2", "#22d3ee"), 0xFF22D3EE);
                double gAlpha = Math.min(1.0, cfg.getDouble("sky_galaxy_alpha", 0.42) * 1.35 * Math.min(1.0, Math.max(0.35, effStarBri)));
                for (int i = 0; i < GALAXY_BAND.length; i++) {
                    StarPoint sp = GALAXY_BAND[i];
                    int c = ClientState.scaleAlpha(ClientState.lerpColor(gCol1, gCol2, sp.phase), gAlpha * 0.85);
                    addBillboardQuad(bb, sp, sp.size, u0(sp.tile), v0(sp.tile), u1(sp.tile), v1(sp.tile), c);
                    if (sp.heroFlare) {
                        addBillboardQuad(bb, sp, sp.size * 1.25F, u0(TILE_NEB_CORE), v0(TILE_NEB_CORE), u1(TILE_NEB_CORE), v1(TILE_NEB_CORE), ClientState.scaleAlpha(0xFFFDE68A, gAlpha * 0.48));
                    }
                }
                for (int i = 0; i < GALAXY_STARS.length; i++) {
                    StarPoint gs = GALAXY_STARS[i];
                    int gc = ClientState.scaleAlpha(gs.color, gAlpha * 0.95);
                    addBillboardQuad(bb, gs, gs.size, u0(gs.tile), v0(gs.tile), u1(gs.tile), v1(gs.tile), gc);
                }
                any = true;
            }

            if (showStars) {
                float szMul = (float) cfg.getDouble("sky_star_size", 1.15);
                double twSpd = cfg.getDouble("sky_star_twinkle_speed", 1.2);
                double twDep = cfg.getDouble("sky_star_twinkle_depth", 0.55);
                boolean chroma = "chroma".equalsIgnoreCase(cfg.getString("sky_star_color_mode", "realistic"));
                double briBoost = Math.min(1.0, effStarBri * 1.15);
                for (int i = 0; i < starField.length; i++) {
                    StarPoint st = starField[i];
                    double tw = 1.0 - twDep * (0.5 + 0.5 * Math.sin(nowSec * twSpd * 2.5 + st.phase));
                    double a = Math.max(0.10, Math.min(1.0, briBoost * tw));
                    int baseCol = chroma ? ClientState.getChromaColor(1.0, 0.90, 45.0, (st.x + 100) / 200.0, (st.z + 100) / 200.0) : st.color;
                    int col = ClientState.scaleAlpha(baseCol, a);
                    addBillboardQuad(bb, st, st.size * szMul, u0(st.tile), v0(st.tile), u1(st.tile), v1(st.tile), col);
                    if (st.heroFlare) {
                        addBillboardQuad(bb, st, st.size * szMul * 1.9F, u0(TILE_STAR_CROSS), v0(TILE_STAR_CROSS), u1(TILE_STAR_CROSS), v1(TILE_STAR_CROSS), ClientState.scaleAlpha(baseCol, a * 0.45));
                    }
                }
                any = true;
            }

            if (showMeteors) {
                long nowMs = System.currentTimeMillis();
                long interval = Math.max(450L, Math.round(2600.0 / Math.max(0.2, cfg.getDouble("sky_shooting_freq", 1.0))));
                synchronized (METEORS) {
                    if (cfg.getBool("sky_shooting_stars", true) && (curIsEnd || rawNightFactor > 0.08F) && nowMs - lastMeteorMs > interval && METEORS.size() < 4) {
                        lastMeteorMs = nowMs;
                        spawnManualMeteor();
                    }
                    int mCol = ClientState.parseHexColor(cfg.getString("sky_shooting_color", "#fef08a"), 0xFFFEF08A);
                    float mLen = (float) cfg.getDouble("sky_shooting_len", 1.2);
                    for (int i = METEORS.size() - 1; i >= 0; i--) {
                        Meteor m = METEORS.get(i);
                        m.life += 0.016F;
                        if (m.life >= m.maxLife) { METEORS.remove(i); continue; }
                        float t = m.life / m.maxLife;
                        float cx = m.x + m.dx * m.life, cy = m.y + m.dy * m.life, cz = m.z + m.dz * m.life;
                        float tx = cx - m.dx * 0.22F * mLen, ty = cy - m.dy * 0.22F * mLen, tz = cz - m.dz * 0.22F * mLen;
                        // Perpendicular ribbon width in sky dome
                        float nx = cz * m.dy - cy * m.dz, ny = cx * m.dz - cz * m.dx, nz = cy * m.dx - cx * m.dy;
                        float nInv = 0.85F / Math.max(0.001F, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
                        nx *= nInv; ny *= nInv; nz *= nInv;
                        int col = ClientState.scaleAlpha(mCol, Math.sin(t * Math.PI) * Math.max(0.65F, Math.min(1.0F, effStarBri)));
                        addSkyQuadDouble(bb,
                            tx - nx, ty - ny, tz - nz,
                            cx - nx, cy - ny, cz - nz,
                            cx + nx, cy + ny, cz + nz,
                            tx + nx, ty + ny, tz + nz,
                            u0(TILE_METEOR), v0(TILE_METEOR), u1(TILE_METEOR), v1(TILE_METEOR), col);
                        any = true;
                    }
                }
            }

            if (any) drawMesh(pass, starMat, bb.build(), atlasRes.textureView(), SKY_ADDITIVE);
        }
    }

    private static void addBillboardQuad(BufferBuilder bb, StarPoint s, float half, float su0, float sv0, float su1, float sv1, int col) {
        float hx = s.rx * half, hy = s.ry * half, hz = s.rz * half;
        float vx = s.ux * half, vy = s.uy * half, vz = s.uz * half;
        addSkyQuadDouble(bb,
            s.x - hx - vx, s.y - hy - vy, s.z - hz - vz,
            s.x + hx - vx, s.y + hy - vy, s.z + hz - vz,
            s.x + hx + vx, s.y + hy + vy, s.z + hz + vz,
            s.x - hx + vx, s.y - hy + vy, s.z - hz + vz,
            su0, sv0, su1, sv1, col);
    }

    private static void addSkyQuadDouble(BufferBuilder bb,
                                         float x0, float y0, float z0, float x1, float y1, float z1,
                                         float x2, float y2, float z2, float x3, float y3, float z3,
                                         float su0, float sv0, float su1, float sv1, int col) {
        bb.addVertex(x0, y0, z0).setUv(su0, sv0).setColor(col);
        bb.addVertex(x1, y1, z1).setUv(su1, sv0).setColor(col);
        bb.addVertex(x2, y2, z2).setUv(su1, sv1).setColor(col);
        bb.addVertex(x3, y3, z3).setUv(su0, sv1).setColor(col);

        bb.addVertex(x3, y3, z3).setUv(su0, sv1).setColor(col);
        bb.addVertex(x2, y2, z2).setUv(su1, sv1).setColor(col);
        bb.addVertex(x1, y1, z1).setUv(su1, sv0).setColor(col);
        bb.addVertex(x0, y0, z0).setUv(su0, sv0).setColor(col);
    }

    private static void drawMesh(RenderPass pass, Matrix4fc poseMat, MeshData mesh, GpuTextureView texView, RenderPipeline pipeline) {
        if (pass == null || mesh == null || texView == null || pipeline == null) return;
        GpuBuffer vbuf = null;
        try {
            ByteBuffer vbData = mesh.vertexBuffer();
            if (vbData == null || vbData.remaining() == 0) return;

            var device = RenderSystem.getDevice();
            vbuf = device.createBuffer(() -> "aetheria_skybox_vbo", GpuBuffer.USAGE_VERTEX, vbData);
            var ds = mesh.drawState();
            var seq = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
            GpuBuffer idxBuf = seq.getBuffer(ds.indexCount());
            GpuBufferSlice dyn = RenderSystem.getDynamicUniforms().writeTransform(
                new DynamicGpuData.Transform(new Matrix4f(poseMat), new Vector4f(1, 1, 1, 1), new Vector3f(0, 0, 0), new Matrix4f())
            );

            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dyn);
            pass.setUniform("Sampler0", texView, linearSampler);
            pass.setVertexBuffer(0, vbuf.slice());
            pass.setIndexBuffer(idxBuf, seq.type());
            pass.drawIndexed(ds.indexCount(), 1, 0, 0, 0);
        } catch (Throwable t) {
            if (!gpuErrorLogged) {
                gpuErrorLogged = true;
                System.err.println("[Aetheria SkyboxEngine] RenderPass error: " + t);
                t.printStackTrace();
            }
        } finally {
            try { mesh.close(); } catch (Throwable ignored) {}
            if (vbuf != null) try { vbuf.close(); } catch (Throwable ignored) {}
        }
    }

    private static final Identifier PREV_TEX_ID = Identifier.fromNamespaceAndPath("aetheria", "sky_studio_preview_3d");
    private static TextureResources prevTexRes = null;
    private static int[] prevPixels = new int[320 * 96];
    private static long lastPrevRenderMs = 0L;
    private static float lastPrevYaw = Float.NaN, lastPrevPitch = Float.NaN;
    private static int lastPrevTicks = -1;
    private static boolean lastPrevEnd = false;

    public static boolean renderPreviewTexture(net.minecraft.client.gui.GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h, float yawDeg, float pitchDeg, int ticks, boolean isEnd) {
        if (g == null || mc == null || w <= 8 || h <= 8) return false;
        final int pw = 300, ph = 90;
        long now = System.currentTimeMillis();
        boolean camMoved = Math.abs(yawDeg - lastPrevYaw) > 0.1F || Math.abs(pitchDeg - lastPrevPitch) > 0.1F || ticks != lastPrevTicks || isEnd != lastPrevEnd;
        if (prevTexRes == null || (camMoved && now - lastPrevRenderMs >= 25L) || now - lastPrevRenderMs >= 75L) {
            lastPrevRenderMs = now;
            lastPrevYaw = yawDeg; lastPrevPitch = pitchDeg; lastPrevTicks = ticks; lastPrevEnd = isEnd;
            ClientConfig cfg = ClientConfig.get();
            double sunRad = ((ticks / 24000.0) - 0.25) * Math.PI * 2.0;
            double sunElev = Math.cos(sunRad);
            double sunDirX = Math.sin(sunRad), sunDirY = sunElev, sunDirZ = -0.32;
            double sInv = 1.0 / Math.sqrt(sunDirX * sunDirX + sunDirY * sunDirY + sunDirZ * sunDirZ);
            sunDirX *= sInv; sunDirY *= sInv; sunDirZ *= sInv;

            double fadeCurve = Math.max(0.25, Math.min(2.5, cfg.getDouble("sky_fade_curve", 1.0)));
            double dayT = Math.pow(clamp01((sunElev + 0.15) / 0.55), fadeCurve);
            double sunsetW = Math.pow(Math.max(0.0, 1.0 - Math.abs(sunElev) / 0.38), fadeCurve);

            int zenCol, horCol;
            if (isEnd) {
                zenCol = cfg.getBool("sky_end_custom", false) ? ClientState.parseHexColor(cfg.getString("sky_end_tint", "#3b0764"), 0xFF3B0764) : 0xFF070510;
                horCol = ClientState.lerpColor(zenCol, 0xFF1A1030, 0.55F);
            } else {
                int dz = scaleRgb(ClientState.parseHexColor(cfg.getString("sky_day_zenith", "#2563eb"), 0xFF2563EB), cfg.getDouble("sky_day_brightness", 1.0));
                int dh = scaleRgb(ClientState.parseHexColor(cfg.getString("sky_day_horizon", "#93c5fd"), 0xFF93C5FD), cfg.getDouble("sky_day_brightness", 1.0));
                int nz = scaleRgb(ClientState.parseHexColor(cfg.getString("sky_night_zenith", "#050816"), 0xFF050816), cfg.getDouble("sky_night_brightness", 1.0));
                int nh = scaleRgb(ClientState.parseHexColor(cfg.getString("sky_night_horizon", "#172554"), 0xFF172554), cfg.getDouble("sky_night_brightness", 1.0));
                int ss = ClientState.parseHexColor(cfg.getString("sky_sunset_color", "#fb923c"), 0xFFFB923C);
                zenCol = ClientState.lerpColor(nz, dz, (float) dayT);
                horCol = ClientState.lerpColor(nh, dh, (float) dayT);
                if (cfg.getBool("sky_sunset_show", true) && sunsetW > 0.01) {
                    float mix = (float) Math.min(0.88, sunsetW * 0.58 * cfg.getDouble("sky_sunset_intensity", 1.15));
                    horCol = ClientState.lerpColor(horCol, ss, mix);
                    zenCol = ClientState.lerpColor(zenCol, ss, mix * 0.28F);
                }
                if (cfg.getBool("sky_chroma", false)) {
                    int ch = ClientState.getChromaColor(cfg.getDouble("sky_chroma_speed", 0.8), 0.78, 45.0, 0.5, 0.5);
                    zenCol = ClientState.lerpColor(zenCol, ch, 0.55F);
                    horCol = ClientState.lerpColor(horCol, ClientState.brightenArgb(ch, 25), 0.65F);
                }
            }

            double yr = Math.toRadians(yawDeg), pr = Math.toRadians(pitchDeg);
            double fx = Math.sin(yr) * Math.cos(pr), fy = Math.sin(pr), fz = -Math.cos(yr) * Math.cos(pr);
            double rx = Math.cos(yr), rz = Math.sin(yr);
            double ux = -Math.sin(yr) * Math.sin(pr), uy = Math.cos(pr), uz = Math.cos(yr) * Math.sin(pr);
            double tanHalf = Math.tan(Math.toRadians(44.0)), aspect = pw / (double) ph;
            double nowSec = now / 1000.0;
            float starVis = isEnd ? 0.95F : (float) Math.max(cfg.getBool("sky_day_stars", false) ? cfg.getDouble("sky_day_star_alpha", 0.35) : 0.0, 1.0 - dayT);
            boolean doAur = cfg.getBool("sky_aurora_enabled", false) && (isEnd || cfg.getBool("sky_aurora_always", false) || starVis > 0.06F);
            int ac1 = ClientState.parseHexColor(cfg.getString("sky_aurora_col1", "#10b981"), 0xFF10B981);
            int ac2 = ClientState.parseHexColor(cfg.getString("sky_aurora_col2", "#a855f7"), 0xFFA855F7);
            double aurA = cfg.getDouble("sky_aurora_alpha", 0.55) * (cfg.getBool("sky_aurora_always", false) ? 1.0 : starVis);
            double aurSpd = cfg.getDouble("sky_aurora_speed", 1.0);
            boolean doGal = cfg.getBool("sky_galaxy_enabled", true) && starVis > 0.04F;
            boolean doPlanets = cfg.getBool("sky_planets_enabled", true) && (starVis > 0.06F || cfg.getBool("sky_day_stars", false));
            double plScale = cfg.getDouble("sky_planet_scale", 1.15);
            double plAlpha = cfg.getDouble("sky_planet_alpha", 0.92) * (isEnd ? 1.0 : Math.min(1.0, Math.max(cfg.getBool("sky_day_stars", false) ? 0.45 : 0.0, starVis * 1.3)));
            int gc1 = ClientState.parseHexColor(cfg.getString("sky_galaxy_col1", "#7c3aed"), 0xFF7C3AED);
            int gc2 = ClientState.parseHexColor(cfg.getString("sky_galaxy_col2", "#22d3ee"), 0xFF22D3EE);
            double galA = cfg.getDouble("sky_galaxy_alpha", 0.42) * starVis;
            double galTilt = Math.toRadians(cfg.getDouble("sky_galaxy_tilt", 38.0));
            double domeGrad = cfg.getDouble("sky_dome_grad", 0.75);
            int ssCol = ClientState.parseHexColor(cfg.getString("sky_sunset_color", "#fb923c"), 0xFFFB923C);
            int sunTint = ClientState.parseHexColor(cfg.getString("sky_sun_color", "#fffbeb"), 0xFFFFFBEB);
            int moonTint = ClientState.parseHexColor(cfg.getString("sky_moon_color", "#e2e8f0"), 0xFFE2E8F0);
            double sunSc = cfg.getDouble("sky_sun_scale", 1.15), moonSc = cfg.getDouble("sky_moon_scale", 1.20);
            double sunHalo = cfg.getDouble("sky_sun_halo", 0.55), moonHalo = cfg.getDouble("sky_moon_halo", 0.45);
            boolean showSun = !isEnd && cfg.getBool("sky_sun_show", true);
            boolean showMoon = !isEnd && cfg.getBool("sky_moon_show", true);
            boolean showStars = cfg.getBool("sky_stars_show", true) && starVis > 0.03F;
            int starCust = ClientState.parseHexColor(cfg.getString("sky_star_color", "#e0f2fe"), 0xFFE0F2FE);
            String sMode = cfg.getString("sky_star_color_mode", "realistic");
            double starThresh = 1.0 - Math.min(0.035, 0.004 * cfg.getDouble("sky_star_density", 1.6));

            double p0x = Math.cos(Math.toRadians(42)) * Math.cos(Math.toRadians(34)), p0y = Math.sin(Math.toRadians(34)), p0z = Math.sin(Math.toRadians(42)) * Math.cos(Math.toRadians(34));
            double p1x = Math.cos(Math.toRadians(210)) * Math.cos(Math.toRadians(26)), p1y = Math.sin(Math.toRadians(26)), p1z = Math.sin(Math.toRadians(210)) * Math.cos(Math.toRadians(26));

            for (int py = 0; py < ph; py++) {
                double vy = (1.0 - 2.0 * ((py + 0.5) / ph)) * tanHalf;
                int row = py * pw;
                for (int px = 0; px < pw; px++) {
                    double vx = (2.0 * ((px + 0.5) / pw) - 1.0) * tanHalf * aspect;
                    double dx = fx + rx * vx + ux * vy, dy = fy + uy * vy, dz = fz + rz * vx + uz * vy;
                    double inv = 1.0 / Math.sqrt(dx * dx + dy * dy + dz * dz);
                    dx *= inv; dy *= inv; dz *= inv;

                    double az = Math.atan2(dz, dx);
                    double hill = -0.02 + Math.sin(az * 5.0) * 0.045 + Math.cos(az * 11.0) * 0.02;
                    if (dy < hill) {
                        prevPixels[row + px] = isEnd ? 0xFF1F162C : ClientState.lerpColor(0xFF0A0D14, 0xFF19271D, (float) dayT);
                        continue;
                    }

                    double alt = clamp01(dy / 0.85);
                    int col = ClientState.lerpColor(horCol, zenCol, (float) Math.pow(alt, 0.65 + (1.0 - domeGrad) * 0.8));

                    if (!isEnd && cfg.getBool("sky_sunset_show", true) && sunsetW > 0.02) {
                        double sDot = Math.max(0.0, dx * sunDirX + dy * sunDirY + dz * sunDirZ);
                        double wash = Math.pow(sDot, 3.0 / Math.max(0.5, cfg.getDouble("sky_sunset_spread", 1.1))) * sunsetW * (1.0 - alt * 0.7);
                        col = ClientState.lerpColor(col, ssCol, (float) Math.min(0.85, wash));
                    }

                    if (doGal) {
                        double gDist = Math.abs(dy * Math.cos(galTilt) - dz * Math.sin(galTilt));
                        double dust = 1.0 - 0.55 * Math.exp(-gDist * gDist * 140.0);
                        double band = Math.exp(-gDist * gDist * 18.0) * (0.55 + 0.45 * Math.sin(az * 3.0 + 1.0)) * dust;
                        int gc = ClientState.lerpColor(gc1, gc2, (float) (0.5 + 0.5 * Math.sin(az * 2.0)));
                        col = ClientState.lerpColor(col, gc, (float) Math.min(0.82, band * galA));
                    }

                    if (doAur && dy > 0.08 && dy < 0.75) {
                        double wave = 0.28 + Math.sin(az * 4.5 + nowSec * aurSpd) * 0.08;
                        double rays = 0.55 + 0.45 * Math.sin(az * 38.0 + nowSec * 1.4);
                        double band = Math.exp(-Math.pow((dy - wave) * 7.0, 2.0)) * rays;
                        int ac = ClientState.lerpColor(ac1, ac2, (float) (0.5 + 0.5 * Math.sin(az * 3.0 + nowSec * 0.5)));
                        col = ClientState.lerpColor(col, ac, (float) Math.min(0.85, band * aurA));
                    }

                    if (showStars) {
                        int sx = (int) Math.floor((az / (Math.PI * 2.0) + 0.5) * 180.0);
                        int sy = (int) Math.floor((dy + 0.1) * 95.0);
                        int hv = sx * 374761393 + sy * 668265263;
                        hv = (hv ^ (hv >>> 13)) * 1274126177;
                        double rVal = ((hv ^ (hv >>> 16)) & 0x7FFFFFFF) / (double) 0x7FFFFFFF;
                        if (rVal > starThresh) {
                            double tw = 0.5 + 0.5 * Math.sin(nowSec * 2.6 + (hv & 255));
                            int sc = "custom".equals(sMode) ? starCust : ("chroma".equals(sMode) ? ClientState.getChromaColor(1.0, 0.9, 45.0, px / (double) pw, py / (double) ph) : ((hv & 3) == 0 ? 0xFF7DD3FC : 0xFFFFFFFF));
                            col = ClientState.lerpColor(col, sc, (float) Math.min(1.0, starVis * tw));
                        }
                    }

                    if (doPlanets && plAlpha > 0.05) {
                        double dot0 = dx * p0x + dy * p0y + dz * p0z;
                        double r0 = 0.065 * plScale;
                        if (dot0 > 0.94) {
                            double ad = Math.acos(Math.min(1.0, dot0));
                            if (ad < r0) {
                                col = ClientState.lerpColor(col, 0xFFE5C185, (float) plAlpha);
                            } else if (ad < r0 * 2.0 && Math.abs(dy - p0y - (dx - p0x) * 0.3) < r0 * 0.25) {
                                col = ClientState.lerpColor(col, 0xFFD9C7A3, (float) (plAlpha * 0.65));
                            }
                        }
                        double dot1 = dx * p1x + dy * p1y + dz * p1z;
                        double r1 = 0.048 * plScale;
                        if (dot1 > 0.95 && Math.acos(Math.min(1.0, dot1)) < r1) {
                            col = ClientState.lerpColor(col, 0xFF38BDF8, (float) plAlpha);
                        }
                    }

                    if (showSun) {
                        double sDot = dx * sunDirX + dy * sunDirY + dz * sunDirZ;
                        if (sDot > 0.92) {
                            double angDist = Math.acos(Math.min(1.0, sDot));
                            double rDisc = 0.052 * sunSc;
                            if (sunHalo > 0.02) col = ClientState.lerpColor(col, sunTint, (float) Math.min(0.85, Math.exp(-angDist / (0.09 * sunSc)) * sunHalo));
                            if (angDist < rDisc) col = ClientState.lerpColor(col, sunTint, 0.96F);
                        }
                    }
                    if (showMoon) {
                        double mDot = -(dx * sunDirX + dy * sunDirY + dz * sunDirZ);
                        if (mDot > 0.92) {
                            double angDist = Math.acos(Math.min(1.0, mDot));
                            double rDisc = 0.045 * moonSc;
                            if (moonHalo > 0.02) col = ClientState.lerpColor(col, moonTint, (float) Math.min(0.75, Math.exp(-angDist / (0.08 * moonSc)) * moonHalo));
                            if (angDist < rDisc) col = ClientState.lerpColor(col, moonTint, 0.92F);
                        }
                    }

                    prevPixels[row + px] = col | 0xFF000000;
                }
            }
            try (NativeImage ni = new NativeImage(NativeImage.Format.RGBA, pw, ph, true)) {
                for (int py = 0; py < ph; py++) {
                    int row = py * pw;
                    for (int px = 0; px < pw; px++) ni.setPixel(px, py, prevPixels[row + px]);
                }
                prevTexRes = AetheriaTextures.replace(mc, PREV_TEX_ID, "aetheria_sky_preview", ni, true, prevTexRes);
            }
        }
        if (prevTexRes == null) return false;
        g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, PREV_TEX_ID, x, y, 0.0F, 0.0F, w, h, pw, ph, pw, ph, 0xFFFFFFFF);
        return true;
    }

    private static double fbm2(double x, double y, int seed) {
        double v = 0.0, amp = 0.5;
        for (int i = 0; i < 4; i++) {
            int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
            double fx = x - ix, fy = y - iy;
            double ux = fx * fx * (3.0 - 2.0 * fx), uy = fy * fy * (3.0 - 2.0 * fy);
            double a = hash2(ix, iy, seed + i), b = hash2(ix + 1, iy, seed + i);
            double c = hash2(ix, iy + 1, seed + i), d = hash2(ix + 1, iy + 1, seed + i);
            v += ((a + (b - a) * ux) + ((c + (d - c) * ux) - (a + (b - a) * ux)) * uy) * amp;
            x *= 2.05; y *= 2.05; amp *= 0.5;
        }
        return v;
    }

    private static double hash2(int x, int y, int seed) {
        int h = (x * 374761393) ^ (y * 668265263) ^ (seed * 83492791);
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0x7FFFFFFF) / (double) 0x7FFFFFFF;
    }

    private static int packArgb(double alpha01, double r, double g, double b) {
        int a = Math.max(0, Math.min(255, (int) Math.round(alpha01 * 255.0)));
        int ir = Math.max(0, Math.min(255, (int) Math.round(r)));
        int ig = Math.max(0, Math.min(255, (int) Math.round(g)));
        int ib = Math.max(0, Math.min(255, (int) Math.round(b)));
        return (a << 24) | (ir << 16) | (ig << 8) | ib;
    }

    private static double clamp01(double v) { return v < 0.0 ? 0.0 : (v > 1.0 ? 1.0 : v); }
    private static int scaleRgb(int argb, double factor) {
        int r = Math.min(255, Math.max(0, (int) Math.round(((argb >> 16) & 0xFF) * factor)));
        int g = Math.min(255, Math.max(0, (int) Math.round(((argb >> 8) & 0xFF) * factor)));
        int b = Math.min(255, Math.max(0, (int) Math.round((argb & 0xFF) * factor)));
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }
}