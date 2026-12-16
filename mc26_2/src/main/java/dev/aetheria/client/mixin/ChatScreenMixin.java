package dev.aetheria.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.ChatCoordBridge;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.SharedChatFeatures;
import dev.aetheria.client.gui.ModMenuScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public class ChatScreenMixin {
    @Shadow protected EditBox input;

    @Unique
    private SharedChatFeatures.ChatHost aetheria$host(Minecraft mc) {
        return new SharedChatFeatures.ChatHost() {
            @Override public void insertIntoChatInput(String text) {
                if (input != null && text != null) {
                    input.insertText(text);
                }
            }
            @Override public void sendOrRun(String text) {
                if (text != null && !text.trim().isEmpty()) {
                    McBridge.draw(null, mc).sendChatMessage(ClientState.expandChatEmojis(text.trim()));
                }
            }
            @Override public void openChatModSettings() {
                mc.gui.setScreen(new ModMenuScreen("chat_mod", "utility"));
            }
        };
    }

    @ModifyVariable(method = "handleChatInput", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private String aetheria$expandEmojis(String msg) {
        return ClientConfig.get().getBool("chat_emojis", true) ? ClientState.expandChatEmojis(msg) : msg;
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void aetheria$renderChatOverlays(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        ChatCoordBridge.syncFromChatComponent(mc);
        Screen scr = (Screen) (Object) this;
        var u = McBridge.draw(g, mc);
        SharedChatFeatures.renderChatScreenOverlay(u, scr.width, scr.height, mx, my);
        ChatCoordBridge.renderSearchOverlay(u, mc, scr.width, scr.height, mx, my);
        ChatCoordBridge.picker().render(u, scr.width, scr.height, mx, my);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$clickChatOverlays(MouseButtonEvent event, boolean dbl, CallbackInfoReturnable<Boolean> cir) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            Minecraft mc = Minecraft.getInstance();
            Screen scr = (Screen) (Object) this;
            if (ChatCoordBridge.clickSearchOverlay(McBridge.draw(null, mc), scr.width, event.x(), event.y())) { ClientState.triggerToast("Copied chat line!"); cir.setReturnValue(Boolean.TRUE); return; }
            if (SharedChatFeatures.mouseClickedChatScreenOverlay(McBridge.draw(null, mc), scr.width, scr.height, event.x(), event.y(), 0, aetheria$host(mc))) {
                cir.setReturnValue(Boolean.TRUE);
                return;
            }
            if (ChatCoordBridge.picker().mouseClicked(McBridge.draw(null, mc), McBridge.data(mc), scr.width, scr.height, event.x(), event.y(), 0)) {
                cir.setReturnValue(Boolean.TRUE);
            }
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$keyCoordPicker(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = Minecraft.getInstance();
        boolean ctrl = InputConstants.isKeyDown(mc.getWindow(), InputConstants.KEY_LCONTROL) || InputConstants.isKeyDown(mc.getWindow(), InputConstants.KEY_RCONTROL);
        if (ctrl && event.key() == InputConstants.KEY_F) {
            ChatCoordBridge.toggleSearch();
            cir.setReturnValue(Boolean.TRUE);
            return;
        }
        if (event.key() == InputConstants.KEY_ESCAPE && SharedChatFeatures.isEmojiPickerOpen()) { SharedChatFeatures.closeEmojiPicker(); cir.setReturnValue(Boolean.TRUE); return; }
        if (ChatCoordBridge.isSearchOpen() && ChatCoordBridge.keySearchOverlay(event.key() == InputConstants.KEY_BACKSPACE, event.key() == InputConstants.KEY_ESCAPE)) { cir.setReturnValue(Boolean.TRUE); return; }
        if (ChatCoordBridge.picker().isInputFocused()) {
            Minecraft mc = Minecraft.getInstance();
            if (ChatCoordBridge.picker().keyPressed(event.key() == InputConstants.KEY_BACKSPACE, event.key() == InputConstants.KEY_ESCAPE, event.key() == 257 || event.key() == 335, McBridge.data(mc))) {
                cir.setReturnValue(Boolean.TRUE);
            }
        }
    }
}