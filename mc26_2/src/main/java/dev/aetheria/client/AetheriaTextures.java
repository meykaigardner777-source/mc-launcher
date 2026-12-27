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

public final class AetheriaTextures {
    private AetheriaTextures() {}

    public static GpuSampler sampler(boolean linear) {
        FilterMode fm = linear ? FilterMode.LINEAR : FilterMode.NEAREST;
        return RenderSystem.getSamplerCache().getSampler(
            AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, fm, fm, false
        );
    }

    public static TextureResources replace(Minecraft mc, Identifier id, String label, NativeImage img, boolean linear, TextureResources prev) {
        if (mc == null || id == null || img == null) return prev;
        TextureResources next = TextureResources.from2dImage(() -> label, img, sampler(linear));
        mc.getTextureManager().registerProvider(id, new ExternalTextureProvider(next));
        if (prev != null) {
            try { prev.close(); } catch (Throwable ignored) {}
        }
        return next;
    }
}