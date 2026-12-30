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
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
    @Unique private boolean aetheria$invPushed = false;
    @Unique private boolean aetheria$shulkerDrawnThisFrame = false;
    @Unique private static boolean aetheria$hoverLookupChecked = false;
    @Unique private static Method aetheria$getHoveredSlot0 = null;
    @Unique private static Method aetheria$getHoveredSlot2 = null;
    @Unique private static Method aetheria$getSlotUnderMouse = null;
    @Unique private static Field aetheria$hoveredSlotField = null;
    @Unique private static Method aetheria$slotWidgetSlotMethod = null;

    @Unique
    private static Slot aetheria$unwrapSlot(Object res) {
        if (res == null) return null;
        if (res instanceof Slot s) return s;
        try {
            if (aetheria$slotWidgetSlotMethod == null) {
                Method sm = res.getClass().getMethod("slot");
                sm.setAccessible(true);
                aetheria$slotWidgetSlotMethod = sm;
            }
            Object slotObj = aetheria$slotWidgetSlotMethod.invoke(res);
            return (slotObj instanceof Slot s) ? s : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Unique
    private static Slot aetheria$getHoveredSlot(AbstractContainerScreen<?> scr, int mouseX, int mouseY) {
        if (scr == null) return null;
        try {
            if (!aetheria$hoverLookupChecked) {
                aetheria$hoverLookupChecked = true;
                for (Class<?> c = AbstractContainerScreen.class; c != null; c = c.getSuperclass()) {
                    for (Method m : c.getDeclaredMethods()) {
                        String mn = m.getName();
                        if ("getHoveredSlot".equals(mn)) {
                            m.setAccessible(true);
                            if (m.getParameterCount() == 0) aetheria$getHoveredSlot0 = m;
                            else if (m.getParameterCount() == 2) aetheria$getHoveredSlot2 = m;
                        } else if ("getSlotUnderMouse".equals(mn) && m.getParameterCount() == 0) {
                            m.setAccessible(true);
                            aetheria$getSlotUnderMouse = m;
                        }
                    }
                    try {
                        Field f = c.getDeclaredField("hoveredSlot");
                        f.setAccessible(true);
                        aetheria$hoveredSlotField = f;
                    } catch (NoSuchFieldException ignored) {}
                }
            }

            if (aetheria$hoveredSlotField != null) {
                Slot s = aetheria$unwrapSlot(aetheria$hoveredSlotField.get(scr));
                if (s != null) return s;
            }
            if (aetheria$getHoveredSlot2 != null) {
                Class<?>[] pt = aetheria$getHoveredSlot2.getParameterTypes();
                Object ax = (pt[0] == int.class) ? Integer.valueOf(mouseX) : Double.valueOf(mouseX);
                Object ay = (pt[1] == int.class) ? Integer.valueOf(mouseY) : Double.valueOf(mouseY);
                Slot s = aetheria$unwrapSlot(aetheria$getHoveredSlot2.invoke(scr, ax, ay));
                if (s != null) return s;
            }
            if (aetheria$getHoveredSlot0 != null) {
                Slot s = aetheria$unwrapSlot(aetheria$getHoveredSlot0.invoke(scr));
                if (s != null) return s;
            }
            if (aetheria$getSlotUnderMouse != null) {
                Slot s = aetheria$unwrapSlot(aetheria$getSlotUnderMouse.invoke(scr));
                if (s != null) return s;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    @Inject(method = "extractTooltip(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$shulkerTooltipXY(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
        AbstractContainerScreen<?> scr = (AbstractContainerScreen<?>) (Object) this;
        Slot hovered = aetheria$getHoveredSlot(scr, mouseX, mouseY);
        if (hovered != null && hovered.hasItem() && scr.getMenu().getCarried().isEmpty()) {
            int res = ShulkerTooltipHelper.tryRender(g, Minecraft.getInstance(), scr.width, scr.height, mouseX, mouseY, hovered.getItem());
            if (res > 0) aetheria$shulkerDrawnThisFrame = true;
            if (res == 2) ci.cancel();
        }
    }

    @Inject(method = "extractTooltip(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$shulkerTooltip(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (g == null) return;
        AbstractContainerScreen<?> scr = (AbstractContainerScreen<?>) (Object) this;
        int mx = g.mouseX(), my = g.mouseY();
        Slot hovered = aetheria$getHoveredSlot(scr, mx, my);
        if (hovered != null && hovered.hasItem() && scr.getMenu().getCarried().isEmpty()) {
            int res = ShulkerTooltipHelper.tryRender(g, Minecraft.getInstance(), scr.width, scr.height, mx, my, hovered.getItem());
            if (res > 0) aetheria$shulkerDrawnThisFrame = true;
            if (res == 2) ci.cancel();
        }
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), order = 1100, require = 0)
    private void aetheria$invRenderPre(GuiGraphicsExtractor g, CallbackInfo ci) {
        aetheria$shulkerDrawnThisFrame = false;
        aetheria$invPushed = InventoryScaleHelper.enterRender((Screen) (Object) this, g);
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"), require = 0)
    private void aetheria$invRenderPost(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!aetheria$shulkerDrawnThisFrame && g != null) {
            AbstractContainerScreen<?> scr = (AbstractContainerScreen<?>) (Object) this;
            int mx = g.mouseX(), my = g.mouseY();
            Slot hovered = aetheria$getHoveredSlot(scr, mx, my);
            if (hovered != null && hovered.hasItem() && scr.getMenu().getCarried().isEmpty()) {
                ShulkerTooltipHelper.tryRender(g, Minecraft.getInstance(), scr.width, scr.height, mx, my, hovered.getItem());
            }
        }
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