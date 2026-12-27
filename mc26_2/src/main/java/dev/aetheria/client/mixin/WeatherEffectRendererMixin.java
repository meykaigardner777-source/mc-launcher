package dev.aetheria.client.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.aetheria.client.AmbientEffectsEngine;
import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Iterator;
import java.util.List;

@Mixin(WeatherEffectRenderer.class)
public class WeatherEffectRendererMixin {
    @Unique private List<WeatherEffectRenderer.ColumnInstance> aetheria$lastRainCols = null;
    @Unique private boolean aetheria$isRainPass = false;

    @Inject(method = "extractRenderState", at = @At("RETURN"), require = 0)
    private void aetheria$onExtractWeather(Level level, int ticks, float partialTicks, Vec3 cameraPos, WeatherRenderState renderState, CallbackInfo ci) {
        if (renderState == null) return;
        aetheria$lastRainCols = renderState.rainColumns;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("amb_enabled", true) || !cfg.getBool("amb_rain_dir", true)) return;

        double rainDens = Math.max(0.15, cfg.getDouble("amb_rain_density", 1.0) * cfg.getDouble("amb_intensity", 1.0));
        renderState.intensity = Math.max(0.1F, Math.min(1.6F, renderState.intensity * (float) (0.72 + 0.28 * rainDens)));

        if (rainDens < 0.98 && renderState.rainColumns != null && !renderState.rainColumns.isEmpty()) {
            int keepThresh = Math.max(1, (int) Math.round(rainDens * 100.0));
            Iterator<WeatherEffectRenderer.ColumnInstance> it = renderState.rainColumns.iterator();
            while (it.hasNext()) {
                int h = Math.floorMod(it.next().hashCode(), 100);
                if (h >= keepThresh) it.remove();
            }
        }
    }

    @Inject(method = "renderInstances", at = @At("HEAD"), require = 0)
    private void aetheria$trackColumns(VertexConsumer builder, List<WeatherEffectRenderer.ColumnInstance> columns, Vec3 cameraPos, float maxAlpha, int radius, float intensity, CallbackInfo ci) {
        aetheria$isRainPass = (columns != null && columns == aetheria$lastRainCols);
    }

    @ModifyVariable(method = "renderInstances", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 1100, require = 0)
    private VertexConsumer aetheria$slantRealRain(VertexConsumer builder) {
        if (!aetheria$isRainPass || builder == null) return builder;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("amb_enabled", true) || !cfg.getBool("amb_rain_dir", true)) return builder;
        double slant = cfg.getDouble("amb_rain_slant", 1.0);
        if (slant <= 0.02) return builder;
        float sx = (float) (AmbientEffectsEngine.currentWindX() * 0.55 * slant);
        float sz = (float) (AmbientEffectsEngine.currentWindZ() * 0.55 * slant);
        if (Math.abs(sx) < 0.005F && Math.abs(sz) < 0.005F) return builder;
        return new SlantVertexConsumer(builder, sx, sz);
    }

    @ModifyVariable(method = "renderInstances", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 1100, require = 0)
    private float aetheria$boostRainAlpha(float maxAlpha) {
        if (!aetheria$isRainPass) return maxAlpha;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("amb_enabled", true) || !cfg.getBool("amb_rain_dir", true)) return maxAlpha;
        double rainDens = cfg.getDouble("amb_rain_density", 1.0) * cfg.getDouble("amb_intensity", 1.0);
        if (rainDens > 1.0) return Math.min(1.0F, maxAlpha * (float) (0.75 + 0.25 * rainDens));
        return maxAlpha;
    }

    @Unique
    private static final class SlantVertexConsumer implements VertexConsumer {
        private final VertexConsumer delegate;
        private final float sx, sz;

        SlantVertexConsumer(VertexConsumer delegate, float sx, float sz) {
            this.delegate = delegate;
            this.sx = sx;
            this.sz = sz;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return delegate.addVertex(x - y * sx, y, z - y * sz);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z, int color, float u, float v, int packedOverlay, int packedLight, float nx, float ny, float nz) {
            return delegate.addVertex(x - y * sx, y, z - y * sz, color, u, v, packedOverlay, packedLight, nx, ny, nz);
        }

        @Override public VertexConsumer setColor(int r, int g, int b, int a) { delegate.setColor(r, g, b, a); return this; }
        @Override public VertexConsumer setColor(int color) { delegate.setColor(color); return this; }
        @Override public VertexConsumer setUv(float u, float v) { delegate.setUv(u, v); return this; }
        @Override public VertexConsumer setUv1(int u, int v) { delegate.setUv1(u, v); return this; }
        @Override public VertexConsumer setUv2(int u, int v) { delegate.setUv2(u, v); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { delegate.setNormal(x, y, z); return this; }
        @Override public VertexConsumer setLineWidth(float width) { delegate.setLineWidth(width); return this; }
    }
}