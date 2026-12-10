package dev.aetheria.client;

import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.*;

public final class TitleBgEngine {
    private static double animTimeSec = 0.0;
    private static double camYawDeg = 18.0;
    private static float smoothParX = 0.0F, smoothParY = 0.0F;
    private static float transYawVel = 0.0F, transFovOffset = 0.0F;
    private static long prevFrameNs = 0L;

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

    public static boolean draw(GuiGraphicsExtractor g, Minecraft mc, String style, int sw, int sh,
                               float parX, float parY, int accent, double speed, double blur, double dim, String panoPreset) {
        if (g == null || mc == null) return false;
        long nowNs = System.nanoTime();
        float dt = prevFrameNs == 0L ? 0.016F : Math.min(0.05F, Math.max(0.0005F, (nowNs - prevFrameNs) / 1_000_000_000.0F));
        prevFrameNs = nowNs;

        double spd = Math.max(0.0, Math.min(3.0, speed));
        animTimeSec += dt * spd;

        smoothParX += (parX - smoothParX) * Math.min(1.0F, dt * 10.0F);
        smoothParY += (parY - smoothParY) * Math.min(1.0F, dt * 10.0F);
        camYawDeg = (camYawDeg + dt * (spd * 6.0 + transYawVel)) % 360.0;
        transYawVel *= (float) Math.exp(-dt * 6.5);
        transFovOffset *= (float) Math.exp(-dt * 6.5);
        if (Math.abs(transYawVel) < 0.02F) transYawVel = 0.0F;

        String st = (style == null || style.isEmpty()) ? "mc_panorama" : style.toLowerCase();
        int accR = (accent >> 16) & 0xFF, accG = (accent >> 8) & 0xFF, accB = accent & 0xFF;

        int bands = Math.max(36, sh / 5);
        int topR = 0x09, topG = 0x0D, topB = 0x1E;
        int botR = 0x1A, botG = 0x22, botB = 0x3E;

        if ("3d_nether".equals(st) || "embers".equals(st)) {
            topR = 0x24; topG = 0x0A; topB = 0x0E; botR = 0x4A; botG = 0x14; botB = 0x18;
        } else if ("3d_end".equals(st) || "starfield".equals(st)) {
            topR = 0x08; topG = 0x06; topB = 0x14; botR = 0x18; botG = 0x10; botB = 0x2C;
        } else if ("3d_voxel_sunset".equals(st)) {
            topR = 0x3B; topG = 0x07; topB = 0x64; botR = 0xF9; botG = 0x73; botB = 0x16;
        } else if ("aurora".equals(st) || "3d_aurora_peaks".equals(st)) {
            topR = 0x05; topG = 0x14; topB = 0x1C; botR = 0x0E; botG = 0x2B; botB = 0x2A;
        }

        for (int i = 0; i < bands; i++) {
            int y0 = (i * sh) / bands, y1 = ((i + 1) * sh) / bands;
            float tBand = i / (float) (bands - 1);
            int r = Math.round(topR + (botR - topR) * tBand);
            int gr = Math.round(topG + (botG - topG) * tBand);
            int b = Math.round(topB + (botB - topB) * tBand);
            g.fill(0, y0, sw, y1, 0xFF000000 | (r << 16) | (gr << 8) | b);
        }

        if ("grid".equals(st) || "3d_voxel_sunset".equals(st)) {
            int hz = (int) Math.round(sh * (0.58 - smoothParY * 0.05));
            int gridCol = ClientState.withAlpha(accent, 48);
            for (int gx = -sw; gx <= sw * 2; gx += 48) {
                int px = (int) Math.round(sw * 0.5 + (gx - sw * 0.5 + smoothParX * 40.0));
                g.fill(px, hz, px + 1, sh, gridCol);
            }
            for (int gy = hz; gy < sh; gy += Math.max(4, (int) Math.round((gy - hz) * 0.35 + 6))) {
                g.fill(0, gy, sw, gy + 1, gridCol);
            }
        } else {
            for (int w = 0; w < 4; w++) {
                int col = ClientState.withAlpha(w % 2 == 0 ? accent : 0xFF22D3EE, 32 + w * 16);
                int prevX = 0, prevY = sh / 2;
                for (int x = 0; x <= sw; x += 8) {
                    int y = (int) (sh * (0.45 + w * 0.07) + Math.sin(x * 0.005 + animTimeSec * (0.8 + w * 0.2) + w) * 24.0 - smoothParY * 12.0);
                    if (x > 0) {
                        g.fill(Math.min(prevX, x), Math.min(prevY, y), Math.max(prevX, x) + 1, Math.max(prevY, y) + 2, col);
                    }
                    prevX = x; prevY = y;
                }
            }
        }

        draw3dParticles(g, st, sw, sh, accent);

        if (dim > 0.01) {
            g.fill(0, 0, sw, sh, ClientState.withAlpha(0xFF000000, (int) Math.round(dim * 255.0)));
        }
        return true;
    }

    private static void draw3dParticles(GuiGraphicsExtractor g, String st, int sw, int sh, int accent) {
        int pxShift = Math.round(smoothParX * 26.0F), pyShift = Math.round(smoothParY * 16.0F);
        double t = animTimeSec;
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
        } else {
            for (int i = 0; i < 60; i += 3) {
                float fx = ((PT[i] * sw - (float) (camYawDeg * 1.8 * PT[i + 2]) + (float) Math.sin(t * 0.9 + i) * 14.0F - pxShift * PT[i + 2]) % sw + sw) % sw;
                float fy = ((sh * 0.45F + PT[i + 1] * sh * 0.45F + (float) Math.cos(t * 1.1 + i) * 12.0F - pyShift * PT[i + 2]) % sh + sh) % sh;
                int a = 65 + Math.round(80.0F * (0.5F + 0.5F * (float) Math.sin(t * 2.2 + i)));
                g.fill((int) fx, (int) fy, (int) fx + 2, (int) fy + 2, ClientState.withAlpha(0xFFFEF08A, a));
            }
        }
    }
}