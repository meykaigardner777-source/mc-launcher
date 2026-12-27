package dev.aetheria.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.aetheria.client.common.ClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStream;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

public final class DioramaEngine {
    public static final int MAX_LAYERS = 4;

    private static final List<BlockVisual> PALETTE = new ArrayList<BlockVisual>();
    private static final Map<String, Short> PALETTE_MAP = new ConcurrentHashMap<String, Short>();

    private static final Identifier TEX_ID = Identifier.fromNamespaceAndPath("aetheria", "diorama_3d_hq");
    private static TextureResources dioramaRes = null;
    private static int texW = 0, texH = 0;
    private static int[] colorBuf = new int[0];
    private static float[] depthBuf = new float[0];
    private static float[] projDataBuf = new float[0];
    private static int[] projMetaBuf = new int[0];

    private static double lastTx = 1e9, lastTy = 1e9, lastTz = 1e9, lastYaw = 999, lastPitch = 999, lastDist = -1;
    private static int lastLightMode = -1, lastRenderW = 0, lastRenderH = 0, lastCutawayY = Integer.MAX_VALUE;
    private static long lastRenderMs = 0L;
    private static volatile boolean dirtyFlag = true;

    public static final class BlockVisual {
        public final String name;
        public final int[] topTex;
        public final int[] sideTex;
        public final int tintMode; // 0=none, 1=top-biome, 2=all-biome
        public final boolean translucent;
        public final boolean emissive;
        BlockVisual(String name, int[] topTex, int[] sideTex, int tintMode, boolean translucent, boolean emissive) {
            this.name = name; this.topTex = topTex; this.sideTex = sideTex;
            this.tintMode = tintMode; this.translucent = translucent; this.emissive = emissive;
        }
    }

    public static final class Chunk3D {
        public final byte[] layerCount = new byte[256];
        public final short[] topY = new short[256 * MAX_LAYERS];
        public final short[] botY = new short[256 * MAX_LAYERS];
        public final short[] matId = new short[256 * MAX_LAYERS];
        public final byte[] light = new byte[256 * MAX_LAYERS];
        public final short[] waterTopY = new short[256];
        public final byte[] waterDepth = new byte[256];
        public final int[] biomeTint = new int[256];
        public final boolean fromLoaded;
        public volatile ChunkMesh mesh = null;

        public Chunk3D(boolean fromLoaded) {
            this.fromLoaded = fromLoaded;
            Arrays.fill(waterTopY, Short.MIN_VALUE);
            Arrays.fill(biomeTint, 0xFF79C05A);
        }

        public void addLayer(int idx, int tY, int bY, short mat, int blkLight) {
            int cnt = layerCount[idx] & 0xFF;
            if (cnt >= MAX_LAYERS) return;
            int off = idx * MAX_LAYERS + cnt;
            topY[off] = (short) tY;
            botY[off] = (short) bY;
            matId[off] = mat;
            light[off] = (byte) Math.max(0, Math.min(15, blkLight));
            layerCount[idx] = (byte) (cnt + 1);
        }

        public int primaryTopY(int idx) {
            int cnt = layerCount[idx] & 0xFF;
            return cnt > 0 ? topY[idx * MAX_LAYERS] : Short.MIN_VALUE;
        }

        public int lowestTopY(int idx) {
            int cnt = layerCount[idx] & 0xFF;
            return cnt > 0 ? topY[idx * MAX_LAYERS + (cnt - 1)] : Short.MIN_VALUE;
        }

        public short primaryMat(int idx) {
            int cnt = layerCount[idx] & 0xFF;
            return cnt > 0 ? matId[idx * MAX_LAYERS] : 0;
        }

        public int occludingTopAt(int idx, int targetTopY) {
            int cnt = layerCount[idx] & 0xFF;
            for (int li = 0; li < cnt; li++) {
                int off = idx * MAX_LAYERS + li;
                if (topY[off] >= targetTopY && botY[off] <= targetTopY) return topY[off];
            }
            return lowestTopY(idx);
        }
    }

    public static final class ChunkMesh {
        public final int quadCount;
        public final float[] verts;
        public final int[] meta;
        ChunkMesh(int quadCount, float[] verts, int[] meta) {
            this.quadCount = quadCount; this.verts = verts; this.meta = meta;
        }
    }

    static {
        PALETTE.add(new BlockVisual("Air", new int[256], new int[256], 0, false, false));
    }

    private DioramaEngine() {}

    public static void markDirty() { dirtyFlag = true; }

    public static synchronized short getOrRegisterBlock(Minecraft mc, String path, int fallbackRgb) {
        if (path == null || path.isEmpty() || "air".equals(path) || "cave_air".equals(path) || "void_air".equals(path)) return 0;
        String key = path + "|" + (fallbackRgb & 0xFFFFFF);
        Short existing = PALETTE_MAP.get(key);
        if (existing != null) return existing.shortValue();
        if (PALETTE.size() >= 4096) return 1;

        String cleanName = prettifyName(path);
        boolean trans = "water".equals(path) || path.contains("glass") || path.equals("ice");
        boolean emis = path.contains("lava") || path.contains("glowstone") || path.contains("lantern")
                || path.contains("torch") || path.contains("sea_lantern") || path.contains("shroomlight") || path.contains("jack_o_lantern");
        int tintMode = 0;
        if ("grass_block".equals(path)) tintMode = 1;
        else if (path.contains("leaves") && !path.contains("cherry") && !path.contains("azalea")) tintMode = 2;

        int[] top = resolveSprite16(mc, path, true, fallbackRgb);
        int[] side = resolveSprite16(mc, path, false, fallbackRgb);
        short id = (short) PALETTE.size();
        PALETTE.add(new BlockVisual(cleanName, top, side, tintMode, trans, emis));
        PALETTE_MAP.put(key, Short.valueOf(id));
        return id;
    }

    public static synchronized void snapshotPaletteInto(List<BlockVisual> dest) { dest.clear(); dest.addAll(PALETTE); }
    public static String matName(int matId) {
        return (matId >= 0 && matId < PALETTE.size()) ? PALETTE.get(matId).name : "Terrain";
    }

    private static String prettifyName(String path) {
        StringBuilder sb = new StringBuilder();
        for (String p : path.split("_")) {
            if (!p.isEmpty()) sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1)).append(' ');
        }
        return sb.toString().trim();
    }

    private static int[] resolveSprite16(Minecraft mc, String path, boolean topFace, int fallbackRgb) {
        List<String> candidates = new ArrayList<String>();
        if ("grass_block".equals(path)) {
            candidates.add(topFace ? "grass_block_top" : "grass_block_side");
        } else if ("podzol".equals(path) || "mycelium".equals(path) || "dirt_path".equals(path)
                || "crimson_nylium".equals(path) || "warped_nylium".equals(path)) {
            candidates.add(topFace ? (path + "_top") : (path + "_side"));
        } else if ("water".equals(path) || "lava".equals(path)) {
            candidates.add(path + "_still");
        } else if ("snow".equals(path) || "snow_block".equals(path)) {
            candidates.add("snow");
        } else {
            String base = stripShapeSuffix(path);
            if (topFace) {
                candidates.add(path + "_top");
                candidates.add(base + "_top");
            } else {
                candidates.add(path + "_side");
                candidates.add(base + "_side");
                candidates.add(path + "_front");
                candidates.add(base + "_front");
            }
            candidates.add(path);
            candidates.add(base);
            if (base.endsWith("_wood")) candidates.add(base.substring(0, base.length() - 5) + "_log");
            if (path.contains("stair") || path.contains("slab") || path.contains("wall") || path.contains("fence")) {
                candidates.add(base + "_planks");
                candidates.add(base + "s");
            }
        }
        if (mc != null) {
            for (int i = 0; i < candidates.size(); i++) {
                int[] tex = tryReadTex(mc, candidates.get(i), fallbackRgb);
                if (tex != null) return tex;
            }
        }
        int[] fb = new int[256];
        int base = fallbackRgb != 0 ? fallbackRgb : 0x7D7D7D;
        for (int i = 0; i < 256; i++) {
            int n = ((i * 73856093 ^ (i >> 4) * 19349663) & 15) - 8;
            int r = clamp255(((base >> 16) & 0xFF) + n);
            int g = clamp255(((base >> 8) & 0xFF) + n);
            int b = clamp255((base & 0xFF) + n);
            fb[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
        }
        return fb;
    }

    private static String stripShapeSuffix(String p) {
        String[] sfx = {"_stairs", "_slab", "_wall", "_fence_gate", "_fence", "_button", "_pressure_plate", "_door", "_trapdoor"};
        for (String s : sfx) if (p.endsWith(s)) return p.substring(0, p.length() - s.length());
        return p;
    }

    private static int[] tryReadTex(Minecraft mc, String name, int fallbackRgb) {
        try {
            Identifier id = Identifier.fromNamespaceAndPath("minecraft", "textures/block/" + name + ".png");
            Optional<Resource> res = mc.getResourceManager().getResource(id);
            if (res.isEmpty()) return null;
            try (InputStream is = res.get().open(); NativeImage ni = NativeImage.read(is)) {
                int w = Math.max(1, ni.getWidth()), h = Math.max(1, ni.getHeight());
                int frameH = Math.min(h, w);
                int[] out = new int[256];
                for (int py = 0; py < 16; py++) {
                    int sy = Math.min(frameH - 1, (py * frameH) / 16);
                    for (int px = 0; px < 16; px++) {
                        int sx = Math.min(w - 1, (px * w) / 16);
                        int argb = ni.getPixel(sx, sy);
                        int a = (argb >>> 24) & 0xFF;
                        if (a < 25) argb = 0xFF000000 | (fallbackRgb & 0x00FFFFFF);
                        out[py * 16 + px] = argb | 0xFF000000;
                    }
                }
                return out;
            }
        } catch (Throwable ignored) { return null; }
    }

    public static ChunkMesh buildChunkMesh(Chunk3D ch, int cx, int cz) {
        return buildChunkMesh(ch, cx, cz, null, null, null, null);
    }

    public static ChunkMesh buildChunkMesh(Chunk3D ch, int cx, int cz, Chunk3D chN, Chunk3D chS, Chunk3D chW, Chunk3D chE) { return buildChunkMesh(ch, cx, cz, chN, chS, chW, chE, Integer.MAX_VALUE); }
    public static ChunkMesh buildChunkMesh(Chunk3D ch, int cx, int cz, Chunk3D chN, Chunk3D chS, Chunk3D chW, Chunk3D chE, int cutawayY) {
        int baseX = cx << 4, baseZ = cz << 4;
        int cap = 1600;
        float[] verts = new float[cap * 12];
        int[] meta = new int[cap * 4];
        int q = 0;

        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int idx = (lz << 4) | lx;
                int wx = baseX + lx, wz = baseZ + lz;
                int cnt = ch.layerCount[idx] & 0xFF;
                int tint = ch.biomeTint[idx];

                for (int li = 0; li < cnt; li++) {
                    int off = idx * MAX_LAYERS + li;
                    int tY = Math.min(ch.topY[off], cutawayY);
                    int bY = ch.botY[off];
                    short mId = ch.matId[off];
                    if (mId <= 0 || tY < bY) continue;
                    int blkL = ch.light[off] & 0xFF;
                    int ao = 256;
                    if (li == 0) {
                        for (int ox = -1; ox <= 1; ox++) {
                            for (int oz = -1; oz <= 1; oz++) {
                                if (ox == 0 && oz == 0) continue;
                                int nx = lx + ox, nz = lz + oz;
                                int nh = Short.MIN_VALUE;
                                if (nx >= 0 && nx < 16 && nz >= 0 && nz < 16) nh = ch.primaryTopY((nz << 4) | nx);
                                else if (nz < 0 && nx >= 0 && nx < 16 && chN != null) nh = chN.primaryTopY((15 << 4) | nx);
                                else if (nz >= 16 && nx >= 0 && nx < 16 && chS != null) nh = chS.primaryTopY(nx);
                                else if (nx < 0 && nz >= 0 && nz < 16 && chW != null) nh = chW.primaryTopY((nz << 4) | 15);
                                else if (nx >= 16 && nz >= 0 && nz < 16 && chE != null) nh = chE.primaryTopY(nz << 4);
                                if (nh > tY) ao -= 14;
                            }
                        }
                        if (ao < 164) ao = 164;
                    }
                    int packedLightAo = (blkL & 0xF) | (ao << 4);

                    if (q >= cap) { cap *= 2; verts = Arrays.copyOf(verts, cap * 12); meta = Arrays.copyOf(meta, cap * 4); }
                    putQuad(verts, meta, q++, wx, tY + 1, wz + 1, wx + 1, tY + 1, wz + 1, wx + 1, tY + 1, wz, wx, tY + 1, wz, mId, 0, tint, packedLightAo);

                    if (li < cnt - 1 || bY > tY - 24) {
                        if (q >= cap) { cap *= 2; verts = Arrays.copyOf(verts, cap * 12); meta = Arrays.copyOf(meta, cap * 4); }
                        putQuad(verts, meta, q++, wx, bY, wz, wx + 1, bY, wz, wx + 1, bY, wz + 1, wx, bY, wz + 1, mId, 1, tint, packedLightAo);
                    }

                    // Watertight neighbor lookups across chunk borders
                    int nN = (lz > 0) ? Math.min(cutawayY, ch.occludingTopAt(((lz - 1) << 4) | lx, tY))
                                      : (chN != null ? Math.min(cutawayY, chN.occludingTopAt((15 << 4) | lx, tY)) : Integer.MIN_VALUE);
                    int nS = (lz < 15) ? Math.min(cutawayY, ch.occludingTopAt(((lz + 1) << 4) | lx, tY))
                                       : (chS != null ? Math.min(cutawayY, chS.occludingTopAt(lx, tY)) : Integer.MIN_VALUE);
                    int nW = (lx > 0) ? Math.min(cutawayY, ch.occludingTopAt((lz << 4) | (lx - 1), tY))
                                      : (chW != null ? Math.min(cutawayY, chW.occludingTopAt((lz << 4) | 15, tY)) : Integer.MIN_VALUE);
                    int nE = (lx < 15) ? Math.min(cutawayY, ch.occludingTopAt((lz << 4) | (lx + 1), tY))
                                       : (chE != null ? Math.min(cutawayY, chE.occludingTopAt(lz << 4, tY)) : Integer.MIN_VALUE);

                    if (nN < tY) {
                        int yb = Math.max(bY, nN == Integer.MIN_VALUE ? bY : (nN + 1));
                        if (yb <= tY) {
                            if (q >= cap) { cap *= 2; verts = Arrays.copyOf(verts, cap * 12); meta = Arrays.copyOf(meta, cap * 4); }
                            putQuad(verts, meta, q++, wx, yb, wz, wx + 1, yb, wz, wx + 1, tY + 1, wz, wx, tY + 1, wz, mId, 2, tint, (blkL & 0xF) | (232 << 4));
                        }
                    }
                    if (nS < tY) {
                        int yb = Math.max(bY, nS == Integer.MIN_VALUE ? bY : (nS + 1));
                        if (yb <= tY) {
                            if (q >= cap) { cap *= 2; verts = Arrays.copyOf(verts, cap * 12); meta = Arrays.copyOf(meta, cap * 4); }
                            putQuad(verts, meta, q++, wx + 1, yb, wz + 1, wx, yb, wz + 1, wx, tY + 1, wz + 1, wx + 1, tY + 1, wz + 1, mId, 3, tint, (blkL & 0xF) | (232 << 4));
                        }
                    }
                    if (nW < tY) {
                        int yb = Math.max(bY, nW == Integer.MIN_VALUE ? bY : (nW + 1));
                        if (yb <= tY) {
                            if (q >= cap) { cap *= 2; verts = Arrays.copyOf(verts, cap * 12); meta = Arrays.copyOf(meta, cap * 4); }
                            putQuad(verts, meta, q++, wx, yb, wz + 1, wx, yb, wz, wx, tY + 1, wz, wx, tY + 1, wz + 1, mId, 4, tint, (blkL & 0xF) | (232 << 4));
                        }
                    }
                    if (nE < tY) {
                        int yb = Math.max(bY, nE == Integer.MIN_VALUE ? bY : (nE + 1));
                        if (yb <= tY) {
                            if (q >= cap) { cap *= 2; verts = Arrays.copyOf(verts, cap * 12); meta = Arrays.copyOf(meta, cap * 4); }
                            putQuad(verts, meta, q++, wx + 1, yb, wz, wx + 1, yb, wz + 1, wx + 1, tY + 1, wz + 1, wx + 1, tY + 1, wz, mId, 5, tint, (blkL & 0xF) | (232 << 4));
                        }
                    }
                }

                int wy = ch.waterTopY[idx];
                if (wy > Short.MIN_VALUE && wy <= cutawayY) {
                    if (q >= cap) { cap *= 2; verts = Arrays.copyOf(verts, cap * 12); meta = Arrays.copyOf(meta, cap * 4); }
                    short wMat = MapEngine.waterMatId();
                    putQuad(verts, meta, q++, wx, wy + 0.88F, wz + 1, wx + 1, wy + 0.88F, wz + 1, wx + 1, wy + 0.88F, wz, wx, wy + 0.88F, wz, wMat, 6, tint, ch.waterDepth[idx] & 0xFF);
                }
            }
        }
        return new ChunkMesh(q, Arrays.copyOf(verts, q * 12), Arrays.copyOf(meta, q * 4));
    }

    private static void putQuad(float[] v, int[] m, int q,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                float x2, float y2, float z2, float x3, float y3, float z3,
                                int mat, int face, int tint, int extra) {
        int vi = q * 12;
        v[vi] = x0; v[vi + 1] = y0; v[vi + 2] = z0;
        v[vi + 3] = x1; v[vi + 4] = y1; v[vi + 5] = z1;
        v[vi + 6] = x2; v[vi + 7] = y2; v[vi + 8] = z2;
        v[vi + 9] = x3; v[vi + 10] = y3; v[vi + 11] = z3;
        int mi = q * 4;
        m[mi] = mat; m[mi + 1] = face; m[mi + 2] = tint; m[mi + 3] = extra;
    }

            private static void ensureTex(Minecraft mc, int guiW, int guiH) {
        if (mc == null) return;
        int fbW = mc.getWindow() != null ? mc.getWindow().getWidth() : guiW;
        int fbH = mc.getWindow() != null ? mc.getWindow().getHeight() : guiH;
        int w = Math.max(480, Math.min(960, fbW));
        int h = Math.max(270, Math.min(540, fbH));
        if (dioramaRes != null && texW == w && texH == h) return;
        texW = w; texH = h;
        colorBuf = new int[w * h];
        depthBuf = new float[w * h];
        dirtyFlag = true;
    }

    private static void uploadColorBuf(Minecraft mc) {
        try (NativeImage ni = new NativeImage(NativeImage.Format.RGBA, texW, texH, true)) {
            for (int py = 0; py < texH; py++) {
                int row = py * texW;
                for (int px = 0; px < texW; px++) ni.setPixel(px, py, colorBuf[row + px]);
            }
            dioramaRes = AetheriaTextures.replace(mc, TEX_ID, "aetheria_diorama_3d_hq", ni, false, dioramaRes);
        }
    }

    private static void uploadColorBuf(Minecraft mc) {
        try (NativeImage ni = new NativeImage(NativeImage.Format.RGBA, texW, texH, true)) {
            for (int py = 0; py < texH; py++) {
                int row = py * texW;
                for (int px = 0; px < texW; px++) ni.setPixel(px, py, colorBuf[row + px]);
            }
            dioramaRes = AetheriaTextures.replace(mc, TEX_ID, "aetheria_diorama_3d_hq", ni, false, dioramaRes);
        }
    }

    public static boolean draw(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h, double targetX, double targetY, double targetZ, double yawDeg, double pitchDeg, double distance, double fovDeg, int lightMode, boolean moving) {
        return draw(g, mc, x, y, w, h, targetX, targetY, targetZ, yawDeg, pitchDeg, distance, fovDeg, lightMode, moving, Integer.MAX_VALUE);
    }
    public static boolean draw(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h,
                               double targetX, double targetY, double targetZ,
                               double yawDeg, double pitchDeg, double distance, double fovDeg,
                               int lightMode, boolean moving, int cutawayY) {
        if (g == null || mc == null || mc.level == null) return false;
        ensureTex(mc, w, h);

        long now = System.currentTimeMillis();
        boolean camChanged = dirtyFlag
                || Math.abs(targetX - lastTx) > 0.03 || Math.abs(targetY - lastTy) > 0.03
                || Math.abs(targetZ - lastTz) > 0.03 || Math.abs(yawDeg - lastYaw) > 0.05
                || Math.abs(pitchDeg - lastPitch) > 0.05 || Math.abs(distance - lastDist) > 0.04
                || lightMode != lastLightMode || cutawayY != lastCutawayY || texW != lastRenderW || texH != lastRenderH;

        if (camChanged && (now - lastRenderMs >= 14L)) {
            dirtyFlag = false;
            lastTx = targetX; lastTy = targetY; lastTz = targetZ;
            lastYaw = yawDeg; lastPitch = pitchDeg; lastDist = distance;
            lastLightMode = lightMode; boolean sliceChanged = (cutawayY != lastCutawayY); lastCutawayY = cutawayY;
            lastRenderW = texW; lastRenderH = texH;
            lastRenderMs = now;

            renderRasterized(mc, texW, texH, targetX, targetY, targetZ, yawDeg, pitchDeg, distance, fovDeg, lightMode, cutawayY, sliceChanged);
            uploadColorBuf(mc);
        }

        if (dioramaRes != null) g.blit(GuiPipeline.TEXTURED, TEX_ID, x, y, 0.0F, 0.0F, w, h, texW, texH, texW, texH, 0xFFFFFFFF);
        return true;
    }

    private static void renderRasterized(Minecraft mc, int rw, int rh,
                                         double targetX, double targetY, double targetZ,
                                         double yawDeg, double pitchDeg, double distance, double fovDeg, int lightMode, int cutawayY, boolean sliceChanged) {
        String dim = mc.level.dimension().identifier().toString();
        boolean isNether = "minecraft:the_nether".equals(dim);
        boolean isEnd = "minecraft:the_end".equals(dim);

        int tcx = ((int) Math.floor(targetX)) >> 4;
        int tcz = ((int) Math.floor(targetZ)) >> 4;
        int chunkRad = Math.max(8, Math.min(20, (int) Math.ceil(distance / 10.0) + 5));
        MapEngine.prefetchDioramaArea(mc, tcx, tcz, chunkRad);

        int effLight = lightMode;
        if (effLight == 0) {
            long tod = mc.level.getOverworldClockTime() % 24000L;
            if (tod >= 12000L && tod < 13800L) effLight = 2;
            else if (tod >= 13800L && tod < 22800L) effLight = 3;
            else effLight = 1;
        }

        int skyTop = isNether ? 0xFF280A0C : (isEnd ? 0xFF070510 : (effLight == 2 ? 0xFF1E1B4B : (effLight == 3 ? 0xFF050818 : 0xFF2B67D9)));
        int skyHor = isNether ? 0xFF52181B : (isEnd ? 0xFF1A1030 : (effLight == 2 ? 0xFFFB923C : (effLight == 3 ? 0xFF172554 : 0xFF9AC8FC)));
        double sunBri = isNether ? 0.45 : (isEnd ? 0.52 : (effLight == 2 ? 0.85 : (effLight == 3 ? 0.24 : 0.78)));
        double ambBri = isNether ? 0.58 : (isEnd ? 0.52 : (effLight == 2 ? 0.42 : (effLight == 3 ? 0.26 : 0.56)));

        double yr = Math.toRadians(yawDeg), pr = Math.toRadians(pitchDeg);
        float fx = (float) (Math.sin(yr) * Math.cos(pr)), fy = (float) (-Math.sin(pr)), fz = (float) (-Math.cos(yr) * Math.cos(pr));
        float rx = (float) Math.cos(yr), rz = (float) Math.sin(yr);
        float ux = (float) (Math.sin(yr) * Math.sin(pr)), uy = (float) Math.cos(pr), uz = (float) (-Math.cos(yr) * Math.sin(pr));

        float camX = (float) (targetX - fx * distance);
        float camY = (float) (targetY - fy * distance);
        float camZ = (float) (targetZ - fz * distance);

        float tanHalf = (float) Math.tan(Math.toRadians(fovDeg) * 0.5);
        float aspect = rw / (float) rh;
        float projX = (rw * 0.5F) / (tanHalf * aspect);
        float projY = (rh * 0.5F) / tanHalf;
        float halfW = rw * 0.5F, halfH = rh * 0.5F;
        float frustumMargin = 165.0F;

        List<ChunkMesh> meshes = new ArrayList<ChunkMesh>();
        int totalQuads = 0;
        for (int dz = -chunkRad; dz <= chunkRad; dz++) {
            for (int dx = -chunkRad; dx <= chunkRad; dx++) {
                int cx = tcx + dx, cz = tcz + dz;
                float cdx = (cx * 16 + 8.0F) - camX;
                float cdy = (float) targetY - camY;
                float cdz = (cz * 16 + 8.0F) - camZ;
                float cFwd = cdx * fx + cdy * fy + cdz * fz;
                if (cFwd < -64.0F) continue;
                float cRight = Math.abs(cdx * rx + cdz * rz);
                if (cFwd > 16.0F && cRight > cFwd * tanHalf * aspect + frustumMargin) continue;

                Chunk3D ch = MapEngine.getChunk3D(mc, cx, cz);
                if (ch == null) continue;
                ChunkMesh m = ch.mesh;
                if (m == null || sliceChanged) {
                    m = buildChunkMesh(ch, cx, cz,
                        MapEngine.peekChunk3D(cx, cz - 1),
                        MapEngine.peekChunk3D(cx, cz + 1),
                        MapEngine.peekChunk3D(cx - 1, cz),
                        MapEngine.peekChunk3D(cx + 1, cz), cutawayY);
                    ch.mesh = m;
                }
                if (m.quadCount > 0) { meshes.add(m); totalQuads += m.quadCount; }
            }
        }

        for (int py = 0; py < rh; py++) {
            float t = (float) Math.pow(py / (float) Math.max(1, rh - 1), 1.6);
            int rowCol = ClientState.lerpColor(skyTop, skyHor, t);
            int row = py * rw;
            Arrays.fill(colorBuf, row, row + rw, rowCol);
            Arrays.fill(depthBuf, row, row + rw, Float.MAX_VALUE);
        }
        if (totalQuads == 0) return;

        if (projDataBuf.length < totalQuads * 16) { int nq = Math.max(totalQuads, 4096); projDataBuf = new float[nq * 16]; projMetaBuf = new int[nq * 4]; }
        final float[] pData = projDataBuf;
        final int[] pMeta = projMetaBuf;
        int pqCount = 0;

        for (int mi = 0; mi < meshes.size(); mi++) {
            ChunkMesh cm = meshes.get(mi);
            float[] v = cm.verts;
            int[] mt = cm.meta;
            for (int q = 0; q < cm.quadCount; q++) {
                int mOff = q * 4;
                int face = mt[mOff + 1];
                int vi = q * 12;

                // Fast backface culling before projecting 4 vertices
                if ((face == 0 || face == 6) && camY <= v[vi + 1]) continue;
                if (face == 1 && camY >= v[vi + 1]) continue;
                if (face == 2 && camZ >= v[vi + 2]) continue;
                if (face == 3 && camZ <= v[vi + 2]) continue;
                if (face == 4 && camX >= v[vi]) continue;
                if (face == 5 && camX <= v[vi]) continue;

                float dx0 = v[vi] - camX, dy0 = v[vi + 1] - camY, dz0 = v[vi + 2] - camZ;
                float cz0 = dx0 * fx + dy0 * fy + dz0 * fz;
                float dx1 = v[vi + 3] - camX, dy1 = v[vi + 4] - camY, dz1 = v[vi + 5] - camZ;
                float cz1 = dx1 * fx + dy1 * fy + dz1 * fz;
                float dx2 = v[vi + 6] - camX, dy2 = v[vi + 7] - camY, dz2 = v[vi + 8] - camZ;
                float cz2 = dx2 * fx + dy2 * fy + dz2 * fz;
                float dx3 = v[vi + 9] - camX, dy3 = v[vi + 10] - camY, dz3 = v[vi + 11] - camZ;
                float cz3 = dx3 * fx + dy3 * fy + dz3 * fz;

                                if (cz0 <= 0.28F && cz1 <= 0.28F && cz2 <= 0.28F && cz3 <= 0.28F) continue;
                if (cz0 < 0.28F || cz1 < 0.28F || cz2 < 0.28F || cz3 < 0.28F) {
                    float[] qx = {dx0, dx1, dx2, dx3}, qy = {dy0, dy1, dy2, dy3}, qz = {dz0, dz1, dz2, dz3}, qcz = {cz0, cz1, cz2, cz3};
                    for (int k = 0; k < 4; k++) {
                        if (qcz[k] >= 0.28F) continue;
                        int nb = (qcz[(k + 1) & 3] >= qcz[(k + 3) & 3]) ? ((k + 1) & 3) : ((k + 3) & 3);
                        if (qcz[nb] < 0.28F) nb = (k + 2) & 3;
                        float denom = Math.max(0.001F, qcz[nb] - qcz[k]);
                        float tt = (0.28F - qcz[k]) / denom;
                        qx[k] += (qx[nb] - qx[k]) * tt; qy[k] += (qy[nb] - qy[k]) * tt; qz[k] += (qz[nb] - qz[k]) * tt;
                        qcz[k] = 0.28F;
                    }
                    dx0 = qx[0]; dy0 = qy[0]; dz0 = qz[0]; cz0 = qcz[0];
                    dx1 = qx[1]; dy1 = qy[1]; dz1 = qz[1]; cz1 = qcz[1];
                    dx2 = qx[2]; dy2 = qy[2]; dz2 = qz[2]; cz2 = qcz[2];
                    dx3 = qx[3]; dy3 = qy[3]; dz3 = qz[3]; cz3 = qcz[3];
                }
                float iz0 = 1.0F / cz0, iz1 = 1.0F / cz1, iz2 = 1.0F / cz2, iz3 = 1.0F / cz3;
                float sx0 = halfW + (dx0 * rx + dz0 * rz) * projX * iz0;
                float sy0 = halfH - (dx0 * ux + dy0 * uy + dz0 * uz) * projY * iz0;
                float sx1 = halfW + (dx1 * rx + dz1 * rz) * projX * iz1;
                float sy1 = halfH - (dx1 * ux + dy1 * uy + dz1 * uz) * projY * iz1;
                float sx2 = halfW + (dx2 * rx + dz2 * rz) * projX * iz2;
                float sy2 = halfH - (dx2 * ux + dy2 * uy + dz2 * uz) * projY * iz2;
                float sx3 = halfW + (dx3 * rx + dz3 * rz) * projX * iz3;
                float sy3 = halfH - (dx3 * ux + dy3 * uy + dz3 * uz) * projY * iz3;

                float minX = Math.min(Math.min(sx0, sx1), Math.min(sx2, sx3));
                float maxX = Math.max(Math.max(sx0, sx1), Math.max(sx2, sx3));
                float minY = Math.min(Math.min(sy0, sy1), Math.min(sy2, sy3));
                float maxY = Math.max(Math.max(sy0, sy1), Math.max(sy2, sy3));
                if (maxX < 0 || minX >= rw || maxY < 0 || minY >= rh) continue;

                int pi = pqCount * 16;
                pData[pi] = sx0; pData[pi + 1] = sy0; pData[pi + 2] = iz0;
                pData[pi + 3] = sx1; pData[pi + 4] = sy1; pData[pi + 5] = iz1;
                pData[pi + 6] = sx2; pData[pi + 7] = sy2; pData[pi + 8] = iz2;
                pData[pi + 9] = sx3; pData[pi + 10] = sy3; pData[pi + 11] = iz3;
                pData[pi + 12] = minY; pData[pi + 13] = maxY; pData[pi + 14] = minX; pData[pi + 15] = maxX;

                int pmo = pqCount * 4;
                pMeta[pmo] = mt[mOff]; pMeta[pmo + 1] = face; pMeta[pmo + 2] = mt[mOff + 2]; pMeta[pmo + 3] = mt[mOff + 3];
                pqCount++;
            }
        }

        final int fCount = pqCount;
        final double fSunBri = sunBri, fAmbBri = ambBri;
        final int fEffLight = effLight;
        final int strips = Math.max(4, Math.min(16, Runtime.getRuntime().availableProcessors() * 2));

        IntStream.range(0, strips).parallel().forEach(s -> {
            int yStart = (s * rh) / strips;
            int yEnd = ((s + 1) * rh) / strips;
            for (int q = 0; q < fCount; q++) {
                int pi = q * 16, pmo = q * 4;
                if (pMeta[pmo + 1] == 6) continue;
                if (pData[pi + 13] < yStart || pData[pi + 12] >= yEnd) continue;
                rasterizeQuad(pData, pi, pMeta[pmo], pMeta[pmo + 1], pMeta[pmo + 2], pMeta[pmo + 3], rw, yStart, yEnd, fSunBri, fAmbBri, fEffLight, false);
            }
            for (int q = 0; q < fCount; q++) {
                int pi = q * 16, pmo = q * 4;
                if (pMeta[pmo + 1] != 6) continue;
                if (pData[pi + 13] < yStart || pData[pi + 12] >= yEnd) continue;
                rasterizeQuad(pData, pi, pMeta[pmo], 6, pMeta[pmo + 2], pMeta[pmo + 3], rw, yStart, yEnd, fSunBri, fAmbBri, fEffLight, true);
            }
        });
    }

    private static void rasterizeQuad(float[] p, int pi, int matId, int face, int tint, int extra,
                                      int rw, int yStart, int yEnd, double sunBri, double ambBri, int effLight, boolean isWater) {
        BlockVisual vis = (matId >= 0 && matId < PALETTE.size()) ? PALETTE.get(matId) : PALETTE.get(0);
        int[] tex = (face <= 1 || face == 6) ? vis.topTex : vis.sideTex;

        double shade;
        if (vis.emissive) shade = 1.05;
        else if (face == 0) shade = ambBri + sunBri * 0.95;
        else if (face == 1) shade = ambBri * 0.65;
        else if (face == 2 || face == 3) shade = (ambBri + sunBri * 0.55) * 0.82;
        else if (face == 6) shade = (ambBri + sunBri * 0.75) * Math.max(0.45, 1.0 - extra * 0.055);
        else shade = (ambBri + sunBri * 0.45) * 0.74;

        int blkL = extra & 0xF, ao = (extra >> 4) & 0x1FF;
        if (!isWater && !vis.emissive) {
            if (ao > 0) shade *= (ao / 256.0);
            if (blkL > 1) shade += (blkL / 15.0) * (effLight == 3 ? 0.90 : 0.40);
        }
        int shade256 = Math.max(24, Math.min(340, (int) Math.round(shade * 256.0)));
        boolean applyTint = !isWater && (vis.tintMode == 2 || (vis.tintMode == 1 && face == 0));
        int tr = (tint >> 16) & 0xFF, tg = (tint >> 8) & 0xFF, tb = tint & 0xFF;
        float wAlpha = isWater ? Math.max(0.42F, Math.min(0.84F, 0.36F + extra * 0.07F)) : 0.0F;

        rasterizeTri(p[pi], p[pi+1], p[pi+2], 0, 1, p[pi+3], p[pi+4], p[pi+5], 1, 1, p[pi+6], p[pi+7], p[pi+8], 1, 0,
                tex, applyTint, tr, tg, tb, shade256, isWater, wAlpha, rw, yStart, yEnd);
        rasterizeTri(p[pi], p[pi+1], p[pi+2], 0, 1, p[pi+6], p[pi+7], p[pi+8], 1, 0, p[pi+9], p[pi+10], p[pi+11], 0, 0,
                tex, applyTint, tr, tg, tb, shade256, isWater, wAlpha, rw, yStart, yEnd);
    }

    private static void rasterizeTri(float x0, float y0, float iz0, float u0, float v0,
                                     float x1, float y1, float iz1, float u1, float v1,
                                     float x2, float y2, float iz2, float u2, float v2,
                                     int[] tex, boolean applyTint, int tr, int tg, int tb, int shade256,
                                     boolean isWater, float wAlpha, int rw, int yStart, int yEnd) {
        float area = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0);
        if (Math.abs(area) < 0.05F) return;
        float invArea = 1.0F / area;

        int minX = Math.max(0, (int) Math.floor(Math.min(x0, Math.min(x1, x2))));
        int maxX = Math.min(rw - 1, (int) Math.ceil(Math.max(x0, Math.max(x1, x2))));
        int minY = Math.max(yStart, (int) Math.floor(Math.min(y0, Math.min(y1, y2))));
        int maxY = Math.min(yEnd - 1, (int) Math.ceil(Math.max(y0, Math.max(y1, y2))));
        if (minX > maxX || minY > maxY) return;

        float uw0 = u0 * iz0, vw0 = v0 * iz0;
        float uw1 = u1 * iz1, vw1 = v1 * iz1;
        float uw2 = u2 * iz2, vw2 = v2 * iz2;

        float e0dx = y1 - y2, e0dy = x2 - x1;
        float e1dx = y2 - y0, e1dy = x0 - x2;
        float e2dx = y0 - y1, e2dy = x1 - x0;

        float s0 = e0dx * invArea, s1 = e1dx * invArea, s2 = e2dx * invArea;
        for (int py = minY; py <= maxY; py++) {
            float cy = py + 0.5F;
            float cx0 = minX + 0.5F;
            float b0 = ((cx0 - x1) * e0dx + (cy - y1) * e0dy) * invArea;
            float b1 = ((cx0 - x2) * e1dx + (cy - y2) * e1dy) * invArea;
            float b2 = ((cx0 - x0) * e2dx + (cy - y0) * e2dy) * invArea;

            int rMinX = minX, rMaxX = maxX;
            if (s0 > 1e-6F) rMinX = Math.max(rMinX, minX + (int) Math.ceil((-0.002F - b0) / s0));
            else if (s0 < -1e-6F) rMaxX = Math.min(rMaxX, minX + (int) Math.floor((-0.002F - b0) / s0));
            else if (b0 < -0.002F) continue;

            if (s1 > 1e-6F) rMinX = Math.max(rMinX, minX + (int) Math.ceil((-0.002F - b1) / s1));
            else if (s1 < -1e-6F) rMaxX = Math.min(rMaxX, minX + (int) Math.floor((-0.002F - b1) / s1));
            else if (b1 < -0.002F) continue;

            if (s2 > 1e-6F) rMinX = Math.max(rMinX, minX + (int) Math.ceil((-0.002F - b2) / s2));
            else if (s2 < -1e-6F) rMaxX = Math.min(rMaxX, minX + (int) Math.floor((-0.002F - b2) / s2));
            else if (b2 < -0.002F) continue;

            if (rMinX > rMaxX) continue;
            int stepShift = rMinX - minX;
            b0 += s0 * stepShift; b1 += s1 * stepShift; b2 += s2 * stepShift;
            int row = py * rw;

            if (isWater) {
                for (int px = rMinX; px <= rMaxX; px++) {
                    float iz = b0 * iz0 + b1 * iz1 + b2 * iz2;
                    float z = 1.0F / Math.max(1e-5F, iz);
                    int pIdx = row + px;
                    if (z < depthBuf[pIdx]) {
                        float u = (b0 * uw0 + b1 * uw1 + b2 * uw2) * z;
                        float v = (b0 * vw0 + b1 * vw1 + b2 * vw2) * z;
                        int tx = Math.max(0, Math.min(15, (int) (u * 15.99F)));
                        int ty = Math.max(0, Math.min(15, (int) (v * 15.99F)));
                        int col = tex[(ty << 4) | tx];
                        int r = Math.min(255, (((col >> 16) & 0xFF) * shade256) >> 8);
                        int g = Math.min(255, (((col >> 8) & 0xFF) * shade256) >> 8);
                        int b = Math.min(255, ((col & 0xFF) * shade256) >> 8);
                        colorBuf[pIdx] = ClientState.lerpColor(colorBuf[pIdx], 0xFF000000 | (r << 16) | (g << 8) | b, wAlpha);
                    }
                    b0 += s0; b1 += s1; b2 += s2;
                }
            } else if (applyTint) {
                for (int px = rMinX; px <= rMaxX; px++) {
                    float iz = b0 * iz0 + b1 * iz1 + b2 * iz2;
                    float z = 1.0F / Math.max(1e-5F, iz);
                    int pIdx = row + px;
                    if (z < depthBuf[pIdx]) {
                        depthBuf[pIdx] = z;
                        float u = (b0 * uw0 + b1 * uw1 + b2 * uw2) * z;
                        float v = (b0 * vw0 + b1 * vw1 + b2 * vw2) * z;
                        int tx = Math.max(0, Math.min(15, (int) (u * 15.99F)));
                        int ty = Math.max(0, Math.min(15, (int) (v * 15.99F)));
                        int col = tex[(ty << 4) | tx];
                        int r = Math.min(255, (((((col >> 16) & 0xFF) * tr) >> 8) * shade256) >> 8);
                        int g = Math.min(255, (((((col >> 8) & 0xFF) * tg) >> 8) * shade256) >> 8);
                        int b = Math.min(255, (((((col & 0xFF) * tb) >> 8) * shade256) >> 8));
                        colorBuf[pIdx] = 0xFF000000 | (r << 16) | (g << 8) | b;
                    }
                    b0 += s0; b1 += s1; b2 += s2;
                }
            } else {
                for (int px = rMinX; px <= rMaxX; px++) {
                    float iz = b0 * iz0 + b1 * iz1 + b2 * iz2;
                    float z = 1.0F / Math.max(1e-5F, iz);
                    int pIdx = row + px;
                    if (z < depthBuf[pIdx]) {
                        depthBuf[pIdx] = z;
                        float u = (b0 * uw0 + b1 * uw1 + b2 * uw2) * z;
                        float v = (b0 * vw0 + b1 * vw1 + b2 * vw2) * z;
                        int tx = Math.max(0, Math.min(15, (int) (u * 15.99F)));
                        int ty = Math.max(0, Math.min(15, (int) (v * 15.99F)));
                        int col = tex[(ty << 4) | tx];
                        int r = Math.min(255, (((col >> 16) & 0xFF) * shade256) >> 8);
                        int g = Math.min(255, (((col >> 8) & 0xFF) * shade256) >> 8);
                        int b = Math.min(255, ((col & 0xFF) * shade256) >> 8);
                        colorBuf[pIdx] = 0xFF000000 | (r << 16) | (g << 8) | b;
                    }
                    b0 += s0; b1 += s1; b2 += s2;
                }
            }
        }
    }
    public static int[] pickBlock(Minecraft mc, int sw, int sh, int mx, int my,
                                  double targetX, double targetY, double targetZ,
                                  double yawDeg, double pitchDeg, double distance, double fovDeg) {
        if (mc == null || mc.level == null) return null;
        double yr = Math.toRadians(yawDeg), pr = Math.toRadians(pitchDeg);
        double fx = Math.sin(yr) * Math.cos(pr), fy = -Math.sin(pr), fz = -Math.cos(yr) * Math.cos(pr);
        double rx = Math.cos(yr), rz = Math.sin(yr);
        double ux = Math.sin(yr) * Math.sin(pr), uy = Math.cos(pr), uz = -Math.cos(yr) * Math.sin(pr);

        double ox = targetX - fx * distance, oy = targetY - fy * distance, oz = targetZ - fz * distance;
        double tanHalf = Math.tan(Math.toRadians(fovDeg) * 0.5);
        double aspect = sw / (double) Math.max(1, sh);
        double ndcX = 2.0 * (mx / (double) Math.max(1, sw)) - 1.0;
        double ndcY = 1.0 - 2.0 * (my / (double) Math.max(1, sh));

        double dx = fx + rx * (ndcX * tanHalf * aspect) + ux * (ndcY * tanHalf);
        double dy = fy + uy * (ndcY * tanHalf);
        double dz = fz + rz * (ndcX * tanHalf * aspect) + uz * (ndcY * tanHalf);
        double invL = 1.0 / Math.sqrt(dx * dx + dy * dy + dz * dz);
        dx *= invL; dy *= invL; dz *= invL;

        int wx = (int) Math.floor(ox), wz = (int) Math.floor(oz);
        int stepX = dx >= 0 ? 1 : -1, stepZ = dz >= 0 ? 1 : -1;
        double tDeltaX = Math.abs(dx) < 1e-6 ? 1e9 : Math.abs(1.0 / dx);
        double tDeltaZ = Math.abs(dz) < 1e-6 ? 1e9 : Math.abs(1.0 / dz);
        double tMaxX = dx >= 0 ? ((wx + 1.0 - ox) * tDeltaX) : ((ox - wx) * tDeltaX);
        double tMaxZ = dz >= 0 ? ((wz + 1.0 - oz) * tDeltaZ) : ((oz - wz) * tDeltaZ);

        double curT = 0.0, maxDist = Math.max(360.0, distance * 3.5 + 160.0);
        for (int step = 0; step < 560; step++) {
            double nextT = Math.min(tMaxX, tMaxZ);
            if (curT > maxDist) break;
            Chunk3D ch = MapEngine.getChunk3D(mc, wx >> 4, wz >> 4);
            if (ch != null) {
                int idx = ((wz & 15) << 4) | (wx & 15);
                double yMin = Math.min(oy + dy * curT, oy + dy * nextT);
                double yMax = Math.max(oy + dy * curT, oy + dy * nextT);
                int cnt = ch.layerCount[idx] & 0xFF;
                for (int li = 0; li < cnt; li++) {
                    int off = idx * MAX_LAYERS + li;
                    int tY = ch.topY[off], bY = ch.botY[off];
                    short mId = ch.matId[off];
                    if (mId > 0 && yMin <= tY + 1 && yMax >= bY) {
                        int hy = Math.max(bY, Math.min(tY, (int) Math.floor(oy + dy * curT)));
                        return new int[]{wx, hy, wz, mId};
                    }
                }
            }
            if (tMaxX < tMaxZ) { curT = tMaxX; tMaxX += tDeltaX; wx += stepX; }
            else { curT = tMaxZ; tMaxZ += tDeltaZ; wz += stepZ; }
        }
        return null;
    }

    public static boolean drawScene(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h,
                                    Map<Long, Chunk3D> sceneChunks, List<BlockVisual> scenePalette, String dim,
                                    double targetX, double targetY, double targetZ,
                                    double yawDeg, double pitchDeg, double distance, double fovDeg,
                                    int lightMode, boolean includePlayer, float playerYawDeg) {
        if (g == null || mc == null || sceneChunks == null || sceneChunks.isEmpty()) return false;
        ensureTex(mc, w, h);

        long now = System.currentTimeMillis();
        boolean camChanged = dirtyFlag || Math.abs(targetX - lastTx) > 0.02 || Math.abs(targetY - lastTy) > 0.02
                || Math.abs(targetZ - lastTz) > 0.02 || Math.abs(yawDeg - lastYaw) > 0.04
                || Math.abs(pitchDeg - lastPitch) > 0.04 || Math.abs(distance - lastDist) > 0.04
                || lightMode != lastLightMode || texW != lastRenderW || texH != lastRenderH;

        if (camChanged && (now - lastRenderMs >= 16L)) {
            dirtyFlag = false;
            lastTx = targetX; lastTy = targetY; lastTz = targetZ;
            lastYaw = yawDeg; lastPitch = pitchDeg; lastDist = distance;
            lastLightMode = lightMode; lastRenderW = texW; lastRenderH = texH;
            lastRenderMs = now;

            List<BlockVisual> pal = (scenePalette != null && !scenePalette.isEmpty()) ? scenePalette : PALETTE;
            renderSceneInternal(mc, texW, texH, sceneChunks, pal, dim, targetX, targetY, targetZ, yawDeg, pitchDeg, distance, fovDeg, lightMode, includePlayer, playerYawDeg);
            uploadColorBuf(mc);
        }
        if (dioramaRes != null) g.blit(GuiPipeline.TEXTURED, TEX_ID, x, y, 0.0F, 0.0F, w, h, texW, texH, texW, texH, 0xFFFFFFFF);
        return true;
    }

    private static void renderSceneInternal(Minecraft mc, int rw, int rh,
                                            Map<Long, Chunk3D> sceneChunks, List<BlockVisual> pal, String dim,
                                            double targetX, double targetY, double targetZ,
                                            double yawDeg, double pitchDeg, double distance, double fovDeg,
                                            int lightMode, boolean includePlayer, float playerYawDeg) {
        boolean isNether = "minecraft:the_nether".equals(dim), isEnd = "minecraft:the_end".equals(dim);
        int effLight = lightMode <= 0 ? 1 : lightMode;
        int skyTop = isNether ? 0xFF280A0C : (isEnd ? 0xFF070510 : (effLight == 2 ? 0xFF1E1B4B : (effLight == 3 ? 0xFF050818 : 0xFF2B67D9)));
        int skyHor = isNether ? 0xFF52181B : (isEnd ? 0xFF1A1030 : (effLight == 2 ? 0xFFFB923C : (effLight == 3 ? 0xFF172554 : 0xFF9AC8FC)));
        double sunBri = isNether ? 0.45 : (isEnd ? 0.52 : (effLight == 2 ? 0.85 : (effLight == 3 ? 0.24 : 0.78)));
        double ambBri = isNether ? 0.58 : (isEnd ? 0.52 : (effLight == 2 ? 0.42 : (effLight == 3 ? 0.26 : 0.56)));

        double yr = Math.toRadians(yawDeg), pr = Math.toRadians(pitchDeg);
        float fx = (float) (Math.sin(yr) * Math.cos(pr)), fy = (float) (-Math.sin(pr)), fz = (float) (-Math.cos(yr) * Math.cos(pr));
        float rx = (float) Math.cos(yr), rz = (float) Math.sin(yr);
        float ux = (float) (Math.sin(yr) * Math.sin(pr)), uy = (float) Math.cos(pr), uz = (float) (-Math.cos(yr) * Math.sin(pr));
        float camX = (float) (targetX - fx * distance), camY = (float) (targetY - fy * distance), camZ = (float) (targetZ - fz * distance);
        float tanHalf = (float) Math.tan(Math.toRadians(fovDeg) * 0.5), aspect = rw / (float) rh;
        float projX = (rw * 0.5F) / (tanHalf * aspect), projY = (rh * 0.5F) / tanHalf, halfW = rw * 0.5F, halfH = rh * 0.5F;

        for (int py = 0; py < rh; py++) {
            int rowCol = ClientState.lerpColor(skyTop, skyHor, (float) Math.pow(py / (float) Math.max(1, rh - 1), 1.6));
            int row = py * rw;
            Arrays.fill(colorBuf, row, row + rw, rowCol);
            Arrays.fill(depthBuf, row, row + rw, Float.MAX_VALUE);
        }

        List<ChunkMesh> meshes = new ArrayList<ChunkMesh>();
        int totalQuads = 0;
        for (Map.Entry<Long, Chunk3D> e : sceneChunks.entrySet()) {
            long ck = e.getKey().longValue();
            int cx = (int) (ck >> 32), cz = (int) ck;
            Chunk3D ch = e.getValue();
            if (ch.mesh == null) {
                ch.mesh = buildChunkMesh(ch, cx, cz,
                    sceneChunks.get(Long.valueOf((((long) cx) << 32) | ((cz - 1) & 0xFFFFFFFFL))),
                    sceneChunks.get(Long.valueOf((((long) cx) << 32) | ((cz + 1) & 0xFFFFFFFFL))),
                    sceneChunks.get(Long.valueOf((((long) (cx - 1)) << 32) | (cz & 0xFFFFFFFFL))),
                    sceneChunks.get(Long.valueOf((((long) (cx + 1)) << 32) | (cz & 0xFFFFFFFFL))));
            }
            if (ch.mesh.quadCount > 0) { meshes.add(ch.mesh); totalQuads += ch.mesh.quadCount; }
        }
        if (totalQuads > 0) {
            if (projDataBuf.length < totalQuads * 16) { int nq = Math.max(totalQuads, 4096); projDataBuf = new float[nq * 16]; projMetaBuf = new int[nq * 4]; }
            final float[] pData = projDataBuf;
            final int[] pMeta = projMetaBuf;
            int pqCount = 0;
            for (int mi = 0; mi < meshes.size(); mi++) {
                ChunkMesh cm = meshes.get(mi); float[] v = cm.verts; int[] mt = cm.meta;
                for (int q = 0; q < cm.quadCount; q++) {
                    int mOff = q * 4;
                    int face = mt[mOff + 1];
                    int vi = q * 12;
                    if ((face == 0 || face == 6) && camY <= v[vi + 1]) continue;
                    if (face == 1 && camY >= v[vi + 1]) continue;
                    if (face == 2 && camZ >= v[vi + 2]) continue;
                    if (face == 3 && camZ <= v[vi + 2]) continue;
                    if (face == 4 && camX >= v[vi]) continue;
                    if (face == 5 && camX <= v[vi]) continue;

                    float dx0 = v[vi] - camX, dy0 = v[vi + 1] - camY, dz0 = v[vi + 2] - camZ, cz0 = dx0 * fx + dy0 * fy + dz0 * fz;
                    float dx1 = v[vi + 3] - camX, dy1 = v[vi + 4] - camY, dz1 = v[vi + 5] - camZ, cz1 = dx1 * fx + dy1 * fy + dz1 * fz;
                    float dx2 = v[vi + 6] - camX, dy2 = v[vi + 7] - camY, dz2 = v[vi + 8] - camZ, cz2 = dx2 * fx + dy2 * fy + dz2 * fz;
                    float dx3 = v[vi + 9] - camX, dy3 = v[vi + 10] - camY, dz3 = v[vi + 11] - camZ, cz3 = dx3 * fx + dy3 * fy + dz3 * fz;
                                    if (cz0 <= 0.28F && cz1 <= 0.28F && cz2 <= 0.28F && cz3 <= 0.28F) continue;
                if (cz0 < 0.28F || cz1 < 0.28F || cz2 < 0.28F || cz3 < 0.28F) {
                    float[] qx = {dx0, dx1, dx2, dx3}, qy = {dy0, dy1, dy2, dy3}, qz = {dz0, dz1, dz2, dz3}, qcz = {cz0, cz1, cz2, cz3};
                    for (int k = 0; k < 4; k++) {
                        if (qcz[k] >= 0.28F) continue;
                        int nb = (qcz[(k + 1) & 3] >= qcz[(k + 3) & 3]) ? ((k + 1) & 3) : ((k + 3) & 3);
                        if (qcz[nb] < 0.28F) nb = (k + 2) & 3;
                        float denom = Math.max(0.001F, qcz[nb] - qcz[k]);
                        float tt = (0.28F - qcz[k]) / denom;
                        qx[k] += (qx[nb] - qx[k]) * tt; qy[k] += (qy[nb] - qy[k]) * tt; qz[k] += (qz[nb] - qz[k]) * tt;
                        qcz[k] = 0.28F;
                    }
                    dx0 = qx[0]; dy0 = qy[0]; dz0 = qz[0]; cz0 = qcz[0];
                    dx1 = qx[1]; dy1 = qy[1]; dz1 = qz[1]; cz1 = qcz[1];
                    dx2 = qx[2]; dy2 = qy[2]; dz2 = qz[2]; cz2 = qcz[2];
                    dx3 = qx[3]; dy3 = qy[3]; dz3 = qz[3]; cz3 = qcz[3];
                }
                float iz0 = 1.0F / cz0, iz1 = 1.0F / cz1, iz2 = 1.0F / cz2, iz3 = 1.0F / cz3;
                    float sx0 = halfW + (dx0 * rx + dz0 * rz) * projX * iz0, sy0 = halfH - (dx0 * ux + dy0 * uy + dz0 * uz) * projY * iz0;
                    float sx1 = halfW + (dx1 * rx + dz1 * rz) * projX * iz1, sy1 = halfH - (dx1 * ux + dy1 * uy + dz1 * uz) * projY * iz1;
                    float sx2 = halfW + (dx2 * rx + dz2 * rz) * projX * iz2, sy2 = halfH - (dx2 * ux + dy2 * uy + dz2 * uz) * projY * iz2;
                    float sx3 = halfW + (dx3 * rx + dz3 * rz) * projX * iz3, sy3 = halfH - (dx3 * ux + dy3 * uy + dz3 * uz) * projY * iz3;
                    float minX = Math.min(Math.min(sx0, sx1), Math.min(sx2, sx3)), maxX = Math.max(Math.max(sx0, sx1), Math.max(sx2, sx3));
                    float minY = Math.min(Math.min(sy0, sy1), Math.min(sy2, sy3)), maxY = Math.max(Math.max(sy0, sy1), Math.max(sy2, sy3));
                    if (maxX < 0 || minX >= rw || maxY < 0 || minY >= rh) continue;
                    int pi = pqCount * 16;
                    pData[pi] = sx0; pData[pi+1] = sy0; pData[pi+2] = iz0; pData[pi+3] = sx1; pData[pi+4] = sy1; pData[pi+5] = iz1;
                    pData[pi+6] = sx2; pData[pi+7] = sy2; pData[pi+8] = iz2; pData[pi+9] = sx3; pData[pi+10] = sy3; pData[pi+11] = iz3;
                    pData[pi+12] = minY; pData[pi+13] = maxY; pData[pi+14] = minX; pData[pi+15] = maxX;
                    int pmo = pqCount * 4;
                    pMeta[pmo] = mt[mOff]; pMeta[pmo+1] = face; pMeta[pmo+2] = mt[mOff+2]; pMeta[pmo+3] = mt[mOff+3];
                    pqCount++;
                }
            }
            final int fCount = pqCount, strips = 8;
            IntStream.range(0, strips).parallel().forEach(s -> {
                int yStart = (s * rh) / strips, yEnd = ((s + 1) * rh) / strips;
                for (int q = 0; q < fCount; q++) {
                    int pi = q * 16, pmo = q * 4;
                    if (pMeta[pmo+1] == 6 || pData[pi+13] < yStart || pData[pi+12] >= yEnd) continue;
                    rasterizeQuadWithPal(pal, pData, pi, pMeta[pmo], pMeta[pmo+1], pMeta[pmo+2], pMeta[pmo+3], rw, yStart, yEnd, sunBri, ambBri, effLight, false);
                }
                for (int q = 0; q < fCount; q++) {
                    int pi = q * 16, pmo = q * 4;
                    if (pMeta[pmo+1] != 6 || pData[pi+13] < yStart || pData[pi+12] >= yEnd) continue;
                    rasterizeQuadWithPal(pal, pData, pi, pMeta[pmo], 6, pMeta[pmo+2], pMeta[pmo+3], rw, yStart, yEnd, sunBri, ambBri, effLight, true);
                }
            });
        }

        if (includePlayer) {
            int gx = (int) Math.floor(targetX), gz = (int) Math.floor(targetZ);
            Chunk3D ch = sceneChunks.get(Long.valueOf((((long) (gx >> 4)) << 32) | ((gz >> 4) & 0xFFFFFFFFL)));
            int groundY = (int) Math.round(targetY - 1.0);
            if (ch != null) {
                int idx = ((gz & 15) << 4) | (gx & 15);
                int ty = ch.primaryTopY(idx), wy = ch.waterTopY[idx];
                int best = Math.max(ty, wy);
                if (best > Short.MIN_VALUE) groundY = best + 1;
            }
            String uName = mc.getUser() != null ? mc.getUser().getName() : "Player";
            String uId = mc.getUser() != null && mc.getUser().getProfileId() != null ? mc.getUser().getProfileId().toString() : "";
            int[] skin64 = PlayerHeadCache.getSkin64(mc, uName, uId);
            drawVoxelPlayer3D(skin64, (float) targetX, (float) groundY, (float) targetZ, playerYawDeg, camX, camY, camZ, fx, fy, fz, rx, rz, ux, uy, uz, projX, projY, halfW, halfH, rw, rh);
        }
    }

    private static void rasterizeQuadWithPal(List<BlockVisual> pal, float[] p, int pi, int matId, int face, int tint, int extra,
                                             int rw, int yStart, int yEnd, double sunBri, double ambBri, int effLight, boolean isWater) {
        BlockVisual vis = (matId >= 0 && matId < pal.size()) ? pal.get(matId) : pal.get(0);
        int[] tex = (face <= 1 || face == 6) ? vis.topTex : vis.sideTex;
        double shade;
        if (vis.emissive) shade = 1.05;
        else if (face == 0) shade = ambBri + sunBri * 0.95;
        else if (face == 1) shade = ambBri * 0.65;
        else if (face == 2 || face == 3) shade = (ambBri + sunBri * 0.55) * 0.82;
        else if (face == 6) shade = (ambBri + sunBri * 0.75) * Math.max(0.45, 1.0 - extra * 0.055);
        else shade = (ambBri + sunBri * 0.45) * 0.74;
        int blkL = extra & 0xF, ao = (extra >> 4) & 0x1FF;
        if (!isWater && !vis.emissive) { if (ao > 0) shade *= (ao / 256.0); if (blkL > 1) shade += (blkL / 15.0) * (effLight == 3 ? 0.90 : 0.40); }
        int shade256 = Math.max(24, Math.min(340, (int) Math.round(shade * 256.0)));
        boolean applyTint = !isWater && (vis.tintMode == 2 || (vis.tintMode == 1 && face == 0));
        int tr = (tint >> 16) & 0xFF, tg = (tint >> 8) & 0xFF, tb = tint & 0xFF;
        float wAlpha = isWater ? Math.max(0.42F, Math.min(0.84F, 0.36F + extra * 0.07F)) : 0.0F;
        rasterizeTri(p[pi], p[pi+1], p[pi+2], 0, 1, p[pi+3], p[pi+4], p[pi+5], 1, 1, p[pi+6], p[pi+7], p[pi+8], 1, 0, tex, applyTint, tr, tg, tb, shade256, isWater, wAlpha, rw, yStart, yEnd);
        rasterizeTri(p[pi], p[pi+1], p[pi+2], 0, 1, p[pi+6], p[pi+7], p[pi+8], 1, 0, p[pi+9], p[pi+10], p[pi+11], 0, 0, tex, applyTint, tr, tg, tb, shade256, isWater, wAlpha, rw, yStart, yEnd);
    }

    private static void drawVoxelPlayer3D(int[] skin64, float px, float py, float pz, float pYawDeg,
                                          float camX, float camY, float camZ, float fx, float fy, float fz,
                                          float rx, float rz, float ux, float uy, float uz,
                                          float projX, float projY, float halfW, float halfH, int rw, int rh) {
        double a = Math.toRadians(pYawDeg);
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        float breath = (float) Math.sin(System.currentTimeMillis() / 650.0) * 0.02F;
        float u = 0.05625F;
        drawSkinBox(skin64, 4, 20, 4, 12, 4,  px, py, pz, -2*u, 6*u, 0, 4*u, 12*u, 4*u, c, s, camX, camY, camZ, fx, fy, fz, rx, rz, ux, uy, uz, projX, projY, halfW, halfH, rw, rh);
        drawSkinBox(skin64, 20, 52, 4, 12, 4, px, py, pz,  2*u, 6*u, 0, 4*u, 12*u, 4*u, c, s, camX, camY, camZ, fx, fy, fz, rx, rz, ux, uy, uz, projX, projY, halfW, halfH, rw, rh);
        drawSkinBox(skin64, 20, 20, 8, 12, 4, px, py, pz, 0, 18*u, 0, 8*u, 12*u, 4*u, c, s, camX, camY, camZ, fx, fy, fz, rx, rz, ux, uy, uz, projX, projY, halfW, halfH, rw, rh);
        drawSkinBox(skin64, 44, 20, 4, 12, 4, px, py, pz, -6*u, 18*u + breath, 0, 4*u, 12*u, 4*u, c, s, camX, camY, camZ, fx, fy, fz, rx, rz, ux, uy, uz, projX, projY, halfW, halfH, rw, rh);
        drawSkinBox(skin64, 36, 52, 4, 12, 4, px, py, pz,  6*u, 18*u - breath, 0, 4*u, 12*u, 4*u, c, s, camX, camY, camZ, fx, fy, fz, rx, rz, ux, uy, uz, projX, projY, halfW, halfH, rw, rh);
        drawSkinBox(skin64, 8, 8, 8, 8, 8,    px, py, pz, 0, 28*u + breath * 0.5F, 0, 8*u, 8*u, 8*u, c, s, camX, camY, camZ, fx, fy, fz, rx, rz, ux, uy, uz, projX, projY, halfW, halfH, rw, rh);
    }

    private static void drawSkinBox(int[] skin64, int texX, int texY, int tw, int th, int td,
                                    float px, float py, float pz, float ox, float oy, float oz, float bw, float bh, float bd,
                                    float c, float s, float camX, float camY, float camZ, float fx, float fy, float fz,
                                    float rx, float rz, float ux, float uy, float uz, float projX, float projY, float halfW, float halfH, int rw, int rh) {
        float hw = bw * 0.5F, hh = bh * 0.5F, hd = bd * 0.5F;
        float[][] faces = {
            {-hw,-hh, hd,  hw,-hh, hd,  hw, hh, hd, -hw, hh, hd, texX, texY, tw, th, 1.0F},
            { hw,-hh,-hd, -hw,-hh,-hd, -hw, hh,-hd,  hw, hh,-hd, texX+tw+td, texY, tw, th, 0.78F},
            { hw,-hh, hd,  hw,-hh,-hd,  hw, hh,-hd,  hw, hh, hd, texX+tw, texY, td, th, 0.88F},
            {-hw,-hh,-hd, -hw,-hh, hd, -hw, hh, hd, -hw, hh,-hd, texX-td, texY, td, th, 0.82F},
            {-hw, hh, hd,  hw, hh, hd,  hw, hh,-hd, -hw, hh,-hd, texX, texY-td, tw, td, 1.05F}
        };
        for (float[] f : faces) {
            float[] sx = new float[4], sy = new float[4], iz = new float[4];
            boolean ok = true;
            for (int v = 0; v < 4; v++) {
                float lx = ox + f[v * 3], ly = oy + f[v * 3 + 1], lz = oz + f[v * 3 + 2];
                float wx = px + (lx * c - lz * s), wy = py + ly, wz = pz + (lx * s + lz * c);
                float dx = wx - camX, dy = wy - camY, dz = wz - camZ;
                float cz = dx * fx + dy * fy + dz * fz;
                if (cz <= 0.25F) { ok = false; break; }
                iz[v] = 1.0F / cz;
                sx[v] = halfW + (dx * rx + dz * rz) * projX * iz[v];
                sy[v] = halfH - (dx * ux + dy * uy + dz * uz) * projY * iz[v];
            }
            if (!ok) continue;
            int tx0 = Math.max(0, (int) f[12]), ty0 = Math.max(0, (int) f[13]), stw = (int) f[14], sth = (int) f[15];
            int[] subTex = new int[256];
            for (int py0 = 0; py0 < 16; py0++) {
                int sy0 = Math.min(63, ty0 + (py0 * sth) / 16);
                for (int px0 = 0; px0 < 16; px0++) {
                    int sx0 = Math.min(63, tx0 + (px0 * stw) / 16);
                    int col = skin64[sy0 * 64 + sx0];
                    subTex[py0 * 16 + px0] = ((col >>> 24) & 0xFF) < 16 ? 0xFF3A3A48 : col;
                }
            }
            int sh256 = Math.round(f[16] * 256.0F);
            rasterizeTri(sx[0], sy[0], iz[0], 0, 1, sx[1], sy[1], iz[1], 1, 1, sx[2], sy[2], iz[2], 1, 0, subTex, false, 255, 255, 255, sh256, false, 0, rw, 0, rh);
            rasterizeTri(sx[0], sy[0], iz[0], 0, 1, sx[2], sy[2], iz[2], 1, 0, sx[3], sy[3], iz[3], 0, 0, subTex, false, 255, 255, 255, sh256, false, 0, rw, 0, rh);
        }
    }

    private static int clamp255(double v) { return v <= 0.0 ? 0 : (v >= 255.0 ? 255 : (int) Math.round(v)); }
}