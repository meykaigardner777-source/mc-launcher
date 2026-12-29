package dev.aetheria.client.common;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.*;
import java.util.regex.*;

public final class ClientState {
    public static final long START_TIME_MS = System.currentTimeMillis();
    public static final int UI_BACKDROP = 0x7A000000, UI_PANEL = 0xDC09090B, UI_TITLEBAR = 0xCC121215, UI_CARD = 0xA8121215, UI_CARD_HOVER = 0xCE18181D;
    public static final int UI_INPUT = 0x99121215, UI_BORDER = 0xFF27272A, UI_BORDER_HOV = 0xFF3F3F46, UI_TEXT = 0xFFF4F4F5, UI_TEXT_MUTED = 0xFFA1A1AA, UI_TEXT_DIM = 0xFF71717A, UI_DANGER = 0xFFEF4444;

    private static final Deque<Long> LEFT_CLICKS = new ArrayDeque<Long>(), RIGHT_CLICKS = new ArrayDeque<Long>();
    private static boolean leftDown = false, rightDown = false, zooming = false, freeLook = false, toggleSneaking = false;
    private static float currentZoomDivisor = 1.0f, scrollZoomOffset = 0.0f, freeLookYaw = 0.0f, freeLookPitch = 0.0f, thirdPersonDist = 4.0f;
    private static boolean freeLookReturning = false;
    private static String lowDurabilityBanner = "", toastBanner = "";
    private static long lowDurabilityUntilMs = 0L, toastUntilMs = 0L;
    private static long lastZoomFrameNs = 0L, lastHitTimeMs = 0L, lastOnePctSortMs = 0L, lastAttackRecordMs = 0L;
    private static final Map<String, Integer> HEX_COLOR_CACHE = new HashMap<String, Integer>();
    private static int comboCount = 0, swingsTotal = 0, swingsLanded = 0, killCount = 0, deathCount = 0, lastAttackedEntityId = -1;
    private static long lastAttackedEntityMs = 0L;
    private static double lastReachBlocks = 0.0, maxReachBlocks = 0.0, reachSumBlocks = 0.0, allocRateMbSec = 0.0;
    private static float lastTickMs = 0.0F;
    private static long lastAllocSampleMs = 0L, lastUsedHeapBytes = 0L;
    private static String recapArmor = "None", recapTarget = "None", recapWp = "No Waypoints";
    private static double recapReach = 0.0;
    private static int recapCps = 0;
    private static String stickyTargetName = "";
    private static float stickyTargetHp = 0.0F, stickyTargetMaxHp = 20.0F, stickyTargetAbs = 0.0F;
    private static double stickyTargetDist = 0.0;
    private static long stickyTargetUntilMs = 0L;
    private static volatile boolean activeSeedFlag = false;
    private static volatile long activeSeedValue = 0L;

    public static void setActiveSeed(long seed, boolean active) { activeSeedValue = seed; activeSeedFlag = active; }
    public static long getActiveSeed() { return activeSeedValue; }
    public static void setActiveSeedFlag(boolean active) { activeSeedFlag = active; }
    public static boolean hasActiveSeed() { return activeSeedFlag; }

    public static void updateStickyTarget(String name, float hp, float maxHp, float abs, double dist) {
        if (name == null || name.isEmpty() || hp <= 0.0F) return;
        stickyTargetName = name; stickyTargetHp = hp; stickyTargetMaxHp = Math.max(1.0F, maxHp);
        stickyTargetAbs = Math.max(0.0F, abs); stickyTargetDist = dist;
        stickyTargetUntilMs = System.currentTimeMillis() + 3500L;
    }
    public static boolean hasStickyTarget() { return System.currentTimeMillis() <= stickyTargetUntilMs && !stickyTargetName.isEmpty() && stickyTargetHp > 0.0F; }
    public static String getStickyTargetName() { return stickyTargetName; }
    public static float getStickyTargetHp() { return stickyTargetHp; }
    public static float getStickyTargetMaxHp() { return stickyTargetMaxHp; }
    public static float getStickyTargetAbs() { return stickyTargetAbs; }
    public static double getStickyTargetDist() { return stickyTargetDist; }

    public static class ChatCoordEntry {
        public final String preview;
        public final int[] numbers;
        public final long timeMs;
        public ChatCoordEntry(String preview, int[] numbers) {
            this.preview = preview;
            this.numbers = numbers;
            this.timeMs = System.currentTimeMillis();
        }
    }
    private static final List<ChatCoordEntry> CHAT_COORD_ENTRIES = new ArrayList<ChatCoordEntry>();
    private static final Pattern TIME_PATTERN = Pattern.compile("\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b");
    private static final Pattern NUM_PATTERN = Pattern.compile("(?<![\\w.])(-?\\d{1,7})(?:\\.\\d+)?(?![\\w.])");
    private static volatile long lastMentionPingMs = 0L;

    public static synchronized boolean processIncomingChat(String rawText, String selfName) {
        return processIncomingChat(rawText, selfName, false);
    }

    public static synchronized boolean processIncomingChat(String rawText, String selfName, boolean historySyncOnly) {
        if (rawText == null || rawText.isEmpty()) return false;
        String clean = rawText.replaceAll("\\u00a7.", "").trim();
        if (clean.isEmpty()) return false;
        String forNums = clean.replaceFirst("^\\[\\d{1,2}:\\d{2}(:\\d{2})?\\]\\s*", "");
        String scrubbed = TIME_PATTERN.matcher(forNums).replaceAll(" ");
        Matcher m = NUM_PATTERN.matcher(scrubbed);
        List<Integer> found = new ArrayList<Integer>();
        while (m.find() && found.size() < 8) {
            try { found.add(Integer.valueOf(Integer.parseInt(m.group(1)))); } catch (Exception ignored) {}
        }
        if (found.size() >= 2) {
            int[] arr = new int[found.size()];
            for (int i = 0; i < found.size(); i++) arr[i] = found.get(i).intValue();
            String shortTxt = forNums.length() > 44 ? (forNums.substring(0, 42) + "..") : forNums;
            boolean already = false;
            for (int i = 0; i < CHAT_COORD_ENTRIES.size(); i++) {
                ChatCoordEntry ex = CHAT_COORD_ENTRIES.get(i);
                if (ex.preview.equals(shortTxt) && Arrays.equals(ex.numbers, arr)) {
                    already = true;
                    break;
                }
            }
            if (!already) {
                if (historySyncOnly) CHAT_COORD_ENTRIES.add(new ChatCoordEntry(shortTxt, arr));
                else CHAT_COORD_ENTRIES.add(0, new ChatCoordEntry(shortTxt, arr));
                while (CHAT_COORD_ENTRIES.size() > 15) CHAT_COORD_ENTRIES.remove(CHAT_COORD_ENTRIES.size() - 1);
            }
        }
        if (!historySyncOnly && selfName != null && !selfName.isEmpty() && clean.toLowerCase().contains(selfName.toLowerCase())) {
            String shortM = clean.length() > 48 ? (clean.substring(0, 46) + "..") : clean;
            CHAT_MENTIONS.addFirst(shortM);
            while (CHAT_MENTIONS.size() > 5) CHAT_MENTIONS.removeLast();
            long now = System.currentTimeMillis();
            if (now - lastMentionPingMs > 600L) { lastMentionPingMs = now; return true; }
        }
        return false;
    }
    public static synchronized List<ChatCoordEntry> getChatCoordEntries() {
        return new ArrayList<ChatCoordEntry>(CHAT_COORD_ENTRIES);
    }

    private static int playerX = 0, playerY = 64, playerZ = 0;
    private static String playerDim = "minecraft:overworld", currentWorldKey = "global";
    private static boolean breakingActive = false;
    private static int breakX = 0, breakY = 0, breakZ = 0;
    private static float breakProgress = 0.0F;

    private static final float[] FRAMETIMES = new float[48], PING_HISTORY = new float[32], CPS_HISTORY = new float[32], REACH_HISTORY = new float[20];
    private static int frameIdx = 0, pingIdx = 0, cpsIdx = 0, reachIdx = 0, reachHitCount = 0, minFps = 9999, maxFps = 0, onePctLowFps = 0;
    private static long prevFrameNs = 0L, lastPingSampleMs = 0L, lastCpsSampleMs = 0L, lastWorldTickSampleMs = 0L, lastWorldTickVal = -1L, prevPosMs = 0L;
    private static double estimatedTps = 20.0, estimatedTickMs = 50.0, prevPosX = 0, prevPosY = 0, prevPosZ = 0, speedBps = 0, speed3dBps = 0;
    private static float prevYaw = 0f, prevPitch = 0f, mouseVelX = 0f, mouseVelY = 0f;

    private static boolean swRunning = false, hasDeathLoc = false, wasDead = false;
    private static long swAccumMs = 0L, swStartMs = 0L, countdownEndMs = 0L, pearlCooldownEndMs = 0L, shieldCooldownEndMs = 0L, splitStartMs = START_TIME_MS;
    private static int splitIndex = 0, lastDeathX = 0, lastDeathY = 0, lastDeathZ = 0, spawnX = 0, spawnY = 64, spawnZ = 0;
    private static final String[] SPLIT_NAMES = {"Overworld", "Nether", "Bastion", "Fortress", "Stronghold", "End"};
    private static final Deque<String> PICKUP_FEED = new ArrayDeque<String>(), CHAT_MENTIONS = new ArrayDeque<String>();
    private static final Map<String, Integer> NAME_TO_GLFW = new LinkedHashMap<String, Integer>();
    private static final Map<Integer, String> GLFW_TO_NAME = new LinkedHashMap<Integer, String>();

    static {
        regKey("NONE", -1);
        for (char c = 'A'; c <= 'Z'; c++) regKey(String.valueOf(c), (int) c);
        for (char c = '0'; c <= '9'; c++) regKey(String.valueOf(c), (int) c);
        for (int i = 1; i <= 12; i++) regKey("F" + i, 289 + i);
        regKey("SPACE", 32); regKey("APOSTROPHE", 39); regKey("COMMA", 44); regKey("MINUS", 45); regKey("PERIOD", 46); regKey("SLASH", 47);
        regKey("SEMICOLON", 59); regKey("EQUAL", 61); regKey("LBRACKET", 91); regKey("BACKSLASH", 92); regKey("RBRACKET", 93); regKey("GRAVE", 96);
        regKey("TAB", 258); regKey("ENTER", 257); regKey("BACKSPACE", 259); regKey("INSERT", 260); regKey("DELETE", 261);
        regKey("RIGHT", 262); regKey("LEFT", 263); regKey("DOWN", 264); regKey("UP", 265);
        regKey("PAGEUP", 266); regKey("PAGEDOWN", 267); regKey("HOME", 268); regKey("END", 269); regKey("CAPSLOCK", 280);
        regKey("LSHIFT", 340); regKey("LCTRL", 341); regKey("LALT", 342); regKey("RSHIFT", 344); regKey("RCTRL", 345); regKey("RALT", 346);
        for (int i = 0; i <= 9; i++) regKey("KP" + i, 320 + i);
        NAME_TO_GLFW.put("ALT", Integer.valueOf(342)); NAME_TO_GLFW.put("CTRL", Integer.valueOf(341)); NAME_TO_GLFW.put("SHIFT", Integer.valueOf(340));
    }

    public static void clearPlatformKeysForRebind() { NAME_TO_GLFW.clear(); GLFW_TO_NAME.clear(); NAME_TO_GLFW.put("NONE", Integer.valueOf(-1)); }
    public static void registerPlatformKey(String name, int code) { if (name == null || name.isEmpty() || code <= 0) return; String u = name.trim().toUpperCase(); NAME_TO_GLFW.put(u, Integer.valueOf(code)); GLFW_TO_NAME.put(Integer.valueOf(code), u); }
    public static boolean isKey(int keyCode, String name, int fallback) { return keyCode == nameToGlfwKey(name, fallback); }
    private static void regKey(String name, int code) { NAME_TO_GLFW.put(name, Integer.valueOf(code)); if (code > 0) GLFW_TO_NAME.put(Integer.valueOf(code), name); }
    public static String glfwKeyToName(int code) { String s = GLFW_TO_NAME.get(Integer.valueOf(code)); return s != null ? s : ("KEY_" + code); }
    public static int nameToGlfwKey(String name, int fallback) {
        if (name == null || name.isEmpty()) return fallback;
        String u = name.trim().toUpperCase(); Integer found = NAME_TO_GLFW.get(u);
        if (found != null) return found.intValue();
        if (u.startsWith("KEY_")) try { return Integer.parseInt(u.substring(4)); } catch (Exception ignored) {}
        return fallback;
    }

    public static class StructurePin {
        public final String name, type, worldId, dimension;
        public final int x, z;
        public final boolean fromSeed;
        public StructurePin(String name, String type, int x, int z, String dim, String worldId, boolean fromSeed) {
            this.name = name; this.type = type; this.x = x; this.z = z;
            this.dimension = dim == null ? "minecraft:overworld" : dim;
            this.worldId = worldId == null ? "global" : worldId;
            this.fromSeed = fromSeed;
        }
    }
    private static final List<StructurePin> SEED_STRUCTURES = new ArrayList<StructurePin>();
    private static final List<StructurePin> SCANNED_STRUCTURES = new ArrayList<StructurePin>();
    private static List<StructurePin> cachedVisStructs = Collections.emptyList();
    private static long structCacheVersion = 0L, lastBuiltStructVer = -1L;
    private static String lastVisDim = "", lastVisWorld = "";
    private static boolean lastVisHideLoot = false;
    private static long lastVisRebuildMs = 0L;
    private static volatile String activeSeedMode = "No Seed (Scanned)";
    private static volatile boolean seedDirty = true;

    public static void markSeedDirty() { seedDirty = true; }
    public static boolean consumeSeedDirty() { boolean d = seedDirty; seedDirty = false; return d; }
    private static volatile boolean mapCacheDirty = false;
    public static void markMapCacheDirty() { mapCacheDirty = true; }
    public static boolean consumeMapCacheDirty() { boolean d = mapCacheDirty; mapCacheDirty = false; return d; }

    public static String getActiveSeedMode() { return activeSeedMode; }
    public static void setActiveSeedMode(String m) { if (m != null) activeSeedMode = m; }
    public static synchronized void setSeedStructures(List<StructurePin> list) { SEED_STRUCTURES.clear(); if (list != null) SEED_STRUCTURES.addAll(list); structCacheVersion++; }
    public static synchronized void addScannedStructure(String name, String type, int x, int z, String dim, String worldId) {
        for (int i = 0; i < SCANNED_STRUCTURES.size(); i++) {
            StructurePin s = SCANNED_STRUCTURES.get(i);
            if (s.type.equals(type) && s.dimension.equals(dim) && Math.hypot(s.x - x, s.z - z) < 56.0) return;
        }
        SCANNED_STRUCTURES.add(new StructurePin(name, type, x, z, dim, worldId, false)); structCacheVersion++;
        if (SCANNED_STRUCTURES.size() > 250) SCANNED_STRUCTURES.remove(0);
    }
    public static String structureKey(StructurePin s, String worldKey) {
        if (s == null) return "";
        String wk = (worldKey == null || worldKey.isEmpty()) ? s.worldId : worldKey;
        return wk + "|" + s.dimension + "|" + s.type + "|" + s.x + "|" + s.z;
    }
    public static synchronized List<StructurePin> getVisibleStructures(String dim, String worldKey) {
        ClientConfig cfg = ClientConfig.get();
        boolean hideLooted = cfg.getBool("minimap_hide_looted", false);
        long now = System.currentTimeMillis();
        if (lastBuiltStructVer == structCacheVersion && hideLooted == lastVisHideLoot
                && Objects.equals(dim, lastVisDim) && Objects.equals(worldKey, lastVisWorld)
                && (now - lastVisRebuildMs) < 350L) {
            return cachedVisStructs;
        }
        lastBuiltStructVer = structCacheVersion;
        lastVisHideLoot = hideLooted;
        lastVisDim = dim;
        lastVisWorld = worldKey;
        lastVisRebuildMs = now;
        List<StructurePin> res = buildVisibleStructuresInternal(cfg, dim, worldKey, hideLooted);
        cachedVisStructs = res;
        return res;
    }
    private static List<StructurePin> buildVisibleStructuresInternal(ClientConfig cfg, String dim, String worldKey, boolean hideLooted) {
        List<StructurePin> out = new ArrayList<StructurePin>();
        for (int pass = 0; pass < 2; pass++) {
            List<StructurePin> src = (pass == 0) ? SCANNED_STRUCTURES : SEED_STRUCTURES;
            for (int i = 0; i < src.size(); i++) {
                StructurePin s = src.get(i);
                if (dim != null && !dim.equals(s.dimension)) continue;
                if (!"global".equalsIgnoreCase(s.worldId) && worldKey != null && !worldKey.equalsIgnoreCase(s.worldId)) continue;
                if (!cfg.getBool("struct_" + s.type, true)) continue;
                if (hideLooted && cfg.isStructureLooted(structureKey(s, worldKey))) continue;
                out.add(s);
            }
        }
        return out;
    }
    private ClientState() {}

    public static void updatePlayerPos(int x, int y, int z, String dim) { updatePlayerPos(x, y, z, dim, currentWorldKey); }
    public static void updatePlayerPos(int x, int y, int z, String dim, String worldKey) {
        playerX = x; playerY = y; playerZ = z;
        if (dim != null && !dim.isEmpty()) playerDim = dim;
        if (worldKey != null && !worldKey.isEmpty()) currentWorldKey = worldKey;
    }
    public static int getPlayerX() { return playerX; } public static int getPlayerY() { return playerY; } public static int getPlayerZ() { return playerZ; }
    public static String getPlayerDim() { return playerDim; } public static String getCurrentWorldKey() { return currentWorldKey; } public static void setCurrentWorldKey(String worldKey) { if (worldKey != null && !worldKey.isEmpty()) currentWorldKey = worldKey; }

    public static void setBlockBreak(boolean active, int x, int y, int z, float progress) {
        breakingActive = active; breakX = x; breakY = y; breakZ = z; breakProgress = Math.max(0.0F, Math.min(1.0F, progress));
    }
    public static boolean isBreakingActive() { return breakingActive && breakProgress > 0.005F; }
    public static int getBreakX() { return breakX; } public static int getBreakY() { return breakY; } public static int getBreakZ() { return breakZ; }
    public static float getBreakProgress() { return breakProgress; }

    public static int getAccentColor() { return ClientConfig.get().cachedAccentArgb; }
    public static int getAccentFg() { return ClientConfig.get().cachedAccentFgArgb; }

    public static int getThemePanelRgb() {
        String th = ClientConfig.get().getString("ui_theme", "midnight");
        if ("obsidian".equals(th)) return 0xFF09090D;
        if ("slate".equals(th)) return 0xFF121622;
        if ("cyber".equals(th)) return 0xFF0A1419;
        if ("sakura".equals(th)) return 0xFF18101C;
        if ("emerald_glass".equals(th)) return 0xFF091612;
        if ("crimson_dark".equals(th)) return 0xFF180C10;
        return 0xFF0E1019;
    }
    public static int getThemeSidebarBg() {
        String th = ClientConfig.get().getString("ui_theme", "midnight");
        if ("obsidian".equals(th)) return 0xEE08080B;
        if ("slate".equals(th)) return 0xEE0E121C;
        if ("cyber".equals(th)) return 0xEE071014;
        if ("sakura".equals(th)) return 0xEE130C17;
        if ("emerald_glass".equals(th)) return 0xEE07110E;
        if ("crimson_dark".equals(th)) return 0xEE13090C;
        return 0xEE0B0D15;
    }
    public static int getThemeHeaderBg() {
        String th = ClientConfig.get().getString("ui_theme", "midnight");
        if ("obsidian".equals(th)) return 0xFF111116;
        if ("slate".equals(th)) return 0xFF171C2B;
        if ("cyber".equals(th)) return 0xFF0E1B21;
        if ("sakura".equals(th)) return 0xFF201526;
        if ("emerald_glass".equals(th)) return 0xFF0E1E19;
        if ("crimson_dark".equals(th)) return 0xFF201015;
        return 0xFF131624;
    }
    public static int getThemeCardBg() {
        String th = ClientConfig.get().getString("ui_theme", "midnight");
        if ("obsidian".equals(th)) return 0xFF131319;
        if ("slate".equals(th)) return 0xFF1A2030;
        if ("cyber".equals(th)) return 0xFF102027;
        if ("sakura".equals(th)) return 0xFF23182A;
        if ("emerald_glass".equals(th)) return 0xFF10221C;
        if ("crimson_dark".equals(th)) return 0xFF231318;
        return 0xFF151927;
    }
    public static int getThemeCardHoverBg() { return brightenArgb(getThemeCardBg(), 12); }
    public static int getThemeBorder() {
        String th = ClientConfig.get().getString("ui_theme", "midnight");
        if ("obsidian".equals(th)) return 0xFF27272E;
        if ("slate".equals(th)) return 0xFF2A3348;
        if ("cyber".equals(th)) return 0xFF1A343E;
        if ("sakura".equals(th)) return 0xFF392742;
        if ("emerald_glass".equals(th)) return 0xFF1A3A2F;
        if ("crimson_dark".equals(th)) return 0xFF3A1E26;
        return 0xFF252B3F;
    }

    public static int withAlpha(int rgbOrArgb, int alpha255) { return ((alpha255 & 0xFF) << 24) | (rgbOrArgb & 0x00FFFFFF); }
    public static int scaleAlpha(int argb, double factor) { return ((((int) Math.round(((argb >>> 24) & 0xFF) * Math.max(0.0, Math.min(1.0, factor)))) & 0xFF) << 24) | (argb & 0x00FFFFFF); }
    public static int lerpColor(int a, int b, float t) {
        t = Math.max(0.0F, Math.min(1.0F, t));
        int aa = (a >>> 24) & 0xFF, ar = (a >>> 16) & 0xFF, ag = (a >>> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >>> 16) & 0xFF, bg = (b >>> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }

    public static synchronized void setMouseButton(boolean isLeft, boolean down, boolean inWorld) {
        if (isLeft) { if (down && !leftDown && inWorld) { LEFT_CLICKS.addLast(Long.valueOf(System.currentTimeMillis())); swingsTotal++; } leftDown = down; }
        else { if (down && !rightDown && inWorld) RIGHT_CLICKS.addLast(Long.valueOf(System.currentTimeMillis())); rightDown = down; }
    }
    public static boolean isLeftDown() { return leftDown; } public static boolean isRightDown() { return rightDown; }
    public static synchronized int getLeftCps() { long now = System.currentTimeMillis(); while (!LEFT_CLICKS.isEmpty() && now - LEFT_CLICKS.peekFirst().longValue() > 1000L) LEFT_CLICKS.removeFirst(); return LEFT_CLICKS.size(); }
    public static synchronized int getRightCps() { long now = System.currentTimeMillis(); while (!RIGHT_CLICKS.isEmpty() && now - RIGHT_CLICKS.peekFirst().longValue() > 1000L) RIGHT_CLICKS.removeFirst(); return RIGHT_CLICKS.size(); }

    public static void setZooming(boolean active) { if (!active && zooming && ClientConfig.get().getBool("cam_zoom_reset_scroll", true)) scrollZoomOffset = 0.0f; zooming = active; }
    public static boolean isZooming() { return zooming; }
    public static void adjustZoomScroll(double verticalDelta) {
        if (!zooming) return;
        float step = (float) (verticalDelta * Math.max(0.5, (ClientConfig.get().getZoomFactor() + scrollZoomOffset) * 0.2));
        scrollZoomOffset = Math.max(-2.5f, Math.min(20.0f, scrollZoomOffset + step));
    }
    public static float getSmoothedZoomDivisor() {
        ClientConfig cfg = ClientConfig.get(); float target = zooming ? Math.max(1.5f, Math.min(24.0f, (float) cfg.getZoomFactor() + scrollZoomOffset)) : 1.0f;
        long now = System.nanoTime(); float dt = lastZoomFrameNs == 0L ? 0.016f : Math.min(0.1f, (now - lastZoomFrameNs) / 1_000_000_000.0f); lastZoomFrameNs = now;
        if (!cfg.getBool("cam_zoom_ease", true)) { currentZoomDivisor = target; return currentZoomDivisor; }
        currentZoomDivisor += (target - currentZoomDivisor) * Math.min(1.0f, dt * 18.0f);
        if (Math.abs(target - currentZoomDivisor) < 0.01f) currentZoomDivisor = target;
        return Math.max(1.0f, currentZoomDivisor);
    }
    public static boolean shouldSlowMouse() { return zooming && ClientConfig.get().getBool("cam_zoom_slow", true); }
    public static boolean shouldCancelVanillaCrosshair() { return !"vanilla".equalsIgnoreCase(ClientConfig.get().getString("pvp_xhair_style", "classic")); }

    public static void initFreeLook(float yaw, float pitch) { freeLookYaw = yaw; freeLookPitch = Math.max(-90.0f, Math.min(90.0f, pitch)); }
    public static void addFreeLookDelta(float dYaw, float dPitch) { freeLookYaw += dYaw; freeLookPitch = Math.max(-90.0f, Math.min(90.0f, freeLookPitch + dPitch)); }
    public static float getFreeLookYaw() { return freeLookYaw; } public static float getFreeLookPitch() { return freeLookPitch; }
    public static void setFreeLook(boolean active) { if (active) freeLookReturning = false; freeLook = active; } public static boolean isFreeLook() { return freeLook; }
    public static float getThirdPersonDist() { return thirdPersonDist; }
    public static void adjustThirdPersonDist(double delta) { thirdPersonDist = (float) Math.max(2.0, Math.min(12.0, thirdPersonDist - delta * 0.5)); }
    public static void setThirdPersonDist(float d) { thirdPersonDist = Math.max(2.0f, Math.min(12.0f, d)); }
    public static void triggerLowDurabilityAlert(String text) { lowDurabilityBanner = text; lowDurabilityUntilMs = System.currentTimeMillis() + 3600L; }
    public static String getLowDurabilityBanner() { return System.currentTimeMillis() <= lowDurabilityUntilMs ? lowDurabilityBanner : ""; }
    private static long killFlashUntilMs = 0L;
    private static int killFlashRgb = 0x22D3EE;
    public static void triggerKillFlash(int rgb) { killFlashRgb = rgb & 0x00FFFFFF; killFlashUntilMs = System.currentTimeMillis() + 260L; }
    public static float getKillFlashAlpha() { long rem = killFlashUntilMs - System.currentTimeMillis(); return rem <= 0L ? 0.0F : Math.min(1.0F, rem / 260.0F); }
    public static int getKillFlashColor() { return killFlashRgb; }

    public static void triggerToast(String text) { toastBanner = text == null ? "" : text; toastUntilMs = System.currentTimeMillis() + 2600L; }
    public static String getToastBanner() { return System.currentTimeMillis() <= toastUntilMs ? toastBanner : ""; }
    public static void beginFreeLookReturn() { freeLookReturning = true; }
    public static boolean isFreeLookActiveOrReturning() { return freeLook || freeLookReturning; }
    public static void stepFreeLookReturn(float realYaw, float realPitch) {
        if (!freeLookReturning || freeLook) return;
        float dy = ((realYaw - freeLookYaw) % 360.0f + 540.0f) % 360.0f - 180.0f;
        float dp = realPitch - freeLookPitch;
        freeLookYaw += dy * 0.35f;
        freeLookPitch += dp * 0.35f;
        if (Math.abs(dy) < 0.8f && Math.abs(dp) < 0.8f) { freeLookYaw = realYaw; freeLookPitch = realPitch; freeLookReturning = false; }
    }
    private static final String[][] EMOJI_MAP = {
        {":heart:","\u2764"}, {":fire:","\uD83D\uDD25"}, {":star:","\u2605"}, {":sword:","\u2694"},
        {":crown:","\uD83D\uDC51"}, {":skull:","\uD83D\uDC80"}, {":check:","\u2714"}, {":x:","\u2718"},
        {":gem:","\uD83D\uDC8E"}, {":diamond:","\uD83D\uDC8E"}, {":sparkle:","\u2728"}, {":smile:","\u263A"},
        {":100:","\uD83D\uDCAF"}, {":shield:","\uD83D\uDEE1"}, {":lightning:","\u26A1"}, {":sun:","\u2600"},
        {":moon:","\uD83C\uDF19"}, {":wave:","\uD83D\uDC4B"}, {":thumbsup:","\uD83D\uDC4D"}, {":gg:","\u2605 GG \u2605"}
    };
    public static String expandChatEmojis(String s) {
        if (s == null || s.indexOf(':') < 0) return s;
        String out = s;
        for (int i = 0; i < EMOJI_MAP.length; i++) out = out.replace(EMOJI_MAP[i][0], EMOJI_MAP[i][1]);
        return out;
    }

    public static boolean isToggleSneaking() { return toggleSneaking; }
    public static void setToggleSneaking(boolean active) { toggleSneaking = active; }
    public static void toggleSneak() { toggleSneaking = !toggleSneaking; }
    private static volatile boolean bypassToggleSneak = false;
    public static boolean isBypassToggleSneak() { return bypassToggleSneak; }
    public static void setBypassToggleSneak(boolean bypass) { bypassToggleSneak = bypass; }

    public static void recordAttack(double distance) {
        long now = System.currentTimeMillis();
        if (now - lastAttackRecordMs < 20L) {
            if (distance > 0.0) lastReachBlocks = distance;
            return;
        }
        lastAttackRecordMs = now;
        comboCount = (now - lastHitTimeMs < 4000L) ? comboCount + 1 : 1;
        lastHitTimeMs = now;
        lastReachBlocks = distance;
        if (distance > 0.0) {
            REACH_HISTORY[reachIdx] = (float) Math.min(8.0, distance);
            reachIdx = (reachIdx + 1) % REACH_HISTORY.length;
            if (distance > maxReachBlocks) maxReachBlocks = distance;
            reachSumBlocks += distance;
            reachHitCount++;
        }
        swingsLanded++;
    }
    public static float[] getReachHistory() {
        float[] out = new float[REACH_HISTORY.length];
        for (int i = 0; i < REACH_HISTORY.length; i++) out[i] = REACH_HISTORY[(reachIdx + i) % REACH_HISTORY.length];
        return out;
    }
    public static double getMaxReach() { return maxReachBlocks; }
    public static double getAvgReach() { return reachHitCount <= 0 ? 0.0 : (reachSumBlocks / reachHitCount); }
    public static void recordTickDurationMs(float ms) { lastTickMs = ms; }
    public static float getLastTickMs() { return lastTickMs; }
    public static double getAllocRateMbSec() {
        long now = System.currentTimeMillis();
        if (now - lastAllocSampleMs >= 500L) {
            Runtime rt = Runtime.getRuntime();
            long used = rt.totalMemory() - rt.freeMemory();
            if (lastAllocSampleMs > 0L && used >= lastUsedHeapBytes) {
                double dtSec = Math.max(0.1, (now - lastAllocSampleMs) / 1000.0);
                double mbSec = ((used - lastUsedHeapBytes) / (1024.0 * 1024.0)) / dtSec;
                allocRateMbSec = allocRateMbSec * 0.4 + Math.min(2000.0, mbSec) * 0.6;
            }
            lastUsedHeapBytes = used;
            lastAllocSampleMs = now;
        }
        return allocRateMbSec;
    }
    public static void updateDeathRecap(String armor, String target, int curX, int curY, int curZ, String dim) {
        if (armor != null && !armor.isEmpty()) recapArmor = armor;
        if (target != null && !target.isEmpty() && !"None".equalsIgnoreCase(target)) {
            recapTarget = target;
        } else if (hasStickyTarget()) {
            recapTarget = getStickyTargetName();
        }
        recapReach = lastReachBlocks;
        recapCps = getLeftCps() + getRightCps();
        recapWp = getNearestWaypointText(curX, curY, curZ, dim);
    }
    public static String getDeathRecapSummary() {
        return "Target: " + recapTarget + " | Reach: " + formatFixed2(recapReach) + "b | CPS: " + recapCps + " | " + recapArmor + " | " + recapWp;
    }
    public static long getLastHitAgeMs() {
        return lastHitTimeMs == 0L ? Long.MAX_VALUE : Math.max(0L, System.currentTimeMillis() - lastHitTimeMs);
    }
    public static void tickComboTimeout() { if (comboCount > 0 && System.currentTimeMillis() - lastHitTimeMs > 4000L) comboCount = 0; }
    public static int getComboCount() { return comboCount; } public static double getLastReach() { return lastReachBlocks; }
    public static int getHitAccuracyPct() { return swingsTotal <= 0 ? 100 : Math.min(100, (int) Math.round((swingsLanded * 100.0) / swingsTotal)); }

    public static void recordFrameSample(int currentFps) {
        long now = System.nanoTime();
        if (prevFrameNs > 0L) {
            FRAMETIMES[frameIdx] = Math.min(100.0f, (now - prevFrameNs) / 1_000_000.0f);
            frameIdx = (frameIdx + 1) % FRAMETIMES.length;
            long nowMs = System.currentTimeMillis();
            if (nowMs - lastOnePctSortMs >= 150L) {
                lastOnePctSortMs = nowMs;
                float maxFt = 1.0f;
                for (int i = 0; i < FRAMETIMES.length; i++) if (FRAMETIMES[i] > maxFt) maxFt = FRAMETIMES[i];
                onePctLowFps = Math.max(1, Math.round(1000.0f / maxFt));
            }
        }
        prevFrameNs = now;
        if (currentFps > 0) { if (currentFps < minFps) minFps = currentFps; if (currentFps > maxFps) maxFps = currentFps; }
    }
    public static float[] getFrametimeHistory() { float[] out = new float[FRAMETIMES.length]; for (int i = 0; i < FRAMETIMES.length; i++) out[i] = FRAMETIMES[(frameIdx + i) % FRAMETIMES.length]; return out; }
    public static int getMinFps() { return minFps == 9999 ? 0 : minFps; } public static int getMaxFps() { return maxFps; } public static int getOnePercentLowFps() { return onePctLowFps; }

    public static void sampleTelemetry(int pingMs, long worldTicks, double px, double py, double pz, float yaw, float pitch, float health) {
        long now = System.currentTimeMillis();
        if (now - lastPingSampleMs >= 400L) { lastPingSampleMs = now; PING_HISTORY[pingIdx] = Math.max(0, pingMs); pingIdx = (pingIdx + 1) % PING_HISTORY.length; }
        if (now - lastCpsSampleMs >= 150L) { lastCpsSampleMs = now; CPS_HISTORY[cpsIdx] = getLeftCps() + getRightCps(); cpsIdx = (cpsIdx + 1) % CPS_HISTORY.length; }
        if (lastWorldTickVal >= 0 && now - lastWorldTickSampleMs >= 1000L) {
            long dtMs = Math.max(1L, now - lastWorldTickSampleMs), dTicks = Math.max(0L, worldTicks - lastWorldTickVal);
            if (dTicks > 0) { estimatedTps = estimatedTps * 0.7 + Math.min(20.0, (dTicks * 1000.0) / dtMs) * 0.3; estimatedTickMs = dtMs / (double) Math.max(1L, dTicks); }
            lastWorldTickSampleMs = now; lastWorldTickVal = worldTicks;
        } else if (lastWorldTickVal < 0) { lastWorldTickSampleMs = now; lastWorldTickVal = worldTicks; }
        if (prevPosMs > 0L && now - prevPosMs >= 40L) {
            double dtSec = (now - prevPosMs) / 1000.0, dx = px - prevPosX, dy = py - prevPosY, dz = pz - prevPosZ;
            speedBps = Math.hypot(dx, dz) / dtSec; speed3dBps = Math.sqrt(dx * dx + dy * dy + dz * dz) / dtSec;
            mouseVelX = Math.max(-1.0f, Math.min(1.0f, (yaw - prevYaw) / 25.0f)); mouseVelY = Math.max(-1.0f, Math.min(1.0f, (pitch - prevPitch) / 25.0f));
            prevPosX = px; prevPosY = py; prevPosZ = pz; prevPosMs = now; prevYaw = yaw; prevPitch = pitch;
        } else if (prevPosMs == 0L) { prevPosX = px; prevPosY = py; prevPosZ = pz; prevPosMs = now; prevYaw = yaw; prevPitch = pitch; }
        else { mouseVelX *= 0.85f; mouseVelY *= 0.85f; }
        if (health <= 0.0f && !wasDead) {
            wasDead = true; deathCount++; lastDeathX = (int) Math.floor(px); lastDeathY = (int) Math.floor(py); lastDeathZ = (int) Math.floor(pz); hasDeathLoc = true;
            if (ClientConfig.get().getBool("wp_auto_death", true)) ClientConfig.get().addWaypointAt("Death (" + lastDeathX + "," + lastDeathZ + ")", lastDeathX, lastDeathY, lastDeathZ, playerDim, currentWorldKey);
        } else if (health > 0.0f) wasDead = false;
    }

    public static float[] getPingHistory() { float[] out = new float[PING_HISTORY.length]; for (int i = 0; i < PING_HISTORY.length; i++) out[i] = PING_HISTORY[(pingIdx + i) % PING_HISTORY.length]; return out; }
    public static float[] getCpsHistory() { float[] out = new float[CPS_HISTORY.length]; for (int i = 0; i < CPS_HISTORY.length; i++) out[i] = CPS_HISTORY[(cpsIdx + i) % CPS_HISTORY.length]; return out; }
    public static double getEstimatedTps() { return Math.max(0.0, Math.min(20.0, estimatedTps)); } public static double getEstimatedTickMs() { return Math.min(200.0, estimatedTickMs); }
    public static double getSpeedBps() { return speedBps; } public static double getSpeed3dBps() { return speed3dBps; }
    public static float getMouseVelX() { return mouseVelX; } public static float getMouseVelY() { return mouseVelY; }
    public static int getKills() { return killCount; } public static int getDeaths() { return deathCount; }
    public static void setLastAttackedEntity(int id) { lastAttackedEntityId = id; lastAttackedEntityMs = System.currentTimeMillis(); }
    public static int getLastAttackedEntityId() { return (System.currentTimeMillis() - lastAttackedEntityMs < 10000L) ? lastAttackedEntityId : -1; }
    public static void clearLastAttackedEntity() { lastAttackedEntityId = -1; }
    public static void recordKill() { killCount++; } public static void resetKd() { killCount = 0; deathCount = 0; }
    public static boolean hasDeathLocation() { return hasDeathLoc; }
    public static String getLastDeathCoords(int curX, int curZ) { return !hasDeathLoc ? "No Deaths" : (lastDeathX + "," + lastDeathY + "," + lastDeathZ + " (" + Math.round(Math.hypot(curX - lastDeathX, curZ - lastDeathZ)) + "m)"); }
    public static void setSpawnPoint(int x, int y, int z) { spawnX = x; spawnY = y; spawnZ = z; }
    public static String getSpawnDistance(int cx, int cz) { return "Spawn: " + Math.round(Math.hypot(cx - spawnX, cz - spawnZ)) + "m (" + spawnX + "," + spawnZ + ")"; }

    public static void toggleStopwatch() { if (swRunning) { swAccumMs += System.currentTimeMillis() - swStartMs; swRunning = false; } else { swStartMs = System.currentTimeMillis(); swRunning = true; } }
    public static void resetStopwatch() { swRunning = false; swAccumMs = 0L; }
    public static String getStopwatchText() {
        long ms = swAccumMs + (swRunning ? (System.currentTimeMillis() - swStartMs) : 0L), s = ms / 1000L, m = s / 60L, sec = s % 60L;
        StringBuilder sb = new StringBuilder(8);
        if (m < 10) sb.append('0'); sb.append(m).append(':');
        if (sec < 10) sb.append('0'); sb.append(sec).append('.').append((ms % 1000L) / 100L);
        return sb.toString();
    }
    public static void startCountdown(int seconds) { countdownEndMs = System.currentTimeMillis() + Math.max(1, seconds) * 1000L; }
    public static String getCountdownText() {
        if (countdownEndMs <= 0L) return "Timer: Ready";
        long rem = Math.max(0L, countdownEndMs - System.currentTimeMillis());
        if (rem == 0L) return "Timer: DONE!";
        long s = (rem + 999L) / 1000L, m = s / 60L, sec = s % 60L;
        StringBuilder sb = new StringBuilder(14);
        sb.append("Timer: ");
        if (m < 10) sb.append('0'); sb.append(m).append(':');
        if (sec < 10) sb.append('0'); sb.append(sec);
        return sb.toString();
    }
    public static String formatFixed1(double val) {
        long t = Math.round(val * 10.0);
        boolean neg = t < 0; if (neg) t = -t;
        return (neg ? "-" : "") + (t / 10L) + "." + (t % 10L);
    }
    public static String formatFixed2(double val) {
        long t = Math.round(val * 100.0);
        boolean neg = t < 0; if (neg) t = -t;
        long frac = t % 100L;
        return (neg ? "-" : "") + (t / 100L) + "." + (frac < 10 ? "0" : "") + frac;
    }
    public static void triggerPearlCooldown() { pearlCooldownEndMs = System.currentTimeMillis() + 1000L; }
    public static double getPearlCooldownSec() { return Math.max(0.0, (pearlCooldownEndMs - System.currentTimeMillis()) / 1000.0); }
    public static void triggerShieldCooldown() { shieldCooldownEndMs = System.currentTimeMillis() + 5000L; }
    public static double getShieldCooldownSec() { return Math.max(0.0, (shieldCooldownEndMs - System.currentTimeMillis()) / 1000.0); }
    public static void advanceSplit() { splitIndex = (splitIndex + 1) % SPLIT_NAMES.length; }
    public static void resetSplits() { splitIndex = 0; splitStartMs = System.currentTimeMillis(); }
    public static String getSplitText() { long s = Math.max(0L, (System.currentTimeMillis() - splitStartMs) / 1000L), m = s / 60L, sec = s % 60L; StringBuilder sb = new StringBuilder(18); sb.append(SPLIT_NAMES[splitIndex]).append(' '); if (m < 10) sb.append('0'); sb.append(m).append(':'); if (sec < 10) sb.append('0'); sb.append(sec); return sb.toString(); }

    public static boolean isWaypointInWorld(ClientConfig.Waypoint wp, String worldKey) {
        if (wp == null) return false;
        String wid = (wp.worldId == null || wp.worldId.isEmpty()) ? "global" : wp.worldId;
        if ("global".equalsIgnoreCase(wid) || worldKey == null || worldKey.isEmpty() || "global".equalsIgnoreCase(worldKey)) return true;
        return wid.equalsIgnoreCase(worldKey);
    }

    public static double[] resolveWaypointCoords(ClientConfig.Waypoint wp, String curDim, boolean netherSync) {
        if (wp == null || !wp.enabled || !isWaypointInWorld(wp, currentWorldKey)) return null;
        String wDim = wp.dimension == null ? "minecraft:overworld" : wp.dimension, cDim = curDim == null ? "minecraft:overworld" : curDim;
        if (wDim.equals(cDim)) return new double[]{wp.x, wp.y, wp.z, 0.0};
        if (netherSync) {
            if ("minecraft:overworld".equals(wDim) && "minecraft:the_nether".equals(cDim)) return new double[]{wp.x / 8.0, wp.y, wp.z / 8.0, 1.0};
            if ("minecraft:the_nether".equals(wDim) && "minecraft:overworld".equals(cDim)) return new double[]{wp.x * 8.0, wp.y, wp.z * 8.0, 2.0};
        }
        return null;
    }

    public static String getNearestWaypointText(int cx, int cy, int cz, String curDim) {
        List<ClientConfig.Waypoint> wps = ClientConfig.get().waypoints;
        if (wps.isEmpty()) return "No Waypoints";
        boolean sync = ClientConfig.get().getBool("wp_nether_sync", true);
        ClientConfig.Waypoint best = null; double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < wps.size(); i++) {
            double[] pos = resolveWaypointCoords(wps.get(i), curDim, sync);
            if (pos == null) continue;
            double d = Math.sqrt(Math.pow(pos[0] - cx, 2) + Math.pow(pos[1] - cy, 2) + Math.pow(pos[2] - cz, 2));
            if (d < bestDist) { bestDist = d; best = wps.get(i); }
        }
        return best == null ? "No Active WPs" : (best.name + ": " + Math.round(bestDist) + "m");
    }

    public static synchronized void pushPickup(String txt) { PICKUP_FEED.addFirst(txt); while (PICKUP_FEED.size() > 4) PICKUP_FEED.removeLast(); }
    public static synchronized String[] getRecentPickups() { return PICKUP_FEED.isEmpty() ? new String[]{"No Recent Pickups"} : PICKUP_FEED.toArray(new String[0]); }
    public static synchronized String[] getChatMentions() { return CHAT_MENTIONS.isEmpty() ? new String[]{"No New Mentions"} : CHAT_MENTIONS.toArray(new String[0]); }
    public static String getGcSummary() {
        long count = 0, timeMs = 0;
        try { for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) { long c = gc.getCollectionCount(), t = gc.getCollectionTime(); if (c > 0) count += c; if (t > 0) timeMs += t; } } catch (Throwable ignored) {}
        return "GC: " + count + " (" + timeMs + "ms) | " + formatFixed1(getAllocRateMbSec()) + "MB/s";
    }
    public static int getChromaColor(double speed, double sat, double angleDeg, double xNorm, double yNorm) {
        double rad = Math.toRadians(angleDeg), offset = (xNorm * Math.cos(rad) + yNorm * Math.sin(rad)) * 0.65;
        long period = Math.max(400L, Math.round(3000.0 / Math.max(0.2, speed)));
        return hsbToRgb((float) (((System.currentTimeMillis() % period) / (double) period + offset) % 1.0), (float) Math.max(0.1, Math.min(1.0, sat)), 1.0f);
    }
    public static int brightenArgb(int argb, int delta) {
        return ((argb >>> 24) << 24) | (Math.min(255, Math.max(0, ((argb >>> 16) & 0xFF) + delta)) << 16) | (Math.min(255, Math.max(0, ((argb >>> 8) & 0xFF) + delta)) << 8) | Math.min(255, Math.max(0, (argb & 0xFF) + delta));
    }
    public static int parseHexColor(String hex, int fallback) {
        if (hex == null || hex.isEmpty()) return fallback;
        Integer cached = HEX_COLOR_CACHE.get(hex);
        if (cached != null) return cached.intValue();
        try {
            int val = 0xFF000000 | Integer.parseInt(hex.startsWith("#") ? hex.substring(1) : hex, 16);
            if (HEX_COLOR_CACHE.size() > 256) HEX_COLOR_CACHE.clear();
            HEX_COLOR_CACHE.put(hex, Integer.valueOf(val));
            return val;
        } catch (Exception e) { return fallback; }
    }
    public static boolean isServerSafeRestricted() {
        if (!ClientConfig.get().getBool("server_safe_mode", false)) return false;
        String wk = currentWorldKey == null ? "" : currentWorldKey.toLowerCase();
        return wk.startsWith("srv:");
    }
    public static String deleteLastWord(String s) {
        if (s == null || s.isEmpty()) return "";
        int i = s.length();
        while (i > 0 && Character.isWhitespace(s.charAt(i - 1))) i--;
        while (i > 0 && !Character.isWhitespace(s.charAt(i - 1))) i--;
        return s.substring(0, i);
    }
    public static String toHexColor(int argb) { return String.format("#%06x", Integer.valueOf(argb & 0x00FFFFFF)); }
    public static float[] rgbToHsb(int argb) {
        float r = ((argb >>> 16) & 0xFF) / 255.0F, g = ((argb >>> 8) & 0xFF) / 255.0F, b = (argb & 0xFF) / 255.0F;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        float h = 0.0F, s = max == 0.0F ? 0.0F : (d / max);
        if (d != 0.0F) {
            if (max == r) h = ((g - b) / d + (g < b ? 6.0F : 0.0F)) / 6.0F;
            else if (max == g) h = ((b - r) / d + 2.0F) / 6.0F;
            else h = ((r - g) / d + 4.0F) / 6.0F;
        }
        return new float[]{h, s, max};
    }
    private static final Map<String, String> ANON_NAME_MAP = new LinkedHashMap<String, String>();
    private static int anonNameCounter = 1;

    public static synchronized void resetAnonNames() {
        ANON_NAME_MAP.clear();
        anonNameCounter = 1;
    }

    public static synchronized String resolveDisplayName(String realName, String selfRealName) {
        if (realName == null || realName.isEmpty()) return "";
        ClientConfig cfg = ClientConfig.get();
        boolean isSelf = selfRealName != null && !selfRealName.isEmpty() && realName.equalsIgnoreCase(selfRealName);
        if (isSelf) {
            if (cfg.getBool("nt_self_custom", false)) {
                String fake = cfg.getString("nt_self_fake_name", "").trim();
                String pfx = cfg.getString("nt_self_prefix", "").trim();
                String base = fake.isEmpty() ? realName : fake;
                return pfx.isEmpty() ? base : (pfx + " " + base);
            }
            return realName;
        }
        if (cfg.getBool("nt_nick_others", false)) {
            String key = realName.toLowerCase();
            String num = ANON_NAME_MAP.get(key);
            if (num == null) {
                num = String.valueOf(anonNameCounter++);
                ANON_NAME_MAP.put(key, num);
            }
            String pfx = cfg.getString("nt_others_fake_prefix", "Player").trim();
            if (pfx.isEmpty()) pfx = "Player";
            return pfx + " #" + num;
        }
        return realName;
    }

    public static String rewriteChatText(String text, String selfRealName, String[] onlineNames) {
        if (text == null || text.isEmpty()) return text;
        ClientConfig cfg = ClientConfig.get();
        String out = text;
        if (cfg.getBool("nt_self_custom", false) && selfRealName != null && !selfRealName.isEmpty()) {
            String rep = resolveDisplayName(selfRealName, selfRealName);
            if (!rep.equals(selfRealName)) {
                out = Pattern.compile("(?i)(?<![\\w])" + Pattern.quote(selfRealName) + "(?![\\w])")
                    .matcher(out).replaceAll(Matcher.quoteReplacement(rep));
            }
        }
        if (cfg.getBool("nt_nick_others", false) && onlineNames != null) {
            for (int i = 0; i < onlineNames.length; i++) {
                String on = onlineNames[i];
                if (on == null || on.isEmpty() || (selfRealName != null && on.equalsIgnoreCase(selfRealName))) continue;
                String rep = resolveDisplayName(on, selfRealName);
                if (!rep.equals(on)) {
                    out = Pattern.compile("(?i)(?<![\\w])" + Pattern.quote(on) + "(?![\\w])")
                        .matcher(out).replaceAll(Matcher.quoteReplacement(rep));
                }
            }
        }
        return out;
    }

    public static boolean shouldHideSkin(String name, String selfRealName) {
        if (name == null || name.isEmpty()) return false;
        ClientConfig cfg = ClientConfig.get();
        boolean isSelf = selfRealName != null && !selfRealName.isEmpty() && name.equalsIgnoreCase(selfRealName);
        return isSelf ? cfg.getBool("nt_hide_self_skin", false) : cfg.getBool("nt_hide_others_skin", false);
    }

    public static int hsbToRgb(float hue, float sat, float bri) {
        float h = (hue - (float) Math.floor(hue)) * 6.0f, f = h - (float) Math.floor(h), p = bri * (1.0f - sat), q = bri * (1.0f - sat * f), t = bri * (1.0f - sat * (1.0f - f));
        float r, g, b; int s = (int) h;
        if (s == 0) { r = bri; g = t; b = p; } else if (s == 1) { r = q; g = bri; b = p; } else if (s == 2) { r = p; g = bri; b = t; }
        else if (s == 3) { r = p; g = q; b = bri; } else if (s == 4) { r = t; g = p; b = bri; } else { r = bri; g = p; b = q; }
        return 0xFF000000 | ((Math.round(r * 255) & 0xFF) << 16) | ((Math.round(g * 255) & 0xFF) << 8) | (Math.round(b * 255) & 0xFF);
    }
}