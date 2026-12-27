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
            this.maxAge = 1.6F;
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
        double x, y, z, yaw, bank, speed, wingPhase;
        final int wingColor, wingTipColor, bodyColor;
        AmbientBird(double x, double y, double z, double yaw, double speed, int wingColor, int wingTipColor, int bodyColor) {
            this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.speed = speed;
            this.wingColor = wingColor; this.wingTipColor = wingTipColor; this.bodyColor = bodyColor;
            this.wingPhase = Math.random() * 6.28;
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
            this.maxAge = 11.0F;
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
    private static final List<Footprint> FOOTPRINTS = new ArrayList<Footprint>();
    private static final Map<Integer, Vec3> PREV_BOAT_POS = new HashMap<Integer, Vec3>();

    private static final List<BlockPos> CACHED_DRIPSTONES = new ArrayList<BlockPos>();
    private static final List<BlockPos> CACHED_SCULKS = new ArrayList<BlockPos>();
    private static final List<BlockPos> CACHED_LAVAS = new ArrayList<BlockPos>();
    private static final List<BlockPos> CACHED_WATERFALLS = new ArrayList<BlockPos>();
    private static final List<BlockPos> CACHED_SHORES = new ArrayList<BlockPos>();
    private static final List<BlockPos> CACHED_LILIES = new ArrayList<BlockPos>();
    private static int scanSliceX = -10;

    private static final Random RNG = new Random();
    private static volatile float windX = 0.45F, windZ = 0.25F;
    private static long lastFrameNs = System.nanoTime();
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
                    (RNG.nextDouble() - 0.5) * 0.07 + windX * 0.035,
                    0.07 + RNG.nextDouble() * 0.05,
                    (RNG.nextDouble() - 0.5) * 0.07 + windZ * 0.035,
                    wsp, 0.038F
                ));
            }
        }
        synchronized (RIPPLES) {
            int maxRipples = Math.min(48, Math.max(14, (int) Math.round(28 * rate)));
            if (RIPPLES.size() < maxRipples && (onWater || RNG.nextInt(3) == 0)) {
                RIPPLES.add(new Ripple(x, y + 0.025, z, onWater ? 0.48F : 0.28F, 0.40F, onWater ? 0xBBE0F2FE : 0x88BAE6FD));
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
                if (st.is(Blocks.POINTED_DRIPSTONE) && mc.level.getBlockState(bp.below()).isAir()) {
                    if (CACHED_DRIPSTONES.size() < 32) CACHED_DRIPSTONES.add(bp.immutable());
                } else if (st.is(Blocks.SCULK_SENSOR) || st.is(Blocks.SCULK_SHRIEKER)) {
                    if (CACHED_SCULKS.size() < 24) CACHED_SCULKS.add(bp.immutable());
                } else if (st.is(Blocks.LAVA) && mc.level.getBlockState(bp.above()).isAir()) {
                    if (CACHED_LAVAS.size() < 32) CACHED_LAVAS.add(bp.immutable());
                } else if (st.is(Blocks.LILY_PAD)) {
                    if (CACHED_LILIES.size() < 24) CACHED_LILIES.add(bp.immutable());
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
            if (Math.abs(topY - py) <= 0.45) {
                return new FootSurface(st, topY);
            }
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

    private static void addSquareFootprint(BlockState surf, double x, double topY, double z, double fwdX, double fwdZ) {
        boolean isSnow = surf.is(Blocks.SNOW) || surf.is(Blocks.SNOW_BLOCK) || surf.is(Blocks.POWDER_SNOW);
        boolean isSand = surf.is(Blocks.SAND) || surf.is(Blocks.RED_SAND);
        int fCol = isSnow ? 0xAA94A3B8 : (isSand ? 0xAA8A6B3F : (surf.is(Blocks.GRASS_BLOCK) ? 0x88324D24 : 0xAA262220));
        int iCol = isSnow ? 0xCC64748B : (isSand ? 0xCC6B522E : (surf.is(Blocks.GRASS_BLOCK) ? 0xAA1E3315 : 0xCC161311));
        if (FOOTPRINTS.size() >= 22) FOOTPRINTS.remove(0);
        FOOTPRINTS.add(new Footprint(x, topY + 0.014, z, fwdX, fwdZ, fCol, iCol));
    }

    private static double findWaterSurfaceY(Minecraft mc, double px, double py, double pz) {
        int bx = (int) Math.floor(px), by = (int) Math.floor(py), bz = (int) Math.floor(pz);
        for (int dy = 2; dy >= -1; dy--) {
            BlockPos bp = new BlockPos(bx, by + dy, bz);
            if (!mc.level.getFluidState(bp).isEmpty() && mc.level.getFluidState(bp.above()).isEmpty()) {
                return bp.getY() + 0.88;
            }
        }
        return Math.floor(py) + 0.88;
    }

    public static void tick(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null || mc.isPaused()) return;
        ClientConfig cfg = ClientConfig.get();
        if (!mc.isWindowActive() && cfg.getBool("perf_unfocused_fps", true)) return;
        if (!cfg.getBool("amb_enabled", true)) {
            synchronized (RIPPLES) { RIPPLES.clear(); }
            SHORE_WAVES.clear(); BOAT_WAKES.clear(); WIND_RIBBONS.clear(); BIRDS.clear(); FOOTPRINTS.clear();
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
            PREV_BOAT_POS.clear(); FOOTPRINTS.clear(); SHORE_WAVES.clear();
            synchronized (RIPPLES) { RIPPLES.clear(); }
            WIND_RIBBONS.clear(); BIRDS.clear();
            CACHED_DRIPSTONES.clear(); CACHED_SCULKS.clear(); CACHED_LAVAS.clear(); CACHED_WATERFALLS.clear(); CACHED_SHORES.clear(); CACHED_LILIES.clear();
        }
        boolean overworld = "minecraft:overworld".equals(dim);
        boolean raining = mc.level.isRaining();
        long tod = effectiveTimeOfDay(mc);
        if (tickCounter % 15 == 1) {
            try { cachedBiome = mc.level.getBiome(mc.player.blockPosition()).unwrapKey().map(k -> k.identifier().getPath()).orElse(""); } catch (Throwable ignored) {}
        }

        scanFeatureSlice(mc, (int) Math.floor(px), (int) Math.floor(py), (int) Math.floor(pz));

        // 1. Falling Leaves & Twigs
        if (overworld && (cfg.getBool("amb_leaves", true) || cfg.getBool("amb_twigs", true))) {
            boolean doLeaves = cfg.getBool("amb_leaves", true);
            boolean doTwigs = cfg.getBool("amb_twigs", true);
            double rate = 2.5 * cfg.getDouble("amb_leaf_density", 1.2) * intensity;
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
                                    : (path.contains("pale") ? 0xFFD4D4D8 : 0xFF6AB83E)));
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
                            if (BOAT_WAKES.size() < 42) {
                                BOAT_WAKES.add(new WakePoint(sx, cur.y + 0.08, sz, -nz, nx, (float) Math.min(3.5, (0.65 + spd * 3.5) * wakeScale), 1.2F * wakeScale));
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
                                if (RIPPLES.size() < 36) RIPPLES.add(new Ripple(sx, cur.y + 0.06, sz, 1.35F * wakeScale, 0.85F, 0xCCFFFFFF));
                            }
                        }
                    } else if (doFish && wsp != null && dSq < 484.0 && e.isInWater() && e instanceof Mob mFish) {
                        MobCategory cat = mFish.getType().getCategory();
                        if ((cat == MobCategory.WATER_CREATURE || cat == MobCategory.WATER_AMBIENT || cat == MobCategory.UNDERGROUND_WATER_CREATURE || cat == MobCategory.AXOLOTLS)
                                && RNG.nextDouble() < Math.min(0.8, 0.33 * intensity)) {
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
                    if (RIPPLES.size() < 36) RIPPLES.add(new Ripple(px, wy, pz, pDist > 0.06 ? 0.90F : 0.60F, 0.60F, 0xAABAE6FD));
                }
            }
        }

        // 3. Player Locomotion: Grounded Square Bootprints (exact snow/block height), Step Dust, Cold Breath & Eating Crumbs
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
                if (landing) {
                    addSquareFootprint(footSurf.state, px - rightX * 0.14, footSurf.topY, pz - rightZ * 0.14, fwdX, fwdZ);
                    addSquareFootprint(footSurf.state, px + rightX * 0.14, footSurf.topY, pz + rightZ * 0.14, fwdX, fwdZ);
                } else {
                    double lat = (footSideLeft ? -0.14 : 0.14);
                    footSideLeft = !footSideLeft;
                    addSquareFootprint(footSurf.state, px + rightX * lat, footSurf.topY, pz + rightZ * lat, fwdX, fwdZ);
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

        if (cfg.getBool("amb_cold_breath", true) && (cachedBiome.contains("snow") || cachedBiome.contains("frozen") || cachedBiome.contains("ice") || cachedBiome.contains("peaks") || cachedBiome.contains("grove"))) {
            if (++breathTick % 34 == 0) {
                double yr = Math.toRadians(mc.player.getYRot());
                double fwdX = -Math.sin(yr), fwdZ = Math.cos(yr);
                spawnSoftVapor(mc, ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    px + fwdX * 0.48, py + 1.44, pz + fwdZ * 0.48,
                    fwdX * 0.036 + windX * 0.015, 0.012, fwdZ * 0.036 + windZ * 0.015,
                    0.94F, 0.97F, 1.0F, 0.30F, 20);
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

        // 4. Nighttime Glowing Fireflies
        boolean isNight = tod >= 12300L && tod <= 23500L;
        if (overworld && isNight && !raining && cfg.getBool("amb_fireflies", true)) {
            TextureAtlasSprite dsp = dotSprite(mc);
            if (dsp != null) {
                double fRate = 2.0 * cfg.getDouble("amb_firefly_density", 1.0) * intensity;
                int ffCount = (int) fRate + (RNG.nextDouble() < (fRate - (int) fRate) ? 1 : 0);
                float ffGlow = (float) cfg.getDouble("amb_firefly_glow", 1.0);
                for (int i = 0; i < ffCount; i++) {
                    double fx = px + (RNG.nextDouble() - 0.5) * 28.0;
                    double fz = pz + (RNG.nextDouble() - 0.5) * 28.0;
                    int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(fx), (int) Math.floor(fz));
                    if (Math.abs(topY - py) <= 14) {
                        mc.particleEngine.add(new AmbientParticles.GlowFireflyParticle(mc.level, fx, topY + 0.6 + RNG.nextDouble() * 2.0, fz, dsp, ffGlow));
                    }
                }
            }
        }

        // 5. Valley & Swamp Mist, Wind Ribbons & Pollen Specks
        boolean dampBiome = cachedBiome.contains("swamp") || cachedBiome.contains("river") || cachedBiome.contains("jungle") || cachedBiome.contains("mangrove");
        if (overworld && cfg.getBool("amb_ground_mist", true) && (tod >= 21500L || tod <= 2800L || (tod >= 12000L && tod <= 13800L) || dampBiome) && RNG.nextDouble() < (0.33 * intensity)) {
            double mx = px + (RNG.nextDouble() - 0.5) * 24.0, mz = pz + (RNG.nextDouble() - 0.5) * 24.0;
            int ty = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(mx), (int) Math.floor(mz));
            if (Math.abs(ty - py) <= 14) {
                spawnSoftVapor(mc, ParticleTypes.CAMPFIRE_COSY_SMOKE, mx, ty + 0.35, mz, windX * 0.015, 0.004, windZ * 0.015, 0.86F, 0.92F, 0.98F, 1.35F, 52);
            }
        }

        double ribDens = cfg.getDouble("amb_wind_ribbon_density", 1.0) * intensity;
        int maxRibbons = Math.max(1, Math.round((float) (5.0 * ribDens)));
        if (overworld && cfg.getBool("amb_wind_ribbons", true) && Math.hypot(windX, windZ) > 0.05 && WIND_RIBBONS.size() < maxRibbons && RNG.nextDouble() < Math.min(0.8, 0.18 * ribDens)) {
            double sx = px + (RNG.nextDouble() - 0.5) * 32.0 - windX * 12.0;
            double sz = pz + (RNG.nextDouble() - 0.5) * 32.0 - windZ * 12.0;
            int topY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(sx), (int) Math.floor(sz));
            double sy = Math.max(py - 2.0, topY + 1.5 + RNG.nextDouble() * 4.5);
            WIND_RIBBONS.add(new WindRibbon(sx, sy, sz, windX * 18.0, (RNG.nextDouble() - 0.5) * 0.35, windZ * 18.0, 1.25F));
        }

        if (overworld && !raining && cfg.getBool("amb_dust_motes", true) && RNG.nextDouble() < Math.min(0.95, 0.25 * intensity) && dotSprite(mc) != null) {
            mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                mc.level, px + (RNG.nextDouble() - 0.5) * 16.0, py + 0.5 + RNG.nextDouble() * 3.5, pz + (RNG.nextDouble() - 0.5) * 16.0,
                dotSprite(mc), 0xFFFEF3C7, 0.014F, false, false
            ));
        }

        // 6. Cached Feature Block Effects
        if (tickCounter % 3 == 0 && RNG.nextDouble() < Math.min(1.0, 0.75 * intensity)) {
            TextureAtlasSprite wsp = waterSprite(mc);
            if (cfg.getBool("amb_dripstone", true) && !CACHED_DRIPSTONES.isEmpty()) {
                BlockPos bp = CACHED_DRIPSTONES.get(RNG.nextInt(CACHED_DRIPSTONES.size()));
                boolean lavaAbove = mc.level.getBlockState(bp.above(2)).is(Blocks.LAVA);
                mc.particleEngine.createParticle(lavaAbove ? ParticleTypes.DRIPPING_DRIPSTONE_LAVA : ParticleTypes.DRIPPING_DRIPSTONE_WATER, bp.getX() + 0.5, bp.getY() - 0.05, bp.getZ() + 0.5, 0.0, 0.0, 0.0);
            }
            if (cfg.getBool("amb_sculk_waves", true) && !CACHED_SCULKS.isEmpty()) {
                BlockPos bp = CACHED_SCULKS.get(RNG.nextInt(CACHED_SCULKS.size()));
                mc.particleEngine.createParticle(ParticleTypes.SCULK_CHARGE_POP, bp.getX() + 0.5, bp.getY() + 0.6, bp.getZ() + 0.5, 0.0, 0.03, 0.0);
                synchronized (RIPPLES) {
                    if (RIPPLES.size() < 36) RIPPLES.add(new Ripple(bp.getX() + 0.5, bp.getY() + 0.55, bp.getZ() + 0.5, 1.3F, 0.8F, 0xCC22D3EE));
                }
            }
            if (cfg.getBool("amb_lava_bubbles", true) && !CACHED_LAVAS.isEmpty()) {
                BlockPos bp = CACHED_LAVAS.get(RNG.nextInt(CACHED_LAVAS.size()));
                mc.particleEngine.createParticle(ParticleTypes.LAVA, bp.getX() + RNG.nextDouble(), bp.getY() + 0.92, bp.getZ() + RNG.nextDouble(), 0.0, 0.08, 0.0);
            }
            if (cfg.getBool("amb_lily_drift", true) && !CACHED_LILIES.isEmpty()) {
                BlockPos bp = CACHED_LILIES.get(RNG.nextInt(CACHED_LILIES.size()));
                synchronized (RIPPLES) {
                    if (RIPPLES.size() < 36) RIPPLES.add(new Ripple(bp.getX() + 0.5, bp.getY() + 0.05, bp.getZ() + 0.5, 0.55F, 0.85F, 0x66A7F3D0));
                }
            }
            if (cfg.getBool("amb_waterfalls", true) && !CACHED_WATERFALLS.isEmpty()) {
                BlockPos bp = CACHED_WATERFALLS.get(RNG.nextInt(CACHED_WATERFALLS.size()));
                if (wsp != null) mc.particleEngine.add(new AmbientParticles.SplashDropletParticle(mc.level, bp.getX() + 0.5, bp.getY() + 0.25, bp.getZ() + 0.5, (RNG.nextDouble() - 0.5) * 0.14, 0.12, (RNG.nextDouble() - 0.5) * 0.14, wsp, 0.065F));
                spawnSoftVapor(mc, ParticleTypes.CLOUD, bp.getX() + 0.5, bp.getY() + 0.45, bp.getZ() + 0.5, (RNG.nextDouble() - 0.5) * 0.05, 0.035, (RNG.nextDouble() - 0.5) * 0.05, 0.90F, 0.96F, 1.0F, 0.70F, 22);
            }
            if (cfg.getBool("amb_shoreline_waves", true) && !CACHED_SHORES.isEmpty() && SHORE_WAVES.size() < 12) {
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
            if (dsp != null && RNG.nextDouble() < Math.min(1.0, 0.50 * intensity)) {
                mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                    mc.level, px + (RNG.nextDouble() - 0.5) * 22.0, py - 2.0 + RNG.nextDouble() * 6.0, pz + (RNG.nextDouble() - 0.5) * 22.0,
                    dsp, RNG.nextBoolean() ? 0xFFF97316 : 0xFFFACC15, 0.025F, true, true
                ));
            }
            if (cachedBiome.contains("crimson")) mc.particleEngine.createParticle(ParticleTypes.CRIMSON_SPORE, px + (RNG.nextDouble() - 0.5) * 16.0, py + RNG.nextDouble() * 5.0, pz + (RNG.nextDouble() - 0.5) * 16.0, 0.0, 0.01, 0.0);
            else if (cachedBiome.contains("warped")) mc.particleEngine.createParticle(ParticleTypes.WARPED_SPORE, px + (RNG.nextDouble() - 0.5) * 16.0, py + RNG.nextDouble() * 5.0, pz + (RNG.nextDouble() - 0.5) * 16.0, 0.0, 0.01, 0.0);
            else if (cachedBiome.contains("basalt")) mc.particleEngine.createParticle(ParticleTypes.WHITE_ASH, px + (RNG.nextDouble() - 0.5) * 16.0, py + RNG.nextDouble() * 5.0, pz + (RNG.nextDouble() - 0.5) * 16.0, windX * 0.02, -0.01, windZ * 0.02);
        } else if ("minecraft:the_end".equals(dim) && cfg.getBool("amb_biome_spores", true) && RNG.nextDouble() < Math.min(1.0, 0.50 * intensity) && dotSprite(mc) != null) {
            mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                mc.level, px + (RNG.nextDouble() - 0.5) * 20.0, py + (RNG.nextDouble() - 0.5) * 8.0, pz + (RNG.nextDouble() - 0.5) * 20.0,
                dotSprite(mc), RNG.nextBoolean() ? 0xFFD946EF : 0xFF38BDF8, 0.024F, false, true
            ));
        } else if (overworld && cfg.getBool("amb_biome_spores", true) && cachedBiome.contains("lush") && RNG.nextDouble() < (0.25 * intensity)) {
            mc.particleEngine.createParticle(ParticleTypes.SPORE_BLOSSOM_AIR, px + (RNG.nextDouble() - 0.5) * 16.0, py + 1.0 + RNG.nextDouble() * 5.0, pz + (RNG.nextDouble() - 0.5) * 16.0, 0.0, -0.01, 0.0);
        } else if (overworld && py < 0 && cfg.getBool("amb_cave_motes", true) && RNG.nextDouble() < Math.min(1.0, 0.33 * intensity) && dotSprite(mc) != null) {
            mc.particleEngine.add(new AmbientParticles.FloatingMoteParticle(
                mc.level, px + (RNG.nextDouble() - 0.5) * 18.0, py + (RNG.nextDouble() - 0.5) * 6.0, pz + (RNG.nextDouble() - 0.5) * 18.0,
                dotSprite(mc), 0xFF22D3EE, 0.020F, false, true
            ));
        }

        // 8. Soaring 3D Birds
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

        // 1. Volumetric 3D Tapered Sunbeam Quads
        if (overworld && !mc.level.isRaining() && cfg.getBool("amb_god_rays", true)) {
            double theta = ((tod / 24000.0) - 0.25) * Math.PI * 2.0;
            double sunX = -Math.sin(theta), sunY = Math.cos(theta), sunZ = -0.18;
            if (sunY > 0.02 && sunY < 0.62) {
                double invL = 1.0 / Math.sqrt(sunX * sunX + sunY * sunY + sunZ * sunZ);
                sunX *= invL; sunY *= invL; sunZ *= invL;
                int playerSkyTop = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(px), (int) Math.floor(pz));
                if (py >= playerSkyTop - 5) {
                    int aOut = Math.max(10, Math.min(64, (int) Math.round(29 * intensity)));
                    int aCore = Math.max(14, Math.min(84, (int) Math.round(42 * intensity)));
                    int rayColOuter = (aOut << 24) | (sunX > 0 ? 0xFDE047 : 0xFB923C);
                    int rayColCore  = (aCore << 24) | (sunX > 0 ? 0xFEF08A : 0xFDBA74);
                    double perpX = -sunZ, perpZ = sunX;
                    double pLen = Math.max(0.01, Math.hypot(perpX, perpZ));
                    perpX /= pLen; perpZ /= pLen;
                    double sway = Math.sin(System.currentTimeMillis() / 3200.0);
                    for (int r = 0; r < 5; r++) {
                        double rx = px + (r - 2.0) * 5.2 + sway * 1.4;
                        double rz = pz + ((r % 2) - 0.5) * 6.5;
                        int groundY = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(rx), (int) Math.floor(rz));
                        if (Math.abs(groundY - py) > 18) continue;
                        double bx = rx, by = groundY + 0.35, bz = rz;
                        double tx = rx + sunX * 24.0, ty = by + sunY * 24.0, tz = rz + sunZ * 24.0;
                        double wBot = 1.35, wTop = 0.45;
                        doubleSidedQuad(
                            new Vec3(bx - perpX * wBot, by, bz - perpZ * wBot),
                            new Vec3(bx + perpX * wBot, by, bz + perpZ * wBot),
                            new Vec3(tx + perpX * wTop, ty, tz + perpZ * wTop),
                            new Vec3(tx - perpX * wTop, ty, tz - perpZ * wTop),
                            rayColOuter
                        );
                        double wcBot = 0.55, wcTop = 0.20;
                        doubleSidedQuad(
                            new Vec3(bx - perpX * wcBot, by, bz - perpZ * wcBot),
                            new Vec3(bx + perpX * wcBot, by, bz + perpZ * wcBot),
                            new Vec3(tx + perpX * wcTop, ty, tz + perpZ * wcTop),
                            new Vec3(tx - perpX * wcTop, ty, tz - perpZ * wcTop),
                            rayColCore
                        );
                    }
                }
            }
        }

        // 2. Expanding Ripples
        synchronized (RIPPLES) {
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
        }

        // 3. Filled 3D Shoreline Foam Wash Quads
        for (int i = SHORE_WAVES.size() - 1; i >= 0; i--) {
            ShoreWave sw = SHORE_WAVES.get(i);
            sw.age += dt;
            if (sw.age >= sw.maxAge) { SHORE_WAVES.remove(i); continue; }
            float t = sw.age / sw.maxAge;
            double advance = Math.sin(t * Math.PI * 0.72) * 0.44;
            int a = Math.max(8, Math.round(145 * (float) Math.sin(t * Math.PI)));
            int col = (a << 24) | 0xE0F2FE;
            double cx = sw.x + sw.dirX * advance, cz = sw.z + sw.dirZ * advance;
            double depth = 0.14;
            doubleSidedQuad(
                new Vec3(cx - sw.tangentX * 0.48, sw.y, cz - sw.tangentZ * 0.48),
                new Vec3(cx + sw.tangentX * 0.48, sw.y, cz + sw.tangentZ * 0.48),
                new Vec3(cx + sw.tangentX * 0.42 + sw.dirX * depth, sw.y + 0.01, cz + sw.tangentZ * 0.42 + sw.dirZ * depth),
                new Vec3(cx - sw.tangentX * 0.42 + sw.dirX * depth, sw.y + 0.01, cz - sw.tangentZ * 0.42 + sw.dirZ * depth),
                col
            );
        }

        // 4. Square Minecraft Footsteps (anchored flush to snow/ground surface)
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

            double fx = fp.fwdX, fz = fp.fwdZ, rx = fp.rightX, rz = fp.rightZ;
            double y = fp.y;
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

        // 5. Filled 3D Boat V-Wake Foam Quads
        for (int i = BOAT_WAKES.size() - 1; i >= 0; i--) {
            WakePoint wp = BOAT_WAKES.get(i);
            wp.age += dt;
            if (wp.age >= wp.maxAge) { BOAT_WAKES.remove(i); continue; }
            float t = wp.age / wp.maxAge;
            double spread = 0.45 + wp.width * t;
            int a = Math.max(6, Math.round(155 * (1.0F - t)));
            int col = (a << 24) | 0xE0F2FE;
            double fw = 0.18 * (1.0 - t * 0.4);
            Vec3 mid = new Vec3(wp.x, wp.y + 0.02 * (1.0 - t), wp.z);
            Vec3 midB = new Vec3(wp.x - wp.nz * fw, wp.y, wp.z + wp.nx * fw);
            Vec3 left = new Vec3(wp.x + wp.nx * spread, wp.y, wp.z + wp.nz * spread);
            Vec3 leftB = new Vec3(wp.x + wp.nx * (spread - 0.12), wp.y, wp.z + wp.nz * (spread - 0.12));
            Vec3 right = new Vec3(wp.x - wp.nx * spread, wp.y, wp.z - wp.nz * spread);
            Vec3 rightB = new Vec3(wp.x - wp.nx * (spread - 0.12), wp.y, wp.z - wp.nz * (spread - 0.12));
            doubleSidedQuad(mid, left, leftB, midB, col);
            doubleSidedQuad(mid, midB, rightB, right, col);
        }

        // 6. Filled Tapered 3D Wind Stream Ribbons
        for (int i = WIND_RIBBONS.size() - 1; i >= 0; i--) {
            WindRibbon wr = WIND_RIBBONS.get(i);
            wr.age += dt;
            if (wr.age >= wr.maxAge) { WIND_RIBBONS.remove(i); continue; }
            wr.x += wr.vx * dt;
            wr.y += (wr.vy + Math.sin(wr.age * 5.0) * 0.45) * dt;
            wr.z += wr.vz * dt;
            wr.trail.add(new Vec3(wr.x, wr.y, wr.z));
            if (wr.trail.size() > 10) wr.trail.remove(0);
            float t = wr.age / wr.maxAge;
            int baseA = Math.round(75 * (float) Math.sin(t * Math.PI));
            for (int k = 1; k < wr.trail.size(); k++) {
                Vec3 p0 = wr.trail.get(k - 1), p1 = wr.trail.get(k);
                float hw = 0.045F * (k / (float) wr.trail.size());
                int segA = Math.max(4, (baseA * k) / wr.trail.size());
                int col = (segA << 24) | 0xE2E8F0;
                doubleSidedQuad(
                    new Vec3(p0.x, p0.y - hw, p0.z),
                    new Vec3(p1.x, p1.y - hw, p1.z),
                    new Vec3(p1.x, p1.y + hw, p1.z),
                    new Vec3(p0.x, p0.y + hw, p0.z),
                    col
                );
            }
        }

        // 7. Real 3D Filled-Quad Soaring Sky Birds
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

            Vec3 bHeadL = new Vec3(b.x + fwdX * 0.34 + rx * 0.05, b.y + 0.02, b.z + fwdZ * 0.34 + rz * 0.05);
            Vec3 bHeadR = new Vec3(b.x + fwdX * 0.34 - rx * 0.05, b.y + 0.02, b.z + fwdZ * 0.34 - rz * 0.05);
            Vec3 bTailL = new Vec3(b.x - fwdX * 0.42 + rx * 0.14, b.y - 0.02, b.z - fwdZ * 0.42 + rz * 0.14);
            Vec3 bTailR = new Vec3(b.x - fwdX * 0.42 - rx * 0.14, b.y - 0.02, b.z - fwdZ * 0.42 - rz * 0.14);
            doubleSidedQuad(bHeadL, bHeadR, bTailR, bTailL, b.bodyColor);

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

        // 8. Cave Bat Echo Shimmer
        if (cfg.getBool("amb_cave_bats", true) && py < 45 && (tickCounter % 10 == 0)) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e.getClass().getSimpleName().contains("Bat")) {
                    synchronized (RIPPLES) {
                        if (RIPPLES.size() < 36) RIPPLES.add(new Ripple(e.getX(), e.getY() + 0.3, e.getZ(), 1.1F, 0.65F, 0x55A855F7));
                    }
                }
            }
        }
    }
}