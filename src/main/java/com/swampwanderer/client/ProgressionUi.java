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
        g.fill(left - 2, top - 2, right + 2, bottom + 2, InventoryThemeConfig.shadow(0x44));
        g.fill(left - 1, top - 1, right + 1, bottom + 1, InventoryThemeConfig.outlineDark());

        // Subtle vertical gradient inside panel body
        g.fillGradient(left, top, right, bottom, InventoryThemeConfig.panelTop(), InventoryThemeConfig.panelBottom());

        // 3D inner bevel (soft top/left highlight, deep bottom/right shadow)
        g.fill(left + 1, top + 1, right - 1, top + 2, InventoryThemeConfig.accentSoft(0x22));
        g.fill(left + 1, top + 1, left + 2, bottom - 1, InventoryThemeConfig.accentSoft(0x1A));
        g.fill(left + 1, bottom - 2, right - 1, bottom - 1, InventoryThemeConfig.shadow(0x88));
        g.fill(right - 2, top + 1, right - 1, bottom - 1, InventoryThemeConfig.shadow(0x88));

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
        int sparkle = InventoryThemeConfig.cornerSparkle();
        g.fill(left + 2, top + 2, left + 3, top + 3, sparkle);
        g.fill(right - 3, top + 2, right - 2, top + 3, sparkle);
        g.fill(left + 2, bottom - 3, left + 3, bottom - 2, sparkle);
        g.fill(right - 3, bottom - 3, right - 2, bottom - 2, sparkle);
    }

    public static void drawPanelFrame(GuiGraphics g, int left, int top, int width, int height) {
        int right = left + width;
        drawBoxFrame(g, left, top, width, height);

        // Elevated header gradient + 2px beveled divider shadow
        g.fillGradient(left + 1, top + 1, right - 1, top + 24, InventoryThemeConfig.headerTop(), InventoryThemeConfig.headerBottom());
        g.fill(left + 1, top + 1, right - 1, top + 2, InventoryThemeConfig.accentSoft(0x26));
        g.fill(left + 1, top + 24, right - 1, top + 25, InventoryThemeConfig.border());
        g.fill(left + 1, top + 25, right - 1, top + 26, InventoryThemeConfig.shadow(0x77));
    }

    public static void drawRecessedSlot(GuiGraphics g, int sx, int sy, int size, int borderColor) {
        // Recessed vertical gradient (darker top, slightly lighter bottom = carved-in depth)
        g.fillGradient(sx + 1, sy + 1, sx + size - 1, sy + size - 1, InventoryThemeConfig.slotBg(), InventoryThemeConfig.panelBottom());

        // Inner top & left shadow + subtle bottom & right warm catch-light
        int innerShadow = InventoryThemeConfig.slotInnerShadow();
        g.fill(sx + 1, sy + 1, sx + size - 1, sy + 2, innerShadow);
        g.fill(sx + 1, sy + 1, sx + 2, sy + size - 1, innerShadow);
        g.fill(sx + 2, sy + size - 2, sx + size - 1, sy + size - 1, InventoryThemeConfig.accentSoft(0x24));
        g.fill(sx + size - 2, sy + 2, sx + size - 1, sy + size - 1, InventoryThemeConfig.accentSoft(0x24));

        // Outer border + subtle accent corner pixels
        int corner = InventoryThemeConfig.accentSoft(0xCC);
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
        g.fill(railW + 1, topBarH + 1, width - railW - 1, topBarH + 4, InventoryThemeConfig.shadow(0x55));
        g.fill(railW + 1, topBarH + 1, railW + 3, height, InventoryThemeConfig.shadow(0x44));
        g.fill(width - railW - 3, topBarH + 1, width - railW - 1, height, InventoryThemeConfig.shadow(0x44));
    }

    public static void drawFtbPencilIcon(GuiGraphics g, int x, int y, boolean active) {
        int body = active ? InventoryThemeConfig.accent() : InventoryThemeConfig.textBright();
        int tip = active ? InventoryThemeConfig.textBright() : InventoryThemeConfig.textDim();
        for (int i = 0; i < 6; i++) {
            g.fill(x + 2 + i, y + 7 - i, x + 4 + i, y + 9 - i, body);
        }
        g.fill(x + 1, y + 8, x + 3, y + 10, tip);
        g.fill(x + 7, y + 1, x + 10, y + 3, InventoryThemeConfig.statusNegative());
    }

    public static void drawLockIcon(GuiGraphics g, int cx, int cy, int color) {
        int x = cx - 4;
        int y = cy - 5;
        // Shackle
        g.fill(x + 2, y, x + 6, y + 1, color);
        g.fill(x + 1, y + 1, x + 2, y + 4, color);
        g.fill(x + 6, y + 1, x + 7, y + 4, color);
        // Body
        g.fill(x, y + 4, x + 8, y + 10, color);
        // Keyhole cutout
        int hole = InventoryThemeConfig.slotBg();
        g.fill(x + 3, y + 6, x + 5, y + 8, hole);
        g.fill(x + 3, y + 8, x + 4, y + 9, hole);
    }

    public static void drawScrollbar(
        GuiGraphics g, int x, int y, int w, int h, int scroll, int maxScroll, int visible, int total, boolean hovered
    ) {
        if (h <= 4 || w <= 0) {
            return;
        }
        g.fill(x, y, x + w, y + h, InventoryThemeConfig.scrollbarTrack());
        g.renderOutline(x, y, w, h, InventoryThemeConfig.borderDim());
        if (maxScroll <= 0 || total <= 0) {
            return;
        }
        int innerH = Math.max(4, h - 2);
        int thumbH = Math.max(12, Math.min(innerH, Math.round((visible / (float) total) * innerH)));
        int thumbY = y + 1 + Math.round((scroll / (float) maxScroll) * (innerH - thumbH));
        g.fill(x + 1, thumbY, x + w - 1, thumbY + thumbH, InventoryThemeConfig.scrollbarThumb(hovered));
        g.fill(x + 1, thumbY, x + w - 1, thumbY + 1, InventoryThemeConfig.accentSoft(0x88));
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
        int bg = InventoryThemeConfig.statusPositiveBg();
        int border = InventoryThemeConfig.statusPositive();
        int check = InventoryThemeConfig.brighten(border, 38);
        g.fill(bx, by, bx + 8, by + 8, bg);
        g.fill(bx, by, bx + 8, by + 1, border);
        g.fill(bx, by + 7, bx + 8, by + 8, border);
        g.fill(bx, by, bx + 1, by + 8, border);
        g.fill(bx + 7, by, bx + 8, by + 8, border);
        // Pixel checkmark
        g.fill(bx + 2, by + 4, bx + 3, by + 6, check);
        g.fill(bx + 3, by + 5, bx + 4, by + 7, check);
        g.fill(bx + 4, by + 3, bx + 5, by + 6, check);
        g.fill(bx + 5, by + 2, bx + 6, by + 4, check);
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
        int fill = !active ? InventoryThemeConfig.disabledBgTop() : (hovered ? InventoryThemeConfig.brighten(activeFill, 0x16) : activeFill);
        int border = !active ? InventoryThemeConfig.disabledBorder() : (hovered ? InventoryThemeConfig.accent() : InventoryThemeConfig.border());
        g.fill(x, y, x + w, y + h, fill);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);
        g.drawCenteredString(font, text, x + w / 2, y + (h - 8) / 2, active ? InventoryThemeConfig.textBright() : InventoryThemeConfig.disabledText());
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
        int bgTop = active ? InventoryThemeConfig.buttonTop(hovered, hovered) : InventoryThemeConfig.disabledBgTop();
        int bgBottom = active ? InventoryThemeConfig.buttonBottom(false, hovered) : InventoryThemeConfig.disabledBgBottom();
        int border = !active ? InventoryThemeConfig.disabledBorder() : (hovered ? InventoryThemeConfig.accent() : InventoryThemeConfig.border());

        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, InventoryThemeConfig.shadow(0x77));
        g.fillGradient(x, y, x + w, y + h, bgTop, bgBottom);

        g.fill(x + 1, y + 1, x + w - 1, y + 2, active ? InventoryThemeConfig.accentSoft(hovered ? 0x55 : 0x33) : InventoryThemeConfig.borderSoft(0x22));
        g.fill(x + 1, y + 1, x + 2, y + h - 1, active ? InventoryThemeConfig.accentSoft(0x24) : InventoryThemeConfig.borderSoft(0x18));
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, InventoryThemeConfig.shadow(0x99));
        g.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, InventoryThemeConfig.shadow(0x99));

        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);

        if (active) {
            g.fill(x + 2, y + 2, x + w - 2, y + 3, hovered ? InventoryThemeConfig.accent() : InventoryThemeConfig.accentSoft(0x66));
        }

        int textColor = !active ? InventoryThemeConfig.disabledText() : (hovered ? InventoryThemeConfig.textBright() : InventoryThemeConfig.text());
        g.drawCenteredString(font, message, x + w / 2, y + (h - 8) / 2 + 1, textColor);
    }

    public static boolean contains(int x, int y, int w, int h, double px, double py) {
        return px >= x && px <= x + w && py >= y && py <= y + h;
    }
}
