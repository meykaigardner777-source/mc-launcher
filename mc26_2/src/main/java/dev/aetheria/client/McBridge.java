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
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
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
    private static int fireTexW = 16, fireTexH = 512;
    private static boolean fireTexChecked = false;

    private McBridge() {}

    private static void regAaTex(Minecraft mc, Identifier id, String name, NativeImage img) {
        DynamicTexture dt = new DynamicTexture(() -> name, img);
        AetheriaCleanFont.enableLinearFilter(dt);
        mc.getTextureManager().register(id, dt);
    }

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

    public static void emitWorldGizmos(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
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
            int col = cfg.getBool("hb_chroma", false)
                ? ClientState.getChromaColor(1.5, 0.85, 45.0, 0.5, 0.5)
                : ClientState.parseHexColor(cfg.getString("hb_color", "#22d3ee"), 0xFF22D3EE);
            float lw = (float) Math.max(1.0, Math.min(5.0, cfg.getDouble("hb_line_width", 2.0)));
            int fill = ClientState.scaleAlpha(col, cfg.getDouble("hb_fill_alpha", 0.12));
            boolean doPlayers = cfg.getBool("hb_players", true), doMobs = cfg.getBool("hb_mobs", true);
            boolean doItems = cfg.getBool("hb_items", false), doProj = cfg.getBool("hb_projectiles", true);
            boolean hideSelf = cfg.getBool("hb_hide_self", true), eyeLine = cfg.getBool("hb_eye_line", true), lookVec = cfg.getBool("hb_look_vec", true);

            for (Entity e : mc.level.entitiesForRendering()) {
                if (e == mc.player && hideSelf) continue;
                if (e.distanceToSqr(mc.player) > 64.0 * 64.0) continue;
                boolean match = (e instanceof Player && doPlayers) || (e instanceof ItemEntity && doItems)
                    || (e instanceof Projectile && doProj) || (e instanceof LivingEntity && !(e instanceof Player) && doMobs);
                if (!match) continue;
                AABB bb = e.getBoundingBox();
                Gizmos.cuboid(bb, (fill >>> 24) > 2 ? GizmoStyle.strokeAndFill(col, lw, fill) : GizmoStyle.stroke(col, lw));
                if (e instanceof LivingEntity) {
                    if (eyeLine) { double ey = e.getEyeY(); Gizmos.cuboid(new AABB(bb.minX, ey - 0.01, bb.minZ, bb.maxX, ey + 0.01, bb.maxZ), GizmoStyle.stroke(0xFFEF4444, Math.max(1.0F, lw * 0.8F))); }
                    if (lookVec) { Vec3 eyePos = e.getEyePosition(1.0F); Gizmos.line(eyePos, eyePos.add(e.getViewVector(1.0F).scale(2.0)), 0xFF3B82F6, Math.max(1.0F, lw * 0.8F)); }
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
            int col = cfg.getBool("bo_chroma", false)
                ? ClientState.getChromaColor(1.5, 0.85, 45.0, 0.5, 0.5)
                : ClientState.parseHexColor(cfg.getString("bo_color", "#22d3ee"), 0xFF22D3EE);
            float lw = (float) Math.max(1.0, Math.min(4.0, cfg.getDouble("bo_line_width", 2.0)));
            int fill = ClientState.scaleAlpha(col, cfg.getDouble("bo_fill_alpha", 0.12));
            AABB box = new AABB(bp).inflate(0.003);
            Gizmos.cuboid(box, (fill >>> 24) > 2 ? GizmoStyle.strokeAndFill(col, lw, fill) : GizmoStyle.stroke(col, lw));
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

    private static boolean targetInView(Minecraft mc, double range, boolean playersOnly) {
        if (mc.player == null || mc.level == null) return false;
        if (mc.hitResult instanceof EntityHitResult ehr) {
            Entity hit = ehr.getEntity();
            if (hit != null && hit != mc.player && (!playersOnly || hit instanceof Player) && mc.player.distanceTo(hit) <= range) return true;
        }
        Vec3 eye = mc.player.getEyePosition(1.0F), look = mc.player.getViewVector(1.0F), end = eye.add(look.scale(range));
        double maxDistSq = range * range;
        for (Entity e : (playersOnly ? mc.level.players() : mc.level.entitiesForRendering())) {
            if (e == mc.player || !e.isAlive() || e.isSpectator()) continue;
            if (playersOnly && !(e instanceof Player)) continue;
            if (!playersOnly && !(e instanceof LivingEntity)) continue;
            if (e.distanceToSqr(mc.player) <= maxDistSq && e.getBoundingBox().inflate(0.18).clip(eye, end).isPresent() && mc.player.hasLineOfSight(e)) return true;
        }
        return false;
    }

    public static UiBridge.UiDraw draw(GuiGraphicsExtractor g, Minecraft mc) {
        return new UiBridge.UiDraw() {
            @Override public void fill(int x1, int y1, int x2, int y2, int argb) { if (g != null) g.fill(x1, y1, x2, y2, argb); }
            @Override public void text(String txt, int x, int y, int argb, boolean shadow) {
                if (g == null || txt == null) return;
                if (ClientConfig.get().getBool("ui_clean_font", true)) AetheriaCleanFont.draw(g, mc, txt, x, y, argb, shadow);
                else g.text(mc.font, txt, x, y, argb, shadow);
            }
            @Override public int textWidth(String txt) {
                if (txt == null) return 0;
                return ClientConfig.get().getBool("ui_clean_font", true) ? AetheriaCleanFont.width(mc, txt) : mc.font.width(txt);
            }
            @Override public void pushTransform(float tx, float ty, float scale) { if (g != null) { g.pose().pushMatrix(); g.pose().translate(tx, ty); g.pose().scale(scale, scale); } }
            @Override public void pushTransform(float tx, float ty, float sx, float sy) { if (g != null) { g.pose().pushMatrix(); g.pose().translate(tx, ty); g.pose().scale(sx, sy); } }
            @Override public void popTransform() { if (g != null) g.pose().popMatrix(); }
            @Override public boolean drawFirstPersonPreview(String kind, int x, int y, int w, int h) {
                if (g == null || mc == null) return false;
                ClientConfig cfg = ClientConfig.get();
                // Clean sky/ground POV backdrop + subtle crosshair
                g.fill(x, y, x + w, y + h / 2, 0xFF1A2942);
                g.fill(x, y + h / 2, x + w, y + h, 0xFF1C2B1E);
                drawBorder(x, y, w, h, 0xFF27272A);
                g.fill(x + w / 2 - 3, y + h / 2, x + w / 2 + 4, y + h / 2 + 1, 0xAAFFFFFF);
                g.fill(x + w / 2, y + h / 2 - 3, x + w / 2 + 1, y + h / 2 + 4, 0xAAFFFFFF);

                if ("viewmodel".equals(kind)) {
                    boolean vmOn = cfg.getBool("vm_enabled", false);
                    boolean smTotem = cfg.getBool("pvp_small_totem", false);
                    ItemStack mainItem = (mc.player != null && !mc.player.getMainHandItem().isEmpty())
                        ? mc.player.getMainHandItem() : new ItemStack(Items.DIAMOND_SWORD);
                    ItemStack offItem = smTotem ? new ItemStack(Items.TOTEM_OF_UNDYING)
                        : ((mc.player != null && !mc.player.getOffhandItem().isEmpty()) ? mc.player.getOffhandItem() : new ItemStack(Items.SHIELD));

                    float mSc = (float) Math.max(0.25, Math.min(1.80, vmOn ? cfg.getDouble("vm_main_scale", 1.0) : 1.0));
                    float mx = (float) (x + w - 42 + (vmOn ? cfg.getDouble("vm_main_x", 0.0) : 0.0) * 44.0);
                    float my = (float) (y + h - 30 - (vmOn ? cfg.getDouble("vm_main_y", 0.0) : 0.0) * 34.0);
                    g.pose().pushMatrix();
                    g.pose().translate(mx, my);
                    g.pose().scale(1.65F * mSc, 1.65F * mSc);
                    g.item(mainItem, -8, -8);
                    g.pose().popMatrix();

                    float oSc = (float) Math.max(0.25, Math.min(1.80, (vmOn ? cfg.getDouble("vm_off_scale", 1.0) : 1.0) * (smTotem ? cfg.getDouble("pvp_small_totem_scale", 0.60) : 1.0)));
                    double tyOff = smTotem ? cfg.getDouble("pvp_small_totem_y", -0.12) : 0.0;
                    float ox = (float) (x + 42 + (vmOn ? cfg.getDouble("vm_off_x", 0.0) : 0.0) * 44.0);
                    float oy = (float) (y + h - 28 - ((vmOn ? cfg.getDouble("vm_off_y", 0.0) : 0.0) + tyOff) * 34.0);
                    g.pose().pushMatrix();
                    g.pose().translate(ox, oy);
                    g.pose().scale(1.55F * oSc, 1.55F * oSc);
                    g.item(offItem, -8, -8);
                    g.pose().popMatrix();
                    return true;
                }

                if ("low_shield".equals(kind)) {
                    boolean en = cfg.getBool("pvp_low_shield", false);
                    float sc = (float) (en ? Math.max(0.4, Math.min(1.2, cfg.getDouble("pvp_low_shield_scale", 0.85))) : 1.0);
                    double yOff = en ? cfg.getDouble("pvp_low_shield_y", -0.22) : 0.0;
                    double xOff = en ? cfg.getDouble("pvp_low_shield_x", 0.0) : 0.0;
                    float sx = (float) (x + 46 + xOff * 48.0);
                    float sy = (float) (y + h - 24 - yOff * 38.0);
                    g.pose().pushMatrix();
                    g.pose().translate(sx, sy);
                    g.pose().scale(1.8F * sc, 1.8F * sc);
                    g.item(new ItemStack(Items.SHIELD), -8, -8);
                    g.pose().popMatrix();
                    String lbl = Math.round(sc * 100) + "%";
                    text(lbl, x + w - textWidth(lbl) - 8, y + h / 2 - 4, 0xFFD4D4D8, true);
                    return true;
                }

                if ("low_fire".equals(kind)) {
                    if (!fireTexChecked) {
                        fireTexChecked = true;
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
                    double offset = en ? cfg.getDouble("pvp_low_fire_offset", -0.32) : 0.0;
                    int fh = Math.max(4, Math.min(h, (int) Math.round(h * (0.72 + offset))));
                    int frames = Math.max(1, fireTexH / fireTexW);
                    int frame = (int) ((System.currentTimeMillis() / 65L) % frames);
                    float v0 = frame * fireTexW;
                    int tileW = Math.max(24, h);
                    for (int tx = x; tx < x + w; tx += tileW) {
                        int dw = Math.min(tileW, (x + w) - tx);
                        g.blit(RenderPipelines.GUI_TEXTURED, FIRE_PREVIEW_TEX, tx, y + h - fh, 0.0F, v0, dw, fh, fireTexW, fireTexW, fireTexW, fireTexH, 0xE6FFFFFF);
                    }
                    String pctTxt = "Covered: " + Math.round((fh / (float) h) * 100) + "%";
                    text(pctTxt, x + 8, y + 6, 0xFFFFFFFF, true);
                    return true;
                }
                return false;
            }
            @Override public boolean supportsPotionIcons() { return true; }
            @Override public void drawPotionIcon(int effectIndex, int x, int y, int size) {
                if (g == null || mc.player == null) return;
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
                            for (Method m : g.getClass().getMethods()) {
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
                            blitSpriteMethod.invoke(g, RenderPipelines.GUI_TEXTURED, id, x, y, size, size);
                            return;
                        }
                    }
                } catch (Throwable ignored) {}
                float sc = size / 16.0F;
                g.pose().pushMatrix();
                g.pose().translate(x, y);
                g.pose().scale(sc, sc);
                g.item(new ItemStack(Items.POTION), 0, 0);
                g.pose().popMatrix();
            }
            @Override public boolean supportsItemIcons() { return true; }
            @Override public boolean supportsModIcons() { return true; }
            @Override public void drawModIcon(String modId, int x, int y, float scale, int col) { AetheriaIcons.draw(g, mc, modId, x, y, scale, col); }
            @Override public void enableScissor(int x1, int y1, int x2, int y2) { if (g != null && x2 > x1 && y2 > y1) g.enableScissor(x1, y1, x2, y2); }
            @Override public void disableScissor() { if (g != null) g.disableScissor(); }
            @Override public void sendChatMessage(String text) {
                if (mc == null || mc.player == null || mc.player.connection == null || text == null || text.trim().isEmpty()) return;
                String msg = text.trim();
                if (msg.startsWith("/")) mc.player.connection.sendCommand(msg.substring(1));
                else mc.player.connection.sendChat(msg);
            }
            @Override public void blurBackground() { if (g != null && mc.level != null && lastBlurredFrameCtx != g) { lastBlurredFrameCtx = g; try { g.blurBeforeThisStratum(); } catch (Throwable ignored) {} } }
            @Override public boolean renderServerIcon(String address, int x, int y, int size) { return ServerListBridge.drawServerIcon(g, mc, address, x, y, size); }
            @Override public String getLiveServerMotd(String address) { return ServerListBridge.getLiveMotd(address); }
            @Override public boolean supportsPlayerHead() { return true; }
            @Override public void drawPlayerHead(String name, String uuid, int x, int y, int size) {
                if (g == null || mc == null || name == null || name.isEmpty()) return;
                try {
                    PlayerInfo pi = mc.getConnection() != null ? mc.getConnection().getPlayerInfo(name) : null;
                    if (pi != null) { net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g, pi.getSkin(), x, y, size); return; }
                    PlayerHeadCache.drawHead(g, mc, name, uuid, x, y, size);
                } catch (Throwable ignored) {}
            }
            @Override public boolean drawTitleBackground(String style, int sw, int sh, float parX, float parY, int accent, double speed, double blur, double dim, String panoPreset) {
                return TitleBgEngine.draw(g, mc, style, sw, sh, parX, parY, accent, speed, blur, dim, panoPreset);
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
            @Override public String currentAccountType() {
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
                return "26.2";
            }
            @Override public void drawMinimapTerrain(int x, int y, int size, boolean circle, double zoom) { MapEngine.drawMinimap(g, mc, x, y, size, circle, zoom); }
            @Override public boolean supportsStructureIcons() { return true; }
            @Override public void drawStructureIcon(String type, int x, int y, float scale, boolean dimmed) {
                if (g == null) return;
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
                g.pose().pushMatrix();
                g.pose().translate(x, y);
                g.pose().scale(scale, scale);
                g.item(st, 0, 0);
                g.pose().popMatrix();
                if (dimmed) {
                    int sz = Math.max(6, Math.round(16.0F * scale));
                    g.fill(x, y, x + sz, y + sz, 0x9909090B);
                }
            }
            @Override public void drawWorldMapTiles(int x, int y, int w, int h, double centerX, double centerZ, double blocksPerPx) { MapEngine.drawWorldMap(g, mc, x, y, w, h, centerX, centerZ, blocksPerPx); }
            @Override public boolean supports3dDiorama() { return true; }
            @Override public boolean drawWorldDiorama(int x, int y, int w, int h, double targetX, double targetY, double targetZ, double yawDeg, double pitchDeg, double distance, double fovDeg, int lightMode, boolean moving) {
                return DioramaEngine.draw(g, mc, x, y, w, h, targetX, targetY, targetZ, yawDeg, pitchDeg, distance, fovDeg, lightMode, moving);
            }
            @Override public boolean drawWorldDiorama(int x, int y, int w, int h, double targetX, double targetY, double targetZ, double yawDeg, double pitchDeg, double distance, double fovDeg, int lightMode, boolean moving, int cutawayY) {
                return DioramaEngine.draw(g, mc, x, y, w, h, targetX, targetY, targetZ, yawDeg, pitchDeg, distance, fovDeg, lightMode, moving, cutawayY);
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
            @Override public int saveDioramaAsTitleBg(int slotIndex, String customName, double targetX, double targetY, double targetZ, double yawDeg, double pitchDeg, double distance, int lightMode) { return CustomBgManager.saveCurrentDiorama(mc, slotIndex, customName, targetX, targetY, targetZ, yawDeg, pitchDeg, distance, lightMode); }
            @Override public boolean deleteCustomBgSlot(int slotIndex) { return CustomBgManager.deleteSlot(slotIndex); }
            @Override public String clipboardText() { try { return mc.keyboardHandler.getClipboard(); } catch (Throwable t) { return ""; } }
            @Override public void setClipboardText(String txt) { try { mc.keyboardHandler.setClipboard(txt == null ? "" : txt); } catch (Throwable ignored) {} }
            @Override public String lastServerIp() { return mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "Singleplayer"; }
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
                            Object uType = resolveUserType(pt[4], isMsa);
                            ((MinecraftAccessor) (Object) mc).aetheria$setUser((User) c.newInstance(clean, id, tok, Optional.empty(), uType));
                            return true;
                        }
                    }
                } catch (Throwable ignored) {}
                return false;
            }
            @Override public void playClickSound() { if (ClientConfig.get().getBool("ui_click_sound", true)) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F)); }
            @Override public void drawArmorSlot(int slotIndex, int x, int y) {
                if (g == null || mc.player == null) return;
                EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
                if (slotIndex < 0 || slotIndex >= slots.length) return;
                ItemStack st = mc.player.getItemBySlot(slots[slotIndex]);
                if (!st.isEmpty()) { g.item(st, x, y); g.itemDecorations(mc.font, st, x, y); }
            }
            @Override public void drawRoundedRect(int x, int y, int w, int h, int r, int argb) {
                if (g == null || w <= 0 || h <= 0 || ((argb >>> 24) & 0xFF) == 0) return;
                r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
                if (r <= 1) { g.fill(x, y, x + w, y + h, argb); return; }
                ensureTextures(mc);
                g.fill(x + r, y, x + w - r, y + h, argb);
                if (h > r * 2) { g.fill(x, y + r, x + r, y + h - r, argb); g.fill(x + w - r, y + r, x + w, y + h - r, argb); }
                g.blit(RenderPipelines.GUI_TEXTURED, CIRCLE_TEX, x, y, 0.0F, 0.0F, r, r, 256, 256, 512, 512, argb);
                g.blit(RenderPipelines.GUI_TEXTURED, CIRCLE_TEX, x + w - r, y, 256.0F, 0.0F, r, r, 256, 256, 512, 512, argb);
                g.blit(RenderPipelines.GUI_TEXTURED, CIRCLE_TEX, x + w - r, y + h - r, 256.0F, 256.0F, r, r, 256, 256, 512, 512, argb);
                g.blit(RenderPipelines.GUI_TEXTURED, CIRCLE_TEX, x, y + h - r, 0.0F, 256.0F, r, r, 256, 256, 512, 512, argb);
            }
            @Override public void drawRoundedOutline(int x, int y, int w, int h, int r, int thickness, String style, int argb, int argb2) {
                if (g == null || w <= 1 || h <= 1 || thickness <= 0 || ((argb >>> 24) & 0xFF) == 0) return;
                int t = Math.max(1, Math.min(3, thickness)); r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
                if ("dashed".equalsIgnoreCase(style)) {
                    for (int sx = x + r; sx < x + w - r; sx += 6) {
                        int ex = Math.min(x + w - r, sx + 3);
                        g.fill(sx, y, ex, y + t, argb);
                        g.fill(sx, y + h - t, ex, y + h, argb2);
                    }
                    for (int sy = y + r; sy < y + h - r; sy += 6) {
                        int ey = Math.min(y + h - r, sy + 3);
                        g.fill(x, sy, x + t, ey, argb);
                        g.fill(x + w - t, sy, x + w, ey, argb2);
                    }
                } else {
                    g.fill(x + r, y, x + w - r, y + t, argb);
                    g.fill(x + r, y + h - t, x + w - r, y + h, argb2);
                    g.fill(x, y + r, x + t, y + h - r, argb);
                    g.fill(x + w - t, y + r, x + w, y + h - r, argb2);
                }
                if (r > 1) {
                    int cr = Math.min(r, 128);
                    Identifier ring = getRingTex(mc, cr, t);
                    int sc = 2, quad = cr * sc, texSz = quad * 2;
                    int midCol = ClientState.lerpColor(argb, argb2, 0.5F);
                    g.blit(RenderPipelines.GUI_TEXTURED, ring, x, y, 0.0F, 0.0F, r, r, quad, quad, texSz, texSz, argb);
                    g.blit(RenderPipelines.GUI_TEXTURED, ring, x + w - r, y, quad, 0.0F, r, r, quad, quad, texSz, texSz, "gradient".equalsIgnoreCase(style) ? midCol : argb2);
                    g.blit(RenderPipelines.GUI_TEXTURED, ring, x + w - r, y + h - r, quad, quad, r, r, quad, quad, texSz, texSz, argb2);
                    g.blit(RenderPipelines.GUI_TEXTURED, ring, x, y + h - r, 0.0F, quad, r, r, quad, quad, texSz, texSz, "gradient".equalsIgnoreCase(style) ? midCol : argb);
                }
            }
            @Override public void drawCircleFilled(int cx, int cy, int r, int argb) { if (g != null && r > 0 && ((argb >>> 24) & 0xFF) != 0) { ensureTextures(mc); g.blit(RenderPipelines.GUI_TEXTURED, CIRCLE_TEX, cx - r, cy - r, 0.0F, 0.0F, r * 2, r * 2, 512, 512, 512, 512, argb); } }
            @Override public void drawCircle(int cx, int cy, int r, int t, int col) {
                if (g != null && r > 0 && ((col >>> 24) & 0xFF) != 0) {
                    int cr = Math.max(2, Math.min(128, r));
                    int ct = Math.max(1, Math.min(3, t));
                    Identifier ring = getRingTex(mc, cr, ct);
                    int texSz = cr * 4;
                    g.blit(RenderPipelines.GUI_TEXTURED, ring, cx - r, cy - r, 0.0F, 0.0F, r * 2, r * 2, texSz, texSz, texSz, texSz, col);
                }
            }
            @Override public void drawPaperdoll(int x1, int y1, int x2, int y2, int size, float mouseX, float mouseY) {
                if (g == null || mc.player == null) return;
                try {
                    int sw = mc.getWindow().getGuiScaledWidth();
                    float lx = mouseX != 0.0F ? mouseX : (((x1 + x2) * 0.5F < sw * 0.5F) ? (x2 + 20.0F) : (x1 - 20.0F));
                    float ly = mouseY != 0.0F ? mouseY : ((y1 + y2) * 0.45F);
                    InventoryScreen.extractEntityInInventoryFollowsMouse(g, x1, y1, x2, y2, Math.max(14, size), 0.0625F, lx, ly, mc.player);
                } catch (Throwable ignored) {}
            }
        };
    }

    public static UiBridge.HudData data(Minecraft mc) {
        return new UiBridge.HudData() {
            @Override public boolean isFirstPerson() { return mc.options.getCameraType().isFirstPerson(); }
            @Override public boolean hasWorld() { return mc.player != null && mc.level != null; }
            @Override public String dimensionId() { return mc.level.dimension().identifier().toString(); }
            @Override public boolean isSingleplayer() { return mc.getSingleplayerServer() != null; }
            @Override public String worldKey() {
                if (mc.getSingleplayerServer() != null) {
                    try { String n = mc.getSingleplayerServer().getWorldData().getLevelName(); if (n != null && !n.isEmpty()) return "sp:" + n.toLowerCase(); } catch (Throwable ignored) {}
                    return "sp:local";
                }
                if (mc.getCurrentServer() != null && mc.getCurrentServer().ip != null && !mc.getCurrentServer().ip.isEmpty()) {
                    return "srv:" + mc.getCurrentServer().ip.trim().toLowerCase();
                }
                return "global";
            }
            @Override public boolean showSurvivalBars() { return mc.player != null && !mc.player.getAbilities().instabuild && !mc.player.isSpectator(); }
            @Override public int fps() { return mc.getFps(); }
            @Override public int x() { return mc.player.blockPosition().getX(); } @Override public int y() { return mc.player.blockPosition().getY(); } @Override public int z() { return mc.player.blockPosition().getZ(); }
            @Override public String facing() { String n = mc.player.getDirection().getName(); return n.substring(0, 1).toUpperCase() + n.substring(1); }
            @Override public String biome() {
                String k = mc.level.getBiome(mc.player.blockPosition()).unwrapKey().map(x -> x.identifier().getPath()).orElse("unknown");
                StringBuilder sb = new StringBuilder(); for (String p : k.replace('_', ' ').split(" ")) if (!p.isEmpty()) sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1)).append(' ');
                return sb.toString().trim();
            }
            @Override public int pingMs() {
                if (mc.getConnection() == null || mc.player == null) return 0;
                PlayerInfo pi = mc.getConnection().getPlayerInfo(mc.player.getUUID());
                if (pi == null && mc.getUser() != null) pi = mc.getConnection().getPlayerInfo(mc.getUser().getProfileId());
                if (pi == null) pi = mc.getConnection().getPlayerInfo(mc.player.getName().getString());
                if (pi == null && mc.getUser() != null) pi = mc.getConnection().getPlayerInfo(mc.getUser().getName());
                return pi != null ? pi.getLatency() : 0;
            }
            @Override public boolean isSprinting() { return mc.player.isSprinting(); }
            @Override public String[] activePotions() {
                List<String> out = new ArrayList<>();
                boolean numerals = ClientConfig.get().getBool("potions_numerals", true), timers = ClientConfig.get().getBool("potions_timers", true);
                for (MobEffectInstance eff : mc.player.getActiveEffects()) {
                    String name = eff.getEffect().value().getDisplayName().getString();
                    if (numerals && eff.getAmplifier() > 0) name += " " + toRoman(eff.getAmplifier() + 1);
                    if (timers) name += eff.isInfiniteDuration() ? " **:**" : (" " + (Math.max(0, eff.getDuration() / 20) / 60) + ":" + String.format("%02d", Math.max(0, eff.getDuration() / 20) % 60));
                    out.add(name);
                }
                return out.isEmpty() ? new String[]{"No Potions"} : out.toArray(new String[0]);
            }
            @Override public float yaw() { return mc.player.getYRot(); }
            @Override public String serverIp() { return mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "Singleplayer"; }
            @Override public long dayCount() { return mc.level.getOverworldClockTime() / 24000L; }
            @Override public long worldTime() { return mc.level.getOverworldClockTime(); }
            @Override public String heldToolDurability() { ItemStack h = mc.player.getMainHandItem(); return (!h.isEmpty() && h.isDamageableItem()) ? h.getHoverName().getString() + ": " + (h.getMaxDamage() - h.getDamageValue()) + "/" + h.getMaxDamage() : "Tool: --"; }
            @Override public String offhandDurability() { ItemStack h = mc.player.getOffhandItem(); return (!h.isEmpty() && h.isDamageableItem()) ? "Off: " + (h.getMaxDamage() - h.getDamageValue()) + "/" + h.getMaxDamage() : "Off: --"; }
            @Override public String[] armorSlotReadouts() {
                boolean pct = ClientConfig.get().getBool("armor_percent", true);
                EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
                String[] out = new String[4];
                for (int i = 0; i < 4; i++) {
                    ItemStack st = mc.player.getItemBySlot(slots[i]);
                    if (st.isEmpty()) out[i] = null; else if (!st.isDamageableItem()) out[i] = "";
                    else { int rem = st.getMaxDamage() - st.getDamageValue(); out[i] = pct ? (Math.round(100.0 * rem / st.getMaxDamage()) + "%") : (rem + "/" + st.getMaxDamage()); }
                }
                return out;
            }
            @Override public String armorStatus() {
                boolean pct = ClientConfig.get().getBool("armor_percent", true); List<String> list = new ArrayList<>();
                for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                    ItemStack st = mc.player.getItemBySlot(s);
                    if (!st.isEmpty() && st.isDamageableItem()) { int rem = st.getMaxDamage() - st.getDamageValue(); list.add(s.getName().substring(0, 1).toUpperCase() + ": " + (pct ? (Math.round(100.0 * rem / st.getMaxDamage()) + "%") : (rem + "/" + st.getMaxDamage()))); }
                }
                return list.isEmpty() ? "Armor: None" : String.join(" | ", list);
            }
            @Override public boolean isMoveW() { return mc.options.keyUp.isDown(); } @Override public boolean isMoveA() { return mc.options.keyLeft.isDown(); }
            @Override public boolean isMoveS() { return mc.options.keyDown.isDown(); } @Override public boolean isMoveD() { return mc.options.keyRight.isDown(); }
            @Override public boolean isJumpDown() { return mc.options.keyJump.isDown(); }
            @Override public boolean targetPlayerInView(double range) { return targetInView(mc, range, true); }
            @Override public boolean targetEntityInView(double range) { return targetInView(mc, range, false); }
            @Override public double posX() { return mc.player.getX(); } @Override public double posY() { return mc.player.getY(); } @Override public double posZ() { return mc.player.getZ(); }
            @Override public float pitch() { return mc.player.getXRot(); }
            @Override public boolean isSneaking() { return mc.player.isShiftKeyDown(); }
            @Override public boolean isMoveCtrl() { return mc.options.keySprint.isDown(); }
            @Override public double camX() { Camera c = mc.gameRenderer.mainCamera(); return c != null ? c.position().x : posX(); }
            @Override public double camY() { Camera c = mc.gameRenderer.mainCamera(); return c != null ? c.position().y : posY() + 1.62; }
            @Override public double camZ() { Camera c = mc.gameRenderer.mainCamera(); return c != null ? c.position().z : posZ(); }
            @Override public float camYaw() { Camera c = mc.gameRenderer.mainCamera(); return c != null ? c.yRot() : yaw(); }
            @Override public float camPitch() { Camera c = mc.gameRenderer.mainCamera(); return c != null ? c.xRot() : pitch(); }
            @Override public String scoreboardTitle() {
                try {
                    if (mc.level == null) return "";
                    Objective obj = mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
                    return obj != null ? obj.getDisplayName().getString() : "";
                } catch (Throwable t) { return ""; }
            }
            @Override public String[] scoreboardLines() {
                try {
                    if (mc.level == null) return new String[0];
                    Scoreboard sb = mc.level.getScoreboard();
                    Objective obj = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
                    if (obj == null) return new String[0];
                    List<PlayerScoreEntry> scores = new ArrayList<>();
                    for (PlayerScoreEntry e : sb.listPlayerScores(obj)) if (!e.isHidden()) scores.add(e);
                    scores.sort((a, b) -> Integer.compare(b.value(), a.value()));
                    int limit = Math.min(15, scores.size()); String[] out = new String[limit];
                    for (int i = 0; i < limit; i++) {
                        PlayerScoreEntry e = scores.get(i);
                        Component nameComp = e.display() != null ? e.display() : PlayerTeam.formatNameForTeam(sb.getPlayersTeam(e.owner()), e.ownerName());
                        out[i] = nameComp.getString() + "\t" + e.value();
                    }
                    return out;
                } catch (Throwable t) { return new String[0]; }
            }
            @Override public int moonPhase() { return (int) (((worldTime() / 24000L) % 8L + 8L) % 8L); }
            @Override public String weather() { return mc.level.isThundering() ? "Thunder" : (mc.level.isRaining() ? "Rain" : "Clear"); }
            @Override public int blockLight() { return mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, mc.player.blockPosition()); }
            @Override public int skyLight() { return mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, mc.player.blockPosition()); }
            @Override public float health() { return mc.player.getHealth(); } @Override public float maxHealth() { return mc.player.getMaxHealth(); }
            @Override public float absorption() { return mc.player.getAbsorptionAmount(); }
            @Override public int foodLevel() { return mc.player.getFoodData().getFoodLevel(); } @Override public float saturation() { return mc.player.getFoodData().getSaturationLevel(); }
            @Override public int airSupply() { return mc.player.getAirSupply(); } @Override public int maxAirSupply() { return mc.player.getMaxAirSupply(); }
            @Override public int onlinePlayers() { return mc.getConnection() != null ? mc.getConnection().getOnlinePlayers().size() : 1; }
            @Override public String[] onlinePlayerNames() {
                if (mc.getConnection() == null) return new String[0];
                List<String> out = new ArrayList<String>();
                for (PlayerInfo pi : mc.getConnection().getOnlinePlayers()) {
                    try { Object prof = pi.getProfile(); if (prof != null) { String pn = null; try { pn = String.valueOf(prof.getClass().getMethod("name").invoke(prof)); } catch (Throwable t) { pn = String.valueOf(prof.getClass().getMethod("getName").invoke(prof)); } if (pn != null && !pn.isEmpty() && !"null".equals(pn)) out.add(pn); } } catch (Throwable ignored) {}
                }
                return out.toArray(new String[0]);
            }
            @Override public int renderedEntities() { int c = 0; for (Entity ignored : mc.level.entitiesForRendering()) c++; return c; }
            @Override public int totalEntities() { return renderedEntities(); }
            @Override public String lookingAtBlock() { return mc.hitResult instanceof BlockHitResult bhr ? mc.level.getBlockState(bhr.getBlockPos()).getBlock().getName().getString() : "Air"; }
            @Override public String lookingAtEntity() { return mc.hitResult instanceof EntityHitResult ehr ? ehr.getEntity().getName().getString() : "None"; }
            @Override public String targetName() {
                if (mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le) {
                    if (ClientConfig.get().getBool("target_sticky", true)) {
                        ClientState.updateStickyTarget(le.getName().getString(), le.getHealth(), le.getMaxHealth(), le.getAbsorptionAmount(), mc.player.distanceTo(le));
                    }
                    return le.getName().getString();
                }
                return ClientConfig.get().getBool("target_sticky", true) && ClientState.hasStickyTarget() ? ClientState.getStickyTargetName() : "";
            }
            @Override public float targetHealth() {
                if (mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le) return le.getHealth();
                return ClientConfig.get().getBool("target_sticky", true) && ClientState.hasStickyTarget() ? ClientState.getStickyTargetHp() : 0.0F;
            }
            @Override public float targetMaxHealth() {
                if (mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le) return le.getMaxHealth();
                return ClientConfig.get().getBool("target_sticky", true) && ClientState.hasStickyTarget() ? ClientState.getStickyTargetMaxHp() : 20.0F;
            }
            @Override public double targetDistance() {
                if (mc.hitResult instanceof EntityHitResult ehr) return mc.player.distanceTo(ehr.getEntity());
                return ClientConfig.get().getBool("target_sticky", true) && ClientState.hasStickyTarget() ? ClientState.getStickyTargetDist() : 0.0;
            }
            @Override public int[] nearbyEntityRadar() {
                List<Integer> pts = new ArrayList<>(); double rad = Math.toRadians(mc.player.getYRot()), cos = Math.cos(rad), sin = Math.sin(rad);
                for (Entity e : mc.level.entitiesForRendering()) {
                    if (e == mc.player || !(e instanceof LivingEntity) || !e.isAlive()) continue;
                    double dx = e.getX() - mc.player.getX(), dz = e.getZ() - mc.player.getZ();
                    if (dx * dx + dz * dz > 48.0 * 48.0) continue;
                    pts.add(-(int) Math.round((dx * cos + dz * sin) * 0.55)); pts.add((int) Math.round((-dx * sin + dz * cos) * 0.55));
                    if (pts.size() >= 64) break;
                }
                int[] out = new int[pts.size()]; for (int i = 0; i < pts.size(); i++) out[i] = pts.get(i); return out;
            }
            @Override public int countItem(String kw) {
                int c = 0; String l = kw.toLowerCase();
                for (int i = 0; i < 36; i++) { ItemStack s = mc.player.getInventory().getItem(i); if (!s.isEmpty() && s.getItem().toString().toLowerCase().contains(l)) c += s.getCount(); }
                ItemStack off = mc.player.getOffhandItem(); if (!off.isEmpty() && off.getItem().toString().toLowerCase().contains(l)) c += off.getCount(); return c;
            }
            @Override public int freeSlots() { int f = 0; for (int i = 0; i < 36; i++) if (mc.player.getInventory().getItem(i).isEmpty()) f++; return f; }
            @Override public int usedSlots() { return 36 - freeSlots(); }
            @Override public float attackCooldownPct() { return mc.player.getAttackStrengthScale(0.0F); }
            @Override public boolean isBlockingOrCooling() { return mc.player.isBlocking(); }
            @Override public double fovDegrees() { return ((Number) mc.options.fov().get()).doubleValue(); }
            @Override public double gammaPercent() { return ((Number) mc.options.gamma().get()).doubleValue() * 100.0; }
            @Override public boolean isF1Hidden() { return mc.gui.hud.isHidden(); }
            @Override public boolean isChatOpen() { return mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().contains("Chat"); }
            @Override public boolean isInventoryOpen() { return mc.gui.screen() != null && !isChatOpen(); }
            @Override public boolean isF3Open() { return checkDebugOverlayVisible(mc); }
        };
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