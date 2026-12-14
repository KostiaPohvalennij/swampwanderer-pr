package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.swampwanderer.client.ProgressionScreen.HoverHint;
import com.swampwanderer.client.ProgressionScreen.Tab;
import com.swampwanderer.client.ProgressionScreen.UiClick;
import com.swampwanderer.client.ProgressionTreeLayout.NodeKind;
import com.swampwanderer.client.ProgressionTreeLayout.TreeNode;
import com.swampwanderer.compat.EpicFightSkillBridge.ActiveSkillView;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveNodeLayout;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionNetwork.SaveDevConfigPayload;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * FTB Quests-style Edit Mode for Active Skill and Magic Spell trees:
 * toolbar actions, node dragging, parent/incompatibility linking, context menu,
 * skill picker search modal, and edit inspector controls.
 */
final class ProgressionTreeEditor {
    private record CtxEntry(Component label, int accentColor, Runnable action) {}
    private record PickerItem(ResourceLocation id, Component name, int color, ResourceLocation tex, boolean isMagic) {}

    private final ProgressionScreen screen;
    boolean editMode = false;
    ProgressionConfig editDraft;
    ResourceLocation draggingSkillId;
    ResourceLocation linkingChildSkillId;
    ResourceLocation incompatibleSourceSkillId;
    boolean pickerOpen = false;
    private String pickerFilter = "all";
    private String pickerQuery = "";
    private int pickerScroll = 0;
    private float pickerTargetX = 0.0f;
    private float pickerTargetY = 0.0f;
    private ResourceLocation pickerPendingParentId;
    private EditBox pickerSearchBox;

    boolean ctxOpen = false;
    private int ctxX = 0;
    private int ctxY = 0;
    private final List<CtxEntry> ctxEntries = new ArrayList<>();

    ProgressionTreeEditor(ProgressionScreen screen) {
        this.screen = screen;
    }

    void resetState() {
        this.editMode = false;
        this.editDraft = null;
        this.linkingChildSkillId = null;
        this.incompatibleSourceSkillId = null;
        this.draggingSkillId = null;
        this.ctxOpen = false;
        closeSkillPicker();
    }

    void clearTransientLinks() {
        this.linkingChildSkillId = null;
        this.incompatibleSourceSkillId = null;
    }

    void toggleEditMode() {
        if (!this.screen.isTreeTab()) {
            return;
        }
        if (!this.editMode) {
            this.editDraft = ProgressionClientState.getConfig().copy();
            boolean customEnabled = this.screen.activeTab == Tab.MAGIC
                ? this.editDraft.isCustomMagicTreeEnabled()
                : this.editDraft.isCustomActiveTreeEnabled();
            if (!customEnabled) {
                setLayoutForTab(this.editDraft, exportDefaultLayoutForTab(this.editDraft));
            }
            this.editMode = true;
        } else {
            resetState();
        }
        this.screen.updateLayoutBounds();
        this.screen.rebuildGraphAndSelection();
        this.screen.populateWidgets();
    }

    void addToolbarWidgets() {
        if (!this.editMode || !this.screen.isTreeTab()) {
            return;
        }
        int tx = ProgressionScreen.RAIL_W + 6;
        int ty = ProgressionScreen.TOP_BAR_H + 3;
        int btnH = 15;
        this.screen.addChildWidget(Button.builder(
            ProgressionLocalization.tr("button.swampwanderer.add_skill"),
            btn -> openSkillPicker(-this.screen.panX, -this.screen.panY, null)
        ).bounds(tx, ty, 44, btnH)
            .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.add_skill")))
            .build());
        tx += 46;
        if (this.screen.activeTab == Tab.ACTIVE) {
            this.screen.addChildWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.starter_preset"),
                btn -> {
                    this.editDraft.applyStarterPreset();
                    this.screen.rebuildGraphAndSelection();
                }
            ).bounds(tx, ty, 66, btnH)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.starter_preset")))
                .build());
            tx += 68;
        }
        this.screen.addChildWidget(Button.builder(
            ProgressionLocalization.tr("button.swampwanderer.auto_layout"),
            btn -> {
                setLayoutForTab(this.editDraft, exportDefaultLayoutForTab(this.editDraft));
                clearTransientLinks();
                this.screen.rebuildGraphAndSelection();
            }
        ).bounds(tx, ty, 38, btnH)
            .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.auto_layout")))
            .build());
        tx += 40;
        this.screen.addChildWidget(Button.builder(
            ProgressionLocalization.tr("button.swampwanderer.clear_tree"),
            btn -> {
                setLayoutForTab(this.editDraft, Map.of());
                clearTransientLinks();
                this.screen.selectedNodeId = null;
                this.screen.rebuildGraphAndSelection();
            }
        ).bounds(tx, ty, 46, btnH)
            .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.clear_tree")))
            .build());

        this.screen.addChildWidget(Button.builder(
            ProgressionLocalization.tr("button.swampwanderer.save_tree"),
            btn -> {
                PacketDistributor.sendToServer(new SaveDevConfigPayload(this.editDraft.toTag()));
                resetState();
                this.screen.updateLayoutBounds();
                this.screen.rebuildGraphAndSelection();
                this.screen.populateWidgets();
            }
        ).bounds(this.screen.width - ProgressionScreen.RAIL_W - 62, ty, 58, btnH)
            .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.save_tree")))
            .build());
    }

    void initPickerSearchBox() {
        int mw = Math.min(320, this.screen.width - 24);
        int mh = Math.min(236, this.screen.height - 32);
        int mx = (this.screen.width - mw) / 2;
        int my = (this.screen.height - mh) / 2;
        this.pickerSearchBox = new EditBox(
            this.screen.uiFont(), mx + 8, my + 27, mw - 16, 15,
            ProgressionLocalization.tr("screen.swampwanderer.picker.search")
        );
        this.pickerSearchBox.setHint(ProgressionLocalization.tr("screen.swampwanderer.picker.search"));
        this.pickerSearchBox.setValue(this.pickerQuery);
        this.pickerSearchBox.setResponder(val -> {
            this.pickerQuery = val == null ? "" : val;
            this.pickerScroll = 0;
        });
        this.pickerSearchBox.setVisible(this.pickerOpen);
        this.screen.addChildWidget(this.pickerSearchBox);
    }

    boolean isEditableNode(TreeNode node) {
        return node != null && (
            (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null)
            || (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null)
        );
    }

    ResourceLocation nodeEntryId(TreeNode node) {
        if (node == null) {
            return null;
        }
        if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            return node.activeSkill().id();
        }
        if (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null) {
            return node.magicSpell().id();
        }
        return null;
    }

    String entryNodeIdForTab(ResourceLocation id) {
        return this.screen.activeTab == Tab.MAGIC
            ? ProgressionTreeLayout.magicSpellNodeId(id)
            : ProgressionTreeLayout.activeSkillNodeId(id);
    }

    private String[] activeFilterKeys() {
        return this.screen.activeTab == Tab.MAGIC ? ProgressionScreen.MAGIC_FILTER_KEYS : ProgressionScreen.FILTER_KEYS;
    }

    private String activeFilterLocPrefix() {
        return this.screen.activeTab == Tab.MAGIC ? "magic_role.swampwanderer." : "filter.swampwanderer.";
    }

    private ActiveRule getRuleForTab(ProgressionConfig cfg, ResourceLocation id) {
        return this.screen.activeTab == Tab.MAGIC ? cfg.getMagicRule(id) : cfg.getActiveRule(id);
    }

    private void setRuleForTab(ProgressionConfig cfg, ResourceLocation id, ActiveRule rule) {
        if (this.screen.activeTab == Tab.MAGIC) {
            cfg.setMagicRule(id, rule);
        } else {
            cfg.setActiveRule(id, rule);
        }
    }

    private Map<ResourceLocation, ActiveNodeLayout> getLayoutViewForTab(ProgressionConfig cfg) {
        return this.screen.activeTab == Tab.MAGIC ? cfg.getMagicTreeLayoutView() : cfg.getActiveTreeLayoutView();
    }

    private void setLayoutForTab(ProgressionConfig cfg, Map<ResourceLocation, ActiveNodeLayout> layout) {
        if (this.screen.activeTab == Tab.MAGIC) {
            cfg.setMagicTreeLayout(layout);
            cfg.setCustomMagicTreeEnabled(true);
        } else {
            cfg.setActiveTreeLayout(layout);
            cfg.setCustomActiveTreeEnabled(true);
        }
    }

    private void putNodeForTab(ProgressionConfig cfg, ResourceLocation id, ActiveNodeLayout node) {
        if (this.screen.activeTab == Tab.MAGIC) {
            cfg.putMagicNode(id, node);
        } else {
            cfg.putActiveNode(id, node);
        }
    }

    private void removeNodeForTab(ProgressionConfig cfg, ResourceLocation id) {
        if (this.screen.activeTab == Tab.MAGIC) {
            cfg.removeMagicNode(id);
        } else {
            cfg.removeActiveNode(id);
        }
    }

    private Map<ResourceLocation, ActiveNodeLayout> exportDefaultLayoutForTab(ProgressionConfig cfg) {
        return this.screen.activeTab == Tab.MAGIC
            ? ProgressionTreeLayout.exportDefaultMagicLayout(this.screen.cachedMagicSpells, cfg)
            : ProgressionTreeLayout.exportDefaultActiveLayout(this.screen.cachedSkills, cfg);
    }

    private void openSkillPicker(float worldX, float worldY, ResourceLocation pendingParentId) {
        this.pickerTargetX = ProgressionTreeLayout.snapToGrid(worldX);
        this.pickerTargetY = ProgressionTreeLayout.snapToGrid(worldY);
        this.pickerPendingParentId = pendingParentId;
        this.pickerScroll = 0;
        this.pickerQuery = "";
        this.pickerOpen = true;
        this.ctxOpen = false;
        if (this.pickerSearchBox != null) {
            this.pickerSearchBox.setValue("");
            this.pickerSearchBox.setVisible(true);
            this.screen.focusWidget(this.pickerSearchBox);
            this.pickerSearchBox.setFocused(true);
        }
    }

    void closeSkillPicker() {
        this.pickerOpen = false;
        this.pickerPendingParentId = null;
        if (this.pickerSearchBox != null) {
            this.pickerSearchBox.setVisible(false);
            this.pickerSearchBox.setFocused(false);
        }
    }

    private void openContextMenu(int screenX, int screenY, TreeNode hitNode) {
        this.ctxEntries.clear();
        if (isEditableNode(hitNode) && this.editDraft != null) {
            ResourceLocation id = nodeEntryId(hitNode);
            this.screen.selectedNodeId = hitNode.nodeId();
            ActiveRule rule = getRuleForTab(this.editDraft, id);
            this.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("screen.swampwanderer.ctx.link_parent"), 0xFFF2C264,
                () -> {
                    this.linkingChildSkillId = id;
                    this.incompatibleSourceSkillId = null;
                    this.ctxOpen = false;
                }
            ));
            this.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("screen.swampwanderer.ctx.add_child"), 0xFF5CE072,
                () -> openSkillPicker(hitNode.x() + 48.0f, hitNode.y(), id)
            ));
            this.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr(
                    "screen.swampwanderer.ctx.toggle_mode",
                    ProgressionLocalization.tr("mode.swampwanderer.short." + rule.mode().name())
                ),
                0xFF6B9EFF,
                () -> {
                    setRuleForTab(
                        this.editDraft,
                        id, rule.withValues(rule.mode().next(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost())
                    );
                    this.ctxOpen = false;
                }
            ));
            if (this.screen.activeTab == Tab.ACTIVE) {
                this.ctxEntries.add(new CtxEntry(
                    ProgressionLocalization.tr(
                        "screen.swampwanderer.ctx.toggle_coexist",
                        ProgressionLocalization.tr(rule.coexist() ? "button.swampwanderer.coexist_on" : "button.swampwanderer.coexist_off")
                    ),
                    0xFF53C9A3,
                    () -> {
                        this.editDraft.setActiveRule(id, rule.withCoexist(!rule.coexist()));
                        this.ctxOpen = false;
                    }
                ));
            }
            this.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("button.swampwanderer.remove_node"), 0xFFE06C6C,
                () -> {
                    removeNodeForTab(this.editDraft, id);
                    if (id.equals(this.linkingChildSkillId)) {
                        this.linkingChildSkillId = null;
                    }
                    if (id.equals(this.incompatibleSourceSkillId)) {
                        this.incompatibleSourceSkillId = null;
                    }
                    this.screen.selectedNodeId = null;
                    this.ctxOpen = false;
                    this.screen.rebuildGraphAndSelection();
                }
            ));
        } else if (this.editDraft != null) {
            float wx = this.screen.screenToWorldX(screenX);
            float wy = this.screen.screenToWorldY(screenY);
            this.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("screen.swampwanderer.ctx.add_here"), 0xFF5CE072,
                () -> openSkillPicker(wx, wy, null)
            ));
            if (this.screen.activeTab == Tab.ACTIVE) {
                this.ctxEntries.add(new CtxEntry(
                    ProgressionLocalization.tr("button.swampwanderer.starter_preset"), 0xFF53C9A3,
                    () -> {
                        this.editDraft.applyStarterPreset();
                        this.ctxOpen = false;
                    }
                ));
            }
            this.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("button.swampwanderer.auto_layout"), 0xFF9EA4B3,
                () -> {
                    setLayoutForTab(this.editDraft, exportDefaultLayoutForTab(this.editDraft));
                    this.ctxOpen = false;
                    this.screen.rebuildGraphAndSelection();
                }
            ));
            this.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("button.swampwanderer.clear_tree"), 0xFFE06C6C,
                () -> {
                    setLayoutForTab(this.editDraft, Map.of());
                    this.screen.selectedNodeId = null;
                    this.ctxOpen = false;
                    this.screen.rebuildGraphAndSelection();
                }
            ));
        }
        int menuW = 156;
        int menuH = this.ctxEntries.size() * 18 + 4;
        this.ctxX = Math.max(4, Math.min(this.screen.width - menuW - 4, screenX));
        this.ctxY = Math.max(ProgressionScreen.TOP_BAR_H + 2, Math.min(this.screen.height - menuH - 4, screenY));
        this.ctxOpen = !this.ctxEntries.isEmpty();
    }

    void toggleLinkModeForSelected() {
        TreeNode selected = this.screen.getSelectedNode();
        if (!isEditableNode(selected)) {
            return;
        }
        ResourceLocation id = nodeEntryId(selected);
        this.incompatibleSourceSkillId = null;
        this.linkingChildSkillId = id.equals(this.linkingChildSkillId) ? null : id;
    }

    void removeSelectedFromCustomTree() {
        TreeNode selected = this.screen.getSelectedNode();
        if (!isEditableNode(selected) || this.editDraft == null) {
            return;
        }
        ResourceLocation id = nodeEntryId(selected);
        removeNodeForTab(this.editDraft, id);
        if (id.equals(this.linkingChildSkillId)) {
            this.linkingChildSkillId = null;
        }
        if (id.equals(this.incompatibleSourceSkillId)) {
            this.incompatibleSourceSkillId = null;
        }
        this.screen.selectedNodeId = null;
        this.screen.rebuildGraphAndSelection();
    }

    private void toggleDependency(ResourceLocation childId, ResourceLocation parentId) {
        if (this.editDraft == null || childId == null || parentId == null || childId.equals(parentId)) {
            return;
        }
        ActiveNodeLayout childLayout = getLayoutViewForTab(this.editDraft).get(childId);
        if (childLayout == null) {
            return;
        }
        List<ResourceLocation> deps = new ArrayList<>(childLayout.dependencies());
        if (deps.contains(parentId)) {
            deps.remove(parentId);
        } else if (!wouldCreateCycle(childId, parentId)) {
            deps.add(parentId);
        }
        putNodeForTab(this.editDraft, childId, new ActiveNodeLayout(childLayout.x(), childLayout.y(), deps));
        this.screen.rebuildGraphAndSelection();
    }

    boolean wouldCreateCycle(ResourceLocation childId, ResourceLocation candidateParentId) {
        Map<ResourceLocation, ActiveNodeLayout> layout = getLayoutViewForTab(this.editDraft);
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

    void renderEditInspector(
        GuiGraphics g, ResourceLocation id, int x1, int curY, int y2, int mouseX, int mouseY
    ) {
        Font font = this.screen.uiFont();
        ActiveNodeLayout layout = this.editDraft != null ? getLayoutViewForTab(this.editDraft).get(id) : null;
        if (layout == null) {
            return;
        }
        ActiveRule rule = getRuleForTab(this.editDraft, id);
        int maxY = y2 - 46;

        // Mode & Coexist toggles side-by-side
        int halfW = (ProgressionScreen.FLOATING_INSP_W - 16) / 2;
        int modeCol = switch (rule.mode()) {
            case ALWAYS_ACTIVE -> 0xFF2E6146;
            case STARTER_LEARNED -> 0xFF345E5A;
            case LEARNABLE -> 0xFF3E4F6E;
            case DISABLED -> 0xFF5E3131;
        };
        String modeTxt = ProgressionLocalization.tr("mode.swampwanderer.short." + rule.mode().name()).getString();
        int modeW = this.screen.activeTab == Tab.ACTIVE ? halfW : ProgressionScreen.FLOATING_INSP_W - 14;
        ProgressionUi.drawMiniButton(g, font, x1 + 7, curY, modeW, 14, modeTxt, true, mouseX, mouseY, modeCol);
        this.screen.customClicks.add(new UiClick(x1 + 7, curY, modeW, 14, () ->
            setRuleForTab(this.editDraft, id, rule.withValues(rule.mode().next(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost()))
        ));
        this.screen.hoverHints.add(new HoverHint(x1 + 7, curY, modeW, 14, ProgressionLocalization.tr("tip.swampwanderer.mode")));

        if (this.screen.activeTab == Tab.ACTIVE) {
            String stackTxt = ProgressionLocalization.tr(rule.coexist() ? "button.swampwanderer.coexist_on" : "button.swampwanderer.coexist_off").getString();
            ProgressionUi.drawMiniButton(
                g, font, x1 + 9 + halfW, curY, halfW, 14, stackTxt, true, mouseX, mouseY,
                rule.coexist() ? 0xFF2D5148 : 0xFF383A44
            );
            this.screen.customClicks.add(new UiClick(x1 + 9 + halfW, curY, halfW, 14, () ->
                this.editDraft.setActiveRule(id, rule.withCoexist(!rule.coexist()))
            ));
            this.screen.hoverHints.add(new HoverHint(x1 + 9 + halfW, curY, halfW, 14, ProgressionLocalization.tr("tip.swampwanderer.coexist")));
        }
        curY += 17;

        curY = drawInspectorStepper(g, x1 + 7, curY, ProgressionLocalization.tr("dev.swampwanderer.max_level").getString(),
            String.valueOf(rule.maxLevel()), ProgressionLocalization.tr("tip.swampwanderer.max_level"), mouseX, mouseY,
            () -> setRuleForTab(this.editDraft, id, rule.withValues(rule.mode(), rule.maxLevel() - 1, rule.reductionPerLevelPercent(), rule.pointCost())),
            () -> setRuleForTab(this.editDraft, id, rule.withValues(rule.mode(), rule.maxLevel() + 1, rule.reductionPerLevelPercent(), rule.pointCost()))
        );
        curY = drawInspectorStepper(g, x1 + 7, curY, ProgressionLocalization.tr("dev.swampwanderer.cost").getString(),
            String.valueOf(rule.pointCost()), ProgressionLocalization.tr("tip.swampwanderer.cost"), mouseX, mouseY,
            () -> setRuleForTab(this.editDraft, id, rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost() - 1)),
            () -> setRuleForTab(this.editDraft, id, rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost() + 1))
        );
        curY = drawInspectorStepper(g, x1 + 7, curY, ProgressionLocalization.tr("dev.swampwanderer.reduction").getString(),
            rule.reductionPerLevelPercent() + "%", ProgressionLocalization.tr("tip.swampwanderer.reduction"), mouseX, mouseY,
            () -> setRuleForTab(this.editDraft, id, rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent() - 1, rule.pointCost())),
            () -> setRuleForTab(this.editDraft, id, rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent() + 1, rule.pointCost()))
        );

        curY += 3;
        g.drawString(font, ProgressionLocalization.tr("screen.swampwanderer.dependencies"), x1 + 7, curY, 0xFFF2C264);
        curY += 10;
        List<ResourceLocation> deps = layout.dependencies();
        if (deps.isEmpty() && curY + 11 <= maxY) {
            g.drawString(font, ProgressionLocalization.tr("screen.swampwanderer.no_dependencies"), x1 + 7, curY, 0xFF7B8090);
            curY += 11;
        } else {
            for (ResourceLocation depId : deps) {
                if (curY + 12 > maxY) {
                    break;
                }
                curY = drawRemovableRefRow(g, x1, curY, depId, mouseX, mouseY, () -> toggleDependency(id, depId));
            }
        }

        // Incompatible overrides (only on Active tab)
        if (this.screen.activeTab == Tab.ACTIVE && curY + 24 <= maxY) {
            String incHeader = font.plainSubstrByWidth(
                ProgressionLocalization.tr("screen.swampwanderer.incompatible_list").getString(),
                ProgressionScreen.FLOATING_INSP_W - 72
            );
            g.drawString(font, incHeader, x1 + 7, curY + 1, 0xFFE07A7A);
            String pickIncTxt = ProgressionLocalization.tr(
                id.equals(this.incompatibleSourceSkillId)
                    ? "button.swampwanderer.cancel_incompatible"
                    : "button.swampwanderer.add_incompatible"
            ).getString();
            int incBtnX = x1 + ProgressionScreen.FLOATING_INSP_W - 60;
            ProgressionUi.drawMiniButton(
                g, font, incBtnX, curY - 1, 53, 12, pickIncTxt, true, mouseX, mouseY,
                id.equals(this.incompatibleSourceSkillId) ? 0xFF6B3232 : 0xFF333642
            );
            this.screen.customClicks.add(new UiClick(incBtnX, curY - 1, 53, 12, () -> {
                this.linkingChildSkillId = null;
                this.incompatibleSourceSkillId = id.equals(this.incompatibleSourceSkillId) ? null : id;
            }));
            this.screen.hoverHints.add(new HoverHint(incBtnX, curY - 1, 53, 12, ProgressionLocalization.tr("tip.swampwanderer.incompatible")));
            curY += 13;

            List<ResourceLocation> incList = rule.incompatibleWith();
            if (incList.isEmpty()) {
                g.drawString(font, ProgressionLocalization.tr("screen.swampwanderer.no_incompatible"), x1 + 7, curY, 0xFF7B8090);
            } else {
                for (ResourceLocation incId : incList) {
                    if (curY + 12 > maxY) {
                        break;
                    }
                    curY = drawRemovableRefRow(g, x1, curY, incId, mouseX, mouseY, () -> this.editDraft.toggleIncompatiblePair(id, incId));
                }
            }
        }
    }

    private int drawRemovableRefRow(
        GuiGraphics g, int x1, int curY, ResourceLocation refId, int mouseX, int mouseY, Runnable onRemove
    ) {
        Font font = this.screen.uiFont();
        ActiveSkillView refView = this.screen.skillsById.get(refId);
        MagicSpellView magicView = this.screen.magicById.get(refId);
        String name = refView != null ? refView.displayName().getString()
            : (magicView != null ? magicView.displayName().getString() : refId.getPath());
        String clipped = font.plainSubstrByWidth(name, ProgressionScreen.FLOATING_INSP_W - 32);
        g.fill(x1 + 6, curY, x1 + ProgressionScreen.FLOATING_INSP_W - 6, curY + 11, 0xFF23252E);
        g.drawString(font, clipped, x1 + 9, curY + 2, 0xFFE3E6EE);
        int rx = x1 + ProgressionScreen.FLOATING_INSP_W - 18;
        ProgressionUi.drawMiniButton(g, font, rx, curY, 11, 11, "x", true, mouseX, mouseY, 0xFF5E3131);
        this.screen.customClicks.add(new UiClick(rx, curY, 11, 11, onRemove));
        return curY + 12;
    }

    private int drawInspectorStepper(
        GuiGraphics g, int x, int y, String label, String value, Component tip, int mouseX, int mouseY, Runnable onDec, Runnable onInc
    ) {
        Font font = this.screen.uiFont();
        g.drawString(font, label, x, y + 3, 0xFFB0B4C0);
        int bx = x + ProgressionScreen.FLOATING_INSP_W - 68;
        ProgressionUi.drawMiniButton(g, font, bx, y, 13, 12, "-", true, mouseX, mouseY, 0xFF3E3540);
        this.screen.customClicks.add(new UiClick(bx, y, 13, 12, onDec));
        g.drawCenteredString(font, value, bx + 26, y + 2, 0xFFF2F4F8);
        ProgressionUi.drawMiniButton(g, font, bx + 39, y, 13, 12, "+", true, mouseX, mouseY, 0xFF344C3B);
        this.screen.customClicks.add(new UiClick(bx + 39, y, 13, 12, onInc));
        this.screen.hoverHints.add(new HoverHint(x, y, ProgressionScreen.FLOATING_INSP_W - 14, 12, tip));
        return y + 14;
    }

    void renderContextMenu(GuiGraphics g, int mouseX, int mouseY) {
        Font font = this.screen.uiFont();
        int menuW = 156;
        int rowH = 18;
        int menuH = this.ctxEntries.size() * rowH + 4;
        g.fill(this.ctxX - 1, this.ctxY - 1, this.ctxX + menuW + 1, this.ctxY + menuH + 1, 0xFF0D0E12);
        g.fill(this.ctxX, this.ctxY, this.ctxX + menuW, this.ctxY + menuH, 0xFA1B1C23);
        g.fill(this.ctxX, this.ctxY, this.ctxX + menuW, this.ctxY + 1, 0xFF474A59);
        g.fill(this.ctxX, this.ctxY + menuH - 1, this.ctxX + menuW, this.ctxY + menuH, 0xFF474A59);
        g.fill(this.ctxX, this.ctxY, this.ctxX + 1, this.ctxY + menuH, 0xFF474A59);
        g.fill(this.ctxX + menuW - 1, this.ctxY, this.ctxX + menuW, this.ctxY + menuH, 0xFF474A59);

        int ry = this.ctxY + 2;
        for (CtxEntry entry : this.ctxEntries) {
            boolean hovered = ProgressionUi.contains(this.ctxX + 2, ry, menuW - 4, rowH - 1, mouseX, mouseY);
            g.fill(this.ctxX + 2, ry, this.ctxX + menuW - 2, ry + rowH - 1, hovered ? 0xFF2B2E3A : 0xFF1F2129);
            g.fill(this.ctxX + 2, ry, this.ctxX + 4, ry + rowH - 1, entry.accentColor());
            String txt = font.plainSubstrByWidth(entry.label().getString(), menuW - 14);
            g.drawString(font, txt, this.ctxX + 8, ry + 5, hovered ? 0xFFFFFFFF : 0xFFE3E6EE);
            this.screen.customClicks.add(new UiClick(this.ctxX + 2, ry, menuW - 4, rowH - 1, entry.action()));
            ry += rowH;
        }
    }

    void renderSkillPickerModal(GuiGraphics g, int mouseX, int mouseY) {
        Font font = this.screen.uiFont();
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 550.0f);
        RenderSystem.disableDepthTest();
        try {
            g.fill(0, 0, this.screen.width, this.screen.height, 0x88090A0D);
            int mw = Math.min(320, this.screen.width - 24);
            int mh = Math.min(220, this.screen.height - this.screen.canvasY - 34);
            int mx = (this.screen.width - mw) / 2;
            int my = Math.max(this.screen.canvasY + 24, (this.screen.height - mh) / 2);

            ProgressionUi.drawPanelFrame(g, mx, my, mw, mh);
            g.drawString(font, ProgressionLocalization.tr("screen.swampwanderer.picker.title"), mx + 10, my + 8, 0xFFF2F4F8);

            int closeX = mx + mw - 19;
            ProgressionUi.drawMiniButton(g, font, closeX, my + 5, 14, 14, "x", true, mouseX, mouseY, 0xFF473136);
            this.screen.customClicks.add(new UiClick(closeX, my + 5, 14, 14, this::closeSkillPicker));

            if (this.pickerSearchBox != null) {
                this.pickerSearchBox.setX(mx + 8);
                this.pickerSearchBox.setY(my + 27);
                this.pickerSearchBox.setWidth(mw - 16);
                this.pickerSearchBox.render(g, mouseX, mouseY, 0.0f);
            }

            int fx = mx + 8;
            int fy = my + 45;
            String[] filterKeys = activeFilterKeys();
            String locPrefix = activeFilterLocPrefix();
            for (String key : filterKeys) {
                String locKey = (this.screen.activeTab == Tab.MAGIC && "all".equals(key)) ? "filter.swampwanderer.all" : (locPrefix + key);
                Component lbl = ProgressionLocalization.tr(locKey);
                int w = Math.max(24, font.width(lbl) + 8);
                if (fx + w > mx + mw - 8) {
                    break;
                }
                boolean active = key.equals(this.pickerFilter);
                ProgressionUi.drawMiniButton(
                    g, font, fx, fy, w, 14, lbl.getString(), true, mouseX, mouseY,
                    active ? 0xFF2D4A3E : 0xFF252730
                );
                this.screen.customClicks.add(new UiClick(fx, fy, w, 14, () -> {
                    this.pickerFilter = key;
                    this.pickerScroll = 0;
                }));
                fx += w + 3;
            }

            int listX = mx + 8;
            int listY = my + 63;
            int listW = mw - 22;
            int listH = mh - 71;
            String q = this.pickerQuery.trim().toLowerCase(Locale.ROOT);
            List<PickerItem> list = new ArrayList<>();
            if (this.screen.activeTab == Tab.MAGIC) {
                for (MagicSpellView spell : this.screen.cachedMagicSpells) {
                    if (!"all".equals(this.pickerFilter) && !this.pickerFilter.equals(spell.roleKey())) {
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
                for (ActiveSkillView view : this.screen.cachedSkills) {
                    if (!"all".equals(this.pickerFilter) && !this.pickerFilter.equals(view.categoryKey())) {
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
            this.pickerScroll = Math.max(0, Math.min(maxScroll, this.pickerScroll));

            Map<ResourceLocation, ActiveNodeLayout> placed = this.editDraft != null
                ? getLayoutViewForTab(this.editDraft)
                : Map.of();

            g.enableScissor(listX, listY, listX + listW, listY + listH);
            for (int i = 0; i < list.size(); i++) {
                PickerItem item = list.get(i);
                int ry = listY + i * (rowH + 2) - this.pickerScroll;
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
                String name = font.plainSubstrByWidth(item.name().getString(), listW - 86);
                g.drawString(font, name, listX + 26, ry + 7, 0xFFF2F4F8);
                if (alreadyPlaced) {
                    g.drawString(font, "✓", listX + listW - 14, ry + 7, 0xFF5CE072);
                }

                if (ry + rowH > listY && ry < listY + listH) {
                    int cy1 = Math.max(listY, ry);
                    int cy2 = Math.min(listY + listH, ry + rowH);
                    this.screen.customClicks.add(new UiClick(listX, cy1, listW, cy2 - cy1, () -> {
                        if (this.editDraft != null) {
                            ActiveNodeLayout existing = getLayoutViewForTab(this.editDraft).get(item.id());
                            List<ResourceLocation> deps = existing != null
                                ? new ArrayList<>(existing.dependencies())
                                : new ArrayList<>();
                            if (this.pickerPendingParentId != null
                                && !this.pickerPendingParentId.equals(item.id())
                                && !deps.contains(this.pickerPendingParentId)
                                && !wouldCreateCycle(item.id(), this.pickerPendingParentId)) {
                                deps.add(this.pickerPendingParentId);
                            }
                            putNodeForTab(this.editDraft, item.id(), new ActiveNodeLayout(this.pickerTargetX, this.pickerTargetY, deps));
                            this.screen.selectedNodeId = entryNodeIdForTab(item.id());
                            closeSkillPicker();
                            this.screen.rebuildGraphAndSelection();
                        }
                    }));
                }
            }
            g.disableScissor();

            int barX = listX + listW + 3;
            g.fill(barX, listY, barX + 4, listY + listH, 0xFF131419);
            if (maxScroll > 0) {
                int thumbH = Math.max(16, Math.round((listH / (float) totalH) * listH));
                int thumbY = listY + Math.round((this.pickerScroll / (float) maxScroll) * (listH - thumbH));
                g.fill(barX, thumbY, barX + 4, thumbY + thumbH, 0xFF565968);
            }
        } finally {
            RenderSystem.enableDepthTest();
            g.pose().popPose();
        }
    }

    boolean handleModalClick(double mouseX, double mouseY, int button) {
        if (this.pickerOpen) {
            if (this.pickerSearchBox != null && this.pickerSearchBox.mouseClicked(mouseX, mouseY, button)) {
                this.screen.focusWidget(this.pickerSearchBox);
                return true;
            }
            if (button == 0) {
                for (UiClick click : this.screen.customClicks) {
                    if (ProgressionUi.contains(click.x(), click.y(), click.w(), click.h(), mouseX, mouseY)) {
                        this.screen.playClick();
                        click.action().run();
                        return true;
                    }
                }
            }
            return true;
        }
        if (this.ctxOpen) {
            if (button == 0) {
                for (UiClick click : this.screen.customClicks) {
                    if (ProgressionUi.contains(click.x(), click.y(), click.w(), click.h(), mouseX, mouseY)) {
                        this.screen.playClick();
                        click.action().run();
                        return true;
                    }
                }
            }
            this.ctxOpen = false;
            return true;
        }
        return false;
    }

    boolean handleCanvasClick(double mouseX, double mouseY, int button, TreeNode hit) {
        if (!this.editMode || !this.screen.isTreeTab()) {
            return false;
        }
        if (button == 1) {
            this.screen.playClick();
            openContextMenu((int) mouseX, (int) mouseY, hit);
            return true;
        }
        if (button == 0 && isEditableNode(hit)) {
            ResourceLocation hitId = nodeEntryId(hit);
            if (this.incompatibleSourceSkillId != null && this.editDraft != null && this.screen.activeTab == Tab.ACTIVE) {
                this.screen.playClick();
                this.editDraft.toggleIncompatiblePair(this.incompatibleSourceSkillId, hitId);
                this.incompatibleSourceSkillId = null;
                return true;
            }
            if (this.linkingChildSkillId != null) {
                this.screen.playClick();
                toggleDependency(this.linkingChildSkillId, hitId);
                this.linkingChildSkillId = null;
                return true;
            }
            if (Screen.hasShiftDown() && isEditableNode(this.screen.getSelectedNode())) {
                this.screen.playClick();
                toggleDependency(nodeEntryId(this.screen.getSelectedNode()), hitId);
                return true;
            }
            this.draggingSkillId = hitId;
            this.screen.selectedNodeId = hit.nodeId();
            this.screen.totalDragDistance = 0.0;
            return true;
        }
        return false;
    }

    boolean handleMouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.pickerOpen) {
            return true;
        }
        if (this.draggingSkillId != null && button == 0 && this.editMode && this.editDraft != null) {
            this.screen.totalDragDistance += Math.hypot(dragX, dragY);
            float wx = ProgressionTreeLayout.snapToGrid(this.screen.screenToWorldX(mouseX));
            float wy = ProgressionTreeLayout.snapToGrid(this.screen.screenToWorldY(mouseY));
            ActiveNodeLayout old = getLayoutViewForTab(this.editDraft).get(this.draggingSkillId);
            if (old != null) {
                putNodeForTab(this.editDraft, this.draggingSkillId, new ActiveNodeLayout(wx, wy, old.dependencies()));
                this.screen.rebuildGraphAndSelection();
            }
            return true;
        }
        return false;
    }

    boolean handleMouseReleased(int button) {
        if (button == 0 && this.draggingSkillId != null) {
            this.draggingSkillId = null;
            this.screen.playClick();
            return true;
        }
        return false;
    }

    boolean handleMouseScrolled(double scrollY) {
        if (this.pickerOpen) {
            this.pickerScroll = Math.max(0, this.pickerScroll - (int) (scrollY * 18));
            return true;
        }
        return false;
    }

    boolean handleKeyPressed(int keyCode) {
        if (this.pickerOpen) {
            if (keyCode == 256) {
                closeSkillPicker();
            }
            return true;
        }
        if (this.ctxOpen && keyCode == 256) {
            this.ctxOpen = false;
            return true;
        }
        return false;
    }
}
