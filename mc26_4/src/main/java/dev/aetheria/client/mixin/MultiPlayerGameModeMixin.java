package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientState;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {
    @Shadow private BlockPos destroyBlockPos;
    @Shadow private float destroyProgress;
    @Shadow private boolean isDestroying;

    @Inject(method = "startDestroyBlock", at = @At("RETURN"), require = 0)
    private void aetheria$onStartBreak(BlockPos pos, Direction dir, CallbackInfoReturnable<Boolean> cir) {
        ClientState.setBlockBreak(this.isDestroying, this.destroyBlockPos.getX(), this.destroyBlockPos.getY(), this.destroyBlockPos.getZ(), this.destroyProgress);
    }

    @Inject(method = "continueDestroyBlock", at = @At("RETURN"), require = 0)
    private void aetheria$onContinueBreak(BlockPos pos, Direction dir, CallbackInfoReturnable<Boolean> cir) {
        ClientState.setBlockBreak(this.isDestroying, this.destroyBlockPos.getX(), this.destroyBlockPos.getY(), this.destroyBlockPos.getZ(), this.destroyProgress);
    }

    @Inject(method = "stopDestroyBlock", at = @At("HEAD"), require = 0)
    private void aetheria$onStopBreak(CallbackInfo ci) {
        ClientState.setBlockBreak(false, 0, 0, 0, 0.0F);
    }

    @Inject(method = "attack", at = @At("HEAD"), require = 0)
    private void aetheria$onAttackEntity(Player player, Entity target, CallbackInfo ci) {
        if (player == Minecraft.getInstance().player && target != null) {
            Vec3 eye = player.getEyePosition(1.0F);
            AABB bb = target.getBoundingBox();
            double cx = Math.max(bb.minX, Math.min(eye.x, bb.maxX));
            double cy = Math.max(bb.minY, Math.min(eye.y, bb.maxY));
            double cz = Math.max(bb.minZ, Math.min(eye.z, bb.maxZ));
            double dist = Math.sqrt((eye.x - cx) * (eye.x - cx) + (eye.y - cy) * (eye.y - cy) + (eye.z - cz) * (eye.z - cz));
            ClientState.recordAttack(dist);
                        if (target instanceof LivingEntity le) ClientState.setLastAttackedEntity(le.getId());
            ClientConfig cfg = ClientConfig.get();
            if (cfg.getBool("pvp_hit_sound", false)) {
                Minecraft mc = Minecraft.getInstance();
                String st = cfg.getString("pvp_hit_sound_type", "orb");
                var sh = switch (st) {
                    case "anvil" -> McBridge.soundHolder(SoundEvents.ANVIL_LAND);
                    case "bell" -> McBridge.soundHolder(SoundEvents.NOTE_BLOCK_BELL);
                    case "amethyst" -> McBridge.soundHolder(SoundEvents.AMETHYST_BLOCK_CHIME);
                    case "click" -> McBridge.soundHolder(SoundEvents.UI_BUTTON_CLICK);
                    default -> McBridge.soundHolder(SoundEvents.EXPERIENCE_ORB_PICKUP);
                };
                float pitch = cfg.getBool("pvp_hit_sound_pitch_combo", true)
                    ? Math.min(1.65F, 0.90F + ClientState.getComboCount() * 0.08F)
                    : 1.0F;
                if (!player.onGround() && player.fallDistance > 0.0F) pitch = Math.min(1.85F, pitch + 0.14F);
                float vol = (float) Math.max(0.05, Math.min(1.0, cfg.getDouble("pvp_hit_sound_vol", 0.70)));
                try { mc.getSoundManager().play(SimpleSoundInstance.forUI(sh, pitch, vol)); } catch (Throwable ignored) {}
            }
        }
    }
}