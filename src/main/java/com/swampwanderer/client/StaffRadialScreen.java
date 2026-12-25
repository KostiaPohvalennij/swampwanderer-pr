package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.ArrayList;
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
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/**
 * Extra 4-slot radial spell wheel for any Iron's Spellbooks StaffItem (#0A).
 * - Release M4 / LMB: select hovered slot
 * - RMB: bind currently selected built-in spell to hovered slot
 * - Shift+RMB: clear hovered slot
 * Uses strictly InventoryThemeConfig colors.
 */
public class StaffRadialScreen extends Screen {
    private static final double INNER_R = 26.0;
    private static final double OUTER_R = 86.0;
    private static final double ICON_R = 56.0;

    private final Map<ResourceLocation, MagicSpellView> spellsById;
    private final List<ResourceLocation> localSpells;
    private final int maxSlots = IronsSpellbooksCompat.STAFF_WHEEL_SLOTS;
    private int selectedSlot;
    private int hoveredSlot = -1;

    public StaffRadialScreen(Map<ResourceLocation, MagicSpellView> spellsById, ItemStack staffStack) {
        super(Component.empty());
        this.spellsById = spellsById;
        this.localSpells = new ArrayList<>(IronsSpellbooksCompat.getStaffBoundSpells(staffStack));
        while (this.localSpells.size() < this.maxSlots) {
            this.localSpells.add(null);
        }
        this.selectedSlot = Math.max(0, Math.min(this.maxSlots - 1, IronsSpellbooksCompat.getStaffSelectedSlot(staffStack)));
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

        if (dist > 18.0) {
            double angle = Math.atan2(dy, dx) + Math.PI / 2.0;
            if (angle < 0.0) {
                angle += Math.PI * 2.0;
            }
            this.hoveredSlot = ((int) Math.floor((angle / (Math.PI * 2.0)) * this.maxSlots + 0.5)) % this.maxSlots;
        } else {
            this.hoveredSlot = -1;
        }

        drawWheelSectors(g, cx, cy);

        int accent = InventoryThemeConfig.accent();
        int borderNormal = InventoryThemeConfig.slotBorder();
        int borderSel = InventoryThemeConfig.border();
        int bgNormal = InventoryThemeConfig.panelOverlay(0xDD);
        int bgHov = InventoryThemeConfig.withAlpha(InventoryThemeConfig.buttonTop(true, true), 0xEE);
        int cdOverlay = InventoryThemeConfig.cooldownSweepDark();

        for (int i = 0; i < this.maxSlots; i++) {
            double theta = -Math.PI / 2.0 + (Math.PI * 2.0 * i) / this.maxSlots;
            int ix = (int) Math.round(cx + Math.cos(theta) * ICON_R);
            int iy = (int) Math.round(cy + Math.sin(theta) * ICON_R);
            boolean isHov = i == this.hoveredSlot;
            boolean isSel = i == this.selectedSlot;

            int border = isHov ? accent : (isSel ? borderSel : borderNormal);
            int bg = isHov ? bgHov : bgNormal;
            int bx = ix - 10;
            int by = iy - 10;
            g.fill(bx, by, bx + 20, by + 20, bg);
            g.fill(bx, by, bx + 20, by + 1, border);
            g.fill(bx, by + 19, bx + 20, by + 20, border);
            g.fill(bx, by, bx + 1, by + 20, border);
            g.fill(bx + 19, by, bx + 20, by + 20, border);

            ResourceLocation spellId = this.localSpells.get(i);
            MagicSpellView view = spellId != null ? this.spellsById.get(spellId) : null;
            ResourceLocation tex = (view != null && view.texture() != null)
                ? view.texture()
                : (spellId != null ? IronsSpellbooksCompat.getSpellIcon(spellId) : null);
            if (tex != null) {
                g.blit(tex, ix - 8, iy - 8, 16, 16, 0.0f, 0.0f, 16, 16, 16, 16);
                float cdPct = IronsSpellbooksCompat.getClientCooldownPercent(spellId);
                if (cdPct > 0.001f) {
                    int h = Math.max(1, Math.min(16, Math.round(16.0f * cdPct)));
                    g.fill(ix - 8, iy + 8 - h, ix + 8, iy + 8, cdOverlay);
                }
            } else {
                g.drawCenteredString(this.font, String.valueOf(i + 1), ix, iy - 4, InventoryThemeConfig.textMuted());
            }
        }

        int displaySlot = this.hoveredSlot >= 0 ? this.hoveredSlot : this.selectedSlot;
        ResourceLocation activeId = this.localSpells.get(displaySlot);
        MagicSpellView activeView = activeId != null ? this.spellsById.get(activeId) : null;
        Component centerText = activeView != null
            ? activeView.displayName()
            : (activeId != null
                ? Component.translatable("spell." + activeId.getNamespace() + "." + activeId.getPath())
                : Component.translatable("hud.swampwanderer.staff_wheel.unbound", displaySlot + 1));
        int textColor = activeId != null ? accent : InventoryThemeConfig.textDim();
        g.drawCenteredString(this.font, centerText, cx, cy - 4, textColor);
        g.drawCenteredString(
            this.font,
            Component.translatable("hud.swampwanderer.staff_wheel.hint"),
            cx,
            cy + (int) OUTER_R + 10,
            InventoryThemeConfig.textDim()
        );
    }

    private void drawWheelSectors(GuiGraphics g, int cx, int cy) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f pose = g.pose().last().pose();
        Tesselator tesselator = Tesselator.getInstance();
        int segsPerSector = Math.max(6, 36 / this.maxSlots);
        double sectorSpan = (Math.PI * 2.0) / this.maxSlots;

        int hovCol = InventoryThemeConfig.withAlpha(InventoryThemeConfig.buttonTop(true, true), 0xD8);
        int selCol = InventoryThemeConfig.withAlpha(InventoryThemeConfig.buttonTop(true, false), 0xCC);
        int baseCol = InventoryThemeConfig.panelOverlay(0xBF);
        int rimCol = InventoryThemeConfig.borderSoft(0xB0);

        for (int i = 0; i < this.maxSlots; i++) {
            boolean isHov = i == this.hoveredSlot;
            boolean isSel = i == this.selectedSlot;
            int col = isHov ? hovCol : (isSel ? selCol : baseCol);
            int a = (col >>> 24) & 0xFF, r = (col >>> 16) & 0xFF, gr = (col >>> 8) & 0xFF, b = col & 0xFF;

            double startAngle = -Math.PI / 2.0 + (i - 0.5) * sectorSpan;
            BufferBuilder buf = tesselator.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
            for (int s = 0; s <= segsPerSector; s++) {
                double ang = startAngle + (sectorSpan * s) / segsPerSector;
                float cos = (float) Math.cos(ang);
                float sin = (float) Math.sin(ang);
                buf.addVertex(pose, cx + cos * (float) OUTER_R, cy + sin * (float) OUTER_R, 0.0f).setColor(r, gr, b, a);
                buf.addVertex(pose, cx + cos * (float) INNER_R, cy + sin * (float) INNER_R, 0.0f).setColor(r, gr, b, a);
            }
            BufferUploader.drawWithShader(buf.buildOrThrow());

            int ra = (rimCol >>> 24) & 0xFF, rr = (rimCol >>> 16) & 0xFF, rg = (rimCol >>> 8) & 0xFF, rb = rimCol & 0xFF;
            BufferBuilder rim = tesselator.begin(VertexFormat.Mode.DEBUG_LINE_STRIP, DefaultVertexFormat.POSITION_COLOR);
            for (int s = 0; s <= segsPerSector; s++) {
                double ang = startAngle + (sectorSpan * s) / segsPerSector;
                rim.addVertex(pose, cx + (float) Math.cos(ang) * (float) OUTER_R, cy + (float) Math.sin(ang) * (float) OUTER_R, 0.0f)
                    .setColor(rr, rg, rb, ra);
            }
            BufferUploader.drawWithShader(rim.buildOrThrow());
        }
        RenderSystem.disableBlend();
    }

    private void commitSelectionAndClose() {
        if (this.hoveredSlot >= 0) {
            this.selectedSlot = this.hoveredSlot;
            PacketDistributor.sendToServer(new ProgressionNetwork.StaffWheelActionPayload(
                IronsSpellbooksCompat.STAFF_ACTION_SELECT, this.selectedSlot, ""
            ));
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.1f));
        }
        this.onClose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            commitSelectionAndClose();
            return true;
        }
        if (button == 1 && this.hoveredSlot >= 0) {
            if (Screen.hasShiftDown()) {
                this.localSpells.set(this.hoveredSlot, null);
                PacketDistributor.sendToServer(new ProgressionNetwork.StaffWheelActionPayload(
                    IronsSpellbooksCompat.STAFF_ACTION_CLEAR, this.hoveredSlot, ""
                ));
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.75f));
            } else {
                ResourceLocation selSpell = ProgressionClientState.getEquippedSpellInSlot(ProgressionClientState.getSelectedSpellSlot());
                if (selSpell != null) {
                    this.localSpells.set(this.hoveredSlot, selSpell);
                    this.selectedSlot = this.hoveredSlot;
                    PacketDistributor.sendToServer(new ProgressionNetwork.StaffWheelActionPayload(
                        IronsSpellbooksCompat.STAFF_ACTION_BIND, this.hoveredSlot, selSpell.toString()
                    ));
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.25f));
                }
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (InventoryTabsHandler.WEAPON_ABILITY_KEY.matches(keyCode, scanCode)) {
            commitSelectionAndClose();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (InventoryTabsHandler.WEAPON_ABILITY_KEY.matchesMouse(button)) {
            commitSelectionAndClose();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }
}
