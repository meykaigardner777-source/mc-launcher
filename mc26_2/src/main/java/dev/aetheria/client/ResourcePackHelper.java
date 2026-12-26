package dev.aetheria.client;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.util.Optional;

public final class ResourcePackHelper {
    private static final Identifier[] FIRE_IDS = {
        Identifier.fromNamespaceAndPath("minecraft", "textures/block/fire_0.png"),
        Identifier.fromNamespaceAndPath("minecraft", "textures/block/fire_1.png")
    };
    private static final Identifier[] SHIELD_IDS = {
        Identifier.fromNamespaceAndPath("minecraft", "items/shield.json"),
        Identifier.fromNamespaceAndPath("minecraft", "models/item/shield.json"),
        Identifier.fromNamespaceAndPath("minecraft", "models/item/shield_blocking.json"),
        Identifier.fromNamespaceAndPath("minecraft", "textures/entity/shield_base.png"),
        Identifier.fromNamespaceAndPath("minecraft", "textures/entity/shield_base_nopattern.png"),
        Identifier.fromNamespaceAndPath("minecraft", "textures/entity/shield/base.png"),
        Identifier.fromNamespaceAndPath("minecraft", "textures/entity/shield/base_nopattern.png")
    };

    private static long lastCheckMs = 0L;
    private static boolean cachedCustomFire = false;
    private static boolean cachedCustomShield = false;
    private static String cachedFirePackId = "vanilla";

    private ResourcePackHelper() {}

    private static void refreshIfNeeded() {
        long now = System.currentTimeMillis();
        if (now - lastCheckMs < 750L) return;
        lastCheckMs = now;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getResourceManager() == null) return;

        boolean fireCustom = false;
        String firePack = "vanilla";
        for (int i = 0; i < FIRE_IDS.length; i++) {
            try {
                Optional<Resource> res = mc.getResourceManager().getResource(FIRE_IDS[i]);
                if (res.isPresent()) {
                    String pid = res.get().sourcePackId();
                    if (i == 0 && pid != null) firePack = pid;
                    if (pid != null && !pid.isEmpty() && !"vanilla".equalsIgnoreCase(pid)) {
                        fireCustom = true;
                        break;
                    }
                }
            } catch (Throwable ignored) {}
        }
        cachedCustomFire = fireCustom;
        cachedFirePackId = firePack;

        boolean shieldCustom = false;
        for (int i = 0; i < SHIELD_IDS.length; i++) {
            try {
                Optional<Resource> res = mc.getResourceManager().getResource(SHIELD_IDS[i]);
                if (res.isPresent()) {
                    String pid = res.get().sourcePackId();
                    if (pid != null && !pid.isEmpty() && !"vanilla".equalsIgnoreCase(pid)) {
                        shieldCustom = true;
                        break;
                    }
                }
            } catch (Throwable ignored) {}
        }
        cachedCustomShield = shieldCustom;
    }

    public static boolean hasCustomFire() {
        refreshIfNeeded();
        return cachedCustomFire;
    }

    public static boolean hasCustomShield() {
        refreshIfNeeded();
        return cachedCustomShield;
    }

    public static String getFireSourcePackId() {
        refreshIfNeeded();
        return cachedFirePackId;
    }
}