package dev.aetheria.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import dev.aetheria.client.common.UiBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.core.NonNullList;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;

import java.util.*;

public final class ShulkerTooltipHelper {
    private static final int COLS = 9;
    private static final int ROWS = 3;
    private static final int CELL = 18;

    private ShulkerTooltipHelper() {}

    public static boolean renderIfApplicable(GuiGraphicsExtractor g, Minecraft mc, int sw, int sh, int mouseX, int mouseY, ItemStack stack) {
        if (g == null || mc == null || stack == null || stack.isEmpty()) return false;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("shulker_enabled", true)) return false;

        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        boolean isShulker = path.endsWith("shulker_box");
        boolean allCont = cfg.getBool("shulker_all_containers", false);
        if (!isShulker && !allCont) return false;

        ItemContainerContents container = stack.get(DataComponents.CONTAINER);
        if (container == null && !isShulker) return false;

        boolean shiftHeld = InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
        if (cfg.getBool("shulker_require_shift", false) && !shiftHeld) return false;

        NonNullList<ItemStack> rawItems = NonNullList.withSize(27, ItemStack.EMPTY);
        if (container != null) {
            try { container.copyInto(rawItems); } catch (Throwable ignored) {}
        }

        boolean isEmpty = true;
        for (int i = 0; i < rawItems.size(); i++) {
            if (!rawItems.get(i).isEmpty()) { isEmpty = false; break; }
        }
        if (isEmpty && !cfg.getBool("shulker_show_empty", true)) return false;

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

        int titleW = u.textWidth(title);
        for (String ll : loreLines) titleW = Math.max(titleW, u.textWidth(ll));

        int pad = 7;
        int cols = useGrid ? COLS : Math.max(1, Math.min(9, isEmpty ? 1 : compactList.size()));
        int rows = useGrid ? ROWS : Math.max(1, (int) Math.ceil(compactList.size() / (double) Math.max(1, cols)));
        int gridW = isEmpty ? Math.max(110, titleW) : Math.max(cols * CELL, titleW);
        int pw = Math.max(gridW + pad * 2, titleW + pad * 2);
        int hdrH = 14 + loreLines.size() * 10;
        int bodyH = isEmpty ? 16 : (rows * CELL + 2);
        int footerH = ("smart".equals(mode) && !isEmpty && !shiftHeld) ? 11 : 0;
        int ph = pad + hdrH + bodyH + footerH + pad;

        int px = mouseX + 12;
        int py = mouseY - 12;
        if (px + pw > sw - 4) px = Math.max(4, mouseX - pw - 10);
        if (py + ph > sh - 4) py = Math.max(4, sh - ph - 4);
        if (py < 4) py = 4;

        g.nextStratum();
        u.drawSoftShadow(px, py, pw, ph, 7);
        int bg = ClientState.lerpColor(0xF00B0D14, accent, 0.14F);
        u.drawGlassCard(px, py, pw, ph, 7, bg, accent);
        u.text(title, px + pad, py + pad, 0xFFF4F4F5, true);

        int ly = py + pad + 11;
        for (String ll : loreLines) {
            u.text(ll, px + pad, ly, 0xFFA1A1AA, false);
            ly += 10;
        }
        g.fill(px + pad, py + pad + hdrH - 3, px + pw - pad, py + pad + hdrH - 2, ClientState.withAlpha(accent, 90));

        int gx = px + pad;
        int gy = py + pad + hdrH;

        if (isEmpty) {
            u.text("Empty Container", gx, gy + 3, 0xFF71717A, false);
        } else if (useGrid) {
            for (int r = 0; r < ROWS; r++) {
                for (int c = 0; c < COLS; c++) {
                    int sx = gx + c * CELL, sy = gy + r * CELL;
                    u.drawGlassCard(sx, sy, CELL - 1, CELL - 1, 3, 0x6612141E, 0x26FFFFFF);
                    int idx = r * COLS + c;
                    if (idx < rawItems.size()) {
                        ItemStack st = rawItems.get(idx);
                        if (!st.isEmpty()) {
                            g.item(st, sx + 1, sy + 1);
                            g.itemDecorations(mc.font, st, sx + 1, sy + 1);
                        }
                    }
                }
            }
        } else {
            for (int i = 0; i < compactList.size(); i++) {
                int c = i % 9, r = i / 9;
                int sx = gx + c * CELL, sy = gy + r * CELL;
                u.drawGlassCard(sx, sy, CELL - 1, CELL - 1, 3, 0x6612141E, 0x26FFFFFF);
                ItemStack st = compactList.get(i);
                g.item(st, sx + 1, sy + 1);
                String cntStr = st.getCount() > 1 ? String.valueOf(st.getCount()) : null;
                g.itemDecorations(mc.font, st, sx + 1, sy + 1, cntStr);
            }
        }

        if (footerH > 0) {
            u.text("Hold [Shift] for 9x3 Grid", gx, gy + bodyH + 2, 0xFF71717A, false);
        }
        return cfg.getBool("shulker_hide_vanilla_list", true);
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
        return 0xFFC084FC; // Undyed classic purple shulker
    }
}