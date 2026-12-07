package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientConfig;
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

import java.lang.reflect.Constructor;
import java.lang.reflect.RecordComponent;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
    @Unique private boolean aetheria$invPushed = false;

    @Unique
    private static double aetheria$invScale() {
        return Math.max(0.60, Math.min(1.40, ClientConfig.get().getDouble("ui_inventory_scale", 1.0)));
    }

    @Unique
    private static double aetheria$unscale(double v, int size, double scale) {
        return (v - size / 2.0) / scale + size / 2.0;
    }

    @Unique
    private static MouseButtonEvent aetheria$unscaleEvent(MouseButtonEvent ev, Screen scr, double scale) {
        if (ev == null || scr == null || Math.abs(scale - 1.0) <= 0.005) return ev;
        double ux = aetheria$unscale(ev.x(), scr.width, scale);
        double uy = aetheria$unscale(ev.y(), scr.height, scale);
        try {
            Class<?> cls = ev.getClass();
            if (cls.isRecord()) {
                RecordComponent[] comps = cls.getRecordComponents();
                Class<?>[] pTypes = new Class<?>[comps.length];
                Object[] args = new Object[comps.length];
                for (int i = 0; i < comps.length; i++) {
                    pTypes[i] = comps[i].getType();
                    if (i == 0 && pTypes[i] == double.class) args[i] = Double.valueOf(ux);
                    else if (i == 1 && pTypes[i] == double.class) args[i] = Double.valueOf(uy);
                    else args[i] = comps[i].getAccessor().invoke(ev);
                }
                Constructor<?> ctor = cls.getDeclaredConstructor(pTypes);
                ctor.setAccessible(true);
                return (MouseButtonEvent) ctor.newInstance(args);
            }
            for (Constructor<?> c : cls.getConstructors()) {
                Class<?>[] pt = c.getParameterTypes();
                if (pt.length == 3 && pt[0] == double.class && pt[1] == double.class) {
                    return (MouseButtonEvent) c.newInstance(Double.valueOf(ux), Double.valueOf(uy), ev.buttonInfo());
                }
            }
        } catch (Throwable ignored) {}
        return ev;
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), require = 0)
    private void aetheria$invRenderPre(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        double s = aetheria$invScale();
        if (Math.abs(s - 1.0) <= 0.005) return;
        Screen scr = (Screen) (Object) this;
        float fs = (float) s;
        g.pose().pushMatrix();
        g.pose().translate((scr.width / 2.0F) * (1.0F - fs), (scr.height / 2.0F) * (1.0F - fs));
        g.pose().scale(fs, fs);
        aetheria$invPushed = true;
    }

    @ModifyVariable(method = "extractRenderState", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private int aetheria$invRenderMx(int mx) {
        double s = aetheria$invScale();
        if (Math.abs(s - 1.0) <= 0.005) return mx;
        return (int) Math.round(aetheria$unscale(mx, ((Screen) (Object) this).width, s));
    }

    @ModifyVariable(method = "extractRenderState", at = @At("HEAD"), ordinal = 1, argsOnly = true, require = 0)
    private int aetheria$invRenderMy(int my) {
        double s = aetheria$invScale();
        if (Math.abs(s - 1.0) <= 0.005) return my;
        return (int) Math.round(aetheria$unscale(my, ((Screen) (Object) this).height, s));
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"), require = 0)
    private void aetheria$invRenderPost(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        if (aetheria$invPushed) {
            g.pose().popMatrix();
            aetheria$invPushed = false;
        }
    }

    @ModifyVariable(method = "mouseClicked", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private MouseButtonEvent aetheria$invClick(MouseButtonEvent ev) {
        return aetheria$unscaleEvent(ev, (Screen) (Object) this, aetheria$invScale());
    }

    @ModifyVariable(method = "mouseReleased", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private MouseButtonEvent aetheria$invRelease(MouseButtonEvent ev) {
        return aetheria$unscaleEvent(ev, (Screen) (Object) this, aetheria$invScale());
    }

    @ModifyVariable(method = "mouseDragged", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private MouseButtonEvent aetheria$invDragEvent(MouseButtonEvent ev) {
        return aetheria$unscaleEvent(ev, (Screen) (Object) this, aetheria$invScale());
    }

    @ModifyVariable(method = "mouseDragged", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private double aetheria$invDragDx(double dx) {
        double s = aetheria$invScale();
        return Math.abs(s - 1.0) <= 0.005 ? dx : (dx / s);
    }

    @ModifyVariable(method = "mouseDragged", at = @At("HEAD"), ordinal = 1, argsOnly = true, require = 0)
    private double aetheria$invDragDy(double dy) {
        double s = aetheria$invScale();
        return Math.abs(s - 1.0) <= 0.005 ? dy : (dy / s);
    }

    @ModifyVariable(method = "mouseScrolled", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private double aetheria$invScrollMx(double mx) {
        double s = aetheria$invScale();
        return Math.abs(s - 1.0) <= 0.005 ? mx : aetheria$unscale(mx, ((Screen) (Object) this).width, s);
    }

    @ModifyVariable(method = "mouseScrolled", at = @At("HEAD"), ordinal = 1, argsOnly = true, require = 0)
    private double aetheria$invScrollMy(double my) {
        double s = aetheria$invScale();
        return Math.abs(s - 1.0) <= 0.005 ? my : aetheria$unscale(my, ((Screen) (Object) this).height, s);
    }
}