package com.swampwanderer.client;

import java.awt.Color;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Bloom-free inventory color theme customization screen with presets,
 * 6 customizable channels (Panel, Buttons, Border, Accent, Slots, Text),
 * and an HSV rainbow square + brightness bar picker.
 */
public class InventoryThemeScreen extends Screen {
    private static final int PANEL_W = 316;
    private static final int PANEL_H = 266;
    private static final int SV_BOX_W = 168;
    private static final int SV_BOX_H = 108;
    private static final int VAL_BAR_W = 14;

    private record ThemePreset(String name, int panel, int button, int border, int accent, int slot, int text) {}

    private static final ThemePreset[] PRESETS = {
        new ThemePreset("Чорно-золота", 0x14141B, 0x1E1B24, 0x7D6129, 0xE5C158, 0x0F0F14, 0xD4AF37),
        new ThemePreset("Багряна", 0x1B1114, 0x261519, 0x7D2A33, 0xE55864, 0x130B0D, 0xE87680),
        new ThemePreset("Смарагдова", 0x101A15, 0x15261D, 0x266B4A, 0x52D18E, 0x0B120E, 0x72E0A6),
        new ThemePreset("Крижана", 0x10161F, 0x162130, 0x2B5E8C, 0x62B8FF, 0x0A0F16, 0x82C8FF),
        new ThemePreset("Фіолетова", 0x17111F, 0x221730, 0x61358C, 0xBE75FF, 0x100B16, 0xD49CFF),
        new ThemePreset("Графітова", 0x1A1B1F, 0x25272E, 0x50545E, 0xB8C0D0, 0x111216, 0xD8DCE6)
    };

    private static final String[] TARGET_LABELS = {"Панель", "Кнопки", "Рамка", "Акцент", "Слоти", "Текст"};

    private final Screen parent;
    private final int[] colors = new int[6];
    private int selectedTarget = 0;
    private float hue = 0.0f;
    private float sat = 1.0f;
    private float val = 1.0f;
    private int dragMode = 0; // 0=none, 1=HS square, 2=V bar
    private EditBox hexBox;
    private boolean updatingHex = false;

    public InventoryThemeScreen(Screen parent) {
        super(Component.literal("Кольорова гама інвентаря"));
        this.parent = parent;
        this.colors[0] = InventoryThemeConfig.getPanelRgb();
        this.colors[1] = InventoryThemeConfig.getButtonRgb();
        this.colors[2] = InventoryThemeConfig.getBorderRgb();
        this.colors[3] = InventoryThemeConfig.getAccentRgb();
        this.colors[4] = InventoryThemeConfig.getSlotRgb();
        this.colors[5] = InventoryThemeConfig.getTextRgb();
        loadHsvFromTarget();
    }

    private void loadHsvFromTarget() {
        int rgb = this.colors[this.selectedTarget] & 0xFFFFFF;
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        float[] hsb = Color.RGBtoHSB(r, g, b, null);
        this.hue = hsb[0];
        this.sat = hsb[1];
        this.val = hsb[2];
        syncHexBox();
    }

    private void applyHsvToTarget() {
        int rgb = Color.HSBtoRGB(this.hue, this.sat, this.val) & 0xFFFFFF;
        this.colors[this.selectedTarget] = rgb;
        syncHexBox();
    }

    private void syncHexBox() {
        if (this.hexBox != null && !this.updatingHex) {
            this.updatingHex = true;
            this.hexBox.setValue(String.format("#%06X", this.colors[this.selectedTarget] & 0xFFFFFF));
            this.updatingHex = false;
        }
    }

    @Override
    protected void init() {
        int left = (this.width - PANEL_W) / 2;
        int top = (this.height - PANEL_H) / 2;

        // 6 preset buttons (2 rows x 3 cols)
        int pw = 92;
        for (int i = 0; i < PRESETS.length; i++) {
            int col = i % 3;
            int row = i / 3;
            ThemePreset preset = PRESETS[i];
            addRenderableWidget(createFlatButton(
                left + 14 + col * (pw + 6), top + 26 + row * 22, pw, 18,
                Component.literal(preset.name()),
                btn -> {
                    this.colors[0] = preset.panel();
                    this.colors[1] = preset.button();
                    this.colors[2] = preset.border();
                    this.colors[3] = preset.accent();
                    this.colors[4] = preset.slot();
                    this.colors[5] = preset.text();
                    loadHsvFromTarget();
                }
            ));
        }

        // 6 target channel buttons
        int tw = 45;
        for (int i = 0; i < 6; i++) {
            final int idx = i;
            addRenderableWidget(createFlatButton(
                left + 14 + i * (tw + 3), top + 76, tw, 18,
                Component.literal(TARGET_LABELS[i]),
                btn -> {
                    this.selectedTarget = idx;
                    loadHsvFromTarget();
                }
            ));
        }

        int rightColX = left + 14 + SV_BOX_W + 8 + VAL_BAR_W + 12;
        this.hexBox = new EditBox(this.font, rightColX, top + 162, 86, 18, Component.literal("HEX"));
        this.hexBox.setMaxLength(7);
        this.hexBox.setValue(String.format("#%06X", this.colors[this.selectedTarget] & 0xFFFFFF));
        this.hexBox.setResponder(text -> {
            if (this.updatingHex) {
                return;
            }
            String clean = text.startsWith("#") ? text.substring(1) : text;
            if (clean.length() == 6) {
                try {
                    this.colors[this.selectedTarget] = Integer.parseInt(clean, 16) & 0xFFFFFF;
                    this.updatingHex = true;
                    loadHsvFromTarget();
                    this.updatingHex = false;
                } catch (NumberFormatException ignored) {
                }
            }
        });
        addRenderableWidget(this.hexBox);

        addRenderableWidget(createFlatButton(
            left + 14, top + 234, 140, 20,
            Component.literal("Застосувати"),
            btn -> {
                InventoryThemeConfig.setColors(
                    this.colors[0], this.colors[1], this.colors[2],
                    this.colors[3], this.colors[4], this.colors[5]
                );
                onClose();
            }
        ));

        addRenderableWidget(createFlatButton(
            left + 162, top + 234, 140, 20,
            Component.literal("Скасувати"),
            btn -> onClose()
        ));
    }

    private Button createFlatButton(int x, int y, int w, int h, Component text, Button.OnPress onPress) {
        return new Button(x, y, w, h, text, onPress, s -> s.get().copy()) {
            @Override
            protected void renderWidget(GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
                int btnRgb = InventoryThemeScreen.this.colors[1];
                int bg = 0xFF000000 | (this.isHoveredOrFocused() ? scaleRgb(btnRgb, 1.32f) : btnRgb);
                int border = 0xFF000000 | (this.isHoveredOrFocused()
                    ? InventoryThemeScreen.this.colors[3]
                    : InventoryThemeScreen.this.colors[2]);
                int txtCol = 0xFF000000 | InventoryThemeScreen.this.colors[5];
                gfx.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), bg);
                gfx.renderOutline(getX(), getY(), getWidth(), getHeight(), border);
                gfx.drawCenteredString(
                    InventoryThemeScreen.this.font,
                    getMessage(),
                    getX() + getWidth() / 2,
                    getY() + (getHeight() - 8) / 2,
                    txtCol
                );
            }
        };
    }

    @Override
    public void renderBackground(GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
        gfx.fill(0, 0, this.width, this.height, 0x9007070B);
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
        renderBackground(gfx, mouseX, mouseY, partialTick);
        int left = (this.width - PANEL_W) / 2;
        int top = (this.height - PANEL_H) / 2;

        int panelCol = 0xF5000000 | this.colors[0];
        int borderCol = 0xFF000000 | this.colors[2];
        int accentCol = 0xFF000000 | this.colors[3];
        int slotCol = 0xFF000000 | this.colors[4];
        int textCol = 0xFF000000 | this.colors[5];

        gfx.fill(left, top, left + PANEL_W, top + PANEL_H, panelCol);
        gfx.renderOutline(left, top, PANEL_W, PANEL_H, borderCol);
        gfx.renderOutline(left + 2, top + 2, PANEL_W - 4, PANEL_H - 4, accentCol);

        gfx.drawString(
            this.font,
            this.title,
            left + (PANEL_W - this.font.width(this.title)) / 2,
            top + 10,
            textCol,
            false
        );

        // Highlight active channel button
        int tw = 45;
        int tx = left + 14 + this.selectedTarget * (tw + 3);
        gfx.renderOutline(tx - 1, top + 75, tw + 2, 20, accentCol);

        // 1) HSV 2D Rainbow Square (X = Hue 0..1, Y = Saturation 1..0)
        int boxX = left + 14;
        int boxY = top + 106;
        int step = 4;
        for (int py = 0; py < SV_BOX_H; py += step) {
            int cellH = Math.min(step, SV_BOX_H - py);
            float s = 1.0f - (py + cellH * 0.5f) / SV_BOX_H;
            for (int px = 0; px < SV_BOX_W; px += step) {
                int cellW = Math.min(step, SV_BOX_W - px);
                float h = (px + cellW * 0.5f) / SV_BOX_W;
                int col = 0xFF000000 | (Color.HSBtoRGB(h, Mth.clamp(s, 0.0f, 1.0f), this.val) & 0xFFFFFF);
                gfx.fill(boxX + px, boxY + py, boxX + px + cellW, boxY + py + cellH, col);
            }
        }
        gfx.renderOutline(boxX - 1, boxY - 1, SV_BOX_W + 2, SV_BOX_H + 2, borderCol);

        // Marker circle/crosshair inside rainbow square
        int curX = boxX + Math.round(this.hue * (SV_BOX_W - 1));
        int curY = boxY + Math.round((1.0f - this.sat) * (SV_BOX_H - 1));
        gfx.renderOutline(curX - 3, curY - 3, 7, 7, 0xFF000000);
        gfx.renderOutline(curX - 2, curY - 2, 5, 5, 0xFFFFFFFF);

        // 2) Vertical Brightness (Value) bar
        int valX = boxX + SV_BOX_W + 8;
        int valY = boxY;
        for (int py = 0; py < SV_BOX_H; py += 2) {
            int cellH = Math.min(2, SV_BOX_H - py);
            float v = 1.0f - (py + cellH * 0.5f) / SV_BOX_H;
            int col = 0xFF000000 | (Color.HSBtoRGB(this.hue, this.sat, Mth.clamp(v, 0.0f, 1.0f)) & 0xFFFFFF);
            gfx.fill(valX, valY + py, valX + VAL_BAR_W, valY + py + cellH, col);
        }
        gfx.renderOutline(valX - 1, valY - 1, VAL_BAR_W + 2, SV_BOX_H + 2, borderCol);
        int knobY = valY + Math.round((1.0f - this.val) * (SV_BOX_H - 1));
        gfx.fill(valX - 2, knobY - 2, valX + VAL_BAR_W + 2, knobY + 2, 0xFFFFFFFF);
        gfx.renderOutline(valX - 2, knobY - 2, VAL_BAR_W + 4, 4, 0xFF000000);

        // 3) Right column: Live color preview + sample slot + HEX + RGB
        int rightColX = valX + VAL_BAR_W + 12;
        int curRgb = this.colors[this.selectedTarget];
        gfx.fill(rightColX, boxY, rightColX + 62, boxY + 34, 0xFF000000 | curRgb);
        gfx.renderOutline(rightColX, boxY, 62, 34, borderCol);

        gfx.fill(rightColX + 68, boxY, rightColX + 86, boxY + 18, slotCol);
        gfx.renderOutline(rightColX + 68, boxY, 18, 18, borderCol);

        gfx.drawString(this.font, "HEX:", rightColX, boxY + 42, textCol, false);

        int r = (curRgb >> 16) & 0xFF;
        int g = (curRgb >> 8) & 0xFF;
        int b = curRgb & 0xFF;
        gfx.drawString(this.font, "R: " + r + "  G: " + g, rightColX, boxY + 82, textCol, false);
        gfx.drawString(this.font, "B: " + b, rightColX, boxY + 94, textCol, false);

        super.render(gfx, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int left = (this.width - PANEL_W) / 2;
            int top = (this.height - PANEL_H) / 2;
            int boxX = left + 14;
            int boxY = top + 106;
            int valX = boxX + SV_BOX_W + 8;

            if (mouseX >= boxX && mouseX <= boxX + SV_BOX_W && mouseY >= boxY && mouseY <= boxY + SV_BOX_H) {
                this.dragMode = 1;
                updateHsFromMouse(mouseX, mouseY, boxX, boxY);
                return true;
            }
            if (mouseX >= valX - 2 && mouseX <= valX + VAL_BAR_W + 2 && mouseY >= boxY && mouseY <= boxY + SV_BOX_H) {
                this.dragMode = 2;
                updateValFromMouse(mouseY, boxY);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && this.dragMode != 0) {
            int left = (this.width - PANEL_W) / 2;
            int top = (this.height - PANEL_H) / 2;
            int boxX = left + 14;
            int boxY = top + 106;
            if (this.dragMode == 1) {
                updateHsFromMouse(mouseX, mouseY, boxX, boxY);
                return true;
            }
            if (this.dragMode == 2) {
                updateValFromMouse(mouseY, boxY);
                return true;
            }
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            this.dragMode = 0;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void updateHsFromMouse(double mouseX, double mouseY, int boxX, int boxY) {
        this.hue = Mth.clamp((float) ((mouseX - boxX) / SV_BOX_W), 0.0f, 0.9999f);
        this.sat = Mth.clamp(1.0f - (float) ((mouseY - boxY) / SV_BOX_H), 0.0f, 1.0f);
        applyHsvToTarget();
    }

    private void updateValFromMouse(double mouseY, int boxY) {
        this.val = Mth.clamp(1.0f - (float) ((mouseY - boxY) / SV_BOX_H), 0.0f, 1.0f);
        applyHsvToTarget();
    }

    private static int scaleRgb(int rgb, float factor) {
        int r = Math.min(255, Math.max(0, Math.round(((rgb >> 16) & 0xFF) * factor)));
        int g = Math.min(255, Math.max(0, Math.round(((rgb >> 8) & 0xFF) * factor)));
        int b = Math.min(255, Math.max(0, Math.round((rgb & 0xFF) * factor)));
        return (r << 16) | (g << 8) | b;
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
