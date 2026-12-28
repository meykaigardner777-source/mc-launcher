package dev.aetheria.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

import java.lang.reflect.Constructor;
import java.lang.reflect.RecordComponent;

public final class InventoryScaleHelper {
    private static int renderDepth = 0;
    private static int clickDepth = 0;
    private static int releaseDepth = 0;
    private static int dragDepth = 0;
    private static int scrollDepth = 0;
    private static int moveDepth = 0;

    private static Class<?> cachedEvClass = null;
    private static Constructor<?> cachedEvCtor = null;
    private static RecordComponent[] cachedEvComps = null;

    private InventoryScaleHelper() {}

    public static void resetDepths() {
        renderDepth = 0;
        clickDepth = 0;
        releaseDepth = 0;
        dragDepth = 0;
        scrollDepth = 0;
        moveDepth = 0;
    }

    private static int pauseDepth = 0;

    public static double scale() {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("ui_inv_scale_enabled", true)) return 1.0;
        return Math.max(0.60, Math.min(1.40, cfg.getDouble("ui_inventory_scale", 1.0)));
    }

    public static boolean pauseScale(GuiGraphicsExtractor g) {
        if (g == null || renderDepth <= 0 || !isScaled()) return false;
        if (pauseDepth == 0) {
            g.pose().popMatrix();
        }
        pauseDepth++;
        return true;
    }

    public static void resumeScale(Screen scr, GuiGraphicsExtractor g, boolean pausedHere) {
        if (!pausedHere || g == null || scr == null) return;
        pauseDepth = Math.max(0, pauseDepth - 1);
        if (pauseDepth == 0 && isScaled()) {
            float fs = (float) scale();
            g.pose().pushMatrix();
            g.pose().translate((scr.width / 2.0F) * (1.0F - fs), (scr.height / 2.0F) * (1.0F - fs));
            g.pose().scale(fs, fs);
        }
    }

    public static boolean isScaled() {
        return Math.abs(scale() - 1.0) > 0.005;
    }

    public static boolean isInScaledRender() {
        return renderDepth > 0 && isScaled();
    }

    public static double unscale(double v, int dim, double s) {
        return (v - dim / 2.0) / s + dim / 2.0;
    }

    public static int scaleInt(int v, int dim) {
        double s = scale();
        if (Math.abs(s - 1.0) <= 0.005) return v;
        return (int) Math.round((v - dim / 2.0) * s + dim / 2.0);
    }

    public static float scaleFloat(float v, int dim) {
        double s = scale();
        if (Math.abs(s - 1.0) <= 0.005) return v;
        return (float) ((v - dim / 2.0) * s + dim / 2.0);
    }

    public static int unscaleInt(int v, int dim) {
        double s = scale();
        if (Math.abs(s - 1.0) <= 0.005 || renderDepth > 0) return v;
        return (int) Math.round(unscale(v, dim, s));
    }

    public static boolean enterRender(Screen scr, GuiGraphicsExtractor g) {
        if (scr == null || g == null) { renderDepth++; return false; }
        double s = scale();
        boolean pushed = false;
        if (renderDepth == 0 && Math.abs(s - 1.0) > 0.005) {
            float fs = (float) s;
            g.pose().pushMatrix();
            g.pose().translate((scr.width / 2.0F) * (1.0F - fs), (scr.height / 2.0F) * (1.0F - fs));
            g.pose().scale(fs, fs);
            pushed = true;
        }
        renderDepth++;
        return pushed;
    }

    public static void exitRender(GuiGraphicsExtractor g, boolean pushedHere) {
        renderDepth = Math.max(0, renderDepth - 1);
        if (pushedHere && g != null) {
            g.pose().popMatrix();
        }
    }

    public static MouseButtonEvent unscaleClick(MouseButtonEvent ev, Screen scr) {
        return (clickDepth == 0) ? unscaleEvent(ev, scr) : ev;
    }
    public static void enterClick() { clickDepth++; }
    public static void exitClick() { clickDepth = Math.max(0, clickDepth - 1); }

    public static MouseButtonEvent unscaleRelease(MouseButtonEvent ev, Screen scr) {
        return (releaseDepth == 0) ? unscaleEvent(ev, scr) : ev;
    }
    public static void enterRelease() { releaseDepth++; }
    public static void exitRelease() { releaseDepth = Math.max(0, releaseDepth - 1); }

    public static MouseButtonEvent unscaleDragEvent(MouseButtonEvent ev, Screen scr) {
        return (dragDepth == 0) ? unscaleEvent(ev, scr) : ev;
    }
    public static double unscaleDragDelta(double d) {
        double s = scale();
        return (dragDepth == 0 && Math.abs(s - 1.0) > 0.005) ? (d / s) : d;
    }
    public static void enterDrag() { dragDepth++; }
    public static void exitDrag() { dragDepth = Math.max(0, dragDepth - 1); }

    public static double unscaleScrollCoord(double v, int dim) {
        double s = scale();
        return (scrollDepth == 0 && Math.abs(s - 1.0) > 0.005) ? unscale(v, dim, s) : v;
    }
    public static void enterScroll() { scrollDepth++; }
    public static void exitScroll() { scrollDepth = Math.max(0, scrollDepth - 1); }

    public static boolean handleCtrlScrollScale(double sy) {
        if (scrollDepth != 0 || sy == 0.0 || !ClientConfig.get().getBool("ui_inv_ctrl_scroll", true)) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) return false;
        boolean ctrl = InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                    || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
        if (!ctrl) return false;
        double cur = scale();
        double next = Math.max(0.60, Math.min(1.40, Math.round((cur + (sy > 0 ? 0.05 : -0.05)) * 20.0) / 20.0));
        ClientConfig.get().setOption("ui_inv_scale_enabled", Boolean.TRUE); ClientConfig.get().setOption("ui_inventory_scale", Double.valueOf(next));
        return true;
    }

    public static double unscaleMoveCoord(double v, int dim) {
        double s = scale();
        return (moveDepth == 0 && Math.abs(s - 1.0) > 0.005) ? unscale(v, dim, s) : v;
    }
    public static void enterMove() { moveDepth++; }
    public static void exitMove() { moveDepth = Math.max(0, moveDepth - 1); }

    private static MouseButtonEvent unscaleEvent(MouseButtonEvent ev, Screen scr) {
        if (ev == null || scr == null) return ev;
        double s = scale();
        if (Math.abs(s - 1.0) <= 0.005) return ev;
        double ux = unscale(ev.x(), scr.width, s);
        double uy = unscale(ev.y(), scr.height, s);
        try {
            Class<?> cls = ev.getClass();
            if (cls != cachedEvClass) {
                cachedEvClass = cls;
                cachedEvCtor = null;
                cachedEvComps = null;
                if (cls.isRecord()) {
                    cachedEvComps = cls.getRecordComponents();
                    Class<?>[] pTypes = new Class<?>[cachedEvComps.length];
                    for (int i = 0; i < cachedEvComps.length; i++) pTypes[i] = cachedEvComps[i].getType();
                    cachedEvCtor = cls.getDeclaredConstructor(pTypes);
                    cachedEvCtor.setAccessible(true);
                } else {
                    for (Constructor<?> c : cls.getConstructors()) {
                        Class<?>[] pt = c.getParameterTypes();
                        if (pt.length == 3 && pt[0] == double.class && pt[1] == double.class) {
                            cachedEvCtor = c;
                            break;
                        }
                    }
                }
            }
            if (cachedEvCtor != null) {
                if (cachedEvComps != null) {
                    Object[] args = new Object[cachedEvComps.length];
                    for (int i = 0; i < cachedEvComps.length; i++) {
                        Class<?> pt = cachedEvComps[i].getType();
                        if (i == 0 && pt == double.class) args[i] = Double.valueOf(ux);
                        else if (i == 1 && pt == double.class) args[i] = Double.valueOf(uy);
                        else args[i] = cachedEvComps[i].getAccessor().invoke(ev);
                    }
                    return (MouseButtonEvent) cachedEvCtor.newInstance(args);
                }
                return (MouseButtonEvent) cachedEvCtor.newInstance(Double.valueOf(ux), Double.valueOf(uy), ev.buttonInfo());
            }
        } catch (Throwable ignored) {}
        return ev;
    }
}