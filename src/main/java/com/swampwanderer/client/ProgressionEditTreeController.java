package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.swampwanderer.client.ProgressionScreen.CtxEntry;
import com.swampwanderer.client.ProgressionScreen.HoverHint;
import com.swampwanderer.client.ProgressionScreen.Tab;
import com.swampwanderer.client.ProgressionScreen.UiClick;
import com.swampwanderer.client.ProgressionTreeLayout.TreeNode;
import com.swampwanderer.compat.EpicFightSkillBridge.ActiveSkillView;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.progression.ProgressionConfig.ActiveNodeLayout;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * FTB Quests-style Tree Edit Mode controller & modals: skill picker, right-click context menu,
 * parent/incompatible linking, cycle checks, and edit-mode node inspector controls.
 */
final class ProgressionEditTreeController {
    private ProgressionEditTreeController() {}

    static void toggleEditMode(ProgressionScreen s) {
        if (!s.isTreeTab()) {
            return;
        }
        if (!s.editMode) {
            s.editDraft = ProgressionClientState.getConfig().copy();
            boolean customEnabled = s.activeTab == Tab.MAGIC
                ? s.editDraft.isCustomMagicTreeEnabled()
                : s.editDraft.isCustomActiveTreeEnabled();
            if (!customEnabled) {
                s.setLayoutForTab(s.editDraft, s.exportDefaultLayoutForTab(s.editDraft));
            }
            s.editMode = true;
        } else {
            s.editMode = false;
            s.editDraft = null;
            s.linkingChildSkillId = null;
            s.incompatibleSourceSkillId = null;
            s.draggingSkillId = null;
            s.ctxOpen = false;
            closeSkillPicker(s);
        }
        s.updateLayoutBounds();
        s.rebuildGraphAndSelection();
        s.populateWidgets();
    }

    static void openSkillPicker(ProgressionScreen s, float worldX, float worldY, ResourceLocation pendingParentId) {
        s.pickerTargetX = ProgressionTreeLayout.snapToGrid(worldX);
        s.pickerTargetY = ProgressionTreeLayout.snapToGrid(worldY);
        s.pickerPendingParentId = pendingParentId;
        s.pickerScroll = 0;
        s.pickerQuery = "";
        s.pickerOpen = true;
        s.ctxOpen = false;
        if (s.pickerSearchBox != null) {
            s.pickerSearchBox.setValue("");
            s.pickerSearchBox.setVisible(true);
            s.setFocused(s.pickerSearchBox);
            s.pickerSearchBox.setFocused(true);
        }
    }

    static void closeSkillPicker(ProgressionScreen s) {
        s.pickerOpen = false;
        s.pickerPendingParentId = null;
        if (s.pickerSearchBox != null) {
            s.pickerSearchBox.setVisible(false);
            s.pickerSearchBox.setFocused(false);
        }
    }

    static void openContextMenu(ProgressionScreen s, int screenX, int screenY, TreeNode hitNode) {
        s.ctxEntries.clear();
        if (s.isEditableNode(hitNode) && s.editDraft != null) {
            ResourceLocation id = s.nodeEntryId(hitNode);
            s.selectedNodeId = hitNode.nodeId();
            ActiveRule rule = s.getRuleForTab(s.editDraft, id);
            s.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("screen.swampwanderer.ctx.link_parent"), 0xFFF2C264,
                () -> {
                    s.linkingChildSkillId = id;
                    s.incompatibleSourceSkillId = null;
                    s.ctxOpen = false;
                }
            ));
            s.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("screen.swampwanderer.ctx.add_child"), 0xFF5CE072,
                () -> openSkillPicker(s, hitNode.x() + 48.0f, hitNode.y(), id)
            ));
            s.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr(
                    "screen.swampwanderer.ctx.toggle_mode",
                    ProgressionLocalization.tr("mode.swampwanderer.short." + rule.mode().name())
                ),
                0xFF6B9EFF,
                () -> {
                    s.setRuleForTab(
                        s.editDraft,
                        id, rule.withValues(rule.mode().next(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost())
                    );
                    s.ctxOpen = false;
                }
            ));
            if (s.activeTab == Tab.ACTIVE) {
                s.ctxEntries.add(new CtxEntry(
                    ProgressionLocalization.tr(
                        "screen.swampwanderer.ctx.toggle_coexist",
                        ProgressionLocalization.tr(rule.coexist() ? "button.swampwanderer.coexist_on" : "button.swampwanderer.coexist_off")
                    ),
                    0xFF53C9A3,
                    () -> {
                        s.editDraft.setActiveRule(id, rule.withCoexist(!rule.coexist()));
                        s.ctxOpen = false;
                    }
                ));
            }
            s.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("button.swampwanderer.remove_node"), 0xFFE06C6C,
                () -> {
                    s.removeNodeForTab(s.editDraft, id);
                    if (id.equals(s.linkingChildSkillId)) {
                        s.linkingChildSkillId = null;
                    }
                    if (id.equals(s.incompatibleSourceSkillId)) {
                        s.incompatibleSourceSkillId = null;
                    }
                    s.selectedNodeId = null;
                    s.ctxOpen = false;
                    s.rebuildGraphAndSelection();
                }
            ));
        } else if (s.editDraft != null) {
            float wx = ProgressionInputController.screenToWorldX(s, screenX);
            float wy = ProgressionInputController.screenToWorldY(s, screenY);
            s.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("screen.swampwanderer.ctx.add_here"), 0xFF5CE072,
                () -> openSkillPicker(s, wx, wy, null)
            ));
            if (s.activeTab == Tab.ACTIVE) {
                s.ctxEntries.add(new CtxEntry(
                    ProgressionLocalization.tr("button.swampwanderer.starter_preset"), 0xFF53C9A3,
                    () -> {
                        s.editDraft.applyStarterPreset();
                        s.ctxOpen = false;
                    }
                ));
            }
            s.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("button.swampwanderer.auto_layout"), 0xFF9EA4B3,
                () -> {
                    s.setLayoutForTab(s.editDraft, s.exportDefaultLayoutForTab(s.editDraft));
                    s.ctxOpen = false;
                    s.rebuildGraphAndSelection();
                }
            ));
            s.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("button.swampwanderer.clear_tree"), 0xFFE06C6C,
                () -> {
                    s.setLayoutForTab(s.editDraft, Map.of());
                    s.selectedNodeId = null;
                    s.ctxOpen = false;
                    s.rebuildGraphAndSelection();
                }
            ));
        }
        int menuW = 156;
        int menuH = s.ctxEntries.size() * 18 + 4;
        s.ctxX = Math.max(4, Math.min(s.width - menuW - 4, screenX));
        s.ctxY = Math.max(ProgressionScreen.TOP_BAR_H + 2, Math.min(s.height - menuH - 4, screenY));
        s.ctxOpen = !s.ctxEntries.isEmpty();
    }

    static void toggleLinkModeForSelected(ProgressionScreen s) {
        TreeNode selected = s.getSelectedNode();
        if (!s.isEditableNode(selected)) {
            return;
        }
        ResourceLocation id = s.nodeEntryId(selected);
        s.incompatibleSourceSkillId = null;
        s.linkingChildSkillId = id.equals(s.linkingChildSkillId) ? null : id;
    }

    static void removeSelectedFromCustomTree(ProgressionScreen s) {
        TreeNode selected = s.getSelectedNode();
        if (!s.isEditableNode(selected) || s.editDraft == null) {
            return;
        }
        ResourceLocation id = s.nodeEntryId(selected);
        s.removeNodeForTab(s.editDraft, id);
        if (id.equals(s.linkingChildSkillId)) {
            s.linkingChildSkillId = null;
        }
        if (id.equals(s.incompatibleSourceSkillId)) {
            s.incompatibleSourceSkillId = null;
        }
        s.selectedNodeId = null;
        s.rebuildGraphAndSelection();
    }

    static void toggleDependency(ProgressionScreen s, ResourceLocation childId, ResourceLocation parentId) {
        if (s.editDraft == null || childId == null || parentId == null || childId.equals(parentId)) {
            return;
        }
        ActiveNodeLayout childLayout = s.getLayoutViewForTab(s.editDraft).get(childId);
        if (childLayout == null) {
            return;
        }
        List<ResourceLocation> deps = new ArrayList<>(childLayout.dependencies());
        if (deps.contains(parentId)) {
            deps.remove(parentId);
        } else if (!wouldCreateCycle(s, childId, parentId)) {
            deps.add(parentId);
        }
        s.putNodeForTab(s.editDraft, childId, new ActiveNodeLayout(childLayout.x(), childLayout.y(), deps));
        s.rebuildGraphAndSelection();
    }

    static boolean wouldCreateCycle(ProgressionScreen s, ResourceLocation childId, ResourceLocation candidateParentId) {
        Map<ResourceLocation, ActiveNodeLayout> layout = s.getLayoutViewForTab(s.editDraft);
        Set<ResourceLocation> visited = new HashSet<>();
        ArrayDeque<ResourceLocation> queue = new ArrayDeque<>();
        queue.add(candidateParentId);
        while (!queue.isEmpty()) {
            ResourceLocation cur = queue.poll();
            if (cur.equals(childId)) {
                return true;
            }
            if (!visited.add(cur)) {
                continue;
            }
            ActiveNodeLayout node = layout.get(cur);
            if (node != null) {
                queue.addAll(node.dependencies());
            }
        }
        return false;
    }

    static void renderEditInspector(
        ProgressionScreen s, GuiGraphics g, ResourceLocation id, int x1, int curY, int y2, int mouseX, int mouseY
    ) {
        ActiveNodeLayout layout = s.editDraft != null ? s.getLayoutViewForTab(s.editDraft).get(id) : null;
        if (layout == null) {
            return;
        }
        ActiveRule rule = s.getRuleForTab(s.editDraft, id);
        int maxY = y2 - 46;
        int halfW = (ProgressionScreen.FLOATING_INSP_W - 16) / 2;
        int modeCol = switch (rule.mode()) {
            case ALWAYS_ACTIVE -> 0xFF2E6146;
            case STARTER_LEARNED -> 0xFF345E5A;
            case LEARNABLE -> 0xFF3E4F6E;
            case DISABLED -> 0xFF5E3131;
        };
        String modeTxt = ProgressionLocalization.tr("mode.swampwanderer.short." + rule.mode().name()).getString();
        int modeW = s.activeTab == Tab.ACTIVE ? halfW : ProgressionScreen.FLOATING_INSP_W - 14;
        ProgressionUi.drawMiniButton(g, s.font(), x1 + 7, curY, modeW, 14, modeTxt, true, mouseX, mouseY, modeCol);
        s.customClicks.add(new UiClick(x1 + 7, curY, modeW, 14, () ->
            s.setRuleForTab(s.editDraft, id, rule.withValues(rule.mode().next(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost()))
        ));
        s.hoverHints.add(new HoverHint(x1 + 7, curY, modeW, 14, ProgressionLocalization.tr("tip.swampwanderer.mode")));

        if (s.activeTab == Tab.ACTIVE) {
            String stackTxt = ProgressionLocalization.tr(rule.coexist() ? "button.swampwanderer.coexist_on" : "button.swampwanderer.coexist_off").getString();
            ProgressionUi.drawMiniButton(
                g, s.font(), x1 + 9 + halfW, curY, halfW, 14, stackTxt, true, mouseX, mouseY,
                rule.coexist() ? 0xFF2D5148 : 0xFF383A44
            );
            s.customClicks.add(new UiClick(x1 + 9 + halfW, curY, halfW, 14, () ->
                s.editDraft.setActiveRule(id, rule.withCoexist(!rule.coexist()))
            ));
            s.hoverHints.add(new HoverHint(x1 + 9 + halfW, curY, halfW, 14, ProgressionLocalization.tr("tip.swampwanderer.coexist")));
        }
        curY += 17;

        curY = drawInspectorStepper(s, g, x1 + 7, curY, ProgressionLocalization.tr("dev.swampwanderer.max_level").getString(),
            String.valueOf(rule.maxLevel()), ProgressionLocalization.tr("tip.swampwanderer.max_level"), mouseX, mouseY,
            () -> s.setRuleForTab(s.editDraft, id, rule.withValues(rule.mode(), rule.maxLevel() - 1, rule.reductionPerLevelPercent(), rule.pointCost())),
            () -> s.setRuleForTab(s.editDraft, id, rule.withValues(rule.mode(), rule.maxLevel() + 1, rule.reductionPerLevelPercent(), rule.pointCost()))
        );
        curY = drawInspectorStepper(s, g, x1 + 7, curY, ProgressionLocalization.tr("dev.swampwanderer.cost").getString(),
            String.valueOf(rule.pointCost()), ProgressionLocalization.tr("tip.swampwanderer.cost"), mouseX, mouseY,
            () -> s.setRuleForTab(s.editDraft, id, rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost() - 1)),
            () -> s.setRuleForTab(s.editDraft, id, rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost() + 1))
        );
        curY = drawInspectorStepper(s, g, x1 + 7, curY, ProgressionLocalization.tr("dev.swampwanderer.reduction").getString(),
            rule.reductionPerLevelPercent() + "%", ProgressionLocalization.tr("tip.swampwanderer.reduction"), mouseX, mouseY,
            () -> s.setRuleForTab(s.editDraft, id, rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent() - 1, rule.pointCost())),
            () -> s.setRuleForTab(s.editDraft, id, rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent() + 1, rule.pointCost()))
        );

        curY += 3;
        g.drawString(s.font(), ProgressionLocalization.tr("screen.swampwanderer.dependencies"), x1 + 7, curY, 0xFFF2C264);
        curY += 10;
        List<ResourceLocation> deps = layout.dependencies();
        if (deps.isEmpty() && curY + 11 <= maxY) {
            g.drawString(s.font(), ProgressionLocalization.tr("screen.swampwanderer.no_dependencies"), x1 + 7, curY, 0xFF7B8090);
            curY += 11;
        } else {
            for (ResourceLocation depId : deps) {
                if (curY + 12 > maxY) {
                    break;
                }
                curY = drawRemovableRefRow(s, g, x1, curY, depId, mouseX, mouseY, () -> toggleDependency(s, id, depId));
            }
        }

        if (s.activeTab == Tab.ACTIVE && curY + 24 <= maxY) {
            String incHeader = s.font().plainSubstrByWidth(
                ProgressionLocalization.tr("screen.swampwanderer.incompatible_list").getString(),
                ProgressionScreen.FLOATING_INSP_W - 72
            );
            g.drawString(s.font(), incHeader, x1 + 7, curY + 1, 0xFFE07A7A);
            String pickIncTxt = ProgressionLocalization.tr(
                id.equals(s.incompatibleSourceSkillId)
                    ? "button.swampwanderer.cancel_incompatible"
                    : "button.swampwanderer.add_incompatible"
            ).getString();
            int incBtnX = x1 + ProgressionScreen.FLOATING_INSP_W - 60;
            ProgressionUi.drawMiniButton(
                g, s.font(), incBtnX, curY - 1, 53, 12, pickIncTxt, true, mouseX, mouseY,
                id.equals(s.incompatibleSourceSkillId) ? 0xFF6B3232 : 0xFF333642
            );
            s.customClicks.add(new UiClick(incBtnX, curY - 1, 53, 12, () -> {
                s.linkingChildSkillId = null;
                s.incompatibleSourceSkillId = id.equals(s.incompatibleSourceSkillId) ? null : id;
            }));
            s.hoverHints.add(new HoverHint(incBtnX, curY - 1, 53, 12, ProgressionLocalization.tr("tip.swampwanderer.incompatible")));
            curY += 13;

            List<ResourceLocation> incList = rule.incompatibleWith();
            if (incList.isEmpty()) {
                g.drawString(s.font(), ProgressionLocalization.tr("screen.swampwanderer.no_incompatible"), x1 + 7, curY, 0xFF7B8090);
            } else {
                for (ResourceLocation incId : incList) {
                    if (curY + 12 > maxY) {
                        break;
                    }
                    curY = drawRemovableRefRow(s, g, x1, curY, incId, mouseX, mouseY, () -> s.editDraft.toggleIncompatiblePair(id, incId));
                }
            }
        }
    }

    private static int drawRemovableRefRow(
        ProgressionScreen s, GuiGraphics g, int x1, int curY, ResourceLocation refId, int mouseX, int mouseY, Runnable onRemove
    ) {
        ActiveSkillView refView = s.skillsById.get(refId);
        MagicSpellView magicView = s.magicById.get(refId);
        String name = refView != null ? refView.displayName().getString()
            : (magicView != null ? magicView.displayName().getString() : refId.getPath());
        String clipped = s.font().plainSubstrByWidth(name, ProgressionScreen.FLOATING_INSP_W - 32);
        g.fill(x1 + 6, curY, x1 + ProgressionScreen.FLOATING_INSP_W - 6, curY + 11, 0xFF23252E);
        g.drawString(s.font(), clipped, x1 + 9, curY + 2, 0xFFE3E6EE);
        int rx = x1 + ProgressionScreen.FLOATING_INSP_W - 18;
        ProgressionUi.drawMiniButton(g, s.font(), rx, curY, 11, 11, "x", true, mouseX, mouseY, 0xFF5E3131);
        s.customClicks.add(new UiClick(rx, curY, 11, 11, onRemove));
        return curY + 12;
    }

    private static int drawInspectorStepper(
        ProgressionScreen s, GuiGraphics g, int x, int y, String label, String value, Component tip, int mouseX, int mouseY, Runnable onDec, Runnable onInc
    ) {
        g.drawString(s.font(), label, x, y + 3, 0xFFB0B4C0);
        int bx = x + ProgressionScreen.FLOATING_INSP_W - 68;
        ProgressionUi.drawMiniButton(g, s.font(), bx, y, 13, 12, "-", true, mouseX, mouseY, 0xFF3E3540);
        s.customClicks.add(new UiClick(bx, y, 13, 12, onDec));
        g.drawCenteredString(s.font(), value, bx + 26, y + 2, 0xFFF2F4F8);
        ProgressionUi.drawMiniButton(g, s.font(), bx + 39, y, 13, 12, "+", true, mouseX, mouseY, 0xFF344C3B);
        s.customClicks.add(new UiClick(bx + 39, y, 13, 12, onInc));
        s.hoverHints.add(new HoverHint(x, y, ProgressionScreen.FLOATING_INSP_W - 14, 12, tip));
        return y + 14;
    }

    static void renderContextMenu(ProgressionScreen s, GuiGraphics g, int mouseX, int mouseY) {
        int menuW = 156;
        int rowH = 18;
        int menuH = s.ctxEntries.size() * rowH + 4;
        g.fill(s.ctxX - 1, s.ctxY - 1, s.ctxX + menuW + 1, s.ctxY + menuH + 1, 0xFF0D0E12);
        g.fill(s.ctxX, s.ctxY, s.ctxX + menuW, s.ctxY + menuH, 0xFA1B1C23);
        g.fill(s.ctxX, s.ctxY, s.ctxX + menuW, s.ctxY + 1, 0xFF474A59);
        g.fill(s.ctxX, s.ctxY + menuH - 1, s.ctxX + menuW, s.ctxY + menuH, 0xFF474A59);
        g.fill(s.ctxX, s.ctxY, s.ctxX + 1, s.ctxY + menuH, 0xFF474A59);
        g.fill(s.ctxX + menuW - 1, s.ctxY, s.ctxX + menuW, s.ctxY + menuH, 0xFF474A59);

        int ry = s.ctxY + 2;
        for (CtxEntry entry : s.ctxEntries) {
            boolean hovered = ProgressionUi.contains(s.ctxX + 2, ry, menuW - 4, rowH - 1, mouseX, mouseY);
            g.fill(s.ctxX + 2, ry, s.ctxX + menuW - 2, ry + rowH - 1, hovered ? 0xFF2B2E3A : 0xFF1F2129);
            g.fill(s.ctxX + 2, ry, s.ctxX + 4, ry + rowH - 1, entry.accentColor());
            String txt = s.font().plainSubstrByWidth(entry.label().getString(), menuW - 14);
            g.drawString(s.font(), txt, s.ctxX + 8, ry + 5, hovered ? 0xFFFFFFFF : 0xFFE3E6EE);
            s.customClicks.add(new UiClick(s.ctxX + 2, ry, menuW - 4, rowH - 1, entry.action()));
            ry += rowH;
        }
    }

    static void renderSkillPickerModal(ProgressionScreen s, GuiGraphics g, int mouseX, int mouseY) {
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 550.0f);
        RenderSystem.disableDepthTest();
        try {
            g.fill(0, 0, s.width, s.height, 0x88090A0D);
            int mw = Math.min(320, s.width - 24);
            int mh = Math.min(220, s.height - s.canvasY - 34);
            int mx = (s.width - mw) / 2;
            int my = Math.max(s.canvasY + 24, (s.height - mh) / 2);

            ProgressionUi.drawPanelFrame(g, mx, my, mw, mh);
            g.drawString(s.font(), ProgressionLocalization.tr("screen.swampwanderer.picker.title"), mx + 10, my + 8, 0xFFF2F4F8);

            int closeX = mx + mw - 19;
            ProgressionUi.drawMiniButton(g, s.font(), closeX, my + 5, 14, 14, "x", true, mouseX, mouseY, 0xFF473136);
            s.customClicks.add(new UiClick(closeX, my + 5, 14, 14, () -> closeSkillPicker(s)));

            if (s.pickerSearchBox != null) {
                s.pickerSearchBox.setX(mx + 8);
                s.pickerSearchBox.setY(my + 27);
                s.pickerSearchBox.setWidth(mw - 16);
                s.pickerSearchBox.render(g, mouseX, mouseY, 0.0f);
            }

            int fx = mx + 8;
            int fy = my + 45;
            String[] filterKeys = s.activeFilterKeys();
            String locPrefix = s.activeFilterLocPrefix();
            for (String key : filterKeys) {
                String locKey = (s.activeTab == Tab.MAGIC && "all".equals(key)) ? "filter.swampwanderer.all" : (locPrefix + key);
                Component lbl = ProgressionLocalization.tr(locKey);
                int w = Math.max(24, s.font().width(lbl) + 8);
                if (fx + w > mx + mw - 8) {
                    break;
                }
                boolean active = key.equals(s.pickerFilter);
                ProgressionUi.drawMiniButton(
                    g, s.font(), fx, fy, w, 14, lbl.getString(), true, mouseX, mouseY,
                    active ? 0xFF2D4A3E : 0xFF252730
                );
                s.customClicks.add(new UiClick(fx, fy, w, 14, () -> {
                    s.pickerFilter = key;
                    s.pickerScroll = 0;
                }));
                fx += w + 3;
            }

            int listX = mx + 8;
            int listY = my + 63;
            int listW = mw - 22;
            int listH = mh - 71;
            String q = s.pickerQuery.trim().toLowerCase(Locale.ROOT);
            record PickerItem(ResourceLocation id, Component name, int color, ResourceLocation tex, boolean isMagic) {}
            List<PickerItem> list = new ArrayList<>();
            if (s.activeTab == Tab.MAGIC) {
                for (MagicSpellView spell : s.cachedMagicSpells) {
                    if (!"all".equals(s.pickerFilter) && !s.pickerFilter.equals(spell.roleKey())) {
                        continue;
                    }
                    if (!q.isEmpty()) {
                        String name = spell.displayName().getString().toLowerCase(Locale.ROOT);
                        String idStr = spell.id().toString().toLowerCase(Locale.ROOT);
                        if (!name.contains(q) && !idStr.contains(q)) {
                            continue;
                        }
                    }
                    list.add(new PickerItem(spell.id(), spell.displayName(), spell.accentColor(), spell.texture(), true));
                }
            } else {
                for (ActiveSkillView view : s.cachedSkills) {
                    if (!"all".equals(s.pickerFilter) && !s.pickerFilter.equals(view.categoryKey())) {
                        continue;
                    }
                    if (!q.isEmpty()) {
                        String name = view.displayName().getString().toLowerCase(Locale.ROOT);
                        String idStr = view.id().toString().toLowerCase(Locale.ROOT);
                        if (!name.contains(q) && !idStr.contains(q)) {
                            continue;
                        }
                    }
                    list.add(new PickerItem(view.id(), view.displayName(), view.accentColor(), view.texture(), false));
                }
            }

            int rowH = 22;
            int totalH = Math.max(0, list.size() * (rowH + 2) - 2);
            int maxScroll = Math.max(0, totalH - listH);
            s.pickerScroll = Math.max(0, Math.min(maxScroll, s.pickerScroll));

            Map<ResourceLocation, ActiveNodeLayout> placed = s.editDraft != null
                ? s.getLayoutViewForTab(s.editDraft)
                : Map.of();

            g.enableScissor(listX, listY, listX + listW, listY + listH);
            for (int i = 0; i < list.size(); i++) {
                PickerItem item = list.get(i);
                int ry = listY + i * (rowH + 2) - s.pickerScroll;
                if (ry + rowH < listY || ry > listY + listH) {
                    continue;
                }
                boolean hovered = ProgressionUi.contains(listX, Math.max(listY, ry), listW, Math.min(ry + rowH, listY + listH) - Math.max(listY, ry), mouseX, mouseY);
                boolean alreadyPlaced = placed.containsKey(item.id());

                g.fill(listX, ry, listX + listW, ry + rowH, hovered ? 0xFF2B2E3A : 0xFF21232B);
                g.fill(listX, ry, listX + 3, ry + rowH, item.color());
                if (item.tex() != null) {
                    int texRes = item.isMagic() ? 16 : 128;
                    g.blit(item.tex(), listX + 6, ry + 3, 16, 16, 0.0f, 0.0f, texRes, texRes, texRes, texRes);
                }
                String name = s.font().plainSubstrByWidth(item.name().getString(), listW - 86);
                g.drawString(s.font(), name, listX + 26, ry + 7, 0xFFF2F4F8);
                if (alreadyPlaced) {
                    g.drawString(s.font(), "✓", listX + listW - 14, ry + 7, 0xFF5CE072);
                }

                if (ry + rowH > listY && ry < listY + listH) {
                    int cy1 = Math.max(listY, ry);
                    int cy2 = Math.min(listY + listH, ry + rowH);
                    s.customClicks.add(new UiClick(listX, cy1, listW, cy2 - cy1, () -> {
                        if (s.editDraft != null) {
                            ActiveNodeLayout existing = s.getLayoutViewForTab(s.editDraft).get(item.id());
                            List<ResourceLocation> deps = existing != null
                                ? new ArrayList<>(existing.dependencies())
                                : new ArrayList<>();
                            if (s.pickerPendingParentId != null
                                && !s.pickerPendingParentId.equals(item.id())
                                && !deps.contains(s.pickerPendingParentId)
                                && !wouldCreateCycle(s, item.id(), s.pickerPendingParentId)) {
                                deps.add(s.pickerPendingParentId);
                            }
                            s.putNodeForTab(s.editDraft, item.id(), new ActiveNodeLayout(s.pickerTargetX, s.pickerTargetY, deps));
                            s.selectedNodeId = s.entryNodeIdForTab(item.id());
                            closeSkillPicker(s);
                            s.rebuildGraphAndSelection();
                        }
                    }));
                }
            }
            g.disableScissor();

            int barX = listX + listW + 3;
            g.fill(barX, listY, barX + 4, listY + listH, 0xFF131419);
            if (maxScroll > 0) {
                int thumbH = Math.max(16, Math.round((listH / (float) totalH) * listH));
                int thumbY = listY + Math.round((s.pickerScroll / (float) maxScroll) * (listH - thumbH));
                g.fill(barX, thumbY, barX + 4, thumbY + thumbH, 0xFF565968);
            }
        } finally {
            RenderSystem.enableDepthTest();
            g.pose().popPose();
        }
    }
}
