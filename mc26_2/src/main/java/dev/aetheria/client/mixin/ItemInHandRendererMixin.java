package dev.aetheria.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
    @Unique private static boolean aetheria$submitItemSeen = false;

    @Unique
    private static void aetheria$applyTransform(PoseStack ps, boolean isMain, ItemStack stack, boolean isBlocking) {
        ClientConfig cfg = ClientConfig.get();
        if (cfg.getBool("amb_enabled", true) && cfg.getBool("amb_hand_physics", true)) {
            long t = System.currentTimeMillis();
            double bx = Math.cos(t * 0.0012) * 0.0035;
            double by = Math.sin(t * 0.0024) * 0.0065;
            ps.translate(isMain ? bx : -bx, by, 0.0);
        }
        if (cfg.getBool("vm_enabled", false)) {
            double vx = cfg.getDouble(isMain ? "vm_main_x" : "vm_off_x", 0.0);
            double vy = cfg.getDouble(isMain ? "vm_main_y" : "vm_off_y", 0.0);
            double vz = cfg.getDouble(isMain ? "vm_main_z" : "vm_off_z", 0.0);
            float vs = (float) Math.max(0.25, Math.min(2.0, cfg.getDouble(isMain ? "vm_main_scale" : "vm_off_scale", 1.0)));
            if (Math.abs(vx) > 0.001 || Math.abs(vy) > 0.001 || Math.abs(vz) > 0.001) {
                ps.translate(vx, vy, vz);
            }
            if (Math.abs(vs - 1.0F) > 0.005F) {
                ps.scale(vs, vs, vs);
            }
        }
        if (stack != null && !stack.isEmpty()) {
            if (stack.is(Items.SHIELD) && cfg.getBool("pvp_low_shield", false)) {
                if (!cfg.getBool("pvp_low_shield_blocking", false) || isBlocking) {
                    float sc = (float) Math.max(0.4, Math.min(1.2, cfg.getDouble("pvp_low_shield_scale", 0.85)));
                    ps.translate(cfg.getDouble("pvp_low_shield_x", 0.0), cfg.getDouble("pvp_low_shield_y", -0.22), 0.0);
                    ps.scale(sc, sc, sc);
                }
            }
            if (stack.is(Items.TOTEM_OF_UNDYING) && cfg.getBool("pvp_small_totem", false)) {
                float ts = (float) Math.max(0.3, Math.min(1.2, cfg.getDouble("pvp_small_totem_scale", 0.60)));
                ps.translate(0.0, cfg.getDouble("pvp_small_totem_y", -0.12), 0.0);
                ps.scale(ts, ts, ts);
            }
        }
    }

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), require = 0)
    private void aetheria$armPre(AbstractClientPlayer player, float partialTicks, float pitch, InteractionHand hand, float swingProgress, ItemStack stack, float equipProgress, PoseStack ps, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        ps.pushPose();
        if (stack.isEmpty() || !aetheria$submitItemSeen) {
            aetheria$applyTransform(ps, hand == InteractionHand.MAIN_HAND, stack, player.isBlocking());
        }
    }

    @Inject(method = "submitArmWithItem", at = @At("RETURN"), require = 0)
    private void aetheria$armPost(AbstractClientPlayer player, float partialTicks, float pitch, InteractionHand hand, float swingProgress, ItemStack stack, float equipProgress, PoseStack ps, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        ps.popPose();
    }

    @Inject(method = "submitItem", at = @At("HEAD"), require = 0)
    private void aetheria$itemPre(LivingEntity entity, ItemStack stack, ItemDisplayContext ctx, PoseStack ps, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        ps.pushPose();
        aetheria$submitItemSeen = true;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && entity == mc.player && (ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND)) {
            boolean rightIsMain = !(entity instanceof Player p) || p.getMainArm() == HumanoidArm.RIGHT;
            boolean isMain = (ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND) == rightIsMain;
            aetheria$applyTransform(ps, isMain, stack, entity.isBlocking());
        }
    }

    @Inject(method = "submitItem", at = @At("RETURN"), require = 0)
    private void aetheria$itemPost(LivingEntity entity, ItemStack stack, ItemDisplayContext ctx, PoseStack ps, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        ps.popPose();
    }
}