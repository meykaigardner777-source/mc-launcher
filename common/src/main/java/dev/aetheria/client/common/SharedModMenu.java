package dev.aetheria.client.common;

import java.util.*;

public class SharedModMenu {
    public interface Actions {
        void openHudEditor();
        default void openWorldMap() {}
        default void openTitleEditor() {}
        default void openPauseEditor() {}
        void closeMenu();
    }

    private static final class ModEntry {
        final String id, name, category, desc;
        ModEntry(String id, String name, String category, String desc) { this.id = id; this.name = name; this.category = category; this.desc = desc; }
    }

    private static final Set<String> REAL_HUDS = new HashSet<String>(Arrays.asList(
        "fps", "frametime_graph", "ram_usage", "cpu_load", "ping", "ping_graph", "server_tps", "packet_counter",
        "session", "total_playtime", "clock", "stopwatch", "countdown", "gc_monitor", "chunk_updates", "entity_counter",
        "cps", "cps_graph", "keystrokes", "mouse_visualizer", "combo", "reach", "hit_accuracy", "sprint_reset",
        "target_hud", "armor", "durability", "potions", "potion_count", "heal_count", "arrow_count", "totem_count",
        "kill_counter", "pearl_cd", "shield_cd", "pvp_supplies", "attack_charge", "togglesprint", "speedometer",
        "coords", "chunk_coords", "compass", "biome", "light_level", "slime_chunk", "day_count", "moon_phase",
        "weather", "minimap", "waypoints", "spawn_dist", "death_loc", "y_alert", "saturation", "oxygen",
        "elytra_guide", "villager_timer", "waila_block", "waila_entity", "inv_space", "mini_inventory",
        "server_ip", "player_count", "bw_resources", "uhc_border", "scoreboard",
        "paperdoll", "zoom_indicator", "gamma_level", "fov_indicator", "watermark", "low_hp_vignette", "hotbar", "speedrun_splits", "pickup_feed", "chat_mentions", "music_player", "music_lyrics"
    ));

    private static final Set<String> TWEAK_IDS = new HashSet<String>(Arrays.asList(
        "ambient_fx", "quick_wheel", "nametags", "shulker_tips", "damage_numbers", "music_player_mod", "inv_scale", "block_break", "block_outline", "hitboxes", "hit_color", "totem_mod", "hit_kill_fx", "bossbar_mod",
        "low_fire", "low_shield", "viewmodel", "particles", "world_env", "view_bobbing",
        "hurtcam", "fov_mod", "fullbright", "zoom", "freelook", "crosshair", "chat_mod", "low_hp_vignette"
    ));

    private static final List<ModEntry> ALL_MODS = new ArrayList<ModEntry>();
    private static boolean initialized = false;

    private static void ensureMods() {
        if (initialized) return;
        initialized = true;
        ALL_MODS.add(new ModEntry("quick_wheel", "Menu Wheel", "utility", "Radial quick-action wheel, 4-12 slices, styles & macros"));
        ALL_MODS.add(new ModEntry("shulker_tips", "Shulker Tooltips", "utility", "Visual 9x3 & smart item previews inside Shulker Boxes"));
        ALL_MODS.add(new ModEntry("damage_numbers", "Damage Numbers", "pvp", "Floating pop-out damage, crit & healing numbers"));
        ALL_MODS.add(new ModEntry("music_player_mod", "Music & Lyrics", "visuals", "Spotify/System & local player, spectrum visualizer & synced lyrics"));
        ALL_MODS.add(new ModEntry("nametags", "Nametags & Privacy", "visuals", "Clean nametag styling, fake nick, hidden tags & skin hider"));
        ALL_MODS.add(new ModEntry("inv_scale", "Inventory Scale", "utility", "Resize inventory, chest & crafting GUIs (0.60x - 1.40x)"));
        ALL_MODS.add(new ModEntry("totem_mod", "Totem Display", "pvp", "Small in-hand totem & custom totem pop particles"));
                ALL_MODS.add(new ModEntry("hit_kill_fx", "Combat Effects", "pvp", "Melee hit audio, elimination effects & screen flash"));
        ALL_MODS.add(new ModEntry("bossbar_mod", "Bossbar & Actionbar", "visuals", "Hide, scale & reposition vanilla Bossbar and Actionbar"));
        ALL_MODS.add(new ModEntry("crosshair", "Crosshair", "utility", "Dynamic shapes, pixel editor & attack indicator"));
        ALL_MODS.add(new ModEntry("zoom", "Optical Zoom", "utility", "Scroll-wheel zoom, easing & Any-Key bind"));
        ALL_MODS.add(new ModEntry("freelook", "FreeLook 360", "utility", "Detached 360-degree camera & Any-Key bind"));
        ALL_MODS.add(new ModEntry("fullbright", "Fullbright", "utility", "Clean max brightness + quick toggle keybind"));
        ALL_MODS.add(new ModEntry("fov_mod", "FOV Modifier", "utility", "Disable dynamic FOV, sprint/bow zoom & intensity"));
        ALL_MODS.add(new ModEntry("hurtcam", "Damage Shake", "utility", "Disable or reduce damage camera shake"));
        ALL_MODS.add(new ModEntry("view_bobbing", "Minimal View Bobbing", "visuals", "Reduce/disable screen shake while keeping hand sway"));
        ALL_MODS.add(new ModEntry("low_fire", "Low Fire", "utility", "Lower first-person flame height with POV preview"));
        ALL_MODS.add(new ModEntry("low_shield", "Low Shield", "pvp", "Shrink or lower first-person shield with preview"));
        ALL_MODS.add(new ModEntry("viewmodel", "Hand / Viewmodel", "visuals", "Adjust hand & item positions + Small Totem"));
        ALL_MODS.add(new ModEntry("hit_color", "Damage Tint", "pvp", "Custom damage tint & chroma flash on hit targets"));
        ALL_MODS.add(new ModEntry("hitboxes", "Entity Bounds", "pvp", "Customizable 3D hitboxes, eye line & live preview"));
        ALL_MODS.add(new ModEntry("block_break", "Block Break FX", "visuals", "5 custom 3D block breaking animations + preview"));
        ALL_MODS.add(new ModEntry("block_outline", "Block Outline", "visuals", "Custom wireframe & fill on targeted block"));
        ALL_MODS.add(new ModEntry("skybox", "Sky Studio", "visuals", "Custom day/sunset/night sky, aurora, End sky & 360 preview"));
        ALL_MODS.add(new ModEntry("ambient_fx", "World Ambience", "visuals", "Falling leaves, wind rain & splashes, boat waves, fireflies & birds"));
        ALL_MODS.add(new ModEntry("world_env", "Time & Weather", "visuals", "Client sky time, weather, fog & overlay cleaners"));
        ALL_MODS.add(new ModEntry("particles", "Particles", "pvp", "Crit hit multiplier & clutter particle filters"));
        ALL_MODS.add(new ModEntry("chat_mod", "Chat & Coords", "utility", "Compact dupes, timestamps, mentions & WP picker"));
        for (ClientConfig.HudModule m : ClientConfig.get().hudModules.values()) {
            if (REAL_HUDS.contains(m.id)) ALL_MODS.add(new ModEntry(m.id, m.label, m.category, m.desc));
        }
    }

    private static final String[] SWATCHES = {"#ffffff","#ff3333","#09090b","#27272a","#a1a1aa","#22d3ee","#10b981","#a855f7","#f43f5e","#f59e0b"};
    private static final String[] WP_STYLES = {"lunar", "block", "dot", "beacon"};
    private static final String[] MINIMAP_SHAPES = {"circle", "square"};
    private static final String[] SKY_STAR_SHAPES = {"vanilla", "square", "diamond", "cross", "starburst", "circle", "mixed"};
    private static final String[] SKY_STAR_COL_MODES = {"white", "realistic", "custom", "chroma"};
    private static final String[] SKY_MOON_PHASES = {"vanilla", "full", "waning", "quarter", "crescent", "new"};
    private static final String[] SKY_PLANET_STYLES = {"mc_square", "pixel_art", "minimal"};
    private static final String[] SKY_GALAXY_STYLES = {"pixel_nebula", "stardust", "void_rift"};
    private static final String[] SKY_AURORA_STYLES = {"pixel_curtain", "vertical_beams", "horizon_ribbon"};
    private static final String[] CLOUD_STYLES = {"realistic", "warm_gold", "cyber_aurora", "cotton_candy"};
    private static final String[] HIT_SOUND_TYPES = {"orb", "anvil", "bell", "amethyst", "click"};
    private static final String[] KILL_EFFECT_TYPES = {"none", "lightning", "sculk", "blood", "explosion", "void_implosion", "inferno", "frost_shatter", "sparkle"};
    private static final String[] KILL_SOUND_TYPES = {"ding", "orb", "levelup", "anvil", "bell", "amethyst"};
    private static final String[] WHEEL_ACTIONS = {"fullbright", "quick_wp", "worldmap", "cycle_prof", "music_play_pause", "music_next", "music_prev", "music_lyrics", "shulker_tip", "dmg_nums", "nametags", "light_overlay", "chunk_borders", "meteor", "mod_menu", "hud_editor", "waypoints", "skybox", "clouds", "togglesprint", "freelook", "hitboxes", "block_outline", "macro_1", "macro_2", "macro_3", "none"};
    private static final String[] WHEEL_SLICE_COUNTS = {"4", "6", "8", "10", "12"};
    private static final String[] WHEEL_STYLES = {"glass_pills", "radial_ring", "compact_icons", "neon_hex"};
    private static final String[] SHULKER_MODES = {"smart", "grid", "compact"};
    private static final String[] DMG_STYLES = {"bold_pop", "clean_pill", "arcade"};
    private static final String[] MUSIC_SOURCES = {"auto", "smtc", "local"};
    private static final String[] MUSIC_VIZ_STYLES = {"bars", "mirror", "wave", "dots", "off"};
    private static final String[] LYRIC_ANIMS = {"karaoke", "glide", "typewriter", "pop", "fade"};
    private static final String[] LYRIC_LINES = {"1", "3", "5"};
    private static final String[] LYRIC_ALIGNS = {"center", "left", "right"};
    private static final String[] WP_EDIT_STYLES = {"global", "lunar", "block", "dot", "beacon"};
    private static final String[] WP_DIMS = {"minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"};
    private static final String[] WP_NAME_PRESETS = {"Base", "Home", "Portal", "Farm", "Raid", "End", "Stronghold", "Village"};
    private static final String[] BB_STYLES = {"shrink", "expand", "rise", "slide_down", "pulse"};
    private static final String[] HB_COLOR_MODES = {"single", "chroma", "by_type"};
    private static final String[] HOTBAR_SEL_STYLES = {"pill", "underline", "box", "off"};
    private static final String[] TIME_MODES = {"vanilla", "day", "noon", "sunset", "night", "midnight"};
    private static final String[] WEATHER_MODES = {"vanilla", "clear", "rain", "thunder"};
    private static final String[] PANO_PRESETS = {"vanilla", "sunset", "midnight", "crimson", "emerald", "amethyst"};
    private static final String[] OW_TIME_PRESETS = {"day", "sunrise", "sunset", "night"};
    private static final String[] NETHER_BIOMES = {"crimson", "soul", "basalt", "warped"};
    private static final String[] END_THEMES = {"classic", "chorus", "ender"};
    private static final String[] ACC_FILTER_TAGS = {"All", "Main", "PvP", "SMP", "Alt", "Test"};
    private static final String[] ANCHORS = {"top-left","top-center","top-right","mid-left","center","mid-right","bottom-left","bottom-center","bottom-right"};
    private static final String[] BORDER_STYLES = {"solid", "dashed", "gradient"};
    private static final String[] BRACKETS = {"none", "square", "round", "angle", "curly"};
    private static final String[] XHAIR_STYLES = {"vanilla", "classic", "dot", "circle", "t_shape", "arrows", "x_cross", "custom"};
    private static final String[] TARGET_STYLES = {"same", "classic", "dot", "circle", "t_shape", "arrows", "x_cross", "custom"};
    private static final String[] ATK_IND_MODES = {"bar", "dot", "none"};
    private static final String[] SAT_STYLES = {"appleskin", "bar", "text"};
    private static final String[] POT_STYLES = {"vanilla_timer", "compact", "cards", "vanilla"};
    private static final String[] ARMOR_STYLES = {"hotbar_slots", "icons", "durability_bar", "horizontal", "text"};
    private static final String[] SWITCH_STYLES = {"pill", "checkbox"};

    private static final String[] SPEED_UNITS = {"bps", "kmh", "mph"};
    private static final String[] THEME_MODES = {"midnight", "obsidian", "slate", "cyber", "sakura", "emerald_glass", "crimson_dark"};
    private static final String[][] ACCENTS = {{"white","Obsidian"},{"crimson","Crimson"},{"cyan","Cyan"},{"emerald","Emerald"},{"amethyst","Amethyst"},{"amber","Amber"},{"lime","Lime"},{"rose","Rose"},{"cobalt","Cobalt"},{"mint","Mint"},{"gold","Gold"},{"custom","Custom"}};

    private String activeMenu = "all", editingModId = null, inspectorTab = "settings", settingsSubTab = "themes", ambientSubTab = "general", chatSubTab = "general", skySubTab = "presets", searchQuery = "", listeningKeyOptId = null, modTextFieldKey = "", modTextBuf = "";
    private String editingWaypointId = null, editingWpField = "", wpEditBuf = "";
    private String editingTitleWidgetId = null, editingPauseWidgetId = null, editingAccountId = null, titleTextBuf = "";
    private String skinUserInput = "";
    private boolean skinInputFocused = false;
    private String accountInput = "", msaInput = "", accTagFilter = "All", accStatusMsg = "", waypointNameInput = "", hoveredTooltip = null;
    private boolean searchFocused = false, accountInputFocused = false, msaInputFocused = false, waypointInputFocused = false, titleTextFocused = false, modTextInputFocused = false;
    private boolean onlyEnabledFilter = false, wpShowAllWorlds = false, seedInputFocused = false;
    private String seedInput = "";
    private boolean foldMods = false, foldScreens = false, foldSettings = false, editingTargetPixels = false, pixelMirrorX = true, pixelMirrorY = false;
    private final Set<String> foldedAccordions = new HashSet<String>();
    private final SharedScrollPhysics scrollPhys = new SharedScrollPhysics();
    private final SharedScrollPhysics sideScrollPhys = new SharedScrollPhysics();
    private final SharedScrollPhysics dropdownScroll = new SharedScrollPhysics();
    private String openDropdownKey = null, openDropdownCurrent = "", openDropdownTargetKind = "", openDropdownTargetId = "", openDropdownField = "";
    private String[] openDropdownValues = null, openDropdownLabels = null;
    private int openDropdownX = 0, openDropdownY = 0, openDropdownW = 140, openDropdownH = 20;
    private float dropdownOpenT = 0.0F;
    private float sideExpandT = 0.0F, sideNotchY = -1.0F, sideNotchVel = 0.0F, pageFadeT = 1.0F;
    private int lastUmx = -1, lastUmy = -1, lastSideX1 = 0, lastSideY1 = 0, lastSideX2 = 0, lastSideY2 = 0;
    private boolean hsBgPanelOpen = false, psCfgPanelOpen = false;
    private int maxScrollPx = 0, sliderX, sliderW, scrollTrackY = 0, scrollTrackH = 100, lastSw = 854, lastSh = 480, colorSqX, colorSqY, colorSqW, colorSqH, colorHueX, colorHueW, pxGridX, pxGridY;
    private double lastMy = 0;
    private final Map<String, Float> colorHueCache = new HashMap<String, Float>();
    private boolean pxPaintVal = true;
    private double dragMenuScale = 1.0;
    private final long openedNs = System.nanoTime();
    private long lastFrameNs = System.nanoTime();
    private float frameDt = 0.016F;
    private final Map<String, Float> hoverAnim = new HashMap<String, Float>();
    private String activeSliderId = null;
    private double sliderMin, sliderMax, sliderStep;
    private Actions hostActions = null;
    private UiBridge.UiDraw uiHostBridge = null;

    // Interactive Sky Studio preview state
    private float skyPrevYaw = 25.0F, skyPrevPitch = 22.0F;
    private int skyPrevTicks = 15200; // Default starry night / aurora view
    private boolean skyPrevEnd = false;
    private int skyPrevX, skyPrevY, skyPrevW, skyPrevH, skyTimeX, skyTimeW;
    private double skyDragStartMx, skyDragStartMy;
    private float skyDragStartYaw, skyDragStartPitch;
    private boolean skyDragMoved = false;
    private boolean hbPrevHover = false, hbPrevHit = false;
    private long killPrevTriggerMs = System.currentTimeMillis();
    private final List<float[]> skyPrevMeteors = new ArrayList<float[]>();

    // Unified Minimal / Smooth Animation Controllers
    private final SharedAnimationEngine.HoverScaleHelper hoverScale = new SharedAnimationEngine.HoverScaleHelper();
    private final SharedAnimationEngine.SlidingTabBar sideTabBar = new SharedAnimationEngine.SlidingTabBar(true);
    private final SharedAnimationEngine.SlidingTabBar topNavTabBar = new SharedAnimationEngine.SlidingTabBar(false);
    private final SharedAnimationEngine.SlidingTabBar subTabBar = new SharedAnimationEngine.SlidingTabBar(false);
    private final SharedAnimationEngine.SpringToggleController toggleCtrl = new SharedAnimationEngine.SpringToggleController();
    private final SharedAnimationEngine.FoldDownController foldDown = new SharedAnimationEngine.FoldDownController();
    private final SharedAnimationEngine.CardExpandTransition cardExpand = new SharedAnimationEngine.CardExpandTransition();
    private final SharedAnimationEngine.SmoothSliderController sliderCtrl = new SharedAnimationEngine.SmoothSliderController();
    private final SharedAnimationEngine.TextFieldGlowController inputGlow = new SharedAnimationEngine.TextFieldGlowController();
    private final SharedAnimationEngine.ElasticGlideState pageGlide = new SharedAnimationEngine.ElasticGlideState();
    private final Map<String, Integer> stripPrevIdx = new HashMap<String, Integer>();
    private int lastCatIdx = 0;
    private final SharedCommandPalette cmdPalette = new SharedCommandPalette();
    private final SharedQuickWheel wheelPreviewInst = new SharedQuickWheel();

    public SharedModMenu() { this(null, "all"); }
    public SharedModMenu(String initialModId) { this(initialModId, "all"); }
    public SharedModMenu(String initialModId, String initialTab) {
        ensureMods();
        this.editingModId = initialModId;
        if (initialTab != null && !initialTab.isEmpty()) this.activeMenu = initialTab;
        if ("skybox".equals(initialModId)) { this.editingModId = null; this.activeMenu = "skybox"; }
        foldDown.trigger();
    }

    private SharedCommandPalette.Host cmdHost() {
        return new SharedCommandPalette.Host() {
            @Override public void openModConfig(String modId) {
                if ("skybox".equals(modId)) { clearSubEdits(); activeMenu = "skybox"; resetScroll(); }
                else { editingModId = modId; editingWaypointId = null; editingTitleWidgetId = null; editingPauseWidgetId = null; editingAccountId = null; skinInputFocused = false; resetScroll(); }
            }
            @Override public void openMenuTab(String tab, String subTab) {
                clearSubEdits(); activeMenu = tab;
                if (subTab != null && !subTab.isEmpty()) settingsSubTab = subTab;
                resetScroll();
            }
            @Override public void openHudEditor() { if (hostActions != null) hostActions.openHudEditor(); }
            @Override public void openWorldMap() { if (hostActions != null) hostActions.openWorldMap(); }
            @Override public void openTitleEditor() { if (hostActions != null) hostActions.openTitleEditor(); }
            @Override public void openPauseEditor() { if (hostActions != null) hostActions.openPauseEditor(); }
            @Override public void closeAll() { if (hostActions != null) hostActions.closeMenu(); }
        };
    }

    public void render(UiBridge.UiDraw g, int sw, int sh, int mx, int my) {
        ensureMods(); hoveredTooltip = null; this.uiHostBridge = g; this.lastSw = Math.max(1, sw); this.lastSh = Math.max(1, sh);
        long now = System.nanoTime(); frameDt = Math.min(0.05F, Math.max(0.001F, (now - lastFrameNs) / 1_000_000_000.0F)); lastFrameNs = now;
        ClientConfig cfg = ClientConfig.get(); boolean anim = cfg.getBool("ui_animations", true);
        float mult = SharedAnimationEngine.animSpeed();
        scrollPhys.step(frameDt * Math.max(0.65F, mult * 0.85F), anim && cfg.cachedScrollPhysics);
        sideScrollPhys.step(frameDt * Math.max(0.65F, mult * 0.85F), anim && cfg.cachedScrollPhysics);
        dropdownScroll.step(frameDt * Math.max(0.65F, mult * 0.85F), anim && cfg.cachedScrollPhysics);
        if (openDropdownKey != null) {
            dropdownOpenT = anim ? Math.min(1.0F, dropdownOpenT + frameDt * 18.0F * mult) : 1.0F;
        } else {
            dropdownOpenT = 0.0F;
        }
        if (anim && pageFadeT < 1.0F) pageFadeT = Math.min(1.0F, pageFadeT + frameDt * 7.0F * mult); else if (!anim) pageFadeT = 1.0F;

        toggleCtrl.stepAll(frameDt);
        cardExpand.step(frameDt);
        pageGlide.step(frameDt);

        for (int i = skyPrevMeteors.size() - 1; i >= 0; i--) {
            float[] m = skyPrevMeteors.get(i);
            m[0] += m[2] * frameDt; m[1] += m[3] * frameDt; m[4] += frameDt;
            if (m[4] >= m[5]) skyPrevMeteors.remove(i);
        }

        float openT = anim ? Math.min(1.0F, ((now - openedNs) / 150_000_000.0F) * mult) : 1.0F;
        float ease = 1.0F - (float) Math.pow(1.0F - openT, 3);
        double menuScale = Math.max(0.70, Math.min(1.45, cfg.getDouble("ui_menu_scale", 1.0)));
        float scale = (float) menuScale;
        int umx = (int) Math.round((mx - sw / 2.0) / Math.max(0.5, scale) + sw / 2.0);
        int umy = (int) Math.round((my - sh / 2.0) / Math.max(0.5, scale) + sh / 2.0);
        lastUmx = umx; lastUmy = umy;
        int baseTintRgb = ClientState.getThemePanelRgb();
        double tStr = Math.max(0.0, Math.min(1.0, cfg.getDouble("ui_menu_tint_strength", 0.0)));
        if (tStr > 0.01) baseTintRgb = ClientState.lerpColor(baseTintRgb, ClientState.parseHexColor(cfg.getString("ui_menu_bg_tint", "#101626"), baseTintRgb), (float) tStr);
        double bDim = Math.max(0.0, Math.min(0.85, cfg.getDouble("ui_menu_backdrop_dim", 0.42)));
        int bdCol = tStr > 0.01 ? ClientState.lerpColor(0xFF000000, baseTintRgb, (float) (tStr * 0.45)) : 0xFF000000;
        if (cfg.getBool("ui_menu_blur", true)) g.blurBackground();
        g.fill(0, 0, sw, sh, ClientState.withAlpha(bdCol, Math.round((float) (bDim * 255.0) * ease)));
        if (Math.abs(scale - 1.0F) > 0.002F) { g.pushTransform((sw / 2.0F) * (1.0F - scale), (sh / 2.0F) * (1.0F - scale), scale); handleFrame(g, sw, sh, umx, umy, false, hostActions); g.popTransform(); }
        else handleFrame(g, sw, sh, umx, umy, false, hostActions);
        if (SharedChatFeatures.isShareModalOpen()) { SharedChatFeatures.renderShareModal(g, null, sw, sh, mx, my); return; }
        cmdPalette.render(g, sw, sh, mx, my, cmdHost());
        if (hoveredTooltip != null && !hoveredTooltip.isEmpty() && cfg.getBool("ui_tooltips", true) && !cmdPalette.isOpen()) {
            int tw = g.textWidth(hoveredTooltip) + 14, tx = Math.max(6, Math.min(sw - tw - 6, mx + 10)), ty = Math.max(6, Math.min(sh - 22, my + 14));
            g.drawGlassCard(tx, ty, tw, 16, 6, 0xF2121218, ClientState.getThemeBorder()); g.text(hoveredTooltip, tx + 7, ty + 4, ClientState.UI_TEXT, false);
        }
    }

    public boolean mouseClicked(UiBridge.UiDraw g, int sw, int sh, double mx, double my, Actions actions) {
        if (cmdPalette.isOpen()) return cmdPalette.mouseClicked(g, sw, sh, mx, my, cmdHost());
        if (SharedChatFeatures.isShareModalOpen()) return SharedChatFeatures.mouseClickedShareModal(g, null, sw, sh, mx, my, 0);
        this.hostActions = actions; this.uiHostBridge = g; this.lastSw = Math.max(1, sw); this.lastSh = Math.max(1, sh);
        double ms = Math.max(0.70, Math.min(1.45, ClientConfig.get().getDouble("ui_menu_scale", 1.0)));
        this.dragMenuScale = ms;
        int umx = (int) Math.round((mx - sw / 2.0) / ms + sw / 2.0);
        int umy = (int) Math.round((my - sh / 2.0) / ms + sh / 2.0);
        return handleFrame(g, sw, sh, umx, umy, true, actions);
    }
    public boolean mouseDragged(double mx) { return mouseDragged(mx, lastMy); }
    public boolean mouseDragged(double mx, double my) {
        this.lastMy = my;
        if (activeSliderId == null) return false;
        double ms = Math.max(0.70, Math.min(1.45, dragMenuScale));
        int umx = (int) Math.round((mx - lastSw / 2.0) / ms + lastSw / 2.0);
        int umy = (int) Math.round((my - lastSh / 2.0) / ms + lastSh / 2.0);
        if ("sky_prev_dome".equals(activeSliderId)) {
            if (Math.hypot(umx - skyDragStartMx, umy - skyDragStartMy) > 3.0) skyDragMoved = true;
            skyPrevYaw = (float) ((skyDragStartYaw + (umx - skyDragStartMx) * 0.65) % 360.0);
            skyPrevPitch = (float) Math.max(-12.0, Math.min(72.0, skyDragStartPitch - (umy - skyDragStartMy) * 0.45));
            return true;
        }
        if ("sky_prev_time".equals(activeSliderId)) {
            double pct = Math.max(0.0, Math.min(1.0, (umx - skyTimeX) / (double) Math.max(1, skyTimeW)));
            skyPrevTicks = (int) Math.round(pct * 24000.0);
            return true;
        }
        if (activeSliderId.startsWith("hsb_sq:")) { applyColorSquare(activeSliderId.substring(7), umx, (int) Math.round(my)); return true; }
        if (activeSliderId.startsWith("hsb_hue:")) { applyColorHue(activeSliderId.substring(8), umx); return true; }
        if ("px_paint".equals(activeSliderId)) { applyCrosshairPaintDrag(umx, (int) Math.round(my)); return true; }
        if ("scroll_bar".equals(activeSliderId)) { scrollPhys.setDragNormalized((umy - scrollTrackY) / (double) Math.max(1, scrollTrackH)); return true; }
        applySliderValue(activeSliderId, umx, true);
        return true;
    }
    public boolean mouseReleased() {
        scrollPhys.endDrag();
        if ("sky_prev_dome".equals(activeSliderId)) {
            if (!skyDragMoved) spawnPreviewMeteorAt(skyPrevW * 0.35F, skyPrevH * 0.25F);
            activeSliderId = null;
            return true;
        }
        if (activeSliderId != null) { activeSliderId = null; ClientConfig.get().save(); return true; }
        return false;
    }
    public boolean mouseScrolled(double scrollY) {
        if (cmdPalette.isOpen()) return cmdPalette.mouseScrolled(scrollY);
        if (SharedChatFeatures.isShareModalOpen()) return SharedChatFeatures.mouseScrolledShareModal(scrollY);
        if (scrollY == 0) return false;
        boolean animScroll = ClientConfig.get().cachedScrollPhysics && ClientConfig.get().cachedUiAnims;
        if (lastUmx >= lastSideX1 && lastUmx <= lastSideX2 && lastUmy >= lastSideY1 && lastUmy <= lastSideY2 && sideScrollPhys.maxScroll() > 0.5F) {
            sideScrollPhys.onWheel(scrollY, animScroll);
            return true;
        }
        scrollPhys.onWheel(scrollY, animScroll);
        return true;
    }

    private void spawnPreviewMeteorAt(float rx, float ry) {
        float vx = 95.0F + (float) Math.random() * 60.0F;
        float vy = 32.0F + (float) Math.random() * 26.0F;
        skyPrevMeteors.add(new float[]{rx, ry, vx, vy, 0.0F, 0.75F});
        if (uiHostBridge != null) uiHostBridge.spawnPreviewMeteor();
    }

    private void commitWpField() {
        if (editingWaypointId == null || editingWpField.isEmpty()) return;
        ClientConfig.Waypoint wp = findWaypoint(editingWaypointId);
        if (wp != null) {
            try {
                if ("name".equals(editingWpField)) { if (!wpEditBuf.trim().isEmpty()) wp.name = wpEditBuf.trim(); }
                else if ("x".equals(editingWpField)) wp.x = Integer.parseInt(wpEditBuf.trim());
                else if ("y".equals(editingWpField)) wp.y = Integer.parseInt(wpEditBuf.trim());
                else if ("z".equals(editingWpField)) wp.z = Integer.parseInt(wpEditBuf.trim());
                ClientConfig.get().save();
            } catch (Exception ignored) {}
        }
        editingWpField = ""; wpEditBuf = "";
    }

    private ClientConfig.TitleWidget activeEditingWidget() {
        if (editingTitleWidgetId != null) return ClientConfig.get().titleWidgets.get(editingTitleWidgetId);
        if (editingPauseWidgetId != null) return ClientConfig.get().pauseWidgets.get(editingPauseWidgetId);
        return null;
    }

    public boolean keyPressedCode(int keyCode) { return keyPressedCode(keyCode, false); }
    public boolean keyPressedCode(int keyCode, boolean ctrlDown) {
        if (listeningKeyOptId == null && (ctrlDown && ClientState.isKey(keyCode, "K", 75))) {
            cmdPalette.toggle();
            return true;
        }
        if (cmdPalette.isOpen()) {
            return cmdPalette.keyPressed(keyCode, ctrlDown, uiHostBridge, cmdHost());
        }
        if (SharedChatFeatures.isShareModalOpen()) {
            return SharedChatFeatures.keyPressedShareModal(ClientState.isKey(keyCode, "BACKSPACE", 259), ClientState.isKey(keyCode, "ESCAPE", 256), ClientState.isKey(keyCode, "ENTER", 257) || ClientState.isKey(keyCode, "KP_ENTER", 335), uiHostBridge);
        }
        if (ctrlDown && listeningKeyOptId == null) {
            if (ClientState.isKey(keyCode, "V", 86) && uiHostBridge != null) {
                String clip = uiHostBridge.clipboardText();
                if (clip != null && !clip.isEmpty()) {
                    for (int i = 0; i < clip.length(); i++) charTyped(clip.charAt(i));
                    return true;
                }
            }
            if (ClientState.isKey(keyCode, "BACKSPACE", 259)) {
                if (searchFocused) { searchQuery = ClientState.deleteLastWord(searchQuery); resetScroll(); return true; }
                if (seedInputFocused) { seedInput = ClientState.deleteLastWord(seedInput); return true; }
                if (accountInputFocused) { accountInput = ClientState.deleteLastWord(accountInput); return true; }
                if (msaInputFocused) { msaInput = ClientState.deleteLastWord(msaInput); return true; }
                if (waypointInputFocused) { waypointNameInput = ClientState.deleteLastWord(waypointNameInput); return true; }
                if (titleTextFocused) { titleTextBuf = ClientState.deleteLastWord(titleTextBuf); return true; }
                if (skinInputFocused) { skinUserInput = ClientState.deleteLastWord(skinUserInput); return true; }
                if (modTextInputFocused) { modTextBuf = ClientState.deleteLastWord(modTextBuf); commitModTextFieldSilent(); return true; }
            }
            if (ClientState.isKey(keyCode, "A", 65)) {
                if (searchFocused) { searchQuery = ""; resetScroll(); return true; }
                if (seedInputFocused) { seedInput = ""; return true; }
                if (accountInputFocused) { accountInput = ""; return true; }
                if (msaInputFocused) { msaInput = ""; return true; }
                if (waypointInputFocused) { waypointNameInput = ""; return true; }
                if (titleTextFocused) { titleTextBuf = ""; return true; }
                if (skinInputFocused) { skinUserInput = ""; return true; }
                if (modTextInputFocused) { modTextBuf = ""; commitModTextFieldSilent(); return true; }
            }
        }
        if (ctrlDown && ClientState.isKey(keyCode, "F", 70) && listeningKeyOptId == null && !SharedChatFeatures.isShareModalOpen()) { searchFocused = true; accountInputFocused = false; msaInputFocused = false; waypointInputFocused = false; titleTextFocused = false; modTextInputFocused = false; return true; }
        if (listeningKeyOptId != null) {
            if (ClientState.isKey(keyCode, "ESCAPE", 256)) { listeningKeyOptId = null; return true; }
            if (ClientState.isKey(keyCode, "BACKSPACE", 259) || ClientState.isKey(keyCode, "DELETE", 261)) { ClientConfig.get().setOption(listeningKeyOptId, "NONE"); listeningKeyOptId = null; return true; }
            ClientConfig.get().setOption(listeningKeyOptId, ClientState.glfwKeyToName(keyCode)); listeningKeyOptId = null; return true;
        }
        if (!editingWpField.isEmpty() && (ClientState.isKey(keyCode, "ENTER", 257) || ClientState.isKey(keyCode, "KP_ENTER", 335))) { commitWpField(); return true; }
        if (seedInputFocused && (ClientState.isKey(keyCode, "ENTER", 257) || ClientState.isKey(keyCode, "KP_ENTER", 335))) { ClientConfig.get().setWorldSeed(ClientState.getCurrentWorldKey(), seedInput.trim()); seedInputFocused = false; return true; }
        if (titleTextFocused && (ClientState.isKey(keyCode, "ENTER", 257) || ClientState.isKey(keyCode, "KP_ENTER", 335))) { titleTextFocused = false; ClientConfig.get().save(); return true; }
        if (skinInputFocused && (ClientState.isKey(keyCode, "ENTER", 257) || ClientState.isKey(keyCode, "KP_ENTER", 335))) { applySkinInputForEditingAcc(); return true; }
        if (modTextInputFocused && (ClientState.isKey(keyCode, "ENTER", 257) || ClientState.isKey(keyCode, "KP_ENTER", 335))) { commitModTextField(); return true; }
        if (msaInputFocused && (ClientState.isKey(keyCode, "ENTER", 257) || ClientState.isKey(keyCode, "KP_ENTER", 335))) {
            if (!msaInput.trim().isEmpty()) { MicrosoftAuth.loginAsync(msaInput.trim(), uiHostBridge); msaInput = ""; msaInputFocused = false; }
            return true;
        }
        if (waypointInputFocused && (ClientState.isKey(keyCode, "ENTER", 257) || ClientState.isKey(keyCode, "KP_ENTER", 335))) {
            ClientConfig.get().addWaypointAt(waypointNameInput.trim(), ClientState.getPlayerX(), ClientState.getPlayerY(), ClientState.getPlayerZ(), ClientState.getPlayerDim(), ClientState.getCurrentWorldKey());
            waypointNameInput = ""; waypointInputFocused = false; return true;
        }
        if (accountInputFocused && (ClientState.isKey(keyCode, "ENTER", 257) || ClientState.isKey(keyCode, "KP_ENTER", 335))) {
            if (!accountInput.trim().isEmpty()) { ClientConfig.get().addAccount(accountInput.trim(), "offline", "Alt"); accountInput = ""; accStatusMsg = "Saved Alt! Click Use to swap."; }
            return true;
        }
        return false;
    }

    public boolean keyPressed(boolean isBackspace, boolean isEscape) {
        if (cmdPalette.isOpen()) return cmdPalette.keyPressed(isEscape ? ClientState.nameToGlfwKey("ESCAPE", 256) : (isBackspace ? ClientState.nameToGlfwKey("BACKSPACE", 259) : 0), false, uiHostBridge, cmdHost());
        if (SharedChatFeatures.isShareModalOpen()) return SharedChatFeatures.keyPressedShareModal(isBackspace, isEscape, false, uiHostBridge);
        if (listeningKeyOptId != null) { if (isEscape) { listeningKeyOptId = null; return true; } if (isBackspace) { ClientConfig.get().setOption(listeningKeyOptId, "NONE"); listeningKeyOptId = null; return true; } }
        if (!editingWpField.isEmpty()) {
            if (isBackspace && wpEditBuf.length() > 0) { wpEditBuf = wpEditBuf.substring(0, wpEditBuf.length() - 1); return true; }
            if (isEscape) { editingWpField = ""; wpEditBuf = ""; return true; }
        }
        if (seedInputFocused) {
            if (isBackspace && seedInput.length() > 0) { seedInput = seedInput.substring(0, seedInput.length() - 1); ClientConfig.get().setWorldSeed(ClientState.getCurrentWorldKey(), seedInput.trim()); return true; }
            if (isEscape) { seedInputFocused = false; return true; }
        }
        if (titleTextFocused) {
            if (isBackspace && titleTextBuf.length() > 0) {
                titleTextBuf = titleTextBuf.substring(0, titleTextBuf.length() - 1);
                ClientConfig.TitleWidget tw = activeEditingWidget();
                if (tw != null) { tw.customText = titleTextBuf; ClientConfig.get().save(); }
                return true;
            }
            if (isEscape) { titleTextFocused = false; return true; }
        }
        if (modTextInputFocused) {
            if (isBackspace && modTextBuf.length() > 0) { modTextBuf = modTextBuf.substring(0, modTextBuf.length() - 1); commitModTextFieldSilent(); return true; }
            if (isEscape) { modTextInputFocused = false; return true; }
        }
        if (skinInputFocused) { if (isBackspace && skinUserInput.length() > 0) { skinUserInput = skinUserInput.substring(0, skinUserInput.length() - 1); return true; } if (isEscape) { skinInputFocused = false; return true; } }
        if (msaInputFocused) { if (isBackspace && msaInput.length() > 0) { msaInput = msaInput.substring(0, msaInput.length() - 1); return true; } if (isEscape) { msaInputFocused = false; return true; } }
        if (waypointInputFocused) { if (isBackspace && waypointNameInput.length() > 0) { waypointNameInput = waypointNameInput.substring(0, waypointNameInput.length() - 1); return true; } if (isEscape) { waypointInputFocused = false; return true; } }
        if (accountInputFocused) { if (isBackspace && accountInput.length() > 0) { accountInput = accountInput.substring(0, accountInput.length() - 1); return true; } if (isEscape) { accountInputFocused = false; return true; } }
        if (searchFocused) { if (isBackspace && searchQuery.length() > 0) { searchQuery = searchQuery.substring(0, searchQuery.length() - 1); resetScroll(); return true; } if (isEscape) { searchFocused = false; searchQuery = ""; resetScroll(); return true; } }
        return false;
    }

    public boolean charTyped(char ch) {
        if (cmdPalette.isOpen()) return cmdPalette.charTyped(ch);
        if (SharedChatFeatures.isShareModalOpen()) return SharedChatFeatures.charTypedShareModal(ch);
        if (listeningKeyOptId != null) return false;
        if (modTextInputFocused) {
            if (ch >= 32 && ch != 127 && modTextBuf.length() < 64) { modTextBuf += ch; commitModTextFieldSilent(); }
            return true;
        }
        if (!editingWpField.isEmpty()) {
            if ("name".equals(editingWpField)) {
                if (ch >= 32 && ch != 127 && wpEditBuf.length() < 24) {
                    wpEditBuf += ch;
                    ClientConfig.Waypoint wp = findWaypoint(editingWaypointId);
                    if (wp != null) { wp.name = wpEditBuf; ClientConfig.get().save(); }
                }
            } else if (((ch >= '0' && ch <= '9') || (ch == '-' && wpEditBuf.isEmpty())) && wpEditBuf.length() < 9) {
                wpEditBuf += ch;
                try {
                    int val = Integer.parseInt(wpEditBuf);
                    ClientConfig.Waypoint wp = findWaypoint(editingWaypointId);
                    if (wp != null) {
                        if ("x".equals(editingWpField)) wp.x = val; else if ("y".equals(editingWpField)) wp.y = val; else if ("z".equals(editingWpField)) wp.z = val;
                        ClientConfig.get().save();
                    }
                } catch (Exception ignored) {}
            }
            return true;
        }
        if (seedInputFocused) {
            if (ch >= 32 && ch != 127 && seedInput.length() < 32) { seedInput += ch; ClientConfig.get().setWorldSeed(ClientState.getCurrentWorldKey(), seedInput.trim()); }
            return true;
        }
        if (titleTextFocused) {
            if (ch >= 32 && ch != 127 && titleTextBuf.length() < 48) {
                titleTextBuf += ch;
                ClientConfig.TitleWidget tw = activeEditingWidget();
                if (tw != null) { tw.customText = titleTextBuf; ClientConfig.get().save(); }
            }
            return true;
        }
        if (skinInputFocused) { if (ch >= 32 && ch != 127 && skinUserInput.length() < 260) skinUserInput += ch; return true; }
        if (msaInputFocused) { if (ch >= 33 && ch <= 126 && msaInput.length() < 2400) msaInput += ch; return true; }
        if (waypointInputFocused) { if (ch >= 32 && ch != 127 && waypointNameInput.length() < 24) waypointNameInput += ch; return true; }
        if (accountInputFocused) { if (ch >= 33 && ch <= 126 && accountInput.length() < 16) accountInput += ch; return true; }
        if (searchFocused && ch >= 32 && ch != 127 && searchQuery.length() < 32) { searchQuery += ch; resetScroll(); return true; }
        return false;
    }

    private void commitModTextFieldSilent() {
        if (modTextFieldKey == null || modTextFieldKey.isEmpty()) return;
        ClientConfig cfg = ClientConfig.get();
        if (modTextFieldKey.startsWith("opt:")) {
            cfg.options.put(modTextFieldKey.substring(4), new com.google.gson.JsonPrimitive(modTextBuf));
            cfg.save();
        } else if (modTextFieldKey.contains(":")) {
            int col = modTextFieldKey.indexOf(':');
            String fld = modTextFieldKey.substring(0, col), mId = modTextFieldKey.substring(col + 1);
            ClientConfig.HudModule m = cfg.hudModules.get(mId);
            if (m != null) {
                if ("customText".equals(fld)) m.customText = modTextBuf;
                else if ("prefix".equals(fld)) m.prefix = modTextBuf;
                else if ("suffix".equals(fld)) m.suffix = modTextBuf;
                cfg.save();
            }
        }
    }
    private void commitModTextField() { commitModTextFieldSilent(); modTextInputFocused = false; }
    private String readModTextValue(String key) {
        ClientConfig cfg = ClientConfig.get();
        if (key.startsWith("opt:")) return cfg.getString(key.substring(4), "");
        int col = key.indexOf(':');
        if (col > 0) {
            ClientConfig.HudModule m = cfg.hudModules.get(key.substring(col + 1));
            if (m != null) {
                String fld = key.substring(0, col);
                if ("customText".equals(fld)) return m.customText == null ? "" : m.customText;
                if ("prefix".equals(fld)) return m.prefix == null ? "" : m.prefix;
                if ("suffix".equals(fld)) return m.suffix == null ? "" : m.suffix;
            }
        }
        return "";
    }
    private SettingRow modTextInputRow(final String label, final String desc, final String key, final String placeholder) {
        return new SettingRow() {
            @Override public int height() { return 36; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                boolean foc = modTextInputFocused && key.equals(modTextFieldKey);
                String cur = foc ? modTextBuf : readModTextValue(key);
                int bx = x + w - 196, bw = 184;
                if (!click) {
                    g.drawGlassCard(x, y, w, 36, menuRad, ClientState.getThemeCardBg(), foc ? accent : ClientState.getThemeBorder());
                    g.text(label, x + 12, y + 8, ClientState.UI_TEXT, false);
                    g.text(desc, x + 12, y + 20, ClientState.UI_TEXT_DIM, false);
                    inputGlow.drawInputBox(g, "mt_" + key, bx, y + 7, bw, 22, 5, foc, accent, frameDt);
                    String disp = cur.isEmpty() ? (foc ? "_" : placeholder) : trimToWidth(g, cur + (foc ? "_" : ""), bw - 14);
                    g.text(disp, bx + 7, y + 14, cur.isEmpty() && !foc ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
                } else if (mx >= bx && mx <= bx + bw && my >= y + 7 && my <= y + 29) {
                    g.playClickSound(); clearAllTextFocus();
                    modTextInputFocused = true; modTextFieldKey = key; modTextBuf = readModTextValue(key);
                    return true;
                }
                return false;
            }
        };
    }

    public boolean isCapturingTextInput() {
        return cmdPalette.isOpen() || searchFocused || accountInputFocused || msaInputFocused
            || waypointInputFocused || titleTextFocused || modTextInputFocused || !editingWpField.isEmpty()
            || seedInputFocused || skinInputFocused || SharedChatFeatures.isShareModalOpen();
    }

    public boolean isCapturingInput() {
        return cmdPalette.isOpen() || listeningKeyOptId != null || searchFocused || accountInputFocused || msaInputFocused
            || waypointInputFocused || titleTextFocused || modTextInputFocused || !editingWpField.isEmpty()
            || seedInputFocused || skinInputFocused || SharedChatFeatures.isShareModalOpen();
    }

    public boolean handleEscape() {
        if (cmdPalette.isOpen()) { cmdPalette.close(); return true; }
        if (SharedChatFeatures.isShareModalOpen()) { SharedChatFeatures.closeShareModal(); return true; }
        if (openDropdownKey != null) { openDropdownKey = null; return true; }
        if (listeningKeyOptId != null) { listeningKeyOptId = null; return true; }
        if (!editingWpField.isEmpty()) { editingWpField = ""; wpEditBuf = ""; return true; }
        if (modTextInputFocused) { modTextInputFocused = false; return true; }
        if (titleTextFocused) { titleTextFocused = false; return true; }
        if (seedInputFocused) { seedInputFocused = false; return true; }
        if (accountInputFocused) { accountInputFocused = false; return true; }
        if (msaInputFocused) { msaInputFocused = false; return true; }
        if (waypointInputFocused) { waypointInputFocused = false; return true; }
        if (searchFocused && !searchQuery.isEmpty()) { searchQuery = ""; resetScroll(); return true; }
        if (editingWaypointId != null) { commitWpField(); editingWaypointId = null; cardExpand.snapClosed(); resetScroll(); return true; }
        if (editingTitleWidgetId != null || editingPauseWidgetId != null) { editingTitleWidgetId = null; editingPauseWidgetId = null; editingAccountId = null; skinInputFocused = false; cardExpand.snapClosed(); resetScroll(); return true; }
        if (editingModId != null) { editingModId = null; cardExpand.snapClosed(); resetScroll(); return true; }
        ClientConfig.get().save();
        return false;
    }

    private void clearAllTextFocus() {
        if (modTextInputFocused) commitModTextFieldSilent();
        searchFocused = false;
        accountInputFocused = false;
        msaInputFocused = false;
        waypointInputFocused = false;
        titleTextFocused = false;
        modTextInputFocused = false;
        seedInputFocused = false;
        skinInputFocused = false;
        editingWpField = "";
        wpEditBuf = "";
    }

    private void clearSubEdits() {
        openDropdownKey = null; editingModId = null; editingWaypointId = null; editingWpField = ""; wpEditBuf = "";
        editingTitleWidgetId = null; editingPauseWidgetId = null; editingAccountId = null; skinInputFocused = false; titleTextFocused = false; modTextInputFocused = false; modTextFieldKey = ""; seedInputFocused = false;
        listeningKeyOptId = null; searchFocused = false; accountInputFocused = false; msaInputFocused = false; waypointInputFocused = false;
        cardExpand.snapClosed();
    }

    private ClientConfig.Waypoint findWaypoint(String id) {
        if (id == null) return null;
        for (ClientConfig.Waypoint w : ClientConfig.get().waypoints) if (id.equals(w.id)) return w;
        return null;
    }

    private void resetScroll() { scrollPhys.reset(); pageFadeT = 1.0F; foldDown.trigger(); }
    private float animHover(String key, boolean hov) { Float p = hoverAnim.get(key); float cur = p != null ? p.floatValue() : 0.0F; cur = ClientConfig.get().getBool("ui_animations", true) ? (cur + ((hov ? 1.0F : 0.0F) - cur) * Math.min(1.0F, frameDt * 16.0F)) : (hov ? 1.0F : 0.0F); hoverAnim.put(key, Float.valueOf(cur)); return cur; }

    private boolean handleFrame(UiBridge.UiDraw g, int sw, int sh, int mx, int my, boolean click, Actions actions) {
        this.hostActions = actions;
        ClientConfig cfg = ClientConfig.get();
        int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
        double gRad = cfg.getDouble("global_hud_rounding", -1.0), gOpac = cfg.getDouble("global_hud_opacity", -1.0);
        int menuRad = gRad >= 0 ? (int) Math.round(gRad) : Math.max(0, Math.min(24, (int) Math.round(cfg.getDouble("ui_menu_rounding", 10.0))));
        int basePanelRgb = ClientState.getThemePanelRgb();
        double tintStr = Math.max(0.0, Math.min(1.0, cfg.getDouble("ui_menu_tint_strength", 0.0)));
        if (tintStr > 0.01) basePanelRgb = ClientState.lerpColor(basePanelRgb, ClientState.parseHexColor(cfg.getString("ui_menu_bg_tint", "#101626"), basePanelRgb), (float) tintStr);
        int panelBg = ClientState.withAlpha(basePanelRgb, (int) Math.round(Math.max(0.45, Math.min(1.0, gOpac >= 0 ? Math.max(0.45, gOpac) : cfg.getDouble("ui_menu_opacity", 0.90))) * 255.0));
        int panelW = Math.min(690, sw - 16), panelH = Math.min(416, sh - 16);
        int px = (sw - panelW) / 2, py = (sh - panelH) / 2;

        if (!click) g.drawSoftShadow(px, py, panelW, panelH, menuRad);
        g.drawGlassCard(px, py, panelW, panelH, menuRad, panelBg, ClientState.getThemeBorder());

        if (click && openDropdownKey != null) {
            if (renderOpenDropdownOverlay(g, px, py, panelW, panelH, mx, my, true, accent, accentFg, menuRad)) return true;
        }
        boolean handled = renderAetheriaFrame(g, px, py, panelW, panelH, mx, my, click, actions, accent, accentFg, menuRad);
        if (!click && openDropdownKey != null) {
            renderOpenDropdownOverlay(g, px, py, panelW, panelH, mx, my, false, accent, accentFg, menuRad);
        }
        if (click && !handled) clearAllTextFocus();
        return handled;
    }

private String getCategoryIcon(String id) {
        if ("all".equals(id)) return "all";
        if ("favorites".equals(id)) return "favorites";
        if ("pvp".equals(id)) return "cps";
        if ("visuals".equals(id)) return "fullbright";
        if ("world".equals(id)) return "coords";
        if ("system".equals(id)) return "fps";
        if ("server".equals(id)) return "ping";
        if ("utility".equals(id)) return "crosshair";
        if ("title_screen".equals(id)) return "home";
        if ("pause_screen".equals(id)) return "pause";
        if ("skybox".equals(id)) return "skybox";
        if ("waypoints".equals(id)) return "waypoints";
        if ("profiles".equals(id)) return "scoreboard";
        if ("ui_engine".equals(id)) return "settings";
        return "all";
    }

    private void stepAndDrawSideEdgeNotch(UiBridge.UiDraw g, int edgeX, int minY, int maxY, float targetY, boolean hovered, int accent) {
        if (targetY < 0.0F) targetY = (minY + maxY) * 0.5F;
        targetY = Math.max(minY, Math.min(maxY, targetY));
        if (sideNotchY < 0.0F || !SharedAnimationEngine.animsEnabled()) {
            sideNotchY = targetY;
            sideNotchVel = 0.0F;
        } else {
            float s = SharedAnimationEngine.animSpeed();
            if (SharedAnimationEngine.isMinimal()) {
                sideNotchY += (targetY - sideNotchY) * Math.min(1.0F, frameDt * 24.0F * s);
                sideNotchVel = 0.0F;
            } else {
                float sdt = Math.min(0.033F, Math.max(0.001F, frameDt));
                float force = (targetY - sideNotchY) * (360.0F * s) - sideNotchVel * (30.0F * (float) Math.sqrt(s));
                sideNotchVel += force * sdt;
                sideNotchY += sideNotchVel * sdt;
                if (Math.abs(targetY - sideNotchY) < 0.15F && Math.abs(sideNotchVel) < 0.5F) {
                    sideNotchY = targetY; sideNotchVel = 0.0F;
                }
            }
        }
        float velStretch = SharedAnimationEngine.isSmooth() ? Math.min(8.0F, Math.abs(sideNotchVel) * 0.015F) : 0.0F;
        int nh = Math.round((hovered ? 18.0F : 14.0F) + velStretch);
        int ny = Math.max(minY - 6, Math.min(maxY + 6 - nh, Math.round(sideNotchY - nh * 0.5F)));
        g.drawRoundedRect(edgeX, ny, 3, nh, 2, hovered ? accent : ClientState.withAlpha(accent, 195));
    }

    private boolean renderAetheriaFrame(UiBridge.UiDraw g, int px, int py, int panelW, int panelH, int mx, int my, boolean click, Actions actions, int accent, int accentFg, int menuRad) {
        String[][] modCats = {{"all","All HUDs","all"},{"favorites","Favorites","favorites"},{"pvp","PvP HUDs","cps"},{"visuals","Visual HUDs","fullbright"},{"world","World HUDs","coords"},{"system","System & Perf","fps"},{"server","Server HUDs","ping"}};
        String[][] fxCats = {{"tweaks","Effects & Tweaks","block_break"},{"skybox","Sky Studio","skybox"}};
        String[][] pers = {{"title_screen","Homescreen","home"},{"pause_screen","Pause Screen","pause"},{"waypoints","Waypoints","waypoints"},{"profiles","HUD Profiles","scoreboard"}};
        String[][] sets = {{"themes","Themes & UI","themes"},{"general","General & Perf","settings"},{"controls","Keybinds","keystrokes"}};

        int maxLblW = g.textWidth("EFFECTS & TWEAKS");
        for (String[] r : modCats) maxLblW = Math.max(maxLblW, g.textWidth(r[1]));
        for (String[] r : fxCats) maxLblW = Math.max(maxLblW, g.textWidth(r[1]));
        for (String[] r : pers) maxLblW = Math.max(maxLblW, g.textWidth(r[1]));
        for (String[] r : sets) maxLblW = Math.max(maxLblW, g.textWidth(r[1]));
        maxLblW = Math.max(maxLblW, g.textWidth("Edit HUD Layout"));

        int compactSideW = 40;
        int fullSideW = Math.max(106, Math.min(126, 44 + maxLblW));
        int topH = 38;
        float easeSide = SharedAnimationEngine.easeOutCubic(sideExpandT);
        int sideW = Math.round(compactSideW + (fullSideW - compactSideW) * easeSide);
        boolean sideHov = mx >= px && mx <= px + sideW + 4 && my >= py && my <= py + panelH;
        lastSideX1 = px; lastSideY1 = py; lastSideX2 = px + sideW + 4; lastSideY2 = py + panelH;
        if (!click) {
            float target = sideHov ? 1.0F : 0.0F;
            if (SharedAnimationEngine.animsEnabled()) {
                float rate = SharedAnimationEngine.isMinimal() ? 22.0F : 14.0F;
                sideExpandT += (target - sideExpandT) * Math.min(1.0F, frameDt * rate * SharedAnimationEngine.animSpeed());
                if (Math.abs(target - sideExpandT) < 0.004F) sideExpandT = target;
            } else {
                sideExpandT = target;
            }
            easeSide = SharedAnimationEngine.easeOutCubic(sideExpandT);
            sideW = Math.round(compactSideW + (fullSideW - compactSideW) * easeSide);
        }

        int cx = px + compactSideW + 14, cw = panelW - compactSideW - 24, cy = py + topH + 8, ch = panelH - topH - 16;

        if (!click) {
            g.fill(px + compactSideW + 2, py + topH, px + panelW - 1, py + topH + 1, ClientState.UI_BORDER);
            String crumb = editingWaypointId != null ? "Waypoints > Edit Waypoint"
                : editingTitleWidgetId != null ? "Homescreen > Edit Widget"
                : editingPauseWidgetId != null ? "Pause Screen > Edit Widget" : editingAccountId != null ? "Accounts > Profile Settings"
                : editingModId != null ? ("Mods > " + getModTitle(editingModId))
                : "title_screen".equals(activeMenu) ? "Screens > Homescreen"
                : "pause_screen".equals(activeMenu) ? "Screens > Pause Screen"
                : "accounts".equals(activeMenu) ? "Account Manager"
                : "skybox".equals(activeMenu) ? "Screens > Sky Studio"
                : "waypoints".equals(activeMenu) ? "Screens > Waypoints"
                : "profiles".equals(activeMenu) ? "Screens > HUD Profiles"
                : "tweaks".equals(activeMenu) ? "Effects & Tweaks"
                : ("Mods > " + getMenuTitle(activeMenu));
            g.text(trimToWidth(g, crumb, cw - 245), cx, py + 15, ClientState.UI_TEXT, false);
        }

        int closeX = px + panelW - 26; boolean closeHov = mx >= closeX && mx <= closeX + 18 && my >= py + 10 && my <= py + 28;
        if (!click) {
            if (closeHov) { hoveredTooltip = "Close Menu (ESC)"; g.drawRoundedRect(closeX, py + 10, 18, 18, 4, ClientState.UI_DANGER); }
            g.drawVectorGlyph("glyph_cross", closeX + 9.0F, py + 19.0F, 8.0F, 0.0F, closeHov ? 0xFFFFFFFF : ClientState.UI_TEXT_MUTED);
        } else if (closeHov) { g.playClickSound(); listeningKeyOptId = null; ClientConfig.get().save(); if (actions != null) actions.closeMenu(); return true; }

        int cmdBtnX = closeX - 36;
        if (mx >= cmdBtnX && mx <= cmdBtnX + 32 && my >= py + 10 && my <= py + 28) hoveredTooltip = "Command Palette (Ctrl+K)";
        if (drawBtn(g, "1c_cmd", cmdBtnX, py + 10, 32, 18, 5, "K>", 0xFF1A1E2E, accent, false, mx, my, click)) {
            cmdPalette.toggle(); return true;
        }

        boolean showModTools = editingModId == null && editingWaypointId == null && editingTitleWidgetId == null && editingPauseWidgetId == null
            && !"accounts".equals(activeMenu) && !"waypoints".equals(activeMenu) && !"skybox".equals(activeMenu) && !"title_screen".equals(activeMenu) && !"pause_screen".equals(activeMenu)
            && !"profiles".equals(activeMenu) && !"ui_engine".equals(activeMenu);
        if (showModTools) {
            int sbW2 = 114, sbX = cmdBtnX - sbW2 - 5; boolean sHov = mx >= sbX && mx <= sbX + sbW2 && my >= py + 10 && my <= py + 28;
            if (!click) {
                inputGlow.drawInputBox(g, "1c_search", sbX, py + 10, sbW2, 18, 5, searchFocused, accent, frameDt);
                g.text(searchQuery.isEmpty() ? (searchFocused ? "_" : "Search...") : trimToWidth(g, searchQuery + (searchFocused ? "_" : ""), sbW2 - 18), sbX + 6, py + 15, searchQuery.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
                if (!searchQuery.isEmpty()) g.drawVectorGlyph("glyph_cross", sbX + sbW2 - 7.0F, py + 19.0F, 6.5F, 0.0F, ClientState.UI_TEXT_MUTED);
            } else if (sHov) { g.playClickSound(); clearAllTextFocus(); if (!searchQuery.isEmpty() && mx >= sbX + sbW2 - 14) { searchQuery = ""; resetScroll(); } else searchFocused = true; return true; }
            int actX = sbX - 44;
            if (drawBtn(g, "1c_on", actX, py + 10, 40, 18, 5, onlyEnabledFilter ? "ON:Y" : "All", onlyEnabledFilter ? ClientState.withAlpha(accent, 45) : 0xFF191922, onlyEnabledFilter ? accent : ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                onlyEnabledFilter = !onlyEnabledFilter; resetScroll(); return true;
            }
        }

        boolean clickInSidebar = click && mx >= px && mx <= px + sideW + 2 && my >= py && my <= py + panelH;
        if (!clickInSidebar) {
            boolean contentHandled = renderMainContentWithPushback(g, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad, false);
            if (click && contentHandled) return true;
        }

        int sx = px + 6, sbW = sideW - 12, accCardH = 36;
        int sideListTop = py + 31, sideListBot = py + panelH - accCardH - 8;
        int sideListH = Math.max(24, sideListBot - sideListTop);
        int totalSideH = 14 + (foldMods ? 0 : modCats.length * 15 + 3)
            + 14 + fxCats.length * 15 + 3
            + 14 + (foldScreens ? 0 : (1 + pers.length) * 15 + 3)
            + 14 + (foldSettings ? 0 : sets.length * 15);
        sideScrollPhys.setMaxScroll(Math.max(0, totalSideH - sideListH));
        int curSideScroll = sideScrollPhys.posInt();
        int sy = sideListTop - curSideScroll;

        int acX = px + 6, acY = py + panelH - accCardH - 6, acW = sideW - 12;
        boolean acSel = editingModId == null && "accounts".equals(activeMenu), acHov = mx >= acX && mx <= acX + acW && my >= acY && my <= acY + accCardH;

        if (!click) {
            if (sideExpandT > 0.03F) {
                g.fill(px + sideW + 1, py + 2, px + sideW + 8, py + panelH - 2, ClientState.withAlpha(0xFF000000, Math.round(72.0F * easeSide)));
            }
            g.drawRoundedRect(px + 1, py + 1, sideW, panelH - 2, Math.max(0, menuRad - 1), ClientState.getThemeSidebarBg());
            g.fill(px + sideW + 1, py + 1, px + sideW + 2, py + panelH - 1, ClientState.UI_BORDER);

            float notchTgtY = -1.0F;
            g.enableScissor(px + 1, py + 1, px + sideW + 1, py + panelH - 1);
            try {
                SharedAnimationEngine.drawBrandLogoMark(g, px + 14, py + 11, accent, ClientState.UI_TEXT);
                if (sideExpandT > 0.20F) {
                    float lAlpha = SharedAnimationEngine.clamp01((sideExpandT - 0.20F) / 0.60F);
                    g.text("AETHERIA", px + 29, py + 14, ClientState.scaleAlpha(ClientState.UI_TEXT, lAlpha), false);
                }

                g.enableScissor(px + 1, sideListTop, px + sideW + 1, sideListBot);
                try {
                    if (editingModId == null && editingWaypointId == null && editingTitleWidgetId == null && editingPauseWidgetId == null && !"accounts".equals(activeMenu)) {
                        sideTabBar.renderPillAndNotch(g, accent, Math.max(3, menuRad / 2));
                    }
                    if (sy + 14 >= sideListTop && sy <= sideListBot) {
                        drawSectionHeaderBtn(g, "1c_h_mods", sx, sy, sbW, 14, "MODS", !foldMods, sideExpandT, mx, my, false);
                    }
                    sy += 15;
                    if (!foldMods) {
                        for (int i = 0; i < modCats.length; i++) {
                            boolean sel = editingModId == null && editingWaypointId == null && editingTitleWidgetId == null && editingPauseWidgetId == null && activeMenu.equals(modCats[i][0]);
                            if (sy + 16 >= sideListTop && sy <= sideListBot) {
                                if (sel) notchTgtY = sy + 8.0F;
                                if (sideHov && my >= sy && my <= sy + 16) notchTgtY = sy + 8.0F;
                                drawSideItem(g, "1cm_" + modCats[i][0], modCats[i][2], sx, sy, sbW, 14, Math.max(3, menuRad / 2), modCats[i][1], sel, sideExpandT, accent, mx, my, false);
                            }
                            sy += 17;
                        }
                        sy += 4;
                    }
                    if (sy + 14 >= sideListTop && sy <= sideListBot) {
                        drawSectionHeaderBtn(g, "1c_h_fx", sx, sy, sbW, 14, "EFFECTS & TWEAKS", true, sideExpandT, mx, my, false);
                    }
                    sy += 15;
                    for (int i = 0; i < fxCats.length; i++) {
                        boolean sel = ("ambient_fx".equals(fxCats[i][0]) && "ambient_fx".equals(editingModId))
                            || ("tweaks".equals(fxCats[i][0]) && editingModId == null && editingWaypointId == null && "tweaks".equals(activeMenu))
                            || ("skybox".equals(fxCats[i][0]) && editingModId == null && "skybox".equals(activeMenu));
                        if (sy + 16 >= sideListTop && sy <= sideListBot) {
                            if (sel) notchTgtY = sy + 8.0F;
                            if (sideHov && my >= sy && my <= sy + 16) notchTgtY = sy + 8.0F;
                            drawSideItem(g, "1cfx_" + fxCats[i][0], fxCats[i][2], sx, sy, sbW, 14, Math.max(3, menuRad / 2), fxCats[i][1], sel, sideExpandT, accent, mx, my, false);
                        }
                        sy += 17;
                    }
                    sy += 4;
                    if (sy + 14 >= sideListTop && sy <= sideListBot) {
                        drawSectionHeaderBtn(g, "1c_h_scr", sx, sy, sbW, 14, "SCREENS & HUD", !foldScreens, sideExpandT, mx, my, false);
                    }
                    sy += 15;
                    if (!foldScreens) {
                        if (sy + 16 >= sideListTop && sy <= sideListBot) {
                            if (sideHov && my >= sy && my <= sy + 16) notchTgtY = sy + 8.0F;
                            drawSideItem(g, "1cp_hud", "hotbar", sx, sy, sbW, 14, Math.max(3, menuRad / 2), "Edit HUD Layout", false, sideExpandT, accent, mx, my, false);
                        }
                        sy += 17;
                        for (int i = 0; i < pers.length; i++) {
                            boolean sel = editingModId == null && editingWaypointId == null && activeMenu.equals(pers[i][0]);
                            if (sy + 16 >= sideListTop && sy <= sideListBot) {
                                if (sel) notchTgtY = sy + 8.0F;
                                if (sideHov && my >= sy && my <= sy + 16) notchTgtY = sy + 8.0F;
                                drawSideItem(g, "1cp_" + pers[i][0], pers[i][2], sx, sy, sbW, 14, Math.max(3, menuRad / 2), pers[i][1], sel, sideExpandT, accent, mx, my, false);
                            }
                            sy += 17;
                        }
                        sy += 4;
                    }
                    if (sy + 14 >= sideListTop && sy <= sideListBot) {
                        drawSectionHeaderBtn(g, "1c_h_set", sx, sy, sbW, 14, "SETTINGS", !foldSettings, sideExpandT, mx, my, false);
                    }
                    sy += 15;
                    if (!foldSettings) {
                        for (int i = 0; i < sets.length; i++) {
                            boolean sel = editingModId == null && "ui_engine".equals(activeMenu) && settingsSubTab.equals(sets[i][0]);
                            if (sy + 16 >= sideListTop && sy <= sideListBot) {
                                if (sel) notchTgtY = sy + 8.0F;
                                if (sideHov && my >= sy && my <= sy + 16) notchTgtY = sy + 8.0F;
                                drawSideItem(g, "1cs_" + sets[i][0], sets[i][2], sx, sy, sbW, 14, Math.max(3, menuRad / 2), sets[i][1], sel, sideExpandT, accent, mx, my, false);
                            }
                            sy += 17;
                        }
                    }
} finally { g.disableScissor(); }

                String curUser = g.currentUsername();
                boolean isMsa = "msa".equalsIgnoreCase(g.currentAccountType());
                if (acHov) hoveredTooltip = "Open Real Account Manager";
                if (acSel) notchTgtY = acY + accCardH * 0.5F;
                if (acHov) notchTgtY = acY + accCardH * 0.5F;
                float acSc = hoverScale.scaleFor("1c_acc_card", acHov, frameDt, 1.03F);
                boolean p = SharedAnimationEngine.HoverScaleHelper.push(g, acX + acW * 0.5F, acY + accCardH * 0.5F, acSc);
                try {
                    g.drawGlassCard(acX, acY, acW, accCardH, Math.max(4, menuRad - 2), acSel ? 0xFF1A1B24 : (acHov ? 0xFF16161F : 0xFF121218), acSel ? accent : ClientState.UI_BORDER);
                    int avX = acX + (sideExpandT < 0.15F ? Math.max(2, (acW - 22) / 2) : 6);
                    g.drawRoundedRect(avX, acY + 7, 22, 22, 5, ClientState.withAlpha(isMsa ? 0xFF10B981 : accent, 45));
                    if (g.supportsPlayerHead()) {
                        g.drawPlayerHead(curUser, g.currentUuid(), avX + 1, acY + 8, 20);
                    } else {
                        String ini = curUser.isEmpty() ? "P" : curUser.substring(0, 1).toUpperCase();
                        g.text(ini, avX + 11 - g.textWidth(ini) / 2, acY + 14, isMsa ? 0xFF10B981 : accent, false);
                    }
                    g.drawCircleFilled(avX + 20, acY + 27, 3, isMsa ? 0xFF10B981 : 0xFFF59E0B);
                    if (sideExpandT > 0.18F) {
                        float aA = SharedAnimationEngine.clamp01((sideExpandT - 0.18F) / 0.60F);
                        g.text(trimToWidth(g, curUser, acW - 36), acX + 33, acY + 9, ClientState.scaleAlpha(ClientState.UI_TEXT, aA), false);
                        g.text(isMsa ? "MSA >" : "Offline >", acX + 33, acY + 21, ClientState.scaleAlpha(ClientState.UI_TEXT_DIM, aA), false);
                    }
                } finally { SharedAnimationEngine.HoverScaleHelper.pop(g, p); }
            } finally { g.disableScissor(); }
            stepAndDrawSideEdgeNotch(g, px + sideW, py + 24, py + panelH - 12, notchTgtY, sideHov, accent);
            return false;
        }

        if (clickInSidebar) {
            if (my >= sideListTop && my <= sideListBot) {
                if (sy + 14 >= sideListTop && sy <= sideListBot && drawSectionHeaderBtn(g, "1c_h_mods", sx, sy, sbW, 14, "MODS", !foldMods, sideExpandT, mx, my, true)) { foldMods = !foldMods; return true; }
                sy += 15;
                if (!foldMods) {
                    for (int i = 0; i < modCats.length; i++) {
                        if (sy + 16 >= sideListTop && sy <= sideListBot && drawSideItem(g, "1cm_" + modCats[i][0], modCats[i][2], sx, sy, sbW, 14, Math.max(3, menuRad / 2), modCats[i][1], false, sideExpandT, accent, mx, my, true)) {
                            pageGlide.trigger(lastCatIdx, i); lastCatIdx = i;
                            activeMenu = modCats[i][0]; clearSubEdits(); resetScroll(); return true;
                        }
                        sy += 17;
                    }
                    sy += 4;
                }
                sy += 15;
                for (int i = 0; i < fxCats.length; i++) {
                    if (sy + 16 >= sideListTop && sy <= sideListBot && drawSideItem(g, "1cfx_" + fxCats[i][0], fxCats[i][2], sx, sy, sbW, 14, Math.max(3, menuRad / 2), fxCats[i][1], false, sideExpandT, accent, mx, my, true)) {
                        pageGlide.trigger(lastCatIdx, 8 + i); lastCatIdx = 8 + i;
                        clearSubEdits();
                        if ("ambient_fx".equals(fxCats[i][0])) { activeMenu = "tweaks"; editingModId = "ambient_fx"; }
                        else { activeMenu = fxCats[i][0]; }
                        resetScroll(); return true;
                    }
                    sy += 17;
                }
                sy += 4;
                if (sy + 14 >= sideListTop && sy <= sideListBot && drawSectionHeaderBtn(g, "1c_h_scr", sx, sy, sbW, 14, "SCREENS & HUD", !foldScreens, sideExpandT, mx, my, true)) { foldScreens = !foldScreens; return true; }
                sy += 15;
                if (!foldScreens) {
                    if (sy + 16 >= sideListTop && sy <= sideListBot && drawSideItem(g, "1cp_hud", "hotbar", sx, sy, sbW, 14, Math.max(3, menuRad / 2), "Edit HUD Layout", false, sideExpandT, accent, mx, my, true)) { listeningKeyOptId = null; if (actions != null) actions.openHudEditor(); return true; }
                    sy += 17;
                    for (int i = 0; i < pers.length; i++) {
                        if (sy + 16 >= sideListTop && sy <= sideListBot && drawSideItem(g, "1cp_" + pers[i][0], pers[i][2], sx, sy, sbW, 14, Math.max(3, menuRad / 2), pers[i][1], false, sideExpandT, accent, mx, my, true)) {
                            pageGlide.trigger(lastCatIdx, 10 + i); lastCatIdx = 10 + i;
                            activeMenu = pers[i][0]; clearSubEdits(); resetScroll(); return true;
                        }
                        sy += 17;
                    }
                    sy += 4;
                }
                if (sy + 14 >= sideListTop && sy <= sideListBot && drawSectionHeaderBtn(g, "1c_h_set", sx, sy, sbW, 14, "SETTINGS", !foldSettings, sideExpandT, mx, my, true)) { foldSettings = !foldSettings; return true; }
                sy += 15;
                if (!foldSettings) {
                    for (int i = 0; i < sets.length; i++) {
                        if (sy + 16 >= sideListTop && sy <= sideListBot && drawSideItem(g, "1cs_" + sets[i][0], sets[i][2], sx, sy, sbW, 14, Math.max(3, menuRad / 2), sets[i][1], false, sideExpandT, accent, mx, my, true)) {
                            pageGlide.trigger(lastCatIdx, 20 + i); lastCatIdx = 20 + i;
                            activeMenu = "ui_engine"; settingsSubTab = sets[i][0]; clearSubEdits(); resetScroll(); return true;
                        }
                        sy += 17;
                    }
                }
            }
            if (acHov) {
                g.playClickSound();
                pageGlide.trigger(lastCatIdx, 30); lastCatIdx = 30;
                activeMenu = "accounts"; clearSubEdits(); resetScroll(); return true;
            }
            return true;
        }
        return false;
    }

    private boolean renderMainContentWithPushback(UiBridge.UiDraw g, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad, boolean isPalette) {
        boolean isSub = editingWaypointId != null || editingTitleWidgetId != null || editingPauseWidgetId != null || editingAccountId != null || editingModId != null;

        if (isSub) {
            if (!click && cardExpand.isAnimating()) {
                int[] mr = cardExpand.interpolateRect(cx, cy, cw, ch, menuRad);
                g.fill(cx - 2, cy, cx + cw + 2, cy + ch, 0x7006080E);
                g.drawSoftShadow(mr[0], mr[1], mr[2], mr[3], mr[4]);
                g.drawGlassCard(mr[0], mr[1], mr[2], mr[3], mr[4], 0xEE0D0F18, accent);
                if (cardExpand.contentAlpha() < 0.12F) return false;
                g.enableScissor(mr[0], mr[1], mr[0] + mr[2], mr[1] + mr[3]);
                try {
                    if (editingWaypointId != null) return renderWaypointSettingsPage(g, cx, cy, cw, ch, mx, my, false, accent, accentFg, menuRad);
                    if (editingTitleWidgetId != null) return renderTitleOrPauseWidgetSettingsPage(g, false, cx, cy, cw, ch, mx, my, false, accent, accentFg, menuRad);
                    if (editingPauseWidgetId != null) return renderTitleOrPauseWidgetSettingsPage(g, true, cx, cy, cw, ch, mx, my, false, accent, accentFg, menuRad);
                    if (editingAccountId != null) return renderAccountSettingsPage(g, cx, cy, cw, ch, mx, my, false, accent, accentFg, menuRad);
                    return renderModSettingsPage(g, cx, cy, cw, ch, mx, my, false, accent, accentFg, menuRad);
                } finally { g.disableScissor(); }
            }
            if (editingWaypointId != null) return renderWaypointSettingsPage(g, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad);
            if (editingTitleWidgetId != null) return renderTitleOrPauseWidgetSettingsPage(g, false, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad);
            if (editingPauseWidgetId != null) return renderTitleOrPauseWidgetSettingsPage(g, true, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad);
            if (editingAccountId != null) return renderAccountSettingsPage(g, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad);
            return renderModSettingsPage(g, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad);
        }

        boolean glideActive = !click && pageGlide.isActive();
        if (glideActive) {
            g.enableScissor(cx - 2, cy, cx + cw + 2, cy + ch);
            g.pushTransform(pageGlide.offsetX(), 0.0F, 1.0F);
        }
        try {
            return renderBasePage(g, activeMenu, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad, isPalette);
        } finally {
            if (glideActive) { g.popTransform(); g.disableScissor(); }
        }
    }

    private boolean renderBasePage(UiBridge.UiDraw g, String menuKey, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad, boolean isPalette) {
        if ("title_screen".equals(menuKey)) return renderHomescreenPage(g, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad);
        if ("pause_screen".equals(menuKey)) return renderPauseScreenPage(g, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad);
        if ("skybox".equals(menuKey)) return renderSkyboxStudioPage(g, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad);
        if ("waypoints".equals(menuKey)) return renderWaypointsPage(g, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad);
        if ("accounts".equals(menuKey)) return renderAccountsPage(g, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad);
        if ("ui_engine".equals(menuKey)) return renderUiEnginePage(g, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad);
        if ("profiles".equals(menuKey)) return renderProfilesPage(g, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad);
        return renderModCardGrid(g, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad, isPalette);
    }

    private boolean renderActiveContent(UiBridge.UiDraw g, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad, boolean isPalette) {
        boolean isSub = editingWaypointId != null || editingTitleWidgetId != null || editingPauseWidgetId != null || editingAccountId != null || editingModId != null;
        if (isSub || "title_screen".equals(activeMenu) || "pause_screen".equals(activeMenu) || "skybox".equals(activeMenu)
                || "waypoints".equals(activeMenu) || "accounts".equals(activeMenu) || "ui_engine".equals(activeMenu) || "profiles".equals(activeMenu)) {
            return renderMainContentWithPushback(g, cx, cy, cw, ch, mx, my, click, accent, accentFg, menuRad, isPalette);
        }
        if (isPalette && !click) searchFocused = true;
        if (!click) g.text(getMenuTitle(activeMenu) + (isPalette ? " (Command Palette)" : ""), cx + 2, cy + 4, ClientState.UI_TEXT, false);
        int sbW = isPalette ? Math.min(240, cw - 110) : Math.min(165, cw / 2), sbX = cx + cw - sbW, sbY = cy; boolean sHov = mx >= sbX && mx <= sbX + sbW && my >= sbY && my <= sbY + 20;
        if (!click) {
            inputGlow.drawInputBox(g, "ac_search", sbX, sbY, sbW, 20, Math.max(2, menuRad / 2), searchFocused, accent, frameDt);
            g.text(searchQuery.isEmpty() ? (searchFocused ? "_" : "Search modules & settings...") : (searchQuery + (searchFocused ? "_" : "")), sbX + 8, sbY + 6, searchQuery.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
            if (!searchQuery.isEmpty()) g.text("x", sbX + sbW - 12, sbY + 6, ClientState.UI_TEXT_MUTED, false);
        } else if (sHov) { g.playClickSound(); accountInputFocused = false; msaInputFocused = false; waypointInputFocused = false; if (!searchQuery.isEmpty() && mx >= sbX + sbW - 16) { searchQuery = ""; resetScroll(); } else searchFocused = true; return true; } else searchFocused = false;
        return renderModCardGrid(g, cx, cy + 26, cw, ch - 26, mx, my, click, accent, accentFg, menuRad, isPalette);
    }

    // =========================================================================
    // INTERACTIVE 360° SKYBOX STUDIO PREVIEW + CONTROLS
    // =========================================================================
    private boolean renderInteractiveSkyPreview(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
        ClientConfig cfg = ClientConfig.get();
        int h = 112;
        int domeH = 84;
        skyPrevX = x; skyPrevY = y; skyPrevW = w; skyPrevH = domeH;
        if (!click && !"sky_prev_dome".equals(activeSliderId)) {
            skyPrevYaw = (skyPrevYaw + frameDt * 6.0F) % 360.0F;
        }

        boolean domeHov = mx >= x && mx <= x + w && my >= y && my <= y + domeH;
        if (click && domeHov) {
            // Check quick action pills inside top-right of preview
            int pbx = x + w - 58;
            if (mx >= pbx && mx <= pbx + 52 && my >= y + 5 && my <= y + 20) {
                g.playClickSound(); spawnPreviewMeteorAt(w * 0.25F, domeH * 0.28F); return true;
            }
            if (mx >= pbx - 42 && mx <= pbx - 4 && my >= y + 5 && my <= y + 20) {
                g.playClickSound(); skyPrevEnd = !skyPrevEnd; return true;
            }
            activeSliderId = "sky_prev_dome";
            skyDragStartMx = mx; skyDragStartMy = my;
            skyDragStartYaw = skyPrevYaw; skyDragStartPitch = skyPrevPitch;
            skyDragMoved = false;
            return true;
        }

        int barY = y + domeH + 4;
        int timeStartX = x + 6, timeSliderW = Math.max(80, w - 236);
        skyTimeX = timeStartX; skyTimeW = timeSliderW;
        if (click && mx >= timeStartX - 4 && mx <= timeStartX + timeSliderW + 4 && my >= barY && my <= barY + 20) {
            g.playClickSound();
            activeSliderId = "sky_prev_time";
            double pct = Math.max(0.0, Math.min(1.0, (mx - timeStartX) / (double) Math.max(1, timeSliderW)));
            skyPrevTicks = (int) Math.round(pct * 24000.0);
            return true;
        }
        int qx = timeStartX + timeSliderW + 6;
        String[][] tPresets = {{"Dawn","23200"},{"Day","6000"},{"Set","12800"},{"Night","15500"}};
        for (int i = 0; i < tPresets.length; i++) {
            int bw = g.textWidth(tPresets[i][0]) + 8;
            int tv = Integer.parseInt(tPresets[i][1]);
            boolean sel = !skyPrevEnd && Math.abs(skyPrevTicks - tv) < 700;
            if (drawBtn(g, "skytp_" + tPresets[i][0], qx, barY + 2, bw, 16, 4, tPresets[i][0], sel ? accent : 0xFF1A1D2B, sel ? accentFg : ClientState.UI_TEXT_MUTED, sel, mx, my, click)) {
                skyPrevEnd = false; skyPrevTicks = tv; return true;
            }
            qx += bw + 3;
        }
        boolean aurOn = cfg.getBool("sky_aurora_enabled", false);
        if (drawBtn(g, "skyp_aur", qx, barY + 2, 34, 16, 4, "Aur", aurOn ? 0xFF10B981 : 0xFF1A1D2B, aurOn ? 0xFF042F2E : ClientState.UI_TEXT_MUTED, aurOn, mx, my, click)) {
            cfg.setOption("sky_aurora_enabled", Boolean.valueOf(!aurOn)); return true;
        }
        qx += 37;
        if (drawBtn(g, "skyp_sync", qx, barY + 2, Math.max(36, (x + w - 4) - qx), 16, 4, "Apply", 0xFF1E2232, accent, false, mx, my, click)) {
            String tMode = skyPrevTicks < 1800 || skyPrevTicks >= 22500 ? "day"
                : (skyPrevTicks < 9500 ? "noon" : (skyPrevTicks < 13800 ? "sunset" : (skyPrevTicks < 17000 ? "night" : "midnight")));
            cfg.setOption("vis_time_mode", tMode);
            cfg.setOption("sky_enabled", Boolean.TRUE);
            ClientState.triggerToast("Synced time to: " + tMode.toUpperCase());
            return true;
        }
        if (click) return false;

        // Render Interactive 360° Sky Dome Preview
        g.drawGlassCard(x, y, w, h, menuRad, 0xFF0A0C14, ClientState.UI_BORDER);
        g.enableScissor(x + 1, y + 1, x + w - 1, y + domeH);
        try {
        if (!g.drawSkyboxPreview(x + 1, y + 1, w - 2, domeH - 1, skyPrevYaw, skyPrevPitch, skyPrevTicks, skyPrevEnd)) {

        double sunRad = ((skyPrevTicks / 24000.0) - 0.25) * Math.PI * 2.0;
        double elev = Math.cos(sunRad);
        double fadeCurve = Math.max(0.25, Math.min(2.5, cfg.getDouble("sky_fade_curve", 1.0)));
        double dayT = Math.pow(Math.max(0.0, Math.min(1.0, (elev + 0.15) / 0.55)), fadeCurve);
        double sunsetW = Math.pow(Math.max(0.0, 1.0 - Math.abs(elev) / 0.38), fadeCurve);

        int zenCol, horCol;
        if (skyPrevEnd) {
            zenCol = cfg.getBool("sky_end_custom", false) ? ClientState.parseHexColor(cfg.getString("sky_end_tint", "#3b0764"), 0xFF3B0764) : 0xFF070510;
            horCol = ClientState.lerpColor(zenCol, 0xFF1A1030, 0.55F);
        } else {
            int dayZen = ClientState.parseHexColor(cfg.getString("sky_day_zenith", "#2563eb"), 0xFF2563EB);
            int dayHor = ClientState.parseHexColor(cfg.getString("sky_day_horizon", "#93c5fd"), 0xFF93C5FD);
            int nightZen = ClientState.parseHexColor(cfg.getString("sky_night_zenith", "#050816"), 0xFF050816);
            int nightHor = ClientState.parseHexColor(cfg.getString("sky_night_horizon", "#172554"), 0xFF172554);
            int ssCol = ClientState.parseHexColor(cfg.getString("sky_sunset_color", "#fb923c"), 0xFFFB923C);
            zenCol = ClientState.lerpColor(nightZen, dayZen, (float) dayT);
            horCol = ClientState.lerpColor(nightHor, dayHor, (float) dayT);
            if (cfg.getBool("sky_sunset_show", true) && sunsetW > 0.01) {
                float mix = (float) Math.min(0.88, sunsetW * 0.58 * cfg.getDouble("sky_sunset_intensity", 1.15));
                horCol = ClientState.lerpColor(horCol, ssCol, mix);
                zenCol = ClientState.lerpColor(zenCol, ssCol, mix * 0.28F);
            }
            if (cfg.getBool("sky_chroma", false)) {
                int ch = ClientState.getChromaColor(cfg.getDouble("sky_chroma_speed", 0.8), 0.78, 45.0, 0.5, 0.5);
                zenCol = ClientState.lerpColor(zenCol, ch, 0.55F);
                horCol = ClientState.lerpColor(horCol, ClientState.brightenArgb(ch, 25), 0.65F);
            }
        }

        int horizonScreenY = y + Math.round(domeH * (0.76F + (skyPrevPitch / 90.0F) * 0.45F));
        int bands = 16;
        for (int b = 0; b < bands; b++) {
            float bt = b / (float) Math.max(1, bands - 1);
            int y0 = y + (b * domeH) / bands, y1 = y + ((b + 1) * domeH) / bands;
            float altNorm = Math.max(0.0F, Math.min(1.0F, (y0 - y) / (float) Math.max(1, horizonScreenY - y)));
            int col = ClientState.lerpColor(zenCol, horCol, (float) Math.pow(altNorm, 1.35));
            g.fill(x + 1, y0, x + w - 1, y1, col);
        }

        // Sunset horizon glow
        if (!skyPrevEnd && cfg.getBool("sky_sunset_show", true) && sunsetW > 0.02) {
            int ssCol = ClientState.parseHexColor(cfg.getString("sky_sunset_color", "#fb923c"), 0xFFFB923C);
            float sunScreenX = x + w * 0.5F + ((float) (((90.0 - skyPrevYaw + 540.0) % 360.0) - 180.0) / 180.0F) * (w * 0.85F);
            g.drawGlowOrb(sunScreenX, horizonScreenY - 4, (float) (28.0 * cfg.getDouble("sky_sunset_spread", 1.1)), ssCol, (float) Math.min(0.85, sunsetW * 0.65));
        }

        float starVis = skyPrevEnd ? 0.95F : (float) Math.max(cfg.getBool("sky_day_stars", false) ? cfg.getDouble("sky_day_star_alpha", 0.35) : 0.0, 1.0 - dayT);
        double nowSec = System.currentTimeMillis() / 1000.0;

        // Milky Way Galaxy band
        if (cfg.getBool("sky_galaxy_enabled", true) && starVis > 0.04F) {
            int gCol1 = ClientState.parseHexColor(cfg.getString("sky_galaxy_col1", "#7c3aed"), 0xFF7C3AED);
            int gCol2 = ClientState.parseHexColor(cfg.getString("sky_galaxy_col2", "#22d3ee"), 0xFF22D3EE);
            double gAlpha = cfg.getDouble("sky_galaxy_alpha", 0.42) * starVis;
            double tiltRad = Math.toRadians(cfg.getDouble("sky_galaxy_tilt", 38.0));
            for (int i = 0; i < 16; i++) {
                float u = i / 15.0F;
                float gx = x + 16 + u * (w - 32) - (skyPrevYaw - 180.0F) * 0.35F;
                float gy = y + domeH * 0.45F + (u - 0.5F) * (float) Math.sin(tiltRad) * 44.0F + (skyPrevPitch - 20.0F) * 0.4F;
                int gc = ClientState.lerpColor(gCol1, gCol2, u);
                g.drawGlowOrb(gx, gy, 14.0F, gc, (float) gAlpha * 0.42F);
            }
        }

        // Procedural Starfield
        if (cfg.getBool("sky_stars_show", true) && starVis > 0.03F) {
            int count = Math.min(90, Math.max(16, (int) Math.round(38 * cfg.getDouble("sky_star_density", 1.6))));
            String sMode = cfg.getString("sky_star_color_mode", "realistic");
            int custSCol = ClientState.parseHexColor(cfg.getString("sky_star_color", "#e0f2fe"), 0xFFE0F2FE);
            String shape = cfg.getString("sky_star_shape", "diamond");
            double twSpd = cfg.getDouble("sky_star_twinkle_speed", 1.2);
            float sz = (float) Math.max(0.6, Math.min(2.6, cfg.getDouble("sky_star_size", 1.15)));
            for (int i = 0; i < count; i++) {
                double az = ((i * 137.5 + skyPrevYaw) % 360.0) / 360.0;
                double el = ((i * 73.1 + 19.0) % 72.0) / 72.0;
                int sx = x + 8 + (int) (az * (w - 16));
                int sy = y + 6 + (int) (el * (horizonScreenY - y - 10));
                if (sy >= horizonScreenY - 2) continue;
                float tw = 0.45F + 0.55F * (float) Math.sin(nowSec * twSpd * 2.5 + i);
                int col = "custom".equals(sMode) ? custSCol : ("chroma".equals(sMode) ? ClientState.getChromaColor(1.0, 0.85, 45.0, az, el) : (i % 5 == 0 ? 0xFFBAE6FD : (i % 7 == 0 ? 0xFFFEF08A : 0xFFFFFFFF)));
                int sc = ClientState.scaleAlpha(col, starVis * tw);
                if ("cross".equals(shape) || "starburst".equals(shape)) {
                    g.fill(sx - Math.round(sz), sy, sx + Math.round(sz) + 1, sy + 1, sc);
                    g.fill(sx, sy - Math.round(sz), sx + 1, sy + Math.round(sz) + 1, sc);
                } else {
                    int r = Math.max(1, Math.round(sz));
                    g.fill(sx, sy, sx + r, sy + r, sc);
                }
            }
        }

        // Animated Aurora Borealis Curtains
        if (aurOn && (starVis > 0.05F || cfg.getBool("sky_aurora_always", false))) {
            int ac1 = ClientState.parseHexColor(cfg.getString("sky_aurora_col1", "#10b981"), 0xFF10B981);
            int ac2 = ClientState.parseHexColor(cfg.getString("sky_aurora_col2", "#a855f7"), 0xFFA855F7);
            double aAlpha = cfg.getDouble("sky_aurora_alpha", 0.55) * (cfg.getBool("sky_aurora_always", false) ? 1.0 : starVis);
            double aSpd = cfg.getDouble("sky_aurora_speed", 1.0);
            int curH = Math.max(10, (int) Math.round(34.0 * cfg.getDouble("sky_aurora_height", 0.45)));
            int cols = 28;
            for (int c = 0; c < cols; c++) {
                float u = c / (float) (cols - 1);
                int cx0 = x + 12 + Math.round(u * (w - 24));
                double wave = Math.sin(u * 8.0 + nowSec * aSpd * 1.3 + Math.toRadians(skyPrevYaw) * 2.0) * 10.0;
                int topY = y + 14 + (int) Math.round(wave) + Math.round((skyPrevPitch - 20.0F) * 0.35F);
                int ac = ClientState.lerpColor(ac1, ac2, (float) (0.5 + 0.5 * Math.sin(u * 5.0 + nowSec * 0.6)));
                float env = (float) Math.sin(u * Math.PI);
                g.fill(cx0, topY, cx0 + Math.max(3, w / cols), topY + curH, ClientState.scaleAlpha(ac, aAlpha * env * 0.55));
                g.fill(cx0, topY + curH / 2, cx0 + Math.max(3, w / cols), topY + curH, ClientState.scaleAlpha(ac1, aAlpha * env * 0.35));
            }
        }

        // Sun & Moon + Halos
        if (!skyPrevEnd) {
            double sunYNorm = Math.cos(sunRad);
            if (cfg.getBool("sky_sun_show", true) && sunYNorm > -0.15) {
                int sCol = ClientState.parseHexColor(cfg.getString("sky_sun_color", "#fffbeb"), 0xFFFFFBEB);
                float sx = x + w * 0.5F + (float) Math.sin(sunRad) * (w * 0.30F) - (skyPrevYaw - 180.0F) * 0.25F;
                float sy = horizonScreenY - (float) sunYNorm * (domeH * 0.68F);
                float sc = (float) cfg.getDouble("sky_sun_scale", 1.15);
                g.drawGlowOrb(sx, sy, 12.0F * sc, sCol, (float) cfg.getDouble("sky_sun_halo", 0.55));
                g.drawRoundedRect(Math.round(sx - 4 * sc), Math.round(sy - 4 * sc), Math.max(4, Math.round(8 * sc)), Math.max(4, Math.round(8 * sc)), 2, sCol);
            }
            if (cfg.getBool("sky_moon_show", true) && sunYNorm < 0.15) {
                int mCol = ClientState.parseHexColor(cfg.getString("sky_moon_color", "#e2e8f0"), 0xFFE2E8F0);
                float mx0 = x + w * 0.5F - (float) Math.sin(sunRad) * (w * 0.30F) - (skyPrevYaw - 180.0F) * 0.25F;
                float my0 = horizonScreenY + (float) sunYNorm * (domeH * 0.68F);
                float sc = (float) cfg.getDouble("sky_moon_scale", 1.20);
                g.drawGlowOrb(mx0, my0, 10.0F * sc, mCol, (float) cfg.getDouble("sky_moon_halo", 0.45));
                g.drawRoundedRect(Math.round(mx0 - 3.5F * sc), Math.round(my0 - 3.5F * sc), Math.max(3, Math.round(7 * sc)), Math.max(3, Math.round(7 * sc)), 2, mCol);
            }
        }



        // Terrain horizon silhouette
        int silCol = skyPrevEnd ? 0xFF282038 : ClientState.lerpColor(0xFF0A0D14, 0xFF1A281E, (float) dayT);
        for (int s = 0; s < 24; s++) {
            int sx0 = x + (s * w) / 24, sx1 = x + ((s + 1) * w) / 24 + 1;
            double hOff = Math.sin(s * 0.48 + Math.toRadians(skyPrevYaw) * 2.0) * 6.0 + Math.cos(s * 0.9 + Math.toRadians(skyPrevYaw)) * 3.0;
            int top = Math.min(y + domeH, Math.max(y + 20, horizonScreenY + (int) Math.round(hOff)));
            g.fill(sx0, top, sx1, y + domeH, silCol);
        }
        }
        // Render preview meteors on top of both 360 texture & fallback
        int metCol = ClientState.parseHexColor(cfg.getString("sky_shooting_color", "#fef08a"), 0xFFFEF08A);
        for (float[] m : skyPrevMeteors) {
            float mt = m[4] / m[5];
            float alpha = (float) Math.sin(mt * Math.PI);
            int hx = Math.round(x + m[0]), hy = Math.round(y + m[1]);
            g.drawLine(hx - 14, hy - 5, hx, hy, 2, ClientState.scaleAlpha(metCol, alpha));
            g.drawGlowOrb(hx, hy, 3.0F, metCol, alpha);
        }
        } finally {
            g.disableScissor();
        }

        // Preview overlay HUD & interactive controls
        String timeTag = skyPrevEnd ? "THE END VOID" : String.format("%02d:%02d", Integer.valueOf((skyPrevTicks / 1000 + 6) % 24), Integer.valueOf((skyPrevTicks % 1000) * 60 / 1000));
        g.text("360 PREVIEW (" + timeTag + ") - Drag to Look | Click for Meteor", x + 8, y + 7, 0xDDFFFFFF, true);
        int endBtnX = x + w - 100;
        drawBtn(g, "skyp_endv", endBtnX, y + 5, 38, 15, 4, skyPrevEnd ? "END" : "OW", skyPrevEnd ? 0xFF7C3AED : 0xCC181B26, 0xFFFFFFFF, skyPrevEnd, mx, my, false);
        drawBtn(g, "skyp_met", x + w - 58, y + 5, 52, 15, 4, "+Meteor", 0xCC181B26, 0xFFFEF08A, false, mx, my, false);

        // Time scrubber bar
        g.drawRoundedRect(timeStartX, barY + 8, timeSliderW, 4, 2, ClientState.UI_BORDER);
        double tPct = skyPrevTicks / 24000.0;
        int fw = (int) Math.round(timeSliderW * tPct);
        if (fw > 2) g.drawRoundedRect(timeStartX, barY + 8, fw, 4, 2, accent);
        g.drawCircleFilled(timeStartX + fw, barY + 10, 4, 0xFFFFFFFF);
        return false;
    }

    private SettingRow skyPresetCardRow(final String id, final String title, final String desc) {
        return new SettingRow() {
            @Override public int height() { return 38; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                boolean active = id.equalsIgnoreCase(ClientConfig.get().getString("sky_preset", "midnight_nebula")) && ClientConfig.get().getBool("sky_enabled", false);
                if (!click) {
                    g.drawGlassCard(x, y, w, 38, menuRad, ClientState.getThemeCardBg(), active ? accent : ClientState.getThemeBorder());
                    g.text(title, x + 12, y + 8, ClientState.UI_TEXT, false);
                    g.text(trimToWidth(g, desc, w - 100), x + 12, y + 21, ClientState.UI_TEXT_MUTED, false);
                }
                if (drawBtn(g, "skypre_" + id, x + w - 76, y + 9, 66, 20, Math.max(2, menuRad / 2), active ? "ACTIVE" : "Apply", active ? accent : 0xFF1E1E28, active ? accentFg : ClientState.UI_TEXT, active, mx, my, click)) {
                    ClientConfig.get().applySkyboxPreset(id);
                    return true;
                }
                return false;
            }
        };
    }

    private SettingRow skyImageFileRow(final String fileName) {
        return new SettingRow() {
            @Override public int height() { return 34; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                String cur = ClientConfig.get().getString("sky_img_file", "");
                boolean sel = fileName.equalsIgnoreCase(cur);
                if (!click) {
                    g.drawGlassCard(x, y, w, 34, menuRad, ClientState.getThemeCardBg(), sel ? accent : ClientState.getThemeBorder());
                    g.text(trimToWidth(g, fileName, w - 95), x + 12, y + 13, sel ? accent : ClientState.UI_TEXT, false);
                }
                if (drawBtn(g, "skyimg_" + fileName, x + w - 76, y + 7, 66, 20, 4, sel ? "ACTIVE" : "Use", sel ? accent : 0xFF1E2232, sel ? accentFg : ClientState.UI_TEXT, sel, mx, my, click)) {
                    ClientConfig.get().setOption("sky_img_file", fileName);
                    ClientConfig.get().setOption("sky_img_enabled", Boolean.TRUE);
                    ClientConfig.get().setOption("sky_enabled", Boolean.TRUE);
                    return true;
                }
                return false;
            }
        };
    }

    private boolean renderSkyboxStudioPage(UiBridge.UiDraw g, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
        ClientConfig cfg = ClientConfig.get();
        boolean skyOn = cfg.getBool("sky_enabled", false);
        if (!click) {
            g.drawGlassCard(cx, cy, cw, 30, menuRad, 0xFF14141B, skyOn ? accent : ClientState.UI_BORDER);
            g.text("Sky Studio (Day, Sunset, Aurora, End & PNG Skybox)", cx + 10, cy + 6, ClientState.UI_TEXT, false);
            g.text("Interactive 360° preview & live time scrubber", cx + 10, cy + 17, ClientState.UI_TEXT_DIM, false);
        }
        if (drawSwitch(g, "sky_master", cx + cw - 48, cy + 6, 38, 18, skyOn, accent, accentFg, mx, my, click)) {
            cfg.setOption("sky_enabled", Boolean.valueOf(!skyOn)); return true;
        }

        if (renderInteractiveSkyPreview(g, cx, cy + 34, cw, mx, my, click, accent, accentFg, menuRad)) return true;

        String[][] tabs = {{"presets","Presets"},{"colors","Sky & Fade"},{"stars","Stars, Galaxy & Planets"},{"celestial","Sun, Moon & Aurora"},{"image","Image PNG"}};
        int tabY = cy + 151;
        if (drawAnimatedTabStrip(g, "sky_tabs", tabs, skySubTab, cx, tabY, cw, mx, my, click, accent, menuRad)) return true;

        int listTop = cy + 176;
        List<SettingRow> rows = new ArrayList<SettingRow>();
        if ("colors".equals(skySubTab)) {
            rows.add(accordionRow("sky_day", "DAYTIME SKY & GRADIENT"));
            if (!foldedAccordions.contains("sky_day")) {
                rows.add(colorRow("Day Zenith Color", "opt:sky_day_zenith"));
                rows.add(colorRow("Day Horizon / Fog Color", "opt:sky_day_horizon"));
                rows.add(sliderRow("Day Sky Brightness", "Scale overall daytime sky intensity (0.2x - 1.6x)", "sky_day_brightness", 0.2, 1.6, 0.05, false));
                rows.add(boolRow("Minecraft Pixel Sky Style", "Use crisp Minecraft pixel-art stars, planets & clouds", "sky_pixel_style", true));
                rows.add(boolRow("Stepped Horizon Bands", "Subtle Minecraft layered sky bands near horizon", "sky_horizon_pixel_bands", true));
            }
            rows.add(accordionRow("sky_sun_set", "SUNRISE / SUNSET GLOW & FADING"));
            if (!foldedAccordions.contains("sky_sun_set")) {
                rows.add(boolRow("Show Sunrise/Sunset Glow", "Render warm horizon glow during dawn & dusk", "sky_sunset_show", true));
                rows.add(colorRow("Sunrise / Sunset Glow Color", "opt:sky_sunset_color"));
                rows.add(sliderRow("Sunset Glow Intensity", "Strength of sunset color & horizon wash (0.0x - 2.0x)", "sky_sunset_intensity", 0.0, 2.0, 0.05, false));
                rows.add(sliderRow("Sunset Spread Scale", "Width/height of sunrise & sunset disc (0.5x - 2.0x)", "sky_sunset_spread", 0.5, 2.0, 0.05, false));
                rows.add(sliderRow("Day-Night Fade Curve", "Controls how smoothly day fades through sunset to night (0.3x - 2.5x)", "sky_fade_curve", 0.3, 2.5, 0.05, false));
            }
            rows.add(accordionRow("sky_night", "NIGHTTIME SKY, END VOID & CHROMA"));
            if (!foldedAccordions.contains("sky_night")) {
                rows.add(colorRow("Night Zenith Color", "opt:sky_night_zenith"));
                rows.add(colorRow("Night Horizon Color", "opt:sky_night_horizon"));
                rows.add(sliderRow("Night Sky Brightness", "Darken or brighten night sky (0.1x - 1.6x)", "sky_night_brightness", 0.1, 1.6, 0.05, false));
                rows.add(sliderRow("Sky Dome Gradient Strength", "Horizon-to-zenith atmospheric gradient band (0% - 100%)", "sky_dome_grad", 0.0, 1.0, 0.05, false));
                rows.add(sliderRow("Horizon Clear Color Blend", "Blend world horizon fog to match skybox (0% - 100%)", "sky_horizon_blend", 0.0, 1.0, 0.05, false));
                rows.add(sliderRow("Rain Sky Keep-Bright", "Prevent rain from darkening your custom sky (0% - 100%)", "sky_rain_dim_override", 0.0, 1.0, 0.05, false));
                rows.add(boolRow("Chroma RGB Sky Wave", "Animate sky colors through a smooth RGB spectrum", "sky_chroma", false));
                rows.add(sliderRow("Chroma Cycle Speed", "Speed of Chroma sky color cycle (0.1x - 3.0x)", "sky_chroma_speed", 0.1, 3.0, 0.1, false));
                rows.add(boolRow("Custom End Sky Tint", "Tint The End sky & horizon fog", "sky_end_custom", false));
                rows.add(colorRow("End Sky Tint Color", "opt:sky_end_tint"));
            }
        } else if ("stars".equals(skySubTab)) {
            rows.add(accordionRow("sky_st_main", "STARFIELD GEOMETRY & TWINKLE"));
            if (!foldedAccordions.contains("sky_st_main")) {
                rows.add(boolRow("Show Stars", "Enable custom procedural starfield", "sky_stars_show", true));
                rows.add(cycleRow("Star Shape", "Vanilla, Square, Diamond, Cross, Starburst, Circle, or Mixed", "sky_star_shape", SKY_STAR_SHAPES));
                rows.add(sliderRow("Star Density", "Number of procedural stars (0.2x - 4.0x)", "sky_star_density", 0.2, 4.0, 0.1, false));
                rows.add(sliderRow("Star Size", "Scale individual star size (0.4x - 2.8x)", "sky_star_size", 0.4, 2.8, 0.05, false));
                rows.add(sliderRow("Star Brightness", "Overall star glow brightness (0.2x - 2.5x)", "sky_star_brightness", 0.2, 2.5, 0.05, false));
                rows.add(boolRow("Visible Daytime Stars", "Keep stars faintly or brightly visible during the day", "sky_day_stars", false));
                rows.add(sliderRow("Daytime Star Opacity", "Visibility of stars in full daylight (5% - 100%)", "sky_day_star_alpha", 0.05, 1.0, 0.05, false));
                rows.add(sliderRow("Twinkle Speed", "Speed of organic star shimmering (0.0x - 3.0x)", "sky_star_twinkle_speed", 0.0, 3.0, 0.1, false));
                rows.add(sliderRow("Twinkle Depth", "How strongly stars pulse in brightness (0% - 100%)", "sky_star_twinkle_depth", 0.0, 1.0, 0.05, false));
                rows.add(cycleRow("Star Color Mode", "White, Realistic Spectral, Custom Color, or Chroma", "sky_star_color_mode", SKY_STAR_COL_MODES));
                rows.add(colorRow("Custom Star Color", "opt:sky_star_color"));
                rows.add(sliderRow("Star Rotation Speed", "Celestial sphere spin multiplier (0.0x - 4.0x)", "sky_star_spin_speed", 0.0, 4.0, 0.1, false));
            }
            rows.add(accordionRow("sky_planets", "CELESTIAL PLANETS"));
            if (!foldedAccordions.contains("sky_planets")) {
                rows.add(boolRow("Show Celestial Planets", "Render high-res ringed gas giants & exoplanets in the sky", "sky_planets_enabled", true));
                rows.add(sliderRow("Planet Size", "Scale planets across the sky dome (0.5x - 2.5x)", "sky_planet_scale", 0.50, 2.50, 0.05, false));
                rows.add(sliderRow("Planet Opacity", "Blend intensity of sky planets (20% - 100%)", "sky_planet_alpha", 0.20, 1.00, 0.05, false));
            }
            rows.add(accordionRow("sky_gal", "MILKY WAY GALAXY & SHOOTING STARS"));
            if (!foldedAccordions.contains("sky_gal")) {
                rows.add(boolRow("Milky Way Galaxy Band", "Render a glowing dual-tone nebula band across the sky", "sky_galaxy_enabled", true));
                rows.add(colorRow("Galaxy Core Color 1", "opt:sky_galaxy_col1"));
                rows.add(colorRow("Galaxy Core Color 2", "opt:sky_galaxy_col2"));
                rows.add(sliderRow("Galaxy Band Opacity", "Brightness of the Milky Way band (10% - 100%)", "sky_galaxy_alpha", 0.1, 1.0, 0.05, false));
                rows.add(sliderRow("Galaxy Tilt Angle", "Tilt angle across the sky sphere (0 - 180 deg)", "sky_galaxy_tilt", 0.0, 180.0, 5.0, true));
                rows.add(boolRow("Shooting Stars", "Periodic animated shooting stars streaking overhead", "sky_shooting_stars", true));
                rows.add(sliderRow("Shooting Star Frequency", "How often meteors streak across the sky (0.2x - 3.0x)", "sky_shooting_freq", 0.2, 3.0, 0.1, false));
                rows.add(sliderRow("Shooting Star Length", "Trail length of shooting stars (0.5x - 2.5x)", "sky_shooting_len", 0.5, 2.5, 0.1, false));
                rows.add(colorRow("Shooting Star Color", "opt:sky_shooting_color"));
            }
        } else if ("celestial".equals(skySubTab)) {
            rows.add(accordionRow("sky_sunmoon", "SUN & MOON CUSTOMIZATION"));
            if (!foldedAccordions.contains("sky_sunmoon")) {
                rows.add(boolRow("Show Sun", "Toggle Sun visibility", "sky_sun_show", true));
                rows.add(sliderRow("Sun Size", "Resize the Sun disc (0.3x - 3.5x)", "sky_sun_scale", 0.3, 3.5, 0.05, false));
                rows.add(sliderRow("Sun Glow Halo", "Soft radial glow halo around the Sun (0% - 100%)", "sky_sun_halo", 0.0, 1.0, 0.05, false));
                rows.add(colorRow("Sun Tint Color", "opt:sky_sun_color"));
                rows.add(boolRow("Show Moon", "Toggle Moon visibility", "sky_moon_show", true));
                rows.add(sliderRow("Moon Size", "Resize the Moon disc (0.3x - 3.5x)", "sky_moon_scale", 0.3, 3.5, 0.05, false));
                rows.add(sliderRow("Moon Glow Halo", "Soft radial glow halo around the Moon (0% - 100%)", "sky_moon_halo", 0.0, 1.0, 0.05, false));
                rows.add(cycleRow("Moon Phase Override", "Vanilla cycle or lock Full/Crescent/Quarter/New", "sky_moon_phase", SKY_MOON_PHASES));
                rows.add(colorRow("Moon Tint Color", "opt:sky_moon_color"));
                rows.add(sliderRow("Celestial Spin Speed", "Sun & Moon orbit speed multiplier (0.0x - 4.0x)", "sky_celestial_speed", 0.0, 4.0, 0.1, false));
            }
            rows.add(accordionRow("sky_aur", "AURORA BOREALIS CURTAINS"));
            if (!foldedAccordions.contains("sky_aur")) {
                rows.add(boolRow("Aurora Borealis", "Animated northern lights curtains across the night sky", "sky_aurora_enabled", false));
                rows.add(boolRow("Show Aurora During Day", "Keep aurora curtains visible in daylight too", "sky_aurora_always", false));
                rows.add(colorRow("Aurora Primary Color", "opt:sky_aurora_col1"));
                rows.add(colorRow("Aurora Secondary Color", "opt:sky_aurora_col2"));
                rows.add(sliderRow("Aurora Opacity", "Curtain glow intensity (10% - 100%)", "sky_aurora_alpha", 0.1, 1.0, 0.05, false));
                rows.add(sliderRow("Aurora Wave Speed", "Speed of curtain ripples (0.2x - 3.0x)", "sky_aurora_speed", 0.2, 3.0, 0.1, false));
                rows.add(sliderRow("Aurora Curtain Height", "Vertical reach of aurora ribbons (0.2x - 1.0x)", "sky_aurora_height", 0.2, 1.0, 0.05, false));
            }
        } else if ("image".equals(skySubTab)) {
            rows.add(boolRow("Enable PNG Skybox Overlay", "Render a custom equirectangular/panorama PNG onto the sky dome", "sky_img_enabled", false));
            rows.add(actionRow("Open Skyboxes Folder", "Drop .png panorama skybox textures into config/aetheria/skyboxes", "sky_open_dir"));
            rows.add(sliderRow("Skybox Image Opacity", "Blend image skybox over sky gradients (10% - 100%)", "sky_img_alpha", 0.1, 1.0, 0.05, false));
            rows.add(sliderRow("Image Rotation Speed", "Slowly rotate custom skybox panorama (0.0x - 3.0x)", "sky_img_speed", 0.0, 3.0, 0.05, false));
            rows.add(sliderRow("Image Vertical Tilt", "Pitch offset in degrees (-45 to +45)", "sky_img_tilt", -45.0, 45.0, 1.0, true));
            rows.add(colorRow("Image Tint Color", "opt:sky_img_tint"));
            rows.add(boolRow("Hide Sun/Moon Behind Image", "Hide vanilla Sun & Moon when PNG skybox is active", "sky_img_hide_celestials", false));
            String[] imgs = uiHostBridge != null ? uiHostBridge.listSkyboxImages() : new String[0];
            if (imgs.length > 0) {
                rows.add(accordionRow("sky_img_list", "AVAILABLE SKYBOX PNGs (" + imgs.length + ")"));
                if (!foldedAccordions.contains("sky_img_list")) {
                    for (int i = 0; i < imgs.length; i++) rows.add(skyImageFileRow(imgs[i]));
                }
            }
        } else {
            rows.add(actionRow("Export Skybox Code", "Copy your full Sky Studio preset to clipboard", "sky_export"));
            rows.add(actionRow("Import Skybox Code", "Apply AETHSKY1:... code from clipboard", "sky_import"));
            rows.add(skyPresetCardRow("midnight_nebula", "Midnight Nebula", "Deep indigo sky, Milky Way core, mixed spectral stars & shooting stars"));
            rows.add(skyPresetCardRow("northern_aurora", "Northern Aurora", "Crisp arctic night with shimmering emerald-violet Aurora Borealis"));
            rows.add(skyPresetCardRow("synthwave", "Violet Horizon", "Magenta-violet twilight gradient with solar bloom & flare stars"));
            rows.add(skyPresetCardRow("blood_moon", "Crimson Eclipse", "Deep crimson horizon, enlarged lunar disc & daytime starfield"));
            rows.add(skyPresetCardRow("golden_celestial", "Golden Celestial", "Rich golden-amber sunset glow, warm sun halo & shooting stars"));
            rows.add(skyPresetCardRow("cherry_dusk", "Cherry Blossom Dusk", "Pastel lavender & rose twilight with soft pink aurora"));
            rows.add(skyPresetCardRow("supernova", "Deep Starfield", "3.6x high-density spectral starfield, galactic dust & meteors"));
            rows.add(skyPresetCardRow("solar_flare", "Solar Flare", "Blazing 2.8x sun with vivid orange-gold atmospheric scatter"));
            rows.add(skyPresetCardRow("cyber_void", "Monochrome Void", "High-contrast obsidian sky dome with crisp cyan stars"));
            rows.add(skyPresetCardRow("vanilla_plus", "Vanilla+", "Enhanced clean Minecraft sky with diamond stars & subtle shooting stars"));
        }
        return renderScrollableRows(g, rows, cx, listTop, cw - 10, (cy + ch) - listTop, cw, mx, my, click, accent, accentFg, menuRad);
    }

    private boolean drawAnimatedTabStrip(UiBridge.UiDraw g, String stripId, String[][] tabs, String activeId, int x, int y, int maxW, int mx, int my, boolean click, int accent, int menuRad) {
        if (!click) subTabBar.renderPillAndNotch(g, accent, Math.max(2, menuRad / 2));
        int oldIdx = stripPrevIdx.getOrDefault(stripId, Integer.valueOf(0)).intValue();
        int tx = x;
        for (int i = 0; i < tabs.length; i++) {
            String tKey = stripId + "_" + tabs[i][0];
            boolean sel = activeId.equals(tabs[i][0]);
            if (sel) oldIdx = i;
            int exp = subTabBar.expandPixels(tKey, sel, frameDt, 6);
            int tw = g.textWidth(tabs[i][1]) + 12 + exp;
            if (tx + tw > x + maxW) break;
            if (sel && !click) subTabBar.updateTarget(tKey, tx, y, tw, 19, frameDt);
            if (drawBtn(g, tKey, tx, y, tw, 19, Math.max(2, menuRad / 2), tabs[i][1], sel ? 0x00000000 : 0xFF16161E, sel ? accent : ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                pageGlide.trigger(oldIdx, i);
                stripPrevIdx.put(stripId, Integer.valueOf(i));
                if ("sky_tabs".equals(stripId)) skySubTab = tabs[i][0];
                else if ("set_tabs".equals(stripId)) settingsSubTab = tabs[i][0];
                else if ("mod_tabs".equals(stripId)) inspectorTab = tabs[i][0];
                else if ("amb_tabs".equals(stripId)) ambientSubTab = tabs[i][0];
                else if ("chat_tabs".equals(stripId)) chatSubTab = tabs[i][0];
                resetScroll();
                return true;
            }
            tx += tw + 4;
        }
        return false;
    }

    private boolean renderWaypointsPage(UiBridge.UiDraw g, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
        ClientConfig cfg = ClientConfig.get(); String curW = ClientState.getCurrentWorldKey();
        boolean globalHide = cfg.getBool("wp_hide_coords", false);
        String hdrCoords = globalHide ? "***, ***, ***" : (ClientState.getPlayerX() + ", " + ClientState.getPlayerY() + ", " + ClientState.getPlayerZ());
        String hdrLine = "Waypoints (" + curW + ") \u2022 XYZ: " + hdrCoords;
        int hdrEyeX = cx + 10 + g.textWidth(hdrLine) + 6, hdrEyeY = cy + 6;
        boolean hdrEyeHov = mx >= hdrEyeX && mx <= hdrEyeX + 14 && my >= hdrEyeY && my <= hdrEyeY + 11;
        if (!click) {
            g.drawGlassCard(cx, cy, cw, 34, menuRad, 0xFF14141B, accent);
            g.text(hdrLine, cx + 10, cy + 8, ClientState.UI_TEXT, false);
            drawEyeIcon(g, hdrEyeX, hdrEyeY, globalHide, hdrEyeHov, accent);
            if (hdrEyeHov) hoveredTooltip = globalHide ? "Show All Waypoint Coordinates" : "Hide All Waypoint Coordinates";
            g.text("Click '+ New WP' to morph into creator or 'Cfg' to customize any waypoint", cx + 10, cy + 20, ClientState.UI_TEXT_MUTED, false);
        } else if (hdrEyeHov) {
            g.playClickSound(); cfg.setOption("wp_hide_coords", Boolean.valueOf(!globalHide)); return true;
        }

        int addY = cy + 40, wpInW = cw - 96;
        if (!click) {
            g.drawGlassCard(cx, addY, cw, 24, Math.max(4, menuRad / 2), 0xFF141724, ClientState.getThemeBorder());
            inputGlow.drawInputBox(g, "wp_new_name", cx + 3, addY + 2, wpInW, 20, 4, waypointInputFocused, accent, frameDt);
            g.text(waypointNameInput.isEmpty() ? (waypointInputFocused ? "_" : "Type waypoint name...") : (waypointNameInput + (waypointInputFocused ? "_" : "")), cx + 9, addY + 8, waypointNameInput.isEmpty() ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
            drawBtn(g, "wp_save_here", cx + wpInW + 7, addY + 2, 86, 20, 4, "Save Here", accent, accentFg, true, mx, my, false);
        } else {
            if (mx >= cx + 3 && mx <= cx + 3 + wpInW && my >= addY + 2 && my <= addY + 22) {
                g.playClickSound(); clearAllTextFocus(); waypointInputFocused = true; return true;
            }
            if (drawBtn(g, "wp_save_here", cx + wpInW + 7, addY + 2, 86, 20, 4, "Save Here", accent, accentFg, true, mx, my, true)) {
                cfg.addWaypointAt(waypointNameInput.trim(), ClientState.getPlayerX(), ClientState.getPlayerY(), ClientState.getPlayerZ(), ClientState.getPlayerDim(), curW);
                waypointNameInput = ""; waypointInputFocused = false; return true;
            }
        }

        int fy = cy + 68;
        String st = cfg.getString("wp_style", "lunar");
        if (drawBtn(g, "wp_f_scope", cx, fy, 118, 18, 5, wpShowAllWorlds ? "Scope: All Worlds" : "Scope: This World", wpShowAllWorlds ? 0xFF1A1A24 : ClientState.withAlpha(accent, 40), ClientState.UI_TEXT, false, mx, my, click)) { wpShowAllWorlds = !wpShowAllWorlds; resetScroll(); return true; }
        if (drawBtn(g, "wp_f_style", cx + 124, fy, 92, 18, 5, "Style: " + st.toUpperCase(), 0xFF1A1A24, ClientState.UI_TEXT, false, mx, my, click)) { int nx = 0; for (int i = 0; i < WP_STYLES.length; i++) if (WP_STYLES[i].equalsIgnoreCase(st)) nx = (i + 1) % WP_STYLES.length; cfg.setOption("wp_style", WP_STYLES[nx]); return true; }
        boolean ad = cfg.getBool("wp_auto_death", true);
        if (drawBtn(g, "wp_f_death", cx + 222, fy, 102, 18, 5, "AutoDeath: " + (ad ? "ON" : "OFF"), ad ? ClientState.withAlpha(accent, 40) : 0xFF1A1A24, ClientState.UI_TEXT, false, mx, my, click)) { cfg.setOption("wp_auto_death", Boolean.valueOf(!ad)); return true; }
        boolean ns = cfg.getBool("wp_nether_sync", true);
        if (drawBtn(g, "wp_f_nether", cx + 330, fy, 88, 18, 5, "Nether: " + (ns ? "ON" : "OFF"), ns ? ClientState.withAlpha(accent, 40) : 0xFF1A1A24, ClientState.UI_TEXT, false, mx, my, click)) { cfg.setOption("wp_nether_sync", Boolean.valueOf(!ns)); return true; }
        List<ClientConfig.Waypoint> shown = new ArrayList<ClientConfig.Waypoint>();
        for (int i = 0; i < cfg.waypoints.size(); i++) {
            ClientConfig.Waypoint wp = cfg.waypoints.get(i);
            if (wpShowAllWorlds || ClientState.isWaypointInWorld(wp, curW)) shown.add(wp);
        }
        int listY = cy + 92, listH = ch - 92, rowH = 38, gap = 6, rw = cw - 10;
        int totalH = Math.max(0, shown.size() * (rowH + gap) - gap); maxScrollPx = Math.max(0, totalH - listH); scrollPhys.setMaxScroll(maxScrollPx);
        int curScroll = scrollPhys.posInt();
        if (!click && shown.isEmpty()) g.text("No waypoints in this server/world yet. Click '+ New Waypoint' above!", cx + 8, listY + 14, ClientState.UI_TEXT_MUTED, false);
        for (int i = 0; i < shown.size(); i++) {
            int ry = listY + i * (rowH + gap) - curScroll;
            if (ry >= listY && ry + rowH <= listY + listH) {
                boolean fPushed = !click && foldDown.pushFold(g, cx, ry, rowH, i);
                try {
                    if (waypointRow(shown.get(i)).renderOrHandle(g, cx, ry, rw, mx, my, click, accent, accentFg, menuRad)) return true;
                    if (!click) foldDown.drawFoldCrease(g, cx, ry, rw, rowH, i);
                } finally { if (fPushed) g.popTransform(); }
            }
        }
        if (!click && maxScrollPx > 0) drawScrollbar(g, cx + cw - 4, listY, listH, totalH, curScroll, accent);
        return false;
    }

    private boolean renderWaypointSettingsPage(UiBridge.UiDraw g, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
        final ClientConfig.Waypoint wp = findWaypoint(editingWaypointId);
        if (wp == null) { editingWaypointId = null; editingWpField = ""; return false; }

        if (drawBtn(g, "wp_back", cx, cy, 56, 20, Math.max(2, menuRad / 2), "< Back", 0xFF191922, ClientState.UI_TEXT, false, mx, my, click)) {
            commitWpField(); editingWaypointId = null; resetScroll(); return true;
        }
        if (!click) g.text("Waypoint: " + wp.name, cx + 64, cy + 6, ClientState.UI_TEXT, false);
        if (drawBtn(g, "wp_shr_edit", cx + cw - 164, cy, 52, 20, Math.max(2, menuRad / 2), "Share", accent, accentFg, true, mx, my, click)) { SharedChatFeatures.openShareModal(wp); return true; }
        if (drawBtn(g, "wp_del_edit", cx + cw - 106, cy, 52, 20, Math.max(2, menuRad / 2), "Delete", 0xFF3B1A1E, 0xFFFFFFFF, false, mx, my, click)) {
            ClientConfig.get().removeWaypoint(wp.id); editingWaypointId = null; editingWpField = ""; resetScroll(); return true;
        }
        if (drawSwitch(g, "wp_tog_edit", cx + cw - 46, cy + 1, 46, 18, wp.enabled, accent, accentFg, mx, my, click)) {
            wp.enabled = !wp.enabled; ClientConfig.get().save(); return true;
        }

        List<SettingRow> rows = new ArrayList<SettingRow>();
        rows.add(new SettingRow() {
            @Override public int height() { return 36; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g2, int x, int y, int w, int mx2, int my2, boolean ck, int ac, int afg, int mr) {
                boolean foc = "name".equals(editingWpField);
                if (!ck) {
                    g2.drawGlassCard(x, y, w, 36, mr, 0xFF14141B, foc ? ac : ClientState.UI_BORDER);
                    g2.text("Waypoint Name", x + 12, y + 8, ClientState.UI_TEXT, false);
                    g2.text("Click box to rename", x + 12, y + 20, ClientState.UI_TEXT_DIM, false);
                    int bx = x + w - 170;
                    g2.drawGlassCard(bx, y + 7, 158, 22, 5, ClientState.UI_INPUT, foc ? ac : ClientState.UI_BORDER_HOV);
                    g2.text((foc ? wpEditBuf + "_" : wp.name), bx + 7, y + 14, ClientState.UI_TEXT, false);
                } else if (mx2 >= x + w - 170 && mx2 <= x + w - 12 && my2 >= y + 7 && my2 <= y + 29) {
                    g2.playClickSound(); commitWpField(); editingWpField = "name"; wpEditBuf = wp.name; return true;
                }
                return false;
            }
        });
        rows.add(new SettingRow() {
            @Override public int height() { return 36; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g2, int x, int y, int w, int mx2, int my2, boolean ck, int ac, int afg, int mr) {
                String cur = (wp.style == null || wp.style.isEmpty()) ? "global" : wp.style;
                if (!ck) {
                    g2.drawGlassCard(x, y, w, 36, mr, 0xFF14141B, ClientState.UI_BORDER);
                    g2.text("Waypoint Type / Style", x + 12, y + 8, ClientState.UI_TEXT, false);
                    g2.text("Global, Pill Card, 3D Block, Dot, or Beacon", x + 12, y + 20, ClientState.UI_TEXT_DIM, false);
                }
                if (drawDropdownTrigger(g2, "wps_type_" + wp.id, x + w - 114, y + 8, 104, 20, cur, formatDropdownLabel(cur), WP_EDIT_STYLES, null, "wp_style", wp.id, "", ac, mx2, my2, ck)) {
                    return true;
                }
                return false;
            }
        });
        rows.add(sliderRow("Corner Roundness", "Individual card roundness for this waypoint (0-20px)", "wp_rad:" + wp.id, 0, 20, 1, true));
        rows.add(sliderRow("Waypoint Size", "Scale this waypoint in-world (0.40x-2.50x)", "wp_scale:" + wp.id, 0.40, 2.50, 0.05, false));
        rows.add(new SettingRow() {
            @Override public int height() { return 36; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g2, int x, int y, int w, int mx2, int my2, boolean ck, int ac, int afg, int mr) {
                if (!ck) { g2.drawGlassCard(x, y, w, 36, mr, 0xFF14141B, ClientState.UI_BORDER); g2.text("Hide Coordinates", x + 12, y + 8, ClientState.UI_TEXT, false); g2.text("Hide X, Y, Z coordinates for this waypoint", x + 12, y + 20, ClientState.UI_TEXT_DIM, false); }
                if (drawSwitch(g2, "wp_hc_" + wp.id, x + w - 48, y + 9, 38, 18, wp.hideCoords, ac, afg, mx2, my2, ck)) { wp.hideCoords = !wp.hideCoords; ClientConfig.get().save(); return true; }
                return false;
            }
        });
        rows.add(colorRow("Exact Waypoint Color", "wp:" + wp.id));
        rows.add(wpCoordRow(wp, "X Coordinate", "x"));
        rows.add(wpCoordRow(wp, "Y Coordinate", "y"));
        rows.add(wpCoordRow(wp, "Z Coordinate", "z"));
        rows.add(new SettingRow() {
            @Override public int height() { return 36; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g2, int x, int y, int w, int mx2, int my2, boolean ck, int ac, int afg, int mr) {
                String dim = (wp.dimension == null || wp.dimension.isEmpty()) ? "minecraft:overworld" : wp.dimension;
                if (!ck) {
                    g2.drawGlassCard(x, y, w, 36, mr, 0xFF14141B, ClientState.UI_BORDER);
                    g2.text("Dimension & World Scope", x + 12, y + 8, ClientState.UI_TEXT, false);
                    g2.text("World: " + (wp.worldId == null ? "global" : wp.worldId), x + 12, y + 20, ClientState.UI_TEXT_DIM, false);
                }
                if (drawBtn(g2, "wp_pos_here", x + w - 258, y + 8, 82, 20, 5, "Use My Pos", ac, afg, true, mx2, my2, ck)) {
                    wp.x = ClientState.getPlayerX(); wp.y = ClientState.getPlayerY(); wp.z = ClientState.getPlayerZ();
                    wp.dimension = ClientState.getPlayerDim(); ClientConfig.get().save(); return true;
                }
                if (drawBtn(g2, "wp_dim_" + wp.id, x + w - 170, y + 8, 86, 20, 5, dim.replace("minecraft:", "").toUpperCase(), 0xFF1E1E28, ClientState.UI_TEXT, false, mx2, my2, ck)) {
                    int nx = 0; for (int i = 0; i < WP_DIMS.length; i++) if (WP_DIMS[i].equalsIgnoreCase(dim)) nx = (i + 1) % WP_DIMS.length;
                    wp.dimension = WP_DIMS[nx]; ClientConfig.get().save(); return true;
                }
                boolean isGlob = "global".equalsIgnoreCase(wp.worldId);
                if (drawBtn(g2, "wp_wid_" + wp.id, x + w - 78, y + 8, 68, 20, 5, isGlob ? "GLOBAL" : "WORLD", 0xFF1E1E28, ClientState.UI_TEXT_MUTED, false, mx2, my2, ck)) {
                    wp.worldId = isGlob ? ClientState.getCurrentWorldKey() : "global"; ClientConfig.get().save(); return true;
                }
                return false;
            }
        });

        return renderScrollableRows(g, rows, cx, cy + 26, cw - 10, ch - 26, cw, mx, my, click, accent, accentFg, menuRad);
    }

    private SettingRow wpCoordRow(final ClientConfig.Waypoint wp, final String label, final String axis) {
        return new SettingRow() {
            @Override public int height() { return 36; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                int val = "x".equals(axis) ? wp.x : ("y".equals(axis) ? wp.y : wp.z);
                boolean foc = axis.equals(editingWpField);
                if (!click) {
                    g.drawGlassCard(x, y, w, 36, menuRad, 0xFF14141B, foc ? accent : ClientState.UI_BORDER);
                    g.text(label, x + 12, y + 14, ClientState.UI_TEXT, false);
                }
                int bx = x + w - 216;
                if (drawBtn(g, "wpc_m10_" + axis, bx, y + 8, 28, 20, 4, "-10", 0xFF1A1A24, ClientState.UI_TEXT_MUTED, false, mx, my, click)) { adjustWpAxis(wp, axis, -10); return true; }
                if (drawBtn(g, "wpc_m1_" + axis, bx + 31, y + 8, 24, 20, 4, "-1", 0xFF1A1A24, ClientState.UI_TEXT_MUTED, false, mx, my, click)) { adjustWpAxis(wp, axis, -1); return true; }
                boolean boxHov = mx >= bx + 58 && mx <= bx + 138 && my >= y + 7 && my <= y + 29;
                if (!click) {
                    g.drawGlassCard(bx + 58, y + 7, 80, 22, 5, ClientState.UI_INPUT, foc ? accent : (boxHov ? ClientState.UI_BORDER_HOV : ClientState.UI_BORDER));
                    String shown = foc ? (wpEditBuf + "_") : String.valueOf(val);
                    g.text(shown, bx + 64, y + 14, ClientState.UI_TEXT, false);
                } else if (boxHov) {
                    g.playClickSound(); commitWpField(); editingWpField = axis; wpEditBuf = String.valueOf(val); return true;
                }
                if (drawBtn(g, "wpc_p1_" + axis, bx + 141, y + 8, 24, 20, 4, "+1", 0xFF1A1A24, ClientState.UI_TEXT_MUTED, false, mx, my, click)) { adjustWpAxis(wp, axis, 1); return true; }
                if (drawBtn(g, "wpc_p10_" + axis, bx + 168, y + 8, 30, 20, 4, "+10", 0xFF1A1A24, ClientState.UI_TEXT_MUTED, false, mx, my, click)) { adjustWpAxis(wp, axis, 10); return true; }
                return false;
            }
        };
    }

    private void adjustWpAxis(ClientConfig.Waypoint wp, String axis, int delta) {
        commitWpField();
        if ("x".equals(axis)) wp.x += delta; else if ("y".equals(axis)) wp.y += delta; else wp.z += delta;
        ClientConfig.get().save();
    }

    private void applySkinInputForEditingAcc() {
        ClientConfig.AccountEntry a = ClientConfig.get().findAccount(editingAccountId);
        if (a == null || uiHostBridge == null) return;
        String raw = skinUserInput.trim();
        if (raw.isEmpty()) return;
        if (raw.toLowerCase().endsWith(".png") && !raw.startsWith("http")) {
            try {
                byte[] b = java.nio.file.Files.readAllBytes(java.nio.file.Path.of(raw.replace("\"", "")));
                uiHostBridge.applyLiveSkinFromPng(a.name, b, a.skinSlim);
                skinInputFocused = false;
                return;
            } catch (Throwable ex) {
                MicrosoftAuth.statusMsg = "Could not load file: " + ex.getMessage();
                return;
            }
        }
        uiHostBridge.applyLiveSkinFromUsername(a.name, raw, a.skinSlim);
        skinInputFocused = false;
    }

    private boolean renderAccountsPage(UiBridge.UiDraw g, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
        ClientConfig cfg = ClientConfig.get();
        String curName = g.currentUsername();
        String curUuid = g.currentUuid();
        boolean curMsa = "msa".equalsIgnoreCase(g.currentAccountType());
        if (!click) {
            g.drawGlassCard(cx, cy, cw, 38, menuRad, 0xFF14141B, curMsa ? 0xFF10B981 : accent);
            g.drawRoundedRect(cx + 8, cy + 7, 24, 24, 5, ClientState.withAlpha(curMsa ? 0xFF10B981 : accent, 45));
            if (g.supportsPlayerHead()) {
                g.drawPlayerHead(curName, curUuid, cx + 9, cy + 8, 22);
            } else {
                String ini = curName.isEmpty() ? "P" : curName.substring(0, 1).toUpperCase();
                g.text(ini, cx + 20 - g.textWidth(ini) / 2, cy + 15, curMsa ? 0xFF10B981 : accent, false);
            }
            g.text((curMsa ? "[MSA] " : "[ALT] ") + curName, cx + 40, cy + 9, ClientState.UI_TEXT, false);
            String stLine = !MicrosoftAuth.statusMsg.isEmpty() ? MicrosoftAuth.statusMsg : "OAuth auto-refresh enabled • Save current profile or sign in";
            g.text(trimToWidth(g, stLine, cw - 208), cx + 40, cy + 22, (MicrosoftAuth.busy || MicrosoftAuth.oauthPending) ? 0xFFF59E0B : ClientState.UI_TEXT_MUTED, false);
        }
        String oauthLbl = MicrosoftAuth.oauthPending ? "Cancel" : "OAuth Login";
        if (drawBtn(g, "acc_oauth", cx + cw - 166, cy + 9, 82, 20, Math.max(2, menuRad / 2), oauthLbl, MicrosoftAuth.oauthPending ? 0xFF3B1A1E : accent, MicrosoftAuth.oauthPending ? 0xFFFFFFFF : accentFg, !MicrosoftAuth.oauthPending, mx, my, click)) {
            if (MicrosoftAuth.oauthPending) MicrosoftAuth.cancelOAuthLogin();
            else MicrosoftAuth.startOAuthLoginAsync(uiHostBridge);
            return true;
        }
        if (drawBtn(g, "acc_savecur", cx + cw - 78, cy + 9, 68, 20, Math.max(2, menuRad / 2), "Save Cur", 0xFF1E1E28, ClientState.UI_TEXT, false, mx, my, click)) {
            String curTok = g.currentAccessToken(); boolean realMsa = curMsa || (curTok != null && curTok.length() > 16); cfg.addOrUpdateAccount(curName, realMsa ? "msa" : "offline", realMsa ? "Main" : "Alt", curUuid, curTok, "", 0L);
            accStatusMsg = "Saved " + curName + ".";
            MicrosoftAuth.statusMsg = "Saved profile card: " + curName;
            return true;
        }

        int gridTop = cy + 44;
        if (MicrosoftAuth.oauthPending && !MicrosoftAuth.userCode.isEmpty()) {
            if (!click) {
                g.drawGlassCard(cx, gridTop, cw, 24, 5, 0xFF161D2C, accent);
                g.text("OAuth Code: " + MicrosoftAuth.userCode + "  (Enter in browser - waiting...)", cx + 10, gridTop + 8, ClientState.UI_TEXT, false);
            }
            if (drawBtn(g, "acc_ocpy", cx + cw - 134, gridTop + 3, 56, 18, 4, "Copy", 0xFF1E2232, ClientState.UI_TEXT, false, mx, my, click)) {
                g.setClipboardText(MicrosoftAuth.userCode); return true;
            }
            if (drawBtn(g, "acc_oopn", cx + cw - 74, gridTop + 3, 66, 18, 4, "Open Link", accent, accentFg, true, mx, my, click)) {
                String u = MicrosoftAuth.verificationUri.isEmpty() ? "https://www.microsoft.com/link" : MicrosoftAuth.verificationUri;
                g.openUrl(u + "?otc=" + MicrosoftAuth.userCode);
                return true;
            }
            gridTop += 30;
        }

        List<ClientConfig.AccountEntry> shown = new ArrayList<ClientConfig.AccountEntry>();
        for (int pass = 0; pass < 2; pass++) {
            for (ClientConfig.AccountEntry a : cfg.accounts) if ((pass == 0) == a.pinned) shown.add(a);
        }

        int listH = (cy + ch) - gridTop;
        int cols = Math.max(2, Math.min(3, (cw - 6) / 140));
        int gap = 6, cardW = (cw - 6 - gap * (cols - 1)) / cols, cardH = 122;
        int rowsCount = (int) Math.ceil(shown.size() / (double) cols);
        int totalH = Math.max(0, rowsCount * (cardH + gap) - gap);
        maxScrollPx = Math.max(0, totalH - listH); scrollPhys.setMaxScroll(maxScrollPx);
        int curScroll = scrollPhys.posInt();

        if (!click) g.enableScissor(cx - 2, gridTop, cx + cw, cy + ch);
        if (!click && shown.isEmpty()) {
            g.text("No saved profile cards yet. Click 'OAuth Login' or 'Save Cur' above!", cx + 8, gridTop + 16, ClientState.UI_TEXT_MUTED, false);
        }

        for (int i = 0; i < shown.size(); i++) {
            ClientConfig.AccountEntry a = shown.get(i);
            int bx = cx + (i % cols) * (cardW + gap);
            int by = gridTop + (i / cols) * (cardH + gap) - curScroll;
            if (by + cardH < gridTop || by > cy + ch) continue;

            boolean inUse = a.name.equalsIgnoreCase(curName);
            boolean isMsa = "msa".equalsIgnoreCase(a.type);
            boolean hov = mx >= bx && mx <= bx + cardW && my >= Math.max(gridTop, by) && my <= Math.min(cy + ch, by + cardH);
            float cSc = !click ? hoverScale.scaleFor("acard_" + a.id, hov, frameDt, 1.035F) : 1.0F;
            boolean cPushed = !click && SharedAnimationEngine.HoverScaleHelper.push(g, bx + cardW * 0.5F, by + cardH * 0.5F, cSc);
            try {
                if (!click) {
                    int cardBrd = inUse ? (isMsa ? 0xFF10B981 : accent) : ClientState.getThemeBorder();
                    g.drawGlassCard(bx, by, cardW, cardH, menuRad, ClientState.lerpColor(ClientState.getThemeCardBg(), ClientState.getThemeCardHoverBg(), animHover("acard_" + a.id, hov)), cardBrd);
                    g.drawCircleFilled(bx + 9, by + 11, 3, inUse ? (isMsa ? 0xFF10B981 : accent) : (isMsa ? 0xFF059669 : ClientState.UI_TEXT_DIM));

                    int headSz = 34;
                    int hx = bx + (cardW - headSz) / 2, hy = by + 9;
                    g.drawGlassCard(hx - 2, hy - 2, headSz + 4, headSz + 4, 6, 0xFF0C0E14, inUse ? accent : ClientState.UI_BORDER);
                    if (g.supportsPlayerHead()) {
                        g.drawPlayerHead(a.name, a.uuid, hx, hy, headSz);
                    } else {
                        String ini = a.name.isEmpty() ? "P" : a.name.substring(0, 1).toUpperCase();
                        g.text(ini, hx + headSz / 2 - g.textWidth(ini) / 2, hy + 13, accent, false);
                    }

                    String dispName = trimToWidth(g, a.name, cardW - 14);
                    g.text(dispName, bx + (cardW - g.textWidth(dispName)) / 2, by + 50, inUse ? 0xFFFFFFFF : ClientState.UI_TEXT, false);
                    String sub = isMsa ? ("MSA" + (a.refreshToken != null && !a.refreshToken.isEmpty() ? " \u2022 Auto" : "")) : "Offline";
                    g.text(sub, bx + (cardW - g.textWidth(sub)) / 2, by + 61, isMsa ? 0xFF34D399 : ClientState.UI_TEXT_DIM, false);
                }

                if ((!click || (my >= gridTop && my <= cy + ch)) && drawBtn(g, "apin_" + a.id, bx + cardW - 20, by + 6, 14, 14, 7, a.pinned ? "*" : ".", 0x00000000, a.pinned ? accent : ClientState.UI_TEXT_DIM, false, mx, my, click)) {
                    a.pinned = !a.pinned; cfg.save(); if (!click) g.disableScissor(); return true;
                }

                if (!click || (my >= gridTop && my <= cy + ch)) {
                    int btnW = cardW - 14;
                    if (drawBtn(g, "acfg_" + a.id, bx + 7, by + 74, btnW, 17, Math.max(2, menuRad / 2), "Settings", 0xFF1B1B24, ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                        cardExpand.openFrom(bx, by, cardW, cardH, menuRad);
                        editingAccountId = a.id;
                        skinUserInput = a.skinUsername != null ? a.skinUsername : "";
                        skinInputFocused = false;
                        resetScroll();
                        if (!click) g.disableScissor();
                        return true;
                    }
                    if (drawBtn(g, "ause_" + a.id, bx + 7, by + 95, btnW, 18, Math.max(2, menuRad / 2), inUse ? "Active" : "Use", inUse ? accent : 0xFF1E293B, inUse ? accentFg : ClientState.UI_TEXT, inUse, mx, my, click)) {
                        cfg.activeAccountId = a.id; cfg.save();
                        boolean sameOnlineUser = isMsa && a.name.equalsIgnoreCase(g.currentUsername()) && (a.accessToken == null || a.accessToken.isEmpty());
                        if (!sameOnlineUser) {
                            if (isMsa && (a.accessToken == null || a.accessToken.isEmpty())) {
                                MicrosoftAuth.syncFromLauncher();
                                if (a.accessToken == null || a.accessToken.isEmpty()) {
                                    MicrosoftAuth.refreshOrVerifyAsync(a, uiHostBridge);
                                    MicrosoftAuth.statusMsg = "Refreshing MSA session for " + a.name + "...";
                                } else {
                                    g.switchAccount(a.name, a.uuid, a.accessToken, a.type);
                                }
                            } else {
                                g.switchAccount(a.name, a.uuid, a.accessToken, a.type);
                            }
                        }
                        if (a.skinFileB64 != null && !a.skinFileB64.isEmpty()) {
                            try { g.applyLiveSkinFromPng(a.name, Base64.getDecoder().decode(a.skinFileB64), a.skinSlim); } catch (Throwable ignored) {}
                        } else if (a.skinUsername != null && !a.skinUsername.isEmpty()) {
                            g.applyLiveSkinFromUsername(a.name, a.skinUsername, a.skinSlim);
                        }
                        if (isMsa && a.refreshToken != null && !a.refreshToken.isEmpty() && (a.expiresAt <= 0L || (a.expiresAt - System.currentTimeMillis()) < 900_000L)) {
                            MicrosoftAuth.refreshOrVerifyAsync(a, uiHostBridge);
                        }
                        MicrosoftAuth.statusMsg = "Switched to " + a.name + (isMsa ? " (MSA)" : "");
                        if (!click) g.disableScissor();
                        return true;
                    }
                }
            } finally {
                SharedAnimationEngine.HoverScaleHelper.pop(g, cPushed);
            }
        }
        if (!click) {
            SharedAnimationEngine.drawScrollBlurOverlay(g, scrollPhys.velocity(), ClientConfig.get().cachedScrollPhysics, cx - 2, gridTop, cw + 2, listH);
            g.disableScissor();
        }
        if (!click && maxScrollPx > 0) drawScrollbar(g, cx + cw - 4, gridTop, listH, totalH, curScroll, accent);
        return false;
    }

    private boolean renderAccountSettingsPage(UiBridge.UiDraw g, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
        final ClientConfig cfg = ClientConfig.get();
        final ClientConfig.AccountEntry a = cfg.findAccount(editingAccountId);
        if (a == null) { editingAccountId = null; skinInputFocused = false; return false; }
        boolean inUse = a.name.equalsIgnoreCase(g.currentUsername());
        boolean isMsa = "msa".equalsIgnoreCase(a.type);

        if (drawBtn(g, "accs_back", cx, cy, 56, 20, Math.max(2, menuRad / 2), "< Back", 0xFF191922, ClientState.UI_TEXT, false, mx, my, click)) {
            editingAccountId = null; skinInputFocused = false; cardExpand.snapClosed(); resetScroll(); return true;
        }
        if (!click) {
            int tx = cx + 64;
            if (g.supportsPlayerHead()) { g.drawPlayerHead(a.name, a.uuid, tx, cy + 2, 16); tx += 22; }
            g.text(a.name + (isMsa ? " (MSA)" : " (Offline)"), tx, cy + 6, ClientState.UI_TEXT, false);
        }
        if (drawBtn(g, "accs_use", cx + cw - 114, cy, 54, 20, Math.max(2, menuRad / 2), inUse ? "Active" : "Use", inUse ? accent : 0xFF1E293B, inUse ? accentFg : ClientState.UI_TEXT, inUse, mx, my, click)) {
            cfg.activeAccountId = a.id; cfg.save();
            boolean sameOnlineUser = isMsa && a.name.equalsIgnoreCase(g.currentUsername()) && (a.accessToken == null || a.accessToken.isEmpty());
                        if (!sameOnlineUser) {
                            if (isMsa && (a.accessToken == null || a.accessToken.isEmpty())) {
                                MicrosoftAuth.syncFromLauncher();
                                if (a.accessToken == null || a.accessToken.isEmpty()) {
                                    MicrosoftAuth.refreshOrVerifyAsync(a, uiHostBridge);
                                    MicrosoftAuth.statusMsg = "Refreshing MSA session for " + a.name + "...";
                                } else {
                                    g.switchAccount(a.name, a.uuid, a.accessToken, a.type);
                                }
                            } else {
                                g.switchAccount(a.name, a.uuid, a.accessToken, a.type);
                            }
                        }
            if (a.skinFileB64 != null && !a.skinFileB64.isEmpty()) {
                try { g.applyLiveSkinFromPng(a.name, Base64.getDecoder().decode(a.skinFileB64), a.skinSlim); } catch (Throwable ignored) {}
            } else if (a.skinUsername != null && !a.skinUsername.isEmpty()) {
                g.applyLiveSkinFromUsername(a.name, a.skinUsername, a.skinSlim);
            }
            return true;
        }
        if (drawBtn(g, "accs_del", cx + cw - 54, cy, 54, 20, Math.max(2, menuRad / 2), "Delete", 0xFF3B1A1E, 0xFFFFFFFF, false, mx, my, click)) {
            cfg.removeAccount(a.id); editingAccountId = null; skinInputFocused = false; cardExpand.snapClosed(); resetScroll(); return true;
        }

        List<SettingRow> rows = new ArrayList<SettingRow>();
        rows.add(accordionRow("acc_skin", "SKIN MANAGER (LIVE IN-GAME)"));
        if (!foldedAccordions.contains("acc_skin")) {
            rows.add(new SettingRow() {
                @Override public int height() { return 96; }
                @Override public boolean renderOrHandle(UiBridge.UiDraw g2, int x, int y, int w, int mx2, int my2, boolean ck, int ac, int afg, int mr) {
                    if (!ck) {
                        g2.drawGlassCard(x, y, w, 96, mr, 0xFF14141B, ClientState.UI_BORDER);
                        g2.drawGlassCard(x + 10, y + 10, 62, 76, 6, 0xFF0C0E14, ClientState.UI_BORDER);
                        g2.drawSkinComposite(a.name, a.uuid, x + 23, y + 16, 64, a.skinSlim);
                        g2.text("Active Skin Preview", x + 84, y + 14, ClientState.UI_TEXT, false);
                        String srcTxt = (a.skinUsername != null && !a.skinUsername.isEmpty()) ? ("Source: " + a.skinUsername)
                            : ((a.skinFileB64 != null && !a.skinFileB64.isEmpty()) ? "Source: Uploaded .PNG" : "Source: Account Default");
                        g2.text(trimToWidth(g2, srcTxt, w - 98), x + 84, y + 28, ClientState.UI_TEXT_MUTED, false);
                        String stMsg = !MicrosoftAuth.statusMsg.isEmpty() ? MicrosoftAuth.statusMsg : "Updates live in-game, on body & profile badges";
                        g2.text(trimToWidth(g2, stMsg, w - 98), x + 84, y + 41, ClientState.UI_TEXT_DIM, false);
                    }
                    if (drawBtn(g2, "sk_slim", x + 84, y + 60, 126, 22, 5, a.skinSlim ? "Model: Slim (3px)" : "Model: Classic (4px)", 0xFF1E2232, ClientState.UI_TEXT, false, mx2, my2, ck)) {
                        a.skinSlim = !a.skinSlim; cfg.save();
                        byte[] curBytes = g2.getLiveSkinBytes(a.name);
                        if (curBytes != null) g2.applyLiveSkinFromPng(a.name, curBytes, a.skinSlim);
                        else if (a.skinFileB64 != null && !a.skinFileB64.isEmpty()) {
                            try { g2.applyLiveSkinFromPng(a.name, Base64.getDecoder().decode(a.skinFileB64), a.skinSlim); } catch (Throwable ignored) {}
                        }
                        return true;
                    }
                    if (drawBtn(g2, "sk_rst", x + 216, y + 60, 96, 22, 5, "Reset Skin", 0xFF2B181E, ClientState.UI_TEXT, false, mx2, my2, ck)) {
                        g2.resetLiveSkin(a.name);
                        skinUserInput = "";
                        MicrosoftAuth.statusMsg = "Reset skin to default for " + a.name;
                        return true;
                    }
                    return false;
                }
            });
            rows.add(new SettingRow() {
                @Override public int height() { return 48; }
                @Override public boolean renderOrHandle(UiBridge.UiDraw g2, int x, int y, int w, int mx2, int my2, boolean ck, int ac, int afg, int mr) {
                    int inW = w - 100;
                    boolean inHov = mx2 >= x + 12 && mx2 <= x + 12 + inW && my2 >= y + 20 && my2 <= y + 40;
                    if (!ck) {
                        g2.drawGlassCard(x, y, w, 48, mr, ClientState.getThemeCardBg(), skinInputFocused ? ac : ClientState.getThemeBorder());
                        g2.text("Switch Skin by Minecraft Username (or .png path / URL)", x + 12, y + 7, ClientState.UI_TEXT, false);
                        inputGlow.drawInputBox(g2, "sk_user_in", x + 12, y + 20, inW, 20, 5, skinInputFocused, ac, frameDt);
                        String disp = skinUserInput.isEmpty() ? (skinInputFocused ? "_" : "Type username (e.g. Notch)...") : trimToWidth(g2, skinUserInput + (skinInputFocused ? "_" : ""), inW - 12);
                        g2.text(disp, x + 18, y + 26, skinUserInput.isEmpty() && !skinInputFocused ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
                    } else if (inHov) {
                        g2.playClickSound(); skinInputFocused = true; searchFocused = false; return true;
                    } else if (mx2 < x || mx2 > x + w || my2 < y || my2 > y + 48) {
                        skinInputFocused = false;
                    }
                    if (drawBtn(g2, "sk_apply_u", x + 16 + inW, y + 20, 74, 20, 5, "Apply Skin", ac, afg, true, mx2, my2, ck)) {
                        applySkinInputForEditingAcc(); return true;
                    }
                    return false;
                }
            });
            rows.add(new SettingRow() {
                @Override public int height() { return 40; }
                @Override public boolean renderOrHandle(UiBridge.UiDraw g2, int x, int y, int w, int mx2, int my2, boolean ck, int ac, int afg, int mr) {
                    if (!ck) {
                        g2.drawGlassCard(x, y, w, 40, mr, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                        g2.text("Upload Custom Skin (.png)", x + 12, y + 8, ClientState.UI_TEXT, false);
                        g2.text("Choose a 64x64 or 64x32 PNG file from your PC", x + 12, y + 21, ClientState.UI_TEXT_DIM, false);
                    }
                    int bx = isMsa ? (x + w - 210) : (x + w - 104);
                    if (drawBtn(g2, "sk_up_png", bx, y + 10, 94, 20, 5, "Upload .PNG", ac, afg, true, mx2, my2, ck)) {
                        g2.pickSkinPngAsync(bytes -> {
                            if (bytes != null) g2.applyLiveSkinFromPng(a.name, bytes, a.skinSlim);
                        });
                        return true;
                    }
                    if (isMsa && drawBtn(g2, "sk_up_mj", x + w - 110, y + 10, 100, 20, 5, "Sync Mojang", 0xFF162C25, 0xFF6EE7B7, false, mx2, my2, ck)) {
                        byte[] b = g2.getLiveSkinBytes(a.name);
                        if (b == null && a.skinFileB64 != null && !a.skinFileB64.isEmpty()) {
                            try { b = Base64.getDecoder().decode(a.skinFileB64); } catch (Throwable ignored) {}
                        }
                        if (b != null) MicrosoftAuth.uploadSkinToMojangAsync(a, b, a.skinSlim);
                        else MicrosoftAuth.statusMsg = "Apply a username or upload a .png skin first!";
                        return true;
                    }
                    return false;
                }
            });
        }

        rows.add(accordionRow("acc_meta", "PROFILE & OAUTH SETTINGS"));
        if (!foldedAccordions.contains("acc_meta")) {
            rows.add(new SettingRow() {
                @Override public int height() { return 36; }
                @Override public boolean renderOrHandle(UiBridge.UiDraw g2, int x, int y, int w, int mx2, int my2, boolean ck, int ac, int afg, int mr) {
                    if (!ck) { g2.drawGlassCard(x, y, w, 36, mr, ClientState.getThemeCardBg(), ClientState.getThemeBorder()); g2.text("Profile Tag", x + 12, y + 8, ClientState.UI_TEXT, false); g2.text("Categorize this profile card", x + 12, y + 20, ClientState.UI_TEXT_DIM, false); }
                    if (drawBtn(g2, "accs_tag", x + w - 84, y + 8, 74, 20, 5, a.tag.toUpperCase(), 0xFF1E2232, ac, false, mx2, my2, ck)) {
                        cfg.cycleAccountTag(a); return true;
                    }
                    return false;
                }
            });
            rows.add(new SettingRow() {
                @Override public int height() { return 36; }
                @Override public boolean renderOrHandle(UiBridge.UiDraw g2, int x, int y, int w, int mx2, int my2, boolean ck, int ac, int afg, int mr) {
                    if (!ck) { g2.drawGlassCard(x, y, w, 36, mr, ClientState.getThemeCardBg(), ClientState.getThemeBorder()); g2.text("Pin Card to Top", x + 12, y + 8, ClientState.UI_TEXT, false); g2.text("Keep this profile first in the grid", x + 12, y + 20, ClientState.UI_TEXT_DIM, false); }
                    if (drawSwitch(g2, "accs_pin", x + w - 48, y + 9, 38, 18, a.pinned, ac, afg, mx2, my2, ck)) {
                        a.pinned = !a.pinned; cfg.save(); return true;
                    }
                    return false;
                }
            });
            if (isMsa) {
                rows.add(new SettingRow() {
                    @Override public int height() { return 36; }
                    @Override public boolean renderOrHandle(UiBridge.UiDraw g2, int x, int y, int w, int mx2, int my2, boolean ck, int ac, int afg, int mr) {
                        if (!ck) {
                            g2.drawGlassCard(x, y, w, 36, mr, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                            g2.text("Microsoft OAuth Token (Auto-Updates)", x + 12, y + 8, ClientState.UI_TEXT, false);
                            String exp = (a.refreshToken != null && !a.refreshToken.isEmpty()) ? "Refresh token saved • Auto-refreshes before expiry" : "Session token only (re-login via OAuth to enable auto-update)";
                            g2.text(exp, x + 12, y + 20, ClientState.UI_TEXT_DIM, false);
                        }
                        if (drawBtn(g2, "accs_ref", x + w - 94, y + 8, 84, 20, 5, "Refresh Now", 0xFF162C25, 0xFF6EE7B7, false, mx2, my2, ck)) {
                            MicrosoftAuth.refreshOrVerifyAsync(a, uiHostBridge); return true;
                        }
                        return false;
                    }
                });
            }
        }
        return renderScrollableRows(g, rows, cx, cy + 26, cw - 10, ch - 26, cw, mx, my, click, accent, accentFg, menuRad);
    }
    private boolean renderHomescreenPage(UiBridge.UiDraw g, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
        ClientConfig cfg = ClientConfig.get();
        if (cfg.titleWidgets.isEmpty()) cfg.resetTitleLayout();

        boolean customOn = cfg.getBool("ui_custom_title", true);
        if (!click) {
            g.drawGlassCard(cx, cy, cw, 34, menuRad, 0xFF14141B, ClientState.UI_BORDER);
            g.text("Custom Homescreen (" + cfg.titleWidgets.size() + " Widgets + 3D Worlds)", cx + 10, cy + 7, ClientState.UI_TEXT, false);
            g.text("Customize widgets below or click Background & Camera to change the 3D scene", cx + 10, cy + 19, ClientState.UI_TEXT_DIM, false);
        }
        if (drawSwitch(g, "hs_enable", cx + cw - 48, cy + 8, 38, 18, customOn, accent, accentFg, mx, my, click)) {
            cfg.setOption("ui_custom_title", Boolean.valueOf(!customOn)); return true;
        }
        if (drawBtn(g, "hs_vis_edit", cx + cw - 144, cy + 8, 90, 18, 5, "Drag Layout", accent, accentFg, true, mx, my, click)) {
            if (hostActions != null) hostActions.openTitleEditor(); return true;
        }

        int barY = cy + 39;
        if (drawBtn(g, "hs_bg_panel_tog", cx, barY, 176, 20, 4, hsBgPanelOpen ? "Hide Background Settings" : "Background & Camera", hsBgPanelOpen ? ClientState.withAlpha(accent, 42) : 0xFF1E1E28, hsBgPanelOpen ? accent : ClientState.UI_TEXT, false, mx, my, click)) {
            hsBgPanelOpen = !hsBgPanelOpen; foldDown.trigger(); return true;
        }
        if (drawBtn(g, "hs_rst_all_top", cx + cw - 68, barY, 68, 20, 4, "Reset 20", 0xFF2B181E, ClientState.UI_TEXT, false, mx, my, click)) {
            cfg.resetTitleLayout(); cfg.save(); return true;
        }

        String curBgId = cfg.getString("title_bg_style", "mc_panorama");
        int curBgIdx = 0;
        for (int i = 0; i < SharedTitleScreen.BG_PRESETS.length; i++) {
            if (SharedTitleScreen.BG_PRESETS[i][0].equalsIgnoreCase(curBgId)) { curBgIdx = i; break; }
        }
        String curBgLabel = SharedTitleScreen.BG_PRESETS[curBgIdx][1];
        int ddY = cy + 63, ddW = Math.min(205, cw / 2 - 14);

        if (hsBgPanelOpen) {
            String[] bgVals = new String[SharedTitleScreen.BG_PRESETS.length];
            String[] bgLbls = new String[SharedTitleScreen.BG_PRESETS.length];
            for (int i = 0; i < SharedTitleScreen.BG_PRESETS.length; i++) {
                bgVals[i] = SharedTitleScreen.BG_PRESETS[i][0];
                bgLbls[i] = SharedTitleScreen.BG_PRESETS[i][1];
            }
            if (drawDropdownTrigger(g, "hs_bg_dd", cx, ddY, ddW, 20, curBgId, curBgLabel, bgVals, bgLbls, "hs_bg", "title_bg_style", "", accent, mx, my, click)) {
                return true;
            }

            int ctxX = cx + ddW + 6, ctxW = Math.max(96, cw - ddW - 76);
            if ("3d_overworld".equalsIgnoreCase(curBgId)) {
                String curTm = cfg.getString("bg_ow_time", "day");
                if (drawBtn(g, "hs_ow_t", ctxX, ddY, ctxW, 20, 4, "Time: " + curTm.toUpperCase(), 0xFF1A1C28, ClientState.UI_TEXT, false, mx, my, click)) {
                    int nx = 0; for (int i = 0; i < OW_TIME_PRESETS.length; i++) if (OW_TIME_PRESETS[i].equalsIgnoreCase(curTm)) nx = (i + 1) % OW_TIME_PRESETS.length;
                    cfg.setOption("bg_ow_time", OW_TIME_PRESETS[nx]); return true;
                }
            } else if ("3d_nether".equalsIgnoreCase(curBgId)) {
                String curNb = cfg.getString("bg_nether_biome", "crimson");
                if (drawBtn(g, "hs_nb_t", ctxX, ddY, ctxW, 20, 4, "Mood: " + curNb.toUpperCase(), 0xFF281519, 0xFFFCA5A5, false, mx, my, click)) {
                    int nx = 0; for (int i = 0; i < NETHER_BIOMES.length; i++) if (NETHER_BIOMES[i].equalsIgnoreCase(curNb)) nx = (i + 1) % NETHER_BIOMES.length;
                    cfg.setOption("bg_nether_biome", NETHER_BIOMES[nx]); return true;
                }
            } else if ("3d_end".equalsIgnoreCase(curBgId)) {
                String curEt = cfg.getString("bg_end_theme", "classic");
                if (drawBtn(g, "hs_end_t", ctxX, ddY, ctxW, 20, 4, "Void: " + curEt.toUpperCase(), 0xFF1E152B, 0xFFE9D5FF, false, mx, my, click)) {
                    int nx = 0; for (int i = 0; i < END_THEMES.length; i++) if (END_THEMES[i].equalsIgnoreCase(curEt)) nx = (i + 1) % END_THEMES.length;
                    cfg.setOption("bg_end_theme", END_THEMES[nx]); return true;
                }
            } else {
                String curPano = cfg.getString("title_panorama_preset", "vanilla");
                if (drawBtn(g, "hs_pano_pre", ctxX, ddY, ctxW, 20, 4, "Tint: " + curPano.toUpperCase(), 0xFF1A1C28, ClientState.UI_TEXT, false, mx, my, click)) {
                    int nx = 0; for (int i = 0; i < PANO_PRESETS.length; i++) if (PANO_PRESETS[i].equalsIgnoreCase(curPano)) nx = (i + 1) % PANO_PRESETS.length;
                    cfg.setOption("title_panorama_preset", PANO_PRESETS[nx]); return true;
                }
            }

            boolean parOn = cfg.getBool("title_bg_parallax", true);
            if (drawBtn(g, "hs_par", cx + cw - 66, ddY, 66, 20, 4, "Par:" + (parOn ? "ON" : "OFF"), parOn ? ClientState.withAlpha(accent, 42) : 0xFF181822, parOn ? accent : ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                cfg.setOption("title_bg_parallax", Boolean.valueOf(!parOn)); return true;
            }

            int slY = cy + 87, slGap = 6, slW = (cw - slGap * 2) / 3;
            if (drawInlineMiniSlider(g, "title_bg_speed", "Speed", String.format("%.1fx", Double.valueOf(cfg.getDouble("title_bg_speed", 1.0))), cfg.getDouble("title_bg_speed", 1.0), 0.0, 3.0, 0.1, cx, slY, slW, mx, my, click, accent)) return true;
            if (drawInlineMiniSlider(g, "title_bg_blur", "Blur", Math.round(cfg.getDouble("title_bg_blur", 0.0) * 100) + "%", cfg.getDouble("title_bg_blur", 0.0), 0.0, 1.0, 0.05, cx + slW + slGap, slY, slW, mx, my, click, accent)) return true;
            if (drawInlineMiniSlider(g, "title_bg_dim", "Dim", Math.round(cfg.getDouble("title_bg_dim", 0.18) * 100) + "%", cfg.getDouble("title_bg_dim", 0.18), 0.0, 0.85, 0.05, cx + (slW + slGap) * 2, slY, cw - (slW + slGap) * 2, mx, my, click, accent)) return true;

            int sl2Y = cy + 112, sl4W = (cw - slGap * 3) / 4;
            if (drawInlineMiniSlider(g, "title_bg_fov", "FOV", Math.round(cfg.getDouble("title_bg_fov", 82.0)) + "\u00b0", cfg.getDouble("title_bg_fov", 82.0), 55.0, 110.0, 1.0, cx, sl2Y, sl4W, mx, my, click, accent)) return true;
            if (drawInlineMiniSlider(g, "title_bg_pitch", "Tilt", Math.round(cfg.getDouble("title_bg_pitch", -4.0)) + "\u00b0", cfg.getDouble("title_bg_pitch", -4.0), -35.0, 35.0, 1.0, cx + sl4W + slGap, sl2Y, sl4W, mx, my, click, accent)) return true;

            if ("3d_overworld".equalsIgnoreCase(curBgId)) {
                if (drawInlineMiniSlider(g, "bg_ow_clouds", "Clouds", Math.round(cfg.getDouble("bg_ow_clouds", 0.75) * 100) + "%", cfg.getDouble("bg_ow_clouds", 0.75), 0.0, 1.0, 0.05, cx + (sl4W + slGap) * 2, sl2Y, sl4W, mx, my, click, accent)) return true;
                if (drawInlineMiniSlider(g, "bg_ow_fog", "Fog", Math.round(cfg.getDouble("bg_ow_fog", 0.35) * 100) + "%", cfg.getDouble("bg_ow_fog", 0.35), 0.0, 1.0, 0.05, cx + (sl4W + slGap) * 3, sl2Y, cw - (sl4W + slGap) * 3, mx, my, click, accent)) return true;
            } else if ("3d_nether".equalsIgnoreCase(curBgId)) {
                if (drawInlineMiniSlider(g, "bg_nether_lava", "Lava", Math.round(cfg.getDouble("bg_nether_lava", 0.85) * 100) + "%", cfg.getDouble("bg_nether_lava", 0.85), 0.0, 1.0, 0.05, cx + (sl4W + slGap) * 2, sl2Y, sl4W, mx, my, click, accent)) return true;
                if (drawInlineMiniSlider(g, "bg_nether_fog", "Fog", Math.round(cfg.getDouble("bg_nether_fog", 0.55) * 100) + "%", cfg.getDouble("bg_nether_fog", 0.55), 0.0, 1.0, 0.05, cx + (sl4W + slGap) * 3, sl2Y, cw - (sl4W + slGap) * 3, mx, my, click, accent)) return true;
            } else if ("3d_end".equalsIgnoreCase(curBgId)) {
                if (drawInlineMiniSlider(g, "bg_end_crystals", "Cryst", Math.round(cfg.getDouble("bg_end_crystals", 0.85) * 100) + "%", cfg.getDouble("bg_end_crystals", 0.85), 0.0, 1.0, 0.05, cx + (sl4W + slGap) * 2, sl2Y, sl4W, mx, my, click, accent)) return true;
                if (drawInlineMiniSlider(g, "bg_end_nebula", "Neb", Math.round(cfg.getDouble("bg_end_nebula", 0.75) * 100) + "%", cfg.getDouble("bg_end_nebula", 0.75), 0.0, 1.0, 0.05, cx + (sl4W + slGap) * 3, sl2Y, cw - (sl4W + slGap) * 3, mx, my, click, accent)) return true;
            } else if (!click) {
                int remX = cx + (sl4W + slGap) * 2, remW = cw - (sl4W + slGap) * 2;
                g.drawGlassCard(remX, sl2Y, remW, 22, 5, 0xFF12121A, ClientState.UI_BORDER);
                g.text("Select 3D Overworld/Nether/End for world knobs", remX + 8, sl2Y + 7, ClientState.UI_TEXT_DIM, false);
            }
        }

        List<ClientConfig.TitleWidget> list = new ArrayList<ClientConfig.TitleWidget>(cfg.titleWidgets.values());
        int listY = cy + (hsBgPanelOpen ? 138 : 64), listH = ch - (hsBgPanelOpen ? 138 : 64), rowH = 34, gap = 5, rw = cw - 10;
        int totalH = Math.max(0, list.size() * (rowH + gap) - gap);
        maxScrollPx = Math.max(0, totalH - listH); scrollPhys.setMaxScroll(maxScrollPx);
        int curScroll = scrollPhys.posInt();

        for (int i = 0; i < list.size(); i++) {
            ClientConfig.TitleWidget tw = list.get(i);
            int ry = listY + i * (rowH + gap) - curScroll;
            if (ry < listY || ry + rowH > listY + listH) continue;
            if (!click) {
                g.drawGlassCard(cx, ry, rw, rowH, Math.max(3, menuRad / 2), 0xFF14141B, tw.enabled ? accent : 0);
                g.text((i + 1) + ". " + tw.label, cx + 10, ry + 7, ClientState.UI_TEXT, false);
                String meta = String.format("Size %.2fx \u2022 Op %d%% \u2022 Rad %dpx", Double.valueOf(tw.scale), Integer.valueOf((int) Math.round(tw.opacity * 100.0)), Integer.valueOf(tw.borderRadius));
                g.text(meta, cx + 10, ry + 19, ClientState.UI_TEXT_DIM, false);
            }
            if (drawBtn(g, "tw_edit_" + tw.id, cx + rw - 102, ry + 8, 52, 18, 4, "Edit", 0xFF1E1E28, ClientState.UI_TEXT, false, mx, my, click)) {
                cardExpand.openFrom(cx + rw - 102, ry + 8, 52, 18, 4);
                editingTitleWidgetId = tw.id; editingPauseWidgetId = null; titleTextFocused = false; resetScroll(); return true;
            }
            if (drawSwitch(g, "tw_tog_" + tw.id, cx + rw - 44, ry + 8, 36, 18, tw.enabled, accent, accentFg, mx, my, click)) {
                tw.enabled = !tw.enabled; cfg.save(); return true;
            }
        }
        if (!click && maxScrollPx > 0) drawScrollbar(g, cx + cw - 4, listY, listH, totalH, curScroll, accent);
        return false;
    }

    private boolean renderPauseScreenPage(UiBridge.UiDraw g, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
        ClientConfig cfg = ClientConfig.get();
        if (cfg.pauseWidgets.isEmpty()) cfg.resetPauseLayout();

        boolean customOn = cfg.getBool("ui_custom_pause", true);
        if (!click) {
            g.drawGlassCard(cx, cy, cw, 34, menuRad, 0xFF14141B, ClientState.UI_BORDER);
            g.text("Custom Pause (ESC) Screen (" + cfg.pauseWidgets.size() + " Widgets)", cx + 10, cy + 7, ClientState.UI_TEXT, false);
            g.text("Video, Audio, Controls, Packs, Language, LAN & Aetheria tools", cx + 10, cy + 19, ClientState.UI_TEXT_DIM, false);
        }
        if (drawSwitch(g, "ps_enable", cx + cw - 48, cy + 8, 38, 18, customOn, accent, accentFg, mx, my, click)) {
            cfg.setOption("ui_custom_pause", Boolean.valueOf(!customOn)); return true;
        }
        if (drawBtn(g, "ps_vis_edit", cx + cw - 144, cy + 8, 90, 18, 5, "Drag Layout", accent, accentFg, true, mx, my, click)) {
            if (hostActions != null) hostActions.openPauseEditor(); return true;
        }

        int psBarY = cy + 39;
        if (drawBtn(g, "ps_cfg_tog", cx, psBarY, 148, 20, 4, psCfgPanelOpen ? "Hide Scale & Dim" : "Pause Scale & Dim", psCfgPanelOpen ? ClientState.withAlpha(accent, 42) : 0xFF1E1E28, psCfgPanelOpen ? accent : ClientState.UI_TEXT, false, mx, my, click)) {
            psCfgPanelOpen = !psCfgPanelOpen; return true;
        }
        if (drawBtn(g, "ps_rst_all", cx + cw - 68, psBarY, 68, 20, 4, "Reset All", 0xFF2B181E, ClientState.UI_TEXT, false, mx, my, click)) {
            cfg.resetPauseLayout(); cfg.save(); return true;
        }
        if (psCfgPanelOpen) {
            int slY = cy + 63, slGap = 6, slW = (cw - slGap) / 2;
            if (drawInlineMiniSlider(g, "ui_pause_scale", "Scale", String.format("%.2fx", Double.valueOf(cfg.getDouble("ui_pause_scale", 1.0))), cfg.getDouble("ui_pause_scale", 1.0), 0.65, 1.45, 0.05, cx, slY, slW, mx, my, click, accent)) return true;
            if (drawInlineMiniSlider(g, "ui_pause_bg_dim", "Dim", Math.round(cfg.getDouble("ui_pause_bg_dim", 0.55) * 100) + "%", cfg.getDouble("ui_pause_bg_dim", 0.55), 0.0, 0.90, 0.05, cx + slW + slGap, slY, cw - slW - slGap, mx, my, click, accent)) return true;
        }

        List<ClientConfig.TitleWidget> list = new ArrayList<ClientConfig.TitleWidget>(cfg.pauseWidgets.values());
        int listY = cy + (psCfgPanelOpen ? 90 : 64), listH = ch - (psCfgPanelOpen ? 90 : 64), rowH = 34, gap = 5, rw = cw - 10;
        int totalH = Math.max(0, list.size() * (rowH + gap) - gap);
        maxScrollPx = Math.max(0, totalH - listH); scrollPhys.setMaxScroll(maxScrollPx);
        int curScroll = scrollPhys.posInt();

        for (int i = 0; i < list.size(); i++) {
            ClientConfig.TitleWidget pw = list.get(i);
            int ry = listY + i * (rowH + gap) - curScroll;
            if (ry < listY || ry + rowH > listY + listH) continue;
            if (!click) {
                g.drawGlassCard(cx, ry, rw, rowH, Math.max(3, menuRad / 2), 0xFF14141B, pw.enabled ? accent : 0);
                g.text((i + 1) + ". " + pw.label, cx + 10, ry + 7, ClientState.UI_TEXT, false);
                String meta = String.format("Size %.2fx \u2022 Op %d%% \u2022 Rad %dpx", Double.valueOf(pw.scale), Integer.valueOf((int) Math.round(pw.opacity * 100.0)), Integer.valueOf(pw.borderRadius));
                g.text(meta, cx + 10, ry + 19, ClientState.UI_TEXT_DIM, false);
            }
            if (drawBtn(g, "pw_edit_" + pw.id, cx + rw - 102, ry + 8, 52, 18, 4, "Edit", 0xFF1E1E28, ClientState.UI_TEXT, false, mx, my, click)) {
                cardExpand.openFrom(cx + rw - 102, ry + 8, 52, 18, 4);
                editingPauseWidgetId = pw.id; editingTitleWidgetId = null; titleTextFocused = false; resetScroll(); return true;
            }
            if (drawSwitch(g, "pw_tog_" + pw.id, cx + rw - 44, ry + 8, 36, 18, pw.enabled, accent, accentFg, mx, my, click)) {
                pw.enabled = !pw.enabled; cfg.save(); return true;
            }
        }
        if (!click && maxScrollPx > 0) drawScrollbar(g, cx + cw - 4, listY, listH, totalH, curScroll, accent);
        return false;
    }

    private boolean drawInlineMiniSlider(UiBridge.UiDraw g, String sliderId, String lbl, String valTxt, double val, double min, double max, double step, int x, int y, int w, int mx, int my, boolean click, int accent) {
        double pct = Math.max(0.0, Math.min(1.0, (val - min) / Math.max(0.0001, max - min)));
        int trX, trW;
        if (!click) {
            g.drawGlassCard(x, y, w, 22, 5, 0xFF14141B, ClientState.UI_BORDER);
            g.text(lbl + " " + valTxt, x + 6, y + 7, ClientState.UI_TEXT_MUTED, false);
            int lblW = g.textWidth(lbl + " " + valTxt) + 10;
            trX = x + Math.max(46, lblW); trW = Math.max(18, w - (trX - x) - 8);
            g.drawRoundedRect(trX, y + 9, trW, 4, 2, ClientState.UI_BORDER);
            int fw = (int) Math.round(trW * pct);
            if (fw > 2) g.drawRoundedRect(trX, y + 9, fw, 4, 2, accent);
            g.drawCircleFilled(trX + fw, y + 11, 3, ClientState.UI_TEXT);
        } else {
            int lblW = g.textWidth(lbl + " " + valTxt) + 10;
            trX = x + Math.max(46, lblW); trW = Math.max(18, w - (trX - x) - 8);
            if (mx >= x && mx <= x + w && my >= y && my <= y + 22) {
                activeSliderId = sliderId; sliderX = trX; sliderW = trW; sliderMin = min; sliderMax = max; sliderStep = step;
                applySliderValue(sliderId, mx); return true;
            }
        }
        return false;
    }

    private boolean renderTitleOrPauseWidgetSettingsPage(UiBridge.UiDraw g, final boolean isPause, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
        final ClientConfig cfg = ClientConfig.get();
        final String wId = isPause ? editingPauseWidgetId : editingTitleWidgetId;
        final ClientConfig.TitleWidget tw = (isPause ? cfg.pauseWidgets : cfg.titleWidgets).get(wId);
        if (tw == null) { editingTitleWidgetId = null; editingPauseWidgetId = null; editingAccountId = null; skinInputFocused = false; titleTextFocused = false; return false; }

        if (drawBtn(g, "tws_back", cx, cy, 56, 20, Math.max(2, menuRad / 2), "< Back", 0xFF191922, ClientState.UI_TEXT, false, mx, my, click)) {
            editingTitleWidgetId = null; editingPauseWidgetId = null; editingAccountId = null; skinInputFocused = false; titleTextFocused = false; resetScroll(); return true;
        }
        if (!click) g.text("Widget: " + tw.label, cx + 64, cy + 6, ClientState.UI_TEXT, false);
        if (drawBtn(g, "tws_rst", cx + cw - 110, cy, 56, 20, Math.max(2, menuRad / 2), "Reset", 0xFF191922, ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
            if (isPause) cfg.resetPauseWidget(tw.id); else cfg.resetTitleWidget(tw.id);
            titleTextFocused = false; return true;
        }
        if (drawSwitch(g, "tws_tog", cx + cw - 46, cy + 1, 46, 18, tw.enabled, accent, accentFg, mx, my, click)) {
            tw.enabled = !tw.enabled; cfg.save(); return true;
        }

        final String pfx = isPause ? "pw_" : "tw_";
        List<SettingRow> rows = new ArrayList<SettingRow>();
        if (!"header_card".equals(tw.id) && !"quick_toggles".equals(tw.id) && !"last_server".equals(tw.id) && !"clock".equals(tw.id) && !"pause_clock".equals(tw.id)) {
            rows.add(new SettingRow() {
                @Override public int height() { return 36; }
                @Override public boolean renderOrHandle(UiBridge.UiDraw g2, int x, int y, int w, int mx2, int my2, boolean ck, int ac, int afg, int mr) {
                    if (!ck) {
                        g2.drawGlassCard(x, y, w, 36, mr, 0xFF14141B, titleTextFocused ? ac : ClientState.UI_BORDER);
                        g2.text("Custom Text", x + 12, y + 8, ClientState.UI_TEXT, false);
                        g2.text("Click box to customize label", x + 12, y + 20, ClientState.UI_TEXT_DIM, false);
                        int bx = x + w - 190;
                        g2.drawGlassCard(bx, y + 7, 178, 22, 5, ClientState.UI_INPUT, titleTextFocused ? ac : ClientState.UI_BORDER_HOV);
                        String curTxt = tw.customText == null ? "" : tw.customText;
                        g2.text(trimToWidth(g2, (titleTextFocused ? titleTextBuf + "_" : (curTxt.isEmpty() ? "(Default)" : curTxt)), 166), bx + 7, y + 14, curTxt.isEmpty() && !titleTextFocused ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
                    } else if (mx2 >= x + w - 190 && mx2 <= x + w - 12 && my2 >= y + 7 && my2 <= y + 29) {
                        g2.playClickSound(); clearAllTextFocus(); titleTextFocused = true; titleTextBuf = tw.customText == null ? "" : tw.customText; return true;
                    } else titleTextFocused = false;
                    return false;
                }
            });
        }
        rows.add(sliderRow("Size (Scale)", "Resize widget from 0.50x to 2.00x", pfx + "scale:" + tw.id, 0.50, 2.00, 0.05, false));
        rows.add(sliderRow("X Position", "Horizontal position on screen", pfx + "x:" + tw.id, 0.02, 0.98, 0.005, false));
        rows.add(sliderRow("Y Position", "Vertical position on screen", pfx + "y:" + tw.id, 0.03, 0.97, 0.005, false));
        rows.add(sliderRow("Corner Radius", "Individual corner roundness (0-28px)", pfx + "rad:" + tw.id, 0, 28, 1, true));
        rows.add(sliderRow("Background Opacity", "Card backdrop alpha (0%-100%)", pfx + "opac:" + tw.id, 0.0, 1.0, 0.05, false));
        rows.add(sliderRow("Text Opacity", "Text alpha (10%-100%)", pfx + "topac:" + tw.id, 0.1, 1.0, 0.05, false));
        rows.add(colorRow("Background Color", pfx + "bg:" + tw.id));
        rows.add(colorRow("Text / Accent Color", pfx + "txt:" + tw.id));
        rows.add(widgetBoolRow("Border Outline", "Draw border around this widget", isPause, tw.id, "showBorder"));
        rows.add(sliderRow("Border Thickness", "Border stroke width (1-3px)", pfx + "bw:" + tw.id, 1, 3, 1, true));
        rows.add(colorRow("Border Color", pfx + "brd:" + tw.id));
        rows.add(widgetBoolRow("Chroma RGB", "Animated rainbow wave on text & border", isPause, tw.id, "chroma"));
        rows.add(widgetBoolRow("Text Shadow", "Drop shadow behind widget text", isPause, tw.id, "shadow"));

        return renderScrollableRows(g, rows, cx, cy + 26, cw - 10, ch - 26, cw, mx, my, click, accent, accentFg, menuRad);
    }

    private SettingRow widgetBoolRow(final String label, final String desc, final boolean isPause, final String twId, final String field) {
        return new SettingRow() {
            @Override public int height() { return 36; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                ClientConfig.TitleWidget tw = (isPause ? ClientConfig.get().pauseWidgets : ClientConfig.get().titleWidgets).get(twId); if (tw == null) return false;
                boolean val = "showBorder".equals(field) ? tw.showBorder : ("chroma".equals(field) ? tw.chroma : tw.shadow);
                if (!click) { g.drawGlassCard(x, y, w, 36, menuRad, ClientState.getThemeCardBg(), ClientState.getThemeBorder()); g.text(label, x + 12, y + 8, ClientState.UI_TEXT, false); g.text(desc, x + 12, y + 20, ClientState.UI_TEXT_DIM, false); }
                if (drawSwitch(g, (isPause ? "pwb_" : "twb_") + twId + "_" + field, x + w - 48, y + 9, 38, 18, val, accent, accentFg, mx, my, click)) {
                    if ("showBorder".equals(field)) tw.showBorder = !tw.showBorder; else if ("chroma".equals(field)) tw.chroma = !tw.chroma; else tw.shadow = !tw.shadow;
                    ClientConfig.get().save(); return true;
                }
                return false;
            }
        };
    }

    private boolean drawSideItem(UiBridge.UiDraw g, String id, String iconId, int x, int y, int w, int h, int rad, String label, boolean sel, float expandT, int accent, int mx, int my, boolean click) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        int extra = sideTabBar.expandPixels(id, sel, frameDt, 4);
        if (!click) {
            if (sel) {
                sideTabBar.updateTarget(id, x, y, w, h, frameDt);
            } else {
                int bg = ClientState.lerpColor(0x00000000, 0x1AFFFFFF, animHover(id, hov));
                if ((bg >>> 24) > 3) g.drawRoundedRect(x, y, w, h, rad, bg);
            }
            float hSc = hoverScale.scaleFor("side_" + id, hov, frameDt, 1.04F);
            boolean p = SharedAnimationEngine.HoverScaleHelper.push(g, x + w * 0.5F, y + h * 0.5F, hSc);
            try {
                int txtCol = sel || hov ? ClientState.UI_TEXT : ClientState.UI_TEXT_MUTED;
                int icoCol = sel ? accent : (hov ? ClientState.UI_TEXT : ClientState.UI_TEXT_MUTED);
                g.drawModIcon(iconId, x + 9 + (expandT > 0.1F ? extra / 2 : 0), y + (h - 10) / 2, 0.625F, icoCol);
                if (expandT > 0.12F) {
                    float a = SharedAnimationEngine.clamp01((expandT - 0.12F) / 0.60F);
                    g.text(label, x + 24 + extra, y + (h - 7) / 2, ClientState.scaleAlpha(txtCol, a), false);
                }
            } finally { SharedAnimationEngine.HoverScaleHelper.pop(g, p); }
        }
        if (hov && click) {
            clearAllTextFocus(); g.playClickSound();
            return true;
        }
        return false;
    }

    private static final String[][] SEARCH_SHORTCUTS = {
        {"title_screen", "Homescreen & 3D Panorama", "panorama wallpaper background dim blur speed widgets", "Open"},
        {"pause_screen", "Pause (ESC) Screen", "pause esc menu video sound controls lan widgets", "Open"},
        {"skybox", "Sky Studio (Custom Skybox)", "skybox aurora end sun moon stars galaxy meteor", "Open"},
        {"ui_themes", "Themes & UI Scale", "theme midnight obsidian layout scale font inventory rounding", "Open"},
        {"ui_general", "Performance & Animations", "fps unfocused animations snap grid guides shadow sound", "Open"},
        {"ui_controls", "Controls & Keybinds", "keybind rshift zoom freelook fullbright worldmap waypoints", "Open"},
        {"waypoints", "Waypoints Manager", "waypoint death nether 8:1 coordinates", "Open"},
        {"profiles", "HUD Profiles", "profile pvp survival smp minimal cinematic export import", "Open"},
        {"accounts", "Account Manager", "account microsoft msa offline alt switch", "Open"}
    };

    private boolean renderModCardGrid(UiBridge.UiDraw g, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad, boolean paletteList) {
        List<ModEntry> list = new ArrayList<ModEntry>(); String q = searchQuery.trim().toLowerCase();
        for (ModEntry m : ALL_MODS) {
            if ("tweaks".equals(activeMenu)) {
                if (!TWEAK_IDS.contains(m.id)) continue;
            } else if ("favorites".equals(activeMenu)) {
                ClientConfig.HudModule hm = ClientConfig.get().hudModules.get(m.id);
                if (hm == null || !hm.favorite) continue;
            } else if ("all".equals(activeMenu)) {
                if (q.isEmpty() && TWEAK_IDS.contains(m.id)) continue;
            } else {
                if (TWEAK_IDS.contains(m.id) || !m.category.equals(activeMenu)) continue;
            }
            if (onlyEnabledFilter && !isModEnabled(m.id)) continue;
            if (!q.isEmpty() && !m.name.toLowerCase().contains(q) && !m.desc.toLowerCase().contains(q) && !m.category.toLowerCase().contains(q)) continue;
            list.add(m);
        }

        List<String[]> matchingShortcuts = new ArrayList<String[]>();
        if (!q.isEmpty()) {
            for (int i = 0; i < SEARCH_SHORTCUTS.length; i++) {
                String[] s = SEARCH_SHORTCUTS[i];
                if (s[1].toLowerCase().contains(q) || s[2].toLowerCase().contains(q)) matchingShortcuts.add(s);
            }
        }

        if (paletteList) {
            int rowH = 34, gap = 5, totalH = Math.max(0, list.size() * (rowH + gap) - gap); maxScrollPx = Math.max(0, totalH - ch); scrollPhys.setMaxScroll(maxScrollPx);
            int curScroll = scrollPhys.posInt(), rw = cw - 10;
            for (int i = 0; i < list.size(); i++) {
                ModEntry m = list.get(i); int ry = cy + i * (rowH + gap) - curScroll; if (ry < cy || ry + rowH > cy + ch) continue;
                boolean en = isModEnabled(m.id);
                if (!click) {
                    if (mx >= cx && mx <= cx + rw && my >= ry && my <= ry + rowH) hoveredTooltip = m.desc;
                    g.drawGlassCard(cx, ry, rw, rowH, Math.max(2, menuRad / 2), ClientState.UI_CARD, en ? accent : 0);
                    if (g.supportsModIcons()) {
                        g.drawRoundedRect(cx + 7, ry + 6, 22, 22, 5, ClientState.withAlpha(en ? accent : 0xFF71717A, 28));
                        drawAnimatedCardIcon(g, m.id, cx + 10, ry + 9, 1.0F, en ? accent : ClientState.UI_TEXT_MUTED, accent);
                    }
                    int tx = g.supportsModIcons() ? cx + 35 : cx + 10;
                    g.text(m.name + "  [" + m.category.toUpperCase() + "]", tx, ry + 7, ClientState.UI_TEXT, false);
                    g.text(trimToWidth(g, m.desc, rw - 175), tx, ry + 19, ClientState.UI_TEXT_MUTED, false);
                }
                if (drawBtn(g, "pcfg_" + m.id, cx + rw - 118, ry + 8, 58, 18, Math.max(2, menuRad / 2), "Config", ClientState.UI_INPUT, ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                    cardExpand.openFrom(cx, ry, rw, rowH, Math.max(2, menuRad / 2));
                    openModTarget(m.id); return true;
                }
                if (drawSwitch(g, "ptog_" + m.id, cx + rw - 54, ry + 8, 44, 18, en, accent, accentFg, mx, my, click)) { triggerCardToggleAnim(m.id); toggleMod(m.id); return true; }
            }
            if (!click && maxScrollPx > 0) drawScrollbar(g, cx + cw - 4, cy, ch, totalH, curScroll, accent);
            return false;
        }
        if (!click) g.enableScissor(cx - 2, cy, cx + cw, cy + ch);
        int cols = Math.max(2, Math.min(4, (cw - 6) / Math.max(105, (int) Math.round(ClientConfig.get().getDouble("ui_card_width", 138)))));
        int gap = 6, cardW = (cw - 6 - gap * (cols - 1)) / cols, cardH = 122;
        int modsRows = (int) Math.ceil(list.size() / (double) cols);
        int modsH = list.isEmpty() ? (matchingShortcuts.isEmpty() ? 30 : 0) : (modsRows * (cardH + gap));
        int scH = matchingShortcuts.isEmpty() ? 0 : (18 + matchingShortcuts.size() * 34);
        int totalH = Math.max(0, modsH + scH);
        maxScrollPx = Math.max(0, totalH - ch); scrollPhys.setMaxScroll(maxScrollPx);
        int curScroll = scrollPhys.posInt();

        if (!click && list.isEmpty() && matchingShortcuts.isEmpty()) g.text("No matching modules or settings.", cx + 8, cy + 16, ClientState.UI_TEXT_MUTED, false);

        int visIdx = 0;
        for (int i = 0; i < list.size(); i++) {
            ModEntry m = list.get(i); int bx = cx + (i % cols) * (cardW + gap), by = cy + (i / cols) * (cardH + gap) - curScroll;
            if (by + cardH < cy || by > cy + ch) continue;
            int curVis = visIdx++;
            if (!click && foldDown.rowProgress(curVis) <= 0.02F) continue;
            boolean enabled = isModEnabled(m.id), hov = mx >= bx && mx <= bx + cardW && my >= Math.max(cy, by) && my <= Math.min(cy + ch, by + cardH);
            ClientConfig.HudModule hm = ClientConfig.get().hudModules.get(m.id); boolean fav = hm != null && hm.favorite;
            float cSc = !click ? hoverScale.scaleFor("card_" + m.id, hov, frameDt, 1.035F) : 1.0F;
            boolean cPushed = !click && SharedAnimationEngine.HoverScaleHelper.push(g, bx + cardW * 0.5F, by + cardH * 0.5F, cSc);
            boolean stPushed = !click && foldDown.pushCardEnter(g, bx, by, cardW, cardH, curVis);
            try {
                if (!click) {
                    if (hov) hoveredTooltip = m.name + " - " + m.desc;
                    g.drawGlassCard(bx, by, cardW, cardH, menuRad, ClientState.lerpColor(ClientState.getThemeCardBg(), ClientState.getThemeCardHoverBg(), animHover("card_" + m.id, hov)), enabled ? accent : ClientState.getThemeBorder());
                    g.drawCircleFilled(bx + 9, by + 12, 3, enabled ? accent : ClientState.UI_TEXT_DIM);
                    int icoBoxX = bx + (cardW - 24) / 2;
                    g.drawRoundedRect(icoBoxX, by + 5, 24, 24, 6, ClientState.withAlpha(enabled ? accent : 0xFF71717A, 28));
                    drawAnimatedCardIcon(g, m.id, icoBoxX + 4, by + 9, 1.0F, enabled ? accent : 0xFFD4D4D8, accent);
                    String titleTxt = trimToWidth(g, m.name, cardW - 12);
                    g.text(titleTxt, bx + (cardW - g.textWidth(titleTxt)) / 2, by + 32, ClientState.UI_TEXT, false);
                    List<String> w = wrapText(g, m.desc, cardW - 16, 2);
                    for (int l = 0; l < w.size(); l++) g.text(w.get(l), bx + (cardW - g.textWidth(w.get(l))) / 2, by + 45 + l * 10, ClientState.UI_TEXT_MUTED, false);
                }
                if (hm != null && (!click || (my >= cy && my <= cy + ch)) && drawBtn(g, "fav_" + m.id, bx + cardW - 20, by + 6, 14, 14, 7, fav ? "*" : ".", 0x00000000, fav ? accent : ClientState.UI_TEXT_DIM, false, mx, my, click)) {
                    hm.favorite = !hm.favorite; toggleCtrl.triggerIconMorph("card_" + m.id); ClientConfig.get().save(); return true;
                }
                if (!click || (my >= cy && my <= cy + ch)) {
                    int btnW = cardW - 14;
                    if (drawBtn(g, "cfg_" + m.id, bx + 7, by + 74, btnW, 17, Math.max(2, menuRad / 2), "Config", 0xFF1B1B24, ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                        cardExpand.openFrom(bx, by, cardW, cardH, menuRad);
                        openModTarget(m.id); return true;
                    }
                    if (drawSwitch(g, "tog_" + m.id, bx + 7, by + 95, btnW, 18, enabled, accent, accentFg, mx, my, click)) {
                        triggerCardToggleAnim(m.id); toggleMod(m.id); return true;
                    }
                }
            } finally {
                if (stPushed) g.popTransform();
                SharedAnimationEngine.HoverScaleHelper.pop(g, cPushed);
            }
        }

        if (!matchingShortcuts.isEmpty()) {
            int sy = cy + modsH - curScroll;
            if (!click && sy >= cy && sy + 14 <= cy + ch) g.text("MATCHING SETTINGS PAGES", cx + 2, sy + 2, accent, false);
            sy += 16;
            for (int i = 0; i < matchingShortcuts.size(); i++) {
                String[] sc = matchingShortcuts.get(i);
                if (sy >= cy && sy + 30 <= cy + ch) {
                    if (!click) {
                        g.drawGlassCard(cx, sy, cw - 10, 30, Math.max(3, menuRad / 2), ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                        g.text(sc[1], cx + 10, sy + 11, ClientState.UI_TEXT, false);
                    }
                    if (drawBtn(g, "scj_" + sc[0], cx + cw - 74, sy + 6, 56, 18, 4, sc[3], accent, accentFg, true, mx, my, click)) {
                        clearSubEdits(); searchQuery = "";
                        if ("ui_themes".equals(sc[0])) { activeMenu = "ui_engine"; settingsSubTab = "themes"; }
                        else if ("ui_general".equals(sc[0])) { activeMenu = "ui_engine"; settingsSubTab = "general"; }
                        else if ("ui_controls".equals(sc[0])) { activeMenu = "ui_engine"; settingsSubTab = "controls"; }
                        else activeMenu = sc[0];
                        resetScroll(); return true;
                    }
                }
                sy += 34;
            }
        }

        if (!click) {
            SharedAnimationEngine.drawScrollBlurOverlay(g, scrollPhys.velocity(), ClientConfig.get().cachedScrollPhysics, cx - 2, cy, cw + 2, ch);
            g.disableScissor();
        }
        if (maxScrollPx > 0) { if (click && mx >= cx + cw - 10 && mx <= cx + cw + 4 && my >= cy && my <= cy + ch) { scrollTrackY = cy; scrollTrackH = ch; activeSliderId = "scroll_bar"; double pct = Math.max(0.0, Math.min(1.0, (my - cy) / (double) Math.max(1, ch))); scrollPhys.setDragNormalized(pct); return true; } if (!click) drawScrollbar(g, cx + cw - 4, cy, ch, totalH, curScroll, accent); }
        return false;
    }

    private void openModTarget(String id) {
        if ("skybox".equals(id)) { clearSubEdits(); activeMenu = "skybox"; resetScroll(); }
        else { editingModId = id; resetScroll(); }
    }

    private void triggerCardToggleAnim(String modId) {
        toggleCtrl.triggerIconMorph("card_" + modId);
    }

    private void drawAnimatedCardIcon(UiBridge.UiDraw g, String modId, int x, int y, float sc, int col, int accent) {
        toggleCtrl.drawSpringIcon(g, "card_" + modId, modId, x, y, sc, col, accent);
    }

    private boolean renderModSettingsPage(UiBridge.UiDraw g, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
        ClientConfig cfg = ClientConfig.get(); boolean isHud = cfg.hudModules.containsKey(editingModId), enabled = isModEnabled(editingModId);
        if (drawBtn(g, "set_back", cx, cy, 52, 20, Math.max(2, menuRad / 2), "< Back", 0xFF191922, ClientState.UI_TEXT, false, mx, my, click)) { editingModId = null; listeningKeyOptId = null; cardExpand.snapClosed(); resetScroll(); return true; }
        if (!click) {
            int tx = cx + 60;
            if (g.supportsModIcons()) {
                toggleCtrl.drawSpringIcon(g, "hdr_" + editingModId, editingModId, tx, cy + 2, 1.0F, accent, accent);
                tx += 20;
            }
            g.text(getModTitle(editingModId), tx, cy + 6, ClientState.UI_TEXT, false);
        }
        if (isHud && drawBtn(g, "set_rst", cx + cw - 110, cy, 56, 20, Math.max(2, menuRad / 2), "Reset", 0xFF191922, ClientState.UI_TEXT_MUTED, false, mx, my, click)) { cfg.resetModule(editingModId); return true; }
        if (drawSwitch(g, "set_tog_" + editingModId, cx + cw - 46, cy + 1, 46, 18, enabled, accent, accentFg, mx, my, click)) { toggleCtrl.triggerIconMorph("hdr_" + editingModId); toggleMod(editingModId); return true; }
        int listTop = cy + 25;
        if (isHud) {
            String[][] tabs = {{"settings","Settings"},{"geom","Layout"},{"style","Appearance"},{"vis","Display"}};
            if (drawAnimatedTabStrip(g, "mod_tabs", tabs, inspectorTab, cx, listTop, cw, mx, my, click, accent, menuRad)) return true;
            listTop += 24;
        }
        List<SettingRow> rows = new ArrayList<SettingRow>();
        if ("crosshair".equals(editingModId)) buildCrosshairRows(rows);
        else if ("zoom".equals(editingModId)) buildZoomRows(rows);
        else if ("freelook".equals(editingModId)) buildFreeLookRows(rows);
        else if ("fullbright".equals(editingModId)) buildFullbrightRows(rows);
        else if ("fov_mod".equals(editingModId)) buildFovRows(rows);
        else if ("hurtcam".equals(editingModId)) buildHurtCamRows(rows);
        else if ("view_bobbing".equals(editingModId)) buildViewBobbingRows(rows);
        else if ("low_fire".equals(editingModId)) buildLowFireRows(rows);
        else if ("low_shield".equals(editingModId)) buildLowShieldRows(rows);
        else if ("totem_mod".equals(editingModId)) buildTotemRows(rows);
        else if ("hit_kill_fx".equals(editingModId)) buildHitKillFxRows(rows);
        else if ("bossbar_mod".equals(editingModId)) buildBossbarRows(rows);
        else if ("hit_color".equals(editingModId)) buildHitColorRows(rows);
        else if ("hitboxes".equals(editingModId)) buildHitboxRows(rows);
        else if ("block_break".equals(editingModId)) buildBlockBreakRows(rows);
        else if ("block_outline".equals(editingModId)) buildBlockOutlineRows(rows);
        else if ("quick_wheel".equals(editingModId)) buildQuickWheelRows(rows);
        else if ("shulker_tips".equals(editingModId)) buildShulkerRows(rows);
        else if ("damage_numbers".equals(editingModId)) buildDamageNumbersRows(rows);
        else if ("music_player_mod".equals(editingModId)) buildMusicModRows(rows);
        else if ("nametags".equals(editingModId)) buildNametagsRows(rows);
        else if ("inv_scale".equals(editingModId)) buildInvScaleRows(rows);
        else if ("ambient_fx".equals(editingModId)) buildAmbientFxRows(rows);
        else if ("world_env".equals(editingModId)) buildWorldEnvRows(rows);
        else if ("particles".equals(editingModId)) buildParticlesRows(rows);
        else if ("chat_mod".equals(editingModId)) buildChatModRows(rows);
        else if (isHud) buildHudInspectorRows(rows, cfg.hudModules.get(editingModId));
        return renderScrollableRows(g, rows, cx, listTop, cw - 10, (cy + ch) - listTop, cw, mx, my, click, accent, accentFg, menuRad);
    }

    private void buildHudInspectorRows(List<SettingRow> rows, ClientConfig.HudModule m) {
        if ("waypoints".equals(m.id) && "settings".equals(inspectorTab)) {
            rows.add(accordionRow("wp_mgr", "WAYPOINTS MANAGER"));
            if (!foldedAccordions.contains("wp_mgr")) {
                rows.add(actionRow("+ Add Waypoint Here", "Save XYZ (" + ClientState.getPlayerX() + "," + ClientState.getPlayerY() + "," + ClientState.getPlayerZ() + ")", "wp_add"));
                for (int i = 0; i < ClientConfig.get().waypoints.size(); i++) {
                    ClientConfig.Waypoint w = ClientConfig.get().waypoints.get(i);
                    if (ClientState.isWaypointInWorld(w, ClientState.getCurrentWorldKey())) rows.add(waypointRow(w));
                }
                rows.add(sliderRow("Global Waypoint Size", "Multiplier for all waypoints (0.40x-2.50x)", "wp_scale", 0.40, 2.50, 0.05, false));
                rows.add(cycleRow("Waypoint Style", "Pill Card, Block Highlighter, Dot, or Tall Beacon", "wp_style", WP_STYLES));
                rows.add(boolRow("Auto Death Waypoint", "Automatically mark where you died", "wp_auto_death", true));
                rows.add(boolRow("Proximity Fade (<5m)", "Gently fade waypoints when standing close", "wp_proximity_fade", true));
                rows.add(boolRow("Overlap Declutter", "Nudge stacked waypoint pills apart vertically", "wp_declutter", true));
                rows.add(boolRow("Auto-Clear Death WP (6m)", "Remove death marker when you walk back within 6m", "wp_auto_clear_death", false));
                rows.add(boolRow("World Markers", "Show floating markers / block highlights in world", "wp_world_markers", true));
                rows.add(boolRow("Vertical Beacon Beams", "Draw translucent beam above marker", "wp_beam_beacon", true));
                rows.add(boolRow("Show Distance (m)", "Display meter distance inside tag", "wp_show_dist", true));
                rows.add(boolRow("Overworld <-> Nether Sync", "Auto-convert 8:1 coordinates", "wp_nether_sync", true));
                rows.add(boolRow("Offscreen Edge Pointers", "Show directional arrow when off-screen", "wp_offscreen_arrows", true));
            }
        }
        if ("minimap".equals(m.id) && "settings".equals(inspectorTab)) {
            rows.add(accordionRow("mm_cfg", "TERRAIN MINIMAP, WORLDMAP & SEED"));
            if (!foldedAccordions.contains("mm_cfg")) {
                rows.add(actionRow("Open Interactive Worldmap", "Pan, zoom, structures & right-click waypoints (M)", "open_worldmap"));
                rows.add(sliderRow("Minimap Size", "Resize minimap from Small (60px) to Big (180px)", "minimap_size", 60, 180, 4, true));
                rows.add(sliderRow("Minimap Zoom", "Terrain zoom level (0.50x - 3.00x)", "minimap_zoom", 0.50, 3.00, 0.10, false));
                rows.add(cycleRow("Minimap Shape", "Circle or Rounded Square", "minimap_shape", MINIMAP_SHAPES));
                rows.add(boolRow("Show Structures", "Display villages, temples, monuments, bastions, etc.", "minimap_structures", true));
                rows.add(boolRow("Hide Looted Structures", "Hide structures marked as Looted on Worldmap", "minimap_hide_looted", false));
                rows.add(boolRow("Worldmap Chunk Grid", "Show 16x16 chunk borders on Worldmap", "worldmap_chunk_grid", false));
                rows.add(boolRow("Minimap Coordinates", "Show XYZ pill at bottom of minimap", "minimap_coords", true));
                rows.add(boolRow("Slime Chunk Overlay", "Highlight slime chunks on Worldmap (needs seed)", "minimap_slime", false));
                rows.add(seedInputRow());
                rows.add(actionRow("Clear Map Cache", "Wipe saved terrain tiles for this world/dimension", "clear_map_cache"));
            }
            rows.add(accordionRow("mm_filters", "STRUCTURE FILTERS (SHOW / HIDE)"));
            if (!foldedAccordions.contains("mm_filters")) {
                rows.add(actionRow("Enable All Structures", "Turn ON all 12 structure types", "struct_all_on"));
                rows.add(actionRow("Disable All Structures", "Turn OFF all 12 (then enable only what you want)", "struct_all_off"));
                rows.add(boolRow("Ancient Cities (Sculk)", "Deep Dark Ancient Cities", "struct_ancient_city", true));
                rows.add(boolRow("Villages (Bell)", "Overworld Villages", "struct_village", true));
                rows.add(boolRow("Trial Chambers (Copper)", "Overworld Trial Chambers", "struct_trial_chamber", true));
                rows.add(boolRow("Ocean Monuments (Prismarine)", "Deep Ocean Monuments", "struct_monument", true));
                rows.add(boolRow("Pillager Outposts (Crossbow)", "Overworld Pillager Outposts", "struct_outpost", true));
                rows.add(boolRow("Woodland Mansions (Dark Oak)", "Dark Forest Mansions", "struct_mansion", true));
                rows.add(boolRow("Desert / Jungle Temples", "Surface Temples & Huts", "struct_temple", true));
                rows.add(boolRow("Ruined Portals (Crying Obs.)", "Overworld Ruined Portals", "struct_portal", true));
                rows.add(boolRow("Strongholds / Dungeons", "End Portal & Spawner markers", "struct_stronghold", true));
                rows.add(boolRow("Nether Fortresses (Bricks)", "Nether Fortresses & Blaze Spawners", "struct_fortress", true));
                rows.add(boolRow("Bastion Remnants (Gilded)", "Nether Bastion Remnants", "struct_bastion", true));
                rows.add(boolRow("End Cities (Purpur)", "Outer End Cities", "struct_end_city", true));
            }
        }
        if ("geom".equals(inspectorTab)) {
            rows.add(accordionRow("hud_pos", "POSITION & SIZE"));
            if (!foldedAccordions.contains("hud_pos")) {
                rows.add(modCycleRow("Anchor Lock (9-Point)", "Reference anchor point on screen", m.id, "anchor", ANCHORS));
                rows.add(sliderRow("Scale Multiplier", "Resize HUD from 0.25x to 4.0x", "mod_scale:" + m.id, 0.25, 4.0, 0.05, false));
                rows.add(sliderRow("X Coordinate", "Horizontal anchor position (0-100%)", "mod_x:" + m.id, 0.0, 1.0, 0.005, false));
                rows.add(sliderRow("Y Coordinate", "Vertical anchor position (0-100%)", "mod_y:" + m.id, 0.0, 1.0, 0.005, false));
                rows.add(sliderRow("Width Override (0=Auto)", "Fixed box width in pixels", "mod_w:" + m.id, 0, 320, 4, true));
                rows.add(sliderRow("Height Override (0=Auto)", "Fixed box height in pixels", "mod_h:" + m.id, 0, 180, 2, true));
                rows.add(sliderRow("Horizontal Padding", "Inner X spacing (1-24px)", "mod_padx:" + m.id, 1, 24, 1, true));
                rows.add(sliderRow("Vertical Padding", "Inner Y spacing (1-24px)", "mod_pady:" + m.id, 1, 24, 1, true));
                rows.add(sliderRow("Margin Offset", "Outer offset from anchor (0-16px)", "mod_margin:" + m.id, 0, 16, 1, true));
            }
        } else if ("style".equals(inspectorTab)) {
            rows.add(accordionRow("hud_bg", "BACKGROUND & BORDER"));
            if (!foldedAccordions.contains("hud_bg")) {
                rows.add(sliderRow("Individual Corner Roundness", "0px sharp to 24px pill (Global must be INDIV)", "mod_rad:" + m.id, 0, 24, 1, true));
                rows.add(modBoolRow("Background Box", "Draw clean backdrop container", m.id, "bg"));
                rows.add(colorRow("Background Color", "mod_bg:" + m.id));
                rows.add(sliderRow("Individual BG Opacity", "Backdrop alpha (Global must be INDIV)", "mod_opacity:" + m.id, 0.0, 1.0, 0.05, false));
                rows.add(modBoolRow("Border Outline", "Draw outline border around module", m.id, "border"));
                rows.add(sliderRow("Border Thickness", "Stroke width (0-3px)", "mod_bw:" + m.id, 0, 3, 1, true));
                rows.add(modCycleRow("Border Style", "Solid, Dashed, or Gradient", m.id, "borderStyle", BORDER_STYLES));
                rows.add(colorRow("Border Color 1", "mod_brd:" + m.id));
                rows.add(colorRow("Border Color 2 (Grad)", "mod_brd2:" + m.id));
            }
            rows.add(accordionRow("hud_rgb", "CHROMA RGB"));
            if (!foldedAccordions.contains("hud_rgb")) {
                rows.add(modBoolRow("Chroma RGB Wave", "Animated rainbow color wave", m.id, "chroma"));
                rows.add(sliderRow("Chroma Wave Speed", "Cycle speed multiplier", "mod_cspeed:" + m.id, 0.2, 4.0, 0.1, false));
                rows.add(sliderRow("Chroma Saturation", "Color intensity", "mod_csat:" + m.id, 0.1, 1.0, 0.05, false));
                rows.add(sliderRow("Chroma Angle", "Wave direction in degrees", "mod_cang:" + m.id, 0, 360, 15, true));
            }
        } else if ("settings".equals(inspectorTab)) {
            if ("ping".equals(m.id)) {
                rows.add(boolRow("Small Ping Above Hotbar", "Show compact numerical Tab ping centered above hotbar", "ping_above_hotbar", false));
                rows.add(boolRow("Number Only (e.g. 24ms)", "Hide 'Ping:' label on ping readout", "ping_number_only", false));
                rows.add(boolRow("Tab List Numeric Ping", "Show exact ms ping for all players on Tab", "tab_numeric_ping", true));
                rows.add(boolRow("Tab Ping 'ms' Suffix", "Display '24ms' vs '24' on Tab list", "tab_ping_suffix", true));
            }
            if ("scoreboard".equals(m.id)) {
                rows.add(boolRow("Replace Vanilla Scoreboard", "Hide default vanilla sidebar so only Aetheria Scoreboard is shown", "sb_hide_vanilla", true));
                rows.add(boolRow("Hide Red Score Numbers", "Hide right-side numeric scores", "sb_hide_numbers", false));
            }
            if ("saturation".equals(m.id)) { rows.add(cycleRow("Saturation Style", "Overlay / Bar / Text", "saturation_style", SAT_STYLES)); rows.add(boolRow("Saturation Glint", "Pulse golden outlines", "saturation_glint", true)); }
            if ("potions".equals(m.id)) {
                rows.add(boolRow("Hide Vanilla Potions", "Remove top-right vanilla icons", "potions_hide_vanilla", true));
                rows.add(boolRow("Auto-Hide When Empty", "Hide when no effects active", "potions_auto_hide", true));
                rows.add(cycleRow("Potion Display Style", "Vanilla, Compact, or Cards", "potions_style", POT_STYLES));
                rows.add(boolRow("Show Duration Timers", "Display remaining time", "potions_timers", true));
                rows.add(boolRow("Show Roman Numerals", "E.g. Speed II", "potions_numerals", true));
                rows.add(boolRow("Show Status Icons", "Render effect icons", "potions_show_icon", true));
                rows.add(boolRow("Blink Low Duration", "Flash under 10s left", "potions_blink", true));
            }
            if ("hotbar".equals(m.id)) {
                rows.add(cycleRow("Selector Style", "Pill, Underline, Box, or Off", "hotbar_sel_style", HOTBAR_SEL_STYLES));
                rows.add(boolRow("Custom Glass Hotbar BG", "Draw glass backdrop behind hotbar", "hotbar_custom_bg", false));
                rows.add(boolRow("Slot Numbers (1-9)", "Show small 1-9 key numbers on hotbar slots", "hotbar_slot_numbers", false));
                rows.add(boolRow("Held Item Info Pill", "Show held item name & durability above hotbar", "hotbar_held_info", false));
                rows.add(boolRow("Attack Cooldown Bar", "Show melee recharge bar right above hotbar", "hotbar_attack_bar", false));
            }
            if ("compass".equals(m.id)) {
                rows.add(boolRow("Skyrim Compass Bar Mode", "Horizontal scrolling compass strip with waypoints & structures", "compass_bar_mode", false));
                rows.add(sliderRow("Compass Bar Width", "Width of horizontal compass bar (120 - 280px)", "compass_bar_width", 120, 280, 10, true));
                rows.add(boolRow("Show Waypoints on Bar", "Display waypoint markers along compass strip", "compass_show_wps", true));
                rows.add(boolRow("Show Structures on Bar", "Display nearby structure markers on compass strip", "compass_show_structs", false));
                rows.add(boolRow("Show Degrees", "Show 0-360 yaw angle readout", "compass_degrees", true));
            }
            if ("pvp_supplies".equals(m.id)) {
                rows.add(boolRow("Compact Grid (No Boxes)", "Remove individual slot frames for compact grid", "pvp_supplies_compact", false));
                rows.add(boolRow("Empty Offhand Totem Alert", "Warn when offhand totem pops and spares remain", "pvp_empty_totem_alert", true));
            }
            if ("armor".equals(m.id)) {
                rows.add(cycleRow("Armor Display Style", "Icons, Durability Bar, Horizontal, or Text", "armor_style", ARMOR_STYLES));
                rows.add(boolRow("Show Durability Text", "Show % or uses", "armor_show_text", true));
                rows.add(boolRow("Percentage Mode", "Durability % vs uses", "armor_percent", true));
                rows.add(boolRow("Show Held & Offhand", "Include Main-hand & Off-hand durability slots", "armor_show_held", false));
                rows.add(boolRow("Show Empty Slots", "Keep empty hotbar-slot frames visible", "armor_show_empty", false));
                rows.add(boolRow("Hide Full (100%)", "Only show damaged armor pieces", "armor_hide_full", false));
                rows.add(boolRow("Low Armor Alert (<15%)", "Flash red warning on low durability armor", "armor_low_alert", true));
                rows.add(boolRow("Break Warning Chime (<10%)", "Play alert sound & center banner before Elytra/armor breaks", "armor_break_alert", true));
            }
                        if ("togglesprint".equals(m.id)) { rows.add(boolRow("Hide HUD Badge", "Keep active without box", "togglesprint_hide_hud", false)); rows.add(boolRow("ToggleSneak", "Tap Sneak to lock crouch", "pvp_togglesneak", false)); }
            if ("reach".equals(m.id)) {
                rows.add(boolRow("Live Hover Reach", "Show live distance when aiming at an entity", "reach_live_hover", true));
                rows.add(boolRow("Compact Format", "Show '2.84 b' instead of 'Reach: 2.84 blocks'", "reach_compact", false));
                rows.add(boolRow("Spacing / Reach Graph", "Show live hit-distance sparkline waveform", "reach_graph", false));
                rows.add(sliderRow("Reset Timeout (sec)", "Reset reach readout after idle seconds (0 = never)", "reach_timeout_sec", 0.0, 15.0, 0.5, false));
            }
            if ("pearl_cd".equals(m.id)) rows.add(boolRow("Auto-Hide When Ready", "Hide when ready", "pearl_auto_hide", true));
            if ("shield_cd".equals(m.id)) rows.add(boolRow("Auto-Hide When Ready", "Hide when shield is ready", "shield_auto_hide", true));
            if ("target_hud".equals(m.id)) rows.add(boolRow("Sticky Target (3.5s)", "Keep last attacked target visible for 3.5 seconds", "target_sticky", true));
            if ("kill_counter".equals(m.id)) rows.add(actionRow("Reset K/D Stats", "Zero session kills & deaths", "kd_reset"));
            if ("mini_inventory".equals(m.id)) rows.add(boolRow("Include Hotbar Row (4x9)", "Show hotbar slots 1-9 below the 3x9 backpack grid", "mini_inv_show_hotbar", false));
            if ("music_player".equals(m.id)) buildMusicModRows(rows);
            if ("music_lyrics".equals(m.id)) buildLyricsOnlyRows(rows);
            if ("fps".equals(m.id)) { rows.add(boolRow("Show 'FPS' Label", "Display 'FPS' suffix", "fps_show_label", true)); rows.add(boolRow("Show 1% Low & Min", "Detailed FPS stats", "fps_detailed", false)); }
            if ("coords".equals(m.id)) { rows.add(boolRow("Show Facing", "Include direction", "coords_facing", true)); rows.add(boolRow("Nether 8:1 Coords", "Auto-convert X/Z", "coords_nether", true)); rows.add(boolRow("Compact Line", "Single-line XYZ", "coords_compact", false)); }
            if ("clock".equals(m.id)) { rows.add(boolRow("24-Hour Format", "24h vs AM/PM", "clock_24h", false)); rows.add(boolRow("Show Seconds", "Display :SS", "clock_seconds", false)); }
            if ("speedometer".equals(m.id)) rows.add(cycleRow("Speed Unit", "b/s, km/h, or mph", "speed_unit", SPEED_UNITS));
            if ("keystrokes".equals(m.id)) { rows.add(boolRow("Show CPS", "LMB/RMB counters", "keystrokes_cps", true)); rows.add(boolRow("Show Spacebar", "Space key", "keystrokes_space", true)); rows.add(boolRow("Show Shift/Ctrl", "Modifier keys", "keystrokes_mods", false)); }
            if ("watermark".equals(m.id)) rows.add(modTextInputRow("Watermark Text", "Custom text displayed on HUD", "customText:" + m.id, "Aetheria Client"));
            rows.add(modTextInputRow("Prefix", "Optional text prepended to module", "prefix:" + m.id, "None..."));
            rows.add(modTextInputRow("Suffix", "Optional text appended to module", "suffix:" + m.id, "None..."));
            rows.add(colorRow("Text / Icon Color", "mod:" + m.id));
            rows.add(sliderRow("Text Opacity", "Foreground alpha (10-100%)", "mod_topac:" + m.id, 0.1, 1.0, 0.05, false));
            rows.add(modBoolRow("Text Shadow", "Drop shadow behind text", m.id, "shadow"));
            rows.add(sliderRow("Letter Spacing", "Pixel tracking (0-3px)", "mod_lspace:" + m.id, 0, 3, 1, true));
            rows.add(modCycleRow("Bracket Style", "Wrap text in [], (), <>, {}", m.id, "bracketStyle", BRACKETS));
        } else {
            rows.add(modBoolRow("Hide in F1 Mode", "Auto-hide during F1", m.id, "hideInF1"));
            rows.add(modBoolRow("Hide in Chat", "Auto-hide while chat is open", m.id, "hideInChat"));
            rows.add(modBoolRow("Hide in Inventory", "Auto-hide inside menus", m.id, "hideInInventory"));
            rows.add(modBoolRow("Hide in F3 Debug", "Auto-hide when F3 overlay is open", m.id, "hideInF3"));
            if ("stopwatch".equals(m.id)) { rows.add(actionRow("Stopwatch Toggle", "Start or pause stopwatch", "sw_toggle")); rows.add(actionRow("Stopwatch Reset", "Reset to 00:00.0", "sw_reset")); }
            if ("countdown".equals(m.id)) rows.add(actionRow("Start 60s Countdown", "Starts a 1-minute alert", "cd_60"));
        }
    }

    private String getSettingsTabLabel(String id) {
        if ("general".equals(id)) return "General & Perf";
        if ("controls".equals(id)) return "Keybinds";
        if ("reset".equals(id)) return "Reset";
        return "Themes & UI";
    }

    private boolean renderUiEnginePage(UiBridge.UiDraw g, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
        String[][] tabs = {{"themes","Themes & UI"},{"general","General & Perf"},{"controls","Keybinds"},{"reset","Reset"}};
        if (drawAnimatedTabStrip(g, "set_tabs", tabs, settingsSubTab, cx, cy, cw, mx, my, click, accent, menuRad)) return true;

        int listTop = cy + 25;
        List<SettingRow> rows = new ArrayList<SettingRow>();

        if ("general".equals(settingsSubTab)) {
            rows.add(accordionRow("set_perf", "PERFORMANCE & ENGINE"));
            if (!foldedAccordions.contains("set_perf")) {
                rows.add(boolRow("Unfocused FPS Saver", "Cap FPS when game window is unfocused", "perf_unfocused_fps", true));
                rows.add(boolRow("Mute Audio When Unfocused", "Automatically mute master volume when Alt-Tabbed", "perf_mute_unfocused", false));
                rows.add(boolRow("HUD String Cache Boost", "20Hz HUD data cache & zero-alloc boost for higher FPS", "perf_hud_throttle", true));
                rows.add(boolRow("Smart Particle Frustum Cull", "Skip spawning invisible clutter particles behind camera", "perf_cull_particles", true));
            }
            rows.add(accordionRow("set_anim", "ANIMATIONS & AUDIO"));
            if (!foldedAccordions.contains("set_anim")) rows.add(uiAnimPreviewRow());
            if (!foldedAccordions.contains("set_anim")) {
                rows.add(boolRow("UI Animations", "Master toggle for all menu, transition & HUD animations", "ui_animations", true));
                rows.add(cycleRow("Animation Preset", "Minimal (fast performance) vs Smooth (spring, pill, card expand & morph)", "ui_anim_preset", SharedAnimationEngine.ANIM_PRESETS));
                rows.add(cycleRow("Toggle Animation", "Glide (subtle smooth), Spring (gentle bounce), or Snappy", "ui_toggle_anim", SharedAnimationEngine.TOGGLE_ANIM_MODES));
                rows.add(boolRow("In-Game HUD Animations", "Sliding hotbar pill, springy keystrokes & fold-down toasts", "ui_hud_anims", true));
                rows.add(boolRow("Scroll Blur & Inertia", "Inertial elastic scrolling with subtle velocity blur", "ui_scroll_blur", true));
                rows.add(sliderRow("Animation Speed", "Transition speed (0.5x-2.5x)", "ui_anim_speed", 0.5, 2.5, 0.1, false));
                rows.add(boolRow("UI Click Sounds", "Subtle click audio on buttons", "ui_click_sound", true));
                rows.add(boolRow("Hover Tooltips", "Show descriptive tooltips on hover", "ui_tooltips", true));
                rows.add(boolRow("Server Safe Mode", "Disable Minimap, Waypoints & Seed Map on multiplayer servers", "server_safe_mode", false));
            }
            rows.add(accordionRow("set_hudg", "GLOBAL HUD EDITOR"));
            if (!foldedAccordions.contains("set_hudg")) {
                rows.add(boolRow("HUD Magnetic Snap Grid", "Snap to 40-step grid", "hud_snap_grid", true));
                rows.add(boolRow("HUD Alignment Guides", "Show center snap lines", "hud_align_guides", true));
                rows.add(boolRow("Global HUD Text Shadow", "Clean drop shadow toggle", "hud_shadow", true));
            }
        } else if ("controls".equals(settingsSubTab)) {
            rows.add(accordionRow("set_keys", "CLIENT & MODULE KEYBINDS"));
            if (!foldedAccordions.contains("set_keys")) {
                rows.add(keybindRow("Menu Keybind", "Open Aetheria Client menu", "ctl_menu_key", "RSHIFT"));
                rows.add(keybindRow("Menu Wheel Keybind", "Open radial quick-action menu wheel", "ctl_wheel_key", "V"));
                rows.add(keybindRow("Waypoints Menu Keybind", "Open dedicated Waypoints manager", "ctl_waypoints_key", "B"));
                rows.add(keybindRow("Quick Waypoint Here", "Instantly drop a waypoint at your XYZ", "ctl_quick_wp_key", "NONE"));
                rows.add(keybindRow("Worldmap Keybind", "Open full-screen interactive Worldmap", "ctl_worldmap_key", "M"));
                rows.add(keybindRow("Fullbright Toggle Key", "Quick-toggle Fullbright in-game", "ctl_fullbright_key", "F7"));
                rows.add(keybindRow("Profile Cycle Keybind", "Cycle active HUD profile preset", "ctl_profile_key", "F6"));
                rows.add(keybindRow("Zoom Keybind", "Hold to activate Optical Zoom", "cam_zoom_key", "C"));
                rows.add(keybindRow("FreeLook Keybind", "Hold for 360-degree camera rotation", "util_freelook_key", "LALT"));
                rows.add(keybindRow("Stopwatch Toggle Key", "Start/Pause Stopwatch HUD", "ctl_stopwatch_key", "NONE"));
                rows.add(keybindRow("Countdown 60s Key", "Start 60-second Countdown HUD", "ctl_countdown_key", "NONE"));
                rows.add(keybindRow("Speedrun Split Key", "Advance Speedrun Split phase", "ctl_split_key", "NONE"));
                rows.add(keybindRow("Light Overlay Key", "Toggle Mob Spawn Light-Level X grid", "ctl_light_key", "NONE"));
                rows.add(keybindRow("Chunk Borders Key", "Toggle 3D Chunk Borders", "ctl_chunk_key", "NONE"));
                rows.add(keybindRow("Music Play/Pause Key", "Toggle Spotify/System or Local playback", "ctl_music_play_key", "NONE"));
                rows.add(keybindRow("Music Next Track Key", "Skip to next song", "ctl_music_next_key", "NONE"));
                rows.add(keybindRow("Music Prev Track Key", "Go to previous song", "ctl_music_prev_key", "NONE"));
                rows.add(keybindRow("Show Lyrics Toggle Key", "Show/Hide synced lyrics HUD", "ctl_lyrics_toggle_key", "NONE"));
            }
        } else if ("reset".equals(settingsSubTab)) {
            rows.add(actionRow("Reset All HUD Positions", "Restore default HUD module layout & sizes", "reset_layout"));
            rows.add(actionRow("Reset Homescreen Layout", "Restore default 20 Homescreen widgets", "reset_title"));
            rows.add(actionRow("Reset Pause Screen Layout", "Restore default 22 Pause Screen widgets", "reset_pause"));
            rows.add(actionRow("Reset All Client Settings", "Factory reset all options, profiles & layouts", "reset_all"));
        } else {
            rows.add(accordionRow("set_theme", "THEME, SCALE & SCREENS"));
            if (!foldedAccordions.contains("set_theme")) {
rows.add(cycleRow("Mod Menu Theme", "Midnight, Obsidian, Slate, Cyber, Sakura, Emerald, Crimson", "ui_theme", THEME_MODES));
                rows.add(sliderRow("Mod Menu Scale", "Scale Mod Menu (0.70x - 1.45x)", "ui_menu_scale", 0.70, 1.45, 0.05, false));
rows.add(boolRow("Clean Sans-Serif Font", "Smooth crisp non-Minecrafty font", "ui_clean_font", true));
                rows.add(boolRow("World Backdrop Blur", "Gaussian blur behind Aetheria menus", "ui_menu_blur", true));
                rows.add(boolRow("Custom Server List", "Animated server browser with mod & banner support", "ui_custom_servers", true));
                rows.add(boolRow("Custom Loading Screens", "Aetheria connecting & chunk loading screens", "ui_custom_loading", true));
                rows.add(boolRow("Custom Options Hub", "Aetheria main MC options menu", "ui_custom_options", true));
                rows.add(boolRow("Custom Video Settings", "Aetheria video screen (+ Sodium/Iris buttons)", "ui_custom_video", true));
                rows.add(boolRow("Prefer Sodium Video", "Jump straight to Sodium instead of Aetheria Video", "ui_video_prefer_sodium", false));
                rows.add(boolRow("Custom Sound Settings", "Aetheria audio & volume sliders screen", "ui_custom_sound", true));
                rows.add(boolRow("Custom Controls & Binds", "Aetheria mouse & searchable keybinds screen", "ui_custom_controls", true));
                rows.add(boolRow("Custom Skin Customization", "Aetheria 3D skin layers & cape screen", "ui_custom_skin", true));
                rows.add(actionRow("Homescreen & Panorama", "Open 3D Panorama & 20-widget customizer", "homescreen_cfg"));
                rows.add(actionRow("Pause (ESC) Screen", "Open Pause Screen layout & 22-widget customizer", "pausescreen_cfg"));
            }
            rows.add(accordionRow("set_style", "COLORS, ROUNDING & CARDS"));
            if (!foldedAccordions.contains("set_style")) {
                rows.add(accentRow("Accent Color"));
                rows.add(colorRow("Custom Accent HEX", "opt:ui_accent_custom"));
                rows.add(colorRow("Mod Menu BG Tint", "opt:ui_menu_bg_tint"));
                rows.add(sliderRow("BG Tint Strength", "Blend custom tint color into Mod Menu (0%-100%)", "ui_menu_tint_strength", 0.0, 1.0, 0.05, false));
                rows.add(sliderRow("Menu Opacity", "Mod Menu transparency (when Global is INDIV)", "ui_menu_opacity", 0.45, 1.0, 0.05, false));
                rows.add(sliderRow("Backdrop Dim", "Darkness behind Mod Menu (0%-85%)", "ui_menu_backdrop_dim", 0.0, 0.85, 0.05, false));
                rows.add(sliderRow("Global Corner Rounding", "INDIV = per-HUD | 0-24 = force all", "global_hud_rounding", -1, 24, 1, true));
                rows.add(sliderRow("Global Background Opacity", "INDIV = per-HUD | 0%-100% = force all", "global_hud_opacity", -0.05, 1.0, 0.05, false));
                rows.add(sliderRow("Menu Corner Rounding", "ClickGUI roundness (when Global is INDIV)", "ui_menu_rounding", 0, 24, 1, true));
                rows.add(cycleRow("Toggle Switch Style", "Pill or Checkbox", "ui_switch_style", SWITCH_STYLES));
                rows.add(sliderRow("Module Card Width", "Grid card width (105-200px)", "ui_card_width", 105, 200, 5, true));
            }
        }
        return renderScrollableRows(g, rows, cx, listTop, cw - 10, (cy + ch) - listTop, cw, mx, my, click, accent, accentFg, menuRad);
    }

    private boolean renderProfilesPage(UiBridge.UiDraw g, int cx, int cy, int cw, int ch, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
        List<SettingRow> rows = new ArrayList<SettingRow>();
        rows.add(boolRow("Auto-Profile Per World", "Remember active profile separately for each server/world", "profile_auto_world", true));
        rows.add(actionRow("Export Profile Code", "Copy HUD layout + theme code to clipboard", "prof_export"));
        rows.add(actionRow("Import Profile Code", "Apply AETH1:... layout code from clipboard", "prof_import"));
        rows.add(profileRow("PvP", "FPS, Ping, CPS, Keystrokes, Target HUD, Combo, Reach, Potions, Armor & Scoreboard"));
        rows.add(profileRow("Survival", "Coords + Nether, Biome, Light Level, Day/Weather, Waypoints, Scoreboard & WAILA"));
        rows.add(profileRow("SMP", "Coords, Ping, TPS, Server IP, Players, Waypoints, Death Tracker, Totems & Scoreboard"));
        rows.add(profileRow("Minimal", "Ultra-clean FPS, Coordinates & Ping only"));
        rows.add(profileRow("Cinematic", "Zero clutter - hides HUDs except active Zoom badge"));
        return renderScrollableRows(g, rows, cx, cy, cw - 10, ch, cw, mx, my, click, accent, accentFg, menuRad);
    }

    private boolean renderScrollableRows(UiBridge.UiDraw g, List<SettingRow> rows, int cx, int listY, int rw, int listH, int cw, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
        int totalH = 0;
        for (int i = 0; i < rows.size(); i++) totalH += foldDown.pushedHeight(i, rows.get(i).height()) + 6;
        maxScrollPx = Math.max(0, totalH - listH); scrollPhys.setMaxScroll(maxScrollPx);
        float pageSlide = !click && ClientConfig.get().getBool("ui_animations", true) ? (1.0F - pageFadeT) * 8.0F : 0.0F;
        boolean pushedSlide = !click && pageSlide > 0.2F;
        if (!click) g.enableScissor(cx - 2, listY, cx + rw + 2, listY + listH);
        if (pushedSlide) g.pushTransform(0.0F, pageSlide, 1.0F);
        int curScroll = scrollPhys.posInt(), ry = listY - curScroll;
        for (int i = 0; i < rows.size(); i++) {
            SettingRow row = rows.get(i); int fullH = row.height();
            int pushedH = foldDown.pushedHeight(i, fullH);
            if (ry + pushedH >= listY && ry <= listY + listH && (!click || (my >= listY && my <= listY + listH))) {
                boolean fPushed = !click && foldDown.pushFold(g, cx, ry, fullH, i);
                boolean acted = false;
                try {
                    acted = row.renderOrHandle(g, cx, ry, rw, mx, my, click, accent, accentFg, menuRad);
                    if (!click) foldDown.drawFoldCrease(g, cx, ry, rw, fullH, i);
                } finally {
                    if (fPushed) g.popTransform();
                }
                if (acted) {
                    if (pushedSlide) g.popTransform();
                    return true;
                }
            }
            ry += pushedH + 6;
        }
        if (pushedSlide) g.popTransform();
        if (!click) {
            SharedAnimationEngine.drawScrollBlurOverlay(g, scrollPhys.velocity(), ClientConfig.get().cachedScrollPhysics, cx - 2, listY, rw + 4, listH);
            g.disableScissor();
        }
        if (maxScrollPx > 0) { if (click && mx >= cx + cw - 10 && mx <= cx + cw + 4 && my >= listY && my <= listY + listH) { scrollTrackY = listY; scrollTrackH = listH; activeSliderId = "scroll_bar"; double pct = Math.max(0.0, Math.min(1.0, (my - listY) / (double) Math.max(1, listH))); scrollPhys.setDragNormalized(pct); return true; } if (!click) drawScrollbar(g, cx + cw - 4, listY, listH, totalH, curScroll, accent); }
        return false;
    }

    private void buildCrosshairRows(List<SettingRow> rows) {
        rows.add(xhairPreviewRow()); rows.add(xhairPixelEditorRow());
        rows.add(accordionRow("xh_gen", "SHAPE & COLORS"));
        if (!foldedAccordions.contains("xh_gen")) {
            rows.add(cycleRow("Default Shape", "Choose 'CUSTOM' to use Default Pixel Grid", "pvp_xhair_style", XHAIR_STYLES));
            rows.add(sliderRow("Custom Pixel Size", "Scale (1x-3x) for CUSTOM", "xhair_pixel_scale", 1, 3, 1, true));
            rows.add(sliderRow("Size", "Arm length or radius", "xhair_size", 2, 16, 1, true));
            rows.add(sliderRow("Center Gap", "Center spacing", "xhair_gap", 0, 8, 1, true));
            rows.add(sliderRow("Thickness", "Pixel width (1-3px)", "xhair_thick", 1, 3, 1, true));
            rows.add(colorRow("Crosshair Color", "opt:pvp_xhair_color"));
        }
        rows.add(accordionRow("xh_atk", "ATTACK INDICATOR & TARGET"));
        if (!foldedAccordions.contains("xh_atk")) {
            rows.add(cycleRow("Attack Indicator", "Cooldown bar or dot below crosshair", "pvp_xhair_atk_ind", ATK_IND_MODES));
            rows.add(boolRow("Always Show Indicator", "Show even when 100% charged", "pvp_xhair_atk_always", false));
            rows.add(colorRow("Attack Indicator Color", "opt:pvp_xhair_atk_color"));
            rows.add(boolRow("Player-in-View Switch", "Change shape/color on target", "pvp_xhair_target", true));
            rows.add(boolRow("Players Only", "ON = Players | OFF = All Mobs", "pvp_xhair_target_players_only", true));
            rows.add(boolRow("Auto Hit Distance", "Match active weapon/player reach (Spears, Reach, etc.)", "pvp_xhair_target_auto_reach", true));
            if (!ClientConfig.get().getBool("pvp_xhair_target_auto_reach", true)) {
                rows.add(sliderRow("Detection Range", "Manual max distance in blocks", "xhair_range", 3, 32, 1, true));
            }
            rows.add(cycleRow("In-View Shape", "Choose 'CUSTOM' for Player-in-View Grid", "pvp_xhair_target_style", TARGET_STYLES));
            rows.add(colorRow("In-View Color", "opt:pvp_xhair_target_color"));
        }
    }
    private void buildZoomRows(List<SettingRow> rows) { rows.add(sliderRow("Zoom Magnification", "Base zoom (2x-12x)", "zoom_fac", 2, 12, 1, true)); rows.add(boolRow("Scroll Wheel Zoom", "Scroll while zooming to adjust", "cam_zoom_scroll", true)); rows.add(boolRow("Reset Scroll on Release", "Reset when released", "cam_zoom_reset_scroll", true)); rows.add(boolRow("Smooth Zoom Easing", "Smooth FOV transitions", "cam_zoom_ease", true)); rows.add(boolRow("Slow Mouse While Zoomed", "Precision aiming", "cam_zoom_slow", true)); rows.add(keybindRow("Zoom Keybind", "Click and press ANY key", "cam_zoom_key", "C")); }
    private void buildFreeLookRows(List<SettingRow> rows) { rows.add(boolRow("Enable FreeLook 360", "Rotate camera freely 360 degrees", "util_freelook", true)); rows.add(boolRow("Smooth Snap-Back", "Smoothly ease camera back when releasing FreeLook", "util_freelook_smooth", true)); rows.add(boolRow("F5 Ctrl+Scroll Distance", "Hold LCTRL + Scroll in 3rd-person to zoom camera out", "cam_f5_scroll", false)); rows.add(keybindRow("FreeLook Keybind", "Click and press ANY key", "util_freelook_key", "LALT")); }
    private void buildFullbrightRows(List<SettingRow> rows) { rows.add(boolRow("Fullbright", "Max in-world brightness", "util_fullbright", false)); rows.add(sliderRow("Brightness Level", "Gamma multiplier", "util_fullbright_level", 2.0, 15.0, 1.0, false)); rows.add(keybindRow("Fullbright Toggle Key", "Quick-toggle Fullbright in-game", "ctl_fullbright_key", "F7")); }
    private void buildFovRows(List<SettingRow> rows) { rows.add(boolRow("Dynamic FOV", "Shift FOV on sprint/bow", "cam_fov_dynamic", true)); rows.add(sliderRow("FOV Effect Intensity", "0.0x static to 1.5x", "cam_fov_factor", 0.0, 1.5, 0.05, false)); rows.add(boolRow("Sprint FOV Shift", "Zoom out when sprinting", "cam_fov_sprint", true)); rows.add(boolRow("Bow Drawing FOV Zoom", "Zoom in when drawing bow", "cam_fov_bow", true)); }
    private void buildHurtCamRows(List<SettingRow> rows) { rows.add(boolRow("No Hurt Cam", "Disable damage screen shake", "pvp_no_hurtcam", false)); rows.add(sliderRow("Hurt Cam Shake Strength", "0% none to 100% vanilla", "pvp_hurtcam_factor", 0.0, 1.0, 0.05, false)); }
    private void buildViewBobbingRows(List<SettingRow> rows) {
        rows.add(viewBobbingPreviewRow());
        rows.add(boolRow("Enable Minimal View Bobbing", "Customize camera screen shake & held-item bobbing separately", "vis_min_bobbing", false));
        rows.add(sliderRow("Camera Bobbing %", "World screen bobbing (0% = zero shake, 100% = vanilla)", "vis_bob_camera", 0.0, 1.0, 0.05, false));
        rows.add(sliderRow("Hand / Item Bobbing %", "First-person hand sway (0% = static, 50% = subtle)", "vis_bob_hand", 0.0, 1.0, 0.05, false));
        rows.add(boolRow("Disable Camera Roll Tilt", "Remove side-to-side roll tilt during step bobbing", "vis_bob_no_tilt", true));
        rows.add(actionRow("Preset: Zero Shake + 50% Hand", "No camera shake while keeping subtle hand sway", "bob_pre_subtle"));
        rows.add(actionRow("Preset: Completely Still (0%)", "Zero camera shake and zero hand sway", "bob_pre_zero"));
    }
    private void buildLowFireRows(List<SettingRow> rows) { rows.add(lowFirePreviewRow()); rows.add(boolRow("Low Fire Overlay", "Lower first-person flame overlay", "pvp_low_fire", true)); rows.add(boolRow("Override Resource Pack", "Apply Low Fire even if a resource pack modifies fire", "pvp_low_fire_override_rp", true)); rows.add(sliderRow("Fire Vertical Offset", "Shift flame downward", "fire_offset", -0.70, 0.0, 0.02, false)); }
        private void buildTotemRows(List<SettingRow> rows) {
        rows.add(totemPreviewRow());
        rows.add(accordionRow("tot_hand", "IN-HAND TOTEM"));
        if (!foldedAccordions.contains("tot_hand")) {
            rows.add(boolRow("Small Totem in Hand", "Shrink Totem of Undying in first-person hand", "pvp_small_totem", false));
            rows.add(sliderRow("In-Hand Totem Scale", "Totem size in hand (0.35x - 1.00x)", "pvp_small_totem_scale", 0.35, 1.00, 0.05, false));
            rows.add(sliderRow("In-Hand Totem Y Offset", "Lower totem height (-0.45 to 0.15)", "pvp_small_totem_y", -0.45, 0.15, 0.02, false));
        }
        rows.add(accordionRow("tot_part", "TOTEM POP PARTICLES"));
        if (!foldedAccordions.contains("tot_part")) {
            rows.add(boolRow("Hide Totem Particles (Gone)", "Completely disable green/yellow totem pop particles", "pvp_totem_part_hide", false));
            rows.add(sliderRow("Totem Particle Size", "Make totem particles smaller (0.15x - 1.00x)", "pvp_totem_part_scale", 0.15, 1.00, 0.05, false));
            rows.add(sliderRow("Totem Particle Amount", "Reduce burst particle density (10% - 100%)", "pvp_totem_part_amount", 0.10, 1.00, 0.05, false));
        }
    }
    private void buildBossbarRows(List<SettingRow> rows) {
        rows.add(accordionRow("bb_boss", "VANILLA BOSSBAR"));
        if (!foldedAccordions.contains("bb_boss")) {
            rows.add(boolRow("Hide Bossbar", "Completely hide top boss health bar", "boss_hide", false));
            rows.add(sliderRow("Bossbar Scale", "Resize bossbar (0.50x - 1.50x)", "boss_scale", 0.50, 1.50, 0.05, false));
            rows.add(sliderRow("Bossbar Y Offset", "Move bossbar down/up (-40 to +120px)", "boss_y_offset", -40, 120, 2, true));
        }
        rows.add(accordionRow("bb_act", "ACTIONBAR OVERLAY"));
        if (!foldedAccordions.contains("bb_act")) {
            rows.add(boolRow("Hide Actionbar", "Hide hotbar actionbar overlay text", "actionbar_hide", false));
            rows.add(sliderRow("Actionbar Scale", "Resize actionbar text (0.60x - 1.40x)", "actionbar_scale", 0.60, 1.40, 0.05, false));
            rows.add(sliderRow("Actionbar Y Offset", "Move actionbar up/down (-80 to +40px)", "actionbar_y_offset", -80, 40, 2, true));
        }
    }

    private void buildHitKillFxRows(List<SettingRow> rows) {
        rows.add(killEffectPreviewRow());
        rows.add(accordionRow("hk_kill", "ELIMINATION EFFECTS & AUDIO"));
        if (!foldedAccordions.contains("hk_kill")) {
            rows.add(cycleRow("Elimination Effect", "3D shockwave, particle & lighting burst on elimination", "pvp_kill_effect", KILL_EFFECT_TYPES));
            rows.add(sliderRow("Kill Effect Intensity", "Scale size, particle count & shockwaves (0.50x - 2.50x)", "pvp_kill_effect_intensity", 0.50, 2.50, 0.10, false));
            rows.add(boolRow("Kill Screen Edge Flash", "Flash screen borders in effect color on kill", "pvp_kill_flash", true));
            rows.add(boolRow("Kill Sound Effect", "Play a sound chime when you eliminate a target", "pvp_kill_sound", false));
            rows.add(cycleRow("Kill Sound Type", "Ding, Orb, Level Up, Anvil, Bell, or Amethyst", "pvp_kill_sound_type", KILL_SOUND_TYPES));
            rows.add(sliderRow("Kill Sound Volume", "Volume of kill sound effect (10% - 100%)", "pvp_kill_sound_vol", 0.10, 1.00, 0.05, false));
            rows.add(actionRow("Replay Elimination Preview", "Trigger animation & audio preview", "test_kill_fx"));
        }
        rows.add(accordionRow("hk_hit", "COMBAT HIT AUDIO"));
        if (!foldedAccordions.contains("hk_hit")) {
            rows.add(boolRow("Custom Hit Sound", "Play a custom sound on every melee hit", "pvp_hit_sound", false));
            rows.add(cycleRow("Hit Sound Type", "Orb, Anvil, Bell, Amethyst, or Click", "pvp_hit_sound_type", HIT_SOUND_TYPES));
            rows.add(boolRow("Combo Pitch Scaling", "Increase pitch with consecutive hits & criticals", "pvp_hit_sound_pitch_combo", true));
            rows.add(sliderRow("Hit Sound Volume", "Volume of melee hit sound (10% - 100%)", "pvp_hit_sound_vol", 0.10, 1.00, 0.05, false));
            rows.add(actionRow("Preview Hit Sound", "Play the selected melee hit sound", "test_hit_sound"));
        }
    }

    private void buildLowShieldRows(List<SettingRow> rows) { rows.add(lowShieldPreviewRow()); rows.add(boolRow("Enable Low Shield", "Lower & resize first-person shield", "pvp_low_shield", false)); rows.add(boolRow("Override Resource Pack", "Apply Low Shield even if a resource pack modifies shields", "pvp_low_shield_override_rp", true)); rows.add(boolRow("Only While Blocking", "Apply offset only when holding RMB", "pvp_low_shield_blocking", false)); rows.add(sliderRow("Shield Scale", "Resize shield (0.40x - 1.20x)", "pvp_low_shield_scale", 0.40, 1.20, 0.05, false)); rows.add(sliderRow("Vertical Y Offset", "Move shield down/up (-0.60 to 0.20)", "pvp_low_shield_y", -0.60, 0.20, 0.02, false)); rows.add(sliderRow("Horizontal X Offset", "Shift inward/outward (-0.30 to 0.30)", "pvp_low_shield_x", -0.30, 0.30, 0.02, false)); }
    private void buildViewmodelRows(List<SettingRow> rows) {
        rows.add(viewmodelPreviewRow()); rows.add(accordionRow("vm_totem", "SMALL TOTEM & GENERAL"));
        if (!foldedAccordions.contains("vm_totem")) { rows.add(boolRow("Enable Hand / Viewmodel", "Customize main & off-hand positions", "vm_enabled", false)); rows.add(boolRow("Small Totem", "Shrink Totem of Undying in hand", "pvp_small_totem", false)); rows.add(sliderRow("Small Totem Scale", "Totem size (0.35x - 1.00x)", "pvp_small_totem_scale", 0.35, 1.00, 0.05, false)); rows.add(sliderRow("Small Totem Y Offset", "Lower totem height (-0.45 to 0.15)", "pvp_small_totem_y", -0.45, 0.15, 0.02, false)); }
        rows.add(accordionRow("vm_main", "MAIN HAND POSITION"));
        if (!foldedAccordions.contains("vm_main")) { rows.add(sliderRow("Main Hand X", "Left/Right (-0.50 to 0.50)", "vm_main_x", -0.50, 0.50, 0.02, false)); rows.add(sliderRow("Main Hand Y", "Down/Up (-0.50 to 0.50)", "vm_main_y", -0.50, 0.50, 0.02, false)); rows.add(sliderRow("Main Hand Z", "Forward/Back (-0.50 to 0.50)", "vm_main_z", -0.50, 0.50, 0.02, false)); rows.add(sliderRow("Main Hand Scale", "Individual main hand scale (0.25x - 1.80x)", "vm_main_scale", 0.25, 1.80, 0.05, false)); }
        rows.add(accordionRow("vm_off", "OFF-HAND POSITION"));
        if (!foldedAccordions.contains("vm_off")) { rows.add(sliderRow("Off-Hand X", "Left/Right (-0.50 to 0.50)", "vm_off_x", -0.50, 0.50, 0.02, false)); rows.add(sliderRow("Off-Hand Y", "Down/Up (-0.50 to 0.50)", "vm_off_y", -0.50, 0.50, 0.02, false)); rows.add(sliderRow("Off-Hand Z", "Forward/Back (-0.50 to 0.50)", "vm_off_z", -0.50, 0.50, 0.02, false)); rows.add(sliderRow("Off-Hand Scale", "Individual off-hand scale (0.25x - 1.80x)", "vm_off_scale", 0.25, 1.80, 0.05, false)); }
    }
    private void buildHitColorRows(List<SettingRow> rows) {
        rows.add(hitColorPreviewRow()); rows.add(boolRow("Enable Hit Colorizer", "Replace vanilla red damage flash", "pvp_hit_color", false)); rows.add(boolRow("Chroma RGB Hit Flash", "Cycle rainbow colors on damage", "pvp_hit_color_chroma", false)); rows.add(sliderRow("Tint Intensity", "Blend strength (10% - 100%)", "pvp_hit_color_alpha", 0.10, 1.00, 0.05, false)); rows.add(colorRow("Hit Flash Color", "opt:pvp_hit_color_hex")); }
    private void buildHitboxRows(List<SettingRow> rows) {
        rows.add(hitboxPreviewRow()); rows.add(accordionRow("hb_style", "STYLE & COLOR"));
        if (!foldedAccordions.contains("hb_style")) { rows.add(boolRow("Enable Custom Hitboxes", "Render customized 3D entity hitboxes", "hb_enabled", false)); rows.add(boolRow("Only When F3+B Active", "Show custom hitboxes only when vanilla F3+B is on", "hb_only_f3b", false)); rows.add(boolRow("Chroma RGB Hitboxes", "Rainbow animated hitbox outlines", "hb_chroma", false)); rows.add(colorRow("Hitbox Color", "opt:hb_color")); rows.add(sliderRow("Line Width", "Stroke thickness (1.0 - 4.0)", "hb_line_width", 1.0, 4.0, 0.5, false)); rows.add(sliderRow("Fill Opacity", "Translucent inner box fill (0% - 50%)", "hb_fill_alpha", 0.0, 0.50, 0.02, false)); }
        rows.add(accordionRow("hb_targets", "TARGETS & LINES"));
        if (!foldedAccordions.contains("hb_targets")) { rows.add(boolRow("Show Eye-Height Line", "Red eye-level bounding ring", "hb_eye_line", true)); rows.add(boolRow("Show Look Vector", "Blue facing sightline", "hb_look_vec", true)); rows.add(boolRow("Players", "Show on other players", "hb_players", true)); rows.add(boolRow("Mobs / Living", "Show on mobs & animals", "hb_mobs", true)); rows.add(boolRow("Projectiles", "Show on arrows, pearls & fireballs", "hb_projectiles", true)); rows.add(boolRow("Dropped Items", "Show on item drops", "hb_items", false)); rows.add(boolRow("Hide Self (3rd Person)", "Hide your own hitbox", "hb_hide_self", true)); }
    }
    private void buildBlockOutlineRows(List<SettingRow> rows) {
        rows.add(blockOutlinePreviewRow());
        rows.add(boolRow("Enable Block Outline", "Custom wireframe & translucent fill on targeted block", "bo_enabled", false));
        rows.add(boolRow("Hide Vanilla Wireframe", "Disable default black outline when enabled", "bo_hide_vanilla", true));
        rows.add(boolRow("Exact VoxelShape Fit", "Outline stairs, slabs, fences & chests accurately instead of a full cube", "bo_exact_shape", true));
        rows.add(boolRow("Breathing Pulse Effect", "Subtle animated opacity & glow pulse on targeted block", "bo_pulse", false));
        rows.add(boolRow("Render Through Blocks", "Keep outline visible even slightly clipped by nearby blocks", "bo_always_on_top", false));
        rows.add(boolRow("Chroma RGB Outline", "Animated rainbow block outline", "bo_chroma", false));
        rows.add(colorRow("Outline Color", "opt:bo_color"));
        rows.add(sliderRow("Fill Opacity", "Inner face tint alpha (0% - 50%)", "bo_fill_alpha", 0.0, 0.50, 0.02, false));
        rows.add(sliderRow("Line Width", "Wireframe thickness (1.0 - 4.0)", "bo_line_width", 1.0, 4.0, 0.5, false));
    }
    private void applyAmbientPreset(String preset) {
        ClientConfig c = ClientConfig.get();
        c.setOption("amb_enabled", Boolean.TRUE);
        if ("ultra".equals(preset)) {
            c.setOption("amb_intensity", Double.valueOf(1.5)); c.setOption("amb_leaf_density", Double.valueOf(2.0)); c.setOption("amb_rain_density", Double.valueOf(2.0)); c.setOption("amb_firefly_density", Double.valueOf(1.8)); c.setOption("amb_bird_count", Integer.valueOf(22));
            String[] onKeys = {"amb_leaves","amb_twigs","amb_lily_drift","amb_dust_motes","amb_wind_ribbons","amb_rain_dir","amb_rain_splashes","amb_ground_mist","amb_god_rays","amb_birds","amb_mob_gaze","amb_fireflies","amb_fish_bubbles","amb_cave_bats","amb_boat_waves","amb_water_ripples","amb_waterfalls","amb_lava_bubbles","amb_shoreline_waves","amb_footprints","amb_step_puffs","amb_cold_breath","amb_eating_fx","amb_hand_physics","amb_nether_embers","amb_biome_spores","amb_sculk_waves","amb_dripstone","amb_cave_motes"};
            for (String k : onKeys) c.setOption(k, Boolean.TRUE);
        } else if ("perf".equals(preset)) {
            c.setOption("amb_intensity", Double.valueOf(0.65)); c.setOption("amb_leaf_density", Double.valueOf(0.6)); c.setOption("amb_rain_density", Double.valueOf(0.6)); c.setOption("amb_bird_count", Integer.valueOf(6));
            String[] offKeys = {"amb_wind_ribbons","amb_ground_mist","amb_god_rays","amb_waterfalls","amb_shoreline_waves","amb_footprints","amb_cold_breath"};
            for (String k : offKeys) c.setOption(k, Boolean.FALSE);
        } else if ("minimal".equals(preset)) {
            c.setOption("amb_intensity", Double.valueOf(0.45));
            String[] allOff = {"amb_twigs","amb_lily_drift","amb_wind_ribbons","amb_rain_dir","amb_rain_splashes","amb_ground_mist","amb_god_rays","amb_birds","amb_mob_gaze","amb_fish_bubbles","amb_cave_bats","amb_waterfalls","amb_lava_bubbles","amb_shoreline_waves","amb_footprints","amb_step_puffs","amb_cold_breath","amb_eating_fx","amb_sculk_waves","amb_dripstone","amb_cave_motes"};
            for (String k : allOff) c.setOption(k, Boolean.FALSE);
            c.setOption("amb_leaves", Boolean.TRUE); c.setOption("amb_fireflies", Boolean.TRUE); c.setOption("amb_dust_motes", Boolean.TRUE);
        } else {
            c.setOption("amb_intensity", Double.valueOf(1.0)); c.setOption("amb_leaf_density", Double.valueOf(1.2)); c.setOption("amb_rain_density", Double.valueOf(1.0)); c.setOption("amb_firefly_density", Double.valueOf(1.0)); c.setOption("amb_bird_count", Integer.valueOf(14));
            String[] defOn = {"amb_leaves","amb_twigs","amb_lily_drift","amb_dust_motes","amb_wind_ribbons","amb_rain_dir","amb_rain_splashes","amb_ground_mist","amb_god_rays","amb_birds","amb_mob_gaze","amb_fireflies","amb_fish_bubbles","amb_cave_bats","amb_boat_waves","amb_water_ripples","amb_waterfalls","amb_lava_bubbles","amb_shoreline_waves","amb_footprints","amb_step_puffs","amb_cold_breath","amb_eating_fx","amb_hand_physics","amb_nether_embers","amb_biome_spores","amb_sculk_waves","amb_dripstone","amb_cave_motes"};
            for (String k : defOn) c.setOption(k, Boolean.TRUE);
        }
    }

    private SettingRow ambientTabsRow() {
        return new SettingRow() {
            @Override public int height() { return 24; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                String[][] tabs = {{"general","General"},{"clouds","Clouds"},{"nature","Nature"},{"weather","Weather"},{"wildlife","Wildlife"},{"water","Water"},{"player","Player"},{"dims","Dims"}};
                return drawAnimatedTabStrip(g, "amb_tabs", tabs, ambientSubTab, x, y + 1, w, mx, my, click, accent, menuRad);
            }
        };
    }

    private SettingRow ambientPresetsRow() {
        return new SettingRow() {
            @Override public int height() { return 36; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                if (!click) { g.drawGlassCard(x, y, w, 36, menuRad, ClientState.getThemeCardBg(), ClientState.getThemeBorder()); g.text("Quality Presets", x + 12, y + 14, ClientState.UI_TEXT, false); }
                String[][] pre = {{"ultra","Ultra"},{"balanced","Balanced"},{"perf","Perf"},{"minimal","Minimal"}};
                int bx = x + w - 216;
                for (int i = 0; i < pre.length; i++) {
                    if (drawBtn(g, "ambpre_" + pre[i][0], bx, y + 8, 50, 20, 4, pre[i][1], "balanced".equals(pre[i][0]) ? accent : 0xFF1E1E28, "balanced".equals(pre[i][0]) ? accentFg : ClientState.UI_TEXT, "balanced".equals(pre[i][0]), mx, my, click)) {
                        applyAmbientPreset(pre[i][0]); return true;
                    }
                    bx += 53;
                }
                return false;
            }
        };
    }

    private void buildNametagsRows(List<SettingRow> rows) {
        rows.add(accordionRow("nt_clean", "CLEAN NAMETAGS APPEARANCE"));
        if (!foldedAccordions.contains("nt_clean")) {
            rows.add(boolRow("Enable Clean Nametags", "Replace vanilla tags with customizable glass nametag pills", "vis_nametags", false));
            rows.add(boolRow("Show Own Nametag (F5)", "Render your nametag above your head in third-person", "vis_nametags_self", false));
            rows.add(sliderRow("Nametag Scale", "Overall size of clean nametags (0.65x - 1.60x)", "vis_nametags_scale", 0.65, 1.60, 0.05, false));
            rows.add(sliderRow("Background Opacity", "Glass pill background alpha (0% - 100%)", "vis_nametags_bg_opacity", 0.0, 1.0, 0.05, false));
            rows.add(sliderRow("Corner Rounding", "Pill roundness in pixels (0 - 12px)", "vis_nametags_rounding", 0, 12, 1, true));
            rows.add(boolRow("Glass Border Outline", "Draw crisp outline around nametags", "vis_nametags_border", true));
            rows.add(boolRow("Accent Color Border", "Use your client accent color for nametag borders", "vis_nametags_accent_border", false));
            rows.add(boolRow("Show Player Face Icon", "Show 10x10 player head next to name", "vis_nametags_head", true));
            rows.add(boolRow("Show Health Readout", "Display HP hearts & absorption on nametags", "vis_nametags_hp", true));
            rows.add(boolRow("Show Mini Health Bar", "Embed colored HP progress bar along bottom edge", "vis_nametags_hp_bar", true));
            rows.add(boolRow("Show Ping Badge", "Display live ms latency badge (works in tab & world)", "vis_nametags_ping", true));
            rows.add(boolRow("Show Distance (m)", "Show distance in meters next to player name", "vis_nametags_dist", false));
            rows.add(boolRow("Sneak Amber Tint", "Highlight sneaking players in amber", "vis_nametags_sneak_dim", true));
            rows.add(boolRow("Text Drop Shadow", "Draw crisp shadow behind nametag text", "vis_nametags_shadow", true));
        }
        rows.add(accordionRow("nt_self", "YOUR PLAYER NAMETAG & FAKE NICK"));
        if (!foldedAccordions.contains("nt_self")) {
            rows.add(boolRow("Enable Fake / Custom Nametag", "Override your own name in World, Chat, Tab & ESC screen", "nt_self_custom", false));
            rows.add(modTextInputRow("Fake Player Name", "Custom nick replacing your username everywhere", "opt:nt_self_fake_name", "Type fake username..."));
            rows.add(modTextInputRow("Custom Prefix / Tag", "Optional tag before your name (e.g. [VIP])", "opt:nt_self_prefix", "None..."));
            rows.add(colorRow("Own Nametag Color", "opt:nt_self_color"));
            rows.add(boolRow("Hide Own Nametag", "Completely hide your own overhead nametag", "nt_self_hide", false));
        }
        rows.add(accordionRow("nt_priv", "OTHER PLAYERS & SKIN PRIVACY"));
        if (!foldedAccordions.contains("nt_priv")) {
            rows.add(boolRow("Hide Other Players' Nametags", "Hide all other players' overhead nametags", "nt_hide_others", false));
            rows.add(boolRow("Anonymize Other Players", "Replace other players' names with fake tags in World, Chat & Tab", "nt_nick_others", false));
            rows.add(modTextInputRow("Fake Others Prefix", "Base name used for anonymized players (e.g. Player #1)", "opt:nt_others_fake_prefix", "Player"));
            rows.add(boolRow("Hide Own Skin (Steve)", "Replace your skin with Steve in World, HUD, Tab & ESC", "nt_hide_self_skin", false));
            rows.add(boolRow("Hide Others' Skins (Steve)", "Replace all other players' skins with Steve", "nt_hide_others_skin", false));
        }
    }

    private void buildInvScaleRows(List<SettingRow> rows) {
        rows.add(boolRow("Enable Inventory Scaling", "Scale Inventory, Chest, Crafting & Container GUIs", "ui_inv_scale_enabled", true));
        rows.add(sliderRow("Inventory & Container Scale", "Resize container GUIs (0.60x - 1.40x)", "ui_inventory_scale", 0.60, 1.40, 0.05, false));
        rows.add(boolRow("Ctrl + Scroll Live Resize", "Hold LCTRL + Scroll while in an inventory to resize", "ui_inv_ctrl_scroll", true));
        rows.add(actionRow("Preset: Compact (0.75x)", "Set inventory scale to 0.75x", "inv_pre_075"));
        rows.add(actionRow("Preset: Sleek (0.85x)", "Set inventory scale to 0.85x", "inv_pre_085"));
        rows.add(actionRow("Preset: Default (1.00x)", "Reset inventory scale to 1.00x", "inv_pre_100"));
        rows.add(actionRow("Preset: Large (1.15x)", "Set inventory scale to 1.15x", "inv_pre_115"));
    }

    private SettingRow wheelLivePreviewRow() {
        return new SettingRow() {
            @Override public int height() { return 148; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                if (click) return false;
                g.drawGlassCard(x, y, w, 148, menuRad, 0xFF14141B, ClientState.UI_BORDER);
                g.text("LIVE WHEEL PREVIEW (" + SharedQuickWheel.getSliceCount() + " SLICES)", x + 12, y + 7, ClientState.UI_TEXT_MUTED, false);
                int px = x + 12, py = y + 20, pw = w - 24, ph = 120;
                g.enableScissor(px, py, px + pw, py + ph);
                try {
                    g.drawRoundedRect(px, py, pw, ph, 6, 0xFF0A0C12);
                    wheelPreviewInst.renderPreview(g, px + pw / 2, py + ph / 2, mx, my, 0.42F);
                    g.drawBorder(px, py, pw, ph, ClientState.UI_BORDER);
                } finally {
                    g.disableScissor();
                }
                return false;
            }
        };
    }

    private void buildQuickWheelRows(List<SettingRow> rows) {
        rows.add(wheelLivePreviewRow());
        rows.add(accordionRow("qw_main", "MENU WHEEL LAYOUT & KEYBIND"));
        if (!foldedAccordions.contains("qw_main")) {
            rows.add(boolRow("Enable Menu Wheel", "Enable the radial quick-action wheel in-game", "wheel_enabled", true));
            rows.add(keybindRow("Menu Wheel Keybind", "Click and press ANY key to open the Menu Wheel", "ctl_wheel_key", "V"));
            rows.add(boolRow("Tap-to-Toggle Mode", "OFF = Hold key & release on slice | ON = Tap key & click slice", "wheel_toggle_mode", false));
            rows.add(cycleRow("Slice Count", "Choose 4, 6, 8, 10, or 12 radial slots", "wheel_slice_count", WHEEL_SLICE_COUNTS));
            rows.add(cycleRow("Wheel Visual Style", "Glass Pills, Radial Ring, Compact Icons, or Neon Hex", "wheel_style", WHEEL_STYLES));
            rows.add(sliderRow("Wheel Scale", "Overall size of the radial wheel (0.70x - 1.40x)", "wheel_scale", 0.70, 1.40, 0.05, false));
            rows.add(sliderRow("Ring Radius", "Distance of slices from center (70px - 150px)", "wheel_radius", 70, 150, 4, true));
            rows.add(sliderRow("Center Deadzone", "Minimum cursor distance before selecting a slice (10 - 45px)", "wheel_deadzone", 10, 45, 2, true));
            rows.add(sliderRow("Open Animation Speed", "Pop-open animation speed (0.5x - 2.5x)", "wheel_anim_speed", 0.50, 2.50, 0.10, false));
            rows.add(sliderRow("Backdrop Dim", "Background darkness while wheel is open (0% - 85%)", "wheel_dim", 0.0, 0.85, 0.05, false));
        }
        rows.add(accordionRow("qw_style", "COLORS, ROUNDING & INDICATORS"));
        if (!foldedAccordions.contains("qw_style")) {
            rows.add(boolRow("Use Global Accent Color", "Match your client theme accent automatically", "wheel_use_accent", true));
            if (!ClientConfig.get().getBool("wheel_use_accent", true)) rows.add(colorRow("Custom Wheel Color", "opt:wheel_color"));
            rows.add(boolRow("Chroma RGB Wheel", "Animate rainbow hues around wheel slices", "wheel_chroma", false));
            rows.add(sliderRow("Slice Background Opacity", "Opacity of radial ring & cards (20% - 100%)", "wheel_bg_opacity", 0.20, 1.00, 0.05, false));
            rows.add(sliderRow("Slice Corner Rounding", "Card corner radius (0 - 16px)", "wheel_rounding", 0, 16, 1, true));
            rows.add(boolRow("Show Status Dots", "Show green/gray ON/OFF dot on toggle slices", "wheel_show_toggles", true));
            rows.add(boolRow("Show Key Numbers (1-12)", "Show hotkey numbers on slices", "wheel_show_numbers", true));
            rows.add(boolRow("Show Slice Icons", "Show vector icons inside slices", "wheel_show_icons", true));
        }
        int cnt = SharedQuickWheel.getSliceCount();
        rows.add(accordionRow("qw_slots", "CUSTOMIZE " + cnt + " WHEEL SLICES"));
        if (!foldedAccordions.contains("qw_slots")) {
            for (int i = 0; i < cnt; i++) {
                String kTag = i < 9 ? String.valueOf(i + 1) : (i == 9 ? "0" : (i == 10 ? "-" : "="));
                rows.add(cycleRow("Slice #" + (i + 1) + " [Key " + kTag + "]", "Action bound to Wheel Slice #" + (i + 1), "wheel_slot_" + i, WHEEL_ACTIONS));
            }
        }
        rows.add(accordionRow("qw_macros", "CUSTOM COMMAND / CHAT MACROS"));
        if (!foldedAccordions.contains("qw_macros")) {
            for (int m = 1; m <= 3; m++) {
                rows.add(modTextInputRow("Macro #" + m + " Label", "Wheel label when Macro #" + m + " is bound", "opt:wheel_macro" + m + "_label", "Macro " + m));
                rows.add(modTextInputRow("Macro #" + m + " Command", "Chat or /command executed on wheel click", "opt:wheel_macro" + m + "_cmd", "/home"));
            }
        }
    }

    private void buildShulkerRows(List<SettingRow> rows) {
        rows.add(boolRow("Enable Shulker Tooltips", "Show visual container item preview when hovering Shulker Boxes", "shulker_enabled", true));
        rows.add(cycleRow("Display Mode", "Smart (Compact, hold Shift for 9x3 Grid), Full 9x3 Grid, or Compact", "shulker_mode", SHULKER_MODES));
        rows.add(boolRow("Require Shift Key", "Only show visual Shulker preview while holding Shift", "shulker_require_shift", false));
        rows.add(boolRow("Tint by Shulker Dye Color", "Match tooltip border & glass tint to the Shulker Box color", "shulker_dye_color", true));
        rows.add(boolRow("Compact Identical Stacks", "Combine identical items into total counts in Smart/Compact mode", "shulker_compact_counts", true));
        rows.add(boolRow("Show Empty Shulker Card", "Display sleek 'Empty Container' card for empty boxes", "shulker_show_empty", true));
        rows.add(boolRow("Hide Vanilla Text List", "Suppress vanilla item list lines when visual preview is shown", "shulker_hide_vanilla_list", true));
        rows.add(boolRow("All Container Items", "Also preview Chests, Barrels & Bundles with stored NBT items", "shulker_all_containers", false));
    }

    private void buildDamageNumbersRows(List<SettingRow> rows) {
        rows.add(boolRow("Enable Floating Damage Numbers", "Show animated 3D world-space popups on hits & heals", "dmg_enabled", true));
        rows.add(cycleRow("Number Style", "Bold Pop, Clean Pill, or Arcade", "dmg_style", DMG_STYLES));
        rows.add(sliderRow("Popup Scale", "Resize floating damage numbers (0.60x - 2.00x)", "dmg_scale", 0.60, 2.00, 0.05, false));
        rows.add(sliderRow("Duration (Seconds)", "How long damage popups remain visible (0.6s - 2.5s)", "dmg_duration", 0.60, 2.50, 0.10, false));
        rows.add(sliderRow("Max Distance (Blocks)", "Only track entities within range (12 - 64 blocks)", "dmg_max_dist", 12, 64, 4, true));
        rows.add(boolRow("Gravity Physics Arc", "Pop numbers upward and arc down with gravity", "dmg_gravity", true));
        rows.add(boolRow("Show Healing Numbers (+HP)", "Display green +HP popups when entities regenerate or heal", "dmg_show_healing", true));
        rows.add(boolRow("Show Self Damage", "Show floating numbers when you take damage or heal", "dmg_show_self", false));
        rows.add(boolRow("Display in Hearts", "Show damage in Hearts (1.0\u2764 = 2 HP) instead of raw HP", "dmg_show_hearts", false));
        rows.add(boolRow("Crit '!' Badge", "Append '!' and highlight color on critical hits", "dmg_crit_badge", true));
        rows.add(colorRow("Normal Damage Color", "opt:dmg_color"));
        rows.add(colorRow("Critical Hit Color", "opt:dmg_crit_color"));
        rows.add(colorRow("Healing Color", "opt:dmg_heal_color"));
    }

    private void buildLyricsOnlyRows(List<SettingRow> rows) {
        rows.add(accordionRow("lyr_main", "SHOW LYRICS ANIMATION & STYLE"));
        if (!foldedAccordions.contains("lyr_main")) {
            rows.add(boolRow("Enable In-Game Lyrics", "Show synced song lyrics in-game (LRCLIB + local .lrc)", "lyrics_enabled", true));
            rows.add(cycleRow("Lyric Animation", "Karaoke Sweep, Vertical Glide, Typewriter, Pop, or Fade", "lyrics_anim", LYRIC_ANIMS));
            rows.add(cycleRow("Visible Lyric Lines", "1 Active Line, 3 Lines (Prev/Cur/Next), or 5 Lines", "lyrics_lines", LYRIC_LINES));
            rows.add(cycleRow("Text Alignment", "Center, Left, or Right aligned inside HUD box", "lyrics_align", LYRIC_ALIGNS));
            rows.add(boolRow("Auto-Fetch Online Lyrics", "Automatically look up synced lyrics via LRCLIB for Spotify/Local", "lyrics_online_fetch", true));
            rows.add(boolRow("Show Song Title Header", "Display Track - Artist above lyrics", "lyrics_show_title", true));
            rows.add(boolRow("Active Line Glow Pill", "Soft accent highlight behind the current sung line", "lyrics_glow", true));
            rows.add(boolRow("Dim Surrounding Lines", "Soften previous/upcoming lines for readability", "lyrics_dim_inactive", true));
            rows.add(boolRow("Chroma RGB Lyrics", "Animate active lyric text with RGB spectrum", "lyrics_chroma", false));
            rows.add(boolRow("Auto-Hide Without Lyrics", "Hide Lyrics HUD when no synced lyrics are available", "lyrics_auto_hide", true));
            rows.add(sliderRow("Sync Timing Offset (s)", "Nudge lyrics earlier or later (-3.0s to +3.0s)", "lyrics_time_offset", -3.0, 3.0, 0.1, false));
            rows.add(colorRow("Active Lyric Color", "opt:lyrics_active_color"));
            rows.add(colorRow("Inactive Lyric Color", "opt:lyrics_inactive_color"));
            rows.add(actionRow("Reload Synced Lyrics", "Clear cache & re-fetch lyrics for current song", "music_reload_lyrics"));
        }
    }

    private void buildMusicModRows(List<SettingRow> rows) {
        rows.add(new SettingRow() {
            @Override public int height() { return 50; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                boolean act = g.musicActive();
                boolean pl = g.musicPlaying();
                String ttl = act ? g.musicTitle() : "Nothing Playing";
                String sub = act ? ((g.musicArtist().isEmpty() ? g.musicSourceLabel() : (g.musicArtist() + " \u2022 " + g.musicSourceLabel())) + " | " + g.musicLyricsStatus())
                    : "Play Spotify/Browser or drop .wav/.mp3 into config/aetheria/music/";
                if (!click) {
                    g.drawGlassCard(x, y, w, 50, menuRad, ClientState.getThemeCardBg(), act ? accent : ClientState.getThemeBorder());
                    g.text(trimToWidth(g, ttl, w - 150), x + 12, y + 10, ClientState.UI_TEXT, false);
                    g.text(trimToWidth(g, sub, w - 150), x + 12, y + 25, ClientState.UI_TEXT_DIM, false);
                }
                if (drawBtn(g, "mus_prev", x + w - 134, y + 14, 34, 22, 4, "<<", 0xFF1E2232, ClientState.UI_TEXT, false, mx, my, click)) { g.musicPrevTrack(); return true; }
                if (drawBtn(g, "mus_pp", x + w - 96, y + 14, 52, 22, 4, pl ? "Pause" : "Play", accent, accentFg, true, mx, my, click)) { g.musicTogglePlayPause(); return true; }
                if (drawBtn(g, "mus_next", x + w - 40, y + 14, 32, 22, 4, ">>", 0xFF1E2232, ClientState.UI_TEXT, false, mx, my, click)) { g.musicNextTrack(); return true; }
                return false;
            }
        });
        rows.add(accordionRow("mus_cfg", "MUSIC PLAYER & SPECTRUM VISUALIZER"));
        if (!foldedAccordions.contains("mus_cfg")) {
            rows.add(boolRow("Enable Music Engine", "Enable Spotify/System Media sync & local audio player", "music_enabled", true));
            rows.add(boolRow("Show Player HUD", "Display Now Playing & Audio Visualizer HUD on screen", "hud_music_player", true));
            rows.add(cycleRow("Audio Source", "Auto (Local priority + Spotify/System), System Media Only, or Local Only", "music_source", MUSIC_SOURCES));
            rows.add(sliderRow("Local Player Volume", "Volume for local .wav/.mp3 tracks (0% - 100%)", "music_volume", 0.0, 1.0, 0.05, false));
            rows.add(cycleRow("Visualizer Style", "Bars (Peak Caps), Mirror, Wave, Dots, or Off", "music_viz_style", MUSIC_VIZ_STYLES));
            rows.add(sliderRow("Spectrum Bar Count", "Number of frequency bands (8 - 32)", "music_viz_bars", 8, 32, 2, true));
            rows.add(boolRow("Chroma RGB Visualizer", "Rainbow gradient across spectrum bars", "music_viz_chroma", false));
            rows.add(boolRow("Show Progress & Time", "Display seek progress bar & mm:ss timestamps", "music_show_progress", true));
            rows.add(boolRow("Compact Player Mode", "Smaller slim player without timestamp bar", "music_compact", false));
            rows.add(boolRow("Auto-Hide When Idle", "Hide Music Player HUD when nothing is playing", "music_auto_hide", true));
            rows.add(actionRow("Open Local Music Folder", "Drop .wav / .mp3 + optional .lrc files into config/aetheria/music", "music_open_dir"));
        }
        buildLyricsOnlyRows(rows);
        String[] tracks = uiHostBridge != null ? uiHostBridge.musicListTracks() : new String[0];
        if (tracks.length > 0) {
            rows.add(accordionRow("mus_tracks", "LOCAL MUSIC LIBRARY (" + tracks.length + ")"));
            if (!foldedAccordions.contains("mus_tracks")) {
                for (int i = 0; i < tracks.length; i++) {
                    rows.add(actionRow(tracks[i], "Click to play local audio track", "music_track:" + tracks[i]));
                }
            }
        }
    }

    private void buildCloudsRows(List<SettingRow> rows) {
        rows.add(boolRow("Enable 3D Volumetric Clouds", "Render layered drifting 3D cloud decks across the sky", "amb_clouds_enabled", true));
        rows.add(boolRow("Hide Vanilla Flat Clouds", "Hide default Minecraft clouds while 3D clouds are active", "amb_cloud_hide_vanilla", true));
        rows.add(cycleRow("Cloud Color Theme", "Realistic (Day/Sunset/Night/Storm), Warm Gold, Cyber Aurora, or Cotton Candy", "amb_cloud_style", CLOUD_STYLES));
        rows.add(sliderRow("Cloud Layers", "Number of stacked cloud decks (1 - 5)", "amb_cloud_layers", 1, 5, 1, true));
        rows.add(sliderRow("Base Altitude (Y)", "Height of lowest cloud layer (Y 96 - 240)", "amb_cloud_base_y", 96, 240, 4, true));
        rows.add(sliderRow("Layer Spacing", "Vertical gap between cloud decks (10 - 48 blocks)", "amb_cloud_spacing", 10, 48, 2, true));
        rows.add(sliderRow("Cloud Size Scale", "Horizontal size of cloud banks (0.5x - 2.5x)", "amb_cloud_scale", 0.50, 2.50, 0.10, false));
        rows.add(sliderRow("Cloud Thickness", "Vertical thickness of cloud formations (1.5 - 10.0)", "amb_cloud_thickness", 1.5, 10.0, 0.5, false));
        rows.add(sliderRow("Cloud Opacity", "Cloud density & visibility (20% - 100%)", "amb_cloud_opacity", 0.20, 1.00, 0.05, false));
        rows.add(sliderRow("Cloud Drift Speed", "Wind-driven movement multiplier (0.0x - 3.0x)", "amb_cloud_speed", 0.0, 3.0, 0.10, false));
    }

    private void buildAmbientFxRows(List<SettingRow> rows) {
        rows.add(ambientPreviewRow());
        rows.add(ambientTabsRow());
        if ("clouds".equals(ambientSubTab)) {
            buildCloudsRows(rows);
        } else if ("nature".equals(ambientSubTab)) {
            rows.add(boolRow("Fluttering Tree Leaves", "Biome-tinted falling leaves from real trees", "amb_leaves", true));
            rows.add(sliderRow("Leaf Spawn Density", "Rate of falling leaves (0.25x - 4.0x)", "amb_leaf_density", 0.25, 4.0, 0.25, false));
            rows.add(sliderRow("Leaf Size Scale", "Visual size of falling leaves (0.5x - 2.0x)", "amb_leaf_size", 0.5, 2.0, 0.1, false));
            rows.add(sliderRow("Aerodynamic Flutter", "Sideways sway & tumbling spin intensity (0.25x - 2.5x)", "amb_leaf_flutter", 0.25, 2.5, 0.25, false));
            rows.add(sliderRow("Ground Settle Duration", "How long fallen leaves linger before fading (0.0x - 3.0x)", "amb_leaf_ground_time", 0.0, 3.0, 0.25, false));
            rows.add(boolRow("Falling Twigs & Acorns", "Occasional tumbling bark & twigs under canopies", "amb_twigs", true));
            rows.add(boolRow("Campfire & Torch Sparks", "Warm rising embers & smoke wisps from torches, campfires & lanterns", "amb_campfire_sparks", true));
            rows.add(boolRow("Sunlit Dust & Pollen Motes", "Delicate drifting air motes catching the breeze", "amb_dust_motes", true));
            rows.add(boolRow("Water Lily Ripples", "Subtle organic ripples around lily pads in swamps", "amb_lily_drift", true));
        } else if ("weather".equals(ambientSubTab)) {
            rows.add(boolRow("Directional Slanted Rain", "Wind-angled 3D rain streaks respecting roofs", "amb_rain_dir", true));
            rows.add(sliderRow("Rain Streak Density", "Amount of extra slanted rain streaks (0.25x - 3.0x)", "amb_rain_density", 0.25, 3.0, 0.25, false));
            rows.add(sliderRow("Rain Wind Slant Angle", "How steeply wind tilts rain streaks (0.0x - 2.5x)", "amb_rain_slant", 0.0, 2.5, 0.25, false));
            rows.add(boolRow("Rain Splashes & Ripple Rings", "Arcing droplets + expanding puddle rings", "amb_rain_splashes", true));
            rows.add(sliderRow("Splash & Ripple Density", "Frequency of rain splashes & rings (0.25x - 3.0x)", "amb_splash_density", 0.25, 3.0, 0.25, false));
            rows.add(boolRow("Visible Wind Ribbons", "Translucent curved breeze streaks across terrain", "amb_wind_ribbons", true));
            rows.add(sliderRow("Wind Ribbon Frequency", "How often wind gusts appear (0.25x - 2.5x)", "amb_wind_ribbon_density", 0.25, 2.5, 0.25, false));
            rows.add(boolRow("Morning Valley Mist", "Low-lying ground mist settling at dawn", "amb_ground_mist", true));
            rows.add(boolRow("Crepuscular Sunbeams", "Warm angled sunbeams during sunrise & sunset", "amb_god_rays", true));
            rows.add(boolRow("Storm Sheet-Lightning & Mist", "Atmospheric storm haze & sky light pulses during thunderstorms", "amb_storm_fx", true));
            rows.add(boolRow("Wind-Blown Snow Drifts", "Swirling snow flurries & ice crystals in snowy biomes", "amb_snow_drifts", true));
        } else if ("wildlife".equals(ambientSubTab)) {
            rows.add(boolRow("Soaring Sky Birds", "Animated flocks of birds gliding & banking overhead", "amb_birds", true));
            rows.add(sliderRow("Bird Flock Count", "Max ambient birds circling in the sky (2 - 28)", "amb_bird_count", 2, 28, 2, true));
            rows.add(boolRow("Nighttime Fireflies", "Glowing wandering fireflies over grass & water at dusk/night", "amb_fireflies", true));
            rows.add(boolRow("Daytime Flapping Butterflies", "Colorful 3D butterflies fluttering near flowers in daytime", "amb_butterflies", true));
            rows.add(boolRow("Twilight Glowing Wisps", "Ethereal bioluminescent wisps drifting over swamps & meadows at dusk", "amb_twilight_wisps", true));
            rows.add(sliderRow("Firefly Density", "Amount of fireflies at night (0.25x - 3.0x)", "amb_firefly_density", 0.25, 3.0, 0.25, false));
            rows.add(sliderRow("Firefly Glow & Size", "Firefly brightness & pulse scale (0.5x - 2.0x)", "amb_firefly_glow", 0.5, 2.0, 0.1, false));
            rows.add(boolRow("Curious Mob Head-Tracking", "Animals smoothly turn to watch you walk nearby", "amb_mob_gaze", true));
            rows.add(boolRow("Schooling Fish Bubbles", "Rising micro-bubbles behind aquatic mobs", "amb_fish_bubbles", true));
            rows.add(boolRow("Cave Bat Echo Shimmer", "Subtle acoustic echo rings around bats underground", "amb_cave_bats", true));
        } else if ("water".equals(ambientSubTab)) {
            rows.add(boolRow("Boat Wake Waves & Spray", "V-shaped Kelvin wake waves & bow spray behind boats", "amb_boat_waves", true));
            rows.add(sliderRow("Wake Width & Trail", "Size and spread of boat wake waves (0.5x - 2.5x)", "amb_boat_wake_size", 0.5, 2.5, 0.25, false));
            rows.add(boolRow("Player Wading Ripples", "Expanding water rings when walking/swimming in water", "amb_water_ripples", true));
            rows.add(boolRow("Waterfall Mist & Spray", "Churning mist clouds & splash spray under waterfalls", "amb_waterfalls", true));
            rows.add(boolRow("Shoreline Lapping Waves", "Gentle rhythmic ripples along water edges", "amb_shoreline_waves", true));
            rows.add(boolRow("Volcanic Lava Bubbles", "Popping molten droplets above lava pools", "amb_lava_bubbles", true));
        } else if ("player".equals(ambientSubTab)) {
            rows.add(boolRow("Stepped Bootprint Trails", "Subtle bootprints on sand, snow, mud & dirt", "amb_footprints", true));
            rows.add(boolRow("Sprint & Landing Dust Puffs", "Kick-up dust wisps when sprinting or landing", "amb_step_puffs", true));
            rows.add(boolRow("Cold Biome Breath Vapor", "White breath condensation in freezing biomes", "amb_cold_breath", true));
            rows.add(boolRow("Dynamic Eating Crumbs", "Falling food crumbs while eating", "amb_eating_fx", true));
            rows.add(boolRow("Natural Hand Breathing Sway", "Subtle idle breathing motion on held items", "amb_hand_physics", true));
        } else if ("dims".equals(ambientSubTab)) {
            rows.add(boolRow("Nether Floating Embers", "Rising glowing embers & ash drift in The Nether", "amb_nether_embers", true));
            rows.add(boolRow("Biome Spores & End Stardust", "Cherry petals & End void motes", "amb_biome_spores", true));
            rows.add(boolRow("Sculk Acoustic Waves", "Expanding cyan rings near sculk sensors & shriekers", "amb_sculk_waves", true));
            rows.add(boolRow("Dripstone Liquid Droplets", "Falling droplets from cave stalactites", "amb_dripstone", true));
            rows.add(boolRow("Deep Dark Cave Motes", "Bioluminescent particles drifting below Y=0", "amb_cave_motes", true));
        } else {
            rows.add(boolRow("Enable Ambient Effects", "Master toggle for all client-side world ambiance", "amb_enabled", true));
            rows.add(ambientPresetsRow());
            rows.add(sliderRow("Global Effect Intensity", "Master density & particle multiplier (0.25x - 2.0x)", "amb_intensity", 0.25, 2.0, 0.05, false));
            rows.add(sliderRow("Wind Gust Strength", "Global wind speed driving leaves, rain slant & ribbons", "amb_wind_strength", 0.0, 3.0, 0.1, false));
        }
    }
    private void buildWorldEnvRows(List<SettingRow> rows) {
        rows.add(cycleRow("Client Sky Time", "Override sky time locally (Day, Noon, Sunset, Night, Midnight)", "vis_time_mode", TIME_MODES));
        rows.add(cycleRow("Client Weather", "Override rain/thunder locally", "vis_weather_mode", WEATHER_MODES));
        rows.add(boolRow("No World Fog", "Remove atmospheric & render distance fog", "vis_no_fog", false));
        rows.add(boolRow("Clear Lava & Water Fog", "See clearly underwater and in lava", "vis_clear_lava_water", false));
        rows.add(boolRow("No Pumpkin Overlay", "Hide carved pumpkin head blur", "vis_no_pumpkin", false));
        rows.add(boolRow("No Spyglass Overlay", "Hide dark spyglass frame", "vis_no_spyglass", false));
        rows.add(boolRow("No Portal Overlay", "Hide purple Nether portal swirl", "vis_no_portal_overlay", false));
        rows.add(boolRow("No Vignette", "Remove dark screen edge vignette", "vis_no_vignette", false));
        rows.add(boolRow("Mob Spawn Light Overlay", "Show red/yellow X on blocks where mobs can spawn", "vis_light_overlay", false));
        rows.add(boolRow("3D Chunk Borders", "Clean chunk perimeter lines without F3 debug", "vis_chunk_borders", false));
        rows.add(boolRow("TNT & Creeper Fuse Timer", "Floating countdown badge above primed TNT & creepers", "vis_tnt_timer", false));
        rows.add(boolRow("Custom Clean Nametags", "Sleek glass nametag pills (more options in Nametags & Privacy)", "vis_nametags", false));
    }
    private void buildParticlesRows(List<SettingRow> rows) {
        rows.add(sliderRow("Crit Particle Multiplier", "Multiply melee hit crit particles (1x - 5x)", "part_crit_mult", 1, 5, 1, true));
        rows.add(boolRow("Hide Rain Particles", "Remove rain splash particles for clean FPS", "part_hide_rain", false));
        rows.add(boolRow("Hide Portal Particles", "Remove portal particle clutter", "part_hide_portal", false));
        rows.add(boolRow("Hide Block Dust", "Remove block-breaking & falling dust particles", "part_hide_dust", false));
        rows.add(boolRow("Hide Firework Particles", "Remove firework rocket trail & burst particles", "part_hide_firework", false));
        rows.add(boolRow("Remove Blast & Explosion Particles", "Remove explosion, blast, flash, gust & sonic boom particles", "part_hide_explosion", false));
        rows.add(boolRow("Remove Fire Particles", "Remove flame, fire, soul flame & lava ember particles", "part_hide_fire", false));
    }
    private SettingRow chatTabsRow() {
        return new SettingRow() {
            @Override public int height() { return 24; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                String[][] tabs = {{"general","General"},{"buttons","3 Keybind Buttons"},{"layout","Move Chat"},{"emojis","Emojis & GG"}};
                return drawAnimatedTabStrip(g, "chat_tabs", tabs, chatSubTab, x, y + 1, w, mx, my, click, accent, menuRad);
            }
        };
    }

    private void buildChatModRows(List<SettingRow> rows) {
        rows.add(chatTabsRow());
        if ("buttons".equals(chatSubTab)) {
            rows.add(boolRow("Show Buttons Above Chatbox", "Display your 3 custom buttons on top of the chat bar", "chat_buttons_enabled", true));
            for (int i = 1; i <= 3; i++) {
                rows.add(accordionRow("cbtn_" + i, "CHAT BUTTON #" + i));
                if (!foldedAccordions.contains("cbtn_" + i)) {
                    rows.add(boolRow("Enable Button #" + i, "Show Button #" + i + " above chatbox", "chat_btn" + i + "_en", true));
                    rows.add(modTextInputRow("Button #" + i + " Label", "Short label shown on chat button", "opt:chat_btn" + i + "_label", "Btn" + i));
                    rows.add(modTextInputRow("Command / Message", "Runs immediately (end with space to paste into input)", "opt:chat_btn" + i + "_cmd", "/home"));
                    rows.add(keybindRow("Button #" + i + " Hotkey", "Optional in-game keybind to trigger Button #" + i, "chat_btn" + i + "_key", "NONE"));
                }
            }
        } else if ("layout".equals(chatSubTab)) {
            rows.add(boolRow("Enable Movable Chatbox", "Move & scale chat via sliders, HUD Editor, or Chat 'Move' button", "hud_chat_box", true));
            rows.add(sliderRow("Chat X Position", "Horizontal chat anchor (0%-85%)", "mod_x:chat_box", 0.0, 0.85, 0.005, false));
            rows.add(sliderRow("Chat Y Position", "Vertical chat anchor (15%-95%)", "mod_y:chat_box", 0.15, 0.95, 0.005, false));
            rows.add(sliderRow("Chat Scale", "Scale chat text size (0.40x-2.00x)", "mod_scale:chat_box", 0.40, 2.00, 0.05, false));
            rows.add(actionRow("Reset Chat Position", "Snap chatbox back to default bottom-left", "chat_pos_reset"));
        } else if ("emojis".equals(chatSubTab)) {
            rows.add(boolRow("Emoji Picker & Shortcodes", "Show Emoji button above chatbox & expand :heart:, :fire:, :star:, etc.", "chat_emojis", true));
            rows.add(boolRow("Auto-GG on Match End", "Automatically send GG when a minigame ends", "chat_autogg", false));
            rows.add(modTextInputRow("Auto-GG Message", "Text sent automatically by Auto-GG", "opt:chat_autogg_msg", "gg"));
        } else {
            rows.add(boolRow("Chat Coordinate Picker", "Show '+ WP from Chat' button to assign X/Y/Z from chat numbers", "chat_coord_picker", true));
            rows.add(boolRow("Compact Duplicate Chat", "Collapse repeated chat lines into [x2], [x3]", "chat_compact", true));
            rows.add(boolRow("Chat Timestamps", "Prepend [HH:mm] to incoming messages", "chat_timestamps", false));
            rows.add(boolRow("Highlight Mentions", "Highlight messages containing your username", "chat_mention_highlight", true));
            rows.add(boolRow("Mention Ping Sound", "Play subtle audio chime when mentioned", "chat_mention_sound", true));
        }
    }
    private void buildBlockBreakRows(List<SettingRow> rows) { rows.add(blockBreakPreviewRow()); rows.add(boolRow("Enable Block Break FX", "Render custom 3D animation while mining", "bb_enabled", false)); rows.add(cycleRow("Animation Style (5x)", "Shrink, Expand, Rise, Slide Down, or Pulse", "bb_style", BB_STYLES)); rows.add(boolRow("Progress Color Gradient", "Shift Green -> Yellow -> Red as block breaks", "bb_progress_color", true)); rows.add(colorRow("Static Accent Color", "opt:bb_color")); rows.add(sliderRow("Fill Opacity", "Inner block highlight alpha (0% - 60%)", "bb_fill_alpha", 0.0, 0.60, 0.05, false)); rows.add(sliderRow("Outline Width", "Wireframe thickness (1.0 - 4.0)", "bb_line_width", 1.0, 4.0, 0.5, false)); rows.add(boolRow("Hide Vanilla Cracks", "Disable default crack texture when enabled", "bb_hide_vanilla", false)); }

    private interface SettingRow { int height(); boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad); }
    private boolean drawSectionHeaderBtn(UiBridge.UiDraw g, String id, int x, int y, int w, int h, String label, boolean expanded, float expandT, int mx, int my, boolean click) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        if (!click) {
            if (expandT <= 0.15F) {
                g.fill(x + Math.max(2, (w - 14) / 2), y + h / 2, x + Math.max(2, (w - 14) / 2) + 14, y + h / 2 + 1, ClientState.withAlpha(ClientState.UI_BORDER_HOV, 140));
                return false;
            }
            float a = SharedAnimationEngine.clamp01((expandT - 0.15F) / 0.60F);
            if (hov) g.drawRoundedRect(x, y, w, h, 4, 0x16FFFFFF);
            int col = ClientState.scaleAlpha(hov ? ClientState.UI_TEXT : ClientState.UI_TEXT_DIM, a);
            SharedAnimationEngine.drawChevron(g, x + 6, y + h * 0.5F, 2.5F, expanded ? 0 : 1, col);
            g.text(label, x + 14, y + (h - 7) / 2, col, false);
        }
        if (hov && click) { clearAllTextFocus(); g.playClickSound(); return true; }
        return false;
    }

    private SettingRow accordionRow(final String key, final String title) {
        return new SettingRow() {
            @Override public int height() { return 22; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                boolean folded = foldedAccordions.contains(key), hov = mx >= x && mx <= x + w && my >= y && my <= y + 22;
                if (!click) {
                    g.drawRoundedRect(x, y, w, 22, 4, hov ? 0xFF1A1B24 : 0xFF121218);
                    SharedAnimationEngine.drawChevron(g, x + 12, y + 11.0F, 3.0F, folded ? 1 : 0, accent);
                    g.text(title, x + 21, y + 7, accent, false);
                }
                else if (hov) { g.playClickSound(); if (folded) { foldedAccordions.remove(key); foldDown.trigger(); } else foldedAccordions.add(key); return true; }
                return false;
            }
        };
    }
    private SettingRow killEffectPreviewRow() {
        return new SettingRow() {
            @Override public int height() { return 104; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                int px = x + 12, py = y + 22, pw = w - 24, ph = 74;
                if (drawBtn(g, "kfx_replay", x + w - 76, y + 4, 64, 15, 4, "Replay", accent, accentFg, true, mx, my, click)) {
                    killPrevTriggerMs = System.currentTimeMillis();
                    if (uiHostBridge != null) uiHostBridge.playKillFxPreview();
                    return true;
                }
                if (click) {
                    if (mx >= px && mx <= px + pw && my >= py && my <= py + ph) {
                        g.playClickSound();
                        killPrevTriggerMs = System.currentTimeMillis();
                        return true;
                    }
                    return false;
                }

                ClientConfig cfg = ClientConfig.get();
                String kfx = cfg.getString("pvp_kill_effect", "none").toLowerCase();
                float inten = (float) Math.max(0.5, Math.min(2.5, cfg.getDouble("pvp_kill_effect_intensity", 1.5)));
                boolean doFlash = cfg.getBool("pvp_kill_flash", true);
                long cycleMs = 1500L;
                long elapsed = (System.currentTimeMillis() - killPrevTriggerMs) % cycleMs;
                float t = elapsed / (float) cycleMs;

                g.drawGlassCard(x, y, w, 104, menuRad, 0xFF14141B, ClientState.UI_BORDER);
                g.text("LIVE PREVIEW: " + formatDropdownLabel(kfx).toUpperCase(), x + 12, y + 7, ClientState.UI_TEXT_MUTED, false);

                g.enableScissor(px, py, px + pw, py + ph);
                try {
                    g.drawRoundedRect(px, py, pw, ph, 6, 0xFF0A0C12);
                    g.fill(px, py + ph - 14, px + pw, py + ph, 0xFF121622);
                    int cx = px + pw / 2, gy = py + ph - 14;

                    // Target silhouette collapsing on t=0.1
                    float tgtAlpha = Math.max(0.0F, 1.0F - Math.min(1.0F, t * 5.0F));
                    if (tgtAlpha > 0.03F) {
                        int tc = ClientState.scaleAlpha(0xFFA1A1AA, tgtAlpha);
                        g.drawRoundedRect(cx - 5, gy - 26, 10, 10, 2, tc);
                        g.drawRoundedRect(cx - 6, gy - 15, 12, 14, 2, tc);
                    }

                    if (!"none".equals(kfx)) {
                        float et = Math.min(1.0F, t * 1.25F);
                        float fade = 1.0F - et;
                        int effCol = "lightning".equals(kfx) ? 0xFF38BDF8
                            : ("sculk".equals(kfx) ? 0xFF06B6D4
                            : ("blood".equals(kfx) ? 0xFFEF4444
                            : ("explosion".equals(kfx) ? 0xFFF97316
                            : ("void_implosion".equals(kfx) ? 0xFFA855F7
                            : ("inferno".equals(kfx) ? 0xFFFB923C
                            : ("frost_shatter".equals(kfx) ? 0xFF7DD3FC : 0xFFFACC15))))));

                        if ("lightning".equals(kfx)) {
                            int lx = cx, ly = py;
                            for (int s = 0; s < 6; s++) {
                                int nx = cx + ((s == 5) ? 0 : (((s * 37) % 15) - 7));
                                int ny = py + ((s + 1) * (gy - py)) / 6;
                                g.drawLine(lx, ly, nx, ny, Math.max(2, Math.round(3 * inten)), ClientState.scaleAlpha(0xFF38BDF8, fade * 0.55));
                                g.drawLine(lx, ly, nx, ny, 1, ClientState.scaleAlpha(0xFFFFFFFF, fade));
                                lx = nx; ly = ny;
                            }
                            g.drawCircle(cx, gy, Math.round((8 + et * 32) * Math.min(1.4F, inten)), 2, ClientState.scaleAlpha(0xFF38BDF8, fade));
                            for (int i = 0; i < 12; i++) {
                                double a = (i / 12.0) * Math.PI * 2.0;
                                int sx = cx + (int) Math.round(Math.cos(a) * et * 28 * inten);
                                int sy = gy - 8 + (int) Math.round(Math.sin(a) * et * 18 * inten - et * 10);
                                g.fill(sx, sy, sx + 2, sy + 2, ClientState.scaleAlpha(0xFFBAE6FD, fade));
                            }
                        } else if ("sculk".equals(kfx)) {
                            for (int r = 0; r < 3; r++) {
                                float rt = Math.max(0.0F, et - r * 0.14F);
                                if (rt > 0.0F) g.drawCircle(cx, gy - r * 4, Math.round((6 + rt * 34) * Math.min(1.4F, inten)), 2, ClientState.scaleAlpha(r == 1 ? 0xFFFFFFFF : 0xFF22D3EE, fade));
                            }
                            int pw0 = Math.max(2, Math.round(8 * fade * inten));
                            g.fill(cx - pw0 / 2, Math.max(py, gy - Math.round((16 + et * 42) * inten)), cx + pw0 / 2, gy, ClientState.scaleAlpha(0xFF06B6D4, fade * 0.65));
                        } else if ("blood".equals(kfx)) {
                            g.drawCircle(cx, gy, Math.round((6 + et * 28) * Math.min(1.4F, inten)), 2, ClientState.scaleAlpha(0xFFEF4444, fade));
                            for (int k = 0; k < 16; k++) {
                                double a = (k / 16.0) * Math.PI * 2.0;
                                double sp = (18 + (k % 3) * 10) * inten;
                                int sx = cx + (int) Math.round(Math.cos(a) * et * sp);
                                int sy = Math.min(gy, gy - 12 - (int) Math.round((24 * inten * et) - 34 * et * et));
                                g.drawRoundedRect(sx - 1, sy - 1, 3, 3, 1, ClientState.scaleAlpha(k % 2 == 0 ? 0xFFEF4444 : 0xFF991B1B, fade));
                            }
                        } else if ("explosion".equals(kfx)) {
                            g.drawGlowOrb(cx, gy - 12, (10 + et * 22) * Math.min(1.4F, inten), 0xFFF97316, fade * 0.85F);
                            g.drawCircle(cx, gy - 4, Math.round((6 + et * 36) * Math.min(1.4F, inten)), 2, ClientState.scaleAlpha(0xFFFEF08A, fade));
                            for (int k = 0; k < 18; k++) {
                                double a = (k / 18.0) * Math.PI * 2.0;
                                int sx = cx + (int) Math.round(Math.cos(a) * et * 34 * inten);
                                int sy = gy - 10 + (int) Math.round(Math.sin(a) * et * 24 * inten);
                                g.fill(sx - 1, sy - 1, sx + 2, sy + 2, ClientState.scaleAlpha(k % 2 == 0 ? 0xFFFB923C : 0xFFFACC15, fade));
                            }
                        } else if ("void_implosion".equals(kfx)) {
                            float vr = et < 0.45F ? (28.0F * (1.0F - et / 0.45F)) : ((et - 0.45F) * 58.0F);
                            g.drawCircle(cx, gy - 16, Math.max(3, Math.round(vr * Math.min(1.3F, inten))), 2, ClientState.scaleAlpha(0xFFA855F7, fade));
                            for (int k = 0; k < 12; k++) {
                                double ang = (k / 12.0) * Math.PI * 2.0 + et * 10.0;
                                int sx = cx + (int) Math.round(Math.cos(ang) * vr);
                                int sy = gy - 16 + (int) Math.round(Math.sin(ang) * vr * 0.55);
                                g.fill(sx - 1, sy - 1, sx + 2, sy + 2, ClientState.scaleAlpha(k % 2 == 0 ? 0xFFD946EF : 0xFF7C3AED, fade));
                            }
                        } else if ("inferno".equals(kfx)) {
                            g.drawCircle(cx, gy, Math.round((6 + et * 26) * Math.min(1.4F, inten)), 2, ClientState.scaleAlpha(0xFFEA580C, fade));
                            for (int h = 0; h < 10; h++) {
                                double ang = et * 12.0 + h * 0.7;
                                int sx = cx + (int) Math.round(Math.cos(ang) * (6 + h * 1.4) * Math.min(1.3F, inten));
                                int sy = gy - 4 - Math.round((h * 5 + et * 16) * Math.min(1.3F, inten));
                                g.drawRoundedRect(sx - 2, sy - 2, 4, 4, 1, ClientState.scaleAlpha(h % 2 == 0 ? 0xFFF97316 : 0xFFFACC15, fade));
                            }
                        } else if ("frost_shatter".equals(kfx)) {
                            g.drawCircle(cx, gy, Math.round((6 + et * 30) * Math.min(1.4F, inten)), 2, ClientState.scaleAlpha(0xFF7DD3FC, fade));
                            for (int k = 0; k < 8; k++) {
                                double a = (k / 8.0) * Math.PI * 2.0;
                                int tx = cx + (int) Math.round(Math.cos(a) * (10 + et * 22) * Math.min(1.3F, inten));
                                int ty = gy - Math.round((24 - et * 8) * Math.min(1.3F, inten));
                                g.drawLine(cx, gy, tx, ty, 2, ClientState.scaleAlpha(0xFFBAE6FD, fade));
                            }
                        } else {
                            g.drawCircle(cx, gy - 10, Math.round((6 + et * 34) * Math.min(1.4F, inten)), 2, ClientState.scaleAlpha(0xFFFACC15, fade));
                            for (int k = 0; k < 20; k++) {
                                double a = (k / 20.0) * Math.PI * 2.0;
                                int sx = cx + (int) Math.round(Math.cos(a) * et * 34 * inten);
                                int sy = gy - 12 + (int) Math.round(Math.sin(a) * et * 24 * inten - et * 8);
                                g.fill(sx - 1, sy - 1, sx + 1, sy + 1, ClientState.scaleAlpha(k % 2 == 0 ? 0xFFFACC15 : 0xFF38BDF8, fade));
                            }
                        }

                        if (doFlash && t < 0.25F) {
                            float fa = 1.0F - (t / 0.25F);
                            g.drawBorder(px, py, pw, ph, ClientState.scaleAlpha(effCol, fa * 0.85));
                            g.drawBorder(px + 1, py + 1, pw - 2, ph - 2, ClientState.scaleAlpha(effCol, fa * 0.45));
                        }
                    }
                    g.drawBorder(px, py, pw, ph, ClientState.UI_BORDER);
                } finally {
                    g.disableScissor();
                }
                return false;
            }
        };
    }

    private SettingRow totemPreviewRow() {
        return new SettingRow() {
            @Override public int height() { return 96; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                if (click) return false;
                ClientConfig cfg = ClientConfig.get();
                boolean sm = cfg.getBool("pvp_small_totem", false);
                double tScale = sm ? cfg.getDouble("pvp_small_totem_scale", 0.60) : 1.0;
                double tY = sm ? cfg.getDouble("pvp_small_totem_y", -0.12) : 0.0;
                boolean hidePart = cfg.getBool("pvp_totem_part_hide", false);
                double pScale = cfg.getDouble("pvp_totem_part_scale", 1.0);
                double pAmt = cfg.getDouble("pvp_totem_part_amount", 1.0);

                g.drawGlassCard(x, y, w, 96, menuRad, 0xFF14141B, ClientState.UI_BORDER);
                g.text("LIVE PREVIEW: IN-HAND TOTEM & POP PARTICLES", x + 12, y + 7, ClientState.UI_TEXT_MUTED, false);
                int px = x + 12, py = y + 20, pw = w - 24, ph = 68;
                g.enableScissor(px, py, px + pw, py + ph);
                try {
                    g.drawRoundedRect(px, py, pw, ph, 6, 0xFF0A0C12);
                    int hw = (pw - 8) / 2;
                    // Left: In-hand Totem scale & Y offset
                    int tsz = Math.max(10, (int) Math.round(28 * tScale));
                    int tx = px + hw / 2 - tsz / 2;
                    int ty = py + ph - tsz - 6 - (int) Math.round(tY * 38.0);
                    g.drawGlassCard(tx, ty, tsz, tsz, 3, 0xFFFACC15, 0xFFCA8A04);
                    g.fill(tx + tsz / 4, ty + tsz / 4, tx + (tsz * 3) / 4, ty + (tsz * 3) / 4, 0xFF10B981);
                    g.text("Hand: " + Math.round(tScale * 100) + "%", px + 8, py + 8, ClientState.UI_TEXT_DIM, false);

                    // Right: Pop particle burst
                    int pcx = px + hw + 8 + hw / 2, pcy = py + ph / 2;
                    g.fill(px + hw + 4, py + 8, px + hw + 5, py + ph - 8, 0x22FFFFFF);
                    if (hidePart) {
                        g.text("Particles Hidden", pcx - g.textWidth("Particles Hidden") / 2, pcy - 4, ClientState.UI_TEXT_DIM, false);
                    } else {
                        float t = (System.currentTimeMillis() % 1300L) / 1300.0F;
                        float fade = 1.0F - t;
                        int count = Math.max(2, Math.min(26, (int) Math.round(24 * pAmt)));
                        int pSz = Math.max(2, (int) Math.round(4 * pScale));
                        for (int i = 0; i < count; i++) {
                            double a = (i / (double) count) * Math.PI * 2.0 + i * 0.3;
                            int bx = pcx + (int) Math.round(Math.cos(a) * t * 34);
                            int by = pcy + (int) Math.round(Math.sin(a) * t * 22 + t * t * 10);
                            int col = (i % 2 == 0) ? 0xFF22C55E : 0xFFFACC15;
                            g.fill(bx, by, bx + pSz, by + pSz, ClientState.scaleAlpha(col, fade));
                        }
                    }
                    g.drawBorder(px, py, pw, ph, ClientState.UI_BORDER);
                } finally {
                    g.disableScissor();
                }
                return false;
            }
        };
    }

    private SettingRow hitColorPreviewRow() {
        return new SettingRow() {
            @Override public int height() { return 90; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                if (click) return false;
                ClientConfig cfg = ClientConfig.get();
                boolean en = cfg.getBool("pvp_hit_color", false);
                boolean ch = cfg.getBool("pvp_hit_color_chroma", false);
                float alpha = (float) Math.max(0.05, Math.min(1.0, cfg.getDouble("pvp_hit_color_alpha", 0.55)));
                int tint = ch ? ClientState.getChromaColor(2.0, 0.85, 45.0, 0.5, 0.5)
                    : ClientState.parseHexColor(cfg.getString("pvp_hit_color_hex", "#22d3ee"), 0xFF22D3EE);
                float t = (System.currentTimeMillis() % 1100L) / 1100.0F;
                boolean hitFlash = t < 0.45F;
                int activeCol = en ? tint : 0xFFEF4444;
                float flashStrength = hitFlash ? (1.0F - t / 0.45F) * alpha : 0.0F;

                g.drawGlassCard(x, y, w, 90, menuRad, 0xFF14141B, ClientState.UI_BORDER);
                g.text("LIVE PREVIEW: DAMAGE TINT" + (en ? (ch ? " (CHROMA)" : "") : " (VANILLA RED)"), x + 12, y + 7, ClientState.UI_TEXT_MUTED, false);
                int px = x + 12, py = y + 20, pw = w - 24, ph = 62;
                g.drawRoundedRect(px, py, pw, ph, 6, 0xFF0A0C12);
                int cx = px + pw / 2, cy = py + 12;
                int headCol = ClientState.lerpColor(0xFFD9A679, activeCol, flashStrength);
                int bodyCol = ClientState.lerpColor(0xFF00A8A8, activeCol, flashStrength);
                int legCol = ClientState.lerpColor(0xFF3A4499, activeCol, flashStrength);
                g.drawRoundedRect(cx - 7, cy, 14, 14, 2, headCol);
                g.drawRoundedRect(cx - 8, cy + 15, 16, 18, 2, bodyCol);
                g.drawRoundedRect(cx - 8, cy + 34, 7, 13, 1, legCol);
                g.drawRoundedRect(cx + 1, cy + 34, 7, 13, 1, legCol);
                g.drawBorder(px, py, pw, ph, ClientState.UI_BORDER);
                return false;
            }
        };
    }

    private SettingRow blockOutlinePreviewRow() {
        return new SettingRow() {
            @Override public int height() { return 94; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                if (click) return false;
                ClientConfig cfg = ClientConfig.get();
                boolean en = cfg.getBool("bo_enabled", false);
                boolean ch = cfg.getBool("bo_chroma", false);
                boolean pulse = cfg.getBool("bo_pulse", false);
                boolean exact = cfg.getBool("bo_exact_shape", true);
                int lw = Math.max(1, Math.min(4, (int) Math.round(cfg.getDouble("bo_line_width", 2.0))));
                double fa = cfg.getDouble("bo_fill_alpha", 0.12);
                int col = !en ? 0xFF000000 : (ch ? ClientState.getChromaColor(1.5, 0.85, 45.0, 0.5, 0.5) : ClientState.parseHexColor(cfg.getString("bo_color", "#22d3ee"), 0xFF22D3EE));
                if (en && pulse) {
                    float p = 0.55F + 0.45F * (float) Math.sin(System.currentTimeMillis() / 260.0);
                    col = ClientState.scaleAlpha(col, 0.55 + 0.45 * p);
                    fa *= (0.45 + 0.75 * p);
                }

                g.drawGlassCard(x, y, w, 94, menuRad, 0xFF14141B, ClientState.UI_BORDER);
                g.text("LIVE PREVIEW: " + (en ? (exact ? "EXACT VOXEL OUTLINE" : "FULL CUBE OUTLINE") : "VANILLA WIREFRAME"), x + 12, y + 7, ClientState.UI_TEXT_MUTED, false);
                int px = x + 12, py = y + 20, pw = w - 24, ph = 66;
                g.drawRoundedRect(px, py, pw, ph, 6, 0xFF0A0C12);
                int bx = px + pw / 2 - 22, by = py + 12, sz = 44, ox = 10, oy = -5;
                g.fill(bx, by, bx + sz, by + sz, 0xFF52525B);
                if (exact) g.fill(bx, by, bx + sz / 2, by + sz / 2, 0xFF0A0C12);
                int fillCol = en ? ClientState.scaleAlpha(col, fa) : 0;
                if ((fillCol >>> 24) > 2) g.fill(bx, by, bx + sz, by + sz, fillCol);
                if (exact) {
                    g.drawLine(bx, by + sz / 2, bx + sz / 2, by + sz / 2, lw, col);
                    g.drawLine(bx + sz / 2, by, bx + sz / 2, by + sz / 2, lw, col);
                    g.drawLine(bx + sz / 2, by, bx + sz, by, lw, col);
                    g.drawLine(bx + sz, by, bx + sz, by + sz, lw, col);
                    g.drawLine(bx, by + sz / 2, bx, by + sz, lw, col);
                    g.drawLine(bx, by + sz, bx + sz, by + sz, lw, col);
                } else {
                    g.drawRoundedOutline(bx, by, sz, sz, 0, lw, "solid", col, col);
                    g.drawBorder(bx + ox, by + oy, sz, sz, ClientState.scaleAlpha(col, 0.55));
                }
                g.drawBorder(px, py, pw, ph, ClientState.UI_BORDER);
                return false;
            }
        };
    }

    private SettingRow ambientPreviewRow() {
        return new SettingRow() {
            @Override public int height() { return 96; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                if (click) return false;
                ClientConfig cfg = ClientConfig.get();
                boolean en = cfg.getBool("amb_enabled", true);
                double inten = cfg.getDouble("amb_intensity", 1.0);
                double wind = cfg.getDouble("amb_wind_strength", 1.0);
                double t = System.currentTimeMillis() / 1000.0;

                g.drawGlassCard(x, y, w, 96, menuRad, 0xFF14141B, ClientState.UI_BORDER);
                g.text("LIVE AMBIENCE PREVIEW" + (en ? "" : " (DISABLED)"), x + 12, y + 7, ClientState.UI_TEXT_MUTED, false);
                int px = x + 12, py = y + 20, pw = w - 24, ph = 68;
                g.enableScissor(px, py, px + pw, py + ph);
                try {
                    g.fill(px, py, px + pw, py + ph - 14, 0xFF0E172A);
                    g.fill(px, py + ph - 14, px + pw, py + ph, 0xFF1B3324);
                    if (en) {
                        if (cfg.getBool("amb_clouds_enabled", true)) {
                            double spd = cfg.getDouble("amb_cloud_speed", 1.0);
                            int cCol = ClientState.scaleAlpha(0xFFE2E8F0, cfg.getDouble("amb_cloud_opacity", 0.78));
                            for (int c = 0; c < 4; c++) {
                                int cx = px + (int) (((c * 95 + t * 18 * spd) % (pw + 60)) - 40);
                                int cy = py + 7 + (c % 2) * 8;
                                g.drawRoundedRect(cx, cy, 46, 9, 3, cCol);
                            }
                        }
                        if (cfg.getBool("amb_birds", true)) {
                            for (int b = 0; b < 3; b++) {
                                int bx = px + (int) (((b * 110 + t * 26) % (pw + 20)) - 10);
                                int by = py + 18 + b * 6 + (int) Math.round(Math.sin(t * 4.0 + b) * 2.0);
                                g.drawLine(bx - 4, by - 2, bx, by, 1, 0xFFCBD5E1);
                                g.drawLine(bx, by, bx + 4, by - 2, 1, 0xFFCBD5E1);
                            }
                        }
                        if (cfg.getBool("amb_leaves", true)) {
                            int leaves = Math.min(18, Math.max(4, (int) Math.round(8 * cfg.getDouble("amb_leaf_density", 1.2) * inten)));
                            for (int i = 0; i < leaves; i++) {
                                double prog = ((t * 0.45 + i * 0.17) % 1.0);
                                int lx = px + (int) (((i * 47 + prog * 35 * wind + Math.sin(t * 3 + i) * 6) % pw + pw) % pw);
                                int ly = py + 12 + (int) (prog * (ph - 24));
                                g.fill(lx, ly, lx + 3, ly + 2, i % 3 == 0 ? 0xFF84CC16 : 0xFF4ADE80);
                            }
                        }
                        if (cfg.getBool("amb_fireflies", true)) {
                            int ff = Math.min(12, Math.max(3, (int) Math.round(6 * cfg.getDouble("amb_firefly_density", 1.0))));
                            for (int i = 0; i < ff; i++) {
                                int fx = px + 18 + ((i * 53 + (int) Math.round(Math.sin(t * 1.6 + i) * 14)) % Math.max(20, pw - 36));
                                int fy = py + ph - 22 - ((i * 19) % 24) + (int) Math.round(Math.cos(t * 2.2 + i) * 5);
                                g.drawGlowOrb(fx, fy, 3.0F, 0xFFFEF08A, (float) (0.4 + 0.5 * Math.sin(t * 4.5 + i)));
                            }
                        }
                    }
                    g.drawBorder(px, py, pw, ph, ClientState.UI_BORDER);
                } finally {
                    g.disableScissor();
                }
                return false;
            }
        };
    }

    private SettingRow viewBobbingPreviewRow() {
        return new SettingRow() {
            @Override public int height() { return 90; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                if (click) return false;
                ClientConfig cfg = ClientConfig.get();
                boolean en = cfg.getBool("vis_min_bobbing", false);
                double camPct = en ? cfg.getDouble("vis_bob_camera", 0.0) : 1.0;
                double handPct = en ? cfg.getDouble("vis_bob_hand", 0.50) : 1.0;
                double t = System.currentTimeMillis() / 135.0;
                int camBobY = (int) Math.round(Math.abs(Math.sin(t)) * 8.0 * camPct);
                int handBobX = (int) Math.round(Math.cos(t) * 8.0 * handPct);
                int handBobY = (int) Math.round(Math.abs(Math.sin(t)) * 9.0 * handPct);

                g.drawGlassCard(x, y, w, 90, menuRad, 0xFF14141B, ClientState.UI_BORDER);
                g.text("LIVE BOBBING PREVIEW: CAM " + Math.round(camPct * 100) + "% | HAND " + Math.round(handPct * 100) + "%", x + 12, y + 7, ClientState.UI_TEXT_MUTED, false);
                int px = x + 12, py = y + 20, pw = w - 24, ph = 62;
                g.enableScissor(px, py, px + pw, py + ph);
                try {
                    g.fill(px, py, px + pw, py + ph / 2 + camBobY, 0xFF1D4ED8);
                    g.fill(px, py + ph / 2 + camBobY, px + pw, py + ph, 0xFF1E3A2A);
                    g.fill(px + pw / 2 - 3, py + ph / 2, px + pw / 2 + 4, py + ph / 2 + 1, 0xAAFFFFFF);
                    g.fill(px + pw / 2, py + ph / 2 - 3, px + pw / 2 + 1, py + ph / 2 + 4, 0xAAFFFFFF);
                    g.drawGlassCard(px + pw - 34 + handBobX, py + ph - 22 + handBobY, 16, 22, 3, 0xFF22D3EE, 0xFF0891B2);
                    g.drawBorder(px, py, pw, ph, ClientState.UI_BORDER);
                } finally {
                    g.disableScissor();
                }
                return false;
            }
        };
    }

    private SettingRow uiAnimPreviewRow() {
        return new SettingRow() {
            @Override public int height() { return 54; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                if (click) return false;
                boolean demoOn = ((System.currentTimeMillis() / 1300L) % 2L) == 0L;
                g.drawGlassCard(x, y, w, 54, menuRad, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                g.text("Live Animation Preview", x + 12, y + 10, ClientState.UI_TEXT, false);
                String desc = SharedAnimationEngine.animsEnabled()
                    ? (formatDropdownLabel(ClientConfig.get().cachedAnimPreset) + " • " + formatDropdownLabel(ClientConfig.get().cachedToggleAnim) + " (" + String.format("%.1fx", Float.valueOf(SharedAnimationEngine.animSpeed())) + ")")
                    : "Animations Disabled";
                g.text(desc, x + 12, y + 24, ClientState.UI_TEXT_DIM, false);
                toggleCtrl.drawToggleSwitch(g, "anim_demo_sw", x + w - 54, y + 18, 40, 18, demoOn, accent, accentFg, false, 1.0F, frameDt);
                return false;
            }
        };
    }

    private SettingRow hitboxPreviewRow() {
        return new SettingRow() {
            @Override public int height() { return 102; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                int px = x + 12, py = y + 22, pw = w - 24, ph = 72;
                if (drawBtn(g, "hbp_hov", x + w - 122, y + 4, 54, 15, 4, "Hover:" + (hbPrevHover ? "ON" : "OFF"), hbPrevHover ? 0xFF065F46 : 0xFF1A1D2B, hbPrevHover ? 0xFF6EE7B7 : ClientState.UI_TEXT_MUTED, hbPrevHover, mx, my, click)) {
                    hbPrevHover = !hbPrevHover; return true;
                }
                if (drawBtn(g, "hbp_hit", x + w - 64, y + 4, 52, 15, 4, "Hit:" + (hbPrevHit ? "ON" : "OFF"), hbPrevHit ? 0xFF7F1D1D : 0xFF1A1D2B, hbPrevHit ? 0xFFFCA5A5 : ClientState.UI_TEXT_MUTED, hbPrevHit, mx, my, click)) {
                    hbPrevHit = !hbPrevHit; return true;
                }
                if (click) return false;
                g.drawGlassCard(x, y, w, 102, menuRad, 0xFF14141B, ClientState.UI_BORDER);
                g.text("LIVE 3D HITBOX PREVIEW", x + 12, y + 7, ClientState.UI_TEXT_MUTED, false);
                if (g.drawHitboxPreview(px, py, pw, ph, mx, my, hbPrevHover, hbPrevHit)) return false;

                ClientConfig cfg = ClientConfig.get();
                boolean ch = cfg.getBool("hb_chroma", false) || "chroma".equals(cfg.getString("hb_color_mode", "single"));
                int col = hbPrevHit ? ClientState.parseHexColor(cfg.getString("hb_hit_color", "#ef4444"), 0xFFEF4444)
                    : (hbPrevHover ? ClientState.parseHexColor(cfg.getString("hb_hover_color", "#10b981"), 0xFF10B981)
                    : (ch ? ClientState.getChromaColor(2.0, 0.85, 45.0, 0.5, 0.5) : ClientState.parseHexColor(cfg.getString("hb_color", "#22d3ee"), 0xFF22D3EE)));
                g.drawRoundedRect(px, py, pw, ph, 6, 0xFF0C0D12);
                int cx = px + pw / 2, bx = cx - 16, by = py + 12, bw = 32, bh = 50;
                g.drawRoundedOutline(bx, by, bw, bh, 0, 2, "solid", col, col);
                if (cfg.getBool("hb_eye_line", true)) g.fill(bx - 1, by + 11, bx + bw + 1, by + 13, 0xFFEF4444);
                if (cfg.getBool("hb_look_vec", true)) g.drawLine(cx + 2, by + 12, cx + 34, by + 18, 2, 0xFF3B82F6);
                return false;
            }
        };
    }

    private SettingRow blockBreakPreviewRow() {
        return new SettingRow() {
            @Override public int height() { return 94; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                if (click) return false;
                ClientConfig cfg = ClientConfig.get();
                String style = cfg.getString("bb_style", "shrink");
                boolean progCol = cfg.getBool("bb_progress_color", true);
                double fillA = cfg.getDouble("bb_fill_alpha", 0.30);
                float p = (System.currentTimeMillis() % 1800L) / 1800.0F;
                int col = progCol
                    ? (p < 0.5F ? ClientState.lerpColor(0xFF10B981, 0xFFF59E0B, p * 2.0F) : ClientState.lerpColor(0xFFF59E0B, 0xFFEF4444, (p - 0.5F) * 2.0F))
                    : ClientState.parseHexColor(cfg.getString("bb_color", "#22d3ee"), 0xFF22D3EE);
                g.drawGlassCard(x, y, w, 94, menuRad, 0xFF14141B, ClientState.UI_BORDER);
                g.text("LIVE BLOCK BREAK PREVIEW: " + style.toUpperCase() + " (" + Math.round(p * 100) + "%)", x + 12, y + 7, ClientState.UI_TEXT_MUTED, false);
                int px = x + 12, py = y + 20, pw = w - 24, ph = 66;
                if (g.drawBlockBreakPreview(px, py, pw, ph, style, p, col, fillA)) return false;
                int sz = 44, bx = px + pw / 2 - sz / 2, by = py + 11;
                g.drawRoundedRect(px, py, pw, ph, 6, 0xFF0C0D12); g.fill(bx, by, bx + sz, by + sz, 0xFF3F3F46); g.drawBorder(bx, by, sz, sz, 0x66FFFFFF);
                int rx = bx, ry = by, rw = sz, rh = sz;
                if ("shrink".equals(style)) { int ins = Math.round((sz * 0.45F) * p); rx += ins; ry += ins; rw = Math.max(4, sz - ins * 2); rh = Math.max(4, sz - ins * 2); }
                else if ("expand".equals(style)) { int ins = Math.round((sz * 0.45F) * (1.0F - p)); rx += ins; ry += ins; rw = Math.max(4, sz - ins * 2); rh = Math.max(4, sz - ins * 2); }
                else if ("rise".equals(style)) { rh = Math.max(3, Math.round(sz * p)); ry = by + sz - rh; }
                else if ("slide_down".equals(style)) { rh = Math.max(3, Math.round(sz * (1.0F - p))); ry = by + sz - rh; }
                else { int ins = Math.round(4.0F * (0.5F + 0.5F * (float) Math.sin(p * Math.PI * 6.0))); rx += ins; ry += ins; rw -= ins * 2; rh -= ins * 2; }
                g.fill(rx, ry, rx + rw, ry + rh, ClientState.withAlpha(col, (int) Math.round(fillA * 255.0))); g.drawBorder(rx, ry, rw, rh, col);
                return false;
            }
        };
    }

    private SettingRow viewmodelPreviewRow() {
        return new SettingRow() {
            @Override public int height() { return 94; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                if (click) return false;
                ClientConfig cfg = ClientConfig.get(); boolean vmOn = cfg.getBool("vm_enabled", false), smTotem = cfg.getBool("pvp_small_totem", false);
                g.drawGlassCard(x, y, w, 94, menuRad, 0xFF14141B, ClientState.UI_BORDER); g.text("FIRST-PERSON HANDS PREVIEW" + (vmOn ? " (ACTIVE)" : " (VANILLA)"), x + 12, y + 7, ClientState.UI_TEXT_MUTED, false);
                int px = x + 12, py = y + 20, pw = w - 24, ph = 66;
                if (g.drawFirstPersonPreview("viewmodel", px, py, pw, ph)) return false;
                g.drawRoundedRect(px, py, pw, ph, 6, 0xFF0C0D12); g.fill(px + pw / 2 - 1, py + ph / 2 - 1, px + pw / 2 + 1, py + ph / 2 + 1, 0x55FFFFFF);
                int rx = px + pw - 38 + (int) Math.round((vmOn ? cfg.getDouble("vm_main_x", 0.0) : 0.0) * 36.0), ry = py + ph - 26 - (int) Math.round((vmOn ? cfg.getDouble("vm_main_y", 0.0) : 0.0) * 30.0), rsz = Math.max(8, (int) Math.round(18.0 * (vmOn ? cfg.getDouble("vm_main_scale", 1.0) : 1.0)));
                g.drawRoundedRect(rx, ry, rsz, rsz, 3, 0xFF22D3EE); g.text("MAIN", rx, ry - 9, ClientState.UI_TEXT_DIM, false);
                double osc = (vmOn ? cfg.getDouble("vm_off_scale", 1.0) : 1.0) * (smTotem ? cfg.getDouble("pvp_small_totem_scale", 0.60) : 1.0), tyOff = smTotem ? cfg.getDouble("pvp_small_totem_y", -0.12) : 0.0;
                int lx = px + 24 + (int) Math.round((vmOn ? cfg.getDouble("vm_off_x", 0.0) : 0.0) * 36.0), ly = py + ph - 24 - (int) Math.round(((vmOn ? cfg.getDouble("vm_off_y", 0.0) : 0.0) + tyOff) * 30.0), lsz = Math.max(6, (int) Math.round(16.0 * osc));
                g.drawRoundedRect(lx, ly, lsz, lsz, 3, smTotem ? 0xFFFACC15 : 0xFFA1A1AA); g.text(smTotem ? "TOTEM" : "OFF", lx, ly - 9, ClientState.UI_TEXT_DIM, false); return false;
            }
        };
    }

    private SettingRow lowShieldPreviewRow() {
        return new SettingRow() {
            @Override public int height() { return 88; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                if (click) return false;
                ClientConfig cfg = ClientConfig.get(); boolean en = cfg.getBool("pvp_low_shield", false); double sc = en ? cfg.getDouble("pvp_low_shield_scale", 0.85) : 1.0, yOff = en ? cfg.getDouble("pvp_low_shield_y", -0.22) : 0.0, xOff = en ? cfg.getDouble("pvp_low_shield_x", 0.0) : 0.0;
                g.drawGlassCard(x, y, w, 88, menuRad, 0xFF14141B, ClientState.UI_BORDER); g.text("FIRST-PERSON SHIELD PREVIEW" + (en ? " (LOWERED)" : " (VANILLA)"), x + 12, y + 7, ClientState.UI_TEXT_MUTED, false);
                int px = x + 12, py = y + 20, pw = w - 24, ph = 60, sw0 = Math.max(12, (int) Math.round(22.0 * sc)), sh0 = Math.max(18, (int) Math.round(36.0 * sc));
                if (g.drawFirstPersonPreview("low_shield", px, py, pw, ph)) return false;
                g.drawRoundedRect(px, py, pw, ph, 6, 0xFF0C0D12); g.fill(px + pw / 2 - 1, py + ph / 2 - 1, px + pw / 2 + 1, py + ph / 2 + 1, 0x55FFFFFF);
                int sx = px + 26 + (int) Math.round(xOff * 42.0), sy = py + ph - sh0 - 4 - (int) Math.round(yOff * 36.0);
                g.drawGlassCard(sx, sy, sw0, sh0, 3, 2, "solid", 0xFF785234, 0xFFD4D4D8, 0xFFD4D4D8); g.fill(sx + sw0 / 2 - 2, sy + sh0 / 2 - 3, sx + sw0 / 2 + 2, sy + sh0 / 2 + 3, 0xFFD4D4D8);
                g.text("H: " + Math.round(sc * 100) + "%", px + pw - 52, py + 20, ClientState.UI_TEXT_MUTED, false); return false;
            }
        };
    }

    private SettingRow lowFirePreviewRow() {
        return new SettingRow() {
            @Override public int height() { return 84; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                if (click) return false;
                ClientConfig cfg = ClientConfig.get(); double offset = cfg.getDouble("pvp_low_fire_offset", -0.32); boolean en = cfg.getBool("pvp_low_fire", true);
                g.drawGlassCard(x, y, w, 84, menuRad, 0xFF14141B, ClientState.UI_BORDER); g.text("FIRST-PERSON FIRE PREVIEW" + (en ? " (LOW FIRE)" : " (VANILLA)"), x + 12, y + 7, ClientState.UI_TEXT_MUTED, false);
                int pw = w - 24, ph = 56, px0 = x + 12, py0 = y + 20;
                if (g.drawFirstPersonPreview("low_fire", px0, py0, pw, ph)) return false;
                g.drawRoundedRect(px0, py0, pw, ph, 6, 0xFF0C0D12); g.fill(px0 + pw / 2 - 1, py0 + ph / 2 - 1, px0 + pw / 2 + 1, py0 + ph / 2 + 1, 0x55FFFFFF);
                float bob = (float) Math.sin(System.currentTimeMillis() / 130.0) * 2.0F; int baseH = en ? Math.max(4, (int) Math.round(ph * (0.68 + offset))) : Math.round(ph * 0.88F);
                for (int k = 0; k < 6; k++) { int fx = px0 + (k * pw) / 6, fw = pw / 6 + 2, fh = Math.max(4, baseH + ((k % 2 == 0) ? Math.round(bob) : -Math.round(bob))); g.fill(fx, py0 + ph - fh, fx + fw, py0 + ph, 0xB8EA580C); g.fill(fx + 3, py0 + ph - Math.max(2, fh - 4), fx + fw - 3, py0 + ph, 0xCCFACC15); }
                g.text("Screen Covered: " + Math.round((baseH / (float) ph) * 100) + "%", px0 + 8, py0 + 8, 0xFFFFFFFF, true); return false;
            }
        };
    }

    private void drawEyeIcon(UiBridge.UiDraw g, int x, int y, boolean hidden, boolean hov, int accent) {
        int col = hov ? accent : (hidden ? 0xFFFCA5A5 : ClientState.UI_TEXT_MUTED);
        if (hov) g.drawRoundedRect(x - 1, y - 1, 16, 12, 3, 0x28FFFFFF);
        g.drawRoundedOutline(x + 1, y + 1, 12, 8, 4, 1, "solid", col, col);
        g.drawCircleFilled(x + 7, y + 5, 2, hidden ? ClientState.UI_TEXT_DIM : col);
        if (hidden) g.drawLine(x + 2, y + 8, x + 12, y + 1, 1, 0xFFEF4444);
    }
    private SettingRow waypointRow(final ClientConfig.Waypoint wp) {
        return new SettingRow() {
            @Override public int height() { return 38; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                int col = ClientState.parseHexColor(wp.color, 0xFF22D3EE);
                String st = (wp.style == null || wp.style.isEmpty() || "global".equalsIgnoreCase(wp.style)) ? "" : (" [" + wp.style.toUpperCase() + "]");
                boolean globalHide = ClientConfig.get().getBool("wp_hide_coords", false);
                boolean hideC = wp.hideCoords || globalHide;
                String cTxt = hideC ? "***, ***, ***" : (wp.x + ", " + wp.y + ", " + wp.z);
                int eyeX = x + 30 + g.textWidth(cTxt) + 5;
                int eyeY = y + 20;
                boolean eyeHov = mx >= eyeX - 1 && mx <= eyeX + 15 && my >= eyeY - 1 && my <= eyeY + 11;
                if (!click) {
                    g.drawGlassCard(x, y, w, 38, menuRad, 0xFF14141B, wp.enabled ? col : ClientState.UI_BORDER);
                    g.text(cTxt, x + 30, y + 22, ClientState.UI_TEXT_DIM, false);
                    drawEyeIcon(g, eyeX, eyeY, hideC, eyeHov, accent);
                    if (eyeHov) hoveredTooltip = wp.hideCoords ? "Show Coordinates" : "Hide Coordinates";
                    g.text(" \u2022 " + wp.dimension.replace("minecraft:", "") + st, eyeX + 16, y + 22, ClientState.UI_TEXT_DIM, false);
                } else if (eyeHov) {
                    g.playClickSound();
                    if (globalHide && !wp.hideCoords) ClientConfig.get().setOption("wp_hide_coords", Boolean.FALSE);
                    else { wp.hideCoords = !wp.hideCoords; ClientConfig.get().save(); }
                    return true;
                }
                if (mx >= x + 6 && mx <= x + 24 && my >= y + 9 && my <= y + 29) { hoveredTooltip = "Cycle Waypoint Color"; if (click) { g.playClickSound(); ClientConfig.get().cycleWaypointColor(wp); return true; } }
                if (!click) g.drawCircleFilled(x + 15, y + 19, 6, col);
                if (drawBtn(g, "wpn_" + wp.id, x + 28, y + 5, 88, 15, 4, wp.name, 0xFF1E1E28, ClientState.UI_TEXT, false, mx, my, click)) { int idx = 0; for (int i = 0; i < WP_NAME_PRESETS.length; i++) if (WP_NAME_PRESETS[i].equalsIgnoreCase(wp.name)) idx = (i + 1) % WP_NAME_PRESETS.length; wp.name = WP_NAME_PRESETS[idx]; ClientConfig.get().save(); return true; }
                if (drawBtn(g, "wpshr_" + wp.id, x + w - 160, y + 10, 34, 18, 4, "Shr", ClientState.withAlpha(accent, 42), accent, false, mx, my, click)) { SharedChatFeatures.openShareModal(wp); return true; }
                if (drawBtn(g, "wpcfg_" + wp.id, x + w - 122, y + 10, 34, 18, 4, "Cfg", 0xFF1E1E28, ClientState.UI_TEXT, false, mx, my, click)) { cardExpand.openFrom(x + w - 122, y + 10, 34, 18, 4); editingWaypointId = wp.id; editingWpField = ""; wpEditBuf = ""; resetScroll(); return true; }
                if (drawSwitch(g, "wpt_" + wp.id, x + w - 82, y + 10, 38, 18, wp.enabled, accent, accentFg, mx, my, click)) { wp.enabled = !wp.enabled; ClientConfig.get().save(); return true; }
                if (drawBtn(g, "wpd_" + wp.id, x + w - 38, y + 10, 28, 18, 4, "Del", 0xFF3B1A1E, 0xFFFFFFFF, false, mx, my, click)) { ClientConfig.get().removeWaypoint(wp.id); return true; }
                return false;
            }
        };
    }
    private SettingRow keybindRow(final String label, final String desc, final String optId, final String def) {
        return new SettingRow() {
            @Override public int height() { return 36; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                boolean listening = optId.equals(listeningKeyOptId); String cur = ClientConfig.get().getString(optId, def).toUpperCase();
                if (!click) { g.drawGlassCard(x, y, w, 36, menuRad, 0xFF14141B, listening ? accent : ClientState.UI_BORDER); g.text(label, x + 12, y + 8, ClientState.UI_TEXT, false); g.text(desc, x + 12, y + 20, ClientState.UI_TEXT_DIM, false); }
                int bw = listening ? 104 : 84;
                if (drawBtn(g, "kb_" + optId, x + w - bw - 10, y + 8, bw, 20, Math.max(2, menuRad / 2), listening ? "> PRESS KEY <" : cur, listening ? accent : 0xFF1E1E28, listening ? accentFg : ClientState.UI_TEXT, listening, mx, my, click)) { listeningKeyOptId = listening ? null : optId; searchFocused = false; accountInputFocused = false; msaInputFocused = false; waypointInputFocused = false; return true; }
                return false;
            }
        };
    }
    private SettingRow profileRow(final String name, final String desc) {
        return new SettingRow() {
            @Override public int height() { return 38; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                boolean active = name.equalsIgnoreCase(ClientConfig.get().activeProfile);
                if (!click) { g.drawGlassCard(x, y, w, 38, menuRad, 0xFF14141B, active ? accent : ClientState.UI_BORDER); g.text(name + " Profile", x + 12, y + 8, ClientState.UI_TEXT, false); g.text(trimToWidth(g, desc, w - 105), x + 12, y + 21, ClientState.UI_TEXT_MUTED, false); }
                if (drawBtn(g, "prst_" + name, x + w - 126, y + 9, 44, 20, Math.max(2, menuRad / 2), "Reset", 0xFF28181D, ClientState.UI_TEXT_MUTED, false, mx, my, click)) { ClientConfig.get().resetProfileToFactory(name); return true; }
                if (drawBtn(g, "prof_" + name, x + w - 76, y + 9, 66, 20, Math.max(2, menuRad / 2), active ? "ACTIVE" : "Apply", active ? accent : 0xFF1E1E28, active ? accentFg : ClientState.UI_TEXT, active, mx, my, click)) { ClientConfig.get().applyProfilePreset(name); return true; }
                return false;
            }
        };
    }
    private SettingRow boolRow(final String label, final String desc, final String optId, final boolean def) {
        return new SettingRow() {
            @Override public int height() { return 36; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                boolean val = ClientConfig.get().getBool(optId, def);
                if (!click) { if (mx >= x && mx <= x + w && my >= y && my <= y + 36) hoveredTooltip = desc; g.drawGlassCard(x, y, w, 36, menuRad, ClientState.getThemeCardBg(), ClientState.getThemeBorder()); g.text(label, x + 12, y + 8, ClientState.UI_TEXT, false); g.text(desc, x + 12, y + 20, ClientState.UI_TEXT_DIM, false); }
                if (drawSwitch(g, "opt_" + optId, x + w - 48, y + 9, 38, 18, val, accent, accentFg, mx, my, click)) { ClientConfig.get().setOption(optId, Boolean.valueOf(!val)); return true; }
                return false;
            }
        };
    }
    private SettingRow modBoolRow(final String label, final String desc, final String modId, final String field) {
        return new SettingRow() {
            @Override public int height() { return 36; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                ClientConfig.HudModule m = ClientConfig.get().hudModules.get(modId); if (m == null) return false;
                boolean val = "bg".equals(field) ? m.bg : "border".equals(field) ? m.border : "chroma".equals(field) ? m.chroma : "hideInF1".equals(field) ? m.hideInF1 : "hideInChat".equals(field) ? m.hideInChat : "hideInInventory".equals(field) ? m.hideInInventory : "hideInF3".equals(field) ? m.hideInF3 : m.shadow;
                if (!click) { g.drawGlassCard(x, y, w, 36, menuRad, ClientState.getThemeCardBg(), ClientState.getThemeBorder()); g.text(label, x + 12, y + 8, ClientState.UI_TEXT, false); g.text(desc, x + 12, y + 20, ClientState.UI_TEXT_DIM, false); }
                if (drawSwitch(g, "mb_" + modId + "_" + field, x + w - 48, y + 9, 38, 18, val, accent, accentFg, mx, my, click)) {
                    if ("bg".equals(field)) m.bg = !m.bg; else if ("border".equals(field)) m.border = !m.border; else if ("chroma".equals(field)) m.chroma = !m.chroma;
                    else if ("hideInF1".equals(field)) m.hideInF1 = !m.hideInF1; else if ("hideInChat".equals(field)) m.hideInChat = !m.hideInChat;
                    else if ("hideInInventory".equals(field)) m.hideInInventory = !m.hideInInventory; else if ("hideInF3".equals(field)) m.hideInF3 = !m.hideInF3; else m.shadow = !m.shadow;
                    ClientConfig.get().save(); return true;
                }
                return false;
            }
        };
    }
    private static String formatDropdownLabel(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        switch (raw.toLowerCase()) {
            case "none": return "Disabled";
            case "lightning": return "Arc Discharge";
            case "sculk": return "Sonic Pulse";
            case "blood": return "Crimson Burst";
            case "explosion": return "Blast Wave";
            case "void_implosion": return "Astral Collapse";
            case "inferno": return "Ember Vortex";
            case "frost_shatter": return "Glacial Shatter";
            case "sparkle": return "Solar Flare";
            case "ding": return "Sharp Chime";
            case "orb": return "Crystal Tone";
            case "levelup": return "Ascending Triad";
            case "anvil": return "Heavy Strike";
            case "bell": return "Resonant Bell";
            case "amethyst": return "Harmonic Chime";
            case "click": return "Tactile Click";
            case "shrink": return "Contract";
            case "expand": return "Expand";
            case "rise": return "Ascend";
            case "slide_down": return "Descend";
            case "realistic": return "Natural";
            case "warm_gold": return "Amber Dusk";
            case "cyber_aurora": return "Aurora Teal";
            case "cotton_candy": return "Pastel Dawn";
            case "t_shape": return "T-Reticle";
            case "x_cross": return "Diagonal Cross";
            case "arrows": return "Chevrons";
            case "hotbar_slots": return "Hotbar Slots";
            case "durability_bar": return "Durability Bar";
            case "vanilla_timer": return "Icon & Timer";
            case "starburst": return "8-Point Flare";
            case "mixed": return "Multi-Type";
            case "mc_square": return "MC Square";
            case "pixel_art": return "Pixel Art";
            case "pixel_nebula": return "Pixel Nebula";
            case "stardust": return "Stardust";
            case "void_rift": return "Void Rift";
            case "pixel_curtain": return "Pixel Curtain";
            case "vertical_beams": return "Vertical Beams";
            case "horizon_ribbon": return "Horizon Ribbon";
        }
        if (raw.contains(" ") || raw.contains(".")) return raw;
        String[] parts = raw.replace('-', '_').split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i];
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            if (p.length() <= 3 && (p.equalsIgnoreCase("pvp") || p.equalsIgnoreCase("smp") || p.equalsIgnoreCase("mc") || p.equalsIgnoreCase("bps") || p.equalsIgnoreCase("kmh") || p.equalsIgnoreCase("mph"))) {
                sb.append(p.toUpperCase());
            } else {
                sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1).toLowerCase());
            }
        }
        return sb.length() > 0 ? sb.toString() : raw;
    }

    private void applyDropdownValue(String kind, String targetId, String field, String chosen) {
        if (chosen == null) return;
        ClientConfig cfg = ClientConfig.get();
        if ("opt".equals(kind) || "hs_bg".equals(kind)) {
            cfg.setOption(targetId, chosen);
        } else if ("mod".equals(kind)) {
            ClientConfig.HudModule m = cfg.hudModules.get(targetId);
            if (m != null) {
                if ("anchor".equals(field)) m.anchor = chosen;
                else if ("borderStyle".equals(field)) m.borderStyle = chosen;
                else if ("bracketStyle".equals(field)) m.bracketStyle = chosen;
                else m.fontWeight = chosen;
                cfg.save();
            }
        } else if ("wp_style".equals(kind)) {
            ClientConfig.Waypoint wp = findWaypoint(targetId);
            if (wp != null) { wp.style = chosen; cfg.save(); }
        }
    }

    private boolean drawDropdownTrigger(UiBridge.UiDraw g, String key, int x, int y, int w, int h, String curVal, String displayLabel, String[] values, String[] labels, String targetKind, String targetId, String targetField, int accent, int mx, int my, boolean click) {
        boolean isOpen = key.equals(openDropdownKey);
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        if (isOpen && !click) {
            openDropdownX = x; openDropdownY = y; openDropdownW = w; openDropdownH = h;
            openDropdownCurrent = curVal;
        }
        if (!click) {
            float sc = hoverScale.scaleFor("dd_" + key, hov && !isOpen, frameDt, 1.03F);
            boolean p = SharedAnimationEngine.HoverScaleHelper.push(g, x + w * 0.5F, y + h * 0.5F, sc);
            try {
                int bg = isOpen ? 0xFF1E2232 : (hov ? 0xFF1C202E : 0xFF141722);
                int brd = isOpen ? accent : (hov ? ClientState.UI_BORDER_HOV : ClientState.UI_BORDER);
                g.drawGlassCard(x, y, w, h, 5, bg, brd);
                g.text(trimToWidth(g, displayLabel, Math.max(24, w - 22)), x + 8, y + (h - 7) / 2, isOpen ? accent : ClientState.UI_TEXT, false);
                SharedAnimationEngine.drawChevron(g, x + w - 10, y + h * 0.5F, 2.5F, isOpen ? 2 : 0, isOpen ? accent : ClientState.UI_TEXT_MUTED);
            } finally {
                SharedAnimationEngine.HoverScaleHelper.pop(g, p);
            }
            return false;
        }
        if (hov) {
            clearAllTextFocus();
            g.playClickSound();
            if (isOpen) {
                openDropdownKey = null;
            } else {
                openDropdownKey = key;
                openDropdownValues = values;
                openDropdownLabels = labels;
                openDropdownCurrent = curVal;
                openDropdownTargetKind = targetKind;
                openDropdownTargetId = targetId;
                openDropdownField = targetField;
                openDropdownX = x; openDropdownY = y; openDropdownW = w; openDropdownH = h;
                dropdownScroll.reset();
                dropdownOpenT = 0.05F;
            }
            return true;
        }
        return false;
    }

    private boolean renderOpenDropdownOverlay(UiBridge.UiDraw g, int px, int py, int panelW, int panelH, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
        if (openDropdownKey == null || openDropdownValues == null || openDropdownValues.length == 0) return false;
        int n = openDropdownValues.length;
        int rowH = 18, gap = 2, pad = 4;
        int maxRows = Math.min(n, 7);
        int menuW = Math.max(openDropdownW, 136);
        int menuH = maxRows * rowH + (maxRows - 1) * gap + pad * 2;
        int menuX = Math.max(px + 6, Math.min(px + panelW - menuW - 6, openDropdownX + openDropdownW - menuW));

        int spaceBelow = (py + panelH - 6) - (openDropdownY + openDropdownH + 4);
        int spaceAbove = (openDropdownY - 4) - (py + 40);
        boolean openUp = (spaceBelow < menuH && spaceAbove > spaceBelow);
        int menuY = openUp ? Math.max(py + 40, openDropdownY - menuH - 4) : Math.min(py + panelH - menuH - 6, openDropdownY + openDropdownH + 4);

        int totalH = n * rowH + Math.max(0, n - 1) * gap;
        int innerH = menuH - pad * 2;
        dropdownScroll.setMaxScroll(Math.max(0, totalH - innerH));
        int curS = dropdownScroll.posInt();

        if (click) {
            // Clicked back on trigger -> close
            if (mx >= openDropdownX && mx <= openDropdownX + openDropdownW && my >= openDropdownY && my <= openDropdownY + openDropdownH) {
                g.playClickSound();
                openDropdownKey = null;
                return true;
            }
            // Clicked inside popup menu
            if (mx >= menuX && mx <= menuX + menuW && my >= menuY && my <= menuY + menuH) {
                int listTop = menuY + pad;
                for (int i = 0; i < n; i++) {
                    int ry = listTop + i * (rowH + gap) - curS;
                    if (ry + rowH >= listTop && ry <= listTop + innerH && my >= Math.max(listTop, ry) && my <= Math.min(listTop + innerH, ry + rowH)) {
                        g.playClickSound();
                        String chosen = openDropdownValues[i];
                        applyDropdownValue(openDropdownTargetKind, openDropdownTargetId, openDropdownField, chosen);
                        openDropdownKey = null;
                        return true;
                    }
                }
                return true;
            }
            // Clicked outside -> dismiss dropdown cleanly
            openDropdownKey = null;
            return true;
        }

        float ease = SharedAnimationEngine.animsEnabled() ? SharedAnimationEngine.easeOutCubic(Math.max(0.15F, dropdownOpenT)) : 1.0F;
        int animH = Math.max(16, Math.round(menuH * ease));
        int drawY = openUp ? (menuY + menuH - animH) : menuY;

        g.drawSoftShadow(menuX, drawY, menuW, animH, 6);
        g.drawGlassCard(menuX, drawY, menuW, animH, 6, 0xF511141E, accent);
        if (animH < 24) return false;

        int listTop = drawY + pad;
        int listBot = drawY + animH - pad;
        g.enableScissor(menuX + 2, listTop, menuX + menuW - 2, listBot);
        try {
            for (int i = 0; i < n; i++) {
                int ry = listTop + i * (rowH + gap) - curS;
                if (ry + rowH < listTop || ry > listBot) continue;
                String val = openDropdownValues[i];
                String lbl = (openDropdownLabels != null && i < openDropdownLabels.length && openDropdownLabels[i] != null) ? openDropdownLabels[i] : formatDropdownLabel(val);
                boolean sel = val.equalsIgnoreCase(openDropdownCurrent);
                boolean hov = mx >= menuX + 4 && mx <= menuX + menuW - 6 && my >= Math.max(listTop, ry) && my <= Math.min(listBot, ry + rowH);
                if (sel || hov) {
                    g.drawRoundedRect(menuX + 4, ry, menuW - (dropdownScroll.maxScroll() > 0 ? 12 : 8), rowH, 4, sel ? ClientState.withAlpha(accent, 45) : 0x22FFFFFF);
                }
                if (sel) g.drawRoundedRect(menuX + 5, ry + 4, 2, rowH - 8, 1, accent);
                g.text(trimToWidth(g, lbl, menuW - 22), menuX + 11, ry + 5, sel ? accent : (hov ? 0xFFFFFFFF : ClientState.UI_TEXT_MUTED), false);
            }
            dropdownScroll.drawThumb(g, menuX + menuW - 6, listTop, 3, Math.max(10, listBot - listTop), totalH, 0x22FFFFFF, accent);
        } finally {
            g.disableScissor();
        }
        return false;
    }

    private boolean drawInlineCycleControl(UiBridge.UiDraw g, String key, int rightX, int y, int maxW, String cur, String[] values, String targetKind, String targetId, String targetField, int accent, int accentFg, int mx, int my, boolean click) {
        int curIdx = 0;
        for (int i = 0; i < values.length; i++) if (values[i].equalsIgnoreCase(cur)) { curIdx = i; break; }
        if (values.length <= 2) {
            int gap = 3, totalW = 0;
            int[] bws = new int[values.length];
            for (int i = 0; i < values.length; i++) {
                bws[i] = Math.max(40, g.textWidth(formatDropdownLabel(values[i])) + 14);
                totalW += bws[i] + (i > 0 ? gap : 0);
            }
            if (totalW <= maxW) {
                int bx = rightX - totalW;
                if (!click) g.drawGlassCard(bx - 2, y + 6, totalW + 4, 24, 6, 0xFF0E1018, ClientState.getThemeBorder());
                int cx0 = bx;
                for (int i = 0; i < values.length; i++) {
                    boolean sel = (i == curIdx);
                    if (drawBtn(g, key + "_seg_" + i, cx0, y + 8, bws[i], 20, 4, formatDropdownLabel(values[i]), sel ? accent : 0xFF1A1D2B, sel ? accentFg : ClientState.UI_TEXT_MUTED, sel, mx, my, click)) {
                        applyDropdownValue(targetKind, targetId, targetField, values[i]);
                        return true;
                    }
                    cx0 += bws[i] + gap;
                }
                return false;
            }
        }
        int stepW = Math.min(maxW, 152), bx = rightX - stepW;
        return drawDropdownTrigger(g, key, bx, y + 8, stepW, 20, cur, formatDropdownLabel(cur), values, null, targetKind, targetId, targetField, accent, mx, my, click);
    }

    private SettingRow modCycleRow(final String label, final String desc, final String modId, final String field, final String[] vals) {
        return new SettingRow() {
            @Override public int height() { return 36; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                ClientConfig.HudModule m = ClientConfig.get().hudModules.get(modId); if (m == null) return false;
                String cur = "anchor".equals(field) ? m.anchor : "borderStyle".equals(field) ? m.borderStyle : "bracketStyle".equals(field) ? m.bracketStyle : m.fontWeight;
                if (!click) { g.drawGlassCard(x, y, w, 36, menuRad, ClientState.getThemeCardBg(), ClientState.getThemeBorder()); g.text(label, x + 12, y + 8, ClientState.UI_TEXT, false); g.text(trimToWidth(g, desc, Math.max(80, w - 180)), x + 12, y + 20, ClientState.UI_TEXT_DIM, false); }
                return drawInlineCycleControl(g, "mc_" + modId + "_" + field, x + w - 10, y, Math.min(200, w / 2), cur, vals, "mod", modId, field, accent, accentFg, mx, my, click);
            }
        };
    }

    private SettingRow cycleRow(final String label, final String desc, final String optId, final String[] values) {
        return new SettingRow() {
            @Override public int height() { return 36; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                String cur = ClientConfig.get().getString(optId, values[0]);
                if ("smart_mix".equalsIgnoreCase(cur)) cur = values[0];
                if (!click) { if (mx >= x && mx <= x + w && my >= y && my <= y + 36) hoveredTooltip = desc; g.drawGlassCard(x, y, w, 36, menuRad, ClientState.getThemeCardBg(), ClientState.getThemeBorder()); g.text(label, x + 12, y + 8, ClientState.UI_TEXT, false); g.text(trimToWidth(g, desc, Math.max(80, w - 180)), x + 12, y + 20, ClientState.UI_TEXT_DIM, false); }
                return drawInlineCycleControl(g, "cyc_" + optId, x + w - 10, y, Math.min(210, w / 2), cur, values, "opt", optId, "", accent, accentFg, mx, my, click);
            }
        };
    }
    private SettingRow sliderRow(final String label, final String desc, final String sliderKey, final double min, final double max, final double step, final boolean isInt) {
        return new SettingRow() {
            @Override public int height() { return 44; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                double val = readSliderValue(sliderKey), pct = Math.max(0.0, Math.min(1.0, (val - min) / Math.max(0.0001, max - min)));
                int trackX = x + 12, trackY = y + 31, trackW = w - 24;
                if (!click) {
                    if (mx >= x && mx <= x + w && my >= y && my <= y + 44) hoveredTooltip = desc;
                    g.drawGlassCard(x, y, w, 44, menuRad, ClientState.getThemeCardBg(), ClientState.getThemeBorder()); g.text(label, x + 12, y + 8, ClientState.UI_TEXT, false);
                    boolean isPct = sliderKey.contains("opacity") || sliderKey.contains("alpha") || sliderKey.contains("topac") || sliderKey.contains("opac")
                        || sliderKey.contains("mod_x:") || sliderKey.contains("mod_y:") || sliderKey.contains("tw_x:") || sliderKey.contains("tw_y:")
                        || sliderKey.contains("pw_x:") || sliderKey.contains("pw_y:")
                        || "pvp_hurtcam_factor".equals(sliderKey) || "pvp_kill_sound_vol".equals(sliderKey) || "pvp_hit_sound_vol".equals(sliderKey) || "title_bg_dim".equals(sliderKey) || "title_bg_blur".equals(sliderKey)
                        || "ui_pause_bg_dim".equals(sliderKey) || "vis_bob_camera".equals(sliderKey) || "vis_bob_hand".equals(sliderKey) || "ui_menu_tint_strength".equals(sliderKey) || "ui_menu_backdrop_dim".equals(sliderKey) || "wheel_bg_opacity".equals(sliderKey) || "music_volume".equals(sliderKey)
                        || "sky_dome_grad".equals(sliderKey) || "sky_horizon_blend".equals(sliderKey) || "sky_rain_dim_override".equals(sliderKey) || "sky_aurora_height".equals(sliderKey) || "sky_sun_halo".equals(sliderKey) || "sky_moon_halo".equals(sliderKey) || "sky_star_twinkle_depth".equals(sliderKey);
                    String valStr = (("global_hud_rounding".equals(sliderKey) || "global_hud_opacity".equals(sliderKey)) && val < 0.0) ? "INDIV"
                        : (isInt ? String.valueOf(Math.round(val)) : (isPct ? (Math.round(val * 100) + "%") : String.format("%.2f", Double.valueOf(val))));
                    g.text(valStr, x + w - g.textWidth(valStr) - 12, y + 8, accent, false); g.text(desc, x + 12, y + 18, ClientState.UI_TEXT_DIM, false);
                    double visPct = sliderCtrl.stepVisualPct(sliderKey, pct, frameDt);
                    boolean trackHov = sliderKey.equals(activeSliderId) || (mx >= trackX - 5 && mx <= trackX + trackW + 5 && my >= trackY - 8 && my <= trackY + 11);
                    float bubbleT = sliderCtrl.stepBubble(sliderKey, trackHov, frameDt);
                    g.drawRoundedRect(trackX, trackY, trackW, 4, 2, ClientState.UI_BORDER);
                    int fillW = (int) Math.round(trackW * visPct);
                    if (fillW > 2) g.drawRoundedRect(trackX, trackY, fillW, 4, 2, accent);
                    g.drawCircleFilled(trackX + fillW, trackY + 2, trackHov ? 5 : 4, ClientState.UI_TEXT);
                    sliderCtrl.drawValueBubble(g, trackX + fillW, trackY, valStr, bubbleT, accent, accentFg);
                } else if (mx >= trackX - 8 && mx <= trackX + trackW + 8 && my >= y + 16 && my <= y + 44) { clearAllTextFocus(); activeSliderId = sliderKey; sliderX = trackX; sliderW = trackW; sliderMin = min; sliderMax = max; sliderStep = step; applySliderValue(sliderKey, mx); return true; }
                return false;
            }
        };
    }
    private void applyColorSquare(String target, int mx, int my) {
        float sat = Math.max(0.0F, Math.min(1.0F, (mx - colorSqX) / (float) Math.max(1, colorSqW)));
        float bri = Math.max(0.0F, Math.min(1.0F, 1.0F - (my - colorSqY) / (float) Math.max(1, colorSqH)));
        Float ch = colorHueCache.get(target);
        float hue = ch != null ? ch.floatValue() : ClientState.rgbToHsb(readColorTarget(target))[0];
        colorHueCache.put(target, Float.valueOf(hue));
        writeColorTarget(target, ClientState.toHexColor(ClientState.hsbToRgb(hue, sat, bri)));
    }

    private void applyColorHue(String target, int mx) {
        float hue = Math.max(0.0F, Math.min(0.999F, (mx - colorHueX) / (float) Math.max(1, colorHueW)));
        colorHueCache.put(target, Float.valueOf(hue));
        float[] cur = ClientState.rgbToHsb(readColorTarget(target));
        writeColorTarget(target, ClientState.toHexColor(ClientState.hsbToRgb(hue, Math.max(0.15F, cur[1]), Math.max(0.25F, cur[2]))));
    }

        private SettingRow colorRow(final String label, final String target) {
        return new SettingRow() {
            @Override public int height() { return 102; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                int curArgb = readColorTarget(target); String hex = ClientState.toHexColor(curArgb);
                float[] hsb = ClientState.rgbToHsb(curArgb);
                float hue = (hsb[1] > 0.02F) ? hsb[0] : (colorHueCache.containsKey(target) ? colorHueCache.get(target).floatValue() : 0.55F);
                int sqX = x + 12, sqY = y + 24, sqW = Math.min(148, w / 2 - 12), sqH = 54;
                int hueX = sqX, hueY = y + 83, hueW = sqW, hueH = 9;
                if (!click) {
                    g.drawGlassCard(x, y, w, 102, menuRad, ClientState.getThemeCardBg(), ClientState.getThemeBorder());
                    g.text(label + "  " + hex.toUpperCase(), x + 12, y + 7, ClientState.UI_TEXT, false);
                    g.drawCircleFilled(x + w - 16, y + 11, 5, curArgb);
                    int cols = 22, rows = 10;
                    for (int r = 0; r < rows; r++) {
                        float bri = 1.0F - (r + 0.5F) / rows;
                        int y0 = sqY + (r * sqH) / rows, y1 = sqY + ((r + 1) * sqH) / rows;
                        for (int c = 0; c < cols; c++) {
                            float sat = (c + 0.5F) / cols;
                            int x0 = sqX + (c * sqW) / cols, x1 = sqX + ((c + 1) * sqW) / cols;
                            g.fill(x0, y0, x1, y1, ClientState.hsbToRgb(hue, sat, bri));
                        }
                    }
                    g.drawBorder(sqX, sqY, sqW, sqH, ClientState.UI_BORDER_HOV);
                    int dotX = sqX + Math.round(hsb[1] * sqW), dotY = sqY + Math.round((1.0F - hsb[2]) * sqH);
                    g.drawCircleFilled(dotX, dotY, 4, 0xFF09090B);
                    g.drawCircle(dotX, dotY, 4, 1, 0xFFFFFFFF);

                    int hSteps = 28;
                    for (int i = 0; i < hSteps; i++) {
                        int x0 = hueX + (i * hueW) / hSteps, x1 = hueX + ((i + 1) * hueW) / hSteps;
                        g.fill(x0, hueY, x1, hueY + hueH, ClientState.hsbToRgb(i / (float) hSteps, 0.95F, 1.0F));
                    }
                    g.drawBorder(hueX, hueY, hueW, hueH, ClientState.UI_BORDER_HOV);
                    int hx = hueX + Math.round(hue * hueW);
                    g.fill(hx - 1, hueY - 2, hx + 2, hueY + hueH + 2, 0xFFFFFFFF);
                } else {
                    if (mx >= sqX && mx <= sqX + sqW && my >= sqY && my <= sqY + sqH) {
                        g.playClickSound();
                        colorSqX = sqX; colorSqY = sqY; colorSqW = sqW; colorSqH = sqH;
                        activeSliderId = "hsb_sq:" + target;
                        applyColorSquare(target, mx, my);
                        return true;
                    }
                    if (mx >= hueX && mx <= hueX + hueW && my >= hueY - 3 && my <= hueY + hueH + 3) {
                        g.playClickSound();
                        colorHueX = hueX; colorHueW = hueW;
                        activeSliderId = "hsb_hue:" + target;
                        applyColorHue(target, mx);
                        return true;
                    }
                }
                if (drawBtn(g, "ccpy_" + target, x + w - 110, y + 5, 38, 14, 3, "Copy", 0xFF1E1E28, ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                    g.setClipboardText(hex.toUpperCase()); return true;
                }
                if (drawBtn(g, "cpst_" + target, x + w - 68, y + 5, 40, 14, 3, "Paste", 0xFF1E1E28, ClientState.UI_TEXT_MUTED, false, mx, my, click)) {
                    String clip = g.clipboardText();
                    if (clip != null) {
                        String cHex = clip.trim().replace("#", "");
                        if (cHex.length() == 6) {
                            try { Integer.parseInt(cHex, 16); colorHueCache.remove(target); writeColorTarget(target, "#" + cHex.toLowerCase()); } catch (Exception ignored) {}
                        }
                    }
                    return true;
                }
                int swStartX = sqX + sqW + 14, sx = swStartX, sy = y + 32;
                int perRow = Math.max(4, (x + w - 14 - swStartX) / 20);
                for (int i = 0; i < SWATCHES.length; i++) {
                    int swCol = ClientState.parseHexColor(SWATCHES[i], 0xFFFFFFFF); boolean sel = SWATCHES[i].equalsIgnoreCase(hex);
                    if (!click) { if (sel) g.drawCircleFilled(sx, sy, 7, accent); g.drawCircleFilled(sx, sy, 5, swCol); }
                    else if (mx >= sx - 6 && mx <= sx + 6 && my >= sy - 6 && my <= sy + 6) { g.playClickSound(); colorHueCache.remove(target); writeColorTarget(target, SWATCHES[i]); return true; }
                    if ((i + 1) % perRow == 0) { sx = swStartX; sy += 22; } else sx += 20;
                }
                return false;
            }
        };
    }
    private SettingRow xhairPreviewRow() {
        return new SettingRow() {
            @Override public int height() { return 62; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                if (click) return false;
                ClientConfig cfg = ClientConfig.get(); int halfW = (w - 8) / 2;
                String baseStyle = cfg.getString("pvp_xhair_style", "classic"), rawTgtStyle = cfg.getString("pvp_xhair_target_style", "same");
                int sz = (int) Math.round(cfg.getDouble("pvp_xhair_size", 6)), gap = (int) Math.round(cfg.getDouble("pvp_xhair_gap", 2)), thick = Math.max(1, Math.min(3, (int) Math.round(cfg.getDouble("pvp_xhair_thick", 1))));
                int baseCol = ClientState.parseHexColor(cfg.getString("pvp_xhair_color", "#ffffff"), 0xFFFFFFFF), tgtCol = ClientState.parseHexColor(cfg.getString("pvp_xhair_target_color", "#ef4444"), 0xFFEF4444);
                boolean tgtUseOwnCustom = "custom".equalsIgnoreCase(rawTgtStyle); String tgtStyle = "same".equalsIgnoreCase(rawTgtStyle) ? baseStyle : rawTgtStyle;
                for (int i = 0; i < 2; i++) {
                    int bx = x + i * (halfW + 8); g.drawGlassCard(bx, y, halfW, 62, menuRad, 0xFF14141B, ClientState.UI_BORDER); g.text(i == 0 ? "DEFAULT" : "PLAYER IN VIEW", bx + 10, y + 6, ClientState.UI_TEXT_MUTED, false);
                    String st = i == 0 ? baseStyle : tgtStyle; if (!"vanilla".equalsIgnoreCase(st)) SharedHudRenderer.drawCrosshairShape(g, bx + halfW / 2, y + 36, st, sz, gap, thick, i == 0 ? baseCol : tgtCol, i == 1 && tgtUseOwnCustom); else g.text("Vanilla", bx + halfW / 2 - 14, y + 32, ClientState.UI_TEXT_DIM, false);
                }
                return false;
            }
        };
    }
    private SettingRow xhairPixelEditorRow() {
        return new SettingRow() {
            @Override public int height() { return 174; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                ClientConfig cfg = ClientConfig.get(); int n = SharedHudRenderer.XHAIR_GRID_SIZE; String optKey = editingTargetPixels ? "pvp_xhair_target_custom_pixels" : "pvp_xhair_custom_pixels";
                String pixels = normalizePixelGrid(cfg.getString(optKey, editingTargetPixels ? SharedHudRenderer.DEFAULT_TARGET_CUSTOM_PIXELS : SharedHudRenderer.DEFAULT_CUSTOM_PIXELS), n);
                int drawCol = ClientState.parseHexColor(cfg.getString(editingTargetPixels ? "pvp_xhair_target_color" : "pvp_xhair_color", editingTargetPixels ? "#ef4444" : "#ffffff"), editingTargetPixels ? 0xFFEF4444 : 0xFFFFFFFF);
                int cell = 10, gx = x + 12, gy = y + 19, gridPx = n * cell;
                if (!click) {
                    g.drawGlassCard(x, y, w, 174, menuRad, 0xFF14141B, ClientState.UI_BORDER); g.text("Custom Pixel Crosshair (15x15)", x + 12, y + 6, ClientState.UI_TEXT, false); g.drawRoundedRect(gx - 1, gy - 1, gridPx + 2, gridPx + 2, 4, ClientState.UI_BORDER);
                    for (int r = 0; r < n; r++) for (int c = 0; c < n; c++) {
                        int cx0 = gx + c * cell, cy0 = gy + r * cell; boolean on = pixels.charAt(r * n + c) == '1';
                        g.fill(cx0, cy0, cx0 + cell - 1, cy0 + cell - 1, on ? drawCol : ((r == n / 2 && c == n / 2) ? 0xFF2B2B38 : ((r + c) % 2 == 0 ? 0xFF181822 : 0xFF13131A)));
                        if (mx >= cx0 && mx < cx0 + cell && my >= cy0 && my < cy0 + cell) g.drawBorder(cx0, cy0, cell - 1, cell - 1, accent);
                    }
                } else if (mx >= gx && mx < gx + gridPx && my >= gy && my < gy + gridPx) {
                    g.playClickSound(); pxGridX = gx; pxGridY = gy; int col = (mx - gx) / cell, row = (my - gy) / cell; char[] arr = pixels.toCharArray(); pxPaintVal = arr[row * n + col] != '1'; activeSliderId = "px_paint"; paintCrosshairCell(arr, n, row, col, pxPaintVal ? '1' : '0'); cfg.setOption(optKey, new String(arr)); return true;
                }
                int rx = gx + gridPx + 14, bw = Math.min(136, Math.max(90, w - (rx - x) - 12)), halfBw = (bw - 4) / 2, rBtn = Math.max(2, menuRad / 2);
                if (drawBtn(g, "px_mode", rx, gy, bw, 20, rBtn, editingTargetPixels ? "Edit: IN VIEW" : "Edit: DEFAULT", editingTargetPixels ? 0xFF7F1D1D : ClientState.withAlpha(accent, 45), ClientState.UI_TEXT, false, mx, my, click)) { editingTargetPixels = !editingTargetPixels; return true; }
                if (drawBtn(g, "px_mx", rx, gy + 24, halfBw, 18, rBtn, "MirX:" + (pixelMirrorX ? "ON" : "OFF"), pixelMirrorX ? ClientState.withAlpha(accent, 42) : 0xFF1A1A24, ClientState.UI_TEXT, false, mx, my, click)) { pixelMirrorX = !pixelMirrorX; return true; }
                if (drawBtn(g, "px_my", rx + halfBw + 4, gy + 24, bw - halfBw - 4, 18, rBtn, "MirY:" + (pixelMirrorY ? "ON" : "OFF"), pixelMirrorY ? ClientState.withAlpha(accent, 42) : 0xFF1A1A24, ClientState.UI_TEXT, false, mx, my, click)) { pixelMirrorY = !pixelMirrorY; return true; }
                if (drawBtn(g, "px_inv", rx, gy + 46, halfBw, 18, rBtn, "Invert", 0xFF1A1A24, ClientState.UI_TEXT_MUTED, false, mx, my, click)) { char[] arr = pixels.toCharArray(); for (int i = 0; i < arr.length; i++) arr[i] = (arr[i] == '1') ? '0' : '1'; cfg.setOption(optKey, new String(arr)); return true; }
                if (drawBtn(g, "px_clr", rx + halfBw + 4, gy + 46, bw - halfBw - 4, 18, rBtn, "Clear", 0xFF3B1A1E, ClientState.UI_TEXT, false, mx, my, click)) { char[] arr = new char[n * n]; Arrays.fill(arr, '0'); cfg.setOption(optKey, new String(arr)); return true; }
                if (drawBtn(g, "px_pre1", rx, gy + 68, bw, 18, rBtn, "Preset: Cross", 0xFF1A1A24, ClientState.UI_TEXT_MUTED, false, mx, my, click)) { cfg.setOption(optKey, SharedHudRenderer.DEFAULT_CUSTOM_PIXELS); return true; }
                if (drawBtn(g, "px_pre2", rx, gy + 90, bw, 18, rBtn, "Preset: Dot-X", 0xFF1A1A24, ClientState.UI_TEXT_MUTED, false, mx, my, click)) { cfg.setOption(optKey, SharedHudRenderer.DEFAULT_TARGET_CUSTOM_PIXELS); return true; }
                if (drawBtn(g, "px_use", rx, gy + 112, bw, 20, rBtn, editingTargetPixels ? "Use for In-View" : "Use for Default", accent, accentFg, true, mx, my, click)) { cfg.setOption(editingTargetPixels ? "pvp_xhair_target_style" : "pvp_xhair_style", "custom"); return true; }
                if (!click) { String activeSt = cfg.getString(editingTargetPixels ? "pvp_xhair_target_style" : "pvp_xhair_style", editingTargetPixels ? "same" : "classic"); g.text("Active: " + activeSt.toUpperCase(), rx, gy + 138, "custom".equalsIgnoreCase(activeSt) ? accent : ClientState.UI_TEXT_DIM, false); }
                return false;
            }
        };
    }
        private void paintCrosshairCell(char[] arr, int n, int row, int col, char nv) {
        if (row < 0 || row >= n || col < 0 || col >= n) return;
        arr[row * n + col] = nv;
        if (pixelMirrorX) arr[row * n + (n - 1 - col)] = nv;
        if (pixelMirrorY) arr[(n - 1 - row) * n + col] = nv;
        if (pixelMirrorX && pixelMirrorY) arr[(n - 1 - row) * n + (n - 1 - col)] = nv;
    }

    private void applyCrosshairPaintDrag(int mx, int my) {
        int n = SharedHudRenderer.XHAIR_GRID_SIZE, cell = 10;
        if (mx < pxGridX || mx >= pxGridX + n * cell || my < pxGridY || my >= pxGridY + n * cell) return;
        String optKey = editingTargetPixels ? "pvp_xhair_target_custom_pixels" : "pvp_xhair_custom_pixels";
        String pixels = normalizePixelGrid(ClientConfig.get().getString(optKey, editingTargetPixels ? SharedHudRenderer.DEFAULT_TARGET_CUSTOM_PIXELS : SharedHudRenderer.DEFAULT_CUSTOM_PIXELS), n);
        char[] arr = pixels.toCharArray();
        paintCrosshairCell(arr, n, (my - pxGridY) / cell, (mx - pxGridX) / cell, pxPaintVal ? '1' : '0');
        ClientConfig.get().setOption(optKey, new String(arr));
    }

    private String normalizePixelGrid(String raw, int n) { int len = n * n; char[] out = new char[len]; Arrays.fill(out, '0'); if (raw != null) { int copy = Math.min(len, raw.length()); for (int i = 0; i < copy; i++) if (raw.charAt(i) == '1') out[i] = '1'; } return new String(out); }

    private SettingRow seedInputRow() {
        return new SettingRow() {
            @Override public int height() { return 48; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                ClientConfig cfg = ClientConfig.get();
                String curSeed = seedInputFocused ? seedInput : cfg.getWorldSeed(ClientState.getCurrentWorldKey());
                if (!click) {
                    g.drawGlassCard(x, y, w, 48, menuRad, 0xFF14141B, seedInputFocused ? accent : ClientState.UI_BORDER);
                    g.text("World Seed (" + ClientState.getActiveSeedMode() + ")", x + 12, y + 6, ClientState.UI_TEXT, false);
                }
                int iy = y + 20, inW = w - 122;
                boolean inHov = mx >= x + 12 && mx <= x + 12 + inW && my >= iy && my <= iy + 20;
                if (!click) {
                    inputGlow.drawInputBox(g, "seed_in", x + 12, iy, inW, 20, 5, seedInputFocused, accent, frameDt);
                    String disp = curSeed.isEmpty() ? (seedInputFocused ? "_" : "Optional: type seed (blank = scanned / auto SP)...") : (curSeed + (seedInputFocused ? "_" : ""));
                    g.text(trimToWidth(g, disp, inW - 12), x + 18, iy + 6, curSeed.isEmpty() && !seedInputFocused ? ClientState.UI_TEXT_DIM : ClientState.UI_TEXT, false);
                } else if (inHov) {
                    g.playClickSound(); clearAllTextFocus(); seedInputFocused = true; seedInput = cfg.getWorldSeed(ClientState.getCurrentWorldKey()); return true;
                } else if (mx < x || mx > x + w || my < y || my > y + 48) {
                    seedInputFocused = false;
                }
                if (drawBtn(g, "seed_paste", x + 16 + inW, iy, 46, 20, 4, "Paste", 0xFF1E1E28, ClientState.UI_TEXT, false, mx, my, click)) {
                    String clip = g.clipboardText();
                    if (clip != null) { seedInput = clip.trim(); cfg.setWorldSeed(ClientState.getCurrentWorldKey(), seedInput); }
                    return true;
                }
                if (drawBtn(g, "seed_clr", x + 66 + inW, iy, 44, 20, 4, "Clear", 0xFF3B1A1E, 0xFFFFFFFF, false, mx, my, click)) {
                    seedInput = ""; seedInputFocused = false; cfg.setWorldSeed(ClientState.getCurrentWorldKey(), ""); return true;
                }
                return false;
            }
        };
    }

    private SettingRow accentRow(final String label) {
        return new SettingRow() {
            @Override public int height() { return 46; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                String cur = ClientConfig.get().getString("ui_accent", "white");
                if (!click) { g.drawGlassCard(x, y, w, 46, menuRad, ClientState.getThemeCardBg(), ClientState.getThemeBorder()); g.text(label, x + 12, y + 7, ClientState.UI_TEXT, false); }
                int bx = x + 18, by = y + 28;
                int[] cols = {0xFFFFFFFF, 0xFFFF3333, 0xFF22D3EE, 0xFF10B981, 0xFFA855F7, 0xFFF59E0B, 0xFF84CC16, 0xFFF43F5E, 0xFF3B82F6, 0xFF2DD4BF, 0xFFFACC15, ClientState.parseHexColor(ClientConfig.get().getString("ui_accent_custom", "#ff3333"), 0xFFFF3333)};
                for (int i = 0; i < ACCENTS.length; i++) {
                    boolean sel = ACCENTS[i][0].equals(cur);
                    if (!click) { if (sel) g.drawCircleFilled(bx, by, 8, 0x66FFFFFF); g.drawCircleFilled(bx, by, 6, cols[i]); if (sel) g.drawCircleFilled(bx, by, 2, 0xFF09090B); }
                    else if (mx >= bx - 8 && mx <= bx + 8 && my >= by - 8 && my <= by + 8) { g.playClickSound(); ClientConfig.get().setOption("ui_accent", ACCENTS[i][0]); return true; }
                    bx += 19;
                }
                return false;
            }
        };
    }
    private static String resolveActionBtnText(String actId) {
        if ("wp_add".equals(actId)) return "Add";
        if ("homescreen_cfg".equals(actId) || "pausescreen_cfg".equals(actId) || "open_worldmap".equals(actId) || "music_open_dir".equals(actId)) return "Open";
        if ("struct_all_on".equals(actId)) return "All ON";
        if ("struct_all_off".equals(actId)) return "All OFF";
        if ("clear_map_cache".equals(actId)) return "Clear";
        if ("prof_export".equals(actId) || "sky_export".equals(actId)) return "Copy";
        if ("prof_import".equals(actId) || "sky_import".equals(actId)) return "Paste";
        if ("music_reload_lyrics".equals(actId)) return "Sync";
        if (actId != null && actId.startsWith("music_track:")) return "Play";
        if (actId != null && actId.startsWith("bob_pre_")) return "Apply";
        return "Run";
    }

    private SettingRow actionRow(final String label, final String desc, final String actId) {
        return new SettingRow() {
            @Override public int height() { return 36; }
            @Override public boolean renderOrHandle(UiBridge.UiDraw g, int x, int y, int w, int mx, int my, boolean click, int accent, int accentFg, int menuRad) {
                if (!click) { g.drawGlassCard(x, y, w, 36, menuRad, ClientState.getThemeCardBg(), ClientState.getThemeBorder()); g.text(label, x + 12, y + 8, ClientState.UI_TEXT, false); g.text(desc, x + 12, y + 20, ClientState.UI_TEXT_DIM, false); }
                boolean prim = "wp_add".equals(actId) || "homescreen_cfg".equals(actId) || "pausescreen_cfg".equals(actId) || "open_worldmap".equals(actId) || "struct_all_on".equals(actId) || actId.startsWith("bob_pre_");
                String bTxt = resolveActionBtnText(actId);
                if (drawBtn(g, "act_" + actId, x + w - 74, y + 8, 64, 20, Math.max(2, menuRad / 2), bTxt, prim ? accent : 0xFF3B1A1E, prim ? accentFg : ClientState.UI_TEXT, prim, mx, my, click)) {
                    if ("wp_add".equals(actId)) ClientConfig.get().addWaypointAt("WP #" + (ClientConfig.get().waypoints.size() + 1), ClientState.getPlayerX(), ClientState.getPlayerY(), ClientState.getPlayerZ(), ClientState.getPlayerDim(), ClientState.getCurrentWorldKey());
                    else if ("homescreen_cfg".equals(actId)) { activeMenu = "title_screen"; clearSubEdits(); resetScroll(); }
                    else if ("pausescreen_cfg".equals(actId)) { activeMenu = "pause_screen"; clearSubEdits(); resetScroll(); }
                    else if ("open_worldmap".equals(actId)) { if (hostActions != null) hostActions.openWorldMap(); }
                    else if ("struct_all_on".equals(actId)) ClientConfig.get().setAllStructureFilters(true);
                    else if ("struct_all_off".equals(actId)) ClientConfig.get().setAllStructureFilters(false);
                    else if ("clear_map_cache".equals(actId)) ClientState.markMapCacheDirty();
                    else if ("prof_export".equals(actId)) { if (uiHostBridge != null) uiHostBridge.setClipboardText(ClientConfig.get().exportProfileCode()); }
                    else if ("prof_import".equals(actId)) { if (uiHostBridge != null) ClientConfig.get().importProfileCode(uiHostBridge.clipboardText()); }
                    else if ("bob_pre_subtle".equals(actId)) { ClientConfig c = ClientConfig.get(); c.setOption("vis_min_bobbing", Boolean.TRUE); c.setOption("vis_bob_camera", Double.valueOf(0.0)); c.setOption("vis_bob_hand", Double.valueOf(0.50)); c.setOption("vis_bob_no_tilt", Boolean.TRUE); }
                    else if ("bob_pre_zero".equals(actId)) { ClientConfig c = ClientConfig.get(); c.setOption("vis_min_bobbing", Boolean.TRUE); c.setOption("vis_bob_camera", Double.valueOf(0.0)); c.setOption("vis_bob_hand", Double.valueOf(0.0)); c.setOption("vis_bob_no_tilt", Boolean.TRUE); }
                    else if ("inv_pre_075".equals(actId)) { ClientConfig.get().setOption("ui_inv_scale_enabled", Boolean.TRUE); ClientConfig.get().setOption("ui_inventory_scale", Double.valueOf(0.75)); }
                    else if ("inv_pre_085".equals(actId)) { ClientConfig.get().setOption("ui_inv_scale_enabled", Boolean.TRUE); ClientConfig.get().setOption("ui_inventory_scale", Double.valueOf(0.85)); }
                    else if ("inv_pre_100".equals(actId)) { ClientConfig.get().setOption("ui_inv_scale_enabled", Boolean.TRUE); ClientConfig.get().setOption("ui_inventory_scale", Double.valueOf(1.00)); }
                    else if ("inv_pre_115".equals(actId)) { ClientConfig.get().setOption("ui_inv_scale_enabled", Boolean.TRUE); ClientConfig.get().setOption("ui_inventory_scale", Double.valueOf(1.15)); }
                    else if ("test_hit_sound".equals(actId)) { if (uiHostBridge != null) uiHostBridge.playHitSoundPreview(); }
                    else if ("test_kill_fx".equals(actId)) { killPrevTriggerMs = System.currentTimeMillis(); if (uiHostBridge != null) uiHostBridge.playKillFxPreview(); }
                    else if ("kd_reset".equals(actId)) ClientState.resetKd();
                    else if ("reset_layout".equals(actId)) ClientConfig.get().resetLayout();
                    else if ("reset_title".equals(actId)) { ClientConfig.get().resetTitleLayout(); ClientConfig.get().save(); }
                    else if ("reset_pause".equals(actId)) { ClientConfig.get().resetPauseLayout(); ClientConfig.get().save(); }
                    else if ("reset_all".equals(actId)) ClientConfig.get().resetAll();
                    else if ("sw_toggle".equals(actId)) ClientState.toggleStopwatch();
                    else if ("sw_reset".equals(actId)) ClientState.resetStopwatch();
                    else if ("cd_60".equals(actId)) ClientState.startCountdown(60);
                    else if ("chat_pos_reset".equals(actId)) ClientConfig.get().resetModule("chat_box");
                    else if ("sky_open_dir".equals(actId)) { if (uiHostBridge != null) uiHostBridge.openSkyboxesFolder(); }
                    else if ("sky_export".equals(actId)) { if (uiHostBridge != null) uiHostBridge.setClipboardText(ClientConfig.get().exportSkyboxCode()); }
                    else if ("sky_import".equals(actId)) { if (uiHostBridge != null) ClientConfig.get().importSkyboxCode(uiHostBridge.clipboardText()); }
                    else if ("music_open_dir".equals(actId)) { if (uiHostBridge != null) uiHostBridge.musicOpenFolder(); }
                    else if ("music_reload_lyrics".equals(actId)) { if (uiHostBridge != null) uiHostBridge.musicReloadLyrics(); }
                    else if (actId.startsWith("music_track:")) { if (uiHostBridge != null) uiHostBridge.musicPlayLocalTrack(actId.substring(12)); }
                    return true;
                }
                return false;
            }
        };
    }

    private double readSliderValue(String key) {
        ClientConfig cfg = ClientConfig.get();
        if ("title_bg_dim".equals(key)) return cfg.getDouble("title_bg_dim", 0.18);
        if ("title_bg_speed".equals(key)) return cfg.getDouble("title_bg_speed", 1.0);
        if ("title_bg_blur".equals(key)) return cfg.getDouble("title_bg_blur", 0.0);
        if ("ui_pause_bg_dim".equals(key)) return cfg.getDouble("ui_pause_bg_dim", 0.55);
        if ("vis_bob_camera".equals(key)) return cfg.getDouble("vis_bob_camera", 0.0);
        if ("vis_bob_hand".equals(key)) return cfg.getDouble("vis_bob_hand", 0.50);
        if (key.startsWith("wp_rad:")) { ClientConfig.Waypoint wp = findWaypoint(key.substring(7)); return wp != null ? wp.borderRadius : 6; }
        if (key.startsWith("tw_") || key.startsWith("pw_")) {
            Map<String, ClientConfig.TitleWidget> map = key.startsWith("pw_") ? cfg.pauseWidgets : cfg.titleWidgets;
            ClientConfig.TitleWidget tw = map.get(key.substring(key.indexOf(':') + 1)); if (tw == null) return 0;
            String k = key.substring(3);
            if (k.startsWith("scale:")) return tw.scale; if (k.startsWith("x:")) return tw.x; if (k.startsWith("y:")) return tw.y;
            if (k.startsWith("rad:")) return tw.borderRadius; if (k.startsWith("opac:")) return tw.opacity;
            if (k.startsWith("topac:")) return tw.textOpacity; if (k.startsWith("bw:")) return tw.borderWidth;
        }
        if ("wp_scale".equals(key)) return cfg.getDouble("wp_scale", 1.0);
        if (key.startsWith("wp_scale:")) { ClientConfig.Waypoint wp = findWaypoint(key.substring(9)); return wp != null ? wp.scale : 1.0; }
        if ("minimap_size".equals(key)) return cfg.getDouble("minimap_size", 96.0);
        if ("minimap_zoom".equals(key)) return cfg.getDouble("minimap_zoom", 1.0);
        if ("global_hud_rounding".equals(key)) return cfg.getDouble("global_hud_rounding", -1.0);
        if ("global_hud_opacity".equals(key)) return cfg.getDouble("global_hud_opacity", -1.0);
        if ("ui_menu_scale".equals(key)) return cfg.getDouble("ui_menu_scale", 1.0);
        if ("ui_pause_scale".equals(key)) return cfg.getDouble("ui_pause_scale", 1.0);
        if ("ui_inventory_scale".equals(key)) return cfg.getDouble("ui_inventory_scale", 1.0);
        if ("vis_nametags_scale".equals(key)) return cfg.getDouble("vis_nametags_scale", 1.0);
        if ("vis_nametags_bg_opacity".equals(key)) return cfg.getDouble("vis_nametags_bg_opacity", 0.78);
        if ("vis_nametags_rounding".equals(key)) return cfg.getDouble("vis_nametags_rounding", 5.0);
        if ("compass_bar_width".equals(key)) return cfg.getDouble("compass_bar_width", 180.0);
        if ("boss_scale".equals(key)) return cfg.getDouble("boss_scale", 1.0);
        if ("boss_y_offset".equals(key)) return cfg.getDouble("boss_y_offset", 0.0);
        if ("actionbar_scale".equals(key)) return cfg.getDouble("actionbar_scale", 1.0);
        if ("actionbar_y_offset".equals(key)) return cfg.getDouble("actionbar_y_offset", 0.0);
        if ("ui_menu_rounding".equals(key)) return cfg.getDouble("ui_menu_rounding", 10.0);
        if ("ui_card_width".equals(key)) return cfg.getDouble("ui_card_width", 138);
        if ("ui_anim_speed".equals(key)) return cfg.getDouble("ui_anim_speed", 1.0);
        if ("ui_scroll_blur_strength".equals(key)) return cfg.getDouble("ui_scroll_blur_strength", 0.65);
        if ("ui_menu_tint_strength".equals(key)) return cfg.getDouble("ui_menu_tint_strength", 0.0);
        if ("ui_menu_backdrop_dim".equals(key)) return cfg.getDouble("ui_menu_backdrop_dim", 0.42);
        if ("ui_menu_opacity".equals(key)) return cfg.getDouble("ui_menu_opacity", 0.90);
        if (key.startsWith("sky_")) {
            double def = 1.0;
            if ("sky_star_density".equals(key)) def = 1.60;
            else if ("sky_star_size".equals(key)) def = 1.15;
            else if ("sky_star_brightness".equals(key)) def = 1.35;
            else if ("sky_star_twinkle_speed".equals(key)) def = 1.20;
            else if ("sky_star_twinkle_depth".equals(key)) def = 0.55;
            else if ("sky_day_star_alpha".equals(key)) def = 0.35;
            else if ("sky_sunset_intensity".equals(key)) def = 1.15;
            else if ("sky_sunset_spread".equals(key)) def = 1.10;
            else if ("sky_dome_grad".equals(key)) def = 0.75;
            else if ("sky_horizon_blend".equals(key)) def = 0.85;
            else if ("sky_rain_dim_override".equals(key)) def = 0.50;
            else if ("sky_chroma_speed".equals(key)) def = 0.80;
            else if ("sky_galaxy_alpha".equals(key)) def = 0.42;
            else if ("sky_planet_scale".equals(key)) def = 1.15;
            else if ("sky_planet_alpha".equals(key)) def = 0.92;
            else if ("sky_galaxy_tilt".equals(key)) def = 38.0;
            else if ("sky_shooting_len".equals(key)) def = 1.20;
            else if ("sky_sun_scale".equals(key)) def = 1.15;
            else if ("sky_sun_halo".equals(key)) def = 0.55;
            else if ("sky_moon_scale".equals(key)) def = 1.20;
            else if ("sky_moon_halo".equals(key)) def = 0.45;
            else if ("sky_aurora_alpha".equals(key)) def = 0.55;
            else if ("sky_aurora_height".equals(key)) def = 0.45;
            else if ("sky_aurora_waves".equals(key)) def = 1.20;
            else if ("sky_img_alpha".equals(key)) def = 0.85;
            else if ("sky_img_speed".equals(key)) def = 0.25;
            else if ("sky_img_tilt".equals(key)) def = 0.0;
            return cfg.getDouble(key, def);
        }
        if ("wheel_scale".equals(key)) return cfg.getDouble("wheel_scale", 1.0);
        if ("wheel_bg_opacity".equals(key)) return cfg.getDouble("wheel_bg_opacity", 0.90);
        if ("wheel_rounding".equals(key)) return cfg.getDouble("wheel_rounding", 7.0);
        if ("wheel_deadzone".equals(key)) return cfg.getDouble("wheel_deadzone", 22.0);
        if ("wheel_anim_speed".equals(key)) return cfg.getDouble("wheel_anim_speed", 1.2);
        if ("dmg_scale".equals(key)) return cfg.getDouble("dmg_scale", 1.0);
        if ("dmg_duration".equals(key)) return cfg.getDouble("dmg_duration", 1.2);
        if ("dmg_max_dist".equals(key)) return cfg.getDouble("dmg_max_dist", 32.0);
        if ("music_volume".equals(key)) return cfg.getDouble("music_volume", 0.80);
        if ("music_viz_bars".equals(key)) return cfg.getDouble("music_viz_bars", 20.0);
        if ("lyrics_time_offset".equals(key)) return cfg.getDouble("lyrics_time_offset", 0.0);
        if ("wheel_radius".equals(key)) return cfg.getDouble("wheel_radius", 106.0);
        if ("wheel_dim".equals(key)) return cfg.getDouble("wheel_dim", 0.45);
        if ("amb_cloud_layers".equals(key)) return cfg.getDouble("amb_cloud_layers", 3.0);
        if ("amb_cloud_base_y".equals(key)) return cfg.getDouble("amb_cloud_base_y", 148.0);
        if ("amb_cloud_spacing".equals(key)) return cfg.getDouble("amb_cloud_spacing", 22.0);
        if ("amb_cloud_thickness".equals(key)) return cfg.getDouble("amb_cloud_thickness", 4.0);
        if ("amb_cloud_opacity".equals(key)) return cfg.getDouble("amb_cloud_opacity", 0.78);
        if (key.startsWith("amb_")) return cfg.getDouble(key, "amb_bird_count".equals(key) ? 14.0 : ("amb_leaf_density".equals(key) ? 1.2 : 1.0));
        if ("util_fullbright_level".equals(key)) return cfg.getDouble("util_fullbright_level", 12.0);
        if ("xhair_pixel_scale".equals(key)) return cfg.getDouble("pvp_xhair_pixel_scale", 1);
        if ("xhair_size".equals(key)) return cfg.getDouble("pvp_xhair_size", 6);
        if ("xhair_gap".equals(key)) return cfg.getDouble("pvp_xhair_gap", 2);
        if ("xhair_thick".equals(key)) return cfg.getDouble("pvp_xhair_thick", 1);
        if ("xhair_range".equals(key)) return cfg.getDouble("pvp_xhair_target_range", 12);
        if ("zoom_fac".equals(key)) return cfg.getDouble("cam_zoom_fac", 4);
        if ("cam_fov_factor".equals(key)) return cfg.getDouble("cam_fov_factor", 1.0);
        if ("pvp_hurtcam_factor".equals(key)) return cfg.getDouble("pvp_hurtcam_factor", 1.0);
        if ("fire_offset".equals(key)) return cfg.getDouble("pvp_low_fire_offset", -0.32);
        if ("pvp_low_shield_scale".equals(key)) return cfg.getDouble("pvp_low_shield_scale", 0.85);
        if ("pvp_low_shield_y".equals(key)) return cfg.getDouble("pvp_low_shield_y", -0.22);
        if ("pvp_low_shield_x".equals(key)) return cfg.getDouble("pvp_low_shield_x", 0.0);
        if ("pvp_hit_color_alpha".equals(key)) return cfg.getDouble("pvp_hit_color_alpha", 0.55);
        if ("pvp_hit_sound_vol".equals(key)) return cfg.getDouble("pvp_hit_sound_vol", 0.70);
        if ("pvp_kill_sound_vol".equals(key)) return cfg.getDouble("pvp_kill_sound_vol", 0.85);
        if ("pvp_kill_effect_intensity".equals(key)) return cfg.getDouble("pvp_kill_effect_intensity", 1.50);
        if ("hb_line_width".equals(key)) return cfg.getDouble("hb_line_width", 2.0);
        if ("hb_max_dist".equals(key)) return cfg.getDouble("hb_max_dist", 48.0);
        if ("hb_fill_alpha".equals(key)) return cfg.getDouble("hb_fill_alpha", 0.12);
        if ("bb_line_width".equals(key)) return cfg.getDouble("bb_line_width", 2.5);
        if ("bb_fill_alpha".equals(key)) return cfg.getDouble("bb_fill_alpha", 0.30);
        if ("bo_line_width".equals(key)) return cfg.getDouble("bo_line_width", 2.0);
        if ("bo_fill_alpha".equals(key)) return cfg.getDouble("bo_fill_alpha", 0.12);
        if ("part_crit_mult".equals(key)) return cfg.getDouble("part_crit_mult", 1);
                if ("pvp_small_totem_scale".equals(key)) return cfg.getDouble("pvp_small_totem_scale", 0.60);
        if ("pvp_totem_part_scale".equals(key)) return cfg.getDouble("pvp_totem_part_scale", 1.0);
        if ("pvp_totem_part_amount".equals(key)) return cfg.getDouble("pvp_totem_part_amount", 1.0);
        if ("reach_timeout_sec".equals(key)) return cfg.getDouble("reach_timeout_sec", 5.0);
        if ("pvp_small_totem_y".equals(key)) return cfg.getDouble("pvp_small_totem_y", -0.12);
        if (key.startsWith("vm_")) return cfg.getDouble(key, key.endsWith("_scale") ? 1.0 : 0.0);
        if (key.startsWith("mod_")) {
            ClientConfig.HudModule m = cfg.hudModules.get(key.substring(key.indexOf(':') + 1)); if (m == null) return 0;
            if (key.startsWith("mod_scale:")) return m.scale; if (key.startsWith("mod_x:")) return m.x; if (key.startsWith("mod_y:")) return m.y;
            if (key.startsWith("mod_w:")) return m.width; if (key.startsWith("mod_h:")) return m.height;
            if (key.startsWith("mod_padx:")) return m.paddingX; if (key.startsWith("mod_pady:")) return m.paddingY; if (key.startsWith("mod_margin:")) return m.margin;
            if (key.startsWith("mod_rad:")) return m.borderRadius; if (key.startsWith("mod_opacity:")) return m.opacity; if (key.startsWith("mod_topac:")) return m.textOpacity;
            if (key.startsWith("mod_bw:")) return m.borderWidth; if (key.startsWith("mod_cspeed:")) return m.chromaSpeed;
            if (key.startsWith("mod_csat:")) return m.chromaSat; if (key.startsWith("mod_cang:")) return m.chromaAngle; if (key.startsWith("mod_lspace:")) return m.letterSpacing;
        }
        return 0;
    }

    private void applySliderValue(String key, int mx) { applySliderValue(key, mx, false); }
    private void applySliderValue(String key, int mx, boolean liveOnly) {
        double pct = Math.max(0.0, Math.min(1.0, (mx - sliderX) / (double) Math.max(1, sliderW)));
        double snapped = Math.max(sliderMin, Math.min(sliderMax, Math.round((sliderMin + pct * (sliderMax - sliderMin)) / sliderStep) * sliderStep));
        ClientConfig cfg = ClientConfig.get();
        String optKey = null; Object optVal = null;
        if ("title_bg_dim".equals(key)) { optKey = "title_bg_dim"; optVal = Double.valueOf(Math.round(snapped * 100.0) / 100.0); }
        else if ("title_bg_speed".equals(key)) { optKey = "title_bg_speed"; optVal = Double.valueOf(Math.round(snapped * 10.0) / 10.0); }
        else if ("title_bg_blur".equals(key)) { optKey = "title_bg_blur"; optVal = Double.valueOf(Math.round(snapped * 100.0) / 100.0); }
        else if ("title_bg_fov".equals(key) || "title_bg_pitch".equals(key)) { optKey = key; optVal = Double.valueOf(Math.round(snapped)); }
        else if (key.startsWith("bg_ow_") || key.startsWith("bg_nether_") || key.startsWith("bg_end_")) { optKey = key; optVal = Double.valueOf(Math.round(snapped * 100.0) / 100.0); }
        else if ("ui_pause_bg_dim".equals(key)) { optKey = "ui_pause_bg_dim"; optVal = Double.valueOf(Math.round(snapped * 100.0) / 100.0); }
        else if ("vis_bob_camera".equals(key) || "vis_bob_hand".equals(key)) { optKey = key; optVal = Double.valueOf(Math.round(snapped * 100.0) / 100.0); }
        else if (key.startsWith("wp_rad:")) { ClientConfig.Waypoint wp = findWaypoint(key.substring(7)); if (wp != null) { wp.borderRadius = (int) Math.round(snapped); if (!liveOnly) cfg.save(); } }
        else if (key.startsWith("tw_") || key.startsWith("pw_")) {
            Map<String, ClientConfig.TitleWidget> map = key.startsWith("pw_") ? cfg.pauseWidgets : cfg.titleWidgets;
            ClientConfig.TitleWidget tw = map.get(key.substring(key.indexOf(':') + 1));
            if (tw != null) {
                int iv = (int) Math.round(snapped);
                String k = key.substring(3);
                if (k.startsWith("scale:")) tw.scale = snapped; else if (k.startsWith("x:")) tw.x = snapped; else if (k.startsWith("y:")) tw.y = snapped;
                else if (k.startsWith("rad:")) tw.borderRadius = iv; else if (k.startsWith("opac:")) tw.opacity = snapped;
                else if (k.startsWith("topac:")) tw.textOpacity = snapped; else if (k.startsWith("bw:")) tw.borderWidth = iv;
                if (!liveOnly) cfg.save();
            }
        } else if ("wp_scale".equals(key)) { optKey = "wp_scale"; optVal = Double.valueOf(Math.round(snapped * 100.0) / 100.0); }
        else if (key.startsWith("wp_scale:")) { ClientConfig.Waypoint wp = findWaypoint(key.substring(9)); if (wp != null) { wp.scale = Math.round(snapped * 100.0) / 100.0; if (!liveOnly) cfg.save(); } }
        else if ("minimap_size".equals(key)) { optKey = "minimap_size"; optVal = Integer.valueOf((int) Math.round(snapped)); }
        else if ("minimap_zoom".equals(key)) { optKey = "minimap_zoom"; optVal = Double.valueOf(Math.round(snapped * 100.0) / 100.0); }
        else if ("global_hud_rounding".equals(key)) { optKey = "global_hud_rounding"; optVal = Integer.valueOf(snapped < 0 ? -1 : (int) Math.round(snapped)); }
        else if ("global_hud_opacity".equals(key)) { optKey = "global_hud_opacity"; optVal = Double.valueOf(snapped < 0 ? -1.0 : Math.round(snapped * 100.0) / 100.0); }
        else if ("ui_menu_scale".equals(key) || "ui_pause_scale".equals(key) || "ui_inventory_scale".equals(key)) { optKey = key; optVal = Double.valueOf(Math.round(snapped * 100.0) / 100.0); }
        else if ("ui_menu_rounding".equals(key) || "ui_card_width".equals(key)) { optKey = key; optVal = Integer.valueOf((int) Math.round(snapped)); }
        else if ("ui_anim_speed".equals(key)) { optKey = key; optVal = Double.valueOf(Math.round(snapped * 10.0) / 10.0); }
        else if ("ui_scroll_blur_strength".equals(key) || "ui_menu_tint_strength".equals(key) || "ui_menu_backdrop_dim".equals(key) || "ui_menu_opacity".equals(key)) { optKey = key; optVal = Double.valueOf(Math.round(snapped * 100.0) / 100.0); }
        else if ("vis_nametags_rounding".equals(key) || "wheel_radius".equals(key) || "wheel_rounding".equals(key) || "wheel_deadzone".equals(key) || "dmg_max_dist".equals(key) || "music_viz_bars".equals(key) || "amb_bird_count".equals(key) || "amb_cloud_layers".equals(key) || "amb_cloud_base_y".equals(key) || "amb_cloud_spacing".equals(key)) { optKey = key; optVal = Integer.valueOf((int) Math.round(snapped)); }
        else if ("vis_nametags_scale".equals(key) || "vis_nametags_bg_opacity".equals(key) || "compass_bar_width".equals(key) || "boss_scale".equals(key) || "boss_y_offset".equals(key) || "actionbar_scale".equals(key) || "actionbar_y_offset".equals(key)) { optKey = key; optVal = Double.valueOf(Math.round(snapped * 100.0) / 100.0); }
        else if ("wheel_scale".equals(key) || "wheel_dim".equals(key) || "wheel_bg_opacity".equals(key) || "wheel_anim_speed".equals(key) || "dmg_scale".equals(key) || "dmg_duration".equals(key) || "music_volume".equals(key) || "lyrics_time_offset".equals(key) || key.startsWith("sky_") || key.startsWith("amb_")) { optKey = key; optVal = Double.valueOf(Math.round(snapped * 100.0) / 100.0); }
        else if ("util_fullbright_level".equals(key)) { optKey = key; optVal = Double.valueOf(Math.round(snapped * 10.0) / 10.0); }
        else if ("xhair_pixel_scale".equals(key)) { optKey = "pvp_xhair_pixel_scale"; optVal = Integer.valueOf((int) Math.round(snapped)); }
        else if ("xhair_size".equals(key)) { optKey = "pvp_xhair_size"; optVal = Integer.valueOf((int) Math.round(snapped)); }
        else if ("xhair_gap".equals(key)) { optKey = "pvp_xhair_gap"; optVal = Integer.valueOf((int) Math.round(snapped)); }
        else if ("xhair_thick".equals(key)) { optKey = "pvp_xhair_thick"; optVal = Integer.valueOf((int) Math.round(snapped)); }
        else if ("xhair_range".equals(key)) { optKey = "pvp_xhair_target_range"; optVal = Integer.valueOf((int) Math.round(snapped)); }
        else if ("zoom_fac".equals(key)) { optKey = "cam_zoom_fac"; optVal = Integer.valueOf((int) Math.round(snapped)); }
        else if ("part_crit_mult".equals(key)) { optKey = "part_crit_mult"; optVal = Integer.valueOf((int) Math.round(snapped)); }
        else if ("bo_line_width".equals(key) || "bo_fill_alpha".equals(key)) { optKey = key; optVal = Double.valueOf(Math.round(snapped * 100.0) / 100.0); }
        else if ("fire_offset".equals(key)) { optKey = "pvp_low_fire_offset"; optVal = Double.valueOf(Math.round(snapped * 100.0) / 100.0); }
        else if ("cam_fov_factor".equals(key) || "pvp_hurtcam_factor".equals(key) || key.startsWith("pvp_low_shield_") || "pvp_hit_color_alpha".equals(key) || "pvp_kill_effect_intensity".equals(key) || "pvp_kill_sound_vol".equals(key) || "pvp_hit_sound_vol".equals(key) || key.startsWith("hb_") || key.startsWith("bb_") || key.startsWith("vm_") || key.startsWith("pvp_small_totem_") || key.startsWith("pvp_totem_part_") || "reach_timeout_sec".equals(key)) {
            optKey = key; optVal = Double.valueOf(Math.round(snapped * 100.0) / 100.0);
        } else if (key.startsWith("mod_")) {
            ClientConfig.HudModule m = cfg.hudModules.get(key.substring(key.indexOf(':') + 1));
            if (m != null) {
                int iv = (int) Math.round(snapped);
                if (key.startsWith("mod_scale:")) m.scale = snapped; else if (key.startsWith("mod_x:")) m.x = snapped; else if (key.startsWith("mod_y:")) m.y = snapped;
                else if (key.startsWith("mod_w:")) m.width = iv; else if (key.startsWith("mod_h:")) m.height = iv;
                else if (key.startsWith("mod_padx:")) m.paddingX = iv; else if (key.startsWith("mod_pady:")) m.paddingY = iv; else if (key.startsWith("mod_margin:")) m.margin = iv;
                else if (key.startsWith("mod_rad:")) m.borderRadius = iv; else if (key.startsWith("mod_opacity:")) m.opacity = snapped; else if (key.startsWith("mod_topac:")) m.textOpacity = snapped;
                else if (key.startsWith("mod_bw:")) m.borderWidth = iv; else if (key.startsWith("mod_cspeed:")) m.chromaSpeed = snapped;
                else if (key.startsWith("mod_csat:")) m.chromaSat = snapped; else if (key.startsWith("mod_cang:")) m.chromaAngle = iv; else if (key.startsWith("mod_lspace:")) m.letterSpacing = iv;
            }
        }
        if (optKey != null) {
            if (liveOnly) cfg.setOptionLive(optKey, optVal);
            else cfg.setOption(optKey, optVal);
        }
    }

    private int readColorTarget(String target) {
        if (target.startsWith("wp:")) { ClientConfig.Waypoint wp = findWaypoint(target.substring(3)); return wp != null ? ClientState.parseHexColor(wp.color, 0xFF22D3EE) : 0xFF22D3EE; }
        if (target.startsWith("tw_") || target.startsWith("pw_")) {
            Map<String, ClientConfig.TitleWidget> map = target.startsWith("pw_") ? ClientConfig.get().pauseWidgets : ClientConfig.get().titleWidgets;
            ClientConfig.TitleWidget tw = map.get(target.substring(target.indexOf(':') + 1));
            String k = target.substring(3);
            if (k.startsWith("bg:")) return tw != null ? ClientState.parseHexColor(tw.bgColor, 0xFF121219) : 0xFF121219;
            if (k.startsWith("txt:")) return tw != null ? ClientState.parseHexColor(tw.textColor, 0xFFF4F4F5) : 0xFFF4F4F5;
            if (k.startsWith("brd:")) return tw != null ? ClientState.parseHexColor(tw.borderColor, 0xFF27272A) : 0xFF27272A;
        }
        if (target.startsWith("opt:")) return ClientState.parseHexColor(ClientConfig.get().getString(target.substring(4), "#ffffff"), 0xFFFFFFFF);
        if (target.startsWith("mod_bg:")) { ClientConfig.HudModule m = ClientConfig.get().hudModules.get(target.substring(7)); return m != null ? ClientState.parseHexColor(m.bgColor, 0xFF09090B) : 0xFF09090B; }
        if (target.startsWith("mod_brd2:")) { ClientConfig.HudModule m = ClientConfig.get().hudModules.get(target.substring(9)); return m != null ? ClientState.parseHexColor(m.borderColor2, 0xFFFFFFFF) : 0xFFFFFFFF; }
        if (target.startsWith("mod_brd:")) { ClientConfig.HudModule m = ClientConfig.get().hudModules.get(target.substring(8)); return m != null ? ClientState.parseHexColor(m.borderColor, 0xFF27272A) : 0xFF27272A; }
        if (target.startsWith("mod:")) { ClientConfig.HudModule m = ClientConfig.get().hudModules.get(target.substring(4)); return m != null ? ClientState.parseHexColor(m.color, 0xFFFFFFFF) : 0xFFFFFFFF; }
        return 0xFFFFFFFF;
    }

    private void writeColorTarget(String target, String hex) {
        if (target.startsWith("wp:")) { ClientConfig.Waypoint wp = findWaypoint(target.substring(3)); if (wp != null) { wp.color = hex; ClientConfig.get().save(); } }
        else if (target.startsWith("tw_") || target.startsWith("pw_")) {
            Map<String, ClientConfig.TitleWidget> map = target.startsWith("pw_") ? ClientConfig.get().pauseWidgets : ClientConfig.get().titleWidgets;
            ClientConfig.TitleWidget tw = map.get(target.substring(target.indexOf(':') + 1));
            if (tw != null) {
                String k = target.substring(3);
                if (k.startsWith("bg:")) tw.bgColor = hex;
                else if (k.startsWith("txt:")) { tw.textColor = hex; tw.chroma = false; }
                else if (k.startsWith("brd:")) tw.borderColor = hex;
                ClientConfig.get().save();
            }
        }
        else if (target.startsWith("opt:")) ClientConfig.get().setOption(target.substring(4), hex);
        else if (target.startsWith("mod_bg:")) { ClientConfig.HudModule m = ClientConfig.get().hudModules.get(target.substring(7)); if (m != null) { m.bgColor = hex; ClientConfig.get().save(); } }
        else if (target.startsWith("mod_brd2:")) { ClientConfig.HudModule m = ClientConfig.get().hudModules.get(target.substring(9)); if (m != null) { m.borderColor2 = hex; ClientConfig.get().save(); } }
        else if (target.startsWith("mod_brd:")) { ClientConfig.HudModule m = ClientConfig.get().hudModules.get(target.substring(8)); if (m != null) { m.borderColor = hex; ClientConfig.get().save(); } }
        else if (target.startsWith("mod:")) { ClientConfig.HudModule m = ClientConfig.get().hudModules.get(target.substring(4)); if (m != null) { m.color = hex; m.chroma = false; ClientConfig.get().save(); } }
    }

    private boolean isModEnabled(String id) {
        ClientConfig cfg = ClientConfig.get();
        if ("crosshair".equals(id)) return !"vanilla".equalsIgnoreCase(cfg.getString("pvp_xhair_style", "classic"));
        if ("zoom".equals(id)) return cfg.getBool("cam_zoom", true);
        if ("freelook".equals(id)) return cfg.getBool("util_freelook", true);
        if ("fullbright".equals(id)) return cfg.getBool("util_fullbright", false);
        if ("fov_mod".equals(id)) return !cfg.getBool("cam_fov_dynamic", true) || cfg.getDouble("cam_fov_factor", 1.0) != 1.0 || !cfg.getBool("cam_fov_sprint", true) || !cfg.getBool("cam_fov_bow", true);
        if ("hurtcam".equals(id)) return cfg.getBool("pvp_no_hurtcam", false) || cfg.getDouble("pvp_hurtcam_factor", 1.0) < 0.99;
        if ("view_bobbing".equals(id)) return cfg.getBool("vis_min_bobbing", false);
        if ("low_fire".equals(id)) return cfg.getBool("pvp_low_fire", true);
        if ("low_shield".equals(id)) return cfg.getBool("pvp_low_shield", false);
        if ("bossbar_mod".equals(id)) return cfg.getBool("boss_hide", false) || cfg.getBool("actionbar_hide", false) || cfg.getDouble("boss_scale", 1.0) != 1.0 || cfg.getDouble("boss_y_offset", 0.0) != 0.0 || cfg.getDouble("actionbar_scale", 1.0) != 1.0 || cfg.getDouble("actionbar_y_offset", 0.0) != 0.0;
        if ("hit_kill_fx".equals(id)) return cfg.getBool("pvp_hit_sound", false) || cfg.getBool("pvp_kill_sound", false) || !"none".equalsIgnoreCase(cfg.getString("pvp_kill_effect", "none"));
        if ("totem_mod".equals(id)) return cfg.getBool("pvp_small_totem", false) || cfg.getBool("pvp_totem_part_hide", false) || cfg.getDouble("pvp_totem_part_scale", 1.0) < 0.99 || cfg.getDouble("pvp_totem_part_amount", 1.0) < 0.99;
        if ("hit_color".equals(id)) return cfg.getBool("pvp_hit_color", false);
        if ("hitboxes".equals(id)) return cfg.getBool("hb_enabled", false);
        if ("block_break".equals(id)) return cfg.getBool("bb_enabled", false);
        if ("block_outline".equals(id)) return cfg.getBool("bo_enabled", false);
        if ("skybox".equals(id)) return cfg.getBool("sky_enabled", false);
        if ("quick_wheel".equals(id)) return cfg.getBool("wheel_enabled", true);
        if ("shulker_tips".equals(id)) return cfg.getBool("shulker_enabled", true);
        if ("damage_numbers".equals(id)) return cfg.getBool("dmg_enabled", true);
        if ("music_player_mod".equals(id)) return cfg.getBool("music_enabled", true);
        if ("nametags".equals(id)) return cfg.getBool("vis_nametags", false) || cfg.getBool("nt_self_custom", false) || cfg.getBool("nt_hide_others", false) || cfg.getBool("nt_nick_others", false) || cfg.getBool("nt_hide_self_skin", false) || cfg.getBool("nt_hide_others_skin", false);
        if ("inv_scale".equals(id)) return cfg.getBool("ui_inv_scale_enabled", true);
        if ("ambient_fx".equals(id)) return cfg.getBool("amb_enabled", true);
        if ("world_env".equals(id)) return !"vanilla".equalsIgnoreCase(cfg.getString("vis_time_mode", "vanilla")) || !"vanilla".equalsIgnoreCase(cfg.getString("vis_weather_mode", "vanilla")) || cfg.getBool("vis_no_fog", false) || cfg.getBool("vis_clear_lava_water", false) || cfg.getBool("vis_no_pumpkin", false) || cfg.getBool("vis_no_spyglass", false) || cfg.getBool("vis_no_portal_overlay", false) || cfg.getBool("vis_no_vignette", false);
        if ("particles".equals(id)) return cfg.getDouble("part_crit_mult", 1.0) > 1.1 || cfg.getBool("part_hide_rain", false) || cfg.getBool("part_hide_portal", false) || cfg.getBool("part_hide_dust", false) || cfg.getBool("part_hide_firework", false) || cfg.getBool("part_hide_explosion", false) || cfg.getBool("part_hide_fire", false);
        if ("chat_mod".equals(id)) return cfg.getBool("chat_coord_picker", true) || cfg.getBool("chat_compact", true) || cfg.getBool("chat_timestamps", false) || cfg.getBool("chat_mention_highlight", true);
        ClientConfig.HudModule m = cfg.hudModules.get(id); return m != null && m.enabled;
    }

    private void toggleMod(String id) {
        ClientConfig cfg = ClientConfig.get();
        if ("crosshair".equals(id)) cfg.setOption("pvp_xhair_style", "vanilla".equalsIgnoreCase(cfg.getString("pvp_xhair_style", "classic")) ? "classic" : "vanilla");
        else if ("zoom".equals(id)) cfg.setOption("cam_zoom", Boolean.valueOf(!cfg.getBool("cam_zoom", true)));
        else if ("freelook".equals(id)) cfg.setOption("util_freelook", Boolean.valueOf(!cfg.getBool("util_freelook", true)));
        else if ("fullbright".equals(id)) cfg.setOption("util_fullbright", Boolean.valueOf(!cfg.getBool("util_fullbright", false)));
        else if ("fov_mod".equals(id)) cfg.setOption("cam_fov_dynamic", Boolean.valueOf(!cfg.getBool("cam_fov_dynamic", true)));
        else if ("hurtcam".equals(id)) cfg.setOption("pvp_no_hurtcam", Boolean.valueOf(!cfg.getBool("pvp_no_hurtcam", false)));
        else if ("view_bobbing".equals(id)) cfg.setOption("vis_min_bobbing", Boolean.valueOf(!cfg.getBool("vis_min_bobbing", false)));
        else if ("low_fire".equals(id)) cfg.setOption("pvp_low_fire", Boolean.valueOf(!cfg.getBool("pvp_low_fire", true)));
        else if ("low_shield".equals(id)) cfg.setOption("pvp_low_shield", Boolean.valueOf(!cfg.getBool("pvp_low_shield", false)));
                        else if ("bossbar_mod".equals(id)) {
            boolean on = isModEnabled("bossbar_mod");
            if (on) {
                cfg.setOption("boss_hide", Boolean.FALSE);
                cfg.setOption("actionbar_hide", Boolean.FALSE);
            } else {
                cfg.setOption("boss_hide", Boolean.TRUE);
            }
        }
        else if ("hit_kill_fx".equals(id)) {
            boolean wasOn = isModEnabled("hit_kill_fx");
            if (wasOn) {
                cfg.setOption("pvp_hit_sound", Boolean.FALSE);
                cfg.setOption("pvp_kill_sound", Boolean.FALSE);
                cfg.setOption("pvp_kill_effect", "none");
            } else {
                cfg.setOption("pvp_kill_sound", Boolean.TRUE);
                cfg.setOption("pvp_hit_sound", Boolean.TRUE);
                if ("none".equalsIgnoreCase(cfg.getString("pvp_kill_effect", "none"))) cfg.setOption("pvp_kill_effect", "sculk");
            }
        }
        else if ("totem_mod".equals(id)) cfg.setOption("pvp_small_totem", Boolean.valueOf(!cfg.getBool("pvp_small_totem", false)));
        else if ("hit_color".equals(id)) cfg.setOption("pvp_hit_color", Boolean.valueOf(!cfg.getBool("pvp_hit_color", false)));
        else if ("hitboxes".equals(id)) cfg.setOption("hb_enabled", Boolean.valueOf(!cfg.getBool("hb_enabled", false)));
        else if ("block_break".equals(id)) cfg.setOption("bb_enabled", Boolean.valueOf(!cfg.getBool("bb_enabled", false)));
        else if ("block_outline".equals(id)) cfg.setOption("bo_enabled", Boolean.valueOf(!cfg.getBool("bo_enabled", false)));
        else if ("skybox".equals(id)) cfg.setOption("sky_enabled", Boolean.valueOf(!cfg.getBool("sky_enabled", false)));
        else if ("quick_wheel".equals(id)) cfg.setOption("wheel_enabled", Boolean.valueOf(!cfg.getBool("wheel_enabled", true)));
        else if ("shulker_tips".equals(id)) cfg.setOption("shulker_enabled", Boolean.valueOf(!cfg.getBool("shulker_enabled", true)));
        else if ("damage_numbers".equals(id)) cfg.setOption("dmg_enabled", Boolean.valueOf(!cfg.getBool("dmg_enabled", true)));
        else if ("music_player_mod".equals(id)) cfg.setOption("music_enabled", Boolean.valueOf(!cfg.getBool("music_enabled", true)));
        else if ("nametags".equals(id)) cfg.setOption("vis_nametags", Boolean.valueOf(!cfg.getBool("vis_nametags", false)));
        else if ("inv_scale".equals(id)) cfg.setOption("ui_inv_scale_enabled", Boolean.valueOf(!cfg.getBool("ui_inv_scale_enabled", true)));
        else if ("ambient_fx".equals(id)) cfg.setOption("amb_enabled", Boolean.valueOf(!cfg.getBool("amb_enabled", true)));
        else if ("world_env".equals(id)) cfg.setOption("vis_no_fog", Boolean.valueOf(!cfg.getBool("vis_no_fog", false)));
        else if ("particles".equals(id)) cfg.setOption("part_crit_mult", Integer.valueOf(cfg.getDouble("part_crit_mult", 1.0) > 1.1 ? 1 : 2));
        else if ("chat_mod".equals(id)) cfg.setOption("chat_coord_picker", Boolean.valueOf(!cfg.getBool("chat_coord_picker", true)));
        else { ClientConfig.HudModule m = cfg.hudModules.get(id); if (m != null) cfg.toggleModule(m); }
    }

    private String getModTitle(String id) { for (ModEntry m : ALL_MODS) if (m.id.equals(id)) return m.name; return "Module Settings"; }
    private String getMenuTitle(String id) { return "tweaks".equals(id) ? "Effects & Tweaks" : "favorites".equals(id) ? "Favorites" : "title_screen".equals(id) ? "Homescreen" : "pause_screen".equals(id) ? "Pause Screen" : "waypoints".equals(id) ? "Waypoints" : "system".equals(id) ? "System & Perf" : "pvp".equals(id) ? "PvP & Combat" : "world".equals(id) ? "World & Survival" : "server".equals(id) ? "Server & Minigames" : "visuals".equals(id) ? "Visuals & HUD" : "utility".equals(id) ? "Core Utilities" : "All Mods"; }
    private String trimToWidth(UiBridge.UiDraw g, String s, int maxW) { if (g.textWidth(s) <= maxW) return s; while (s.length() > 3 && g.textWidth(s + "..") > maxW) s = s.substring(0, s.length() - 1); return s + ".."; }
    private List<String> wrapText(UiBridge.UiDraw g, String text, int maxW, int maxLines) {
        List<String> lines = new ArrayList<String>(); String[] words = text.split(" "); StringBuilder cur = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String test = cur.length() == 0 ? words[i] : (cur.toString() + " " + words[i]);
            if (g.textWidth(test) <= maxW) cur.append(cur.length() == 0 ? "" : " ").append(words[i]);
            else { if (cur.length() > 0) lines.add(cur.toString()); if (lines.size() >= maxLines - 1) { lines.add(trimToWidth(g, words[i], maxW)); return lines; } cur = new StringBuilder(words[i]); }
        }
        if (cur.length() > 0 && lines.size() < maxLines) lines.add(cur.toString()); return lines;
    }
    private void drawScrollbar(UiBridge.UiDraw g, int x, int y, int viewH, int totalH, int curScroll, int accent) {
        scrollPhys.drawThumb(g, x, y, 4, viewH, totalH, ClientState.UI_BORDER, accent);
    }

private boolean drawBtn(UiBridge.UiDraw g, String id, int x, int y, int w, int h, int rad, String txt, int bg, int fg, boolean solidAccent, int mx, int my, boolean click) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        if (!click) {
            float sc = hoverScale.scaleFor("btn_" + id, hov, frameDt, 1.05F);
            boolean p = SharedAnimationEngine.HoverScaleHelper.push(g, x + w * 0.5F, y + h * 0.5F, sc);
            try {
                g.drawRoundedRect(x, y, w, h, rad, ClientState.lerpColor(bg, ClientState.brightenArgb(bg, solidAccent ? -20 : 18), animHover(id, hov)));
                if ("x".equals(txt) && w <= 26) {
                    g.drawVectorGlyph("glyph_cross", x + w * 0.5F, y + h * 0.5F, Math.min(w, h) * 0.45F, 0.0F, fg);
                } else {
                    g.text(txt, x + (w - g.textWidth(txt)) / 2, y + (h - 7) / 2, fg, false);
                }
            } finally { SharedAnimationEngine.HoverScaleHelper.pop(g, p); }
        }
        if (hov && click) { clearAllTextFocus(); g.playClickSound(); return true; } return false;
    }
    private boolean drawSwitch(UiBridge.UiDraw g, String id, int x, int y, int w, int h, boolean on, int accent, int accentFg, int mx, int my, boolean click) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        if (!click) {
            float sc = hoverScale.scaleFor("sw_" + id, hov, frameDt, 1.05F);
            toggleCtrl.drawToggleSwitch(g, id, x, y, w, h, on, accent, accentFg, hov, sc, frameDt);
        }
        if (hov && click) { clearAllTextFocus(); g.playClickSound(); return true; } return false;
    }
}