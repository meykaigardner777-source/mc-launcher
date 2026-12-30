package dev.aetheria.client.common;

import com.google.gson.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class ClientConfig {
    private static final ClientConfig INSTANCE = new ClientConfig();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String[] WP_COLORS = {"#22d3ee", "#10b981", "#f59e0b", "#ef4444", "#a855f7", "#ffffff"};
    private static final String[] ACC_TAGS = {"Main", "PvP", "SMP", "Alt", "Test"};

    private Path configPath;
    private long lastPollMs = 0L, lastFileMtimeMs = 0L;
    public String menuKey = "RSHIFT", activeProfile = "Minimal", activeAccountId = "";
    public long updatedAt = 0L;
    public final Map<String, HudModule> hudModules = new LinkedHashMap<String, HudModule>();
    public final Map<String, TitleWidget> titleWidgets = new LinkedHashMap<String, TitleWidget>();
    public final Map<String, TitleWidget> pauseWidgets = new LinkedHashMap<String, TitleWidget>();
    public final Map<String, JsonElement> options = new LinkedHashMap<String, JsonElement>();
    public final Map<String, JsonObject> savedProfiles = new LinkedHashMap<String, JsonObject>();
    public final List<Waypoint> waypoints = new ArrayList<Waypoint>();
    public final List<AccountEntry> accounts = new ArrayList<AccountEntry>();
    public final List<ServerEntry> savedServers = new ArrayList<ServerEntry>();
    public final List<String> recentDirectIps = new ArrayList<String>();
    public final Set<String> lootedStructures = new LinkedHashSet<String>();
    public final Set<String> visitedStructures = new LinkedHashSet<String>();
    public final Map<String, String> worldSeeds = new LinkedHashMap<String, String>();
    public final Map<String, String> worldProfiles = new LinkedHashMap<String, String>();
    public int selectedServerIndex = 0;

    public boolean cachedHudShadow = true, cachedCleanFont = true, cachedPerfThrottle = true, cachedPerfCullPart = true;
    public boolean cachedWpMarkers = true, cachedWpNetherSync = true, cachedWpShowDist = true, cachedWpBeacon = true, cachedWpOffscreen = true, cachedWpProxFade = true, cachedWpDeclutter = true;
    public boolean cachedUiAnims = true, cachedScrollPhysics = true;
    public int cachedGlobalRound = -1;
    public double cachedGlobalOpacity = -1.0, cachedWpScale = 1.0;
    public String cachedWpStyle = "lunar", cachedXhairStyle = "classic";
    public String cachedAnimPreset = "smooth";
    public String cachedToggleAnim = "glide";
    public boolean cachedHudAnims = true;
    public int cachedAccentArgb = 0xFFA1A1AA, cachedAccentFgArgb = 0xFF09090B;

    public void refreshHotCache() {
        cachedHudShadow = getBool("hud_shadow", true);
        cachedCleanFont = getBool("ui_clean_font", true);
        cachedPerfThrottle = getBool("perf_hud_throttle", true);
        cachedPerfCullPart = getBool("perf_cull_particles", true);
        cachedWpMarkers = getBool("wp_world_markers", true);
        cachedWpNetherSync = getBool("wp_nether_sync", true);
        cachedWpShowDist = getBool("wp_show_dist", true);
        cachedWpBeacon = getBool("wp_beam_beacon", true);
        cachedWpOffscreen = getBool("wp_offscreen_arrows", true);
        cachedWpProxFade = getBool("wp_proximity_fade", true);
        cachedWpDeclutter = getBool("wp_declutter", true);
        cachedUiAnims = getBool("ui_animations", true);
        cachedScrollPhysics = getBool("ui_scroll_blur", true);
        cachedGlobalRound = (int) Math.round(getDouble("global_hud_rounding", -1.0));
        cachedGlobalOpacity = getDouble("global_hud_opacity", -1.0);
        cachedWpScale = getDouble("wp_scale", 1.0);
        cachedWpStyle = getString("wp_style", "lunar");
        cachedXhairStyle = getString("pvp_xhair_style", "classic");
        cachedAnimPreset = getString("ui_anim_preset", "smooth");
        if (!"minimal".equalsIgnoreCase(cachedAnimPreset)) cachedAnimPreset = "smooth";
        cachedHudAnims = getBool("ui_hud_anims", true);
        cachedToggleAnim = getString("ui_toggle_anim", "glide");
        String acc = getString("ui_accent", "custom");
        int col = 0xFFFFFFFF;
        if ("custom".equals(acc)) col = ClientState.parseHexColor(getString("ui_accent_custom", "#a1a1aa"), 0xFFA1A1AA);
        else if ("crimson".equals(acc)) col = 0xFFFF3333;
        else if ("cyan".equals(acc)) col = 0xFF22D3EE;
        else if ("emerald".equals(acc)) col = 0xFF10B981;
        else if ("amethyst".equals(acc)) col = 0xFFA855F7;
        else if ("amber".equals(acc)) col = 0xFFF59E0B;
        else if ("lime".equals(acc)) col = 0xFF84CC16;
        else if ("rose".equals(acc)) col = 0xFFF43F5E;
        else if ("cobalt".equals(acc)) col = 0xFF3B82F6;
        else if ("mint".equals(acc)) col = 0xFF2DD4BF;
        else if ("gold".equals(acc)) col = 0xFFFACC15;
        cachedAccentArgb = col;
        int cr = (col >>> 16) & 0xFF, cg = (col >>> 8) & 0xFF, cb = col & 0xFF;
        cachedAccentFgArgb = (cr * 0.299 + cg * 0.587 + cb * 0.114) > 155.0 ? 0xFF09090B : 0xFFFFFFFF;
    }

    public static class ServerEntry {
        public String id, name, address;
        public boolean pinned = false;
    }
    public static class Waypoint {
        public String id, name, dimension = "minecraft:overworld", worldId = "global", group = "Default", color = "#22d3ee", style = "global";
        public int x, y, z, borderRadius = 3;
        public double scale = 1.0;
        public boolean enabled = true, hideCoords = false;
    }
    public static class AccountEntry {
        public String id, name, type = "offline", tag = "Alt", uuid = "", accessToken = "", refreshToken = "", oauthClientId = "", skinUsername = "", skinFileB64 = "";
        public long expiresAt = 0L;
        public boolean pinned = false, skinSlim = false;
    }
    public static class TitleWidget {
        public String id, label, desc = "", bgColor = "#121219", textColor = "#f4f4f5", borderColor = "#27272a", customText = "";
        public boolean enabled = true, showBorder = false, chroma = false, shadow = false;
        public double x, y, scale = 1.0, opacity = 0.88, textOpacity = 1.0;
        public int borderRadius = 5, borderWidth = 1;
    }
    public static class HudModule {
        public String id, label, category = "system", optId, desc = "", anchor = "top-left";
        public String color = "#ffffff", bgColor = "#09090b", borderColor = "#09090b", borderColor2 = "#09090b";
        public String borderStyle = "solid", fontWeight = "normal", prefix = "", suffix = "", bracketStyle = "none", customText = "Aetheria Client";
        public boolean enabled, favorite = false, bg = true, border = false, chroma = false, shadow = true, hideInF1 = true, hideInChat = false, hideInInventory = false, hideInF3 = true;
        public double x, y, scale = 1.0, opacity = 0.85, textOpacity = 1.0, chromaSpeed = 1.0, chromaSat = 0.85, chromaAngle = 45.0;
        public int width = 0, height = 0, borderRadius = 2, borderWidth = 1, paddingX = 6, paddingY = 4, margin = 0, blurRadius = 8, letterSpacing = 0, dropShadowX = 0, dropShadowY = 2;
    }

    public static ClientConfig get() { return INSTANCE; }
    public synchronized void init(Path configDir) { this.configPath = configDir.resolve("aetheria-client.json"); load(); }
    public synchronized void reloadIfChanged() {
        if (configPath == null) return;
        long now = System.currentTimeMillis();
        if (now - lastPollMs < 500L) return;
        lastPollMs = now;
        try { if (Files.exists(configPath) && Files.getLastModifiedTime(configPath).toMillis() > lastFileMtimeMs) load(); } catch (IOException ignored) {}
    }

    private TitleWidget addTitle(String id, String label, String desc, boolean en, double x, double y) {
        TitleWidget tw = new TitleWidget();
        tw.id = id; tw.label = label; tw.desc = desc; tw.enabled = en; tw.x = x; tw.y = y;
        titleWidgets.put(id, tw);
        return tw;
    }

    private TitleWidget addPause(String id, String label, String desc, boolean en, double x, double y) {
        TitleWidget tw = new TitleWidget();
        tw.id = id; tw.label = label; tw.desc = desc; tw.enabled = en; tw.x = x; tw.y = y;
        tw.showBorder = true; tw.borderRadius = 6; tw.opacity = 0.90;
        pauseWidgets.put(id, tw);
        return tw;
    }

    public void resetTitleLayout() {
        titleWidgets.clear();
        addTitle("logo", "Aetheria Banner", "Client title & active profile badge", true, 0.50, 0.17);
        TitleWidget qp = addTitle("quick_play", "Play Button", "Quick launch into worlds menu", true, 0.50, 0.32);
        qp.bgColor = "#ffffff"; qp.textColor = "#09090b"; qp.borderColor = "#ffffff";
        addTitle("singleplayer", "Singleplayer", "Local worlds & saves button", true, 0.50, 0.41);
        addTitle("multiplayer", "Multiplayer", "Server browser & quick-join", true, 0.50, 0.49);
        addTitle("realms", "Realms Button", "Minecraft Realms screen", true, 0.50, 0.57);
        addTitle("options", "Options / Settings", "Game video, audio & keybinds", true, 0.41, 0.66);
        addTitle("client_menu", "Aetheria Menu", "Open Aetheria Client settings", true, 0.59, 0.66);
        addTitle("edit_hud", "Edit HUD", "Drag & resize in-game HUD positions", true, 0.89, 0.92);
        addTitle("quit", "Quit / ESC Button", "Exit Minecraft to desktop", true, 0.50, 0.75);
        addTitle("account", "Account Card", "Active account & quick switcher", true, 0.11, 0.06);
        addTitle("clock", "Real-World Clock", "Live local time & date", false, 0.89, 0.06);
        addTitle("fps_badge", "FPS & RAM Badge", "Live frame rate & heap usage", false, 0.89, 0.14);
        addTitle("profile_pill", "Profile Badge", "Active HUD profile indicator", false, 0.11, 0.14);
        addTitle("version_badge", "Version Badge", "Aetheria & Minecraft version", false, 0.89, 0.94);
        addTitle("last_server", "Server Switcher", "Display saved servers & 1-click join", true, 0.13, 0.87);
        addTitle("session_timer", "Session Uptime", "Client uptime duration", false, 0.89, 0.22);
        addTitle("mod_count", "Active Mods", "Count of enabled HUD modules", false, 0.11, 0.22);
        addTitle("waypoint_count", "Waypoints Count", "Saved waypoints summary", false, 0.11, 0.30);
        addTitle("skin_card", "Player Badge", "Active player name & status", false, 0.89, 0.84);
        addTitle("system_info", "System Specs", "CPU cores & JVM memory", false, 0.14, 0.94);
        TitleWidget note = addTitle("custom_note", "Custom Banner Text", "Editable welcome/MOTD text", false, 0.50, 0.86);
        note.customText = "Welcome to Aetheria Client";
    }

    public void resetTitleWidget(String id) {
        TitleWidget old = titleWidgets.get(id);
        Map<String, TitleWidget> snap = new LinkedHashMap<String, TitleWidget>(titleWidgets);
        resetTitleLayout();
        TitleWidget fresh = titleWidgets.get(id);
        titleWidgets.clear();
        titleWidgets.putAll(snap);
        if (fresh != null) {
            if (old != null) fresh.enabled = old.enabled;
            titleWidgets.put(id, fresh);
        }
        save();
    }

    public void resetPauseLayout() {
        pauseWidgets.clear();
        addPause("header_card", "Pause Header Card", "Title, world/server status, FPS & profile", true, 0.50, 0.14);
        TitleWidget res = addPause("resume", "Back to Game", "Resume gameplay immediately", true, 0.50, 0.27);
        res.bgColor = "#ffffff"; res.textColor = "#09090b"; res.borderColor = "#ffffff";
        addPause("client_menu", "Aetheria Menu", "Open Aetheria Client settings", true, 0.41, 0.36);
        addPause("edit_hud", "Edit HUD", "Drag & resize in-game HUD modules", true, 0.59, 0.36);
        addPause("worldmap", "Worldmap", "Open full-screen interactive Worldmap", true, 0.41, 0.44);
        addPause("waypoints", "Waypoints", "Manage saved world waypoints", true, 0.59, 0.44);
        addPause("mc_options", "MC Options...", "Vanilla/Aetheria game options menu", true, 0.41, 0.52);
        addPause("video_settings", "Video Settings", "Graphics, render distance & shaders", true, 0.59, 0.52);
        addPause("controls", "Controls / Keybinds", "Mouse, keyboard & movement binds", true, 0.41, 0.60);
        addPause("sound_settings", "Music & Sounds", "Audio sliders & sound devices", true, 0.59, 0.60);
        addPause("quick_toggles", "Quick Toggles Strip", "Fullbright, Sprint, Minimap & Profile", true, 0.50, 0.70);
        TitleWidget disc = addPause("disconnect", "Save & Quit / Disconnect", "Leave current world or server", true, 0.50, 0.80);
        disc.bgColor = "#36171c"; disc.textColor = "#fca5a5"; disc.borderColor = "#7f1d1d";

        addPause("resource_packs", "Resource Packs", "Manage texture & resource packs", false, 0.18, 0.36);
        addPause("language", "Language", "Select Minecraft display language", false, 0.18, 0.44);
        addPause("skin_cust", "Skin Customization", "Toggle cape & skin overlay layers", false, 0.18, 0.52);
        addPause("advancements", "Advancements", "View world advancements progress", false, 0.82, 0.36);
        addPause("stats", "Statistics", "View player gameplay statistics", false, 0.82, 0.44);
        addPause("open_lan", "Open to LAN", "Host local LAN world (Singleplayer)", false, 0.82, 0.52);
        addPause("server_switcher", "Switch Server", "Open Aetheria Server Browser", false, 0.82, 0.60);
        addPause("pause_clock", "Real-World Clock", "Live local time & date", false, 0.13, 0.08);
        addPause("pause_player", "Player & Account Card", "Current username & account type", false, 0.87, 0.08);
        TitleWidget note = addPause("pause_note", "Custom Pause Note", "Editable custom banner text", false, 0.50, 0.90);
        note.customText = "Aetheria Client";
    }

    public void resetPauseWidget(String id) {
        TitleWidget old = pauseWidgets.get(id);
        Map<String, TitleWidget> snap = new LinkedHashMap<String, TitleWidget>(pauseWidgets);
        resetPauseLayout();
        TitleWidget fresh = pauseWidgets.get(id);
        pauseWidgets.clear();
        pauseWidgets.putAll(snap);
        if (fresh != null) {
            if (old != null) fresh.enabled = old.enabled;
            pauseWidgets.put(id, fresh);
        }
        save();
    }

    private void ensureDefaultServers() {
        if (!savedServers.isEmpty()) return;
        addServerSilent("Hypixel", "mc.hypixel.net", true);
        addServerSilent("CubeCraft", "play.cubecraft.net", false);
        addServerSilent("Minemen Club", "minemen.club", false);
    }

    private void addServerSilent(String name, String address, boolean pinned) {
        ServerEntry s = new ServerEntry();
        s.id = "srv_" + System.currentTimeMillis() + "_" + savedServers.size();
        s.name = (name == null || name.trim().isEmpty()) ? address : name.trim();
        s.address = address.trim();
        s.pinned = pinned;
        savedServers.add(s);
    }

    public synchronized void recordDirectIp(String ip) {
        if (ip == null || ip.trim().isEmpty()) return;
        String clean = ip.trim();
        recentDirectIps.removeIf(s -> clean.equalsIgnoreCase(s));
        recentDirectIps.add(0, clean);
        while (recentDirectIps.size() > 5) recentDirectIps.remove(recentDirectIps.size() - 1);
        setOption("last_direct_ip", clean);
    }

    public synchronized void addServer(String name, String address) {
        if (address == null || address.trim().isEmpty()) return;
        String cleanAddr = address.trim();
        String cleanName = (name == null || name.trim().isEmpty()) ? cleanAddr : name.trim();
        for (int i = 0; i < savedServers.size(); i++) {
            if (cleanAddr.equalsIgnoreCase(savedServers.get(i).address)) {
                savedServers.get(i).name = cleanName;
                selectedServerIndex = i;
                save();
                return;
            }
        }
        addServerSilent(cleanName, cleanAddr, false);
        selectedServerIndex = savedServers.size() - 1;
        save();
    }

    public synchronized void editServer(String id, String name, String address) {
        if (id == null || address == null || address.trim().isEmpty()) return;
        String cleanAddr = address.trim();
        String cleanName = (name == null || name.trim().isEmpty()) ? cleanAddr : name.trim();
        for (int i = 0; i < savedServers.size(); i++) {
            ServerEntry s = savedServers.get(i);
            if (id.equals(s.id)) {
                s.name = cleanName;
                s.address = cleanAddr;
                save();
                return;
            }
        }
    }

    public synchronized void removeServer(String id) {
        for (int i = savedServers.size() - 1; i >= 0; i--) {
            if (id.equals(savedServers.get(i).id)) savedServers.remove(i);
        }
        if (selectedServerIndex >= savedServers.size()) selectedServerIndex = Math.max(0, savedServers.size() - 1);
        save();
    }

    public synchronized ServerEntry getSelectedServer() {
        if (savedServers.isEmpty()) return null;
        if (selectedServerIndex < 0 || selectedServerIndex >= savedServers.size()) selectedServerIndex = 0;
        return savedServers.get(selectedServerIndex);
    }

    public synchronized void cycleSelectedServer(int delta) {
        if (savedServers.isEmpty()) return;
        selectedServerIndex = (selectedServerIndex + delta % savedServers.size() + savedServers.size()) % savedServers.size();
        save();
    }

    private void initDefaults() {
        if (titleWidgets.isEmpty()) resetTitleLayout();
        if (pauseWidgets.isEmpty()) resetPauseLayout();
        if (savedServers.isEmpty()) ensureDefaultServers();
        hudModules.clear();
        add("fps", "FPS Counter", "system", "hud_fps", true, 0.025, 0.955, "top-left", "Current, Min & 1% Low FPS");
        add("ping", "Ping / Latency", "system", "pvp_ping_hud", true, 0.100, 0.955, "top-left", "Live ms latency");
        add("coords", "Coordinates XYZ", "world", "hud_coords", true, 0.000, 0.000, "top-left", "Overworld + Nether 8:1 coords");
        add("compass", "Compass", "world", "hud_compass", false, 0.340, 0.020, "top-center", "Facing direction & degrees");
        add("session", "Session Timer", "system", "hud_session", false, 0.835, 0.080, "top-right", "Current play session duration");
        add("potions", "Potion Effects", "pvp", "pvp_potion_hud", true, 1.000, 0.000, "top-right", "Active effects (auto-hides when empty)");
        add("keystrokes", "Keystrokes", "pvp", "pvp_keystrokes", false, 0.015, 0.345, "top-left", "WASD, Space & Mouse buttons");
        add("cps", "CPS Counter", "pvp", "pvp_cps", false, 0.015, 0.285, "top-left", "LMB & RMB clicks per second");
        add("togglesprint", "ToggleSprint", "pvp", "pvp_togglesprint", false, 0.015, 0.545, "top-left", "Sprint & sneak state badge");
        add("armor", "Armor Status", "pvp", "pvp_armor_hud", true, 0.733, 1.000, "bottom-right", "Equipped armor durability");
        add("durability", "Held Durability", "pvp", "hud_durability", false, 0.825, 0.650, "bottom-right", "Main-hand & off-hand durability");
        add("hotbar", "Hotbar HUD", "visuals", "hud_hotbar", true, 0.500, 1.000, "bottom-center", "Reposition & resize your hotbar + bars");
        add("scoreboard", "Scoreboard", "server", "hud_scoreboard", true, 1.000, 0.500, "mid-right", "Movable & scalable custom Scoreboard");
        add("frametime_graph", "Frametime Graph", "system", "hud_ft_graph", false, 0.015, 0.185, "top-left", "Rolling frame ms spike chart");
        add("ram_usage", "RAM / Memory", "system", "hud_ram", false, 0.015, 0.255, "top-left", "JVM heap MB used & % bar");
        add("cpu_load", "CPU / Threads", "system", "hud_cpu", false, 0.015, 0.315, "top-left", "Cores & active threads");
        add("ping_graph", "Ping Graph", "system", "hud_ping_graph", false, 0.015, 0.365, "top-left", "Rolling latency graph");
        add("server_tps", "Server TPS", "system", "hud_tps", false, 0.015, 0.435, "top-left", "Estimated server TPS & tick ms");
        add("packet_counter", "Packet Counter", "system", "hud_packets", false, 0.015, 0.485, "top-left", "World tick rate");
        add("total_playtime", "Total Playtime", "system", "hud_total_time", false, 0.985, 0.075, "top-right", "Session duration");
        add("clock", "Real-World Clock", "system", "hud_clock", false, 0.855, 0.025, "top-right", "12h/24h local time");
        add("stopwatch", "Stopwatch Timer", "system", "hud_stopwatch", false, 0.985, 0.175, "top-right", "Start/Pause/Reset stopwatch");
        add("countdown", "Countdown Timer", "system", "hud_countdown", false, 0.985, 0.225, "top-right", "Event/pearl alert timer");
        add("gc_monitor", "Java / GC Monitor", "system", "hud_gc", false, 0.985, 0.275, "top-right", "Garbage collection pauses");
        add("chunk_updates", "Chunk Pos", "system", "hud_chunks_upd", false, 0.985, 0.325, "top-right", "Current chunk region");
        add("entity_counter", "Entity Counter", "system", "hud_entities", false, 0.985, 0.375, "top-right", "Rendered entity count");
        add("cps_graph", "CPS Graph", "pvp", "pvp_cps_graph", false, 0.140, 0.975, "bottom-left", "Live click-speed waveform");
        add("mouse_visualizer", "Mouse Visualizer", "pvp", "pvp_mouse_viz", false, 0.140, 0.870, "bottom-left", "Live cursor velocity pad");
        add("combo", "Combo Counter", "pvp", "pvp_combo_hud", false, 0.435, 0.600, "center", "Consecutive melee hits");
        add("reach", "Reach Display", "pvp", "pvp_reach_hud", false, 0.435, 0.660, "center", "Last melee hit distance & spacing graph");
        add("hit_accuracy", "Hit Accuracy %", "pvp", "pvp_accuracy", false, 0.500, 0.720, "center", "Swings landed ratio");
        add("sprint_reset", "Sprint Reset", "pvp", "pvp_sprint_reset", false, 0.500, 0.815, "bottom-center", "Sprint-reset status");
        add("target_hud", "Target HUD", "pvp", "pvp_target_hud", false, 0.580, 0.560, "top-left", "Target HP bar & distance");
        add("potion_count", "Potion Counter", "pvp", "pvp_pot_count", false, 0.160, 0.540, "top-left", "Potions in inventory");
        add("heal_count", "GApple Counter", "pvp", "pvp_heal_count", false, 0.160, 0.590, "top-left", "Golden apples in inventory");
        add("arrow_count", "Arrow Counter", "pvp", "pvp_arrow_count", false, 0.160, 0.640, "top-left", "Arrows in inventory");
        add("totem_count", "Totem Counter", "pvp", "pvp_totem_count", false, 0.160, 0.690, "top-left", "Totems in inventory");
        add("pvp_supplies", "PvP Supplies", "pvp", "hud_pvp_supplies", false, 0.015, 0.620, "top-left", "Hotbar-style grid of Totems, GApples, Pearls, Arrows & XP");
        add("kill_counter", "K/D Counter", "pvp", "pvp_kills_hud", false, 0.160, 0.740, "top-left", "Session kills & deaths");
        add("pearl_cd", "Pearl Cooldown", "pvp", "pvp_pearl_cd", false, 0.500, 0.855, "bottom-center", "Pearl cooldown (auto-hides)");
        add("shield_cd", "Shield Cooldown", "pvp", "pvp_shield_cd", false, 0.500, 0.895, "bottom-center", "5s shield cooldown (auto-hides)");
        add("attack_charge", "Attack / Bow Bar", "pvp", "pvp_atk_bar", false, 0.500, 0.545, "center", "1.9+ attack recharge bar");
        add("speedometer", "Speedometer", "pvp", "pvp_speed", false, 0.015, 0.720, "bottom-left", "Blocks/sec, km/h or mph");
        add("chunk_coords", "Chunk Coords", "world", "hud_chunk_xyz", false, 0.015, 0.180, "top-left", "Chunk X/Y/Z");
        add("biome", "Biome Display", "world", "hud_biome", false, 0.015, 0.175, "top-left", "Current world biome");
        add("light_level", "Light Level", "world", "hud_light", false, 0.180, 0.075, "top-left", "Block & sky light level");
        add("slime_chunk", "Slime Chunk", "world", "hud_slime", false, 0.180, 0.125, "top-left", "Slime chunk detector");
        add("day_count", "Day & Time", "world", "hud_day_count", false, 0.875, 0.190, "top-right", "World day count & time");
        add("moon_phase", "Moon Phase", "world", "hud_moon", false, 0.985, 0.475, "top-right", "Current moon phase");
        add("weather", "Weather", "world", "hud_weather", false, 0.985, 0.525, "top-right", "Clear / Rain / Thunder");
        add("minimap", "Terrain Minimap", "world", "hud_minimap", false, 0.985, 0.620, "mid-right", "High-quality terrain, waypoints & structures minimap");
        add("waypoints", "Waypoints", "world", "hud_waypoints", false, 0.720, 0.025, "top-left", "Per-world Pill/Dot/Block/Beacon waypoints");
        add("spawn_dist", "Spawn Distance", "world", "hud_spawn_dist", false, 0.720, 0.075, "top-left", "Distance to spawn");
        add("death_loc", "Death Tracker", "world", "hud_death_loc", false, 0.720, 0.125, "top-left", "Last death coordinates");
        add("y_alert", "Y-Level Alert", "world", "hud_y_alert", false, 0.180, 0.175, "top-left", "Diamond / Debris Y alert");
        add("saturation", "Saturation Bar", "world", "hud_saturation", true, 0.500, 0.730, "bottom-center", "Hunger & saturation overlay");
        add("oxygen", "Oxygen Timer", "world", "hud_oxygen", false, 0.500, 0.690, "bottom-center", "Air remaining underwater");
        add("elytra_guide", "Elytra Pitch", "world", "hud_elytra", false, 0.500, 0.415, "center", "Optimal glide pitch readout");
        add("villager_timer", "Villager Restock", "world", "hud_villager", false, 0.720, 0.225, "top-left", "Day-cycle restock window");
        add("waila_block", "Looking-At Block", "world", "hud_waila_blk", false, 0.500, 0.075, "top-center", "Targeted block name");
        add("waila_entity", "Looking-At Entity", "world", "hud_waila_ent", false, 0.500, 0.125, "top-center", "Targeted entity name");
        add("inv_space", "Inventory Space", "world", "hud_inv_space", false, 0.985, 0.855, "bottom-right", "Used vs free slots");
        add("mini_inventory", "Mini Inventory", "world", "hud_mini_inv", false, 0.985, 0.805, "bottom-right", "Compact backpack summary");
        add("server_ip", "Server IP", "server", "hud_srv_ip", false, 0.840, 0.135, "top-right", "Connected server IP");
        add("player_count", "Online Players", "server", "hud_players", false, 0.985, 0.625, "top-right", "Connected player count");
        add("bw_resources", "BW Resources", "server", "hud_bw_res", false, 0.160, 0.820, "top-left", "Iron, Gold, Diamond & Emerald count");
        add("uhc_border", "0,0 Distance", "server", "hud_uhc_border", false, 0.380, 0.310, "top-left", "Distance from 0,0");
        add("paperdoll", "Paperdoll Player", "visuals", "hud_paperdoll", false, 0.985, 0.720, "mid-right", "Live 3D player skin preview");
        add("zoom_indicator", "Zoom Indicator", "visuals", "hud_zoom_ind", false, 0.500, 0.360, "center", "Live zoom magnification");
        add("gamma_level", "Gamma / Bright", "visuals", "hud_gamma", false, 0.560, 0.025, "top-left", "Current brightness %");
        add("fov_indicator", "FOV Indicator", "visuals", "hud_fov", false, 0.560, 0.070, "top-left", "Current FOV readout");
        add("watermark", "Watermark Text", "visuals", "hud_watermark", false, 0.015, 0.005, "top-left", "Custom client text");
        add("low_hp_vignette", "Low-HP Pulse", "visuals", "hud_low_hp", false, 0.500, 0.500, "center", "Red screen edge pulse at low HP");
        add("music_player", "Music & Visualizer", "visuals", "hud_music_player", true, 0.015, 0.115, "top-left", "Now playing, audio spectrum visualizer & progress");
        add("music_lyrics", "Show Lyrics", "visuals", "hud_music_lyrics", true, 0.500, 0.830, "bottom-center", "Animated synced song lyrics (Karaoke, Glide, Pop)");
        add("speedrun_splits", "Speedrun Splits", "world", "hud_splits", false, 0.985, 0.300, "top-right", "Phase timer & speedrun split tracker");
        add("pickup_feed", "Pickup Feed", "world", "hud_pickups", false, 0.985, 0.720, "bottom-right", "Recent picked-up items feed");
        add("chat_mentions", "Chat Mentions", "server", "hud_mentions", false, 0.015, 0.340, "mid-left", "Recent messages mentioning your name");
        add("chat_box", "Chat Box", "server", "hud_chat_box", true, 0.003, 0.780, "bottom-left", "Movable & scalable in-game chat box");

        for (HudModule m : hudModules.values()) {
            m.borderRadius = 2;
            m.border = false;
            m.borderColor = "#09090b";
            m.borderColor2 = "#09090b";
        }
        applyMinimalDefaults();
        for (HudModule m : hudModules.values()) if (m.optId != null) setDefaultOpt(m.optId, Boolean.valueOf(m.enabled));

        setDefaultOpt("global_hud_rounding", Integer.valueOf(-1)); setDefaultOpt("global_hud_opacity", Double.valueOf(-1.0));
        setDefaultOpt("ui_menu_layout", "aetheria"); setDefaultOpt("ui_clean_font", Boolean.TRUE);
        setDefaultOpt("ui_theme", "obsidian"); setDefaultOpt("ui_menu_scale", Double.valueOf(1.0));
        setDefaultOpt("ui_menu_blur", Boolean.TRUE);
        setDefaultOpt("server_safe_mode", Boolean.FALSE);
        setDefaultOpt("amb_enabled", Boolean.TRUE);
        setDefaultOpt("amb_intensity", Double.valueOf(1.0));
        setDefaultOpt("amb_leaves", Boolean.TRUE); setDefaultOpt("amb_leaf_density", Double.valueOf(1.2));
        setDefaultOpt("amb_twigs", Boolean.TRUE); setDefaultOpt("amb_lily_drift", Boolean.TRUE);
        setDefaultOpt("amb_rain_dir", Boolean.TRUE); setDefaultOpt("amb_rain_splashes", Boolean.TRUE);
        setDefaultOpt("amb_wind_strength", Double.valueOf(1.0)); setDefaultOpt("amb_wind_ribbons", Boolean.TRUE);
        setDefaultOpt("amb_ground_mist", Boolean.TRUE); setDefaultOpt("amb_god_rays", Boolean.TRUE);
        setDefaultOpt("amb_boat_waves", Boolean.TRUE); setDefaultOpt("amb_fireflies", Boolean.TRUE);
        setDefaultOpt("amb_birds", Boolean.TRUE); setDefaultOpt("amb_mob_gaze", Boolean.TRUE); setDefaultOpt("amb_fish_bubbles", Boolean.TRUE); setDefaultOpt("amb_cave_bats", Boolean.TRUE);
        setDefaultOpt("amb_leaf_size", Double.valueOf(1.0)); setDefaultOpt("amb_leaf_flutter", Double.valueOf(1.0));
        setDefaultOpt("amb_leaf_ground_time", Double.valueOf(1.0)); setDefaultOpt("amb_wind_ribbon_density", Double.valueOf(1.0));
        setDefaultOpt("amb_dust_motes", Boolean.TRUE); setDefaultOpt("amb_rain_density", Double.valueOf(1.0));
        setDefaultOpt("amb_rain_slant", Double.valueOf(1.0)); setDefaultOpt("amb_splash_density", Double.valueOf(1.0));
        setDefaultOpt("amb_boat_wake_size", Double.valueOf(1.0)); setDefaultOpt("amb_water_ripples", Boolean.TRUE);
        setDefaultOpt("amb_waterfalls", Boolean.TRUE); setDefaultOpt("amb_lava_bubbles", Boolean.TRUE); setDefaultOpt("amb_shoreline_waves", Boolean.TRUE);
        setDefaultOpt("amb_footprints", Boolean.TRUE); setDefaultOpt("amb_step_puffs", Boolean.TRUE);
        setDefaultOpt("amb_cold_breath", Boolean.TRUE); setDefaultOpt("amb_eating_fx", Boolean.TRUE); setDefaultOpt("amb_hand_physics", Boolean.TRUE);
        setDefaultOpt("amb_firefly_density", Double.valueOf(1.0)); setDefaultOpt("amb_firefly_glow", Double.valueOf(1.0));
        setDefaultOpt("amb_bird_count", Integer.valueOf(14)); setDefaultOpt("amb_nether_embers", Boolean.TRUE);
        setDefaultOpt("amb_biome_spores", Boolean.TRUE); setDefaultOpt("amb_sculk_waves", Boolean.TRUE);
        setDefaultOpt("amb_dripstone", Boolean.TRUE); setDefaultOpt("amb_cave_motes", Boolean.TRUE);
        setDefaultOpt("ui_custom_title", Boolean.TRUE); setDefaultOpt("ui_custom_pause", Boolean.TRUE);
        setDefaultOpt("ui_custom_servers", Boolean.TRUE); setDefaultOpt("ui_custom_loading", Boolean.TRUE);
        setDefaultOpt("ui_custom_options", Boolean.TRUE); setDefaultOpt("ui_custom_video", Boolean.TRUE);
        setDefaultOpt("ui_custom_sound", Boolean.TRUE); setDefaultOpt("ui_custom_controls", Boolean.TRUE);
        setDefaultOpt("ui_custom_skin", Boolean.TRUE); setDefaultOpt("ui_video_prefer_sodium", Boolean.FALSE);
        setDefaultOpt("ui_pause_scale", Double.valueOf(1.0)); setDefaultOpt("ui_pause_bg_dim", Double.valueOf(0.55));
        setDefaultOpt("ui_inventory_scale", Double.valueOf(1.0));
        setDefaultOpt("title_bg_style", "mc_panorama"); setDefaultOpt("title_panorama_preset", "vanilla");
        setDefaultOpt("title_bg_speed", Double.valueOf(1.0)); setDefaultOpt("title_bg_blur", Double.valueOf(0.0));
        setDefaultOpt("title_bg_dim", Double.valueOf(0.18)); setDefaultOpt("title_bg_parallax", Boolean.TRUE);
        setDefaultOpt("title_bg_fov", Double.valueOf(82.0)); setDefaultOpt("title_bg_pitch", Double.valueOf(-4.0));
        setDefaultOpt("bg_ow_time", "day"); setDefaultOpt("bg_ow_clouds", Double.valueOf(0.75)); setDefaultOpt("bg_ow_fog", Double.valueOf(0.35));
        setDefaultOpt("bg_nether_biome", "crimson"); setDefaultOpt("bg_nether_lava", Double.valueOf(0.85)); setDefaultOpt("bg_nether_fog", Double.valueOf(0.55));
        setDefaultOpt("bg_end_theme", "classic"); setDefaultOpt("bg_end_crystals", Double.valueOf(0.85)); setDefaultOpt("bg_end_nebula", Double.valueOf(0.75));
        setDefaultOpt("last_direct_ip", "");
        setDefaultOpt("ui_switch_style", "pill"); setDefaultOpt("ui_card_width", Integer.valueOf(138));
        setDefaultOpt("ui_menu_rounding", Integer.valueOf(6)); setDefaultOpt("ui_menu_opacity", Double.valueOf(0.94));
        setDefaultOpt("ui_accent", "custom"); setDefaultOpt("ui_accent_custom", "#a1a1aa");
        setDefaultOpt("ui_scroll_blur", Boolean.TRUE);
        setDefaultOpt("ui_menu_bg_tint", "#101626"); setDefaultOpt("ui_menu_tint_strength", Double.valueOf(0.0));
        setDefaultOpt("ui_menu_backdrop_dim", Double.valueOf(0.42));
        setDefaultOpt("potions_style", "vanilla_timer");
        setDefaultOpt("armor_style", "hotbar_slots"); setDefaultOpt("armor_show_empty", Boolean.FALSE); setDefaultOpt("armor_show_held", Boolean.FALSE); setDefaultOpt("armor_hide_full", Boolean.FALSE);
        setDefaultOpt("ui_animations", Boolean.TRUE); setDefaultOpt("ui_anim_preset", "smooth"); setDefaultOpt("ui_toggle_anim", "glide"); setDefaultOpt("ui_anim_speed", Double.valueOf(1.0));
        setDefaultOpt("ui_click_sound", Boolean.TRUE); setDefaultOpt("ui_tooltips", Boolean.TRUE);
        setDefaultOpt("perf_unfocused_fps", Boolean.TRUE); setDefaultOpt("perf_mute_unfocused", Boolean.FALSE); setDefaultOpt("perf_hud_throttle", Boolean.TRUE); setDefaultOpt("perf_cull_particles", Boolean.TRUE);
        setDefaultOpt("hud_snap_grid", Boolean.TRUE); setDefaultOpt("hud_align_guides", Boolean.TRUE); setDefaultOpt("hud_shadow", Boolean.TRUE);
        setDefaultOpt("sb_hide_vanilla", Boolean.TRUE); setDefaultOpt("sb_hide_numbers", Boolean.FALSE);
        setDefaultOpt("pvp_low_fire", Boolean.TRUE); setDefaultOpt("pvp_low_fire_offset", Double.valueOf(-0.32)); setDefaultOpt("pvp_low_fire_override_rp", Boolean.TRUE);
        setDefaultOpt("pvp_low_shield", Boolean.FALSE); setDefaultOpt("pvp_low_shield_blocking", Boolean.FALSE); setDefaultOpt("pvp_low_shield_override_rp", Boolean.TRUE);
        setDefaultOpt("pvp_low_shield_scale", Double.valueOf(0.85)); setDefaultOpt("pvp_low_shield_y", Double.valueOf(-0.22)); setDefaultOpt("pvp_low_shield_x", Double.valueOf(0.0));
        setDefaultOpt("vm_enabled", Boolean.FALSE); setDefaultOpt("vm_main_x", Double.valueOf(0.0)); setDefaultOpt("vm_main_y", Double.valueOf(0.0)); setDefaultOpt("vm_main_z", Double.valueOf(0.0)); setDefaultOpt("vm_main_scale", Double.valueOf(1.0));
        setDefaultOpt("vm_off_x", Double.valueOf(0.0)); setDefaultOpt("vm_off_y", Double.valueOf(0.0)); setDefaultOpt("vm_off_z", Double.valueOf(0.0)); setDefaultOpt("vm_off_scale", Double.valueOf(1.0));
        setDefaultOpt("pvp_small_totem", Boolean.FALSE); setDefaultOpt("pvp_small_totem_scale", Double.valueOf(0.60)); setDefaultOpt("pvp_small_totem_y", Double.valueOf(-0.12));
        setDefaultOpt("vis_min_bobbing", Boolean.FALSE); setDefaultOpt("vis_bob_camera", Double.valueOf(0.0)); setDefaultOpt("vis_bob_hand", Double.valueOf(0.50)); setDefaultOpt("vis_bob_no_tilt", Boolean.TRUE);
        setDefaultOpt("pvp_hit_color", Boolean.FALSE); setDefaultOpt("pvp_hit_color_hex", "#22d3ee"); setDefaultOpt("pvp_hit_color_alpha", Double.valueOf(0.55)); setDefaultOpt("pvp_hit_color_chroma", Boolean.FALSE);
        setDefaultOpt("hb_enabled", Boolean.FALSE); setDefaultOpt("hb_only_f3b", Boolean.FALSE); setDefaultOpt("hb_players", Boolean.TRUE); setDefaultOpt("hb_mobs", Boolean.TRUE);
        setDefaultOpt("hb_items", Boolean.FALSE); setDefaultOpt("hb_projectiles", Boolean.TRUE); setDefaultOpt("hb_hide_self", Boolean.TRUE); setDefaultOpt("hb_color", "#22d3ee");
        setDefaultOpt("hb_fill_alpha", Double.valueOf(0.12)); setDefaultOpt("hb_line_width", Double.valueOf(2.0)); setDefaultOpt("hb_chroma", Boolean.FALSE); setDefaultOpt("hb_eye_line", Boolean.TRUE); setDefaultOpt("hb_look_vec", Boolean.TRUE);
        setDefaultOpt("bb_enabled", Boolean.FALSE); setDefaultOpt("bb_style", "shrink"); setDefaultOpt("bb_hide_vanilla", Boolean.FALSE); setDefaultOpt("bb_progress_color", Boolean.TRUE);
        setDefaultOpt("bb_color", "#22d3ee"); setDefaultOpt("bb_fill_alpha", Double.valueOf(0.30)); setDefaultOpt("bb_line_width", Double.valueOf(2.5));
        setDefaultOpt("pvp_no_hurtcam", Boolean.FALSE); setDefaultOpt("pvp_hurtcam_factor", Double.valueOf(1.0));
        setDefaultOpt("cam_fov_dynamic", Boolean.TRUE); setDefaultOpt("cam_fov_factor", Double.valueOf(1.0)); setDefaultOpt("cam_fov_sprint", Boolean.TRUE); setDefaultOpt("cam_fov_bow", Boolean.TRUE);
        setDefaultOpt("pvp_xhair_style", "classic"); setDefaultOpt("pvp_xhair_size", Integer.valueOf(6)); setDefaultOpt("pvp_xhair_gap", Integer.valueOf(2)); setDefaultOpt("pvp_xhair_thick", Integer.valueOf(1));
        setDefaultOpt("pvp_xhair_color", "#ffffff"); setDefaultOpt("pvp_xhair_target", Boolean.TRUE); setDefaultOpt("pvp_xhair_target_auto_reach", Boolean.TRUE); setDefaultOpt("pvp_xhair_target_players_only", Boolean.TRUE); setDefaultOpt("pvp_xhair_target_range", Integer.valueOf(12));
        setDefaultOpt("pvp_xhair_target_style", "same"); setDefaultOpt("pvp_xhair_target_color", "#ef4444"); setDefaultOpt("pvp_xhair_pixel_scale", Integer.valueOf(1));
        setDefaultOpt("pvp_xhair_atk_ind", "bar"); setDefaultOpt("pvp_xhair_atk_always", Boolean.FALSE); setDefaultOpt("pvp_xhair_atk_color", "#ffffff");
        setDefaultOpt("potions_hide_vanilla", Boolean.TRUE); setDefaultOpt("armor_horizontal", Boolean.FALSE); setDefaultOpt("armor_show_text", Boolean.TRUE);
        setDefaultOpt("saturation_glint", Boolean.TRUE); setDefaultOpt("saturation_style", "appleskin"); setDefaultOpt("potions_timers", Boolean.TRUE);
        setDefaultOpt("potions_numerals", Boolean.TRUE); setDefaultOpt("potions_show_icon", Boolean.TRUE); setDefaultOpt("potions_blink", Boolean.TRUE); setDefaultOpt("potions_auto_hide", Boolean.TRUE);
        setDefaultOpt("armor_text_mode", Boolean.FALSE); setDefaultOpt("pearl_auto_hide", Boolean.TRUE); setDefaultOpt("shield_auto_hide", Boolean.TRUE);
        setDefaultOpt("wp_style", "lunar"); setDefaultOpt("wp_auto_death", Boolean.TRUE); setDefaultOpt("wp_world_markers", Boolean.TRUE); setDefaultOpt("wp_beam_beacon", Boolean.TRUE);
        setDefaultOpt("wp_show_dist", Boolean.TRUE); setDefaultOpt("wp_nether_sync", Boolean.TRUE); setDefaultOpt("wp_offscreen_arrows", Boolean.TRUE);
        setDefaultOpt("wp_scale", Double.valueOf(1.0)); setDefaultOpt("wp_hide_coords", Boolean.FALSE);
        setDefaultOpt("ping_above_hotbar", Boolean.FALSE); setDefaultOpt("ping_number_only", Boolean.FALSE);
        setDefaultOpt("minimap_size", Integer.valueOf(96)); setDefaultOpt("minimap_zoom", Double.valueOf(1.0));
        setDefaultOpt("minimap_shape", "circle"); setDefaultOpt("minimap_structures", Boolean.TRUE);
        setDefaultOpt("minimap_seed", ""); setDefaultOpt("minimap_hide_looted", Boolean.FALSE);
        setDefaultOpt("worldmap_chunk_grid", Boolean.FALSE); setDefaultOpt("minimap_coords", Boolean.TRUE);
        setDefaultOpt("tab_numeric_ping", Boolean.TRUE); setDefaultOpt("tab_ping_suffix", Boolean.TRUE);
        setDefaultOpt("target_sticky", Boolean.TRUE); setDefaultOpt("armor_low_alert", Boolean.TRUE);
        setDefaultOpt("bo_enabled", Boolean.FALSE); setDefaultOpt("bo_hide_vanilla", Boolean.TRUE); setDefaultOpt("bo_chroma", Boolean.FALSE);
        setDefaultOpt("bo_color", "#22d3ee"); setDefaultOpt("bo_fill_alpha", Double.valueOf(0.12)); setDefaultOpt("bo_line_width", Double.valueOf(2.0));
        setDefaultOpt("vis_time_mode", "vanilla"); setDefaultOpt("vis_weather_mode", "vanilla");
        setDefaultOpt("vis_no_fog", Boolean.FALSE); setDefaultOpt("vis_clear_lava_water", Boolean.FALSE);
        setDefaultOpt("vis_no_pumpkin", Boolean.FALSE); setDefaultOpt("vis_no_spyglass", Boolean.FALSE); setDefaultOpt("vis_no_portal_overlay", Boolean.FALSE); setDefaultOpt("vis_no_vignette", Boolean.FALSE);
        setDefaultOpt("part_crit_mult", Integer.valueOf(1)); setDefaultOpt("part_hide_rain", Boolean.FALSE); setDefaultOpt("part_hide_portal", Boolean.FALSE); setDefaultOpt("part_hide_dust", Boolean.FALSE); setDefaultOpt("part_hide_firework", Boolean.FALSE); setDefaultOpt("part_hide_explosion", Boolean.FALSE); setDefaultOpt("part_hide_fire", Boolean.FALSE);
        setDefaultOpt("chat_compact", Boolean.TRUE); setDefaultOpt("chat_timestamps", Boolean.FALSE);
        setDefaultOpt("chat_mention_highlight", Boolean.TRUE); setDefaultOpt("chat_mention_sound", Boolean.TRUE); setDefaultOpt("chat_coord_picker", Boolean.TRUE);
        setDefaultOpt("wp_auto_clear_death", Boolean.FALSE); setDefaultOpt("minimap_slime", Boolean.FALSE); setDefaultOpt("profile_auto_world", Boolean.TRUE);
        setDefaultOpt("struct_village", Boolean.TRUE); setDefaultOpt("struct_monument", Boolean.TRUE); setDefaultOpt("struct_outpost", Boolean.TRUE);
        setDefaultOpt("struct_mansion", Boolean.TRUE); setDefaultOpt("struct_trial_chamber", Boolean.TRUE); setDefaultOpt("struct_ancient_city", Boolean.TRUE);
        setDefaultOpt("struct_portal", Boolean.TRUE); setDefaultOpt("struct_temple", Boolean.TRUE); setDefaultOpt("struct_fortress", Boolean.TRUE);
        setDefaultOpt("struct_bastion", Boolean.TRUE); setDefaultOpt("struct_stronghold", Boolean.TRUE); setDefaultOpt("struct_end_city", Boolean.TRUE);
        setDefaultOpt("cam_zoom", Boolean.TRUE); setDefaultOpt("cam_zoom_fac", Integer.valueOf(4)); setDefaultOpt("cam_zoom_ease", Boolean.TRUE); setDefaultOpt("cam_zoom_slow", Boolean.TRUE);
        setDefaultOpt("cam_zoom_scroll", Boolean.TRUE); setDefaultOpt("cam_zoom_reset_scroll", Boolean.TRUE); setDefaultOpt("cam_zoom_key", "C");
        setDefaultOpt("util_fullbright", Boolean.FALSE); setDefaultOpt("util_fullbright_level", Double.valueOf(12.0));
        setDefaultOpt("util_freelook", Boolean.TRUE); setDefaultOpt("util_freelook_key", "LALT");
        setDefaultOpt("ctl_menu_key", "RSHIFT"); setDefaultOpt("ctl_waypoints_key", "B"); setDefaultOpt("ctl_fullbright_key", "F7"); setDefaultOpt("ctl_profile_key", "F6"); setDefaultOpt("ctl_worldmap_key", "M"); setDefaultOpt("ctl_quick_wp_key", "NONE");
        setDefaultOpt("ctl_stopwatch_key", "NONE"); setDefaultOpt("ctl_countdown_key", "NONE"); setDefaultOpt("ctl_split_key", "NONE");
        setDefaultOpt("ctl_light_key", "NONE"); setDefaultOpt("ctl_chunk_key", "NONE");
        setDefaultOpt("ctl_music_play_key", "NONE"); setDefaultOpt("ctl_music_next_key", "NONE"); setDefaultOpt("ctl_music_prev_key", "NONE"); setDefaultOpt("ctl_lyrics_toggle_key", "NONE");
        setDefaultOpt("chat_buttons_enabled", Boolean.TRUE);
        setDefaultOpt("chat_btn1_en", Boolean.TRUE); setDefaultOpt("chat_btn1_label", "Home"); setDefaultOpt("chat_btn1_cmd", "/home"); setDefaultOpt("chat_btn1_key", "NONE");
        setDefaultOpt("chat_btn2_en", Boolean.TRUE); setDefaultOpt("chat_btn2_label", "Spawn"); setDefaultOpt("chat_btn2_cmd", "/spawn"); setDefaultOpt("chat_btn2_key", "NONE");
        setDefaultOpt("chat_btn3_en", Boolean.TRUE); setDefaultOpt("chat_btn3_label", "GG"); setDefaultOpt("chat_btn3_cmd", "gg"); setDefaultOpt("chat_btn3_key", "NONE");
        setDefaultOpt("chat_emojis", Boolean.TRUE); setDefaultOpt("chat_autogg", Boolean.FALSE); setDefaultOpt("chat_autogg_msg", "gg");
        setDefaultOpt("vis_light_overlay", Boolean.FALSE); setDefaultOpt("vis_chunk_borders", Boolean.FALSE);
        setDefaultOpt("vis_tnt_timer", Boolean.FALSE);
        setDefaultOpt("vis_nametags", Boolean.FALSE); setDefaultOpt("vis_nametags_self", Boolean.FALSE);
        setDefaultOpt("vis_nametags_hp", Boolean.TRUE); setDefaultOpt("vis_nametags_ping", Boolean.TRUE);
        setDefaultOpt("armor_break_alert", Boolean.TRUE);
        setDefaultOpt("cam_f5_scroll", Boolean.FALSE); setDefaultOpt("cam_f5_dist", Double.valueOf(4.0));
        setDefaultOpt("util_freelook_smooth", Boolean.TRUE);
        setDefaultOpt("wp_proximity_fade", Boolean.TRUE); setDefaultOpt("wp_declutter", Boolean.TRUE);
        setDefaultOpt("pvp_togglesprint", Boolean.TRUE); setDefaultOpt("pvp_togglesneak", Boolean.FALSE);
        setDefaultOpt("fps_show_label", Boolean.TRUE); setDefaultOpt("fps_detailed", Boolean.FALSE);
        setDefaultOpt("coords_facing", Boolean.TRUE); setDefaultOpt("coords_compact", Boolean.FALSE); setDefaultOpt("coords_nether", Boolean.TRUE);
        setDefaultOpt("clock_24h", Boolean.FALSE); setDefaultOpt("clock_seconds", Boolean.FALSE); setDefaultOpt("compass_degrees", Boolean.TRUE);
        setDefaultOpt("armor_percent", Boolean.TRUE); setDefaultOpt("keystrokes_cps", Boolean.TRUE); setDefaultOpt("keystrokes_space", Boolean.TRUE);
        setDefaultOpt("keystrokes_mods", Boolean.FALSE); setDefaultOpt("togglesprint_hide_hud", Boolean.FALSE); setDefaultOpt("speed_unit", "bps");
        setDefaultOpt("ui_hud_anims", Boolean.TRUE);
        setDefaultOpt("hotbar_sel_style", "pill"); setDefaultOpt("hotbar_custom_bg", Boolean.FALSE); setDefaultOpt("hotbar_slot_numbers", Boolean.FALSE);
        setDefaultOpt("hotbar_held_info", Boolean.FALSE); setDefaultOpt("hotbar_attack_bar", Boolean.FALSE);
        setDefaultOpt("hb_color_mode", "single"); setDefaultOpt("hb_hover_highlight", Boolean.TRUE); setDefaultOpt("hb_hover_color", "#10b981");
        setDefaultOpt("hb_hit_highlight", Boolean.TRUE); setDefaultOpt("hb_hit_color", "#ef4444"); setDefaultOpt("hb_velocity_vec", Boolean.FALSE);
        setDefaultOpt("hb_hurtbox_ring", Boolean.FALSE); setDefaultOpt("hb_max_dist", Integer.valueOf(48));
        setDefaultOpt("bo_exact_shape", Boolean.TRUE); setDefaultOpt("bo_pulse", Boolean.FALSE); setDefaultOpt("bo_always_on_top", Boolean.FALSE);
        setDefaultOpt("amb_campfire_sparks", Boolean.TRUE); setDefaultOpt("amb_butterflies", Boolean.TRUE); setDefaultOpt("amb_snow_drifts", Boolean.TRUE);
        setDefaultOpt("amb_twilight_wisps", Boolean.TRUE); setDefaultOpt("amb_storm_fx", Boolean.TRUE);
        setDefaultOpt("sky_enabled", Boolean.FALSE); setDefaultOpt("sky_preset", "midnight_nebula"); setDefaultOpt("sky_pixel_style", Boolean.TRUE); setDefaultOpt("sky_horizon_pixel_bands", Boolean.TRUE); setDefaultOpt("sky_constellations", Boolean.TRUE); setDefaultOpt("sky_planet_style", "mc_square"); setDefaultOpt("sky_galaxy_style", "pixel_nebula"); setDefaultOpt("sky_aurora_style", "pixel_curtain"); setDefaultOpt("sky_aurora_waves", Double.valueOf(1.2));
        setDefaultOpt("sky_day_zenith", "#2563eb"); setDefaultOpt("sky_day_horizon", "#93c5fd"); setDefaultOpt("sky_day_brightness", Double.valueOf(1.0));
        setDefaultOpt("sky_sunset_show", Boolean.TRUE); setDefaultOpt("sky_sunset_color", "#fb923c"); setDefaultOpt("sky_sunset_intensity", Double.valueOf(1.15)); setDefaultOpt("sky_sunset_spread", Double.valueOf(1.10));
        setDefaultOpt("sky_fade_curve", Double.valueOf(1.0)); setDefaultOpt("sky_night_zenith", "#050816"); setDefaultOpt("sky_night_horizon", "#172554"); setDefaultOpt("sky_night_brightness", Double.valueOf(1.0));
        setDefaultOpt("sky_dome_grad", Double.valueOf(0.75)); setDefaultOpt("sky_horizon_blend", Double.valueOf(0.85)); setDefaultOpt("sky_rain_dim_override", Double.valueOf(0.50));
        setDefaultOpt("sky_chroma", Boolean.FALSE); setDefaultOpt("sky_chroma_speed", Double.valueOf(0.80));
        setDefaultOpt("sky_end_custom", Boolean.FALSE); setDefaultOpt("sky_end_tint", "#3b0764");
        setDefaultOpt("sky_stars_show", Boolean.TRUE); setDefaultOpt("sky_star_shape", "diamond"); setDefaultOpt("sky_star_density", Double.valueOf(1.60));
        setDefaultOpt("sky_star_size", Double.valueOf(1.15)); setDefaultOpt("sky_star_brightness", Double.valueOf(1.35)); setDefaultOpt("sky_day_stars", Boolean.FALSE);
        setDefaultOpt("sky_day_star_alpha", Double.valueOf(0.35)); setDefaultOpt("sky_star_twinkle_speed", Double.valueOf(1.20)); setDefaultOpt("sky_star_twinkle_depth", Double.valueOf(0.55));
        setDefaultOpt("sky_star_color_mode", "realistic"); setDefaultOpt("sky_star_color", "#e0f2fe"); setDefaultOpt("sky_star_spin_speed", Double.valueOf(1.0));
        setDefaultOpt("sky_galaxy_enabled", Boolean.TRUE); setDefaultOpt("sky_galaxy_col1", "#7c3aed"); setDefaultOpt("sky_galaxy_col2", "#22d3ee"); setDefaultOpt("sky_galaxy_alpha", Double.valueOf(0.42)); setDefaultOpt("sky_galaxy_tilt", Double.valueOf(38.0));
        setDefaultOpt("sky_planets_enabled", Boolean.TRUE); setDefaultOpt("sky_planet_scale", Double.valueOf(1.15)); setDefaultOpt("sky_planet_alpha", Double.valueOf(0.92));
        setDefaultOpt("sky_shooting_stars", Boolean.TRUE); setDefaultOpt("sky_shooting_freq", Double.valueOf(1.0)); setDefaultOpt("sky_shooting_len", Double.valueOf(1.20)); setDefaultOpt("sky_shooting_color", "#fef08a");
        setDefaultOpt("sky_sun_show", Boolean.TRUE); setDefaultOpt("sky_sun_scale", Double.valueOf(1.15)); setDefaultOpt("sky_sun_halo", Double.valueOf(0.55)); setDefaultOpt("sky_sun_color", "#fffbeb");
        setDefaultOpt("sky_moon_show", Boolean.TRUE); setDefaultOpt("sky_moon_scale", Double.valueOf(1.20)); setDefaultOpt("sky_moon_halo", Double.valueOf(0.45)); setDefaultOpt("sky_moon_color", "#e2e8f0");
        setDefaultOpt("sky_moon_phase", "vanilla"); setDefaultOpt("sky_celestial_speed", Double.valueOf(1.0));
        setDefaultOpt("sky_aurora_enabled", Boolean.FALSE); setDefaultOpt("sky_aurora_always", Boolean.FALSE); setDefaultOpt("sky_aurora_col1", "#10b981"); setDefaultOpt("sky_aurora_col2", "#a855f7");
        setDefaultOpt("sky_aurora_alpha", Double.valueOf(0.55)); setDefaultOpt("sky_aurora_speed", Double.valueOf(1.0)); setDefaultOpt("sky_aurora_height", Double.valueOf(0.45));
        setDefaultOpt("sky_img_enabled", Boolean.FALSE); setDefaultOpt("sky_img_file", ""); setDefaultOpt("sky_img_alpha", Double.valueOf(0.85)); setDefaultOpt("sky_img_speed", Double.valueOf(0.25)); setDefaultOpt("sky_img_tilt", Double.valueOf(0.0)); setDefaultOpt("sky_img_tint", "#ffffff"); setDefaultOpt("sky_img_hide_celestials", Boolean.FALSE);
        setDefaultOpt("pvp_totem_part_hide", Boolean.FALSE); setDefaultOpt("pvp_totem_part_scale", Double.valueOf(1.0)); setDefaultOpt("pvp_totem_part_amount", Double.valueOf(1.0));
        setDefaultOpt("reach_live_hover", Boolean.TRUE); setDefaultOpt("reach_compact", Boolean.FALSE); setDefaultOpt("reach_timeout_sec", Double.valueOf(5.0)); setDefaultOpt("reach_graph", Boolean.FALSE);
        setDefaultOpt("pvp_empty_totem_alert", Boolean.TRUE); setDefaultOpt("pvp_supplies_compact", Boolean.FALSE);
        setDefaultOpt("pvp_hit_sound", Boolean.FALSE); setDefaultOpt("pvp_hit_sound_type", "orb"); setDefaultOpt("pvp_hit_sound_pitch_combo", Boolean.TRUE); setDefaultOpt("pvp_hit_sound_vol", Double.valueOf(0.70));
        setDefaultOpt("pvp_kill_effect", "none"); setDefaultOpt("pvp_kill_sound", Boolean.FALSE); setDefaultOpt("pvp_kill_sound_type", "ding"); setDefaultOpt("pvp_kill_sound_vol", Double.valueOf(0.85)); setDefaultOpt("pvp_kill_effect_intensity", Double.valueOf(1.50)); setDefaultOpt("pvp_kill_flash", Boolean.TRUE);
        setDefaultOpt("boss_hide", Boolean.FALSE); setDefaultOpt("boss_scale", Double.valueOf(1.0)); setDefaultOpt("boss_y_offset", Double.valueOf(0.0));
        setDefaultOpt("actionbar_hide", Boolean.FALSE); setDefaultOpt("actionbar_scale", Double.valueOf(1.0)); setDefaultOpt("actionbar_y_offset", Double.valueOf(0.0));
        setDefaultOpt("compass_bar_mode", Boolean.FALSE); setDefaultOpt("compass_show_wps", Boolean.TRUE); setDefaultOpt("compass_show_structs", Boolean.FALSE); setDefaultOpt("compass_bar_width", Double.valueOf(180.0));
        setDefaultOpt("hud_safe_margin", Integer.valueOf(6)); setDefaultOpt("ctl_wheel_key", "V");
        setDefaultOpt("profile_server_rules", "*.hypixel.net=PvP,hypixel.net=PvP,minemen.club=PvP,*.smp.*=SMP");
        setDefaultOpt("amb_clouds_enabled", Boolean.TRUE); setDefaultOpt("amb_cloud_hide_vanilla", Boolean.TRUE); setDefaultOpt("amb_cloud_layers", Integer.valueOf(3));
        setDefaultOpt("amb_cloud_base_y", Double.valueOf(148.0)); setDefaultOpt("amb_cloud_spacing", Double.valueOf(22.0)); setDefaultOpt("amb_cloud_scale", Double.valueOf(1.0));
        setDefaultOpt("amb_cloud_thickness", Double.valueOf(4.0)); setDefaultOpt("amb_cloud_opacity", Double.valueOf(0.78)); setDefaultOpt("amb_cloud_speed", Double.valueOf(1.0)); setDefaultOpt("amb_cloud_style", "realistic");

        // Wheel Customization Defaults
        setDefaultOpt("wheel_enabled", Boolean.TRUE); setDefaultOpt("wheel_toggle_mode", Boolean.FALSE);
        setDefaultOpt("wheel_scale", Double.valueOf(1.0)); setDefaultOpt("wheel_radius", Integer.valueOf(106));
        setDefaultOpt("wheel_dim", Double.valueOf(0.45)); setDefaultOpt("wheel_show_toggles", Boolean.TRUE);
        setDefaultOpt("wheel_slice_count", "8"); setDefaultOpt("wheel_style", "glass_pills");
        setDefaultOpt("wheel_use_accent", Boolean.TRUE); setDefaultOpt("wheel_color", "#22d3ee");
        setDefaultOpt("wheel_bg_opacity", Double.valueOf(0.90)); setDefaultOpt("wheel_rounding", Integer.valueOf(7));
        setDefaultOpt("wheel_chroma", Boolean.FALSE); setDefaultOpt("wheel_show_numbers", Boolean.TRUE);
        setDefaultOpt("wheel_show_icons", Boolean.TRUE); setDefaultOpt("wheel_deadzone", Integer.valueOf(22));
        setDefaultOpt("wheel_anim_speed", Double.valueOf(1.2));
        setDefaultOpt("wheel_slot_0", "fullbright"); setDefaultOpt("wheel_slot_1", "quick_wp");
        setDefaultOpt("wheel_slot_2", "worldmap"); setDefaultOpt("wheel_slot_3", "cycle_prof");
        setDefaultOpt("wheel_slot_4", "music_play_pause"); setDefaultOpt("wheel_slot_5", "music_next");
        setDefaultOpt("wheel_slot_6", "music_lyrics"); setDefaultOpt("wheel_slot_7", "mod_menu");
        setDefaultOpt("wheel_slot_8", "light_overlay"); setDefaultOpt("wheel_slot_9", "chunk_borders");
        setDefaultOpt("wheel_slot_10", "meteor"); setDefaultOpt("wheel_slot_11", "hud_editor");
        setDefaultOpt("wheel_macro1_label", "Home"); setDefaultOpt("wheel_macro1_cmd", "/home");
        setDefaultOpt("wheel_macro2_label", "Spawn"); setDefaultOpt("wheel_macro2_cmd", "/spawn");
        setDefaultOpt("wheel_macro3_label", "GG"); setDefaultOpt("wheel_macro3_cmd", "gg");

        // Shulker Tooltips Defaults
        setDefaultOpt("shulker_enabled", Boolean.TRUE); setDefaultOpt("shulker_mode", "smart");
        setDefaultOpt("shulker_require_shift", Boolean.FALSE); setDefaultOpt("shulker_dye_color", Boolean.TRUE);
        setDefaultOpt("shulker_show_empty", Boolean.TRUE); setDefaultOpt("shulker_hide_vanilla_list", Boolean.TRUE);
        setDefaultOpt("shulker_all_containers", Boolean.FALSE); setDefaultOpt("shulker_compact_counts", Boolean.TRUE);

        // Floating Damage Numbers Defaults
        setDefaultOpt("dmg_enabled", Boolean.TRUE); setDefaultOpt("dmg_style", "bold_pop");
        setDefaultOpt("dmg_scale", Double.valueOf(1.0)); setDefaultOpt("dmg_duration", Double.valueOf(1.2));
        setDefaultOpt("dmg_gravity", Boolean.TRUE); setDefaultOpt("dmg_show_healing", Boolean.TRUE);
        setDefaultOpt("dmg_show_self", Boolean.FALSE); setDefaultOpt("dmg_show_hearts", Boolean.FALSE);
        setDefaultOpt("dmg_crit_badge", Boolean.TRUE); setDefaultOpt("dmg_color", "#ffffff");
        setDefaultOpt("dmg_crit_color", "#facc15"); setDefaultOpt("dmg_heal_color", "#10b981");
        setDefaultOpt("dmg_max_dist", Integer.valueOf(32));

        // Music Player, Visualizer & Animated Lyrics Defaults
        setDefaultOpt("music_enabled", Boolean.TRUE); setDefaultOpt("music_source", "auto");
        setDefaultOpt("music_volume", Double.valueOf(0.80)); setDefaultOpt("music_viz_style", "bars");
        setDefaultOpt("music_viz_bars", Integer.valueOf(20)); setDefaultOpt("music_viz_chroma", Boolean.FALSE);
        setDefaultOpt("music_show_progress", Boolean.TRUE); setDefaultOpt("music_compact", Boolean.FALSE);
        setDefaultOpt("music_auto_hide", Boolean.TRUE);
        setDefaultOpt("lyrics_enabled", Boolean.TRUE); setDefaultOpt("lyrics_anim", "karaoke");
        setDefaultOpt("lyrics_lines", "3"); setDefaultOpt("lyrics_align", "center");
        setDefaultOpt("lyrics_chroma", Boolean.FALSE); setDefaultOpt("lyrics_glow", Boolean.TRUE);
        setDefaultOpt("lyrics_dim_inactive", Boolean.TRUE); setDefaultOpt("lyrics_auto_hide", Boolean.TRUE);
        setDefaultOpt("lyrics_show_title", Boolean.TRUE); setDefaultOpt("lyrics_time_offset", Double.valueOf(0.0));
        setDefaultOpt("lyrics_active_color", "#ffffff"); setDefaultOpt("lyrics_inactive_color", "#a1a1aa");
        setDefaultOpt("lyrics_online_fetch", Boolean.TRUE);

        setDefaultOpt("ui_inv_scale_enabled", Boolean.TRUE); setDefaultOpt("ui_inv_ctrl_scroll", Boolean.TRUE);
        setDefaultOpt("mini_inv_show_hotbar", Boolean.FALSE);
        setDefaultOpt("vis_nametags_scale", Double.valueOf(1.0)); setDefaultOpt("vis_nametags_bg_opacity", Double.valueOf(0.78));
        setDefaultOpt("vis_nametags_rounding", Integer.valueOf(5)); setDefaultOpt("vis_nametags_border", Boolean.TRUE);
        setDefaultOpt("vis_nametags_accent_border", Boolean.FALSE); setDefaultOpt("vis_nametags_head", Boolean.TRUE);
        setDefaultOpt("vis_nametags_hp_bar", Boolean.TRUE); setDefaultOpt("vis_nametags_dist", Boolean.FALSE);
        setDefaultOpt("vis_nametags_sneak_dim", Boolean.TRUE); setDefaultOpt("vis_nametags_shadow", Boolean.TRUE);
        setDefaultOpt("nt_self_custom", Boolean.FALSE); setDefaultOpt("nt_self_fake_name", "");
        setDefaultOpt("nt_self_prefix", ""); setDefaultOpt("nt_self_color", "#ffffff");
        setDefaultOpt("nt_self_hide", Boolean.FALSE); setDefaultOpt("nt_hide_others", Boolean.FALSE);
        setDefaultOpt("nt_nick_others", Boolean.FALSE); setDefaultOpt("nt_others_fake_prefix", "Player");
        setDefaultOpt("nt_hide_self_skin", Boolean.FALSE); setDefaultOpt("nt_hide_others_skin", Boolean.FALSE);
    }

    private void add(String id, String label, String cat, String optId, boolean en, double x, double y, String anc, String desc) {
        HudModule m = new HudModule(); m.id = id; m.label = label; m.category = cat; m.optId = optId; m.enabled = en; m.x = x; m.y = y; m.anchor = anc; m.desc = desc; hudModules.put(id, m);
    }

    public synchronized String getWorldProfile(String worldKey) {
        return (worldKey != null && !worldKey.isEmpty()) ? worldProfiles.get(worldKey) : null;
    }

    public synchronized void setWorldProfile(String worldKey, String prof) {
        if (worldKey != null && !worldKey.isEmpty() && prof != null && !prof.isEmpty()) { worldProfiles.put(worldKey, prof); save(); }
    }

    public String matchServerRuleProfile(String ip) {
        if (ip == null || ip.trim().isEmpty()) return null;
        String cleanIp = ip.trim().toLowerCase();
        int colon = cleanIp.indexOf(':');
        if (colon > 0) cleanIp = cleanIp.substring(0, colon);
        String rules = getString("profile_server_rules", "");
        if (rules.isEmpty()) return null;
        for (String rule : rules.split(",")) {
            int eq = rule.indexOf('=');
            if (eq <= 0 || eq >= rule.length() - 1) continue;
            String pat = rule.substring(0, eq).trim().toLowerCase();
            String prof = rule.substring(eq + 1).trim();
            if (pat.isEmpty() || prof.isEmpty()) continue;
            String regex = pat.replace(".", "\\.").replace("*", ".*");
            try {
                if (cleanIp.matches(regex)) return prof;
            } catch (Exception ignored) {}
        }
        return null;
    }

    private JsonObject captureCurrentProfileSnapshot() {
        JsonObject root = new JsonObject();
        JsonObject mods = new JsonObject();
        for (Map.Entry<String, HudModule> e : hudModules.entrySet()) {
            HudModule m = e.getValue();
            if (m.optId != null) m.enabled = getBool(m.optId, m.enabled);
            JsonObject o = new JsonObject();
            o.addProperty("en", Boolean.valueOf(m.enabled));
            o.addProperty("x", Double.valueOf(Math.round(m.x * 1000.0) / 1000.0));
            o.addProperty("y", Double.valueOf(Math.round(m.y * 1000.0) / 1000.0));
            o.addProperty("sc", Double.valueOf(Math.round(m.scale * 100.0) / 100.0));
            o.addProperty("op", Double.valueOf(Math.round(m.opacity * 100.0) / 100.0));
            o.addProperty("top", Double.valueOf(Math.round(m.textOpacity * 100.0) / 100.0));
            o.addProperty("rad", Integer.valueOf(m.borderRadius));
            o.addProperty("bw", Integer.valueOf(m.borderWidth));
            o.addProperty("bg", Boolean.valueOf(m.bg)); o.addProperty("brd", Boolean.valueOf(m.border));
            o.addProperty("chr", Boolean.valueOf(m.chroma)); o.addProperty("shd", Boolean.valueOf(m.shadow));
            o.addProperty("col", m.color); o.addProperty("bgc", m.bgColor);
            o.addProperty("brc", m.borderColor); o.addProperty("brc2", m.borderColor2);
            o.addProperty("anc", m.anchor); o.addProperty("bst", m.borderStyle);
            mods.add(e.getKey(), o);
        }
        root.add("mods", mods);
        root.addProperty("accent", getString("ui_accent", "cyan"));
        root.addProperty("accentCustom", getString("ui_accent_custom", "#ff3333"));
        return root;
    }

    private void restoreProfileSnapshot(JsonObject root) {
        if (root == null) return;
        if (root.has("accent")) options.put("ui_accent", new JsonPrimitive(root.get("accent").getAsString()));
        if (root.has("accentCustom")) options.put("ui_accent_custom", new JsonPrimitive(root.get("accentCustom").getAsString()));
        if (root.has("mods") && root.get("mods").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("mods").entrySet()) {
                HudModule m = hudModules.get(e.getKey());
                if (m == null || !e.getValue().isJsonObject()) continue;
                JsonObject o = e.getValue().getAsJsonObject();
                if (o.has("en")) setModuleEnabledSilent(m, o.get("en").getAsBoolean());
                if (o.has("x")) m.x = o.get("x").getAsDouble();
                if (o.has("y")) m.y = o.get("y").getAsDouble();
                if (o.has("sc")) m.scale = Math.max(0.25, Math.min(4.0, o.get("sc").getAsDouble()));
                if (o.has("op")) m.opacity = Math.max(0.0, Math.min(1.0, o.get("op").getAsDouble()));
                if (o.has("top")) m.textOpacity = Math.max(0.1, Math.min(1.0, o.get("top").getAsDouble()));
                if (o.has("rad")) m.borderRadius = Math.max(0, Math.min(30, o.get("rad").getAsInt()));
                if (o.has("bw")) m.borderWidth = Math.max(0, Math.min(5, o.get("bw").getAsInt()));
                if (o.has("bg")) m.bg = o.get("bg").getAsBoolean();
                if (o.has("brd")) m.border = o.get("brd").getAsBoolean();
                if (o.has("chr")) m.chroma = o.get("chr").getAsBoolean();
                if (o.has("shd")) m.shadow = o.get("shd").getAsBoolean();
                if (o.has("col")) m.color = o.get("col").getAsString();
                if (o.has("bgc")) m.bgColor = o.get("bgc").getAsString();
                if (o.has("brc")) m.borderColor = o.get("brc").getAsString();
                if (o.has("brc2")) m.borderColor2 = o.get("brc2").getAsString();
                if (o.has("anc")) m.anchor = o.get("anc").getAsString();
                if (o.has("bst")) m.borderStyle = o.get("bst").getAsString();
            }
        }
        refreshHotCache();
    }

    public synchronized void snapshotActiveProfile() {
        if (activeProfile != null && !activeProfile.isEmpty()) {
            savedProfiles.put(activeProfile, captureCurrentProfileSnapshot());
        }
    }

    public synchronized String exportProfileCode() {
        JsonObject root = captureCurrentProfileSnapshot();
        root.addProperty("profile", activeProfile);
        return "AETH1:" + Base64.getEncoder().encodeToString(GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
    }

    public synchronized boolean importProfileCode(String code) {
        if (code == null) return false;
        String t = code.trim();
        if (t.startsWith("AETH1:")) t = t.substring(6);
        try {
            String json = new String(Base64.getDecoder().decode(t), StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            if (root.has("profile")) activeProfile = root.get("profile").getAsString();
            restoreProfileSnapshot(root);
            snapshotActiveProfile();
            if (getBool("profile_auto_world", true) && ClientState.getCurrentWorldKey() != null && !"global".equals(ClientState.getCurrentWorldKey())) { worldProfiles.put(ClientState.getCurrentWorldKey(), activeProfile); }
            save();
            return true;
        } catch (Exception ignored) { return false; }
    }

    public synchronized String getWorldSeed(String worldKey) {
        if (worldKey != null && !worldKey.isEmpty() && !"global".equalsIgnoreCase(worldKey)) {
            String s = worldSeeds.get(worldKey);
            if (s != null && !s.trim().isEmpty()) return s.trim();
        }
        return getString("minimap_seed", "").trim();
    }
    public synchronized void setWorldSeed(String worldKey, String seed) {
        String clean = seed == null ? "" : seed.trim();
        if (worldKey != null && !worldKey.isEmpty() && !"global".equalsIgnoreCase(worldKey)) {
            if (clean.isEmpty()) worldSeeds.remove(worldKey);
            else worldSeeds.put(worldKey, clean);
        } else {
            options.put("minimap_seed", new JsonPrimitive(clean));
        }
        ClientState.markSeedDirty();
        if (getBool("profile_auto_world", true) && ClientState.getCurrentWorldKey() != null && !"global".equals(ClientState.getCurrentWorldKey())) { worldProfiles.put(ClientState.getCurrentWorldKey(), activeProfile); }
        save();
    }
    public synchronized boolean isStructureLooted(String key) { return key != null && lootedStructures.contains(key); }
    public synchronized boolean isStructureVisited(String key) { return key != null && visitedStructures.contains(key); }
    public synchronized void toggleStructureLooted(String key) {
        if (key == null || key.isEmpty()) return;
        if (!lootedStructures.remove(key)) lootedStructures.add(key);
        if (getBool("profile_auto_world", true) && ClientState.getCurrentWorldKey() != null && !"global".equals(ClientState.getCurrentWorldKey())) { worldProfiles.put(ClientState.getCurrentWorldKey(), activeProfile); }
        save();
    }
    public synchronized void markStructureVisited(String key) {
        if (key != null && !key.isEmpty() && visitedStructures.add(key)) save();
    }
    public synchronized void setAllStructureFilters(boolean en) {
        String[] keys = {"struct_village","struct_monument","struct_outpost","struct_mansion","struct_trial_chamber","struct_ancient_city","struct_portal","struct_temple","struct_fortress","struct_bastion","struct_stronghold","struct_end_city"};
        for (int i = 0; i < keys.length; i++) options.put(keys[i], new JsonPrimitive(Boolean.valueOf(en)));
        if (getBool("profile_auto_world", true) && ClientState.getCurrentWorldKey() != null && !"global".equals(ClientState.getCurrentWorldKey())) { worldProfiles.put(ClientState.getCurrentWorldKey(), activeProfile); }
        save();
    }

    public synchronized void applySkyboxPreset(String name) {
        if (name == null || name.isEmpty()) return;
        options.put("sky_enabled", new JsonPrimitive(Boolean.TRUE));
        options.put("sky_preset", new JsonPrimitive(name));
        options.put("sky_chroma", new JsonPrimitive(Boolean.FALSE));
        options.put("sky_stars_show", new JsonPrimitive(Boolean.TRUE));
        options.put("sky_sun_show", new JsonPrimitive(Boolean.TRUE));
        options.put("sky_moon_show", new JsonPrimitive(Boolean.TRUE));
        options.put("sky_sunset_show", new JsonPrimitive(Boolean.TRUE));
        options.put("sky_day_stars", new JsonPrimitive(Boolean.FALSE));
        options.put("sky_aurora_enabled", new JsonPrimitive(Boolean.FALSE));
        options.put("sky_aurora_always", new JsonPrimitive(Boolean.FALSE));
        options.put("sky_aurora_col1", new JsonPrimitive("#10b981"));
        options.put("sky_aurora_col2", new JsonPrimitive("#a855f7"));
        options.put("sky_aurora_alpha", new JsonPrimitive(Double.valueOf(0.55)));
        options.put("sky_galaxy_enabled", new JsonPrimitive(Boolean.FALSE));
        options.put("sky_galaxy_col1", new JsonPrimitive("#7c3aed"));
        options.put("sky_galaxy_col2", new JsonPrimitive("#22d3ee"));
        options.put("sky_galaxy_alpha", new JsonPrimitive(Double.valueOf(0.42)));
        options.put("sky_shooting_stars", new JsonPrimitive(Boolean.FALSE));
        options.put("sky_shooting_freq", new JsonPrimitive(Double.valueOf(1.0)));
        options.put("sky_day_star_alpha", new JsonPrimitive(Double.valueOf(0.35)));
        options.put("sky_star_size", new JsonPrimitive(Double.valueOf(1.15)));
        options.put("sky_star_brightness", new JsonPrimitive(Double.valueOf(1.35)));
        options.put("sky_sunset_intensity", new JsonPrimitive(Double.valueOf(1.15)));
        options.put("sky_sun_scale", new JsonPrimitive(Double.valueOf(1.15)));
        options.put("sky_sun_color", new JsonPrimitive("#fffbeb"));
        options.put("sky_sun_halo", new JsonPrimitive(Double.valueOf(0.55)));
        options.put("sky_moon_scale", new JsonPrimitive(Double.valueOf(1.20)));
        options.put("sky_moon_color", new JsonPrimitive("#e2e8f0"));
        options.put("sky_moon_halo", new JsonPrimitive(Double.valueOf(0.45)));
        options.put("sky_moon_phase", new JsonPrimitive("vanilla"));

        if ("vanilla_plus".equals(name)) {
            setSkyCols("#3b82f6", "#93c5fd", "#fb923c", "#070b18", "#172554");
            options.put("sky_star_shape", new JsonPrimitive("diamond"));
            options.put("sky_star_density", new JsonPrimitive(Double.valueOf(1.3)));
            options.put("sky_star_size", new JsonPrimitive(Double.valueOf(1.0)));
            options.put("sky_star_brightness", new JsonPrimitive(Double.valueOf(1.2)));
            options.put("sky_star_color_mode", new JsonPrimitive("realistic"));
            options.put("sky_shooting_stars", new JsonPrimitive(Boolean.TRUE));
            options.put("sky_sun_scale", new JsonPrimitive(Double.valueOf(1.1)));
            options.put("sky_moon_scale", new JsonPrimitive(Double.valueOf(1.1)));
        } else if ("blood_moon".equals(name)) {
            setSkyCols("#1f1016", "#7f1d1d", "#dc2626", "#090306", "#450a0a");
            options.put("sky_star_shape", new JsonPrimitive("cross"));
            options.put("sky_star_density", new JsonPrimitive(Double.valueOf(1.8)));
            options.put("sky_star_color_mode", new JsonPrimitive("custom"));
            options.put("sky_star_color", new JsonPrimitive("#fca5a5"));
            options.put("sky_moon_scale", new JsonPrimitive(Double.valueOf(2.4)));
            options.put("sky_moon_color", new JsonPrimitive("#ef4444"));
            options.put("sky_moon_halo", new JsonPrimitive(Double.valueOf(0.85)));
            options.put("sky_moon_phase", new JsonPrimitive("full"));
            options.put("sky_day_stars", new JsonPrimitive(Boolean.TRUE));
        } else if ("synthwave".equals(name)) {
            setSkyCols("#3b0764", "#ec4899", "#f97316", "#0f0524", "#701a75");
            options.put("sky_star_shape", new JsonPrimitive("starburst"));
            options.put("sky_star_density", new JsonPrimitive(Double.valueOf(2.0)));
            options.put("sky_star_color_mode", new JsonPrimitive("custom"));
            options.put("sky_star_color", new JsonPrimitive("#f0abfc"));
            options.put("sky_sun_scale", new JsonPrimitive(Double.valueOf(2.6)));
            options.put("sky_sun_color", new JsonPrimitive("#f43f5e"));
            options.put("sky_sun_halo", new JsonPrimitive(Double.valueOf(0.90)));
            options.put("sky_galaxy_enabled", new JsonPrimitive(Boolean.TRUE));
            options.put("sky_galaxy_col1", new JsonPrimitive("#d946ef"));
            options.put("sky_galaxy_col2", new JsonPrimitive("#f97316"));
        } else if ("northern_aurora".equals(name)) {
            setSkyCols("#1d4ed8", "#7dd3fc", "#38bdf8", "#040814", "#0f172a");
            options.put("sky_star_shape", new JsonPrimitive("circle"));
            options.put("sky_star_density", new JsonPrimitive(Double.valueOf(2.2)));
            options.put("sky_star_color_mode", new JsonPrimitive("realistic"));
            options.put("sky_aurora_enabled", new JsonPrimitive(Boolean.TRUE));
            options.put("sky_aurora_col1", new JsonPrimitive("#10b981"));
            options.put("sky_aurora_col2", new JsonPrimitive("#a855f7"));
            options.put("sky_aurora_alpha", new JsonPrimitive(Double.valueOf(0.75)));
            options.put("sky_shooting_stars", new JsonPrimitive(Boolean.TRUE));
        } else if ("golden_celestial".equals(name)) {
            setSkyCols("#1d4ed8", "#fde68a", "#f59e0b", "#0b0d1c", "#451a03");
            options.put("sky_sunset_intensity", new JsonPrimitive(Double.valueOf(1.65)));
            options.put("sky_sun_scale", new JsonPrimitive(Double.valueOf(1.8)));
            options.put("sky_sun_halo", new JsonPrimitive(Double.valueOf(0.80)));
            options.put("sky_star_shape", new JsonPrimitive("starburst"));
            options.put("sky_star_color_mode", new JsonPrimitive("custom"));
            options.put("sky_star_color", new JsonPrimitive("#fde047"));
            options.put("sky_shooting_stars", new JsonPrimitive(Boolean.TRUE));
        } else if ("cyber_void".equals(name)) {
            setSkyCols("#05060a", "#0f172a", "#22d3ee", "#020306", "#090d16");
            options.put("sky_sunset_show", new JsonPrimitive(Boolean.FALSE));
            options.put("sky_sun_show", new JsonPrimitive(Boolean.FALSE));
            options.put("sky_moon_color", new JsonPrimitive("#22d3ee"));
            options.put("sky_star_shape", new JsonPrimitive("diamond"));
            options.put("sky_star_density", new JsonPrimitive(Double.valueOf(2.4)));
            options.put("sky_day_stars", new JsonPrimitive(Boolean.TRUE));
            options.put("sky_day_star_alpha", new JsonPrimitive(Double.valueOf(0.85)));
            options.put("sky_star_color_mode", new JsonPrimitive("custom"));
            options.put("sky_star_color", new JsonPrimitive("#22d3ee"));
        } else if ("cherry_dusk".equals(name)) {
            setSkyCols("#4c1d95", "#fbcfe8", "#f472b6", "#1e102e", "#831843");
            options.put("sky_star_shape", new JsonPrimitive("cross"));
            options.put("sky_star_density", new JsonPrimitive(Double.valueOf(1.8)));
            options.put("sky_star_color_mode", new JsonPrimitive("custom"));
            options.put("sky_star_color", new JsonPrimitive("#fce7f3"));
            options.put("sky_moon_color", new JsonPrimitive("#fbcfe8"));
            options.put("sky_aurora_enabled", new JsonPrimitive(Boolean.TRUE));
            options.put("sky_aurora_col1", new JsonPrimitive("#f472b6"));
            options.put("sky_aurora_col2", new JsonPrimitive("#c084fc"));
            options.put("sky_aurora_alpha", new JsonPrimitive(Double.valueOf(0.45)));
        } else if ("supernova".equals(name)) {
            setSkyCols("#0f172a", "#38bdf8", "#a855f7", "#03040a", "#1e1b4b");
            options.put("sky_star_shape", new JsonPrimitive("mixed"));
            options.put("sky_star_density", new JsonPrimitive(Double.valueOf(3.6)));
            options.put("sky_star_size", new JsonPrimitive(Double.valueOf(1.35)));
            options.put("sky_star_brightness", new JsonPrimitive(Double.valueOf(1.85)));
            options.put("sky_star_color_mode", new JsonPrimitive("realistic"));
            options.put("sky_day_stars", new JsonPrimitive(Boolean.TRUE));
            options.put("sky_day_star_alpha", new JsonPrimitive(Double.valueOf(0.55)));
            options.put("sky_galaxy_enabled", new JsonPrimitive(Boolean.TRUE));
            options.put("sky_galaxy_alpha", new JsonPrimitive(Double.valueOf(0.68)));
            options.put("sky_shooting_stars", new JsonPrimitive(Boolean.TRUE));
            options.put("sky_shooting_freq", new JsonPrimitive(Double.valueOf(2.4)));
        } else if ("solar_flare".equals(name)) {
            setSkyCols("#0284c7", "#fde047", "#ea580c", "#0c0a09", "#431407");
            options.put("sky_sun_scale", new JsonPrimitive(Double.valueOf(2.8)));
            options.put("sky_sun_color", new JsonPrimitive("#fffbeb"));
            options.put("sky_sun_halo", new JsonPrimitive(Double.valueOf(1.0)));
            options.put("sky_sunset_intensity", new JsonPrimitive(Double.valueOf(1.8)));
            options.put("sky_star_shape", new JsonPrimitive("circle"));
            options.put("sky_star_density", new JsonPrimitive(Double.valueOf(1.2)));
        } else {
            setSkyCols("#2563eb", "#93c5fd", "#fb923c", "#040714", "#172554");
            options.put("sky_star_shape", new JsonPrimitive("mixed"));
            options.put("sky_star_density", new JsonPrimitive(Double.valueOf(2.2)));
            options.put("sky_star_size", new JsonPrimitive(Double.valueOf(1.2)));
            options.put("sky_star_brightness", new JsonPrimitive(Double.valueOf(1.6)));
            options.put("sky_star_color_mode", new JsonPrimitive("realistic"));
            options.put("sky_galaxy_enabled", new JsonPrimitive(Boolean.TRUE));
            options.put("sky_galaxy_col1", new JsonPrimitive("#7c3aed"));
            options.put("sky_galaxy_col2", new JsonPrimitive("#22d3ee"));
            options.put("sky_galaxy_alpha", new JsonPrimitive(Double.valueOf(0.48)));
            options.put("sky_shooting_stars", new JsonPrimitive(Boolean.TRUE));
        }
        refreshHotCache();
        save();
    }

    private void setSkyCols(String dz, String dh, String ss, String nz, String nh) {
        options.put("sky_day_zenith", new JsonPrimitive(dz));
        options.put("sky_day_horizon", new JsonPrimitive(dh));
        options.put("sky_sunset_color", new JsonPrimitive(ss));
        options.put("sky_night_zenith", new JsonPrimitive(nz));
        options.put("sky_night_horizon", new JsonPrimitive(nh));
    }

    public synchronized String exportSkyboxCode() {
        JsonObject root = new JsonObject();
        for (Map.Entry<String, JsonElement> e : options.entrySet()) {
            if (e.getKey().startsWith("sky_")) root.add(e.getKey(), e.getValue());
        }
        return "AETHSKY1:" + Base64.getEncoder().encodeToString(GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
    }

    public synchronized boolean importSkyboxCode(String code) {
        if (code == null) return false;
        String t = code.trim();
        if (t.startsWith("AETHSKY1:")) t = t.substring(9);
        try {
            String json = new String(Base64.getDecoder().decode(t), StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                if (e.getKey().startsWith("sky_")) options.put(e.getKey(), e.getValue());
            }
            refreshHotCache();
            save();
            return true;
        } catch (Exception ignored) { return false; }
    }

    public synchronized void addAccount(String name, String type, String tag) { addOrUpdateAccount(name, type, tag, "", "", "", 0L); }
    public synchronized AccountEntry addOrUpdateAccount(String name, String type, String tag, String uuid, String accessToken, String refreshToken, long expiresAt) {
        if (name == null || name.trim().isEmpty()) return null;
        String clean = name.trim();
        String normType = (type == null || type.isEmpty()) ? "offline" : type;
        if ("msa".equalsIgnoreCase(normType)) {
            accounts.removeIf(a -> clean.equalsIgnoreCase(a.name) && !"msa".equalsIgnoreCase(a.type));
        }
        for (AccountEntry a : accounts) {
            if (clean.equalsIgnoreCase(a.name) && ("msa".equalsIgnoreCase(a.type) || normType.equalsIgnoreCase(a.type))) {
                if ("msa".equalsIgnoreCase(normType)) a.type = "msa";
                if (uuid != null && !uuid.isEmpty()) a.uuid = uuid;
                if (accessToken != null && !accessToken.isEmpty()) a.accessToken = accessToken;
                if (refreshToken != null && !refreshToken.isEmpty()) a.refreshToken = refreshToken;
                if (expiresAt > 0L) a.expiresAt = expiresAt;
                activeAccountId = a.id; save(); return a;
            }
        }
        AccountEntry a = new AccountEntry();
        a.id = "acc_" + System.currentTimeMillis() + "_" + accounts.size();
        a.name = clean; a.type = normType; a.tag = (tag == null || tag.isEmpty()) ? ("msa".equalsIgnoreCase(normType) ? "Main" : "Alt") : tag;
        a.uuid = (uuid != null && !uuid.isEmpty()) ? uuid : UUID.nameUUIDFromBytes(("OfflinePlayer:" + clean).getBytes(StandardCharsets.UTF_8)).toString();
        a.accessToken = accessToken == null ? "" : accessToken;
        a.refreshToken = refreshToken == null ? "" : refreshToken;
        a.expiresAt = expiresAt;
        accounts.add(a); activeAccountId = a.id; save(); return a;
    }

    public synchronized AccountEntry findAccount(String id) { if (id == null) return null; for (AccountEntry a : accounts) if (id.equals(a.id)) return a; return null; }
    public synchronized void removeAccount(String id) {
        for (int i = accounts.size() - 1; i >= 0; i--) if (id.equals(accounts.get(i).id)) accounts.remove(i);
        if (id.equals(activeAccountId)) activeAccountId = accounts.isEmpty() ? "" : accounts.get(0).id; save();
    }
    public synchronized void moveAccount(String id, int delta) {
        for (int i = 0; i < accounts.size(); i++) if (id.equals(accounts.get(i).id)) {
            int j = Math.max(0, Math.min(accounts.size() - 1, i + delta));
            if (i != j) { AccountEntry tmp = accounts.remove(i); accounts.add(j, tmp); save(); } return;
        }
    }
    public synchronized void cycleAccountTag(AccountEntry a) {
        int next = 0; for (int i = 0; i < ACC_TAGS.length; i++) if (ACC_TAGS[i].equalsIgnoreCase(a.tag)) next = (i + 1) % ACC_TAGS.length; a.tag = ACC_TAGS[next]; save();
    }
    public synchronized void addWaypointAt(String name, int x, int y, int z, String dim) { addWaypointAt(name, x, y, z, dim, ClientState.getCurrentWorldKey()); }
    public synchronized void addWaypointAt(String name, int x, int y, int z, String dim, String worldId) {
        Waypoint w = new Waypoint(); w.id = "wp_" + System.currentTimeMillis() + "_" + waypoints.size();
        w.name = (name == null || name.trim().isEmpty()) ? ("WP #" + (waypoints.size() + 1)) : name.trim();
        w.x = x; w.y = y; w.z = z; w.dimension = (dim == null || dim.isEmpty()) ? "minecraft:overworld" : dim; w.group = (w.name != null && w.name.startsWith("Death (")) ? "Deaths" : "Default";
        w.worldId = (worldId == null || worldId.isEmpty()) ? "global" : worldId;
        w.color = WP_COLORS[waypoints.size() % WP_COLORS.length]; w.style = "global"; w.borderRadius = 3; w.scale = 1.0; w.enabled = true; w.hideCoords = false;
        waypoints.add(w); save();
    }
    public synchronized void removeWaypoint(String id) { for (int i = waypoints.size() - 1; i >= 0; i--) if (id.equals(waypoints.get(i).id)) waypoints.remove(i); save(); }
    public synchronized void cycleWaypointColor(Waypoint w) {
        int next = 0; for (int i = 0; i < WP_COLORS.length; i++) if (WP_COLORS[i].equalsIgnoreCase(w.color)) next = (i + 1) % WP_COLORS.length; w.color = WP_COLORS[next]; save();
    }

    public synchronized void applyProfilePreset(String name) {
        if (name == null || name.isEmpty()) return;
        snapshotActiveProfile();
        activeProfile = name;
        JsonObject saved = savedProfiles.get(name);
        if (saved != null) {
            restoreProfileSnapshot(saved);
        } else {
            applyFactoryPreset(name);
            snapshotActiveProfile();
        }
        if (getBool("profile_auto_world", true) && ClientState.getCurrentWorldKey() != null && !"global".equals(ClientState.getCurrentWorldKey())) { worldProfiles.put(ClientState.getCurrentWorldKey(), activeProfile); }
        save();
    }

    public synchronized void resetProfileToFactory(String name) {
        if (name == null || name.isEmpty()) return;
        savedProfiles.remove(name);
        if (name.equalsIgnoreCase(activeProfile)) {
            applyFactoryPreset(name);
            snapshotActiveProfile();
            save();
        } else {
            save();
        }
    }

    private void applyMinimalDefaults() {
        HudModule fps = hudModules.get("fps");
        if (fps != null) { fps.x = 0.025; fps.y = 0.955; fps.scale = 1.0; fps.opacity = 0.85; fps.borderRadius = 2; fps.bg = true; fps.border = false; fps.anchor = "top-left"; fps.color = "#ffffff"; fps.bgColor = "#09090b"; fps.borderColor = "#09090b"; fps.borderColor2 = "#09090b"; }
        HudModule ping = hudModules.get("ping");
        if (ping != null) { ping.x = 0.100; ping.y = 0.955; ping.scale = 1.0; ping.opacity = 0.85; ping.borderRadius = 2; ping.bg = true; ping.border = false; ping.anchor = "top-left"; ping.color = "#ffffff"; ping.bgColor = "#09090b"; ping.borderColor = "#09090b"; ping.borderColor2 = "#09090b"; }
        HudModule coords = hudModules.get("coords");
        if (coords != null) { coords.x = 0.0; coords.y = 0.0; coords.scale = 1.0; coords.opacity = 0.85; coords.borderRadius = 2; coords.bg = true; coords.border = false; coords.anchor = "top-left"; coords.color = "#ffffff"; coords.bgColor = "#09090b"; coords.borderColor = "#09090b"; coords.borderColor2 = "#09090b"; }
        HudModule pot = hudModules.get("potions");
        if (pot != null) { pot.x = 1.0; pot.y = 0.0; pot.scale = 0.85; pot.opacity = 0.0; pot.borderRadius = 2; pot.bg = true; pot.border = false; pot.anchor = "top-right"; pot.color = "#c4b5fd"; pot.bgColor = "#09090b"; pot.borderColor = "#09090b"; pot.borderColor2 = "#09090b"; }
        HudModule arm = hudModules.get("armor");
        if (arm != null) { arm.x = 0.733; arm.y = 1.0; arm.scale = 0.75; arm.opacity = 0.0; arm.borderRadius = 2; arm.bg = false; arm.border = false; arm.anchor = "bottom-right"; arm.color = "#ffffff"; arm.bgColor = "#09090b"; arm.borderColor = "#09090b"; arm.borderColor2 = "#09090b"; }
        HudModule hb = hudModules.get("hotbar");
        if (hb != null) { hb.x = 0.5; hb.y = 1.0; hb.scale = 0.85; hb.opacity = 0.35; hb.borderRadius = 2; hb.bg = false; hb.border = false; hb.anchor = "bottom-center"; hb.color = "#ffffff"; hb.bgColor = "#09090b"; hb.borderColor = "#09090b"; hb.borderColor2 = "#09090b"; }
        HudModule sb = hudModules.get("scoreboard");
        if (sb != null) { sb.x = 1.0; sb.y = 0.5; sb.scale = 0.80; sb.opacity = 0.35; sb.borderRadius = 2; sb.bg = false; sb.border = false; sb.anchor = "mid-right"; sb.color = "#ffffff"; sb.bgColor = "#09090b"; sb.borderColor = "#09090b"; sb.borderColor2 = "#09090b"; }
        HudModule sat = hudModules.get("saturation");
        if (sat != null) { sat.x = 0.5; sat.y = 0.73; sat.scale = 1.0; sat.opacity = 0.35; sat.borderRadius = 2; sat.bg = true; sat.border = false; sat.anchor = "bottom-center"; sat.color = "#ffffff"; sat.bgColor = "#09090b"; sat.borderColor = "#09090b"; sat.borderColor2 = "#09090b"; }
        HudModule cb = hudModules.get("chat_box");
        if (cb != null) { cb.x = 0.003; cb.y = 0.78; cb.scale = 1.0; cb.opacity = 0.35; cb.borderRadius = 2; cb.bg = false; cb.border = false; cb.anchor = "bottom-left"; cb.color = "#ffffff"; cb.bgColor = "#09090b"; cb.borderColor = "#09090b"; cb.borderColor2 = "#09090b"; }
        HudModule mp = hudModules.get("music_player");
        if (mp != null) { mp.x = 0.015; mp.y = 0.115; mp.scale = 1.0; mp.opacity = 0.82; mp.borderRadius = 5; mp.bg = true; mp.border = true; mp.anchor = "top-left"; mp.color = "#ffffff"; mp.bgColor = "#09090b"; mp.borderColor = "#27272a"; }
        HudModule ml = hudModules.get("music_lyrics");
        if (ml != null) { ml.x = 0.500; ml.y = 0.830; ml.scale = 1.0; ml.opacity = 0.65; ml.borderRadius = 6; ml.bg = true; ml.border = false; ml.anchor = "bottom-center"; ml.color = "#ffffff"; ml.bgColor = "#09090b"; }
        HudModule ts = hudModules.get("togglesprint"); if (ts != null) ts.color = "#fde68a";
        HudModule cmb = hudModules.get("combo"); if (cmb != null) cmb.color = "#fca5a5";
        HudModule rch = hudModules.get("reach"); if (rch != null) rch.color = "#fca5a5";
        HudModule bio = hudModules.get("biome"); if (bio != null) bio.color = "#a5f3fc";
        HudModule dc = hudModules.get("day_count"); if (dc != null) dc.color = "#fde047";
        HudModule sip = hudModules.get("server_ip"); if (sip != null) sip.color = "#93c5fd";
    }

    private void applyFactoryPreset(String name) {
        for (HudModule m : hudModules.values()) if (!"hotbar".equals(m.id)) setModuleEnabledSilent(m, false);
        if ("PvP".equalsIgnoreCase(name)) enableOnly(new String[]{"fps","ping","cps","keystrokes","togglesprint","potions","armor","durability","combo","reach","hit_accuracy","target_hud","compass","session","pearl_cd","shield_cd","hotbar","scoreboard","music_player","music_lyrics"});
        else if ("Survival".equalsIgnoreCase(name)) enableOnly(new String[]{"fps","coords","biome","light_level","day_count","weather","durability","armor","saturation","inv_space","y_alert","waila_block","compass","waypoints","minimap","hotbar","scoreboard","music_player","music_lyrics"});
        else if ("SMP".equalsIgnoreCase(name)) enableOnly(new String[]{"fps","coords","ping","server_tps","server_ip","player_count","waypoints","death_loc","totem_count","armor","potions","session","minimap","hotbar","scoreboard","music_player","music_lyrics"});
        else if ("Minimal".equalsIgnoreCase(name)) {
            enableOnly(new String[]{"fps","ping","coords","potions","armor","hotbar","scoreboard","saturation","chat_box","music_player","music_lyrics"});
            applyMinimalDefaults();
            options.put("ui_theme", new JsonPrimitive("obsidian"));
            options.put("ui_accent", new JsonPrimitive("custom"));
            options.put("ui_accent_custom", new JsonPrimitive("#a1a1aa"));
            refreshHotCache();
        }
        else if ("Cinematic".equalsIgnoreCase(name)) enableOnly(new String[]{"zoom_indicator"});
    }

    public void cycleProfilePreset() {
        String[] presets = {"PvP","Survival","SMP","Minimal","Cinematic"}; int idx = 0;
        for (int i = 0; i < presets.length; i++) if (presets[i].equalsIgnoreCase(activeProfile)) idx = (i + 1) % presets.length; applyProfilePreset(presets[idx]);
    }
    private void enableOnly(String[] ids) { for (int i = 0; i < ids.length; i++) { HudModule m = hudModules.get(ids[i]); if (m != null) setModuleEnabledSilent(m, true); } }
    private void setModuleEnabledSilent(HudModule m, boolean en) { m.enabled = en; if (m.optId != null) options.put(m.optId, new JsonPrimitive(Boolean.valueOf(en))); }
    public void resetModule(String id) {
        HudModule old = hudModules.get(id); Map<String, HudModule> snap = new LinkedHashMap<String, HudModule>(hudModules);
        initDefaults(); HudModule fresh = hudModules.get(id); hudModules.clear(); hudModules.putAll(snap);
        if (fresh != null) { if (old != null) fresh.enabled = old.enabled; hudModules.put(id, fresh); } save();
    }
    private void setDefaultOpt(String id, Object val) { if (!options.containsKey(id)) options.put(id, GSON.toJsonTree(val)); }

    private void readWidgetMap(JsonObject obj, Map<String, TitleWidget> dest) {
        for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
            if (!e.getValue().isJsonObject()) continue;
            JsonObject o = e.getValue().getAsJsonObject();
            TitleWidget tw = dest.containsKey(e.getKey()) ? dest.get(e.getKey()) : new TitleWidget();
            tw.id = e.getKey();
            if (o.has("label")) tw.label = o.get("label").getAsString();
            if (o.has("desc")) tw.desc = o.get("desc").getAsString();
            if (o.has("enabled")) tw.enabled = o.get("enabled").getAsBoolean();
            if (o.has("x")) tw.x = o.get("x").getAsDouble();
            if (o.has("y")) tw.y = o.get("y").getAsDouble();
            if (o.has("scale")) tw.scale = Math.max(0.4, Math.min(2.2, o.get("scale").getAsDouble()));
            if (o.has("opacity")) tw.opacity = Math.max(0.0, Math.min(1.0, o.get("opacity").getAsDouble()));
            if (o.has("textOpacity")) tw.textOpacity = Math.max(0.1, Math.min(1.0, o.get("textOpacity").getAsDouble()));
            if (o.has("borderRadius")) tw.borderRadius = Math.max(0, Math.min(28, o.get("borderRadius").getAsInt()));
            if (o.has("borderWidth")) tw.borderWidth = Math.max(0, Math.min(3, o.get("borderWidth").getAsInt()));
            if (o.has("showBorder")) tw.showBorder = o.get("showBorder").getAsBoolean();
            if (o.has("chroma")) tw.chroma = o.get("chroma").getAsBoolean();
            if (o.has("shadow")) tw.shadow = o.get("shadow").getAsBoolean();
            if (o.has("bgColor")) tw.bgColor = o.get("bgColor").getAsString();
            if (o.has("textColor")) tw.textColor = o.get("textColor").getAsString();
            if (o.has("borderColor")) tw.borderColor = o.get("borderColor").getAsString();
            if (o.has("customText")) tw.customText = o.get("customText").getAsString();
            dest.put(e.getKey(), tw);
        }
    }

    private JsonObject writeWidgetMap(Map<String, TitleWidget> src) {
        JsonObject twObj = new JsonObject();
        for (Map.Entry<String, TitleWidget> e : src.entrySet()) {
            TitleWidget tw = e.getValue(); JsonObject o = new JsonObject();
            o.addProperty("label", tw.label); o.addProperty("desc", tw.desc); o.addProperty("enabled", Boolean.valueOf(tw.enabled));
            o.addProperty("x", Double.valueOf(Math.round(tw.x * 1000.0) / 1000.0)); o.addProperty("y", Double.valueOf(Math.round(tw.y * 1000.0) / 1000.0));
            o.addProperty("scale", Double.valueOf(Math.round(tw.scale * 100.0) / 100.0));
            o.addProperty("opacity", Double.valueOf(Math.round(tw.opacity * 100.0) / 100.0));
            o.addProperty("textOpacity", Double.valueOf(Math.round(tw.textOpacity * 100.0) / 100.0));
            o.addProperty("borderRadius", Integer.valueOf(tw.borderRadius));
            o.addProperty("borderWidth", Integer.valueOf(tw.borderWidth));
            o.addProperty("showBorder", Boolean.valueOf(tw.showBorder));
            o.addProperty("chroma", Boolean.valueOf(tw.chroma));
            o.addProperty("shadow", Boolean.valueOf(tw.shadow));
            o.addProperty("bgColor", tw.bgColor); o.addProperty("textColor", tw.textColor);
            o.addProperty("borderColor", tw.borderColor); o.addProperty("customText", tw.customText);
            twObj.add(e.getKey(), o);
        }
        return twObj;
    }

    public synchronized void load() {
        resetTitleLayout(); resetPauseLayout(); initDefaults();
        refreshHotCache();
        if (configPath == null || !Files.exists(configPath)) { if (configPath != null) save(); return; }
        try {
            lastFileMtimeMs = Files.getLastModifiedTime(configPath).toMillis();
            JsonObject root = JsonParser.parseString(new String(Files.readAllBytes(configPath), StandardCharsets.UTF_8)).getAsJsonObject();
            if (root.has("menuKey") && !root.get("menuKey").isJsonNull()) menuKey = root.get("menuKey").getAsString();
            if (root.has("activeProfile") && !root.get("activeProfile").isJsonNull()) activeProfile = root.get("activeProfile").getAsString();
            if (root.has("activeAccountId") && !root.get("activeAccountId").isJsonNull()) activeAccountId = root.get("activeAccountId").getAsString();
            if (root.has("selectedServerIndex")) selectedServerIndex = Math.max(0, root.get("selectedServerIndex").getAsInt());
            if (root.has("updatedAt")) updatedAt = root.get("updatedAt").getAsLong();
            if (root.has("options") && root.get("options").isJsonObject()) for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("options").entrySet()) options.put(e.getKey(), e.getValue());
            savedProfiles.clear();
            if (root.has("savedProfiles") && root.get("savedProfiles").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("savedProfiles").entrySet()) {
                    if (e.getValue().isJsonObject()) savedProfiles.put(e.getKey(), e.getValue().getAsJsonObject());
                }
            }
            if (root.has("titleWidgets") && root.get("titleWidgets").isJsonObject()) readWidgetMap(root.getAsJsonObject("titleWidgets"), titleWidgets);
            if (root.has("pauseWidgets") && root.get("pauseWidgets").isJsonObject()) readWidgetMap(root.getAsJsonObject("pauseWidgets"), pauseWidgets);
            recentDirectIps.clear();
            if (root.has("recentDirectIps") && root.get("recentDirectIps").isJsonArray()) { for (JsonElement el : root.getAsJsonArray("recentDirectIps")) if (el.isJsonPrimitive()) recentDirectIps.add(el.getAsString()); }
            if (root.has("savedServers") && root.get("savedServers").isJsonArray()) {
                savedServers.clear();
                for (JsonElement el : root.getAsJsonArray("savedServers")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject o = el.getAsJsonObject();
                    ServerEntry s = new ServerEntry();
                    s.id = o.has("id") ? o.get("id").getAsString() : ("srv_" + savedServers.size());
                    s.name = o.has("name") ? o.get("name").getAsString() : "Server";
                    s.address = o.has("address") ? o.get("address").getAsString() : "";
                    s.pinned = o.has("pinned") && o.get("pinned").getAsBoolean();
                    if (!s.address.isEmpty()) savedServers.add(s);
                }
            }
            if (root.has("accounts") && root.get("accounts").isJsonArray()) {
                accounts.clear();
                for (JsonElement el : root.getAsJsonArray("accounts")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject o = el.getAsJsonObject(); AccountEntry a = new AccountEntry();
                    a.id = o.has("id") ? o.get("id").getAsString() : ("acc_" + accounts.size()); a.name = o.has("name") ? o.get("name").getAsString() : "Player";
                    a.type = o.has("type") ? o.get("type").getAsString() : "offline"; a.tag = o.has("tag") ? o.get("tag").getAsString() : "Alt";
                    a.uuid = o.has("uuid") ? o.get("uuid").getAsString() : ""; a.pinned = o.has("pinned") && o.get("pinned").getAsBoolean();
                    a.accessToken = o.has("accessToken") ? o.get("accessToken").getAsString() : "";
                    a.refreshToken = o.has("refreshToken") ? o.get("refreshToken").getAsString() : "";
                    a.expiresAt = o.has("expiresAt") ? o.get("expiresAt").getAsLong() : 0L;
                    a.oauthClientId = o.has("oauthClientId") ? o.get("oauthClientId").getAsString() : "";
                    a.skinUsername = o.has("skinUsername") ? o.get("skinUsername").getAsString() : "";
                    a.skinFileB64 = o.has("skinFileB64") ? o.get("skinFileB64").getAsString() : "";
                    a.skinSlim = o.has("skinSlim") && o.get("skinSlim").getAsBoolean();
                    accounts.add(a);
                }
            }
            if (root.has("waypoints") && root.get("waypoints").isJsonArray()) {
                waypoints.clear();
                for (JsonElement el : root.getAsJsonArray("waypoints")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject o = el.getAsJsonObject(); Waypoint w = new Waypoint();
                    w.id = o.has("id") ? o.get("id").getAsString() : ("wp_" + waypoints.size()); w.name = o.has("name") ? o.get("name").getAsString() : "Waypoint";
                    w.x = o.has("x") ? o.get("x").getAsInt() : 0; w.y = o.has("y") ? o.get("y").getAsInt() : 64; w.z = o.has("z") ? o.get("z").getAsInt() : 0;
                    w.dimension = o.has("dimension") ? o.get("dimension").getAsString() : "minecraft:overworld"; w.group = o.has("group") ? o.get("group").getAsString() : (w.name.startsWith("Death (") ? "Deaths" : "Default");
                    w.worldId = o.has("worldId") ? o.get("worldId").getAsString() : "global";
                    w.color = o.has("color") ? o.get("color").getAsString() : "#22d3ee";
                    w.style = o.has("style") ? o.get("style").getAsString() : "global";
                    w.borderRadius = o.has("borderRadius") ? Math.max(0, Math.min(20, o.get("borderRadius").getAsInt())) : 3;
                    w.scale = o.has("scale") ? Math.max(0.4, Math.min(2.5, o.get("scale").getAsDouble())) : 1.0;
                    w.enabled = !o.has("enabled") || o.get("enabled").getAsBoolean();
                    w.hideCoords = o.has("hideCoords") && o.get("hideCoords").getAsBoolean();
                    waypoints.add(w);
                }
            }
            if (root.has("lootedStructures") && root.get("lootedStructures").isJsonArray()) {
                lootedStructures.clear();
                for (JsonElement el : root.getAsJsonArray("lootedStructures")) if (el.isJsonPrimitive()) lootedStructures.add(el.getAsString());
            }
            worldProfiles.clear();
            if (root.has("worldProfiles") && root.get("worldProfiles").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("worldProfiles").entrySet()) {
                    if (e.getValue().isJsonPrimitive()) worldProfiles.put(e.getKey(), e.getValue().getAsString());
                }
            }
            worldSeeds.clear();
            if (root.has("worldSeeds") && root.get("worldSeeds").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("worldSeeds").entrySet()) {
                    if (e.getValue().isJsonPrimitive()) worldSeeds.put(e.getKey(), e.getValue().getAsString());
                }
            }
            if (root.has("visitedStructures") && root.get("visitedStructures").isJsonArray()) {
                visitedStructures.clear();
                for (JsonElement el : root.getAsJsonArray("visitedStructures")) if (el.isJsonPrimitive()) visitedStructures.add(el.getAsString());
            }
            if (root.has("hudModules") && root.get("hudModules").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("hudModules").entrySet()) {
                    if (!e.getValue().isJsonObject()) continue;
                    JsonObject o = e.getValue().getAsJsonObject();
                    HudModule m = hudModules.containsKey(e.getKey()) ? hudModules.get(e.getKey()) : new HudModule(); m.id = e.getKey();
                    if (o.has("label")) m.label = o.get("label").getAsString(); if (o.has("category")) m.category = o.get("category").getAsString();
                    if (o.has("optId") && !o.get("optId").isJsonNull()) m.optId = o.get("optId").getAsString();
                    if (o.has("enabled")) m.enabled = o.get("enabled").getAsBoolean(); if (o.has("favorite")) m.favorite = o.get("favorite").getAsBoolean();
                    if (o.has("x")) m.x = o.get("x").getAsDouble(); if (o.has("y")) m.y = o.get("y").getAsDouble();
                    if (o.has("width")) m.width = Math.max(0, Math.min(400, o.get("width").getAsInt())); if (o.has("height")) m.height = Math.max(0, Math.min(240, o.get("height").getAsInt()));
                    if (o.has("scale")) m.scale = Math.max(0.25, Math.min(4.0, o.get("scale").getAsDouble()));
                    if (o.has("opacity")) m.opacity = Math.max(0.0, Math.min(1.0, o.get("opacity").getAsDouble()));
                    if (o.has("textOpacity")) m.textOpacity = Math.max(0.1, Math.min(1.0, o.get("textOpacity").getAsDouble()));
                    if (o.has("borderRadius")) m.borderRadius = Math.max(0, Math.min(30, o.get("borderRadius").getAsInt()));
                    if (o.has("borderWidth")) m.borderWidth = Math.max(0, Math.min(5, o.get("borderWidth").getAsInt()));
                    if (o.has("borderStyle")) m.borderStyle = o.get("borderStyle").getAsString();
                    if (o.has("paddingX")) m.paddingX = Math.max(1, Math.min(24, o.get("paddingX").getAsInt())); if (o.has("paddingY")) m.paddingY = Math.max(1, Math.min(24, o.get("paddingY").getAsInt()));
                    if (o.has("margin")) m.margin = Math.max(0, Math.min(16, o.get("margin").getAsInt())); if (o.has("blurRadius")) m.blurRadius = Math.max(0, Math.min(30, o.get("blurRadius").getAsInt()));
                    if (o.has("bg")) m.bg = o.get("bg").getAsBoolean(); if (o.has("border")) m.border = o.get("border").getAsBoolean();
                    if (o.has("chroma")) m.chroma = o.get("chroma").getAsBoolean(); if (o.has("chromaSpeed")) m.chromaSpeed = o.get("chromaSpeed").getAsDouble();
                    if (o.has("chromaSat")) m.chromaSat = o.get("chromaSat").getAsDouble(); if (o.has("chromaAngle")) m.chromaAngle = o.get("chromaAngle").getAsDouble();
                    if (o.has("shadow")) m.shadow = o.get("shadow").getAsBoolean(); if (o.has("color")) m.color = o.get("color").getAsString();
                    if (o.has("bgColor")) m.bgColor = o.get("bgColor").getAsString(); if (o.has("borderColor")) m.borderColor = o.get("borderColor").getAsString();
                    if (o.has("borderColor2")) m.borderColor2 = o.get("borderColor2").getAsString(); if (o.has("anchor")) m.anchor = o.get("anchor").getAsString();
                    if (o.has("letterSpacing")) m.letterSpacing = o.get("letterSpacing").getAsInt(); if (o.has("prefix")) m.prefix = o.get("prefix").getAsString();
                    if (o.has("suffix")) m.suffix = o.get("suffix").getAsString(); if (o.has("bracketStyle")) m.bracketStyle = o.get("bracketStyle").getAsString();
                    if (o.has("customText")) m.customText = o.get("customText").getAsString();
                    if (o.has("hideInF1")) m.hideInF1 = o.get("hideInF1").getAsBoolean(); if (o.has("hideInChat")) m.hideInChat = o.get("hideInChat").getAsBoolean();
                    if (o.has("hideInInventory")) m.hideInInventory = o.get("hideInInventory").getAsBoolean(); if (o.has("hideInF3")) m.hideInF3 = o.get("hideInF3").getAsBoolean();
                    if (m.optId != null && options.containsKey(m.optId)) m.enabled = getBool(m.optId, m.enabled);
                    hudModules.put(e.getKey(), m);
                }
            }
            if (!options.containsKey("ui_anim_preset")) {
                String oldM = getString("ui_menu_anim_mode", "");
                String oldB = getString("ui_bar_anim_mode", "");
                options.put("ui_anim_preset", new JsonPrimitive(("off".equalsIgnoreCase(oldM) && "off".equalsIgnoreCase(oldB)) ? "minimal" : "smooth"));
            }
            options.remove("ui_menu_anim_mode");
            options.remove("ui_bar_anim_mode");
            options.remove("ui_anim_curve");
            options.remove("ui_sidebar_anim");
            options.remove("ui_scroll_blur_strength");
            if ("ios".equalsIgnoreCase(getString("ui_switch_style", "pill"))) options.put("ui_switch_style", new JsonPrimitive("pill")); options.put("ui_menu_layout", new JsonPrimitive("aetheria")); menuKey = getString("ctl_menu_key", menuKey); refreshHotCache();
        } catch (Exception ignored) {}
    }

    public synchronized void save() {
        if (configPath == null) return;
        updatedAt = System.currentTimeMillis(); menuKey = getString("ctl_menu_key", menuKey);
        snapshotActiveProfile();
        JsonObject root = new JsonObject();
        root.addProperty("schemaVersion", Integer.valueOf(2)); root.addProperty("updatedAt", Long.valueOf(updatedAt));
        root.addProperty("menuKey", menuKey); root.addProperty("activeProfile", activeProfile);
        root.addProperty("activeAccountId", activeAccountId); root.addProperty("selectedServerIndex", Integer.valueOf(selectedServerIndex));

        root.add("titleWidgets", writeWidgetMap(titleWidgets));
        root.add("pauseWidgets", writeWidgetMap(pauseWidgets));

        JsonObject profObj = new JsonObject();
        for (Map.Entry<String, JsonObject> e : savedProfiles.entrySet()) profObj.add(e.getKey(), e.getValue());
        root.add("savedProfiles", profObj);

        JsonArray srvArr = new JsonArray();
        for (ServerEntry s : savedServers) {
            JsonObject so = new JsonObject();
            so.addProperty("id", s.id); so.addProperty("name", s.name); so.addProperty("address", s.address);
            so.addProperty("pinned", Boolean.valueOf(s.pinned));
            srvArr.add(so);
        }
        root.add("savedServers", srvArr);
        JsonArray rdArr = new JsonArray(); for (String rip : recentDirectIps) rdArr.add(new JsonPrimitive(rip)); root.add("recentDirectIps", rdArr);

        JsonObject mods = new JsonObject();
        for (Map.Entry<String, HudModule> e : hudModules.entrySet()) {
            HudModule m = e.getValue(); if (m.optId != null) m.enabled = getBool(m.optId, m.enabled);
            JsonObject o = new JsonObject();
            o.addProperty("label", m.label); o.addProperty("category", m.category); if (m.optId != null) o.addProperty("optId", m.optId);
            o.addProperty("enabled", Boolean.valueOf(m.enabled)); o.addProperty("favorite", Boolean.valueOf(m.favorite));
            o.addProperty("x", Double.valueOf(Math.round(m.x * 1000.0) / 1000.0)); o.addProperty("y", Double.valueOf(Math.round(m.y * 1000.0) / 1000.0));
            o.addProperty("width", Integer.valueOf(m.width)); o.addProperty("height", Integer.valueOf(m.height));
            o.addProperty("scale", Double.valueOf(Math.round(m.scale * 100.0) / 100.0)); o.addProperty("opacity", Double.valueOf(Math.round(m.opacity * 100.0) / 100.0));
            o.addProperty("textOpacity", Double.valueOf(Math.round(m.textOpacity * 100.0) / 100.0)); o.addProperty("borderRadius", Integer.valueOf(m.borderRadius));
            o.addProperty("borderWidth", Integer.valueOf(m.borderWidth)); o.addProperty("borderStyle", m.borderStyle);
            o.addProperty("paddingX", Integer.valueOf(m.paddingX)); o.addProperty("paddingY", Integer.valueOf(m.paddingY));
            o.addProperty("margin", Integer.valueOf(m.margin)); o.addProperty("blurRadius", Integer.valueOf(m.blurRadius));
            o.addProperty("bg", Boolean.valueOf(m.bg)); o.addProperty("border", Boolean.valueOf(m.border));
            o.addProperty("chroma", Boolean.valueOf(m.chroma)); o.addProperty("chromaSpeed", Double.valueOf(m.chromaSpeed));
            o.addProperty("chromaSat", Double.valueOf(m.chromaSat)); o.addProperty("chromaAngle", Double.valueOf(m.chromaAngle));
            o.addProperty("shadow", Boolean.valueOf(m.shadow)); o.addProperty("color", m.color); o.addProperty("bgColor", m.bgColor);
            o.addProperty("borderColor", m.borderColor); o.addProperty("borderColor2", m.borderColor2); o.addProperty("anchor", m.anchor);
            o.addProperty("letterSpacing", Integer.valueOf(m.letterSpacing)); o.addProperty("prefix", m.prefix); o.addProperty("suffix", m.suffix);
            o.addProperty("bracketStyle", m.bracketStyle); o.addProperty("customText", m.customText);
            o.addProperty("hideInF1", Boolean.valueOf(m.hideInF1)); o.addProperty("hideInChat", Boolean.valueOf(m.hideInChat));
            o.addProperty("hideInInventory", Boolean.valueOf(m.hideInInventory)); o.addProperty("hideInF3", Boolean.valueOf(m.hideInF3));
            mods.add(e.getKey(), o);
        }
        root.add("hudModules", mods);

        JsonArray accArr = new JsonArray();
        for (AccountEntry a : accounts) {
            JsonObject ao = new JsonObject(); ao.addProperty("id", a.id); ao.addProperty("name", a.name); ao.addProperty("type", a.type);
            ao.addProperty("tag", a.tag); ao.addProperty("uuid", a.uuid); ao.addProperty("pinned", Boolean.valueOf(a.pinned));
            if (a.accessToken != null && !a.accessToken.isEmpty()) ao.addProperty("accessToken", a.accessToken);
            if (a.refreshToken != null && !a.refreshToken.isEmpty()) ao.addProperty("refreshToken", a.refreshToken);
            if (a.expiresAt > 0L) ao.addProperty("expiresAt", Long.valueOf(a.expiresAt));
            if (a.oauthClientId != null && !a.oauthClientId.isEmpty()) ao.addProperty("oauthClientId", a.oauthClientId);
            if (a.skinUsername != null && !a.skinUsername.isEmpty()) ao.addProperty("skinUsername", a.skinUsername);
            if (a.skinFileB64 != null && !a.skinFileB64.isEmpty()) ao.addProperty("skinFileB64", a.skinFileB64);
            if (a.skinSlim) ao.addProperty("skinSlim", Boolean.TRUE);
            accArr.add(ao);
        }
        root.add("accounts", accArr);

        JsonArray wpArr = new JsonArray();
        for (Waypoint w : waypoints) {
            JsonObject wo = new JsonObject(); wo.addProperty("id", w.id); wo.addProperty("name", w.name);
            wo.addProperty("x", Integer.valueOf(w.x)); wo.addProperty("y", Integer.valueOf(w.y)); wo.addProperty("z", Integer.valueOf(w.z));
            wo.addProperty("dimension", w.dimension); wo.addProperty("group", (w.group == null || w.group.isEmpty()) ? "Default" : w.group); wo.addProperty("worldId", w.worldId == null ? "global" : w.worldId);
            wo.addProperty("color", w.color); wo.addProperty("style", w.style == null ? "global" : w.style);
            wo.addProperty("borderRadius", Integer.valueOf(w.borderRadius)); wo.addProperty("scale", Double.valueOf(Math.round(w.scale * 100.0) / 100.0));
            wo.addProperty("enabled", Boolean.valueOf(w.enabled)); wo.addProperty("hideCoords", Boolean.valueOf(w.hideCoords));
            wpArr.add(wo);
        }
        root.add("waypoints", wpArr);

        JsonArray lootArr = new JsonArray();
        for (String s : lootedStructures) lootArr.add(new JsonPrimitive(s));
        root.add("lootedStructures", lootArr);

        JsonArray visArr = new JsonArray();
        for (String s : visitedStructures) visArr.add(new JsonPrimitive(s));
        root.add("visitedStructures", visArr);

        JsonObject wsObj = new JsonObject();
        for (Map.Entry<String, String> e : worldSeeds.entrySet()) wsObj.addProperty(e.getKey(), e.getValue());
        root.add("worldSeeds", wsObj);

        JsonObject wpObj = new JsonObject();
        for (Map.Entry<String, String> e : worldProfiles.entrySet()) wpObj.addProperty(e.getKey(), e.getValue());
        root.add("worldProfiles", wpObj);

        JsonObject opts = new JsonObject();
        for (Map.Entry<String, JsonElement> e : options.entrySet()) opts.add(e.getKey(), e.getValue());
        root.add("options", opts);

        try {
            Files.createDirectories(configPath.getParent());
            Files.write(configPath, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
            lastFileMtimeMs = Files.getLastModifiedTime(configPath).toMillis();
        } catch (IOException ignored) {}
    }

    public boolean getBool(String id, boolean def) { JsonElement el = options.get(id); return (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isBoolean()) ? el.getAsBoolean() : def; }
    public double getDouble(String id, double def) { JsonElement el = options.get(id); return (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) ? el.getAsDouble() : def; }
    public String getString(String id, String def) { JsonElement el = options.get(id); return (el != null && el.isJsonPrimitive()) ? el.getAsString() : def; }
    public void setOptionLive(String id, Object val) {
        options.put(id, GSON.toJsonTree(val)); refreshHotCache();
        for (HudModule m : hudModules.values()) if (id.equals(m.optId) && val instanceof Boolean) m.enabled = ((Boolean) val).booleanValue();
    }
    public void setOption(String id, Object val) {
        setOptionLive(id, val);
        if (getBool("profile_auto_world", true) && ClientState.getCurrentWorldKey() != null && !"global".equals(ClientState.getCurrentWorldKey())) { worldProfiles.put(ClientState.getCurrentWorldKey(), activeProfile); }
        save();
    }
    public void toggleModule(HudModule m) { m.enabled = !m.enabled; if (m.optId != null) options.put(m.optId, new JsonPrimitive(Boolean.valueOf(m.enabled))); save(); }
    public double getZoomFactor() { return Math.max(1.5, getDouble("cam_zoom_fac", 4.0)); }
    public void resetLayout() { Map<String, JsonElement> kept = new LinkedHashMap<String, JsonElement>(options); initDefaults(); options.putAll(kept); snapshotActiveProfile(); save(); }
    public void resetAll() { options.clear(); waypoints.clear(); savedServers.clear(); savedProfiles.clear(); ensureDefaultServers(); lootedStructures.clear(); visitedStructures.clear(); worldSeeds.clear(); worldProfiles.clear(); resetTitleLayout(); resetPauseLayout(); initDefaults(); refreshHotCache(); save(); }
}