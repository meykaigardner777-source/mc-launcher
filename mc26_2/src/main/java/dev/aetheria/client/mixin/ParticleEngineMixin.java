package dev.aetheria.client.mixin;

import dev.aetheria.client.AmbientEffectsEngine;
import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.IdentityHashMap;
import java.util.Map;

@Mixin(ParticleEngine.class)
public class ParticleEngineMixin {
    @Unique private static final Map<Object, String> AETHERIA_PARTICLE_PATHS = new IdentityHashMap<Object, String>();

    @Unique
    private static String aetheria$pathOf(Object pType) {
        synchronized (AETHERIA_PARTICLE_PATHS) {
            return AETHERIA_PARTICLE_PATHS.computeIfAbsent(pType, k -> {
                Identifier id = BuiltInRegistries.PARTICLE_TYPE.getKey((net.minecraft.core.particles.ParticleType<?>) k);
                return id != null ? id.getPath() : "";
            });
        }
    }

    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$filterParticles(ParticleOptions options, double x, double y, double z, double xd, double yd, double zd, CallbackInfoReturnable<Particle> cir) {
        if (options == null) return;
        ClientConfig cfg = ClientConfig.get();
        String path = aetheria$pathOf(options.getType());

        if (cfg.getBool("part_hide_rain", false) && path.contains("rain")) { cir.setReturnValue(null); return; }
        if (cfg.getBool("part_hide_portal", false) && path.contains("portal")) { cir.setReturnValue(null); return; }
        if (cfg.getBool("part_hide_dust", false) && (path.equals("block") || path.contains("block_crumble") || path.contains("dust"))) { cir.setReturnValue(null); return; }

        if ("rain".equals(path)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.player != null && mc.player.distanceToSqr(x, y, z) <= 24.0 * 24.0) {
                AmbientEffectsEngine.onRealRainImpact(mc, x, y, z);
            }
        }

        if (cfg.getBool("perf_cull_particles", true)) {
            if (path.contains("explosion") || path.contains("totem") || path.contains("sonic") || path.contains("flash")) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.gameRenderer == null || mc.level == null) return;
            Camera cam = mc.gameRenderer.mainCamera();
            if (cam == null) return;
            Vec3 cp = cam.position();
            double dx = x - cp.x, dy = y - cp.y, dz = z - cp.z;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq > 42.0 * 42.0) {
                cir.setReturnValue(null);
                return;
            }
            if (distSq > 36.0) {
                double yr = Math.toRadians(cam.yRot()), pr = Math.toRadians(cam.xRot());
                double cosP = Math.cos(pr);
                double fx = -Math.sin(yr) * cosP, fy = -Math.sin(pr), fz = Math.cos(yr) * cosP;
                if (dx * fx + dy * fy + dz * fz < -3.5) {
                    cir.setReturnValue(null);
                }
            }
        }
    }
}