package com.swampwanderer.client;

import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/**
 * Stylized tab button that stays anchored to dynamically positioned container screens.
 */
public class InventoryTabWidget extends AbstractButton {
    private final IntSupplier anchorX;
    private final IntSupplier anchorY;
    private final int offsetX;
    private final int offsetY;
    private final boolean selected;
    private final int accentColor;
    private final Runnable onPress;

    public InventoryTabWidget(
        IntSupplier anchorX,
        IntSupplier anchorY,
        int offsetX,
        int offsetY,
        int width,
        int height,
        Component label,
        boolean selected,
        int accentColor,
        Runnable onPress
    ) {
        super(anchorX.getAsInt() + offsetX, anchorY.getAsInt() + offsetY, width, height, label);
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.selected = selected;
        this.accentColor = accentColor;
        this.onPress = onPress;
    }

    private void syncPosition() {
        this.setX(anchorX.getAsInt() + offsetX);
        this.setY(anchorY.getAsInt() + offsetY);
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        syncPosition();
        return super.isMouseOver(mouseX, mouseY);
    }

    @Override
    protected boolean clicked(double mouseX, double mouseY) {
        syncPosition();
        return super.clicked(mouseX, mouseY);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        syncPosition();
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        int bgTop = selected ? 0xFF2B241E : (isHoveredOrFocused() ? 0xFF252028 : 0xFF17141A);
        int bgBottom = selected ? 0xFF1E1915 : 0xFF110F14;
        int border = selected ? 0xFFD2A957 : (isHoveredOrFocused() ? 0xFF8C7245 : 0xFF473E35);

        g.fillGradient(x, y, x + w, y + h, bgTop, bgBottom);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);
        if (!selected) {
            g.fill(x, y + h - 1, x + w, y + h, 0xFF342C24);
        }
        g.fill(x + 2, y + 2, x + w - 2, y + 4, selected ? accentColor : ((accentColor & 0x00FFFFFF) | 0x66000000));

        Font font = Minecraft.getInstance().font;
        int textColor = selected ? 0xFFF7E7C0 : (isHoveredOrFocused() ? 0xFFE3D7BE : 0xFFA59B8C);
        g.drawCenteredString(font, getMessage(), x + w / 2, y + (h - 8) / 2 + 1, textColor);
    }

    @Override
    public void onPress() {
        onPress.run();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
