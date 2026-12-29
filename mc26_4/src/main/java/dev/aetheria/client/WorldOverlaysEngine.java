package dev.aetheria.client;

import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.UiBridge;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class WorldOverlaysEngine {
    private static final java.util.List<double[]> CACHED_LIGHT_X = new java.util.ArrayList<double[]>();
    private static int lightCachePx = Integer.MIN_VALUE, lightCachePy = Integer.MIN_VALUE, lightCachePz = Integer.MIN_VALUE;
    private static int lightCacheTick = -100;
    private WorldOverlaysEngine() {}

    public static void emitGizmos(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return;
        ClientConfig cfg = ClientConfig.get();

        if (cfg.getBool("vis_light_overlay", false)) {
            int px = mc.player.blockPosition().getX();
            int py = mc.player.blockPosition().getY();
            int pz = mc.player.blockPosition().getZ();
            if (px != lightCachePx || py != lightCachePy || pz != lightCachePz || Math.abs(mc.player.tickCount - lightCacheTick) >= 4) {
                lightCachePx = px; lightCachePy = py; lightCachePz = pz; lightCacheTick = mc.player.tickCount;
                CACHED_LIGHT_X.clear();
                BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
                BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
                for (int dx = -9; dx <= 9; dx++) {
                    for (int dz = -9; dz <= 9; dz++) {
                        for (int dy = -4; dy <= 3; dy++) {
                            pos.set(px + dx, py + dy, pz + dz);
                            above.set(px + dx, py + dy + 1, pz + dz);
                            BlockState st = mc.level.getBlockState(pos);
                            if (st.isAir() || st.getCollisionShape(mc.level, pos).isEmpty()) continue;
                            BlockState ab = mc.level.getBlockState(above);
                            if (!ab.isAir() || !mc.level.getFluidState(above).isEmpty()) continue;
                            if (mc.level.getBrightness(LightLayer.BLOCK, above) == 0) {
                                int skyL = mc.level.getBrightness(LightLayer.SKY, above);
                                CACHED_LIGHT_X.add(new double[]{px + dx, py + dy + 1.02, pz + dz, skyL == 0 ? 0 : 1});
                            }
                        }
                    }
                }
            }
            for (int i = 0; i < CACHED_LIGHT_X.size(); i++) {
                double[] e = CACHED_LIGHT_X.get(i);
                int col = e[3] == 0 ? 0xCCEF4444 : 0xCCFACC15;
                double x0 = e[0] + 0.16, x1 = e[0] + 0.84, y0 = e[1], z0 = e[2] + 0.16, z1 = e[2] + 0.84;
                Gizmos.line(new Vec3(x0, y0, z0), new Vec3(x1, y0, z1), col, 2.0F);
                Gizmos.line(new Vec3(x1, y0, z0), new Vec3(x0, y0, z1), col, 2.0F);
            }
        }

        if (cfg.getBool("vis_chunk_borders", false)) {
            int cx = (mc.player.blockPosition().getX() >> 4) << 4;
            int cz = (mc.player.blockPosition().getZ() >> 4) << 4;
            double py = mc.player.getY();
            double yMin = Math.max(mc.level.getMinY(), Math.floor(py - 16));
            double yMax = Math.min(mc.level.getMinY() + mc.level.getHeight(), Math.ceil(py + 32));
            int cornerCol = 0xCCEF4444, gridCol = 0x8822D3EE, subCol = 0x55FACC15;

            Gizmos.line(new Vec3(cx, yMin, cz), new Vec3(cx, yMax, cz), cornerCol, 2.2F);
            Gizmos.line(new Vec3(cx + 16, yMin, cz), new Vec3(cx + 16, yMax, cz), cornerCol, 2.2F);
            Gizmos.line(new Vec3(cx, yMin, cz + 16), new Vec3(cx, yMax, cz + 16), cornerCol, 2.2F);
            Gizmos.line(new Vec3(cx + 16, yMin, cz + 16), new Vec3(cx + 16, yMax, cz + 16), cornerCol, 2.2F);

            for (int off = 4; off <= 12; off += 4) {
                Gizmos.line(new Vec3(cx + off, yMin, cz), new Vec3(cx + off, yMax, cz), subCol, 1.1F);
                Gizmos.line(new Vec3(cx + off, yMin, cz + 16), new Vec3(cx + off, yMax, cz + 16), subCol, 1.1F);
                Gizmos.line(new Vec3(cx, yMin, cz + off), new Vec3(cx, yMax, cz + off), subCol, 1.1F);
                Gizmos.line(new Vec3(cx + 16, yMin, cz + off), new Vec3(cx + 16, yMax, cz + off), subCol, 1.1F);
            }
            for (int y = (int) (Math.floor(yMin / 8.0) * 8); y <= yMax; y += 8) {
                int col = (y % 16 == 0) ? gridCol : subCol;
                Gizmos.line(new Vec3(cx, y, cz), new Vec3(cx + 16, y, cz), col, 1.3F);
                Gizmos.line(new Vec3(cx + 16, y, cz), new Vec3(cx + 16, y, cz + 16), col, 1.3F);
                Gizmos.line(new Vec3(cx + 16, y, cz + 16), new Vec3(cx, y, cz + 16), col, 1.3F);
                Gizmos.line(new Vec3(cx, y, cz + 16), new Vec3(cx, y, cz), col, 1.3F);
            }
        }
    }

    public static void renderHudOverlays(UiBridge.UiDraw u, UiBridge.HudData d, Minecraft mc, int sw, int sh) {
        if (mc == null || mc.player == null || mc.level == null) return;
        ClientConfig cfg = ClientConfig.get();
        boolean doTnt = cfg.getBool("vis_tnt_timer", false);
        boolean doTags = cfg.getBool("vis_nametags", false);
        boolean doDmg = cfg.getBool("dmg_enabled", true);
        if (!doTnt && !doTags && !doDmg) return;

        Camera cam = mc.gameRenderer.mainCamera();
        double camX = cam != null ? cam.position().x : mc.player.getX();
        double camY = cam != null ? cam.position().y : mc.player.getY() + 1.62;
        double camZ = cam != null ? cam.position().z : mc.player.getZ();
        double yawRad = Math.toRadians(cam != null ? cam.yRot() : mc.player.getYRot());
        double pitchRad = Math.toRadians(cam != null ? cam.xRot() : mc.player.getXRot());
        double cosP = Math.cos(pitchRad), sinP = Math.sin(pitchRad), sinY = Math.sin(yawRad), cosY = Math.cos(yawRad);
        double fx = -sinY * cosP, fy = -sinP, fz = cosY * cosP;
        double rx = -cosY, rz = -sinY;
        double ux = -sinY * sinP, uy = cosP, uz = cosY * sinP;
        double effFov = Math.max(10.0, d.fovDegrees() / Math.max(1.0F, ClientState.getSmoothedZoomDivisor()));
        double tanHalf = Math.tan(Math.toRadians(effFov) * 0.5), halfH = sh * 0.5;

        if (doTnt) {
            for (Entity e : mc.level.entitiesForRendering()) {
                float fuseSec = -1.0F, pct = 0.0F;
                if (e instanceof PrimedTnt tnt) {
                    int ticks = Math.max(0, tnt.getFuse());
                    fuseSec = ticks / 20.0F;
                    pct = Math.min(1.0F, ticks / 80.0F);
                } else if (e instanceof Creeper cr) {
                    float swl = cr.getSwelling(1.0F);
                    if (swl > 0.05F) {
                        fuseSec = Math.max(0.0F, (1.0F - swl) * 1.5F);
                        pct = 1.0F - swl;
                    }
                }
                if (fuseSec < 0.0F) continue;
                int[] sc = project(e.getX(), e.getY() + e.getBbHeight() + 0.45, e.getZ(), camX, camY, camZ, fx, fy, fz, rx, rz, ux, uy, uz, tanHalf, sw, sh, halfH);
                if (sc == null) continue;
                String lbl = String.format("%.1fs", Float.valueOf(fuseSec));
                int col = pct > 0.5F ? 0xFF10B981 : (pct > 0.25F ? 0xFFF59E0B : 0xFFEF4444);
                int pw = u.textWidth(lbl) + 10;
                u.drawGlassCard(sc[0] - pw / 2, sc[1] - 10, pw, 13, 4, 0xCC09090B, col);
                u.text(lbl, sc[0] - pw / 2 + 5, sc[1] - 7, col, true);
            }
        }

        if (doTags) {
            boolean showSelf = cfg.getBool("vis_nametags_self", false) && !cfg.getBool("nt_self_hide", false);
            boolean hideOthers = cfg.getBool("nt_hide_others", false);
            boolean showHp = cfg.getBool("vis_nametags_hp", true);
            boolean showHpBar = cfg.getBool("vis_nametags_hp_bar", true);
            boolean showPing = cfg.getBool("vis_nametags_ping", true);
            boolean showDist = cfg.getBool("vis_nametags_dist", false);
            boolean showHead = cfg.getBool("vis_nametags_head", true) && u.supportsPlayerHead();
            boolean sneakTint = cfg.getBool("vis_nametags_sneak_dim", true);
            boolean shadow = cfg.getBool("vis_nametags_shadow", true);
            boolean drawBorder = cfg.getBool("vis_nametags_border", true);
            boolean accentBorder = cfg.getBool("vis_nametags_accent_border", false);
            double bgOpacity = Math.max(0.0, Math.min(1.0, cfg.getDouble("vis_nametags_bg_opacity", 0.78)));
            int rounding = Math.max(0, Math.min(12, (int) Math.round(cfg.getDouble("vis_nametags_rounding", 5.0))));
            double userScale = Math.max(0.65, Math.min(1.60, cfg.getDouble("vis_nametags_scale", 1.0)));
            int accent = ClientState.getAccentColor();
            String selfRealName = mc.getUser() != null ? mc.getUser().getName() : "";

            for (Player p : mc.level.players()) {
                boolean isSelf = (p == mc.player);
                if (isSelf && (!showSelf || d.isFirstPerson())) continue;
                if (!isSelf && hideOthers) continue;
                if (!p.isAlive() || p.isInvisibleTo(mc.player)) continue;

                double distSq = p.distanceToSqr(mc.player);
                if (distSq > 64.0 * 64.0) continue;
                int[] sc = project(p.getX(), p.getY() + p.getBbHeight() + 0.56, p.getZ(), camX, camY, camZ, fx, fy, fz, rx, rz, ux, uy, uz, tanHalf, sw, sh, halfH);
                if (sc == null) continue;

                float dist = (float) Math.sqrt(distSq);
                float scale = (float) (Math.max(0.65, Math.min(1.10, 1.15 - dist / 64.0)) * userScale);
                String realName = p.getName().getString();
                String dispName = ClientState.resolveDisplayName(realName, selfRealName);

                boolean sneaking = p.isShiftKeyDown();
                int nameCol = (sneaking && sneakTint) ? 0xFFFDE047
                    : (isSelf && cfg.getBool("nt_self_custom", false) ? ClientState.parseHexColor(cfg.getString("nt_self_color", "#ffffff"), 0xFFFFFFFF) : 0xFFF4F4F5);

                float curHp = p.getHealth();
                float maxHp = Math.max(1.0F, p.getMaxHealth());
                float absHp = p.getAbsorptionAmount();
                float hpPct = Math.max(0.0F, Math.min(1.0F, curHp / maxHp));
                int hpCol = hpPct > 0.5F ? 0xFF10B981 : (hpPct > 0.25F ? 0xFFF59E0B : 0xFFEF4444);

                String distTxt = showDist ? (" " + Math.round(dist) + "m") : "";
                String hpTxt = showHp ? (" " + Math.round(curHp) + (absHp > 0.4F ? ("+" + Math.round(absHp)) : "") + "\u2764") : "";
                String pingTxt = "";
                int pingCol = 0xFF38BDF8;
                if (showPing) {
                    int pingMs = -1;
                    if (mc.getConnection() != null) {
                        PlayerInfo pi = mc.getConnection().getPlayerInfo(p.getUUID());
                        if (pi == null) pi = mc.getConnection().getPlayerInfo(realName);
                        if (pi != null) pingMs = pi.getLatency();
                    }
                    if (pingMs < 0 && isSelf && mc.getSingleplayerServer() != null) pingMs = 0;
                    if (pingMs >= 0) {
                        pingTxt = " " + pingMs + "ms";
                        pingCol = pingMs < 80 ? 0xFF10B981 : (pingMs < 160 ? 0xFFFACC15 : 0xFFEF4444);
                    }
                }

                int headSpace = showHead ? 13 : 0;
                int nw = u.textWidth(dispName);
                int dw = distTxt.isEmpty() ? 0 : u.textWidth(distTxt);
                int hw = hpTxt.isEmpty() ? 0 : u.textWidth(hpTxt);
                int pw2 = pingTxt.isEmpty() ? 0 : u.textWidth(pingTxt);
                int padX = 6;
                int totalW = padX * 2 + headSpace + nw + dw + hw + pw2;
                int boxH = showHpBar ? 18 : 15;
                int boxY = -boxH;
                int boxX = -totalW / 2;

                int bgCol = ClientState.scaleAlpha(0xFF0A0C12, bgOpacity);
                int brdCol = !drawBorder ? 0 : (sneaking && sneakTint ? 0xFFF59E0B : (accentBorder ? accent : 0x883F3F46));

                u.pushTransform(sc[0], sc[1], scale);
                try {
                    if (bgOpacity > 0.15) u.drawSoftShadow(boxX, boxY, totalW, boxH, rounding);
                    u.drawGlassCard(boxX, boxY, totalW, boxH, rounding, bgCol, brdCol);
                    int tx = boxX + padX;
                    if (showHead) {
                        u.drawPlayerHead(realName, p.getUUID().toString(), tx, boxY + 2, 10);
                        tx += headSpace;
                    }
                    int textY = boxY + 4;
                    u.text(dispName, tx, textY, nameCol, shadow);
                    tx += nw;
                    if (dw > 0) {
                        u.text(distTxt, tx, textY, 0xFFA1A1AA, shadow);
                        tx += dw;
                    }
                    if (hw > 0) {
                        u.text(hpTxt, tx, textY, hpCol, shadow);
                        tx += hw;
                    }
                    if (pw2 > 0) {
                        u.text(pingTxt, tx, textY, pingCol, shadow);
                    }
                    if (showHpBar) {
                        int barW = Math.max(8, totalW - 8);
                        u.drawProgressBar(boxX + 4, boxY + boxH - 3, barW, 2, 1, hpPct, 0x44000000, absHp > 0.4F ? 0xFFFACC15 : hpCol);
                    }
                } finally {
                    u.popTransform();
                }
            }
        }

        if (doDmg) {
            DamageNumbersEngine.renderHudOverlays(u, d, mc, sw, sh, camX, camY, camZ, fx, fy, fz, rx, rz, ux, uy, uz, tanHalf, halfH);
        }
    }

    private static int[] project(double wx, double wy, double wz, double camX, double camY, double camZ,
                                 double fx, double fy, double fz, double rx, double rz, double ux, double uy, double uz,
                                 double tanHalf, int sw, int sh, double halfH) {
        double dx = wx - camX, dy = wy - camY, dz = wz - camZ;
        double fwd = dx * fx + dy * fy + dz * fz;
        if (fwd <= 0.35) return null;
        double right = dx * rx + dz * rz;
        double up = dx * ux + dy * uy + dz * uz;
        int sx = (int) Math.round(sw * 0.5 + (right / (fwd * tanHalf)) * halfH);
        int sy = (int) Math.round(sh * 0.5 - (up / (fwd * tanHalf)) * halfH);
        if (sx < -80 || sx > sw + 80 || sy < -50 || sy > sh + 50) return null;
        return new int[]{sx, sy};
    }
}