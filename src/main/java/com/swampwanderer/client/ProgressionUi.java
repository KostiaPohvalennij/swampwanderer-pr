package com.swampwanderer.client;

import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Shared FTB Quests-inspired drawing and hit-testing primitives for progression screens and graphs.
 */
public final class ProgressionUi {
    private ProgressionUi() {}

    public static void drawBoxFrame(GuiGraphics g, int left, int top, int width, int height) {
        int right = left + width;
        int bottom = top + height;

        // Soft outer drop shadow for depth
        g.fill(left - 2, top - 2, right + 2, bottom + 2, 0x44000000);
        g.fill(left - 1, top - 1, right + 1, bottom + 1, 0xFF050507);

        // Subtle vertical gradient inside panel body
        g.fillGradient(left, top, right, bottom, InventoryThemeConfig.panelTop(), InventoryThemeConfig.panelBottom());

        // 3D inner bevel (soft top/left highlight, deep bottom/right shadow)
        g.fill(left + 1, top + 1, right - 1, top + 2, InventoryThemeConfig.accentSoft(0x22));
        g.fill(left + 1, top + 1, left + 2, bottom - 1, InventoryThemeConfig.accentSoft(0x1A));
        g.fill(left + 1, bottom - 2, right - 1, bottom - 1, 0x88000000);
        g.fill(right - 2, top + 1, right - 1, bottom - 1, 0x88000000);

        // Theme outer border + ornate accent corner brackets
        int goldBorder = InventoryThemeConfig.border();
        int goldCorner = InventoryThemeConfig.accent();
        g.fill(left, top, right, top + 1, goldBorder);
        g.fill(left, bottom - 1, right, bottom, goldBorder);
        g.fill(left, top, left + 1, bottom, goldBorder);
        g.fill(right - 1, top, right, bottom, goldBorder);

        g.fill(left, top, left + 5, top + 1, goldCorner);
        g.fill(left, top, left + 1, top + 5, goldCorner);
        g.fill(right - 5, top, right, top + 1, goldCorner);
        g.fill(right - 1, top, right, top + 5, goldCorner);
        g.fill(left, bottom - 1, left + 5, bottom, goldCorner);
        g.fill(left, bottom - 5, left + 1, bottom, goldCorner);
        g.fill(right - 5, bottom - 1, right, bottom, goldCorner);
        g.fill(right - 1, bottom - 5, right, bottom, goldCorner);

        // Corner diamond accent pixels
        g.fill(left + 2, top + 2, left + 3, top + 3, 0x88FFEBA8);
        g.fill(right - 3, top + 2, right - 2, top + 3, 0x88FFEBA8);
        g.fill(left + 2, bottom - 3, left + 3, bottom - 2, 0x88FFEBA8);
        g.fill(right - 3, bottom - 3, right - 2, bottom - 2, 0x88FFEBA8);
    }

    public static void drawPanelFrame(GuiGraphics g, int left, int top, int width, int height) {
        int right = left + width;
        drawBoxFrame(g, left, top, width, height);

        // Elevated header gradient + 2px beveled divider shadow
        g.fillGradient(left + 1, top + 1, right - 1, top + 24, InventoryThemeConfig.headerTop(), InventoryThemeConfig.headerBottom());
        g.fill(left + 1, top + 1, right - 1, top + 2, InventoryThemeConfig.accentSoft(0x26));
        g.fill(left + 1, top + 24, right - 1, top + 25, InventoryThemeConfig.border());
        g.fill(left + 1, top + 25, right - 1, top + 26, 0x77000000);
    }

    public static void drawRecessedSlot(GuiGraphics g, int sx, int sy, int size, int borderColor) {
        // Recessed vertical gradient (darker top, slightly lighter bottom = carved-in depth)
        g.fillGradient(sx + 1, sy + 1, sx + size - 1, sy + size - 1, InventoryThemeConfig.slotBg(), InventoryThemeConfig.panelBottom());

        // Inner top & left shadow + subtle bottom & right warm catch-light
        g.fill(sx + 1, sy + 1, sx + size - 1, sy + 2, 0xCC010102);
        g.fill(sx + 1, sy + 1, sx + 2, sy + size - 1, 0xCC010102);
        g.fill(sx + 2, sy + size - 2, sx + size - 1, sy + size - 1, InventoryThemeConfig.accentSoft(0x28));
        g.fill(sx + size - 2, sy + 2, sx + size - 1, sy + size - 1, InventoryThemeConfig.accentSoft(0x28));

        // Outer border + subtle accent corner pixels
        int corner = InventoryThemeConfig.accent();
        g.fill(sx, sy, sx + size, sy + 1, borderColor);
        g.fill(sx, sy + size - 1, sx + size, sy + size, borderColor);
        g.fill(sx, sy, sx + 1, sy + size, borderColor);
        g.fill(sx + size - 1, sy, sx + size, sy + size, borderColor);
        g.fill(sx, sy, sx + 2, sy + 1, corner);
        g.fill(sx + size - 2, sy, sx + size, sy + 1, corner);
        g.fill(sx, sy + size - 1, sx + 2, sy + size, corner);
        g.fill(sx + size - 2, sy + size - 1, sx + size, sy + size, corner);
    }

    public static void drawFtbOverlayBackdrop(GuiGraphics g, int width, int height, int topBarH, int railW) {
        // Deep matte backdrop with subtle gradients and rail shadows
        g.fillGradient(0, 0, width, topBarH, InventoryThemeConfig.headerTop(), InventoryThemeConfig.panelBottom());
        g.fill(0, topBarH, width, topBarH + 1, InventoryThemeConfig.border());
        g.fillGradient(0, topBarH + 1, railW, height, InventoryThemeConfig.panelTop(), InventoryThemeConfig.panelBottom());
        g.fillGradient(width - railW, topBarH + 1, width, height, InventoryThemeConfig.panelTop(), InventoryThemeConfig.panelBottom());
        g.fill(railW, topBarH + 1, railW + 1, height, InventoryThemeConfig.slotBorder());
        g.fill(width - railW - 1, topBarH + 1, width - railW, height, InventoryThemeConfig.slotBorder());
        g.fillGradient(railW + 1, topBarH + 1, width - railW - 1, height, InventoryThemeConfig.panelBottom(), InventoryThemeConfig.slotBg());

        // Soft drop shadow beneath the top bar and beside the rails
        g.fill(railW + 1, topBarH + 1, width - railW - 1, topBarH + 4, 0x55000000);
        g.fill(railW + 1, topBarH + 1, railW + 3, height, 0x44000000);
        g.fill(width - railW - 3, topBarH + 1, width - railW - 1, height, 0x44000000);
    }

    public static void drawFtbPencilIcon(GuiGraphics g, int x, int y, boolean active) {
        int body = active ? 0xFFF2C264 : 0xFFE6E8EE;
        int tip = active ? 0xFFFFE59A : 0xFFB0B4C0;
        for (int i = 0; i < 6; i++) {
            g.fill(x + 2 + i, y + 7 - i, x + 4 + i, y + 9 - i, body);
        }
        g.fill(x + 1, y + 8, x + 3, y + 10, tip);
        g.fill(x + 7, y + 1, x + 10, y + 3, 0xFFE07A7A);
    }

    public static void drawConnectionLine(
        GuiGraphics g, float x1, float y1, float x2, float y2, int color, float thickness
    ) {
        drawDependencyLine(g, x1, y1, x2, y2, color, thickness, false);
    }

    public static void drawDependencyLine(
        GuiGraphics g, float x1, float y1, float x2, float y2, int color, float thickness, boolean arrow
    ) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.hypot(dx, dy);
        if (len < 0.5f) {
            return;
        }
        float angle = (float) Math.atan2(dy, dx);
        int half = Math.max(1, Math.round(thickness * 0.5f));
        g.pose().pushPose();
        g.pose().translate(x1, y1, 0.0f);
        g.pose().mulPose(Axis.ZP.rotation(angle));
        g.fill(0, -half, Math.round(len), half, color);
        if (arrow && len > 24.0f) {
            int mid = Math.round(len * 0.5f);
            g.fill(mid - 3, -3, mid - 1, -1, color);
            g.fill(mid - 1, -2, mid + 2, 2, color);
            g.fill(mid - 3, 1, mid - 1, 3, color);
        }
        g.pose().popPose();
    }

    public static void drawFtbCheckmark(GuiGraphics g, int rightX, int topY) {
        int bx = rightX - 7;
        int by = topY - 1;
        g.fill(bx, by, bx + 8, by + 8, 0xFF1F472B);
        g.fill(bx, by, bx + 8, by + 1, 0xFF5CE072);
        g.fill(bx, by + 7, bx + 8, by + 8, 0xFF5CE072);
        g.fill(bx, by, bx + 1, by + 8, 0xFF5CE072);
        g.fill(bx + 7, by, bx + 8, by + 8, 0xFF5CE072);
        // Pixel checkmark
        g.fill(bx + 2, by + 4, bx + 3, by + 6, 0xFF98FFAA);
        g.fill(bx + 3, by + 5, bx + 4, by + 7, 0xFF98FFAA);
        g.fill(bx + 4, by + 3, bx + 5, by + 6, 0xFF98FFAA);
        g.fill(bx + 5, by + 2, bx + 6, by + 4, 0xFF98FFAA);
    }

    public static void drawMiniButton(
        GuiGraphics g,
        Font font,
        int x,
        int y,
        int w,
        int h,
        String text,
        boolean active,
        int mouseX,
        int mouseY,
        int activeFill
    ) {
        boolean hovered = active && contains(x, y, w, h, mouseX, mouseY);
        int fill = !active ? 0xFF202127 : (hovered ? brighten(activeFill, 0x16) : activeFill);
        int border = !active ? 0xFF353740 : (hovered ? 0xFFD9C077 : 0xFF565968);
        g.fill(x, y, x + w, y + h, fill);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);
        g.drawCenteredString(font, text, x + w / 2, y + (h - 8) / 2, active ? 0xFFF2F4F8 : 0xFF707480);
    }

    public static void drawThemedWidgetButton(
        GuiGraphics g,
        Font font,
        int x,
        int y,
        int w,
        int h,
        net.minecraft.network.chat.Component message,
        boolean active,
        boolean hovered
    ) {
        int bgTop = active ? InventoryThemeConfig.buttonTop(false, hovered) : 0xFF17181E;
        int bgBottom = active ? InventoryThemeConfig.buttonBottom(false, hovered) : 0xFF111216;
        int border = !active ? 0xFF33353E : (hovered ? InventoryThemeConfig.accent() : InventoryThemeConfig.border());

        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0x55000000);
        g.fillGradient(x, y, x + w, y + h, bgTop, bgBottom);

        g.fill(x + 1, y + 1, x + w - 1, y + 2, active ? InventoryThemeConfig.accentSoft(0x2E) : 0x16FFFFFF);
        g.fill(x + 1, y + 1, x + 2, y + h - 1, active ? InventoryThemeConfig.accentSoft(0x1E) : 0x10FFFFFF);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0x88000000);
        g.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, 0x88000000);

        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);

        if (active) {
            g.fill(x + 2, y + 2, x + w - 2, y + 3, hovered ? InventoryThemeConfig.accent() : InventoryThemeConfig.accentSoft(0x66));
        }

        int textColor = !active ? 0xFF6B6F7B : (hovered ? InventoryThemeConfig.text() : InventoryThemeConfig.textDim());
        g.drawCenteredString(font, message, x + w / 2, y + (h - 8) / 2 + 1, textColor);
    }

    public static boolean contains(int x, int y, int w, int h, double px, double py) {
        return px >= x && px <= x + w && py >= y && py <= y + h;
    }

    private static int brighten(int argb, int delta) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, ((argb >>> 16) & 0xFF) + delta);
        int g = Math.min(255, ((argb >>> 8) & 0xFF) + delta);
        int b = Math.min(255, (argb & 0xFF) + delta);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
