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
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.List;

public final class SkyboxEngine {
    private static final Identifier ATLAS_ID = Identifier.fromNamespaceAndPath("aetheria", "skybox_atlas_mc_v3");
    private static final Identifier IMG_TEX_ID = Identifier.fromNamespaceAndPath("aetheria", "skybox_custom_png");
    private static final int ATLAS_W = 2048, ATLAS_H = 1024, CELL = 256, COLS = 8;

    private static final int TILE_WHITE       = 0;
    private static final int TILE_HORIZON     = 1;
    private static final int TILE_STAR_SQ     = 2;
    private static final int TILE_STAR_DIA    = 3;
    private static final int TILE_STAR_CROSS  = 4;
    private static final int TILE_STAR_DOT    = 5;
    private static final int TILE_STAR_BURST  = 6;
    private static final int TILE_METEOR      = 7;
    private static final int TILE_MW_DUST_A   = 8;
    private static final int TILE_MW_DUST_B   = 9;
    private static final int TILE_AURORA_A    = 10;
    private static final int TILE_AURORA_B    = 11;
    private static final int TILE_SUN_CORONA  = 12;
    private static final int TILE_MOON_HALO   = 13;
    private static final int TILE_NEB_CORE    = 14;
    private static final int TILE_HORIZON_PX  = 15;
    private static final int TILE_PLANET_0    = 16;
    private static final int TILE_PLANET_1    = 17;
    private static final int TILE_PLANET_2    = 18;
    private static final int TILE_PLANET_3    = 19;
    private static final int TILE_PLANET_4    = 20;
    private static final int TILE_SQ_PLANET_0 = 21;
    private static final int TILE_SQ_PLANET_1 = 22;
    private static final int TILE_SQ_PLANET_2 = 23;
    private static final int TILE_SQ_PLANET_3 = 24;
    private static final int TILE_SQ_PLANET_4 = 25;

    private static RenderPipeline SKY_TRANSLUCENT = null;
    private static RenderPipeline SKY_ADDITIVE = null;
    private static TextureResources atlasRes = null, customImgRes = null;
    private static String loadedImgName = "";
    private static GpuSampler linearSampler = null, nearestSampler = null;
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

    private static final class ConstellationLink {
        final StarPoint a, b;
        final float nx, ny, nz, phase;
        ConstellationLink(StarPoint a, StarPoint b, float phase) {
            this.a = a; this.b = b; this.phase = phase;
            float mx = (a.x + b.x) * 0.5F, my = (a.y + b.y) * 0.5F, mz = (a.z + b.z) * 0.5F;
            float dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
            float cx = dy * mz - dz * my, cy = dz * mx - dx * mz, cz = dx * my - dy * mx;
            float inv = 1.0F / Math.max(0.001F, (float) Math.sqrt(cx * cx + cy * cy + cz * cz));
            this.nx = cx * inv; this.ny = cy * inv; this.nz = cz * inv;
        }
    }

    private static StarPoint[] starField = new StarPoint[0];
    private static ConstellationLink[] constellations = new ConstellationLink[0];
    private static double cachedDensity = -1.0, cachedGalaxyTilt = -999.0;
    private static String cachedShape = "", cachedColorMode = "", cachedStarCol = "";
    private static final StarPoint[] GALAXY_BAND = new StarPoint[48];
    private static final StarPoint[] GALAXY_STARS = new StarPoint[520];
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
    private static volatile float curRainFactor = 0.0F;
    private static volatile boolean curIsEnd = false;

    private SkyboxEngine() {}

    private static float u0(int tile) { return ((tile % COLS) * CELL + 1.0F) / ATLAS_W; }
    private static float v0(int tile) { return ((tile / COLS) * CELL + 1.0F) / ATLAS_H; }
    private static float u1(int tile) { return (((tile % COLS) + 1) * CELL - 1.0F) / ATLAS_W; }
    private static float v1(int tile) { return (((tile / COLS) + 1) * CELL - 1.0F) / ATLAS_H; }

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
        ensureStarField(cfg);
        ensureGalaxyAndPlanets(cfg);
    }

    public static boolean shouldOverrideVanillaStars() {
        return ClientConfig.get().getBool("sky_enabled", false);
    }

    public static Vector3fc currentZenithVec3fc() {
        int c = curZenithRgb;
        return new Vector3f(((c >> 16) & 0xFF) / 255.0F, ((c >> 8) & 0xFF) / 255.0F, (c & 0xFF) / 255.0F);
    }

    public static void applyFogColor(Vector4f fogColor) {
        if (fogColor == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        float blend = curHorizonBlend;
        if (blend <= 0.01F) return;
        int hc = curHorizonRgb;
        float hr = ((hc >> 16) & 0xFF) / 255.0F;
        float hg = ((hc >> 8) & 0xFF) / 255.0F;
        float hb = (hc & 0xFF) / 255.0F;
        fogColor.x += (hr - fogColor.x) * blend;
        fogColor.y += (hg - fogColor.y) * blend;
        fogColor.z += (hb - fogColor.z) * blend;
    }

    public static void onExtractSkyState(ClientLevel level, SkyRenderState state) {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;

        boolean isEnd = level != null && "minecraft:the_end".equals(level.dimension().identifier().toString());
        curIsEnd = isEnd;
        long tod = (level != null) ? (level.getOverworldClockTime() % 24000L) : 6000L;
        double sunRad = ((tod / 24000.0) - 0.25) * Math.PI * 2.0;
        double elev = Math.cos(sunRad);
        double fadeCurve = Math.max(0.25, Math.min(2.5, cfg.getDouble("sky_fade_curve", 1.0)));
        double dayT = Math.pow(clamp01((elev + 0.15) / 0.55), fadeCurve);
        double sunsetW = Math.pow(Math.max(0.0, 1.0 - Math.abs(elev) / 0.38), fadeCurve);
        rawNightFactor = isEnd ? 1.0F : (float) clamp01(1.0 - dayT);

        float rainAmt = (level != null && level.isRaining()) ? Math.min(1.0F, level.getRainLevel(1.0F)) : 0.0F;
        curRainFactor = rainAmt;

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
            if (rainAmt > 0.01F) {
                float keepBright = (float) clamp01(cfg.getDouble("sky_rain_dim_override", 0.50));
                float dimMul = 1.0F - rainAmt * 0.45F * (1.0F - keepBright);
                zenCol = scaleRgb(zenCol, dimMul);
                horCol = scaleRgb(horCol, dimMul);
            }
        }

        curZenithRgb = zenCol | 0xFF000000;
        curHorizonRgb = horCol | 0xFF000000;
        curHorizonBlend = (float) clamp01(cfg.getDouble("sky_horizon_blend", 0.85));

        if (state != null) {
            state.skyColor = currentZenithVec3fc();
            String mPhase = cfg.getString("sky_moon_phase", "vanilla").toLowerCase();
            if (!"vanilla".equals(mPhase)) {
                MoonPhase[] phases = MoonPhase.values();
                if (phases.length >= 8) {
                    int idx = switch (mPhase) {
                        case "full" -> 0;
                        case "waning" -> 1;
                        case "quarter" -> 2;
                        case "crescent" -> 3;
                        case "new" -> 4;
                        default -> -1;
                    };
                    if (idx >= 0) state.moonPhase = phases[idx];
                }
            }
        }
    }

    private static synchronized void ensureAtlasAndPipelines(Minecraft mc) {
        if (initFailed || mc == null) return;
        try {
            if (linearSampler == null) linearSampler = AetheriaTextures.sampler(true);
            if (nearestSampler == null) nearestSampler = AetheriaTextures.sampler(false);
            if (SKY_TRANSLUCENT == null) {
                SKY_TRANSLUCENT = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("aetheria", "sky_translucent"))
                    .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withVertexShader("core/position_tex_color")
                    .withFragmentShader("core/position_tex_color")
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
                    .withCull(false)
                    .build();
            }
            if (SKY_ADDITIVE == null) {
                SKY_ADDITIVE = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("aetheria", "sky_additive"))
                    .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withVertexShader("core/position_tex_color")
                    .withFragmentShader("core/position_tex_color")
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE))
                    .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
                    .withCull(false)
                    .build();
            }
            if (atlasRes == null) {
                BufferedImage bi = buildAtlasImage();
                try (NativeImage ni = new NativeImage(NativeImage.Format.RGBA, ATLAS_W, ATLAS_H, true)) {
                    for (int py = 0; py < ATLAS_H; py++) {
                        for (int px = 0; px < ATLAS_W; px++) {
                            ni.setPixel(px, py, bi.getRGB(px, py));
                        }
                    }
                    atlasRes = AetheriaTextures.replace(mc, ATLAS_ID, "aetheria_skybox_atlas_mc_v3", ni, true, atlasRes);
                }
            }
        } catch (Throwable t) {
            initFailed = true;
            if (!gpuErrorLogged) {
                gpuErrorLogged = true;
                System.err.println("[Aetheria SkyboxEngine] Pipeline/Atlas init error: " + t);
                t.printStackTrace();
            }
        }
    }

    private static BufferedImage buildAtlasImage() {
        BufferedImage bi = new BufferedImage(ATLAS_W, ATLAS_H, BufferedImage.TYPE_INT_ARGB);

        // TILE_WHITE (0)
        paintPixelGrid(bi, TILE_WHITE, 16, (x, y, g) -> 0xFFFFFFFF);

        // TILE_HORIZON (1) - original smooth atmospheric gradient
        int oxH = (TILE_HORIZON % COLS) * CELL, oyH = (TILE_HORIZON / COLS) * CELL;
        for (int py = 0; py < CELL; py++) {
            int a = Math.max(0, Math.min(255, Math.round((py / (float) (CELL - 1)) * 255.0F)));
            int col = (a << 24) | 0x00FFFFFF;
            for (int px = 0; px < CELL; px++) bi.setRGB(oxH + px, oyH + py, col);
        }
        // TILE_HORIZON_PX (15) - optional stepped pixel horizon bands
        paintPixelGrid(bi, TILE_HORIZON_PX, 16, (x, y, g) -> {
            double t = y / (double) (g - 1);
            int stepA = (int) Math.round(Math.pow(t, 1.35) * 6.0);
            return (((stepA * 255) / 6) << 24) | 0x00FFFFFF;
        });

        // Crisp 16x16 Minecraft Pixel-Art Stars (sharp, NOT big round blobs)
        paintPixelGrid(bi, TILE_STAR_SQ, 16, (x, y, g) -> {
            if (x >= 6 && x <= 9 && y >= 6 && y <= 9) return 0xFFFFFFFF;
            return 0;
        });
        paintPixelGrid(bi, TILE_STAR_DIA, 16, (x, y, g) -> {
            int d = Math.abs(x - 7) + Math.abs(y - 7);
            if (d <= 2) return 0xFFFFFFFF;
            if (d == 3) return 0x88FFFFFF;
            return 0;
        });
        paintPixelGrid(bi, TILE_STAR_CROSS, 16, (x, y, g) -> {
            int dx = Math.abs(x - 7), dy = Math.abs(y - 7);
            if (dx <= 1 && dy <= 1) return 0xFFFFFFFF;
            if ((dx == 0 && dy <= 5) || (dy == 0 && dx <= 5)) return (dx + dy <= 3) ? 0xDDFFFFFF : 0x66FFFFFF;
            return 0;
        });
        paintPixelGrid(bi, TILE_STAR_DOT, 16, (x, y, g) -> {
            int dx = Math.abs(x - 7), dy = Math.abs(y - 7);
            if (dx <= 1 && dy <= 1) return 0xFFFFFFFF;
            if (dx + dy == 2) return 0x99FFFFFF;
            return 0;
        });
        paintPixelGrid(bi, TILE_STAR_BURST, 16, (x, y, g) -> {
            int dx = Math.abs(x - 7), dy = Math.abs(y - 7);
            if (dx <= 1 && dy <= 1) return 0xFFFFFFFF;
            if ((dx == 0 && dy <= 6) || (dy == 0 && dx <= 6)) return (dx + dy <= 4) ? 0xDDFFFFFF : 0x66FFFFFF;
            if (dx == dy && dx <= 3) return 0x99FFFFFF;
            return 0;
        });
        paintPixelGrid(bi, TILE_METEOR, 16, (x, y, g) -> {
            int dy = Math.abs(y - 7);
            if (x >= 13 && x <= 15 && dy <= 1) return 0xFFFFFFFF;
            if (x >= 5 && x <= 12 && dy <= 1) return (((x - 4) * 28) << 24) | 0x00FFFFFF;
            if (x >= 1 && x <= 4 && y == 7) return ((x * 28) << 24) | 0x00FFFFFF;
            return 0;
        });

        // Restored smooth Milky Way Nebula & Aurora tiles (NO paintball dots!)
        paintFbmCloudTile(bi, TILE_MW_DUST_A, 17, 1.0);
        paintFbmCloudTile(bi, TILE_MW_DUST_B, 53, 1.15);
        paintFbmCloudTile(bi, TILE_NEB_CORE, 97, 0.85);
        paintAuroraTile(bi, TILE_AURORA_A, 29);
        paintAuroraTile(bi, TILE_AURORA_B, 71);

        // PURE SQUARE Minecraft Sun & Moon Halos (90-degree square aura, zero rounding!)
        int oxS = (TILE_SUN_CORONA % COLS) * CELL, oyS = (TILE_SUN_CORONA / COLS) * CELL;
        int oxM = (TILE_MOON_HALO % COLS) * CELL, oyM = (TILE_MOON_HALO / COLS) * CELL;
        double half = CELL * 0.5;
        for (int py = 0; py < CELL; py++) {
            double ny = Math.abs(py + 0.5 - half) / half;
            for (int px = 0; px < CELL; px++) {
                double nx = Math.abs(px + 0.5 - half) / half;
                double box = Math.max(nx, ny); // Pure square distance!
                if (box < 1.0) {
                    double falloff = Math.pow(1.0 - box, 2.1);
                    int aSun = Math.max(0, Math.min(255, (int) Math.round(falloff * 185.0)));
                    int aMoon = Math.max(0, Math.min(255, (int) Math.round(falloff * 155.0)));
                    bi.setRGB(oxS + px, oyS + py, (aSun << 24) | 0x00FFFFFF);
                    bi.setRGB(oxM + px, oyM + py, (aMoon << 24) | 0x00FFFFFF);
                }
            }
        }

        // Restored original high-res Planets (16..20)
        paintPlanetTile(bi, TILE_PLANET_0, 0xE5C185, 0xB88952, true, 11);
        paintPlanetTile(bi, TILE_PLANET_1, 0x38BDF8, 0x1D4ED8, false, 23);
        paintPlanetTile(bi, TILE_PLANET_2, 0xF87171, 0x991B1B, false, 37);
        paintPlanetTile(bi, TILE_PLANET_3, 0xFB923C, 0x7C2D12, false, 59);
        paintPlanetTile(bi, TILE_PLANET_4, 0xC084FC, 0x581C87, true, 83);

        // Optional MC Square Planets (21..25)
        paintMinecraftSquarePlanet(bi, TILE_SQ_PLANET_0, 0xFDE68A, 0xB45309, true, 11);
        paintMinecraftSquarePlanet(bi, TILE_SQ_PLANET_1, 0x67E8F9, 0x1E40AF, false, 23);
        paintMinecraftSquarePlanet(bi, TILE_SQ_PLANET_2, 0xFCA5A5, 0x7F1D1D, false, 37);
        paintMinecraftSquarePlanet(bi, TILE_SQ_PLANET_3, 0xFDBA74, 0x9A3412, false, 59);
        paintMinecraftSquarePlanet(bi, TILE_SQ_PLANET_4, 0xD8B4FE, 0x581C87, true, 83);

        return bi;
    }

    @FunctionalInterface
    private interface PixelShader { int color(int px, int py, int grid); }

    private static void paintPixelGrid(BufferedImage bi, int tile, int grid, PixelShader ps) {
        int ox = (tile % COLS) * CELL, oy = (tile / COLS) * CELL;
        for (int gy = 0; gy < grid; gy++) {
            int y0 = (gy * CELL) / grid, y1 = ((gy + 1) * CELL) / grid;
            for (int gx = 0; gx < grid; gx++) {
                int col = ps.color(gx, gy, grid);
                if (((col >>> 24) & 0xFF) == 0) continue;
                int x0 = (gx * CELL) / grid, x1 = ((gx + 1) * CELL) / grid;
                for (int py = y0; py < y1; py++) {
                    for (int px = x0; px < x1; px++) bi.setRGB(ox + px, oy + py, col);
                }
            }
        }
    }

    private static void paintFbmCloudTile(BufferedImage bi, int tile, int seed, double freq) {
        int ox = (tile % COLS) * CELL, oy = (tile / COLS) * CELL;
        double half = CELL * 0.5;
        for (int py = 0; py < CELL; py++) {
            double ny = (py - half) / half;
            for (int px = 0; px < CELL; px++) {
                double nx = (px - half) / half;
                double d = Math.hypot(nx, ny);
                if (d >= 1.0) continue;
                double env = Math.pow(1.0 - d, 1.7);
                double n = fbm2(px * 0.025 * freq, py * 0.025 * freq, seed);
                double a = clamp01(env * (0.35 + n * 0.95));
                bi.setRGB(ox + px, oy + py, packArgb(a, 255, 255, 255));
            }
        }
    }

    private static void paintAuroraTile(BufferedImage bi, int tile, int seed) {
        int ox = (tile % COLS) * CELL, oy = (tile / COLS) * CELL;
        for (int py = 0; py < CELL; py++) {
            double vy = py / (double) (CELL - 1);
            double vEnv = Math.sin(vy * Math.PI) * Math.pow(1.0 - vy, 0.55);
            for (int px = 0; px < CELL; px++) {
                double vx = px / (double) (CELL - 1);
                double rays = 0.45 + 0.55 * Math.sin(vx * Math.PI * 12.0 + fbm2(vx * 6.0, vy * 2.0, seed) * 3.0);
                double a = clamp01(vEnv * rays * Math.sin(vx * Math.PI));
                bi.setRGB(ox + px, oy + py, packArgb(a, 255, 255, 255));
            }
        }
    }

    private static void paintPlanetTile(BufferedImage bi, int tile, int colLight, int colDark, boolean ringed, int seed) {
        int ox = (tile % COLS) * CELL, oy = (tile / COLS) * CELL;
        double half = CELL * 0.5;
        double rPlanet = ringed ? (CELL * 0.25) : (CELL * 0.38);
        int lr = (colLight >> 16) & 0xFF, lg = (colLight >> 8) & 0xFF, lb = colLight & 0xFF;
        int dr = (colDark >> 16) & 0xFF, dg = (colDark >> 8) & 0xFF, db = colDark & 0xFF;

        for (int py = 0; py < CELL; py++) {
            double dy = py - half;
            for (int px = 0; px < CELL; px++) {
                double dx = px - half;
                double dist = Math.hypot(dx, dy);
                if (dist <= rPlanet) {
                    double nz = Math.sqrt(Math.max(0.0, 1.0 - (dist / rPlanet) * (dist / rPlanet)));
                    double nx = dx / rPlanet, ny = dy / rPlanet;
                    double sun = clamp01(nx * -0.55 + ny * -0.45 + nz * 0.70);
                    double band = fbm2(nx * 2.5 + ny * 0.6, ny * 6.0, seed);
                    double r = (dr + (lr - dr) * band) * (0.22 + 0.85 * sun);
                    double g = (dg + (lg - dg) * band) * (0.22 + 0.85 * sun);
                    double b = (db + (lb - db) * band) * (0.22 + 0.85 * sun);
                    double edgeA = clamp01((rPlanet - dist) * 0.6);
                    bi.setRGB(ox + px, oy + py, packArgb(edgeA, r, g, b));
                } else if (ringed) {
                    double rx = dx * 0.94 + dy * 0.34;
                    double ry = (-dx * 0.34 + dy * 0.94) * 3.4;
                    double rd = Math.hypot(rx, ry);
                    if (rd > rPlanet * 1.28 && rd < rPlanet * 1.92) {
                        double ringWave = 0.55 + 0.45 * Math.sin(rd * 0.45);
                        double a = clamp01(0.75 * ringWave * Math.min((rd - rPlanet * 1.28) * 0.25, (rPlanet * 1.92 - rd) * 0.25));
                        bi.setRGB(ox + px, oy + py, packArgb(a, lr * 0.95, lg * 0.92, lb * 0.88));
                    }
                }
            }
        }
    }

    private static void paintMinecraftSquarePlanet(BufferedImage bi, int tile, int colLight, int colDark, boolean ringed, int seed) {
        int lr = (colLight >> 16) & 0xFF, lg = (colLight >> 8) & 0xFF, lb = colLight & 0xFF;
        int dr = (colDark >> 16) & 0xFF, dg = (colDark >> 8) & 0xFF, db = colDark & 0xFF;
        paintPixelGrid(bi, tile, 20, (gx, gy, g) -> {
            int pad = ringed ? 5 : 4;
            boolean inSq = gx >= pad && gx < g - pad && gy >= pad && gy < g - pad;
            if (inSq) {
                boolean rim = (gx == pad || gx == g - pad - 1 || gy == pad || gy == g - pad - 1);
                double band = ((gy % 3 == 0) || hash2(gx >> 1, gy >> 1, seed) > 0.62) ? 0.95 : 0.40;
                double shade = (gx < g / 2 && gy < g / 2) ? 1.05 : (rim ? 0.72 : 0.88);
                return packArgb(1.0, (dr + (lr - dr) * band) * shade, (dg + (lg - dg) * band) * shade, (db + (lb - db) * band) * shade);
            }
            if (ringed) {
                int dy = gy - (g / 2);
                int rShift = dy * 2;
                if (Math.abs(dy) <= 3 && (gx >= 1 + rShift && gx <= g - 2 + rShift) && (Math.abs(gx - (g / 2.0) - dy * 0.7) > 5.0 || dy > 0)) {
                    if (Math.abs(gy - (g / 2.0 - (gx - g / 2.0) * 0.35)) < 1.35) {
                        return packArgb(0.85, lr, lg * 0.95, lb * 0.85);
                    }
                }
            }
            return 0;
        });
    }

    private static GpuTextureView ensureCustomImage(Minecraft mc, String fileName) {
        if (mc == null || fileName == null || fileName.trim().isEmpty()) return null;
        String clean = fileName.trim();
        if (!clean.equals(loadedImgName) || customImgRes == null) {
            loadedImgName = clean;
            Path p = getSkyboxesDir().resolve(clean);
            if (!Files.exists(p)) return null;
            try (InputStream is = Files.newInputStream(p); NativeImage ni = NativeImage.read(is)) {
                customImgRes = AetheriaTextures.replace(mc, IMG_TEX_ID, "aetheria_skybox_custom_png", ni, true, customImgRes);
            } catch (Throwable ignored) {
                return null;
            }
        }
        return customImgRes != null ? customImgRes.textureView() : null;
    }

    private static void ensureStarField(ClientConfig cfg) {
        double density = Math.max(0.2, Math.min(4.0, cfg.getDouble("sky_star_density", 1.60)));
        String shape = cfg.getString("sky_star_shape", "diamond").toLowerCase();
        String colorMode = cfg.getString("sky_star_color_mode", "realistic").toLowerCase();
        String starCol = cfg.getString("sky_star_color", "#e0f2fe");
        if (starField.length > 0 && Math.abs(density - cachedDensity) < 0.01 && shape.equals(cachedShape)
                && colorMode.equals(cachedColorMode) && starCol.equals(cachedStarCol)) {
            return;
        }
        cachedDensity = density; cachedShape = shape; cachedColorMode = colorMode; cachedStarCol = starCol;

        int count = Math.max(150, Math.min(1800, (int) Math.round(440.0 * density)));
        StarPoint[] arr = new StarPoint[count];
        Random sr = new Random(90125L);
        int customRgb = ClientState.parseHexColor(starCol, 0xFFE0F2FE);
        int[] specCols = {0xFFBAE6FD, 0xFFE0F2FE, 0xFFFFFFFF, 0xFFFEF08A, 0xFFFDBA74};

        for (int i = 0; i < count; i++) {
            double u = sr.nextDouble() * 2.0 - 1.0;
            double phi = sr.nextDouble() * Math.PI * 2.0;
            double rad = Math.sqrt(Math.max(0.0, 1.0 - u * u));
            float r = 92.0F;
            float x = (float) (rad * Math.cos(phi) * r);
            float y = (float) (u * r);
            float z = (float) (rad * Math.sin(phi) * r);
            float sz = 0.22F + sr.nextFloat() * 0.26F;
            float ph = sr.nextFloat() * 6.283F;

            int tile = switch (shape) {
                case "square", "vanilla" -> TILE_STAR_SQ;
                case "diamond" -> TILE_STAR_DIA;
                case "cross" -> TILE_STAR_CROSS;
                case "circle" -> TILE_STAR_DOT;
                case "starburst" -> TILE_STAR_BURST;
                default -> (i % 4 == 0 ? TILE_STAR_DIA : (i % 7 == 0 ? TILE_STAR_CROSS : TILE_STAR_SQ));
            };
            int col = "custom".equals(colorMode) ? customRgb : ("white".equals(colorMode) ? 0xFFFFFFFF : specCols[i % specCols.length]);
            boolean hero = (i % 35 == 0);
            arr[i] = new StarPoint(x, y, z, sz, ph, tile, col, hero);
        }
        starField = arr;

        List<StarPoint> heroes = new ArrayList<StarPoint>();
        for (StarPoint st : arr) if (st.heroFlare) heroes.add(st);
        List<ConstellationLink> links = new ArrayList<ConstellationLink>();
        for (int i = 0; i < heroes.size(); i++) {
            StarPoint a = heroes.get(i);
            for (int j = i + 1; j < heroes.size(); j++) {
                StarPoint b = heroes.get(j);
                double d = Math.sqrt(Math.pow(a.x - b.x, 2) + Math.pow(a.y - b.y, 2) + Math.pow(a.z - b.z, 2));
                if (d > 8.0 && d < 25.0) {
                    links.add(new ConstellationLink(a, b, (i * 0.7F) % 6.28F));
                    if (links.size() >= 42) break;
                }
            }
            if (links.size() >= 42) break;
        }
        constellations = links.toArray(new ConstellationLink[0]);
    }

    private static void ensureGalaxyAndPlanets(ClientConfig cfg) {
        double tiltDeg = cfg.getDouble("sky_galaxy_tilt", 38.0);
        if (PLANETS[0] != null && Math.abs(tiltDeg - cachedGalaxyTilt) < 0.1) return;
        cachedGalaxyTilt = tiltDeg;

        double tilt = Math.toRadians(tiltDeg);
        double cosT = Math.cos(tilt), sinT = Math.sin(tilt);
        Random gr = new Random(441122L);
        for (int i = 0; i < GALAXY_BAND.length; i++) {
            double az = (i / (double) GALAXY_BAND.length) * Math.PI * 2.0;
            float r = 94.0F;
            float bx = (float) (Math.cos(az) * r);
            float by0 = (float) ((gr.nextDouble() - 0.5) * 14.0);
            float bz0 = (float) (Math.sin(az) * r);
            float by = (float) (by0 * cosT - bz0 * sinT);
            float bz = (float) (by0 * sinT + bz0 * cosT);
            GALAXY_BAND[i] = new StarPoint(bx, by, bz, 15.0F + gr.nextFloat() * 7.0F, (float) (0.5 + 0.5 * Math.sin(az * 2.0)),
                (i % 2 == 0) ? TILE_MW_DUST_A : TILE_MW_DUST_B, 0xFFFFFFFF, (i % 6 == 0));
        }

        int[] gCols = {0xFFE0F2FE, 0xFFC4B5FD, 0xFF67E8F9, 0xFFFEF08A};
        for (int i = 0; i < GALAXY_STARS.length; i++) {
            double az = gr.nextDouble() * Math.PI * 2.0;
            double spread = gr.nextGaussian() * 10.5;
            float r = 93.0F;
            float bx = (float) (Math.cos(az) * r);
            float bz0 = (float) (Math.sin(az) * r);
            float by = (float) (spread * cosT - bz0 * sinT);
            float bz = (float) (spread * sinT + bz0 * cosT);
            GALAXY_STARS[i] = new StarPoint(bx, by, bz, 0.14F + gr.nextFloat() * 0.18F, gr.nextFloat() * 6.28F,
                TILE_STAR_SQ, gCols[i % gCols.length], false);
        }

        // Restored original planets
        PLANETS[0] = new StarPoint(54.0F, 52.0F, 48.0F, 12.5F, 0.0F, TILE_PLANET_0, 0xFFFFFFFF, false);
        PLANETS[1] = new StarPoint(-68.0F, 36.0F, -44.0F, 7.2F, 0.0F, TILE_PLANET_1, 0xFFFFFFFF, false);
        PLANETS[2] = new StarPoint(36.0F, 64.0F, -52.0F, 5.8F, 0.0F, TILE_PLANET_2, 0xFFFFFFFF, false);
    }

    public static void renderHorizonLayers(RenderPass pass, PoseStack poseStack, boolean isEnd) {
        renderHorizonLayers(pass, poseStack, isEnd, 0.0F, 1.0F);
    }

    public static void renderHorizonLayers(RenderPass pass, PoseStack poseStack, boolean isEnd, float starAngle, float starBrightness) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        ensureAtlasAndPipelines(mc);
        if (pass == null || initFailed || atlasRes == null || SKY_TRANSLUCENT == null || SKY_ADDITIVE == null) return;

        Matrix4f worldCamMat = new Matrix4f(RenderSystem.getModelViewMatrixCopy());
        if (poseStack != null) worldCamMat.mul(poseStack.last().pose());

        // 1. Smooth Sky Zenith Dome + Smooth Horizon Gradient (or optional stepped pixel bands)
        try (ByteBufferBuilder alloc = new ByteBufferBuilder(64 * 1024)) {
            BufferBuilder bb = new BufferBuilder(alloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            boolean any = false;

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
            boolean stepBands = cfg.getBool("sky_horizon_pixel_bands", false);
            if (gradStr > 0.04) {
                int hTile = stepBands ? TILE_HORIZON_PX : TILE_HORIZON;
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
                        u0(hTile), v1(hTile), u1(hTile), v0(hTile), hCol);
                }
                any = true;
            }

            if (any) drawMesh(pass, worldCamMat, bb.build(), atlasRes.textureView(), SKY_TRANSLUCENT, stepBands ? nearestSampler : linearSampler);
        }

        // 2. Optional Custom PNG Skybox
        if (cfg.getBool("sky_img_enabled", false)) {
            GpuTextureView imgView = ensureCustomImage(mc, cfg.getString("sky_img_file", ""));
            if (imgView != null) {
                Matrix4f imgMat = new Matrix4f(worldCamMat);
                float rotDeg = (float) ((System.currentTimeMillis() / 1000.0) * cfg.getDouble("sky_img_speed", 0.25) * 4.0);
                imgMat.rotateY((float) Math.toRadians(rotDeg));
                imgMat.rotateX((float) Math.toRadians(cfg.getDouble("sky_img_tilt", 0.0)));
                int tint = ClientState.scaleAlpha(ClientState.parseHexColor(cfg.getString("sky_img_tint", "#ffffff"), 0xFFFFFFFF), cfg.getDouble("sky_img_alpha", 0.85));
                try (ByteBufferBuilder imgAlloc = new ByteBufferBuilder(16384)) {
                    BufferBuilder bb = new BufferBuilder(imgAlloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    int segs = 28;
                    float r = 95.5F, h = 110.0F;
                    for (int s = 0; s < segs; s++) {
                        float su0 = s / (float) segs, su1 = (s + 1) / (float) segs;
                        double a0 = su0 * Math.PI * 2.0, a1 = su1 * Math.PI * 2.0;
                        float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r;
                        float x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
                        addSkyQuadDouble(bb, x0, -h, z0, x1, -h, z1, x1, h, z1, x0, h, z0, su0, 1.0F, su1, 0.0F, tint);
                    }
                    drawMesh(pass, imgMat, bb.build(), imgView, SKY_TRANSLUCENT, linearSampler);
                }
            }
        }

        // 3. Stars, Milky Way, Planets & Shooting Stars (drawn BEFORE Sun & Moon so they stay behind them!)
        PoseStack starPose = new PoseStack();
        double nowSec = System.currentTimeMillis() / 1000.0;
        float spinSpd = (float) Math.max(0.0, Math.min(4.0, cfg.getDouble("sky_star_spin_speed", 1.0)));
        if (isEnd) {
            starPose.mulPose(new Matrix4f().rotateY((float) (nowSec * 0.008 * spinSpd)));
        } else {
            starPose.mulPose(new Matrix4f().rotateY((float) Math.toRadians(-90.0)).rotateX(starAngle * spinSpd));
        }
        renderCustomSkyLayers(pass, starPose, isEnd ? 1.0F : starBrightness);

        // 4. Smooth Flowing Aurora Curtains
        boolean showAurora = cfg.getBool("sky_aurora_enabled", false)
            && (isEnd || cfg.getBool("sky_aurora_always", false) || rawNightFactor > 0.05F);
        if (showAurora) {
            try (ByteBufferBuilder aurAlloc = new ByteBufferBuilder(32768)) {
                BufferBuilder bb = new BufferBuilder(aurAlloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                int aCol1 = ClientState.parseHexColor(cfg.getString("sky_aurora_col1", "#10b981"), 0xFF10B981);
                int aCol2 = ClientState.parseHexColor(cfg.getString("sky_aurora_col2", "#a855f7"), 0xFFA855F7);
                float nightMul = (isEnd || cfg.getBool("sky_aurora_always", false)) ? 1.0F : Math.min(1.0F, rawNightFactor * 1.4F);
                float aAlpha = (float) Math.min(1.0, cfg.getDouble("sky_aurora_alpha", 0.55) * 1.25 * nightMul);
                double aSpd = cfg.getDouble("sky_aurora_speed", 1.0);
                double aWaves = Math.max(0.5, Math.min(3.0, cfg.getDouble("sky_aurora_waves", 1.2)));
                String aStyle = cfg.getString("sky_aurora_style", "curtain").toLowerCase();
                float aH = (float) (("horizon_ribbon".equals(aStyle) ? 26.0 : 44.0) * cfg.getDouble("sky_aurora_height", 0.45));
                int segs = "vertical_beams".equals(aStyle) ? 28 : 36;
                int layerCnt = "horizon_ribbon".equals(aStyle) ? 1 : 2;
                for (int layer = 0; layer < layerCnt; layer++) {
                    int tile = (layer == 0) ? TILE_AURORA_A : TILE_AURORA_B;
                    double baseAz = layer == 0 ? -2.4 : 0.7;
                    float baseR = layer == 0 ? 84.0F : 90.0F;
                    float baseY = "horizon_ribbon".equals(aStyle) ? 12.0F : (layer == 0 ? 18.0F : 25.0F);
                    float layerAlpha = layer == 0 ? aAlpha : (aAlpha * 0.76F);
                    for (int s = 0; s < segs; s++) {
                        double f0 = s / (double) segs, f1 = (s + 1) / (double) segs;
                        double a0 = baseAz + f0 * 3.4, a1 = baseAz + f1 * 3.4;
                        float r0 = baseR + (float) Math.sin(f0 * 7.5 * aWaves + nowSec * aSpd * 1.1 + layer) * 8.0F;
                        float r1 = baseR + (float) Math.sin(f1 * 7.5 * aWaves + nowSec * aSpd * 1.1 + layer) * 8.0F;
                        float y0 = baseY + (float) Math.cos(f0 * 5.0 * aWaves - nowSec * aSpd * 0.8) * ("horizon_ribbon".equals(aStyle) ? 2.5F : 5.0F);
                        float y1 = baseY + (float) Math.cos(f1 * 5.0 * aWaves - nowSec * aSpd * 0.8) * ("horizon_ribbon".equals(aStyle) ? 2.5F : 5.0F);
                        float su0 = u0(tile) + (u1(tile) - u0(tile)) * (float) f0;
                        float su1 = u0(tile) + (u1(tile) - u0(tile)) * (float) f1;
                        float beamPulse = "vertical_beams".equals(aStyle) ? (0.45F + 0.55F * (float) Math.abs(Math.sin(s * 0.9 + nowSec * aSpd))) : 1.0F;
                        int col = ClientState.scaleAlpha(ClientState.lerpColor(aCol1, aCol2, (float) (0.5 + 0.5 * Math.sin(f0 * 4.5 + nowSec * 0.4 + layer))), layerAlpha * beamPulse * (float) Math.sin(f0 * Math.PI));
                        addSkyQuadDouble(bb,
                            (float) Math.cos(a0) * r0, y0, (float) Math.sin(a0) * r0,
                            (float) Math.cos(a1) * r1, y1, (float) Math.sin(a1) * r1,
                            (float) Math.cos(a1) * r1, y1 + aH, (float) Math.sin(a1) * r1,
                            (float) Math.cos(a0) * r0, y0 + aH, (float) Math.sin(a0) * r0,
                            su0, v1(tile), su1, v0(tile), col);
                    }
                }
                drawMesh(pass, worldCamMat, bb.build(), atlasRes.textureView(), SKY_ADDITIVE, linearSampler);
            }
        }
    }

    public static void renderCelestialOverlay(RenderPass pass, PoseStack poseStack, boolean isSun, float rainBrightness) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        if (isSun && (!cfg.getBool("sky_sun_show", true) || (cfg.getBool("sky_img_enabled", false) && cfg.getBool("sky_img_hide_celestials", false)))) return;
        if (!isSun && (!cfg.getBool("sky_moon_show", true) || (cfg.getBool("sky_img_enabled", false) && cfg.getBool("sky_img_hide_celestials", false)))) return;

        ensureAtlasAndPipelines(mc);
        double haloAmt = cfg.getDouble(isSun ? "sky_sun_halo" : "sky_moon_halo", isSun ? 0.55 : 0.45);
        if (haloAmt <= 0.02 || pass == null || initFailed || atlasRes == null || SKY_ADDITIVE == null) return;

        int col = ClientState.parseHexColor(cfg.getString(isSun ? "sky_sun_color" : "sky_moon_color", isSun ? "#fffbeb" : "#e2e8f0"), isSun ? 0xFFFFFBEB : 0xFFE2E8F0);
        float pulse = 0.94F + 0.06F * (float) Math.sin(System.currentTimeMillis() / 900.0);
        float alpha = (float) Math.max(0.0, Math.min(1.0, haloAmt * 0.65F * pulse * (1.0F - rainBrightness * 0.65F)));
        int outerCol = ClientState.scaleAlpha(col, alpha * 0.58);
        int coreCol = ClientState.scaleAlpha(ClientState.lerpColor(col, 0xFFFFFFFF, 0.35F), alpha * 0.72);
        float y = 100.3F; // Behind vanilla Sun/Moon at y = 100.0 so square Sun edges stay razor sharp!
        float rOuter = isSun ? 28.0F : 20.0F;
        float rCore = isSun ? 15.0F : 11.0F;
        int tile = isSun ? TILE_SUN_CORONA : TILE_MOON_HALO;

        Matrix4f mat = new Matrix4f(RenderSystem.getModelViewMatrixCopy()).mul(poseStack.last().pose());
        try (ByteBufferBuilder alloc = new ByteBufferBuilder(4096)) {
            BufferBuilder bb = new BufferBuilder(alloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            addSkyQuadDouble(bb, -rOuter, y, -rOuter, rOuter, y, -rOuter, rOuter, y, rOuter, -rOuter, y, rOuter, u0(tile), v0(tile), u1(tile), v1(tile), outerCol);
            addSkyQuadDouble(bb, -rCore, y, -rCore, rCore, y, -rCore, rCore, y, rCore, -rCore, y, rCore, u0(tile), v0(tile), u1(tile), v1(tile), coreCol);
            drawMesh(pass, mat, bb.build(), atlasRes.textureView(), SKY_ADDITIVE, linearSampler);
        }
    }

    public static void renderCustomSkyLayers(RenderPass pass, PoseStack poseStack, float starBrightness) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        ensureAtlasAndPipelines(mc);
        if (pass == null || initFailed || atlasRes == null || SKY_ADDITIVE == null || SKY_TRANSLUCENT == null) return;

        boolean dayStars = cfg.getBool("sky_day_stars", false);
        float dayAlpha = (float) clamp01(cfg.getDouble("sky_day_star_alpha", 0.35));
        float rainDim = 1.0F - curRainFactor * 0.75F;
        float effVis = curIsEnd ? 1.0F : Math.max(dayStars ? dayAlpha : 0.0F, Math.max(rawNightFactor, starBrightness)) * rainDim;

        boolean showStars = cfg.getBool("sky_stars_show", true) && effVis > 0.02F;
        boolean showGalaxy = cfg.getBool("sky_galaxy_enabled", true) && effVis > 0.02F;
        boolean showPlanets = cfg.getBool("sky_planets_enabled", true) && (curIsEnd || rawNightFactor > 0.04F || dayStars) && rainDim > 0.15F;
        boolean showMeteors = (cfg.getBool("sky_shooting_stars", true) && effVis > 0.08F) || !METEORS.isEmpty();
        if (!showStars && !showGalaxy && !showPlanets && !showMeteors) return;

        if (showStars) ensureStarField(cfg);
        if (showGalaxy || showPlanets) ensureGalaxyAndPlanets(cfg);

        Matrix4f starMat = new Matrix4f(RenderSystem.getModelViewMatrixCopy());
        if (poseStack != null) starMat.mul(poseStack.last().pose());

        // 1. Original Planets (or optional MC Square Planets)
        if (showPlanets) {
            String plStyle = cfg.getString("sky_planet_style", "classic").toLowerCase();
            if (!"minimal".equals(plStyle)) {
                float pScale = (float) Math.max(0.5, Math.min(2.5, cfg.getDouble("sky_planet_scale", 1.15)));
                double pAlpha = cfg.getDouble("sky_planet_alpha", 0.92) * (curIsEnd ? 1.0 : Math.min(1.0, Math.max(dayStars ? Math.max(0.45, dayAlpha) : 0.0, rawNightFactor * 1.4))) * rainDim;
                if (pAlpha > 0.04) {
                    String preset = cfg.getString("sky_preset", "midnight_nebula");
                    boolean sq = "mc_square".equals(plStyle);
                    int p0 = sq ? TILE_SQ_PLANET_0 : TILE_PLANET_0;
                    int p1 = sq ? TILE_SQ_PLANET_1 : TILE_PLANET_1;
                    int p2 = "blood_moon".equals(preset) ? (sq ? TILE_SQ_PLANET_3 : TILE_PLANET_3)
                           : ("synthwave".equals(preset) || "supernova".equals(preset) ? (sq ? TILE_SQ_PLANET_4 : TILE_PLANET_4)
                           : (sq ? TILE_SQ_PLANET_2 : TILE_PLANET_2));
                    int[] pTiles = {p0, p1, p2};
                    try (ByteBufferBuilder plAlloc = new ByteBufferBuilder(4096)) {
                        BufferBuilder pbb = new BufferBuilder(plAlloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                        for (int i = 0; i < PLANETS.length; i++) {
                            StarPoint pl = PLANETS[i];
                            if (pl == null) continue;
                            int tile = pTiles[i];
                            int col = ClientState.scaleAlpha(0xFFFFFFFF, pAlpha);
                            addBillboardQuad(pbb, pl, pl.size * pScale, u0(tile), v0(tile), u1(tile), v1(tile), col);
                        }
                        drawMesh(pass, starMat, pbb.build(), atlasRes.textureView(), SKY_TRANSLUCENT, sq ? nearestSampler : linearSampler);
                    }
                }
            }
        }

        // 2. Smooth Milky Way Nebula Band (drawn with linearSampler — NO paintballs!)
        if (showGalaxy) {
            String gStyle = cfg.getString("sky_galaxy_style", "nebula").toLowerCase();
            if (!"stardust".equals(gStyle)) {
                try (ByteBufferBuilder galAlloc = new ByteBufferBuilder(32768)) {
                    BufferBuilder gbb = new BufferBuilder(galAlloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    int gCol1 = ClientState.parseHexColor(cfg.getString("sky_galaxy_col1", "#7c3aed"), 0xFF7C3AED);
                    int gCol2 = ClientState.parseHexColor(cfg.getString("sky_galaxy_col2", "#22d3ee"), 0xFF22D3EE);
                    double gAlpha = Math.min(1.0, cfg.getDouble("sky_galaxy_alpha", 0.42) * 1.35 * effVis);
                    for (int i = 0; i < GALAXY_BAND.length; i++) {
                        StarPoint sp = GALAXY_BAND[i];
                        int tile = "void_rift".equals(gStyle) ? TILE_NEB_CORE : sp.tile;
                        int c = ClientState.scaleAlpha(ClientState.lerpColor(gCol1, gCol2, sp.phase), gAlpha * 0.85);
                        addBillboardQuad(gbb, sp, sp.size, u0(tile), v0(tile), u1(tile), v1(tile), c);
                        if (sp.heroFlare) {
                            addBillboardQuad(gbb, sp, sp.size * 1.25F, u0(TILE_NEB_CORE), v0(TILE_NEB_CORE), u1(TILE_NEB_CORE), v1(TILE_NEB_CORE), ClientState.scaleAlpha(0xFFFDE68A, gAlpha * 0.45));
                        }
                    }
                    drawMesh(pass, starMat, gbb.build(), atlasRes.textureView(), SKY_ADDITIVE, linearSampler);
                }
            }
        }

        // 3. Crisp Minecraft Stars, Constellations & Shooting Stars
        int allocSize = Math.max(128 * 1024, (showStars ? starField.length * 420 : 16384) + (showGalaxy ? GALAXY_STARS.length * 360 : 0) + 32768);
        GpuSampler starSampler = cfg.getBool("sky_pixel_style", true) ? nearestSampler : linearSampler;
        try (ByteBufferBuilder atlasAlloc = new ByteBufferBuilder(allocSize)) {
            BufferBuilder bb = new BufferBuilder(atlasAlloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            boolean any = false;
            double nowSec = System.currentTimeMillis() / 1000.0;

            if (showGalaxy) {
                double gAlpha = Math.min(1.0, cfg.getDouble("sky_galaxy_alpha", 0.42) * 1.35 * effVis);
                for (int i = 0; i < GALAXY_STARS.length; i++) {
                    StarPoint gs = GALAXY_STARS[i];
                    int gc = ClientState.scaleAlpha(gs.color, gAlpha * 0.90);
                    addBillboardQuad(bb, gs, gs.size, u0(gs.tile), v0(gs.tile), u1(gs.tile), v1(gs.tile), gc);
                }
                any = true;
            }

            if (showStars) {
                float szMul = (float) cfg.getDouble("sky_star_size", 1.15);
                double twSpd = cfg.getDouble("sky_star_twinkle_speed", 1.2);
                double twDep = cfg.getDouble("sky_star_twinkle_depth", 0.55);
                double userBri = Math.max(0.2, Math.min(2.5, cfg.getDouble("sky_star_brightness", 1.35)));
                boolean chroma = "chroma".equalsIgnoreCase(cfg.getString("sky_star_color_mode", "realistic"));
                double briBoost = Math.min(1.0, effVis * userBri * 0.90);

                if (cfg.getBool("sky_constellations", false) && constellations.length > 0) {
                    int cColBase = ClientState.lerpColor(ClientState.parseHexColor(cfg.getString("sky_star_color", "#e0f2fe"), 0xFFE0F2FE), 0xFFFFFFFF, 0.35F);
                    for (int i = 0; i < constellations.length; i++) {
                        ConstellationLink lnk = constellations[i];
                        double pulse = 0.55 + 0.45 * Math.sin(nowSec * 0.8 + lnk.phase);
                        int lCol = ClientState.scaleAlpha(cColBase, Math.min(0.28, briBoost * 0.22 * pulse));
                        float w = 0.055F;
                        addSkyQuadDouble(bb,
                            lnk.a.x - lnk.nx * w, lnk.a.y - lnk.ny * w, lnk.a.z - lnk.nz * w,
                            lnk.b.x - lnk.nx * w, lnk.b.y - lnk.ny * w, lnk.b.z - lnk.nz * w,
                            lnk.b.x + lnk.nx * w, lnk.b.y + lnk.ny * w, lnk.b.z + lnk.nz * w,
                            lnk.a.x + lnk.nx * w, lnk.a.y + lnk.ny * w, lnk.a.z + lnk.nz * w,
                            u0(TILE_WHITE), v0(TILE_WHITE), u1(TILE_WHITE), v1(TILE_WHITE), lCol);
                    }
                }

                for (int i = 0; i < starField.length; i++) {
                    StarPoint st = starField[i];
                    double tw = 1.0 - twDep * (0.5 + 0.5 * Math.sin(nowSec * twSpd * 2.5 + st.phase));
                    double a = Math.max(0.08, Math.min(1.0, briBoost * tw));
                    int baseCol = chroma ? ClientState.getChromaColor(1.0, 0.90, 45.0, (st.x + 100) / 200.0, (st.z + 100) / 200.0) : st.color;
                    int col = ClientState.scaleAlpha(baseCol, a);
                    addBillboardQuad(bb, st, st.size * szMul, u0(st.tile), v0(st.tile), u1(st.tile), v1(st.tile), col);
                    if (st.heroFlare) {
                        addBillboardQuad(bb, st, st.size * szMul * 1.7F, u0(TILE_STAR_CROSS), v0(TILE_STAR_CROSS), u1(TILE_STAR_CROSS), v1(TILE_STAR_CROSS), ClientState.scaleAlpha(baseCol, a * 0.50));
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
                        float nx = cz * m.dy - cy * m.dz, ny = cx * m.dz - cz * m.dx, nz = cy * m.dx - cx * m.dy;
                        float nInv = 0.65F / Math.max(0.001F, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
                        nx *= nInv; ny *= nInv; nz *= nInv;
                        int col = ClientState.scaleAlpha(mCol, Math.sin(t * Math.PI) * Math.max(0.65F, Math.min(1.0F, effVis)));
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

            if (any) drawMesh(pass, starMat, bb.build(), atlasRes.textureView(), SKY_ADDITIVE, starSampler);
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

    private static void drawMesh(RenderPass pass, Matrix4fc poseMat, MeshData mesh, GpuTextureView texView, RenderPipeline pipeline, GpuSampler sampler) {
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
            pass.setUniform("Sampler0", texView, sampler != null ? sampler : linearSampler);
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
            if (vbuf != null) {
                final GpuBuffer oldVbuf = vbuf;
                AetheriaTextures.deferClose(() -> { try { oldVbuf.close(); } catch (Throwable ignored) {} });
            }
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
            double aurWaves = cfg.getDouble("sky_aurora_waves", 1.2);
            boolean doGal = cfg.getBool("sky_galaxy_enabled", true) && starVis > 0.04F;
            String galStyle = cfg.getString("sky_galaxy_style", "nebula");
            String plStyle = cfg.getString("sky_planet_style", "classic");
            boolean doPlanets = cfg.getBool("sky_planets_enabled", true) && !"minimal".equalsIgnoreCase(plStyle) && (starVis > 0.06F || cfg.getBool("sky_day_stars", false));
            double plScale = cfg.getDouble("sky_planet_scale", 1.15);
            double plAlpha = cfg.getDouble("sky_planet_alpha", 0.92) * (isEnd ? 1.0 : Math.min(1.0, Math.max(cfg.getBool("sky_day_stars", false) ? 0.45 : 0.0, starVis * 1.3)));
            int gc1 = ClientState.parseHexColor(cfg.getString("sky_galaxy_col1", "#7c3aed"), 0xFF7C3AED);
            int gc2 = ClientState.parseHexColor(cfg.getString("sky_galaxy_col2", "#22d3ee"), 0xFF22D3EE);
            double galA = cfg.getDouble("sky_galaxy_alpha", 0.42) * starVis;
            double galTilt = Math.toRadians(cfg.getDouble("sky_galaxy_tilt", 38.0));
            double domeGrad = cfg.getDouble("sky_dome_grad", 0.75);
            boolean stepBands = cfg.getBool("sky_horizon_pixel_bands", false);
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
            double p2x = Math.cos(Math.toRadians(312)) * Math.cos(Math.toRadians(44)), p2y = Math.sin(Math.toRadians(44)), p2z = Math.sin(Math.toRadians(312)) * Math.cos(Math.toRadians(44));
            double starBri = Math.min(1.5, cfg.getDouble("sky_star_brightness", 1.35));
            double twSpd = cfg.getDouble("sky_star_twinkle_speed", 1.2);
            double twDep = cfg.getDouble("sky_star_twinkle_depth", 0.55);
            double aurH = Math.max(0.2, Math.min(1.0, cfg.getDouble("sky_aurora_height", 0.45)));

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
                    double gradPow = Math.pow(alt, 0.65 + (1.0 - domeGrad) * 0.8);
                    if (stepBands) gradPow = Math.floor(gradPow * 8.0) / 8.0;
                    int col = ClientState.lerpColor(horCol, zenCol, (float) gradPow);

                    if (!isEnd && cfg.getBool("sky_sunset_show", true) && sunsetW > 0.02) {
                        double sDot = Math.max(0.0, dx * sunDirX + dy * sunDirY + dz * sunDirZ);
                        double wash = Math.pow(sDot, 3.0 / Math.max(0.5, cfg.getDouble("sky_sunset_spread", 1.1))) * sunsetW * (1.0 - alt * 0.7);
                        col = ClientState.lerpColor(col, ssCol, (float) Math.min(0.85, wash));
                    }

                    if (doGal && !"stardust".equalsIgnoreCase(galStyle)) {
                        double gDist = Math.abs(dy * Math.cos(galTilt) - dz * Math.sin(galTilt));
                        double dust = 1.0 - 0.55 * Math.exp(-gDist * gDist * 140.0);
                        double band = Math.exp(-gDist * gDist * 18.0) * (0.55 + 0.45 * Math.sin(az * 3.0 + 1.0)) * dust;
                        int gc = ClientState.lerpColor(gc1, gc2, (float) (0.5 + 0.5 * Math.sin(az * 2.0)));
                        col = ClientState.lerpColor(col, gc, (float) Math.min(0.82, band * galA));
                    }

                    if (doAur && dy > 0.08 && dy < 0.75) {
                        double wave = 0.22 + aurH * 0.22 + Math.sin(az * 4.5 * aurWaves + nowSec * aurSpd) * 0.08;
                        double rays = 0.55 + 0.45 * Math.sin(az * 38.0 + nowSec * 1.4);
                        double band = Math.exp(-Math.pow((dy - wave) * (9.5 - aurH * 4.5), 2.0)) * rays;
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
                            double tw = 1.0 - twDep * (0.5 + 0.5 * Math.sin(nowSec * twSpd * 2.5 + (hv & 255)));
                            int sc = "custom".equals(sMode) ? starCust : ("chroma".equals(sMode) ? ClientState.getChromaColor(1.0, 0.9, 45.0, px / (double) pw, py / (double) ph) : ((hv & 3) == 0 ? 0xFF7DD3FC : 0xFFFFFFFF));
                            col = ClientState.lerpColor(col, sc, (float) Math.min(1.0, starVis * tw * starBri));
                        }
                    }

                    if (doPlanets && plAlpha > 0.05) {
                        boolean sq = "mc_square".equalsIgnoreCase(plStyle);
                        double r0 = 0.060 * plScale;
                        if ((dx * p0x + dy * p0y + dz * p0z) > 0.93) {
                            double adx = Math.abs(dx - p0x), ady = Math.abs(dy - p0y);
                            if (sq ? (Math.max(adx, ady) < r0) : (Math.hypot(adx, ady) < r0)) {
                                col = ClientState.lerpColor(col, 0xFFE5C185, (float) plAlpha);
                            } else if (Math.abs((dy - p0y) - (dx - p0x) * 0.3) < r0 * 0.25 && Math.hypot(adx, ady) < r0 * 1.9) {
                                col = ClientState.lerpColor(col, 0xFFD9C7A3, (float) (plAlpha * 0.65));
                            }
                        }
                        double r1 = 0.044 * plScale;
                        if ((dx * p1x + dy * p1y + dz * p1z) > 0.95) {
                            double adx = Math.abs(dx - p1x), ady = Math.abs(dy - p1y);
                            if (sq ? (Math.max(adx, ady) < r1) : (Math.hypot(adx, ady) < r1)) col = ClientState.lerpColor(col, 0xFF38BDF8, (float) plAlpha);
                        }
                        double r2 = 0.036 * plScale;
                        if ((dx * p2x + dy * p2y + dz * p2z) > 0.95) {
                            double adx = Math.abs(dx - p2x), ady = Math.abs(dy - p2y);
                            if (sq ? (Math.max(adx, ady) < r2) : (Math.hypot(adx, ady) < r2)) col = ClientState.lerpColor(col, 0xFFF87171, (float) plAlpha);
                        }
                    }

                    if (showSun) {
                        double sDot = dx * sunDirX + dy * sunDirY + dz * sunDirZ;
                        if (sDot > 0.92) {
                            double boxDist = Math.max(Math.abs(dx - sunDirX), Math.abs(dy - sunDirY));
                            double rDisc = 0.042 * sunSc;
                            if (sunHalo > 0.02 && boxDist < rDisc * 2.1) {
                                col = ClientState.lerpColor(col, sunTint, (float) Math.min(0.65, Math.pow(1.0 - boxDist / (rDisc * 2.1), 1.8) * sunHalo * 0.65));
                            }
                            if (boxDist < rDisc) col = ClientState.lerpColor(col, sunTint, 0.96F);
                        }
                    }
                    if (showMoon) {
                        double mDot = -(dx * sunDirX + dy * sunDirY + dz * sunDirZ);
                        if (mDot > 0.92) {
                            double boxDist = Math.max(Math.abs(dx + sunDirX), Math.abs(dy + sunDirY));
                            double rDisc = 0.036 * moonSc;
                            if (moonHalo > 0.02 && boxDist < rDisc * 2.0) {
                                col = ClientState.lerpColor(col, moonTint, (float) Math.min(0.55, Math.pow(1.0 - boxDist / (rDisc * 2.0), 1.8) * moonHalo * 0.55));
                            }
                            if (boxDist < rDisc) col = ClientState.lerpColor(col, moonTint, 0.92F);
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