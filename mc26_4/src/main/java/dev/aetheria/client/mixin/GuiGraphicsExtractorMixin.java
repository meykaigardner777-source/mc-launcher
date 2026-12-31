package dev.aetheria.client.mixin;

import dev.aetheria.client.InventoryScaleHelper;
import dev.aetheria.client.ShulkerTooltipHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GuiGraphicsExtractor.class)
public class GuiGraphicsExtractorMixin {
    @Inject(method = "renderDeferredElements(IIF)V", at = @At("HEAD"), require = 0)
    private void aetheria$suppressShulkerDeferredArgs(int mx, int my, float pt, CallbackInfo ci) {
        ShulkerTooltipHelper.consumeSuppressDeferred((GuiGraphicsExtractor) (Object) this);
    }

    @Inject(method = "renderDeferredElements()V", at = @At("HEAD"), require = 0)
    private void aetheria$suppressShulkerDeferredNoArg(CallbackInfo ci) {
        ShulkerTooltipHelper.consumeSuppressDeferred((GuiGraphicsExtractor) (Object) this);
    }

    @Inject(method = "mouseX", at = @At("RETURN"), cancellable = true, require = 0)
    private void aetheria$unscaleMouseX(CallbackInfoReturnable<Integer> cir) {
        if (InventoryScaleHelper.isInScaledRender()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.gui.screen() != null) {
                cir.setReturnValue(Integer.valueOf((int) Math.round(InventoryScaleHelper.unscale(cir.getReturnValueI(), mc.gui.screen().width, InventoryScaleHelper.scale()))));
            }
        }
    }

    @Inject(method = "mouseY", at = @At("RETURN"), cancellable = true, require = 0)
    private void aetheria$unscaleMouseY(CallbackInfoReturnable<Integer> cir) {
        if (InventoryScaleHelper.isInScaledRender()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.gui.screen() != null) {
                cir.setReturnValue(Integer.valueOf((int) Math.round(InventoryScaleHelper.unscale(cir.getReturnValueI(), mc.gui.screen().height, InventoryScaleHelper.scale()))));
            }
        }
    }
}