package dev.aetheria.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.gui.AetheriaLoadingOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ConnectScreen.class)
public class ConnectScreenMixin {
    @Shadow private Component status;

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria(GuiGraphicsExtractor g, CallbackInfo ci) {
        int mx = g.mouseX(), my = g.mouseY();
        if (!ClientConfig.get().getBool("ui_custom_loading", true)) return;
        String sub = status != null ? status.getString() : "Connecting to server...";
        AetheriaLoadingOverlay.render(g, (Screen) (Object) this, "AETHERIA CONNECTING", sub, -1.0F, mx, my, true);
        ci.cancel();
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$clickCancel(MouseButtonEvent event, boolean dbl, CallbackInfoReturnable<Boolean> cir) {
        if (!ClientConfig.get().getBool("ui_custom_loading", true) || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return;
        Screen scr = (Screen) (Object) this;
        if (AetheriaLoadingOverlay.clickCancel(scr, event.x(), event.y())) {
            try { scr.onClose(); } catch (Throwable ignored) {}
            cir.setReturnValue(Boolean.TRUE);
        }
    }
}