package com.swampwanderer.client;

import com.swampwanderer.client.ProgressionScreen.HoverHint;
import com.swampwanderer.client.ProgressionScreen.Tab;
import com.swampwanderer.client.ProgressionScreen.ThemedButton;
import com.swampwanderer.client.ProgressionScreen.UiClick;
import com.swampwanderer.progression.ProgressionCorePayloads.SaveDevConfigPayload;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Widget population, top status bar (points/XP), side rails, edit pencil, collapsible chapters drawer,
 * and hover-hint tooltip dispatch for {@link ProgressionScreen}.
 */
final class ProgressionChromeAndWidgets {
    private ProgressionChromeAndWidgets() {}

    static void populateWidgets(ProgressionScreen s) {
        s.clearScreenWidgets();

        s.attachWidget(new InventoryTabWidget(
            () -> 0, () -> 0, 4, 2, 62, 20,
            ProgressionLocalization.tr("tab.swampwanderer.inventory"), false, InventoryThemeConfig.border(),
            () -> {
                InventoryTabsHandler.setCraftingMode(false);
                if (s.mc() != null && s.mc().player != null) {
                    s.mc().setScreen(new InventoryScreen(s.mc().player));
                }
            }
        ));
        s.attachWidget(new InventoryTabWidget(
            () -> 0, () -> 0, 68, 2, 66, 20,
            ProgressionLocalization.tr("tab.swampwanderer.crafting"), false, InventoryThemeConfig.accent(),
            () -> {
                InventoryTabsHandler.setCraftingMode(true);
                if (s.mc() != null && s.mc().player != null) {
                    s.mc().setScreen(new InventoryScreen(s.mc().player));
                }
            }
        ));
        s.attachWidget(new InventoryTabWidget(
            () -> 0, () -> 0, 136, 2, 74, 20,
            ProgressionLocalization.tr("tab.swampwanderer.progression_short"), true, InventoryThemeConfig.accent(),
            () -> {}
        ));

        Player player = s.mc() != null ? s.mc().player : null;
        boolean canEdit = ProgressionNetwork.canUseDevMenu(player);
        int rx = s.width - 20;
        s.attachWidget(new ThemedButton(
            rx, 4, 16, 16, Component.literal("✕"), btn -> s.onClose()
        ));

        if (canEdit) {
            rx -= 40;
            ThemedButton devBtn = new ThemedButton(
                rx, 4, 38, 16,
                Component.literal("⚙ ").append(ProgressionLocalization.tr("button.swampwanderer.dev")),
                btn -> {
                    if (s.mc() != null) {
                        s.mc().setScreen(new ProgressionDevScreen(s.activeTab));
                    }
                }
            );
            devBtn.setTooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.dev_btn")));
            s.attachWidget(devBtn);
        }

        rx -= 52;
        ThemedButton centerBtn = new ThemedButton(
            rx, 4, 50, 16,
            Component.literal("⌖ ").append(ProgressionLocalization.tr("button.swampwanderer.center")),
            btn -> {
                s.focusCategory = "all";
                s.resetCameraForTab();
            }
        );
        centerBtn.setTooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.center")));
        s.attachWidget(centerBtn);

        if (s.editMode && s.isTreeTab()) {
            int tx = ProgressionScreen.RAIL_W + 6;
            int ty = ProgressionScreen.TOP_BAR_H + 3;
            int btnH = 15;
            s.attachWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.add_skill"),
                btn -> ProgressionEditTreeController.openSkillPicker(s, -s.panX, -s.panY, null)
            ).bounds(tx, ty, 44, btnH)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.add_skill")))
                .build());
            tx += 46;
            if (s.activeTab == Tab.ACTIVE) {
                s.attachWidget(Button.builder(
                    ProgressionLocalization.tr("button.swampwanderer.starter_preset"),
                    btn -> {
                        s.editDraft.applyStarterPreset();
                        s.rebuildGraphAndSelection();
                    }
                ).bounds(tx, ty, 66, btnH)
                    .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.starter_preset")))
                    .build());
                tx += 68;
            }
            s.attachWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.auto_layout"),
                btn -> {
                    s.setLayoutForTab(s.editDraft, s.exportDefaultLayoutForTab(s.editDraft));
                    s.linkingChildSkillId = null;
                    s.incompatibleSourceSkillId = null;
                    s.rebuildGraphAndSelection();
                }
            ).bounds(tx, ty, 38, btnH)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.auto_layout")))
                .build());
            tx += 40;
            s.attachWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.clear_tree"),
                btn -> {
                    s.setLayoutForTab(s.editDraft, Map.of());
                    s.linkingChildSkillId = null;
                    s.incompatibleSourceSkillId = null;
                    s.selectedNodeId = null;
                    s.rebuildGraphAndSelection();
                }
            ).bounds(tx, ty, 46, btnH)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.clear_tree")))
                .build());

            s.attachWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.save_tree"),
                btn -> {
                    PacketDistributor.sendToServer(new SaveDevConfigPayload(s.editDraft.toTag()));
                    s.editMode = false;
                    s.editDraft = null;
                    s.linkingChildSkillId = null;
                    s.incompatibleSourceSkillId = null;
                    s.draggingSkillId = null;
                    s.ctxOpen = false;
                    ProgressionEditTreeController.closeSkillPicker(s);
                    s.updateLayoutBounds();
                    s.rebuildGraphAndSelection();
                    s.populateWidgets();
                }
            ).bounds(s.width - ProgressionScreen.RAIL_W - 62, ty, 58, btnH)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.save_tree")))
                .build());
        }

        s.dodgeStyleButton = new ThemedButton(
            ProgressionScreen.RAIL_W + 6, ProgressionScreen.TOP_BAR_H + 24, 168, 16,
            Component.literal("Ухилення"),
            btn -> PacketDistributor.sendToServer(
                new ProgressionNetwork.SetDodgeStylePayload(!ProgressionClientState.isMulticlassEnderstep())
            )
        );
        s.dodgeStyleButton.setTooltip(Tooltip.create(Component.literal(
            "Перемкнути тип ухилення для мультикласу:\n• Степ/Кувирок (2 етапи, витрачає стаміну)\n• Ендерстеп (1 натискання, витрачає ману)"
        )));
        s.dodgeStyleButton.visible = false;
        s.attachWidget(s.dodgeStyleButton);

        int mw = Math.min(320, s.width - 24);
        int mh = Math.min(236, s.height - 32);
        int mx = (s.width - mw) / 2;
        int my = (s.height - mh) / 2;
        s.pickerSearchBox = new EditBox(
            s.font(), mx + 8, my + 27, mw - 16, 15,
            ProgressionLocalization.tr("screen.swampwanderer.picker.search")
        );
        s.pickerSearchBox.setHint(ProgressionLocalization.tr("screen.swampwanderer.picker.search"));
        s.pickerSearchBox.setValue(s.pickerQuery);
        s.pickerSearchBox.setResponder(val -> {
            s.pickerQuery = val == null ? "" : val;
            s.pickerScroll = 0;
        });
        s.pickerSearchBox.setVisible(s.pickerOpen);
        s.attachWidget(s.pickerSearchBox);

        int bx = s.inspX + 6;
        int bw = ProgressionScreen.FLOATING_INSP_W - 12;
        if (s.editMode && s.isTreeTab()) {
            s.upgradeButton = s.attachManualRenderWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.link_parent"),
                btn -> ProgressionEditTreeController.toggleLinkModeForSelected(s)
            ).bounds(bx, s.inspY + s.inspH - 42, bw, 17)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.link_parent")))
                .build());
            s.equipButton = s.attachManualRenderWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.remove_node"),
                btn -> ProgressionEditTreeController.removeSelectedFromCustomTree(s)
            ).bounds(bx, s.inspY + s.inspH - 22, bw, 17)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.remove_node")))
                .build());
        } else if (s.isTreeTab()) {
            int inspW = (s.activeTab == Tab.MAGIC && !s.editMode)
                ? Math.max(150, s.canvasX + s.canvasW - s.inspX - 6)
                : ProgressionScreen.FLOATING_INSP_W;
            int btnW = (s.activeTab == Tab.MAGIC && !s.editMode) ? Math.max(70, (inspW - 18) / 2) : bw;
            if (s.activeTab == Tab.MAGIC && !s.editMode) {
                s.upgradeButton = s.attachManualRenderWidget(new ThemedButton(bx, s.inspY + s.inspH - 32, btnW, 18, Component.literal("..."), btn -> s.onInspectorUpgrade()));
                s.equipButton = s.attachManualRenderWidget(new ThemedButton(bx + btnW + 6, s.inspY + s.inspH - 32, btnW, 18, Component.literal("..."), btn -> s.onInspectorEquip()));
            } else {
                s.upgradeButton = s.attachManualRenderWidget(new ThemedButton(bx, s.inspY + s.inspH - 42, bw, 17, Component.literal("..."), btn -> s.onInspectorUpgrade()));
                s.equipButton = s.attachManualRenderWidget(new ThemedButton(bx, s.inspY + s.inspH - 22, bw, 17, Component.literal("..."), btn -> s.onInspectorEquip()));
            }
        } else {
            s.upgradeButton = s.attachManualRenderWidget(new ThemedButton(bx, s.inspY + s.inspH - 24, bw, 18, Component.literal("..."), btn -> s.onInspectorUpgrade()));
            s.equipButton = null;
        }
    }

    static boolean renderActiveHoverHint(ProgressionScreen s, GuiGraphics g, int mouseX, int mouseY) {
        if (s.chaptersOpen && ProgressionUi.contains(ProgressionScreen.RAIL_W + 1, s.canvasY, ProgressionScreen.DRAWER_W, s.canvasH, mouseX, mouseY)) {
            return false;
        }
        for (int i = s.hoverHints.size() - 1; i >= 0; i--) {
            HoverHint hint = s.hoverHints.get(i);
            if (ProgressionUi.contains(hint.x(), hint.y(), hint.w(), hint.h(), mouseX, mouseY)) {
                g.renderTooltip(s.font(), hint.lines(), mouseX, mouseY);
                return true;
            }
        }
        return false;
    }

    static void renderTopBarInfo(ProgressionScreen s, GuiGraphics g) {
        int points = ProgressionClientState.getSkillPoints();
        Component ptsText = ProgressionLocalization.tr("screen.swampwanderer.points.unified", points);
        int w = s.font().width(ptsText);
        Player player = s.mc() != null ? s.mc().player : null;
        boolean canEdit = ProgressionNetwork.canUseDevMenu(player);
        int rightReserve = 24 + 54 + (canEdit ? 42 : 0);
        int badgeX = s.width - rightReserve - w - 10;
        g.fill(badgeX, 5, badgeX + w + 8, 19, InventoryThemeConfig.panelAlt());
        g.fill(badgeX, 5, badgeX + w + 8, 6, InventoryThemeConfig.accent());
        g.drawString(s.font(), ptsText, badgeX + 4, 8, InventoryThemeConfig.textBright());

        int rpgLvl = ProgressionClientState.getRpgLevel();
        int rpgXp = ProgressionClientState.getRpgXp();
        int rpgNext = ProgressionClientState.getRpgXpNext();
        Component lvlText = ProgressionLocalization.tr("screen.swampwanderer.rpg_level", rpgLvl, rpgXp, rpgNext);
        int lw = s.font().width(lvlText);
        int lvlX = badgeX - lw - 14;
        if (lvlX > 260) {
            g.fill(lvlX, 5, lvlX + lw + 8, 19, InventoryThemeConfig.xpBarTrack());
            g.fill(lvlX, 5, lvlX + lw + 8, 6, InventoryThemeConfig.xpBarFill());
            float pct = Math.max(0.0f, Math.min(1.0f, (float) rpgXp / Math.max(1, rpgNext)));
            int barW = Math.round((lw + 6) * pct);
            if (barW > 0) {
                g.fill(lvlX + 1, 17, lvlX + 1 + barW, 19, InventoryThemeConfig.xpBarFill());
            }
            g.drawString(s.font(), lvlText, lvlX + 4, 8, InventoryThemeConfig.xpText());
        }

        if (s.editMode && s.isTreeTab()) {
            g.fill(ProgressionScreen.RAIL_W + 1, ProgressionScreen.TOP_BAR_H + 1, s.width - ProgressionScreen.RAIL_W - 1, ProgressionScreen.TOP_BAR_H + 20, InventoryThemeConfig.panelOverlay(0xE6));
            g.fill(ProgressionScreen.RAIL_W + 1, ProgressionScreen.TOP_BAR_H + 20, s.width - ProgressionScreen.RAIL_W - 1, ProgressionScreen.TOP_BAR_H + 21, InventoryThemeConfig.border());
        }
    }

    static void renderRailsAndDrawer(ProgressionScreen s, GuiGraphics g, int mouseX, int mouseY) {
        Player player = s.mc() != null ? s.mc().player : null;
        if (s.isTreeTab() && ProgressionNetwork.canUseDevMenu(player)) {
            int px = s.width - ProgressionScreen.RAIL_W + 3;
            int py = s.height - 20;
            boolean hoverPen = !s.pickerOpen && ProgressionUi.contains(px - 2, py - 2, 18, 18, mouseX, mouseY);
            g.fill(px - 1, py - 1, px + 15, py + 15, s.editMode ? InventoryThemeConfig.buttonTop(true, false) : InventoryThemeConfig.buttonTop(false, hoverPen));
            ProgressionUi.drawFtbPencilIcon(g, px + 2, py + 2, s.editMode);
            s.customClicks.add(new UiClick(px - 2, py - 2, 18, 18, () -> ProgressionEditTreeController.toggleEditMode(s)));
            s.hoverHints.add(new HoverHint(px - 2, py - 2, 18, 18, ProgressionLocalization.tr("tip.swampwanderer.pencil")));
        }

        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 400.0F);
        int dx = ProgressionScreen.RAIL_W + 1;
        int dy = s.canvasY;
        int dh = s.canvasH;
        int dw = ProgressionScreen.DRAWER_W;
        g.fill(dx, dy, dx + dw, dy + dh, InventoryThemeConfig.panelBottom());
        g.fill(dx + dw - 1, dy, dx + dw, dy + dh, InventoryThemeConfig.border());
        g.fill(dx, dy, dx + dw, dy + 15, InventoryThemeConfig.headerTop());
        g.fill(dx, dy + 15, dx + dw, dy + 16, InventoryThemeConfig.border());
        g.drawString(s.font(), ProgressionLocalization.tr("screen.swampwanderer.chapters"), dx + 6, dy + 4, InventoryThemeConfig.text());

        int ry = dy + 19;
        int rowH = 18;
        ry = addDrawerTabRow(s, g, dx + 4, ry, dw - 8, rowH, Tab.PASSIVE,
            ProgressionLocalization.tr("tab.swampwanderer.passive"), 0xFFE05A5A, mouseX, mouseY);
        ry = addDrawerTabRow(s, g, dx + 4, ry, dw - 8, rowH, Tab.ACTIVE,
            ProgressionLocalization.tr("tab.swampwanderer.active"), 0xFF53C9A3, mouseX, mouseY);
        ry = addDrawerTabRow(s, g, dx + 4, ry, dw - 8, rowH, Tab.MAGIC,
            ProgressionLocalization.tr("tab.swampwanderer.magic"), 0xFFB07CE8, mouseX, mouseY);
        ry = addDrawerTabRow(s, g, dx + 4, ry, dw - 8, rowH, Tab.SPECIALIZATION,
            ProgressionLocalization.tr("tab.swampwanderer.specialization"), 0xFFE8B04A, mouseX, mouseY);

        int hdrY = ry + 3;
        int bottomY = dy + dh - 4;
        if (hdrY + 24 < bottomY) {
            g.fill(dx, hdrY, dx + dw - 1, hdrY + 1, InventoryThemeConfig.border());
            g.fill(dx, hdrY + 1, dx + dw - 1, hdrY + 15, InventoryThemeConfig.headerTop());
            g.fill(dx, hdrY + 15, dx + dw - 1, hdrY + 16, InventoryThemeConfig.border());
            g.drawString(s.font(), "Усі активні бафи", dx + 6, hdrY + 4, InventoryThemeConfig.text());

            int listY = hdrY + 19;
            int listH = bottomY - listY;
            java.util.List<ClassTraitPanel.TraitLine> summary = ClassTraitPanel.buildAllActiveBuffsSummary(
                ProgressionClientState.getClassData(),
                com.swampwanderer.classes.ClassConfigManager.get()
            );
            int maxScroll = ClassTraitPanel.render(g, s.font(), summary, dx + 5, listY, dw - 14, listH, s.drawerBuffsScroll);
            s.drawerBuffsMaxScroll = maxScroll;
            if (s.drawerBuffsScroll > maxScroll) {
                s.drawerBuffsScroll = maxScroll;
            }
            if (maxScroll > 0) {
                ProgressionUi.drawScrollbar(g, dx + dw - 6, listY, 4, listH, s.drawerBuffsScroll, maxScroll, listH, listH + maxScroll, false);
            }
        }
        g.pose().popPose();
    }

    private static int addDrawerTabRow(
        ProgressionScreen s, GuiGraphics g, int x, int y, int w, int h, Tab tab, Component label, int accentColor, int mouseX, int mouseY
    ) {
        boolean selected = s.activeTab == tab;
        boolean hovered = !s.pickerOpen && ProgressionUi.contains(x, y, w, h, mouseX, mouseY);
        int bgTop = InventoryThemeConfig.buttonTop(selected, hovered);
        int bgBottom = InventoryThemeConfig.buttonBottom(selected, hovered);
        int border = selected ? InventoryThemeConfig.accent() : (hovered ? accentColor : InventoryThemeConfig.border());

        g.fill(x, y + h, x + w, y + h + 1, 0x77000000);
        g.fillGradient(x, y, x + w, y + h, bgTop, bgBottom);
        g.fill(x + 3, y + 1, x + w - 1, y + 2, InventoryThemeConfig.accentSoft(0x28));
        g.fill(x + 3, y + h - 2, x + w - 1, y + h - 1, 0x88000000);
        g.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, 0x77000000);

        g.fill(x, y, x + 3, y + h, accentColor);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);

        String clipped = s.font().plainSubstrByWidth(label.getString(), w - 10);
        g.drawString(s.font(), clipped, x + 7, y + 5, selected ? InventoryThemeConfig.text() : InventoryThemeConfig.textDim());

        s.customClicks.add(new UiClick(x, y, w, h, () -> s.switchTab(tab)));
        return y + h + 3;
    }
}
