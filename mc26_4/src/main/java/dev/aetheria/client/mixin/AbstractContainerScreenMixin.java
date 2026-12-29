package dev.aetheria.client.mixin;

import dev.aetheria.client.InventoryScaleHelper;
import dev.aetheria.client.ShulkerTooltipHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
    @Shadow protected Slot hoveredSlot;
    @Unique private boolean aetheria$invPushed = false;

    @Inject(method = "extractTooltip(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$shulkerTooltipXY(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
        AbstractContainerScreen<?> scr = (AbstractContainerScreen<?>) (Object) this;
        if (this.hoveredSlot != null && this.hoveredSlot.hasItem() && scr.getMenu().getCarried().isEmpty()) {
            if (ShulkerTooltipHelper.renderIfApplicable(g, Minecraft.getInstance(), scr.width, scr.height, mouseX, mouseY, this.hoveredSlot.getItem())) {
                ci.cancel();
            }
        }
    }

    @Inject(method = "extractTooltip(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$shulkerTooltip(GuiGraphicsExtractor g, CallbackInfo ci) {
        AbstractContainerScreen<?> scr = (AbstractContainerScreen<?>) (Object) this;
        if (g != null && this.hoveredSlot != null && this.hoveredSlot.hasItem() && scr.getMenu().getCarried().isEmpty()) {
            if (ShulkerTooltipHelper.renderIfApplicable(g, Minecraft.getInstance(), scr.width, scr.height, g.mouseX(), g.mouseY(), this.hoveredSlot.getItem())) {
                ci.cancel();
            }
        }
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$invRenderPre(GuiGraphicsExtractor g, CallbackInfo ci) {
        aetheria$invPushed = InventoryScaleHelper.enterRender((Screen) (Object) this, g);
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"), require = 0)
    private void aetheria$invRenderPost(GuiGraphicsExtractor g, CallbackInfo ci) {
        InventoryScaleHelper.exitRender(g, aetheria$invPushed);
        aetheria$invPushed = false;
    }

    @ModifyVariable(method = "mouseClicked", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private MouseButtonEvent aetheria$invClick(MouseButtonEvent ev) {
        return InventoryScaleHelper.unscaleClick(ev, (Screen) (Object) this);
    }
    @Inject(method = "mouseClicked", at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$invClickEnter(MouseButtonEvent ev, boolean dbl, CallbackInfoReturnable<Boolean> cir) { InventoryScaleHelper.enterClick(); }
    @Inject(method = "mouseClicked", at = @At("RETURN"), require = 0)
    private void aetheria$invClickExit(MouseButtonEvent ev, boolean dbl, CallbackInfoReturnable<Boolean> cir) { InventoryScaleHelper.exitClick(); }

    @ModifyVariable(method = "mouseReleased", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private MouseButtonEvent aetheria$invRelease(MouseButtonEvent ev) {
        return InventoryScaleHelper.unscaleRelease(ev, (Screen) (Object) this);
    }
    @Inject(method = "mouseReleased", at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$invReleaseEnter(MouseButtonEvent ev, CallbackInfoReturnable<Boolean> cir) { InventoryScaleHelper.enterRelease(); }
    @Inject(method = "mouseReleased", at = @At("RETURN"), require = 0)
    private void aetheria$invReleaseExit(MouseButtonEvent ev, CallbackInfoReturnable<Boolean> cir) { InventoryScaleHelper.exitRelease(); }

    @ModifyVariable(method = "mouseDragged", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private MouseButtonEvent aetheria$invDragEvent(MouseButtonEvent ev) {
        return InventoryScaleHelper.unscaleDragEvent(ev, (Screen) (Object) this);
    }
    @ModifyVariable(method = "mouseDragged", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private double aetheria$invDragDx(double dx) { return InventoryScaleHelper.unscaleDragDelta(dx); }
    @ModifyVariable(method = "mouseDragged", at = @At("HEAD"), ordinal = 1, argsOnly = true, order = 900, require = 0)
    private double aetheria$invDragDy(double dy) { return InventoryScaleHelper.unscaleDragDelta(dy); }
    @Inject(method = "mouseDragged", at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$invDragEnter(MouseButtonEvent ev, double dx, double dy, CallbackInfoReturnable<Boolean> cir) { InventoryScaleHelper.enterDrag(); }
    @Inject(method = "mouseDragged", at = @At("RETURN"), require = 0)
    private void aetheria$invDragExit(MouseButtonEvent ev, double dx, double dy, CallbackInfoReturnable<Boolean> cir) { InventoryScaleHelper.exitDrag(); }

    @ModifyVariable(method = "mouseScrolled", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private double aetheria$invScrollMx(double mx) { return InventoryScaleHelper.unscaleScrollCoord(mx, ((Screen) (Object) this).width); }
    @ModifyVariable(method = "mouseScrolled", at = @At("HEAD"), ordinal = 1, argsOnly = true, order = 900, require = 0)
    private double aetheria$invScrollMy(double my) { return InventoryScaleHelper.unscaleScrollCoord(my, ((Screen) (Object) this).height); }
    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true, order = 1100, require = 0)
    private void aetheria$invScrollEnter(double mx, double my, double sx, double sy, CallbackInfoReturnable<Boolean> cir) {
        if (InventoryScaleHelper.handleCtrlScrollScale(sy)) { cir.setReturnValue(Boolean.TRUE); return; }
        InventoryScaleHelper.enterScroll();
    }
    @Inject(method = "mouseScrolled", at = @At("RETURN"), require = 0)
    private void aetheria$invScrollExit(double mx, double my, double sx, double sy, CallbackInfoReturnable<Boolean> cir) { InventoryScaleHelper.exitScroll(); }
}