package dev.aetheria.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public final class PlayerHeadCache {
    private static final Map<String, int[]> SKIN_64_CACHE = new ConcurrentHashMap<String, int[]>();
    private static final Map<String, Identifier> HEAD_TEX_CACHE = new ConcurrentHashMap<String, Identifier>();
    private static final Set<String> FETCHING = ConcurrentHashMap.newKeySet();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "aetheria-skin-fetcher"); t.setDaemon(true); return t;
    });

    private static final int[] DEFAULT_STEVE_64 = buildDefaultSteve64();

    private PlayerHeadCache() {}

    private static int[] buildDefaultSteve64() {
        int[] p = new int[64 * 64];
        // Head (8..15, 8..15) + Hair/Hat
        fillRect(p, 0, 0, 32, 16, 0xFF3E2A1A);
        fillRect(p, 8, 8, 8, 8, 0xFFD9A679);
        fillRect(p, 8, 8, 8, 2, 0xFF3E2A1A);
        p[10 * 64 + 9] = 0xFFFFFFFF; p[10 * 64 + 10] = 0xFF3B66C4;
        p[10 * 64 + 13] = 0xFF3B66C4; p[10 * 64 + 14] = 0xFFFFFFFF;
        fillRect(p, 11, 12, 2, 1, 0xFFB87854);
        fillRect(p, 10, 14, 4, 1, 0xFF8C4E3A);
        // Body (16..39, 16..31) cyan shirt
        fillRect(p, 16, 16, 24, 16, 0xFF00A8A8);
        // Arms (40..55, 16..31)
        fillRect(p, 40, 16, 16, 6, 0xFF00A8A8);
        fillRect(p, 40, 22, 16, 10, 0xFFD9A679);
        // Legs (0..15, 16..31) blue jeans + shoes
        fillRect(p, 0, 16, 16, 13, 0xFF3A4499);
        fillRect(p, 0, 29, 16, 3, 0xFF424242);
        return p;
    }

    private static void fillRect(int[] p, int x, int y, int w, int h, int col) {
        for (int yy = y; yy < y + h && yy < 64; yy++)
            for (int xx = x; xx < x + w && xx < 64; xx++) p[yy * 64 + xx] = col;
    }

    public static int[] getSkin64(Minecraft mc, String username, String uuid) {
        String key = normalizeKey(username, uuid);
        int[] cached = SKIN_64_CACHE.get(key);
        if (cached != null) return cached;
        triggerFetch(mc, key, username, uuid);
        return DEFAULT_STEVE_64;
    }

    public static void drawHead(GuiGraphicsExtractor g, Minecraft mc, String username, String uuid, int x, int y, int size) {
        if (g == null || mc == null) return;
        String key = normalizeKey(username, uuid);
        Identifier texId = HEAD_TEX_CACHE.get(key);
        if (texId == null) {
            int[] skin = SKIN_64_CACHE.get(key);
            if (skin == null) {
                triggerFetch(mc, key, username, uuid);
                skin = DEFAULT_STEVE_64;
            }
            if (skin == DEFAULT_STEVE_64 && HEAD_TEX_CACHE.containsKey("__default__")) {
                texId = HEAD_TEX_CACHE.get("__default__");
            } else {
                String regKey = (skin == DEFAULT_STEVE_64) ? "__default__" : key;
                texId = uploadHeadTex(mc, regKey, skin);
            }
        }
        if (texId != null) {
            g.blit(RenderPipelines.GUI_TEXTURED, texId, x, y, 0.0F, 0.0F, size, size, 8, 8, 8, 8, 0xFFFFFFFF);
        }
    }

    private static Identifier uploadHeadTex(Minecraft mc, String key, int[] skin64) {
        try {
            NativeImage ni = new NativeImage(NativeImage.Format.RGBA, 8, 8, false);
            for (int py = 0; py < 8; py++) {
                for (int px = 0; px < 8; px++) {
                    int base = skin64[(8 + py) * 64 + (8 + px)];
                    int hat = skin64[(8 + py) * 64 + (40 + px)];
                    int aHat = (hat >>> 24) & 0xFF;
                    int finalCol = aHat > 32 ? blend(base, hat, aHat / 255.0F) : (base | 0xFF000000);
                    ni.setPixel(px, py, finalCol);
                }
            }
            String safe = "head_" + Math.abs(key.hashCode());
            Identifier id = Identifier.fromNamespaceAndPath("aetheria", safe);
            DynamicTexture dt = new DynamicTexture(() -> "aetheria_" + safe, ni);
            mc.getTextureManager().register(id, dt);
            HEAD_TEX_CACHE.put(key, id);
            return id;
        } catch (Throwable ignored) { return null; }
    }

    private static int blend(int bg, int fg, float a) {
        int r = Math.round(((bg >> 16) & 0xFF) * (1 - a) + ((fg >> 16) & 0xFF) * a);
        int g = Math.round(((bg >> 8) & 0xFF) * (1 - a) + ((fg >> 8) & 0xFF) * a);
        int b = Math.round((bg & 0xFF) * (1 - a) + (fg & 0xFF) * a);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static String normalizeKey(String name, String uuid) {
        if (uuid != null && uuid.replace("-", "").length() == 32) return "u:" + uuid.replace("-", "").toLowerCase();
        return "n:" + (name == null ? "player" : name.trim().toLowerCase());
    }

    private static void triggerFetch(Minecraft mc, String key, String name, String uuid) {
        if (!FETCHING.add(key)) return;
        POOL.submit(() -> {
            try {
                byte[] pngBytes = null;
                String cleanUuid = uuid != null ? uuid.replace("-", "").trim() : "";
                if (cleanUuid.length() != 32 && name != null && !name.trim().isEmpty()) {
                    try {
                        String profJson = httpGetString("https://api.mojang.com/users/profiles/minecraft/" + name.trim());
                        if (profJson != null) {
                            JsonObject jo = new JsonParser().parse(profJson).getAsJsonObject();
                            if (jo.has("id")) cleanUuid = jo.get("id").getAsString();
                        }
                    } catch (Throwable ignored) {}
                }
                if (cleanUuid.length() == 32) {
                    try {
                        String sessJson = httpGetString("https://sessionserver.mojang.com/session/minecraft/profile/" + cleanUuid);
                        if (sessJson != null) {
                            JsonObject root = new JsonParser().parse(sessJson).getAsJsonObject();
                            JsonArray props = root.getAsJsonArray("properties");
                            if (props != null) {
                                for (int i = 0; i < props.size(); i++) {
                                    JsonObject p = props.get(i).getAsJsonObject();
                                    if ("textures".equals(p.get("name").getAsString())) {
                                        String texJson = new String(Base64.getDecoder().decode(p.get("value").getAsString()), StandardCharsets.UTF_8);
                                        JsonObject tj = new JsonParser().parse(texJson).getAsJsonObject();
                                        String skinUrl = tj.getAsJsonObject("textures").getAsJsonObject("SKIN").get("url").getAsString();
                                        pngBytes = httpGetBytes(skinUrl);
                                        break;
                                    }
                                }
                            }
                        }
                    } catch (Throwable ignored) {}
                }
                if (pngBytes == null && name != null && !name.trim().isEmpty()) {
                    pngBytes = httpGetBytes("https://minotar.net/skin/" + name.trim());
                }
                if (pngBytes != null && pngBytes.length > 32) {
                    try (NativeImage ni = NativeImage.read(new ByteArrayInputStream(pngBytes))) {
                        int w = ni.getWidth(), h = ni.getHeight();
                        if (w >= 64 && h >= 32) {
                            int[] pix = new int[64 * 64];
                            for (int py = 0; py < Math.min(64, h); py++) {
                                for (int px = 0; px < 64; px++) pix[py * 64 + px] = ni.getPixel(px, py);
                            }
                            SKIN_64_CACHE.put(key, pix);
                            mc.execute(() -> uploadHeadTex(mc, key, pix));
                            DioramaEngine.markDirty();
                        }
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                FETCHING.remove(key);
            }
        });
    }

    private static String httpGetString(String urlStr) throws Exception {
        byte[] b = httpGetBytes(urlStr);
        return b != null ? new String(b, StandardCharsets.UTF_8) : null;
    }

    private static byte[] httpGetBytes(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(4000); conn.setReadTimeout(4000);
        conn.setRequestProperty("User-Agent", "AetheriaClient/1.1");
        if (conn.getResponseCode() != 200) return null;
        try (InputStream is = conn.getInputStream(); ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096]; int r;
            while ((r = is.read(buf)) != -1) baos.write(buf, 0, r);
            return baos.toByteArray();
        }
    }
}