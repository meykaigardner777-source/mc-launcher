package dev.aetheria.client;

import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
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

    private static final class ShoreWave {
        final double x, y, z, dirX, dirZ, tangentX, tangentZ;
        float age, maxAge;
        ShoreWave(double x, double y, double z, double dirX, double dirZ) {
            this.x = x; this.y = y; this.z = z;
            this.dirX = dirX; this.dirZ = dirZ;
            this.tangentX = -dirZ; this.tangentZ = dirX;
            this.maxAge = 2.0F;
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
        double x, y, z, vx, vy, vz, phase;
        float age, maxAge;
        final int rgb;
        final List<Vec3> trail = new ArrayList<Vec3>();
        WindRibbon(double x, double y, double z, double vx, double vy, double vz, float maxAge, int rgb) {
            this.x = x; this.y = y; this.z = z; this.vx = vx; this.vy = vy; this.vz = vz; this.maxAge = maxAge; this.rgb = rgb;
            this.phase = Math.random() * 6.28;
            trail.add(new Vec3(x, y, z));
        }
    }

    private static final class AmbientBird {
        double x, y, z, yaw, bank, speed, wingPhase;
        final int wingColor, wingTipColor, bodyColor;
        AmbientBird(double x, double y, double z, double yaw, double speed, int wingColor, int wingTipColor, int bodyColor) {
            this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.speed = speed;
            this.wingColor = wingColor; this.wingTipColor = wingTipColor; this.bodyColor = bodyColor;
            this.wingPhase = Math.random() * 6.28;
        }
    }

    private static final class Butterfly {
        double x, y, z, yaw, bobPhase, flapPhase, speed;
        final int col1, col2;
        Butterfly(double x, double y, double z, int col1, int col2) {
            this.x = x; this.y = y; this.z = z; this.col1 = col1; this.col2 = col2;
            this.yaw = Math.random() * 6.28; this.bobPhase = Math.random() * 6.28; this.flapPhase = Math.random() * 6.28;
            this.speed = 1.4 + Math.random() * 0.9;
        }
    }

    private static final class Footprint {
        final double x, y, z, fwdX, fwdZ, rightX, rightZ;
        float age, maxAge;
        final int rgb, innerRgb;
        Footprint(double x, double y, double z, double fwdX, double fwdZ, int rgb, int innerRgb) {
            this.x = x; this.y = y; this.z = z;
            this.fwdX = fwdX; this.fwdZ = fwdZ;
            this.rightX = -fwdZ; this.rightZ = fwdX;
            this.maxAge = 12.0F;
            this.rgb = rgb;
            this.innerRgb = innerRgb;
        }
    }

    private static final class FootSurface {
        final BlockState state;
        final double topY;
        FootSurface(BlockState state, double topY) { this.state = state; this.topY = topY; }
    }

    private static final List<Ripple> RIPPLES = new ArrayList<Ripple>();
    private static final List<ShoreWave> SHORE_WAVES = new ArrayList<ShoreWave>();
    private static final List<WakePoint> BOAT_WAKES = new ArrayList<WakePoint>();
    private static final List<WindRibbon> WIND_RIBBONS = new ArrayList<WindRibbon>();
    private static final List<AmbientBird> BIRDS = new ArrayList<AmbientBird>();
    private static final List<Butterfly> BUTTERFLIES = new ArrayList<Butterfly>();
    private static final List<Footprint> FOOTPRINTS = new ArrayList<Footprint>();
    private static final Map<Integer, Vec3> PREV_BOAT_POS = new HashMap<Integer, Vec3>();

    private static final List<BlockPos> CACHED_DRIPSTONES = new ArrayList<BlockPos>();
    private static final List<BlockPos> CACHED_SCULKS = new ArrayList<BlockPos>();
    private static final List<BlockPos> CACHED_LAVAS = new ArrayList<BlockPos>();
    private static final List<BlockPos> CACHED_WATERFALLS = new ArrayList<BlockPos>();
    private static final List<BlockPos> CACHED_SHORES = new ArrayList<BlockPos>();
    private static final List<BlockPos> CACHED_LILIES = new ArrayList<BlockPos>();
    private static final List<BlockPos> CACHED_FIRES = new ArrayList<BlockPos>();
    private static final List<BlockPos> CACHED_FLOWERS = new ArrayList<BlockPos>();
    private static int scanSliceX = -10;

    private static final Random RNG = new Random();
    private static volatile float windX = 0.45F, windZ = 0.25F;
    private static double cloudDriftX = 0.0, cloudDriftZ = 0.0;
    private static long lastFrameNs = System.nanoTime(), lastStormFlashMs = 0L;

    private static double cloudHash2(int x, int z, int seed) {
        int h = (x * 374761393) ^ (z * 668265263) ^ (seed * 83492791);
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0x7FFFFFFF) / (double) 0x7FFFFFFF;
    }

    private static double cloudNoise2D(double x, double z, int seed) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double fx = x - ix, fz = z - iz;
        double ux = fx * fx * (3.0 - 2.0 * fx), uz = fz * fz * (3.0 - 2.0 * fz);
        double a = cloudHash2(ix, iz, seed), b = cloudHash2(ix + 1, iz, seed);
        double c = cloudHash2(ix, iz + 1, seed), d = cloudHash2(ix + 1, iz + 1, seed);
        double ab = a + (b - a) * ux, cd = c + (d - c) * ux;
        return ab + (cd - ab) * uz;
    }

    private static double cloudBankDensity(int cx, int cz, int layer) {
        double n1 = cloudNoise2D(cx * 0.18 + layer * 7.3, cz * 0.18 - layer * 5.1, layer + 11);
        double n2 = cloudNoise2D(cx * 0.38 - layer * 3.7, cz * 0.38 + layer * 9.4, layer + 53);
        double n3 = cloudNoise2D(cx * 0.76 + layer * 1.9, cz * 0.76 - layer * 2.3, layer + 97);
        return n1 * 0.62 + n2 * 0.26 + n3 * 0.12;
    }
    private static double prevPlayerX = 0, prevPlayerZ = 0, lastFootX = 0, lastFootZ = 0;
    private static boolean footSideLeft = true, wasInAir = false;
    private static int playerRippleTick = 0, breathTick = 0, tickCounter = 0;
    private static String lastAmbientDim = "", cachedBiome = "";
    private static TextureAtlasSprite cachedWaterSprite = null, cachedDotSprite = null, cachedOakSprite = null, cachedSpruceSprite = null, cachedBirchSprite = null;
    private static boolean itemOptChecked = false, tintMethodChecked = false;
    private static Constructor<?> itemOptCtor = null;
    private static Method itemTemplateMethod = null, setColorMethod = null;

    private AmbientEffectsEngine() {}

    public static float currentWindX() { return windX; }
    public static float currentWindZ() { return windZ; }

    public static void onRealRainImpact(Minecraft mc, double x, double y, double z) {
        if (mc == null || mc.level == null || mc.player == null || mc.isPaused()) return;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("amb_enabled", true) || !cfg.getBool("amb_rain_splashes", true)) return;
        double rate = Math.max(0.1, cfg.getDouble("amb_splash_density", 1.0) * cfg.getDouble("amb_intensity", 1.0));
        if (rate < 1.0 && RNG.nextDouble() > rate) return;

        BlockPos below = BlockPos.containing(x, y - 0.15, z);
        boolean onWater = !mc.level.getFluidState(below).isEmpty();
        TextureAtlasSprite wsp = waterSprite(mc);
        if (wsp != null) {
            int drops = Math.min(3, Math.max(1, (int) Math.round(rate)));
            for (int i = 0; i < drops; i++) {
                mc.particleEngine.add(new AmbientParticles.SplashDropletParticle(
                    mc.level, x, y + 0.03, z,
                    (RNG.nextDouble() - 0.5) * 0.08 + windX * 0.04,
                    0.08 + RNG.nextDouble() * 0.06,
                    (RNG.nextDouble() - 0.5) * 0.08 + windZ * 0.04,
                    wsp, 0.042F
                ));
            }
        }
        synchronized (RIPPLES) {
            int maxRipples = Math.min(54, Math.max(16, (int) Math.round(32 * rate)));
            if (RIPPLES.size() < maxRipples && (onWater || RNG.nextInt(3) == 0)) {
                RIPPLES.add(new Ripple(x, y + 0.025, z, onWater ? 0.56F : 0.32F, 0.48F, onWater ? 0xCCE0F2FE : 0x99BAE6FD));
            }
        }
    }

    private static TextureAtlasSprite waterSprite(Minecraft mc) {
        if (cachedWaterSprite == null && mc != null) {
            try { cachedWaterSprite = mc.getModelManager().getBlockStateModelSet().getParticleMaterial(Blocks.WATER.defaultBlockState()).sprite(); } catch (Throwable ignored) {}
        }
        return cachedWaterSprite;
    }

    private static TextureAtlasSprite dotSprite(Minecraft mc) {
        if (cachedDotSprite == null && mc != null) {
            try { cachedDotSprite = mc.getModelManager().getBlockStateModelSet().getParticleMaterial(Blocks.SNOW_BLOCK.defaultBlockState()).sprite(); } catch (Throwable ignored) {}
        }
        return cachedDotSprite;
    }

    private static TextureAtlasSprite barkSprite(Minecraft mc, String leafPath) {
        if (mc == null) return null;
        try {
            if (leafPath.contains("spruce")) {
                if (cachedSpruceSprite == null) cachedSpruceSprite = mc.getModelManager().getBlockStateModelSet().getParticleMaterial(Blocks.SPRUCE_LOG.defaultBlockState()).sprite();
                return cachedSpruceSprite;
            }
            if (leafPath.contains("birch")) {
                if (cachedBirchSprite == null) cachedBirchSprite = mc.getModelManager().getBlockStateModelSet().getParticleMaterial(Blocks.BIRCH_LOG.defaultBlockState()).sprite();
                return cachedBirchSprite;
            }
            if (cachedOakSprite == null) cachedOakSprite = mc.getModelManager().getBlockStateModelSet().getParticleMaterial(Blocks.OAK_LOG.defaultBlockState()).sprite();
            return cachedOakSprite;
        } catch (Throwable ignored) { return null; }
    }

    private static void tintParticle(Particle p, float r, float g, float b) {
        try {
            if (!tintMethodChecked) {
                tintMethodChecked = true;
                for (Class<?> c = p.getClass(); c != null; c = c.getSuperclass()) {
                    try {
                        setColorMethod = c.getDeclaredMethod("setColor", float.class, float.class, float.class);
                        setColorMethod.setAccessible(true);
                        break;
                    } catch (Throwable ignored) {}
                }
            }
            if (setColorMethod != null) setColorMethod.invoke(p, Float.valueOf(r), Float.valueOf(g), Float.valueOf(b));
        } catch (Throwable ignored) {}
    }

    private static void spawnSoftVapor(Minecraft mc, ParticleOptions type, double x, double y, double z,
                                       double vx, double vy, double vz, float r, float g, float b, float scale, int life) {
        try {
            Particle p = mc.particleEngine.createParticle(type, x, y, z, vx, vy, vz);
            if (p != null) {
                tintParticle(p, r, g, b);
                p.scale(scale);
                if (life > 0) p.setLifetime(life);
            }
        } catch (Throwable ignored) {}
    }

    private static void spawnItemCrumbs(Minecraft mc, ItemStack stack, double x, double y, double z, double vx, double vy, double vz) {
        if (mc == null || mc.level == null || stack == null || stack.isEmpty()) return;
        try {
            if (!itemOptChecked) {
                itemOptChecked = true;
                for (Constructor<?> c : ItemParticleOption.class.getConstructors()) {
                    Class<?>[] pt = c.getParameterTypes();
                    if (pt.length == 2 && ParticleType.class.isAssignableFrom(pt[0])) {
                        if (pt[1] == ItemStack.class) { itemOptCtor = c; break; }
                        try {
                            itemTemplateMethod = pt[1].getMethod("fromNonEmptyStack", ItemStack.class);
                            itemOptCtor = c;
                            break;
                        } catch (Throwable ignored) {}
                    }
                }
            }
            if (itemOptCtor != null) {
                Object arg = (itemTemplateMethod != null) ? itemTemplateMethod.invoke(null, stack) : stack;
                Object opt = itemOptCtor.newInstance(ParticleTypes.ITEM, arg);
                if (opt instanceof ParticleOptions po) {
                    mc.particleEngine.createParticle(po, x, y, z, vx, vy, vz);
                    return;
                }
            }
        } catch (Throwable ignored) {}
        String itemName = stack.getItem().toString().toLowerCase();
        if (itemName.contains("potion") || itemName.contains("bottle")) {
            mc.particleEngine.createParticle(ParticleTypes.SPLASH, x, y, z, vx, vy + 0.05, vz);
        } else {
            int col = itemName.contains("golden") ? 0xFFFACC15 : (itemName.contains("apple") || itemName.contains("berry") ? 0xFFEF4444 : (itemName.contains("melon") ? 0xFF22C55E : 0xFFD99B66));
            TextureAtlasSprite sp = dotSprite(mc);
            if (sp != null) mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(mc.level, x, y, z, sp, col, 0.024F, false, false));
        }
    }

    private static float angleDiffDeg(float from, float to) {
        float d = (to - from) % 360.0F;
        if (d >= 180.0F) d -= 360.0F;
        if (d < -180.0F) d += 360.0F;
        return d;
    }

    private static void scanFeatureSlice(Minecraft mc, int px, int py, int pz) {
        if (scanSliceX == -10) {
            CACHED_DRIPSTONES.clear(); CACHED_SCULKS.clear(); CACHED_LAVAS.clear();
            CACHED_WATERFALLS.clear(); CACHED_SHORES.clear(); CACHED_LILIES.clear();
            CACHED_FIRES.clear(); CACHED_FLOWERS.clear();
        }
        BlockPos.MutableBlockPos bp = new BlockPos.MutableBlockPos();
        int bx = px + scanSliceX;
        for (int dz = -10; dz <= 10; dz++) {
            int bz = pz + dz;
            for (int dy = -5; dy <= 6; dy++) {
                int by = py + dy;
                bp.set(bx, by, bz);
                BlockState st = mc.level.getBlockState(bp);
                if (st.isAir()) continue;
                String bPath = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
                if (st.is(Blocks.POINTED_DRIPSTONE) && mc.level.getBlockState(bp.below()).isAir()) {
                    if (CACHED_DRIPSTONES.size() < 32) CACHED_DRIPSTONES.add(bp.immutable());
                } else if (st.is(Blocks.SCULK_SENSOR) || st.is(Blocks.SCULK_SHRIEKER)) {
                    if (CACHED_SCULKS.size() < 24) CACHED_SCULKS.add(bp.immutable());
                } else if (st.is(Blocks.LAVA) && mc.level.getBlockState(bp.above()).isAir()) {
                    if (CACHED_LAVAS.size() < 32) CACHED_LAVAS.add(bp.immutable());
                } else if (st.is(Blocks.LILY_PAD)) {
                    if (CACHED_LILIES.size() < 24) CACHED_LILIES.add(bp.immutable());
                } else if (bPath.contains("campfire") || bPath.contains("torch") || bPath.contains("lantern")) {
                    if (CACHED_FIRES.size() < 28) CACHED_FIRES.add(bp.immutable());
                } else if (bPath.contains("poppy") || bPath.contains("dandelion") || bPath.contains("tulip") || bPath.contains("orchid")
                        || bPath.contains("daisy") || bPath.contains("cornflower") || bPath.contains("allium") || bPath.contains("bluet")
                        || bPath.contains("sunflower") || bPath.contains("lilac") || bPath.contains("rose") || bPath.contains("peony") || bPath.contains("petals")) {
                    if (CACHED_FLOWERS.size() < 24) CACHED_FLOWERS.add(bp.immutable());
                } else if (st.is(Blocks.WATER)) {
                    if (!mc.level.getFluidState(bp.above()).isEmpty() && mc.level.getFluidState(bp.below()).isEmpty() && !mc.level.getBlockState(bp.below()).isAir()) {
                        if (CACHED_WATERFALLS.size() < 24) CACHED_WATERFALLS.add(bp.immutable());
                    } else if (mc.level.getBlockState(bp.above()).isAir() && CACHED_SHORES.size() < 28) {
                        if ((!mc.level.getBlockState(bp.north()).isAir() && mc.level.getFluidState(bp.north()).isEmpty())
                                || (!mc.level.getBlockState(bp.south()).isAir() && mc.level.getFluidState(bp.south()).isEmpty())
                                || (!mc.level.getBlockState(bp.west()).isAir() && mc.level.getFluidState(bp.west()).isEmpty())
                                || (!mc.level.getBlockState(bp.east()).isAir() && mc.level.getFluidState(bp.east()).isEmpty())) {
                            CACHED_SHORES.add(bp.immutable());
                        }
                    }
                }
            }
        }
        scanSliceX++;
        if (scanSliceX > 10) scanSliceX = -10;
    }

    private static long effectiveTimeOfDay(Minecraft mc) {
        String mode = ClientConfig.get().getString("vis_time_mode", "vanilla");
        if ("day".equalsIgnoreCase(mode)) return 1000L;
        if ("noon".equalsIgnoreCase(mode)) return 6000L;
        if ("sunset".equalsIgnoreCase(mode)) return 12800L;
        if ("night".equalsIgnoreCase(mode)) return 15000L;
        if ("midnight".equalsIgnoreCase(mode)) return 18000L;
        return mc.level.getOverworldClockTime() % 24000L;
    }

    private static FootSurface findFootSurface(Minecraft mc, double px, double py, double pz) {
        BlockPos[] candidates = {
            BlockPos.containing(px, py + 0.08, pz),
            BlockPos.containing(px, py - 0.08, pz),
            BlockPos.containing(px, py - 0.35, pz)
        };
        for (int i = 0; i < candidates.length; i++) {
            BlockPos bp = candidates[i];
            BlockState st = mc.level.getBlockState(bp);
            if (st.isAir() || !mc.level.getFluidState(bp).isEmpty()) continue;
            VoxelShape shape = st.is(Blocks.SNOW) ? st.getShape(mc.level, bp) : st.getCollisionShape(mc.level, bp);
            if (shape.isEmpty()) continue;
            double topY = bp.getY() + shape.max(Direction.Axis.Y);
            if (Math.abs(topY - py) <= 0.45) return new FootSurface(st, topY);
        }
        return null;
    }

    private static boolean isFootprintMaterial(BlockState surf) {
        return surf.is(Blocks.SNOW) || surf.is(Blocks.SNOW_BLOCK) || surf.is(Blocks.POWDER_SNOW)
            || surf.is(Blocks.SAND) || surf.is(Blocks.RED_SAND)
            || surf.is(Blocks.MUD) || surf.is(Blocks.DIRT) || surf.is(Blocks.COARSE_DIRT) || surf.is(Blocks.PODZOL)
            || surf.is(Blocks.GRASS_BLOCK) || surf.is(Blocks.MOSS_BLOCK) || surf.is(Blocks.GRAVEL)
            || surf.is(Blocks.SOUL_SAND) || surf.is(Blocks.FARMLAND);
    }

    private static void addSquareFootprint(Minecraft mc, BlockPos bp, BlockState surf, double x, double topY, double z, double fwdX, double fwdZ) {
        boolean isSnow = surf.is(Blocks.SNOW) || surf.is(Blocks.SNOW_BLOCK) || surf.is(Blocks.POWDER_SNOW);
        boolean isSand = surf.is(Blocks.SAND) || surf.is(Blocks.RED_SAND);
        MapColor mcCol = surf.getMapColor(mc.level, bp);
        int baseCol = (mcCol != null && mcCol.col != 0) ? mcCol.col : 0x555555;
        int fCol = isSnow ? 0xB894A3B8 : (isSand ? 0xB88A6B3F : (0x99000000 | darkenRgb(baseCol, 0.52)));
        int iCol = isSnow ? 0xD464748B : (isSand ? 0xD46B522E : (0xBB000000 | darkenRgb(baseCol, 0.34)));
        if (FOOTPRINTS.size() >= 28) FOOTPRINTS.remove(0);
        FOOTPRINTS.add(new Footprint(x, topY + 0.014, z, fwdX, fwdZ, fCol, iCol));
    }

    private static int darkenRgb(int rgb, double mul) {
        int r = Math.max(0, Math.min(255, (int) Math.round(((rgb >> 16) & 0xFF) * mul)));
        int g = Math.max(0, Math.min(255, (int) Math.round(((rgb >> 8) & 0xFF) * mul)));
        int b = Math.max(0, Math.min(255, (int) Math.round((rgb & 0xFF) * mul)));
        return (r << 16) | (g << 8) | b;
    }

    private static double findWaterSurfaceY(Minecraft mc, double px, double py, double pz) {
        int bx = (int) Math.floor(px), by = (int) Math.floor(py), bz = (int) Math.floor(pz);
        for (int dy = 2; dy >= -1; dy--) {
            BlockPos bp = new BlockPos(bx, by + dy, bz);
            if (!mc.level.getFluidState(bp).isEmpty() && mc.level.getFluidState(bp.above()).isEmpty()) return bp.getY() + 0.88;
        }
        return Math.floor(py) + 0.88;
    }

    public static void tick(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null || mc.isPaused()) return;
        ClientConfig cfg = ClientConfig.get();
        if (!mc.isWindowActive() && cfg.getBool("perf_unfocused_fps", true)) return;
        if (!cfg.getBool("amb_enabled", true)) {
            synchronized (RIPPLES) { RIPPLES.clear(); }
            SHORE_WAVES.clear(); BOAT_WAKES.clear(); WIND_RIBBONS.clear(); BIRDS.clear(); BUTTERFLIES.clear(); FOOTPRINTS.clear();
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
        if (!dim.equals(lastAmbientDim)) {
            lastAmbientDim = dim; scanSliceX = -10;
            PREV_BOAT_POS.clear(); FOOTPRINTS.clear(); SHORE_WAVES.clear(); BUTTERFLIES.clear();
            synchronized (RIPPLES) { RIPPLES.clear(); }
            WIND_RIBBONS.clear(); BIRDS.clear();
            CACHED_DRIPSTONES.clear(); CACHED_SCULKS.clear(); CACHED_LAVAS.clear(); CACHED_WATERFALLS.clear();
            CACHED_SHORES.clear(); CACHED_LILIES.clear(); CACHED_FIRES.clear(); CACHED_FLOWERS.clear();
        }
        boolean overworld = "minecraft:overworld".equals(dim);
        boolean raining = mc.level.isRaining();
        boolean thundering = mc.level.isThundering();
        long tod = effectiveTimeOfDay(mc);
        if (tickCounter % 15 == 1) {
            try { cachedBiome = mc.level.getBiome(mc.player.blockPosition()).unwrapKey().map(k -> k.identifier().getPath()).orElse(""); } catch (Throwable ignored) {}
        }

        scanFeatureSlice(mc, (int) Math.floor(px), (int) Math.floor(py), (int) Math.floor(pz));

        // Direct rain splash fallback for 26.4
        if (overworld && raining && cfg.getBool("amb_rain_splashes", true) && py >= 40) {
            double spRate = Math.max(0.2, cfg.getDouble("amb_splash_density", 1.0) * intensity);
            int hits = Math.max(1, (int) Math.round(3.0 * spRate));
            for (int i = 0; i < hits; i++) {
                double rx = px + (RNG.nextDouble() - 0.5) * 20.0;
                double rz = pz + (RNG.nextDouble() - 0.5) * 20.0;
                int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(rx), (int) Math.floor(rz));
                if (Math.abs(topY - py) <= 10) onRealRainImpact(mc, rx, topY + 0.02, rz);
            }
        }

        // 1. Falling Leaves & Twigs
        if (overworld && (cfg.getBool("amb_leaves", true) || cfg.getBool("amb_twigs", true))) {
            boolean doLeaves = cfg.getBool("amb_leaves", true);
            boolean doTwigs = cfg.getBool("amb_twigs", true);
            double rate = 2.6 * cfg.getDouble("amb_leaf_density", 1.2) * intensity;
            int attempts = (int) rate + (RNG.nextDouble() < (rate - (int) rate) ? 1 : 0);
            float lSize = (float) cfg.getDouble("amb_leaf_size", 1.0);
            float lFlut = (float) cfg.getDouble("amb_leaf_flutter", 1.0);
            float lGround = (float) cfg.getDouble("amb_leaf_ground_time", 1.0);
            BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
            for (int i = 0; i < attempts; i++) {
                int bx = (int) Math.floor(px) + RNG.nextInt(29) - 14;
                int bz = (int) Math.floor(pz) + RNG.nextInt(29) - 14;
                int by = (int) Math.floor(py) + RNG.nextInt(18) - 2;
                mpos.set(bx, by, bz);
                BlockState st = mc.level.getBlockState(mpos);
                if (!st.is(BlockTags.LEAVES)) continue;
                if (!mc.level.getBlockState(mpos.below()).isAir()) continue;
                String path = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
                try {
                    if (doLeaves) {
                        if (path.contains("cherry") && RNG.nextInt(3) == 0) {
                            mc.particleEngine.createParticle(ParticleTypes.CHERRY_LEAVES, bx + RNG.nextDouble(), by - 0.1, bz + RNG.nextDouble(), windX * 0.05, -0.02, windZ * 0.05);
                        } else {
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
                                    : (path.contains("pale") ? 0xFFD4D4D8 : (path.contains("red_poplar") ? 0xFFDC2626 : (path.contains("orange_poplar") ? 0xFFEA580C : (path.contains("yellow_poplar") ? 0xFFEAB308 : 0xFF6AB83E))))));
                            }
                            mc.particleEngine.add(new AmbientParticles.LeafParticle(
                                mc.level, bx + RNG.nextDouble(), by - 0.1, bz + RNG.nextDouble(),
                                windX, windZ, sp, tint, lSize, lFlut, lGround
                            ));
                        }
                    }
                    if (doTwigs && i == 0 && RNG.nextDouble() < (0.10 * intensity)) {
                        TextureAtlasSprite bark = barkSprite(mc, path);
                        if (bark != null) {
                            int tCol = path.contains("spruce") ? 0xFF5A4028 : (path.contains("birch") ? 0xFFD6D3CD : (path.contains("dark_oak") ? 0xFF443120 : 0xFF755739));
                            mc.particleEngine.add(new AmbientParticles.TwigParticle(mc.level, bx + RNG.nextDouble(), by - 0.15, bz + RNG.nextDouble(), windX, windZ, bark, tCol));
                        }
                    }
                } catch (Throwable ignored) {}
            }
        }

        // 2. Boat Wakes, Curious Mob Gaze & Aquatic Bubble Trails
        boolean doBoats = cfg.getBool("amb_boat_waves", true);
        boolean doFish = cfg.getBool("amb_fish_bubbles", true);
        boolean doGaze = cfg.getBool("amb_mob_gaze", true);
        if (doBoats || doFish || doGaze) {
            TextureAtlasSprite wsp = waterSprite(mc);
            float wakeScale = (float) cfg.getDouble("amb_boat_wake_size", 1.0);
            boolean playerCalm = !mc.player.isSprinting();
            for (Entity e : mc.level.entitiesForRendering()) {
                double dSq = e.distanceToSqr(mc.player);
                if (dSq > 1600.0) continue;
                if (doGaze && playerCalm && dSq < 64.0 && e instanceof Mob mob) {
                    MobCategory cat = mob.getType().getCategory();
                    if (cat == MobCategory.CREATURE || mob.getClass().getSimpleName().contains("Villager")) {
                        double dx = px - mob.getX(), dz = pz - mob.getZ();
                        float targetYaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
                        float curHead = ((LivingEntity) mob).getYHeadRot();
                        float diff = angleDiffDeg(curHead, targetYaw);
                        if (Math.abs(diff) < 120.0F) {
                            ((LivingEntity) mob).yHeadRotO = curHead;
                            ((LivingEntity) mob).setYHeadRot(curHead + Math.max(-8.0F, Math.min(8.0F, diff * 0.30F)));
                        }
                    }
                }
                if ((tickCounter & 1) == 0) {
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
                            if (BOAT_WAKES.size() < 48) {
                                BOAT_WAKES.add(new WakePoint(sx, cur.y + 0.08, sz, -nz, nx, (float) Math.min(3.8, (0.72 + spd * 3.8) * wakeScale), 1.35F * wakeScale));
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
                            synchronized (RIPPLES) {
                                if (RIPPLES.size() < 42) RIPPLES.add(new Ripple(sx, cur.y + 0.06, sz, 1.45F * wakeScale, 0.90F, 0xCCFFFFFF));
                            }
                        }
                    } else if (doFish && wsp != null && dSq < 484.0 && e.isInWater() && e instanceof Mob mFish) {
                        MobCategory cat = mFish.getType().getCategory();
                        if ((cat == MobCategory.WATER_CREATURE || cat == MobCategory.WATER_AMBIENT || cat == MobCategory.UNDERGROUND_WATER_CREATURE || cat == MobCategory.AXOLOTLS)
                                && RNG.nextDouble() < Math.min(0.8, 0.35 * intensity)) {
                            mc.particleEngine.add(new AmbientParticles.WaterBubbleParticle(mc.level, e.getX(), e.getY() + 0.12, e.getZ(), wsp));
                        }
                    }
                }
            }
        }

        if (cfg.getBool("amb_water_ripples", true) && mc.player.isInWater()) {
            double pDist = Math.hypot(px - prevPlayerX, pz - prevPlayerZ);
            if (pDist > 0.06 || (++playerRippleTick % 12 == 0)) {
                double wy = findWaterSurfaceY(mc, px, py, pz);
                synchronized (RIPPLES) {
                    if (RIPPLES.size() < 42) RIPPLES.add(new Ripple(px, wy, pz, pDist > 0.06 ? 0.95F : 0.65F, 0.65F, 0xBBBAE6FD));
                }
            }
        }

        // 3. Player Locomotion: Bootprints, Step Dust, Cold Breath & Eating Crumbs
        boolean onGround = mc.player.onGround();
        boolean landing = wasInAir && onGround;
        double movedDist = Math.hypot(px - prevPlayerX, pz - prevPlayerZ);
        FootSurface footSurf = onGround ? findFootSurface(mc, px, py, pz) : null;

        if (cfg.getBool("amb_footprints", true) && onGround && !mc.player.isInWater() && footSurf != null && isFootprintMaterial(footSurf.state)) {
            double stepDist = Math.hypot(px - lastFootX, pz - lastFootZ);
            if (landing || stepDist >= 0.70) {
                double yr = Math.toRadians(mc.player.getYRot());
                double fwdX = -Math.sin(yr), fwdZ = Math.cos(yr);
                double rightX = -fwdZ, rightZ = fwdX;
                BlockPos fbp = BlockPos.containing(px, py - 0.1, pz);
                if (landing) {
                    addSquareFootprint(mc, fbp, footSurf.state, px - rightX * 0.14, footSurf.topY, pz - rightZ * 0.14, fwdX, fwdZ);
                    addSquareFootprint(mc, fbp, footSurf.state, px + rightX * 0.14, footSurf.topY, pz + rightZ * 0.14, fwdX, fwdZ);
                } else {
                    double lat = (footSideLeft ? -0.14 : 0.14);
                    footSideLeft = !footSideLeft;
                    addSquareFootprint(mc, fbp, footSurf.state, px + rightX * lat, footSurf.topY, pz + rightZ * lat, fwdX, fwdZ);
                }
                lastFootX = px; lastFootZ = pz;
            }
        }

        if (cfg.getBool("amb_step_puffs", true)) {
            if ((landing || (onGround && mc.player.isSprinting() && tickCounter % 4 == 0 && movedDist > 0.15)) && !mc.player.isInWater()) {
                BlockPos belowPos = BlockPos.containing(px, py - 0.25, pz);
                BlockState belowSt = mc.level.getBlockState(belowPos);
                MapColor mcCol = belowSt.getMapColor(mc.level, belowPos);
                int rgb = (mcCol != null && mcCol.col != 0) ? mcCol.col : 0xA8A29E;
                float r = Math.min(1.0F, (((rgb >> 16) & 0xFF) / 255.0F) * 1.15F);
                float g = Math.min(1.0F, (((rgb >> 8) & 0xFF) / 255.0F) * 1.15F);
                float b = Math.min(1.0F, ((rgb & 0xFF) / 255.0F) * 1.15F);
                int cnt = Math.max(1, (int) Math.round((landing ? 3 : 1) * Math.min(1.6, intensity)));
                for (int i = 0; i < cnt; i++) {
                    spawnSoftVapor(mc, ParticleTypes.CLOUD,
                        px + (RNG.nextDouble() - 0.5) * 0.35, py + 0.08, pz + (RNG.nextDouble() - 0.5) * 0.35,
                        (RNG.nextDouble() - 0.5) * 0.04 + windX * 0.02, 0.025, (RNG.nextDouble() - 0.5) * 0.04 + windZ * 0.02,
                        r, g, b, landing ? 0.45F : 0.32F, 12);
                }
            }
        }
        wasInAir = !onGround && !mc.player.isInWater();

        boolean coldBiome = cachedBiome.contains("snow") || cachedBiome.contains("frozen") || cachedBiome.contains("ice") || cachedBiome.contains("peaks") || cachedBiome.contains("grove");
        if (cfg.getBool("amb_cold_breath", true) && coldBiome) {
            if (++breathTick % 34 == 0) {
                double yr = Math.toRadians(mc.player.getYRot());
                double fwdX = -Math.sin(yr), fwdZ = Math.cos(yr);
                spawnSoftVapor(mc, ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    px + fwdX * 0.48, py + 1.44, pz + fwdZ * 0.48,
                    fwdX * 0.036 + windX * 0.015, 0.012, fwdZ * 0.036 + windZ * 0.015,
                    0.94F, 0.97F, 1.0F, 0.30F, 20);
            }
        }

        // NEW #3: Wind-Blown Snow Drifts in snowy biomes
        if (overworld && coldBiome && cfg.getBool("amb_snow_drifts", true) && dotSprite(mc) != null && RNG.nextDouble() < Math.min(1.0, 0.65 * intensity)) {
            double sx = px + (RNG.nextDouble() - 0.5) * 20.0 - windX * 4.0;
            double sz = pz + (RNG.nextDouble() - 0.5) * 20.0 - windZ * 4.0;
            int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(sx), (int) Math.floor(sz));
            if (Math.abs(topY - py) <= 12) {
                mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                    mc.level, sx, topY + 0.35 + RNG.nextDouble() * 2.5, sz,
                    dotSprite(mc), 0xFFEFF6FF, 0.024F, false, false
                ));
            }
        }

        if (cfg.getBool("amb_eating_fx", true) && mc.player.isUsingItem() && tickCounter % 3 == 0) {
            ItemStack used = mc.player.getUseItem();
            if (!used.isEmpty()) {
                String animName = used.getUseAnimation() != null ? used.getUseAnimation().name() : "";
                if ("EAT".equals(animName) || "DRINK".equals(animName)) {
                    double yr = Math.toRadians(mc.player.getYRot());
                    spawnItemCrumbs(mc, used,
                        px - Math.sin(yr) * 0.38 + (RNG.nextDouble() - 0.5) * 0.14, py + 1.40, pz + Math.cos(yr) * 0.38 + (RNG.nextDouble() - 0.5) * 0.14,
                        (RNG.nextDouble() - 0.5) * 0.05, 0.04, (RNG.nextDouble() - 0.5) * 0.05);
                }
            }
        }

        prevPlayerX = px; prevPlayerZ = pz;

        // 4. Fireflies & NEW #4 Twilight Glowing Wisps
        boolean isNight = tod >= 12300L && tod <= 23500L;
        boolean isTwilight = (tod >= 11600L && tod <= 13600L) || (tod >= 22000L && tod <= 24000L);
        boolean dampBiome = cachedBiome.contains("swamp") || cachedBiome.contains("river") || cachedBiome.contains("jungle") || cachedBiome.contains("mangrove");

        if (overworld && isNight && !raining && cfg.getBool("amb_fireflies", true)) {
            TextureAtlasSprite dsp = dotSprite(mc);
            if (dsp != null) {
                double fRate = 2.2 * cfg.getDouble("amb_firefly_density", 1.0) * intensity;
                int ffCount = (int) fRate + (RNG.nextDouble() < (fRate - (int) fRate) ? 1 : 0);
                float ffGlow = (float) cfg.getDouble("amb_firefly_glow", 1.0);
                for (int i = 0; i < ffCount; i++) {
                    double fx = px + (RNG.nextDouble() - 0.5) * 28.0;
                    double fz = pz + (RNG.nextDouble() - 0.5) * 28.0;
                    int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(fx), (int) Math.floor(fz));
                    if (Math.abs(topY - py) <= 14) {
                        mc.particleEngine.add(new AmbientParticles.GlowFireflyParticle(mc.level, fx, topY + 0.6 + RNG.nextDouble() * 2.2, fz, dsp, ffGlow));
                    }
                }
            }
        }

        if (overworld && (isTwilight || dampBiome) && !raining && cfg.getBool("amb_twilight_wisps", true) && dotSprite(mc) != null && RNG.nextDouble() < (0.28 * intensity)) {
            double wx = px + (RNG.nextDouble() - 0.5) * 26.0, wz = pz + (RNG.nextDouble() - 0.5) * 26.0;
            int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(wx), (int) Math.floor(wz));
            if (Math.abs(topY - py) <= 14) {
                int wCol = dampBiome ? 0xFF2DD4BF : 0xFFC084FC;
                mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(mc.level, wx, topY + 1.0 + RNG.nextDouble() * 2.5, wz, dotSprite(mc), wCol, 0.038F, true, true));
            }
        }

        // 5. Valley Mist, Biome-Tinted Wind Ribbons, Pollen Specks & NEW #5 Storm FX
        if (overworld && cfg.getBool("amb_ground_mist", true) && (tod >= 21500L || tod <= 2800L || (tod >= 12000L && tod <= 13800L) || dampBiome) && RNG.nextDouble() < (0.35 * intensity)) {
            double mx = px + (RNG.nextDouble() - 0.5) * 24.0, mz = pz + (RNG.nextDouble() - 0.5) * 24.0;
            int ty = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(mx), (int) Math.floor(mz));
            if (Math.abs(ty - py) <= 14) {
                spawnSoftVapor(mc, ParticleTypes.CAMPFIRE_COSY_SMOKE, mx, ty + 0.35, mz, windX * 0.015, 0.004, windZ * 0.015, 0.86F, 0.92F, 0.98F, 1.35F, 52);
            }
        }

        if (overworld && thundering && cfg.getBool("amb_storm_fx", true)) {
            if (RNG.nextDouble() < (0.45 * intensity)) {
                double sx = px + (RNG.nextDouble() - 0.5) * 22.0, sz = pz + (RNG.nextDouble() - 0.5) * 22.0;
                int ty = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(sx), (int) Math.floor(sz));
                if (Math.abs(ty - py) <= 12) {
                    spawnSoftVapor(mc, ParticleTypes.CLOUD, sx, ty + 0.8, sz, windX * 0.04, 0.008, windZ * 0.04, 0.72F, 0.78F, 0.88F, 1.4F, 26);
                }
            }
            long nowMs = System.currentTimeMillis();
            if (nowMs - lastStormFlashMs > 7500L && RNG.nextInt(40) == 0) {
                lastStormFlashMs = nowMs;
            }
        }

        double ribDens = cfg.getDouble("amb_wind_ribbon_density", 1.0) * intensity;
        int maxRibbons = Math.max(1, Math.round((float) (6.0 * ribDens)));
        if (overworld && cfg.getBool("amb_wind_ribbons", true) && Math.hypot(windX, windZ) > 0.05 && WIND_RIBBONS.size() < maxRibbons && RNG.nextDouble() < Math.min(0.85, 0.22 * ribDens)) {
            double sx = px + (RNG.nextDouble() - 0.5) * 32.0 - windX * 12.0;
            double sz = pz + (RNG.nextDouble() - 0.5) * 32.0 - windZ * 12.0;
            int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(sx), (int) Math.floor(sz));
            double sy = Math.max(py - 2.0, topY + 1.5 + RNG.nextDouble() * 4.5);
            int ribRgb = cachedBiome.contains("cherry") ? 0xFBCFE8 : (coldBiome ? 0xDBEAFE : (cachedBiome.contains("desert") ? 0xFEF3C7 : 0xE2E8F0));
            WIND_RIBBONS.add(new WindRibbon(sx, sy, sz, windX * 18.0, (RNG.nextDouble() - 0.5) * 0.35, windZ * 18.0, 1.35F, ribRgb));
        }

        if (overworld && !raining && cfg.getBool("amb_dust_motes", true) && RNG.nextDouble() < Math.min(0.95, 0.28 * intensity) && dotSprite(mc) != null) {
            mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                mc.level, px + (RNG.nextDouble() - 0.5) * 16.0, py + 0.5 + RNG.nextDouble() * 3.5, pz + (RNG.nextDouble() - 0.5) * 16.0,
                dotSprite(mc), 0xFFFEF3C7, 0.015F, false, false
            ));
        }

        // 6. Cached Feature Block Effects + NEW #1 Campfire/Torch Sparks
        if (tickCounter % 3 == 0 && RNG.nextDouble() < Math.min(1.0, 0.78 * intensity)) {
            TextureAtlasSprite wsp = waterSprite(mc);
            if (!cfg.getBool("part_hide_fire", false) && cfg.getBool("amb_campfire_sparks", true) && !CACHED_FIRES.isEmpty() && dotSprite(mc) != null) {
                BlockPos bp = CACHED_FIRES.get(RNG.nextInt(CACHED_FIRES.size()));
                boolean isSoul = mc.level.getBlockState(bp).getBlock().toString().toLowerCase().contains("soul");
                int sparkCol = isSoul ? 0xFF22D3EE : (RNG.nextBoolean() ? 0xFFFB923C : 0xFFFACC15);
                mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                    mc.level, bp.getX() + 0.3 + RNG.nextDouble() * 0.4, bp.getY() + 0.75, bp.getZ() + 0.3 + RNG.nextDouble() * 0.4,
                    dotSprite(mc), sparkCol, 0.022F, true, true
                ));
            }
            if (cfg.getBool("amb_dripstone", true) && !CACHED_DRIPSTONES.isEmpty()) {
                BlockPos bp = CACHED_DRIPSTONES.get(RNG.nextInt(CACHED_DRIPSTONES.size()));
                boolean lavaAbove = mc.level.getBlockState(bp.above(2)).is(Blocks.LAVA);
                mc.particleEngine.createParticle(lavaAbove ? ParticleTypes.DRIPPING_DRIPSTONE_LAVA : ParticleTypes.DRIPPING_DRIPSTONE_WATER, bp.getX() + 0.5, bp.getY() - 0.05, bp.getZ() + 0.5, 0.0, 0.0, 0.0);
            }
            if (cfg.getBool("amb_sculk_waves", true) && !CACHED_SCULKS.isEmpty()) {
                BlockPos bp = CACHED_SCULKS.get(RNG.nextInt(CACHED_SCULKS.size()));
                mc.particleEngine.createParticle(ParticleTypes.SCULK_CHARGE_POP, bp.getX() + 0.5, bp.getY() + 0.6, bp.getZ() + 0.5, 0.0, 0.03, 0.0);
                synchronized (RIPPLES) {
                    if (RIPPLES.size() < 42) RIPPLES.add(new Ripple(bp.getX() + 0.5, bp.getY() + 0.55, bp.getZ() + 0.5, 1.35F, 0.85F, 0xCC22D3EE));
                }
            }
            if (cfg.getBool("amb_lava_bubbles", true) && !CACHED_LAVAS.isEmpty()) {
                BlockPos bp = CACHED_LAVAS.get(RNG.nextInt(CACHED_LAVAS.size()));
                mc.particleEngine.createParticle(ParticleTypes.LAVA, bp.getX() + RNG.nextDouble(), bp.getY() + 0.92, bp.getZ() + RNG.nextDouble(), 0.0, 0.08, 0.0);
            }
            if (cfg.getBool("amb_lily_drift", true) && !CACHED_LILIES.isEmpty()) {
                BlockPos bp = CACHED_LILIES.get(RNG.nextInt(CACHED_LILIES.size()));
                synchronized (RIPPLES) {
                    if (RIPPLES.size() < 42) RIPPLES.add(new Ripple(bp.getX() + 0.5, bp.getY() + 0.05, bp.getZ() + 0.5, 0.60F, 0.90F, 0x77A7F3D0));
                }
            }
            if (cfg.getBool("amb_waterfalls", true) && !CACHED_WATERFALLS.isEmpty()) {
                BlockPos bp = CACHED_WATERFALLS.get(RNG.nextInt(CACHED_WATERFALLS.size()));
                if (wsp != null) mc.particleEngine.add(new AmbientParticles.SplashDropletParticle(mc.level, bp.getX() + 0.5, bp.getY() + 0.25, bp.getZ() + 0.5, (RNG.nextDouble() - 0.5) * 0.14, 0.12, (RNG.nextDouble() - 0.5) * 0.14, wsp, 0.065F));
                spawnSoftVapor(mc, ParticleTypes.CLOUD, bp.getX() + 0.5, bp.getY() + 0.45, bp.getZ() + 0.5, (RNG.nextDouble() - 0.5) * 0.05, 0.035, (RNG.nextDouble() - 0.5) * 0.05, 0.90F, 0.96F, 1.0F, 0.70F, 22);
            }
            if (cfg.getBool("amb_shoreline_waves", true) && !CACHED_SHORES.isEmpty() && SHORE_WAVES.size() < 14) {
                BlockPos bp = CACHED_SHORES.get(RNG.nextInt(CACHED_SHORES.size()));
                int dx = 0, dz = 0;
                if (!mc.level.getBlockState(bp.north()).isAir() && mc.level.getFluidState(bp.north()).isEmpty()) dz = -1;
                else if (!mc.level.getBlockState(bp.south()).isAir() && mc.level.getFluidState(bp.south()).isEmpty()) dz = 1;
                else if (!mc.level.getBlockState(bp.west()).isAir() && mc.level.getFluidState(bp.west()).isEmpty()) dx = -1;
                else if (!mc.level.getBlockState(bp.east()).isAir() && mc.level.getFluidState(bp.east()).isEmpty()) dx = 1;
                if (dx != 0 || dz != 0) SHORE_WAVES.add(new ShoreWave(bp.getX() + 0.5 - dx * 0.45, bp.getY() + 0.89, bp.getZ() + 0.5 - dz * 0.45, dx, dz));
            }
        }

        // 7. Dimensional & Cave Spores
        if ("minecraft:the_nether".equals(dim) && cfg.getBool("amb_nether_embers", true)) {
            TextureAtlasSprite dsp = dotSprite(mc);
            if (dsp != null && RNG.nextDouble() < Math.min(1.0, 0.52 * intensity)) {
                mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                    mc.level, px + (RNG.nextDouble() - 0.5) * 22.0, py - 2.0 + RNG.nextDouble() * 6.0, pz + (RNG.nextDouble() - 0.5) * 22.0,
                    dsp, RNG.nextBoolean() ? 0xFFF97316 : 0xFFFACC15, 0.025F, true, true
                ));
            }
            if (cachedBiome.contains("crimson")) mc.particleEngine.createParticle(ParticleTypes.CRIMSON_SPORE, px + (RNG.nextDouble() - 0.5) * 16.0, py + RNG.nextDouble() * 5.0, pz + (RNG.nextDouble() - 0.5) * 16.0, 0.0, 0.01, 0.0);
            else if (cachedBiome.contains("warped")) mc.particleEngine.createParticle(ParticleTypes.WARPED_SPORE, px + (RNG.nextDouble() - 0.5) * 16.0, py + RNG.nextDouble() * 5.0, pz + (RNG.nextDouble() - 0.5) * 16.0, 0.0, 0.01, 0.0);
            else if (cachedBiome.contains("basalt")) mc.particleEngine.createParticle(ParticleTypes.WHITE_ASH, px + (RNG.nextDouble() - 0.5) * 16.0, py + RNG.nextDouble() * 5.0, pz + (RNG.nextDouble() - 0.5) * 16.0, windX * 0.02, -0.01, windZ * 0.02);
        } else if ("minecraft:the_end".equals(dim) && cfg.getBool("amb_biome_spores", true) && RNG.nextDouble() < Math.min(1.0, 0.52 * intensity) && dotSprite(mc) != null) {
            mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                mc.level, px + (RNG.nextDouble() - 0.5) * 20.0, py + (RNG.nextDouble() - 0.5) * 8.0, pz + (RNG.nextDouble() - 0.5) * 20.0,
                dotSprite(mc), RNG.nextBoolean() ? 0xFFD946EF : 0xFF38BDF8, 0.024F, false, true
            ));
        } else if (overworld && cfg.getBool("amb_biome_spores", true) && cachedBiome.contains("lush") && RNG.nextDouble() < (0.25 * intensity)) {
            mc.particleEngine.createParticle(ParticleTypes.SPORE_BLOSSOM_AIR, px + (RNG.nextDouble() - 0.5) * 16.0, py + 1.0 + RNG.nextDouble() * 5.0, pz + (RNG.nextDouble() - 0.5) * 16.0, 0.0, -0.01, 0.0);
        } else if (overworld && py < 0 && cfg.getBool("amb_cave_motes", true) && RNG.nextDouble() < Math.min(1.0, 0.35 * intensity) && dotSprite(mc) != null) {
            mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                mc.level, px + (RNG.nextDouble() - 0.5) * 18.0, py + (RNG.nextDouble() - 0.5) * 6.0, pz + (RNG.nextDouble() - 0.5) * 18.0,
                dotSprite(mc), 0xFF22D3EE, 0.020F, false, true
            ));
        }

        // 8. Soaring 3D Birds & NEW #2 Daytime 3D Butterflies
        int wantBirds = Math.max(2, Math.min(28, (int) Math.round(cfg.getDouble("amb_bird_count", 14.0) * Math.min(1.2, intensity))));
        if (overworld && !raining && cfg.getBool("amb_birds", true)) {
            while (BIRDS.size() > wantBirds) BIRDS.remove(BIRDS.size() - 1);
            while (BIRDS.size() < wantBirds) {
                double ang = RNG.nextDouble() * Math.PI * 2.0, dist = 18.0 + RNG.nextDouble() * 34.0;
                double bx = px + Math.cos(ang) * dist, bz = pz + Math.sin(ang) * dist;
                int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(bx), (int) Math.floor(bz));
                String biome = mc.level.getBiome(new BlockPos((int) Math.floor(bx), topY, (int) Math.floor(bz))).unwrapKey().map(k -> k.identifier().getPath()).orElse("");
                boolean sea = biome.contains("ocean") || biome.contains("beach");
                int wCol = sea ? 0xFFF8FAFC : (biome.contains("dark") ? 0xFF18181B : 0xFF6B4F3A);
                int wtCol = sea ? 0xFF64748B : (biome.contains("dark") ? 0xFF09090B : 0xFF3F2B1D);
                int bCol = sea ? 0xFFCBD5E1 : (biome.contains("dark") ? 0xFF27272A : 0xFF4A3525);
                BIRDS.add(new AmbientBird(bx, Math.max(py + 16.0, topY + 18.0 + RNG.nextDouble() * 18.0), bz, RNG.nextDouble() * Math.PI * 2.0, 5.5 + RNG.nextDouble() * 3.0, wCol, wtCol, bCol));
            }
        } else {
            BIRDS.clear();
        }

        if (overworld && !raining && !isNight && cfg.getBool("amb_butterflies", true) && !coldBiome) {
            int wantBflies = CACHED_FLOWERS.isEmpty() ? 4 : Math.min(10, 4 + CACHED_FLOWERS.size() / 2);
            while (BUTTERFLIES.size() > wantBflies) BUTTERFLIES.remove(BUTTERFLIES.size() - 1);
            int[][] bCols = {{0xFFFACC15, 0xFFFB923C}, {0xFF38BDF8, 0xFF1D4ED8}, {0xFFF472B6, 0xFFDB2777}, {0xFFFAF5FF, 0xFFE9D5FF}};
            while (BUTTERFLIES.size() < wantBflies) {
                double bx, by, bz;
                if (!CACHED_FLOWERS.isEmpty()) {
                    BlockPos fp = CACHED_FLOWERS.get(RNG.nextInt(CACHED_FLOWERS.size()));
                    bx = fp.getX() + 0.5 + (RNG.nextDouble() - 0.5) * 2.5;
                    by = fp.getY() + 0.65 + RNG.nextDouble() * 0.9;
                    bz = fp.getZ() + 0.5 + (RNG.nextDouble() - 0.5) * 2.5;
                } else {
                    bx = px + (RNG.nextDouble() - 0.5) * 16.0;
                    bz = pz + (RNG.nextDouble() - 0.5) * 16.0;
                    by = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(bx), (int) Math.floor(bz)) + 0.8 + RNG.nextDouble() * 1.4;
                }
                int[] pal = bCols[RNG.nextInt(bCols.length)];
                BUTTERFLIES.add(new Butterfly(bx, by, bz, pal[0], pal[1]));
            }
        } else {
            BUTTERFLIES.clear();
        }
    }

    private static void doubleSidedQuad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int col) {
        Gizmos.rect(a, b, c, d, GizmoStyle.fill(col));
        Gizmos.rect(d, c, b, a, GizmoStyle.fill(col));
    }

    public static void emitGizmos(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null || mc.isPaused()) return;
        ClientConfig cfg = ClientConfig.get();
        if (!mc.isWindowActive() && cfg.getBool("perf_unfocused_fps", true)) return;
        if (!cfg.getBool("amb_enabled", true)) return;

        long nowNs = System.nanoTime();
        float dt = Math.min(0.05F, Math.max(0.001F, (nowNs - lastFrameNs) / 1_000_000_000.0F));
        lastFrameNs = nowNs;

        double intensity = Math.max(0.25, Math.min(2.0, cfg.getDouble("amb_intensity", 1.0)));
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        boolean overworld = "minecraft:overworld".equals(mc.level.dimension().identifier().toString());
        long tod = effectiveTimeOfDay(mc);

        // 1a. Wind-Slanted 3D Rain Streaks (works reliably on MC 26.4)
        if (overworld && mc.level.isRaining() && cfg.getBool("amb_rain_dir", true)) {
            double rDens = Math.max(0.25, Math.min(3.0, cfg.getDouble("amb_rain_density", 1.0) * intensity));
            double slant = cfg.getDouble("amb_rain_slant", 1.0);
            int streakCount = Math.min(90, Math.max(14, (int) Math.round(34 * rDens)));
            double tFall = (System.currentTimeMillis() % 10000L) / 1000.0;
            double sxOff = windX * 0.55 * slant;
            double szOff = windZ * 0.55 * slant;
            for (int i = 0; i < streakCount; i++) {
                double h1 = cloudHash2(i, 17, 91), h2 = cloudHash2(i, 43, 91), h3 = cloudHash2(i, 79, 91);
                double rx = px + (h1 - 0.5) * 20.0;
                double rz = pz + (h2 - 0.5) * 20.0;
                int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(rx), (int) Math.floor(rz));
                double ry = py + 8.0 - (((tFall * (15.0 + h3 * 6.0) + h3 * 16.0) % 16.0));
                if (ry < topY + 0.4) continue;
                Gizmos.line(new Vec3(rx, ry, rz), new Vec3(rx + sxOff, ry - 1.15, rz + szOff), 0x8893C5FD, 1.3F);
            }
        }

        // 1. Upgraded 9-Ray Volumetric Tapered Sunbeams
        if (overworld && !mc.level.isRaining() && cfg.getBool("amb_god_rays", true)) {
            double theta = ((tod / 24000.0) - 0.25) * Math.PI * 2.0;
            double sunX = -Math.sin(theta), sunY = Math.cos(theta), sunZ = -0.18;
            if (sunY > 0.02 && sunY < 0.88) {
                double invL = 1.0 / Math.sqrt(sunX * sunX + sunY * sunY + sunZ * sunZ);
                sunX *= invL; sunY *= invL; sunZ *= invL;
                int playerSkyTop = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(px), (int) Math.floor(pz));
                if (py >= playerSkyTop - 6) {
                    int aOut = Math.max(18, Math.min(92, (int) Math.round(48 * intensity)));
                    int aCore = Math.max(24, Math.min(120, (int) Math.round(72 * intensity)));
                    int rayColOuter = (aOut << 24) | (sunX > 0 ? 0xFDE047 : 0xFB923C);
                    int rayColCore  = (aCore << 24) | (sunX > 0 ? 0xFEF08A : 0xFDBA74);
                    double perpX = -sunZ, perpZ = sunX;
                    double pLen = Math.max(0.01, Math.hypot(perpX, perpZ));
                    perpX /= pLen; perpZ /= pLen;
                    double sway = Math.sin(System.currentTimeMillis() / 3200.0);
                    for (int r = 0; r < 9; r++) {
                        double rx = px + (r - 4.0) * 4.2 + sway * 1.4;
                        double rz = pz + ((r % 3) - 1.0) * 5.2;
                        int groundY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(rx), (int) Math.floor(rz));
                        if (Math.abs(groundY - py) > 18) continue;
                        double bx = rx, by = groundY + 0.35, bz = rz;
                        double tx = rx + sunX * 26.0, ty = by + sunY * 26.0, tz = rz + sunZ * 26.0;
                        doubleSidedQuad(
                            new Vec3(bx - perpX * 1.45, by, bz - perpZ * 1.45),
                            new Vec3(bx + perpX * 1.45, by, bz + perpZ * 1.45),
                            new Vec3(tx + perpX * 0.45, ty, tz + perpZ * 0.45),
                            new Vec3(tx - perpX * 0.45, ty, tz - perpZ * 0.45),
                            rayColOuter
                        );
                        doubleSidedQuad(
                            new Vec3(bx - perpX * 0.55, by, bz - perpZ * 0.55),
                            new Vec3(bx + perpX * 0.55, by, bz + perpZ * 0.55),
                            new Vec3(tx + perpX * 0.20, ty, tz + perpZ * 0.20),
                            new Vec3(tx - perpX * 0.20, ty, tz - perpZ * 0.20),
                            rayColCore
                        );
                    }
                }
            }
        }

        // Storm subtle lightning ambient flash
        if (overworld && mc.level.isThundering() && cfg.getBool("amb_storm_fx", true)) {
            long sinceFlash = System.currentTimeMillis() - lastStormFlashMs;
            if (sinceFlash >= 0 && sinceFlash < 180L) {
                float fl = 1.0F - (sinceFlash / 180.0F);
                int fCol = (Math.round(32 * fl) << 24) | 0xE0F2FE;
                doubleSidedQuad(
                    new Vec3(px - 24, py + 24, pz - 24), new Vec3(px + 24, py + 24, pz - 24),
                    new Vec3(px + 24, py + 24, pz + 24), new Vec3(px - 24, py + 24, pz + 24), fCol
                );
            }
        }

        // 1b. Custom Multi-Layered 3D Clouds (incremental drift + culled-face shaded cloud banks)
        if (overworld && cfg.getBool("amb_clouds_enabled", true)) {
            double cSpd = Math.max(0.0, cfg.getDouble("amb_cloud_speed", 1.0));
            cloudDriftX += (1.15 + windX * 2.2) * cSpd * dt;
            cloudDriftZ += (0.40 + windZ * 2.2) * cSpd * dt;

            boolean skipUnderground = (py < 45.0) && !mc.level.canSeeSky(mc.player.blockPosition());
            if (!skipUnderground) {
                int layers = Math.max(1, Math.min(5, (int) Math.round(cfg.getDouble("amb_cloud_layers", 3.0))));
                double baseY = cfg.getDouble("amb_cloud_base_y", 148.0);
                double spacing = cfg.getDouble("amb_cloud_spacing", 22.0);
                double cScale = Math.max(0.5, Math.min(2.5, cfg.getDouble("amb_cloud_scale", 1.0)));
                double cThick = Math.max(1.0, Math.min(12.0, cfg.getDouble("amb_cloud_thickness", 4.0)));
                double cOpac = Math.max(0.15, Math.min(1.0, cfg.getDouble("amb_cloud_opacity", 0.78)));
                String cStyle = cfg.getString("amb_cloud_style", "realistic");

                double sunElev = Math.cos(((tod / 24000.0) - 0.25) * Math.PI * 2.0);
                boolean isSunset = Math.abs(sunElev) < 0.28;
                boolean isNightSky = sunElev < -0.18;
                boolean storm = mc.level.isRaining();
                long sinceLightning = System.currentTimeMillis() - lastStormFlashMs;
                boolean lightningLit = mc.level.isThundering() && sinceLightning >= 0 && sinceLightning < 190L;

                int topRgb, sideRgb, botRgb;
                if ("warm_gold".equalsIgnoreCase(cStyle)) {
                    topRgb = 0xFEF08A; sideRgb = 0xFDBA74; botRgb = 0xEA580C;
                } else if ("cyber_aurora".equalsIgnoreCase(cStyle)) {
                    topRgb = 0x67E8F9; sideRgb = 0x818CF8; botRgb = 0x7C3AED;
                } else if ("cotton_candy".equalsIgnoreCase(cStyle)) {
                    topRgb = 0xFBCFE8; sideRgb = 0xC4B5FD; botRgb = 0x93C5FD;
                } else if (storm) {
                    topRgb = lightningLit ? 0xE0F2FE : 0x788597;
                    sideRgb = lightningLit ? 0xBAE6FD : 0x5B6779;
                    botRgb = lightningLit ? 0x93C5FD : 0x3E495A;
                } else if (isSunset) {
                    topRgb = 0xFDE68A; sideRgb = 0xFCA5A5; botRgb = 0xFB7185;
                } else if (isNightSky) {
                    topRgb = 0x475569; sideRgb = 0x334155; botRgb = 0x1E293B;
                } else {
                    topRgb = 0xFFFFFF; sideRgb = 0xE2E8F0; botRgb = 0xCBD5E1;
                }

                for (int l = 0; l < layers; l++) {
                    double ly = baseY + l * spacing;
                    if (Math.abs(ly - py) > 220.0) continue;
                    boolean cirrus = l >= 3;
                    double ox = cloudDriftX * (1.0 + l * 0.45) + l * 73.0;
                    double oz = cloudDriftZ * (1.0 + l * 0.45) - l * 51.0;
                    double cellX = (cirrus ? 24.0 : 16.0) * cScale;
                    double cellZ = (cirrus ? 14.0 : 16.0) * cScale;
                    double thresh = cirrus ? 0.61 : 0.56;
                    double layerThick = cirrus ? Math.max(1.1, cThick * 0.40) : cThick;
                    double layerOpac = cOpac * (cirrus ? 0.58 : (1.0 - l * 0.08));

                    int gpx = (int) Math.floor((px - ox) / cellX);
                    int gpz = (int) Math.floor((pz - oz) / cellZ);
                    int rad = cirrus ? 6 : 7;
                    double maxR = Math.max(cellX, cellZ) * (rad + 0.4);
                    int dimG = rad * 2 + 1;
                    double[][] densGrid = new double[dimG][dimG];
                    for (int gz = 0; gz < dimG; gz++) {
                        for (int gx = 0; gx < dimG; gx++) {
                            densGrid[gz][gx] = cloudBankDensity(gpx + gx - rad, gpz + gz - rad, l);
                        }
                    }

                    for (int gz = 0; gz < dimG; gz++) {
                        for (int gx = 0; gx < dimG; gx++) {
                            double dVal = densGrid[gz][gx];
                            if (dVal <= thresh) continue;

                            int cx = gpx + gx - rad, cz = gpz + gz - rad;
                            double x0 = cx * cellX + ox, x1 = x0 + cellX;
                            double z0 = cz * cellZ + oz, z1 = z0 + cellZ;
                            double dist = Math.hypot((x0 + x1) * 0.5 - px, (z0 + z1) * 0.5 - pz);
                            if (dist > maxR) continue;

                            double fade = Math.max(0.0, Math.min(1.0, 1.0 - Math.max(0.0, dist - maxR * 0.62) / (maxR * 0.38)));
                            double puffNorm = Math.min(1.0, (dVal - thresh) / (1.0 - thresh));
                            double y0 = ly;
                            double y1 = ly + layerThick * (0.55 + 0.65 * puffNorm);

                            int a = Math.max(10, Math.min(242, (int) Math.round(fade * layerOpac * 205.0)));
                            int topCol = (a << 24) | topRgb;
                            int sideCol = (a << 24) | sideRgb;
                            int botCol = (a << 24) | botRgb;

                            Gizmos.rect(new Vec3(x0, y1, z1), new Vec3(x1, y1, z1), new Vec3(x1, y1, z0), new Vec3(x0, y1, z0), GizmoStyle.fill(topCol));
                            Gizmos.rect(new Vec3(x0, y0, z0), new Vec3(x1, y0, z0), new Vec3(x1, y0, z1), new Vec3(x0, y0, z1), GizmoStyle.fill(botCol));

                            boolean hasN = gz > 0 && densGrid[gz - 1][gx] > thresh;
                            boolean hasS = gz < dimG - 1 && densGrid[gz + 1][gx] > thresh;
                            boolean hasW = gx > 0 && densGrid[gz][gx - 1] > thresh;
                            boolean hasE = gx < dimG - 1 && densGrid[gz][gx + 1] > thresh;

                            if (!hasN) Gizmos.rect(new Vec3(x1, y0, z0), new Vec3(x0, y0, z0), new Vec3(x0, y1, z0), new Vec3(x1, y1, z0), GizmoStyle.fill(sideCol));
                            if (!hasS) Gizmos.rect(new Vec3(x0, y0, z1), new Vec3(x1, y0, z1), new Vec3(x1, y1, z1), new Vec3(x0, y1, z1), GizmoStyle.fill(sideCol));
                            if (!hasW) Gizmos.rect(new Vec3(x0, y0, z0), new Vec3(x0, y0, z1), new Vec3(x0, y1, z1), new Vec3(x0, y1, z0), GizmoStyle.fill(sideCol));
                            if (!hasE) Gizmos.rect(new Vec3(x1, y0, z1), new Vec3(x1, y0, z0), new Vec3(x1, y1, z0), new Vec3(x1, y1, z1), GizmoStyle.fill(sideCol));
                        }
                    }
                }
            }
        }
        // 2. Concentric Expanding Ripples (outer + faint inner ring)
        synchronized (RIPPLES) {
            for (int i = RIPPLES.size() - 1; i >= 0; i--) {
                Ripple rp = RIPPLES.get(i);
                rp.age += dt;
                if (rp.age >= rp.maxAge) { RIPPLES.remove(i); continue; }
                float t = rp.age / rp.maxAge;
                rp.radius = 0.08F + rp.maxRadius * t;
                int baseA = (rp.rgb >>> 24) & 0xFF;
                int a = Math.max(8, Math.round(baseA * (1.0F - t)));
                Gizmos.circle(new Vec3(rp.x, rp.y, rp.z), rp.radius, GizmoStyle.stroke((a << 24) | (rp.rgb & 0x00FFFFFF), 1.5F));
                if (t > 0.22F && rp.maxRadius > 0.45F) {
                    int a2 = Math.max(6, Math.round(a * 0.45F));
                    Gizmos.circle(new Vec3(rp.x, rp.y, rp.z), rp.radius * 0.58F, GizmoStyle.stroke((a2 << 24) | (rp.rgb & 0x00FFFFFF), 1.0F));
                }
            }
        }

        // 3. Dual-Crest Shoreline Foam Wash
        for (int i = SHORE_WAVES.size() - 1; i >= 0; i--) {
            ShoreWave sw = SHORE_WAVES.get(i);
            sw.age += dt;
            if (sw.age >= sw.maxAge) { SHORE_WAVES.remove(i); continue; }
            float t = sw.age / sw.maxAge;
            double advance = Math.sin(t * Math.PI * 0.72) * 0.46;
            int a = Math.max(8, Math.round(150 * (float) Math.sin(t * Math.PI)));
            int col = (a << 24) | 0xE0F2FE;
            double cx = sw.x + sw.dirX * advance, cz = sw.z + sw.dirZ * advance;
            double depth = 0.16;
            doubleSidedQuad(
                new Vec3(cx - sw.tangentX * 0.48, sw.y, cz - sw.tangentZ * 0.48),
                new Vec3(cx + sw.tangentX * 0.48, sw.y, cz + sw.tangentZ * 0.48),
                new Vec3(cx + sw.tangentX * 0.42 + sw.dirX * depth, sw.y + 0.012, cz + sw.tangentZ * 0.42 + sw.dirZ * depth),
                new Vec3(cx - sw.tangentX * 0.42 + sw.dirX * depth, sw.y + 0.012, cz - sw.tangentZ * 0.42 + sw.dirZ * depth),
                col
            );
            int a2 = Math.max(4, a / 2);
            doubleSidedQuad(
                new Vec3(cx - sw.tangentX * 0.45 - sw.dirX * 0.18, sw.y, cz - sw.tangentZ * 0.45 - sw.dirZ * 0.18),
                new Vec3(cx + sw.tangentX * 0.45 - sw.dirX * 0.18, sw.y, cz + sw.tangentZ * 0.45 - sw.dirZ * 0.18),
                new Vec3(cx + sw.tangentX * 0.40 - sw.dirX * 0.08, sw.y, cz + sw.tangentZ * 0.40 - sw.dirZ * 0.08),
                new Vec3(cx - sw.tangentX * 0.40 - sw.dirX * 0.08, sw.y, cz - sw.tangentZ * 0.40 - sw.dirZ * 0.08),
                (a2 << 24) | 0xBAE6FD
            );
        }

        // 4. Square Minecraft Footsteps
        for (int i = FOOTPRINTS.size() - 1; i >= 0; i--) {
            Footprint fp = FOOTPRINTS.get(i);
            fp.age += dt;
            if (fp.age >= fp.maxAge || !mc.level.getFluidState(BlockPos.containing(fp.x, fp.y, fp.z)).isEmpty()) {
                FOOTPRINTS.remove(i); continue;
            }
            float fade = 1.0F - (fp.age / fp.maxAge);
            int baseA = (fp.rgb >>> 24) & 0xFF;
            int col = (Math.max(8, Math.round(baseA * fade)) << 24) | (fp.rgb & 0x00FFFFFF);
            int inA = (fp.innerRgb >>> 24) & 0xFF;
            int inCol = (Math.max(8, Math.round(inA * fade)) << 24) | (fp.innerRgb & 0x00FFFFFF);

            double fx = fp.fwdX, fz = fp.fwdZ, rx = fp.rightX, rz = fp.rightZ, y = fp.y;
            double hw = 0.11, hl = 0.11;
            doubleSidedQuad(
                new Vec3(fp.x - fx * hl - rx * hw, y, fp.z - fz * hl - rz * hw),
                new Vec3(fp.x - fx * hl + rx * hw, y, fp.z - fz * hl + rz * hw),
                new Vec3(fp.x + fx * hl + rx * hw, y, fp.z + fz * hl + rz * hw),
                new Vec3(fp.x + fx * hl - rx * hw, y, fp.z + fz * hl - rz * hw),
                col
            );
            double ihw = 0.068, ihl = 0.068;
            doubleSidedQuad(
                new Vec3(fp.x - fx * ihl - rx * ihw, y + 0.002, fp.z - fz * ihl - rz * ihw),
                new Vec3(fp.x - fx * ihl + rx * ihw, y + 0.002, fp.z - fz * ihl + rz * ihw),
                new Vec3(fp.x + fx * ihl + rx * ihw, y + 0.002, fp.z + fz * ihl + rz * ihw),
                new Vec3(fp.x + fx * ihl - rx * ihw, y + 0.002, fp.z + fz * ihl - rz * ihw),
                inCol
            );
        }

        // 5. Boat V-Wake Foam Quads
        for (int i = BOAT_WAKES.size() - 1; i >= 0; i--) {
            WakePoint wp = BOAT_WAKES.get(i);
            wp.age += dt;
            if (wp.age >= wp.maxAge) { BOAT_WAKES.remove(i); continue; }
            float t = wp.age / wp.maxAge;
            double spread = 0.45 + wp.width * t;
            int a = Math.max(6, Math.round(160 * (1.0F - t)));
            int col = (a << 24) | 0xE0F2FE;
            double fw = 0.20 * (1.0 - t * 0.4);
            Vec3 mid = new Vec3(wp.x, wp.y + 0.02 * (1.0 - t), wp.z);
            Vec3 midB = new Vec3(wp.x - wp.nz * fw, wp.y, wp.z + wp.nx * fw);
            Vec3 left = new Vec3(wp.x + wp.nx * spread, wp.y, wp.z + wp.nz * spread);
            Vec3 leftB = new Vec3(wp.x + wp.nx * (spread - 0.14), wp.y, wp.z + wp.nz * (spread - 0.14));
            Vec3 right = new Vec3(wp.x - wp.nx * spread, wp.y, wp.z - wp.nz * spread);
            Vec3 rightB = new Vec3(wp.x - wp.nx * (spread - 0.14), wp.y, wp.z - wp.nz * (spread - 0.14));
            doubleSidedQuad(mid, left, leftB, midB, col);
            doubleSidedQuad(mid, midB, rightB, right, col);
        }

        // 6. Biome-Tinted Helical Wind Ribbons
        for (int i = WIND_RIBBONS.size() - 1; i >= 0; i--) {
            WindRibbon wr = WIND_RIBBONS.get(i);
            wr.age += dt;
            if (wr.age >= wr.maxAge) { WIND_RIBBONS.remove(i); continue; }
            wr.x += wr.vx * dt;
            wr.y += (wr.vy + Math.sin(wr.age * 5.2 + wr.phase) * 0.55) * dt;
            wr.z += wr.vz * dt;
            wr.trail.add(new Vec3(wr.x, wr.y, wr.z));
            if (wr.trail.size() > 16) wr.trail.remove(0);
            float t = wr.age / wr.maxAge;
            int baseA = Math.round(85 * (float) Math.sin(t * Math.PI));
            for (int k = 1; k < wr.trail.size(); k++) {
                Vec3 p0 = wr.trail.get(k - 1), p1 = wr.trail.get(k);
                float hw = 0.052F * (k / (float) wr.trail.size());
                int segA = Math.max(4, (baseA * k) / wr.trail.size());
                int col = (segA << 24) | (wr.rgb & 0x00FFFFFF);
                doubleSidedQuad(
                    new Vec3(p0.x, p0.y - hw, p0.z), new Vec3(p1.x, p1.y - hw, p1.z),
                    new Vec3(p1.x, p1.y + hw, p1.z), new Vec3(p0.x, p0.y + hw, p0.z), col
                );
            }
        }

        // 7. Soaring 3D Sky Birds
        for (int i = 0; i < BIRDS.size(); i++) {
            AmbientBird b = BIRDS.get(i);
            double turnRate = Math.sin(System.currentTimeMillis() / 1700.0 + i * 1.3) * 0.42;
            b.yaw += turnRate * dt;
            double fwdX = Math.cos(b.yaw), fwdZ = Math.sin(b.yaw);
            b.x += (fwdX * b.speed + windX * 1.5) * dt;
            b.z += (fwdZ * b.speed + windZ * 1.5) * dt;
            b.wingPhase += dt * 10.5;
            double dist = Math.hypot(b.x - px, b.z - pz);
            if (dist > 60.0) b.yaw = Math.atan2(pz - b.z, px - b.x) + (RNG.nextDouble() - 0.5) * 0.5;

            double targetBank = Math.max(-0.35, Math.min(0.35, turnRate * 0.8));
            b.bank += (targetBank - b.bank) * Math.min(1.0, dt * 5.0);
            double flapCycle = Math.sin(b.wingPhase * 0.25 + i);
            double innerLift = (flapCycle > 0.05) ? Math.sin(b.wingPhase) * 0.22 : 0.07;
            double outerLift = (flapCycle > 0.05) ? Math.sin(b.wingPhase - 0.45) * 0.36 : 0.10;
            double rx = -fwdZ, rz = fwdX;

            doubleSidedQuad(
                new Vec3(b.x + fwdX * 0.34 + rx * 0.05, b.y + 0.02, b.z + fwdZ * 0.34 + rz * 0.05),
                new Vec3(b.x + fwdX * 0.34 - rx * 0.05, b.y + 0.02, b.z + fwdZ * 0.34 - rz * 0.05),
                new Vec3(b.x - fwdX * 0.42 - rx * 0.14, b.y - 0.02, b.z - fwdZ * 0.42 - rz * 0.14),
                new Vec3(b.x - fwdX * 0.42 + rx * 0.14, b.y - 0.02, b.z - fwdZ * 0.42 + rz * 0.14),
                b.bodyColor
            );
            Vec3 lRootF = new Vec3(b.x + fwdX * 0.16 + rx * 0.06, b.y, b.z + fwdZ * 0.16 + rz * 0.06);
            Vec3 lRootB = new Vec3(b.x - fwdX * 0.16 + rx * 0.06, b.y, b.z - fwdZ * 0.16 + rz * 0.06);
            Vec3 lMidF  = new Vec3(b.x + fwdX * 0.10 + rx * 0.46, b.y + innerLift + b.bank * 0.35, b.z + fwdZ * 0.10 + rz * 0.46);
            Vec3 lMidB  = new Vec3(b.x - fwdX * 0.22 + rx * 0.44, b.y + innerLift + b.bank * 0.35, b.z - fwdZ * 0.22 + rz * 0.44);
            Vec3 lTipF  = new Vec3(b.x - fwdX * 0.12 + rx * 0.88, b.y + outerLift + b.bank * 0.65, b.z - fwdZ * 0.12 + rz * 0.88);
            Vec3 lTipB  = new Vec3(b.x - fwdX * 0.34 + rx * 0.82, b.y + outerLift + b.bank * 0.65, b.z - fwdZ * 0.34 + rz * 0.82);
            doubleSidedQuad(lRootF, lMidF, lMidB, lRootB, b.wingColor);
            doubleSidedQuad(lMidF, lTipF, lTipB, lMidB, b.wingTipColor);

            Vec3 rRootF = new Vec3(b.x + fwdX * 0.16 - rx * 0.06, b.y, b.z + fwdZ * 0.16 - rz * 0.06);
            Vec3 rRootB = new Vec3(b.x - fwdX * 0.16 - rx * 0.06, b.y, b.z - fwdZ * 0.16 - rz * 0.06);
            Vec3 rMidF  = new Vec3(b.x + fwdX * 0.10 - rx * 0.46, b.y + innerLift - b.bank * 0.35, b.z + fwdZ * 0.10 - rz * 0.46);
            Vec3 rMidB  = new Vec3(b.x - fwdX * 0.22 - rx * 0.44, b.y + innerLift - b.bank * 0.35, b.z - fwdZ * 0.22 - rz * 0.44);
            Vec3 rTipF  = new Vec3(b.x - fwdX * 0.12 - rx * 0.88, b.y + outerLift - b.bank * 0.65, b.z - fwdZ * 0.12 - rz * 0.88);
            Vec3 rTipB  = new Vec3(b.x - fwdX * 0.34 - rx * 0.82, b.y + outerLift - b.bank * 0.65, b.z - fwdZ * 0.34 - rz * 0.82);
            doubleSidedQuad(rRootF, rRootB, rMidB, rMidF, b.wingColor);
            doubleSidedQuad(rMidF, rMidB, rTipB, rTipF, b.wingTipColor);
        }

        // 8. NEW #2: Daytime 3D Flapping Butterflies
        for (int i = 0; i < BUTTERFLIES.size(); i++) {
            Butterfly bf = BUTTERFLIES.get(i);
            bf.yaw += Math.sin(System.currentTimeMillis() / 900.0 + i * 2.1) * 1.4 * dt;
            bf.bobPhase += dt * 4.5;
            bf.flapPhase += dt * 16.0;
            double fwdX = Math.cos(bf.yaw), fwdZ = Math.sin(bf.yaw);
            bf.x += (fwdX * bf.speed + windX * 0.4) * dt;
            bf.z += (fwdZ * bf.speed + windZ * 0.4) * dt;
            bf.y += Math.sin(bf.bobPhase) * 0.45 * dt;
            if (Math.hypot(bf.x - px, bf.z - pz) > 18.0) bf.yaw = Math.atan2(pz - bf.z, px - bf.x);

            double rx = -fwdZ, rz = fwdX;
            double flap = Math.sin(bf.flapPhase) * 0.11;
            double span = 0.11 * Math.max(0.25, Math.abs(Math.cos(bf.flapPhase)));
            doubleSidedQuad(
                new Vec3(bf.x + fwdX * 0.08, bf.y, bf.z + fwdZ * 0.08),
                new Vec3(bf.x + fwdX * 0.09 + rx * span, bf.y + flap, bf.z + fwdZ * 0.09 + rz * span),
                new Vec3(bf.x - fwdX * 0.08 + rx * span * 0.8, bf.y + flap * 0.9, bf.z - fwdZ * 0.08 + rz * span * 0.8),
                new Vec3(bf.x - fwdX * 0.08, bf.y, bf.z - fwdZ * 0.08),
                bf.col1
            );
            doubleSidedQuad(
                new Vec3(bf.x + fwdX * 0.08, bf.y, bf.z + fwdZ * 0.08),
                new Vec3(bf.x - fwdX * 0.08, bf.y, bf.z - fwdZ * 0.08),
                new Vec3(bf.x - fwdX * 0.08 - rx * span * 0.8, bf.y + flap * 0.9, bf.z - fwdZ * 0.08 - rz * span * 0.8),
                new Vec3(bf.x + fwdX * 0.09 - rx * span, bf.y + flap, bf.z + fwdZ * 0.09 - rz * span),
                bf.col2
            );
        }

        // 9. Cave Bat Echo Shimmer
        if (cfg.getBool("amb_cave_bats", true) && py < 45 && (tickCounter % 10 == 0)) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e.getClass().getSimpleName().contains("Bat")) {
                    synchronized (RIPPLES) {
                        if (RIPPLES.size() < 42) RIPPLES.add(new Ripple(e.getX(), e.getY() + 0.3, e.getZ(), 1.1F, 0.65F, 0x55A855F7));
                    }
                }
            }
        }
    }
}