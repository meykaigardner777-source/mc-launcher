package dev.aetheria.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.UiBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

public final class ShulkerTooltipHelper {
    private static final int COLS = 9;
    private static final int ROWS = 3;
    private static final int CELL = 18;

    private static boolean deferredFieldChecked = false;
    private static Field deferredTooltipField = null;
    private static Field tooltipStackField = null;
    private static GuiGraphicsExtractor suppressTarget = null;

    private ShulkerTooltipHelper() {}

    public static void clearDeferredTooltip(GuiGraphicsExtractor g) {
        if (g == null) return;
        suppressTarget = g;
        try {
            if (!deferredFieldChecked) {
                deferredFieldChecked = true;
                for (Class<?> c = g.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                    try {
                        Field f = c.getDeclaredField("deferredTooltip");
                        f.setAccessible(true);
                        deferredTooltipField = f;
                    } catch (NoSuchFieldException ignored) {}
                    try {
                        Field f2 = c.getDeclaredField("tooltipStack");
                        f2.setAccessible(true);
                        tooltipStackField = f2;
                    } catch (NoSuchFieldException ignored) {}
                    if (deferredTooltipField == null) {
                        for (Field f : c.getDeclaredFields()) {
                            if (!Modifier.isStatic(f.getModifiers()) && Runnable.class.isAssignableFrom(f.getType())) {
                                f.setAccessible(true);
                                deferredTooltipField = f;
                                break;
                            }
                        }
                    }
                }
            }
            if (deferredTooltipField != null) deferredTooltipField.set(g, null);
            if (tooltipStackField != null) tooltipStackField.set(g, ItemStack.EMPTY);
        } catch (Throwable ignored) {}
    }

    public static boolean consumeSuppressDeferred(GuiGraphicsExtractor g) {
        if (g != null && g == suppressTarget) {
            suppressTarget = null;
            clearDeferredTooltip(g);
            return true;
        }
        return false;
    }

    public static boolean renderIfApplicable(GuiGraphicsExtractor g, Minecraft mc, int sw, int sh, int mouseX, int mouseY, ItemStack stack) {
        return tryRender(g, mc, sw, sh, mouseX, mouseY, stack) == 2;
    }

    public static int tryRender(GuiGraphicsExtractor g, Minecraft mc, int sw, int sh, int mouseX, int mouseY, ItemStack stack) {
        if (g == null || mc == null || stack == null || stack.isEmpty()) return 0;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("shulker_enabled", true)) return 0;

        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        boolean isShulker = path.endsWith("shulker_box");
        boolean allCont = cfg.getBool("shulker_all_containers", false);
        if (!isShulker && !allCont) return 0;

        ItemContainerContents container = stack.get(DataComponents.CONTAINER);
        List<ItemStack> bundleItems = (container == null && allCont) ? extractBundleItems(stack) : null;
        if (container == null && (bundleItems == null || bundleItems.isEmpty()) && !isShulker) return 0;

        boolean shiftHeld = InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
        if (cfg.getBool("shulker_require_shift", false) && !shiftHeld) return 0;

        NonNullList<ItemStack> rawItems = NonNullList.withSize(27, ItemStack.EMPTY);
        if (container != null) {
            try { container.copyInto(rawItems); } catch (Throwable ignored) {}
            boolean anyCopied = false;
            for (int i = 0; i < rawItems.size(); i++) {
                if (!rawItems.get(i).isEmpty()) { anyCopied = true; break; }
            }
            if (!anyCopied) {
                try {
                    int idx = 0;
                    for (var tmpl : container.nonEmptyItems()) {
                        if (idx >= rawItems.size()) break;
                        ItemStack it = tmpl.create();
                        if (it != null && !it.isEmpty()) rawItems.set(idx++, it);
                    }
                } catch (Throwable ignored) {}
            }
        } else if (bundleItems != null) {
            for (int i = 0; i < Math.min(27, bundleItems.size()); i++) {
                ItemStack it = bundleItems.get(i);
                if (it != null && !it.isEmpty()) rawItems.set(i, it);
            }
        }

        boolean isEmpty = true;
        for (int i = 0; i < rawItems.size(); i++) {
            if (!rawItems.get(i).isEmpty()) { isEmpty = false; break; }
        }
        if (isEmpty && !cfg.getBool("shulker_show_empty", true)) return 0;

        String mode = cfg.getString("shulker_mode", "smart").toLowerCase();
        boolean useGrid = "grid".equals(mode) || ("smart".equals(mode) && shiftHeld);

        List<ItemStack> compactList = new ArrayList<ItemStack>();
        if (!useGrid && !isEmpty) {
            Map<Item, Integer> counts = new LinkedHashMap<Item, Integer>();
            Map<Item, ItemStack> samples = new LinkedHashMap<Item, ItemStack>();
            for (int i = 0; i < rawItems.size(); i++) {
                ItemStack st = rawItems.get(i);
                if (st.isEmpty()) continue;
                if (cfg.getBool("shulker_compact_counts", true)) {
                    Item it = st.getItem();
                    counts.put(it, Integer.valueOf(counts.getOrDefault(it, Integer.valueOf(0)).intValue() + st.getCount()));
                    if (!samples.containsKey(it)) samples.put(it, st.copyWithCount(1));
                } else {
                    compactList.add(st);
                }
            }
            if (cfg.getBool("shulker_compact_counts", true)) {
                for (Map.Entry<Item, ItemStack> e : samples.entrySet()) {
                    ItemStack copy = e.getValue().copy();
                    copy.setCount(counts.get(e.getKey()).intValue());
                    compactList.add(copy);
                }
            }
        }

        Screen scr = mc.gui != null ? mc.gui.screen() : null;
        int realMx = InventoryScaleHelper.isInScaledRender() ? InventoryScaleHelper.scaleInt(mouseX, sw) : mouseX;
        int realMy = InventoryScaleHelper.isInScaledRender() ? InventoryScaleHelper.scaleInt(mouseY, sh) : mouseY;
        boolean pausedScale = InventoryScaleHelper.pauseScale(g);

        try {
            int accent = cfg.getBool("shulker_dye_color", true) ? resolveDyeAccent(path) : ClientState.getAccentColor();
            UiBridge.UiDraw u = McBridge.draw(g, mc);
            String title = stack.getHoverName().getString();
            List<String> loreLines = new ArrayList<String>();
            ItemLore lore = stack.get(DataComponents.LORE);
            if (lore != null) {
                for (var c : lore.lines()) {
                    loreLines.add(c.getString());
                    if (loreLines.size() >= 2) break;
                }
            }

            String emptyTxt = "Empty Container";
            String footerTxt = ("smart".equals(mode) && !isEmpty && !shiftHeld) ? "Hold [Shift] for 9x3 Grid" : "";

            int titleW = u.textWidth(title);
            for (String ll : loreLines) titleW = Math.max(titleW, u.textWidth(ll));
            if (!footerTxt.isEmpty()) titleW = Math.max(titleW, u.textWidth(footerTxt));
            if (isEmpty) titleW = Math.max(titleW, u.textWidth(emptyTxt));

            int pad = 7;
            int cols = useGrid ? COLS : Math.max(1, Math.min(9, isEmpty ? 1 : compactList.size()));
            int rows = useGrid ? ROWS : Math.max(1, (int) Math.ceil(compactList.size() / (double) Math.max(1, cols)));
            int gridW = isEmpty ? Math.max(110, titleW) : Math.max(cols * CELL, titleW);
            int pw = Math.max(gridW + pad * 2, titleW + pad * 2);
            int hdrH = 14 + loreLines.size() * 10;
            int bodyH = isEmpty ? 16 : (rows * CELL + 2);
            int footerH = !footerTxt.isEmpty() ? 12 : 0;
            int ph = pad + hdrH + bodyH + footerH + pad;

            boolean hideVanilla = cfg.getBool("shulker_hide_vanilla_list", true);
            int px = realMx + 12;
            int py = hideVanilla ? (realMy - 12) : (realMy + 24);
            if (px + pw > sw - 4) px = Math.max(4, realMx - pw - 10);
            if (py + ph > sh - 4) py = Math.max(4, sh - ph - 4);
            if (py < 4) py = 4;

            g.nextStratum();
            u.drawSoftShadow(px, py, pw, ph, 7);
            int bg = ClientState.lerpColor(0xF20B0D14, accent, 0.14F);
            u.drawGlassCard(px, py, pw, ph, 7, bg, accent);
            u.text(title, px + pad, py + pad, 0xFFF4F4F5, true);

            int ly = py + pad + 11;
            for (String ll : loreLines) {
                u.text(ll, px + pad, ly, 0xFFA1A1AA, false);
                ly += 10;
            }
            g.fill(px + pad, py + pad + hdrH - 3, px + pw - pad, py + pad + hdrH - 2, ClientState.withAlpha(accent, 95));

            int gx = px + pad;
            int gy = py + pad + hdrH;

            g.nextStratum();
            if (isEmpty) {
                u.text(emptyTxt, gx, gy + 3, 0xFF71717A, false);
            } else if (useGrid) {
                for (int r = 0; r < ROWS; r++) {
                    for (int c = 0; c < COLS; c++) {
                        int sx = gx + c * CELL, sy = gy + r * CELL;
                        u.drawGlassCard(sx, sy, CELL - 1, CELL - 1, 3, 0x6612141E, 0x2EFFFFFF);
                        int idx = r * COLS + c;
                        if (idx < rawItems.size()) {
                            ItemStack st = rawItems.get(idx);
                            if (!st.isEmpty()) g.item(st, sx + 1, sy + 1);
                        }
                    }
                }
            } else {
                for (int i = 0; i < compactList.size(); i++) {
                    int c = i % 9, r = i / 9;
                    int sx = gx + c * CELL, sy = gy + r * CELL;
                    u.drawGlassCard(sx, sy, CELL - 1, CELL - 1, 3, 0x6612141E, 0x2EFFFFFF);
                    ItemStack st = compactList.get(i);
                    g.item(st, sx + 1, sy + 1);
                }
            }

            g.nextStratum();
            if (!isEmpty) {
                if (useGrid) {
                    for (int r = 0; r < ROWS; r++) {
                        for (int c = 0; c < COLS; c++) {
                            int idx = r * COLS + c;
                            if (idx < rawItems.size()) {
                                ItemStack st = rawItems.get(idx);
                                if (!st.isEmpty()) {
                                    g.itemDecorations(mc.font, st, gx + c * CELL + 1, gy + r * CELL + 1);
                                }
                            }
                        }
                    }
                } else {
                    for (int i = 0; i < compactList.size(); i++) {
                        int c = i % 9, r = i / 9;
                        ItemStack st = compactList.get(i);
                        int cnt = st.getCount();
                        String cntStr = cnt > 999 ? ((cnt / 1000) + "k+") : (cnt > 1 ? String.valueOf(cnt) : null);
                        g.itemDecorations(mc.font, st, gx + c * CELL + 1, gy + r * CELL + 1, cntStr);
                    }
                }
            }
            if (footerH > 0) {
                u.text(footerTxt, gx, gy + bodyH + 2, 0xFF8E8E99, false);
            }
            if (hideVanilla) {
                clearDeferredTooltip(g);
                return 2;
            }
            return 1;
        } finally {
            InventoryScaleHelper.resumeScale(scr, g, pausedScale);
        }
    }

    private static List<ItemStack> extractBundleItems(ItemStack stack) {
        try {
            Object bc = stack.get(DataComponents.BUNDLE_CONTENTS);
            if (bc == null) return null;
            for (String mName : new String[]{"itemsCopy", "items"}) {
                try {
                    Method m = bc.getClass().getMethod(mName);
                    Object res = m.invoke(bc);
                    if (res instanceof Iterable<?> it) {
                        List<ItemStack> list = new ArrayList<ItemStack>();
                        for (Object o : it) if (o instanceof ItemStack s && !s.isEmpty()) list.add(s);
                        return list;
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static int resolveDyeAccent(String path) {
        if (path.startsWith("white_")) return 0xFFF4F4F5;
        if (path.startsWith("orange_")) return 0xFFF97316;
        if (path.startsWith("magenta_")) return 0xFFD946EF;
        if (path.startsWith("light_blue_")) return 0xFF38BDF8;
        if (path.startsWith("yellow_")) return 0xFFFACC15;
        if (path.startsWith("lime_")) return 0xFF84CC16;
        if (path.startsWith("pink_")) return 0xFFF472B6;
        if (path.startsWith("gray_")) return 0xFF71717A;
        if (path.startsWith("light_gray_")) return 0xFFA1A1AA;
        if (path.startsWith("cyan_")) return 0xFF06B6D4;
        if (path.startsWith("purple_")) return 0xFFA855F7;
        if (path.startsWith("blue_")) return 0xFF3B82F6;
        if (path.startsWith("brown_")) return 0xFFB45309;
        if (path.startsWith("green_")) return 0xFF10B981;
        if (path.startsWith("red_")) return 0xFFEF4444;
        if (path.startsWith("black_")) return 0xFF52525B;
        return 0xFFC084FC;
    }
}