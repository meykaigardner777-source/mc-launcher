package dev.aetheria.client;

import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.SharedAnimationEngine;
import dev.aetheria.client.common.UiBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.*;

public final class DamageNumbersEngine {
    private static final class DmgPopup {
        double x, y, z, vx, vy, vz;
        final float amount;
        final boolean crit, heal;
        final long spawnMs, durMs;

        DmgPopup(double x, double y, double z, double vx, double vy, double vz, float amount, boolean crit, boolean heal, long durMs) {
            this.x = x; this.y = y; this.z = z;
            this.vx = vx; this.vy = vy; this.vz = vz;
            this.amount = amount; this.crit = crit; this.heal = heal;
            this.spawnMs = System.currentTimeMillis();
            this.durMs = durMs;
        }
    }

    private static final Map<Integer, Float> LAST_HP = new HashMap<Integer, Float>();
    private static final List<DmgPopup> POPUPS = new ArrayList<DmgPopup>();
    private static final Random RNG = new Random();
    private static int pendingCritEntityId = -1;
    private static long pendingCritUntilMs = 0L;
    private static long lastStepMs = System.currentTimeMillis();

    private DamageNumbersEngine() {}

    public static void markPlayerCrit(int entityId) {
        pendingCritEntityId = entityId;
        pendingCritUntilMs = System.currentTimeMillis() + 500L;
    }

    public static void onClientTick(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) {
            LAST_HP.clear();
            return;
        }
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("dmg_enabled", true)) {
            LAST_HP.clear();
            synchronized (POPUPS) { POPUPS.clear(); }
            return;
        }

        double maxDist = Math.max(8.0, cfg.getDouble("dmg_max_dist", 32.0));
        double maxDistSq = maxDist * maxDist;
        boolean showSelf = cfg.getBool("dmg_show_self", false);
        boolean showHeal = cfg.getBool("dmg_show_healing", true);
        long durMs = Math.max(400L, Math.round(cfg.getDouble("dmg_duration", 1.2) * 1000.0));
        long now = System.currentTimeMillis();

        Set<Integer> seen = new HashSet<Integer>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le)) continue;
            if (e == mc.player && !showSelf) continue;
            if (e.distanceToSqr(mc.player) > maxDistSq) continue;

            int id = e.getId();
            seen.add(Integer.valueOf(id));
            float curHp = Math.max(0.0F, le.getHealth()) + Math.max(0.0F, le.getAbsorptionAmount());
            Float prev = LAST_HP.put(Integer.valueOf(id), Float.valueOf(curHp));
            if (prev == null) continue;

            float delta = prev.floatValue() - curHp;
            if (Math.abs(delta) < 0.08F) continue;

            boolean heal = delta < 0.0F;
            if (heal && !showHeal) continue;

            float absAmt = Math.abs(delta);
            boolean isCrit = !heal && id == pendingCritEntityId && now <= pendingCritUntilMs;
            if (isCrit) pendingCritEntityId = -1;

            double ox = (RNG.nextDouble() - 0.5) * 0.45;
            double oz = (RNG.nextDouble() - 0.5) * 0.45;
            double vx = (RNG.nextDouble() - 0.5) * 1.4;
            double vy = isCrit ? 2.45 : (heal ? 1.35 : 1.85);
            double vz = (RNG.nextDouble() - 0.5) * 1.4;

            synchronized (POPUPS) {
                if (POPUPS.size() > 64) POPUPS.remove(0);
                POPUPS.add(new DmgPopup(e.getX() + ox, e.getY() + e.getBbHeight() * 0.72, e.getZ() + oz, vx, vy, vz, absAmt, isCrit, heal, durMs));
            }
        }
        LAST_HP.keySet().retainAll(seen);
    }

    public static void renderHudOverlays(UiBridge.UiDraw u, UiBridge.HudData d, Minecraft mc, int sw, int sh,
                                         double camX, double camY, double camZ,
                                         double fx, double fy, double fz,
                                         double rx, double rz,
                                         double ux, double uy, double uz,
                                         double tanHalf, double halfH) {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("dmg_enabled", true)) return;

        long now = System.currentTimeMillis();
        float dt = Math.min(0.05F, Math.max(0.001F, (now - lastStepMs) / 1000.0F));
        lastStepMs = now;

        boolean gravity = cfg.getBool("dmg_gravity", true);
        boolean hearts = cfg.getBool("dmg_show_hearts", false);
        boolean critBadge = cfg.getBool("dmg_crit_badge", true);
        String style = cfg.getString("dmg_style", "bold_pop").toLowerCase();
        float userScale = (float) Math.max(0.5, Math.min(2.5, cfg.getDouble("dmg_scale", 1.0)));

        int normCol = ClientState.parseHexColor(cfg.getString("dmg_color", "#ffffff"), 0xFFFFFFFF);
        int critCol = ClientState.parseHexColor(cfg.getString("dmg_crit_color", "#facc15"), 0xFFFACC15);
        int healCol = ClientState.parseHexColor(cfg.getString("dmg_heal_color", "#10b981"), 0xFF10B981);

        synchronized (POPUPS) {
            for (int i = POPUPS.size() - 1; i >= 0; i--) {
                DmgPopup p = POPUPS.get(i);
                float t = (now - p.spawnMs) / (float) Math.max(100L, p.durMs);
                if (t >= 1.0F) { POPUPS.remove(i); continue; }

                p.x += p.vx * dt;
                p.y += p.vy * dt;
                p.z += p.vz * dt;
                if (gravity && !p.heal) p.vy -= 5.4 * dt;
                else p.vy *= Math.pow(0.25, dt);
                p.vx *= Math.pow(0.18, dt);
                p.vz *= Math.pow(0.18, dt);

                double dx = p.x - camX, dy = p.y - camY, dz = p.z - camZ;
                double fwd = dx * fx + dy * fy + dz * fz;
                if (fwd <= 0.35) continue;
                double right = dx * rx + dz * rz;
                double up = dx * ux + dy * uy + dz * uz;
                int sx = (int) Math.round(sw * 0.5 + (right / (fwd * tanHalf)) * halfH);
                int sy = (int) Math.round(sh * 0.5 - (up / (fwd * tanHalf)) * halfH);
                if (sx < -60 || sx > sw + 60 || sy < -40 || sy > sh + 40) continue;

                float popEase = t < 0.14F ? SharedAnimationEngine.easeOutCubic(t / 0.14F) : 1.0F;
                float fade = t > 0.65F ? Math.max(0.0F, 1.0F - (t - 0.65F) / 0.35F) : 1.0F;
                float distScale = (float) Math.max(0.65, Math.min(1.25, 4.5 / Math.max(2.5, fwd)));
                float punch = p.crit ? (1.28F - 0.18F * popEase) : (1.12F - 0.12F * popEase);
                float sc = userScale * distScale * punch * (0.75F + 0.25F * popEase);

                float val = hearts ? (p.amount * 0.5F) : p.amount;
                String numTxt = (val >= 10.0F || Math.abs(val - Math.round(val)) < 0.08F)
                    ? String.valueOf(Math.round(val))
                    : ClientState.formatFixed1(val);
                String txt = (p.heal ? "+" : "-") + numTxt + (hearts ? "\u2764" : "") + (p.crit && critBadge ? "!" : "");

                int col = p.heal ? healCol : (p.crit ? critCol : normCol);
                int drawCol = ClientState.scaleAlpha(col, fade);
                int tw = u.textWidth(txt);

                u.pushTransform(sx, sy, sc);
                try {
                    if ("clean_pill".equals(style)) {
                        int pw = tw + 10;
                        u.drawGlassCard(-pw / 2, -6, pw, 13, 4, ClientState.scaleAlpha(0xCC09090B, fade), ClientState.scaleAlpha(col, fade * 0.8));
                        u.text(txt, -tw / 2, -3, drawCol, true);
                    } else if ("arcade".equals(style)) {
                        int shCol = ClientState.scaleAlpha(0xFF000000, fade * 0.9);
                        u.text(txt, -tw / 2 + 1, -3, shCol, false);
                        u.text(txt, -tw / 2 - 1, -5, shCol, false);
                        u.text(txt, -tw / 2, -4, drawCol, false);
                    } else {
                        u.text(txt, -tw / 2, -4, drawCol, true);
                    }
                } finally {
                    u.popTransform();
                }
            }
        }
    }
}