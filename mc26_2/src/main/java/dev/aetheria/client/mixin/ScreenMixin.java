package dev.aetheria.client.mixin;

import dev.aetheria.client.InventoryScaleHelper;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public class ScreenMixin {
    @Unique private boolean aetheria$scrPushed = false;

    @ModifyVariable(method = "extractRenderStateWithTooltip", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private int aetheria$scrTooltipMx(int mx) {
        return ((Object) this instanceof AbstractContainerScreen<?>) ? InventoryScaleHelper.unscaleInt(mx, ((Screen) (Object) this).width) : mx;
    }

    @ModifyVariable(method = "extractRenderStateWithTooltip", at = @At("HEAD"), ordinal = 1, argsOnly = true, order = 900, require = 0)
    private int aetheria$scrTooltipMy(int my) {
        return ((Object) this instanceof AbstractContainerScreen<?>) ? InventoryScaleHelper.unscaleInt(my, ((Screen) (Object) this).height) : my;
    }

    @Inject(method = "extractRenderStateWithTooltip", at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$scrTooltipPre(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        if ((Object) this instanceof AbstractContainerScreen<?>) {
            aetheria$scrPushed = InventoryScaleHelper.enterRender((Screen) (Object) this, g);
        }
    }

    @Inject(method = "extractRenderStateWithTooltip", at = @At("RETURN"), require = 0)
    private void aetheria$scrTooltipPost(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        if ((Object) this instanceof AbstractContainerScreen<?>) {
            InventoryScaleHelper.exitRender(g, aetheria$scrPushed);
            aetheria$scrPushed = false;
        }
    }

    @ModifyVariable(method = "mouseMoved", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private double aetheria$scrMoveMx(double mx) {
        return ((Object) this instanceof AbstractContainerScreen<?>) ? InventoryScaleHelper.unscaleMoveCoord(mx, ((Screen) (Object) this).width) : mx;
    }

    @ModifyVariable(method = "mouseMoved", at = @At("HEAD"), ordinal = 1, argsOnly = true, order = 900, require = 0)
    private double aetheria$scrMoveMy(double my) {
        return ((Object) this instanceof AbstractContainerScreen<?>) ? InventoryScaleHelper.unscaleMoveCoord(my, ((Screen) (Object) this).height) : my;
    }

    @Inject(method = "mouseMoved", at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$scrMoveEnter(double mx, double my, CallbackInfo ci) {
        if ((Object) this instanceof AbstractContainerScreen<?>) InventoryScaleHelper.enterMove();
    }

    @Inject(method = "mouseMoved", at = @At("RETURN"), require = 0)
    private void aetheria$scrMoveExit(double mx, double my, CallbackInfo ci) {
        if ((Object) this instanceof AbstractContainerScreen<?>) InventoryScaleHelper.exitMove();
    }
}