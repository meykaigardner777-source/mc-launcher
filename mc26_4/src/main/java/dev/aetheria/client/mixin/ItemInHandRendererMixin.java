package dev.aetheria.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.aetheria.client.ResourcePackHelper;
import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer", remap = false)
public class ItemInHandRendererMixin {
    @Unique private static float aetheria$prevYaw = 0.0F, aetheria$prevPitch = 0.0F;
    @Unique private static float aetheria$swayX = 0.0F, aetheria$swayY = 0.0F;
    @Unique private static long aetheria$lastNs = 0L;
    @Unique private static boolean aetheria$initAngles = false;
    @Unique private static float aetheria$pendingScale = 1.0F;
    @Unique private static boolean aetheria$redirectActive = false;

    @Unique
    private static void aetheria$applyTransform(PoseStack ps, boolean isMain, ItemStack overrideStack) {
        aetheria$pendingScale = 1.0F;
        ClientConfig cfg = ClientConfig.get();
        Minecraft mc = Minecraft.getInstance();

        boolean isRightArm = isMain;
        if (mc != null && mc.options != null) {
            isRightArm = (isMain == (mc.options.mainHand().get() == HumanoidArm.RIGHT));
        }
        float side = isRightArm ? 1.0F : -1.0F;

        if (cfg.getBool("amb_enabled", true) && cfg.getBool("amb_hand_physics", true)) {
            long nowNs = System.nanoTime();
            if (mc != null && mc.player != null) {
                float curYaw = mc.player.getYRot();
                float curPitch = mc.player.getXRot();
                if (!aetheria$initAngles) {
                    aetheria$prevYaw = curYaw;
                    aetheria$prevPitch = curPitch;
                    aetheria$lastNs = nowNs;
                    aetheria$initAngles = true;
                } else if (nowNs - aetheria$lastNs > 2_000_000L) {
                    float dt = Math.min(0.05F, (nowNs - aetheria$lastNs) / 1_000_000_000.0F);
                    aetheria$lastNs = nowNs;
                    float dy = curYaw - aetheria$prevYaw;
                    if (dy > 180.0F) dy -= 360.0F;
                    if (dy < -180.0F) dy += 360.0F;
                    float dp = curPitch - aetheria$prevPitch;
                    aetheria$prevYaw = curYaw;
                    aetheria$prevPitch = curPitch;

                    float targetX = Math.max(-0.075F, Math.min(0.075F, -dy * 0.0022F));
                    float targetY = Math.max(-0.065F, Math.min(0.065F, dp * 0.0020F));
                    float k = Math.min(1.0F, dt * 14.0F);
                    aetheria$swayX += (targetX - aetheria$swayX) * k;
                    aetheria$swayY += (targetY - aetheria$swayY) * k;
                }
            }
            long t = System.currentTimeMillis();
            double bx = Math.cos(t * 0.0012) * 0.0030;
            double by = Math.sin(t * 0.0024) * 0.0060;
            ps.translate((isMain ? bx : -bx) + aetheria$swayX, by + aetheria$swayY, 0.0);
        }

        float totalScale = 1.0F;
        if (cfg.getBool("vm_enabled", false)) {
            double vx = cfg.getDouble(isMain ? "vm_main_x" : "vm_off_x", 0.0);
            double vy = cfg.getDouble(isMain ? "vm_main_y" : "vm_off_y", 0.0);
            double vz = cfg.getDouble(isMain ? "vm_main_z" : "vm_off_z", 0.0);
            float vs = (float) Math.max(0.25, Math.min(2.0, cfg.getDouble(isMain ? "vm_main_scale" : "vm_off_scale", 1.0)));
            if (Math.abs(vx) > 0.001 || Math.abs(vy) > 0.001 || Math.abs(vz) > 0.001) {
                ps.translate(vx, vy, vz);
            }
            totalScale *= vs;
        }

        ItemStack stack = (overrideStack != null && !overrideStack.isEmpty())
            ? overrideStack
            : ((mc != null && mc.player != null) ? (isMain ? mc.player.getMainHandItem() : mc.player.getOffhandItem()) : ItemStack.EMPTY);
        boolean isBlocking = mc != null && mc.player != null && mc.player.isBlocking();

        if (stack != null && !stack.isEmpty()) {
            if (stack.is(Items.SHIELD) && cfg.getBool("pvp_low_shield", false)
                    && (cfg.getBool("pvp_low_shield_override_rp", true) || !ResourcePackHelper.hasCustomShield())) {
                if (!cfg.getBool("pvp_low_shield_blocking", false) || isBlocking) {
                    float sc = (float) Math.max(0.4, Math.min(1.2, cfg.getDouble("pvp_low_shield_scale", 0.85)));
                    ps.translate(cfg.getDouble("pvp_low_shield_x", 0.0), cfg.getDouble("pvp_low_shield_y", -0.22), 0.0);
                    totalScale *= sc;
                }
            }
            if (stack.is(Items.TOTEM_OF_UNDYING) && cfg.getBool("pvp_small_totem", false)) {
                float ts = (float) Math.max(0.3, Math.min(1.2, cfg.getDouble("pvp_small_totem_scale", 0.60)));
                ps.translate(0.0, cfg.getDouble("pvp_small_totem_y", -0.12), 0.0);
                totalScale *= ts;
            }
        }

        aetheria$pendingScale = totalScale;
        if (!aetheria$redirectActive && Math.abs(totalScale - 1.0F) > 0.005F) {
            float pivX = side * 0.56F, pivY = -0.52F, pivZ = -0.72F;
            ps.translate(pivX, pivY, pivZ);
            ps.scale(totalScale, totalScale, totalScale);
            ps.translate(-pivX, -pivY, -pivZ);
        }
    }

    @Redirect(
        method = "submitArmWithItem(Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/client/renderer/item/ItemStackRenderState;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"),
        require = 0
    )
    private void aetheria$scaleAtItemSubmit(ItemStackRenderState itemState, PoseStack ps, SubmitNodeCollector collector, int light, int overlay, int outline) {
        boolean firstCapture = !aetheria$redirectActive;
        aetheria$redirectActive = true;
        float sc = aetheria$pendingScale;
        if (!firstCapture && Math.abs(sc - 1.0F) > 0.005F) {
            ps.pushPose();
            ps.scale(sc, sc, sc);
            itemState.submit(ps, collector, light, overlay, outline);
            ps.popPose();
        } else {
            itemState.submit(ps, collector, light, overlay, outline);
        }
    }

    @Inject(method = "submitArmWithItem(Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/client/renderer/item/ItemStackRenderState;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V", at = @At("HEAD"), require = 0)
    private void aetheria$armStatePre(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partialTicks, float xRot, InteractionHand hand, float swingProgress, ItemStackRenderState itemState, float equipProgress, PoseStack ps, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        ps.pushPose();
        aetheria$applyTransform(ps, hand == InteractionHand.MAIN_HAND, null);
    }

    @Inject(method = "submitArmWithItem(Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/client/renderer/item/ItemStackRenderState;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V", at = @At("RETURN"), require = 0)
    private void aetheria$armStatePost(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partialTicks, float xRot, InteractionHand hand, float swingProgress, ItemStackRenderState itemState, float equipProgress, PoseStack ps, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        aetheria$pendingScale = 1.0F;
        ps.popPose();
    }

    @Inject(method = "submitArmWithItem(Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V", at = @At("HEAD"), require = 0)
    private void aetheria$armStackPre(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partialTicks, float xRot, InteractionHand hand, float swingProgress, ItemStack stack, float equipProgress, PoseStack ps, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        ps.pushPose();
        aetheria$applyTransform(ps, hand == InteractionHand.MAIN_HAND, stack);
    }

    @Inject(method = "submitArmWithItem(Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V", at = @At("RETURN"), require = 0)
    private void aetheria$armStackPost(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partialTicks, float xRot, InteractionHand hand, float swingProgress, ItemStack stack, float equipProgress, PoseStack ps, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        aetheria$pendingScale = 1.0F;
        ps.popPose();
    }
}