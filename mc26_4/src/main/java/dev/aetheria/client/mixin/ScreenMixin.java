package dev.aetheria.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.ChatCoordBridge;
import dev.aetheria.client.common.SharedChatFeatures;
import dev.aetheria.client.InventoryScaleHelper;
import dev.aetheria.client.McBridge;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.UiBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Screen.class)
public class ScreenMixin {
    @Unique private boolean aetheria$scrPushed = false;
    @Unique private boolean aetheria$scrDirectPushed = false;
    @Unique private boolean aetheria$bgPaused = false;

    @Inject(method = {"extractBlurredBackground", "extractMenuBackground", "extractTransparentBackground"}, at = @At("HEAD"), require = 0)
    private void aetheria$scrBgPause(GuiGraphicsExtractor g, CallbackInfo ci) {
        if ((Object) this instanceof AbstractContainerScreen<?>) {
            aetheria$bgPaused = InventoryScaleHelper.pauseScale(g);
        }
    }

    @Inject(method = {"extractBlurredBackground", "extractMenuBackground", "extractTransparentBackground"}, at = @At("RETURN"), require = 0)
    private void aetheria$scrBgResume(GuiGraphicsExtractor g, CallbackInfo ci) {
        if ((Object) this instanceof AbstractContainerScreen<?>) {
            InventoryScaleHelper.resumeScale((Screen) (Object) this, g, aetheria$bgPaused);
            aetheria$bgPaused = false;
        }
    }

            @Inject(method = {"extractRenderStateWithTooltip", "extractRenderStateWithTooltipAndSubtitles"}, at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$scrTooltipPre(GuiGraphicsExtractor g, CallbackInfo ci) {
        if ((Object) this instanceof AbstractContainerScreen<?>) {
            aetheria$scrPushed = InventoryScaleHelper.enterRender((Screen) (Object) this, g);
        }
    }

    @Inject(method = {"extractRenderStateWithTooltip", "extractRenderStateWithTooltipAndSubtitles"}, at = @At("RETURN"), require = 0)
    private void aetheria$scrTooltipPost(GuiGraphicsExtractor g, CallbackInfo ci) {
        if ((Object) this instanceof AbstractContainerScreen<?>) {
            InventoryScaleHelper.exitRender(g, aetheria$scrPushed);
            aetheria$scrPushed = false;
        }
    }

            @Inject(method = "extractRenderState", at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$scrRenderPre(GuiGraphicsExtractor g, CallbackInfo ci) {
        if ((Object) this instanceof AbstractContainerScreen<?>) {
            aetheria$scrDirectPushed = InventoryScaleHelper.enterRender((Screen) (Object) this, g);
        }
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"), require = 0)
    private void aetheria(GuiGraphicsExtractor g, CallbackInfo ci) {
        int mx = g != null ? g.mouseX() : 0, my = g != null ? g.mouseY() : 0;
        if ((Object) this instanceof DeathScreen scr) {
            Minecraft mc = Minecraft.getInstance();
            UiBridge.UiDraw u = McBridge.draw(g, mc);
            int accent = ClientState.getAccentColor(), accentFg = ClientState.getAccentFg();
            String coords = "Death Coords: " + ClientState.getPlayerX() + ", " + ClientState.getPlayerY() + ", " + ClientState.getPlayerZ() + " (" + ClientState.getPlayerDim().replace("minecraft:", "") + ")";
            int bw = Math.max(250, u.textWidth(coords) + 24), bx = (scr.width - bw) / 2, by = 14;
            u.drawGlassCard(bx, by, bw, 46, 8, 0xDF0B0D14, accent);
            u.text(coords, bx + (bw - u.textWidth(coords)) / 2, by + 8, ClientState.UI_TEXT, false);
            boolean cHov = mx >= bx + 12 && mx <= bx + bw / 2 - 4 && my >= by + 22 && my <= by + 40;
            u.drawGlassCard(bx + 12, by + 22, bw / 2 - 16, 18, 4, cHov ? 0xFF232838 : 0xFF171A24, ClientState.UI_BORDER);
            u.text("Copy Coords", bx + 12 + ((bw / 2 - 16) - u.textWidth("Copy Coords")) / 2, by + 27, ClientState.UI_TEXT, false);
            boolean wHov = mx >= bx + bw / 2 + 4 && mx <= bx + bw - 12 && my >= by + 22 && my <= by + 40;
            u.drawGlassCard(bx + bw / 2 + 4, by + 22, bw / 2 - 16, 18, 4, wHov ? ClientState.brightenArgb(accent, -18) : accent, accent);
                        u.text("+ Save Death WP", bx + bw / 2 + 4 + ((bw / 2 - 16) - u.textWidth("+ Save Death WP")) / 2, by + 27, accentFg, false);
            String recap = ClientState.getDeathRecapSummary();
            int rw = Math.min(scr.width - 16, Math.max(bw, u.textWidth(recap) + 20));
            int rx = (scr.width - rw) / 2;
            u.drawGlassCard(rx, by + 50, rw, 18, 5, 0xCC090B12, ClientState.UI_BORDER);
            u.text(recap, rx + (rw - u.textWidth(recap)) / 2, by + 55, ClientState.UI_TEXT_MUTED, false);
        }
        if ((Object) this instanceof AbstractContainerScreen<?>) {
            InventoryScaleHelper.exitRender(g, aetheria$scrDirectPushed);
            aetheria$scrDirectPushed = false;
        }
    }

    @ModifyVariable(method = "mouseClicked", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private MouseButtonEvent aetheria$scrClick(MouseButtonEvent ev) {
        return ((Object) this instanceof AbstractContainerScreen<?>) ? InventoryScaleHelper.unscaleClick(ev, (Screen) (Object) this) : ev;
    }
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, order = 950, require = 0)
    private void aetheria$deathClick(MouseButtonEvent ev, boolean dbl, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof DeathScreen scr && ev.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            Minecraft mc = Minecraft.getInstance();
            UiBridge.UiDraw u = McBridge.draw(null, mc);
            String coords = "Death Coords: " + ClientState.getPlayerX() + ", " + ClientState.getPlayerY() + ", " + ClientState.getPlayerZ() + " (" + ClientState.getPlayerDim().replace("minecraft:", "") + ")";
            int bw = Math.max(250, u.textWidth(coords) + 24), bx = (scr.width - bw) / 2, by = 14;
            double mx = ev.x(), my = ev.y();
            if (mx >= bx + 12 && mx <= bx + bw / 2 - 4 && my >= by + 22 && my <= by + 40) {
                u.playClickSound();
                u.setClipboardText(ClientState.getPlayerX() + " " + ClientState.getPlayerY() + " " + ClientState.getPlayerZ());
                cir.setReturnValue(Boolean.TRUE);
            } else if (mx >= bx + bw / 2 + 4 && mx <= bx + bw - 12 && my >= by + 22 && my <= by + 40) {
                u.playClickSound();
                ClientConfig.get().addWaypointAt("Death (" + ClientState.getPlayerX() + "," + ClientState.getPlayerZ() + ")", ClientState.getPlayerX(), ClientState.getPlayerY(), ClientState.getPlayerZ(), ClientState.getPlayerDim(), ClientState.getCurrentWorldKey());
                cir.setReturnValue(Boolean.TRUE);
            }
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$scrClickEnter(MouseButtonEvent ev, boolean dbl, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof AbstractContainerScreen<?>) InventoryScaleHelper.enterClick();
    }
    @Inject(method = "mouseClicked", at = @At("RETURN"), require = 0)
    private void aetheria$scrClickExit(MouseButtonEvent ev, boolean dbl, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof AbstractContainerScreen<?>) InventoryScaleHelper.exitClick();
    }

    @ModifyVariable(method = "mouseReleased", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private MouseButtonEvent aetheria$scrRelease(MouseButtonEvent ev) {
        return ((Object) this instanceof AbstractContainerScreen<?>) ? InventoryScaleHelper.unscaleRelease(ev, (Screen) (Object) this) : ev;
    }
    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true, order = 1100, require = 0)
    private void aetheria$chatDragMove(MouseButtonEvent ev, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ChatScreen) {
            Screen s = (Screen) (Object) this;
            if (SharedChatFeatures.mouseDraggedChatScreenOverlay(s.width, s.height, ev.x(), ev.y())) cir.setReturnValue(Boolean.TRUE);
        }
    }
    @Inject(method = "mouseReleased", at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$scrReleaseEnter(MouseButtonEvent ev, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ChatScreen) SharedChatFeatures.mouseReleasedChatScreenOverlay();
        if ((Object) this instanceof AbstractContainerScreen<?>) InventoryScaleHelper.enterRelease();
    }
    @Inject(method = "mouseReleased", at = @At("RETURN"), require = 0)
    private void aetheria$scrReleaseExit(MouseButtonEvent ev, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof AbstractContainerScreen<?>) InventoryScaleHelper.exitRelease();
    }

    @ModifyVariable(method = "mouseDragged", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private MouseButtonEvent aetheria$scrDragEv(MouseButtonEvent ev) {
        return ((Object) this instanceof AbstractContainerScreen<?>) ? InventoryScaleHelper.unscaleDragEvent(ev, (Screen) (Object) this) : ev;
    }
    @ModifyVariable(method = "mouseDragged", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private double aetheria$scrDragDx(double dx) {
        return ((Object) this instanceof AbstractContainerScreen<?>) ? InventoryScaleHelper.unscaleDragDelta(dx) : dx;
    }
    @ModifyVariable(method = "mouseDragged", at = @At("HEAD"), ordinal = 1, argsOnly = true, order = 900, require = 0)
    private double aetheria$scrDragDy(double dy) {
        return ((Object) this instanceof AbstractContainerScreen<?>) ? InventoryScaleHelper.unscaleDragDelta(dy) : dy;
    }
    @Inject(method = "mouseDragged", at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$scrDragEnter(MouseButtonEvent ev, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof AbstractContainerScreen<?>) InventoryScaleHelper.enterDrag();
    }
    @Inject(method = "mouseDragged", at = @At("RETURN"), require = 0)
    private void aetheria$scrDragExit(MouseButtonEvent ev, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof AbstractContainerScreen<?>) InventoryScaleHelper.exitDrag();
    }

    @ModifyVariable(method = "mouseScrolled", at = @At("HEAD"), ordinal = 0, argsOnly = true, order = 900, require = 0)
    private double aetheria$scrScrollMx(double mx) {
        return ((Object) this instanceof AbstractContainerScreen<?>) ? InventoryScaleHelper.unscaleScrollCoord(mx, ((Screen) (Object) this).width) : mx;
    }
    @ModifyVariable(method = "mouseScrolled", at = @At("HEAD"), ordinal = 1, argsOnly = true, order = 900, require = 0)
    private double aetheria$scrScrollMy(double my) {
        return ((Object) this instanceof AbstractContainerScreen<?>) ? InventoryScaleHelper.unscaleScrollCoord(my, ((Screen) (Object) this).height) : my;
    }
    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true, order = 1100, require = 0)
    private void aetheria$scrScrollEnter(double mx, double my, double sx, double sy, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof AbstractContainerScreen<?>) {
            if (InventoryScaleHelper.handleCtrlScrollScale(sy)) { cir.setReturnValue(Boolean.TRUE); return; }
            InventoryScaleHelper.enterScroll();
        }
    }
    @Inject(method = "mouseScrolled", at = @At("RETURN"), require = 0)
    private void aetheria$scrScrollExit(double mx, double my, double sx, double sy, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof AbstractContainerScreen<?>) InventoryScaleHelper.exitScroll();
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

@Inject(method = "charTyped", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$chatCoordCharTyped(CharacterEvent event, CallbackInfoReturnable<Boolean> cir) {
                if ((Object) this instanceof ChatScreen) {
            String s = event.codepointAsString();
            if (s != null && s.length() == 1) {
                if (ChatCoordBridge.isSearchOpen() && ChatCoordBridge.charSearchOverlay(s.charAt(0))) { cir.setReturnValue(Boolean.TRUE); return; }
                if (ChatCoordBridge.picker().isInputFocused() && ChatCoordBridge.picker().charTyped(s.charAt(0))) { cir.setReturnValue(Boolean.TRUE); }
            }
        }
    }
}