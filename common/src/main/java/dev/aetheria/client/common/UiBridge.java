package dev.aetheria.client.common;

public final class UiBridge {
    private UiBridge() {}

    public interface UiDraw {
        void fill(int x1, int y1, int x2, int y2, int argb);
        void text(String txt, int x, int y, int argb, boolean shadow);
        int textWidth(String txt);
        void pushTransform(float tx, float ty, float scale);
        default void pushTransform(float tx, float ty, float sx, float sy) { pushTransform(tx, ty, (sx + sy) * 0.5F); }
        default void pushTransformMatrix(float pivotX, float pivotY, float rotRad, float sx, float sy) {
            pushTransform(pivotX * (1.0F - sx), pivotY * (1.0F - sy), sx, sy);
        }
        void popTransform();

        default void blurBackground() {}
        default void enableScissor(int x1, int y1, int x2, int y2) {}
        default void disableScissor() {}
        default void sendChatMessage(String text) {}
        default void playClickSound() {}
        default void spawnPreviewMeteor() {}
        default void playHitSoundPreview() {}
        default void playKillFxPreview() {}
        default void drawNamedItemIcon(String itemKey, int x, int y) {}
        default void triggerToastMsg(String msg) { ClientState.triggerToast(msg); }

        // Music Player, Visualizer & Synced Lyrics Bridge
        default boolean musicActive() { return false; }
        default boolean musicPlaying() { return false; }
        default String musicTitle() { return ""; }
        default String musicArtist() { return ""; }
        default String musicSourceLabel() { return ""; }
        default long musicPositionMs() { return 0L; }
        default long musicDurationMs() { return 0L; }
        default float[] musicSpectrum(int bars) { return new float[Math.max(1, bars)]; }
        default String musicCurrentLyricLine() { return ""; }
        default String musicPrevLyricLine(int offset) { return ""; }
        default String musicNextLyricLine(int offset) { return ""; }
        default float musicLyricLineProgress() { return 0.0F; }
        default int musicLyricLineIndex() { return -1; }
        default boolean musicHasLyrics() { return false; }
        default String musicLyricsStatus() { return "No lyrics loaded"; }
        default void musicTogglePlayPause() {}
        default void musicNextTrack() {}
        default void musicPrevTrack() {}
        default void musicPlayLocalTrack(String fileName) {}
        default String[] musicListTracks() { return new String[0]; }
        default void musicOpenFolder() {}
        default void musicReloadLyrics() {}

        default String currentUsername() { return "Player"; }
        default String currentUuid() { return ""; }
        default String[] onlinePlayerNames() { return new String[0]; }
        default boolean switchAccount(String username, String uuid) { return false; }
        default boolean switchAccount(String username, String uuid, String accessToken, String accountType) { return switchAccount(username, uuid); }
        default String currentAccountType() { return "offline"; }
        default String currentAccessToken() { return ""; }
        default int liveFps() { return 0; }
        default String mcVersion() { return "26.4"; }
        default String lastServerIp() { return "Singleplayer"; }
        default void openUrl(String url) {}
        default void pickSkinPngAsync(java.util.function.Consumer<byte[]> onPicked) {}
        default void applyLiveSkinFromUsername(String targetUser, String sourceUsername, boolean slim) {}
        default void applyLiveSkinFromPng(String targetUser, byte[] pngBytes, boolean slim) {}
        default void resetLiveSkin(String targetUser) {}
        default byte[] getLiveSkinBytes(String targetUser) { return null; }
        default void drawSkinComposite(String username, String uuid, int x, int y, int size, boolean slim) {}
        default String clipboardText() { return ""; }
        default void setClipboardText(String txt) {}
        default void drawMinimapTerrain(int x, int y, int size, boolean circle, double zoom) {}
        default void drawWorldMapTiles(int x, int y, int w, int h, double centerX, double centerZ, double blocksPerPx) {}

        default boolean supports3dDiorama() { return false; }
        default boolean drawWorldDiorama(int x, int y, int w, int h, double targetX, double targetY, double targetZ, double yawDeg, double pitchDeg, double distance, double fovDeg, int lightMode, boolean moving) { return false; }
        default boolean drawWorldDiorama(int x, int y, int w, int h, double targetX, double targetY, double targetZ, double yawDeg, double pitchDeg, double distance, double fovDeg, int lightMode, boolean moving, int cutawayY) { return drawWorldDiorama(x, y, w, h, targetX, targetY, targetZ, yawDeg, pitchDeg, distance, fovDeg, lightMode, moving); }
        default int[] pickDioramaBlock(int sw, int sh, int mx, int my, double targetX, double targetY, double targetZ, double yawDeg, double pitchDeg, double distance, double fovDeg) { return null; }
        default String getDioramaBlockName(int wx, int wy, int wz) { return ""; }
        default int getSurfaceYAt(int wx, int wz, int fallbackY) { return fallbackY; }
        default String[] getCustomBgSlots() { return new String[5]; }
        default String[] listSkyboxImages() { return new String[0]; }
        default void openSkyboxesFolder() {}
        default int saveDioramaAsTitleBg(int slotIndex, String customName, double targetX, double targetY, double targetZ, double yawDeg, double pitchDeg, double distance, int lightMode) { return -1; }
        default boolean deleteCustomBgSlot(int slotIndex) { return false; }

        default boolean renderServerIcon(String address, int x, int y, int size) { return false; }
        default String getLiveServerMotd(String address) { return null; }
        default boolean supportsPlayerHead() { return false; }
        default void drawPlayerHead(String name, String uuid, int x, int y, int size) {}

        default boolean supportsStructureIcons() { return false; }
        default void drawStructureIcon(String type, int x, int y, float scale, boolean dimmed) {}
        default boolean drawFirstPersonPreview(String kind, int x, int y, int w, int h) { return false; }
        default boolean drawSkyboxPreview(int x, int y, int w, int h, float yaw, float pitch, int ticks, boolean isEnd) { return false; }
        default boolean drawBlockBreakPreview(int x, int y, int w, int h, String style, float progress, int col, double fillAlpha) { return false; }
        default boolean drawHitboxPreview(int x, int y, int w, int h, int mx, int my, boolean testHover, boolean testHit) { return false; }
        default boolean supportsPotionIcons() { return false; }
        default void drawPotionIcon(int effectIndex, int x, int y, int size) {}
        default boolean supportsModIcons() { return true; }

        default void drawVectorGlyph(String kind, float cx, float cy, float size, float rotRad, int col) {
            int ix = Math.round(cx), iy = Math.round(cy);
            int r = Math.max(2, Math.round(size * 0.32F));
            if ("glyph_check".equals(kind)) {
                drawLine(ix - r, iy, ix - r / 3, iy + r, 1, col);
                drawLine(ix - r / 3, iy + r, ix + r, iy - r, 1, col);
            } else if ("glyph_cross".equals(kind)) {
                drawLine(ix - r, iy - r, ix + r, iy + r, 1, col);
                drawLine(ix - r, iy + r, ix + r, iy - r, 1, col);
            } else {
                drawLine(ix - r, iy - r / 2, ix, iy + r / 2, 1, col);
                drawLine(ix, iy + r / 2, ix + r, iy - r / 2, 1, col);
            }
        }

        default void drawModIcon(String modId, int x, int y, float scale, int col) {
            pushTransform(x, y, scale);
            try {
                String id = modId == null ? "" : modId;
                if ("crosshair".equals(id)) {
                    fill(7, 2, 9, 6, col); fill(7, 10, 9, 14, col);
                    fill(2, 7, 6, 9, col); fill(10, 7, 14, 9, col);
                } else if ("zoom".equals(id) || "zoom_indicator".equals(id) || "fov_mod".equals(id) || "fov_indicator".equals(id)) {
                    drawCircle(7, 7, 5, 1, col);
                    drawLine(10, 10, 14, 14, 2, col);
                } else if ("freelook".equals(id) || "waila_entity".equals(id)) {
                    drawCircle(8, 8, 5, 1, col);
                    drawCircleFilled(8, 8, 2, col);
                } else if ("fullbright".equals(id) || "gamma_level".equals(id) || "world_env".equals(id) || "skybox".equals(id)) {
                    drawCircleFilled(8, 8, 3, col);
                    fill(7, 1, 9, 3, col); fill(7, 13, 9, 15, col);
                    fill(1, 7, 3, 9, col); fill(13, 7, 15, 9, col);
                } else if ("hurtcam".equals(id) || "view_bobbing".equals(id) || "low_hp_vignette".equals(id)) {
                    drawRoundedOutline(2, 3, 12, 10, 2, 1, "solid", col, col);
                    drawLine(4, 10, 7, 6, 1, col); drawLine(7, 6, 11, 9, 1, col);
                } else if ("low_fire".equals(id) || "particles".equals(id)) {
                    fill(7, 2, 9, 13, col); fill(4, 6, 6, 13, col); fill(10, 5, 12, 13, col);
                } else if ("low_shield".equals(id) || "shield_cd".equals(id) || "armor".equals(id)) {
                    drawRoundedOutline(3, 2, 10, 11, 2, 1, "solid", col, col);
                    fill(7, 4, 9, 11, col);
                } else if ("viewmodel".equals(id) || "paperdoll".equals(id)) {
                    drawCircleFilled(8, 4, 2, col);
                    fill(5, 7, 11, 12, col);
                    fill(5, 12, 7, 15, col); fill(9, 12, 11, 15, col);
                } else if ("hit_color".equals(id) || "hitboxes".equals(id) || "block_outline".equals(id) || "shulker_tips".equals(id)) {
                    drawRoundedOutline(2, 2, 12, 12, 1, 1, "solid", col, col);
                    drawRoundedOutline(5, 5, 6, 6, 1, 1, "solid", col, col);
                } else if ("block_break".equals(id) || "waila_block".equals(id) || "durability".equals(id)) {
                    drawRoundedOutline(2, 2, 12, 12, 2, 1, "solid", col, col);
                    drawLine(3, 3, 12, 12, 1, col);
                } else if ("chat_mod".equals(id) || "music_lyrics".equals(id)) {
                    drawRoundedOutline(2, 3, 12, 9, 2, 1, "solid", col, col);
                    fill(4, 6, 11, 7, col); fill(4, 8, 9, 9, col);
                } else if ("fps".equals(id) || "ram_usage".equals(id) || "cpu_load".equals(id) || "gc_monitor".equals(id)) {
                    fill(2, 10, 4, 14, col); fill(6, 7, 8, 14, col); fill(10, 3, 12, 14, col);
                } else if ("frametime_graph".equals(id) || "ping_graph".equals(id) || "cps_graph".equals(id)) {
                    drawLine(2, 12, 6, 6, 1, col); drawLine(6, 6, 9, 10, 1, col); drawLine(9, 10, 14, 3, 1, col);
                } else if ("music_player".equals(id) || "music_player_mod".equals(id)) {
                    drawCircleFilled(5, 11, 2, col); drawCircleFilled(12, 10, 2, col);
                    fill(6, 4, 7, 11, col); fill(13, 3, 14, 10, col); fill(6, 3, 14, 5, col);
                } else if ("ping".equals(id) || "server_tps".equals(id) || "packet_counter".equals(id) || "server_ip".equals(id) || "player_count".equals(id)) {
                    fill(2, 11, 4, 14, col); fill(6, 8, 8, 14, col); fill(10, 5, 12, 14, col); fill(14, 2, 15, 14, col);
                } else if ("session".equals(id) || "total_playtime".equals(id) || "clock".equals(id) || "stopwatch".equals(id) || "countdown".equals(id) || "day_count".equals(id) || "villager_timer".equals(id)) {
                    drawCircle(8, 8, 6, 1, col);
                    fill(7, 4, 9, 8, col); fill(8, 7, 12, 9, col);
                } else if ("keystrokes".equals(id) || "mouse_visualizer".equals(id)) {
                    drawRoundedOutline(6, 2, 4, 4, 1, 1, "solid", col, col);
                    drawRoundedOutline(1, 8, 4, 4, 1, 1, "solid", col, col);
                    drawRoundedOutline(6, 8, 4, 4, 1, 1, "solid", col, col);
                    drawRoundedOutline(11, 8, 4, 4, 1, 1, "solid", col, col);
                } else if ("cps".equals(id) || "combo".equals(id) || "reach".equals(id) || "hit_accuracy".equals(id) || "attack_charge".equals(id) || "kill_counter".equals(id) || "damage_numbers".equals(id)) {
                    drawLine(3, 13, 13, 3, 2, col);
                    fill(3, 10, 6, 13, col);
                } else if ("togglesprint".equals(id) || "sprint_reset".equals(id) || "speedometer".equals(id) || "elytra_guide".equals(id)) {
                    drawLine(2, 11, 8, 5, 2, col); drawLine(8, 5, 14, 11, 2, col);
                } else if ("potions".equals(id) || "potion_count".equals(id) || "heal_count".equals(id) || "saturation".equals(id) || "oxygen".equals(id)) {
                    fill(6, 2, 10, 4, col);
                    drawRoundedOutline(4, 5, 8, 9, 3, 1, "solid", col, col);
                } else if ("coords".equals(id) || "chunk_coords".equals(id) || "compass".equals(id) || "minimap".equals(id) || "waypoints".equals(id) || "spawn_dist".equals(id) || "death_loc".equals(id)) {
                    drawCircle(8, 6, 4, 1, col);
                    drawCircleFilled(8, 6, 1, col);
                    drawLine(6, 10, 8, 14, 1, col); drawLine(10, 10, 8, 14, 1, col);
                } else if ("scoreboard".equals(id) || "inv_space".equals(id) || "mini_inventory".equals(id) || "hotbar".equals(id)) {
                    drawRoundedOutline(2, 2, 12, 12, 2, 1, "solid", col, col);
                    fill(4, 5, 12, 6, col); fill(4, 8, 12, 9, col); fill(4, 11, 9, 12, col);
                } else if ("all".equals(id)) {
                    drawRoundedOutline(2, 2, 5, 5, 1, 1, "solid", col, col);
                    drawRoundedOutline(9, 2, 5, 5, 1, 1, "solid", col, col);
                    drawRoundedOutline(2, 9, 5, 5, 1, 1, "solid", col, col);
                    drawRoundedOutline(9, 9, 5, 5, 1, 1, "solid", col, col);
                } else if ("favorites".equals(id)) {
                    drawCircle(8, 8, 5, 1, col);
                    drawCircleFilled(8, 8, 2, col);
                } else if ("home".equals(id)) {
                    drawLine(2, 7, 8, 2, 1, col); drawLine(8, 2, 14, 7, 1, col);
                    drawRoundedOutline(4, 7, 8, 7, 1, 1, "solid", col, col);
                } else if ("pause".equals(id)) {
                    fill(4, 3, 7, 13, col); fill(9, 3, 12, 13, col);
                } else if ("themes".equals(id) || "settings".equals(id)) {
                    drawCircle(8, 8, 5, 1, col);
                    drawCircleFilled(8, 8, 2, col);
                } else {
                    drawRoundedOutline(2, 2, 12, 12, 3, 1, "solid", col, col);
                    drawCircleFilled(8, 8, 2, col);
                }
            } finally {
                popTransform();
            }
        }

        default boolean drawTitleBackground(String style, int sw, int sh, float parX, float parY, int accent, double speed, double blur, double dim, String panoPreset) { return false; }
        default void triggerBgTransition(float yawImpulse, float fovImpulse) {}
        default void syncServerListFromGame() {}
        default void addGameServer(String name, String address) {}
        default void removeGameServer(String address) {}
        default void editGameServer(String oldAddress, String newName, String newAddress) {}
        default void swapGameServers(String addrA, String addrB) {}
        default void drawEntity(int x, int y, int size, float mouseX, float mouseY) {}
        default void drawPaperdoll(int x1, int y1, int x2, int y2, int size, float mouseX, float mouseY) {
            pushTransform(x1, y1, 1.0F); drawEntity((x2 - x1) / 2, Math.max(12, y2 - y1 - 8), size, mouseX, mouseY); popTransform();
        }
        default boolean supportsItemIcons() { return false; }
        default void drawArmorSlot(int slotIndex, int x, int y) {}
        default void drawInventorySlot(int slotIndex, int x, int y) {}

        default void drawBorder(int x, int y, int w, int h, int col) {
            fill(x, y, x + w, y + 1, col); fill(x, y + h - 1, x + w, y + h, col);
            fill(x, y + 1, x + 1, y + h - 1, col); fill(x + w - 1, y + 1, x + w, y + h - 1, col);
        }

        default void drawRoundedRect(int x, int y, int w, int h, int r, int argb) { fill(x, y, x + w, y + h, argb); }
        default void drawRoundedOutline(int x, int y, int w, int h, int r, int argb) { drawRoundedOutline(x, y, w, h, r, 1, "solid", argb, argb); }
        default void drawRoundedOutline(int x, int y, int w, int h, int r, int thickness, String style, int argb, int argb2) { drawBorder(x, y, w, h, argb); }
        default void drawGlassCard(int x, int y, int w, int h, int radius, int bgArgb, int borderArgb) {
            drawRoundedRect(x, y, w, h, radius, bgArgb);
            if (((borderArgb >>> 24) & 0xFF) > 0) drawRoundedOutline(x, y, w, h, radius, 1, "solid", borderArgb, borderArgb);
        }

        default void drawGlassCard(int x, int y, int w, int h, int radius, int borderThick, String borderStyle, int bgArgb, int borderArgb, int borderArgb2) {
            drawRoundedRect(x, y, w, h, radius, bgArgb);
            if (borderThick > 0 && ((borderArgb >>> 24) & 0xFF) > 0) drawRoundedOutline(x, y, w, h, radius, borderThick, borderStyle, borderArgb, borderArgb2);
        }

        default void drawSoftShadow(int x, int y, int w, int h, int radius) {
            drawSoftShadow(x, y, w, h, radius, 0, 3, 6, 0x44000000);
        }
        default void drawSoftShadow(int x, int y, int w, int h, int radius, int offX, int offY, int blur, int col) {
            int baseA = (col >>> 24) & 0xFF;
            if (baseA <= 0 || blur <= 0) return;
            int rgb = col & 0x00FFFFFF;
            int steps = Math.max(2, Math.min(4, blur / 2));
            for (int i = steps; i >= 1; i--) {
                int a = Math.max(4, (baseA * (steps - i + 1)) / (steps * 2));
                drawRoundedRect(x + offX - i, y + offY - i / 2, w + i * 2, h + i * 2, radius + i, (a << 24) | rgb);
            }
        }
        default void drawCircleFilled(int cx, int cy, int r, int argb) {}
        default void drawCircle(int cx, int cy, int r, int t, int col) {}

        default void drawGlowOrb(float cx, float cy, float radius, int rgb, float alpha) {
            if (radius <= 0.5F || alpha <= 0.01F) return;
            int a1 = Math.max(6, Math.min(255, Math.round(alpha * 58.0F)));
            int a2 = Math.max(10, Math.min(255, Math.round(alpha * 135.0F)));
            int a3 = Math.max(12, Math.min(255, Math.round(alpha * 240.0F)));
            drawCircleFilled(Math.round(cx), Math.round(cy), Math.max(2, Math.round(radius * 2.1F)), (a1 << 24) | (rgb & 0x00FFFFFF));
            drawCircleFilled(Math.round(cx), Math.round(cy), Math.max(1, Math.round(radius * 1.25F)), (a2 << 24) | (rgb & 0x00FFFFFF));
            drawCircleFilled(Math.round(cx), Math.round(cy), Math.max(1, Math.round(radius * 0.58F)), (a3 << 24) | (ClientState.lerpColor(rgb, 0xFFFFFFFF, 0.55F) & 0x00FFFFFF));
        }

        default void drawGooeyBridge(float x1, float y1, float r1, float x2, float y2, float r2, int argb) {
            float dx = x2 - x1, dy = y2 - y1;
            float d = (float) Math.hypot(dx, dy);
            float maxD = (r1 + r2) * 2.35F + 14.0F;
            if (d < 1.0F || d > maxD) return;
            float stretch = Math.max(0.0F, Math.min(1.0F, (d - (r1 + r2) * 0.55F) / Math.max(1.0F, maxD - (r1 + r2) * 0.55F)));
            int steps = 10;
            for (int i = 1; i < steps; i++) {
                float u = i / (float) steps;
                float cx = x1 + dx * u, cy = y1 + dy * u;
                float baseR = r1 + (r2 - r1) * u;
                float pinch = (float) Math.sin(u * Math.PI);
                float r = Math.max(1.5F, baseR * (1.0F - stretch * 0.72F * pinch));
                drawCircleFilled(Math.round(cx), Math.round(cy), Math.max(1, Math.round(r)), argb);
            }
        }

        default void drawLine(int x0, int y0, int x1, int y1, int t, int col) {
            if (x0 == x1) fill(x0, Math.min(y0, y1), x0 + t, Math.max(y0, y1) + 1, col);
            else if (y0 == y1) fill(Math.min(x0, x1), y0, Math.max(x0, x1) + 1, y0 + t, col);
            else {
                int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
                for (int i = 0; i <= steps; i++) {
                    int px = x0 + ((x1 - x0) * i) / steps, py = y0 + ((y1 - y0) * i) / steps;
                    fill(px, py, px + t, py + t, col);
                }
            }
        }

        default void drawSparkline(int x, int y, int w, int h, float[] vals, int count, float maxVal, int lineCol, int areaCol) {
            if (vals == null || count <= 1 || w <= 2 || h <= 2) return;
            float ceil = Math.max(1.0F, maxVal); int prevX = x, prevY = y + h - 1;
            for (int i = 0; i < count; i++) {
                float norm = Math.max(0.0F, Math.min(1.0F, vals[i] / ceil));
                int px = x + (i * (w - 1)) / Math.max(1, count - 1), py = y + h - 1 - Math.round(norm * (h - 2));
                if (((areaCol >>> 24) & 0xFF) > 0) fill(px, py, px + Math.max(1, w / count), y + h, areaCol);
                if (i > 0) drawLine(prevX, prevY, px, py, 1, lineCol);
                prevX = px; prevY = py;
            }
        }

        default void drawProgressBar(int x, int y, int w, int h, int r, float pct, int bgCol, int fgCol) {
            drawRoundedRect(x, y, w, h, r, bgCol);
            int fw = Math.round(w * Math.max(0.0F, Math.min(1.0F, pct)));
            if (fw >= 2) drawRoundedRect(x, y, fw, h, Math.min(r, fw / 2), fgCol);
        }

        default void drawProgressRing(int cx, int cy, int r, float pct, int bgCol, int fgCol) {
            int segs = 20, activeSegs = Math.round(segs * Math.max(0.0F, Math.min(1.0F, pct)));
            for (int i = 0; i < segs; i++) {
                double a = (i / (double) segs) * Math.PI * 2.0 - Math.PI / 2.0;
                fill(cx + (int) Math.round(Math.cos(a) * r) - 1, cy + (int) Math.round(Math.sin(a) * r) - 1,
                     cx + (int) Math.round(Math.cos(a) * r) + 1, cy + (int) Math.round(Math.sin(a) * r) + 1, i < activeSegs ? fgCol : bgCol);
            }
        }
    }

    public interface HudData {
        boolean hasWorld(); int fps(); int x(); int y(); int z();
        String facing(); String biome(); int pingMs(); boolean isSprinting();
        String[] activePotions(); float yaw(); String serverIp(); long dayCount();
        String heldToolDurability();
        default String heldItemName() { return ""; } String armorStatus();
        boolean isMoveW(); boolean isMoveA(); boolean isMoveS(); boolean isMoveD(); boolean isJumpDown();
        boolean targetPlayerInView(double range); boolean targetEntityInView(double range);
        default double targetEntityDistance(double maxRange) { return -1.0; }
        default boolean hasOffhandTotem() { return false; }

        default String dimensionId() { return "minecraft:overworld"; }
        default String worldKey() { return isSingleplayer() ? "sp:local" : ("srv:" + (serverIp() == null || serverIp().isEmpty() ? "local" : serverIp().toLowerCase())); }
        default boolean isSingleplayer() { return false; }
        default boolean showSurvivalBars() { return true; }
        default int selectedHotbarSlot() { return 0; }
        default String[] armorSlotReadouts() { return new String[0]; }
        default float pitch() { return 0.0F; }
        default boolean isSneaking() { return false; }
        default boolean isMoveCtrl() { return false; }
        default double posX() { return x(); } default double posY() { return y(); } default double posZ() { return z(); }
        default double camX() { return posX(); } default double camY() { return posY() + 1.62; } default double camZ() { return posZ(); }
        default float camYaw() { return yaw(); } default float camPitch() { return pitch(); }
        default String scoreboardTitle() { return ""; } default String[] scoreboardLines() { return new String[0]; }
        default int blockLight() { return 15; } default int skyLight() { return 15; }
        default long worldTime() { return 6000L; } default int moonPhase() { return 0; } default String weather() { return "Clear"; }
        default float health() { return 20.0F; } default float maxHealth() { return 20.0F; } default float absorption() { return 0.0F; }
        default int foodLevel() { return 20; } default float saturation() { return 5.0F; }
        default int airSupply() { return 300; } default int maxAirSupply() { return 300; }
        default int onlinePlayers() { return 1; } default int maxPlayers() { return 20; }
        default String[] onlinePlayerNames() { return new String[0]; }
        default int renderedEntities() { return 0; } default int totalEntities() { return 0; }
        default String lookingAtBlock() { return "Air"; } default String lookingAtEntity() { return "None"; }
        default String targetName() { return ""; } default float targetHealth() { return 0.0F; } default float targetMaxHealth() { return 20.0F; } default double targetDistance() { return 0.0; }
        default float targetAbsorption() { return 0.0F; }
        default int countItem(String keyword) { return 0; } default int freeSlots() { return 36; } default int usedSlots() { return 0; }
        default String offhandDurability() { return "Off: --"; }
        default float attackCooldownPct() { return 1.0F; } default boolean isBlockingOrCooling() { return false; }
        default double fovDegrees() { return 70.0; } default double gammaPercent() { return 100.0; }
        default boolean isFirstPerson() { return true; }
        default boolean isF1Hidden() { return false; } default boolean isChatOpen() { return false; }
        default boolean isInventoryOpen() { return false; } default boolean isF3Open() { return false; }
    }
}