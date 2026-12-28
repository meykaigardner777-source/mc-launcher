package dev.aetheria.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.aetheria.client.common.*;
import dev.aetheria.client.gui.HudEditorScreen;
import dev.aetheria.client.mixin.MinecraftAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.SharedConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.scores.*;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class McBridge {
    private static final Identifier CIRCLE_TEX = Identifier.fromNamespaceAndPath("aetheria", "circle_aa_512");
    private static final Map<Integer, Identifier> RING_CACHE = new HashMap<Integer, Identifier>();
    private static boolean potionSpriteChecked = false; private static Method getMobEffectSpriteMethod = null, blitSpriteMethod = null;
    private static boolean texturesInit = false, debugChecked = false;
    private static Method debugMethod = null, hitboxEnabledMethod = null;
    private static Object hitboxEntryObj = null;
    private static boolean hitboxChecked = false;
    private static Object debugTarget = null;
    private static Object lastBlurredFrameCtx = null;
    private static final Identifier FIRE_PREVIEW_TEX = Identifier.fromNamespaceAndPath("minecraft", "textures/block/fire_0.png");
    private static GuiGraphicsExtractor curDrawG = null;
    private static final Deque<Boolean> SCISSOR_STACK = new ArrayDeque<Boolean>();
    private static UiBridge.UiDraw SINGLETON_DRAW = null;
    private static UiBridge.HudData SINGLETON_DATA = null;
    private static long lastTargetCheckMs = 0L;
    private static boolean cachedTargetPlayer = false, cachedTargetEntity = false;
    private static int cachedHudTick = -1;
    private static long lastHudCacheMs = 0L;
    private static Object lastPlayerRef = null;
    private static String cBiome = "Unknown", cWeather = "Clear", cLookBlk = "Air", cLookEnt = "None", cHeldDur = "Tool: --", cOffDur = "Off: --", cArmorStr = "Armor: None", cSbTitle = "", cServerIp = "Singleplayer", cDimId = "minecraft:overworld", cWorldKey = "global";
    private static String[] cPotions = new String[]{"No Potions"}, cSbLines = new String[0], cArmorSlots = new String[4], cOnlineNames = new String[0];
    private static int cPingMs = 0, cBlockLight = 15, cSkyLight = 15, cOnlinePlayers = 1, cRenderedEnts = 0, cFreeSlots = 36;
    private static int cInvPotion = 0, cInvApple = 0, cInvArrow = 0, cInvTotem = 0, cInvPearl = 0, cInvXp = 0, cInvIron = 0, cInvGold = 0, cInvDiamond = 0, cInvEmerald = 0;
    private static int fireTexW = 16, fireTexH = 512;
    private static String cachedFirePackId = "";
    private static volatile long lastFrameGizmoNs = 0L;


        private static boolean paperdollChecked = false;
    private static Method paperdollMethod = null;
    private static int paperdollParamCount = 0;

    private McBridge() {}

    private static void extractPaperdollCompat(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int size, float mouseX, float mouseY, net.minecraft.client.player.LocalPlayer player) {
        if (g == null || player == null) return;
        if (!paperdollChecked) {
            paperdollChecked = true;
            for (String clsName : new String[]{
                "net.minecraft.client.gui.screens.social.EntityPortraitWidget",
                "net.minecraft.client.gui.screens.inventory.InventoryScreen"
            }) {
                try {
                    Class<?> cls = Class.forName(clsName);
                    for (Method m : cls.getMethods()) {
                        if ("extractEntityInInventoryFollowsMouse".equals(m.getName())) {
                            paperdollMethod = m;
                            paperdollParamCount = m.getParameterCount();
                            break;
                        }
                    }
                    if (paperdollMethod != null) break;
                } catch (Throwable ignored) {}
            }
        }
        if (paperdollMethod != null) {
            try {
                if (paperdollParamCount == 8) {
                    paperdollMethod.invoke(null, g, x1, y1, x2, y2, Float.valueOf(mouseX), Float.valueOf(mouseY), player);
                    return;
                } else if (paperdollParamCount == 10) {
                    paperdollMethod.invoke(null, g, x1, y1, x2, y2, Integer.valueOf(size), Float.valueOf(0.0625F), Float.valueOf(mouseX), Float.valueOf(mouseY), player);
                    return;
                } else if (paperdollParamCount == 9) {
                    paperdollMethod.invoke(null, g, x1, y1, x2, y2, Integer.valueOf(size), Float.valueOf(mouseX), Float.valueOf(mouseY), player);
                    return;
                }
            } catch (Throwable ignored) {}
        }
        Minecraft mc = Minecraft.getInstance();
        String name = mc.getUser() != null ? mc.getUser().getName() : player.getName().getString();
        String uuid = mc.getUser() != null && mc.getUser().getProfileId() != null ? mc.getUser().getProfileId().toString() : player.getUUID().toString();
        PlayerHeadCache.drawCompositeBody(g, mc, name, uuid, x1 + Math.max(0, (x2 - x1 - size) / 2), y1 + 4, Math.max(16, y2 - y1 - 8));
    }

    private static void regAaTex(Minecraft mc, Identifier id, String name, NativeImage img) {
        try (img) { AetheriaTextures.replace(mc, id, name, img, true, null); }
    }
    public static Holder<SoundEvent> soundHolder(SoundEvent se) { return BuiltInRegistries.SOUND_EVENT.wrapAsHolder(se); }
    public static Holder<SoundEvent> soundHolder(Holder<SoundEvent> h) { return h; }

    private static void ensureTextures(Minecraft mc) {
        if (texturesInit || mc == null) return;
        texturesInit = true;
        try {
            int s = 512; double center = 256.0, rad = 255.0;
            NativeImage circleImg = new NativeImage(NativeImage.Format.RGBA, s, s, false);
            for (int py = 0; py < s; py++) {
                for (int px = 0; px < s; px++) {
                    double d = Math.hypot(px + 0.5 - center, py + 0.5 - center);
                    double aFill = Math.max(0.0, Math.min(1.0, (rad - d) * 0.5));
                    circleImg.setPixel(px, py, (((int) Math.round(aFill * 255.0)) << 24) | 0x00FFFFFF);
                }
            }
            regAaTex(mc, CIRCLE_TEX, "aetheria_circle_aa_512", circleImg);
        } catch (Throwable ignored) {}
    }

    private static Identifier getRingTex(Minecraft mc, int r, int t) {
        int cr = Math.max(2, Math.min(128, r));
        int ct = Math.max(1, Math.min(3, t));
        int key = (cr << 4) | ct;
        Identifier existing = RING_CACHE.get(Integer.valueOf(key));
        if (existing != null) return existing;

        int sc = 2;
        int texSz = cr * 2 * sc;
        double center = cr * sc;
        double rOut = cr * sc;
        double rIn = Math.max(0.0, (cr - ct) * sc);

        NativeImage img = new NativeImage(NativeImage.Format.RGBA, texSz, texSz, false);
        for (int py = 0; py < texSz; py++) {
            for (int px = 0; px < texSz; px++) {
                double d = Math.hypot(px + 0.5 - center, py + 0.5 - center);
                double aOut = Math.max(0.0, Math.min(1.0, rOut - d + 0.5));
                double aIn = (ct >= cr) ? 1.0 : Math.max(0.0, Math.min(1.0, d - rIn + 0.5));
                double a = Math.min(aOut, aIn);
                img.setPixel(px, py, (((int) Math.round(a * 255.0)) << 24) | 0x00FFFFFF);
            }
        }
        Identifier id = Identifier.fromNamespaceAndPath("aetheria", "ring_rt_" + cr + "_" + ct);
        regAaTex(mc, id, "aetheria_ring_" + cr + "_" + ct, img);
        RING_CACHE.put(Integer.valueOf(key), id);
        return id;
    }

    private static boolean checkDebugOverlayVisible(Minecraft mc) {
        if (!debugChecked && mc != null) {
            debugChecked = true;
            try {
                Object entries = mc.getClass().getField("debugEntries").get(mc);
                if (entries != null) { debugTarget = entries; debugMethod = entries.getClass().getMethod("isOverlayVisible"); }
            } catch (Throwable ignored) {}
            if (debugMethod == null) {
                try {
                    Object ov = mc.getClass().getMethod("getDebugOverlay").invoke(mc);
                    if (ov != null) { debugTarget = ov; debugMethod = ov.getClass().getMethod("showDebugScreen"); }
                } catch (Throwable ignored) {}
            }
        }
        if (debugTarget != null && debugMethod != null) {
            try { return Boolean.TRUE.equals(debugMethod.invoke(debugTarget)); } catch (Throwable ignored) {}
        }
        return false;
    }

    private static boolean checkEntityHitboxesEnabled(Minecraft mc) {
        if (!hitboxChecked && mc != null) {
            hitboxChecked = true;
            try {
                if (debugTarget == null) checkDebugOverlayVisible(mc);
                if (debugTarget != null) {
                    Class<?> cls = Class.forName("net.minecraft.client.gui.components.debug.DebugScreenEntries");
                    hitboxEntryObj = cls.getField("ENTITY_HITBOXES").get(null);
                    for (Method m : debugTarget.getClass().getMethods()) {
                        if ("isCurrentlyEnabled".equals(m.getName()) && m.getParameterCount() == 1) {
                            hitboxEnabledMethod = m;
                            break;
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (debugTarget != null && hitboxEnabledMethod != null && hitboxEntryObj != null) {
            try { return Boolean.TRUE.equals(hitboxEnabledMethod.invoke(debugTarget, hitboxEntryObj)); } catch (Throwable ignored) {}
        }
        return false;
    }

        public static void emitWorldGizmosFallback(Minecraft mc) {
        if (System.nanoTime() - lastFrameGizmoNs > 80_000_000L) {
            emitFrameGizmos(mc, 1.0F);
        }
    }

    public static void emitWorldGizmos(Minecraft mc) { emitFrameGizmos(mc, 1.0F); }

    public static void emitFrameGizmos(Minecraft mc, float partialTicks) {
        if (mc == null || mc.player == null || mc.level == null) return;
        lastFrameGizmoNs = System.nanoTime();
        AmbientEffectsEngine.emitGizmos(mc);
        WorldOverlaysEngine.emitGizmos(mc);
        ClientConfig cfg = ClientConfig.get();
        String curDim = mc.level.dimension().identifier().toString();

        String wpStyleG = cfg.getString("wp_style", "lunar");
        if (cfg.getBool("wp_world_markers", true) && ("block".equalsIgnoreCase(wpStyleG) || "beacon".equalsIgnoreCase(wpStyleG) || cfg.getBool("wp_beam_beacon", true))) {
            boolean sync = cfg.getBool("wp_nether_sync", true);
            for (ClientConfig.Waypoint wp : cfg.waypoints) {
                double[] pos = ClientState.resolveWaypointCoords(wp, curDim, sync);
                if (pos == null) continue;
                int col = ClientState.parseHexColor(wp.color, 0xFF22D3EE);
                String effSt = (wp.style != null && !wp.style.isEmpty() && !"global".equalsIgnoreCase(wp.style)) ? wp.style : wpStyleG;
                if ("block".equalsIgnoreCase(effSt)) {
                    AABB box = new AABB(pos[0], pos[1], pos[2], pos[0] + 1.0, pos[1] + 1.0, pos[2] + 1.0).inflate(0.015);
                    Gizmos.cuboid(box, GizmoStyle.strokeAndFill(col, 2.5F, ClientState.withAlpha(col, 65))).setAlwaysOnTop();
                }
                if ("beacon".equalsIgnoreCase(effSt) || ("lunar".equalsIgnoreCase(effSt) && cfg.getBool("wp_beam_beacon", true))) {
                    AABB beamBox = new AABB(pos[0] + 0.35, pos[1] + 1.0, pos[2] + 0.35, pos[0] + 0.65, pos[1] + 190.0, pos[2] + 0.65);
                    Gizmos.cuboid(beamBox, GizmoStyle.fill(ClientState.withAlpha(col, "beacon".equalsIgnoreCase(effSt) ? 85 : 50)));
                }
            }
        }

        if (cfg.getBool("hb_enabled", false) && (!cfg.getBool("hb_only_f3b", false) || checkEntityHitboxesEnabled(mc))) {
            String colorMode = cfg.getString("hb_color_mode", "single");
            boolean chroma = cfg.getBool("hb_chroma", false) || "chroma".equalsIgnoreCase(colorMode);
            int baseCol = chroma ? ClientState.getChromaColor(1.5, 0.85, 45.0, 0.5, 0.5)
                : ClientState.parseHexColor(cfg.getString("hb_color", "#22d3ee"), 0xFF22D3EE);
            float lw = (float) Math.max(1.0, Math.min(5.0, cfg.getDouble("hb_line_width", 2.0)));
            double fillAlpha = cfg.getDouble("hb_fill_alpha", 0.12);
            boolean doPlayers = cfg.getBool("hb_players", true), doMobs = cfg.getBool("hb_mobs", true);
            boolean doItems = cfg.getBool("hb_items", false), doProj = cfg.getBool("hb_projectiles", true);
            boolean hideSelf = cfg.getBool("hb_hide_self", true), eyeLine = cfg.getBool("hb_eye_line", true), lookVec = cfg.getBool("hb_look_vec", true);
            boolean velVec = cfg.getBool("hb_velocity_vec", false), hurtRing = cfg.getBool("hb_hurtbox_ring", false);
            boolean hoverHl = cfg.getBool("hb_hover_highlight", true), hitHl = cfg.getBool("hb_hit_highlight", true);
            int hoverCol = ClientState.parseHexColor(cfg.getString("hb_hover_color", "#10b981"), 0xFF10B981);
            int hitCol = ClientState.parseHexColor(cfg.getString("hb_hit_color", "#ef4444"), 0xFFEF4444);
            double maxDist = Math.max(12.0, Math.min(64.0, cfg.getDouble("hb_max_dist", 48.0)));
            double maxDistSq = maxDist * maxDist;
            Entity crossEntity = (mc.hitResult instanceof EntityHitResult ehr) ? ehr.getEntity() : null;

            for (Entity e : mc.level.entitiesForRendering()) {
                if (e == mc.player && hideSelf) continue;
                if (e.distanceToSqr(mc.player) > maxDistSq) continue;
                boolean isPlayer = e instanceof Player, isItem = e instanceof ItemEntity, isProj = e instanceof Projectile;
                boolean isMob = e instanceof LivingEntity && !isPlayer;
                if (!((isPlayer && doPlayers) || (isItem && doItems) || (isProj && doProj) || (isMob && doMobs))) continue;

                int col = baseCol;
                if (!chroma && "by_type".equalsIgnoreCase(colorMode)) {
                    col = isPlayer ? 0xFF22D3EE : (isProj ? 0xFFFACC15 : (isItem ? 0xFFA855F7 : 0xFF4ADE80));
                }
                if (hitHl && e instanceof LivingEntity le && le.hurtTime > 0) col = hitCol;
                else if (hoverHl && e == crossEntity) col = hoverCol;

                Vec3 lerpPos = e.getPosition(partialTicks);
                AABB bb = e.getBoundingBox().move(lerpPos.x - e.getX(), lerpPos.y - e.getY(), lerpPos.z - e.getZ());
                int fill = ClientState.scaleAlpha(col, fillAlpha);
                Gizmos.cuboid(bb, (fill >>> 24) > 2 ? GizmoStyle.strokeAndFill(col, lw, fill) : GizmoStyle.stroke(col, lw));

                if (hurtRing) {
                    float rad = (float) Math.max(0.35, Math.max(bb.getXsize(), bb.getZsize()) * 0.5 + 0.12);
                    Gizmos.circle(new Vec3(lerpPos.x, bb.minY + 0.03, lerpPos.z), rad, GizmoStyle.stroke(ClientState.withAlpha(col, 165), 1.4F));
                }
                if (velVec) {
                    Vec3 vel = e.getDeltaMovement();
                    if (vel.lengthSqr() > 0.0004) {
                        Vec3 center = bb.getCenter();
                        Gizmos.arrow(center, center.add(vel.scale(6.0)), 0xFF10B981, Math.max(1.0F, lw * 0.85F));
                    }
                }
                if (e instanceof LivingEntity le) {
                    if (eyeLine) {
                        double ey = bb.minY + le.getEyeHeight();
                        Gizmos.cuboid(new AABB(bb.minX, ey - 0.01, bb.minZ, bb.maxX, ey + 0.01, bb.maxZ), GizmoStyle.stroke(0xFFEF4444, Math.max(1.0F, lw * 0.8F)));
                    }
                    if (lookVec) {
                        Vec3 eyePos = new Vec3(lerpPos.x, bb.minY + le.getEyeHeight(), lerpPos.z);
                        Gizmos.arrow(eyePos, eyePos.add(le.getViewVector(partialTicks).scale(2.0)), 0xFF3B82F6, Math.max(1.0F, lw * 0.8F));
                    }
                }
            }
        }

        if (cfg.getBool("bb_enabled", false) && ClientState.isBreakingActive()) {
            float p = ClientState.getBreakProgress();
            int bx = ClientState.getBreakX(), by = ClientState.getBreakY(), bz = ClientState.getBreakZ();
            String style = cfg.getString("bb_style", "shrink").toLowerCase();
            int col = cfg.getBool("bb_progress_color", true)
                ? (p < 0.5F ? ClientState.lerpColor(0xFF10B981, 0xFFF59E0B, p * 2.0F) : ClientState.lerpColor(0xFFF59E0B, 0xFFEF4444, (p - 0.5F) * 2.0F))
                : ClientState.parseHexColor(cfg.getString("bb_color", "#22d3ee"), 0xFF22D3EE);
            float lw = (float) Math.max(1.0, Math.min(5.0, cfg.getDouble("bb_line_width", 2.5)));
            int fill = ClientState.scaleAlpha(col, cfg.getDouble("bb_fill_alpha", 0.30));
            AABB box;
            if ("expand".equals(style)) { double ins = 0.46 * (1.0 - p); box = new AABB(bx + ins, by + ins, bz + ins, bx + 1 - ins, by + 1 - ins, bz + 1 - ins).inflate(0.003); }
            else if ("rise".equals(style)) box = new AABB(bx, by, bz, bx + 1.0, by + Math.max(0.05, p), bz + 1.0).inflate(0.003);
            else if ("slide_down".equals(style)) box = new AABB(bx, by, bz, bx + 1.0, by + Math.max(0.05, 1.0 - p), bz + 1.0).inflate(0.003);
            else if ("pulse".equals(style)) { double w = 0.03 * Math.sin(System.currentTimeMillis() / 70.0); box = new AABB(bx, by, bz, bx + 1.0, by + 1.0, bz + 1.0).inflate(0.006 + w); }
            else { double ins = 0.45 * p; box = new AABB(bx + ins, by + ins, bz + ins, bx + 1 - ins, by + 1 - ins, bz + 1 - ins).inflate(0.002); }
            Gizmos.cuboid(box, GizmoStyle.strokeAndFill(col, lw, fill));
        }

        if (cfg.getBool("bo_enabled", false) && mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
            BlockPos bp = bhr.getBlockPos();
            BlockState bst = mc.level.getBlockState(bp);
            if (!bst.isAir()) {
                int col = cfg.getBool("bo_chroma", false)
                    ? ClientState.getChromaColor(1.5, 0.85, 45.0, 0.5, 0.5)
                    : ClientState.parseHexColor(cfg.getString("bo_color", "#22d3ee"), 0xFF22D3EE);
                float lw = (float) Math.max(1.0, Math.min(4.0, cfg.getDouble("bo_line_width", 2.0)));
                double fa = cfg.getDouble("bo_fill_alpha", 0.12);
                if (cfg.getBool("bo_pulse", false)) {
                    float pulse = 0.55F + 0.45F * (float) Math.sin(System.currentTimeMillis() / 260.0);
                    col = ClientState.scaleAlpha(col, 0.55 + 0.45 * pulse);
                    fa *= (0.45 + 0.75 * pulse);
                }
                int fill = ClientState.scaleAlpha(col, Math.min(0.65, fa));
                boolean alwaysTop = cfg.getBool("bo_always_on_top", false);
                boolean exact = cfg.getBool("bo_exact_shape", true);
                if (exact) {
                    VoxelShape vs = bst.getShape(mc.level, bp);
                    List<AABB> boxes = vs.toAabbs();
                    if (boxes != null && !boxes.isEmpty()) {
                        for (int i = 0; i < boxes.size(); i++) {
                            AABB box = boxes.get(i).move(bp).inflate(0.0025);
                            var gz = Gizmos.cuboid(box, (fill >>> 24) > 2 ? GizmoStyle.strokeAndFill(col, lw, fill) : GizmoStyle.stroke(col, lw));
                            if (alwaysTop) gz.setAlwaysOnTop();
                        }
                    } else {
                        var gz = Gizmos.cuboid(new AABB(bp).inflate(0.0025), (fill >>> 24) > 2 ? GizmoStyle.strokeAndFill(col, lw, fill) : GizmoStyle.stroke(col, lw));
                        if (alwaysTop) gz.setAlwaysOnTop();
                    }
                } else {
                    var gz = Gizmos.cuboid(new AABB(bp).inflate(0.0025), (fill >>> 24) > 2 ? GizmoStyle.strokeAndFill(col, lw, fill) : GizmoStyle.stroke(col, lw));
                    if (alwaysTop) gz.setAlwaysOnTop();
                }
            }
        }
    }
    public static void renderInGame(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden() || mc.gui.screen() instanceof HudEditorScreen) return;
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        UiBridge.UiDraw u = draw(g, mc);
        UiBridge.HudData hd = data(mc);
        WorldOverlaysEngine.renderHudOverlays(u, hd, mc, sw, sh);
        SharedHudRenderer.renderInGame(u, hd, sw, sh);
    }

    private static double[] resolveAutoHitBounds(Minecraft mc) {
        double maxReach = 3.0, minReach = 0.0, margin = 0.0;
        if (mc == null || mc.player == null) return new double[]{minReach, maxReach, margin};
        try {
            maxReach = Math.max(0.5, mc.player.entityInteractionRange());
        } catch (Throwable ignored) {}
        try {
            ItemStack main = mc.player.getMainHandItem();
            if (main != null && !main.isEmpty()) {
                Object ar = null;
                try {
                    Method m = mc.player.getClass().getMethod("getAttackRangeWith", ItemStack.class);
                    ar = m.invoke(mc.player, main);
                } catch (Throwable ignored) {}
                if (ar == null) {
                    try {
                        Class<?> dcCls = Class.forName("net.minecraft.core.component.DataComponents");
                        Object compType = dcCls.getField("ATTACK_RANGE").get(null);
                        for (Method gm : main.getClass().getMethods()) {
                            if ("get".equals(gm.getName()) && gm.getParameterCount() == 1) {
                                ar = gm.invoke(main, compType);
                                break;
                            }
                        }
                    } catch (Throwable ignored) {}
                }
                if (ar != null) {
                    try {
                        Object v = ar.getClass().getMethod("effectiveMaxRange", LivingEntity.class).invoke(ar, mc.player);
                        if (v instanceof Number n && n.doubleValue() > 0.0) maxReach = n.doubleValue();
                    } catch (Throwable t) {
                        try {
                            boolean creative = mc.player.getAbilities().instabuild;
                            Object v = ar.getClass().getMethod(creative ? "maxCreativeReach" : "maxReach").invoke(ar);
                            if (v instanceof Number n && n.doubleValue() > 0.0) maxReach = n.doubleValue();
                        } catch (Throwable ignored2) {}
                    }
                    try {
                        Object v = ar.getClass().getMethod("effectiveMinRange", LivingEntity.class).invoke(ar, mc.player);
                        if (v instanceof Number n && n.doubleValue() > 0.0) minReach = n.doubleValue();
                    } catch (Throwable t) {
                        try {
                            boolean creative = mc.player.getAbilities().instabuild;
                            Object v = ar.getClass().getMethod(creative ? "minCreativeReach" : "minReach").invoke(ar);
                            if (v instanceof Number n && n.doubleValue() > 0.0) minReach = n.doubleValue();
                        } catch (Throwable ignored2) {}
                    }
                    try {
                        Object v = ar.getClass().getMethod("hitboxMargin").invoke(ar);
                        if (v instanceof Number n && n.doubleValue() >= 0.0) margin = n.doubleValue();
                    } catch (Throwable ignored2) {}
                }
            }
        } catch (Throwable ignored) {}
        return new double[]{minReach, maxReach, margin};
    }

    private static boolean targetInView(Minecraft mc, double range, boolean playersOnly) {
        if (mc.player == null || mc.level == null) return false;
        boolean autoMode = range < 0.0;
        double minReach = 0.0, maxReach = range, margin = 0.15;
        if (autoMode) {
            double[] bounds = resolveAutoHitBounds(mc);
            minReach = bounds[0];
            maxReach = bounds[1];
            margin = Math.max(0.02, bounds[2]);
        }
        if (mc.hitResult instanceof EntityHitResult ehr) {
            Entity hit = ehr.getEntity();
            if (hit != null && hit != mc.player && (!playersOnly || hit instanceof Player)) {
                double dist = mc.player.getEyePosition(1.0F).distanceTo(ehr.getLocation());
                if (autoMode) {
                    if (dist >= Math.max(0.0, minReach - 0.1) && dist <= maxReach + 0.5) return true;
                } else if (mc.player.distanceTo(hit) <= maxReach) {
                    return true;
                }
            }
        }
        long nowMs = System.currentTimeMillis();
        if (nowMs - lastTargetCheckMs < 25L) return playersOnly ? cachedTargetPlayer : cachedTargetEntity;
        lastTargetCheckMs = nowMs;
        cachedTargetPlayer = computeTargetInView(mc, maxReach, true, minReach, margin);
        cachedTargetEntity = cachedTargetPlayer || (!playersOnly && computeTargetInView(mc, maxReach, false, minReach, margin));
        return playersOnly ? cachedTargetPlayer : cachedTargetEntity;
    }

    private static boolean computeTargetInView(Minecraft mc, double range, boolean playersOnly, double minRange, double margin) {
        Vec3 eye = mc.player.getEyePosition(1.0F), look = mc.player.getViewVector(1.0F), end = eye.add(look.scale(range));
        double blockDistSq = Double.MAX_VALUE;
        if (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
            blockDistSq = bhr.getLocation().distanceToSqr(eye);
        }
        double maxDistSq = (range + 1.5) * (range + 1.5);
        double minDistSq = minRange > 0.05 ? (minRange * minRange) : 0.0;
        for (Entity e : (playersOnly ? mc.level.players() : mc.level.entitiesForRendering())) {
            if (e == mc.player || !e.isAlive() || e.isSpectator()) continue;
            if (playersOnly && !(e instanceof Player)) continue;
            if (!playersOnly && !(e instanceof LivingEntity)) continue;
            if (e.distanceToSqr(mc.player) > maxDistSq) continue;
            double ex = e.getX() - eye.x, ey = (e.getY() + e.getBbHeight() * 0.5) - eye.y, ez = e.getZ() - eye.z;
            double fwd = ex * look.x + ey * look.y + ez * look.z;
            if (fwd < 0.0 || fwd > range + 1.5) continue;
            double perpSq = (ex * ex + ey * ey + ez * ez) - (fwd * fwd);
            if (perpSq > 2.5) continue;
            Optional<Vec3> hitOpt = e.getBoundingBox().inflate(margin).clip(eye, end);
            if (hitOpt.isPresent()) {
                double hitDistSq = hitOpt.get().distanceToSqr(eye);
                if (hitDistSq >= minDistSq && hitDistSq <= blockDistSq && mc.player.hasLineOfSight(e)) return true;
            }
        }
        return false;
    }

    private static String[] getOnlinePlayerNames(Minecraft mc) {
        if (mc == null) return new String[0];
        Set<String> seen = new LinkedHashSet<String>();
        String self = mc.getUser() != null ? mc.getUser().getName() : "";
        if (mc.getConnection() != null) {
            for (PlayerInfo pi : mc.getConnection().getOnlinePlayers()) {
                if (pi == null) continue;
                String pn = null;
                try {
                    Object prof = pi.getProfile();
                    if (prof != null) {
                        try { pn = String.valueOf(prof.getClass().getMethod("name").invoke(prof)); }
                        catch (Throwable t) { pn = String.valueOf(prof.getClass().getMethod("getName").invoke(prof)); }
                    }
                } catch (Throwable ignored) {}
                if ((pn == null || pn.isEmpty() || "null".equals(pn)) && pi.getTabListDisplayName() != null) {
                    pn = pi.getTabListDisplayName().getString().replaceAll("\\u00a7.", "").trim();
                }
                if (pn != null && !pn.isEmpty() && !"null".equals(pn) && !pn.equalsIgnoreCase(self)) seen.add(pn);
            }
        }
        if (mc.level != null) {
            for (Player p : mc.level.players()) {
                if (p == null || p == mc.player) continue;
                String pn = p.getName().getString();
                if (pn != null && !pn.isEmpty() && !pn.equalsIgnoreCase(self)) seen.add(pn);
            }
        }
        List<String> out = new ArrayList<String>(seen);
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out.toArray(new String[0]);
    }

    private static void refreshTickHudCache(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return;
        long nowMs = System.currentTimeMillis();
        boolean throttle = ClientConfig.get().getBool("perf_hud_throttle", true);
        if (throttle && mc.player == lastPlayerRef && mc.player.tickCount == cachedHudTick && (nowMs - lastHudCacheMs) < 50L) return;
        lastPlayerRef = mc.player;
        cachedHudTick = mc.player.tickCount;
        lastHudCacheMs = nowMs;

        ClientConfig cfg = ClientConfig.get();
        cDimId = mc.level.dimension().identifier().toString();
        if (mc.getSingleplayerServer() != null) {
            String lvlName = "";
            try {
                var wp = mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize();
                if (wp.getFileName() != null) lvlName = wp.getFileName().toString();
            } catch (Throwable ignored) {}
            if (lvlName == null || lvlName.isEmpty() || ".".equals(lvlName)) {
                try { lvlName = mc.getSingleplayerServer().getWorldData().getLevelName(); } catch (Throwable ignored) {}
            }
            cWorldKey = (lvlName != null && !lvlName.isEmpty()) ? ("sp:" + lvlName.toLowerCase()) : "sp:local";
        } else if (mc.getCurrentServer() != null && mc.getCurrentServer().ip != null && !mc.getCurrentServer().ip.isEmpty()) {
            cWorldKey = "srv:" + mc.getCurrentServer().ip.trim().toLowerCase();
        } else {
            cWorldKey = "global";
        }
        ClientState.setCurrentWorldKey(cWorldKey);
        cServerIp = mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "Singleplayer";

        BlockPos pPos = mc.player.blockPosition();
        String bk = mc.level.getBiome(pPos).unwrapKey().map(x -> x.identifier().getPath()).orElse("unknown");
        StringBuilder bsb = new StringBuilder();
        for (String p : bk.replace('_', ' ').split(" ")) if (!p.isEmpty()) bsb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1)).append(' ');
        cBiome = bsb.toString().trim();

        cWeather = mc.level.isThundering() ? "Thunder" : (mc.level.isRaining() ? "Rain" : "Clear");
        cBlockLight = mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pPos);
        cSkyLight = mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pPos);

        if (mc.getConnection() != null) {
            PlayerInfo pi = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (pi == null && mc.getUser() != null) pi = mc.getConnection().getPlayerInfo(mc.getUser().getProfileId());
            if (pi == null) pi = mc.getConnection().getPlayerInfo(mc.player.getName().getString());
            cPingMs = pi != null ? pi.getLatency() : 0;
            cOnlinePlayers = mc.getConnection().getOnlinePlayers().size();
        } else {
            cPingMs = 0; cOnlinePlayers = 1;
        }

        // Potions
        List<String> potOut = new ArrayList<>();
        boolean numerals = cfg.getBool("potions_numerals", true), timers = cfg.getBool("potions_timers", true);
        for (MobEffectInstance eff : mc.player.getActiveEffects()) {
            String name = eff.getEffect().value().getDisplayName().getString();
            if (numerals && eff.getAmplifier() > 0) name += " " + toRoman(eff.getAmplifier() + 1);
            if (timers) name += eff.isInfiniteDuration() ? " **:**" : (" " + (Math.max(0, eff.getDuration() / 20) / 60) + ":" + String.format("%02d", Math.max(0, eff.getDuration() / 20) % 60));
            potOut.add(name);
        }
        cPotions = potOut.isEmpty() ? new String[]{"No Potions"} : potOut.toArray(new String[0]);

        // Held & Armor
        ItemStack mh = mc.player.getMainHandItem();
        cHeldDur = (!mh.isEmpty() && mh.isDamageableItem()) ? mh.getHoverName().getString() + ": " + (mh.getMaxDamage() - mh.getDamageValue()) + "/" + mh.getMaxDamage() : "Tool: --";
        ItemStack oh = mc.player.getOffhandItem();
        cOffDur = (!oh.isEmpty() && oh.isDamageableItem()) ? "Off: " + (oh.getMaxDamage() - oh.getDamageValue()) + "/" + oh.getMaxDamage() : "Off: --";

        boolean pct = cfg.getBool("armor_percent", true);
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        List<String> armList = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            ItemStack st = mc.player.getItemBySlot(slots[i]);
            if (st.isEmpty()) cArmorSlots[i] = null;
            else if (!st.isDamageableItem()) cArmorSlots[i] = "";
            else {
                int rem = st.getMaxDamage() - st.getDamageValue();
                String v = pct ? (Math.round(100.0 * rem / st.getMaxDamage()) + "%") : (rem + "/" + st.getMaxDamage());
                cArmorSlots[i] = v;
                armList.add(slots[i].getName().substring(0, 1).toUpperCase() + ": " + v);
            }
        }
        cArmorStr = armList.isEmpty() ? "Armor: None" : String.join(" | ", armList);

        // Scoreboard
        try {
            Scoreboard sb = mc.level.getScoreboard();
            Objective obj = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
            if (obj == null) { cSbTitle = ""; cSbLines = new String[0]; }
            else {
                cSbTitle = obj.getDisplayName().getString();
                List<PlayerScoreEntry> scores = new ArrayList<>();
                for (PlayerScoreEntry e : sb.listPlayerScores(obj)) if (!e.isHidden()) scores.add(e);
                scores.sort((a, b) -> Integer.compare(b.value(), a.value()));
                int limit = Math.min(15, scores.size()); cSbLines = new String[limit];
                for (int i = 0; i < limit; i++) {
                    PlayerScoreEntry e = scores.get(i);
                    Component nameComp = e.display() != null ? e.display() : PlayerTeam.formatNameForTeam(sb.getPlayersTeam(e.owner()), e.ownerName());
                    cSbLines[i] = nameComp.getString() + "\t" + e.value();
                }
            }
        } catch (Throwable ignored) {}

        // Single-pass inventory counts + free slots
        cFreeSlots = 0; cInvPotion = 0; cInvApple = 0; cInvArrow = 0; cInvTotem = 0; cInvPearl = 0; cInvXp = 0; cInvIron = 0; cInvGold = 0; cInvDiamond = 0; cInvEmerald = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (s.isEmpty()) { cFreeSlots++; continue; }
            int cnt = s.getCount();
            if (s.is(Items.TOTEM_OF_UNDYING)) cInvTotem += cnt;
            else if (s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE)) cInvApple += cnt;
            else if (s.is(Items.ARROW) || s.is(Items.SPECTRAL_ARROW) || s.is(Items.TIPPED_ARROW)) cInvArrow += cnt;
            else if (s.is(Items.POTION) || s.is(Items.SPLASH_POTION) || s.is(Items.LINGERING_POTION)) cInvPotion += cnt;
            else if (s.is(Items.ENDER_PEARL)) cInvPearl += cnt;
            else if (s.is(Items.EXPERIENCE_BOTTLE)) cInvXp += cnt;
            else if (s.is(Items.IRON_INGOT)) cInvIron += cnt;
            else if (s.is(Items.GOLD_INGOT)) cInvGold += cnt;
            else if (s.is(Items.DIAMOND)) cInvDiamond += cnt;
            else if (s.is(Items.EMERALD)) cInvEmerald += cnt;
        }
        if (!oh.isEmpty()) {
            int cnt = oh.getCount();
            if (oh.is(Items.TOTEM_OF_UNDYING)) cInvTotem += cnt;
            else if (oh.is(Items.GOLDEN_APPLE) || oh.is(Items.ENCHANTED_GOLDEN_APPLE)) cInvApple += cnt;
            else if (oh.is(Items.ARROW) || oh.is(Items.SPECTRAL_ARROW) || oh.is(Items.TIPPED_ARROW)) cInvArrow += cnt;
            else if (oh.is(Items.POTION) || oh.is(Items.SPLASH_POTION) || oh.is(Items.LINGERING_POTION)) cInvPotion += cnt;
        }

        // Entity count (only if entity_counter HUD is enabled!)
        ClientConfig.HudModule entMod = cfg.hudModules.get("entity_counter");
        if (entMod != null && entMod.enabled) {
            int ec = 0; for (Entity ignored : mc.level.entitiesForRendering()) ec++;
            cRenderedEnts = ec;
        }
        cLookBlk = mc.hitResult instanceof BlockHitResult bhr ? mc.level.getBlockState(bhr.getBlockPos()).getBlock().getName().getString() : "Air";
        cLookEnt = mc.hitResult instanceof EntityHitResult ehr ? ehr.getEntity().getName().getString() : "None";
    }

    private static boolean textInputStarted = false;
    private static Object textInputOwner = null;

    public static void syncTextInput(Minecraft mc, Object owner, boolean wantTextInput) {
        if (mc == null) return;
        if (wantTextInput == textInputStarted && (!wantTextInput || owner == textInputOwner)) return;
        textInputStarted = wantTextInput;
        textInputOwner = wantTextInput ? owner : null;
        try {
            if (owner instanceof net.minecraft.client.gui.components.events.GuiEventListener gel) {
                try {
                    mc.getClass().getMethod("onTextInputFocusChange", net.minecraft.client.gui.components.events.GuiEventListener.class, boolean.class)
                        .invoke(mc, gel, Boolean.valueOf(wantTextInput));
                } catch (Throwable ignored) {}
            }
            Object tim = mc.getClass().getMethod("textInputManager").invoke(mc);
            if (tim != null) {
                if (wantTextInput && owner != null) {
                    try { tim.getClass().getMethod("startTextInput", Object.class).invoke(tim, owner); return; } catch (Throwable ignored) {}
                    try { tim.getClass().getMethod("onTextInputFocusChange", Object.class, boolean.class).invoke(tim, owner, Boolean.TRUE); } catch (Throwable ignored) {}
                } else {
                    try { tim.getClass().getMethod("stopTextInput").invoke(tim); return; } catch (Throwable ignored) {}
                    try { tim.getClass().getMethod("onTextInputFocusChange", Object.class, boolean.class).invoke(tim, owner, Boolean.FALSE); } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable ignored) {}
    }

    public static UiBridge.UiDraw draw(GuiGraphicsExtractor gIn, Minecraft mcIn) {
        if (gIn != null && gIn != curDrawG) SCISSOR_STACK.clear();
        curDrawG = gIn;
        if (SINGLETON_DRAW != null) return SINGLETON_DRAW;
        final Minecraft mc = Minecraft.getInstance();
        SINGLETON_DRAW = new UiBridge.UiDraw() {
            @Override public void fill(int x1, int y1, int x2, int y2, int argb) { if (curDrawG != null) curDrawG.fill(x1, y1, x2, y2, argb); }
            @Override public void text(String txt, int x, int y, int argb, boolean shadow) {
                if (curDrawG == null || txt == null) return;
                if (ClientConfig.get().getBool("ui_clean_font", true)) AetheriaCleanFont.draw(curDrawG, mc, txt, x, y, argb, shadow);
                else curDrawG.text(mc.font, txt, x, y, argb, shadow);
            }
            @Override public int textWidth(String txt) {
                if (txt == null) return 0;
                return ClientConfig.get().getBool("ui_clean_font", true) ? AetheriaCleanFont.width(mc, txt) : mc.font.width(txt);
            }
            @Override public void pushTransform(float tx, float ty, float scale) { if (curDrawG != null) { curDrawG.pose().pushMatrix(); curDrawG.pose().translate(tx, ty); curDrawG.pose().scale(scale, scale); } }
            @Override public void pushTransform(float tx, float ty, float sx, float sy) { if (curDrawG != null) { curDrawG.pose().pushMatrix(); curDrawG.pose().translate(tx, ty); curDrawG.pose().scale(sx, sy); } }
            @Override public void pushTransformMatrix(float pivotX, float pivotY, float rotRad, float sx, float sy) {
                if (curDrawG != null) {
                    curDrawG.pose().pushMatrix();
                    curDrawG.pose().translate(pivotX, pivotY);
                    if (Math.abs(rotRad) > 0.0001F) curDrawG.pose().rotate(rotRad);
                    curDrawG.pose().scale(sx, sy);
                    curDrawG.pose().translate(-pivotX, -pivotY);
                }
            }
                        @Override public void spawnPreviewMeteor() { SkyboxEngine.spawnManualMeteor(); }
            @Override public void playHitSoundPreview() {
                ClientConfig cfg = ClientConfig.get();
                String st = cfg.getString("pvp_hit_sound_type", "orb");
                var sh = switch (st) {
                    case "anvil" -> soundHolder(SoundEvents.ANVIL_LAND);
                    case "bell" -> soundHolder(SoundEvents.NOTE_BLOCK_BELL);
                    case "amethyst" -> soundHolder(SoundEvents.AMETHYST_BLOCK_CHIME);
                    case "click" -> soundHolder(SoundEvents.UI_BUTTON_CLICK);
                    default -> soundHolder(SoundEvents.EXPERIENCE_ORB_PICKUP);
                };
                float vol = (float) Math.max(0.05, Math.min(1.0, cfg.getDouble("pvp_hit_sound_vol", 0.70)));
                try { mc.getSoundManager().play(SimpleSoundInstance.forUI(sh, 1.0F, vol)); } catch (Throwable ignored) {}
            }
            @Override public void playKillFxPreview() {
                ClientConfig cfg = ClientConfig.get();
                String kst = cfg.getString("pvp_kill_sound_type", "ding");
                var ksh = switch (kst) {
                    case "orb" -> soundHolder(SoundEvents.EXPERIENCE_ORB_PICKUP);
                    case "levelup" -> soundHolder(SoundEvents.PLAYER_LEVELUP);
                    case "anvil" -> soundHolder(SoundEvents.ANVIL_LAND);
                    case "bell" -> soundHolder(SoundEvents.NOTE_BLOCK_BELL);
                    case "amethyst" -> soundHolder(SoundEvents.AMETHYST_BLOCK_CHIME);
                    default -> soundHolder(SoundEvents.ARROW_HIT_PLAYER);
                };
                float kvol = (float) Math.max(0.05, Math.min(1.0, cfg.getDouble("pvp_kill_sound_vol", 0.85)));
                try { mc.getSoundManager().play(SimpleSoundInstance.forUI(ksh, "ding".equals(kst) ? 1.25F : 1.0F, kvol)); } catch (Throwable ignored) {}
                if (mc.player != null && mc.level != null) {
                    Vec3 fwd = mc.player.getEyePosition(1.0F).add(mc.player.getViewVector(1.0F).scale(2.5));
                    String kfx = cfg.getString("pvp_kill_effect", "none");
                    if ("sculk".equals(kfx)) {
                        for (int i = 0; i < 14; i++) mc.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.SCULK_CHARGE_POP, fwd.x, fwd.y, fwd.z, (Math.random() - 0.5) * 0.28, Math.random() * 0.22, (Math.random() - 0.5) * 0.28);
                    } else if ("blood".equals(kfx)) {
                        for (int i = 0; i < 18; i++) mc.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.CRIT, fwd.x, fwd.y, fwd.z, (Math.random() - 0.5) * 0.35, Math.random() * 0.25, (Math.random() - 0.5) * 0.35);
                    } else if ("sparkle".equals(kfx)) {
                        for (int i = 0; i < 16; i++) mc.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.FIREWORK, fwd.x, fwd.y, fwd.z, (Math.random() - 0.5) * 0.28, 0.08 + Math.random() * 0.22, (Math.random() - 0.5) * 0.28);
                    } else if ("explosion".equals(kfx)) {
                        mc.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.EXPLOSION, fwd.x, fwd.y, fwd.z, 0.0, 0.0, 0.0);
                    } else if ("flame".equals(kfx)) {
                        for (int i = 0; i < 20; i++) mc.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.FLAME, fwd.x, fwd.y, fwd.z, (Math.random() - 0.5) * 0.28, 0.05 + Math.random() * 0.20, (Math.random() - 0.5) * 0.28);
                    } else if ("enchant".equals(kfx)) {
                        for (int i = 0; i < 22; i++) mc.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.ENCHANT, fwd.x, fwd.y + 0.5, fwd.z, (Math.random() - 0.5) * 1.4, 0.4 + Math.random() * 0.8, (Math.random() - 0.5) * 1.4);
                    }
                }
            }
            @Override public void popTransform() { if (curDrawG != null) curDrawG.pose().popMatrix(); }
                        private void drawRealGlassWindowBackdrop(int x, int y, int w, int h, int mx, int my) {
                if (mc != null && mc.level != null && DioramaEngine.draw(curDrawG, mc, x, y, w, h,
                        mc.player != null ? mc.player.getX() : 0.0,
                        mc.player != null ? mc.player.getY() + 1.5 : 64.0,
                        mc.player != null ? mc.player.getZ() : 0.0,
                        mc.player != null ? (mc.player.getYRot() + 180.0) : 0.0,
                        22.0, 18.0, 72.0, 0, true)) {
                    curDrawG.fill(x, y, x + w, y + h, 0x2005070C);
                } else {
                    curDrawG.fill(x, y, x + w, y + h / 2, 0xFF10182C);
                    curDrawG.fill(x, y + h / 2, x + w, y + h, 0xFF121A18);
                }
                drawBorder(x, y, w, h, ClientState.getThemeBorder());
                curDrawG.fill(x + w / 2 - 3, y + h / 2, x + w / 2 + 4, y + h / 2 + 1, 0xAAFFFFFF);
                curDrawG.fill(x + w / 2, y + h / 2 - 3, x + w / 2 + 1, y + h / 2 + 4, 0xAAFFFFFF);
            }

            @Override public boolean drawSkyboxPreview(int x, int y, int w, int h, float yaw, float pitch, int ticks, boolean isEnd) {
                return SkyboxEngine.renderPreviewTexture(curDrawG, mc, x, y, w, h, yaw, pitch, ticks, isEnd);
            }

            @Override public boolean drawBlockBreakPreview(int x, int y, int w, int h, String style, float progress, int col, double fillAlpha) {
                if (curDrawG == null || mc == null || w <= 2 || h <= 2) return false;
                enableScissor(x, y, x + w, y + h);
                try {
                    drawRealGlassWindowBackdrop(x, y, w, h, 0, 0);
                    int sz = Math.min(46, h - 14), bx = x + w / 2 - sz / 2, by = y + (h - sz) / 2;
                    curDrawG.blit(GuiPipeline.TEXTURED, Identifier.withDefaultNamespace("textures/block/stone.png"), bx, by, 0.0F, 0.0F, sz, sz, 16, 16, 16, 16, 0xFFFFFFFF);
                    if (!ClientConfig.get().getBool("bb_hide_vanilla", false)) {
                        int stage = Math.max(0, Math.min(9, (int) Math.floor(progress * 10.0F)));
                        curDrawG.blit(GuiPipeline.TEXTURED, Identifier.withDefaultNamespace("textures/block/destroy_stage_" + stage + ".png"), bx, by, 0.0F, 0.0F, sz, sz, 16, 16, 16, 16, 0xDDFFFFFF);
                    }
                    int rx = bx, ry = by, rw = sz, rh = sz;
                    if ("shrink".equals(style)) { int ins = Math.round((sz * 0.45F) * progress); rx += ins; ry += ins; rw = Math.max(4, sz - ins * 2); rh = Math.max(4, sz - ins * 2); }
                    else if ("expand".equals(style)) { int ins = Math.round((sz * 0.45F) * (1.0F - progress)); rx += ins; ry += ins; rw = Math.max(4, sz - ins * 2); rh = Math.max(4, sz - ins * 2); }
                    else if ("rise".equals(style)) { rh = Math.max(3, Math.round(sz * progress)); ry = by + sz - rh; }
                    else if ("slide_down".equals(style)) { rh = Math.max(3, Math.round(sz * (1.0F - progress))); ry = by + sz - rh; }
                    else { int ins = Math.round(4.0F * (0.5F + 0.5F * (float) Math.sin(progress * Math.PI * 6.0))); rx += ins; ry += ins; rw -= ins * 2; rh -= ins * 2; }
                    curDrawG.fill(rx, ry, rx + rw, ry + rh, ClientState.withAlpha(col, (int) Math.round(fillAlpha * 255.0)));
                    drawBorder(rx, ry, rw, rh, col);
                    return true;
                } finally {
                    disableScissor();
                }
            }

            @Override public boolean drawHitboxPreview(int x, int y, int w, int h, int mx, int my, boolean testHover, boolean testHit) {
                if (curDrawG == null || mc == null || mc.level == null || w <= 2 || h <= 2) return false;
                ClientConfig cfg = ClientConfig.get();
                enableScissor(x, y, x + w, y + h);
                try {
                    drawRealGlassWindowBackdrop(x, y, w, h, mx, my);
                    String cMode = cfg.getString("hb_color_mode", "single");
                    boolean ch = cfg.getBool("hb_chroma", false) || "chroma".equalsIgnoreCase(cMode);
                    int col = ch ? ClientState.getChromaColor(2.0, 0.85, 45.0, 0.5, 0.5)
                        : ClientState.parseHexColor(cfg.getString("hb_color", "#22d3ee"), 0xFF22D3EE);
                    if (testHit && cfg.getBool("hb_hit_highlight", true)) col = ClientState.parseHexColor(cfg.getString("hb_hit_color", "#ef4444"), 0xFFEF4444);
                    else if (testHover && cfg.getBool("hb_hover_highlight", true)) col = ClientState.parseHexColor(cfg.getString("hb_hover_color", "#10b981"), 0xFF10B981);
                    double fillA = cfg.getDouble("hb_fill_alpha", 0.12);
                    int thick = Math.max(1, Math.min(3, (int) Math.round(cfg.getDouble("hb_line_width", 2.0) * 0.7)));
                    int cx = x + w / 2, bx = cx - 15, by = y + 8, bw = 30, bh = h - 16, ox = 9, oy = -4;
                    if (mc.player != null) {
                        extractPaperdollCompat(curDrawG, bx, by, bx + bw, by + bh, Math.max(16, bh / 2 - 2), cx + 18, by + 12, mc.player);
                    }
                    if (fillA > 0.01) curDrawG.fill(bx, by, bx + bw, by + bh, ClientState.withAlpha(col, (int) Math.round(fillA * 255.0)));
                    drawBorder(bx + ox, by + oy, bw, bh, ClientState.withAlpha(col, 145));
                    drawLine(bx, by, bx + ox, by + oy, 1, ClientState.withAlpha(col, 165));
                    drawLine(bx + bw, by, bx + bw + ox, by + oy, 1, ClientState.withAlpha(col, 165));
                    drawLine(bx, by + bh, bx + ox, by + bh + oy, 1, ClientState.withAlpha(col, 165));
                    drawLine(bx + bw, by + bh, bx + bw + ox, by + bh + oy, 1, ClientState.withAlpha(col, 165));
                    drawRoundedOutline(bx, by, bw, bh, 0, thick, "solid", col, col);
                    if (cfg.getBool("hb_hurtbox_ring", false)) drawCircle(cx + 2, by + bh, 17, 1, ClientState.withAlpha(col, 175));
                    if (cfg.getBool("hb_eye_line", true)) curDrawG.fill(bx - 1, by + 10, bx + bw + 1, by + 12, 0xFFEF4444);
                    if (cfg.getBool("hb_look_vec", true)) drawLine(cx + 2, by + 11, cx + 34, by + 18, 2, 0xFF3B82F6);
                    if (cfg.getBool("hb_velocity_vec", false)) drawLine(cx, by + bh / 2, cx - 26, by + bh / 2 - 8, 2, 0xFF10B981);
                    return true;
                } finally {
                    disableScissor();
                }
            }

            @Override public boolean drawFirstPersonPreview(String kind, int x, int y, int w, int h) {
                if (curDrawG == null || mc == null || mc.level == null || mc.player == null || w <= 2 || h <= 2) return false;
                ClientConfig cfg = ClientConfig.get();
                enableScissor(x, y, x + w, y + h);
                try {
                    drawRealGlassWindowBackdrop(x, y, w, h, 0, 0);

                    if ("viewmodel".equals(kind)) {
                        boolean vmOn = cfg.getBool("vm_enabled", false);
                        boolean smTotem = cfg.getBool("pvp_small_totem", false);
                        boolean handSway = cfg.getBool("amb_enabled", true) && cfg.getBool("amb_hand_physics", true);
                        float bobX = handSway ? (float) (Math.cos(System.currentTimeMillis() * 0.0012) * 2.5) : 0.0F;
                        float bobY = handSway ? (float) (Math.sin(System.currentTimeMillis() * 0.0024) * 3.5) : 0.0F;
                        ItemStack mainItem = (mc.player != null && !mc.player.getMainHandItem().isEmpty())
                            ? mc.player.getMainHandItem() : new ItemStack(Items.DIAMOND_SWORD);
                        ItemStack offItem = smTotem ? new ItemStack(Items.TOTEM_OF_UNDYING)
                            : ((mc.player != null && !mc.player.getOffhandItem().isEmpty()) ? mc.player.getOffhandItem() : new ItemStack(Items.SHIELD));

                        float mSc = (float) Math.max(0.25, Math.min(1.80, vmOn ? cfg.getDouble("vm_main_scale", 1.0) : 1.0));
                        float mx = (float) (x + w - 44 + (vmOn ? cfg.getDouble("vm_main_x", 0.0) : 0.0) * 46.0) + bobX;
                        float my = (float) (y + h - 30 - (vmOn ? cfg.getDouble("vm_main_y", 0.0) : 0.0) * 36.0) + bobY;
                        curDrawG.pose().pushMatrix();
                        curDrawG.pose().translate(mx, my);
                        curDrawG.pose().scale(1.75F * mSc, 1.75F * mSc);
                        curDrawG.item(mainItem, -8, -8);
                        curDrawG.pose().popMatrix();

                        float oSc = (float) Math.max(0.25, Math.min(1.80, (vmOn ? cfg.getDouble("vm_off_scale", 1.0) : 1.0) * (smTotem ? cfg.getDouble("pvp_small_totem_scale", 0.60) : 1.0)));
                        double tyOff = smTotem ? cfg.getDouble("pvp_small_totem_y", -0.12) : 0.0;
                        float ox = (float) (x + 44 + (vmOn ? cfg.getDouble("vm_off_x", 0.0) : 0.0) * 46.0) - bobX;
                        float oy = (float) (y + h - 28 - ((vmOn ? cfg.getDouble("vm_off_y", 0.0) : 0.0) + tyOff) * 36.0) + bobY;
                        curDrawG.pose().pushMatrix();
                        curDrawG.pose().translate(ox, oy);
                        curDrawG.pose().scale(1.65F * oSc, 1.65F * oSc);
                        curDrawG.item(offItem, -8, -8);
                        curDrawG.pose().popMatrix();
                        return true;
                    }

                    if ("low_shield".equals(kind)) {
                        boolean en = cfg.getBool("pvp_low_shield", false);
                        boolean rpBlocks = ResourcePackHelper.hasCustomShield() && !cfg.getBool("pvp_low_shield_override_rp", true);
                        boolean applyLow = en && !rpBlocks;
                        float sc = (float) (applyLow ? Math.max(0.4, Math.min(1.2, cfg.getDouble("pvp_low_shield_scale", 0.85))) : 1.0);
                        double yOff = applyLow ? cfg.getDouble("pvp_low_shield_y", -0.22) : 0.0;
                        double xOff = applyLow ? cfg.getDouble("pvp_low_shield_x", 0.0) : 0.0;
                        float sx = (float) (x + 48 + xOff * 48.0);
                        float sy = (float) (y + h - 24 - yOff * 38.0);
                        curDrawG.pose().pushMatrix();
                        curDrawG.pose().translate(sx, sy);
                        curDrawG.pose().scale(1.85F * sc, 1.85F * sc);
                        curDrawG.item(new ItemStack(Items.SHIELD), -8, -8);
                        curDrawG.pose().popMatrix();
                        String lbl = rpBlocks ? "RP Active" : (Math.round(sc * 100) + "%");
                        text(lbl, x + w - textWidth(lbl) - 8, y + h / 2 - 4, rpBlocks ? 0xFF6EE7B7 : 0xFFD4D4D8, true);
                        return true;
                    }

                    if ("low_fire".equals(kind)) {
                        String curFirePack = ResourcePackHelper.getFireSourcePackId();
                        if (!curFirePack.equals(cachedFirePackId)) {
                            cachedFirePackId = curFirePack;
                            try {
                                var res = mc.getResourceManager().getResource(FIRE_PREVIEW_TEX);
                                if (res.isPresent()) {
                                    try (var is = res.get().open(); NativeImage ni = NativeImage.read(is)) {
                                        fireTexW = Math.max(1, ni.getWidth());
                                        fireTexH = Math.max(fireTexW, ni.getHeight());
                                    }
                                }
                            } catch (Throwable ignored) {}
                        }
                        boolean en = cfg.getBool("pvp_low_fire", true);
                        boolean rpBlocks = ResourcePackHelper.hasCustomFire() && !cfg.getBool("pvp_low_fire_override_rp", true);
                        boolean applyLow = en && !rpBlocks;
                        double offset = applyLow ? cfg.getDouble("pvp_low_fire_offset", -0.32) : 0.0;
                        int fh = Math.max(4, Math.min(h, (int) Math.round(h * (0.72 + offset))));
                        int frames = Math.max(1, fireTexH / fireTexW);
                        int frame = (int) ((System.currentTimeMillis() / 65L) % frames);
                        float v0 = frame * fireTexW;
                        int tileW = Math.max(24, h);
                        for (int tx = x; tx < x + w; tx += tileW) {
                            int dw = Math.min(tileW, (x + w) - tx);
                            curDrawG.blit(GuiPipeline.TEXTURED, FIRE_PREVIEW_TEX, tx, y + h - fh, 0.0F, v0, dw, fh, fireTexW, fireTexW, fireTexW, fireTexH, 0xE6FFFFFF);
                        }
                        String pctTxt = rpBlocks ? "Using Resource Pack Fire" : ("Covered: " + Math.round((fh / (float) h) * 100) + "%");
                        text(pctTxt, x + 8, y + 6, rpBlocks ? 0xFF6EE7B7 : 0xFFFFFFFF, true);
                        return true;
                    }
                    return false;
                } finally {
                    disableScissor();
                }
            }
            @Override public boolean supportsPotionIcons() { return true; }
            @Override public void drawPotionIcon(int effectIndex, int x, int y, int size) {
                if (curDrawG == null || mc.player == null) return;
                int idx = 0;
                MobEffectInstance target = null;
                for (MobEffectInstance eff : mc.player.getActiveEffects()) {
                    if (idx == effectIndex) { target = eff; break; }
                    idx++;
                }
                if (target == null) return;
                try {
                    if (!potionSpriteChecked) {
                        potionSpriteChecked = true;
                        try {
                            for (Method m : net.minecraft.client.gui.Hud.class.getMethods()) {
                                if ("getMobEffectSprite".equals(m.getName()) && m.getParameterCount() == 1) {
                                    getMobEffectSpriteMethod = m; break;
                                }
                            }
                        } catch (Throwable ignored) {}
                        try {
                            for (Method m : curDrawG.getClass().getMethods()) {
                                if ("blitSprite".equals(m.getName()) && m.getParameterCount() == 6
                                        && m.getParameterTypes()[1] == Identifier.class) {
                                    blitSpriteMethod = m; break;
                                }
                            }
                        } catch (Throwable ignored) {}
                    }
                    if (getMobEffectSpriteMethod != null && blitSpriteMethod != null) {
                        Object sprite = getMobEffectSpriteMethod.invoke(null, target.getEffect());
                        if (sprite instanceof Identifier id) {
                            blitSpriteMethod.invoke(curDrawG, GuiPipeline.TEXTURED, id, x, y, size, size);
                            return;
                        }
                    }
                } catch (Throwable ignored) {}
                float sc = size / 16.0F;
                curDrawG.pose().pushMatrix();
                curDrawG.pose().translate(x, y);
                curDrawG.pose().scale(sc, sc);
                curDrawG.item(new ItemStack(Items.POTION), 0, 0);
                curDrawG.pose().popMatrix();
            }
            @Override public boolean supportsItemIcons() { return true; }
            @Override public boolean supportsModIcons() { return true; }
            @Override public void drawVectorGlyph(String kind, float cx, float cy, float size, float rotRad, int col) { AetheriaIcons.drawGlyph(curDrawG, mc, kind, cx, cy, size, rotRad, col); }
            @Override public void drawModIcon(String modId, int x, int y, float scale, int col) { AetheriaIcons.draw(curDrawG, mc, modId, x, y, scale, col); }
            @Override public void enableScissor(int x1, int y1, int x2, int y2) {
                boolean pushed = curDrawG != null && x2 > x1 && y2 > y1;
                SCISSOR_STACK.push(Boolean.valueOf(pushed));
                if (pushed) curDrawG.enableScissor(x1, y1, x2, y2);
            }
            @Override public void disableScissor() {
                boolean pushed = !SCISSOR_STACK.isEmpty() && SCISSOR_STACK.pop().booleanValue();
                if (pushed && curDrawG != null) curDrawG.disableScissor();
            }
            @Override public void sendChatMessage(String text) {
                if (mc == null || mc.player == null || mc.player.connection == null || text == null || text.trim().isEmpty()) return;
                String msg = text.trim();
                if (msg.startsWith("/")) mc.player.connection.sendCommand(msg.substring(1));
                else mc.player.connection.sendChat(msg);
            }
            @Override public void blurBackground() { if (curDrawG != null && mc.level != null && lastBlurredFrameCtx != curDrawG) { lastBlurredFrameCtx = curDrawG; try { curDrawG.blurBeforeThisStratum(); } catch (Throwable ignored) {} } }
            @Override public boolean renderServerIcon(String address, int x, int y, int size) { return ServerListBridge.drawServerIcon(curDrawG, mc, address, x, y, size); }
            @Override public String getLiveServerMotd(String address) { return ServerListBridge.getLiveMotd(address); }
            @Override public boolean supportsPlayerHead() { return true; }
            @Override public void drawPlayerHead(String name, String uuid, int x, int y, int size) {
                if (curDrawG == null || mc == null || name == null || name.isEmpty()) return;
                try {
                    String selfName = mc.getUser() != null ? mc.getUser().getName() : "";
                    if (ClientState.shouldHideSkin(name, selfName)) { PlayerHeadCache.drawHead(curDrawG, mc, name, uuid, x, y, size); return; }
                    if (PlayerHeadCache.getCustomSkinTex(name) != null) { PlayerHeadCache.drawHead(curDrawG, mc, name, uuid, x, y, size); return; }
                    PlayerInfo pi = mc.getConnection() != null ? mc.getConnection().getPlayerInfo(name) : null;
                    if (pi != null) { net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(curDrawG, pi.getSkin(), x, y, size); return; }
                    PlayerHeadCache.drawHead(curDrawG, mc, name, uuid, x, y, size);
                } catch (Throwable ignored) {}
            }
            @Override public boolean drawTitleBackground(String style, int sw, int sh, float parX, float parY, int accent, double speed, double blur, double dim, String panoPreset) {
                return TitleBgEngine.draw(curDrawG, mc, style, sw, sh, parX, parY, accent, speed, blur, dim, panoPreset);
            }
            @Override public void triggerBgTransition(float yawImpulse, float fovImpulse) {
                TitleBgEngine.triggerTransition(yawImpulse, fovImpulse);
            }
            @Override public void syncServerListFromGame() { ServerListBridge.syncFromGame(mc); }
            @Override public void addGameServer(String name, String address) { ServerListBridge.addServer(mc, name, address); }
            @Override public void removeGameServer(String address) { ServerListBridge.removeServer(mc, address); }
            @Override public void editGameServer(String oldAddress, String newName, String newAddress) { ServerListBridge.editServer(mc, oldAddress, newName, newAddress); }
            @Override public void swapGameServers(String addrA, String addrB) { ServerListBridge.swapServers(mc, addrA, addrB); }
            @Override public String currentUsername() { return mc.getUser() != null ? mc.getUser().getName() : "Player"; }
            @Override public String currentUuid() { return mc.getUser() != null && mc.getUser().getProfileId() != null ? mc.getUser().getProfileId().toString() : ""; }
            @Override public String[] onlinePlayerNames() { return getOnlinePlayerNames(mc); }
            @Override public String currentAccessToken() {
                try {
                    User u = mc.getUser();
                    if (u != null) {
                        for (String m : new String[]{"getAccessToken", "accessToken"}) {
                            try {
                                Object tok = u.getClass().getMethod(m).invoke(u);
                                if (tok instanceof String s && !s.isEmpty() && !"0".equals(s)) return s;
                            } catch (Throwable ignored) {}
                        }
                    }
                } catch (Throwable ignored) {}
                return "";
            }
            @Override public String currentAccountType() {
                String tok = currentAccessToken();
                if (tok != null && tok.length() > 16) return "msa";
                ClientConfig.AccountEntry curAcc = ClientConfig.get().findAccount(ClientConfig.get().activeAccountId);
                if (curAcc != null && curAcc.name != null && curAcc.name.equalsIgnoreCase(currentUsername()) && "msa".equalsIgnoreCase(curAcc.type)) return "msa";
                try {
                    User u = mc.getUser();
                    if (u != null) {
                        for (String m : new String[]{"getType", "type"}) {
                            try {
                                Object val = u.getClass().getMethod(m).invoke(u);
                                if (val != null && "MSA".equalsIgnoreCase(String.valueOf(val))) return "msa";
                            } catch (Throwable ignored) {}
                        }
                        for (String m : new String[]{"getAccessToken", "accessToken"}) {
                            try {
                                Object tok = u.getClass().getMethod(m).invoke(u);
                                if (tok instanceof String && ((String) tok).length() > 16) return "msa";
                            } catch (Throwable ignored) {}
                        }
                    }
                } catch (Throwable ignored) {}
                return "offline";
            }
            @Override public int liveFps() { return mc.getFps(); }
            @Override public String mcVersion() {
                try {
                    Object v = SharedConstants.getCurrentVersion();
                    for (String m : new String[]{"name", "getName", "id"}) {
                        try {
                            Object r = v.getClass().getMethod(m).invoke(v);
                            if (r != null && !String.valueOf(r).isEmpty()) return String.valueOf(r);
                        } catch (Throwable ignored) {}
                    }
                } catch (Throwable ignored) {}
                return "26.4";
            }
            @Override public void drawMinimapTerrain(int x, int y, int size, boolean circle, double zoom) { MapEngine.drawMinimap(curDrawG, mc, x, y, size, circle, zoom); }
            @Override public boolean supportsStructureIcons() { return true; }
            @Override public void drawStructureIcon(String type, int x, int y, float scale, boolean dimmed) {
                if (curDrawG == null) return;
                ItemStack st;
                if ("ancient_city".equals(type)) st = new ItemStack(Items.SCULK);
                else if ("village".equals(type)) st = new ItemStack(Items.BELL);
                else if ("monument".equals(type)) st = new ItemStack(Items.PRISMARINE_BRICKS);
                else if ("fortress".equals(type)) st = new ItemStack(Items.NETHER_BRICKS);
                else if ("bastion".equals(type)) st = new ItemStack(Items.GILDED_BLACKSTONE);
                else if ("stronghold".equals(type)) st = new ItemStack(Items.END_PORTAL_FRAME);
                else if ("mansion".equals(type)) st = new ItemStack(Items.DARK_OAK_LOG);
                else if ("trial_chamber".equals(type)) st = new ItemStack(Items.TRIAL_KEY);
                else if ("outpost".equals(type)) st = new ItemStack(Items.CROSSBOW);
                else if ("portal".equals(type)) st = new ItemStack(Items.CRYING_OBSIDIAN);
                else if ("temple".equals(type)) st = new ItemStack(Items.CHISELED_SANDSTONE);
                else if ("end_city".equals(type)) st = new ItemStack(Items.PURPUR_BLOCK);
                else st = new ItemStack(Items.COMPASS);
                curDrawG.pose().pushMatrix();
                curDrawG.pose().translate(x, y);
                curDrawG.pose().scale(scale, scale);
                curDrawG.item(st, 0, 0);
                curDrawG.pose().popMatrix();
                if (dimmed) {
                    int sz = Math.max(6, Math.round(16.0F * scale));
                    curDrawG.fill(x, y, x + sz, y + sz, 0x9909090B);
                }
            }
            @Override public void drawWorldMapTiles(int x, int y, int w, int h, double centerX, double centerZ, double blocksPerPx) { MapEngine.drawWorldMap(curDrawG, mc, x, y, w, h, centerX, centerZ, blocksPerPx); }
            @Override public boolean supports3dDiorama() { return true; }
            @Override public boolean drawWorldDiorama(int x, int y, int w, int h, double targetX, double targetY, double targetZ, double yawDeg, double pitchDeg, double distance, double fovDeg, int lightMode, boolean moving) {
                return DioramaEngine.draw(curDrawG, mc, x, y, w, h, targetX, targetY, targetZ, yawDeg, pitchDeg, distance, fovDeg, lightMode, moving);
            }
            @Override public boolean drawWorldDiorama(int x, int y, int w, int h, double targetX, double targetY, double targetZ, double yawDeg, double pitchDeg, double distance, double fovDeg, int lightMode, boolean moving, int cutawayY) {
                return DioramaEngine.draw(curDrawG, mc, x, y, w, h, targetX, targetY, targetZ, yawDeg, pitchDeg, distance, fovDeg, lightMode, moving, cutawayY);
            }
            @Override public int[] pickDioramaBlock(int sw, int sh, int mx, int my, double targetX, double targetY, double targetZ, double yawDeg, double pitchDeg, double distance, double fovDeg) {
                return DioramaEngine.pickBlock(mc, sw, sh, mx, my, targetX, targetY, targetZ, yawDeg, pitchDeg, distance, fovDeg);
            }
            @Override public String getDioramaBlockName(int wx, int wy, int wz) {
                if (mc != null && mc.level != null) {
                    BlockPos bp = new BlockPos(wx, wy, wz);
                    if (mc.level.getChunkSource().getChunkNow(wx >> 4, wz >> 4) != null) {
                        BlockState st = mc.level.getBlockState(bp);
                        if (!st.isAir()) return st.getBlock().getName().getString();
                    }
                }
                DioramaEngine.Chunk3D ch = MapEngine.getChunk3D(mc, wx >> 4, wz >> 4);
                if (ch != null) {
                    int idx = ((wz & 15) << 4) | (wx & 15);
                    return DioramaEngine.matName(ch.primaryMat(idx));
                }
                return "";
            }
            @Override public int getSurfaceYAt(int wx, int wz, int fallbackY) { return MapEngine.getSurfaceYAt(mc, wx, wz, fallbackY); }
            @Override public String[] getCustomBgSlots() { return CustomBgManager.getSlotSummaries(); }
            @Override public String[] listSkyboxImages() { return SkyboxEngine.listAvailableImages(); }
            @Override public void openSkyboxesFolder() { SkyboxEngine.openSkyboxesFolder(); }
            @Override public int saveDioramaAsTitleBg(int slotIndex, String customName, double targetX, double targetY, double targetZ, double yawDeg, double pitchDeg, double distance, int lightMode) { return CustomBgManager.saveCurrentDiorama(mc, slotIndex, customName, targetX, targetY, targetZ, yawDeg, pitchDeg, distance, lightMode); }
            @Override public boolean deleteCustomBgSlot(int slotIndex) { return CustomBgManager.deleteSlot(slotIndex); }
            @Override public String clipboardText() { try { return mc.keyboardHandler.getClipboard(); } catch (Throwable t) { return ""; } }
            @Override public void setClipboardText(String txt) { try { mc.keyboardHandler.setClipboard(txt == null ? "" : txt); } catch (Throwable ignored) {} }
            @Override public String lastServerIp() { return mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "Singleplayer"; }
                        @Override public void pickSkinPngAsync(java.util.function.Consumer<byte[]> onPicked) {
                Thread pt = new Thread(() -> {
                    String picked = null;
                    try {
                        Class<?> tf = Class.forName("org.lwjgl.util.tinyfd.TinyFileDialogs");
                        Class<?> mem = Class.forName("org.lwjgl.system.MemoryStack");
                        Object stack = mem.getMethod("stackPush").invoke(null);
                        try {
                            Object ptrBuf = mem.getMethod("mallocPointer", int.class).invoke(stack, 1);
                            Object pat = mem.getMethod("UTF8", CharSequence.class).invoke(stack, "*.png");
                            ptrBuf.getClass().getMethod("put", java.nio.ByteBuffer.class).invoke(ptrBuf, pat);
                            ptrBuf.getClass().getMethod("flip").invoke(ptrBuf);
                            Object res = tf.getMethod("tinyfd_openFileDialog", CharSequence.class, CharSequence.class, ptrBuf.getClass(), CharSequence.class, boolean.class)
                                .invoke(null, "Select Minecraft Skin (.png)", "", ptrBuf, "PNG Images (*.png)", Boolean.FALSE);
                            if (res != null) picked = res.toString();
                        } finally {
                            mem.getMethod("close").invoke(stack);
                        }
                    } catch (Throwable ignored) {}
                    if (picked == null || picked.isEmpty()) {
                        try {
                            javax.swing.JFileChooser fc = new javax.swing.JFileChooser();
                            fc.setDialogTitle("Select Minecraft Skin (.png)");
                            fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("PNG Skin (*.png)", "png"));
                            if (fc.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION && fc.getSelectedFile() != null) {
                                picked = fc.getSelectedFile().getAbsolutePath();
                            }
                        } catch (Throwable ignored) {}
                    }
                    if (picked != null && !picked.trim().isEmpty()) {
                        try {
                            byte[] bytes = java.nio.file.Files.readAllBytes(java.nio.file.Path.of(picked.trim()));
                            if (onPicked != null) onPicked.accept(bytes);
                        } catch (Throwable ex) {
                            MicrosoftAuth.statusMsg = "Could not read skin file: " + ex.getMessage();
                        }
                    }
                }, "aetheria-skin-picker");
                pt.setDaemon(true);
                pt.start();
            }
            @Override public void applyLiveSkinFromUsername(String targetUser, String sourceUsername, boolean slim) {
                PlayerHeadCache.applySkinFromUsernameAsync(mc, targetUser, sourceUsername, slim);
            }
            @Override public void applyLiveSkinFromPng(String targetUser, byte[] pngBytes, boolean slim) {
                PlayerHeadCache.applyCustomSkinBytes(mc, targetUser, pngBytes, slim, true);
            }
            @Override public void resetLiveSkin(String targetUser) {
                PlayerHeadCache.clearCustomSkin(targetUser);
            }
            @Override public byte[] getLiveSkinBytes(String targetUser) {
                return PlayerHeadCache.getCustomSkinBytes(targetUser);
            }
            @Override public void drawSkinComposite(String username, String uuid, int x, int y, int size, boolean slim) {
                PlayerHeadCache.drawCompositeBody(curDrawG, mc, username, uuid, x, y, size);
            }
            @Override public void openUrl(String url) {
                try {
                    String os = System.getProperty("os.name", "").toLowerCase();
                    if (os.contains("win")) new ProcessBuilder("cmd", "/c", "start", "", url).start();
                    else if (os.contains("mac")) new ProcessBuilder("open", url).start();
                    else new ProcessBuilder("xdg-open", url).start();
                } catch (Throwable ignored) {}
            }
            @Override public boolean switchAccount(String username, String uuidStr) {
                return switchAccount(username, uuidStr, "", "offline");
            }
            @Override public boolean switchAccount(String username, String uuidStr, String accessToken, String accountType) {
                try {
                    if (username == null || username.trim().isEmpty()) return false;
                    String clean = username.trim();
                    boolean isMsa = "msa".equalsIgnoreCase(accountType) && accessToken != null && !accessToken.isEmpty();
                    String fmtUuid = MicrosoftAuth.formatUuid(uuidStr);
                    UUID id = (!fmtUuid.isEmpty()) ? UUID.fromString(fmtUuid) : UUID.nameUUIDFromBytes(("OfflinePlayer:" + clean).getBytes(StandardCharsets.UTF_8));
                    String tok = isMsa ? accessToken : "0";
                    for (Constructor<?> c : User.class.getConstructors()) {
                        Class<?>[] pt = c.getParameterTypes();
                        if (pt.length == 6 && pt[0] == String.class && pt[1] == UUID.class && pt[2] == String.class) {
                            Object uType = resolveUserType(pt[5], isMsa);
                            ((MinecraftAccessor) (Object) mc).aetheria$setUser((User) c.newInstance(clean, id, tok, Optional.empty(), Optional.empty(), uType));
                            return true;
                        }
                        if (pt.length == 5 && pt[0] == String.class && pt[1] == UUID.class && pt[2] == String.class) {
                            Object arg4 = (pt[4] == Optional.class) ? Optional.empty() : resolveUserType(pt[4], isMsa);
                            ((MinecraftAccessor) (Object) mc).aetheria$setUser((User) c.newInstance(clean, id, tok, Optional.empty(), arg4));
                            return true;
                        }
                    }
                } catch (Throwable ignored) {}
                return false;
            }
            @Override public void playClickSound() { if (ClientConfig.get().getBool("ui_click_sound", true)) mc.getSoundManager().play(SimpleSoundInstance.forUI(soundHolder(SoundEvents.UI_BUTTON_CLICK))); }
            @Override public void drawNamedItemIcon(String itemKey, int x, int y) {
                if (curDrawG == null) return;
                if (mc == null || mc.level == null) {
                    String ch = "totem".equals(itemKey) ? "T" : ("apple".equals(itemKey) ? "G" : ("pearl".equals(itemKey) ? "P" : ("arrow".equals(itemKey) ? "A" : "X")));
                    int col = "totem".equals(itemKey) ? 0xFFFACC15 : ("apple".equals(itemKey) ? 0xFFF59E0B : ("pearl".equals(itemKey) ? 0xFF22D3EE : ("arrow".equals(itemKey) ? 0xFFE4E4E7 : 0xFF84CC16)));
                    text(ch, x + 5, y + 4, col, true);
                    return;
                }
                ItemStack st = switch (itemKey) {
                    case "totem" -> new ItemStack(Items.TOTEM_OF_UNDYING);
                    case "apple" -> new ItemStack(Items.GOLDEN_APPLE);
                    case "pearl" -> new ItemStack(Items.ENDER_PEARL);
                    case "arrow" -> new ItemStack(Items.ARROW);
                    case "xp" -> new ItemStack(Items.EXPERIENCE_BOTTLE);
                    default -> ItemStack.EMPTY;
                };
                if (!st.isEmpty()) {
                    try { curDrawG.item(st, x, y); } catch (Throwable ignored) {}
                }
            }
            @Override public void drawArmorSlot(int slotIndex, int x, int y) {
                if (curDrawG == null || mc.player == null) return;
                EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
                if (slotIndex < 0 || slotIndex >= slots.length) return;
                ItemStack st = mc.player.getItemBySlot(slots[slotIndex]);
                if (!st.isEmpty()) { curDrawG.item(st, x, y); curDrawG.itemDecorations(mc.font, st, x, y); }
            }
            @Override public void drawInventorySlot(int slotIndex, int x, int y) {
                if (curDrawG == null || mc.player == null) return;
                if (slotIndex < 0 || slotIndex >= 36) return;
                ItemStack st = mc.player.getInventory().getItem(slotIndex);
                if (!st.isEmpty()) { curDrawG.item(st, x, y); curDrawG.itemDecorations(mc.font, st, x, y); }
            }
            @Override public void drawRoundedRect(int x, int y, int w, int h, int r, int argb) {
                if (curDrawG == null || w <= 0 || h <= 0 || ((argb >>> 24) & 0xFF) == 0) return;
                r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
                if (r <= 1) { curDrawG.fill(x, y, x + w, y + h, argb); return; }
                ensureTextures(mc);
                if (w > r * 2) curDrawG.fill(x + r, y, x + w - r, y + h, argb);
                if (h > r * 2 && r > 0) { curDrawG.fill(x, y + r, x + r, y + h - r, argb); curDrawG.fill(x + w - r, y + r, x + w, y + h - r, argb); }
                curDrawG.blit(GuiPipeline.TEXTURED, CIRCLE_TEX, x, y, 0.0F, 0.0F, r, r, 256, 256, 512, 512, argb);
                curDrawG.blit(GuiPipeline.TEXTURED, CIRCLE_TEX, x + w - r, y, 256.0F, 0.0F, r, r, 256, 256, 512, 512, argb);
                curDrawG.blit(GuiPipeline.TEXTURED, CIRCLE_TEX, x + w - r, y + h - r, 256.0F, 256.0F, r, r, 256, 256, 512, 512, argb);
                curDrawG.blit(GuiPipeline.TEXTURED, CIRCLE_TEX, x, y + h - r, 0.0F, 256.0F, r, r, 256, 256, 512, 512, argb);
            }
            @Override public void drawRoundedOutline(int x, int y, int w, int h, int r, int thickness, String style, int argb, int argb2) {
                if (curDrawG == null || w <= 1 || h <= 1 || thickness <= 0 || ((argb >>> 24) & 0xFF) == 0) return;
                int t = Math.max(1, Math.min(3, thickness)); r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
                if ("dashed".equalsIgnoreCase(style)) {
                    for (int sx = x + r; sx < x + w - r; sx += 6) {
                        int ex = Math.min(x + w - r, sx + 3);
                        curDrawG.fill(sx, y, ex, y + t, argb);
                        curDrawG.fill(sx, y + h - t, ex, y + h, argb2);
                    }
                    for (int sy = y + r; sy < y + h - r; sy += 6) {
                        int ey = Math.min(y + h - r, sy + 3);
                        curDrawG.fill(x, sy, x + t, ey, argb);
                        curDrawG.fill(x + w - t, sy, x + w, ey, argb2);
                    }
                } else {
                    curDrawG.fill(x + r, y, x + w - r, y + t, argb);
                    curDrawG.fill(x + r, y + h - t, x + w - r, y + h, argb2);
                    curDrawG.fill(x, y + r, x + t, y + h - r, argb);
                    curDrawG.fill(x + w - t, y + r, x + w, y + h - r, argb2);
                }
                if (r > 1) {
                    int cr = Math.min(r, 128);
                    Identifier ring = getRingTex(mc, cr, t);
                    int sc = 2, quad = cr * sc, texSz = quad * 2;
                    int midCol = ClientState.lerpColor(argb, argb2, 0.5F);
                    curDrawG.blit(GuiPipeline.TEXTURED, ring, x, y, 0.0F, 0.0F, r, r, quad, quad, texSz, texSz, argb);
                    curDrawG.blit(GuiPipeline.TEXTURED, ring, x + w - r, y, quad, 0.0F, r, r, quad, quad, texSz, texSz, "gradient".equalsIgnoreCase(style) ? midCol : argb2);
                    curDrawG.blit(GuiPipeline.TEXTURED, ring, x + w - r, y + h - r, quad, quad, r, r, quad, quad, texSz, texSz, argb2);
                    curDrawG.blit(GuiPipeline.TEXTURED, ring, x, y + h - r, 0.0F, quad, r, r, quad, quad, texSz, texSz, "gradient".equalsIgnoreCase(style) ? midCol : argb);
                }
            }
            @Override public void drawCircleFilled(int cx, int cy, int r, int argb) { if (curDrawG != null && r > 0 && ((argb >>> 24) & 0xFF) != 0) { ensureTextures(mc); curDrawG.blit(GuiPipeline.TEXTURED, CIRCLE_TEX, cx - r, cy - r, 0.0F, 0.0F, r * 2, r * 2, 512, 512, 512, 512, argb); } }
            @Override public void drawCircle(int cx, int cy, int r, int t, int col) {
                if (curDrawG != null && r > 0 && ((col >>> 24) & 0xFF) != 0) {
                    int cr = Math.max(2, Math.min(128, r));
                    int ct = Math.max(1, Math.min(3, t));
                    Identifier ring = getRingTex(mc, cr, ct);
                    int texSz = cr * 4;
                    curDrawG.blit(GuiPipeline.TEXTURED, ring, cx - r, cy - r, 0.0F, 0.0F, r * 2, r * 2, texSz, texSz, texSz, texSz, col);
                }
            }
            @Override public void drawPaperdoll(int x1, int y1, int x2, int y2, int size, float mouseX, float mouseY) {
                if (curDrawG == null || mc.player == null) return;
                try {
                    int sw = mc.getWindow().getGuiScaledWidth();
                    float lx = mouseX != 0.0F ? mouseX : (((x1 + x2) * 0.5F < sw * 0.5F) ? (x2 + 20.0F) : (x1 - 20.0F));
                    float ly = mouseY != 0.0F ? mouseY : ((y1 + y2) * 0.45F);
                    extractPaperdollCompat(curDrawG, x1, y1, x2, y2, Math.max(14, size), lx, ly, mc.player);
                } catch (Throwable ignored) {}
            }
        };
        return SINGLETON_DRAW;
    }

    public static UiBridge.HudData data(Minecraft mcIn) {
        final Minecraft mc = Minecraft.getInstance();
        refreshTickHudCache(mc);
        if (SINGLETON_DATA != null) return SINGLETON_DATA;
        SINGLETON_DATA = new UiBridge.HudData() {
            @Override public boolean isFirstPerson() { return mc.options == null || mc.options.getCameraType().isFirstPerson(); }
            @Override public boolean hasOffhandTotem() { return mc.player != null && mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING); }
            @Override public boolean hasWorld() { return mc.player != null && mc.level != null; }
            @Override public String dimensionId() { return cDimId; }
            @Override public boolean isSingleplayer() { return mc.getSingleplayerServer() != null; }
            @Override public String worldKey() { return cWorldKey; }
            @Override public boolean showSurvivalBars() { return mc.player != null && !mc.player.getAbilities().instabuild && !mc.player.isSpectator(); }
            @Override public int selectedHotbarSlot() {
                if (mc.player == null) return 0;
                try { return mc.player.getInventory().getSelectedSlot(); } catch (Throwable ignored) {}
                return 0;
            }
            @Override public int fps() { return mc.getFps(); }
            @Override public int x() { return mc.player != null ? mc.player.blockPosition().getX() : 0; }
            @Override public int y() { return mc.player != null ? mc.player.blockPosition().getY() : 64; }
            @Override public int z() { return mc.player != null ? mc.player.blockPosition().getZ() : 0; }
            @Override public String facing() { if (mc.player == null) return "North"; String n = mc.player.getDirection().getName(); return n.substring(0, 1).toUpperCase() + n.substring(1); }
            @Override public String biome() { return cBiome; }
            @Override public int pingMs() { return cPingMs; }
            @Override public boolean isSprinting() { return mc.player != null && mc.player.isSprinting(); }
            @Override public String[] activePotions() { return cPotions; }
            @Override public float yaw() { return mc.player != null ? mc.player.getYRot() : 0.0F; }
            @Override public String serverIp() { return cServerIp; }
            @Override public long dayCount() { return mc.level != null ? mc.level.getOverworldClockTime() / 24000L : 0L; }
            @Override public long worldTime() { return mc.level != null ? mc.level.getOverworldClockTime() : 6000L; }
            @Override public String heldToolDurability() { return cHeldDur; }
            @Override public String heldItemName() { return (mc.player != null && !mc.player.getMainHandItem().isEmpty()) ? mc.player.getMainHandItem().getHoverName().getString() : ""; }
            @Override public String offhandDurability() { return cOffDur; }
            @Override public String[] armorSlotReadouts() { return cArmorSlots; }
            @Override public String armorStatus() { return cArmorStr; }
            @Override public boolean isMoveW() { return mc.options != null && mc.options.keyUp.isDown(); }
            @Override public boolean isMoveA() { return mc.options != null && mc.options.keyLeft.isDown(); }
            @Override public boolean isMoveS() { return mc.options != null && mc.options.keyDown.isDown(); }
            @Override public boolean isMoveD() { return mc.options != null && mc.options.keyRight.isDown(); }
            @Override public boolean isJumpDown() { return mc.options != null && mc.options.keyJump.isDown(); }
            @Override public boolean targetPlayerInView(double range) { return targetInView(mc, range, true); }
                        @Override public boolean targetEntityInView(double range) { return targetInView(mc, range, false); }
            @Override public double targetEntityDistance(double maxRange) {
                if (mc.player == null) return -1.0;
                if (mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() != null && ehr.getEntity() != mc.player) {
                    double d = mc.player.getEyePosition(1.0F).distanceTo(ehr.getLocation());
                    if (d <= maxRange) return d;
                }
                return -1.0;
            }
            @Override public double posX() { return mc.player != null ? mc.player.getX() : 0.0; }
            @Override public double posY() { return mc.player != null ? mc.player.getY() : 64.0; }
            @Override public double posZ() { return mc.player != null ? mc.player.getZ() : 0.0; }
            @Override public float pitch() { return mc.player != null ? mc.player.getXRot() : 0.0F; }
            @Override public boolean isSneaking() { return mc.player != null && mc.player.isShiftKeyDown(); }
            @Override public boolean isMoveCtrl() { return mc.options != null && mc.options.keySprint.isDown(); }
            @Override public double camX() { Camera c = mc.gameRenderer != null ? mc.gameRenderer.mainCamera() : null; return c != null ? c.position().x : posX(); }
            @Override public double camY() { Camera c = mc.gameRenderer != null ? mc.gameRenderer.mainCamera() : null; return c != null ? c.position().y : posY() + 1.62; }
            @Override public double camZ() { Camera c = mc.gameRenderer != null ? mc.gameRenderer.mainCamera() : null; return c != null ? c.position().z : posZ(); }
            @Override public float camYaw() { Camera c = mc.gameRenderer != null ? mc.gameRenderer.mainCamera() : null; return c != null ? c.yRot() : yaw(); }
            @Override public float camPitch() { Camera c = mc.gameRenderer != null ? mc.gameRenderer.mainCamera() : null; return c != null ? c.xRot() : pitch(); }
            @Override public String scoreboardTitle() { return cSbTitle; }
            @Override public String[] scoreboardLines() { return cSbLines; }
            @Override public int moonPhase() { return (int) (((worldTime() / 24000L) % 8L + 8L) % 8L); }
            @Override public String weather() { return cWeather; }
            @Override public int blockLight() { return cBlockLight; }
            @Override public int skyLight() { return cSkyLight; }
            @Override public float health() { return mc.player != null ? mc.player.getHealth() : 20.0F; }
            @Override public float maxHealth() { return mc.player != null ? mc.player.getMaxHealth() : 20.0F; }
            @Override public float absorption() { return mc.player != null ? mc.player.getAbsorptionAmount() : 0.0F; }
            @Override public int foodLevel() { return mc.player != null ? mc.player.getFoodData().getFoodLevel() : 20; }
            @Override public float saturation() { return mc.player != null ? mc.player.getFoodData().getSaturationLevel() : 5.0F; }
            @Override public int airSupply() { return mc.player != null ? mc.player.getAirSupply() : 300; }
            @Override public int maxAirSupply() { return mc.player != null ? mc.player.getMaxAirSupply() : 300; }
            @Override public int onlinePlayers() { return cOnlinePlayers; }
            @Override public String[] onlinePlayerNames() { return getOnlinePlayerNames(mc); }
            @Override public int renderedEntities() { return cRenderedEnts; }
            @Override public int totalEntities() { return cRenderedEnts; }
            @Override public String lookingAtBlock() { return cLookBlk; }
            @Override public String lookingAtEntity() { return cLookEnt; }
            @Override public String targetName() {
                if (mc.player != null && mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le) {
                    if (ClientConfig.get().getBool("target_sticky", true)) {
                        ClientState.updateStickyTarget(le.getName().getString(), le.getHealth(), le.getMaxHealth(), le.getAbsorptionAmount(), mc.player.distanceTo(le));
                    }
                    return le.getName().getString();
                }
                return ClientConfig.get().getBool("target_sticky", true) && ClientState.hasStickyTarget() ? ClientState.getStickyTargetName() : "";
            }
            @Override public float targetHealth() {
                if (mc.player != null && mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le) return le.getHealth();
                return ClientConfig.get().getBool("target_sticky", true) && ClientState.hasStickyTarget() ? ClientState.getStickyTargetHp() : 0.0F;
            }
            @Override public float targetMaxHealth() {
                if (mc.player != null && mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le) return le.getMaxHealth();
                return ClientConfig.get().getBool("target_sticky", true) && ClientState.hasStickyTarget() ? ClientState.getStickyTargetMaxHp() : 20.0F;
            }
            @Override public double targetDistance() {
                if (mc.player != null && mc.hitResult instanceof EntityHitResult ehr) return mc.player.distanceTo(ehr.getEntity());
                return ClientConfig.get().getBool("target_sticky", true) && ClientState.hasStickyTarget() ? ClientState.getStickyTargetDist() : 0.0;
            }
            @Override public int countItem(String kw) {
                if ("potion".equals(kw)) return cInvPotion;
                if ("apple".equals(kw)) return cInvApple;
                if ("arrow".equals(kw)) return cInvArrow;
                if ("totem".equals(kw)) return cInvTotem;
                if ("pearl".equals(kw)) return cInvPearl;
                if ("xp".equals(kw)) return cInvXp;
                if ("iron".equals(kw)) return cInvIron;
                if ("gold".equals(kw)) return cInvGold;
                if ("diamond".equals(kw)) return cInvDiamond;
                if ("emerald".equals(kw)) return cInvEmerald;
                return 0;
            }
            @Override public int freeSlots() { return cFreeSlots; }
            @Override public int usedSlots() { return 36 - cFreeSlots; }
            @Override public float attackCooldownPct() { return mc.player != null ? mc.player.getAttackStrengthScale(0.0F) : 1.0F; }
            @Override public boolean isBlockingOrCooling() { return mc.player != null && mc.player.isBlocking(); }
            @Override public double fovDegrees() { return mc.options != null ? ((Number) mc.options.fov().get()).doubleValue() : 70.0; }
            @Override public double gammaPercent() { return mc.options != null ? ((Number) mc.options.gamma().get()).doubleValue() * 100.0 : 100.0; }
            @Override public boolean isF1Hidden() { return mc.gui.hud.isHidden(); }
            @Override public boolean isChatOpen() { return mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().contains("Chat"); }
            @Override public boolean isInventoryOpen() { return mc.gui.screen() != null && !isChatOpen(); }
            @Override public boolean isF3Open() { return checkDebugOverlayVisible(mc); }
        };
        return SINGLETON_DATA;
    }
    private static Object resolveUserType(Class<?> enumCls, boolean isMsa) {
        if (!enumCls.isEnum()) return null;
        Object[] vals = enumCls.getEnumConstants();
        String want = isMsa ? "MSA" : "LEGACY";
        for (Object v : vals) if (want.equalsIgnoreCase(String.valueOf(v)) || (v instanceof Enum<?> e && want.equalsIgnoreCase(e.name()))) return v;
        return vals.length > 0 ? vals[0] : null;
    }

    private static String toRoman(int n) {
        return switch (n) { case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; case 4 -> "IV"; case 5 -> "V"; case 6 -> "VI"; case 7 -> "VII"; case 8 -> "VIII"; case 9 -> "IX"; case 10 -> "X"; default -> String.valueOf(n); };
    }
}