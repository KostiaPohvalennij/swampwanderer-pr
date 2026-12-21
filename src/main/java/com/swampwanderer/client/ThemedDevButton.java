package com.swampwanderer.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * Dark gothic themed button and tab matching the Inventory UI reference and InventoryThemeConfig.
 */
public class ThemedDevButton extends Button {
    private final boolean selected;
    private final boolean tabStyle;

    public ThemedDevButton(int x, int y, int width, int height, Component message, OnPress onPress, boolean selected, boolean tabStyle) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
        this.selected = selected;
        this.tabStyle = tabStyle;
    }

    public static ThemedDevButton create(int x, int y, int width, int height, String text, OnPress onPress, boolean selected) {
        return new ThemedDevButton(x, y, width, height, Component.literal(text), onPress, selected, false);
    }

    public static ThemedDevButton createTab(int x, int y, int width, int height, String text, OnPress onPress, boolean selected) {
        return new ThemedDevButton(x, y, width, height, Component.literal(text), onPress, selected, true);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int border = InventoryThemeConfig.border();
        int accent = InventoryThemeConfig.accent();
        int textCol = InventoryThemeConfig.text();

        boolean hovered = this.isHoveredOrFocused();
        int topFill = InventoryThemeConfig.buttonTop(this.selected, hovered);
        int botFill = InventoryThemeConfig.buttonBottom(this.selected, hovered);
        int x = getX();
        int y = getY();
        int w = this.width;
        int h = this.height;

        // Subtle vertical gradient fill matching Inventory UI
        g.fillGradient(x, y, x + w, y + h, topFill, botFill);

        if (this.tabStyle || this.selected) {
            // Double-frame gold border matching the Inventory top tabs
            int outer = (this.selected || hovered) ? accent : border;
            int inner = this.selected ? brighten(accent, -0x28) : (hovered ? border : InventoryThemeConfig.slotBorder());
            g.renderOutline(x, y, w, h, outer);
            if (w > 4 && h > 4) {
                g.renderOutline(x + 2, y + 2, w - 4, h - 4, inner);
            }
        } else {
            int outlineCol = hovered ? accent : border;
            g.renderOutline(x, y, w, h, outlineCol);
            // Crisp subtle top bevel inside inactive buttons
            if (w > 2 && h > 2) {
                g.hLine(x + 1, x + w - 2, y + 1, 0x22FFFFFF);
            }
        }

        var font = Minecraft.getInstance().font;
        String label = getMessage().getString();
        int fgCol = this.selected ? 0xFFFFEA8A : (hovered ? 0xFFFFFFFF : brighten(textCol, 0x16));
        int tx = x + (w - font.width(label)) / 2;
        int ty = y + (h - 8) / 2 + (h % 2 == 1 ? 0 : 0);
        g.drawString(font, label, tx, ty, fgCol, true);
    }

    private static int brighten(int argb, int delta) {
        int a = (argb >> 24) & 0xFF;
        int r = Math.min(255, Math.max(0, ((argb >> 16) & 0xFF) + delta));
        int g = Math.min(255, Math.max(0, ((argb >> 8) & 0xFF) + delta));
        int b = Math.min(255, Math.max(0, (argb & 0xFF) + delta));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /**
     * Draw an opaque Inventory-style panel with crisp gold border and horizontal header divider.
     */
    public static void drawPanel(GuiGraphics g, net.minecraft.client.gui.Font font, int x, int y, int w, int h, String title) {
        int panelTop = InventoryThemeConfig.panelTop();
        int panelBot = InventoryThemeConfig.panelBottom();
        int border = InventoryThemeConfig.border();
        int accent = InventoryThemeConfig.accent();

        g.fillGradient(x, y, x + w, y + h, panelTop, panelBot);
        g.renderOutline(x, y, w, h, border);
        if (w > 2 && h > 2) {
            g.renderOutline(x + 1, y + 1, w - 2, h - 2, 0x18FFFFFF);
        }
        if (title != null && !title.isEmpty()) {
            g.drawString(font, title, x + 7, y + 6, accent, true);
            g.fill(x + 5, y + 17, x + w - 5, y + 18, accent);
            g.fill(x + 5, y + 18, x + w - 5, y + 19, 0x66000000);
        }
    }

    /**
     * Draw a recessed dark Inventory-style slot frame behind a borderless EditBox.
     */
    public static void drawEditBoxSlot(GuiGraphics g, net.minecraft.client.gui.components.EditBox box) {
        int x = box.getX() - 2;
        int y = box.getY() - 2;
        int w = box.getWidth() + 4;
        int h = box.getHeight() + 4;
        int bg = InventoryThemeConfig.slotBg();
        int outline = box.isFocused() ? InventoryThemeConfig.accent() : InventoryThemeConfig.slotBorder();
        g.fill(x, y, x + w, y + h, bg);
        g.renderOutline(x, y, w, h, outline);
    }

    /**
     * Draw a thin vertical gold scrollbar matching the Inventory screenshot.
     */
    public static void drawScrollbar(GuiGraphics g, int x, int y, int h, int scroll, int visibleCount, int totalCount) {
        if (h <= 8 || totalCount <= visibleCount) {
            return;
        }
        int trackW = 4;
        g.fill(x, y, x + trackW, y + h, 0xFF0A0A0F);
        g.renderOutline(x, y, trackW, h, 0xFF2B2518);

        int maxScroll = Math.max(1, totalCount - visibleCount);
        int thumbH = Math.max(14, Math.round(h * (visibleCount / (float) totalCount)));
        int travel = Math.max(0, h - thumbH);
        int thumbY = y + Math.round(travel * Math.min(1.0f, Math.max(0.0f, scroll / (float) maxScroll)));
        g.fill(x + 1, thumbY, x + trackW - 1, thumbY + thumbH, InventoryThemeConfig.accent());
    }
}
