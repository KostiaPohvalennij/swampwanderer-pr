package com.swampwanderer.client;

import com.swampwanderer.reforge.ReforgeComponent;
import com.swampwanderer.reforge.ReforgeHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Single shared scrollable 9-column item bag grid used identically by
 * both Inventory and Crafting screens (vanilla slots 9..35 + unlocked extra bag slots).
 */
public final class SharedBagGrid {
    public static final int COLS = 9;
    public static final int VANILLA_BAG_SLOTS = 27;
    public static final int HARD_MAX_BAG_SLOTS = VANILLA_BAG_SLOTS + com.swampwanderer.progression.PlayerProgressionData.EXTRA_BAG_SIZE;
    private static final int SLOT_GAP = 2;
    private static final int SCROLLBAR_W = 6;

    public record Layout(
        int areaX,
        int areaY,
        int areaW,
        int areaH,
        int slotSize,
        int pitch,
        int pad,
        int gridX,
        int gridY,
        int totalSlots,
        int totalRows,
        int visibleRows,
        int maxScroll,
        int sbX,
        int sbY,
        int sbW,
        int sbH
    ) {
        public int slotX(int col) {
            return this.gridX + col * this.pitch;
        }

        public int slotY(int visRow) {
            return this.gridY + visRow * this.pitch;
        }

        public int gridWidth() {
            return COLS * this.slotSize + (COLS - 1) * SLOT_GAP;
        }
    }

    private int scrollRow = 0;
    private boolean draggingScrollbar = false;

    public int getScrollRow() {
        return this.scrollRow;
    }

    public Layout compute(int areaX, int areaY, int areaW, int areaH, int unlockedBagSlots) {
        int totalSlots = Math.max(VANILLA_BAG_SLOTS, Math.min(HARD_MAX_BAG_SLOTS, unlockedBagSlots));
        int reserveSb = SCROLLBAR_W + 4;
        int availW = Math.max(COLS * 18, areaW - reserveSb);
        int maxSlotByW = (availW - (COLS - 1) * SLOT_GAP) / COLS;
        int slotSize = Math.max(18, Math.min(26, maxSlotByW));
        int pitch = slotSize + SLOT_GAP;
        int pad = Math.max(1, (slotSize - 16) / 2);

        int visibleRows = Math.max(1, (areaH + SLOT_GAP) / pitch);
        int totalRows = Math.max(1, (totalSlots + COLS - 1) / COLS);
        int maxScroll = Math.max(0, totalRows - visibleRows);
        this.scrollRow = Math.max(0, Math.min(maxScroll, this.scrollRow));

        int gridW = COLS * slotSize + (COLS - 1) * SLOT_GAP;
        int gridH = Math.min(visibleRows, totalRows) * slotSize + Math.max(0, Math.min(visibleRows, totalRows) - 1) * SLOT_GAP;
        int gridX = areaX + Math.max(0, (availW - gridW) / 2);
        int gridY = areaY + Math.max(0, (areaH - gridH) / 2);

        int sbX = gridX + gridW + 4;
        int sbY = gridY;
        int sbH = Math.max(16, gridH);
        return new Layout(
            areaX, areaY, areaW, areaH,
            slotSize, pitch, pad,
            gridX, gridY,
            totalSlots, totalRows, visibleRows, maxScroll,
            sbX, sbY, SCROLLBAR_W, sbH
        );
    }

    public void applyVanillaBagSlots(InventoryMenu menu, Layout layout, int guiLeft, int guiTop) {
        for (Slot slot : menu.slots) {
            int idx = slot.index;
            if (idx < 9 || idx > 35) {
                continue;
            }
            int bagIdx = idx - 9;
            int row = bagIdx / COLS;
            int col = bagIdx % COLS;
            int visRow = row - this.scrollRow;
            if (visRow >= 0 && visRow < layout.visibleRows()) {
                slot.x = layout.slotX(col) - guiLeft + layout.pad();
                slot.y = layout.slotY(visRow) - guiTop + layout.pad();
            } else {
                slot.x = -10000;
                slot.y = -10000;
            }
        }
    }

    public void renderBackground(GuiGraphics g, Layout layout, int mouseX, int mouseY) {
        int size = layout.slotSize();
        for (int r = 0; r < layout.visibleRows(); r++) {
            int actualRow = r + this.scrollRow;
            if (actualRow >= layout.totalRows()) {
                break;
            }
            int sy = layout.slotY(r);
            for (int c = 0; c < COLS; c++) {
                int bagIdx = actualRow * COLS + c;
                if (bagIdx >= layout.totalSlots()) {
                    break;
                }
                int sx = layout.slotX(c);
                ProgressionUi.drawRecessedSlot(g, sx, sy, size, InventoryThemeConfig.slotBorder());
            }
        }
        if (layout.maxScroll() > 0) {
            boolean sbHovered = this.draggingScrollbar
                || ProgressionUi.contains(layout.sbX(), layout.sbY(), layout.sbW(), layout.sbH(), mouseX, mouseY);
            ProgressionUi.drawScrollbar(
                g,
                layout.sbX(), layout.sbY(), layout.sbW(), layout.sbH(),
                this.scrollRow, layout.maxScroll(),
                layout.visibleRows(), layout.totalRows(),
                sbHovered
            );
        }
    }

    public void renderExtraItemsAndTooltip(GuiGraphics g, Minecraft mc, Layout layout, int mouseX, int mouseY) {
        int size = layout.slotSize();
        int pad = layout.pad();
        ItemStack hoveredStack = ItemStack.EMPTY;

        for (int r = 0; r < layout.visibleRows(); r++) {
            int actualRow = r + this.scrollRow;
            if (actualRow >= layout.totalRows()) {
                break;
            }
            int sy = layout.slotY(r);
            for (int c = 0; c < COLS; c++) {
                int bagIdx = actualRow * COLS + c;
                if (bagIdx < VANILLA_BAG_SLOTS || bagIdx >= layout.totalSlots()) {
                    continue;
                }
                int extraIdx = bagIdx - VANILLA_BAG_SLOTS;
                int sx = layout.slotX(c);
                ItemStack stack = ProgressionClientState.getExtraBagStack(extraIdx);
                boolean hovered = ProgressionUi.contains(sx, sy, size, size, mouseX, mouseY);
                if (hovered) {
                    g.fill(sx + 1, sy + 1, sx + size - 1, sy + size - 1, InventoryThemeConfig.hoverFill());
                }
                if (!stack.isEmpty()) {
                    ReforgeComponent comp = ReforgeHelper.getOrDefaultComponent(stack);
                    if (comp != null) {
                        int rgb = comp.effectiveRarity().color() & 0x00FFFFFF;
                        g.fillGradient(
                            sx + pad,
                            sy + pad + 4,
                            sx + pad + 16,
                            sy + pad + 16,
                            rgb,
                            0x66000000 | rgb
                        );
                    }
                    g.renderItem(stack, sx + pad, sy + pad);
                    g.renderItemDecorations(mc.font, stack, sx + pad, sy + pad);
                    if (hovered) {
                        hoveredStack = stack;
                    }
                }
            }
        }
        if (!hoveredStack.isEmpty()) {
            g.renderTooltip(mc.font, hoveredStack, mouseX, mouseY);
        }
    }

    public int hitTestExtraSlot(Layout layout, double mx, double my) {
        if (layout == null) {
            return -1;
        }
        int size = layout.slotSize();
        for (int r = 0; r < layout.visibleRows(); r++) {
            int actualRow = r + this.scrollRow;
            if (actualRow >= layout.totalRows()) {
                break;
            }
            int sy = layout.slotY(r);
            for (int c = 0; c < COLS; c++) {
                int bagIdx = actualRow * COLS + c;
                if (bagIdx < VANILLA_BAG_SLOTS || bagIdx >= layout.totalSlots()) {
                    continue;
                }
                int sx = layout.slotX(c);
                if (ProgressionUi.contains(sx, sy, size, size, mx, my)) {
                    return bagIdx - VANILLA_BAG_SLOTS;
                }
            }
        }
        return -1;
    }

    public boolean onMouseScrolled(Layout layout, double mx, double my, double deltaY) {
        if (layout == null || !ProgressionUi.contains(layout.areaX(), layout.areaY(), layout.areaW(), layout.areaH(), mx, my)) {
            return false;
        }
        if (layout.maxScroll() <= 0) {
            return false;
        }
        int delta = deltaY > 0 ? -1 : 1;
        int next = Math.max(0, Math.min(layout.maxScroll(), this.scrollRow + delta));
        if (next != this.scrollRow) {
            this.scrollRow = next;
            return true;
        }
        return false;
    }

    public boolean onMousePressed(Layout layout, double mx, double my, int button) {
        if (layout == null || button != 0 || layout.maxScroll() <= 0) {
            return false;
        }
        if (ProgressionUi.contains(layout.sbX() - 2, layout.sbY(), layout.sbW() + 4, layout.sbH(), mx, my)) {
            this.draggingScrollbar = true;
            updateScrollFromMouse(layout, my);
            return true;
        }
        return false;
    }

    public boolean onMouseDragged(Layout layout, double my) {
        if (!this.draggingScrollbar || layout == null || layout.maxScroll() <= 0) {
            return false;
        }
        return updateScrollFromMouse(layout, my);
    }

    public void onMouseReleased() {
        this.draggingScrollbar = false;
    }

    private boolean updateScrollFromMouse(Layout layout, double my) {
        int innerH = Math.max(1, layout.sbH() - 2);
        int thumbH = Math.max(12, Math.min(innerH, Math.round((layout.visibleRows() / (float) layout.totalRows()) * innerH)));
        int trackSpan = Math.max(1, innerH - thumbH);
        float rel = (float) ((my - (layout.sbY() + 1) - thumbH * 0.5) / trackSpan);
        int next = Math.max(0, Math.min(layout.maxScroll(), Math.round(rel * layout.maxScroll())));
        if (next != this.scrollRow) {
            this.scrollRow = next;
            return true;
        }
        return false;
    }
}
