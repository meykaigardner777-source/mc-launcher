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

        // 1. Mob Spawn Light-Level X Overlay (cached until player moves block or every 4 ticks)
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

        // 2. Clean 3D Chunk Borders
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
        if (!doTnt && !doTags) return;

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
            boolean showSelf = cfg.getBool("vis_nametags_self", false);
            boolean showHp = cfg.getBool("vis_nametags_hp", true);
            boolean showPing = cfg.getBool("vis_nametags_ping", true);
            for (Player p : mc.level.players()) {
                if (p == mc.player && (!showSelf || d.isFirstPerson())) continue;
                if (!p.isAlive() || p.isInvisibleTo(mc.player)) continue;
                double distSq = p.distanceToSqr(mc.player);
                if (distSq > 64.0 * 64.0) continue;
                int[] sc = project(p.getX(), p.getY() + p.getBbHeight() + 0.52, p.getZ(), camX, camY, camZ, fx, fy, fz, rx, rz, ux, uy, uz, tanHalf, sw, sh, halfH);
                if (sc == null) continue;
                float dist = (float) Math.sqrt(distSq);
                float scale = Math.max(0.65F, Math.min(1.05F, 1.15F - dist / 60.0F));
                String name = p.getName().getString();
                String hpTxt = showHp ? (" " + Math.round(p.getHealth() + p.getAbsorptionAmount()) + "\u2764") : "";
                String pingTxt = "";
                if (showPing && mc.getConnection() != null) {
                    PlayerInfo pi = mc.getConnection().getPlayerInfo(p.getUUID());
                    if (pi != null) pingTxt = " " + pi.getLatency() + "ms";
                }
                int nw = u.textWidth(name), hw = u.textWidth(hpTxt), pw2 = u.textWidth(pingTxt);
                int totalW = nw + hw + pw2 + 12;
                u.pushTransform(sc[0], sc[1], scale);
                try {
                    u.drawGlassCard(-totalW / 2, -14, totalW, 14, 4, 0xB809090B, p.isShiftKeyDown() ? 0xFFF59E0B : 0xFF3F3F46);
                    int tx = -totalW / 2 + 6;
                    u.text(name, tx, -11, p.isShiftKeyDown() ? 0xFFFDE047 : 0xFFF4F4F5, true);
                    tx += nw;
                    if (!hpTxt.isEmpty()) {
                        float hpPct = p.getHealth() / Math.max(1.0F, p.getMaxHealth());
                        int hCol = hpPct > 0.5F ? 0xFF10B981 : (hpPct > 0.25F ? 0xFFF59E0B : 0xFFEF4444);
                        u.text(hpTxt, tx, -11, hCol, true);
                        tx += hw;
                    }
                    if (!pingTxt.isEmpty()) u.text(pingTxt, tx, -11, 0xFF38BDF8, true);
                } finally {
                    u.popTransform();
                }
            }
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
        if (sx < -60 || sx > sw + 60 || sy < -40 || sy > sh + 40) return null;
        return new int[]{sx, sy};
    }
}