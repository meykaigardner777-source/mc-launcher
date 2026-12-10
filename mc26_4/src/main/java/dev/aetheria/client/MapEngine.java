package dev.aetheria.client;

import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MapEngine {
    private static final Map<Long, int[]> CHUNK_PIXELS = new ConcurrentHashMap<Long, int[]>();
    private static final Map<Long, int[]> CHUNK_HEIGHTS = new ConcurrentHashMap<Long, int[]>();
    private static final Map<Long, Integer> SEED_BIOME_CHUNKS = new ConcurrentHashMap<Long, Integer>();
    private static final Set<Long> SCANNED_STRUCT_CHUNKS = ConcurrentHashMap.newKeySet();

    private static final ExecutorService SEED_WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "aetheria-seed-worker");
        t.setDaemon(true);
        return t;
    });

    private static String activeCacheKey = "";
    private static long lastTickScanMs = 0L, lastStructUpdateMs = 0L;
    private static volatile long currentTaskVersion = 0L;
    private static int cachedSeedChunkX = Integer.MIN_VALUE, cachedSeedChunkZ = Integer.MIN_VALUE;
    private static String cachedSeedStr = "__unset__";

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
            SEED_BIOME_CHUNKS.clear();
            SCANNED_STRUCT_CHUNKS.clear();
            cachedSeedChunkX = Integer.MIN_VALUE;
            cachedSeedChunkZ = Integer.MIN_VALUE;
            cachedSeedStr = "__unset__";
            ClientState.markSeedDirty();
        }
    }

    public static void tick(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return;
        ensureContext(mc);

        if (ClientState.consumeMapCacheDirty()) {
            CHUNK_PIXELS.clear();
            CHUNK_HEIGHTS.clear();
            SEED_BIOME_CHUNKS.clear();
            SCANNED_STRUCT_CHUNKS.clear();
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
            if (dirty) SEED_BIOME_CHUNKS.clear();
            queueSeedStructureWorker(mc, pcx, pcz, dim, wKey, dirty);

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
                    if (!CHUNK_PIXELS.containsKey(ck)) {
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
                    if (CHUNK_PIXELS.containsKey(ck)) continue;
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
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minY = mc.level.getMinY();
        int maxY = minY + mc.level.getHeight() - 1;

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
                int rgb = 0x1E222A;
                boolean isWater = false;
                int waterDepth = 0;
                int floorLimit = (y <= minY + 1) ? minY : Math.max(minY, y - 48);

                for (int yy = y; yy >= floorLimit; yy--) {
                    pos.set(wx, yy, wz);
                    BlockState st = chunk.getBlockState(pos);
                    if (st.isAir()) continue;
                    MapColor mcCol = st.getMapColor(mc.level, pos);
                    if (mcCol == null || mcCol.col == 0) continue;
                    rgb = mcCol.col;
                    y = yy;
                    if (!st.getFluidState().isEmpty() && st.getFluidState().is(FluidTags.WATER)) {
                        isWater = true;
                        for (int d = 1; d <= 10 && yy - d >= minY; d++) {
                            pos.set(wx, yy - d, wz);
                            if (chunk.getBlockState(pos).getFluidState().isEmpty()) break;
                            waterDepth++;
                        }
                    }
                    break;
                }

                if (isWater) {
                    int base = rgb;
                    int r = (base >> 16) & 0xFF, g = (base >> 8) & 0xFF, b = base & 0xFF;
                    float factor = Math.max(0.45F, 1.05F - waterDepth * 0.055F);
                    rgb = (Math.min(255, Math.round(r * factor)) << 16)
                        | (Math.min(255, Math.round(g * factor)) << 8)
                        | Math.min(255, Math.round(b * Math.min(1.1F, factor + 0.14F)));
                }

                int idx = (lz << 4) | lx;
                cols[idx] = 0xFF000000 | (rgb & 0x00FFFFFF);
                hgts[idx] = y;
            }
        }
        long ck = chunkKey(cx, cz);
        CHUNK_PIXELS.put(ck, cols);
        CHUNK_HEIGHTS.put(ck, hgts);
        if (CHUNK_PIXELS.size() > 8000) {
            Iterator<Long> it = CHUNK_PIXELS.keySet().iterator();
            for (int k = 0; k < 600 && it.hasNext(); k++) {
                Long rm = it.next();
                it.remove();
                CHUNK_HEIGHTS.remove(rm);
            }
        }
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

    private static void queueSeedStructureWorker(Minecraft mc, int pcx, int pcz, String dim, String wKey, boolean force) {
        Long seedObj = resolveSeed(mc, wKey);
        if (seedObj == null) {
            ClientState.setActiveSeed(0L, false);
            ClientState.setSeedStructures(Collections.<ClientState.StructurePin>emptyList());
            cachedSeedStr = "";
            return;
        }
        long seed = seedObj.longValue();
        ClientState.setActiveSeed(seed, true);

        String seedTag = seed + "|" + dim + "|" + wKey;
        if (!force && seedTag.equals(cachedSeedStr) && cachedSeedChunkX != Integer.MIN_VALUE
                && Math.abs((long) pcx - (long) cachedSeedChunkX) < 18L
                && Math.abs((long) pcz - (long) cachedSeedChunkZ) < 18L) {
            return;
        }
        cachedSeedStr = seedTag;
        cachedSeedChunkX = pcx;
        cachedSeedChunkZ = pcz;

        final long taskId = ++currentTaskVersion;
        final int targetPcx = pcx;
        final int targetPcz = pcz;
        final String targetDim = dim;
        final String targetWKey = wKey;
        final Minecraft mcInstance = mc;

        SEED_WORKER.submit(() -> {
            try {
                List<ClientState.StructurePin> results = calculateStructuresAsync(mcInstance, seed, targetPcx, targetPcz, targetDim, targetWKey, taskId);
                if (taskId == currentTaskVersion && results != null) {
                    ClientState.setSeedStructures(results);
                }
            } catch (Throwable ignored) {}
        });
    }

    private static List<ClientState.StructurePin> calculateStructuresAsync(Minecraft mc, long seed, int pcx, int pcz, String dim, String wKey, long taskId) {
        List<ClientState.StructurePin> out = new ArrayList<ClientState.StructurePin>();
        int radiusChunks = 112;

        if ("minecraft:overworld".equals(dim)) {
            List<long[]> validVillageChunks = new ArrayList<long[]>();
            addVerifiedStructure(mc, out, seed, pcx, pcz, radiusChunks, 34, 8, 10387312, false, "Village", "village", dim, wKey, taskId, validVillageChunks, null, false);
            addVerifiedStructure(mc, out, seed, pcx, pcz, radiusChunks, 32, 5, 10387313, true, "Ocean Monument", "monument", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, seed, pcx, pcz, radiusChunks, 32, 8, 165745296, false, "Pillager Outpost", "outpost", dim, wKey, taskId, null, validVillageChunks, true);
            addVerifiedStructure(mc, out, seed, pcx, pcz, radiusChunks, 80, 20, 10387319, true, "Woodland Mansion", "mansion", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, seed, pcx, pcz, radiusChunks, 34, 12, 94251327, false, "Trial Chamber", "trial_chamber", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, seed, pcx, pcz, radiusChunks, 24, 8, 20083232, false, "Ancient City", "ancient_city", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, seed, pcx, pcz, radiusChunks, 40, 15, 34222645, false, "Ruined Portal", "portal", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, seed, pcx, pcz, radiusChunks, 32, 8, 14357617, false, "Desert Pyramid", "temple", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, seed, pcx, pcz, radiusChunks, 32, 8, 14357618, false, "Igloo", "temple", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, seed, pcx, pcz, radiusChunks, 32, 8, 14357619, false, "Jungle Temple", "temple", dim, wKey, taskId, null, null, false);
            addVerifiedStructure(mc, out, seed, pcx, pcz, radiusChunks, 32, 8, 14357620, false, "Swamp Hut", "temple", dim, wKey, taskId, null, null, false);
            addStrongholds(out, seed, pcx, pcz, radiusChunks, dim, wKey, taskId);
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
                        out.add(new ClientState.StructurePin("End City", "end_city", wx, wz, dim, wKey, true));
                    }
                }
            }
        }
        return out;
    }

    private static void addVerifiedStructure(Minecraft mc, List<ClientState.StructurePin> out,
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
                    Random fRng = new Random((long) ((cx >> 4) ^ ((cz >> 4) << 4)) ^ seed);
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
                String biome = sampleBiomeSafe(mc, cx, cz, wx, checkY, wz);
                if (!biome.isEmpty()) {
                    if (!isBiomeValidForStructure(type, salt, biome)) continue;
                }

                if (recordChunks != null) recordChunks.add(new long[]{cx, cz});
                out.add(new ClientState.StructurePin(name, type, wx, wz, dim, wKey, true));
            }
        }
    }

    private static String sampleBiomeSafe(Minecraft mc, int cx, int cz, int wx, int y, int wz) {
        if (mc.level != null && mc.level.getChunkSource().getChunkNow(cx, cz) != null) {
            try {
                return mc.level.getBiome(new BlockPos(wx, y, wz)).unwrapKey().map(k -> k.identifier().getPath()).orElse("");
            } catch (Throwable ignored) {}
        }
        return "";
    }

    private static boolean isBiomeValidForStructure(String type, int salt, String biome) {
        if ("monument".equals(type)) return biome.contains("ocean");
        if ("village".equals(type)) return "plains".equals(biome) || "meadow".equals(biome) || "desert".equals(biome) || "savanna".equals(biome) || "taiga".equals(biome) || "snowy_plains".equals(biome);
        if ("outpost".equals(type)) return !biome.contains("ocean") && !"deep_dark".equals(biome);
        if ("mansion".equals(type)) return "dark_forest".equals(biome) || "pale_garden".equals(biome);
        if ("ancient_city".equals(type)) return "deep_dark".equals(biome);
        if ("trial_chamber".equals(type)) return !"deep_dark".equals(biome);
        if ("portal".equals(type)) return true;
        if (salt == 14357617) return "desert".equals(biome);
        if (salt == 14357618) return "snowy_plains".equals(biome) || "snowy_taiga".equals(biome) || "snowy_slopes".equals(biome);
        if (salt == 14357619) return "jungle".equals(biome) || "bamboo_jungle".equals(biome);
        if (salt == 14357620) return "swamp".equals(biome);
        return true;
    }

    private static void addStrongholds(List<ClientState.StructurePin> out, long seed, int pcx, int pcz, int radChunks, String dim, String wKey, long taskId) {
        Random rng = new Random(seed);
        double angle = rng.nextDouble() * Math.PI * 2.0;
        int ring = 0, inRing = 0, ringCount = 3;
        for (int i = 0; i < 128; i++) {
            if (taskId != currentTaskVersion) return;
            double dist = 128.0 + (192.0 * ring) + (rng.nextDouble() - 0.5) * 80.0;
            int cx = (int) Math.round(Math.cos(angle) * dist);
            int cz = (int) Math.round(Math.sin(angle) * dist);
            int wx = (cx << 4) + 8, wz = (cz << 4) + 8;

            if (Math.abs((wx >> 4) - pcx) <= radChunks && Math.abs((wz >> 4) - pcz) <= radChunks) {
                out.add(new ClientState.StructurePin("Stronghold", "stronghold", wx, wz, dim, wKey, true));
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
                if (showChunkGrid && (((cx + cz) & 1) == 1)) {
                    outCol = ClientState.brightenArgb(outCol, 4);
                }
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
                if (diff == 0) {
                    outCol = argb;
                } else {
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
        double px = mc.player.getX(), pz = mc.player.getZ();
        float yaw = mc.player.getYRot();

        double blocksPerPx = (128.0 / Math.max(0.5, zoom)) / size;
        double yRad = Math.toRadians(yaw), cosY = Math.cos(yRad), sinY = Math.sin(yRad);
        double half = size * 0.5;
        double rad = half - 1.2;

        int step = Math.max(2, size / 48);
        for (int py = 0; py < size; py += step) {
            double dy = (py + step * 0.5 - half) * blocksPerPx;
            for (int ppx = 0; ppx < size; ppx += step) {
                if (circle && Math.hypot(ppx + step * 0.5 - half, py + step * 0.5 - half) >= rad) continue;
                double dx = (ppx + step * 0.5 - half) * blocksPerPx;
                int wx = (int) Math.floor(px - dx * cosY + dy * sinY);
                int wz = (int) Math.floor(pz - dx * sinY - dy * cosY);
                int pix = sampleShadedPixel(wx, wz, false, false, 0L, true);
                g.fill(x + ppx, y + py, x + Math.min(size, ppx + step), y + Math.min(size, py + step), pix);
            }
        }
    }

    public static void drawWorldMap(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h, double centerX, double centerZ, double blocksPerPx) {
        if (g == null || mc == null || mc.level == null) return;
        ensureContext(mc);
        int centerCx = ((int) Math.floor(centerX)) >> 4;
        int centerCz = ((int) Math.floor(centerZ)) >> 4;
        String dim = mc.level.dimension().identifier().toString();
        String wKey = McBridge.data(mc).worldKey();

        boolean seedDirty = ClientState.consumeSeedDirty();
        boolean pannedFar = cachedSeedChunkX == Integer.MIN_VALUE
            || Math.abs((long) centerCx - (long) cachedSeedChunkX) >= 24L
            || Math.abs((long) centerCz - (long) cachedSeedChunkZ) >= 24L;
        if (seedDirty || pannedFar) {
            if (seedDirty) SEED_BIOME_CHUNKS.clear();
            queueSeedStructureWorker(mc, centerCx, centerCz, dim, wKey, seedDirty || pannedFar);
        }

        scanLoadedAround(mc, centerCx, centerCz);
        boolean showGrid = ClientConfig.get().getBool("worldmap_chunk_grid", false);
        boolean showSlime = ClientConfig.get().getBool("minimap_slime", false) && ClientState.hasActiveSeed()
                && "minecraft:overworld".equals(dim);
        long seed = ClientState.getActiveSeed();
        boolean hasSeed = ClientState.hasActiveSeed();

        int step = Math.max(3, Math.min(6, (int) Math.round(blocksPerPx * 3.0)));
        double halfW = w * 0.5, halfH = h * 0.5;

        for (int py = 0; py < h; py += step) {
            int wz = (int) Math.floor(centerZ + (py + step * 0.5 - halfH) * blocksPerPx);
            for (int ppx = 0; ppx < w; ppx += step) {
                int wx = (int) Math.floor(centerX + (ppx + step * 0.5 - halfW) * blocksPerPx);
                int pix = sampleShadedPixel(wx, wz, showGrid, showSlime, seed, hasSeed);
                g.fill(x + ppx, y + py, x + Math.min(w, ppx + step), y + Math.min(h, py + step), pix);
            }
        }
    }
}