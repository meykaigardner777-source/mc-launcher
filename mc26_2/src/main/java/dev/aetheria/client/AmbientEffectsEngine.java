package dev.aetheria.client;

import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public final class AmbientEffectsEngine {
    private static final class Ripple {
        final double x, y, z;
        float radius, maxRadius, age, maxAge;
        final int rgb;
        Ripple(double x, double y, double z, float maxR, float maxA, int rgb) {
            this.x = x; this.y = y; this.z = z; this.maxRadius = maxR; this.maxAge = maxA; this.rgb = rgb;
        }
    }

    private static final class RainStreak {
        double x, y, z, speed;
        float len;
        RainStreak(double x, double y, double z, double speed, float len) {
            this.x = x; this.y = y; this.z = z; this.speed = speed; this.len = len;
        }
    }

    private static final class WakePoint {
        final double x, y, z, nx, nz;
        float age, maxAge, width;
        WakePoint(double x, double y, double z, double nx, double nz, float width, float maxAge) {
            this.x = x; this.y = y; this.z = z; this.nx = nx; this.nz = nz; this.width = width; this.maxAge = maxAge;
        }
    }

    private static final class WindRibbon {
        double x, y, z, vx, vy, vz;
        float age, maxAge;
        final List<Vec3> trail = new ArrayList<Vec3>();
        WindRibbon(double x, double y, double z, double vx, double vy, double vz, float maxAge) {
            this.x = x; this.y = y; this.z = z; this.vx = vx; this.vy = vy; this.vz = vz; this.maxAge = maxAge;
            trail.add(new Vec3(x, y, z));
        }
    }

    private static final class AmbientBird {
        double x, y, z, yaw, speed, wingPhase;
        final int wingColor, bodyColor;
        AmbientBird(double x, double y, double z, double yaw, double speed, int wingColor, int bodyColor) {
            this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.speed = speed;
            this.wingColor = wingColor; this.bodyColor = bodyColor;
            this.wingPhase = Math.random() * 6.28;
        }
    }

    private static final List<Ripple> RIPPLES = new ArrayList<Ripple>();
    private static final List<RainStreak> RAIN_STREAKS = new ArrayList<RainStreak>();
    private static final List<WakePoint> BOAT_WAKES = new ArrayList<WakePoint>();
    private static final List<WindRibbon> WIND_RIBBONS = new ArrayList<WindRibbon>();
    private static final List<AmbientBird> BIRDS = new ArrayList<AmbientBird>();
    private static final Map<Integer, Vec3> PREV_BOAT_POS = new HashMap<Integer, Vec3>();
    private static final Random RNG = new Random();

    private static volatile float windX = 0.45F, windZ = 0.25F;
    private static long lastFrameNs = System.nanoTime();
    private static double prevPlayerX = 0, prevPlayerZ = 0;
    private static int playerRippleTick = 0;
    private static TextureAtlasSprite cachedWaterSprite = null, cachedGlowSprite = null, cachedPetalSprite = null;

    private AmbientEffectsEngine() {}

    public static float currentWindX() { return windX; }
    public static float currentWindZ() { return windZ; }

    private static TextureAtlasSprite waterSprite(Minecraft mc) {
        if (cachedWaterSprite == null && mc != null) {
            try { cachedWaterSprite = mc.getModelManager().getBlockStateModelSet().getParticleMaterial(Blocks.WATER.defaultBlockState()).sprite(); } catch (Throwable ignored) {}
        }
        return cachedWaterSprite;
    }

    private static TextureAtlasSprite glowSprite(Minecraft mc) {
        if (cachedGlowSprite == null && mc != null) {
            try { cachedGlowSprite = mc.getModelManager().getBlockStateModelSet().getParticleMaterial(Blocks.GLOWSTONE.defaultBlockState()).sprite(); } catch (Throwable ignored) {}
        }
        return cachedGlowSprite;
    }

    private static TextureAtlasSprite petalSprite(Minecraft mc) {
        if (cachedPetalSprite == null && mc != null) {
            try { cachedPetalSprite = mc.getModelManager().getBlockStateModelSet().getParticleMaterial(Blocks.WHITE_WOOL.defaultBlockState()).sprite(); } catch (Throwable ignored) {}
        }
        return cachedPetalSprite;
    }

    public static void tick(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("amb_enabled", true)) {
            RIPPLES.clear(); RAIN_STREAKS.clear(); BOAT_WAKES.clear(); WIND_RIBBONS.clear(); BIRDS.clear();
            return;
        }

        double tSec = System.currentTimeMillis() / 1000.0;
        double wMul = cfg.getDouble("amb_wind_strength", 1.0) * (mc.level.isRaining() ? 1.65 : 1.0);
        double wAng = Math.sin(tSec * 0.08) * 1.4 + Math.cos(tSec * 0.03) * 0.8;
        windX = (float) (Math.cos(wAng) * 0.35 * wMul);
        windZ = (float) (Math.sin(wAng) * 0.35 * wMul);

        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        String dim = mc.level.dimension().identifier().toString();
        boolean overworld = "minecraft:overworld".equals(dim);

        // 1. Falling Leaves with real tree sprites & BlockTintSource biome colors
        if (overworld && cfg.getBool("amb_leaves", true)) {
            int attempts = Math.max(1, (int) Math.round(6 * cfg.getDouble("amb_leaf_density", 1.2)));
            float lSize = (float) cfg.getDouble("amb_leaf_size", 1.0);
            float lFlut = (float) cfg.getDouble("amb_leaf_flutter", 1.0);
            float lGround = (float) cfg.getDouble("amb_leaf_ground_time", 1.0);
            BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
            for (int i = 0; i < attempts; i++) {
                int bx = (int) Math.floor(px) + RNG.nextInt(33) - 16;
                int bz = (int) Math.floor(pz) + RNG.nextInt(33) - 16;
                int by = (int) Math.floor(py) + RNG.nextInt(18) - 2;
                mpos.set(bx, by, bz);
                BlockState st = mc.level.getBlockState(mpos);
                if (st.isAir()) continue;
                String path = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
                if (!path.contains("leaves")) continue;
                if (!mc.level.getBlockState(mpos.below()).isAir()) continue;
                try {
                    TextureAtlasSprite sp = mc.getModelManager().getBlockStateModelSet().getParticleMaterial(st).sprite();
                    int tint = -1;
                    try {
                        BlockTintSource ts = mc.getBlockColors().getTintSource(st, 0);
                        if (ts != null) tint = ts.colorInWorld(st, mc.level, mpos);
                    } catch (Throwable ignored) {}
                    if (tint == -1 || tint == 0) {
                        tint = path.contains("cherry") ? 0xFFF2B3CE
                            : (path.contains("spruce") ? 0xFF4F7C51
                            : (path.contains("birch") ? 0xFF88BB67
                            : (path.contains("pale") ? 0xFFD4D4D8 : 0xFF6AB83E)));
                    }
                    mc.particleEngine.add(new AmbientParticles.LeafParticle(
                        mc.level, bx + RNG.nextDouble(), by - 0.1, bz + RNG.nextDouble(),
                        windX, windZ, sp, tint, lSize, lFlut, lGround
                    ));
                } catch (Throwable ignored) {}
            }
        }

        // 2. Rain Splashes + Expanding Puddle Ripples
        boolean raining = mc.level.isRaining();
        if (overworld && raining && cfg.getBool("amb_rain_splashes", true)) {
            TextureAtlasSprite wsp = waterSprite(mc);
            double spDens = cfg.getDouble("amb_splash_density", 1.0);
            int splashCount = Math.max(1, (int) Math.round(12 * spDens));
            for (int i = 0; i < splashCount; i++) {
                double rx = px + (RNG.nextDouble() - 0.5) * 28.0;
                double rz = pz + (RNG.nextDouble() - 0.5) * 28.0;
                int ix = (int) Math.floor(rx), iz = (int) Math.floor(rz);
                int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, ix, iz);
                if (Math.abs(topY - py) > 18) continue;
                BlockPos surfPos = new BlockPos(ix, topY - 1, iz);
                boolean onWater = !mc.level.getFluidState(surfPos).isEmpty();
                if (wsp != null && (i % 2 == 0)) {
                    mc.particleEngine.add(new AmbientParticles.SplashDropletParticle(
                        mc.level, rx, topY + 0.04, rz,
                        (RNG.nextDouble() - 0.5) * 0.09 + windX * 0.04, 0.09 + RNG.nextDouble() * 0.06, (RNG.nextDouble() - 0.5) * 0.09 + windZ * 0.04,
                        wsp, 0.04F
                    ));
                }
                if (RIPPLES.size() < 120 && (onWater || RNG.nextInt(2) == 0)) {
                    RIPPLES.add(new Ripple(rx, topY + 0.03, rz, onWater ? 0.52F : 0.30F, 0.45F, onWater ? 0xBBE0F2FE : 0x88BAE6FD));
                }
            }
        }

        // 3. Boat Wake Waves & Player Wading Water Ripples
        if (cfg.getBool("amb_boat_waves", true)) {
            TextureAtlasSprite wsp = waterSprite(mc);
            float wakeScale = (float) cfg.getDouble("amb_boat_wake_size", 1.0);
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!e.getClass().getSimpleName().contains("Boat")) continue;
                Vec3 cur = e.position();
                Vec3 prev = PREV_BOAT_POS.put(Integer.valueOf(e.getId()), cur);
                if (prev == null) continue;
                double dx = cur.x - prev.x, dz = cur.z - prev.z;
                double spd = Math.hypot(dx, dz);
                if (spd > 0.04 && e.isInWater()) {
                    double nx = dx / spd, nz = dz / spd;
                    double sx = cur.x - nx * 0.9, sz = cur.z - nz * 0.9;
                    if (BOAT_WAKES.size() < 110) {
                        BOAT_WAKES.add(new WakePoint(sx, cur.y + 0.08, sz, -nz, nx, (float) Math.min(3.5, (0.65 + spd * 3.5) * wakeScale), 1.4F * wakeScale));
                    }
                    if (wsp != null) {
                        for (int k = 0; k < 2; k++) {
                            double side = (k == 0 ? 1 : -1) * 0.45;
                            mc.particleEngine.add(new AmbientParticles.SplashDropletParticle(
                                mc.level, cur.x + nx * 0.85 - nz * side, cur.y + 0.12, cur.z + nz * 0.85 + nx * side,
                                -nz * side * 0.14 + windX * 0.02, 0.07 + spd * 0.25, nx * side * 0.14 + windZ * 0.02, wsp, 0.055F
                            ));
                        }
                    }
                    if (RIPPLES.size() < 120) RIPPLES.add(new Ripple(sx, cur.y + 0.06, sz, 1.35F * wakeScale, 0.95F, 0xCCFFFFFF));
                }
            }
        }
        if (cfg.getBool("amb_water_ripples", true) && mc.player.isInWater()) {
            double pDist = Math.hypot(px - prevPlayerX, pz - prevPlayerZ);
            if ((pDist > 0.04 || (++playerRippleTick % 8 == 0)) && RIPPLES.size() < 120) {
                RIPPLES.add(new Ripple(px, Math.floor(py) + 0.88, pz, pDist > 0.04 ? 0.95F : 0.65F, 0.65F, 0xAABAE6FD));
            }
        }
        prevPlayerX = px; prevPlayerZ = pz;

        // 4. Nighttime Glowing Fireflies
        long tod = mc.level.getOverworldClockTime() % 24000L;
        boolean isNight = tod >= 12300L && tod <= 23500L;
        if (overworld && isNight && !raining && cfg.getBool("amb_fireflies", true)) {
            TextureAtlasSprite gsp = glowSprite(mc);
            if (gsp != null) {
                int ffCount = Math.max(1, (int) Math.round(3 * cfg.getDouble("amb_firefly_density", 1.0)));
                float ffGlow = (float) cfg.getDouble("amb_firefly_glow", 1.0);
                for (int i = 0; i < ffCount; i++) {
                    double fx = px + (RNG.nextDouble() - 0.5) * 32.0;
                    double fz = pz + (RNG.nextDouble() - 0.5) * 32.0;
                    int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(fx), (int) Math.floor(fz));
                    if (Math.abs(topY - py) <= 14) {
                        mc.particleEngine.add(new AmbientParticles.GlowFireflyParticle(mc.level, fx, topY + 0.6 + RNG.nextDouble() * 2.2, fz, gsp, ffGlow));
                    }
                }
            }
        }

        // 5. Visible Wind Ribbons & Sunlit Pollen/Dust Motes
        int maxRibbons = Math.max(2, (int) Math.round(12 * cfg.getDouble("amb_wind_ribbon_density", 1.0)));
        if (overworld && cfg.getBool("amb_wind_ribbons", true) && Math.hypot(windX, windZ) > 0.12 && WIND_RIBBONS.size() < maxRibbons && RNG.nextInt(4) == 0) {
            double sx = px + (RNG.nextDouble() - 0.5) * 36.0 - windX * 14.0;
            double sz = pz + (RNG.nextDouble() - 0.5) * 36.0 - windZ * 14.0;
            int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(sx), (int) Math.floor(sz));
            double sy = Math.max(py - 2.0, topY + 1.2 + RNG.nextDouble() * 5.0);
            WIND_RIBBONS.add(new WindRibbon(sx, sy, sz, windX * 18.0, (RNG.nextDouble() - 0.5) * 0.4, windZ * 18.0, 1.35F));
        }
        if (overworld && !raining && cfg.getBool("amb_dust_motes", true) && RNG.nextInt(2) == 0) {
            TextureAtlasSprite psp = petalSprite(mc);
            if (psp != null) {
                mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                    mc.level, px + (RNG.nextDouble() - 0.5) * 18.0, py + 0.5 + RNG.nextDouble() * 4.0, pz + (RNG.nextDouble() - 0.5) * 18.0,
                    psp, 0xFFFEF3C7, 0.025F, false, false
                ));
            }
        }

        // 6. Biome Spores & Nether Embers
        if ("minecraft:the_nether".equals(dim) && cfg.getBool("amb_nether_embers", true)) {
            TextureAtlasSprite gsp = glowSprite(mc);
            if (gsp != null) {
                for (int i = 0; i < 2; i++) {
                    mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                        mc.level, px + (RNG.nextDouble() - 0.5) * 24.0, py - 2.0 + RNG.nextDouble() * 6.0, pz + (RNG.nextDouble() - 0.5) * 24.0,
                        gsp, RNG.nextBoolean() ? 0xFFF97316 : 0xFFFACC15, 0.04F, true, true
                    ));
                }
            }
        } else if ("minecraft:the_end".equals(dim) && cfg.getBool("amb_biome_spores", true)) {
            TextureAtlasSprite gsp = glowSprite(mc);
            if (gsp != null) {
                mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                    mc.level, px + (RNG.nextDouble() - 0.5) * 22.0, py + (RNG.nextDouble() - 0.5) * 8.0, pz + (RNG.nextDouble() - 0.5) * 22.0,
                    gsp, RNG.nextBoolean() ? 0xFFD946EF : 0xFF38BDF8, 0.035F, false, true
                ));
            }
        }

        // 7. Soaring Sky Birds
        int wantBirds = Math.max(2, Math.min(28, (int) Math.round(cfg.getDouble("amb_bird_count", 14.0))));
        if (overworld && !raining && cfg.getBool("amb_birds", true)) {
            while (BIRDS.size() > wantBirds) BIRDS.remove(BIRDS.size() - 1);
            while (BIRDS.size() < wantBirds) {
                double ang = RNG.nextDouble() * Math.PI * 2.0, dist = 16.0 + RNG.nextDouble() * 34.0;
                double bx = px + Math.cos(ang) * dist, bz = pz + Math.sin(ang) * dist;
                int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(bx), (int) Math.floor(bz));
                String biome = mc.level.getBiome(new BlockPos((int) Math.floor(bx), topY, (int) Math.floor(bz))).unwrapKey().map(k -> k.identifier().getPath()).orElse("");
                boolean sea = biome.contains("ocean") || biome.contains("beach");
                int wCol = sea ? 0xFFF1F5F9 : (biome.contains("dark") ? 0xFF27272A : 0xFF785A44);
                int bCol = sea ? 0xFFCBD5E1 : 0xFF3F2E24;
                BIRDS.add(new AmbientBird(bx, Math.max(py + 14.0, topY + 18.0 + RNG.nextDouble() * 18.0), bz, RNG.nextDouble() * Math.PI * 2.0, 5.5 + RNG.nextDouble() * 3.0, wCol, bCol));
            }
        } else {
            BIRDS.clear();
        }
    }

    public static void emitGizmos(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("amb_enabled", true)) return;

        long nowNs = System.nanoTime();
        float dt = Math.min(0.05F, Math.max(0.001F, (nowNs - lastFrameNs) / 1_000_000_000.0F));
        lastFrameNs = nowNs;

        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        boolean overworld = "minecraft:overworld".equals(mc.level.dimension().identifier().toString());

        // 1. Directional Wind-Driven Slanted Rain Streaks
        if (overworld && mc.level.isRaining() && cfg.getBool("amb_rain_dir", true)) {
            int want = Math.max(20, (int) Math.round(110 * cfg.getDouble("amb_rain_density", 1.0)));
            while (RAIN_STREAKS.size() > want) RAIN_STREAKS.remove(RAIN_STREAKS.size() - 1);
            while (RAIN_STREAKS.size() < want) {
                RAIN_STREAKS.add(new RainStreak(
                    px + (RNG.nextDouble() - 0.5) * 26.0, py + 8.0 + RNG.nextDouble() * 12.0, pz + (RNG.nextDouble() - 0.5) * 26.0,
                    22.0 + RNG.nextDouble() * 8.0, 0.65F + RNG.nextFloat() * 0.45F
                ));
            }
            double slant = cfg.getDouble("amb_rain_slant", 1.0);
            double vx = windX * 14.0 * slant, vz = windZ * 14.0 * slant;
            for (int i = 0; i < RAIN_STREAKS.size(); i++) {
                RainStreak r = RAIN_STREAKS.get(i);
                r.x += vx * dt; r.y -= r.speed * dt; r.z += vz * dt;
                int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(r.x), (int) Math.floor(r.z));
                if (r.y < topY || Math.hypot(r.x - px, r.z - pz) > 19.0) {
                    r.x = px + (RNG.nextDouble() - 0.5) * 26.0 - windX * 4.0;
                    r.y = Math.max(py + 10.0, topY + 12.0 + RNG.nextDouble() * 8.0);
                    r.z = pz + (RNG.nextDouble() - 0.5) * 26.0 - windZ * 4.0;
                }
                if (r.y >= topY) {
                    double dx = (vx / r.speed) * r.len, dz = (vz / r.speed) * r.len;
                    Gizmos.line(new Vec3(r.x, r.y, r.z), new Vec3(r.x + dx, r.y - r.len, r.z + dz), 0x8893C5FD, 1.35F);
                }
            }
        } else if (!RAIN_STREAKS.isEmpty()) {
            RAIN_STREAKS.clear();
        }

        // 2. Expanding Rain / Boat / Player Ripples
        for (int i = RIPPLES.size() - 1; i >= 0; i--) {
            Ripple rp = RIPPLES.get(i);
            rp.age += dt;
            if (rp.age >= rp.maxAge) { RIPPLES.remove(i); continue; }
            float t = rp.age / rp.maxAge;
            rp.radius = 0.08F + rp.maxRadius * t;
            int baseA = (rp.rgb >>> 24) & 0xFF;
            int a = Math.max(8, Math.round(baseA * (1.0F - t)));
            Gizmos.circle(new Vec3(rp.x, rp.y, rp.z), rp.radius, GizmoStyle.stroke((a << 24) | (rp.rgb & 0x00FFFFFF), 1.4F));
        }

        // 3. Boat V-Wake Wave Crests
        for (int i = BOAT_WAKES.size() - 1; i >= 0; i--) {
            WakePoint wp = BOAT_WAKES.get(i);
            wp.age += dt;
            if (wp.age >= wp.maxAge) { BOAT_WAKES.remove(i); continue; }
            float t = wp.age / wp.maxAge;
            double spread = 0.45 + wp.width * t;
            int a = Math.max(6, Math.round(175 * (1.0F - t)));
            int col = (a << 24) | 0xE0F2FE;
            Vec3 left = new Vec3(wp.x + wp.nx * spread, wp.y, wp.z + wp.nz * spread);
            Vec3 right = new Vec3(wp.x - wp.nx * spread, wp.y, wp.z - wp.nz * spread);
            Vec3 mid = new Vec3(wp.x, wp.y + 0.02 * (1.0 - t), wp.z);
            Gizmos.line(left, mid, col, 2.0F);
            Gizmos.line(right, mid, col, 2.0F);
        }

        // 4. Wind Stream Ribbons
        for (int i = WIND_RIBBONS.size() - 1; i >= 0; i--) {
            WindRibbon wr = WIND_RIBBONS.get(i);
            wr.age += dt;
            if (wr.age >= wr.maxAge) { WIND_RIBBONS.remove(i); continue; }
            wr.x += wr.vx * dt;
            wr.y += (wr.vy + Math.sin(wr.age * 5.0) * 0.45) * dt;
            wr.z += wr.vz * dt;
            wr.trail.add(new Vec3(wr.x, wr.y, wr.z));
            if (wr.trail.size() > 12) wr.trail.remove(0);
            float t = wr.age / wr.maxAge;
            int baseA = Math.round(90 * (float) Math.sin(t * Math.PI));
            for (int k = 1; k < wr.trail.size(); k++) {
                int segA = Math.max(4, (baseA * k) / wr.trail.size());
                Gizmos.line(wr.trail.get(k - 1), wr.trail.get(k), (segA << 24) | 0xE2E8F0, 1.3F);
            }
        }

        // 5. Soaring Sky Birds
        for (int i = 0; i < BIRDS.size(); i++) {
            AmbientBird b = BIRDS.get(i);
            b.yaw += Math.sin(System.currentTimeMillis() / 1600.0 + i) * 0.35 * dt;
            double fwdX = Math.cos(b.yaw), fwdZ = Math.sin(b.yaw);
            b.x += (fwdX * b.speed + windX * 1.5) * dt;
            b.z += (fwdZ * b.speed + windZ * 1.5) * dt;
            b.wingPhase += dt * 11.0;

            double dist = Math.hypot(b.x - px, b.z - pz);
            if (dist > 60.0) b.yaw = Math.atan2(pz - b.z, px - b.x) + (RNG.nextDouble() - 0.5) * 0.5;

            double flapCycle = Math.sin(b.wingPhase * 0.25 + i);
            double wingY = (flapCycle > 0.1) ? Math.sin(b.wingPhase) * 0.28 : 0.06;
            double rx = -fwdZ, rz = fwdX;
            Vec3 center = new Vec3(b.x, b.y, b.z);
            Vec3 nose = new Vec3(b.x + fwdX * 0.32, b.y, b.z + fwdZ * 0.32);
            Vec3 tail = new Vec3(b.x - fwdX * 0.32, b.y, b.z - fwdZ * 0.32);
            Vec3 lTip = new Vec3(b.x + rx * 0.55 - fwdX * 0.1, b.y + wingY, b.z + rz * 0.55 - fwdZ * 0.1);
            Vec3 rTip = new Vec3(b.x - rx * 0.55 - fwdX * 0.1, b.y + wingY, b.z - rz * 0.55 - fwdZ * 0.1);

            Gizmos.line(tail, nose, b.bodyColor, 3.0F);
            Gizmos.line(center, lTip, b.wingColor, 2.5F);
            Gizmos.line(center, rTip, b.wingColor, 2.5F);
        }
    }
}