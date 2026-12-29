package dev.aetheria.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.TextureResources;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.material.MapColor;

import java.lang.reflect.Method;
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

    private static volatile short cachedWaterId = -1;
    private static final Map<Block, String> BLOCK_PATH_CACHE = new IdentityHashMap<Block, String>();
    private static synchronized String blockPath(Block b) { return BLOCK_PATH_CACHE.computeIfAbsent(b, k -> BuiltInRegistries.BLOCK.getKey(k).getPath()); }

    private static final int[] SEED_VIEW_PIXELS = new int[WORLD_W * WORLD_H];
    private static volatile double svCenterX = 0.0, svCenterZ = 0.0, svBlocksPerPx = -1.0;
    private static volatile String svDim = "";
    private static volatile long svSeed = 0L;
    private static volatile boolean svReady = false;

    private static final Object VIEW_LOCK = new Object();
    private static boolean viewWorkerRunning = false, viewReqPending = false;
    private static double reqCx = 0.0, reqCz = 0.0, reqBpp = 1.0;
    private static int reqW = WORLD_W, reqH = WORLD_H;
    private static String reqDim = "";
    private static long reqSeed = 0L;
    private static HolderLookup.Provider reqReg = null;

    private static final ExecutorService SEED_WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "aetheria-seed-worker"); t.setDaemon(true); return t;
    });
    private static final ExecutorService SEED_VIEW_WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "aetheria-seed-worldmap-worker"); t.setDaemon(true); return t;
    });
    private static final ExecutorService SEED_3D_POOL = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "aetheria-seed-3d-mesher"); t.setDaemon(true); return t;
    });

    private static TextureResources miniTexRes = null, worldTexRes = null;
    private static String activeCacheKey = "";
    private static long lastTickScanMs = 0L, lastMiniUploadMs = 0L, lastWorldUploadMs = 0L, lastStructUpdateMs = 0L;
    private static double lastMiniX = 1e9, lastMiniZ = 1e9, lastMiniZoom = -1.0;
    private static float lastMiniYaw = 999F;
    private static boolean lastMiniCircle = true;
    private static double lastWmCx = 1e9, lastWmCz = 1e9, lastWmBpp = -1.0;
    private static boolean lastWmGrid = false, lastWmSlime = false;
    private static volatile boolean miniTerrainDirty = true, worldTerrainDirty = true;
    private static int[] miniMaskAlpha = null;
    private static boolean miniMaskCircle = true;

    private static volatile long currentTaskVersion = 0L;
    private static volatile long dioramaEpoch = 0L;
    private static volatile long lastTickSeedVer = -1L, lastWorldSeedVer = -1L;
    private static int cachedSeedChunkX = Integer.MIN_VALUE, cachedSeedChunkZ = Integer.MIN_VALUE;
    private static String cachedSeedStr = "__unset__";

    private static long samplerCacheSeed = 0L;
    private static String samplerCacheDim = "";
    private static SeedSampler samplerCache = null;
    private static HolderLookup.Provider vanillaLookupCache = null;

    private static final ThreadLocal<SeedSampler> TL_SAMPLER = new ThreadLocal<SeedSampler>();
    private static final ThreadLocal<Long> TL_SEED = new ThreadLocal<Long>();
    private static final ThreadLocal<String> TL_DIM = new ThreadLocal<String>();

    private MapEngine() {}

    public static short waterMatId() {
        if (cachedWaterId <= 0) cachedWaterId = DioramaEngine.getOrRegisterBlock(Minecraft.getInstance(), "water", 0x3F76E4);
        return cachedWaterId;
    }

    private static long chunkKey(int cx, int cz) { return (((long) cx) << 32) | (cz & 0xFFFFFFFFL); }

    public static DioramaEngine.Chunk3D peekChunk3D(int cx, int cz) {
        return CHUNK_3D_CACHE.get(chunkKey(cx, cz));
    }

    private static void invalidateNeighborMeshes(int cx, int cz) {
        int[][] dirs = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
        for (int[] d : dirs) {
            DioramaEngine.Chunk3D n = CHUNK_3D_CACHE.get(chunkKey(cx + d[0], cz + d[1]));
            if (n != null) n.mesh = null;
        }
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
            synchronized (VIEW_LOCK) { viewReqPending = false; }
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
            synchronized (VIEW_LOCK) { viewReqPending = false; }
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
        long curVer = ClientState.getSeedVersion();
        boolean dirty = (curVer != lastTickSeedVer);
        if (dirty) lastTickSeedVer = curVer;

        if (dirty || now - lastStructUpdateMs > 2500L) {
            lastStructUpdateMs = now;
            if (dirty) {
                SEED_BIOME_CHUNKS.clear();
                clearSeed3dEntries();
                dioramaEpoch++;
                svReady = false;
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

        ClientConfig.HudModule mmMod = ClientConfig.get().hudModules.get("minimap");
        if (mmMod == null || !mmMod.enabled) return;
        if (now - lastTickScanMs < 110L) return;
        lastTickScanMs = now;

        int sampled = 0;
        for (int r = 0; r <= 10 && sampled < 4; r++) {
            for (int dx = -r; dx <= r && sampled < 4; dx++) {
                for (int dz = -r; dz <= r && sampled < 4; dz++) {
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
        for (int r = 0; r <= 12 && sampled < 24; r++) {
            for (int dx = -r; dx <= r && sampled < 24; dx++) {
                for (int dz = -r; dz <= r && sampled < 24; dz++) {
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
                int waterSurfY = Short.MIN_VALUE;
                int floorLimit = minY;

                int curSpanTop = Short.MIN_VALUE, curSpanBot = Short.MIN_VALUE;
                short curSpanMat = 0;
                int curSpanLight = 0;
                boolean curSpanFoliage = false;
                int firstSolidY = Short.MIN_VALUE, firstOpaqueGroundY = Short.MIN_VALUE;
                int airGap = 0;

                for (int yy = y; yy >= floorLimit; yy--) {
                    if (firstOpaqueGroundY != Short.MIN_VALUE && yy < firstOpaqueGroundY - 24) break;
                    pos.set(wx, yy, wz);
                    BlockState st = chunk.getBlockState(pos);
                    if (st.isAir()) {
                        airGap++;
                        if (curSpanMat > 0 && (curSpanFoliage || airGap >= 2)) {
                            c3d.addLayer(idx, curSpanTop, curSpanBot, curSpanMat, curSpanLight);
                            curSpanMat = 0;
                        }
                        continue;
                    }
                    String path = blockPath(st.getBlock());
                    if (isTinyPlant(path) || "barrier".equals(path) || "light".equals(path) || "structure_void".equals(path)) {
                        airGap++;
                        if (curSpanMat > 0 && (curSpanFoliage || airGap >= 2)) {
                            c3d.addLayer(idx, curSpanTop, curSpanBot, curSpanMat, curSpanLight);
                            curSpanMat = 0;
                        }
                        continue;
                    }

                    if (!st.getFluidState().isEmpty() && st.getFluidState().is(FluidTags.WATER)) {
                        if (curSpanMat > 0) {
                            c3d.addLayer(idx, curSpanTop, curSpanBot, curSpanMat, curSpanLight);
                            curSpanMat = 0;
                        }
                        if (waterSurfY == Short.MIN_VALUE) {
                            waterSurfY = yy;
                            isWater = true;
                            MapColor mcCol = st.getMapColor(mc.level, pos);
                            rgb = (mcCol != null && mcCol.col != 0) ? mcCol.col : 0x3F76E4;
                        }
                        waterDepth++;
                        continue;
                    }

                    airGap = 0;
                    MapColor mcCol = st.getMapColor(mc.level, pos);
                    int mapCol = (mcCol != null && mcCol.col != 0) ? mcCol.col : 0x7D7D7D;
                    short mId = DioramaEngine.getOrRegisterBlock(mc, path, mapCol);
                    if (mId <= 0) continue;

                    boolean isFoliage = path.contains("leaves") || path.contains("glass") || path.equals("ice");
                    if (firstSolidY == Short.MIN_VALUE) {
                        firstSolidY = yy;
                        if (!isWater) rgb = mapCol;
                    }
                    if (!isFoliage && firstOpaqueGroundY == Short.MIN_VALUE) firstOpaqueGroundY = yy;

                    if (curSpanMat == 0) {
                        curSpanTop = yy;
                        curSpanBot = yy;
                        curSpanMat = mId;
                        curSpanFoliage = isFoliage;
                        try {
                            pos.set(wx, Math.min(maxY, yy + 1), wz);
                            curSpanLight = Math.max(0, Math.min(15, mc.level.getBrightness(LightLayer.BLOCK, pos)));
                        } catch (Throwable ignored) { curSpanLight = 0; }
                    } else if (curSpanFoliage && !isFoliage && (c3d.layerCount[idx] & 0xFF) < DioramaEngine.MAX_LAYERS - 1) {
                        c3d.addLayer(idx, curSpanTop, curSpanBot, curSpanMat, curSpanLight);
                        curSpanTop = yy;
                        curSpanBot = yy;
                        curSpanMat = mId;
                        curSpanFoliage = false;
                        curSpanLight = 0;
                    } else {
                        curSpanBot = yy;
                    }
                }
                if (curSpanMat > 0) {
                    c3d.addLayer(idx, curSpanTop, Math.min(curSpanBot, floorLimit), curSpanMat, curSpanLight);
                }

                if ((c3d.layerCount[idx] & 0xFF) == 0 && waterSurfY != Short.MIN_VALUE) {
                    int sbY = waterSurfY - Math.max(1, waterDepth);
                    c3d.addLayer(idx, sbY, sbY - 8, DioramaEngine.getOrRegisterBlock(mc, "sand", 0xDBD3A0), 0);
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
                hgts[idx] = firstSolidY > Short.MIN_VALUE ? firstSolidY : y;
                c3d.waterTopY[idx] = (short) waterSurfY;
                c3d.waterDepth[idx] = (byte) Math.min(127, waterDepth);
            }
        }
        long ck = chunkKey(cx, cz);
        CHUNK_PIXELS.put(ck, cols);
        CHUNK_HEIGHTS.put(ck, hgts);
        CHUNK_3D_CACHE.put(ck, c3d);
        invalidateNeighborMeshes(cx, cz);
        miniTerrainDirty = true;
        worldTerrainDirty = true;
        DioramaEngine.markDirty();
        if (CHUNK_PIXELS.size() > 4096) {
            Iterator<Long> it = CHUNK_PIXELS.keySet().iterator();
            for (int k = 0; k < 800 && it.hasNext(); k++) {
                Long rm = it.next(); it.remove(); CHUNK_HEIGHTS.remove(rm);
            }
        }
        if (CHUNK_3D_CACHE.size() > 4096) {
            Iterator<Long> it = CHUNK_3D_CACHE.keySet().iterator();
            for (int k = 0; k < 600 && it.hasNext(); k++) { it.next(); it.remove(); }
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
            if (ClientState.hasActiveSeed()) queueSeedChunk3D(mc, cx, cz);
        }
        return null;
    }

    public static void prefetchDioramaArea(Minecraft mc, int centerCx, int centerCz, int rad) {
        if (mc == null || mc.level == null) return;
        boolean hasSeed = ClientState.hasActiveSeed();
        String dim = mc.level.dimension().identifier().toString();
        boolean isNether = "minecraft:the_nether".equals(dim);
        int py = mc.player != null ? mc.player.blockPosition().getY() : 64;
        int effRad = Math.min(24, rad);
        for (int r = 0; r <= effRad; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                    int cx = centerCx + dx, cz = centerCz + dz;
                    long ck = chunkKey(cx, cz);
                    DioramaEngine.Chunk3D cur = CHUNK_3D_CACHE.get(ck);
                    if (cur != null && cur.fromLoaded) continue;
                    LevelChunk lc = mc.level.getChunkSource().getChunkNow(cx, cz);
                    if (lc != null) sampleChunk(mc, lc, cx, cz, isNether, py);
                    else if (cur == null && hasSeed) queueSeedChunk3D(mc, cx, cz);
                }
            }
        }
    }

    public static int getSurfaceYAt(Minecraft mc, int wx, int wz, int fallbackY) {
        DioramaEngine.Chunk3D ch = getChunk3D(mc, wx >> 4, wz >> 4);
        if (ch == null) return fallbackY;
        int idx = ((wz & 15) << 4) | (wx & 15);
        int wy = ch.waterTopY[idx], ty = ch.primaryTopY(idx);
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
        final Minecraft mcRef = mc;

        SEED_3D_POOL.submit(() -> {
            try {
                if (epoch != dioramaEpoch) return;
                SeedSampler sampler = getThreadLocalSampler(reg, seed, dim);
                if (sampler == null) return;
                DioramaEngine.Chunk3D c3d = generateSeedChunk3D(mcRef, sampler, cx, cz, dim, seed);
                if (epoch == dioramaEpoch && c3d != null) {
                    CHUNK_3D_CACHE.putIfAbsent(ck, c3d);
                    invalidateNeighborMeshes(cx, cz);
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
            TL_SEED.set(Long.valueOf(seed)); TL_DIM.set(dim); TL_SAMPLER.set(built);
        }
        return built;
    }

    private static DioramaEngine.Chunk3D generateSeedChunk3D(Minecraft mc, SeedSampler sampler, int cx, int cz, String dim, long seed) {
        DioramaEngine.Chunk3D c3d = new DioramaEngine.Chunk3D(false);
        int baseX = cx << 4, baseZ = cz << 4;

        boolean isNether = "minecraft:the_nether".equals(dim);
        boolean isEnd = "minecraft:the_end".equals(dim);
        int yStart = isNether ? 116 : (isEnd ? 104 : 256);
        int yEnd = isNether ? 8 : (isEnd ? 12 : -24);
        int yStep = isEnd ? 4 : 8;
        int yLevels = ((yStart - yEnd) / yStep) + 1;

        double[][][] dens = new double[5][5][yLevels];
        String[][] biomes = new String[5][5];

        for (int gx = 0; gx <= 4; gx++) {
            int wx = baseX + gx * 4;
            for (int gz = 0; gz <= 4; gz++) {
                int wz = baseZ + gz * 4;
                String sbName = sampler.getBiomeAt(wx, isNether ? 64 : 72, wz);
                if (!isNether && !"minecraft:the_end".equals(dim) && isUndergroundBiome(sbName)) {
                    String upper = sampler.getBiomeAt(wx, 112, wz);
                    if (!upper.isEmpty() && !isUndergroundBiome(upper)) sbName = upper;
                }
                biomes[gx][gz] = sbName;
                for (int yi = 0; yi < yLevels; yi++) {
                    dens[gx][gz][yi] = sampler.sampleDensity(wx, yStart - yi * yStep, wz);
                }
            }
        }

        int seaLevel = isNether ? 31 : (isEnd ? -999 : 63);
        short lavaMat = DioramaEngine.getOrRegisterBlock(mc, "lava", 0xEA5C0F);
        short iceMat = DioramaEngine.getOrRegisterBlock(mc, "ice", 0x8BB4F5);
        short underStoneMat = DioramaEngine.getOrRegisterBlock(mc, isNether ? "netherrack" : (isEnd ? "end_stone" : "stone"), 0x7D7D7D);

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

                int topSolidY = Short.MIN_VALUE;
                int spanTop = Short.MIN_VALUE;
                boolean inside = false;
                int minCellIdx = isNether ? 2 : 0;

                for (int yi = minCellIdx; yi < yLevels - 1; yi++) {
                    if ((c3d.layerCount[idx] & 0xFF) >= DioramaEngine.MAX_LAYERS - 1) break;
                    double d000 = dens[gx][gz][yi],     d100 = dens[gx + 1][gz][yi];
                    double d010 = dens[gx][gz + 1][yi], d110 = dens[gx + 1][gz + 1][yi];
                    double d001 = dens[gx][gz][yi + 1], d101 = dens[gx + 1][gz][yi + 1];
                    double d011 = dens[gx][gz + 1][yi + 1], d111 = dens[gx + 1][gz + 1][yi + 1];

                    if (!inside && d000 <= 0 && d100 <= 0 && d010 <= 0 && d110 <= 0 && d001 <= 0 && d101 <= 0 && d011 <= 0 && d111 <= 0) continue;
                    if (inside && d000 > 0 && d100 > 0 && d010 > 0 && d110 > 0 && d001 > 0 && d101 > 0 && d011 > 0 && d111 > 0) continue;

                    double topD = lerpD(lerpD(d000, d100, fx), lerpD(d010, d110, fx), fz);
                    double botD = lerpD(lerpD(d001, d101, fx), lerpD(d011, d111, fx), fz);
                    int cellTopY = yStart - yi * yStep;
                    for (int sub = 0; sub < yStep; sub++) {
                        double d = lerpD(topD, botD, sub / (double) yStep);
                        int curY = cellTopY - sub;
                        if (d > 0.0) {
                            if (!inside) { spanTop = curY; inside = true; if (topSolidY == Short.MIN_VALUE) topSolidY = curY; }
                        } else if (inside) {
                            short mat = (c3d.layerCount[idx] == 0) ? pickSeedSurfaceMat(mc, bName, dim, spanTop, seaLevel) : underStoneMat;
                            c3d.addLayer(idx, spanTop, Math.min(curY + 1, yEnd), mat, 0);
                            inside = false;
                            break;
                        }
                    }
                    if ((c3d.layerCount[idx] & 0xFF) > 0) break;
                }
                if (inside) {
                    short mat = (c3d.layerCount[idx] == 0) ? pickSeedSurfaceMat(mc, bName, dim, spanTop, seaLevel) : underStoneMat;
                    c3d.addLayer(idx, spanTop, Math.min(yEnd, spanTop - 32), mat, 0);
                }

                if ((c3d.layerCount[idx] & 0xFF) == 0) {
                    if (isEnd) continue;
                    int fallY = isNether ? 24 : 50;
                    topSolidY = fallY;
                    c3d.addLayer(idx, fallY, fallY - 24, pickSeedSurfaceMat(mc, bName, dim, fallY, seaLevel), 0);
                }

                if (!isEnd && topSolidY < seaLevel) {
                    if (isNether) {
                        c3d.addLayer(idx, seaLevel, seaLevel - 2, lavaMat, 15);
                    } else if (bName.contains("frozen") || bName.contains("ice")) {
                        c3d.addLayer(idx, seaLevel, seaLevel, iceMat, 0);
                    } else {
                        c3d.waterTopY[idx] = (short) seaLevel;
                        c3d.waterDepth[idx] = (byte) Math.min(60, seaLevel - topSolidY);
                    }
                }
            }
        }

        if ("minecraft:overworld".equals(dim)) {
            placeSeedTrees(mc, c3d, baseX, baseZ, biomes, seed);
        }
        return c3d;
    }

    private static short pickSeedSurfaceMat(Minecraft mc, String b, String dim, int y, int sea) {
        if ("minecraft:the_nether".equals(dim)) {
            if (y <= 31) return DioramaEngine.getOrRegisterBlock(mc, "lava", 0xEA5C0F);
            if ("crimson_forest".equals(b)) return DioramaEngine.getOrRegisterBlock(mc, "crimson_nylium", 0x831F1F);
            if ("warped_forest".equals(b)) return DioramaEngine.getOrRegisterBlock(mc, "warped_nylium", 0x2B7266);
            if ("soul_sand_valley".equals(b)) return DioramaEngine.getOrRegisterBlock(mc, "soul_sand", 0x513E32);
            if ("basalt_deltas".equals(b)) return DioramaEngine.getOrRegisterBlock(mc, "basalt", 0x49484D);
            return DioramaEngine.getOrRegisterBlock(mc, "netherrack", 0x622727);
        }
        if ("minecraft:the_end".equals(dim)) return DioramaEngine.getOrRegisterBlock(mc, "end_stone", 0xD9DE9E);

        if (y < sea - 2) return DioramaEngine.getOrRegisterBlock(mc, y < 42 ? "gravel" : "sand", 0xDBD3A0);
        if (y <= sea + 1 && !b.contains("swamp") && !b.contains("mangrove")) {
            return DioramaEngine.getOrRegisterBlock(mc, b.contains("stony") ? "stone" : "sand", 0xDBD3A0);
        }
        if (b.contains("badlands")) {
            if (y < 72) return DioramaEngine.getOrRegisterBlock(mc, "red_sand", 0xBE6621);
            int band = Math.floorMod(y, 6);
            if (band == 0) return DioramaEngine.getOrRegisterBlock(mc, "red_terracotta", 0x8E3C2E);
            if (band == 2) return DioramaEngine.getOrRegisterBlock(mc, "orange_terracotta", 0xA15325);
            if (band == 4) return DioramaEngine.getOrRegisterBlock(mc, "yellow_terracotta", 0xBA8523);
            return DioramaEngine.getOrRegisterBlock(mc, "terracotta", 0x985E43);
        }
        if (b.contains("desert")) return DioramaEngine.getOrRegisterBlock(mc, "sand", 0xDBD3A0);
        if (b.contains("snow") || b.contains("frozen") || b.contains("ice") || b.contains("jagged_peaks") || y > 142) return DioramaEngine.getOrRegisterBlock(mc, "snow_block", 0xF3F8FA);
        if (b.contains("stony") || y > 124) return DioramaEngine.getOrRegisterBlock(mc, "stone", 0x7D7D7D);
        if (b.contains("old_growth") && b.contains("taiga")) return DioramaEngine.getOrRegisterBlock(mc, "podzol", 0x5B3F1D);
        if (b.contains("lush")) return DioramaEngine.getOrRegisterBlock(mc, "moss_block", 0x596E2D);
        return DioramaEngine.getOrRegisterBlock(mc, "grass_block", 0x79C05A);
    }

    private static void placeSeedTrees(Minecraft mc, DioramaEngine.Chunk3D c3d, int baseX, int baseZ, String[][] biomes, long seed) {
        short grassId = DioramaEngine.getOrRegisterBlock(mc, "grass_block", 0x79C05A);
        for (int tz = 2; tz <= 13; tz += 3) {
            for (int tx = 2; tx <= 13; tx += 3) {
                int wx = baseX + tx, wz = baseZ + tz;
                String b = biomes[(tx + 2) >> 2][(tz + 2) >> 2];
                if (b == null) continue;
                double density = 0.0;
                String leafName = "oak_leaves", logName = "oak_log";
                int treeH = 5;
                if (b.contains("dark_forest")) { density = 0.72; leafName = "dark_oak_leaves"; treeH = 6; }
                else if (b.contains("jungle") || b.contains("bamboo")) { density = 0.65; leafName = "jungle_leaves"; treeH = 7; }
                else if (b.contains("cherry")) { density = 0.35; leafName = "cherry_leaves"; logName = "cherry_log"; treeH = 5; }
                else if (b.contains("birch")) { density = 0.42; leafName = "birch_leaves"; logName = "birch_log"; treeH = 5; }
                else if (b.contains("taiga") || b.contains("grove")) { density = 0.45; leafName = "spruce_leaves"; logName = "spruce_log"; treeH = 6; }
                else if (b.contains("dappled")) { density = 0.48; String[] pl = {"red_poplar_leaves", "orange_poplar_leaves", "yellow_poplar_leaves"}; leafName = pl[Math.floorMod(wx * 7 + wz * 13, 3)]; logName = "poplar_log"; treeH = 6; }
                else if (b.contains("forest")) { density = 0.44; treeH = 5; }
                else if (b.contains("savanna")) { density = 0.14; leafName = "acacia_leaves"; logName = "acacia_log"; treeH = 5; }
                else if (b.contains("swamp") || b.contains("mangrove")) { density = 0.25; treeH = 5; }
                else if (b.contains("plains") || b.contains("meadow")) { density = 0.03; treeH = 5; }
                if (density <= 0.0) continue;

                double r = hash2(wx * 31 + (int) seed, wz * 17 - (int) (seed >>> 16));
                if (r > density) continue;

                int cIdx = (tz << 4) | tx;
                int gy = c3d.primaryTopY(cIdx);
                if (gy <= 64 || c3d.waterTopY[cIdx] > Short.MIN_VALUE || c3d.primaryMat(cIdx) != grassId) continue;

                short leafMat = DioramaEngine.getOrRegisterBlock(mc, leafName, 0x59AE30);
                short logMat = DioramaEngine.getOrRegisterBlock(mc, logName, 0x6B5132);

                for (int dz = -2; dz <= 2; dz++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        if (Math.abs(dx) == 2 && Math.abs(dz) == 2) continue;
                        int lx = tx + dx, lz = tz + dz;
                        if (lx < 0 || lx >= 16 || lz < 0 || lz >= 16) continue;
                        int i2 = (lz << 4) | lx;
                        if (c3d.waterTopY[i2] > Short.MIN_VALUE) continue;
                        int baseG = c3d.primaryTopY(i2);
                        if (baseG <= Short.MIN_VALUE) continue;

                        if (dx == 0 && dz == 0) {
                            c3d.addLayer(i2, gy + treeH + 1, gy + treeH - 1, leafMat, 0);
                            c3d.addLayer(i2, gy + treeH - 2, gy + 1, logMat, 0);
                        } else {
                            int crownY = gy + treeH - (Math.abs(dx) + Math.abs(dz) >= 3 ? 1 : 0);
                            int crownBot = gy + treeH - 2;
                            if (crownY >= crownBot) c3d.addLayer(i2, crownY, crownBot, leafMat, 0);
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
        if (b.contains("dappled")) return 0xFFD97724;
        if (b.contains("sulfur")) return 0xFFABA64F;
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
                else if (bn.contains("spawner") && "minecraft:the_nether".equals(dim)) ClientState.addScannedStructure("Nether Fortress", "fortress", bp.getX(), bp.getZ(), dim, wKey);
                else if (bn.contains("end_portal_frame")) ClientState.addScannedStructure("Stronghold", "stronghold", bp.getX(), bp.getZ(), dim, wKey);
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
            try {
                Object wd = mc.getSingleplayerServer().getWorldData();
                for (String mn : new String[]{"worldGenOptions", "getWorldGenOptions", "worldGenSettings"}) {
                    try {
                        Object wgo = wd.getClass().getMethod(mn).invoke(wd);
                        if (wgo != null) {
                            Object sv = wgo.getClass().getMethod("seed").invoke(wgo);
                            if (sv instanceof Number n) {
                                ClientState.setActiveSeedMode("Auto Seed (SP)");
                                return Long.valueOf(n.longValue());
                            }
                        }
                    } catch (Throwable ignored2) {}
                }
            } catch (Throwable ignored) {}
        }
        ClientState.setActiveSeedMode("No Seed (Scanned)");
        return null;
    }

    private static synchronized HolderLookup.Provider getVanillaLookup() {
        if (vanillaLookupCache != null) return vanillaLookupCache;
        try {
            Class<?> vrCls = Class.forName("net.minecraft.data.registries.VanillaRegistries");
            for (String mName : new String[]{"createWorldLookup", "createLookup"}) {
                try {
                    Object res = vrCls.getMethod(mName).invoke(null);
                    if (res instanceof HolderLookup.Provider p) {
                        vanillaLookupCache = p;
                        return p;
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    @FunctionalInterface
    private interface QuartBiomeLookup {
        Holder<Biome> get(int qx, int qy, int qz);
    }

    private static final class SeedSampler {
        final QuartBiomeLookup biomeLookup;
        final Climate.Sampler climate;
        final RandomState randomState;
        final DensityFunction finalDensity;
        final String dim;
        final Object boundSampler;
        final Method boundSampleMethod;
        final SamplerContext samplerCtx = createSamplerContextCompat();

        SeedSampler(QuartBiomeLookup biomeLookup, Climate.Sampler climate, RandomState randomState, DensityFunction finalDensity, String dim) {
            this.biomeLookup = biomeLookup; this.climate = climate; this.randomState = randomState; this.finalDensity = finalDensity; this.dim = dim;
            Object bs = null; Method bm = null;
            try {
                // MC 26.3+ RandomState#samplersWithContext(SamplerContext) -> DensitySamplerSet#get(DensityFunction)
                for (Method m : randomState.getClass().getMethods()) {
                    if ("samplersWithContext".equals(m.getName()) && m.getParameterCount() == 1) {
                        Object set = m.invoke(randomState, samplerCtx);
                        if (set != null) {
                            for (Method gm : set.getClass().getMethods()) {
                                if ("get".equals(gm.getName()) && gm.getParameterCount() == 1) {
                                    bs = gm.invoke(set, finalDensity);
                                    break;
                                }
                            }
                        }
                        break;
                    }
                }
                if (bs == null) {
                    for (Method m : randomState.getClass().getMethods()) {
                        if ("getSampler".equals(m.getName()) && m.getParameterCount() == 2) {
                            bs = m.invoke(randomState, finalDensity, samplerCtx);
                            break;
                        }
                    }
                }
                if (bs != null) {
                    for (Method sm : bs.getClass().getMethods()) {
                        if ("sampleValue".equals(sm.getName()) && sm.getParameterCount() == 3) { bm = sm; break; }
                    }
                }
            } catch (Throwable ignored) {}
            this.boundSampler = bs;
            this.boundSampleMethod = bm;
        }

        String getBiomeAt(int wx, int wy, int wz) {
            try {
                Holder<Biome> b = biomeLookup.get(wx >> 2, wy >> 2, wz >> 2);
                return b.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
            } catch (Throwable t) { return ""; }
        }

        double sampleDensity(int wx, int wy, int wz) {
            if (boundSampler != null && boundSampleMethod != null) {
                try {
                    Object res = boundSampleMethod.invoke(boundSampler, Integer.valueOf(wx), Integer.valueOf(wy), Integer.valueOf(wz));
                    if (res instanceof Number n) return n.doubleValue();
                } catch (Throwable ignored) {}
            }
            try { return randomState.sampleBlockValueUncached(finalDensity, wx, wy, wz); }
            catch (Throwable t) { return -1.0; }
        }

        int sampleWorldColor(int wx, int wz) {
            try {
                int y = "minecraft:the_nether".equals(dim) ? 64 : 72;
                Holder<Biome> b = biomeLookup.get(wx >> 2, y >> 2, wz >> 2);
                String name = b.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
                if ("minecraft:overworld".equals(dim) && isUndergroundBiome(name)) {
                    String upper = biomeLookup.get(wx >> 2, 112 >> 2, wz >> 2).unwrapKey().map(k -> k.identifier().getPath()).orElse("");
                    if (!upper.isEmpty() && !isUndergroundBiome(upper)) name = upper;
                }
                int base = biomeToMapColor(name, dim);
                Climate.TargetPoint tp = climate.sample(wx >> 2, y >> 2, wz >> 2);
                float cont = Climate.unquantizeCoord(tp.continentalness());
                float eros = Climate.unquantizeCoord(tp.erosion());
                float weird = Climate.unquantizeCoord(tp.weirdness());
                int r = (base >> 16) & 0xFF, g = (base >> 8) & 0xFF, bl = base & 0xFF;
                if ("minecraft:overworld".equals(dim)) {
                    if (name.contains("ocean")) {
                        int ds = Math.max(-18, Math.min(18, Math.round((cont + 0.45F) * 28.0F)));
                        r = clamp255(r + ds * 0.5); g = clamp255(g + ds * 0.8); bl = clamp255(bl + ds * 1.1);
                    } else if (name.contains("river")) {
                        int ws = Math.round(weird * 10.0F);
                        r = clamp255(r + ws); g = clamp255(g + ws); bl = clamp255(bl + ws + 8);
                    } else {
                        int sh = Math.max(-24, Math.min(28, Math.round((cont * 0.55F - eros * 0.65F + Math.abs(weird) * 0.45F) * 32.0F)));
                        r = clamp255(r + sh); g = clamp255(g + sh); bl = clamp255(bl + sh);
                    }
                } else {
                    int sh = Math.max(-20, Math.min(24, Math.round((cont + weird) * 20.0F)));
                    r = clamp255(r + sh); g = clamp255(g + sh); bl = clamp255(bl + sh);
                }
                return 0xFF000000 | (r << 16) | (g << 8) | bl;
            } catch (Throwable t) { return 0xFF0A0D14; }
        }
    }

    public static Map<Long, DioramaEngine.Chunk3D> buildTitleSeedScene(Minecraft mc, String dim, long seed, int centerCx, int centerCz, int rad) {
        Map<Long, DioramaEngine.Chunk3D> out = new HashMap<Long, DioramaEngine.Chunk3D>();
        SeedSampler sampler = getOrBuildBiomeSampler(getVanillaLookup(), seed, dim);
        if (sampler == null) return out;
        for (int dz = -rad; dz <= rad; dz++) {
            for (int dx = -rad; dx <= rad; dx++) {
                int cx = centerCx + dx, cz = centerCz + dz;
                DioramaEngine.Chunk3D c3d = generateSeedChunk3D(mc, sampler, cx, cz, dim, seed);
                if (c3d != null) out.put(Long.valueOf(chunkKey(cx, cz)), c3d);
            }
        }
        return out;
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
            HolderGetter<NormalNoise> noiseParams = provider.lookupOrThrow(Registries.NOISE);
            SamplerContext ctx = createSamplerContextCompat();
            if ("minecraft:overworld".equals(dim)) {
                NoiseGeneratorSettings settings = noiseSettingsGetter.getOrThrow(NoiseGeneratorSettings.OVERWORLD).value();
                HolderGetter<MultiNoiseBiomeSourceParameterList> pList = provider.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
                BiomeSource biomeSource = MultiNoiseBiomeSource.createFromPreset(pList.getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
                RandomState rs = createRandomStateCompat(noiseParams, seed, settings, biomeSource);
                if (rs == null) return null;
                Climate.Sampler climate = rs.createClimateSampler(ctx);
                var resolver = biomeSource.createResolver(climate);
                return new SeedSampler(resolver::getNoiseBiome, climate, rs, resolveFinalDensity(rs, settings), dim);
            } else if ("minecraft:the_nether".equals(dim)) {
                NoiseGeneratorSettings settings = noiseSettingsGetter.getOrThrow(NoiseGeneratorSettings.NETHER).value();
                HolderGetter<MultiNoiseBiomeSourceParameterList> pList = provider.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
                BiomeSource biomeSource = MultiNoiseBiomeSource.createFromPreset(pList.getOrThrow(MultiNoiseBiomeSourceParameterLists.NETHER));
                RandomState rs = createRandomStateCompat(noiseParams, seed, settings, biomeSource);
                if (rs == null) return null;
                Climate.Sampler climate = rs.createClimateSampler(ctx);
                var resolver = biomeSource.createResolver(climate);
                return new SeedSampler(resolver::getNoiseBiome, climate, rs, resolveFinalDensity(rs, settings), dim);
            } else if ("minecraft:the_end".equals(dim)) {
                NoiseGeneratorSettings settings = noiseSettingsGetter.getOrThrow(NoiseGeneratorSettings.END).value();
                BiomeSource biomeSource = TheEndBiomeSource.create(provider.lookupOrThrow(Registries.BIOME));
                RandomState rs = createRandomStateCompat(noiseParams, seed, settings, biomeSource);
                if (rs == null) return null;
                Climate.Sampler climate = rs.createClimateSampler(ctx);
                var resolver = biomeSource.createResolver(climate);
                return new SeedSampler(resolver::getNoiseBiome, climate, rs, resolveFinalDensity(rs, settings), dim);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static SamplerContext createSamplerContextCompat() {
        try {
            Object f = SamplerContext.class.getField("EMPTY_UNCACHED").get(null);
            if (f instanceof SamplerContext sc) return sc;
        } catch (Throwable ignored) {}
        return SamplerContext.builder().build();
    }

    private static DensityFunction resolveFinalDensity(RandomState rs, NoiseGeneratorSettings settings) {
        if (rs != null) {
            try {
                Object r = rs.getClass().getMethod("router").invoke(rs);
                if (r != null) {
                    Object fd = r.getClass().getMethod("finalDensity").invoke(r);
                    if (fd instanceof DensityFunction df) return df;
                }
            } catch (Throwable ignored) {}
        }
        return settings.noiseRouter().finalDensity();
    }

    private static Object createHeightAccessorCompat(int minY, int height) {
        try {
            Class<?> lhaCls = Class.forName("net.minecraft.world.level.LevelHeightAccessor");
            try {
                return lhaCls.getMethod("create", int.class, int.class).invoke(null, Integer.valueOf(minY), Integer.valueOf(height));
            } catch (Throwable ignored) {}
            if (lhaCls.isInterface()) {
                return java.lang.reflect.Proxy.newProxyInstance(lhaCls.getClassLoader(), new Class<?>[]{lhaCls}, (proxy, method, args) -> {
                    String mn = method.getName();
                    if ("getHeight".equals(mn)) return Integer.valueOf(height);
                    if ("getMinY".equals(mn)) return Integer.valueOf(minY);
                    if ("getMaxY".equals(mn)) return Integer.valueOf(minY + height - 1);
                    if ("getSectionsCount".equals(mn)) return Integer.valueOf(Math.max(1, height >> 4));
                    if ("getMinSectionY".equals(mn)) return Integer.valueOf(minY >> 4);
                    if ("getMaxSectionY".equals(mn)) return Integer.valueOf(((minY + height - 1) >> 4) + 1);
                    if ("getSectionIndex".equals(mn) && args != null && args.length == 1 && args[0] instanceof Number y) return Integer.valueOf((y.intValue() >> 4) - (minY >> 4));
                    if ("getSectionIndexFromSectionY".equals(mn) && args != null && args.length == 1 && args[0] instanceof Number sy) return Integer.valueOf(sy.intValue() - (minY >> 4));
                    if ("getSectionYFromSectionIndex".equals(mn) && args != null && args.length == 1 && args[0] instanceof Number si) return Integer.valueOf(si.intValue() + (minY >> 4));
                    if ("isOutsideBuildHeight".equals(mn) && args != null && args.length == 1 && args[0] instanceof Number y) return Boolean.valueOf(y.intValue() < minY || y.intValue() >= minY + height);
                    if ("isInsideBuildHeight".equals(mn) && args != null && args.length == 1 && args[0] instanceof Number y) return Boolean.valueOf(y.intValue() >= minY && y.intValue() < minY + height);
                    if (method.getReturnType() == boolean.class) return Boolean.FALSE;
                    if (method.getReturnType() == int.class) return Integer.valueOf(0);
                    return null;
                });
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static RandomState createRandomStateCompat(HolderGetter<NormalNoise> noiseParams, long seed, NoiseGeneratorSettings settings, BiomeSource biomeSource) {

int minY = settings.noiseSettings().minY();
        int height = settings.noiseSettings().height();
        int seaLevel = settings.seaLevel();
        Object heightAccessor = createHeightAccessorCompat(minY, height);

        Object chunkGen = null;
        try {
            Class<?> nbcgCls = Class.forName("net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator");
            for (java.lang.reflect.Constructor<?> c : nbcgCls.getDeclaredConstructors()) {
                Class<?>[] pt = c.getParameterTypes();
                if (pt.length == 2) {
                    if (pt[0].isAssignableFrom(biomeSource.getClass()) && pt[1] == Holder.class) {
                        c.setAccessible(true);
                        chunkGen = c.newInstance(biomeSource, Holder.direct(settings));
                        break;
                    }
                    if (pt[0] == Holder.class && pt[1].isAssignableFrom(biomeSource.getClass())) {
                        c.setAccessible(true);
                        chunkGen = c.newInstance(Holder.direct(settings), biomeSource);
                        break;
                    }
                    if (pt[0].isAssignableFrom(biomeSource.getClass()) && pt[1] == NoiseGeneratorSettings.class) {
                        c.setAccessible(true);
                        chunkGen = c.newInstance(biomeSource, settings);
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {}

        List<Method> candidates = new ArrayList<Method>();
        for (Method m : RandomState.class.getDeclaredMethods()) {
            if (java.lang.reflect.Modifier.isStatic(m.getModifiers()) && m.getReturnType() == RandomState.class) {
                candidates.add(m);
            }
        }
        candidates.sort((a, b) -> {
            String na = a.getName(), nb = b.getName();
            int sa = "create".equals(na) ? 0 : ("createForGenerator".equals(na) ? 1 : ("createForTesting".equals(na) ? 2 : 3));
            int sb = "create".equals(nb) ? 0 : ("createForGenerator".equals(nb) ? 1 : ("createForTesting".equals(nb) ? 2 : 3));
            return Integer.compare(sa, sb);
        });

        for (Method m : candidates) {
            Object[] args = bindRandomStateArgs(m.getParameterTypes(), noiseParams, seed, settings, heightAccessor, chunkGen, minY, height, seaLevel);
            if (args != null) {
                try {
                    m.setAccessible(true);
                    Object r = m.invoke(null, args);
                    if (r instanceof RandomState rs) return rs;
                } catch (Throwable ignored) {}
            }
        }

        for (java.lang.reflect.Constructor<?> c : RandomState.class.getDeclaredConstructors()) {
            Object[] args = bindRandomStateArgs(c.getParameterTypes(), noiseParams, seed, settings, heightAccessor, chunkGen, minY, height, seaLevel);
            if (args != null) {
                try {
                    c.setAccessible(true);
                    return (RandomState) c.newInstance(args);
                } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    private static Object[] bindRandomStateArgs(Class<?>[] pt, HolderGetter<NormalNoise> noiseParams, long seed, NoiseGeneratorSettings settings,
                                                Object heightAccessor, Object chunkGen, int minY, int height, int seaLevel) {
        Object[] args = new Object[pt.length];
        for (int i = 0; i < pt.length; i++) {
            Class<?> t = pt[i];
            String n = t.getName();
            if (HolderGetter.class.isAssignableFrom(t)) args[i] = noiseParams;
            else if (HolderLookup.Provider.class.isAssignableFrom(t)) args[i] = getVanillaLookup();
            else if (t == long.class || t == Long.class) args[i] = Long.valueOf(seed);
            else if (t == NoiseGeneratorSettings.class) args[i] = settings;
            else if (t == Holder.class) args[i] = Holder.direct(settings);
            else if (t == boolean.class || t == Boolean.class) args[i] = Boolean.valueOf(settings.useLegacyRandomSource());
            else if (t == int.class || t == Integer.class) args[i] = Integer.valueOf(seaLevel);
            else if (n.endsWith("NoiseRouter")) args[i] = settings.noiseRouter();
            else if (n.endsWith("NoiseSettings")) args[i] = settings.noiseSettings();
            else if (n.endsWith("LevelHeightAccessor") && heightAccessor != null) args[i] = heightAccessor;
            else if (n.endsWith("ChunkGenerator") && chunkGen != null) args[i] = chunkGen;
            else if (n.endsWith("SamplerContext")) args[i] = createSamplerContextCompat();
            else if (n.contains("VerticalAnchor$Context") || n.endsWith("WorldGenerationContext")) {
                Object ctxObj = buildVerticalAnchorContext(t, chunkGen, heightAccessor, settings, minY, height, seaLevel);
                if (ctxObj == null) return null;
                args[i] = ctxObj;
            } else {
                return null;
            }
        }
        return args;
    }

    private static Object buildVerticalAnchorContext(Class<?> ctxCls, Object chunkGen, Object heightAccessor, NoiseGeneratorSettings settings, int minY, int height, int seaLevel) {
        if (ctxCls.isInterface()) {
            return java.lang.reflect.Proxy.newProxyInstance(ctxCls.getClassLoader(), new Class<?>[]{ctxCls}, (proxy, method, args) -> {
                String mn = method.getName().toLowerCase();
                if (mn.contains("min")) return Integer.valueOf(minY);
                if (mn.contains("height") || mn.contains("depth")) return Integer.valueOf(height);
                if (mn.contains("sea")) return Integer.valueOf(seaLevel);
                return Integer.valueOf(0);
            });
        }
        try {
            if (chunkGen != null && heightAccessor != null) {
                Class<?> wgc = Class.forName("net.minecraft.world.level.levelgen.WorldGenerationContext");
                if (ctxCls.isAssignableFrom(wgc)) {
                    for (java.lang.reflect.Constructor<?> c : wgc.getDeclaredConstructors()) {
                        Class<?>[] pt = c.getParameterTypes();
                        if (pt.length == 2 && pt[0].isAssignableFrom(chunkGen.getClass()) && pt[1].isAssignableFrom(heightAccessor.getClass())) {
                            c.setAccessible(true);
                            return c.newInstance(chunkGen, heightAccessor);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        try {
            for (java.lang.reflect.Constructor<?> c : ctxCls.getDeclaredConstructors()) {
                Class<?>[] pt = c.getParameterTypes();
                c.setAccessible(true);
                if (pt.length == 0) return c.newInstance();
                if (pt.length == 1 && heightAccessor != null && pt[0].isAssignableFrom(heightAccessor.getClass())) return c.newInstance(heightAccessor);
                if (pt.length == 1 && pt[0] == NoiseGeneratorSettings.class) return c.newInstance(settings);
                if (pt.length == 2 && (pt[0] == int.class || pt[0] == Integer.class) && (pt[1] == int.class || pt[1] == Integer.class)) {
                    return c.newInstance(Integer.valueOf(minY), Integer.valueOf(height));
                }
                if (pt.length == 2 && heightAccessor != null && pt[0].isAssignableFrom(heightAccessor.getClass()) && (pt[1] == int.class || pt[1] == Integer.class)) {
                    return c.newInstance(heightAccessor, Integer.valueOf(seaLevel));
                }
                if (pt.length == 3 && (pt[0] == int.class || pt[0] == Integer.class) && (pt[1] == int.class || pt[1] == Integer.class) && (pt[2] == int.class || pt[2] == Integer.class)) {
                    return c.newInstance(Integer.valueOf(minY), Integer.valueOf(height), Integer.valueOf(seaLevel));
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static synchronized SeedSampler getOrBuildBiomeSampler(HolderLookup.Provider reg, long seed, String dim) {
        if (samplerCache != null && samplerCacheSeed == seed && dim.equals(samplerCacheDim)) return samplerCache;
        SeedSampler built = buildBiomeSamplerUncached(reg, seed, dim);
        if (built != null) { samplerCacheSeed = seed; samplerCacheDim = dim; samplerCache = built; }
        return built;
    }

    private static HolderLookup.Provider resolveRegistryProvider(Minecraft mc) {
        HolderLookup.Provider reg = null;
        try { if (mc.getSingleplayerServer() != null) reg = mc.getSingleplayerServer().registryAccess(); } catch (Throwable ignored) {}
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
                && Math.abs((long) pcx - (long) cachedSeedChunkX) < 18L && Math.abs((long) pcz - (long) cachedSeedChunkZ) < 18L) return;
        cachedSeedStr = seedTag; cachedSeedChunkX = pcx; cachedSeedChunkZ = pcz;

        final long taskId = ++currentTaskVersion;
        final int targetPcx = pcx, targetPcz = pcz, targetRad = radiusChunks;
        final String targetDim = dim, targetWKey = wKey;
        final HolderLookup.Provider regAccess = resolveRegistryProvider(mc);
        final Minecraft mcInstance = mc;

        SEED_WORKER.submit(() -> {
            try {
                List<ClientState.StructurePin> results = calculateStructuresAsync(mcInstance, regAccess, seed, targetPcx, targetPcz, targetRad, targetDim, targetWKey, taskId);
                if (taskId == currentTaskVersion && results != null) ClientState.setSeedStructures(results);
                SeedSampler bs = getOrBuildBiomeSampler(regAccess, seed, targetDim);
                if (bs != null && taskId == currentTaskVersion) {
                    int bRad = 18;
                    for (int dx = -bRad; dx <= bRad; dx++) {
                        if (taskId != currentTaskVersion) break;
                        for (int dz = -bRad; dz <= bRad; dz++) {
                            int cx = targetPcx + dx, cz = targetPcz + dz;
                            long ck = chunkKey(cx, cz);
                            if (!SEED_BIOME_CHUNKS.containsKey(ck)) SEED_BIOME_CHUNKS.put(ck, Integer.valueOf(bs.sampleWorldColor((cx << 4) + 8, (cz << 4) + 8)));
                        }
                    }
                    miniTerrainDirty = true;
                    worldTerrainDirty = true;
                    if (SEED_BIOME_CHUNKS.size() > 6144) SEED_BIOME_CHUNKS.clear();
                }
            } catch (Throwable ignored) {}
        });
    }

    private static void queueSeedWorldViewport(Minecraft mc, double centerX, double centerZ, double blocksPerPx, int screenW, int screenH, String dim, long seed) {
        boolean sameView = svReady && svSeed == seed && dim.equals(svDim)
                && Math.abs(centerX - svCenterX) <= blocksPerPx * 2.5
                && Math.abs(centerZ - svCenterZ) <= blocksPerPx * 2.5
                && Math.abs(blocksPerPx - svBlocksPerPx) <= Math.max(0.01, svBlocksPerPx * 0.04);
        if (sameView) return;

        final HolderLookup.Provider regAccess = resolveRegistryProvider(mc);
        synchronized (VIEW_LOCK) {
            reqCx = centerX; reqCz = centerZ; reqBpp = blocksPerPx;
            reqW = Math.max(1, screenW); reqH = Math.max(1, screenH);
            reqDim = dim; reqSeed = seed; reqReg = regAccess;
            viewReqPending = true;
            if (viewWorkerRunning) return;
            viewWorkerRunning = true;
        }

        SEED_VIEW_WORKER.submit(() -> {
            int[] tmp = new int[WORLD_W * WORLD_H];
            while (true) {
                double cX, cZ, bpp;
                int sW, sH;
                String tDim;
                long tSeed;
                HolderLookup.Provider tReg;
                synchronized (VIEW_LOCK) {
                    if (!viewReqPending) {
                        viewWorkerRunning = false;
                        return;
                    }
                    cX = reqCx; cZ = reqCz; bpp = reqBpp;
                    sW = reqW; sH = reqH; tDim = reqDim; tSeed = reqSeed; tReg = reqReg;
                    viewReqPending = false;
                }
                try {
                    SeedSampler bs = getOrBuildBiomeSampler(tReg, tSeed, tDim);
                    if (bs == null) continue;
                    double scaleX = sW / (double) WORLD_W, scaleY = sH / (double) WORLD_H;
                    double halfW = WORLD_W * 0.5, halfH = WORLD_H * 0.5;
                    int[] passes = {4, 2, 1};
                    for (int pass = 0; pass < passes.length; pass++) {
                        int step = passes[pass];
                        for (int py = 0; py < WORLD_H; py += step) {
                            if (pass > 0) {
                                synchronized (VIEW_LOCK) { if (viewReqPending) break; }
                            }
                            int wz = (int) Math.floor(cZ + (py + 0.5 - halfH) * scaleY * bpp);
                            for (int px = 0; px < WORLD_W; px += step) {
                                int wx = (int) Math.floor(cX + (px + 0.5 - halfW) * scaleX * bpp);
                                int col = bs.sampleWorldColor(wx, wz);
                                int yEnd = Math.min(WORLD_H, py + step), xEnd = Math.min(WORLD_W, px + step);
                                for (int yy = py; yy < yEnd; yy++) {
                                    int row = yy * WORLD_W;
                                    for (int xx = px; xx < xEnd; xx++) tmp[row + xx] = col;
                                }
                            }
                        }
                        boolean superseded = false;
                        if (pass > 0) {
                            synchronized (VIEW_LOCK) { superseded = viewReqPending; }
                        }
                        if (superseded) break;
                        synchronized (SEED_VIEW_PIXELS) {
                            System.arraycopy(tmp, 0, SEED_VIEW_PIXELS, 0, tmp.length);
                            svCenterX = cX; svCenterZ = cZ; svBlocksPerPx = bpp; svDim = tDim; svSeed = tSeed; svReady = true;
                        }
                        worldTerrainDirty = true;
                    }
                } catch (Throwable ignored) {}
            }
        });
    }

    private static List<ClientState.StructurePin> calculateStructuresAsync(Minecraft mc, HolderLookup.Provider regAccess, long seed, int pcx, int pcz, int radiusChunks, String dim, String wKey, long taskId) {
        List<ClientState.StructurePin> out = new ArrayList<ClientState.StructurePin>();
        SeedSampler sampler = getOrBuildBiomeSampler(regAccess, seed, dim);
        WorldgenRandom wRng = new WorldgenRandom(new LegacyRandomSource(0L));

        if ("minecraft:overworld".equals(dim)) {
            List<long[]> validVillageChunks = new ArrayList<long[]>();
            addVerifiedStructure(mc, out, sampler, wRng, seed, pcx, pcz, radiusChunks + 12, radiusChunks, 34, 8, 10387312, false, "Village", "village", dim, wKey, taskId, validVillageChunks, null, false);
            addVerifiedStructure(mc, out, sampler, wRng, seed, pcx, pcz, radiusChunks, radiusChunks, 32, 5, 10387313, true, "Ocean Monument", "monument", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, wRng, seed, pcx, pcz, radiusChunks, radiusChunks, 32, 8, 165745296, false, "Pillager Outpost", "outpost", dim, wKey, taskId, null, validVillageChunks, true);
            addVerifiedStructure(mc, out, sampler, wRng, seed, pcx, pcz, radiusChunks, radiusChunks, 80, 20, 10387319, true, "Woodland Mansion", "mansion", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, wRng, seed, pcx, pcz, radiusChunks, radiusChunks, 34, 12, 94251327, false, "Trial Chamber", "trial_chamber", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, wRng, seed, pcx, pcz, radiusChunks, radiusChunks, 24, 8, 20083232, false, "Ancient City", "ancient_city", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, wRng, seed, pcx, pcz, radiusChunks, radiusChunks, 40, 15, 34222645, false, "Ruined Portal", "portal", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, wRng, seed, pcx, pcz, radiusChunks, radiusChunks, 32, 8, 14357617, false, "Desert Pyramid", "temple", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, wRng, seed, pcx, pcz, radiusChunks, radiusChunks, 32, 8, 14357618, false, "Igloo", "temple", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, wRng, seed, pcx, pcz, radiusChunks, radiusChunks, 32, 8, 14357619, false, "Jungle Temple", "temple", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, sampler, wRng, seed, pcx, pcz, radiusChunks, radiusChunks, 32, 8, 14357620, false, "Swamp Hut", "temple", dim, wKey, taskId, null, null, false);
            addStrongholds(out, sampler, seed, pcx, pcz, radiusChunks, dim, wKey, taskId);
        } else if ("minecraft:the_nether".equals(dim)) {
            int spacing = 27, sep = 4, salt = 30084232, b = spacing - sep;
            int minR = Math.floorDiv(pcx - radiusChunks, spacing), maxR = Math.floorDiv(pcx + radiusChunks, spacing);
            int minRZ = Math.floorDiv(pcz - radiusChunks, spacing), maxRZ = Math.floorDiv(pcz + radiusChunks, spacing);
            for (int rx = minR; rx <= maxR; rx++) {
                if (taskId != currentTaskVersion) return null;
                for (int rz = minRZ; rz <= maxRZ; rz++) {
                    wRng.setLargeFeatureWithSalt(seed, rx, rz, salt);
                    int cx = rx * spacing + wRng.nextInt(b), cz = rz * spacing + wRng.nextInt(b);
                    if (Math.abs(cx - pcx) > radiusChunks || Math.abs(cz - pcz) > radiusChunks) continue;
                    wRng.setLargeFeatureSeed(seed, cx, cz);
                    boolean bastion = wRng.nextInt(5) >= 2;
                    int wx = (cx << 4) + 8, wz = (cz << 4) + 8;
                    if (bastion && sampler != null) {
                        String biome = sampler.getBiomeAt(wx, 64, wz);
                        if ("basalt_deltas".equals(biome) || biome.isEmpty()) continue;
                    }
                    out.add(new ClientState.StructurePin(bastion ? "Bastion Remnant" : "Nether Fortress", bastion ? "bastion" : "fortress", wx, wz, dim, wKey, true));
                }
            }
            addVerifiedStructure(mc, out, sampler, wRng, seed, pcx, pcz, radiusChunks, radiusChunks, 40, 15, 34222645, false, "Ruined Portal", "portal", dim, wKey, taskId, null, null, false);
        } else if ("minecraft:the_end".equals(dim)) {
            int spacing = 20, sep = 11, salt = 10387313, b = spacing - sep;
            int minR = Math.floorDiv(pcx - radiusChunks, spacing), maxR = Math.floorDiv(pcx + radiusChunks, spacing);
            int minRZ = Math.floorDiv(pcz - radiusChunks, spacing), maxRZ = Math.floorDiv(pcz + radiusChunks, spacing);
            for (int rx = minR; rx <= maxR; rx++) {
                if (taskId != currentTaskVersion) return null;
                for (int rz = minRZ; rz <= maxRZ; rz++) {
                    wRng.setLargeFeatureWithSalt(seed, rx, rz, salt);
                    int cx = rx * spacing + ((wRng.nextInt(b) + wRng.nextInt(b)) / 2);
                    int cz = rz * spacing + ((wRng.nextInt(b) + wRng.nextInt(b)) / 2);
                    if (Math.abs(cx - pcx) > radiusChunks || Math.abs(cz - pcz) > radiusChunks) continue;
                    int wx = (cx << 4) + 8, wz = (cz << 4) + 8;
                    if (Math.hypot(wx, wz) >= 1008.0) {
                        if (sampler != null) {
                            String biome = sampler.getBiomeAt(wx, 64, wz);
                            if (!"end_highlands".equals(biome) && !"end_midlands".equals(biome)) continue;
                            if (sampler.sampleDensity(wx, 60, wz) < -0.35 && sampler.sampleDensity(wx, 56, wz) < -0.35) continue;
                        }
                        out.add(new ClientState.StructurePin("End City", "end_city", wx, wz, dim, wKey, true));
                    }
                }
            }
        }
        return out;
    }

    private static void addVerifiedStructure(Minecraft mc, List<ClientState.StructurePin> out, SeedSampler sampler, WorldgenRandom wRng, long seed, int pcx, int pcz, int scanRadChunks, int emitRadChunks, int spacing, int sep, int salt, boolean tri, String name, String type, String dim, String wKey, long taskId, List<long[]> recordChunks, List<long[]> excludeWithin10, boolean outpostLegacyFreq) {
        int minR = Math.floorDiv(pcx - scanRadChunks, spacing), maxR = Math.floorDiv(pcx + scanRadChunks, spacing);
        int minRZ = Math.floorDiv(pcz - scanRadChunks, spacing), maxRZ = Math.floorDiv(pcz + scanRadChunks, spacing), b = spacing - sep;
        for (int rx = minR; rx <= maxR; rx++) {
            if (taskId != currentTaskVersion) return;
            for (int rz = minRZ; rz <= maxRZ; rz++) {
                wRng.setLargeFeatureWithSalt(seed, rx, rz, salt);
                int ox = tri ? ((wRng.nextInt(b) + wRng.nextInt(b)) / 2) : wRng.nextInt(b);
                int oz = tri ? ((wRng.nextInt(b) + wRng.nextInt(b)) / 2) : wRng.nextInt(b);
                int cx = rx * spacing + ox, cz = rz * spacing + oz;
                if (outpostLegacyFreq) {
                    wRng.setLargeFeatureSeed(seed, cx >> 4, cz >> 4);
                    wRng.nextInt();
                    if (wRng.nextInt(5) != 0) continue;
                }
                if (excludeWithin10 != null) {
                    boolean blocked = false;
                    for (int i = 0; i < excludeWithin10.size(); i++) {
                        long[] vc = excludeWithin10.get(i);
                        if (Math.abs(vc[0] - cx) <= 10L && Math.abs(vc[1] - cz) <= 10L) { blocked = true; break; }
                    }
                    if (blocked) continue;
                }
                int wx = (cx << 4) + 8, wz = (cz << 4) + 8;
                int checkY = "ancient_city".equals(type) ? -51 : ("trial_chamber".equals(type) ? -30 : 72);
                String biome = sampleBiomeSafe(mc, sampler, cx, cz, wx, checkY, wz);
                if (!biome.isEmpty()) {
                    if (checkY > 0 && isUndergroundBiome(biome)) {
                        String upper = sampleBiomeSafe(mc, sampler, cx, cz, wx, 108, wz);
                        if (!upper.isEmpty() && !isUndergroundBiome(upper)) biome = upper;
                    }
                    if (!isBiomeValidForStructure(type, salt, biome)) continue;
                    if ("monument".equals(type) && sampler != null && !hasOceanSurroundings(sampler, wx, wz)) continue;
                } else if (sampler != null) continue;
                if (recordChunks != null) recordChunks.add(new long[]{cx, cz});
                if (Math.abs(cx - pcx) <= emitRadChunks && Math.abs(cz - pcz) <= emitRadChunks) {
                    out.add(new ClientState.StructurePin(name, type, wx, wz, dim, wKey, true));
                }
            }
        }
    }

    private static String sampleBiomeSafe(Minecraft mc, SeedSampler sampler, int cx, int cz, int wx, int y, int wz) {
        if (sampler != null) return sampler.getBiomeAt(wx, y, wz);
        if (mc.level != null && mc.level.getChunkSource().getChunkNow(cx, cz) != null) {
            try { return mc.level.getBiome(new BlockPos(wx, y, wz)).unwrapKey().map(k -> k.identifier().getPath()).orElse(""); } catch (Throwable ignored) {}
        }
        return "";
    }

    private static boolean isUndergroundBiome(String biome) {
        return "deep_dark".equals(biome) || "dripstone_caves".equals(biome) || "lush_caves".equals(biome) || "ice_caves".equals(biome) || "sulfur_caves".equals(biome);
    }
    private static boolean hasOceanSurroundings(SeedSampler sampler, int wx, int wz) {
        int[][] offsets = {{24, 0}, {-24, 0}, {0, 24}, {0, -24}, {18, 18}, {-18, 18}, {18, -18}, {-18, -18}};
        for (int i = 0; i < offsets.length; i++) { String b = sampler.getBiomeAt(wx + offsets[i][0], 64, wz + offsets[i][1]); if (!b.contains("ocean") && !b.contains("river")) return false; }
        return true;
    }

    private static boolean isBiomeValidForStructure(String type, int salt, String biome) {
        if ("monument".equals(type)) return "deep_ocean".equals(biome) || "deep_cold_ocean".equals(biome) || "deep_lukewarm_ocean".equals(biome) || "deep_frozen_ocean".equals(biome);
        if ("village".equals(type)) return "plains".equals(biome) || "meadow".equals(biome) || "desert".equals(biome) || "savanna".equals(biome) || "taiga".equals(biome) || "snowy_plains".equals(biome);
        if ("outpost".equals(type)) return "desert".equals(biome) || "plains".equals(biome) || "savanna".equals(biome) || "snowy_plains".equals(biome) || "taiga".equals(biome) || "meadow".equals(biome) || "frozen_peaks".equals(biome) || "jagged_peaks".equals(biome) || "stony_peaks".equals(biome) || "snowy_slopes".equals(biome) || "grove".equals(biome) || "cherry_grove".equals(biome) || "dappled_forest".equals(biome);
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
        LegacyRandomSource rng = new LegacyRandomSource(seed);
        double angle = rng.nextDouble() * Math.PI * 2.0;
        int ring = 0, inRing = 0, ringCount = 3;
        for (int i = 0; i < 128; i++) {
            if (taskId != currentTaskVersion) return;
            double dist = 128.0 + (192.0 * ring) + (rng.nextDouble() - 0.5) * 80.0;
            int cx = (int) Math.round(Math.cos(angle) * dist), cz = (int) Math.round(Math.sin(angle) * dist);
            int wx = (cx << 4) + 8, wz = (cz << 4) + 8;
            if (sampler != null) {
                int[] snapped = findStrongholdBiomeSpiral(sampler, wx, wz, rng);
                if (snapped != null) { wx = snapped[0]; wz = snapped[1]; }
            }
            if (Math.abs((wx >> 4) - pcx) <= radChunks && Math.abs((wz >> 4) - pcz) <= radChunks) {
                out.add(new ClientState.StructurePin("Stronghold", "stronghold", wx, wz, dim, wKey, true));
            }
            angle += (Math.PI * 2.0) / Math.max(1, ringCount);
            inRing++;
            if (inRing == ringCount) {
                ring++; inRing = 0;
                ringCount += 2 * ringCount / (ring + 1);
                ringCount = Math.min(ringCount, 128 - (i + 1));
                angle += rng.nextDouble() * Math.PI * 2.0;
            }
        }
    }

    private static int[] findStrongholdBiomeSpiral(SeedSampler sampler, int cx, int cz, LegacyRandomSource rng) {
        int bestX = cx, bestZ = cz, count = 0; boolean found = false;
        for (int r = 0; r <= 112; r += 4) for (int dx = -r; dx <= r; dx += 4) for (int dz = -r; dz <= r; dz += 4) {
            if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
            int x = cx + dx, z = cz + dz; String b = sampler.getBiomeAt(x, 64, z);
            if (b.isEmpty()) continue;
            if (isUndergroundBiome(b)) { String up = sampler.getBiomeAt(x, 108, z); if (!up.isEmpty()) b = up; }
            if (!b.contains("ocean") && !b.contains("river") && !"beach".equals(b) && !"snowy_beach".equals(b) && !"stony_shore".equals(b) && !"deep_dark".equals(b)) {
                count++; if (rng.nextInt(count) == 0) { bestX = x; bestZ = z; found = true; }
            }
        }
        return found ? new int[]{bestX, bestZ} : null;
    }

    private static int biomeToMapColor(String b, String dim) {
        if ("minecraft:the_nether".equals(dim)) { if ("crimson_forest".equals(b)) return 0xFF6B1E25; if ("warped_forest".equals(b)) return 0xFF145954; if ("soul_sand_valley".equals(b)) return 0xFF334857; if ("basalt_deltas".equals(b)) return 0xFF3C404D; return 0xFF4D1E22; }
        if ("minecraft:the_end".equals(dim)) { if ("end_highlands".equals(b) || "end_midlands".equals(b)) return 0xFF5A5438; if ("end_barrens".equals(b) || "small_end_islands".equals(b)) return 0xFF3A362C; return 0xFF0A0912; }
        if (b == null || b.isEmpty()) return 0xFF0E131D;
        if (b.contains("deep_frozen_ocean")) return 0xFF152E52; if (b.contains("deep_cold_ocean")) return 0xFF122C59; if (b.contains("deep_lukewarm_ocean")) return 0xFF123B6B; if (b.contains("deep_") && b.contains("ocean")) return 0xFF112C5E;
        if (b.contains("frozen_ocean")) return 0xFF284F7D; if (b.contains("warm_ocean")) return 0xFF1D6B99; if (b.contains("lukewarm_ocean")) return 0xFF1B578C; if (b.contains("ocean")) return 0xFF1A467D;
        if (b.contains("frozen_river")) return 0xFF48749E; if (b.contains("river")) return 0xFF235C9E; if (b.contains("beach") || b.contains("desert")) return 0xFF9C8954;
        if (b.contains("badlands")) return 0xFF9E5A38; if (b.contains("snow") || b.contains("frozen") || b.contains("ice") || b.contains("jagged_peaks")) return 0xFF8C9EB0;
        if (b.contains("stony")) return 0xFF646975; if (b.contains("cherry")) return 0xFF8C4E6F; if (b.contains("meadow") || b.contains("sunflower")) return 0xFF4E7A38;
        if (b.contains("plains")) return 0xFF447032; if (b.contains("bamboo") || b.contains("jungle")) return 0xFF2B6B28; if (b.contains("pale_garden")) return 0xFF4D544F;
        if (b.contains("dappled")) return 0xFFA85C28;
        if (b.contains("sulfur")) return 0xFF9C9638;
        if (b.contains("ice_caves")) return 0xFF8AB4D8;
        if (b.contains("dark_forest")) return 0xFF274725; if (b.contains("birch")) return 0xFF3E6932; if (b.contains("forest") || b.contains("grove")) return 0xFF315E2B;
        if (b.contains("mangrove") || b.contains("swamp")) return 0xFF304D36; if (b.contains("savanna")) return 0xFF6B6E34; if (b.contains("taiga")) return 0xFF2C543E; if (b.contains("mushroom")) return 0xFF6E4E5E;
        return 0xFF345735;
    }

    private static double hash2(int x, int z) { int h = x * 374761393 + z * 668265263; h = (h ^ (h >>> 13)) * 1274126177; return ((h ^ (h >>> 16)) & 0x7FFFFFFF) / (double) 0x7FFFFFFF; }
    private static double lerpD(double a, double b, double t) { return a + (b - a) * t; }
    private static int clamp255(double v) { return v <= 0.0 ? 0 : (v >= 255.0 ? 255 : (int) Math.round(v)); }

    private static boolean isSlimeChunk(int cx, int cz, long seed) {
        return new Random((seed + (long) (cx * cx * 0x4c1906) + (long) (cx * 0x5ac0db) + (long) (cz * cz) * 0x4307a7L + (long) (cz * 0x5f24f)) ^ 0x3ad8025fL).nextInt(10) == 0;
    }

    private static int sampleShadedPixel(int wx, int wz, boolean showChunkGrid, boolean showSlime, long seed, boolean useSeedBiomeBg) {
        int cx = wx >> 4, cz = wz >> 4;
        long ck = chunkKey(cx, cz);
        int[] cols = CHUNK_PIXELS.get(ck);
        int outCol;
        if (cols == null) {
            Integer sb = useSeedBiomeBg ? SEED_BIOME_CHUNKS.get(ck) : null;
            if (sb != null) { outCol = sb.intValue(); if (showChunkGrid && (((cx + cz) & 1) == 1)) outCol = ClientState.brightenArgb(outCol, 4); }
            else if (!showChunkGrid) outCol = 0xFF0A0D14;
            else outCol = (((cx + cz) & 1) == 0) ? 0xFF0D1018 : 0xFF111520;
        } else {
            int idx = ((wz & 15) << 4) | (wx & 15), argb = cols[idx];
            int[] hgts = CHUNK_HEIGHTS.get(ck);
            if (hgts == null) outCol = argb;
            else {
                int y = hgts[idx], yn = getH(wx, wz - 1, y), yw = getH(wx - 1, wz, y);
                int diff = Math.max(-28, Math.min(28, (y - yn) * 8 + (y - yw) * 5));
                if (diff == 0) outCol = argb;
                else outCol = 0xFF000000 | (clamp255(((argb >> 16) & 0xFF) + diff) << 16) | (clamp255(((argb >> 8) & 0xFF) + diff) << 8) | clamp255((argb & 0xFF) + diff);
            }
        }
        if (showSlime && isSlimeChunk(cx, cz, seed)) {
            outCol = 0xFF000000 | (((((outCol >> 16) & 0xFF) * 65 + 0x22 * 35) / 100) << 16) | (((((outCol >> 8) & 0xFF) * 65 + 0xC5 * 35) / 100) << 8) | (((outCol & 0xFF) * 65 + 0x5E * 35) / 100);
        }
        return outCol;
    }

    private static int getH(int wx, int wz, int defY) { int[] hgts = CHUNK_HEIGHTS.get(chunkKey(wx >> 4, wz >> 4)); return hgts != null ? hgts[((wz & 15) << 4) | (wx & 15)] : defY; }

    private static int[] getMiniMask(boolean circle) {
        if (miniMaskAlpha != null && miniMaskCircle == circle) return miniMaskAlpha;
        int[] mask = new int[MINI_SZ * MINI_SZ];
        double half = MINI_SZ * 0.5, rad = half - 1.2, sqCornerR = 16.0;
        for (int py = 0; py < MINI_SZ; py++) {
            for (int px = 0; px < MINI_SZ; px++) {
                int a = 255;
                if (circle) {
                    double dist = Math.hypot(px + 0.5 - half, py + 0.5 - half);
                    if (dist >= rad + 0.8) a = 0;
                    else if (dist > rad - 0.8) a = Math.max(0, Math.min(255, (int) Math.round((rad + 0.8 - dist) / 1.6 * 255.0)));
                } else {
                    double cxDist = Math.max(0.0, Math.abs(px + 0.5 - half) - (half - sqCornerR));
                    double cyDist = Math.max(0.0, Math.abs(py + 0.5 - half) - (half - sqCornerR));
                    if (cxDist > 0.0 && cyDist > 0.0) {
                        double cDist = Math.hypot(cxDist, cyDist);
                        if (cDist >= sqCornerR + 0.6) a = 0;
                        else if (cDist > sqCornerR - 0.8) a = Math.max(0, Math.min(255, (int) Math.round((sqCornerR + 0.6 - cDist) / 1.4 * 255.0)));
                    }
                }
                mask[py * MINI_SZ + px] = a;
            }
        }
        miniMaskCircle = circle;
        miniMaskAlpha = mask;
        return mask;
    }

    public static void drawMinimap(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int size, boolean circle, double zoom) {
        if (g == null || mc == null || mc.player == null || mc.level == null) return;
        ensureContext(mc);
        double px = mc.player.getX(), pz = mc.player.getZ(); float yaw = mc.player.getYRot();
        int pcx = ((int) Math.floor(px)) >> 4, pcz = ((int) Math.floor(pz)) >> 4;
        String dim = mc.level.dimension().identifier().toString();
        boolean isNether = "minecraft:the_nether".equals(dim);
        int pyPl = mc.player.blockPosition().getY();
        int quickSampled = 0;
        for (int r = 0; r <= 8 && quickSampled < 8; r++) {
            for (int dx = -r; dx <= r && quickSampled < 8; dx++) {
                for (int dz = -r; dz <= r && quickSampled < 8; dz++) {
                    if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                    int cx = pcx + dx, cz = pcz + dz;
                    long ck = chunkKey(cx, cz);
                    if (CHUNK_PIXELS.containsKey(ck)) continue;
                    LevelChunk chunk = mc.level.getChunkSource().getChunkNow(cx, cz);
                    if (chunk != null) {
                        sampleChunk(mc, chunk, cx, cz, isNether, pyPl);
                        quickSampled++;
                    }
                }
            }
        }

        long now = System.currentTimeMillis();
        boolean moved = Math.abs(px - lastMiniX) > 0.35 || Math.abs(pz - lastMiniZ) > 0.35 || Math.abs(yaw - lastMiniYaw) > 1.5F || Math.abs(zoom - lastMiniZoom) > 0.02 || circle != lastMiniCircle;
        if (miniTerrainDirty || (moved && now - lastMiniUploadMs >= 45L) || now - lastMiniUploadMs >= 250L) {
            miniTerrainDirty = false; lastMiniUploadMs = now; lastMiniX = px; lastMiniZ = pz; lastMiniYaw = yaw; lastMiniZoom = zoom; lastMiniCircle = circle;
            try (NativeImage ni = new NativeImage(NativeImage.Format.RGBA, MINI_SZ, MINI_SZ, true)) {
                double blocksPerPx = (128.0 / Math.max(0.5, zoom)) / MINI_SZ;
                double yRad = Math.toRadians(yaw), cosB = Math.cos(yRad) * blocksPerPx, sinB = Math.sin(yRad) * blocksPerPx, half = MINI_SZ * 0.5;
                int[] mask = getMiniMask(circle);
                int cCx = Integer.MIN_VALUE, cCz = Integer.MIN_VALUE;
                int[] cCols = null, cHgts = null;
                Integer cSeedCol = null;
                for (int py = 0; py < MINI_SZ; py++) {
                    double dy = (py + 0.5 - half);
                    double baseWx = px + dy * sinB, baseWz = pz - dy * cosB;
                    int rowOff = py * MINI_SZ;
                    for (int ppx = 0; ppx < MINI_SZ; ppx++) {
                        int alpha = mask[rowOff + ppx];
                        if (alpha == 0) { ni.setPixel(ppx, py, 0); continue; }
                        double dx = (ppx + 0.5 - half);
                        int wx = (int) Math.floor(baseWx - dx * cosB), wz = (int) Math.floor(baseWz - dx * sinB);
                        int cx = wx >> 4, cz = wz >> 4;
                        if (cx != cCx || cz != cCz) {
                            cCx = cx; cCz = cz;
                            long ck = chunkKey(cx, cz);
                            cCols = CHUNK_PIXELS.get(ck);
                            cHgts = cCols != null ? CHUNK_HEIGHTS.get(ck) : null;
                            cSeedCol = cCols == null ? SEED_BIOME_CHUNKS.get(ck) : null;
                        }
                        int pix;
                        if (cCols == null) {
                            pix = cSeedCol != null ? cSeedCol.intValue() : 0xFF0A0D14;
                        } else {
                            int lx = wx & 15, lz = wz & 15, idx = (lz << 4) | lx, argb = cCols[idx];
                            if (cHgts == null) pix = argb;
                            else {
                                int y0 = cHgts[idx];
                                int yn = (lz > 0) ? cHgts[((lz - 1) << 4) | lx] : getH(wx, wz - 1, y0);
                                int yw = (lx > 0) ? cHgts[(lz << 4) | (lx - 1)] : getH(wx - 1, wz, y0);
                                int diff = Math.max(-28, Math.min(28, (y0 - yn) * 8 + (y0 - yw) * 5));
                                if (diff == 0) pix = argb;
                                else pix = 0xFF000000 | (clamp255(((argb >> 16) & 0xFF) + diff) << 16) | (clamp255(((argb >> 8) & 0xFF) + diff) << 8) | clamp255((argb & 0xFF) + diff);
                            }
                        }
                        ni.setPixel(ppx, py, (alpha << 24) | (pix & 0x00FFFFFF));
                    }
                }
                miniTexRes = AetheriaTextures.replace(mc, MINI_TEX, "aetheria_minimap_terrain_hq", ni, true, miniTexRes);
            }
        }
        g.blit(GuiPipeline.TEXTURED, MINI_TEX, x, y, 0.0F, 0.0F, size, size, MINI_SZ, MINI_SZ, MINI_SZ, MINI_SZ, 0xFFFFFFFF);
    }

    public static void drawWorldMap(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h, double centerX, double centerZ, double blocksPerPx) {
        if (g == null || mc == null || mc.level == null) return;
        ensureContext(mc);
        int centerCx = ((int) Math.floor(centerX)) >> 4, centerCz = ((int) Math.floor(centerZ)) >> 4;
        String dim = mc.level.dimension().identifier().toString(), wKey = McBridge.data(mc).worldKey();
        int neededChunkRad = Math.max(112, Math.min(360, (int) Math.ceil((Math.max(w, h) * blocksPerPx) / 32.0) + 24));
        long curVer = ClientState.getSeedVersion();
        boolean seedDirty = (curVer != lastWorldSeedVer);
        if (seedDirty) lastWorldSeedVer = curVer;
        boolean pannedFar = cachedSeedChunkX == Integer.MIN_VALUE || Math.abs((long) centerCx - (long) cachedSeedChunkX) >= 24L || Math.abs((long) centerCz - (long) cachedSeedChunkZ) >= 24L;
        if (!ClientState.hasActiveSeed()) seedDirty = true;
        if (seedDirty || pannedFar) {
            if (seedDirty) {
                SEED_BIOME_CHUNKS.clear();
                clearSeed3dEntries();
                dioramaEpoch++;
                svReady = false;
                synchronized (VIEW_LOCK) { viewReqPending = false; }
            }
            queueSeedStructureWorker(mc, centerCx, centerCz, dim, wKey, seedDirty || pannedFar, neededChunkRad);
        }

        scanLoadedAround(mc, centerCx, centerCz);
        boolean showGrid = ClientConfig.get().getBool("worldmap_chunk_grid", false);
        boolean showSlime = ClientConfig.get().getBool("minimap_slime", false) && ClientState.hasActiveSeed() && "minecraft:overworld".equals(dim);
        long seed = ClientState.getActiveSeed(); boolean hasSeed = ClientState.hasActiveSeed();
        if (hasSeed) queueSeedWorldViewport(mc, centerX, centerZ, blocksPerPx, Math.max(1, w), Math.max(1, h), dim, seed);

        long now = System.currentTimeMillis();
        if (worldTerrainDirty || now - lastWorldUploadMs >= 45L || Math.abs(centerX - lastWmCx) > 0.25 || Math.abs(centerZ - lastWmCz) > 0.25
                || Math.abs(blocksPerPx - lastWmBpp) > 0.005 || showGrid != lastWmGrid || showSlime != lastWmSlime) {
            worldTerrainDirty = false; lastWorldUploadMs = now; lastWmCx = centerX; lastWmCz = centerZ; lastWmBpp = blocksPerPx; lastWmGrid = showGrid; lastWmSlime = showSlime;
            try (NativeImage ni = new NativeImage(NativeImage.Format.RGBA, WORLD_W, WORLD_H, true)) {
                double scaleX = w / (double) WORLD_W, scaleY = h / (double) WORLD_H, halfW = WORLD_W * 0.5, halfH = WORLD_H * 0.5;
                boolean canUseSeedView = hasSeed && svReady && svSeed == seed && dim.equals(svDim) && svBlocksPerPx > 0.0;
                double invSvScaleX = 1.0 / (scaleX * Math.max(0.01, svBlocksPerPx)), invSvScaleY = 1.0 / (scaleY * Math.max(0.01, svBlocksPerPx));
                synchronized (SEED_VIEW_PIXELS) {
                    for (int py = 0; py < WORLD_H; py++) {
                        int wz = (int) Math.floor(centerZ + (py + 0.5 - halfH) * scaleY * blocksPerPx);
                        for (int ppx = 0; ppx < WORLD_W; ppx++) {
                            int wx = (int) Math.floor(centerX + (ppx + 0.5 - halfW) * scaleX * blocksPerPx);
                            int cx = wx >> 4, cz = wz >> 4;
                            int outCol;
                            if (CHUNK_PIXELS.containsKey(chunkKey(cx, cz))) outCol = sampleShadedPixel(wx, wz, showGrid, showSlime, seed, false);
                            else if (canUseSeedView) {
                                int sx = (int) Math.round(halfW + (wx - svCenterX) * invSvScaleX), sy = (int) Math.round(halfH + (wz - svCenterZ) * invSvScaleY);
                                if (sx >= 0 && sx < WORLD_W && sy >= 0 && sy < WORLD_H) {
                                    outCol = SEED_VIEW_PIXELS[sy * WORLD_W + sx];
                                    if (showGrid && (((cx + cz) & 1) == 1)) outCol = ClientState.brightenArgb(outCol, 4);
                                    if (showSlime && isSlimeChunk(cx, cz, seed)) {
                                        outCol = 0xFF000000 | (((((outCol >> 16) & 0xFF) * 65 + 0x22 * 35) / 100) << 16) | (((((outCol >> 8) & 0xFF) * 65 + 0xC5 * 35) / 100) << 8) | (((outCol & 0xFF) * 65 + 0x5E * 35) / 100);
                                    }
                                } else outCol = sampleShadedPixel(wx, wz, showGrid, showSlime, seed, true);
                            } else outCol = sampleShadedPixel(wx, wz, showGrid, showSlime, seed, hasSeed);
                            ni.setPixel(ppx, py, outCol);
                        }
                    }
                }
                worldTexRes = AetheriaTextures.replace(mc, WORLD_TEX, "aetheria_worldmap_terrain_hq", ni, true, worldTexRes);
            }
        }
        g.blit(GuiPipeline.TEXTURED, WORLD_TEX, x, y, 0.0F, 0.0F, w, h, WORLD_W, WORLD_H, WORLD_W, WORLD_H, 0xFFFFFFFF);
    }
}