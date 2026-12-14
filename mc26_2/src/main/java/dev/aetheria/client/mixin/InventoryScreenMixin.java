package dev.aetheria.client.mixin;

import dev.aetheria.client.InventoryScaleHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {
    @Unique private boolean aetheria$invPushed = false;

    @ModifyVariable(method = "extractRenderState", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private int aetheria$invRenderMx(int mx) { return InventoryScaleHelper.unscaleInt(mx, ((Screen) (Object) this).width); }

    @ModifyVariable(method = "extractRenderState", at = @At("HEAD"), ordinal = 1, argsOnly = true, order = 900, require = 0)
    private int aetheria$invRenderMy(int my) { return InventoryScaleHelper.unscaleInt(my, ((Screen) (Object) this).height); }

    @Inject(method = "extractRenderState", at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$invRenderPre(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        aetheria$invPushed = InventoryScaleHelper.enterRender((Screen) (Object) this, g);
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"), require = 0)
    private void aetheria$invRenderPost(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        InventoryScaleHelper.exitRender(g, aetheria$invPushed);
        aetheria$invPushed = false;
    }

    @ModifyVariable(method = "mouseClicked", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private MouseButtonEvent aetheria$invClick(MouseButtonEvent ev) { return InventoryScaleHelper.unscaleClick(ev, (Screen) (Object) this); }
    @Inject(method = "mouseClicked", at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$invClickEnter(MouseButtonEvent ev, boolean dbl, CallbackInfoReturnable<Boolean> cir) { InventoryScaleHelper.enterClick(); }
    @Inject(method = "mouseClicked", at = @At("RETURN"), require = 0)
    private void aetheria$invClickExit(MouseButtonEvent ev, boolean dbl, CallbackInfoReturnable<Boolean> cir) { InventoryScaleHelper.exitClick(); }

    @ModifyVariable(method = "mouseReleased", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private MouseButtonEvent aetheria$invRelease(MouseButtonEvent ev) { return InventoryScaleHelper.unscaleRelease(ev, (Screen) (Object) this); }
    @Inject(method = "mouseReleased", at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$invReleaseEnter(MouseButtonEvent ev, CallbackInfoReturnable<Boolean> cir) { InventoryScaleHelper.enterRelease(); }
    @Inject(method = "mouseReleased", at = @At("RETURN"), require = 0)
    private void aetheria$invReleaseExit(MouseButtonEvent ev, CallbackInfoReturnable<Boolean> cir) { InventoryScaleHelper.exitRelease(); }

    @ModifyVariable(method = "extractEntityInInventoryFollowsMouse", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private static int aetheria$scaleEntityX1(int x1) {
        Minecraft mc = Minecraft.getInstance();
        return (InventoryScaleHelper.isInScaledRender() && mc != null && mc.gui.screen() != null) ? InventoryScaleHelper.scaleInt(x1, mc.gui.screen().width) : x1;
    }
    @ModifyVariable(method = "extractEntityInInventoryFollowsMouse", at = @At("HEAD"), ordinal = 1, argsOnly = true, require = 0)
    private static int aetheria$scaleEntityY1(int y1) {
        Minecraft mc = Minecraft.getInstance();
        return (InventoryScaleHelper.isInScaledRender() && mc != null && mc.gui.screen() != null) ? InventoryScaleHelper.scaleInt(y1, mc.gui.screen().height) : y1;
    }
    @ModifyVariable(method = "extractEntityInInventoryFollowsMouse", at = @At("HEAD"), ordinal = 2, argsOnly = true, require = 0)
    private static int aetheria$scaleEntityX2(int x2) {
        Minecraft mc = Minecraft.getInstance();
        return (InventoryScaleHelper.isInScaledRender() && mc != null && mc.gui.screen() != null) ? InventoryScaleHelper.scaleInt(x2, mc.gui.screen().width) : x2;
    }
    @ModifyVariable(method = "extractEntityInInventoryFollowsMouse", at = @At("HEAD"), ordinal = 3, argsOnly = true, require = 0)
    private static int aetheria$scaleEntityY2(int y2) {
        Minecraft mc = Minecraft.getInstance();
        return (InventoryScaleHelper.isInScaledRender() && mc != null && mc.gui.screen() != null) ? InventoryScaleHelper.scaleInt(y2, mc.gui.screen().height) : y2;
    }
    @ModifyVariable(method = "extractEntityInInventoryFollowsMouse", at = @At("HEAD"), ordinal = 4, argsOnly = true, require = 0)
    private static int aetheria$scaleEntitySize(int size) {
        return InventoryScaleHelper.isInScaledRender() ? Math.max(8, (int) Math.round(size * InventoryScaleHelper.scale())) : size;
    }
    @ModifyVariable(method = "extractEntityInInventoryFollowsMouse", at = @At("HEAD"), ordinal = 1, argsOnly = true, require = 0)
    private static float aetheria$scaleEntityMx(float mx) {
        Minecraft mc = Minecraft.getInstance();
        return (InventoryScaleHelper.isInScaledRender() && mc != null && mc.gui.screen() != null) ? InventoryScaleHelper.scaleFloat(mx, mc.gui.screen().width) : mx;
    }
    @ModifyVariable(method = "extractEntityInInventoryFollowsMouse", at = @At("HEAD"), ordinal = 2, argsOnly = true, require = 0)
    private static float aetheria$scaleEntityMy(float my) {
        Minecraft mc = Minecraft.getInstance();
        return (InventoryScaleHelper.isInScaledRender() && mc != null && mc.gui.screen() != null) ? InventoryScaleHelper.scaleFloat(my, mc.gui.screen().height) : my;
    }
}