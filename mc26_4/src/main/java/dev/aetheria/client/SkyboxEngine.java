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
import org.joml.Vector4fc;
import org.joml.Vector4fc;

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
    private static final Identifier ATLAS_ID = Identifier.fromNamespaceAndPath("aetheria", "skybox_atlas_1024");
    private static final Identifier IMG_TEX_ID = Identifier.fromNamespaceAndPath("aetheria", "skybox_custom_png");
    private static final int ATLAS_W = 1024, ATLAS_H = 256, CELL = 128, COLS = 8;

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
    private static final StarPoint[] GALAXY_RING = new StarPoint[40];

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
        double a = RNG.nextDouble() * Math.PI * 2.0, el = 0.35 + RNG.nextDouble() * 0.50;
        m.x = (float) (Math.cos(a) * Math.cos(el) * 90.0);
        m.y = (float) (Math.sin(el) * 90.0);
        m.z = (float) (Math.sin(a) * Math.cos(el) * 90.0);
        m.dx = (float) ((RNG.nextDouble() - 0.5) * 56.0);
        m.dy = -16.0F - RNG.nextFloat() * 14.0F;
        m.dz = (float) ((RNG.nextDouble() - 0.5) * 56.0);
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

    public static void preload(Minecraft mc) {
        if (mc == null) return;
        ensureAtlasAndPipelines(mc);
        ClientConfig cfg = ClientConfig.get();
        if (cfg.getBool("sky_img_enabled", false)) {
            ensureCustomImage(mc, cfg.getString("sky_img_file", ""));
        }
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

            g.setColor(Color.WHITE);
            g.fillRect(0, 0, CELL, CELL);
            drawRadialGlow(bi, CELL, 0, CELL, 1.75);
            drawRadialGlow(bi, 2 * CELL, 0, CELL, 2.5);
            g.setColor(Color.WHITE);
            g.fillRect(2 * CELL + 44, 44, 40, 40);
            drawRadialGlow(bi, 3 * CELL, 0, CELL, 2.3);
            drawDiamond(g, 3 * CELL, 0);
            drawRadialGlow(bi, 4 * CELL, 0, CELL, 2.4);
            drawSparkle(g, 4 * CELL, 0);
            drawRadialGlow(bi, 5 * CELL, 0, CELL, 2.1);
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(5 * CELL + 38, 38, 52, 52));
            drawRadialGlow(bi, 6 * CELL, 0, CELL, 2.2);
            drawStarburst(g, 6 * CELL, 0);
            for (int y = 0; y < CELL; y++) {
                float ny = y / (float) (CELL - 1);
                float a = (float) Math.pow(Math.sin(ny * Math.PI), 1.15) * (1.0F - ny * 0.22F);
                int col = (Math.max(0, Math.min(255, Math.round(a * 255.0F))) << 24) | 0x00FFFFFF;
                for (int x = 0; x < CELL; x++) bi.setRGB(7 * CELL + x, y, col);
            }
            g.dispose();

            NativeImage ni = new NativeImage(NativeImage.Format.RGBA, ATLAS_W, ATLAS_H, false);
            for (int y = 0; y < ATLAS_H; y++) for (int x = 0; x < ATLAS_W; x++) ni.setPixel(x, y, bi.getRGB(x, y));
            try (ni) { atlasRes = AetheriaTextures.replace(mc, ATLAS_ID, "aetheria_skybox_atlas_1024", ni, true, atlasRes); }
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

    private static void drawDiamond(Graphics2D g, int ox, int oy) {
        Path2D p = new Path2D.Double();
        p.moveTo(ox + 64, oy + 14); p.lineTo(ox + 114, oy + 64); p.lineTo(ox + 64, oy + 114); p.lineTo(ox + 14, oy + 64); p.closePath();
        g.setColor(new Color(255, 255, 255, 195)); g.fill(p);
        Path2D p2 = new Path2D.Double();
        p2.moveTo(ox + 64, oy + 28); p2.lineTo(ox + 100, oy + 64); p2.lineTo(ox + 64, oy + 100); p2.lineTo(ox + 28, oy + 64); p2.closePath();
        g.setColor(Color.WHITE); g.fill(p2);
    }

    private static void drawSparkle(Graphics2D g, int ox, int oy) {
        g.setColor(new Color(255, 255, 255, 215));
        g.fillRoundRect(ox + 58, oy + 10, 12, 108, 8, 8);
        g.fillRoundRect(ox + 10, oy + 58, 108, 12, 8, 8);
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(ox + 44, oy + 44, 40, 40));
    }

    private static void drawStarburst(Graphics2D g, int ox, int oy) {
        Path2D p = new Path2D.Double();
        p.moveTo(ox + 64, oy + 6);
        p.quadTo(ox + 70, oy + 58, ox + 122, oy + 64);
        p.quadTo(ox + 70, oy + 70, ox + 64, oy + 122);
        p.quadTo(ox + 58, oy + 70, ox + 6, oy + 64);
        p.quadTo(ox + 58, oy + 58, ox + 64, oy + 6);
        p.closePath();
        g.setColor(Color.WHITE);
        g.fill(p);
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
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void onExtractSkyState(ClientLevel level, SkyRenderState state) {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false) || level == null || state == null) {
            curHorizonBlend = 0.0F;
            curIsEnd = false;
            rawNightFactor = 0.0F;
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
            } else {
                curHorizonBlend = 0.0F;
            }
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
        double dayT = clamp01((elev + 0.15) / 0.55);
        dayT = Math.pow(dayT, fadeCurve);
        double sunsetW = Math.pow(Math.max(0.0, 1.0 - Math.abs(elev) / 0.38), fadeCurve);

        int dayZen = ClientState.parseHexColor(cfg.getString("sky_day_zenith", "#2563eb"), 0xFF2563EB);
        int dayHor = ClientState.parseHexColor(cfg.getString("sky_day_horizon", "#93c5fd"), 0xFF93C5FD);
        int nightZen = ClientState.parseHexColor(cfg.getString("sky_night_zenith", "#050816"), 0xFF050816);
        int nightHor = ClientState.parseHexColor(cfg.getString("sky_night_horizon", "#172554"), 0xFF172554);
        int sunSetCol = ClientState.parseHexColor(cfg.getString("sky_sunset_color", "#fb923c"), 0xFFFB923C);

        dayZen = scaleRgb(dayZen, cfg.getDouble("sky_day_brightness", 1.0));
        dayHor = scaleRgb(dayHor, cfg.getDouble("sky_day_brightness", 1.0));
        nightZen = scaleRgb(nightZen, cfg.getDouble("sky_night_brightness", 1.0));
        nightHor = scaleRgb(nightHor, cfg.getDouble("sky_night_brightness", 1.0));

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
            zen = scaleRgb(zen, rainScale);
            hor = scaleRgb(hor, rainScale);
        }

        curZenithRgb = zen;
        curHorizonRgb = hor;
        curHorizonBlend = (float) Math.max(0.0, Math.min(1.0, cfg.getDouble("sky_horizon_blend", 0.85)));
        state.skyColor = argbToVec3f(zen);

        if (!cfg.getBool("sky_sunset_show", true)) {
            state.sunriseAndSunsetColor = new Vector4f(0.0F, 0.0F, 0.0F, 0.0F);
        } else {
            float ssAlpha = state.sunriseAndSunsetColor != null ? state.sunriseAndSunsetColor.w() : 0.0F;
            float outA = Math.max(0.0F, Math.min(1.0F, ssAlpha * (float) cfg.getDouble("sky_sunset_intensity", 1.15)));
            state.sunriseAndSunsetColor = new Vector4f(((sunSetCol >> 16) & 0xFF) / 255.0F, ((sunSetCol >> 8) & 0xFF) / 255.0F, (sunSetCol & 0xFF) / 255.0F, outA);
        }

        float spd = (float) cfg.getDouble("sky_celestial_speed", 1.0);
        if (Math.abs(spd - 1.0F) > 0.01F) {
            state.sunAngle *= spd;
            state.moonAngle *= spd;
        }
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
            state.starBrightness = (cfg.getBool("sky_galaxy_enabled", true) || cfg.getBool("sky_shooting_stars", true)) && rawNightFactor > 0.05F ? 0.02F : 0.0F;
        } else {
            float sb = (float) (Math.max(state.starBrightness, (1.0 - dayT) * 0.95) * cfg.getDouble("sky_star_brightness", 1.35));
            if (cfg.getBool("sky_day_stars", false)) {
                sb = Math.max(sb, (float) cfg.getDouble("sky_day_star_alpha", 0.35));
            }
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
        fog.x = fog.x + (hr - fog.x) * curHorizonBlend;
        fog.y = fog.y + (hg - fog.y) * curHorizonBlend;
        fog.z = fog.z + (hb - fog.z) * curHorizonBlend;
    }

    public static int currentZenithColor() { return curZenithRgb; }
    public static Vector3fc currentZenithVec3fc() { return argbToVec3f(curZenithRgb); }
    private static Vector3f argbToVec3f(int argb) { return new Vector3f(((argb >> 16) & 0xFF) / 255.0F, ((argb >> 8) & 0xFF) / 255.0F, (argb & 0xFF) / 255.0F); }

    public static boolean shouldOverrideVanillaStars() {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return false;
        if (!cfg.getBool("sky_stars_show", true)) return true;
        return !"vanilla".equalsIgnoreCase(cfg.getString("sky_star_shape", "diamond"))
            || cfg.getBool("sky_galaxy_enabled", true)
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
        int count = Math.max(180, Math.min(4800, (int) Math.round(1350 * dens)));
        starField = new StarPoint[count];
        Random rng = new Random(133742L);
        int customRgb = ClientState.parseHexColor(customHex, 0xFFE0F2FE);
        int fixedTile = tileForShape(shape);
        for (int i = 0; i < count; i++) {
            double rx = rng.nextDouble() * 2.0 - 1.0, ry = rng.nextDouble() * 2.0 - 1.0, rz = rng.nextDouble() * 2.0 - 1.0;
            double len = Math.sqrt(rx * rx + ry * ry + rz * rz);
            if (len < 0.01 || len > 1.0) { i--; continue; }
            double inv = 95.0 / len;
            boolean hero = (i % 14 == 0);
            float sz = hero ? (float) (0.72 + rng.nextDouble() * 0.45) : (float) (0.34 + rng.nextDouble() * 0.44);
            float ph = rng.nextFloat() * 6.283F;
            int tile = fixedTile >= 0 ? (hero && fixedTile != 4 ? 6 : fixedTile) : (2 + rng.nextInt(5));
            int col = 0xFFFFFFFF;
            if ("custom".equals(colMode)) col = customRgb;
            else if ("realistic".equals(colMode)) {
                double rPick = rng.nextDouble();
                col = rPick < 0.22 ? 0xFF7DD3FC : (rPick < 0.42 ? 0xFFFDE047 : (rPick < 0.58 ? 0xFFFDBA74 : (rPick < 0.68 ? 0xFFE9D5FF : 0xFFFFFFFF)));
            }
            starField[i] = new StarPoint((float) (rx * inv), (float) (ry * inv), (float) (rz * inv), sz, ph, tile, col, hero);
        }
    }

    private static int tileForShape(String shape) {
        if ("square".equals(shape)) return 2;
        if ("diamond".equals(shape)) return 3;
        if ("cross".equals(shape)) return 4;
        if ("circle".equals(shape)) return 5;
        if ("starburst".equals(shape)) return 6;
        return -1;
    }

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
                        float u0 = s / (float) segs, u1 = (s + 1) / (float) segs;
                        double a0 = u0 * Math.PI * 2.0, a1 = u1 * Math.PI * 2.0;
                        float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r;
                        float x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
                        addSkyQuadDouble(bb, x0, -h, z0, x1, -h, z1, x1, h, z1, x0, h, z0, u0, 1.0F, u1, 0.0F, tint);
                    }
                    drawMesh(pass, imgMat, bb.build(), imgView, SKY_TRANSLUCENT);
                }
            }
        }

        try (ByteBufferBuilder alloc = new ByteBufferBuilder(128 * 1024)) {
            BufferBuilder bb = new BufferBuilder(alloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            boolean any = false;
            double nowSec = System.currentTimeMillis() / 1000.0;

            if (isEnd && cfg.getBool("sky_end_custom", false)) {
                int eTint = ClientState.scaleAlpha(ClientState.parseHexColor(cfg.getString("sky_end_tint", "#3b0764"), 0xFF3B0764), 0.78);
                float u0 = 0.0F, u1 = 1.0F / COLS;
                float r = 98.0F;
                int segs = 20;
                for (int s = 0; s < segs; s++) {
                    double a0 = (s / (double) segs) * Math.PI * 2.0, a1 = ((s + 1) / (double) segs) * Math.PI * 2.0;
                    addSkyQuadDouble(bb,
                        (float) Math.cos(a0) * r, -90.0F, (float) Math.sin(a0) * r,
                        (float) Math.cos(a1) * r, -90.0F, (float) Math.sin(a1) * r,
                        (float) Math.cos(a1) * r, 90.0F, (float) Math.sin(a1) * r,
                        (float) Math.cos(a0) * r, 90.0F, (float) Math.sin(a0) * r,
                        u0, 0.0F, u1, 1.0F, eTint);
                }
                addSkyQuadDouble(bb, -r, 90.0F, -r, r, 90.0F, -r, r, 90.0F, r, -r, 90.0F, r, u0, 0.0F, u1, 1.0F, eTint);
                any = true;
            }

            // Draw full custom Zenith sky dome in Overworld
            if (!isEnd) {
                int zCol = 0xFF000000 | (curZenithRgb & 0x00FFFFFF);
                float u0 = 0.0F, u1 = 1.0F / COLS;
                float r = 99.0F;
                int segs = 20;
                for (int s = 0; s < segs; s++) {
                    double a0 = (s / (double) segs) * Math.PI * 2.0, a1 = ((s + 1) / (double) segs) * Math.PI * 2.0;
                    addSkyQuadDouble(bb,
                        (float) Math.cos(a0) * r, -18.0F, (float) Math.sin(a0) * r,
                        (float) Math.cos(a1) * r, -18.0F, (float) Math.sin(a1) * r,
                        (float) Math.cos(a1) * r, 96.0F, (float) Math.sin(a1) * r,
                        (float) Math.cos(a0) * r, 96.0F, (float) Math.sin(a0) * r,
                        u0, 0.0F, u1, 1.0F, zCol);
                }
                addSkyQuadDouble(bb, -r, 96.0F, -r, r, 96.0F, -r, r, 96.0F, r, -r, 96.0F, r, u0, 0.0F, u1, 1.0F, zCol);
                any = true;
            }

            double gradStr = cfg.getDouble("sky_dome_grad", 0.75);
            if (gradStr > 0.04) {
                int hCol = ClientState.scaleAlpha(curHorizonRgb, gradStr * 0.85);
                float u0 = 7.0F / COLS, u1 = 8.0F / COLS;
                int segs = 24;
                float r = 97.0F;
                for (int s = 0; s < segs; s++) {
                    double a0 = (s / (double) segs) * Math.PI * 2.0, a1 = ((s + 1) / (double) segs) * Math.PI * 2.0;
                    addSkyQuadDouble(bb,
                        (float) Math.cos(a0) * r, -16.0F, (float) Math.sin(a0) * r,
                        (float) Math.cos(a1) * r, -16.0F, (float) Math.sin(a1) * r,
                        (float) Math.cos(a1) * r, 58.0F, (float) Math.sin(a1) * r,
                        (float) Math.cos(a0) * r, 58.0F, (float) Math.sin(a0) * r,
                        u0, 1.0F, u1, 0.0F, hCol);
                }
                any = true;
            }

            boolean showAurora = cfg.getBool("sky_aurora_enabled", false)
                && (isEnd || cfg.getBool("sky_aurora_always", false) || rawNightFactor > 0.05F);
            if (showAurora) {
                int aCol1 = ClientState.parseHexColor(cfg.getString("sky_aurora_col1", "#10b981"), 0xFF10B981);
                int aCol2 = ClientState.parseHexColor(cfg.getString("sky_aurora_col2", "#a855f7"), 0xFFA855F7);
                float nightMul = (isEnd || cfg.getBool("sky_aurora_always", false)) ? 1.0F : Math.min(1.0F, rawNightFactor * 1.4F);
                float aAlpha = (float) Math.min(1.0, cfg.getDouble("sky_aurora_alpha", 0.55) * 1.15 * nightMul);
                double aSpd = cfg.getDouble("sky_aurora_speed", 1.0);
                float aH = (float) (36.0 * cfg.getDouble("sky_aurora_height", 0.45));
                float u0 = 7.0F / COLS, u1 = 8.0F / COLS;
                int segs = 32;
                for (int layer = 0; layer < 2; layer++) {
                    double baseAz = layer == 0 ? -2.4 : 0.7;
                    float baseR = layer == 0 ? 84.0F : 90.0F;
                    float baseY = layer == 0 ? 20.0F : 28.0F;
                    float layerAlpha = layer == 0 ? aAlpha : (aAlpha * 0.72F);
                    for (int s = 0; s < segs; s++) {
                        double f0 = s / (double) segs, f1 = (s + 1) / (double) segs;
                        double a0 = baseAz + f0 * 3.1, a1 = baseAz + f1 * 3.1;
                        float r0 = baseR + (float) Math.sin(f0 * 9.0 + nowSec * aSpd * 1.1 + layer) * 8.0F;
                        float r1 = baseR + (float) Math.sin(f1 * 9.0 + nowSec * aSpd * 1.1 + layer) * 8.0F;
                        float y0 = baseY + (float) Math.cos(f0 * 6.0 - nowSec * aSpd * 0.8) * 5.0F;
                        float y1 = baseY + (float) Math.cos(f1 * 6.0 - nowSec * aSpd * 0.8) * 5.0F;
                        int col = ClientState.scaleAlpha(ClientState.lerpColor(aCol1, aCol2, (float) (0.5 + 0.5 * Math.sin(f0 * 4.0 + nowSec * 0.4 + layer))), layerAlpha * (float) Math.sin(f0 * Math.PI));
                        addSkyQuadDouble(bb,
                            (float) Math.cos(a0) * r0, y0, (float) Math.sin(a0) * r0,
                            (float) Math.cos(a1) * r1, y1, (float) Math.sin(a1) * r1,
                            (float) Math.cos(a1) * r1, y1 + aH, (float) Math.sin(a1) * r1,
                            (float) Math.cos(a0) * r0, y0 + aH, (float) Math.sin(a0) * r0,
                            u0, 1.0F, u1, 0.0F, col);
                    }
                }
                any = true;
            }

            if (any) drawMesh(pass, worldCamMat, bb.build(), atlasRes.textureView(), showAurora ? SKY_ADDITIVE : SKY_TRANSLUCENT);
        }

        if (isEnd) {
            renderCustomSkyLayers(pass, new PoseStack(), 1.0F);
        }
    }

    public static void renderCelestialOverlay(RenderPass pass, PoseStack poseStack, boolean isSun, float rainBrightness) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        if (isSun && (!cfg.getBool("sky_sun_show", true) || (cfg.getBool("sky_img_enabled", false) && cfg.getBool("sky_img_hide_celestials", false)))) return;
        if (!isSun && (!cfg.getBool("sky_moon_show", true) || (cfg.getBool("sky_img_enabled", false) && cfg.getBool("sky_img_hide_celestials", false)))) return;

        double haloAmt = cfg.getDouble(isSun ? "sky_sun_halo" : "sky_moon_halo", isSun ? 0.55 : 0.45);
        if (haloAmt <= 0.02) return;

        ensureAtlasAndPipelines(mc);
        if (pass == null || initFailed || atlasRes == null || SKY_ADDITIVE == null) return;

        int col = ClientState.parseHexColor(cfg.getString(isSun ? "sky_sun_color" : "sky_moon_color", isSun ? "#fffbeb" : "#e2e8f0"), isSun ? 0xFFFFFBEB : 0xFFE2E8F0);
        float alpha = (float) Math.max(0.0, Math.min(1.0, haloAmt * (1.0F - rainBrightness * 0.65F)));
        int outerCol = ClientState.scaleAlpha(col, alpha * 0.72);
        int coreCol = ClientState.scaleAlpha(ClientState.lerpColor(col, 0xFFFFFFFF, 0.45F), alpha);
        float y = isSun ? 99.6F : -99.6F;
        float rOuter = isSun ? 64.0F : 44.0F;
        float rCore = isSun ? 30.0F : 22.0F;
        float u0 = 1.0F / COLS, u1 = 2.0F / COLS;

        Matrix4f mat = new Matrix4f(RenderSystem.getModelViewMatrixCopy()).mul(poseStack.last().pose());
        try (ByteBufferBuilder alloc = new ByteBufferBuilder(4096)) {
            BufferBuilder bb = new BufferBuilder(alloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            addSkyQuadDouble(bb, -rOuter, y, -rOuter, rOuter, y, -rOuter, rOuter, y, rOuter, -rOuter, y, rOuter, u0, 0.0F, u1, 1.0F, outerCol);
            addSkyQuadDouble(bb, -rCore, y, -rCore, rCore, y, -rCore, rCore, y, rCore, -rCore, y, rCore, u0, 0.0F, u1, 1.0F, coreCol);
            drawMesh(pass, mat, bb.build(), atlasRes.textureView(), SKY_ADDITIVE);
        }
    }

    public static void renderCustomSkyLayers(RenderPass pass, PoseStack poseStack, float starBrightness) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("sky_enabled", false)) return;
        ensureAtlasAndPipelines(mc);
        if (pass == null || initFailed || atlasRes == null || SKY_ADDITIVE == null) return;

        float effStarBri = curIsEnd ? 1.0F : starBrightness;
        boolean showStars = cfg.getBool("sky_stars_show", true) && (curIsEnd || cfg.getBool("sky_day_stars", false) || rawNightFactor > 0.04F) && effStarBri > 0.01F;
        boolean showGalaxy = cfg.getBool("sky_galaxy_enabled", true) && (curIsEnd || rawNightFactor > 0.04F || cfg.getBool("sky_day_stars", false)) && effStarBri > 0.01F;
        boolean showMeteors = cfg.getBool("sky_shooting_stars", true) || !METEORS.isEmpty();
        if (!showStars && !showGalaxy && !showMeteors) return;

        if (showStars) ensureStarField(cfg);

        Matrix4f starMat = new Matrix4f(RenderSystem.getModelViewMatrixCopy());
        if (poseStack != null) starMat.mul(poseStack.last().pose());

        int allocSize = Math.max(96 * 1024, (showStars ? starField.length * 420 : 16384) + 32768);
        try (ByteBufferBuilder atlasAlloc = new ByteBufferBuilder(allocSize)) {
            BufferBuilder bb = new BufferBuilder(atlasAlloc, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            boolean any = false;
            double nowSec = System.currentTimeMillis() / 1000.0;

            if (showGalaxy) {
                int gCol1 = ClientState.parseHexColor(cfg.getString("sky_galaxy_col1", "#7c3aed"), 0xFF7C3AED);
                int gCol2 = ClientState.parseHexColor(cfg.getString("sky_galaxy_col2", "#22d3ee"), 0xFF22D3EE);
                double gAlpha = Math.min(1.0, cfg.getDouble("sky_galaxy_alpha", 0.42) * 1.20 * Math.min(1.0, Math.max(0.32, effStarBri)));
                double tiltDeg = cfg.getDouble("sky_galaxy_tilt", 38.0);
                if (GALAXY_RING[0] == null || Math.abs(tiltDeg - cachedGalaxyTilt) > 0.05) {
                    cachedGalaxyTilt = tiltDeg;
                    double tilt = Math.toRadians(tiltDeg);
                    float cosT = (float) Math.cos(tilt), sinT = (float) Math.sin(tilt);
                    for (int i = 0; i < GALAXY_RING.length; i++) {
                        double ang = (i / (double) GALAXY_RING.length) * Math.PI * 2.0;
                        float lx = (float) Math.cos(ang) * 96.0F, lz = (float) Math.sin(ang) * 96.0F;
                        GALAXY_RING[i] = new StarPoint(lx, lz * sinT, lz * cosT, 20.0F, (float) (0.5 + 0.5 * Math.sin(ang * 2.0)), 1, 0xFFFFFFFF, false);
                    }
                }
                float u0 = 1.0F / COLS, u1 = 2.0F / COLS;
                for (int i = 0; i < GALAXY_RING.length; i++) {
                    StarPoint sp = GALAXY_RING[i];
                    int c = ClientState.scaleAlpha(ClientState.lerpColor(gCol1, gCol2, sp.phase), gAlpha);
                    addBillboardQuad(bb, sp, 21.0F, u0, 0.0F, u1, 1.0F, c);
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
                    double a = Math.max(0.12, Math.min(1.0, briBoost * tw));
                    int baseCol = chroma ? ClientState.getChromaColor(1.0, 0.90, 45.0, (st.x + 100) / 200.0, (st.z + 100) / 200.0) : st.color;
                    int col = ClientState.scaleAlpha(baseCol, a);
                    float u0 = st.tile / (float) COLS, u1 = (st.tile + 1) / (float) COLS;
                    addBillboardQuad(bb, st, st.size * szMul, u0, 0.0F, u1, 1.0F, col);
                    if (st.heroFlare) {
                        addBillboardQuad(bb, st, st.size * szMul * 1.65F, 1.0F / COLS, 0.0F, 2.0F / COLS, 1.0F, ClientState.scaleAlpha(baseCol, a * 0.42));
                    }
                }
                any = true;
            }

            if (showMeteors) {
                long nowMs = System.currentTimeMillis();
                long interval = Math.max(450L, Math.round(2800.0 / Math.max(0.2, cfg.getDouble("sky_shooting_freq", 1.0))));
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
                        float tx = cx - m.dx * 0.16F * mLen, ty = cy - m.dy * 0.16F * mLen, tz = cz - m.dz * 0.16F * mLen;
                        int col = ClientState.scaleAlpha(mCol, Math.sin(t * Math.PI) * Math.max(0.60F, Math.min(1.0F, effStarBri)));
                        addSkyQuadDouble(bb, cx - 0.42F, cy, cz, cx + 0.42F, cy, cz, tx + 0.10F, ty, tz, tx - 0.10F, ty, tz, 0.0F, 0.0F, 1.0F / COLS, 1.0F, col);
                        any = true;
                    }
                }
            }

            if (any) drawMesh(pass, starMat, bb.build(), atlasRes.textureView(), SKY_ADDITIVE);
        }
    }

    private static void addBillboardQuad(BufferBuilder bb, StarPoint s, float half, float u0, float v0, float u1, float v1, int col) {
        float hx = s.rx * half, hy = s.ry * half, hz = s.rz * half;
        float vx = s.ux * half, vy = s.uy * half, vz = s.uz * half;
        addSkyQuadDouble(bb,
            s.x - hx - vx, s.y - hy - vy, s.z - hz - vz,
            s.x + hx - vx, s.y + hy - vy, s.z + hz - vz,
            s.x + hx + vx, s.y + hy + vy, s.z + hz + vz,
            s.x - hx + vx, s.y - hy + vy, s.z - hz + vz,
            u0, v0, u1, v1, col);
    }

    private static void addSkyQuadDouble(BufferBuilder bb,
                                         float x0, float y0, float z0, float x1, float y1, float z1,
                                         float x2, float y2, float z2, float x3, float y3, float z3,
                                         float u0, float v0, float u1, float v1, int col) {
        bb.addVertex(x0, y0, z0).setUv(u0, v0).setColor(col);
        bb.addVertex(x1, y1, z1).setUv(u1, v0).setColor(col);
        bb.addVertex(x2, y2, z2).setUv(u1, v1).setColor(col);
        bb.addVertex(x3, y3, z3).setUv(u0, v1).setColor(col);

        bb.addVertex(x3, y3, z3).setUv(u0, v1).setColor(col);
        bb.addVertex(x2, y2, z2).setUv(u1, v1).setColor(col);
        bb.addVertex(x1, y1, z1).setUv(u1, v0).setColor(col);
        bb.addVertex(x0, y0, z0).setUv(u0, v0).setColor(col);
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
    private static int[] sunTexPixels = null, moonTexPixels = null;
    private static boolean celestialTexLoaded = false;

    private static void ensureCelestialPngs(Minecraft mc) {
        if (celestialTexLoaded || mc == null) return;
        celestialTexLoaded = true;
        sunTexPixels = readSquareTex(mc, "textures/environment/sun.png", 32);
        moonTexPixels = readSquareTex(mc, "textures/environment/moon_phases.png", 32);
    }

    private static int[] readSquareTex(Minecraft mc, String path, int size) {
        try {
            var res = mc.getResourceManager().getResource(Identifier.withDefaultNamespace(path));
            if (res.isEmpty()) return null;
            try (InputStream is = res.get().open(); NativeImage ni = NativeImage.read(is)) {
                int w = ni.getWidth(), h = ni.getHeight();
                int[] out = new int[size * size];
                int sampleW = Math.min(w, h);
                for (int y = 0; y < size; y++) {
                    int sy = Math.min(sampleW - 1, (y * sampleW) / size);
                    for (int x = 0; x < size; x++) {
                        int sx = Math.min(sampleW - 1, (x * sampleW) / size);
                        out[y * size + x] = ni.getPixel(sx, sy);
                    }
                }
                return out;
            }
        } catch (Throwable ignored) { return null; }
    }

    public static boolean renderPreviewTexture(net.minecraft.client.gui.GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h, float yawDeg, float pitchDeg, int ticks, boolean isEnd) {
        if (g == null || mc == null || w <= 8 || h <= 8) return false;
        ensureCelestialPngs(mc);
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
                        double band = Math.exp(-gDist * gDist * 18.0) * (0.55 + 0.45 * Math.sin(az * 3.0 + 1.0));
                        int gc = ClientState.lerpColor(gc1, gc2, (float) (0.5 + 0.5 * Math.sin(az * 2.0)));
                        col = ClientState.lerpColor(col, gc, (float) Math.min(0.75, band * galA));
                    }

                    if (doAur && dy > 0.08 && dy < 0.75) {
                        double wave = 0.30 + Math.sin(az * 4.5 + nowSec * aurSpd) * 0.09;
                        double band = Math.exp(-Math.pow((dy - wave) * 7.5, 2.0));
                        int ac = ClientState.lerpColor(ac1, ac2, (float) (0.5 + 0.5 * Math.sin(az * 3.0 + nowSec * 0.5)));
                        col = ClientState.lerpColor(col, ac, (float) Math.min(0.82, band * aurA));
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

                    if (showSun) {
                        double sDot = dx * sunDirX + dy * sunDirY + dz * sunDirZ;
                        if (sDot > 0.92) {
                            double angDist = Math.acos(Math.min(1.0, sDot));
                            double rDisc = 0.052 * sunSc;
                            if (sunHalo > 0.02) {
                                double hg = Math.exp(-angDist / (0.09 * sunSc)) * sunHalo;
                                col = ClientState.lerpColor(col, sunTint, (float) Math.min(0.85, hg));
                            }
                            if (angDist < rDisc) col = ClientState.lerpColor(col, sunTint, 0.96F);
                        }
                    }
                    if (showMoon) {
                        double mDot = -(dx * sunDirX + dy * sunDirY + dz * sunDirZ);
                        if (mDot > 0.92) {
                            double angDist = Math.acos(Math.min(1.0, mDot));
                            double rDisc = 0.045 * moonSc;
                            if (moonHalo > 0.02) {
                                double hg = Math.exp(-angDist / (0.08 * moonSc)) * moonHalo;
                                col = ClientState.lerpColor(col, moonTint, (float) Math.min(0.75, hg));
                            }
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

    private static double clamp01(double v) { return v < 0.0 ? 0.0 : (v > 1.0 ? 1.0 : v); }
    private static int scaleRgb(int argb, double factor) {
        int r = Math.min(255, Math.max(0, (int) Math.round(((argb >> 16) & 0xFF) * factor)));
        int g = Math.min(255, Math.max(0, (int) Math.round(((argb >> 8) & 0xFF) * factor)));
        int b = Math.min(255, Math.max(0, (int) Math.round((argb & 0xFF) * factor)));
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }
}