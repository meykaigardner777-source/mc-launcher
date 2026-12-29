package dev.aetheria.client;

import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public final class KillEffectsEngine {
    private static final class ActiveEffect {
        final String kind;
        final double x, y, z;
        final float intensity;
        final long startMs, durationMs;
        final double[][] boltPts;
        final float[] shardVx, shardVy, shardVz;
        ActiveEffect(String kind, double x, double y, double z, float intensity, long durationMs, Random rng) {
            this.kind = kind; this.x = x; this.y = y; this.z = z;
            this.intensity = intensity; this.startMs = System.currentTimeMillis(); this.durationMs = durationMs;

            this.boltPts = new double[10][3];
            double bx = x, bz = z;
            for (int i = 0; i < 10; i++) {
                double frac = i / 9.0;
                if (i > 0 && i < 9) {
                    bx += (rng.nextDouble() - 0.5) * 2.2;
                    bz += (rng.nextDouble() - 0.5) * 2.2;
                } else {
                    bx = x; bz = z;
                }
                this.boltPts[i][0] = bx;
                this.boltPts[i][1] = y + (1.0 - frac) * (26.0 * Math.min(1.5, intensity));
                this.boltPts[i][2] = bz;
            }

            this.shardVx = new float[14];
            this.shardVy = new float[14];
            this.shardVz = new float[14];
            for (int i = 0; i < 14; i++) {
                double a = (i / 14.0) * Math.PI * 2.0 + rng.nextDouble() * 0.4;
                double sp = (2.6 + rng.nextDouble() * 3.8) * intensity;
                this.shardVx[i] = (float) (Math.cos(a) * sp);
                this.shardVy[i] = (float) ((3.2 + rng.nextDouble() * 4.5) * intensity);
                this.shardVz[i] = (float) (Math.sin(a) * sp);
            }
        }
    }

    private static final List<ActiveEffect> ACTIVE = new ArrayList<ActiveEffect>();
    private static final Random RNG = new Random();

    private KillEffectsEngine() {}

    public static void triggerKill(Minecraft mc, double x, double y, double z, boolean playKillSound) {
        if (mc == null) return;
        ClientConfig cfg = ClientConfig.get();
        String kfx = cfg.getString("pvp_kill_effect", "none").toLowerCase();
        float inten = (float) Math.max(0.5, Math.min(2.5, cfg.getDouble("pvp_kill_effect_intensity", 1.5)));

        if (playKillSound) {
            playConfiguredKillSound(mc, cfg, kfx);
        }
        if ("none".equals(kfx)) return;

        int flashRgb = switch (kfx) {
            case "lightning" -> 0x38BDF8;
            case "sculk" -> 0x06B6D4;
            case "blood" -> 0xEF4444;
            case "explosion" -> 0xF97316;
            case "void_implosion" -> 0xA855F7;
            case "inferno" -> 0xFB923C;
            case "frost_shatter" -> 0x7DD3FC;
            default -> 0xFACC15;
        };
        if (cfg.getBool("pvp_kill_flash", true)) {
            ClientState.triggerKillFlash(flashRgb);
        }

        long durMs = "lightning".equals(kfx) ? 700L : ("void_implosion".equals(kfx) || "inferno".equals(kfx) ? 1050L : 850L);
        synchronized (ACTIVE) {
            if (ACTIVE.size() > 8) ACTIVE.remove(0);
            ACTIVE.add(new ActiveEffect(kfx, x, y, z, inten, durMs, RNG));
        }

        if (mc.level != null) {
            spawnBurstParticles(mc, kfx, x, y, z, inten);
        }
    }

    private static void playConfiguredKillSound(Minecraft mc, ClientConfig cfg, String kfx) {
        String kst = cfg.getString("pvp_kill_sound_type", "ding");
        var ksh = switch (kst) {
            case "orb" -> McBridge.soundHolder(SoundEvents.EXPERIENCE_ORB_PICKUP);
            case "levelup" -> McBridge.soundHolder(SoundEvents.PLAYER_LEVELUP);
            case "anvil" -> McBridge.soundHolder(SoundEvents.ANVIL_LAND);
            case "bell" -> McBridge.soundHolder(SoundEvents.NOTE_BLOCK_BELL);
            case "amethyst" -> McBridge.soundHolder(SoundEvents.AMETHYST_BLOCK_CHIME);
            default -> McBridge.soundHolder(SoundEvents.ARROW_HIT_PLAYER);
        };
        float kvol = (float) Math.max(0.05, Math.min(1.0, cfg.getDouble("pvp_kill_sound_vol", 0.85)));
        try { mc.getSoundManager().play(SimpleSoundInstance.forUI(ksh, "ding".equals(kst) ? 1.25F : 1.0F, kvol)); } catch (Throwable ignored) {}

        // Dramatic thematic secondary impact audio
        try {
            if ("lightning".equals(kfx)) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(McBridge.soundHolder(SoundEvents.LIGHTNING_BOLT_THUNDER), 1.35F, kvol * 0.75F));
                mc.getSoundManager().play(SimpleSoundInstance.forUI(McBridge.soundHolder(SoundEvents.LIGHTNING_BOLT_IMPACT), 1.10F, kvol * 0.80F));
            } else if ("sculk".equals(kfx)) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(McBridge.soundHolder(SoundEvents.WARDEN_SONIC_BOOM), 1.30F, kvol * 0.65F));
            } else if ("explosion".equals(kfx) || "inferno".equals(kfx)) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(McBridge.soundHolder(SoundEvents.GENERIC_EXPLODE), 1.25F, kvol * 0.65F));
            } else if ("frost_shatter".equals(kfx)) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(McBridge.soundHolder(SoundEvents.AMETHYST_BLOCK_CHIME), 1.65F, kvol * 0.85F));
            }
        } catch (Throwable ignored) {}
    }

    private static void spawnBurstParticles(Minecraft mc, String kfx, double x, double y, double z, float inten) {
        int mult = Math.max(18, Math.round(38 * inten));
        if ("lightning".equals(kfx)) {
            mc.particleEngine.createParticle(ParticleTypes.EXPLOSION, x, y + 0.5, z, 0, 0, 0);
            burst(mc, ParticleTypes.ELECTRIC_SPARK, x, y + 0.8, z, mult + 15, 0.55 * inten, 0.45 * inten);
            burst(mc, ParticleTypes.END_ROD, x, y + 1.0, z, 22, 0.35 * inten, 0.65 * inten);
        } else if ("sculk".equals(kfx)) {
            mc.particleEngine.createParticle(ParticleTypes.SONIC_BOOM, x, y + 1.0, z, 0, 0, 0);
            burst(mc, ParticleTypes.SCULK_CHARGE_POP, x, y + 0.8, z, mult, 0.48 * inten, 0.40 * inten);
            burst(mc, ParticleTypes.SCULK_SOUL, x, y + 0.6, z, 18, 0.28 * inten, 0.35 * inten);
        } else if ("blood".equals(kfx)) {
            burst(mc, ParticleTypes.CRIT, x, y + 0.8, z, mult + 14, 0.58 * inten, 0.52 * inten);
            burst(mc, ParticleTypes.ENCHANTED_HIT, x, y + 0.9, z, 24, 0.48 * inten, 0.45 * inten);
            burst(mc, ParticleTypes.LAVA, x, y + 0.7, z, 16, 0.40 * inten, 0.38 * inten);
        } else if ("explosion".equals(kfx)) {
            mc.particleEngine.createParticle(ParticleTypes.EXPLOSION_EMITTER, x, y + 0.8, z, 0, 0, 0);
            burst(mc, ParticleTypes.FLAME, x, y + 0.8, z, mult + 12, 0.55 * inten, 0.42 * inten);
            burst(mc, ParticleTypes.LAVA, x, y + 0.8, z, 20, 0.48 * inten, 0.45 * inten);
            burst(mc, ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y + 0.8, z, 16, 0.28 * inten, 0.24 * inten);
        } else if ("void_implosion".equals(kfx)) {
            burst(mc, ParticleTypes.REVERSE_PORTAL, x, y + 0.9, z, mult + 10, 0.46 * inten, 0.36 * inten);
            burst(mc, ParticleTypes.WITCH, x, y + 1.0, z, 26, 0.42 * inten, 0.50 * inten);
            burst(mc, ParticleTypes.PORTAL, x, y + 0.8, z, 24, 0.75 * inten, 0.60 * inten);
        } else if ("inferno".equals(kfx)) {
            burst(mc, ParticleTypes.FLAME, x, y + 0.6, z, mult + 16, 0.38 * inten, 0.55 * inten);
            burst(mc, ParticleTypes.SOUL_FIRE_FLAME, x, y + 0.6, z, 20, 0.30 * inten, 0.48 * inten);
            burst(mc, ParticleTypes.LAVA, x, y + 0.8, z, 18, 0.36 * inten, 0.45 * inten);
        } else if ("frost_shatter".equals(kfx)) {
            burst(mc, ParticleTypes.SNOWFLAKE, x, y + 0.9, z, mult + 16, 0.52 * inten, 0.42 * inten);
            burst(mc, ParticleTypes.END_ROD, x, y + 0.8, z, 22, 0.44 * inten, 0.45 * inten);
        } else if ("sparkle".equals(kfx)) {
            burst(mc, ParticleTypes.FIREWORK, x, y + 0.9, z, mult + 15, 0.52 * inten, 0.58 * inten);
            burst(mc, ParticleTypes.TOTEM_OF_UNDYING, x, y + 1.0, z, 26, 0.45 * inten, 0.52 * inten);
        }
    }

    private static void burst(Minecraft mc, ParticleOptions type, double x, double y, double z, int count, double hSpd, double vSpd) {
        for (int i = 0; i < count; i++) {
            double ang = RNG.nextDouble() * Math.PI * 2.0;
            double rad = (0.25 + RNG.nextDouble() * 0.75) * hSpd;
            double vy = (RNG.nextDouble() * 1.15 - 0.15) * vSpd;
            mc.particleEngine.createParticle(type, x, y, z, Math.cos(ang) * rad, vy, Math.sin(ang) * rad);
        }
    }

    public static void emitGizmos(Minecraft mc) {
        if (mc == null || mc.level == null) return;
        long now = System.currentTimeMillis();
        synchronized (ACTIVE) {
            for (int i = ACTIVE.size() - 1; i >= 0; i--) {
                ActiveEffect fx = ACTIVE.get(i);
                float t = (now - fx.startMs) / (float) fx.durationMs;
                if (t >= 1.0F) { ACTIVE.remove(i); continue; }
                float fade = 1.0F - t;
                float inten = fx.intensity;

                if ("lightning".equals(fx.kind)) {
                    int aCore = Math.max(20, Math.round(255 * fade));
                    int aGlow = Math.max(12, Math.round(145 * fade));
                    for (int s = 0; s < fx.boltPts.length - 1; s++) {
                        Vec3 p0 = new Vec3(fx.boltPts[s][0], fx.boltPts[s][1], fx.boltPts[s][2]);
                        Vec3 p1 = new Vec3(fx.boltPts[s + 1][0], fx.boltPts[s + 1][1], fx.boltPts[s + 1][2]);
                        Gizmos.line(p0, p1, (aGlow << 24) | 0x38BDF8, 7.5F * inten);
                        Gizmos.line(p0, p1, (aCore << 24) | 0xFFFFFF, 3.2F * inten);
                    }
                    Gizmos.circle(new Vec3(fx.x, fx.y + 0.08, fx.z), (0.5F + t * 4.2F) * inten, GizmoStyle.stroke((aCore << 24) | 0x38BDF8, 3.0F));
                    Gizmos.circle(new Vec3(fx.x, fx.y + 0.12, fx.z), (0.2F + t * 2.4F) * inten, GizmoStyle.stroke((aGlow << 24) | 0xFFFFFF, 2.2F));
                } else if ("sculk".equals(fx.kind)) {
                    int a = Math.max(16, Math.round(235 * fade));
                    for (int ring = 0; ring < 3; ring++) {
                        float rt = Math.max(0.0F, t - ring * 0.14F);
                        if (rt > 0.0F) {
                            float rad = (0.4F + rt * 4.6F) * inten;
                            Gizmos.circle(new Vec3(fx.x, fx.y + 0.15 + ring * 0.45, fx.z), rad, GizmoStyle.stroke((a << 24) | (ring == 1 ? 0xFFFFFF : 0x22D3EE), 3.4F));
                        }
                    }
                    float pilW = Math.max(0.06F, 0.55F * fade * inten);
                    Gizmos.cuboid(new AABB(fx.x - pilW, fx.y, fx.z - pilW, fx.x + pilW, fx.y + (2.0 + t * 14.0) * inten, fx.z + pilW),
                        GizmoStyle.fill((Math.round(130 * fade) << 24) | 0x06B6D4));
                } else if ("blood".equals(fx.kind)) {
                    int a = Math.max(16, Math.round(235 * fade));
                    Gizmos.circle(new Vec3(fx.x, fx.y + 0.08, fx.z), (0.4F + t * 3.6F) * inten, GizmoStyle.stroke((a << 24) | 0xEF4444, 3.2F));
                    Gizmos.circle(new Vec3(fx.x, fx.y + 0.12, fx.z), (0.2F + t * 2.1F) * inten, GizmoStyle.stroke((a << 24) | 0x991B1B, 2.5F));
                    float sec = (now - fx.startMs) / 1000.0F;
                    for (int k = 0; k < 12; k++) {
                        double sx = fx.x + fx.shardVx[k] * sec;
                        double sy = Math.max(fx.y + 0.05, fx.y + 0.8 + fx.shardVy[k] * sec - 4.9 * sec * sec);
                        double sz = fx.z + fx.shardVz[k] * sec;
                        double szHalf = 0.14 * fade * inten;
                        Gizmos.cuboid(new AABB(sx - szHalf, sy - szHalf, sz - szHalf, sx + szHalf, sy + szHalf, sz + szHalf),
                            GizmoStyle.fill((a << 24) | (k % 2 == 0 ? 0xDC2626 : 0x7F1D1D)));
                    }
                } else if ("explosion".equals(fx.kind)) {
                    int a = Math.max(14, Math.round(220 * fade));
                    Gizmos.circle(new Vec3(fx.x, fx.y + 0.10, fx.z), (0.6F + t * 5.2F) * inten, GizmoStyle.stroke((a << 24) | 0xF97316, 3.8F));
                    Gizmos.circle(new Vec3(fx.x, fx.y + 0.70, fx.z), (0.4F + t * 3.8F) * inten, GizmoStyle.stroke((a << 24) | 0xFEF08A, 2.8F));
                    double r = (0.35 + t * 2.2) * inten;
                    Gizmos.cuboid(new AABB(fx.x - r, fx.y, fx.z - r, fx.x + r, fx.y + r * 1.4, fx.z + r),
                        GizmoStyle.fill((Math.round(95 * fade) << 24) | 0xFB923C));
                } else if ("void_implosion".equals(fx.kind)) {
                    int a = Math.max(16, Math.round(230 * fade));
                    double radius = (t < 0.45F ? (2.8 * (1.0 - t / 0.45)) : ((t - 0.45) * 6.5)) * inten;
                    Gizmos.circle(new Vec3(fx.x, fx.y + 0.25, fx.z), (float) Math.max(0.2, radius), GizmoStyle.stroke((a << 24) | 0xA855F7, 3.5F));
                    for (int k = 0; k < 10; k++) {
                        double ang = (k / 10.0) * Math.PI * 2.0 + t * 14.0;
                        double kx = fx.x + Math.cos(ang) * radius, kz = fx.z + Math.sin(ang) * radius;
                        double ky = fx.y + 0.4 + k * 0.22 + Math.sin(t * 9.0 + k) * 0.3;
                        Gizmos.cuboid(new AABB(kx - 0.14, ky - 0.14, kz - 0.14, kx + 0.14, ky + 0.14, kz + 0.14),
                            GizmoStyle.fill((a << 24) | (k % 2 == 0 ? 0xD946EF : 0x7C3AED)));
                    }
                } else if ("inferno".equals(fx.kind)) {
                    int a = Math.max(16, Math.round(225 * fade));
                    Gizmos.circle(new Vec3(fx.x, fx.y + 0.08, fx.z), (0.6F + t * 3.4F) * inten, GizmoStyle.stroke((a << 24) | 0xEA580C, 3.2F));
                    for (int h = 0; h < 8; h++) {
                        double ang = t * 16.0 + h * 0.85;
                        double rad = (0.35 + h * 0.12) * inten;
                        double py = fx.y + h * (0.95 * inten) + t * 2.5;
                        double px = fx.x + Math.cos(ang) * rad, pz = fx.z + Math.sin(ang) * rad;
                        Gizmos.cuboid(new AABB(px - 0.22, py - 0.22, pz - 0.22, px + 0.22, py + 0.42, pz + 0.22),
                            GizmoStyle.fill((a << 24) | (h % 2 == 0 ? 0xF97316 : 0xFACC15)));
                    }
                } else if ("frost_shatter".equals(fx.kind)) {
                    int a = Math.max(16, Math.round(230 * fade));
                    Gizmos.circle(new Vec3(fx.x, fx.y + 0.10, fx.z), (0.5F + t * 4.0F) * inten, GizmoStyle.stroke((a << 24) | 0x7DD3FC, 3.0F));
                    for (int k = 0; k < 8; k++) {
                        double ang = (k / 8.0) * Math.PI * 2.0;
                        double dist = (0.5 + t * 2.2) * inten;
                        Vec3 base = new Vec3(fx.x + Math.cos(ang) * 0.3, fx.y, fx.z + Math.sin(ang) * 0.3);
                        Vec3 tip = new Vec3(fx.x + Math.cos(ang) * dist, fx.y + (2.4 - t * 0.8) * inten, fx.z + Math.sin(ang) * dist);
                        Gizmos.line(base, tip, (a << 24) | 0xBAE6FD, 3.6F);
                    }
                } else {
                    int a = Math.max(16, Math.round(235 * fade));
                    Gizmos.circle(new Vec3(fx.x, fx.y + 0.15, fx.z), (0.4F + t * 4.4F) * inten, GizmoStyle.stroke((a << 24) | 0xFACC15, 3.0F));
                    Gizmos.circle(new Vec3(fx.x, fx.y + 1.0 + t * 2.0, fx.z), (0.3F + t * 2.6F) * inten, GizmoStyle.stroke((a << 24) | 0x38BDF8, 2.2F));
                }
            }
        }
    }
}