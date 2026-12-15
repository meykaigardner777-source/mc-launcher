package dev.aetheria.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.*;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public final class CustomBgManager {
    public static final class SceneData {
        public String name, dimension;
        public double targetX, targetY, targetZ, yaw, pitch, dist;
        public int lightMode;
        public long savedAtMs;
        public List<DioramaEngine.BlockVisual> palette = new ArrayList<DioramaEngine.BlockVisual>();
        public Map<Long, DioramaEngine.Chunk3D> chunks = new HashMap<Long, DioramaEngine.Chunk3D>();
    }

    private static final SceneData[] CACHE = new SceneData[5];
    private static final boolean[] LOADED_FLAG = new boolean[5];
    private static final SimpleDateFormat DATE_FMT = new SimpleDateFormat("MM/dd HH:mm");

    private CustomBgManager() {}

    private static Path slotPath(int slot) {
        return FabricLoader.getInstance().getConfigDir().resolve("aetheria-bg-slot-" + (slot + 1) + ".dat");
    }

    public static String[] getSlotSummaries() {
        String[] out = new String[5];
        for (int i = 0; i < 5; i++) {
            SceneData sd = loadSlot(i);
            if (sd != null) {
                out[i] = sd.name + " [" + sd.dimension.replace("minecraft:", "") + "] " + DATE_FMT.format(new Date(sd.savedAtMs));
            }
        }
        return out;
    }

    public static synchronized SceneData loadSlot(int slot) {
        if (slot < 0 || slot >= 5) return null;
        if (LOADED_FLAG[slot]) return CACHE[slot];
        LOADED_FLAG[slot] = true;
        Path p = slotPath(slot);
        if (!Files.exists(p)) return null;

        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(p))))) {
            int magic = in.readInt();
            if (magic != 0x41454247) return null; // "AEBG"
            SceneData sd = new SceneData();
            sd.name = in.readUTF();
            sd.dimension = in.readUTF();
            sd.targetX = in.readDouble(); sd.targetY = in.readDouble(); sd.targetZ = in.readDouble();
            sd.yaw = in.readDouble(); sd.pitch = in.readDouble(); sd.dist = in.readDouble();
            sd.lightMode = in.readInt();
            sd.savedAtMs = in.readLong();

            int palCount = in.readInt();
            for (int i = 0; i < palCount; i++) {
                String bName = in.readUTF();
                int tintMode = in.readByte();
                boolean trans = in.readBoolean();
                boolean emis = in.readBoolean();
                int[] top = new int[256], side = new int[256];
                for (int k = 0; k < 256; k++) top[k] = in.readInt();
                for (int k = 0; k < 256; k++) side[k] = in.readInt();
                sd.palette.add(new DioramaEngine.BlockVisual(bName, top, side, tintMode, trans, emis));
            }

            int chunkCount = in.readInt();
            for (int c = 0; c < chunkCount; c++) {
                long ck = in.readLong();
                DioramaEngine.Chunk3D ch = new DioramaEngine.Chunk3D(true);
                for (int i = 0; i < 256; i++) ch.layerCount[i] = in.readByte();
                for (int i = 0; i < 256 * DioramaEngine.MAX_LAYERS; i++) ch.topY[i] = in.readShort();
                for (int i = 0; i < 256 * DioramaEngine.MAX_LAYERS; i++) ch.botY[i] = in.readShort();
                for (int i = 0; i < 256 * DioramaEngine.MAX_LAYERS; i++) ch.matId[i] = in.readShort();
                for (int i = 0; i < 256 * DioramaEngine.MAX_LAYERS; i++) ch.light[i] = in.readByte();
                for (int i = 0; i < 256; i++) ch.waterTopY[i] = in.readShort();
                for (int i = 0; i < 256; i++) ch.waterDepth[i] = in.readByte();
                for (int i = 0; i < 256; i++) ch.biomeTint[i] = in.readInt();
                sd.chunks.put(Long.valueOf(ck), ch);
            }
            CACHE[slot] = sd;
            return sd;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static synchronized int saveCurrentDiorama(Minecraft mc, int slotIndex, String name,
                                                      double targetX, double targetY, double targetZ,
                                                      double yaw, double pitch, double dist, int lightMode) {
        if (mc == null || mc.level == null) return -1;
        int slot = slotIndex;
        if (slot < 0) {
            for (int i = 0; i < 5; i++) {
                if (loadSlot(i) == null) { slot = i; break; }
            }
            if (slot < 0) return -1; // All 5 slots full -> UI opens Replace modal
        }
        if (slot >= 5) return -1;

        int tcx = ((int) Math.floor(targetX)) >> 4;
        int tcz = ((int) Math.floor(targetZ)) >> 4;
        int rad = 6; // 13x13 chunks around camera target

        SceneData sd = new SceneData();
        sd.name = (name == null || name.isEmpty()) ? ("Location #" + (slot + 1)) : name;
        sd.dimension = mc.level.dimension().identifier().toString();
        sd.targetX = targetX; sd.targetY = targetY; sd.targetZ = targetZ;
        sd.yaw = yaw; sd.pitch = pitch; sd.dist = dist;
        sd.lightMode = lightMode;
        sd.savedAtMs = System.currentTimeMillis();

        // Snapshot current palette
        DioramaEngine.snapshotPaletteInto(sd.palette);
        for (int dz = -rad; dz <= rad; dz++) {
            for (int dx = -rad; dx <= rad; dx++) {
                int cx = tcx + dx, cz = tcz + dz;
                DioramaEngine.Chunk3D ch = MapEngine.getChunk3D(mc, cx, cz);
                if (ch != null) sd.chunks.put(Long.valueOf((((long) cx) << 32) | (cz & 0xFFFFFFFFL)), ch);
            }
        }

        try {
            Path p = slotPath(slot);
            Files.createDirectories(p.getParent());
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(p))))) {
                out.writeInt(0x41454247);
                out.writeUTF(sd.name);
                out.writeUTF(sd.dimension);
                out.writeDouble(sd.targetX); out.writeDouble(sd.targetY); out.writeDouble(sd.targetZ);
                out.writeDouble(sd.yaw); out.writeDouble(sd.pitch); out.writeDouble(sd.dist);
                out.writeInt(sd.lightMode);
                out.writeLong(sd.savedAtMs);

                out.writeInt(sd.palette.size());
                for (DioramaEngine.BlockVisual bv : sd.palette) {
                    out.writeUTF(bv.name);
                    out.writeByte(bv.tintMode);
                    out.writeBoolean(bv.translucent);
                    out.writeBoolean(bv.emissive);
                    for (int k = 0; k < 256; k++) out.writeInt(bv.topTex[k]);
                    for (int k = 0; k < 256; k++) out.writeInt(bv.sideTex[k]);
                }

                out.writeInt(sd.chunks.size());
                for (Map.Entry<Long, DioramaEngine.Chunk3D> e : sd.chunks.entrySet()) {
                    out.writeLong(e.getKey().longValue());
                    DioramaEngine.Chunk3D ch = e.getValue();
                    for (int i = 0; i < 256; i++) out.writeByte(ch.layerCount[i]);
                    for (int i = 0; i < 256 * DioramaEngine.MAX_LAYERS; i++) out.writeShort(ch.topY[i]);
                    for (int i = 0; i < 256 * DioramaEngine.MAX_LAYERS; i++) out.writeShort(ch.botY[i]);
                    for (int i = 0; i < 256 * DioramaEngine.MAX_LAYERS; i++) out.writeShort(ch.matId[i]);
                    for (int i = 0; i < 256 * DioramaEngine.MAX_LAYERS; i++) out.writeByte(ch.light[i]);
                    for (int i = 0; i < 256; i++) out.writeShort(ch.waterTopY[i]);
                    for (int i = 0; i < 256; i++) out.writeByte(ch.waterDepth[i]);
                    for (int i = 0; i < 256; i++) out.writeInt(ch.biomeTint[i]);
                }
            }
            CACHE[slot] = sd;
            LOADED_FLAG[slot] = true;
            return slot;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public static synchronized boolean deleteSlot(int slot) {
        if (slot < 0 || slot >= 5) return false;
        CACHE[slot] = null;
        LOADED_FLAG[slot] = true;
        try { Files.deleteIfExists(slotPath(slot)); } catch (Throwable ignored) {}
        return true;
    }
}