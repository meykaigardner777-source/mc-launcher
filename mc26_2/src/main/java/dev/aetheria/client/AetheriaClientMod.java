package dev.aetheria.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.common.*;
import dev.aetheria.client.gui.ModMenuScreen;
import dev.aetheria.client.gui.WorldMapScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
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

    @Override
    public void onInitializeClient() {
        ClientConfig.get().init(FabricLoader.getInstance().getConfigDir());
        try { MicrosoftAuth.syncFromLauncher(); } catch (Throwable ignored) {}
    }

    private static boolean isKeyHeld(Minecraft mc, String optName, int fallback) {
        int code = ClientState.nameToGlfwKey(optName, fallback);
        return code > 0 && InputConstants.isKeyDown(mc.getWindow(), code);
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

        boolean mapDown = mc.isWindowActive() && isKeyHeld(mc, cfg.getString("ctl_worldmap_key", "M"), InputConstants.KEY_M);
        if (mapDown && !prevMapDown && mc.gui.screen() == null && mc.player != null) mc.gui.setScreen(new WorldMapScreen());
        prevMapDown = mapDown;

        boolean fbDown = mc.isWindowActive() && isKeyHeld(mc, cfg.getString("ctl_fullbright_key", "F7"), InputConstants.KEY_F7);
        if (fbDown && !prevFbDown && mc.gui.screen() == null) cfg.setOption("util_fullbright", Boolean.valueOf(!cfg.getBool("util_fullbright", false)));
        prevFbDown = fbDown;

        boolean profDown = mc.isWindowActive() && isKeyHeld(mc, cfg.getString("ctl_profile_key", "F6"), InputConstants.KEY_F6);
        if (profDown && !prevProfDown && mc.gui.screen() == null) cfg.cycleProfilePreset();
        prevProfDown = profDown;

        ClientState.setZooming(activeInWorld && cfg.getBool("cam_zoom", true) && isKeyHeld(mc, cfg.getString("cam_zoom_key", "C"), InputConstants.KEY_C));

        boolean fl = activeInWorld && cfg.getBool("util_freelook", true) && isKeyHeld(mc, cfg.getString("util_freelook_key", "LALT"), InputConstants.KEY_LALT);
        if (fl && !ClientState.isFreeLook() && mc.player != null) {
            ClientState.initFreeLook(mc.player.getYRot(), mc.player.getXRot());
            if (savedFreeLookCam == null) savedFreeLookCam = mc.options.getCameraType();
            if (mc.options.getCameraType().isFirstPerson()) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
        } else if (!fl && savedFreeLookCam != null) {
            mc.options.setCameraType(savedFreeLookCam);
            savedFreeLookCam = null;
        }
        ClientState.setFreeLook(fl);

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

        if (mc.player != null && mc.level != null) {
            int killedId = ClientState.getLastAttackedEntityId();
            if (killedId >= 0) {
                net.minecraft.world.entity.Entity target = mc.level.getEntity(killedId);
                if (target == null || !target.isAlive() || (target instanceof net.minecraft.world.entity.LivingEntity le && le.isDeadOrDying())) {
                    ClientState.recordKill();
                    ClientState.clearLastAttackedEntity();
                }
            }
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
            MapEngine.tick(mc);
            AmbientEffectsEngine.tick(mc);
            if (!cfg.getBool("perf_unfocused_fps", true) || mc.isWindowActive()) McBridge.emitWorldGizmos(mc);
        }
        ClientState.tickComboTimeout();
    }
}
