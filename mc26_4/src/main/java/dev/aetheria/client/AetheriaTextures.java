package dev.aetheria.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

public final class AetheriaTextures {
    private static final class PendingClose {
        final Runnable action;
        final long readyAtMs;
        PendingClose(Runnable action, long readyAtMs) {
            this.action = action;
            this.readyAtMs = readyAtMs;
        }
    }

    private static final List<PendingClose> DEFERRED = new ArrayList<PendingClose>();

    private AetheriaTextures() {}

    public static void deferClose(Runnable closeAction) {
        if (closeAction == null) return;
        drainDeferredCloses();
        synchronized (DEFERRED) {
            DEFERRED.add(new PendingClose(closeAction, System.currentTimeMillis() + 300L));
        }
    }

    public static void drainDeferredCloses() {
        long now = System.currentTimeMillis();
        List<Runnable> ready = null;
        synchronized (DEFERRED) {
            for (int i = DEFERRED.size() - 1; i >= 0; i--) {
                if (now >= DEFERRED.get(i).readyAtMs) {
                    if (ready == null) ready = new ArrayList<Runnable>();
                    ready.add(DEFERRED.remove(i).action);
                }
            }
        }
        if (ready != null) {
            for (Runnable r : ready) {
                try { r.run(); } catch (Throwable ignored) {}
            }
        }
    }

    public static GpuSampler sampler(boolean linear) {
        FilterMode fm = linear ? FilterMode.LINEAR : FilterMode.NEAREST;
        return RenderSystem.getSamplerCache().getSampler(
            AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, fm, fm, false
        );
    }

    public static TextureResources replace(Minecraft mc, Identifier id, String label, NativeImage img, boolean linear, TextureResources prev) {
        if (mc == null || id == null || img == null) return prev;
        drainDeferredCloses();
        TextureResources next = TextureResources.from2dImage(() -> label, img, sampler(linear));
        mc.getTextureManager().registerProvider(id, new ExternalTextureProvider(next));
        if (prev != null) {
            final TextureResources old = prev;
            deferClose(() -> {
                try { old.close(); } catch (Throwable ignored) {}
            });
        }
        return next;
    }
}