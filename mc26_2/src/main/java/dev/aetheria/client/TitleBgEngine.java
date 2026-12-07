package dev.aetheria.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.aetheria.client.common.ClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Random;

public final class TitleBgEngine {
    private static final int TEX_W = 320, TEX_H = 180;
    private static final Identifier BG_TEX = Identifier.fromNamespaceAndPath("aetheria", "title_bg_hq");
    private static DynamicTexture bgDyn = null;
    private static final int[] BUF = new int[TEX_W * TEX_H];
    private static final int[] TMP_BLUR = new int[TEX_W * TEX_H];

    private static long lastUploadMs = 0L;
    private static double animTimeSec = 0.0;
    private static long prevFrameNs = 0L;
    private static String lastStyle = "";
    private static float lastParX = 99F, lastParY = 99F;
    private static double lastBlur = -1.0;
    private static int lastAccent = 0;

    private static final float[] PT = new float[360];
    static {
        Random rng = new Random(260209L);
        for (int i = 0; i < PT.length; i += 3) {
            PT[i] = rng.nextFloat();
            PT[i + 1] = rng.nextFloat();
            PT[i + 2] = 0.25F + rng.nextFloat() * 0.75F;
        }
    }

    // Real 3D Panorama reflection state
    private static boolean panoChecked = false, panoAvailable = false;
    private static Object panoRenderer = null;
    private static Method panoMethod = null;
    private static Field panoSpinField = null;
    private static Method screenBlurMethod = null;
    private static Method screenPanoMethod = null;
    private static float customPanoSpin = 0.0F;

    private TitleBgEngine() {}

    private static void ensureTex(Minecraft mc) {
        if (bgDyn != null || mc == null) return;
        NativeImage ni = new NativeImage(NativeImage.Format.RGBA, TEX_W, TEX_H, true);
        bgDyn = new DynamicTexture(() -> "aetheria_title_bg_hq", ni);
        AetheriaCleanFont.enableLinearFilter(bgDyn);
        mc.getTextureManager().register(BG_TEX, bgDyn);
    }

    private static void ensurePanoramaInit() {
        if (panoChecked) return;
        panoChecked = true;
        try {
            Class<?> panoCls = Class.forName("net.minecraft.client.renderer.PanoramaRenderer");
            Class<?> cubeCls = Class.forName("net.minecraft.client.renderer.CubeMap");

            // Find PanoramaRenderer field on Screen or TitleScreen
            for (Class<?> host : new Class<?>[]{Screen.class, TitleScreen.class}) {
                for (Field f : host.getDeclaredFields()) {
                    if (panoCls.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        Object obj = f.get(null);
                        if (obj != null) { panoRenderer = obj; break; }
                    }
                }
                if (panoRenderer != null) break;
            }
            if (panoRenderer == null) {
                Object cube = null;
                for (Field f : TitleScreen.class.getDeclaredFields()) {
                    if (cubeCls.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        cube = f.get(null);
                        if (cube != null) break;
                    }
                }
                if (cube == null) {
                    Identifier panoId = Identifier.fromNamespaceAndPath("minecraft", "textures/gui/title/background/panorama");
                    Constructor<?> cc = cubeCls.getConstructor(Identifier.class);
                    cube = cc.newInstance(panoId);
                }
                panoRenderer = panoCls.getConstructor(cubeCls).newInstance(cube);
            }

            if (panoRenderer != null) {
                for (Field f : panoCls.getDeclaredFields()) {
                    if (f.getType() == float.class) {
                        f.setAccessible(true);
                        panoSpinField = f;
                        break;
                    }
                }
                for (Method m : panoCls.getMethods()) {
                    Class<?>[] pt = m.getParameterTypes();
                    if (pt.length >= 3 && pt[0] == GuiGraphicsExtractor.class && pt[1] == int.class && pt[2] == int.class) {
                        panoMethod = m;
                        break;
                    }
                }
            }

            for (Method m : Screen.class.getDeclaredMethods()) {
                String n = m.getName().toLowerCase();
                Class<?>[] pt = m.getParameterTypes();
                if (n.contains("blur") && n.contains("background") && pt.length <= 1) {
                    if (pt.length == 0 || pt[0] == GuiGraphicsExtractor.class) {
                        m.setAccessible(true);
                        screenBlurMethod = m;
                    }
                } else if (n.contains("panorama") && pt.length >= 1 && pt[0] == GuiGraphicsExtractor.class) {
                    m.setAccessible(true);
                    screenPanoMethod = m;
                }
            }
            panoAvailable = (panoRenderer != null && panoMethod != null) || screenPanoMethod != null;
        } catch (Throwable ignored) {
            panoAvailable = false;
        }
    }

    public static boolean draw(GuiGraphicsExtractor g, Minecraft mc, String style, int sw, int sh,
                               float parX, float parY, int accent, double speed, double blur, double dim, String panoPreset) {
        if (g == null || mc == null) return false;
        long nowNs = System.nanoTime();
        float dt = prevFrameNs == 0L ? 0.016F : Math.min(0.05F, Math.max(0.0005F, (nowNs - prevFrameNs) / 1_000_000_000.0F));
        prevFrameNs = nowNs;
        animTimeSec += dt * Math.max(0.0, Math.min(3.0, speed));

        String st = style == null ? "mc_panorama" : style.toLowerCase();
        if ("mc_panorama".equals(st)) {
            if (renderRealPanorama(g, mc, sw, sh, dt, speed, blur, dim, panoPreset)) {
                return true;
            }
            st = "3d_sky_islands"; // fallback if MC panorama unavailable
        }

        ensureTex(mc);
        long nowMs = System.currentTimeMillis();
        boolean changed = !st.equals(lastStyle) || Math.abs(parX - lastParX) > 0.008F || Math.abs(parY - lastParY) > 0.008F
                || Math.abs(blur - lastBlur) > 0.01 || accent != lastAccent;
        if (changed || (speed > 0.005 && nowMs - lastUploadMs >= 16L)) {
            lastUploadMs = nowMs;
            lastStyle = st; lastParX = parX; lastParY = parY; lastBlur = blur; lastAccent = accent;
            renderShaderToBuffer(st, animTimeSec, parX, parY, accent);
            if (blur > 0.02) {
                int rad = Math.max(1, Math.min(8, (int) Math.round(blur * 7.0)));
                boxBlur(BUF, TMP_BLUR, TEX_W, TEX_H, rad);
            }
            NativeImage ni = bgDyn.getPixels();
            if (ni != null) {
                for (int y = 0; y < TEX_H; y++) {
                    int row = y * TEX_W;
                    for (int x = 0; x < TEX_W; x++) ni.setPixel(x, y, BUF[row + x]);
                }
                bgDyn.upload();
            }
        }
        g.blit(RenderPipelines.GUI_TEXTURED, BG_TEX, 0, 0, 0.0F, 0.0F, sw, sh, TEX_W, TEX_H, TEX_W, TEX_H, 0xFFFFFFFF);
        drawCrispForeground(g, st, sw, sh, animTimeSec, parX, parY, accent);

        if (dim > 0.01) {
            g.fill(0, 0, sw, sh, ClientState.withAlpha(0xFF000000, (int) Math.round(dim * 255.0)));
        }
        return true;
    }

    private static boolean renderRealPanorama(GuiGraphicsExtractor g, Minecraft mc, int sw, int sh,
                                              float dt, double speed, double blur, double dim, String panoPreset) {
        ensurePanoramaInit();
        if (!panoAvailable) return false;
        try {
            customPanoSpin = (customPanoSpin + dt * 10.0F * (float) Math.max(0.0, Math.min(3.0, speed))) % 360.0F;
            boolean rendered = false;
            if (panoRenderer != null && panoMethod != null) {
                if (panoSpinField != null) {
                    try { panoSpinField.setFloat(panoRenderer, customPanoSpin); } catch (Throwable ignored) {}
                }
                Class<?>[] pt = panoMethod.getParameterTypes();
                Object[] args = new Object[pt.length];
                args[0] = g; args[1] = Integer.valueOf(sw); args[2] = Integer.valueOf(sh);
                for (int i = 3; i < pt.length; i++) {
                    if (pt[i] == boolean.class || pt[i] == Boolean.class) args[i] = Boolean.valueOf(panoSpinField == null && speed > 0.01);
                    else if (pt[i] == float.class || pt[i] == Float.class) args[i] = Float.valueOf(i == 3 ? 1.0F : 0.0F);
                    else args[i] = null;
                }
                panoMethod.invoke(panoRenderer, args);
                rendered = true;
            } else if (screenPanoMethod != null && mc.gui.screen() != null) {
                Class<?>[] pt = screenPanoMethod.getParameterTypes();
                if (pt.length == 2) screenPanoMethod.invoke(mc.gui.screen(), g, Float.valueOf(dt * (float) speed));
                else if (pt.length == 1) screenPanoMethod.invoke(mc.gui.screen(), g);
                rendered = true;
            }
            if (!rendered) return false;

            if (blur > 0.05 && screenBlurMethod != null && mc.gui.screen() != null) {
                try {
                    if (screenBlurMethod.getParameterCount() == 1) screenBlurMethod.invoke(mc.gui.screen(), g);
                    else screenBlurMethod.invoke(mc.gui.screen());
                } catch (Throwable ignored) {}
            }

            // Atmospheric tint preset overlay
            String p = panoPreset == null ? "vanilla" : panoPreset.toLowerCase();
            if ("sunset".equals(p)) {
                drawVerticalTint(g, sw, sh, 0x443B0764, 0x55FB923C);
            } else if ("midnight".equals(p)) {
                drawVerticalTint(g, sw, sh, 0x66090D24, 0x441E3A8A);
            } else if ("crimson".equals(p)) {
                drawVerticalTint(g, sw, sh, 0x552A060A, 0x55991B1B);
            } else if ("emerald".equals(p)) {
                drawVerticalTint(g, sw, sh, 0x44052E16, 0x4410B981);
            } else if ("amethyst".equals(p)) {
                drawVerticalTint(g, sw, sh, 0x552E1065, 0x44A855F7);
            }

            if (blur > 0.05) {
                g.fill(0, 0, sw, sh, ClientState.withAlpha(0xFF0A0D14, (int) Math.round(blur * 85.0)));
            }
            if (dim > 0.01) {
                g.fill(0, 0, sw, sh, ClientState.withAlpha(0xFF000000, (int) Math.round(dim * 255.0)));
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void drawVerticalTint(GuiGraphicsExtractor g, int sw, int sh, int topArgb, int botArgb) {
        int bands = 16;
        for (int i = 0; i < bands; i++) {
            int y0 = (i * sh) / bands, y1 = ((i + 1) * sh) / bands;
            g.fill(0, y0, sw, y1, ClientState.lerpColor(topArgb, botArgb, i / (float) (bands - 1)));
        }
    }

    private static void renderShaderToBuffer(String st, double t, float parX, float parY, int accent) {
        int accR = (accent >> 16) & 0xFF, accG = (accent >> 8) & 0xFF, accB = accent & 0xFF;

        if ("3d_sky_islands".equals(st)) {
            double sunX = 0.78 - parX * 0.04, sunY = 0.24 - parY * 0.03;
            for (int y = 0; y < TEX_H; y++) {
                double ny = y / (double) TEX_H;
                int bgR = lerpI(0x1D, 0x7D, ny), bgG = lerpI(0x4E, 0xD3, ny), bgB = lerpI(0xD8, 0xFC, ny);
                for (int x = 0; x < TEX_W; x++) {
                    double nx = x / (double) TEX_W;
                    double dx = (nx - sunX) * (TEX_W / (double) TEX_H), dy = ny - sunY;
                    double dSun = Math.sqrt(dx * dx + dy * dy);
                    double glow = Math.exp(-dSun * 6.0) * 0.65 + smoothstep(0.065, 0.055, dSun) * 0.7;
                    int r = clamp255(bgR + glow * (254 - bgR));
                    int g = clamp255(bgG + glow * (249 - bgG));
                    int b = clamp255(bgB + glow * (195 - bgB));
                    BUF[y * TEX_W + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
                }
            }
        } else if ("3d_aurora_peaks".equals(st) || "aurora".equals(st)) {
            for (int y = 0; y < TEX_H; y++) {
                double ny = y / (double) TEX_H;
                int baseR = lerpI(0x06, 0x10, ny), baseG = lerpI(0x0D, 0x24, ny), baseB = lerpI(0x1D, 0x3D, ny);
                for (int x = 0; x < TEX_W; x++) {
                    double nx = x / (double) TEX_W;
                    double wave1 = 0.28 + Math.sin(nx * 5.2 + t * 0.85) * 0.07 + Math.cos(nx * 9.5 - t * 0.5) * 0.035 - parY * 0.03;
                    double wave2 = 0.36 + Math.cos(nx * 4.4 - t * 0.65) * 0.06 + Math.sin(nx * 8.1 + t * 0.4) * 0.03 - parY * 0.02;
                    double a1 = Math.exp(-Math.pow((ny - wave1) * 11.0, 2.0)) * 0.55;
                    double a2 = Math.exp(-Math.pow((ny - wave2) * 10.0, 2.0)) * 0.40;
                    double r = baseR + a1 * 20.0 + a2 * 130.0;
                    double g = baseG + a1 * 210.0 + a2 * 80.0;
                    double b = baseB + a1 * 165.0 + a2 * 220.0;
                    if ("3d_aurora_peaks".equals(st)) {
                        double px = nx + parX * 0.025;
                        double ridgeBack = 0.68 - Math.sin(px * 6.0) * 0.08 - Math.cos(px * 14.0) * 0.035;
                        double ridgeFront = 0.82 - Math.sin(px * 8.5 + 1.8) * 0.06 - Math.cos(px * 19.0) * 0.025;
                        if (ny > ridgeFront) {
                            double snow = smoothstep(ridgeFront + 0.022, ridgeFront, ny);
                            r = lerpD(0x0F, 0xBA, snow); g = lerpD(0x17, 0xE6, snow); b = lerpD(0x2A, 0xFD, snow);
                        } else if (ny > ridgeBack) {
                            double f = smoothstep(ridgeBack, ridgeBack + 0.015, ny);
                            r = lerpD(r, 0x1E, f); g = lerpD(g, 0x29, f); b = lerpD(b, 0x3B, f);
                        }
                    }
                    BUF[y * TEX_W + x] = 0xFF000000 | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
                }
            }
        } else if ("3d_voxel_sunset".equals(st) || "grid".equals(st)) {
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
                        r = lerpD(18, gr, line * fade * 0.75);
                        g = lerpD(10, gg, line * fade * 0.75);
                        b = lerpD(28, gb, line * fade * 0.75);
                    }
                    BUF[y * TEX_W + x] = 0xFF000000 | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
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
                    double r = 10 + g1 * accR + g2 * 140;
                    double g = 12 + g1 * accG + g2 * 70;
                    double b = 26 + g1 * accB + g2 * 235;
                    BUF[y * TEX_W + x] = 0xFF000000 | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
                }
            }
        } else if ("embers".equals(st) || "mc_nether".equals(st)) {
            for (int y = 0; y < TEX_H; y++) {
                double ny = y / (double) TEX_H;
                double lavaGlow = Math.pow(ny, 2.4);
                int r = clamp255(lerpD(26, 130, lavaGlow) + Math.sin(ny * 8.0 + t * 2.0) * 8.0);
                int g = clamp255(lerpD(8, 36, lavaGlow));
                int b = clamp255(lerpD(12, 16, lavaGlow));
                for (int x = 0; x < TEX_W; x++) BUF[y * TEX_W + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
            }
        } else if ("mc_overworld".equals(st)) {
            double sunX = 0.74 - parX * 0.03, sunY = 0.34 - parY * 0.03;
            for (int y = 0; y < TEX_H; y++) {
                double ny = y / (double) TEX_H;
                double bgR = lerpD(0x1E, 0x9D, ny), bgG = lerpD(0x29, 0x4E, ny), bgB = lerpD(0x5E, 0x6C, ny);
                for (int x = 0; x < TEX_W; x++) {
                    double nx = x / (double) TEX_W;
                    double dSun = Math.hypot((nx - sunX) * (TEX_W / (double) TEX_H), ny - sunY);
                    double sun = Math.exp(-dSun * 6.5) * 0.6 + smoothstep(0.06, 0.05, dSun) * 0.7;
                    double r = bgR + sun * (253 - bgR), g = bgG + sun * (224 - bgG), b = bgB + sun * (71 - bgB);
                    double px = nx + parX * 0.02;
                    double ridge = 0.68 - Math.sin(px * 5.5) * 0.06 - Math.cos(px * 13.0) * 0.025;
                    double hill = 0.80 - Math.sin(px * 8.0 + 1.4) * 0.045 - Math.cos(px * 16.0) * 0.02;
                    if (ny > hill) {
                        double grass = smoothstep(hill + 0.025, hill, ny);
                        r = lerpD(0x3F, 0x16, grass); g = lerpD(0x2E, 0xA3, grass); b = lerpD(0x21, 0x4A, grass);
                    } else if (ny > ridge) {
                        double f = smoothstep(ridge, ridge + 0.015, ny);
                        r = lerpD(r, 0x28, f); g = lerpD(g, 0x2E, f); b = lerpD(b, 0x4A, f);
                    }
                    BUF[y * TEX_W + x] = 0xFF000000 | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
                }
            }
        } else if ("mc_end".equals(st)) {
            for (int y = 0; y < TEX_H; y++) {
                double ny = y / (double) TEX_H;
                for (int x = 0; x < TEX_W; x++) {
                    double nx = x / (double) TEX_W;
                    double n1 = Math.sin(nx * 4.0 + t * 0.4) * Math.cos(ny * 3.5 - t * 0.3) * 0.5 + 0.5;
                    int r = clamp255(14 + n1 * 24 + ny * 16);
                    int g = clamp255(7 + n1 * 8 + ny * 8);
                    int b = clamp255(28 + n1 * 48 + ny * 32);
                    BUF[y * TEX_W + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
                }
            }
        } else if ("mc_deepdark".equals(st)) {
            for (int y = 0; y < TEX_H; y++) {
                double ny = y / (double) TEX_H;
                for (int x = 0; x < TEX_W; x++) {
                    double nx = x / (double) TEX_W;
                    double pulse = 0.5 + 0.5 * Math.sin(Math.hypot(nx - 0.5, ny - 0.5) * 18.0 - t * 2.5);
                    int r = clamp255(6 + ny * 6 + pulse * 8);
                    int g = clamp255(18 + ny * 22 + pulse * 26);
                    int b = clamp255(28 + ny * 28 + pulse * 30);
                    BUF[y * TEX_W + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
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
                    double nx = x / (double) TEX_W;
                    double r = bR, g = bG, b = bB;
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
                    BUF[y * TEX_W + x] = 0xFF000000 | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
                }
            }
        } else {
            // Smooth silk neon waves
            for (int y = 0; y < TEX_H; y++) {
                double ny = y / (double) TEX_H;
                double baseR = lerpD(0x0B, 0x16, ny), baseG = lerpD(0x0F, 0x1E, ny), baseB = lerpD(0x1E, 0x38, ny);
                for (int x = 0; x < TEX_W; x++) {
                    double nx = x / (double) TEX_W;
                    double r = baseR, g = baseG, b = baseB;
                    for (int w = 0; w < 4; w++) {
                        double wy = 0.42 + w * 0.08 + Math.sin(nx * 4.5 + t * (0.9 + w * 0.25) + w) * 0.065 + Math.cos(nx * 2.8 - t * 0.6) * 0.03 - parY * 0.03;
                        double line = Math.exp(-Math.pow((ny - wy) * 32.0, 2.0)) * 0.55;
                        double fill = (ny > wy) ? Math.exp(-(ny - wy) * 6.0) * 0.14 : 0.0;
                        double amt = line + fill;
                        int wr = (w % 2 == 0) ? accR : 0x22, wg = (w % 2 == 0) ? accG : 0xD3, wb = (w % 2 == 0) ? accB : 0xEE;
                        r += amt * wr; g += amt * wg; b += amt * wb;
                    }
                    BUF[y * TEX_W + x] = 0xFF000000 | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
                }
            }
        }
    }

    private static void drawCrispForeground(GuiGraphicsExtractor g, String st, int sw, int sh, double t, float parX, float parY, int accent) {
        int pxShift = Math.round(parX * 22.0F), pyShift = Math.round(parY * 14.0F);
        if ("3d_sky_islands".equals(st)) {
            for (int c = 0; c < 5; c++) {
                int cx0 = (int) (((c * sw * 0.24 + t * (16.0 + c * 4.0)) % (sw + 180)) - 140) - pxShift / 3;
                int cy0 = (int) (sh * (0.14 + (c % 3) * 0.09)) - pyShift / 3;
                g.fill(cx0, cy0, cx0 + 96, cy0 + 14, 0x38FFFFFF);
                g.fill(cx0 + 18, cy0 - 7, cx0 + 74, cy0, 0x2EFFFFFF);
            }
            double bob0 = Math.sin(t * 1.1) * 0.22, bob1 = Math.cos(t * 1.4) * 0.20, bob2 = Math.sin(t * 1.6 + 1.4) * 0.18;
            draw3dVoxelBlock(g, sw, sh, parX, parY, -3.6, 0.8 + bob1, 7.2, 2.2, 1.3, 0xFF4ADE80, 0xFF78350F, 0xFF57260A);
            draw3dVoxelBlock(g, sw, sh, parX, parY, 3.8, 0.4 + bob2, 6.4, 2.0, 1.2, 0xFF22C55E, 0xFF92400E, 0xFF6B2E0B);
            draw3dVoxelBlock(g, sw, sh, parX, parY, 0.2, 1.3 + bob0, 4.8, 2.6, 1.5, 0xFF4ADE80, 0xFF854D0E, 0xFF633909);
        } else if ("3d_prism_field".equals(st)) {
            for (int i = 0; i < 12; i++) {
                double z = 9.0 - ((t * 1.6 + i * 0.65) % 7.2);
                double wx = Math.sin(i * 2.1) * 4.2, wy = Math.cos(i * 1.7) * 2.4;
                int col = ClientState.withAlpha(i % 2 == 0 ? accent : 0xFF38BDF8, Math.max(40, Math.min(220, (int) ((9.5 - z) * 28.0))));
                draw3dPrism(g, sw, sh, parX, parY, wx, wy, z, 0.42, t * 1.1 + i, t * 0.85 + i * 0.5, col);
            }
        }
        if ("starfield".equals(st) || "3d_aurora_peaks".equals(st) || "aurora".equals(st) || "mc_end".equals(st) || "mc_daynight".equals(st)) {
            for (int i = 0; i < PT.length; i += 3) {
                float sx = ((PT[i] * sw + (float) (t * (8.0 + PT[i + 2] * 18.0)) - pxShift * PT[i + 2]) % sw + sw) % sw;
                float sy = ((PT[i + 1] * sh * 0.72F - pyShift * PT[i + 2]) % sh + sh) % sh;
                int twk = 110 + Math.round(115.0F * (0.5F + 0.5F * (float) Math.sin(t * 2.6 + i)));
                g.fill((int) sx, (int) sy, (int) sx + (PT[i + 2] > 0.82F ? 2 : 1), (int) sy + (PT[i + 2] > 0.82F ? 2 : 1), ClientState.withAlpha(0xFFF4F4F5, twk));
            }
        }
        if ("embers".equals(st) || "mc_nether".equals(st)) {
            for (int i = 0; i < 90; i += 3) {
                float ex = ((PT[i] * sw + (float) Math.sin(t * 1.6 + i) * 18.0F - pxShift * PT[i + 2]) % sw + sw) % sw;
                float ey = sh - ((PT[i + 1] * sh + (float) (t * (25.0 + PT[i + 2] * 35.0))) % sh);
                int col = i % 6 == 0 ? 0xFFFACC15 : 0xFFF97316;
                g.fill((int) ex - 1, (int) ey - 1, (int) ex + 2, (int) ey + 2, ClientState.withAlpha(col, 195));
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

    private static void draw3dVoxelBlock(GuiGraphicsExtractor g, int sw, int sh, float parX, float parY,
                                         double wx, double wy, double wz, double wSize, double hSize, int topCol, int frontCol, int sideCol) {
        double fov = Math.min(sw, sh) * 0.85, dz = Math.max(1.2, wz);
        int cx = (int) Math.round(sw * 0.5 + ((wx - parX * 1.8) / dz) * fov);
        int cy = (int) Math.round(sh * 0.52 + ((wy - parY * 1.1) / dz) * fov);
        int pw = Math.max(8, (int) Math.round((wSize / dz) * fov)), ph = Math.max(6, (int) Math.round((hSize / dz) * fov));
        int topLift = Math.max(4, pw / 4), sideShift = Math.max(4, pw / 5);
        g.fill(cx - pw / 2, cy, cx + pw / 2, cy + ph, frontCol);
        g.fill(cx + pw / 2, cy - topLift / 2, cx + pw / 2 + sideShift, cy + ph - topLift / 2, sideCol);
        g.fill(cx - pw / 2 + sideShift / 2, cy - topLift, cx + pw / 2 + sideShift, cy, topCol);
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

    private static int lerpI(int a, int b, double t) { return (int) Math.round(a + (b - a) * t); }
    private static double lerpD(double a, double b, double t) { return a + (b - a) * t; }
    private static int clamp255(double v) { return v <= 0.0 ? 0 : (v >= 255.0 ? 255 : (int) Math.round(v)); }
    private static double smoothstep(double e0, double e1, double x) {
        double t = Math.max(0.0, Math.min(1.0, (x - e0) / (e1 - e0)));
        return t * t * (3.0 - 2.0 * t);
    }
}