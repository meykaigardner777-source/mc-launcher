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

    private static final class Footprint {
        final double x, y, z, fwdX, fwdZ, rightX, rightZ;
        float age, maxAge;
        final int rgb;
        Footprint(double x, double y, double z, double fwdX, double fwdZ, int rgb) {
            this.x = x; this.y = y; this.z = z;
            this.fwdX = fwdX; this.fwdZ = fwdZ;
            this.rightX = -fwdZ; this.rightZ = fwdX;
            this.maxAge = 16.0F;
            this.rgb = rgb;
        }
    }

    private static final List<Ripple> RIPPLES = new ArrayList<Ripple>();
    private static final List<RainStreak> RAIN_STREAKS = new ArrayList<RainStreak>();
    private static final List<WakePoint> BOAT_WAKES = new ArrayList<WakePoint>();
    private static final List<WindRibbon> WIND_RIBBONS = new ArrayList<WindRibbon>();
    private static final List<AmbientBird> BIRDS = new ArrayList<AmbientBird>();
    private static final List<Footprint> FOOTPRINTS = new ArrayList<Footprint>();
    private static final Map<Integer, Vec3> PREV_BOAT_POS = new HashMap<Integer, Vec3>();
    private static final Random RNG = new Random();

    private static volatile float windX = 0.45F, windZ = 0.25F;
    private static long lastFrameNs = System.nanoTime();
    private static double prevPlayerX = 0, prevPlayerZ = 0, lastFootX = 0, lastFootZ = 0;
    private static boolean footSideLeft = true, wasInAir = false;
    private static int playerRippleTick = 0, breathTick = 0, tickCounter = 0;
    private static TextureAtlasSprite cachedWaterSprite = null, cachedGlowSprite = null, cachedPetalSprite = null, cachedWoodSprite = null;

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
            try { cachedPetalSprite = mc.getModelManager().getBlockStateModelSet().getParticleMaterial(Blocks.SNOW_BLOCK.defaultBlockState()).sprite(); } catch (Throwable ignored) {}
        }
        return cachedPetalSprite;
    }

    private static TextureAtlasSprite woodSprite(Minecraft mc) {
        if (cachedWoodSprite == null && mc != null) {
            try { cachedWoodSprite = mc.getModelManager().getBlockStateModelSet().getParticleMaterial(Blocks.OAK_LOG.defaultBlockState()).sprite(); } catch (Throwable ignored) {}
        }
        return cachedWoodSprite;
    }

    public static void tick(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("amb_enabled", true)) {
            RIPPLES.clear(); RAIN_STREAKS.clear(); BOAT_WAKES.clear(); WIND_RIBBONS.clear(); BIRDS.clear(); FOOTPRINTS.clear();
            return;
        }

        tickCounter++;
        double intensity = Math.max(0.25, Math.min(2.0, cfg.getDouble("amb_intensity", 1.0)));
        double tSec = System.currentTimeMillis() / 1000.0;
        double wMul = cfg.getDouble("amb_wind_strength", 1.0) * (mc.level.isRaining() ? 1.65 : 1.0);
        double wAng = Math.sin(tSec * 0.08) * 1.4 + Math.cos(tSec * 0.03) * 0.8;
        windX = (float) (Math.cos(wAng) * 0.35 * wMul);
        windZ = (float) (Math.sin(wAng) * 0.35 * wMul);

        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        String dim = mc.level.dimension().identifier().toString();
        boolean overworld = "minecraft:overworld".equals(dim);
        boolean raining = mc.level.isRaining();
        long tod = mc.level.getOverworldClockTime() % 24000L;
        BlockPos playerPos = mc.player.blockPosition();
        String curBiome = "";
        try { curBiome = mc.level.getBiome(playerPos).unwrapKey().map(k -> k.identifier().getPath()).orElse(""); } catch (Throwable ignored) {}

        // 1. Falling Leaves & Twigs
        if (overworld && (cfg.getBool("amb_leaves", true) || cfg.getBool("amb_twigs", true))) {
            boolean doLeaves = cfg.getBool("amb_leaves", true);
            boolean doTwigs = cfg.getBool("amb_twigs", true);
            int attempts = Math.max(1, (int) Math.round(6 * cfg.getDouble("amb_leaf_density", 1.2) * intensity));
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
                    if (doLeaves) {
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
                    }
                    if (doTwigs && i == 0 && RNG.nextInt(8) == 0 && woodSprite(mc) != null) {
                        mc.particleEngine.add(new AmbientParticles.FallingDripParticle(
                            mc.level, bx + 0.5, by - 0.15, bz + 0.5,
                            windX * 0.04, -0.04, windZ * 0.04,
                            woodSprite(mc), 0xFF6B4E31, 0.045F, false
                        ));
                    }
                } catch (Throwable ignored) {}
            }
        }

        // 2. Rain Splashes + Expanding Puddle Ripples
        if (overworld && raining && cfg.getBool("amb_rain_splashes", true)) {
            TextureAtlasSprite wsp = waterSprite(mc);
            double spDens = cfg.getDouble("amb_splash_density", 1.0) * intensity;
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
                if (RIPPLES.size() < 140 && (onWater || RNG.nextInt(2) == 0)) {
                    RIPPLES.add(new Ripple(rx, topY + 0.03, rz, onWater ? 0.52F : 0.30F, 0.45F, onWater ? 0xBBE0F2FE : 0x88BAE6FD));
                }
            }
        }

        // 3. Boat Wake Waves, Player Wading Ripples & Aquatic Fish Bubbles
        if (cfg.getBool("amb_boat_waves", true) || cfg.getBool("amb_fish_bubbles", true)) {
            boolean doBoats = cfg.getBool("amb_boat_waves", true);
            boolean doFish = cfg.getBool("amb_fish_bubbles", true);
            TextureAtlasSprite wsp = waterSprite(mc);
            float wakeScale = (float) cfg.getDouble("amb_boat_wake_size", 1.0);
            for (Entity e : mc.level.entitiesForRendering()) {
                String clsName = e.getClass().getSimpleName();
                if (doBoats && clsName.contains("Boat")) {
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
                        if (RIPPLES.size() < 140) RIPPLES.add(new Ripple(sx, cur.y + 0.06, sz, 1.35F * wakeScale, 0.95F, 0xCCFFFFFF));
                    }
                } else if (doFish && wsp != null && e.isInWater() && (clsName.contains("Fish") || clsName.contains("Salmon") || clsName.contains("Cod") || clsName.contains("Squid") || clsName.contains("Dolphin")) && RNG.nextInt(5) == 0) {
                    mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                        mc.level, e.getX(), e.getY() + 0.2, e.getZ(), wsp, 0xFFBAE6FD, 0.04F, true, false
                    ));
                }
            }
        }
        if (cfg.getBool("amb_water_ripples", true) && mc.player.isInWater()) {
            double pDist = Math.hypot(px - prevPlayerX, pz - prevPlayerZ);
            if ((pDist > 0.04 || (++playerRippleTick % 8 == 0)) && RIPPLES.size() < 140) {
                RIPPLES.add(new Ripple(px, Math.floor(py) + 0.88, pz, pDist > 0.04 ? 0.95F : 0.65F, 0.65F, 0.0F > 1 ? 0 : 0xAABAE6FD));
            }
        }

        // 4. Player Locomotion: Bootprints, Step Puffs, Cold Breath & Eating Crumbs
        boolean grounded = !mc.level.getBlockState(BlockPos.containing(px, py - 0.18, pz)).isAir();
        double movedDist = Math.hypot(px - prevPlayerX, pz - prevPlayerZ);
        if (cfg.getBool("amb_footprints", true) && grounded && !mc.player.isInWater()) {
            double stepDist = Math.hypot(px - lastFootX, pz - lastFootZ);
            if (stepDist >= 0.72) {
                BlockPos below = BlockPos.containing(px, py - 0.25, pz);
                String bPath = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(below).getBlock()).getPath();
                if (bPath.contains("sand") || bPath.contains("snow") || bPath.contains("mud") || bPath.contains("dirt") || bPath.contains("gravel") || bPath.contains("soul")) {
                    double yr = Math.toRadians(mc.player.getYRot());
                    double fwdX = -Math.sin(yr), fwdZ = Math.cos(yr);
                    double rightX = -fwdZ, rightZ = fwdX;
                    double lat = (footSideLeft ? -0.14 : 0.14);
                    footSideLeft = !footSideLeft;
                    int fCol = bPath.contains("snow") ? 0xAACBD5E1 : (bPath.contains("sand") ? 0xAA9A7B4F : 0xAA292524);
                    if (FOOTPRINTS.size() > 60) FOOTPRINTS.remove(0);
                    FOOTPRINTS.add(new Footprint(px + rightX * lat, Math.floor(py) + 0.02, pz + rightZ * lat, fwdX, fwdZ, fCol));
                    lastFootX = px; lastFootZ = pz;
                }
            }
        }
        if (cfg.getBool("amb_step_puffs", true) && petalSprite(mc) != null) {
            boolean landing = wasInAir && grounded;
            if ((landing || (grounded && mc.player.isSprinting() && tickCounter % 3 == 0 && movedDist > 0.15)) && !mc.player.isInWater()) {
                int cnt = landing ? 5 : 2;
                for (int i = 0; i < cnt; i++) {
                    mc.particleEngine.add(new AmbientParticles.MistWispParticle(
                        mc.level, px + (RNG.nextDouble() - 0.5) * 0.4, py + 0.1, pz + (RNG.nextDouble() - 0.5) * 0.4,
                        petalSprite(mc), 0xFFD6D3D1, 0.055F, 0.45F, 14
                    ));
                }
            }
        }
        wasInAir = !grounded && !mc.player.isInWater();

        if (cfg.getBool("amb_cold_breath", true) && petalSprite(mc) != null && (curBiome.contains("snow") || curBiome.contains("frozen") || curBiome.contains("ice") || curBiome.contains("peaks") || curBiome.contains("grove"))) {
            if (++breathTick % 34 == 0) {
                double yr = Math.toRadians(mc.player.getYRot());
                double fwdX = -Math.sin(yr), fwdZ = Math.cos(yr);
                mc.particleEngine.add(new AmbientParticles.MistWispParticle(
                    mc.level, px + fwdX * 0.35, py + 1.48, pz + fwdZ * 0.35,
                    petalSprite(mc), 0xFFF1F5F9, 0.065F, 0.50F, 22
                ));
            }
        }
        if (cfg.getBool("amb_eating_fx", true) && mc.player.isUsingItem() && tickCounter % 3 == 0 && woodSprite(mc) != null) {
            double yr = Math.toRadians(mc.player.getYRot());
            mc.particleEngine.add(new AmbientParticles.FallingDripParticle(
                mc.level, px - Math.sin(yr) * 0.35 + (RNG.nextDouble() - 0.5) * 0.12, py + 1.42, pz + Math.cos(yr) * 0.35 + (RNG.nextDouble() - 0.5) * 0.12,
                (RNG.nextDouble() - 0.5) * 0.04, 0.04, (RNG.nextDouble() - 0.5) * 0.04,
                woodSprite(mc), 0xFFE2A86B, 0.032F, false
            ));
        }

        prevPlayerX = px; prevPlayerZ = pz;

        // 5. Nighttime Glowing Fireflies
        boolean isNight = tod >= 12300L && tod <= 23500L;
        if (overworld && isNight && !raining && cfg.getBool("amb_fireflies", true)) {
            TextureAtlasSprite gsp = glowSprite(mc);
            if (gsp != null) {
                int ffCount = Math.max(1, (int) Math.round(3 * cfg.getDouble("amb_firefly_density", 1.0) * intensity));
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

        // 6. Morning Valley Mist, Wind Ribbons & Pollen Motes
        if (overworld && cfg.getBool("amb_ground_mist", true) && petalSprite(mc) != null && (tod >= 22800L || tod <= 1800L) && RNG.nextInt(2) == 0) {
            double mx = px + (RNG.nextDouble() - 0.5) * 26.0, mz = pz + (RNG.nextDouble() - 0.5) * 26.0;
            int ty = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(mx), (int) Math.floor(mz));
            if (Math.abs(ty - py) <= 14) {
                mc.particleEngine.add(new AmbientParticles.MistWispParticle(mc.level, mx, ty + 0.55, mz, petalSprite(mc), 0xFFE2E8F0, 0.35F, 0.22F, 65));
            }
        }
        int maxRibbons = Math.max(2, (int) Math.round(12 * cfg.getDouble("amb_wind_ribbon_density", 1.0) * intensity));
        if (overworld && cfg.getBool("amb_wind_ribbons", true) && Math.hypot(windX, windZ) > 0.12 && WIND_RIBBONS.size() < maxRibbons && RNG.nextInt(4) == 0) {
            double sx = px + (RNG.nextDouble() - 0.5) * 36.0 - windX * 14.0;
            double sz = pz + (RNG.nextDouble() - 0.5) * 36.0 - windZ * 14.0;
            int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(sx), (int) Math.floor(sz));
            double sy = Math.max(py - 2.0, topY + 1.2 + RNG.nextDouble() * 5.0);
            WIND_RIBBONS.add(new WindRibbon(sx, sy, sz, windX * 18.0, (RNG.nextDouble() - 0.5) * 0.4, windZ * 18.0, 1.35F));
        }
        if (overworld && !raining && cfg.getBool("amb_dust_motes", true) && RNG.nextInt(2) == 0 && petalSprite(mc) != null) {
            mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                mc.level, px + (RNG.nextDouble() - 0.5) * 18.0, py + 0.5 + RNG.nextDouble() * 4.0, pz + (RNG.nextDouble() - 0.5) * 18.0,
                petalSprite(mc), 0xFFFEF3C7, 0.025F, false, false
            ));
        }

        // 7. Environmental Block Details (Waterfalls, Lava Bubbles, Shoreline, Dripstone, Sculk, Lilies)
        if (tickCounter % 2 == 0) {
            TextureAtlasSprite wsp = waterSprite(mc), gsp = glowSprite(mc);
            BlockPos.MutableBlockPos bp = new BlockPos.MutableBlockPos();
            boolean doWf = cfg.getBool("amb_waterfalls", true);
            boolean doLava = cfg.getBool("amb_lava_bubbles", true);
            boolean doShore = cfg.getBool("amb_shoreline_waves", true);
            boolean doDrip = cfg.getBool("amb_dripstone", true);
            boolean doSculk = cfg.getBool("amb_sculk_waves", true);
            boolean doLily = cfg.getBool("amb_lily_drift", true);

            for (int i = 0; i < 10; i++) {
                int bx = (int) Math.floor(px) + RNG.nextInt(25) - 12;
                int by = (int) Math.floor(py) + RNG.nextInt(14) - 6;
                int bz = (int) Math.floor(pz) + RNG.nextInt(25) - 12;
                bp.set(bx, by, bz);
                BlockState st = mc.level.getBlockState(bp);
                if (st.isAir()) continue;
                String bPath = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
                if (doLava && "lava".equals(bPath) && mc.level.getBlockState(bp.above()).isAir() && gsp != null && RNG.nextInt(3) == 0) {
                    mc.particleEngine.add(new AmbientParticles.FallingDripParticle(mc.level, bx + RNG.nextDouble(), by + 0.92, bz + RNG.nextDouble(), (RNG.nextDouble() - 0.5) * 0.04, 0.11 + RNG.nextDouble() * 0.06, (RNG.nextDouble() - 0.5) * 0.04, gsp, 0xFFF97316, 0.05F, true));
                } else if (doDrip && bPath.contains("dripstone") && mc.level.getBlockState(bp.below()).isAir() && wsp != null && RNG.nextInt(4) == 0) {
                    mc.particleEngine.add(new AmbientParticles.FallingDripParticle(mc.level, bx + 0.5, by - 0.05, bz + 0.5, 0.0, -0.02, 0.0, wsp, 0xFF38BDF8, 0.035F, false));
                } else if (doSculk && (bPath.contains("sculk_sensor") || bPath.contains("sculk_shrieker")) && RIPPLES.size() < 140 && RNG.nextInt(6) == 0) {
                    RIPPLES.add(new Ripple(bx + 0.5, by + 0.55, bz + 0.5, 1.4F, 0.9F, 0xCC22D3EE));
                } else if (doLily && bPath.contains("lily_pad") && RIPPLES.size() < 140 && RNG.nextInt(8) == 0) {
                    RIPPLES.add(new Ripple(bx + 0.5, by + 0.05, bz + 0.5, 0.65F, 0.85F, 0x66A7F3D0));
                } else if (doWf && "water".equals(bPath) && wsp != null && !mc.level.getFluidState(bp.above()).isEmpty() && mc.level.getFluidState(bp.below()).isEmpty() && !mc.level.getBlockState(bp.below()).isAir()) {
                    mc.particleEngine.add(new AmbientParticles.SplashDropletParticle(mc.level, bx + 0.5, by + 0.25, bz + 0.5, (RNG.nextDouble() - 0.5) * 0.14, 0.12, (RNG.nextDouble() - 0.5) * 0.14, wsp, 0.065F));
                    if (petalSprite(mc) != null) mc.particleEngine.add(new AmbientParticles.MistWispParticle(mc.level, bx + 0.5, by + 0.4, bz + 0.5, petalSprite(mc), 0xFFE0F2FE, 0.14F, 0.35F, 24));
                } else if (doShore && "water".equals(bPath) && mc.level.getBlockState(bp.above()).isAir() && !mc.level.getBlockState(bp.north()).isAir() && mc.level.getFluidState(bp.north()).isEmpty() && RIPPLES.size() < 140 && RNG.nextInt(5) == 0) {
                    RIPPLES.add(new Ripple(bx + 0.5, by + 0.90, bz + 0.5, 0.72F, 0.75F, 0x99E0F2FE));
                }
            }
        }

        // 8. Biome Spores, Cave Motes & Nether Embers
        if ("minecraft:the_nether".equals(dim) && cfg.getBool("amb_nether_embers", true)) {
            TextureAtlasSprite gsp = glowSprite(mc);
            if (gsp != null) {
                int cnt = Math.max(1, (int) Math.round(2 * intensity));
                for (int i = 0; i < cnt; i++) {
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
        } else if (overworld && py < 0 && cfg.getBool("amb_cave_motes", true) && glowSprite(mc) != null && RNG.nextInt(2) == 0) {
            mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                mc.level, px + (RNG.nextDouble() - 0.5) * 18.0, py + (RNG.nextDouble() - 0.5) * 6.0, pz + (RNG.nextDouble() - 0.5) * 18.0,
                glowSprite(mc), 0xFF22D3EE, 0.032F, false, true
            ));
        }

        // 9. Soaring Sky Birds
        int wantBirds = Math.max(2, Math.min(28, (int) Math.round(cfg.getDouble("amb_bird_count", 14.0) * Math.min(1.5, intensity))));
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

        double intensity = Math.max(0.25, Math.min(2.0, cfg.getDouble("amb_intensity", 1.0)));
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        boolean overworld = "minecraft:overworld".equals(mc.level.dimension().identifier().toString());
        long tod = mc.level.getOverworldClockTime() % 24000L;

        // 1. Directional Wind-Driven Slanted Rain Streaks
        if (overworld && mc.level.isRaining() && cfg.getBool("amb_rain_dir", true)) {
            int want = Math.max(20, (int) Math.round(110 * cfg.getDouble("amb_rain_density", 1.0) * intensity));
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

        // 2. Sunrise / Sunset Crepuscular Sunbeams
        if (overworld && !mc.level.isRaining() && cfg.getBool("amb_god_rays", true)) {
            boolean sunrise = (tod >= 22600L || tod <= 1400L);
            boolean sunset = (tod >= 11600L && tod <= 13400L);
            if (sunrise || sunset) {
                double dirX = sunrise ? 0.85 : -0.85;
                for (int r = 0; r < 5; r++) {
                    double rx = px + (r - 2) * 5.5 + Math.sin(System.currentTimeMillis() / 2400.0 + r) * 1.5;
                    double rz = pz + (r % 2 == 0 ? 4.0 : -4.0);
                    Vec3 top = new Vec3(rx + dirX * 14.0, py + 16.0, rz - 4.0);
                    Vec3 bot = new Vec3(rx, py - 2.0, rz);
                    Gizmos.line(top, bot, sunrise ? 0x22FDE047 : 0x22FB923C, 7.0F);
                }
            }
        }

        // 3. Expanding Rain / Boat / Player / Sculk Ripples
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

        // 4. Stepped Bootprint Decals
        for (int i = FOOTPRINTS.size() - 1; i >= 0; i--) {
            Footprint fp = FOOTPRINTS.get(i);
            fp.age += dt;
            if (fp.age >= fp.maxAge) { FOOTPRINTS.remove(i); continue; }
            float fade = 1.0F - (fp.age / fp.maxAge);
            int baseA = (fp.rgb >>> 24) & 0xFF;
            int col = (Math.max(6, Math.round(baseA * fade)) << 24) | (fp.rgb & 0x00FFFFFF);
            Vec3 p0 = new Vec3(fp.x - fp.fwdX * 0.09, fp.y, fp.z - fp.fwdZ * 0.09);
            Vec3 p1 = new Vec3(fp.x + fp.fwdX * 0.09, fp.y, fp.z + fp.fwdZ * 0.09);
            Gizmos.line(p0, p1, col, 4.5F);
        }

        // 5. Boat V-Wake Wave Crests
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

        // 6. Wind Stream Ribbons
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

        // 7. Soaring Sky Birds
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

        // 8. Cave Bat Echo Shimmer
        if (cfg.getBool("amb_cave_bats", true) && py < 45) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e.getClass().getSimpleName().contains("Bat") && (tickCounter % 18 == 0) && RIPPLES.size() < 140) {
                    RIPPLES.add(new Ripple(e.getX(), e.getY() + 0.3, e.getZ(), 1.1F, 0.65F, 0x55A855F7));
                }
            }
        }
    }
}