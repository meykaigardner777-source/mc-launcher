package dev.aetheria.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStream;
import java.util.*;
import java.util.stream.IntStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class TitleBgEngine {
    private static final int TEX_W = 384, TEX_H = 216;
    private static final int CUBE_RES = 256;
    private static final int PREVIEW_RES = 64;
    private static final Identifier BG_TEX = Identifier.fromNamespaceAndPath("aetheria", "title_bg_hq");
    private static TextureResources bgRes = null;
    private static final int[] BUF = new int[TEX_W * TEX_H];
    private static final int[] TMP_BLUR = new int[TEX_W * TEX_H];

    private static final ExecutorService BAKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "aetheria-3d-bg-baker");
        t.setDaemon(true);
        return t;
    });

    private static final Map<String, CubemapData> CUBE_CACHE = new LinkedHashMap<String, CubemapData>(8, 0.75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, CubemapData> eldest) { return size() > 6; }
    };

    private static final class CubemapData {
        final int res;
        final int[][] faces;
        CubemapData(int res, int[][] faces) { this.res = res; this.faces = faces; }
    }

    private static volatile String activeBakeKey = "";
    private static volatile CubemapData activeCubemap = null;
    private static final Map<String, Map<Long, DioramaEngine.Chunk3D>> TITLE_3D_CACHE = new HashMap<String, Map<Long, DioramaEngine.Chunk3D>>();
    private static volatile boolean title3dBaking = false;
    private static volatile long bakeTicket = 0L;

    // Continuous global camera state (survives screen transitions seamlessly!)
    private static double animTimeSec = 0.0;
    private static double camYawDeg = 18.0;
    private static float smoothParX = 0.0F, smoothParY = 0.0F;
    private static float transYawVel = 0.0F, transFovOffset = 0.0F;
    private static long prevFrameNs = 0L, lastUploadMs = 0L;

    private static final float[] PT = new float[360];
    static {
        Random rng = new Random(260209L);
        for (int i = 0; i < PT.length; i += 3) {
            PT[i] = rng.nextFloat();
            PT[i + 1] = rng.nextFloat();
            PT[i + 2] = 0.25F + rng.nextFloat() * 0.75F;
        }
    }

    private TitleBgEngine() {}

    public static void triggerTransition(float yawImpulse, float fovImpulse) {
        transYawVel = Math.max(-140.0F, Math.min(140.0F, transYawVel + yawImpulse * 2.4F));
        transFovOffset = Math.max(-18.0F, Math.min(18.0F, transFovOffset + fovImpulse));
    }


    private static boolean isCubemapStyle(String st) {
        return "mc_panorama".equals(st) || "3d_overworld".equals(st) || "3d_nether".equals(st)
            || "3d_end".equals(st) || "3d_sky_islands".equals(st) || "3d_aurora_peaks".equals(st);
    }

        private static String resolveOwTime(ClientConfig cfg) {
        String raw = cfg.getString("bg_ow_time", "day");
        if (!"auto".equalsIgnoreCase(raw)) return raw;
        int hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hr >= 5 && hr <= 7) return "sunrise";
        if (hr >= 8 && hr <= 16) return "day";
        if (hr >= 17 && hr <= 19) return "sunset";
        return "night";
    }

    private static String buildBakeKey(String st, ClientConfig cfg, String panoPreset) {
        if ("mc_panorama".equals(st)) {
            return "mc_panorama|" + (panoPreset == null ? "vanilla" : panoPreset.toLowerCase());
        }
        if ("3d_overworld".equals(st) || "3d_sky_islands".equals(st)) {
            return st + "|" + resolveOwTime(cfg)
                + "|" + Math.round(cfg.getDouble("bg_ow_clouds", 0.75) * 20)
                + "|" + Math.round(cfg.getDouble("bg_ow_fog", 0.35) * 20);
        }
        if ("3d_nether".equals(st)) {
            return st + "|" + cfg.getString("bg_nether_biome", "crimson")
                + "|" + Math.round(cfg.getDouble("bg_nether_lava", 0.85) * 20)
                + "|" + Math.round(cfg.getDouble("bg_nether_fog", 0.55) * 20);
        }
        if ("3d_end".equals(st)) {
            return st + "|" + cfg.getString("bg_end_theme", "classic")
                + "|" + Math.round(cfg.getDouble("bg_end_crystals", 0.85) * 20)
                + "|" + Math.round(cfg.getDouble("bg_end_nebula", 0.75) * 20);
        }
        return st;
    }

    private static synchronized void ensureCubemapReady(Minecraft mc, String st, ClientConfig cfg, String panoPreset) {
        String key = buildBakeKey(st, cfg, panoPreset);
        if (key.equals(activeBakeKey) && activeCubemap != null) return;

        CubemapData cached = CUBE_CACHE.get(key);
        if (cached != null) {
            activeBakeKey = key;
            activeCubemap = cached;
            return;
        }

        activeBakeKey = key;
        if ("mc_panorama".equals(st)) {
            CubemapData loaded = loadVanillaPanorama(mc, panoPreset);
            if (loaded != null) {
                CUBE_CACHE.put(key, loaded);
                activeCubemap = loaded;
                return;
            }
            // Fallback to 3D Overworld if panorama resources missing
            st = "3d_overworld";
        }

        final String bakeStyle = st;
        final String owTime = resolveOwTime(cfg);
        final double owClouds = cfg.getDouble("bg_ow_clouds", 0.75);
        final double owFog = cfg.getDouble("bg_ow_fog", 0.35);
        final String nBiome = cfg.getString("bg_nether_biome", "crimson");
        final double nLava = cfg.getDouble("bg_nether_lava", 0.85);
        final double nFog = cfg.getDouble("bg_nether_fog", 0.55);
        final String eTheme = cfg.getString("bg_end_theme", "classic");
        final double eCryst = cfg.getDouble("bg_end_crystals", 0.85);
        final double eNeb = cfg.getDouble("bg_end_nebula", 0.75);

        // Instant fast preview so there is zero flicker on preset change
        activeCubemap = bakeProceduralCubemap(PREVIEW_RES, bakeStyle, owTime, owClouds, owFog, nBiome, nLava, nFog, eTheme, eCryst, eNeb);

        final long myTicket = ++bakeTicket;
        BAKER.submit(() -> {
            CubemapData hq = bakeProceduralCubemap(CUBE_RES, bakeStyle, owTime, owClouds, owFog, nBiome, nLava, nFog, eTheme, eCryst, eNeb);
            synchronized (TitleBgEngine.class) {
                CUBE_CACHE.put(key, hq);
                if (myTicket == bakeTicket && key.equals(activeBakeKey)) {
                    activeCubemap = hq;
                }
            }
        });
    }

    private static CubemapData loadVanillaPanorama(Minecraft mc, String panoPreset) {
        try {
            int[][] faces = new int[6][];
            int targetRes = 0;
            for (int f = 0; f < 6; f++) {
                Identifier id = Identifier.fromNamespaceAndPath("minecraft", "textures/gui/title/background/panorama_" + f + ".png");
                Optional<Resource> res = mc.getResourceManager().getResource(id);
                if (res.isEmpty()) return null;
                try (InputStream is = res.get().open(); NativeImage ni = NativeImage.read(is)) {
                    int w = ni.getWidth(), h = ni.getHeight();
                    if (targetRes == 0) targetRes = Math.min(512, Math.max(64, Math.min(w, h)));
                    int[] arr = new int[targetRes * targetRes];
                    for (int py = 0; py < targetRes; py++) {
                        int sy = Math.min(h - 1, (py * h) / targetRes);
                        for (int px = 0; px < targetRes; px++) {
                            int sx = Math.min(w - 1, (px * w) / targetRes);
                            int argb = ni.getPixel(sx, sy);
                            arr[py * targetRes + px] = applyPanoramaTint(argb, panoPreset, py / (double) targetRes);
                        }
                    }
                    faces[f] = arr;
                }
            }
            return new CubemapData(targetRes, faces);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int applyPanoramaTint(int argb, String preset, double ny) {
        if (preset == null || "vanilla".equalsIgnoreCase(preset)) return argb | 0xFF000000;
        int tint = 0xFFFFFFFF;
        double amt = 0.28;
        String p = preset.toLowerCase();
        if ("sunset".equals(p)) { tint = lerpRgb(0x6B21A8, 0xFB923C, ny); amt = 0.36; }
        else if ("midnight".equals(p)) { tint = lerpRgb(0x090D24, 0x1E3A8A, ny); amt = 0.44; }
        else if ("crimson".equals(p)) { tint = lerpRgb(0x3B0712, 0xDC2626, ny); amt = 0.36; }
        else if ("emerald".equals(p)) { tint = lerpRgb(0x064E3B, 0x10B981, ny); amt = 0.32; }
        else if ("amethyst".equals(p)) { tint = lerpRgb(0x3B0764, 0xA855F7, ny); amt = 0.35; }
        int r = lerpI((argb >> 16) & 0xFF, (tint >> 16) & 0xFF, amt);
        int g = lerpI((argb >> 8) & 0xFF, (tint >> 8) & 0xFF, amt);
        int b = lerpI(argb & 0xFF, tint & 0xFF, amt);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public static boolean draw(GuiGraphicsExtractor g, Minecraft mc, String style, int sw, int sh,
                               float parX, float parY, int accent, double speed, double blur, double dim, String panoPreset) {
        if (g == null || mc == null) return false;
        ClientConfig cfg = ClientConfig.get();

        long nowNs = System.nanoTime();
        float dt = prevFrameNs == 0L ? 0.016F : Math.min(0.05F, Math.max(0.0005F, (nowNs - prevFrameNs) / 1_000_000_000.0F));
        prevFrameNs = nowNs;

        double spd = Math.max(0.0, Math.min(3.0, speed));
        animTimeSec += dt * spd;

        // Smooth camera parallax & screen-transition spring
        smoothParX += (parX - smoothParX) * Math.min(1.0F, dt * 10.0F);
        smoothParY += (parY - smoothParY) * Math.min(1.0F, dt * 10.0F);
        camYawDeg = (camYawDeg + dt * (spd * 6.0 + transYawVel)) % 360.0;
        transYawVel *= (float) Math.exp(-dt * 6.5);
        transFovOffset *= (float) Math.exp(-dt * 6.5);
        if (Math.abs(transYawVel) < 0.02F) transYawVel = 0.0F;
        if (Math.abs(transFovOffset) < 0.02F) transFovOffset = 0.0F;

        String st = (style == null || style.isEmpty()) ? "mc_panorama" : style.toLowerCase();
        if (st.startsWith("custom_bg_")) {
            try {
                int slot = Integer.parseInt(st.substring(10)) - 1;
                CustomBgManager.SceneData sd = CustomBgManager.loadSlot(slot);
                if (sd != null) {
                    double ySway = sd.yaw + smoothParX * 14.0 + Math.sin(animTimeSec * 0.25) * 8.0;
                    double pSway = Math.max(10.0, Math.min(82.0, sd.pitch - smoothParY * 6.0));
                    DioramaEngine.drawScene(g, mc, 0, 0, sw, sh, sd.chunks, sd.palette, sd.dimension, sd.targetX, sd.targetY, sd.targetZ, ySway, pSway, sd.dist, 60.0, sd.lightMode, true, (float) (ySway + 180.0));
                    if (dim > 0.01) g.fill(0, 0, sw, sh, ClientState.withAlpha(0xFF000000, (int) Math.round(dim * 255.0)));
                    return true;
                }
            } catch (Throwable ignored) {}
            st = "3d_overworld";
        }
        if ("3d_overworld".equals(st) || "3d_nether".equals(st) || "3d_end".equals(st)) {
            String dId = "3d_nether".equals(st) ? "minecraft:the_nether" : ("3d_end".equals(st) ? "minecraft:the_end" : "minecraft:overworld");
            Map<Long, DioramaEngine.Chunk3D> scene = TITLE_3D_CACHE.get(dId);
            if (scene == null && !title3dBaking) {
                title3dBaking = true;
                BAKER.submit(() -> {
                    try {
                        Map<Long, DioramaEngine.Chunk3D> built = MapEngine.buildTitleSeedScene(mc, dId, 260209L, 0, 0, 8);
                        synchronized (TITLE_3D_CACHE) { TITLE_3D_CACHE.put(dId, built); }
                        DioramaEngine.markDirty();
                    } finally { title3dBaking = false; }
                });
            }
            if (scene != null && !scene.isEmpty()) {
                double yOrb = camYawDeg + smoothParX * 12.0;
                double pOrb = Math.max(15.0, Math.min(48.0, 24.0 - smoothParY * 5.0));
                String owT = resolveOwTime(cfg); int lMode = "night".equalsIgnoreCase(owT) ? 3 : (("sunset".equalsIgnoreCase(owT) || "sunrise".equalsIgnoreCase(owT)) ? 2 : 1);
                DioramaEngine.drawScene(g, mc, 0, 0, sw, sh, scene, null, dId, 8.0, 72.0, 8.0, yOrb, pOrb, 54.0, 62.0, lMode, true, (float) (yOrb + 180.0));
                if (dim > 0.01) g.fill(0, 0, sw, sh, ClientState.withAlpha(0xFF000000, (int) Math.round(dim * 255.0)));
                return true;
            }
        }
        long nowMs = System.currentTimeMillis();

        if (isCubemapStyle(st)) {
            ensureCubemapReady(mc, st, cfg, panoPreset);
            CubemapData cube = activeCubemap;
            if (cube != null && nowMs - lastUploadMs >= 16L) {
                lastUploadMs = nowMs;
                double baseFov = Math.max(50.0, Math.min(115.0, cfg.getDouble("title_bg_fov", 82.0) + transFovOffset));
                double basePitch = Math.max(-45.0, Math.min(45.0, cfg.getDouble("title_bg_pitch", -4.0)));
                double yawRad = Math.toRadians(camYawDeg + smoothParX * 14.0);
                double pitchRad = Math.toRadians(basePitch - smoothParY * 9.0 + Math.sin(animTimeSec * 0.25) * 1.8);
                renderCubemapToBuffer(cube, yawRad, pitchRad, baseFov, sw / (double) Math.max(1, sh));
                if (blur > 0.02) {
                    boxBlur(BUF, TMP_BLUR, TEX_W, TEX_H, Math.max(1, Math.min(8, (int) Math.round(blur * 7.0))));
                }
                uploadBuffer();
            }
        } else {
            if (nowMs - lastUploadMs >= 16L) {
                lastUploadMs = nowMs;
                renderLegacyShaderToBuffer(st, animTimeSec, smoothParX, smoothParY, accent);
                if (blur > 0.02) {
                    boxBlur(BUF, TMP_BLUR, TEX_W, TEX_H, Math.max(1, Math.min(8, (int) Math.round(blur * 7.0))));
                }
                uploadBuffer();
            }
        }

        g.blit(GuiPipeline.TEXTURED, BG_TEX, 0, 0, 0.0F, 0.0F, sw, sh, TEX_W, TEX_H, TEX_W, TEX_H, 0xFFFFFFFF);
        draw3dParticles(g, st, sw, sh, accent);

        if (dim > 0.01) {
            g.fill(0, 0, sw, sh, ClientState.withAlpha(0xFF000000, (int) Math.round(dim * 255.0)));
        }
        return true;
    }

        private static void uploadBuffer() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        try (NativeImage ni = new NativeImage(NativeImage.Format.RGBA, TEX_W, TEX_H, true)) {
            for (int y = 0; y < TEX_H; y++) {
                int row = y * TEX_W;
                for (int x = 0; x < TEX_W; x++) ni.setPixel(x, y, BUF[row + x]);
            }
            bgRes = AetheriaTextures.replace(mc, BG_TEX, "aetheria_title_bg_hq", ni, true, bgRes);
        }
    }

    private static void renderCubemapToBuffer(CubemapData cube, double yawRad, double pitchRad, double fovDeg, double aspect) {
        double cosY = Math.cos(yawRad), sinY = Math.sin(yawRad);
        double cosP = Math.cos(pitchRad), sinP = Math.sin(pitchRad);
        double fx = sinY * cosP, fy = sinP, fz = -cosY * cosP;
        double rx = cosY, ry = 0.0, rz = sinY;
        double ux = -sinY * sinP, uy = cosP, uz = cosY * sinP;

        double tanHalf = Math.tan(Math.toRadians(fovDeg) * 0.5);
        double scaleX = tanHalf * aspect;
        double scaleY = tanHalf;

        int res = cube.res;
        int mask = res - 1;
        int[][] faces = cube.faces;
        float maxCoord = res - 1.001F;

        IntStream.range(0, 4).parallel().forEach(strip -> {
            int y0s = (strip * TEX_H) / 4, y1s = ((strip + 1) * TEX_H) / 4;
            for (int py = y0s; py < y1s; py++) {
            double ndcY = 1.0 - 2.0 * ((py + 0.5) / TEX_H);
            double vy = ndcY * scaleY;
            double bx = fx + ux * vy, by = fy + uy * vy, bz = fz + uz * vy;
            int rowOff = py * TEX_W;
            for (int px = 0; px < TEX_W; px++) {
                double ndcX = 2.0 * ((px + 0.5) / TEX_W) - 1.0;
                double vx = ndcX * scaleX;
                double dx = bx + rx * vx;
                double dy = by + ry * vx;
                double dz = bz + rz * vx;

                double ax = Math.abs(dx), ay = Math.abs(dy), az = Math.abs(dz);
                int f;
                double u, v, invM;
                if (az >= ax && az >= ay) {
                    invM = 1.0 / az;
                    if (dz < 0.0) { f = 0; u = dx * invM; v = -dy * invM; }
                    else          { f = 2; u = -dx * invM; v = -dy * invM; }
                } else if (ax >= ay) {
                    invM = 1.0 / ax;
                    if (dx > 0.0) { f = 1; u = dz * invM; v = -dy * invM; }
                    else          { f = 3; u = -dz * invM; v = -dy * invM; }
                } else {
                    invM = 1.0 / ay;
                    if (dy > 0.0) { f = 4; u = dx * invM; v = -dz * invM; }
                    else          { f = 5; u = dx * invM; v = dz * invM; }
                }

                float fu = (float) ((u + 1.0) * 0.5) * maxCoord;
                float fv = (float) ((v + 1.0) * 0.5) * maxCoord;
                int x0 = (int) fu, y0 = (int) fv;
                int x1 = Math.min(mask, x0 + 1), y1 = Math.min(mask, y0 + 1);
                float tx = fu - x0, ty = fv - y0;

                int[] face = faces[f];
                int c00 = face[y0 * res + x0], c10 = face[y0 * res + x1];
                int c01 = face[y1 * res + x0], c11 = face[y1 * res + x1];

                int r = bilerp((c00 >> 16) & 0xFF, (c10 >> 16) & 0xFF, (c01 >> 16) & 0xFF, (c11 >> 16) & 0xFF, tx, ty);
                int g = bilerp((c00 >> 8) & 0xFF, (c10 >> 8) & 0xFF, (c01 >> 8) & 0xFF, (c11 >> 8) & 0xFF, tx, ty);
                int b = bilerp(c00 & 0xFF, c10 & 0xFF, c01 & 0xFF, c11 & 0xFF, tx, ty);
                BUF[rowOff + px] = 0xFF000000 | (r << 16) | (g << 8) | b;
            }
            }
        });
    }

    private static int bilerp(int c00, int c10, int c01, int c11, float tx, float ty) {
        float top = c00 + (c10 - c00) * tx;
        float bot = c01 + (c11 - c01) * tx;
        return Math.round(top + (bot - top) * ty);
    }

    private static CubemapData bakeProceduralCubemap(int res, String st, String owTime, double owClouds, double owFog,
                                                     String nBiome, double nLava, double nFog,
                                                     String eTheme, double eCryst, double eNeb) {
        int[][] faces = new int[6][res * res];
        for (int f = 0; f < 6; f++) {
            int[] arr = faces[f];
            for (int py = 0; py < res; py++) {
                double v = 2.0 * ((py + 0.5) / res) - 1.0;
                for (int px = 0; px < res; px++) {
                    double u = 2.0 * ((px + 0.5) / res) - 1.0;
                    double dx, dy, dz;
                    if (f == 0)      { dx = u;    dy = -v;   dz = -1.0; }
                    else if (f == 1) { dx = 1.0;  dy = -v;   dz = u; }
                    else if (f == 2) { dx = -u;   dy = -v;   dz = 1.0; }
                    else if (f == 3) { dx = -1.0; dy = -v;   dz = -u; }
                    else if (f == 4) { dx = u;    dy = 1.0;  dz = -v; }
                    else             { dx = u;    dy = -1.0; dz = v; }

                    double invLen = 1.0 / Math.sqrt(dx * dx + dy * dy + dz * dz);
                    dx *= invLen; dy *= invLen; dz *= invLen;

                    int col;
                    if ("3d_nether".equals(st)) col = raymarchNether3D(dx, dy, dz, nBiome, nLava, nFog);
                    else if ("3d_end".equals(st)) col = raymarchEnd3D(dx, dy, dz, eTheme, eCryst, eNeb);
                    else if ("3d_aurora_peaks".equals(st)) col = raymarchOverworld3D(dx, dy, dz, "night", 0.2, 0.45, true);
                    else col = raymarchOverworld3D(dx, dy, dz, owTime, owClouds, owFog, false);
                    arr[py * res + px] = col;
                }
            }
        }
        return new CubemapData(res, faces);
    }

    // ==================== 3D OVERWORLD VOXEL RAYMARCHER ====================
    private static int raymarchOverworld3D(double dx, double dy, double dz, String timeMode, double cloudAmt, double fogAmt, boolean auroraMode) {
        String tm = timeMode == null ? "day" : timeMode.toLowerCase();
        double sunX, sunY, sunZ;
        int skyZen, skyHor, sunCol;
        boolean night = "night".equals(tm);
        if ("sunrise".equals(tm)) {
            sunX = 0.72; sunY = 0.16; sunZ = -0.67;
            skyZen = 0x1E295A; skyHor = 0xFB923C; sunCol = 0xFDE047;
        } else if ("sunset".equals(tm)) {
            sunX = -0.68; sunY = 0.14; sunZ = -0.72;
            skyZen = 0x2E1065; skyHor = 0xF97316; sunCol = 0xFDBA74;
        } else if (night) {
            sunX = 0.45; sunY = 0.48; sunZ = -0.75;
            skyZen = 0x050816; skyHor = 0x172554; sunCol = 0xE2E8F0;
        } else {
            sunX = 0.52; sunY = 0.56; sunZ = -0.64;
            skyZen = 0x2563EB; skyHor = 0x93C5FD; sunCol = 0xFEF08A;
        }
        double sl = 1.0 / Math.sqrt(sunX * sunX + sunY * sunY + sunZ * sunZ);
        sunX *= sl; sunY *= sl; sunZ *= sl;

        // Sky base color
        double skyT = Math.pow(1.0 - Math.max(0.0, dy), 2.1);
        double sr = lerpD((skyZen >> 16) & 0xFF, (skyHor >> 16) & 0xFF, skyT);
        double sg = lerpD((skyZen >> 8) & 0xFF, (skyHor >> 8) & 0xFF, skyT);
        double sb = lerpD(skyZen & 0xFF, skyHor & 0xFF, skyT);

        // Sun / Moon disc & scatter
        double sunDot = Math.max(0.0, dx * sunX + dy * sunY + dz * sunZ);
        double disc = smoothstep(0.9965, 0.9985, sunDot);
        double glow = Math.pow(sunDot, 16.0) * (night ? 0.25 : 0.55);
        sr = lerpD(sr, (sunCol >> 16) & 0xFF, Math.min(1.0, disc + glow));
        sg = lerpD(sg, (sunCol >> 8) & 0xFF, Math.min(1.0, disc + glow));
        sb = lerpD(sb, sunCol & 0xFF, Math.min(1.0, disc + glow));

        if (night && dy > 0.02) {
            double star = hash3((int) Math.floor(dx * 160), (int) Math.floor(dy * 160), (int) Math.floor(dz * 160));
            if (star > 0.993) {
                double bri = (star - 0.993) * 140.0 * Math.min(1.0, dy * 4.0);
                sr += bri * 220; sg += bri * 235; sb += bri * 255;
            }
        }
        if (auroraMode && dy > 0.04 && dy < 0.65) {
            double aw = Math.sin(dx * 5.0 + dz * 3.0) * 0.12 + 0.26;
            double band = Math.exp(-Math.pow((dy - aw) * 9.0, 2.0));
            sr += band * 25; sg += band * 195; sb += band * 155;
        }

        // Volumetric 3D blocky Minecraft clouds plane at y = 26
        double camY = 9.0;
        if (dy > 0.03 && cloudAmt > 0.02) {
            double ct = (26.0 - camY) / dy;
            if (ct > 0.0 && ct < 180.0) {
                double cx = dx * ct, cz = dz * ct;
                int cbx = (int) Math.floor(cx * 0.25), cbz = (int) Math.floor(cz * 0.25);
                double cn = valueNoise2D(cbx * 0.35 + 4.1, cbz * 0.35 - 2.7);
                if (cn > (1.0 - cloudAmt * 0.52)) {
                    double fade = Math.exp(-ct * 0.008) * Math.min(1.0, dy * 6.0);
                    double cLight = night ? 0.35 : 0.96;
                    sr = lerpD(sr, 248 * cLight, fade * 0.85);
                    sg = lerpD(sg, 250 * cLight, fade * 0.85);
                    sb = lerpD(sb, 255 * cLight, fade * 0.85);
                }
            }
        }

        // Raymarch 3D Voxel Terrain using fast DDA
        double ox = 0.5, oy = camY, oz = 0.5;
        int bx = 0, by = (int) Math.floor(oy), bz = 0;
        int stepX = dx >= 0 ? 1 : -1, stepY = dy >= 0 ? 1 : -1, stepZ = dz >= 0 ? 1 : -1;
        double tDeltaX = Math.abs(dx) < 1e-6 ? 1e9 : Math.abs(1.0 / dx);
        double tDeltaY = Math.abs(dy) < 1e-6 ? 1e9 : Math.abs(1.0 / dy);
        double tDeltaZ = Math.abs(dz) < 1e-6 ? 1e9 : Math.abs(1.0 / dz);
        double tMaxX = dx >= 0 ? ((bx + 1.0 - ox) * tDeltaX) : ((ox - bx) * tDeltaX);
        double tMaxY = dy >= 0 ? ((by + 1.0 - oy) * tDeltaY) : ((oy - by) * tDeltaY);
        double tMaxZ = dz >= 0 ? ((bz + 1.0 - oz) * tDeltaZ) : ((oz - bz) * tDeltaZ);

        double hitT = -1.0;
        int nx = 0, ny = 0, nz = 0;
        int hitBlock = 0; // 1=grass, 2=dirt, 3=stone, 4=sand, 5=snow, 6=log, 7=leaves, 8=water
        int waterDepth = 0;

        for (int step = 0; step < 120; step++) {
            double dist = Math.min(tMaxX, Math.min(tMaxY, tMaxZ));
            if (dist > 82.0) break;
            if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
                hitT = tMaxX; tMaxX += tDeltaX; bx += stepX; nx = -stepX; ny = 0; nz = 0;
            } else if (tMaxY <= tMaxZ) {
                hitT = tMaxY; tMaxY += tDeltaY; by += stepY; nx = 0; ny = -stepY; nz = 0;
            } else {
                hitT = tMaxZ; tMaxZ += tDeltaZ; bz += stepZ; nx = 0; ny = 0; nz = -stepZ;
            }
            if (hitT < 3.5) continue;

            int th = owTerrainHeight(bx, bz);
            if (by <= th) {
                if (by > 13) hitBlock = 5;
                else if (by == th && th <= 1) hitBlock = 4;
                else if (by == th) hitBlock = 1;
                else if (by >= th - 2) hitBlock = 2;
                else hitBlock = 3;
                break;
            }
            if (by <= 0 && hitBlock == 0 && th < 0) {
                hitBlock = 8;
                waterDepth = Math.min(8, -th);
                break;
            }
            // Check 3D Voxel Trees on flat-ish grass cells
            if (by > th && by <= th + 6 && th >= 2 && th <= 11) {
                int treeType = owTreeVoxel(bx, by, bz);
                if (treeType != 0) {
                    hitBlock = treeType;
                    break;
                }
            }
        }

        if (hitBlock == 0) {
            return packRgb(sr, sg, sb);
        }

        // Micro-voxel face texture variation
        double hx = ox + dx * hitT, hy = oy + dy * hitT, hz = oz + dz * hitT;
        int tx = (int) Math.floor((Math.abs(nx) > 0 ? hz : hx) * 4.0);
        int ty = (int) Math.floor((Math.abs(ny) > 0 ? hz : hy) * 4.0);
        double grain = (hash2(tx + bx * 7, ty + bz * 13) - 0.5) * 20.0;

        double br = 128, bg = 128, bb = 128;
        if (hitBlock == 1) {
            if (ny > 0) { br = 94 + grain; bg = 168 + grain; bb = 68 + grain * 0.5; }
            else { br = 126 + grain; bg = 90 + grain * 0.7; bb = 62 + grain * 0.5; }
        } else if (hitBlock == 2) {
            br = 122 + grain; bg = 86 + grain * 0.7; bb = 58 + grain * 0.5;
        } else if (hitBlock == 3) {
            br = 118 + grain; bg = 120 + grain; bb = 126 + grain;
        } else if (hitBlock == 4) {
            br = 219 + grain * 0.6; bg = 204 + grain * 0.6; bb = 152 + grain * 0.5;
        } else if (hitBlock == 5) {
            br = 242 + grain * 0.3; bg = 246 + grain * 0.3; bb = 252 + grain * 0.2;
        } else if (hitBlock == 6) {
            br = 104 + grain * 0.8; bg = 78 + grain * 0.6; bb = 48 + grain * 0.4;
        } else if (hitBlock == 7) {
            br = 60 + grain * 1.1; bg = 138 + grain * 1.1; bb = 48 + grain * 0.6;
        } else if (hitBlock == 8) {
            // Reflective water surface
            double wFactor = Math.max(0.45, 1.0 - waterDepth * 0.08);
            br = 36 * wFactor; bg = 108 * wFactor; bb = 198 * wFactor;
            double fresnel = 0.25 + 0.55 * Math.pow(1.0 - Math.max(0.0, -dy), 3.0);
            br = lerpD(br, sr, fresnel); bg = lerpD(bg, sg, fresnel); sb = lerpD(bb, sb, fresnel);
            double spec = Math.pow(Math.max(0.0, dx * sunX - dy * sunY + dz * sunZ), 40.0);
            br += spec * 180; bg += spec * 180; bb = sb + spec * 150;
        }

        if (hitBlock != 8) {
            double nDot = Math.max(0.0, nx * sunX + ny * sunY + nz * sunZ);
            double faceShade = (ny > 0) ? 1.0 : (ny < 0 ? 0.55 : (Math.abs(nx) > 0 ? 0.78 : 0.86));
            double amb = night ? 0.32 : 0.52;
            double light = (amb + nDot * (night ? 0.35 : 0.65)) * faceShade;
            br *= light; bg *= light; bb = bb * light;
        }

        double fogT = Math.min(1.0, (1.0 - Math.exp(-hitT * (0.012 + fogAmt * 0.025))) * (0.65 + fogAmt * 0.35));
        return packRgb(lerpD(br, sr, fogT), lerpD(bg, sg, fogT), lerpD(bb, sb, fogT));
    }

    private static int owTerrainHeight(int bx, int bz) {
        double dist = Math.hypot(bx, bz);
        double n1 = valueNoise2D(bx * 0.045, bz * 0.045);
        double n2 = valueNoise2D(bx * 0.11 + 19.3, bz * 0.11 - 7.1);
        double mtn = Math.max(0.0, (dist - 16.0) * 0.032) * valueNoise2D(bx * 0.055 - 8.4, bz * 0.055 + 12.2);
        double h = (n1 * 10.0 + n2 * 4.0 + mtn * 14.0) - 4.0;
        if (dist < 10.0) h = Math.min(h, -1.0 + dist * 0.25);
        return (int) Math.round(h);
    }

    private static int owTreeVoxel(int bx, int by, int bz) {
        int gx = Math.floorDiv(bx, 7), gz = Math.floorDiv(bz, 7);
        if (Math.abs(gx) <= 1 && Math.abs(gz) <= 1) return 0;
        if (hash2(gx * 31, gz * 17) < 0.64) return 0;
        int tx = gx * 7 + 3 + (int) Math.floor(hash2(gx, gz + 5) * 2.0);
        int tz = gz * 7 + 3 + (int) Math.floor(hash2(gx + 9, gz) * 2.0);
        int ground = owTerrainHeight(tx, tz);
        if (ground < 2 || ground > 11) return 0;
        int relY = by - ground;
        if (relY < 1 || relY > 6) return 0;
        if (bx == tx && bz == tz && relY <= 4) return 6;
        int adx = Math.abs(bx - tx), adz = Math.abs(bz - tz);
        if (relY >= 3 && relY <= 4 && adx <= 2 && adz <= 2 && !(adx == 2 && adz == 2)) return 7;
        if (relY >= 5 && adx <= 1 && adz <= 1 && !(relY == 6 && adx == 1 && adz == 1)) return 7;
        return 0;
    }

    // ==================== 3D NETHER CAVERN RAYMARCHER ====================
    private static int raymarchNether3D(double dx, double dy, double dz, String mood, double lavaGlow, double fogAmt) {
        String m = mood == null ? "crimson" : mood.toLowerCase();
        int fogR = 54, fogG = 14, fogB = 16;
        int rockR = 112, rockG = 42, rockB = 40;
        int topR = 152, topG = 34, topB = 42;
        if ("soul".equals(m)) {
            fogR = 18; fogG = 42; fogB = 54; rockR = 72; rockG = 60; rockB = 56; topR = 45; topG = 212; topB = 191;
        } else if ("basalt".equals(m)) {
            fogR = 38; fogG = 38; fogB = 46; rockR = 66; rockG = 68; rockB = 76; topR = 96; topG = 98; topB = 112;
        } else if ("warped".equals(m)) {
            fogR = 16; fogG = 48; fogB = 50; rockR = 76; rockG = 44; rockB = 52; topR = 20; topG = 184; topB = 166;
        }

        double ox = 0.5, oy = 3.0, oz = 0.5;
        int bx = 0, by = 3, bz = 0;
        int stepX = dx >= 0 ? 1 : -1, stepY = dy >= 0 ? 1 : -1, stepZ = dz >= 0 ? 1 : -1;
        double tDeltaX = Math.abs(dx) < 1e-6 ? 1e9 : Math.abs(1.0 / dx);
        double tDeltaY = Math.abs(dy) < 1e-6 ? 1e9 : Math.abs(1.0 / dy);
        double tDeltaZ = Math.abs(dz) < 1e-6 ? 1e9 : Math.abs(1.0 / dz);
        double tMaxX = dx >= 0 ? ((bx + 1.0 - ox) * tDeltaX) : ((ox - bx) * tDeltaX);
        double tMaxY = dy >= 0 ? ((by + 1.0 - oy) * tDeltaY) : ((oy - by) * tDeltaY);
        double tMaxZ = dz >= 0 ? ((bz + 1.0 - oz) * tDeltaZ) : ((oz - bz) * tDeltaZ);

        double hitT = 76.0;
        int nx = 0, ny = 0, nz = 0;
        int hitType = 0; // 1=netherrack, 2=top biome block, 3=glowstone, 4=lava, 5=nether_brick fortress

        for (int step = 0; step < 110; step++) {
            double dist = Math.min(tMaxX, Math.min(tMaxY, tMaxZ));
            if (dist > 74.0) break;
            if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
                hitT = tMaxX; tMaxX += tDeltaX; bx += stepX; nx = -stepX; ny = 0; nz = 0;
            } else if (tMaxY <= tMaxZ) {
                hitT = tMaxY; tMaxY += tDeltaY; by += stepY; nx = 0; ny = -stepY; nz = 0;
            } else {
                hitT = tMaxZ; tMaxZ += tDeltaZ; bz += stepZ; nx = 0; ny = 0; nz = -stepZ;
            }
            if (hitT < 3.5) continue;

            // Distant Nether Fortress Bridge (z in 24..28)
            if (bz >= 24 && bz <= 28 && Math.abs(bx) <= 34) {
                if (by >= 4 && by <= 6) { hitType = 5; break; }
                if (by < 4 && by >= -8 && (Math.floorMod(bx, 9) <= 1)) { hitType = 5; break; }
            }

            double nFloor = valueNoise2D(bx * 0.065, bz * 0.065) * 14.0 - 11.0;
            double nCeil = 16.0 + valueNoise2D(bx * 0.06 + 11.0, bz * 0.06 - 5.0) * 10.0;
            double pVal = valueNoise2D(bx * 0.09 - 3.2, bz * 0.09 + 7.4);
            boolean pillar = Math.hypot(bx, bz) > 10.0 && pVal > 0.77;

            int floorH = (int) Math.round(nFloor);
            int ceilH = (int) Math.round(nCeil);
            if (pillar || by <= floorH || by >= ceilH) {
                if (by >= ceilH && hash3(bx >> 1, by >> 1, bz >> 1) > 0.89) hitType = 3;
                else if (by == floorH && by > -6) hitType = 2;
                else hitType = 1;
                break;
            }
            if (by <= -7) {
                hitType = 4;
                break;
            }
        }

        if (hitType == 0) {
            return packRgb(fogR, fogG, fogB);
        }

        double hx = ox + dx * hitT, hy = oy + dy * hitT, hz = oz + dz * hitT;
        int tx = (int) Math.floor((Math.abs(nx) > 0 ? hz : hx) * 4.0);
        int ty = (int) Math.floor((Math.abs(ny) > 0 ? hz : hy) * 4.0);
        double grain = (hash2(tx + bx * 5, ty + bz * 11) - 0.5) * 24.0;

        double br = rockR, bg = rockG, bb = rockB;
        if (hitType == 4) {
            double mag = valueNoise2D(hx * 0.55, hz * 0.55);
            double boost = 0.65 + lavaGlow * 0.55;
            br = (210 + mag * 45) * boost;
            bg = (68 + mag * 135) * boost;
            bb = (12 + mag * 35) * boost;
        } else if (hitType == 3) {
            br = 252 + grain * 0.2; bg = 216 + grain * 0.4; bb = 95 + grain * 0.4;
        } else if (hitType == 5) {
            double shade = ny > 0 ? 0.95 : (Math.abs(nx) > 0 ? 0.78 : 0.88);
            br = (58 + grain * 0.5) * shade; bg = (32 + grain * 0.3) * shade; bb = (38 + grain * 0.3) * shade;
        } else {
            double baseR = hitType == 2 ? topR : rockR;
            double baseG = hitType == 2 ? topG : rockG;
            double baseB = hitType == 2 ? topB : rockB;
            double bounce = (ny < 0 ? 1.15 : (ny > 0 ? 0.85 : 0.95)) * (0.72 + lavaGlow * 0.35);
            br = (baseR + grain) * bounce + (ny <= 0 ? 28 * lavaGlow : 0);
            bg = (baseG + grain * 0.6) * bounce + (ny <= 0 ? 10 * lavaGlow : 0);
            bb = (baseB + grain * 0.6) * bounce;
        }

        double fogT = Math.min(1.0, (1.0 - Math.exp(-hitT * (0.018 + fogAmt * 0.032))) * (0.70 + fogAmt * 0.30));
        return packRgb(lerpD(br, fogR, fogT), lerpD(bg, fogG, fogT), lerpD(bb, fogB, fogT));
    }

    // ==================== 3D THE END VOID RAYMARCHER ====================
    private static int raymarchEnd3D(double dx, double dy, double dz, String theme, double crystGlow, double nebAmt) {
        String th = theme == null ? "classic" : theme.toLowerCase();
        int nebR = 92, nebG = 32, nebB = 148;
        int crR = 232, crG = 121, crB = 249;
        if ("chorus".equals(th)) {
            nebR = 136; nebG = 28; nebB = 120; crR = 244; crG = 114; crB = 182;
        } else if ("ender".equals(th)) {
            nebR = 20; nebG = 88; nebB = 112; crR = 34; crG = 211; crB = 238;
        }

        // Swirling End Void sky + stars
        double neb = valueNoise2D(dx * 3.8 + dy * 2.1, dz * 3.8 - dy * 1.9);
        double neb2 = valueNoise2D(dx * 7.5 - 4.0, dz * 7.5 + 2.5);
        double nPow = Math.pow(neb * 0.65 + neb2 * 0.35, 1.8) * nebAmt;
        double sr = 8 + nPow * nebR;
        double sg = 6 + nPow * nebG;
        double sb = 16 + nPow * nebB;

        double star = hash3((int) Math.floor(dx * 150), (int) Math.floor(dy * 150), (int) Math.floor(dz * 150));
        if (star > (0.996 - nebAmt * 0.004)) {
            double bri = 180 + (star - 0.99) * 500;
            sr += bri * 0.9; sg += bri * 0.85; sb += bri;
        }

        double ox = 0.5, oy = 6.0, oz = 0.5;
        int bx = 0, by = 6, bz = 0;
        int stepX = dx >= 0 ? 1 : -1, stepY = dy >= 0 ? 1 : -1, stepZ = dz >= 0 ? 1 : -1;
        double tDeltaX = Math.abs(dx) < 1e-6 ? 1e9 : Math.abs(1.0 / dx);
        double tDeltaY = Math.abs(dy) < 1e-6 ? 1e9 : Math.abs(1.0 / dy);
        double tDeltaZ = Math.abs(dz) < 1e-6 ? 1e9 : Math.abs(1.0 / dz);
        double tMaxX = dx >= 0 ? ((bx + 1.0 - ox) * tDeltaX) : ((ox - bx) * tDeltaX);
        double tMaxY = dy >= 0 ? ((by + 1.0 - oy) * tDeltaY) : ((oy - by) * tDeltaY);
        double tMaxZ = dz >= 0 ? ((bz + 1.0 - oz) * tDeltaZ) : ((oz - bz) * tDeltaZ);

        double hitT = -1.0;
        int nx = 0, ny = 0, nz = 0;
        int hitType = 0; // 1=endstone, 2=obsidian pillar, 3=end crystal, 4=chorus/purpur

        for (int step = 0; step < 115; step++) {
            double dist = Math.min(tMaxX, Math.min(tMaxY, tMaxZ));
            if (dist > 82.0) break;
            if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
                hitT = tMaxX; tMaxX += tDeltaX; bx += stepX; nx = -stepX; ny = 0; nz = 0;
            } else if (tMaxY <= tMaxZ) {
                hitT = tMaxY; tMaxY += tDeltaY; by += stepY; nx = 0; ny = -stepY; nz = 0;
            } else {
                hitT = tMaxZ; tMaxZ += tDeltaZ; bz += stepZ; nx = 0; ny = 0; nz = -stepZ;
            }
            if (hitT < 3.5) continue;

            // Ring of 8 Obsidian Pillars at radius 26
            for (int p = 0; p < 8; p++) {
                double ang = p * (Math.PI * 0.25);
                int px = (int) Math.round(Math.cos(ang) * 26.0);
                int pz = (int) Math.round(Math.sin(ang) * 26.0);
                int ph = 11 + (p % 3) * 4;
                if (Math.abs(bx - px) <= 1 && Math.abs(bz - pz) <= 1) {
                    if (by >= -4 && by <= ph) { hitType = 2; break; }
                    if (bx == px && bz == pz && by >= ph + 2 && by <= ph + 3 && crystGlow > 0.05) { hitType = 3; break; }
                }
            }
            if (hitType != 0) break;

            // Central & Outer Floating End Islands
            double rDist = Math.hypot(bx, bz);
            double islN = valueNoise2D(bx * 0.075 + 2.1, bz * 0.075 - 3.4);
            boolean inMain = rDist < 31.0;
            boolean inOuter = rDist > 42.0 && islN > 0.56;
            if (inMain || inOuter) {
                int topY = (int) Math.round(valueNoise2D(bx * 0.09, bz * 0.09) * 4.0 - 2.0);
                int botY = topY - (int) Math.round(4.0 + valueNoise2D(bx * 0.14 + 5.0, bz * 0.14) * 5.0);
                if (by <= topY && by >= botY) {
                    hitType = 1;
                    break;
                }
                if (inOuter && by > topY && by <= topY + 5 && Math.floorMod(bx, 11) == 0 && Math.floorMod(bz, 11) == 0) {
                    hitType = 4;
                    break;
                }
            }
        }

        if (hitType == 0) {
            return packRgb(sr, sg, sb);
        }

        double hx = ox + dx * hitT, hy = oy + dy * hitT, hz = oz + dz * hitT;
        int tx = (int) Math.floor((Math.abs(nx) > 0 ? hz : hx) * 4.0);
        int ty = (int) Math.floor((Math.abs(ny) > 0 ? hz : hy) * 4.0);
        double grain = (hash2(tx + bx * 5, ty + bz * 13) - 0.5) * 18.0;

        double br = 220, bg = 210, bb = 158;
        if (hitType == 1) {
            double shade = ny > 0 ? 1.0 : (ny < 0 ? 0.45 : (Math.abs(nx) > 0 ? 0.72 : 0.82));
            br = (224 + grain) * shade;
            bg = (214 + grain) * shade;
            bb = (158 + grain * 0.8) * shade;
        } else if (hitType == 2) {
            double shade = ny > 0 ? 0.95 : (Math.abs(nx) > 0 ? 0.75 : 0.85);
            br = (28 + grain * 0.4) * shade + crR * 0.06 * crystGlow;
            bg = (18 + grain * 0.3) * shade + crG * 0.04 * crystGlow;
            bb = (44 + grain * 0.5) * shade + crB * 0.08 * crystGlow;
        } else if (hitType == 3) {
            br = crR * (0.75 + crystGlow * 0.4);
            bg = crG * (0.75 + crystGlow * 0.4);
            bb = crB * (0.75 + crystGlow * 0.4);
        } else {
            double shade = ny > 0 ? 1.0 : 0.75;
            br = (168 + grain) * shade; bg = (108 + grain * 0.7) * shade; bb = (176 + grain) * shade;
        }

        double fogT = Math.min(1.0, (1.0 - Math.exp(-hitT * 0.015)) * 0.78);
        return packRgb(lerpD(br, sr, fogT), lerpD(bg, sg, fogT), lerpD(bb, sb, fogT));
    }

    // ==================== LEGACY 2D SHADER PRESETS ====================
    private static void renderLegacyShaderToBuffer(String st, double t, float parX, float parY, int accent) {
        int accR = (accent >> 16) & 0xFF, accG = (accent >> 8) & 0xFF, accB = accent & 0xFF;
        if ("3d_voxel_sunset".equals(st) || "grid".equals(st)) {
            boolean sunset = "3d_voxel_sunset".equals(st);
            int topR = sunset ? 0x3B : 0x09, topG = sunset ? 0x07 : 0x0D, topB = sunset ? 0x64 : 0x1E;
            int botR = sunset ? 0xFB : 0x26, botG = sunset ? 0x92 : 0x10, botB = sunset ? 0x3C : 0x3A;
            double hz = 0.55 - parY * 0.03;
            for (int y = 0; y < TEX_H; y++) {
                double ny = y / (double) TEX_H;
                for (int x = 0; x < TEX_W; x++) {
                    double nx = x / (double) TEX_W;
                    double r, g, b;
                    if (ny < hz) {
                        double skyT = ny / Math.max(0.01, hz);
                        r = lerpD(topR, botR, skyT); g = lerpD(topG, botG, skyT); b = lerpD(topB, botB, skyT);
                        double dx = (nx - (0.5 - parX * 0.03)) * (TEX_W / (double) TEX_H), dy = ny - (hz - 0.10);
                        double dSun = Math.sqrt(dx * dx + dy * dy);
                        double sunGlow = Math.exp(-dSun * 8.0) * 0.45 + smoothstep(0.145, 0.135, dSun) * (ny > hz - 0.12 && ((int) (ny * 75) % 2 == 0) ? 0.35 : 0.85);
                        int sr = sunset ? 253 : accR, sg = sunset ? 224 : accG, sb = sunset ? 71 : accB;
                        r = lerpD(r, sr, Math.min(1.0, sunGlow)); g = lerpD(g, sg, Math.min(1.0, sunGlow)); b = lerpD(b, sb, Math.min(1.0, sunGlow));
                    } else {
                        double depth = (ny - hz) / Math.max(0.01, 1.0 - hz);
                        double z = 1.0 / Math.max(0.04, depth);
                        double gx = (nx - 0.5 + parX * 0.03) * z * 1.8;
                        double gz = z * 0.8 + t * 1.6;
                        double fx = Math.abs((gx - Math.floor(gx)) - 0.5);
                        double fz = Math.abs((gz - Math.floor(gz)) - 0.5);
                        double line = Math.max(smoothstep(0.045, 0.015, Math.abs(fx - 0.5)), smoothstep(0.06, 0.015, Math.abs(fz - 0.5)));
                        double fade = smoothstep(0.0, 0.18, depth);
                        int gr = sunset ? 249 : accR, gg = sunset ? 115 : accG, gb = sunset ? 22 : accB;
                        r = lerpD(18, gr, line * fade * 0.75); g = lerpD(10, gg, line * fade * 0.75); b = lerpD(28, gb, line * fade * 0.75);
                    }
                    BUF[y * TEX_W + x] = packRgb(r, g, b);
                }
            }
        } else if ("starfield".equals(st) || "3d_prism_field".equals(st)) {
            for (int y = 0; y < TEX_H; y++) {
                double ny = y / (double) TEX_H;
                for (int x = 0; x < TEX_W; x++) {
                    double nx = x / (double) TEX_W;
                    double d1 = Math.hypot(nx - (0.30 - parX * 0.04), ny - (0.35 - parY * 0.04));
                    double d2 = Math.hypot(nx - (0.72 + parX * 0.04), ny - (0.65 + parY * 0.04));
                    double g1 = Math.exp(-d1 * 3.8) * 0.28, g2 = Math.exp(-d2 * 3.8) * 0.24;
                    BUF[y * TEX_W + x] = packRgb(10 + g1 * accR + g2 * 140, 12 + g1 * accG + g2 * 70, 26 + g1 * accB + g2 * 235);
                }
            }
        } else if ("aurora".equals(st)) {
            for (int y = 0; y < TEX_H; y++) {
                double ny = y / (double) TEX_H;
                for (int x = 0; x < TEX_W; x++) {
                    double nx = x / (double) TEX_W;
                    double w1 = 0.30 + Math.sin(nx * 5.2 + t * 0.85) * 0.07 - parY * 0.03;
                    double w2 = 0.40 + Math.cos(nx * 4.4 - t * 0.65) * 0.06 - parY * 0.02;
                    double a1 = Math.exp(-Math.pow((ny - w1) * 11.0, 2.0)) * 0.55;
                    double a2 = Math.exp(-Math.pow((ny - w2) * 10.0, 2.0)) * 0.42;
                    BUF[y * TEX_W + x] = packRgb(8 + a1 * 20 + a2 * 135, 16 + a1 * 210 + a2 * 85, 34 + a1 * 165 + a2 * 225);
                }
            }
        } else if ("embers".equals(st)) {
            for (int y = 0; y < TEX_H; y++) {
                double ny = y / (double) TEX_H;
                double lavaGlow = Math.pow(ny, 2.4);
                int col = packRgb(lerpD(26, 130, lavaGlow) + Math.sin(ny * 8.0 + t * 2.0) * 8.0, lerpD(8, 36, lavaGlow), lerpD(12, 16, lavaGlow));
                Arrays.fill(BUF, y * TEX_W, (y + 1) * TEX_W, col);
            }
        } else if ("mc_deepdark".equals(st)) {
            for (int y = 0; y < TEX_H; y++) {
                double ny = y / (double) TEX_H;
                for (int x = 0; x < TEX_W; x++) {
                    double nx = x / (double) TEX_W;
                    double pulse = 0.5 + 0.5 * Math.sin(Math.hypot(nx - 0.5, ny - 0.5) * 18.0 - t * 2.5);
                    BUF[y * TEX_W + x] = packRgb(6 + ny * 6 + pulse * 8, 18 + ny * 22 + pulse * 26, 28 + ny * 28 + pulse * 30);
                }
            }
        } else if ("mc_daynight".equals(st)) {
            double ang = t * 0.22;
            float dayF = 0.5F + 0.5F * (float) Math.sin(ang);
            double topR = lerpD(0x0A, 0x1D, dayF), topG = lerpD(0x10, 0x4E, dayF), topB = lerpD(0x26, 0xD8, dayF);
            double botR = lerpD(0x1E, 0x60, dayF), botG = lerpD(0x29, 0xA5, dayF), botB = lerpD(0x3B, 0xFA, dayF);
            double sx = 0.5 + Math.cos(ang) * 0.38 - parX * 0.02, sy = 0.85 - Math.sin(ang) * 0.55 - parY * 0.02;
            for (int y = 0; y < TEX_H; y++) {
                double ny = y / (double) TEX_H;
                double bR = lerpD(topR, botR, ny), bG = lerpD(topG, botG, ny), bB = lerpD(topB, botB, ny);
                for (int x = 0; x < TEX_W; x++) {
                    double nx = x / (double) TEX_W, r = bR, g = bG, b = bB;
                    if (sy < 0.92) {
                        double ds = Math.hypot((nx - sx) * (TEX_W / (double) TEX_H), ny - sy);
                        double sg = Math.exp(-ds * 7.0) * 0.5 + smoothstep(0.055, 0.045, ds) * 0.85;
                        r = lerpD(r, 253, Math.min(1.0, sg)); g = lerpD(g, 224, Math.min(1.0, sg)); b = lerpD(b, 71, Math.min(1.0, sg));
                    }
                    double hill = 0.83 - Math.sin((nx + parX * 0.02) * 7.0) * 0.05 - Math.cos((nx + parX * 0.02) * 16.0) * 0.02;
                    if (ny > hill) {
                        double f = smoothstep(hill, hill + 0.015, ny);
                        r = lerpD(r, 15, f); g = lerpD(g, 23, f); b = lerpD(b, 42, f);
                    }
                    BUF[y * TEX_W + x] = packRgb(r, g, b);
                }
            }
        } else {
            for (int y = 0; y < TEX_H; y++) {
                double ny = y / (double) TEX_H;
                double baseR = lerpD(0x0B, 0x16, ny), baseG = lerpD(0x0F, 0x1E, ny), baseB = lerpD(0x1E, 0x38, ny);
                for (int x = 0; x < TEX_W; x++) {
                    double nx = x / (double) TEX_W, r = baseR, g = baseG, b = baseB;
                    for (int w = 0; w < 4; w++) {
                        double wy = 0.42 + w * 0.08 + Math.sin(nx * 4.5 + t * (0.9 + w * 0.25) + w) * 0.065 + Math.cos(nx * 2.8 - t * 0.6) * 0.03 - parY * 0.03;
                        double amt = Math.exp(-Math.pow((ny - wy) * 32.0, 2.0)) * 0.55 + ((ny > wy) ? Math.exp(-(ny - wy) * 6.0) * 0.14 : 0.0);
                        int wr = (w % 2 == 0) ? accR : 0x22, wg = (w % 2 == 0) ? accG : 0xD3, wb = (w % 2 == 0) ? accB : 0xEE;
                        r += amt * wr; g += amt * wg; b += amt * wb;
                    }
                    BUF[y * TEX_W + x] = packRgb(r, g, b);
                }
            }
        }
    }

    private static void draw3dParticles(GuiGraphicsExtractor g, String st, int sw, int sh, int accent) {
        int pxShift = Math.round(smoothParX * 26.0F), pyShift = Math.round(smoothParY * 16.0F);
        double t = animTimeSec;
        if ("3d_prism_field".equals(st)) {
            for (int i = 0; i < 12; i++) {
                double z = 9.0 - ((t * 1.6 + i * 0.65) % 7.2);
                double wx = Math.sin(i * 2.1) * 4.2, wy = Math.cos(i * 1.7) * 2.4;
                int col = ClientState.withAlpha(i % 2 == 0 ? accent : 0xFF38BDF8, Math.max(40, Math.min(220, (int) ((9.5 - z) * 28.0))));
                draw3dPrism(g, sw, sh, smoothParX, smoothParY, wx, wy, z, 0.42, t * 1.1 + i, t * 0.85 + i * 0.5, col);
            }
        }
        if ("3d_nether".equals(st) || "embers".equals(st)) {
            for (int i = 0; i < 96; i += 3) {
                float ex = ((PT[i] * sw + (float) Math.sin(t * 1.6 + i) * 18.0F - pxShift * PT[i + 2] - (float) (camYawDeg * 2.2 * PT[i + 2])) % sw + sw) % sw;
                float ey = sh - ((PT[i + 1] * sh + (float) (t * (22.0 + PT[i + 2] * 32.0))) % sh);
                int col = i % 6 == 0 ? 0xFFFACC15 : 0xFFF97316;
                g.fill((int) ex - 1, (int) ey - 1, (int) ex + 2, (int) ey + 2, ClientState.withAlpha(col, 170));
            }
        } else if ("3d_end".equals(st) || "starfield".equals(st)) {
            for (int i = 0; i < 105; i += 3) {
                float ex = ((PT[i] * sw - (float) (camYawDeg * 2.0 * PT[i + 2]) - pxShift * PT[i + 2]) % sw + sw) % sw;
                float ey = ((PT[i + 1] * sh + (float) Math.sin(t * 1.2 + i) * 10.0F - pyShift * PT[i + 2]) % sh + sh) % sh;
                int col = "3d_end".equals(st) ? (i % 6 == 0 ? 0xFF38BDF8 : 0xFFE879F9) : 0xFFF4F4F5;
                int a = 95 + Math.round(115.0F * (0.5F + 0.5F * (float) Math.sin(t * 2.4 + i)));
                g.fill((int) ex, (int) ey, (int) ex + (PT[i + 2] > 0.78F ? 2 : 1), (int) ey + (PT[i + 2] > 0.78F ? 2 : 1), ClientState.withAlpha(col, a));
            }
        } else if ("3d_overworld".equals(st)) {
            for (int i = 0; i < 60; i += 3) {
                float fx = ((PT[i] * sw - (float) (camYawDeg * 1.8 * PT[i + 2]) + (float) Math.sin(t * 0.9 + i) * 14.0F - pxShift * PT[i + 2]) % sw + sw) % sw;
                float fy = ((sh * 0.45F + PT[i + 1] * sh * 0.45F + (float) Math.cos(t * 1.1 + i) * 12.0F - pyShift * PT[i + 2]) % sh + sh) % sh;
                int a = 65 + Math.round(80.0F * (0.5F + 0.5F * (float) Math.sin(t * 2.2 + i)));
                g.fill((int) fx, (int) fy, (int) fx + 2, (int) fy + 2, ClientState.withAlpha(0xFFFEF08A, a));
            }
        }
    }

    private static void draw3dPrism(GuiGraphicsExtractor g, int sw, int sh, float parX, float parY,
                                    double wx, double wy, double wz, double size, double rotY, double rotX, int col) {
        double cosY = Math.cos(rotY), sinY = Math.sin(rotY), cosX = Math.cos(rotX), sinX = Math.sin(rotX);
        double fov = Math.min(sw, sh) * 0.95;
        int[] sx = new int[8], sy = new int[8];
        for (int v = 0; v < 8; v++) {
            double lx = ((v & 1) == 0 ? -size : size), ly = ((v & 2) == 0 ? -size : size), lz = ((v & 4) == 0 ? -size : size);
            double rx = lx * cosY - lz * sinY, rz = lx * sinY + lz * cosY;
            double ry = ly * cosX - rz * sinX, fz = ly * sinX + rz * cosX + wz;
            if (fz < 0.8) return;
            sx[v] = (int) Math.round(sw * 0.5 + ((wx + rx - parX * 1.4) / fz) * fov);
            sy[v] = (int) Math.round(sh * 0.5 + ((wy + ry - parY * 0.9) / fz) * fov);
        }
        int[][] edges = {{0,1},{1,3},{3,2},{2,0},{4,5},{5,7},{7,6},{6,4},{0,4},{1,5},{2,6},{3,7}};
        for (int[] e : edges) {
            int x0 = sx[e[0]], y0 = sy[e[0]], x1 = sx[e[1]], y1 = sy[e[1]];
            int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
            if (steps <= 0) continue;
            for (int i = 0; i <= steps; i++) {
                int px = x0 + ((x1 - x0) * i) / steps, py = y0 + ((y1 - y0) * i) / steps;
                g.fill(px, py, px + 1, py + 1, col);
            }
        }
    }

    private static void boxBlur(int[] src, int[] tmp, int w, int h, int r) {
        int win = r * 2 + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w, sr = 0, sg = 0, sb = 0;
            for (int dx = -r; dx <= r; dx++) {
                int c = src[row + Math.max(0, Math.min(w - 1, dx))];
                sr += (c >> 16) & 0xFF; sg += (c >> 8) & 0xFF; sb += c & 0xFF;
            }
            for (int x = 0; x < w; x++) {
                tmp[row + x] = 0xFF000000 | ((sr / win) << 16) | ((sg / win) << 8) | (sb / win);
                int cOut = src[row + Math.max(0, x - r)];
                int cIn = src[row + Math.min(w - 1, x + r + 1)];
                sr += ((cIn >> 16) & 0xFF) - ((cOut >> 16) & 0xFF);
                sg += ((cIn >> 8) & 0xFF) - ((cOut >> 8) & 0xFF);
                sb += (cIn & 0xFF) - (cOut & 0xFF);
            }
        }
        for (int x = 0; x < w; x++) {
            int sr = 0, sg = 0, sb = 0;
            for (int dy = -r; dy <= r; dy++) {
                int c = tmp[Math.max(0, Math.min(h - 1, dy)) * w + x];
                sr += (c >> 16) & 0xFF; sg += (c >> 8) & 0xFF; sb += c & 0xFF;
            }
            for (int y = 0; y < h; y++) {
                src[y * w + x] = 0xFF000000 | ((sr / win) << 16) | ((sg / win) << 8) | (sb / win);
                int cOut = tmp[Math.max(0, y - r) * w + x];
                int cIn = tmp[Math.min(h - 1, y + r + 1) * w + x];
                sr += ((cIn >> 16) & 0xFF) - ((cOut >> 16) & 0xFF);
                sg += ((cIn >> 8) & 0xFF) - ((cOut >> 8) & 0xFF);
                sb += (cIn & 0xFF) - (cOut & 0xFF);
            }
        }
    }

    private static double hash2(int x, int z) {
        int h = x * 374761393 + z * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0x7FFFFFFF) / (double) 0x7FFFFFFF;
    }

    private static double hash3(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 2147483647;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0x7FFFFFFF) / (double) 0x7FFFFFFF;
    }

    private static double valueNoise2D(double x, double z) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double fx = x - ix, fz = z - iz;
        double ux = fx * fx * (3.0 - 2.0 * fx), uz = fz * fz * (3.0 - 2.0 * fz);
        double a = hash2(ix, iz), b = hash2(ix + 1, iz), c = hash2(ix, iz + 1), d = hash2(ix + 1, iz + 1);
        return lerpD(lerpD(a, b, ux), lerpD(c, d, ux), uz);
    }

    private static int lerpRgb(int a, int b, double t) {
        return (lerpI((a >> 16) & 0xFF, (b >> 16) & 0xFF, t) << 16)
             | (lerpI((a >> 8) & 0xFF, (b >> 8) & 0xFF, t) << 8)
             | lerpI(a & 0xFF, b & 0xFF, t);
    }

    private static int packRgb(double r, double g, double b) {
        return 0xFF000000 | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
    }

    private static int lerpI(int a, int b, double t) { return (int) Math.round(a + (b - a) * t); }
    private static double lerpD(double a, double b, double t) { return a + (b - a) * t; }
    private static int clamp255(double v) { return v <= 0.0 ? 0 : (v >= 255.0 ? 255 : (int) Math.round(v)); }
    private static double smoothstep(double e0, double e1, double x) {
        double t = Math.max(0.0, Math.min(1.0, (x - e0) / (e1 - e0)));
        return t * t * (3.0 - 2.0 * t);
    }
}