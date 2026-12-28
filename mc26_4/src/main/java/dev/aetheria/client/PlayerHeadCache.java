package dev.aetheria.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.MicrosoftAuth;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.TextureResources;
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
    private static final Map<String, TextureResources> HEAD_RES_CACHE = new ConcurrentHashMap<String, TextureResources>();
    private static final Map<String, Identifier> CUSTOM_SKIN_TEX = new ConcurrentHashMap<String, Identifier>();
    private static final Map<String, TextureResources> CUSTOM_SKIN_RES = new ConcurrentHashMap<String, TextureResources>();
    private static final Map<String, Boolean> CUSTOM_SKIN_SLIM = new ConcurrentHashMap<String, Boolean>();
    private static final Map<String, byte[]> CUSTOM_SKIN_BYTES = new ConcurrentHashMap<String, byte[]>();
    private static final Set<String> FETCHING = ConcurrentHashMap.newKeySet();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "aetheria-skin-fetcher"); t.setDaemon(true); return t;
    });

    private static final int[] DEFAULT_STEVE_64 = buildDefaultSteve64();

    private PlayerHeadCache() {}

    private static int[] buildDefaultSteve64() {
        int[] p = new int[64 * 64];
        fillRect(p, 0, 0, 32, 16, 0xFF3E2A1A);
        fillRect(p, 8, 8, 8, 8, 0xFFD9A679);
        fillRect(p, 8, 8, 8, 2, 0xFF3E2A1A);
        p[10 * 64 + 9] = 0xFFFFFFFF; p[10 * 64 + 10] = 0xFF3B66C4;
        p[10 * 64 + 13] = 0xFF3B66C4; p[10 * 64 + 14] = 0xFFFFFFFF;
        fillRect(p, 11, 12, 2, 1, 0xFFB87854);
        fillRect(p, 10, 14, 4, 1, 0xFF8C4E3A);
        fillRect(p, 16, 16, 24, 16, 0xFF00A8A8);
        fillRect(p, 40, 16, 16, 6, 0xFF00A8A8);
        fillRect(p, 40, 22, 16, 10, 0xFFD9A679);
        fillRect(p, 0, 16, 16, 13, 0xFF3A4499);
        fillRect(p, 0, 29, 16, 3, 0xFF424242);
        fillRect(p, 16, 48, 16, 13, 0xFF3A4499);
        fillRect(p, 16, 61, 16, 3, 0xFF424242);
        fillRect(p, 32, 48, 16, 6, 0xFF00A8A8);
        fillRect(p, 32, 54, 16, 10, 0xFFD9A679);
        return p;
    }

    private static Identifier hiddenSteveTex = null;
    private static TextureResources hiddenSteveRes = null;

    public static Identifier getHiddenSteveTex(Minecraft mc) {
        if (hiddenSteveTex != null || mc == null) return hiddenSteveTex;
        try (NativeImage outImg = new NativeImage(NativeImage.Format.RGBA, 64, 64, false)) {
            for (int py = 0; py < 64; py++) {
                for (int px = 0; px < 64; px++) outImg.setPixel(px, py, DEFAULT_STEVE_64[py * 64 + px]);
            }
            Identifier texId = Identifier.fromNamespaceAndPath("aetheria", "hidden_steve_64");
            hiddenSteveRes = AetheriaTextures.replace(mc, texId, "aetheria_hidden_steve_64", outImg, false, hiddenSteveRes);
            hiddenSteveTex = texId;
        } catch (Throwable ignored) {}
        return hiddenSteveTex;
    }

    private static void fillRect(int[] p, int x, int y, int w, int h, int col) {
        for (int yy = y; yy < y + h && yy < 64; yy++)
            for (int xx = x; xx < x + w && xx < 64; xx++) p[yy * 64 + xx] = col;
    }

    private static String normUser(String u) {
        return u == null ? "player" : u.trim().toLowerCase();
    }

    public static Identifier getCustomSkinTex(String username) {
        if (username == null || username.trim().isEmpty()) return null;
        return CUSTOM_SKIN_TEX.get(normUser(username));
    }

    public static boolean isCustomSkinSlim(String username) {
        if (username == null) return false;
        return Boolean.TRUE.equals(CUSTOM_SKIN_SLIM.get(normUser(username)));
    }

    public static byte[] getCustomSkinBytes(String username) {
        if (username == null) return null;
        return CUSTOM_SKIN_BYTES.get(normUser(username));
    }

    public static void clearCustomSkin(String targetUser) {
        String nu = normUser(targetUser);
        CUSTOM_SKIN_TEX.remove(nu);
        CUSTOM_SKIN_SLIM.remove(nu);
        CUSTOM_SKIN_BYTES.remove(nu);
        HEAD_TEX_CACHE.remove("n:" + nu);
        for (ClientConfig.AccountEntry a : ClientConfig.get().accounts) {
            if (nu.equalsIgnoreCase(a.name)) {
                a.skinUsername = "";
                a.skinFileB64 = "";
                if (a.uuid != null && a.uuid.replace("-", "").length() == 32) {
                    HEAD_TEX_CACHE.remove("u:" + a.uuid.replace("-", "").toLowerCase());
                }
            }
        }
        ClientConfig.get().save();
    }

    public static void restoreSavedSkinOverrides(Minecraft mc) {
        if (mc == null) return;
        for (ClientConfig.AccountEntry a : ClientConfig.get().accounts) {
            if (a.skinFileB64 != null && !a.skinFileB64.isEmpty()) {
                try {
                    byte[] bytes = Base64.getDecoder().decode(a.skinFileB64);
                    applyCustomSkinBytes(mc, a.name, bytes, a.skinSlim, false);
                } catch (Throwable ignored) {}
            } else if (a.skinUsername != null && !a.skinUsername.isEmpty()) {
                applySkinFromUsernameAsync(mc, a.name, a.skinUsername, a.skinSlim);
            }
        }
    }

    public static void applySkinFromUsernameAsync(Minecraft mc, String targetUser, String sourceUsernameOrUrl, boolean slim) {
        if (mc == null || sourceUsernameOrUrl == null || sourceUsernameOrUrl.trim().isEmpty()) return;
        final String src = sourceUsernameOrUrl.trim();
        MicrosoftAuth.statusMsg = "Fetching skin for " + src + "...";
        POOL.submit(() -> {
            try {
                byte[] pngBytes = src.startsWith("http://") || src.startsWith("https://")
                    ? httpGetBytes(src)
                    : fetchSkinBytesFromMojangOrMinotar(src, "");
                if (pngBytes == null || pngBytes.length < 32) {
                    MicrosoftAuth.statusMsg = "Could not find skin for '" + src + "'.";
                    return;
                }
                applyCustomSkinBytes(mc, targetUser, pngBytes, slim, true);
                String nu = normUser(targetUser);
                for (ClientConfig.AccountEntry a : ClientConfig.get().accounts) {
                    if (nu.equalsIgnoreCase(a.name)) {
                        a.skinUsername = src;
                        a.skinFileB64 = Base64.getEncoder().encodeToString(pngBytes);
                        a.skinSlim = slim;
                    }
                }
                ClientConfig.get().save();
                MicrosoftAuth.statusMsg = "Applied skin from '" + src + "' to " + targetUser + "!";
            } catch (Throwable t) {
                MicrosoftAuth.statusMsg = "Skin error: " + t.getMessage();
            }
        });
    }

    public static void applyCustomSkinBytes(Minecraft mc, String targetUser, byte[] pngBytes, boolean slim, boolean saveToAccount) {
        if (mc == null || pngBytes == null || pngBytes.length < 32) return;
        try (NativeImage srcImg = NativeImage.read(new ByteArrayInputStream(pngBytes))) {
            int w = srcImg.getWidth(), h = srcImg.getHeight();
            if (w < 64 || h < 32) {
                MicrosoftAuth.statusMsg = "Invalid skin PNG size (needs 64x64 or 64x32).";
                return;
            }
            int[] pix = new int[64 * 64];
            for (int py = 0; py < Math.min(64, h); py++) {
                for (int px = 0; px < 64; px++) pix[py * 64 + px] = srcImg.getPixel(px, py);
            }
            if (h == 32) {
                // Mirror 64x32 legacy limbs to 64x64 format
                for (int y = 16; y < 32; y++) {
                    for (int x = 0; x < 16; x++) pix[(y + 32) * 64 + (x + 16)] = pix[y * 64 + x];
                    for (int x = 40; x < 56; x++) pix[(y + 32) * 64 + (x - 8)] = pix[y * 64 + x];
                }
            }
            String nu = normUser(targetUser);
            CUSTOM_SKIN_BYTES.put(nu, pngBytes);
            CUSTOM_SKIN_SLIM.put(nu, Boolean.valueOf(slim));
            SKIN_64_CACHE.put("n:" + nu, pix);
            for (ClientConfig.AccountEntry a : ClientConfig.get().accounts) {
                if (nu.equalsIgnoreCase(a.name)) {
                    if (a.uuid != null && a.uuid.replace("-", "").length() == 32) {
                        SKIN_64_CACHE.put("u:" + a.uuid.replace("-", "").toLowerCase(), pix);
                    }
                    if (saveToAccount) {
                        a.skinFileB64 = Base64.getEncoder().encodeToString(pngBytes);
                        a.skinSlim = slim;
                    }
                }
            }
            if (saveToAccount) ClientConfig.get().save();

            mc.execute(() -> {
                try {
                    try (NativeImage outImg = new NativeImage(NativeImage.Format.RGBA, 64, 64, false)) {
                        for (int py = 0; py < 64; py++) {
                            for (int px = 0; px < 64; px++) outImg.setPixel(px, py, pix[py * 64 + px]);
                        }
                        String safe = "custom_skin_" + Math.abs(nu.hashCode());
                        Identifier texId = Identifier.fromNamespaceAndPath("aetheria", safe);
                        TextureResources prev = CUSTOM_SKIN_RES.get(nu);
                        TextureResources next = AetheriaTextures.replace(mc, texId, "aetheria_" + safe, outImg, false, prev);
                        if (next != null) CUSTOM_SKIN_RES.put(nu, next);
                        CUSTOM_SKIN_TEX.put(nu, texId);
                    }
                    uploadHeadTex(mc, "n:" + nu, pix);
                    for (ClientConfig.AccountEntry a : ClientConfig.get().accounts) {
                        if (nu.equalsIgnoreCase(a.name) && a.uuid != null && a.uuid.replace("-", "").length() == 32) {
                            uploadHeadTex(mc, "u:" + a.uuid.replace("-", "").toLowerCase(), pix);
                        }
                    }
                    DioramaEngine.markDirty();
                } catch (Throwable ignored) {}
            });
            MicrosoftAuth.statusMsg = "Skin updated for " + targetUser + "!";
        } catch (Throwable t) {
            MicrosoftAuth.statusMsg = "Failed to load skin PNG: " + t.getMessage();
        }
    }

    public static int[] getSkin64(Minecraft mc, String username, String uuid) {
        String nKey = "n:" + normUser(username);
        if (CUSTOM_SKIN_TEX.containsKey(normUser(username)) && SKIN_64_CACHE.containsKey(nKey)) {
            return SKIN_64_CACHE.get(nKey);
        }
        String key = normalizeKey(username, uuid);
        int[] cached = SKIN_64_CACHE.get(key);
        if (cached != null) return cached;
        triggerFetch(mc, key, username, uuid);
        return DEFAULT_STEVE_64;
    }

    public static void drawHead(GuiGraphicsExtractor g, Minecraft mc, String username, String uuid, int x, int y, int size) {
        if (g == null || mc == null) return;
        String selfName = mc.getUser() != null ? mc.getUser().getName() : "";
        if (dev.aetheria.client.common.ClientState.shouldHideSkin(username, selfName)) {
            Identifier stId = HEAD_TEX_CACHE.get("__default__");
            if (stId == null) stId = uploadHeadTex(mc, "__default__", DEFAULT_STEVE_64);
            if (stId != null) g.blit(GuiPipeline.TEXTURED, stId, x, y, 0.0F, 0.0F, size, size, 8, 8, 8, 8, 0xFFFFFFFF);
            return;
        }
        String nu = normUser(username);
        String key = CUSTOM_SKIN_TEX.containsKey(nu) ? ("n:" + nu) : normalizeKey(username, uuid);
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
            g.blit(GuiPipeline.TEXTURED, texId, x, y, 0.0F, 0.0F, size, size, 8, 8, 8, 8, 0xFFFFFFFF);
        }
    }

    public static void drawCompositeBody(GuiGraphicsExtractor g, Minecraft mc, String username, String uuid, int x, int y, int height) {
        if (g == null || mc == null) return;
        String nu = normUser(username);
        int[] skin = SKIN_64_CACHE.get(CUSTOM_SKIN_TEX.containsKey(nu) ? ("n:" + nu) : normalizeKey(username, uuid));
        if (skin == null) {
            triggerFetch(mc, normalizeKey(username, uuid), username, uuid);
            skin = DEFAULT_STEVE_64;
        }
        boolean slim = isCustomSkinSlim(username);
        float u = height / 32.0F;
        int headSz = Math.round(8 * u);
        int armW = Math.round((slim ? 3 : 4) * u);
        int bodyW = Math.round(8 * u), bodyH = Math.round(12 * u);
        int legW = Math.round(4 * u), legH = Math.round(12 * u);
        int cx = x + Math.round(8 * u);

        // Head + Hat
        drawHead(g, mc, username, uuid, cx - headSz / 2, y, headSz);
        // Body, Arms, Legs using flat pixels from skin64
        drawSkinPatch(g, skin, 20, 20, 8, 12, cx - bodyW / 2, y + headSz, bodyW, bodyH);
        drawSkinPatch(g, skin, 44, 20, slim ? 3 : 4, 12, cx - bodyW / 2 - armW, y + headSz, armW, bodyH);
        drawSkinPatch(g, skin, 36, 52, slim ? 3 : 4, 12, cx + bodyW / 2, y + headSz, armW, bodyH);
        drawSkinPatch(g, skin, 4, 20, 4, 12, cx - legW, y + headSz + bodyH, legW, legH);
        drawSkinPatch(g, skin, 20, 52, 4, 12, cx, y + headSz + bodyH, legW, legH);
    }

    private static void drawSkinPatch(GuiGraphicsExtractor g, int[] skin, int tx, int ty, int tw, int th, int dx, int dy, int dw, int dh) {
        for (int py = 0; py < th; py++) {
            int y0 = dy + (py * dh) / th, y1 = dy + ((py + 1) * dh) / th;
            for (int px = 0; px < tw; px++) {
                int x0 = dx + (px * dw) / tw, x1 = dx + ((px + 1) * dw) / tw;
                int col = skin[(ty + py) * 64 + (tx + px)];
                if (((col >>> 24) & 0xFF) < 16) col = 0xFF3A3A48;
                g.fill(x0, y0, Math.max(x0 + 1, x1), Math.max(y0 + 1, y1), col | 0xFF000000);
            }
        }
    }

    private static Identifier uploadHeadTex(Minecraft mc, String key, int[] skin64) {
        try (NativeImage ni = new NativeImage(NativeImage.Format.RGBA, 8, 8, false)) {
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
            TextureResources prev = HEAD_RES_CACHE.get(key);
            TextureResources next = AetheriaTextures.replace(mc, id, "aetheria_" + safe, ni, false, prev);
            if (next != null) HEAD_RES_CACHE.put(key, next);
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
        return "n:" + normUser(name);
    }

    private static byte[] fetchSkinBytesFromMojangOrMinotar(String name, String uuid) throws Exception {
        byte[] pngBytes = null;
        String cleanUuid = uuid != null ? uuid.replace("-", "").trim() : "";
        if (cleanUuid.length() != 32 && name != null && !name.trim().isEmpty()) {
            try {
                String profJson = httpGetString("https://api.mojang.com/users/profiles/minecraft/" + name.trim());
                if (profJson != null) {
                    JsonObject jo = JsonParser.parseString(profJson).getAsJsonObject();
                    if (jo.has("id")) cleanUuid = jo.get("id").getAsString();
                }
            } catch (Throwable ignored) {}
        }
        if (cleanUuid.length() == 32) {
            try {
                String sessJson = httpGetString("https://sessionserver.mojang.com/session/minecraft/profile/" + cleanUuid);
                if (sessJson != null) {
                    JsonObject root = JsonParser.parseString(sessJson).getAsJsonObject();
                    JsonArray props = root.getAsJsonArray("properties");
                    if (props != null) {
                        for (int i = 0; i < props.size(); i++) {
                            JsonObject p = props.get(i).getAsJsonObject();
                            if ("textures".equals(p.get("name").getAsString())) {
                                String texJson = new String(Base64.getDecoder().decode(p.get("value").getAsString()), StandardCharsets.UTF_8);
                                JsonObject tj = JsonParser.parseString(texJson).getAsJsonObject();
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
        return pngBytes;
    }

    private static void triggerFetch(Minecraft mc, String key, String name, String uuid) {
        if (!FETCHING.add(key)) return;
        POOL.submit(() -> {
            try {
                byte[] pngBytes = fetchSkinBytesFromMojangOrMinotar(name, uuid);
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
        conn.setConnectTimeout(4500); conn.setReadTimeout(4500);
        conn.setRequestProperty("User-Agent", "AetheriaClient/1.2");
        if (conn.getResponseCode() != 200) return null;
        try (InputStream is = conn.getInputStream(); ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096]; int r;
            while ((r = is.read(buf)) != -1) baos.write(buf, 0, r);
            return baos.toByteArray();
        }
    }
}