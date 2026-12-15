package dev.aetheria.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.biome.TheEndBiomeSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.material.MapColor;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MapEngine {
    private static final int MINI_SZ = 192;
    private static final int WORLD_W = 512, WORLD_H = 320;
    private static final Identifier MINI_TEX = Identifier.fromNamespaceAndPath("aetheria", "minimap_terrain_hq");
    private static final Identifier WORLD_TEX = Identifier.fromNamespaceAndPath("aetheria", "worldmap_terrain_hq");

    private static final Map<Long, int[]> CHUNK_PIXELS = new ConcurrentHashMap<Long, int[]>();
    private static final Map<Long, int[]> CHUNK_HEIGHTS = new ConcurrentHashMap<Long, int[]>();
    private static final Map<Long, DioramaEngine.Chunk3D> CHUNK_3D_CACHE = new ConcurrentHashMap<Long, DioramaEngine.Chunk3D>();
    private static final Set<Long> PENDING_3D_SEED = ConcurrentHashMap.newKeySet();
    private static final Map<Long, Integer> SEED_BIOME_CHUNKS = new ConcurrentHashMap<Long, Integer>();
    private static final Set<Long> SCANNED_STRUCT_CHUNKS = ConcurrentHashMap.newKeySet();

    private static final int[] SEED_VIEW_PIXELS = new int[WORLD_W * WORLD_H];
    private static volatile double svCenterX = 0.0, svCenterZ = 0.0, svBlocksPerPx = -1.0;
    private static volatile String svDim = "";
    private static volatile long svSeed = 0L;
    private static volatile boolean svReady = false;

    private static final ExecutorService SEED_WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "aetheria-seed-worker");
        t.setDaemon(true);
        return t;
    });
    private static final ExecutorService SEED_VIEW_WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "aetheria-seed-worldmap-worker");
        t.setDaemon(true);
        return t;
    });
    private static final ExecutorService SEED_3D_POOL = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "aetheria-seed-3d-mesher");
        t.setDaemon(true);
        return t;
    });

    private static DynamicTexture miniDyn = null, worldDyn = null;
    private static String activeCacheKey = "";
    private static long lastTickScanMs = 0L, lastMiniUploadMs = 0L, lastWorldUploadMs = 0L, lastStructUpdateMs = 0L;
    private static double lastMiniX = 1e9, lastMiniZ = 1e9, lastMiniZoom = -1.0;
    private static float lastMiniYaw = 999F;
    private static boolean lastMiniCircle = true;
    private static double lastWmCx = 1e9, lastWmCz = 1e9, lastWmBpp = -1.0;
    private static boolean lastWmGrid = false, lastWmSlime = false;
    private static volatile boolean miniTerrainDirty = true, worldTerrainDirty = true;

    private static volatile long currentTaskVersion = 0L;
    private static volatile long viewRenderSeq = 0L;
    private static volatile long dioramaEpoch = 0L;
    private static double queuedViewCx = 1e9, queuedViewCz = 1e9, queuedViewBpp = -1.0;
    private static String queuedViewKey = "";
    private static int cachedSeedChunkX = Integer.MIN_VALUE, cachedSeedChunkZ = Integer.MIN_VALUE;
    private static String cachedSeedStr = "__unset__";

    private static long samplerCacheSeed = 0L;
    private static String samplerCacheDim = "";
    private static SeedSampler samplerCache = null;
    private static HolderLookup.Provider vanillaLookupCache = null;

    // ThreadLocal SeedSampler so 3D worker threads evaluate finalDensity() with zero lock contention
    private static final ThreadLocal<SeedSampler> TL_SAMPLER = new ThreadLocal<SeedSampler>();
    private static final ThreadLocal<Long> TL_SEED = new ThreadLocal<Long>();
    private static final ThreadLocal<String> TL_DIM = new ThreadLocal<String>();

    private MapEngine() {}

    private static long chunkKey(int cx, int cz) {
        return (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
    }

    private static synchronized void ensureContext(Minecraft mc) {
        if (mc == null || mc.level == null) return;
        String dim = mc.level.dimension().identifier().toString();
        String wKey = McBridge.data(mc).worldKey();
        String fullKey = wKey + "|" + dim;
        if (!fullKey.equals(activeCacheKey)) {
            activeCacheKey = fullKey;
            CHUNK_PIXELS.clear();
            CHUNK_HEIGHTS.clear();
            CHUNK_3D_CACHE.clear();
            PENDING_3D_SEED.clear();
            SEED_BIOME_CHUNKS.clear();
            SCANNED_STRUCT_CHUNKS.clear();
            dioramaEpoch++;
            svReady = false;
            queuedViewKey = "";
            cachedSeedChunkX = Integer.MIN_VALUE;
            cachedSeedChunkZ = Integer.MIN_VALUE;
            cachedSeedStr = "__unset__";
            ClientState.markSeedDirty();
            lastMiniX = 1e9;
            lastWmCx = 1e9;
            miniTerrainDirty = true;
            worldTerrainDirty = true;
            DioramaEngine.markDirty();
        }
    }

    private static void ensureMiniTex(Minecraft mc) {
        if (miniDyn != null || mc == null) return;
        NativeImage ni = new NativeImage(NativeImage.Format.RGBA, MINI_SZ, MINI_SZ, true);
        miniDyn = new DynamicTexture(() -> "aetheria_minimap_terrain_hq", ni);
        mc.getTextureManager().register(MINI_TEX, miniDyn);
    }

    private static void ensureWorldTex(Minecraft mc) {
        if (worldDyn != null || mc == null) return;
        NativeImage ni = new NativeImage(NativeImage.Format.RGBA, WORLD_W, WORLD_H, true);
        worldDyn = new DynamicTexture(() -> "aetheria_worldmap_terrain_hq", ni);
        AetheriaCleanFont.enableLinearFilter(worldDyn);
        mc.getTextureManager().register(WORLD_TEX, worldDyn);
    }

    public static void tick(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return;
        ensureContext(mc);

        if (ClientState.consumeMapCacheDirty()) {
            CHUNK_PIXELS.clear();
            CHUNK_HEIGHTS.clear();
            CHUNK_3D_CACHE.clear();
            PENDING_3D_SEED.clear();
            SEED_BIOME_CHUNKS.clear();
            SCANNED_STRUCT_CHUNKS.clear();
            dioramaEpoch++;
            svReady = false;
            queuedViewKey = "";
            lastMiniX = 1e9;
            lastWmCx = 1e9;
            miniTerrainDirty = true;
            worldTerrainDirty = true;
            DioramaEngine.markDirty();
        }

        int pcx = mc.player.blockPosition().getX() >> 4;
        int pcz = mc.player.blockPosition().getZ() >> 4;
        int py = mc.player.blockPosition().getY();
        String dim = mc.level.dimension().identifier().toString();
        String wKey = McBridge.data(mc).worldKey();
        boolean isNether = "minecraft:the_nether".equals(dim);

        long now = System.currentTimeMillis();
        boolean dirty = ClientState.consumeSeedDirty();

        if (dirty || now - lastStructUpdateMs > 2500L) {
            lastStructUpdateMs = now;
            if (dirty) {
                SEED_BIOME_CHUNKS.clear();
                clearSeed3dEntries();
                dioramaEpoch++;
                svReady = false;
                queuedViewKey = "";
                DioramaEngine.markDirty();
            }
            queueSeedStructureWorker(mc, pcx, pcz, dim, wKey, dirty, 112);

            List<ClientState.StructurePin> vis = ClientState.getVisibleStructures(dim, wKey);
            double px = mc.player.getX(), pz = mc.player.getZ();
            for (int i = 0; i < vis.size(); i++) {
                ClientState.StructurePin sp = vis.get(i);
                if (Math.abs(sp.x - px) <= 36.0 && Math.abs(sp.z - pz) <= 36.0 && Math.hypot(sp.x - px, sp.z - pz) <= 36.0) {
                    ClientConfig.get().markStructureVisited(ClientState.structureKey(sp, wKey));
                }
            }
        }

        if (now - lastTickScanMs < 75L) return;
        lastTickScanMs = now;

        int sampled = 0;
        for (int r = 0; r <= 14 && sampled < 24; r++) {
            for (int dx = -r; dx <= r && sampled < 24; dx++) {
                for (int dz = -r; dz <= r && sampled < 24; dz++) {
                    if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                    int cx = pcx + dx, cz = pcz + dz;
                    long ck = chunkKey(cx, cz);
                    LevelChunk chunk = mc.level.getChunkSource().getChunkNow(cx, cz);
                    if (chunk == null) continue;
                    DioramaEngine.Chunk3D cur3d = CHUNK_3D_CACHE.get(ck);
                    if (!CHUNK_PIXELS.containsKey(ck) || cur3d == null || !cur3d.fromLoaded) {
                        sampleChunk(mc, chunk, cx, cz, isNether, py);
                        sampled++;
                    }
                    if (!SCANNED_STRUCT_CHUNKS.contains(Long.valueOf(ck))) {
                        SCANNED_STRUCT_CHUNKS.add(Long.valueOf(ck));
                        scanChunkStructures(chunk, dim, wKey);
                    }
                }
            }
        }
    }

    private static void clearSeed3dEntries() {
        Iterator<Map.Entry<Long, DioramaEngine.Chunk3D>> it = CHUNK_3D_CACHE.entrySet().iterator();
        while (it.hasNext()) {
            if (!it.next().getValue().fromLoaded) it.remove();
        }
        PENDING_3D_SEED.clear();
    }

    private static void scanLoadedAround(Minecraft mc, int centerCx, int centerCz) {
        if (mc == null || mc.level == null || mc.player == null) return;
        String dim = mc.level.dimension().identifier().toString();
        boolean isNether = "minecraft:the_nether".equals(dim);
        int py = mc.player.blockPosition().getY();
        int sampled = 0;
        for (int r = 0; r <= 8 && sampled < 16; r++) {
            for (int dx = -r; dx <= r && sampled < 16; dx++) {
                for (int dz = -r; dz <= r && sampled < 16; dz++) {
                    int cx = centerCx + dx, cz = centerCz + dz;
                    long ck = chunkKey(cx, cz);
                    DioramaEngine.Chunk3D cur3d = CHUNK_3D_CACHE.get(ck);
                    if (CHUNK_PIXELS.containsKey(ck) && cur3d != null && cur3d.fromLoaded) continue;
                    LevelChunk chunk = mc.level.getChunkSource().getChunkNow(cx, cz);
                    if (chunk == null) continue;
                    sampleChunk(mc, chunk, cx, cz, isNether, py);
                    sampled++;
                }
            }
        }
    }

    private static void sampleChunk(Minecraft mc, LevelChunk chunk, int cx, int cz, boolean isNether, int playerY) {
        int[] cols = new int[256];
        int[] hgts = new int[256];
        DioramaEngine.Chunk3D c3d = new DioramaEngine.Chunk3D(true);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minY = mc.level.getMinY();
        int maxY = minY + mc.level.getHeight() - 1;
        String dim = mc.level.dimension().identifier().toString();

        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int wx = (cx << 4) + lx, wz = (cz << 4) + lz;
                int y;
                if (isNether) {
                    y = findNetherSurface(chunk, pos, wx, wz, playerY);
                } else {
                    int hWs = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz);
                    int hMb = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, lx, lz);
                    y = Math.max(hWs, hMb);
                    y = (y <= minY + 1) ? Math.min(maxY, Math.max(128, playerY + 64)) : Math.min(maxY, y);
                }
                int idx = (lz << 4) | lx;
                pos.set(wx, Math.max(minY, Math.min(maxY, y)), wz);
                String bPath = mc.level.getBiome(pos).unwrapKey().map(k -> k.identifier().getPath()).orElse("plains");
                c3d.biomeTint[idx] = biomeFoliageTint(bPath, dim);

                int rgb = 0x1E222A;
                boolean isWater = false;
                int waterDepth = 0;
                int floorLimit = (y <= minY + 1) ? minY : Math.max(minY, y - 56);
                int topSolidY = Short.MIN_VALUE;
                byte topMat = DioramaEngine.MAT_AIR;
                int underSolidY = Short.MIN_VALUE;
                byte underMat = DioramaEngine.MAT_AIR;
                int waterSurfY = Short.MIN_VALUE;
                byte maxLight = 0;

                for (int yy = y; yy >= floorLimit; yy--) {
                    pos.set(wx, yy, wz);
                    BlockState st = chunk.getBlockState(pos);
                    if (st.isAir()) continue;
                    String path = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
                    if (isTinyPlant(path)) continue;

                    if (!st.getFluidState().isEmpty() && st.getFluidState().is(FluidTags.WATER)) {
                        if (waterSurfY == Short.MIN_VALUE) {
                            waterSurfY = yy;
                            isWater = true;
                            MapColor mcCol = st.getMapColor(mc.level, pos);
                            if (mcCol != null && mcCol.col != 0) rgb = mcCol.col;
                            else rgb = 0x3F76E4;
                        }
                        waterDepth++;
                        continue;
                    }

                    byte mat = DioramaEngine.classifyBlockPath(path, yy);
                    if (mat == DioramaEngine.MAT_AIR) continue;

                    if (topSolidY == Short.MIN_VALUE) {
                        topSolidY = yy;
                        topMat = mat;
                        if (mat == DioramaEngine.MAT_LAVA) maxLight = 15;
                        else {
                            try {
                                pos.set(wx, Math.min(maxY, yy + 1), wz);
                                maxLight = (byte) Math.max(0, Math.min(15, mc.level.getBrightness(LightLayer.BLOCK, pos)));
                            } catch (Throwable ignored) {}
                        }
                        if (!isWater) {
                            MapColor mcCol = st.getMapColor(mc.level, pos.set(wx, yy, wz));
                            if (mcCol != null && mcCol.col != 0) rgb = mcCol.col;
                        }
                        if (DioramaEngine.isFoliageOrCanopy(mat)) {
                            // Keep scanning below canopy for ground surface!
                            yy -= 2;
                            continue;
                        }
                        break;
                    } else if (underSolidY == Short.MIN_VALUE) {
                        if (DioramaEngine.isFoliageOrCanopy(mat)) continue;
                        underSolidY = yy;
                        underMat = mat;
                        break;
                    }
                }

                if (topSolidY == Short.MIN_VALUE && waterSurfY != Short.MIN_VALUE) {
                    topSolidY = waterSurfY - Math.max(1, waterDepth);
                    topMat = DioramaEngine.MAT_SAND;
                }

                if (isWater) {
                    int base = rgb;
                    int r = (base >> 16) & 0xFF, g = (base >> 8) & 0xFF, b = base & 0xFF;
                    float factor = Math.max(0.45F, 1.05F - waterDepth * 0.055F);
                    rgb = (Math.min(255, Math.round(r * factor)) << 16)
                        | (Math.min(255, Math.round(g * factor)) << 8)
                        | Math.min(255, Math.round(b * Math.min(1.1F, factor + 0.14F)));
                }

                cols[idx] = 0xFF000000 | (rgb & 0x00FFFFFF);
                hgts[idx] = topSolidY > Short.MIN_VALUE ? topSolidY : y;
                c3d.topY[idx] = (short) (topSolidY > Short.MIN_VALUE ? topSolidY : y);
                c3d.topMat[idx] = topMat;
                c3d.underY[idx] = (short) underSolidY;
                c3d.underMat[idx] = underMat;
                c3d.waterY[idx] = (short) waterSurfY;
                c3d.waterDepth[idx] = (byte) Math.min(127, waterDepth);
                c3d.blockLight[idx] = maxLight;
            }
        }
        long ck = chunkKey(cx, cz);
        CHUNK_PIXELS.put(ck, cols);
        CHUNK_HEIGHTS.put(ck, hgts);
        CHUNK_3D_CACHE.put(ck, c3d);
        miniTerrainDirty = true;
        worldTerrainDirty = true;
        DioramaEngine.markDirty();
        if (CHUNK_PIXELS.size() > 8000) {
            Iterator<Long> it = CHUNK_PIXELS.keySet().iterator();
            for (int k = 0; k < 600 && it.hasNext(); k++) {
                Long rm = it.next();
                it.remove();
                CHUNK_HEIGHTS.remove(rm);
            }
        }
        if (CHUNK_3D_CACHE.size() > 5000) {
            Iterator<Long> it = CHUNK_3D_CACHE.keySet().iterator();
            for (int k = 0; k < 400 && it.hasNext(); k++) {
                it.next();
                it.remove();
            }
        }
    }

    private static boolean isTinyPlant(String p) {
        return "short_grass".equals(p) || "tall_grass".equals(p) || "fern".equals(p) || "large_fern".equals(p)
            || "dead_bush".equals(p) || "dandelion".equals(p) || "poppy".equals(p) || "bush".equals(p)
            || "wildflowers".equals(p) || "leaf_litter".equals(p) || "vine".equals(p);
    }

    private static int findNetherSurface(LevelChunk chunk, BlockPos.MutableBlockPos pos, int wx, int wz, int playerY) {
        int startY = Math.min(122, Math.max(48, playerY + 18));
        boolean sawAir = false;
        for (int y = startY; y >= 16; y--) {
            pos.set(wx, y, wz);
            BlockState st = chunk.getBlockState(pos);
            if (st.isAir()) { sawAir = true; continue; }
            if (sawAir) return y;
        }
        return 64;
    }

    public static DioramaEngine.Chunk3D getChunk3D(Minecraft mc, int cx, int cz) {
        long ck = chunkKey(cx, cz);
        DioramaEngine.Chunk3D cached = CHUNK_3D_CACHE.get(ck);
        if (cached != null) return cached;

        if (mc != null && mc.level != null) {
            LevelChunk lc = mc.level.getChunkSource().getChunkNow(cx, cz);
            if (lc != null) {
                String dim = mc.level.dimension().identifier().toString();
                sampleChunk(mc, lc, cx, cz, "minecraft:the_nether".equals(dim), mc.player != null ? mc.player.blockPosition().getY() : 64);
                return CHUNK_3D_CACHE.get(ck);
            }
            if (ClientState.hasActiveSeed()) {
                queueSeedChunk3D(mc, cx, cz);
            }
        }
        return null;
    }

    public static void prefetchDioramaArea(Minecraft mc, int centerCx, int centerCz, int rad) {
        if (mc == null || mc.level == null) return;
        boolean hasSeed = ClientState.hasActiveSeed();
        String dim = mc.level.dimension().identifier().toString();
        boolean isNether = "minecraft:the_nether".equals(dim);
        int py = mc.player != null ? mc.player.blockPosition().getY() : 64;
        for (int r = 0; r <= rad; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                    int cx = centerCx + dx, cz = centerCz + dz;
                    long ck = chunkKey(cx, cz);
                    DioramaEngine.Chunk3D cur = CHUNK_3D_CACHE.get(ck);
                    if (cur != null && cur.fromLoaded) continue;
                    LevelChunk lc = mc.level.getChunkSource().getChunkNow(cx, cz);
                    if (lc != null) {
                        sampleChunk(mc, lc, cx, cz, isNether, py);
                    } else if (cur == null && hasSeed) {
                        queueSeedChunk3D(mc, cx, cz);
                    }
                }
            }
        }
    }

    public static int getTopYFast(Minecraft mc, int wx, int wz) {
        DioramaEngine.Chunk3D ch = CHUNK_3D_CACHE.get(chunkKey(wx >> 4, wz >> 4));
        if (ch == null) return Integer.MIN_VALUE;
        int idx = ((wz & 15) << 4) | (wx & 15);
        int wy = ch.waterY[idx], ty = ch.topY[idx];
        return Math.max(wy, ty);
    }

    public static int getSurfaceYAt(Minecraft mc, int wx, int wz, int fallbackY) {
        DioramaEngine.Chunk3D ch = getChunk3D(mc, wx >> 4, wz >> 4);
        if (ch == null) return fallbackY;
        int idx = ((wz & 15) << 4) | (wx & 15);
        int wy = ch.waterY[idx], ty = ch.topY[idx];
        int best = Math.max(wy, ty);
        return best > Short.MIN_VALUE ? best : fallbackY;
    }

    private static void queueSeedChunk3D(Minecraft mc, int cx, int cz) {
        if (!ClientState.hasActiveSeed() || mc == null || mc.level == null) return;
        long ck = chunkKey(cx, cz);
        if (CHUNK_3D_CACHE.containsKey(ck) || !PENDING_3D_SEED.add(Long.valueOf(ck))) return;

        final long seed = ClientState.getActiveSeed();
        final String dim = mc.level.dimension().identifier().toString();
        final long epoch = dioramaEpoch;
        final HolderLookup.Provider reg = resolveRegistryProvider(mc);

        SEED_3D_POOL.submit(() -> {
            try {
                if (epoch != dioramaEpoch) return;
                SeedSampler sampler = getThreadLocalSampler(reg, seed, dim);
                if (sampler == null) return;
                DioramaEngine.Chunk3D c3d = generateSeedChunk3D(sampler, cx, cz, dim, seed);
                if (epoch == dioramaEpoch && c3d != null) {
                    CHUNK_3D_CACHE.putIfAbsent(ck, c3d);
                    DioramaEngine.markDirty();
                }
            } catch (Throwable ignored) {
            } finally {
                PENDING_3D_SEED.remove(Long.valueOf(ck));
            }
        });
    }

    private static SeedSampler getThreadLocalSampler(HolderLookup.Provider reg, long seed, String dim) {
        Long ts = TL_SEED.get();
        String td = TL_DIM.get();
        SeedSampler cur = TL_SAMPLER.get();
        if (cur != null && ts != null && ts.longValue() == seed && dim.equals(td)) return cur;
        SeedSampler built = buildBiomeSamplerUncached(reg, seed, dim);
        if (built != null) {
            TL_SEED.set(Long.valueOf(seed));
            TL_DIM.set(dim);
            TL_SAMPLER.set(built);
        }
        return built;
    }

    private static DioramaEngine.Chunk3D generateSeedChunk3D(SeedSampler sampler, int cx, int cz, String dim, long seed) {
        DioramaEngine.Chunk3D c3d = new DioramaEngine.Chunk3D(false);
        int baseX = cx << 4, baseZ = cz << 4;

        // 5x5 corner grid (every 4 blocks in XZ) -> trilinearly interpolated every 8 blocks in Y!
        boolean isNether = "minecraft:the_nether".equals(dim);
        boolean isEnd = "minecraft:the_end".equals(dim);
        int yStart = isNether ? 112 : (isEnd ? 96 : 224);
        int yEnd = isNether ? 8 : (isEnd ? 16 : -16);
        int yStep = 8;
        int yLevels = ((yStart - yEnd) / yStep) + 1;

        double[][][] dens = new double[5][5][yLevels];
        String[][] biomes = new String[5][5];

        for (int gx = 0; gx <= 4; gx++) {
            int wx = baseX + gx * 4;
            for (int gz = 0; gz <= 4; gz++) {
                int wz = baseZ + gz * 4;
                biomes[gx][gz] = sampler.getBiomeAt(wx, isNether ? 64 : 72, wz);
                for (int yi = 0; yi < yLevels; yi++) {
                    int wy = yStart - yi * yStep;
                    if (isNether) {
                        // Slice roof open above y=96 so Nether diorama shows caverns & lava lakes clearly!
                        dens[gx][gz][yi] = sampler.sampleDensity(wx, wy, wz);
                    } else {
                        dens[gx][gz][yi] = sampler.sampleDensity(wx, wy, wz);
                    }
                }
            }
        }

        int seaLevel = isNether ? 31 : (isEnd ? -999 : 63);
        for (int lz = 0; lz < 16; lz++) {
            int gz = lz >> 2;
            double fz = (lz & 3) * 0.25;
            for (int lx = 0; lx < 16; lx++) {
                int gx = lx >> 2;
                double fx = (lx & 3) * 0.25;
                int idx = (lz << 4) | lx;
                String bName = biomes[(lx + 2) >> 2][(lz + 2) >> 2];
                if (bName == null || bName.isEmpty()) bName = "plains";
                c3d.biomeTint[idx] = biomeFoliageTint(bName, dim);

                int solidY = Short.MIN_VALUE;
                int underY = Short.MIN_VALUE;
                boolean insideSolid = false;

                int minCellIdx = isNether ? 2 : 0; // Slice Nether ceiling open above Y=96
                for (int yi = minCellIdx; yi < yLevels - 1; yi++) {
                    double d000 = dens[gx][gz][yi],     d100 = dens[gx + 1][gz][yi];
                    double d010 = dens[gx][gz + 1][yi], d110 = dens[gx + 1][gz + 1][yi];
                    double d001 = dens[gx][gz][yi + 1], d101 = dens[gx + 1][gz][yi + 1];
                    double d011 = dens[gx][gz + 1][yi + 1], d111 = dens[gx + 1][gz + 1][yi + 1];

                    // Quick reject cell if all 8 corners share sign and already have surface
                    if (solidY != Short.MIN_VALUE && underY != Short.MIN_VALUE) break;
                    if (!insideSolid && d000 <= 0 && d100 <= 0 && d010 <= 0 && d110 <= 0 && d001 <= 0 && d101 <= 0 && d011 <= 0 && d111 <= 0) {
                        continue;
                    }

                    double t0 = lerpD(d000, d100, fx), t1 = lerpD(d010, d110, fx);
                    double topD = lerpD(t0, t1, fz);
                    double b0 = lerpD(d001, d101, fx), b1 = lerpD(d011, d111, fx);
                    double botD = lerpD(b0, b1, fz);

                    int cellTopY = yStart - yi * yStep;
                    for (int sub = 0; sub < yStep; sub++) {
                        double d = lerpD(topD, botD, sub / (double) yStep);
                        int curY = cellTopY - sub;
                        if (d > 0.0) {
                            if (solidY == Short.MIN_VALUE) {
                                solidY = curY;
                                insideSolid = true;
                            } else if (!insideSolid && underY == Short.MIN_VALUE) {
                                underY = curY;
                                insideSolid = true;
                                break;
                            }
                        } else {
                            insideSolid = false;
                        }
                    }
                }

                if (solidY == Short.MIN_VALUE) {
                    if (isEnd) {
                        c3d.topY[idx] = Short.MIN_VALUE;
                        c3d.topMat[idx] = DioramaEngine.MAT_AIR;
                        continue;
                    }
                    solidY = isNether ? 24 : 50;
                }

                // Surface material by biome & elevation
                byte mat = pickSeedSurfaceMat(bName, dim, solidY, seaLevel);
                c3d.topY[idx] = (short) solidY;
                c3d.topMat[idx] = mat;

                if (underY > Short.MIN_VALUE) {
                    c3d.underY[idx] = (short) underY;
                    c3d.underMat[idx] = isNether ? DioramaEngine.MAT_NETHERRACK : (isEnd ? DioramaEngine.MAT_END_STONE : DioramaEngine.MAT_STONE);
                }

                if (!isEnd && solidY < seaLevel) {
                    c3d.waterY[idx] = (short) seaLevel;
                    c3d.waterDepth[idx] = (byte) Math.min(60, seaLevel - solidY);
                    if (isNether) {
                        // In Nether below seaLevel = glowing Lava lake!
                        c3d.topY[idx] = (short) seaLevel;
                        c3d.topMat[idx] = DioramaEngine.MAT_LAVA;
                        c3d.waterY[idx] = Short.MIN_VALUE;
                        c3d.blockLight[idx] = 15;
                    } else if (bName.contains("frozen") || bName.contains("ice")) {
                        c3d.topY[idx] = (short) seaLevel;
                        c3d.topMat[idx] = DioramaEngine.MAT_ICE;
                        c3d.waterY[idx] = Short.MIN_VALUE;
                    }
                }
            }
        }

        // Convert steep cliffs to stone/terracotta & scatter deterministic 3D trees on forested biomes
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int idx = (lz << 4) | lx;
                int y0 = c3d.topY[idx];
                if (y0 <= Short.MIN_VALUE) continue;
                int yn = (lz > 0) ? c3d.topY[((lz - 1) << 4) | lx] : y0;
                int xw = (lx > 0) ? c3d.topY[(lz << 4) | (lx - 1)] : y0;
                if ((Math.abs(y0 - yn) >= 2 || Math.abs(y0 - xw) >= 2) && c3d.topMat[idx] == DioramaEngine.MAT_GRASS) {
                    c3d.topMat[idx] = y0 < 4 ? DioramaEngine.MAT_DEEPSLATE : DioramaEngine.MAT_STONE;
                }
            }
        }

        if ("minecraft:overworld".equals(dim)) {
            placeSeedTrees(c3d, baseX, baseZ, biomes, seed);
        }
        return c3d;
    }

    private static byte pickSeedSurfaceMat(String b, String dim, int y, int sea) {
        if ("minecraft:the_nether".equals(dim)) {
            if (y <= 31) return DioramaEngine.MAT_LAVA;
            if ("crimson_forest".equals(b)) return DioramaEngine.MAT_CRIMSON_NYLIUM;
            if ("warped_forest".equals(b)) return DioramaEngine.MAT_WARPED_NYLIUM;
            if ("soul_sand_valley".equals(b)) return DioramaEngine.MAT_SOUL_SAND;
            if ("basalt_deltas".equals(b)) return DioramaEngine.MAT_BASALT;
            return DioramaEngine.MAT_NETHERRACK;
        }
        if ("minecraft:the_end".equals(dim)) return DioramaEngine.MAT_END_STONE;

        if (y < sea - 2) return (y < 42) ? DioramaEngine.MAT_GRAVEL : DioramaEngine.MAT_SAND;
        if (y <= sea + 1 && !b.contains("swamp") && !b.contains("mangrove")) {
            if (b.contains("stony")) return DioramaEngine.MAT_STONE;
            return DioramaEngine.MAT_SAND;
        }
        if (b.contains("badlands")) {
            if (y < 72) return DioramaEngine.MAT_RED_SAND;
            int band = Math.floorMod(y, 6);
            if (band == 0) return DioramaEngine.MAT_RED_TERRACOTTA;
            if (band == 2) return DioramaEngine.MAT_ORANGE_TERRACOTTA;
            if (band == 4) return DioramaEngine.MAT_YELLOW_TERRACOTTA;
            return DioramaEngine.MAT_TERRACOTTA;
        }
        if (b.contains("desert")) return DioramaEngine.MAT_SAND;
        if (b.contains("snow") || b.contains("frozen") || b.contains("ice") || b.contains("jagged_peaks") || y > 142) return DioramaEngine.MAT_SNOW;
        if (b.contains("stony") || y > 124) return DioramaEngine.MAT_STONE;
        if (b.contains("old_growth") && b.contains("taiga")) return DioramaEngine.MAT_PODZOL;
        if (b.contains("lush")) return DioramaEngine.MAT_MOSS;
        return DioramaEngine.MAT_GRASS;
    }

    private static void placeSeedTrees(DioramaEngine.Chunk3D c3d, int baseX, int baseZ, String[][] biomes, long seed) {
        // Check a 4x4 grid of potential tree spots inside the 16x16 chunk
        for (int tz = 2; tz <= 13; tz += 3) {
            for (int tx = 2; tx <= 13; tx += 3) {
                int wx = baseX + tx, wz = baseZ + tz;
                String b = biomes[(tx + 2) >> 2][(tz + 2) >> 2];
                if (b == null) continue;
                double density = 0.0;
                byte leafMat = DioramaEngine.MAT_OAK_LEAVES;
                byte logMat = DioramaEngine.MAT_OAK_LOG;
                int treeH = 5;
                if (b.contains("dark_forest")) { density = 0.72; leafMat = DioramaEngine.MAT_DARK_OAK_LEAVES; treeH = 6; }
                else if (b.contains("jungle") || b.contains("bamboo")) { density = 0.65; leafMat = DioramaEngine.MAT_JUNGLE_LEAVES; treeH = 7; }
                else if (b.contains("cherry")) { density = 0.35; leafMat = DioramaEngine.MAT_CHERRY_LEAVES; treeH = 5; }
                else if (b.contains("birch")) { density = 0.42; leafMat = DioramaEngine.MAT_BIRCH_LEAVES; logMat = DioramaEngine.MAT_BIRCH_LOG; treeH = 5; }
                else if (b.contains("taiga") || b.contains("grove")) { density = 0.45; leafMat = DioramaEngine.MAT_SPRUCE_LEAVES; logMat = DioramaEngine.MAT_SPRUCE_LOG; treeH = 6; }
                else if (b.contains("forest")) { density = 0.44; treeH = 5; }
                else if (b.contains("savanna")) { density = 0.14; leafMat = DioramaEngine.MAT_ACACIA_LEAVES; treeH = 5; }
                else if (b.contains("swamp") || b.contains("mangrove")) { density = 0.25; treeH = 5; }
                else if (b.contains("plains") || b.contains("meadow")) { density = 0.03; treeH = 5; }
                if (density <= 0.0) continue;

                double r = hash2(wx * 31 + (int) seed, wz * 17 - (int) (seed >>> 16));
                if (r > density) continue;

                int cIdx = (tz << 4) | tx;
                int gy = c3d.topY[cIdx];
                if (gy <= 64 || c3d.waterY[cIdx] > Short.MIN_VALUE || c3d.topMat[cIdx] != DioramaEngine.MAT_GRASS) continue;

                // Place ground under tree + canopy layer above!
                for (int dz = -2; dz <= 2; dz++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        if (Math.abs(dx) == 2 && Math.abs(dz) == 2) continue;
                        int lx = tx + dx, lz = tz + dz;
                        if (lx < 0 || lx >= 16 || lz < 0 || lz >= 16) continue;
                        int i2 = (lz << 4) | lx;
                        if (c3d.waterY[i2] > Short.MIN_VALUE) continue;
                        int baseG = c3d.topY[i2];
                        if (baseG <= Short.MIN_VALUE) continue;
                        if (c3d.underY[i2] == Short.MIN_VALUE) {
                            c3d.underY[i2] = (short) baseG;
                            c3d.underMat[i2] = c3d.topMat[i2];
                        }
                        int crownY = gy + treeH - (Math.abs(dx) + Math.abs(dz) >= 3 ? 1 : 0);
                        if (dx == 0 && dz == 0) crownY = gy + treeH + 1;
                        if (crownY > c3d.topY[i2]) {
                            c3d.topY[i2] = (short) crownY;
                            c3d.topMat[i2] = (dx == 0 && dz == 0 && r < density * 0.2) ? logMat : leafMat;
                        }
                    }
                }
            }
        }
    }

    private static int biomeFoliageTint(String b, String dim) {
        if ("minecraft:the_nether".equals(dim)) return 0xFF9C3A30;
        if ("minecraft:the_end".equals(dim)) return 0xFFD9DE9E;
        if (b == null) return 0xFF79C05A;
        if (b.contains("jungle") || b.contains("bamboo")) return 0xFF59C93C;
        if (b.contains("swamp") || b.contains("mangrove")) return 0xFF6A7039;
        if (b.contains("savanna") || b.contains("desert") || b.contains("badlands")) return 0xFFBFB755;
        if (b.contains("taiga") || b.contains("snow") || b.contains("frozen") || b.contains("grove")) return 0xFF80B497;
        if (b.contains("dark_forest")) return 0xFF507A32;
        if (b.contains("meadow") || b.contains("cherry")) return 0xFF83BB6D;
        if (b.contains("birch")) return 0xFF88BB67;
        return 0xFF79C05A;
    }

    private static void scanChunkStructures(LevelChunk chunk, String dim, String wKey) {
        try {
            for (BlockEntity be : chunk.getBlockEntities().values()) {
                if (be == null) continue;
                String bn = be.getBlockState().getBlock().toString().toLowerCase();
                BlockPos bp = be.getBlockPos();
                if (bn.contains("trial_spawner")) ClientState.addScannedStructure("Trial Chamber", "trial_chamber", bp.getX(), bp.getZ(), dim, wKey);
                else if (bn.contains("spawner")) ClientState.addScannedStructure("minecraft:the_nether".equals(dim) ? "Nether Fortress" : "Dungeon / Spawner", "minecraft:the_nether".equals(dim) ? "fortress" : "stronghold", bp.getX(), bp.getZ(), dim, wKey);
                else if (bn.contains("sculk_shrieker")) ClientState.addScannedStructure("Ancient City", "ancient_city", bp.getX(), bp.getZ(), dim, wKey);
                else if (bn.contains("bell")) ClientState.addScannedStructure("Village", "village", bp.getX(), bp.getZ(), dim, wKey);
                else if (bn.contains("conduit")) ClientState.addScannedStructure("Ocean Monument", "monument", bp.getX(), bp.getZ(), dim, wKey);
            }
        } catch (Throwable ignored) {}
    }

    private static Long resolveSeed(Minecraft mc, String wKey) {
        String raw = ClientConfig.get().getWorldSeed(wKey);
        if (raw.toLowerCase().startsWith("seed:")) raw = raw.substring(5).trim();
        if (raw.startsWith("[") && raw.endsWith("]") && raw.length() > 2) raw = raw.substring(1, raw.length() - 1).trim();
        if (!raw.isEmpty()) {
            ClientState.setActiveSeedMode("Seed: " + raw);
            try { return Long.valueOf(Long.parseLong(raw)); }
            catch (NumberFormatException e) { return Long.valueOf((long) raw.hashCode()); }
        }
        if (mc.getSingleplayerServer() != null) {
            try {
                long s = mc.getSingleplayerServer().overworld().getSeed();
                ClientState.setActiveSeedMode("Auto Seed (SP)");
                return Long.valueOf(s);
            } catch (Throwable ignored) {}
        }
        ClientState.setActiveSeedMode("No Seed (Scanned)");
        return null;
    }

    private static synchronized HolderLookup.Provider getVanillaLookup() {
        if (vanillaLookupCache != null) return vanillaLookupCache;
        try {
            Class<?> vrCls = Class.forName("net.minecraft.data.registries.VanillaRegistries");
            Object res = vrCls.getMethod("createLookup").invoke(null);
            if (res instanceof HolderLookup.Provider p) {
                vanillaLookupCache = p;
                return p;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static final class SeedSampler {
        final BiomeSource source;
        final Climate.Sampler climate;
        final DensityFunction finalDensity;
        final String dim;
        SeedSampler(BiomeSource source, Climate.Sampler climate, DensityFunction finalDensity, String dim) {
            this.source = source;
            this.climate = climate;
            this.finalDensity = finalDensity;
            this.dim = dim;
        }
        String getBiomeAt(int wx, int wy, int wz) {
            try {
                Holder<Biome> b = source.getNoiseBiome(wx >> 2, wy >> 2, wz >> 2, climate);
                return b.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
            } catch (Throwable t) { return ""; }
        }
        double sampleDensity(int wx, int wy, int wz) {
            try {
                return finalDensity.compute(new DensityFunction.SinglePointContext(wx, wy, wz));
            } catch (Throwable t) { return -1.0; }
        }
        int sampleWorldColor(int wx, int wz) {
            try {
                int y = "minecraft:the_nether".equals(dim) ? 64 : 72;
                Holder<Biome> b = source.getNoiseBiome(wx >> 2, y >> 2, wz >> 2, climate);
                String name = b.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
                int base = biomeToMapColor(name, dim);
                Climate.TargetPoint tp = climate.sample(wx >> 2, y >> 2, wz >> 2);
                float cont = Climate.unquantizeCoord(tp.continentalness());
                float eros = Climate.unquantizeCoord(tp.erosion());
                float weird = Climate.unquantizeCoord(tp.weirdness());

                int r = (base >> 16) & 0xFF, g = (base >> 8) & 0xFF, bl = base & 0xFF;
                if ("minecraft:overworld".equals(dim)) {
                    if (name.contains("ocean")) {
                        int depthShift = Math.max(-18, Math.min(18, Math.round((cont + 0.45F) * 28.0F)));
                        r = clamp255(r + depthShift * 0.5);
                        g = clamp255(g + depthShift * 0.8);
                        bl = clamp255(bl + depthShift * 1.1);
                    } else if (name.contains("river")) {
                        int wShift = Math.round(weird * 10.0F);
                        r = clamp255(r + wShift); g = clamp255(g + wShift); bl = clamp255(bl + wShift + 8);
                    } else {
                        float hill = (cont * 0.55F - eros * 0.65F + Math.abs(weird) * 0.45F);
                        int shade = Math.max(-24, Math.min(28, Math.round(hill * 32.0F)));
                        r = clamp255(r + shade); g = clamp255(g + shade); bl = clamp255(bl + shade);
                    }
                } else {
                    int shade = Math.max(-20, Math.min(24, Math.round((cont + weird) * 20.0F)));
                    r = clamp255(r + shade); g = clamp255(g + shade); bl = clamp255(bl + shade);
                }
                return 0xFF000000 | (r << 16) | (g << 8) | bl;
            } catch (Throwable t) {
                return 0xFF0A0D14;
            }
        }
    }

    private static SeedSampler buildBiomeSamplerUncached(HolderLookup.Provider reg, long seed, String dim) {
        HolderLookup.Provider provider = reg;
        if (provider == null || provider.lookup(Registries.NOISE_SETTINGS).isEmpty() || provider.lookup(Registries.NOISE).isEmpty()) {
            HolderLookup.Provider fallback = getVanillaLookup();
            if (fallback != null) provider = fallback;
        }
        if (provider == null) return null;

        try {
            HolderGetter<NoiseGeneratorSettings> noiseSettingsGetter = provider.lookupOrThrow(Registries.NOISE_SETTINGS);
            HolderGetter<NormalNoise.NoiseParameters> noiseParams = provider.lookupOrThrow(Registries.NOISE);
            if ("minecraft:overworld".equals(dim)) {
                NoiseGeneratorSettings settings = noiseSettingsGetter.getOrThrow(NoiseGeneratorSettings.OVERWORLD).value();
                RandomState rs = RandomState.create(settings, noiseParams, seed);
                HolderGetter<MultiNoiseBiomeSourceParameterList> pList = provider.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
                MultiNoiseBiomeSource bs = MultiNoiseBiomeSource.createFromPreset(pList.getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
                return new SeedSampler(bs, rs.sampler(), rs.router().finalDensity(), dim);
            } else if ("minecraft:the_nether".equals(dim)) {
                NoiseGeneratorSettings settings = noiseSettingsGetter.getOrThrow(NoiseGeneratorSettings.NETHER).value();
                RandomState rs = RandomState.create(settings, noiseParams, seed);
                HolderGetter<MultiNoiseBiomeSourceParameterList> pList = provider.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
                MultiNoiseBiomeSource bs = MultiNoiseBiomeSource.createFromPreset(pList.getOrThrow(MultiNoiseBiomeSourceParameterLists.NETHER));
                return new SeedSampler(bs, rs.sampler(), rs.router().finalDensity(), dim);
            } else if ("minecraft:the_end".equals(dim)) {
                NoiseGeneratorSettings settings = noiseSettingsGetter.getOrThrow(NoiseGeneratorSettings.END).value();
                RandomState rs = RandomState.create(settings, noiseParams, seed);
                HolderGetter<Biome> biomeGetter = provider.lookupOrThrow(Registries.BIOME);
                return new SeedSampler(TheEndBiomeSource.create(biomeGetter), rs.sampler(), rs.router().finalDensity(), dim);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static synchronized SeedSampler getOrBuildBiomeSampler(HolderLookup.Provider reg, long seed, String dim) {
        if (samplerCache != null && samplerCacheSeed == seed && dim.equals(samplerCacheDim)) return samplerCache;
        SeedSampler built = buildBiomeSamplerUncached(reg, seed, dim);
        if (built != null) {
            samplerCacheSeed = seed;
            samplerCacheDim = dim;
            samplerCache = built;
        }
        return built;
    }

    private static HolderLookup.Provider resolveRegistryProvider(Minecraft mc) {
        HolderLookup.Provider reg = null;
        try {
            if (mc.getSingleplayerServer() != null) reg = mc.getSingleplayerServer().registryAccess();
        } catch (Throwable ignored) {}
        if (reg == null) reg = getVanillaLookup();
        if (reg == null && mc.level != null) reg = mc.level.registryAccess();
        return reg;
    }

    private static void queueSeedStructureWorker(Minecraft mc, int pcx, int pcz, String dim, String wKey, boolean force, int radiusChunks) {
        Long seedObj = resolveSeed(mc, wKey);
        if (seedObj == null) {
            ClientState.setActiveSeed(0L, false);
            ClientState.setSeedStructures(Collections.<ClientState.StructurePin>emptyList());
            cachedSeedStr = "";
            return;
        }
        long seed = seedObj.longValue();
        ClientState.setActiveSeed(seed, true);

        String seedTag = seed + "|" + dim + "|" + wKey + "|" + radiusChunks;
        if (!force && seedTag.equals(cachedSeedStr) && cachedSeedChunkX != Integer.MIN_VALUE
                && Math.abs((long) pcx - (long) cachedSeedChunkX) < 18L
                && Math.abs((long) pcz - (long) cachedSeedChunkZ) < 18L) {
            return;
        }
        cachedSeedStr = seedTag;
        cachedSeedChunkX = pcx;
        cachedSeedChunkZ = pcz;

        final long taskId = ++currentTaskVersion;
        final int targetPcx = pcx, targetPcz = pcz, targetRad = radiusChunks;
        final String targetDim = dim, targetWKey = wKey;
        final HolderLookup.Provider regAccess = resolveRegistryProvider(mc);
        final Minecraft mcInstance = mc;

        SEED_WORKER.submit(() -> {
            try {
                List<ClientState.StructurePin> results = calculateStructuresAsync(mcInstance, regAccess, seed, targetPcx, targetPcz, targetRad, targetDim, targetWKey, taskId);
                if (taskId == currentTaskVersion && results != null) ClientState.setSeedStructures(results);
                SeedSampler bs = samplerCache;
                if (bs != null && taskId == currentTaskVersion) {
                    int bRad = 18;
                    for (int dx = -bRad; dx <= bRad; dx++) {
                        if (taskId != currentTaskVersion) break;
                        for (int dz = -bRad; dz <= bRad; dz++) {
                            int cx = targetPcx + dx, cz = targetPcz + dz;
                            long ck = chunkKey(cx, cz);
                            if (!SEED_BIOME_CHUNKS.containsKey(ck)) {
                                SEED_BIOME_CHUNKS.put(ck, Integer.valueOf(bs.sampleWorldColor((cx << 4) + 8, (cz << 4) + 8)));
                            }
                        }
                    }
                    miniTerrainDirty = true;
                    if (SEED_BIOME_CHUNKS.size() > 14000) SEED_BIOME_CHUNKS.clear();
                }
            } catch (Throwable ignored) {}
        });
    }

    private static void queueSeedWorldViewport(Minecraft mc, double centerX, double centerZ, double blocksPerPx, int screenW, int screenH, String dim, long seed) {
        String key = seed + "|" + dim + "|" + screenW + "|" + screenH;
        if (key.equals(queuedViewKey)
                && Math.abs(centerX - queuedViewCx) <= blocksPerPx * 3.0
                && Math.abs(centerZ - queuedViewCz) <= blocksPerPx * 3.0
                && Math.abs(blocksPerPx - queuedViewBpp) <= Math.max(0.01, queuedViewBpp * 0.04)) {
            return;
        }
        queuedViewKey = key;
        queuedViewCx = centerX;
        queuedViewCz = centerZ;
        queuedViewBpp = blocksPerPx;

        final long seq = ++viewRenderSeq;
        final HolderLookup.Provider regAccess = resolveRegistryProvider(mc);
        final double scaleX = screenW / (double) WORLD_W;
        final double scaleY = screenH / (double) WORLD_H;

        SEED_VIEW_WORKER.submit(() -> {
            try {
                SeedSampler bs = getOrBuildBiomeSampler(regAccess, seed, dim);
                if (bs == null || seq != viewRenderSeq) return;

                double halfW = WORLD_W * 0.5, halfH = WORLD_H * 0.5;
                int[] tmp = new int[WORLD_W * WORLD_H];
                int[] passes = {4, 2, 1};
                for (int pass = 0; pass < passes.length; pass++) {
                    if (seq != viewRenderSeq) return;
                    int step = passes[pass];
                    for (int py = 0; py < WORLD_H; py += step) {
                        if (seq != viewRenderSeq) return;
                        int wz = (int) Math.floor(centerZ + (py + 0.5 - halfH) * scaleY * blocksPerPx);
                        for (int px = 0; px < WORLD_W; px += step) {
                            int wx = (int) Math.floor(centerX + (px + 0.5 - halfW) * scaleX * blocksPerPx);
                            int col = bs.sampleWorldColor(wx, wz);
                            int yEnd = Math.min(WORLD_H, py + step);
                            int xEnd = Math.min(WORLD_W, px + step);
                            for (int yy = py; yy < yEnd; yy++) {
                                int row = yy * WORLD_W;
                                for (int xx = px; xx < xEnd; xx++) tmp[row + xx] = col;
                            }
                        }
                    }
                    if (seq != viewRenderSeq) return;
                    synchronized (SEED_VIEW_PIXELS) {
                        System.arraycopy(tmp, 0, SEED_VIEW_PIXELS, 0, tmp.length);
                        svCenterX = centerX;
                        svCenterZ = centerZ;
                        svBlocksPerPx = blocksPerPx;
                        svDim = dim;
                        svSeed = seed;
                        svReady = true;
                    }
                    worldTerrainDirty = true;
                }
            } catch (Throwable ignored) {}
        });
    }

    private static List<ClientState.StructurePin> calculateStructuresAsync(Minecraft mc, HolderLookup.Provider regAccess, long seed, int pcx, int pcz, int radiusChunks, String dim, String wKey, long taskId) {
        List<ClientState.StructurePin> out = new ArrayList<ClientState.StructurePin>();
        SeedSampler sampler = getOrBuildBiomeSampler(regAccess, seed, dim);

        if ("minecraft:overworld".equals(dim)) {
            List<long[]> validVillageChunks = new ArrayList<long[]>();
            addVerifiedStructure(mc, out, sampler, seed, pcx, pcz, radiusChunks, 34, 8, 10387312, false, "Village", "village", dim, wKey, taskId, validVillageChunks, null, false);
            addVerifiedStructure(mc, out, sampler, seed, pcx, pcz, radiusChunks, 32, 5, 10387313, true, "Ocean Monument", "monument", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, seed, pcx, pcz, radiusChunks, 32, 8, 165745296, false, "Pillager Outpost", "outpost", dim, wKey, taskId, null, validVillageChunks, true);
            addVerifiedStructure(mc, out, sampler, seed, pcx, pcz, radiusChunks, 80, 20, 10387319, true, "Woodland Mansion", "mansion", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, seed, pcx, pcz, radiusChunks, 34, 12, 94251327, false, "Trial Chamber", "trial_chamber", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, seed, pcx, pcz, radiusChunks, 24, 8, 20083232, false, "Ancient City", "ancient_city", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, seed, pcx, pcz, radiusChunks, 40, 15, 34222645, false, "Ruined Portal", "portal", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, seed, pcx, pcz, radiusChunks, 32, 8, 14357617, false, "Desert Pyramid", "temple", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, seed, pcx, pcz, radiusChunks, 32, 8, 14357618, false, "Igloo", "temple", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, seed, pcx, pcz, radiusChunks, 32, 8, 14357619, false, "Jungle Temple", "temple", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, seed, pcx, pcz, radiusChunks, 32, 8, 14357620, false, "Swamp Hut", "temple", dim, wKey, taskId, null, null, false);
            addStrongholds(out, sampler, seed, pcx, pcz, radiusChunks, dim, wKey, taskId);
        } else if ("minecraft:the_nether".equals(dim)) {
            int spacing = 27, sep = 4, salt = 30084232;
            int minR = Math.floorDiv(pcx - radiusChunks, spacing), maxR = Math.floorDiv(pcx + radiusChunks, spacing);
            int minRZ = Math.floorDiv(pcz - radiusChunks, spacing), maxRZ = Math.floorDiv(pcz + radiusChunks, spacing);
            Random fSeed = new Random(seed);
            long mulA = fSeed.nextLong(), mulB = fSeed.nextLong();

            for (int rx = minR; rx <= maxR; rx++) {
                if (taskId != currentTaskVersion) return null;
                for (int rz = minRZ; rz <= maxRZ; rz++) {
                    Random rng = new Random((long) rx * 341873128712L + (long) rz * 132897987541L + seed + salt);
                    int cx = rx * spacing + rng.nextInt(spacing - sep);
                    int cz = rz * spacing + rng.nextInt(spacing - sep);
                    Random pickRng = new Random((long) cx * mulA ^ (long) cz * mulB ^ seed);
                    boolean bastion = pickRng.nextInt(5) >= 2;
                    int wx = (cx << 4) + 8, wz = (cz << 4) + 8;
                    if (bastion && sampler != null) {
                        String biome = sampler.getBiomeAt(wx, 64, wz);
                        if ("basalt_deltas".equals(biome) || biome.isEmpty()) continue;
                    }
                    out.add(new ClientState.StructurePin(bastion ? "Bastion Remnant" : "Nether Fortress", bastion ? "bastion" : "fortress", wx, wz, dim, wKey, true));
                }
            }
        } else if ("minecraft:the_end".equals(dim)) {
            int spacing = 20, sep = 11, salt = 10387313;
            int minR = Math.floorDiv(pcx - radiusChunks, spacing), maxR = Math.floorDiv(pcx + radiusChunks, spacing);
            int minRZ = Math.floorDiv(pcz - radiusChunks, spacing), maxRZ = Math.floorDiv(pcz + radiusChunks, spacing);
            int b = spacing - sep;
            for (int rx = minR; rx <= maxR; rx++) {
                if (taskId != currentTaskVersion) return null;
                for (int rz = minRZ; rz <= maxRZ; rz++) {
                    Random rng = new Random((long) rx * 341873128712L + (long) rz * 132897987541L + seed + salt);
                    int cx = rx * spacing + ((rng.nextInt(b) + rng.nextInt(b)) / 2);
                    int cz = rz * spacing + ((rng.nextInt(b) + rng.nextInt(b)) / 2);
                    int wx = (cx << 4) + 8, wz = (cz << 4) + 8;
                    if (Math.hypot(wx, wz) >= 1008.0) {
                        if (sampler != null) {
                            String biome = sampler.getBiomeAt(wx, 64, wz);
                            if (!"end_highlands".equals(biome) && !"end_midlands".equals(biome)) continue;
                        }
                        out.add(new ClientState.StructurePin("End City", "end_city", wx, wz, dim, wKey, true));
                    }
                }
            }
        }
        return out;
    }

    private static void addVerifiedStructure(Minecraft mc, List<ClientState.StructurePin> out, SeedSampler sampler,
                                             long seed, int pcx, int pcz, int radChunks, int spacing, int sep, int salt,
                                             boolean tri, String name, String type, String dim, String wKey, long taskId,
                                             List<long[]> recordChunks, List<long[]> excludeWithin10, boolean outpostLegacyFreq) {
        int minR = Math.floorDiv(pcx - radChunks, spacing), maxR = Math.floorDiv(pcx + radChunks, spacing);
        int minRZ = Math.floorDiv(pcz - radChunks, spacing), maxRZ = Math.floorDiv(pcz + radChunks, spacing);
        int b = spacing - sep;

        for (int rx = minR; rx <= maxR; rx++) {
            if (taskId != currentTaskVersion) return;
            for (int rz = minRZ; rz <= maxRZ; rz++) {
                Random rng = new Random((long) rx * 341873128712L + (long) rz * 132897987541L + seed + salt);
                int ox = tri ? ((rng.nextInt(b) + rng.nextInt(b)) / 2) : rng.nextInt(b);
                int oz = tri ? ((rng.nextInt(b) + rng.nextInt(b)) / 2) : rng.nextInt(b);
                int cx = rx * spacing + ox, cz = rz * spacing + oz;

                if (outpostLegacyFreq) {
                    Random fRng = new Random((((long) (cx >> 4)) ^ (((long) (cz >> 4)) << 4)) ^ seed);
                    fRng.nextInt();
                    if (fRng.nextInt(5) != 0) continue;
                }

                if (excludeWithin10 != null) {
                    boolean blocked = false;
                    for (int i = 0; i < excludeWithin10.size(); i++) {
                        long[] vc = excludeWithin10.get(i);
                        if (Math.abs(vc[0] - cx) <= 10L && Math.abs(vc[1] - cz) <= 10L) {
                            blocked = true;
                            break;
                        }
                    }
                    if (blocked) continue;
                }

                int wx = (cx << 4) + 8, wz = (cz << 4) + 8;
                int checkY = "ancient_city".equals(type) ? -51 : ("trial_chamber".equals(type) ? -30 : 72);
                String biome = sampleBiomeSafe(mc, sampler, cx, cz, wx, checkY, wz);
                if (!biome.isEmpty()) {
                    if (checkY > 0 && isUndergroundBiome(biome)) {
                        String upper = sampleBiomeSafe(mc, sampler, cx, cz, wx, 112, wz);
                        if (!upper.isEmpty()) biome = upper;
                    }
                    if (!isBiomeValidForStructure(type, salt, biome)) continue;
                    if ("monument".equals(type) && sampler != null && !hasOceanSurroundings(sampler, wx, wz)) continue;
                } else if (sampler != null) {
                    continue;
                }

                if (recordChunks != null) recordChunks.add(new long[]{cx, cz});
                out.add(new ClientState.StructurePin(name, type, wx, wz, dim, wKey, true));
            }
        }
    }

    private static String sampleBiomeSafe(Minecraft mc, SeedSampler sampler, int cx, int cz, int wx, int y, int wz) {
        if (sampler != null) return sampler.getBiomeAt(wx, y, wz);
        if (mc.level != null && mc.level.getChunkSource().getChunkNow(cx, cz) != null) {
            try {
                return mc.level.getBiome(new BlockPos(wx, y, wz)).unwrapKey().map(k -> k.identifier().getPath()).orElse("");
            } catch (Throwable ignored) {}
        }
        return "";
    }

    private static boolean isUndergroundBiome(String biome) {
        return "deep_dark".equals(biome) || "dripstone_caves".equals(biome) || "lush_caves".equals(biome);
    }

    private static boolean hasOceanSurroundings(SeedSampler sampler, int wx, int wz) {
        int[][] offsets = {{24, 0}, {-24, 0}, {0, 24}, {0, -24}, {18, 18}, {-18, 18}, {18, -18}, {-18, -18}};
        for (int i = 0; i < offsets.length; i++) {
            String b = sampler.getBiomeAt(wx + offsets[i][0], 64, wz + offsets[i][1]);
            if (!b.contains("ocean") && !b.contains("river")) return false;
        }
        return true;
    }

    private static boolean isBiomeValidForStructure(String type, int salt, String biome) {
        if ("monument".equals(type)) {
            return "deep_ocean".equals(biome) || "deep_cold_ocean".equals(biome)
                || "deep_lukewarm_ocean".equals(biome) || "deep_frozen_ocean".equals(biome);
        }
        if ("village".equals(type)) {
            return "plains".equals(biome) || "meadow".equals(biome) || "desert".equals(biome)
                || "savanna".equals(biome) || "taiga".equals(biome) || "snowy_plains".equals(biome);
        }
        if ("outpost".equals(type)) {
            return "desert".equals(biome) || "plains".equals(biome) || "savanna".equals(biome)
                || "snowy_plains".equals(biome) || "taiga".equals(biome) || "meadow".equals(biome)
                || "frozen_peaks".equals(biome) || "jagged_peaks".equals(biome) || "stony_peaks".equals(biome)
                || "snowy_slopes".equals(biome) || "grove".equals(biome) || "cherry_grove".equals(biome);
        }
        if ("mansion".equals(type)) return "dark_forest".equals(biome) || "pale_garden".equals(biome);
        if ("ancient_city".equals(type)) return "deep_dark".equals(biome);
        if ("trial_chamber".equals(type)) return !"deep_dark".equals(biome);
        if ("portal".equals(type)) return true;
        if (salt == 14357617) return "desert".equals(biome);
        if (salt == 14357618) return "snowy_plains".equals(biome) || "snowy_taiga".equals(biome) || "snowy_slopes".equals(biome);
        if (salt == 14357619) return "jungle".equals(biome) || "bamboo_jungle".equals(biome);
        if (salt == 14357620) return "swamp".equals(biome);
        return false;
    }

    private static void addStrongholds(List<ClientState.StructurePin> out, SeedSampler sampler, long seed, int pcx, int pcz, int radChunks, String dim, String wKey, long taskId) {
        Random rng = new Random(seed);
        double angle = rng.nextDouble() * Math.PI * 2.0;
        int ring = 0, inRing = 0, ringCount = 3;
        for (int i = 0; i < 128; i++) {
            if (taskId != currentTaskVersion) return;
            double dist = 128.0 + (192.0 * ring) + (rng.nextDouble() - 0.5) * 80.0;
            int cx = (int) Math.round(Math.cos(angle) * dist);
            int cz = (int) Math.round(Math.sin(angle) * dist);
            int wx = (cx << 4) + 8, wz = (cz << 4) + 8;

            if (Math.abs(cx - pcx) <= radChunks + 10 && Math.abs(cz - pcz) <= radChunks + 10) {
                if (sampler != null) {
                    int[] snapped = findStrongholdBiomeSpiral(sampler, wx, wz, new Random(seed + i * 97L));
                    if (snapped != null) { wx = snapped[0]; wz = snapped[1]; }
                }
                if (Math.abs((wx >> 4) - pcx) <= radChunks && Math.abs((wz >> 4) - pcz) <= radChunks) {
                    out.add(new ClientState.StructurePin("Stronghold", "stronghold", wx, wz, dim, wKey, true));
                }
            }
            angle += (Math.PI * 2.0) / Math.max(1, ringCount);
            inRing++;
            if (inRing == ringCount) {
                ring++;
                inRing = 0;
                ringCount += 2 * ringCount / (ring + 1);
                ringCount = Math.min(ringCount, 128 - (i + 1));
                angle += rng.nextDouble() * Math.PI * 2.0;
            }
        }
    }

    private static int[] findStrongholdBiomeSpiral(SeedSampler sampler, int cx, int cz, Random rng) {
        int bestX = cx, bestZ = cz, count = 0;
        boolean found = false;
        for (int r = 0; r <= 112; r += 16) {
            for (int dx = -r; dx <= r; dx += 16) {
                for (int dz = -r; dz <= r; dz += 16) {
                    if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                    int x = cx + dx, z = cz + dz;
                    String b = sampler.getBiomeAt(x, 64, z);
                    if (!b.isEmpty() && !b.contains("ocean") && !b.contains("river") && !"beach".equals(b) && !"snowy_beach".equals(b) && !"stony_shore".equals(b) && !"deep_dark".equals(b)) {
                        count++;
                        if (rng.nextInt(count) == 0) { bestX = x; bestZ = z; found = true; }
                    }
                }
            }
        }
        return found ? new int[]{bestX, bestZ} : null;
    }

    private static int biomeToMapColor(String b, String dim) {
        if ("minecraft:the_nether".equals(dim)) {
            if ("crimson_forest".equals(b)) return 0xFF6B1E25;
            if ("warped_forest".equals(b)) return 0xFF145954;
            if ("soul_sand_valley".equals(b)) return 0xFF334857;
            if ("basalt_deltas".equals(b)) return 0xFF3C404D;
            return 0xFF4D1E22;
        }
        if ("minecraft:the_end".equals(dim)) {
            if ("end_highlands".equals(b) || "end_midlands".equals(b)) return 0xFF5A5438;
            if ("end_barrens".equals(b) || "small_end_islands".equals(b)) return 0xFF3A362C;
            return 0xFF0A0912;
        }
        if (b == null || b.isEmpty()) return 0xFF0E131D;
        if (b.contains("deep_frozen_ocean")) return 0xFF152E52;
        if (b.contains("deep_cold_ocean")) return 0xFF122C59;
        if (b.contains("deep_lukewarm_ocean")) return 0xFF123B6B;
        if (b.contains("deep_") && b.contains("ocean")) return 0xFF112C5E;
        if (b.contains("frozen_ocean")) return 0xFF284F7D;
        if (b.contains("warm_ocean")) return 0xFF1D6B99;
        if (b.contains("lukewarm_ocean")) return 0xFF1B578C;
        if (b.contains("ocean")) return 0xFF1A467D;
        if (b.contains("frozen_river")) return 0xFF48749E;
        if (b.contains("river")) return 0xFF235C9E;
        if (b.contains("beach") || b.contains("desert")) return 0xFF9C8954;
        if (b.contains("badlands")) return 0xFF9E5A38;
        if (b.contains("snow") || b.contains("frozen") || b.contains("ice") || b.contains("jagged_peaks")) return 0xFF8C9EB0;
        if (b.contains("stony")) return 0xFF646975;
        if (b.contains("cherry")) return 0xFF8C4E6F;
        if (b.contains("meadow") || b.contains("sunflower")) return 0xFF4E7A38;
        if (b.contains("plains")) return 0xFF447032;
        if (b.contains("bamboo") || b.contains("jungle")) return 0xFF2B6B28;
        if (b.contains("pale_garden")) return 0xFF4D544F;
        if (b.contains("dark_forest")) return 0xFF274725;
        if (b.contains("birch")) return 0xFF3E6932;
        if (b.contains("forest") || b.contains("grove")) return 0xFF315E2B;
        if (b.contains("mangrove") || b.contains("swamp")) return 0xFF304D36;
        if (b.contains("savanna")) return 0xFF6B6E34;
        if (b.contains("taiga")) return 0xFF2C543E;
        if (b.contains("mushroom")) return 0xFF6E4E5E;
        return 0xFF345735;
    }

    private static double hash2(int x, int z) {
        int h = x * 374761393 + z * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0x7FFFFFFF) / (double) 0x7FFFFFFF;
    }
    private static double lerpD(double a, double b, double t) { return a + (b - a) * t; }
    private static int clamp255(double v) { return v <= 0.0 ? 0 : (v >= 255.0 ? 255 : (int) Math.round(v)); }

    private static boolean isSlimeChunk(int cx, int cz, long seed) {
        Random rnd = new Random((seed + (long) (cx * cx * 0x4c1906) + (long) (cx * 0x5ac0db) + (long) (cz * cz) * 0x4307a7L + (long) (cz * 0x5f24f)) ^ 0x3ad8025fL);
        return rnd.nextInt(10) == 0;
    }

    private static int sampleShadedPixel(int wx, int wz, boolean showChunkGrid, boolean showSlime, long seed, boolean useSeedBiomeBg) {
        int cx = wx >> 4, cz = wz >> 4;
        long ck = chunkKey(cx, cz);
        int[] cols = CHUNK_PIXELS.get(ck);
        int outCol;
        if (cols == null) {
            Integer sb = useSeedBiomeBg ? SEED_BIOME_CHUNKS.get(ck) : null;
            if (sb != null) {
                outCol = sb.intValue();
                if (showChunkGrid && (((cx + cz) & 1) == 1)) outCol = ClientState.brightenArgb(outCol, 4);
            } else if (!showChunkGrid) {
                outCol = 0xFF0A0D14;
            } else {
                outCol = (((cx + cz) & 1) == 0) ? 0xFF0D1018 : 0xFF111520;
            }
        } else {
            int idx = ((wz & 15) << 4) | (wx & 15);
            int argb = cols[idx];
            int[] hgts = CHUNK_HEIGHTS.get(ck);
            if (hgts == null) {
                outCol = argb;
            } else {
                int y = hgts[idx];
                int yn = getH(wx, wz - 1, y);
                int yw = getH(wx - 1, wz, y);
                int diff = Math.max(-28, Math.min(28, (y - yn) * 8 + (y - yw) * 5));
                if (diff == 0) outCol = argb;
                else {
                    int r = Math.max(0, Math.min(255, ((argb >> 16) & 0xFF) + diff));
                    int g = Math.max(0, Math.min(255, ((argb >> 8) & 0xFF) + diff));
                    int b = Math.max(0, Math.min(255, (argb & 0xFF) + diff));
                    outCol = 0xFF000000 | (r << 16) | (g << 8) | b;
                }
            }
        }
        if (showSlime && isSlimeChunk(cx, cz, seed)) {
            int r = (((outCol >> 16) & 0xFF) * 65 + 0x22 * 35) / 100;
            int g = (((outCol >> 8) & 0xFF) * 65 + 0xC5 * 35) / 100;
            int b = ((outCol & 0xFF) * 65 + 0x5E * 35) / 100;
            outCol = 0xFF000000 | (r << 16) | (g << 8) | b;
        }
        return outCol;
    }

    private static int getH(int wx, int wz, int defY) {
        int[] hgts = CHUNK_HEIGHTS.get(chunkKey(wx >> 4, wz >> 4));
        return hgts != null ? hgts[((wz & 15) << 4) | (wx & 15)] : defY;
    }

    public static void drawMinimap(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int size, boolean circle, double zoom) {
        if (g == null || mc == null || mc.player == null || mc.level == null) return;
        ensureContext(mc);
        ensureMiniTex(mc);
        long now = System.currentTimeMillis();
        double px = mc.player.getX(), pz = mc.player.getZ();
        float yaw = mc.player.getYRot();

        boolean moved = Math.abs(px - lastMiniX) > 0.35 || Math.abs(pz - lastMiniZ) > 0.35
                || Math.abs(yaw - lastMiniYaw) > 1.5F || Math.abs(zoom - lastMiniZoom) > 0.02 || circle != lastMiniCircle;
        if (miniTerrainDirty || (moved && now - lastMiniUploadMs >= 45L) || now - lastMiniUploadMs >= 300L) {
            miniTerrainDirty = false;
            lastMiniUploadMs = now;
            lastMiniX = px; lastMiniZ = pz; lastMiniYaw = yaw; lastMiniZoom = zoom; lastMiniCircle = circle;
            NativeImage ni = miniDyn.getPixels();
            if (ni != null) {
                double blocksPerPx = (128.0 / Math.max(0.5, zoom)) / MINI_SZ;
                double yRad = Math.toRadians(yaw), cosY = Math.cos(yRad), sinY = Math.sin(yRad);
                double half = MINI_SZ * 0.5;
                double rad = half - 1.2;
                for (int py = 0; py < MINI_SZ; py++) {
                    double dy = (py + 0.5 - half) * blocksPerPx;
                    for (int ppx = 0; ppx < MINI_SZ; ppx++) {
                        double dx = (ppx + 0.5 - half) * blocksPerPx;
                        int alpha = 255;
                        if (circle) {
                            double dist = Math.hypot(ppx + 0.5 - half, py + 0.5 - half);
                            if (dist >= rad + 0.8) { ni.setPixel(ppx, py, 0); continue; }
                            if (dist > rad - 0.8) alpha = Math.max(0, Math.min(255, (int) Math.round((rad + 0.8 - dist) / 1.6 * 255.0)));
                        }
                        int wx = (int) Math.floor(px - dx * cosY + dy * sinY);
                        int wz = (int) Math.floor(pz - dx * sinY - dy * cosY);
                        int pix = sampleShadedPixel(wx, wz, false, false, 0L, true);
                        ni.setPixel(ppx, py, (alpha << 24) | (pix & 0x00FFFFFF));
                    }
                }
                miniDyn.upload();
            }
        }
        g.blit(RenderPipelines.GUI_TEXTURED, MINI_TEX, x, y, 0.0F, 0.0F, size, size, MINI_SZ, MINI_SZ, MINI_SZ, MINI_SZ, 0xFFFFFFFF);
    }

    public static void drawWorldMap(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h, double centerX, double centerZ, double blocksPerPx) {
        if (g == null || mc == null || mc.level == null) return;
        ensureContext(mc);
        ensureWorldTex(mc);
        int centerCx = ((int) Math.floor(centerX)) >> 4;
        int centerCz = ((int) Math.floor(centerZ)) >> 4;
        String dim = mc.level.dimension().identifier().toString();
        String wKey = McBridge.data(mc).worldKey();

        int neededChunkRad = Math.max(112, Math.min(360, (int) Math.ceil((Math.max(w, h) * blocksPerPx) / 32.0) + 24));
        boolean seedDirty = ClientState.consumeSeedDirty();
        boolean pannedFar = cachedSeedChunkX == Integer.MIN_VALUE
            || Math.abs((long) centerCx - (long) cachedSeedChunkX) >= 24L
            || Math.abs((long) centerCz - (long) cachedSeedChunkZ) >= 24L;
        if (seedDirty || pannedFar) {
            if (seedDirty) {
                SEED_BIOME_CHUNKS.clear();
                clearSeed3dEntries();
                dioramaEpoch++;
                svReady = false;
                queuedViewKey = "";
            }
            queueSeedStructureWorker(mc, centerCx, centerCz, dim, wKey, seedDirty || pannedFar, neededChunkRad);
        }

        scanLoadedAround(mc, centerCx, centerCz);
        boolean showGrid = ClientConfig.get().getBool("worldmap_chunk_grid", false);
        boolean showSlime = ClientConfig.get().getBool("minimap_slime", false) && ClientState.hasActiveSeed()
                && "minecraft:overworld".equals(dim);
        long seed = ClientState.getActiveSeed();
        boolean hasSeed = ClientState.hasActiveSeed();
        if (hasSeed) queueSeedWorldViewport(mc, centerX, centerZ, blocksPerPx, Math.max(1, w), Math.max(1, h), dim, seed);

        long now = System.currentTimeMillis();
        if (worldTerrainDirty || now - lastWorldUploadMs >= 45L || Math.abs(centerX - lastWmCx) > 0.25 || Math.abs(centerZ - lastWmCz) > 0.25
                || Math.abs(blocksPerPx - lastWmBpp) > 0.005 || showGrid != lastWmGrid || showSlime != lastWmSlime) {
            worldTerrainDirty = false;
            lastWorldUploadMs = now;
            lastWmCx = centerX; lastWmCz = centerZ; lastWmBpp = blocksPerPx; lastWmGrid = showGrid; lastWmSlime = showSlime;
            NativeImage ni = worldDyn.getPixels();
            if (ni != null) {
                double scaleX = w / (double) WORLD_W, scaleY = h / (double) WORLD_H;
                double halfW = WORLD_W * 0.5, halfH = WORLD_H * 0.5;
                boolean canUseSeedView = hasSeed && svReady && svSeed == seed && dim.equals(svDim) && svBlocksPerPx > 0.0;
                double invSvScaleX = 1.0 / (scaleX * Math.max(0.01, svBlocksPerPx));
                double invSvScaleY = 1.0 / (scaleY * Math.max(0.01, svBlocksPerPx));

                synchronized (SEED_VIEW_PIXELS) {
                    for (int py = 0; py < WORLD_H; py++) {
                        int wz = (int) Math.floor(centerZ + (py + 0.5 - halfH) * scaleY * blocksPerPx);
                        for (int ppx = 0; ppx < WORLD_W; ppx++) {
                            int wx = (int) Math.floor(centerX + (ppx + 0.5 - halfW) * scaleX * blocksPerPx);
                            int cx = wx >> 4, cz = wz >> 4;
                            long ck = chunkKey(cx, cz);
                            int outCol;
                            if (CHUNK_PIXELS.containsKey(ck)) {
                                outCol = sampleShadedPixel(wx, wz, showGrid, showSlime, seed, false);
                            } else if (canUseSeedView) {
                                int sx = (int) Math.round(halfW + (wx - svCenterX) * invSvScaleX);
                                int sy = (int) Math.round(halfH + (wz - svCenterZ) * invSvScaleY);
                                if (sx >= 0 && sx < WORLD_W && sy >= 0 && sy < WORLD_H) {
                                    outCol = SEED_VIEW_PIXELS[sy * WORLD_W + sx];
                                    if (showGrid && (((cx + cz) & 1) == 1)) outCol = ClientState.brightenArgb(outCol, 4);
                                    if (showSlime && isSlimeChunk(cx, cz, seed)) {
                                        int r = (((outCol >> 16) & 0xFF) * 65 + 0x22 * 35) / 100;
                                        int gr = (((outCol >> 8) & 0xFF) * 65 + 0xC5 * 35) / 100;
                                        int b = ((outCol & 0xFF) * 65 + 0x5E * 35) / 100;
                                        outCol = 0xFF000000 | (r << 16) | (gr << 8) | b;
                                    }
                                } else {
                                    outCol = sampleShadedPixel(wx, wz, showGrid, showSlime, seed, true);
                                }
                            } else {
                                outCol = sampleShadedPixel(wx, wz, showGrid, showSlime, seed, hasSeed);
                            }
                            ni.setPixel(ppx, py, outCol);
                        }
                    }
                }
                worldDyn.upload();
            }
        }
        g.blit(RenderPipelines.GUI_TEXTURED, WORLD_TEX, x, y, 0.0F, 0.0F, w, h, WORLD_W, WORLD_H, WORLD_W, WORLD_H, 0xFFFFFFFF);
    }
}