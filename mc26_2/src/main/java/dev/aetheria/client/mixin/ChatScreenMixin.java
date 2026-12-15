package dev.aetheria.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.ChatCoordBridge;
import dev.aetheria.client.McBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public class ChatScreenMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void aetheria$renderCoordPicker(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        ChatCoordBridge.syncFromChatComponent(mc);
        Screen scr = (Screen) (Object) this;
        ChatCoordBridge.picker().render(McBridge.draw(g, mc), scr.width, scr.height, mx, my);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$clickCoordPicker(MouseButtonEvent event, boolean dbl, CallbackInfoReturnable<Boolean> cir) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            Minecraft mc = Minecraft.getInstance();
            Screen scr = (Screen) (Object) this;
            if (ChatCoordBridge.picker().mouseClicked(McBridge.draw(null, mc), McBridge.data(mc), scr.width, scr.height, event.x(), event.y(), 0)) {
                cir.setReturnValue(Boolean.TRUE);
            }
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$keyCoordPicker(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (ChatCoordBridge.picker().isInputFocused()) {
            Minecraft mc = Minecraft.getInstance();
            if (ChatCoordBridge.picker().keyPressed(event.key() == InputConstants.KEY_BACKSPACE, event.key() == InputConstants.KEY_ESCAPE, event.key() == 257 || event.key() == 335, McBridge.data(mc))) {
                cir.setReturnValue(Boolean.TRUE);
            }
        }
    }
}