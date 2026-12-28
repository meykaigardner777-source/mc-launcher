package dev.aetheria.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.common.*;
import dev.aetheria.client.gui.ModMenuScreen;
import dev.aetheria.client.gui.QuickWheelScreen;
import net.minecraft.core.particles.ParticleTypes;
import dev.aetheria.client.gui.WorldMapScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import java.util.*;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AetheriaClientMod implements ClientModInitializer {
        private static ItemStack shieldStack = null;
    private static ItemStack getShieldStack() {
        if (shieldStack == null) {
            shieldStack = new ItemStack(Items.SHIELD);
        }
        return shieldStack;
    }
    private static CameraType savedFreeLookCam = null;
    private static boolean prevMenuDown = false, prevWpDown = false, prevFbDown = false, prevProfDown = false, prevMapDown = false, prevSneakDown = false, prevShieldCd = false;
    private static boolean prevSwDown = false, prevCdDown = false, prevSplitDown = false, prevLightDown = false, prevChunkDown = false, prevQuickWpDown = false, prevWheelDown = false, prevOffhandTotem = false, prevWindowActive = true;
    private static String lastAutoWorldKey = "";
    private static final boolean[] prevChatBtnDown = new boolean[4];
    private static final Map<String, Integer> PREV_INV_COUNTS = new HashMap<String, Integer>();
    private static long lastLowArmorChimeMs = 0L;
    private static int clientTickCount = 0;
    private static double lastKillX = 0.0, lastKillY = 0.0, lastKillZ = 0.0;
    private static boolean hasKillPos = false;

    @Override
    public void onInitializeClient() {
        registerPlatformKeys();
        ClientConfig.get().init(FabricLoader.getInstance().getConfigDir());
        try {
            MicrosoftAuth.syncFromLauncher();
            Minecraft mc0 = Minecraft.getInstance();
            if (mc0 != null) {
                PlayerHeadCache.restoreSavedSkinOverrides(mc0);
                MicrosoftAuth.autoRefreshAccountsAsync(McBridge.draw(null, mc0));
            }
            long now = System.currentTimeMillis();
            for (ClientConfig.AccountEntry a : ClientConfig.get().accounts) {
                if ("msa".equalsIgnoreCase(a.type) && a.refreshToken != null && !a.refreshToken.isEmpty()
                        && a.expiresAt > 0L && (a.expiresAt - now) < 600_000L) {
                    MicrosoftAuth.refreshOrVerifyAsync(a, null);
                    break;
                }
            }
        } catch (Throwable ignored) {}
    }

        private static void registerPlatformKeys() {
        ClientState.clearPlatformKeysForRebind();
        for (java.lang.reflect.Field f : InputConstants.class.getFields()) {
            String fn = f.getName();
            if (fn.startsWith("KEY_") && f.getType() == int.class) {
                try {
                    int code = f.getInt(null);
                    String kn = fn.substring(4);
                    if ("RETURN".equals(kn)) { ClientState.registerPlatformKey("ENTER", code); ClientState.registerPlatformKey("RETURN", code); }
                    else if ("NUMPADENTER".equals(kn)) { ClientState.registerPlatformKey("KP_ENTER", code); ClientState.registerPlatformKey("NUMPADENTER", code); }
                    else if ("LCONTROL".equals(kn)) { ClientState.registerPlatformKey("CTRL", code); ClientState.registerPlatformKey("LCTRL", code); ClientState.registerPlatformKey("LCONTROL", code); }
                    else if ("RCONTROL".equals(kn)) { ClientState.registerPlatformKey("RCTRL", code); ClientState.registerPlatformKey("RCONTROL", code); }
                    else if ("LALT".equals(kn)) { ClientState.registerPlatformKey("ALT", code); ClientState.registerPlatformKey("LALT", code); }
                    else if ("LSHIFT".equals(kn)) { ClientState.registerPlatformKey("SHIFT", code); ClientState.registerPlatformKey("LSHIFT", code); }
                    else ClientState.registerPlatformKey(kn, code);
                } catch (Throwable ignored) {}
            }
        }
    }

    private static boolean isKeyHeld(Minecraft mc, String optName, int fallback) {
        int code = ClientState.nameToGlfwKey(optName, fallback);
        return code > 0 && InputConstants.isKeyDown(code);
    }

    public static void onClientTick(Minecraft mc) {
        ClientConfig cfg = ClientConfig.get();
        cfg.reloadIfChanged();
        boolean activeInWorld = mc.gui.screen() == null && mc.isWindowActive();

        boolean menuDown = mc.isWindowActive() && isKeyHeld(mc, cfg.menuKey, InputConstants.KEY_RSHIFT);
        if (menuDown && !prevMenuDown && mc.gui.screen() == null) mc.gui.setScreen(new ModMenuScreen());
        prevMenuDown = menuDown;

        boolean wpDown = mc.isWindowActive() && isKeyHeld(mc, cfg.getString("ctl_waypoints_key", "B"), InputConstants.KEY_B);
        if (wpDown && !prevWpDown && mc.gui.screen() == null) mc.gui.setScreen(new ModMenuScreen(null, "waypoints"));
        prevWpDown = wpDown;

        int wheelCode = ClientState.nameToGlfwKey(cfg.getString("ctl_wheel_key", "V"), InputConstants.KEY_V);
        boolean wheelDown = mc.isWindowActive() && cfg.getBool("wheel_enabled", true) && wheelCode > 0 && InputConstants.isKeyDown(wheelCode);
        if (wheelDown && !prevWheelDown && mc.gui.screen() == null && mc.player != null) mc.gui.setScreen(new QuickWheelScreen(wheelCode));
        prevWheelDown = wheelDown;

        boolean mapDown = mc.isWindowActive() && isKeyHeld(mc, cfg.getString("ctl_worldmap_key", "M"), InputConstants.KEY_M);
        if (mapDown && !prevMapDown && mc.gui.screen() == null && mc.player != null) mc.gui.setScreen(new WorldMapScreen());
        prevMapDown = mapDown;

        boolean fbDown = mc.isWindowActive() && isKeyHeld(mc, cfg.getString("ctl_fullbright_key", "F7"), InputConstants.KEY_F7);
        if (fbDown && !prevFbDown && mc.gui.screen() == null) cfg.setOption("util_fullbright", Boolean.valueOf(!cfg.getBool("util_fullbright", false)));
        prevFbDown = fbDown;

        boolean profDown = mc.isWindowActive() && isKeyHeld(mc, cfg.getString("ctl_profile_key", "F6"), InputConstants.KEY_F6);
        if (profDown && !prevProfDown && mc.gui.screen() == null) cfg.cycleProfilePreset();
        prevProfDown = profDown;

        boolean swDown = mc.isWindowActive() && isKeyHeld(mc, cfg.getString("ctl_stopwatch_key", "NONE"), -1);
        if (swDown && !prevSwDown && mc.gui.screen() == null) ClientState.toggleStopwatch();
        prevSwDown = swDown;

        boolean cdDown = mc.isWindowActive() && isKeyHeld(mc, cfg.getString("ctl_countdown_key", "NONE"), -1);
        if (cdDown && !prevCdDown && mc.gui.screen() == null) ClientState.startCountdown(60);
        prevCdDown = cdDown;

        boolean spDown = mc.isWindowActive() && isKeyHeld(mc, cfg.getString("ctl_split_key", "NONE"), -1);
        if (spDown && !prevSplitDown && mc.gui.screen() == null) ClientState.advanceSplit();
        prevSplitDown = spDown;

        boolean ltDown = mc.isWindowActive() && isKeyHeld(mc, cfg.getString("ctl_light_key", "NONE"), -1);
        if (ltDown && !prevLightDown && mc.gui.screen() == null) cfg.setOption("vis_light_overlay", Boolean.valueOf(!cfg.getBool("vis_light_overlay", false)));
        prevLightDown = ltDown;

        boolean chDown = mc.isWindowActive() && isKeyHeld(mc, cfg.getString("ctl_chunk_key", "NONE"), -1);
        if (chDown && !prevChunkDown && mc.gui.screen() == null) cfg.setOption("vis_chunk_borders", Boolean.valueOf(!cfg.getBool("vis_chunk_borders", false)));
        prevChunkDown = chDown;

        boolean qwpDown = mc.isWindowActive() && isKeyHeld(mc, cfg.getString("ctl_quick_wp_key", "NONE"), -1);
        if (qwpDown && !prevQuickWpDown && mc.gui.screen() == null && mc.player != null && mc.level != null) {
            int wx = mc.player.blockPosition().getX(), wy = mc.player.blockPosition().getY(), wz = mc.player.blockPosition().getZ();
            cfg.addWaypointAt("Quick WP #" + (cfg.waypoints.size() + 1), wx, wy, wz, mc.level.dimension().identifier().toString(), McBridge.data(mc).worldKey());
            ClientState.triggerToast("+ Waypoint saved (" + wx + ", " + wy + ", " + wz + ")");
        }
        prevQuickWpDown = qwpDown;

        boolean winActive = mc.isWindowActive();
        if (winActive != prevWindowActive) {
            prevWindowActive = winActive;
            if (cfg.getBool("perf_mute_unfocused", false)) {
                try {
                    mc.getSoundManager().refreshCategoryVolume(net.minecraft.sounds.SoundSource.MASTER);
                } catch (Throwable ignored) {}
            }
        }

        if (mc.player != null && mc.gui.screen() == null && mc.isWindowActive()) {
            for (int bi = 1; bi <= 3; bi++) {
                boolean bd = cfg.getBool("chat_btn" + bi + "_en", true) && isKeyHeld(mc, cfg.getString("chat_btn" + bi + "_key", "NONE"), -1);
                if (bd && !prevChatBtnDown[bi]) {
                    String cmd = cfg.getString("chat_btn" + bi + "_cmd", "");
                    if (!cmd.trim().isEmpty()) McBridge.draw(null, mc).sendChatMessage(ClientState.expandChatEmojis(cmd.trim()));
                }
                prevChatBtnDown[bi] = bd;
            }
        }

        ClientState.setZooming(activeInWorld && cfg.getBool("cam_zoom", true) && isKeyHeld(mc, cfg.getString("cam_zoom_key", "C"), InputConstants.KEY_C));

        boolean fl = activeInWorld && cfg.getBool("util_freelook", true) && isKeyHeld(mc, cfg.getString("util_freelook_key", "LALT"), InputConstants.KEY_LALT);
        if (fl && !ClientState.isFreeLook() && mc.player != null) {
            ClientState.initFreeLook(mc.player.getYRot(), mc.player.getXRot());
            if (savedFreeLookCam == null) savedFreeLookCam = mc.options.getCameraType();
            if (mc.options.getCameraType().isFirstPerson()) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
        } else if (!fl && ClientState.isFreeLook() && cfg.getBool("util_freelook_smooth", true)) {
            ClientState.beginFreeLookReturn();
        }
        ClientState.setFreeLook(fl);
        if (!fl && ClientState.isFreeLookActiveOrReturning() && mc.player != null) {
            ClientState.stepFreeLookReturn(mc.player.getYRot(), mc.player.getXRot());
            if (!ClientState.isFreeLookActiveOrReturning() && savedFreeLookCam != null) {
                mc.options.setCameraType(savedFreeLookCam);
                savedFreeLookCam = null;
            }
        } else if (!fl && !ClientState.isFreeLookActiveOrReturning() && savedFreeLookCam != null) {
            mc.options.setCameraType(savedFreeLookCam);
            savedFreeLookCam = null;
        }

        if (mc.player != null && activeInWorld) {
            if (cfg.getBool("pvp_togglesprint", true) && mc.options.keyUp.isDown() && !mc.player.isShiftKeyDown() && !mc.player.horizontalCollision
                    && !mc.player.isUsingItem() && !mc.player.hasEffect(MobEffects.BLINDNESS) && (mc.player.getFoodData().getFoodLevel() > 6 || mc.player.getAbilities().mayfly)) {
                mc.player.setSprinting(true);
            }
            if (cfg.getBool("pvp_togglesneak", false)) {
                ClientState.setBypassToggleSneak(true);
                boolean sk;
                try { sk = mc.options.keyShift.isDown(); } finally { ClientState.setBypassToggleSneak(false); }
                if (sk && !prevSneakDown) ClientState.toggleSneak();
                prevSneakDown = sk;
                if (ClientState.isToggleSneaking()) mc.player.setShiftKeyDown(true);
            } else {
                prevSneakDown = false;
                ClientState.setToggleSneaking(false);
            }

            try {
                if (shieldStack == null) shieldStack = new ItemStack(Items.SHIELD);
                boolean scd = mc.player.getCooldowns().isOnCooldown(shieldStack);
                if (scd && !prevShieldCd) ClientState.triggerShieldCooldown();
                prevShieldCd = scd;
            } catch (Throwable ignored) {}
        }

        if (mc.getCurrentServer() != null && mc.getCurrentServer().ip != null && !mc.getCurrentServer().ip.isEmpty()) ServerListBridge.lastServerAddress = mc.getCurrentServer().ip;
        if (mc.player != null && mc.level != null) {
            int killedId = ClientState.getLastAttackedEntityId();
            if (killedId >= 0) {
                net.minecraft.world.entity.Entity target = mc.level.getEntity(killedId);
                if (target != null && target.isAlive()) {
                    lastKillX = target.getX(); lastKillY = target.getY() + 1.0; lastKillZ = target.getZ(); hasKillPos = true;
                }
                if (target == null || !target.isAlive() || (target instanceof net.minecraft.world.entity.LivingEntity le && le.isDeadOrDying())) {
                    ClientState.recordKill();
                    ClientState.clearLastAttackedEntity();
                    if (hasKillPos) {
                        String kfx = cfg.getString("pvp_kill_effect", "none");
                        if ("sculk".equals(kfx)) {
                            for (int i = 0; i < 14; i++) mc.particleEngine.createParticle(ParticleTypes.SCULK_CHARGE_POP, lastKillX, lastKillY, lastKillZ, (Math.random() - 0.5) * 0.28, Math.random() * 0.22, (Math.random() - 0.5) * 0.28);
                        } else if ("blood".equals(kfx)) {
                            for (int i = 0; i < 18; i++) mc.particleEngine.createParticle(ParticleTypes.CRIT, lastKillX, lastKillY, lastKillZ, (Math.random() - 0.5) * 0.35, Math.random() * 0.25, (Math.random() - 0.5) * 0.35);
                        } else if ("sparkle".equals(kfx)) {
                            for (int i = 0; i < 16; i++) mc.particleEngine.createParticle(ParticleTypes.FIREWORK, lastKillX, lastKillY, lastKillZ, (Math.random() - 0.5) * 0.28, 0.08 + Math.random() * 0.22, (Math.random() - 0.5) * 0.28);
                        } else if ("explosion".equals(kfx)) {
                            mc.particleEngine.createParticle(ParticleTypes.EXPLOSION, lastKillX, lastKillY, lastKillZ, 0.0, 0.0, 0.0);
                        } else if ("flame".equals(kfx)) {
                            for (int i = 0; i < 20; i++) mc.particleEngine.createParticle(ParticleTypes.FLAME, lastKillX, lastKillY, lastKillZ, (Math.random() - 0.5) * 0.28, 0.05 + Math.random() * 0.20, (Math.random() - 0.5) * 0.28);
                        } else if ("enchant".equals(kfx)) {
                            for (int i = 0; i < 22; i++) mc.particleEngine.createParticle(ParticleTypes.ENCHANT, lastKillX, lastKillY + 0.5, lastKillZ, (Math.random() - 0.5) * 1.4, 0.4 + Math.random() * 0.8, (Math.random() - 0.5) * 1.4);
                        }
                    }
                    if (cfg.getBool("pvp_kill_sound", false)) {
                        String kst = cfg.getString("pvp_kill_sound_type", "ding");
                        var ksh = switch (kst) {
                            case "orb" -> McBridge.soundHolder(SoundEvents.EXPERIENCE_ORB_PICKUP);
                            case "levelup" -> McBridge.soundHolder(SoundEvents.PLAYER_LEVELUP);
                            case "anvil" -> McBridge.soundHolder(SoundEvents.ANVIL_LAND);
                            case "bell" -> McBridge.soundHolder(SoundEvents.NOTE_BLOCK_BELL);
                            case "amethyst" -> McBridge.soundHolder(SoundEvents.AMETHYST_BLOCK_CHIME);
                            default -> McBridge.soundHolder(SoundEvents.ARROW_HIT_PLAYER);
                        };
                        float kvol = (float) Math.max(0.05, Math.min(1.0, cfg.getDouble("pvp_kill_sound_vol", 0.85)));
                        try { mc.getSoundManager().play(SimpleSoundInstance.forUI(ksh, "ding".equals(kst) ? 1.25F : 1.0F, kvol)); } catch (Throwable ignored) {}
                    }
                    hasKillPos = false;
                }
            } else {
                hasKillPos = false;
            }

            boolean curOffTotem = mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
            if (prevOffhandTotem && !curOffTotem && cfg.getBool("pvp_empty_totem_alert", true) && mc.player.getHealth() > 0.0F) {
                int spareTotems = McBridge.data(mc).countItem("totem");
                if (spareTotems > 0) ClientState.triggerLowDurabilityAlert("\u26A0 OFFHAND TOTEM POPPED! (" + spareTotems + " left)");
            }
            prevOffhandTotem = curOffTotem;
            if (cfg.getBool("wp_auto_clear_death", false) && !cfg.waypoints.isEmpty()) {
                String curDim = mc.level.dimension().identifier().toString();
                boolean changed = false;
                for (int wi = cfg.waypoints.size() - 1; wi >= 0; wi--) {
                    ClientConfig.Waypoint wp = cfg.waypoints.get(wi);
                    if (wp.name != null && wp.name.startsWith("Death (") && curDim.equals(wp.dimension)) {
                        double dist = Math.hypot(wp.x + 0.5 - mc.player.getX(), wp.z + 0.5 - mc.player.getZ());
                        if (dist <= 6.0) { cfg.waypoints.remove(wi); changed = true; }
                    }
                }
                if (changed) cfg.save();
            }
            clientTickCount++;
            ClientConfig.HudModule pfMod = cfg.hudModules.get("pickup_feed");
            if (pfMod != null && pfMod.enabled) {
            Map<String, Integer> curCounts = new HashMap<String, Integer>();
            for (int si = 0; si < 36; si++) {
                ItemStack st = mc.player.getInventory().getItem(si);
                if (!st.isEmpty()) {
                    String nm = st.getHoverName().getString();
                    curCounts.put(nm, Integer.valueOf(curCounts.getOrDefault(nm, Integer.valueOf(0)).intValue() + st.getCount()));
                }
            }
            if (!PREV_INV_COUNTS.isEmpty()) {
                for (Map.Entry<String, Integer> en : curCounts.entrySet()) {
                    int diff = en.getValue().intValue() - PREV_INV_COUNTS.getOrDefault(en.getKey(), Integer.valueOf(0)).intValue();
                    if (diff > 0) ClientState.pushPickup("+" + diff + " " + en.getKey());
                }
            }
            PREV_INV_COUNTS.clear();
            PREV_INV_COUNTS.putAll(curCounts);
            }

            // Low Armor / Elytra <10% Break Warning
            if ((clientTickCount % 10 == 0) && cfg.getBool("armor_break_alert", true)) {
                long nowMs = System.currentTimeMillis();
                for (EquipmentSlot es : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                    ItemStack arm = mc.player.getItemBySlot(es);
                    if (!arm.isEmpty() && arm.isDamageableItem() && arm.getMaxDamage() > 0) {
                        int rem = arm.getMaxDamage() - arm.getDamageValue();
                        double pct = (rem * 100.0) / arm.getMaxDamage();
                        if (pct > 0 && pct <= 10.0) {
                            ClientState.triggerLowDurabilityAlert("\u26A0 " + arm.getHoverName().getString().toUpperCase() + " LOW (" + Math.round(pct) + "%)");
                            if (nowMs - lastLowArmorChimeMs > 6000L) {
                                lastLowArmorChimeMs = nowMs;
                                try { mc.getSoundManager().play(SimpleSoundInstance.forUI(McBridge.soundHolder(SoundEvents.EXPERIENCE_ORB_PICKUP), 0.65F, 1.0F)); } catch (Throwable ignored) {}
                            }
                            break;
                        }
                    }
                }
            }

            String wk = McBridge.data(mc).worldKey();
            if (!wk.equals(lastAutoWorldKey)) {
                lastAutoWorldKey = wk;
                if (cfg.getBool("profile_auto_world", true) && !"global".equals(wk)) {
                    String savedProf = cfg.getWorldProfile(wk);
                    if ((savedProf == null || savedProf.isEmpty()) && mc.getCurrentServer() != null) {
                        savedProf = cfg.matchServerRuleProfile(mc.getCurrentServer().ip);
                    }
                    if (savedProf != null && !savedProf.isEmpty() && !savedProf.equalsIgnoreCase(cfg.activeProfile)) {
                        cfg.applyProfilePreset(savedProf);
                        ClientState.triggerToast("Profile: " + savedProf);
                    }
                }
            }
            if (cfg.getBool("sky_enabled", false)) SkyboxEngine.preload(mc);
            MapEngine.tick(mc);
            AmbientEffectsEngine.tick(mc);
            if (!cfg.getBool("perf_unfocused_fps", true) || mc.isWindowActive()) McBridge.emitWorldGizmosFallback(mc);
        }
    }
}
