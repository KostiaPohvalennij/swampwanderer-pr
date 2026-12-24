package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/**
 * Radial spell-selection wheel for The Hive-Crook (opened with WEAPON_ABILITY_KEY, default Mouse 4).
 * Matches SpellRadialScreen visually while showing live Iron's Spellbooks cooldown overlays.
 */
public class HiveCrookRadialScreen extends Screen {
    private static final double INNER_R = 26.0;
    private static final double OUTER_R = 86.0;
    private static final double ICON_R = 56.0;

    private final Map<ResourceLocation, MagicSpellView> spellsById;
    private final List<ResourceLocation> spells;
    private final int maxSlots;
    private final int initialSelected;
    private int hoveredSlot = -1;

    public HiveCrookRadialScreen(Map<ResourceLocation, MagicSpellView> spellsById) {
        super(Component.empty());
        this.spellsById = spellsById;
        this.spells = IronsSpellbooksCompat.HIVE_CROOK_SPELLS;
        this.maxSlots = Math.max(1, this.spells.size());
        this.initialSelected = Math.max(0, Math.min(this.maxSlots - 1, InventoryTabsHandler.getSelectedHiveCrookSpell()));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int cx = this.width / 2;
        int cy = this.height / 2;
        double dx = mouseX - cx;
        double dy = mouseY - cy;
        double dist = Math.hypot(dx, dy);

        if (dist > 18.0 && this.maxSlots > 0) {
            double angle = Math.atan2(dy, dx) + Math.PI / 2.0;
            if (angle < 0.0) {
                angle += Math.PI * 2.0;
            }
            this.hoveredSlot = ((int) Math.floor((angle / (Math.PI * 2.0)) * this.maxSlots + 0.5)) % this.maxSlots;
        } else {
            this.hoveredSlot = -1;
        }

        drawWheelSectors(g, cx, cy);

        for (int i = 0; i < this.maxSlots; i++) {
            double theta = -Math.PI / 2.0 + (Math.PI * 2.0 * i) / this.maxSlots;
            int ix = (int) Math.round(cx + Math.cos(theta) * ICON_R);
            int iy = (int) Math.round(cy + Math.sin(theta) * ICON_R);
            boolean isHov = i == this.hoveredSlot;
            boolean isSel = i == this.initialSelected;

            int border = isHov ? 0xFFFFE58A : (isSel ? 0xFFD4AF37 : 0xFF6B5322);
            int bg = isHov ? 0xEE241D12 : 0xDD0B0B10;
            int bx = ix - 10;
            int by = iy - 10;
            g.fill(bx, by, bx + 20, by + 20, bg);
            g.fill(bx, by, bx + 20, by + 1, border);
            g.fill(bx, by + 19, bx + 20, by + 20, border);
            g.fill(bx, by, bx + 1, by + 20, border);
            g.fill(bx + 19, by, bx + 20, by + 20, border);

            ResourceLocation spellId = i < this.spells.size() ? this.spells.get(i) : null;
            MagicSpellView view = spellId != null ? this.spellsById.get(spellId) : null;
            ResourceLocation tex = (view != null && view.texture() != null)
                ? view.texture()
                : (spellId != null ? IronsSpellbooksCompat.getSpellIcon(spellId) : null);
            if (tex != null) {
                g.blit(tex, ix - 8, iy - 8, 16, 16, 0.0f, 0.0f, 16, 16, 16, 16);
                float cdPct = IronsSpellbooksCompat.getClientCooldownPercent(spellId);
                if (cdPct > 0.001f) {
                    int h = Math.max(1, Math.min(16, Math.round(16.0f * cdPct)));
                    g.fill(ix - 8, iy + 8 - h, ix + 8, iy + 8, 0xAA0A0A10);
                }
            } else {
                g.drawCenteredString(this.font, String.valueOf(i + 1), ix, iy - 4, 0xFF7D6129);
            }
        }

        int displaySlot = this.hoveredSlot >= 0 ? this.hoveredSlot : this.initialSelected;
        ResourceLocation activeId = displaySlot < this.spells.size() ? this.spells.get(displaySlot) : null;
        MagicSpellView activeView = activeId != null ? this.spellsById.get(activeId) : null;
        Component centerText = activeView != null
            ? activeView.displayName()
            : (activeId != null
                ? Component.translatable("spell." + activeId.getNamespace() + "." + activeId.getPath())
                : Component.literal("#" + (displaySlot + 1)));
        int textColor = activeId != null ? 0xFFFFE58A : 0xFF8C7A52;
        g.drawCenteredString(this.font, centerText, cx, cy - 4, textColor);
    }

    private void drawWheelSectors(GuiGraphics g, int cx, int cy) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f pose = g.pose().last().pose();
        Tesselator tesselator = Tesselator.getInstance();
        int segsPerSector = Math.max(4, 36 / this.maxSlots);
        double sectorSpan = (Math.PI * 2.0) / this.maxSlots;

        for (int i = 0; i < this.maxSlots; i++) {
            boolean isHov = i == this.hoveredSlot;
            boolean isSel = i == this.initialSelected;
            int r, gr, b, a;
            if (isHov) {
                r = 0x4A; gr = 0x38; b = 0x14; a = 0xD8;
            } else if (isSel) {
                r = 0x26; gr = 0x1E; b = 0x0E; a = 0xCC;
            } else {
                r = 0x0D; gr = 0x0D; b = 0x12; a = 0xBF;
            }

            double startAngle = -Math.PI / 2.0 + (i - 0.5) * sectorSpan;
            BufferBuilder buf = tesselator.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
            for (int s = 0; s <= segsPerSector; s++) {
                double aRad = startAngle + (sectorSpan * s) / segsPerSector;
                float cos = (float) Math.cos(aRad);
                float sin = (float) Math.sin(aRad);
                buf.addVertex(pose, cx + cos * (float) OUTER_R, cy + sin * (float) OUTER_R, 0.0f).setColor(r, gr, b, a);
                buf.addVertex(pose, cx + cos * (float) INNER_R, cy + sin * (float) INNER_R, 0.0f).setColor(r, gr, b, a);
            }
            BufferUploader.drawWithShader(buf.buildOrThrow());
        }

        // Gold outer ring
        int totalRingSegs = 64;
        BufferBuilder ring = tesselator.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int s = 0; s <= totalRingSegs; s++) {
            double rad = (Math.PI * 2.0 * s) / totalRingSegs;
            float cos = (float) Math.cos(rad);
            float sin = (float) Math.sin(rad);
            ring.addVertex(pose, cx + cos * (float) (OUTER_R + 1.2), cy + sin * (float) (OUTER_R + 1.2), 0.0f)
                .setColor(0xB8, 0x8E, 0x38, 0xE0);
            ring.addVertex(pose, cx + cos * (float) (OUTER_R - 0.5), cy + sin * (float) (OUTER_R - 0.5), 0.0f)
                .setColor(0xB8, 0x8E, 0x38, 0xE0);
        }
        BufferUploader.drawWithShader(ring.buildOrThrow());
        RenderSystem.disableBlend();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && this.hoveredSlot >= 0) {
            selectAndClose(this.hoveredSlot);
            return true;
        }
        if (button == 1 || button == 0) {
            this.onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (InventoryTabsHandler.WEAPON_ABILITY_KEY.matchesMouse(button)) {
            if (this.hoveredSlot >= 0) {
                selectAndClose(this.hoveredSlot);
            } else {
                this.onClose();
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (InventoryTabsHandler.WEAPON_ABILITY_KEY.matches(keyCode, scanCode)) {
            if (this.hoveredSlot >= 0) {
                selectAndClose(this.hoveredSlot);
            } else {
                this.onClose();
            }
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void selectAndClose(int slot) {
        InventoryTabsHandler.setSelectedHiveCrookSpell(slot);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.1F));
        this.onClose();
    }
}
