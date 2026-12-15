package dev.aetheria.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import dev.aetheria.client.common.ClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.*;
import java.util.stream.IntStream;

public final class DioramaEngine {
    public static final byte MAT_AIR = 0, MAT_GRASS = 1, MAT_DIRT = 2, MAT_STONE = 3, MAT_DEEPSLATE = 4;
    public static final byte MAT_SAND = 5, MAT_RED_SAND = 6, MAT_TERRACOTTA = 7, MAT_GRAVEL = 8, MAT_CLAY = 9;
    public static final byte MAT_WATER = 10, MAT_LAVA = 11, MAT_SNOW = 12, MAT_ICE = 13;
    public static final byte MAT_OAK_LOG = 14, MAT_OAK_LEAVES = 15, MAT_BIRCH_LOG = 16, MAT_BIRCH_LEAVES = 17;
    public static final byte MAT_SPRUCE_LOG = 18, MAT_SPRUCE_LEAVES = 19, MAT_JUNGLE_LEAVES = 20, MAT_CHERRY_LEAVES = 21;
    public static final byte MAT_DARK_OAK_LEAVES = 22, MAT_ACACIA_LEAVES = 23, MAT_PLANKS = 24, MAT_COBBLE = 25;
    public static final byte MAT_BRICK = 26, MAT_STONE_BRICK = 27, MAT_GLASS = 28, MAT_NETHERRACK = 29;
    public static final byte MAT_CRIMSON_NYLIUM = 30, MAT_WARPED_NYLIUM = 31, MAT_SOUL_SAND = 32, MAT_BASALT = 33;
    public static final byte MAT_END_STONE = 34, MAT_OBSIDIAN = 35, MAT_PURPUR = 36, MAT_PRISMARINE = 37;
    public static final byte MAT_SCULK = 38, MAT_COPPER = 39, MAT_GOLD = 40, MAT_MOSS = 41, MAT_PODZOL = 42;
    public static final byte MAT_PATH = 43, MAT_RED_TERRACOTTA = 44, MAT_ORANGE_TERRACOTTA = 45, MAT_YELLOW_TERRACOTTA = 46, MAT_CACTUS = 47;
    public static final int MAT_COUNT = 48;

    private static final String[] MAT_NAMES = {
        "Air","Grass Block","Dirt","Stone","Deepslate","Sand","Red Sand","Terracotta","Gravel","Clay",
        "Water","Lava","Snow","Ice","Oak Log","Oak Leaves","Birch Log","Birch Leaves","Spruce Log","Spruce Leaves",
        "Jungle Leaves","Cherry Leaves","Dark Oak Leaves","Acacia Leaves","Planks","Cobblestone","Bricks","Stone Bricks","Glass","Netherrack",
        "Crimson Nylium","Warped Nylium","Soul Sand","Basalt","End Stone","Obsidian","Purpur","Prismarine","Sculk","Copper",
        "Gold","Moss Block","Podzol","Dirt Path","Red Terracotta","Orange Terracotta","Yellow Terracotta","Cactus"
    };

    private static final Identifier TEX_ID = Identifier.fromNamespaceAndPath("aetheria", "diorama_3d_hq");
    private static DynamicTexture dynTex = null;
    private static int texW = 0, texH = 0;
    private static int[] bufHq = new int[0];
    private static int[] bufFast = new int[0];

    private static final int[][] TOP_TEX = new int[MAT_COUNT][256];
    private static final int[][] SIDE_TEX = new int[MAT_COUNT][256];
    private static final int[] TINT_MODE = new int[MAT_COUNT];
    private static boolean spritesLoaded = false;

    private static double lastTx = 1e9, lastTy = 1e9, lastTz = 1e9, lastYaw = 999, lastPitch = 999, lastDist = -1;
    private static int lastLightMode = -1, lastRenderW = 0, lastRenderH = 0;
    private static long lastMoveMs = 0L, lastRenderMs = 0L;
    private static boolean pendingHqRefine = false;

    public static final class Chunk3D {
        public final short[] topY = new short[256];
        public final byte[] topMat = new byte[256];
        public final short[] underY = new short[256];
        public final byte[] underMat = new byte[256];
        public final short[] waterY = new short[256];
        public final byte[] waterDepth = new byte[256];
        public final int[] biomeTint = new int[256];
        public final byte[] blockLight = new byte[256];
        public final boolean fromLoaded;
        public Chunk3D(boolean fromLoaded) {
            this.fromLoaded = fromLoaded;
            Arrays.fill(topY, Short.MIN_VALUE);
            Arrays.fill(underY, Short.MIN_VALUE);
            Arrays.fill(waterY, Short.MIN_VALUE);
            Arrays.fill(biomeTint, 0xFF79C05A);
        }
    }

    private DioramaEngine() {}

    public static void markDirty() { pendingHqRefine = true; lastRenderMs = 0L; }

    private static void enableNearestFilter(DynamicTexture tex) {
        try {
            Object cache = RenderSystem.getSamplerCache();
            Object nearest = cache.getClass().getMethod("getClampToEdge", FilterMode.class).invoke(cache, FilterMode.NEAREST);
            for (Class<?> c = tex.getClass(); c != null; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (f.getType().isAssignableFrom(nearest.getClass())) {
                        f.setAccessible(true);
                        f.set(tex, nearest);
                        return;
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void ensureTex(Minecraft mc, int guiW, int guiH) {
        if (mc == null) return;
        int fbW = mc.getWindow() != null ? mc.getWindow().getWidth() : guiW;
        int fbH = mc.getWindow() != null ? mc.getWindow().getHeight() : guiH;
        int w = Math.max(guiW, Math.min(1920, fbW));
        int h = Math.max(guiH, Math.min(1080, fbH));
        if (dynTex != null && texW == w && texH == h) return;

        if (dynTex != null) {
            try { dynTex.close(); } catch (Throwable ignored) {}
        }
        texW = w;
        texH = h;
        bufHq = new int[w * h];
        int fw = Math.max(Math.min(w, 640), (w * 2) / 3);
        int fh = Math.max(Math.min(h, 360), (h * 2) / 3);
        bufFast = new int[fw * fh];
        NativeImage ni = new NativeImage(NativeImage.Format.RGBA, w, h, true);
        dynTex = new DynamicTexture(() -> "aetheria_diorama_3d_hq", ni);
        enableNearestFilter(dynTex);
        mc.getTextureManager().register(TEX_ID, dynTex);
        pendingHqRefine = true;
        lastRenderMs = 0L;
    }

    private static synchronized void ensureSprites(Minecraft mc) {
        if (spritesLoaded || mc == null) return;
        spritesLoaded = true;
        loadMat(mc, MAT_GRASS, "grass_block_top", "grass_block_side", 0xFF79C05A, 1);
        loadMat(mc, MAT_DIRT, "dirt", "dirt", 0xFF866043, 0);
        loadMat(mc, MAT_STONE, "stone", "stone", 0xFF7D7D7D, 0);
        loadMat(mc, MAT_DEEPSLATE, "deepslate_top", "deepslate", 0xFF505054, 0);
        loadMat(mc, MAT_SAND, "sand", "sand", 0xFFDBD3A0, 0);
        loadMat(mc, MAT_RED_SAND, "red_sand", "red_sand", 0xFFBE6621, 0);
        loadMat(mc, MAT_TERRACOTTA, "terracotta", "terracotta", 0xFF985E43, 0);
        loadMat(mc, MAT_GRAVEL, "gravel", "gravel", 0xFF84807F, 0);
        loadMat(mc, MAT_CLAY, "clay", "clay", 0xFF9EA4B0, 0);
        loadMat(mc, MAT_WATER, "water_still", "water_still", 0xFF3F76E4, 0);
        loadMat(mc, MAT_LAVA, "lava_still", "lava_still", 0xFFEA5C0F, 0);
        loadMat(mc, MAT_SNOW, "snow", "snow", 0xFFF3F8FA, 0);
        loadMat(mc, MAT_ICE, "packed_ice", "packed_ice", 0xFF8BB4F5, 0);
        loadMat(mc, MAT_OAK_LOG, "oak_log_top", "oak_log", 0xFF6B5132, 0);
        loadMat(mc, MAT_OAK_LEAVES, "oak_leaves", "oak_leaves", 0xFF59AE30, 2);
        loadMat(mc, MAT_BIRCH_LOG, "birch_log_top", "birch_log", 0xFFD9D6CF, 0);
        loadMat(mc, MAT_BIRCH_LEAVES, "birch_leaves", "birch_leaves", 0xFF6BA941, 2);
        loadMat(mc, MAT_SPRUCE_LOG, "spruce_log_top", "spruce_log", 0xFF3A2510, 0);
        loadMat(mc, MAT_SPRUCE_LEAVES, "spruce_leaves", "spruce_leaves", 0xFF477547, 2);
        loadMat(mc, MAT_JUNGLE_LEAVES, "jungle_leaves", "jungle_leaves", 0xFF43A41E, 2);
        loadMat(mc, MAT_CHERRY_LEAVES, "cherry_leaves", "cherry_leaves", 0xFFE8A4BF, 0);
        loadMat(mc, MAT_DARK_OAK_LEAVES, "dark_oak_leaves", "dark_oak_leaves", 0xFF498B25, 2);
        loadMat(mc, MAT_ACACIA_LEAVES, "acacia_leaves", "acacia_leaves", 0xFF679A31, 2);
        loadMat(mc, MAT_PLANKS, "oak_planks", "oak_planks", 0xFFA2824E, 0);
        loadMat(mc, MAT_COBBLE, "cobblestone", "cobblestone", 0xFF7B7B7B, 0);
        loadMat(mc, MAT_BRICK, "bricks", "bricks", 0xFF964A3B, 0);
        loadMat(mc, MAT_STONE_BRICK, "stone_bricks", "stone_bricks", 0xFF7A797A, 0);
        loadMat(mc, MAT_GLASS, "glass", "glass", 0xFFC0E8F0, 0);
        loadMat(mc, MAT_NETHERRACK, "netherrack", "netherrack", 0xFF622727, 0);
        loadMat(mc, MAT_CRIMSON_NYLIUM, "crimson_nylium", "crimson_nylium_side", 0xFF831F1F, 0);
        loadMat(mc, MAT_WARPED_NYLIUM, "warped_nylium", "warped_nylium_side", 0xFF2B7266, 0);
        loadMat(mc, MAT_SOUL_SAND, "soul_sand", "soul_sand", 0xFF513E32, 0);
        loadMat(mc, MAT_BASALT, "basalt_top", "basalt_side", 0xFF49484D, 0);
        loadMat(mc, MAT_END_STONE, "end_stone", "end_stone", 0xFFD9DE9E, 0);
        loadMat(mc, MAT_OBSIDIAN, "obsidian", "obsidian", 0xFF14111D, 0);
        loadMat(mc, MAT_PURPUR, "purpur_block", "purpur_block", 0xFFA97DA9, 0);
        loadMat(mc, MAT_PRISMARINE, "prismarine", "prismarine", 0xFF639E96, 0);
        loadMat(mc, MAT_SCULK, "sculk", "sculk", 0xFF0C222A, 0);
        loadMat(mc, MAT_COPPER, "copper_block", "copper_block", 0xFFC06B4F, 0);
        loadMat(mc, MAT_GOLD, "gold_block", "gold_block", 0xFFF6D03D, 0);
        loadMat(mc, MAT_MOSS, "moss_block", "moss_block", 0xFF596E2D, 0);
        loadMat(mc, MAT_PODZOL, "podzol_top", "podzol_side", 0xFF5B3F1D, 0);
        loadMat(mc, MAT_PATH, "dirt_path_top", "dirt_path_side", 0xFF947A42, 0);
        loadMat(mc, MAT_RED_TERRACOTTA, "red_terracotta", "red_terracotta", 0xFF8E3C2E, 0);
        loadMat(mc, MAT_ORANGE_TERRACOTTA, "orange_terracotta", "orange_terracotta", 0xFFA15325, 0);
        loadMat(mc, MAT_YELLOW_TERRACOTTA, "yellow_terracotta", "yellow_terracotta", 0xFFBA8523, 0);
        loadMat(mc, MAT_CACTUS, "cactus_top", "cactus_side", 0xFF557F2A, 0);
    }

    private static void loadMat(Minecraft mc, int mat, String topName, String sideName, int fallbackRgb, int tintMode) {
        TINT_MODE[mat] = tintMode;
        TOP_TEX[mat] = readSprite16(mc, topName, fallbackRgb);
        SIDE_TEX[mat] = topName.equals(sideName) ? TOP_TEX[mat] : readSprite16(mc, sideName, fallbackRgb);
    }

    private static int[] readSprite16(Minecraft mc, String name, int fallbackRgb) {
        int[] out = new int[256];
        try {
            Identifier id = Identifier.fromNamespaceAndPath("minecraft", "textures/block/" + name + ".png");
            Optional<Resource> res = mc.getResourceManager().getResource(id);
            if (res.isPresent()) {
                try (InputStream is = res.get().open(); NativeImage ni = NativeImage.read(is)) {
                    int w = Math.max(1, ni.getWidth()), h = Math.max(1, ni.getHeight());
                    int frameH = Math.min(h, w);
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
            }
        } catch (Throwable ignored) {}
        for (int i = 0; i < 256; i++) {
            int n = ((i * 73856093 ^ (i >> 4) * 19349663) & 15) - 8;
            int r = clamp255(((fallbackRgb >> 16) & 0xFF) + n);
            int g = clamp255(((fallbackRgb >> 8) & 0xFF) + n);
            int b = clamp255((fallbackRgb & 0xFF) + n);
            out[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
        }
        return out;
    }

    public static byte classifyBlockPath(String path, int y) {
        if (path == null || path.isEmpty() || "air".equals(path) || "cave_air".equals(path) || "void_air".equals(path)) return MAT_AIR;
        if (path.contains("water")) return MAT_WATER;
        if (path.contains("lava")) return MAT_LAVA;
        if ("grass_block".equals(path)) return MAT_GRASS;
        if ("podzol".equals(path)) return MAT_PODZOL;
        if ("dirt_path".equals(path)) return MAT_PATH;
        if (path.contains("dirt") || "farmland".equals(path) || "mud".equals(path)) return MAT_DIRT;
        if (path.contains("deepslate")) return MAT_DEEPSLATE;
        if (path.contains("cobblestone")) return MAT_COBBLE;
        if (path.contains("stone_brick")) return MAT_STONE_BRICK;
        if (path.contains("brick")) return MAT_BRICK;
        if (path.contains("red_sand")) return MAT_RED_SAND;
        if (path.contains("sandstone") || "sand".equals(path)) return MAT_SAND;
        if (path.contains("red_terracotta")) return MAT_RED_TERRACOTTA;
        if (path.contains("orange_terracotta")) return MAT_ORANGE_TERRACOTTA;
        if (path.contains("yellow_terracotta")) return MAT_YELLOW_TERRACOTTA;
        if (path.contains("terracotta")) return MAT_TERRACOTTA;
        if (path.contains("gravel")) return MAT_GRAVEL;
        if (path.contains("clay")) return MAT_CLAY;
        if (path.contains("snow")) return MAT_SNOW;
        if (path.contains("ice")) return MAT_ICE;
        if (path.contains("birch_log") || path.contains("birch_wood")) return MAT_BIRCH_LOG;
        if (path.contains("spruce_log") || path.contains("spruce_wood")) return MAT_SPRUCE_LOG;
        if (path.contains("_log") || path.contains("_wood") || path.contains("stem")) return MAT_OAK_LOG;
        if (path.contains("birch_leaves")) return MAT_BIRCH_LEAVES;
        if (path.contains("spruce_leaves")) return MAT_SPRUCE_LEAVES;
        if (path.contains("jungle_leaves")) return MAT_JUNGLE_LEAVES;
        if (path.contains("cherry_leaves") || path.contains("azalea_leaves_flowers")) return MAT_CHERRY_LEAVES;
        if (path.contains("dark_oak_leaves")) return MAT_DARK_OAK_LEAVES;
        if (path.contains("acacia_leaves")) return MAT_ACACIA_LEAVES;
        if (path.contains("leaves")) return MAT_OAK_LEAVES;
        if (path.contains("planks") || path.contains("fence") || path.contains("door") || path.contains("stairs")) return MAT_PLANKS;
        if (path.contains("glass")) return MAT_GLASS;
        if (path.contains("crimson_nylium")) return MAT_CRIMSON_NYLIUM;
        if (path.contains("warped_nylium")) return MAT_WARPED_NYLIUM;
        if (path.contains("netherrack") || path.contains("nether_brick")) return MAT_NETHERRACK;
        if (path.contains("soul_")) return MAT_SOUL_SAND;
        if (path.contains("basalt") || path.contains("blackstone")) return MAT_BASALT;
        if (path.contains("end_stone")) return MAT_END_STONE;
        if (path.contains("obsidian")) return MAT_OBSIDIAN;
        if (path.contains("purpur")) return MAT_PURPUR;
        if (path.contains("prismarine")) return MAT_PRISMARINE;
        if (path.contains("sculk")) return MAT_SCULK;
        if (path.contains("copper")) return MAT_COPPER;
        if (path.contains("gold")) return MAT_GOLD;
        if (path.contains("moss")) return MAT_MOSS;
        if (path.contains("cactus")) return MAT_CACTUS;
        return y < 4 ? MAT_DEEPSLATE : MAT_STONE;
    }

    public static boolean isFoliageOrCanopy(byte mat) {
        return mat == MAT_OAK_LEAVES || mat == MAT_BIRCH_LEAVES || mat == MAT_SPRUCE_LEAVES
            || mat == MAT_JUNGLE_LEAVES || mat == MAT_CHERRY_LEAVES || mat == MAT_DARK_OAK_LEAVES
            || mat == MAT_ACACIA_LEAVES || mat == MAT_OAK_LOG || mat == MAT_BIRCH_LOG || mat == MAT_SPRUCE_LOG;
    }

    public static String matName(int matId) {
        return (matId >= 0 && matId < MAT_NAMES.length) ? MAT_NAMES[matId] : "Terrain";
    }

    public static boolean draw(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h,
                               double targetX, double targetY, double targetZ,
                               double yawDeg, double pitchDeg, double distance, double fovDeg,
                               int lightMode, boolean moving) {
        if (g == null || mc == null || mc.level == null) return false;
        ensureTex(mc, w, h);
        ensureSprites(mc);

        long now = System.currentTimeMillis();
        boolean largeDelta = Math.abs(targetX - lastTx) > 0.25 || Math.abs(targetY - lastTy) > 0.25
                || Math.abs(targetZ - lastTz) > 0.25 || Math.abs(yawDeg - lastYaw) > 0.35
                || Math.abs(pitchDeg - lastPitch) > 0.25 || Math.abs(distance - lastDist) > 0.25;
        boolean camChanged = largeDelta
                || Math.abs(targetX - lastTx) > 0.03 || Math.abs(targetY - lastTy) > 0.03
                || Math.abs(targetZ - lastTz) > 0.03 || Math.abs(yawDeg - lastYaw) > 0.05
                || Math.abs(pitchDeg - lastPitch) > 0.05 || Math.abs(distance - lastDist) > 0.04
                || lightMode != lastLightMode;

        if (moving || largeDelta) {
            lastMoveMs = now;
            pendingHqRefine = true;
        } else if (camChanged) {
            pendingHqRefine = true;
        }

        boolean useFast = moving || (now - lastMoveMs < 40L);
        int rw = useFast ? Math.max(Math.min(texW, 640), (texW * 2) / 3) : texW;
        int rh = useFast ? Math.max(Math.min(texH, 360), (texH * 2) / 3) : texH;
        boolean needRender = camChanged || (pendingHqRefine && !useFast) || (rw != lastRenderW) || (rh != lastRenderH) || (now - lastRenderMs > 300L);

        if (needRender && (!useFast || now - lastRenderMs >= 16L)) {
            lastTx = targetX; lastTy = targetY; lastTz = targetZ;
            lastYaw = yawDeg; lastPitch = pitchDeg; lastDist = distance;
            lastLightMode = lightMode;
            lastRenderW = rw; lastRenderH = rh;
            lastRenderMs = now;
            if (!useFast) pendingHqRefine = false;

            int[] buf = useFast ? bufFast : bufHq;
            renderFrame(mc, buf, rw, rh, targetX, targetY, targetZ, yawDeg, pitchDeg, distance, fovDeg, lightMode);
            uploadScaledToTex(buf, rw, rh);
        }

        g.blit(RenderPipelines.GUI_TEXTURED, TEX_ID, x, y, 0.0F, 0.0F, w, h, texW, texH, texW, texH, 0xFFFFFFFF);
        return true;
    }

    private static void uploadScaledToTex(int[] src, int rw, int rh) {
        NativeImage ni = dynTex.getPixels();
        if (ni == null) return;
        if (rw == texW && rh == texH) {
            for (int py = 0; py < texH; py++) {
                int row = py * texW;
                for (int px = 0; px < texW; px++) ni.setPixel(px, py, src[row + px]);
            }
        } else {
            for (int py = 0; py < texH; py++) {
                int sy = Math.min(rh - 1, (py * rh) / texH);
                int sRow = sy * rw;
                for (int px = 0; px < texW; px++) {
                    int sx = Math.min(rw - 1, (px * rw) / texW);
                    ni.setPixel(px, py, src[sRow + sx]);
                }
            }
        }
        dynTex.upload();
    }

    private static final class ChunkGrid {
        final int minCx, minCz, size;
        final Chunk3D[] chunks;
        ChunkGrid(Minecraft mc, int centerCx, int centerCz, int rad) {
            this.minCx = centerCx - rad;
            this.minCz = centerCz - rad;
            this.size = rad * 2 + 1;
            this.chunks = new Chunk3D[size * size];
            for (int dz = 0; dz < size; dz++) {
                for (int dx = 0; dx < size; dx++) {
                    chunks[dz * size + dx] = MapEngine.getChunk3D(mc, minCx + dx, minCz + dz);
                }
            }
        }
        Chunk3D get(int cx, int cz) {
            int dx = cx - minCx, dz = cz - minCz;
            return (dx >= 0 && dx < size && dz >= 0 && dz < size) ? chunks[dz * size + dx] : null;
        }
        int topYFast(int wx, int wz) {
            Chunk3D ch = get(wx >> 4, wz >> 4);
            if (ch == null) return Integer.MIN_VALUE;
            int idx = ((wz & 15) << 4) | (wx & 15);
            return Math.max(ch.waterY[idx], ch.topY[idx]);
        }
    }

    private static void renderFrame(Minecraft mc, int[] buf, int rw, int rh,
                                    double targetX, double targetY, double targetZ,
                                    double yawDeg, double pitchDeg, double distance, double fovDeg, int lightMode) {
        String dim = mc.level.dimension().identifier().toString();
        boolean isNether = "minecraft:the_nether".equals(dim);
        boolean isEnd = "minecraft:the_end".equals(dim);

        int tcx = ((int) Math.floor(targetX)) >> 4;
        int tcz = ((int) Math.floor(targetZ)) >> 4;
        int gridRad = Math.max(10, Math.min(20, (int) Math.ceil(distance / 10.0) + 6));
        MapEngine.prefetchDioramaArea(mc, tcx, tcz, Math.min(12, gridRad - 1));
        final ChunkGrid grid = new ChunkGrid(mc, tcx, tcz, gridRad);

        int effLight = lightMode;
        if (effLight == 0) {
            long tod = mc.level.getOverworldClockTime() % 24000L;
            if (tod >= 12000L && tod < 13800L) effLight = 2;
            else if (tod >= 13800L && tod < 22800L) effLight = 3;
            else effLight = 1;
        }

        double sunX, sunY, sunZ;
        int skyTop, skyHor;
        double sunBri, ambBri;
        if (isNether) {
            sunX = 0.35; sunY = 0.85; sunZ = -0.35;
            skyTop = 0xFF280A0C; skyHor = 0xFF52181B;
            sunBri = 0.45; ambBri = 0.58;
        } else if (isEnd) {
            sunX = 0.45; sunY = 0.78; sunZ = -0.45;
            skyTop = 0xFF070510; skyHor = 0xFF1A1030;
            sunBri = 0.52; ambBri = 0.52;
        } else if (effLight == 2) {
            sunX = -0.78; sunY = 0.26; sunZ = -0.57;
            skyTop = 0xFF1E1B4B; skyHor = 0xFFFB923C;
            sunBri = 0.85; ambBri = 0.42;
        } else if (effLight == 3) {
            sunX = 0.42; sunY = 0.52; sunZ = -0.74;
            skyTop = 0xFF050818; skyHor = 0xFF172554;
            sunBri = 0.24; ambBri = 0.24;
        } else {
            sunX = 0.55; sunY = 0.68; sunZ = -0.48;
            skyTop = 0xFF2B67D9; skyHor = 0xFF9AC8FC;
            sunBri = 0.78; ambBri = 0.56;
        }
        double sl = 1.0 / Math.sqrt(sunX * sunX + sunY * sunY + sunZ * sunZ);
        sunX *= sl; sunY *= sl; sunZ *= sl;

        double yr = Math.toRadians(yawDeg), pr = Math.toRadians(pitchDeg);
        double fx = Math.sin(yr) * Math.cos(pr), fy = -Math.sin(pr), fz = -Math.cos(yr) * Math.cos(pr);
        double rx = Math.cos(yr), rz = Math.sin(yr);
        double ux = Math.sin(yr) * Math.sin(pr), uy = Math.cos(pr), uz = -Math.cos(yr) * Math.sin(pr);

        double camX = targetX - fx * distance;
        double camY = targetY - fy * distance;
        double camZ = targetZ - fz * distance;

        double tanHalf = Math.tan(Math.toRadians(fovDeg) * 0.5);
        double aspect = rw / (double) rh;
        double scaleX = tanHalf * aspect;
        double scaleY = tanHalf;
        double maxDist = Math.max(240.0, distance * 3.2 + 130.0);

        final double fSunX = sunX, fSunY = sunY, fSunZ = sunZ;
        final double fSunBri = sunBri, fAmbBri = ambBri;
        final int fSkyTop = skyTop, fSkyHor = skyHor;
        final int fEffLight = effLight;

        IntStream.range(0, rh).parallel().forEach(py -> {
            double ndcY = 1.0 - 2.0 * ((py + 0.5) / rh);
            double vy = ndcY * scaleY;
            double bx = fx + ux * vy, by = fy + uy * vy, bz = fz + uz * vy;
            int row = py * rw;

            for (int px = 0; px < rw; px++) {
                double ndcX = 2.0 * ((px + 0.5) / rw) - 1.0;
                double vx = ndcX * scaleX;
                double dx = bx + rx * vx, dy = by, dz = bz + rz * vx;
                double invL = 1.0 / Math.sqrt(dx * dx + dy * dy + dz * dz);
                dx *= invL; dy *= invL; dz *= invL;

                int sky = sampleSky(dx, dy, dz, fSunX, fSunY, fSunZ, fSkyTop, fSkyHor, fEffLight, isNether, isEnd);
                buf[row + px] = traceRay(grid, camX, camY, camZ, dx, dy, dz, maxDist, sky, fSunX, fSunY, fSunZ, fSunBri, fAmbBri, fEffLight);
            }
        });
    }

    private static int sampleSky(double dx, double dy, double dz, double sunX, double sunY, double sunZ,
                                 int skyTop, int skyHor, int effLight, boolean isNether, boolean isEnd) {
        double skyT = Math.pow(1.0 - Math.max(0.0, dy), 1.9);
        double r = lerpD((skyTop >> 16) & 0xFF, (skyHor >> 16) & 0xFF, skyT);
        double g = lerpD((skyTop >> 8) & 0xFF, (skyHor >> 8) & 0xFF, skyT);
        double b = lerpD(skyTop & 0xFF, skyHor & 0xFF, skyT);

        if (!isNether && !isEnd) {
            double sunDot = Math.max(0.0, dx * sunX + dy * sunY + dz * sunZ);
            double glow = Math.pow(sunDot, 18.0) * (effLight == 3 ? 0.25 : 0.65);
            int sc = effLight == 2 ? 0xFFFDBA74 : (effLight == 3 ? 0xFFE2E8F0 : 0xFFFEF08A);
            r = lerpD(r, (sc >> 16) & 0xFF, Math.min(1.0, glow));
            g = lerpD(g, (sc >> 8) & 0xFF, Math.min(1.0, glow));
            b = lerpD(b, sc & 0xFF, Math.min(1.0, glow));
        }
        return 0xFF000000 | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
    }

    private static int traceRay(ChunkGrid grid, double ox, double oy, double oz, double dx, double dy, double dz,
                                double maxDist, int skyCol,
                                double sunX, double sunY, double sunZ, double sunBri, double ambBri, int effLight) {
        int wx = (int) Math.floor(ox), wz = (int) Math.floor(oz);
        int stepX = dx >= 0 ? 1 : -1, stepZ = dz >= 0 ? 1 : -1;
        double tDeltaX = Math.abs(dx) < 1e-6 ? 1e9 : Math.abs(1.0 / dx);
        double tDeltaZ = Math.abs(dz) < 1e-6 ? 1e9 : Math.abs(1.0 / dz);
        double tMaxX = dx >= 0 ? ((wx + 1.0 - ox) * tDeltaX) : ((ox - wx) * tDeltaX);
        double tMaxZ = dz >= 0 ? ((wz + 1.0 - oz) * tDeltaZ) : ((oz - wz) * tDeltaZ);

        double curT = 0.0;
        int enterFace = 0;
        boolean hitWater = false;
        double waterHitT = 0.0;
        int waterDepthAtHit = 0, waterTint = 0xFF3F76E4, waterFace = 0;
        double waterHx = 0, waterHy = 0, waterHz = 0;

        Chunk3D cachedChunk = null;
        int cachedCx = Integer.MIN_VALUE, cachedCz = Integer.MIN_VALUE;

        for (int step = 0; step < 440; step++) {
            double nextT = Math.min(tMaxX, tMaxZ);
            if (curT > maxDist) break;

            int cx = wx >> 4, cz = wz >> 4;
            if (cx != cachedCx || cz != cachedCz) {
                cachedCx = cx; cachedCz = cz;
                cachedChunk = grid.get(cx, cz);
            }

            if (cachedChunk != null) {
                int idx = ((wz & 15) << 4) | (wx & 15);
                double yEnter = oy + dy * curT;
                double yExit = oy + dy * nextT;
                double yMin = Math.min(yEnter, yExit);
                double yMax = Math.max(yEnter, yExit);

                int wySurf = cachedChunk.waterY[idx];
                if (!hitWater && wySurf > Short.MIN_VALUE && yMin <= wySurf && yMax >= wySurf - 1.0) {
                    hitWater = true;
                    if (yEnter > wySurf && dy < -1e-6) {
                        waterHitT = (wySurf - oy) / dy;
                        waterFace = 0;
                    } else {
                        waterHitT = curT;
                        waterFace = enterFace;
                    }
                    waterHx = ox + dx * waterHitT;
                    waterHy = oy + dy * waterHitT;
                    waterHz = oz + dz * waterHitT;
                    waterDepthAtHit = cachedChunk.waterDepth[idx] & 0xFF;
                    waterTint = cachedChunk.biomeTint[idx];
                }

                int topY = cachedChunk.topY[idx];
                int topMat = cachedChunk.topMat[idx] & 0xFF;
                if (topMat != MAT_AIR && topY > Short.MIN_VALUE) {
                    int botTop = isFoliageOrCanopy((byte) topMat) ? (topY - 2) : Math.max(-64, topY - 40);
                    if (yMin <= topY && yMax >= botTop) {
                        double hitT;
                        int face;
                        int hitY;
                        if (yEnter >= topY && dy < -1e-6) {
                            hitT = (topY - oy) / dy;
                            if (hitT >= curT - 0.001 && hitT <= nextT + 0.001) {
                                face = 0; hitY = topY;
                            } else {
                                hitT = curT; face = enterFace; hitY = (int) Math.floor(yEnter);
                            }
                        } else {
                            hitT = curT; face = enterFace; hitY = Math.min(topY, (int) Math.floor(yEnter));
                        }
                        if (hitT >= 0.0) {
                            int solidCol = shadeHit(grid, wx, hitY, topY, wz, topMat, face, ox + dx * hitT, oy + dy * hitT, oz + dz * hitT,
                                    hitT, cachedChunk.biomeTint[idx], cachedChunk.blockLight[idx] & 0xFF, sunX, sunY, sunZ, sunBri, ambBri, effLight);
                            return blendWaterNoFog(solidCol, hitWater, waterHitT < hitT, waterDepthAtHit, waterFace, waterHx, waterHy, waterHz, waterTint, sunBri);
                        }
                    }
                }

                int undY = cachedChunk.underY[idx];
                int undMat = cachedChunk.underMat[idx] & 0xFF;
                if (undMat != MAT_AIR && undY > Short.MIN_VALUE && yMin <= undY && yMax >= undY - 32) {
                    double hitT;
                    int face;
                    int hitY;
                    if (yEnter >= undY && dy < -1e-6) {
                        hitT = (undY - oy) / dy;
                        face = 0; hitY = undY;
                    } else {
                        hitT = curT; face = enterFace; hitY = Math.min(undY, (int) Math.floor(yEnter));
                    }
                    if (hitT >= 0.0) {
                        int solidCol = shadeHit(grid, wx, hitY, undY, wz, undMat, face, ox + dx * hitT, oy + dy * hitT, oz + dz * hitT,
                                hitT, cachedChunk.biomeTint[idx], cachedChunk.blockLight[idx] & 0xFF, sunX, sunY, sunZ, sunBri, ambBri, effLight);
                        return blendWaterNoFog(solidCol, hitWater, waterHitT < hitT, waterDepthAtHit, waterFace, waterHx, waterHy, waterHz, waterTint, sunBri);
                    }
                }
            }

            if (tMaxX < tMaxZ) {
                curT = tMaxX; tMaxX += tDeltaX; wx += stepX; enterFace = 1;
            } else {
                curT = tMaxZ; tMaxZ += tDeltaZ; wz += stepZ; enterFace = 2;
            }
        }

        if (hitWater) {
            return shadeWater(waterHx, waterHy, waterHz, waterFace, waterDepthAtHit, waterTint, sunBri);
        }
        return skyCol;
    }

    private static int shadeHit(ChunkGrid grid, int wx, int wy, int colTopY, int wz, int mat, int face,
                                double hx, double hy, double hz, double hitT,
                                int biomeTint, int blockLight,
                                double sunX, double sunY, double sunZ, double sunBri, double ambBri, int effLight) {
        int effMat = mat;
        if (face != 0 && wy < colTopY && (mat == MAT_GRASS || mat == MAT_PODZOL || mat == MAT_PATH)) {
            effMat = (wy < colTopY - 2) ? (wy < 4 ? MAT_DEEPSLATE : MAT_STONE) : MAT_DIRT;
        }

        double uFrac = (face == 1) ? (hz - Math.floor(hz)) : (hx - Math.floor(hx));
        double vFrac = (face == 0) ? (hz - Math.floor(hz)) : (1.0 - (hy - Math.floor(hy)));
        int tx = Math.max(0, Math.min(15, (int) Math.floor(uFrac * 16.0)));
        int ty = Math.max(0, Math.min(15, (int) Math.floor(vFrac * 16.0)));
        int texCol = (face == 0 ? TOP_TEX[effMat] : SIDE_TEX[effMat])[(ty << 4) | tx];

        int r = (texCol >> 16) & 0xFF, g = (texCol >> 8) & 0xFF, b = texCol & 0xFF;
        if (TINT_MODE[effMat] == 2 || (TINT_MODE[effMat] == 1 && face == 0)) {
            int tr = (biomeTint >> 16) & 0xFF, tg = (biomeTint >> 8) & 0xFF, tb = biomeTint & 0xFF;
            r = (r * tr) / 255;
            g = (g * tg) / 255;
            b = (b * tb) / 255;
        }

        if (effMat == MAT_LAVA) {
            return 0xFF000000 | (r << 16) | (g << 8) | b;
        }

        double nx = (face == 1) ? 0.65 : 0.0;
        double ny = (face == 0) ? 1.0 : 0.0;
        double nz = (face == 2) ? 0.65 : 0.0;
        double nDot = Math.max(0.0, nx * sunX + ny * sunY + nz * sunZ);
        double faceShade = (face == 0) ? 1.0 : (face == 1 ? 0.78 : 0.86);

        double shadow = 1.0;
        if (face == 0 && sunBri > 0.25 && hitT < 180.0) {
            for (int s = 2; s <= 12; s += 2) {
                int sx = (int) Math.floor(wx + 0.5 + sunX * s);
                int sz = (int) Math.floor(wz + 0.5 + sunZ * s);
                int sy = grid.topYFast(sx, sz);
                if (sy > wy + sunY * s + 0.8) {
                    shadow = 0.58;
                    break;
                }
            }
        }

        double ao = 1.0;
        if (face == 0 && hitT < 150.0) {
            int occ = 0;
            if (grid.topYFast(wx + 1, wz) > wy) occ++;
            if (grid.topYFast(wx - 1, wz) > wy) occ++;
            if (grid.topYFast(wx, wz + 1) > wy) occ++;
            if (grid.topYFast(wx, wz - 1) > wy) occ++;
            ao = 1.0 - occ * 0.06;
        } else if (face != 0) {
            ao = 0.90;
        }

        double light = (ambBri + nDot * sunBri * shadow) * faceShade * ao;
        double br = r * light, bg = g * light, bb = b * light;

        if (blockLight > 1) {
            double glow = (blockLight / 15.0) * (effLight == 3 ? 0.95 : 0.45);
            br += r * glow * 1.15 + 32 * glow;
            bg += g * glow * 0.92 + 18 * glow;
            bb += b * glow * 0.58;
        }

        return 0xFF000000 | (clamp255(br) << 16) | (clamp255(bg) << 8) | clamp255(bb);
    }

    private static int shadeWater(double hx, double hy, double hz, int face, int depth, int biomeTint, double sunBri) {
        int tx = Math.max(0, Math.min(15, (int) Math.floor((hx - Math.floor(hx)) * 16.0)));
        int ty = Math.max(0, Math.min(15, (int) Math.floor((hz - Math.floor(hz)) * 16.0)));
        int texCol = TOP_TEX[MAT_WATER][(ty << 4) | tx];
        double dFactor = Math.max(0.45, 1.0 - depth * 0.055);
        double shade = (face == 0 ? 1.0 : 0.80) * (0.55 + sunBri * 0.55) * dFactor;
        int r = clamp255((((texCol >> 16) & 0xFF) * 0.72 + ((biomeTint >> 16) & 0xFF) * 0.28) * shade * 0.65);
        int g = clamp255((((texCol >> 8) & 0xFF) * 0.75 + ((biomeTint >> 8) & 0xFF) * 0.25) * shade * 0.90);
        int b = clamp255(((texCol & 0xFF) * 0.82 + (biomeTint & 0xFF) * 0.18) * shade * 1.18);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int blendWaterNoFog(int solidCol, boolean hitWater, boolean waterBeforeSolid,
                                       int waterDepth, int waterFace,
                                       double waterHx, double waterHy, double waterHz, int waterTint, double sunBri) {
        if (hitWater && waterBeforeSolid) {
            int wCol = shadeWater(waterHx, waterHy, waterHz, waterFace, waterDepth, waterTint, sunBri);
            float wAlpha = Math.max(0.42F, Math.min(0.84F, 0.36F + waterDepth * 0.07F));
            return ClientState.lerpColor(solidCol, wCol, wAlpha);
        }
        return solidCol;
    }

    public static int[] pickBlock(Minecraft mc, int sw, int sh, int mx, int my,
                                  double targetX, double targetY, double targetZ,
                                  double yawDeg, double pitchDeg, double distance, double fovDeg) {
        if (mc == null || mc.level == null) return null;
        double yr = Math.toRadians(yawDeg), pr = Math.toRadians(pitchDeg);
        double fx = Math.sin(yr) * Math.cos(pr), fy = -Math.sin(pr), fz = -Math.cos(yr) * Math.cos(pr);
        double rx = Math.cos(yr), rz = Math.sin(yr);
        double ux = Math.sin(yr) * Math.sin(pr), uy = Math.cos(pr), uz = -Math.cos(yr) * Math.sin(pr);

        double ox = targetX - fx * distance;
        double oy = targetY - fy * distance;
        double oz = targetZ - fz * distance;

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

        double curT = 0.0, maxDist = Math.max(240.0, distance * 3.2 + 130.0);
        for (int step = 0; step < 440; step++) {
            double nextT = Math.min(tMaxX, tMaxZ);
            if (curT > maxDist) break;
            Chunk3D ch = MapEngine.getChunk3D(mc, wx >> 4, wz >> 4);
            if (ch != null) {
                int idx = ((wz & 15) << 4) | (wx & 15);
                double yMin = Math.min(oy + dy * curT, oy + dy * nextT);
                double yMax = Math.max(oy + dy * curT, oy + dy * nextT);
                int topY = ch.topY[idx], topMat = ch.topMat[idx] & 0xFF;
                if (topMat != MAT_AIR && topY > Short.MIN_VALUE && yMin <= topY && yMax >= topY - 40) {
                    int hy = (oy + dy * curT >= topY && dy < -1e-6) ? topY : Math.min(topY, (int) Math.floor(oy + dy * curT));
                    return new int[]{wx, hy, wz, topMat};
                }
                int undY = ch.underY[idx], undMat = ch.underMat[idx] & 0xFF;
                if (undMat != MAT_AIR && undY > Short.MIN_VALUE && yMin <= undY && yMax >= undY - 32) {
                    int hy = Math.min(undY, (int) Math.floor(oy + dy * curT));
                    return new int[]{wx, hy, wz, undMat};
                }
            }
            if (tMaxX < tMaxZ) { curT = tMaxX; tMaxX += tDeltaX; wx += stepX; }
            else { curT = tMaxZ; tMaxZ += tDeltaZ; wz += stepZ; }
        }
        return null;
    }

    private static int clamp255(double v) {
        return v <= 0.0 ? 0 : (v >= 255.0 ? 255 : (int) Math.round(v));
    }
    private static double lerpD(double a, double b, double t) { return a + (b - a) * t; }
}