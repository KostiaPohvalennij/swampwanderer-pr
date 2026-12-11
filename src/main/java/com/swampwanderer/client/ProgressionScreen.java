package com.swampwanderer.client;

import com.swampwanderer.client.ProgressionTreeLayout.NodeKind;
import com.swampwanderer.client.ProgressionTreeLayout.TreeGraph;
import com.swampwanderer.client.ProgressionTreeLayout.TreeNode;
import com.swampwanderer.compat.EpicFightSkillBridge;
import com.swampwanderer.compat.EpicFightSkillBridge.ActiveSkillView;
import com.swampwanderer.progression.PassiveStat;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveNodeLayout;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionConfig.PassiveRule;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import com.swampwanderer.progression.ProgressionNetwork;
import com.swampwanderer.progression.ProgressionNetwork.ActiveSkillActionPayload;
import com.swampwanderer.progression.ProgressionNetwork.SaveDevConfigPayload;
import com.swampwanderer.progression.ProgressionNetwork.UpgradePassivePayload;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Full-screen FTB Quests-style progression screen with semi-transparent canvas,
 * collapsible left chapter drawer, bottom-right Edit Mode pencil, floating inspector card,
 * and interactive Active Skill Tree editor.
 */
public class ProgressionScreen extends Screen {
    public enum Tab {
        PASSIVE,
        ACTIVE
    }

    private static final int TOP_BAR_H = 24;
    private static final int RAIL_W = 22;
    private static final int DRAWER_W = 104;
    private static final int FLOATING_INSP_W = 178;
    private static final String[] FILTER_KEYS = {"all", "dodge", "guard", "mover", "identity"};
    private static final int[] FILTER_COLORS = {0xFF9EA4B3, 0xFF53C9A3, 0xFF6B9EFF, 0xFFF0B44E, 0xFFC76BFF};

    private record UiClick(int x, int y, int w, int h, Runnable action) {}
    private record HoverHint(int x, int y, int w, int h, Component text) {}
    private record CtxEntry(Component label, int accentColor, Runnable action) {}

    private Tab activeTab;
    private String focusCategory = "all";
    private String selectedNodeId;
    private boolean chaptersOpen = false;
    private PassiveStat pendingAdvanceStat;
    private int pendingAdvanceBeforeRank;

    private boolean editMode = false;
    private ProgressionConfig editDraft;
    private ResourceLocation draggingSkillId;
    private ResourceLocation linkingChildSkillId;
    private ResourceLocation incompatibleSourceSkillId;
    private boolean pickerOpen = false;
    private String pickerFilter = "all";
    private String pickerQuery = "";
    private int pickerScroll = 0;
    private float pickerTargetX = 0.0f;
    private float pickerTargetY = 0.0f;
    private ResourceLocation pickerPendingParentId;
    private EditBox pickerSearchBox;

    private boolean ctxOpen = false;
    private int ctxX = 0;
    private int ctxY = 0;
    private final List<CtxEntry> ctxEntries = new ArrayList<>();

    private float panX = 0.0f;
    private float panY = 0.0f;
    private float zoom = 1.0f;
    private boolean draggingCanvas = false;
    private double totalDragDistance;

    private int canvasX;
    private int canvasY;
    private int canvasW;
    private int canvasH;

    private int inspX;
    private int inspY;
    private int inspH;
    private int descScroll = 0;

    private List<ActiveSkillView> cachedSkills = List.of();
    private Map<ResourceLocation, ActiveSkillView> skillsById = Map.of();
    private TreeGraph currentGraph = new TreeGraph(List.of(), Map.of());
    private final List<UiClick> customClicks = new ArrayList<>();
    private final List<HoverHint> hoverHints = new ArrayList<>();

    private Button upgradeButton;
    private Button equipButton;

    public ProgressionScreen(Tab initialTab) {
        super(ProgressionLocalization.tr("screen.swampwanderer.progression.title"));
        this.activeTab = initialTab;
    }

    @Override
    protected void init() {
        super.init();
        updateLayoutBounds();

        this.cachedSkills = ProgressionLocalization.localizeActiveSkills(EpicFightSkillBridge.listActiveSkills());
        Map<ResourceLocation, ActiveSkillView> byId = new HashMap<>();
        for (ActiveSkillView view : this.cachedSkills) {
            byId.put(view.id(), view);
        }
        this.skillsById = Map.copyOf(byId);

        rebuildGraphAndSelection();
        resetCameraForTab();
        populateWidgets();
    }

    private void updateLayoutBounds() {
        this.canvasX = RAIL_W + 1;
        this.canvasY = TOP_BAR_H + (this.editMode && this.activeTab == Tab.ACTIVE ? 21 : 1);
        this.canvasW = Math.max(120, this.width - (RAIL_W * 2) - 2);
        this.canvasH = Math.max(100, this.height - this.canvasY);

        this.inspX = this.width - RAIL_W - FLOATING_INSP_W - 6;
        this.inspY = this.canvasY + 6;
        this.inspH = Math.min(this.editMode ? 248 : 206, this.canvasH - 14);
    }

    private ProgressionConfig activeConfig() {
        return this.editMode && this.editDraft != null ? this.editDraft : ProgressionClientState.getConfig();
    }

    private void switchTab(Tab tab) {
        if (this.activeTab == tab) {
            return;
        }
        this.activeTab = tab;
        this.editMode = false;
        this.editDraft = null;
        this.linkingChildSkillId = null;
        this.incompatibleSourceSkillId = null;
        this.draggingSkillId = null;
        this.ctxOpen = false;
        closeSkillPicker();
        this.focusCategory = "all";
        this.selectedNodeId = null;
        this.pendingAdvanceStat = null;
        this.descScroll = 0;
        updateLayoutBounds();
        rebuildGraphAndSelection();
        resetCameraForTab();
        populateWidgets();
    }

    private void toggleEditMode() {
        if (this.activeTab != Tab.ACTIVE) {
            return;
        }
        if (!this.editMode) {
            this.editDraft = ProgressionClientState.getConfig().copy();
            if (!this.editDraft.isCustomActiveTreeEnabled()) {
                this.editDraft.setActiveTreeLayout(
                    ProgressionTreeLayout.exportDefaultActiveLayout(this.cachedSkills, this.editDraft)
                );
                this.editDraft.setCustomActiveTreeEnabled(true);
            }
            this.editMode = true;
        } else {
            this.editMode = false;
            this.editDraft = null;
            this.linkingChildSkillId = null;
            this.incompatibleSourceSkillId = null;
            this.draggingSkillId = null;
            this.ctxOpen = false;
            closeSkillPicker();
        }
        updateLayoutBounds();
        rebuildGraphAndSelection();
        populateWidgets();
    }

    private void rebuildGraphAndSelection() {
        ProgressionConfig config = activeConfig();
        this.currentGraph = this.activeTab == Tab.PASSIVE
            ? ProgressionTreeLayout.buildPassiveTree(config)
            : ProgressionTreeLayout.buildActiveTree(this.cachedSkills, config);

        if (this.pendingAdvanceStat != null) {
            int newRank = ProgressionClientState.getPassiveRank(this.pendingAdvanceStat);
            if (newRank > this.pendingAdvanceBeforeRank) {
                int maxLevel = Math.max(1, config.getPassiveRule(this.pendingAdvanceStat).maxLevel());
                String nextStepId = ProgressionTreeLayout.passiveStepNodeId(
                    this.pendingAdvanceStat,
                    Math.min(maxLevel, newRank + 1)
                );
                if (this.currentGraph.byId().containsKey(nextStepId)) {
                    this.selectedNodeId = nextStepId;
                }
                this.pendingAdvanceStat = null;
            }
        }

        if (this.selectedNodeId != null) {
            TreeNode cur = this.currentGraph.byId().get(this.selectedNodeId);
            if (cur == null || !cur.selectable()) {
                this.selectedNodeId = null;
            }
        }
    }

    private String findNextPassiveStepId(PassiveStat stat, ProgressionConfig config) {
        int maxLevel = Math.max(1, config.getPassiveRule(stat).maxLevel());
        int rank = ProgressionClientState.getPassiveRank(stat);
        String candidate = ProgressionTreeLayout.passiveStepNodeId(stat, Math.min(maxLevel, rank + 1));
        return this.currentGraph.byId().containsKey(candidate) ? candidate : null;
    }

    private void resetCameraForTab() {
        if (this.activeTab == Tab.PASSIVE) {
            if ("all".equals(this.focusCategory)) {
                this.panX = 0.0f;
            } else {
                PassiveStat stat = PassiveStat.byId(this.focusCategory);
                if (stat != null) {
                    TreeNode hub = this.currentGraph.byId().get("passive:hub:" + stat.id());
                    this.panX = hub != null ? -hub.x() : 0.0f;
                }
            }
            this.panY = 4.0f;
            this.zoom = 1.0f;
            return;
        }
        if ("all".equals(this.focusCategory)) {
            this.panX = 0.0f;
            this.panY = 0.0f;
            this.zoom = 0.90f;
            return;
        }
        float sumX = 0.0f;
        float sumY = 0.0f;
        int count = 0;
        for (TreeNode node : this.currentGraph.nodes()) {
            if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null
                && this.focusCategory.equals(node.activeSkill().categoryKey())) {
                sumX += node.x();
                sumY += node.y();
                count++;
            }
        }
        if (count > 0) {
            this.panX = -(sumX / count);
            this.panY = -(sumY / count);
            this.zoom = 1.0f;
        } else {
            this.panX = 0.0f;
            this.panY = 0.0f;
            this.zoom = 0.95f;
        }
    }

    private void populateWidgets() {
        this.clearWidgets();

        // Top navigation tabs integrated cleanly into FTB Quests top bar
        addRenderableWidget(new InventoryTabWidget(
            () -> 0, () -> 0, 4, 2, 66, 20,
            ProgressionLocalization.tr("tab.swampwanderer.inventory"), false, 0xFFB89B62,
            () -> {
                if (this.minecraft != null && this.minecraft.player != null) {
                    this.minecraft.setScreen(new InventoryScreen(this.minecraft.player));
                }
            }
        ));
        addRenderableWidget(new InventoryTabWidget(
            () -> 0, () -> 0, 72, 2, 74, 20,
            ProgressionLocalization.tr("tab.swampwanderer.passive"), this.activeTab == Tab.PASSIVE, 0xFFE05A5A,
            () -> switchTab(Tab.PASSIVE)
        ));
        addRenderableWidget(new InventoryTabWidget(
            () -> 0, () -> 0, 148, 2, 74, 20,
            ProgressionLocalization.tr("tab.swampwanderer.active"), this.activeTab == Tab.ACTIVE, 0xFF53C9A3,
            () -> switchTab(Tab.ACTIVE)
        ));

        Player player = this.minecraft != null ? this.minecraft.player : null;
        boolean canEdit = ProgressionNetwork.canUseDevMenu(player);
        int rx = this.width - 20;
        addRenderableWidget(Button.builder(Component.literal("x"), btn -> this.onClose())
            .bounds(rx, 4, 16, 16)
            .build());

        if (canEdit) {
            rx -= 34;
            addRenderableWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.dev"),
                btn -> {
                    if (this.minecraft != null) {
                        this.minecraft.setScreen(new ProgressionDevScreen(this.activeTab));
                    }
                }
            ).bounds(rx, 4, 32, 16)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.dev_btn")))
                .build());
        }

        rx -= 44;
        addRenderableWidget(Button.builder(
            ProgressionLocalization.tr("button.swampwanderer.center"),
            btn -> {
                this.focusCategory = "all";
                resetCameraForTab();
            }
        ).bounds(rx, 4, 42, 16)
            .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.center")))
            .build());

        if (this.editMode && this.activeTab == Tab.ACTIVE) {
            int tx = RAIL_W + 6;
            int ty = TOP_BAR_H + 3;
            int btnH = 15;
            addRenderableWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.add_skill"),
                btn -> openSkillPicker(-this.panX, -this.panY, null)
            ).bounds(tx, ty, 44, btnH)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.add_skill")))
                .build());
            tx += 46;
            addRenderableWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.starter_preset"),
                btn -> {
                    this.editDraft.applyStarterPreset();
                    rebuildGraphAndSelection();
                }
            ).bounds(tx, ty, 66, btnH)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.starter_preset")))
                .build());
            tx += 68;
            addRenderableWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.auto_layout"),
                btn -> {
                    this.editDraft.setActiveTreeLayout(
                        ProgressionTreeLayout.exportDefaultActiveLayout(this.cachedSkills, this.editDraft)
                    );
                    this.editDraft.setCustomActiveTreeEnabled(true);
                    this.linkingChildSkillId = null;
                    this.incompatibleSourceSkillId = null;
                    rebuildGraphAndSelection();
                }
            ).bounds(tx, ty, 38, btnH)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.auto_layout")))
                .build());
            tx += 40;
            addRenderableWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.clear_tree"),
                btn -> {
                    this.editDraft.setActiveTreeLayout(Map.of());
                    this.editDraft.setCustomActiveTreeEnabled(true);
                    this.linkingChildSkillId = null;
                    this.incompatibleSourceSkillId = null;
                    this.selectedNodeId = null;
                    rebuildGraphAndSelection();
                }
            ).bounds(tx, ty, 46, btnH)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.clear_tree")))
                .build());

            addRenderableWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.save_tree"),
                btn -> {
                    PacketDistributor.sendToServer(new SaveDevConfigPayload(this.editDraft.toTag()));
                    this.editMode = false;
                    this.editDraft = null;
                    this.linkingChildSkillId = null;
                    this.incompatibleSourceSkillId = null;
                    this.draggingSkillId = null;
                    this.ctxOpen = false;
                    closeSkillPicker();
                    updateLayoutBounds();
                    rebuildGraphAndSelection();
                    populateWidgets();
                }
            ).bounds(this.width - RAIL_W - 62, ty, 58, btnH)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.save_tree")))
                .build());
        }

        // Hidden-until-needed search box for FTB Skill Picker modal
        int mw = Math.min(320, this.width - 24);
        int mh = Math.min(236, this.height - 32);
        int mx = (this.width - mw) / 2;
        int my = (this.height - mh) / 2;
        this.pickerSearchBox = new EditBox(
            this.font, mx + 8, my + 27, mw - 16, 15,
            ProgressionLocalization.tr("screen.swampwanderer.picker.search")
        );
        this.pickerSearchBox.setHint(ProgressionLocalization.tr("screen.swampwanderer.picker.search"));
        this.pickerSearchBox.setValue(this.pickerQuery);
        this.pickerSearchBox.setResponder(val -> {
            this.pickerQuery = val == null ? "" : val;
            this.pickerScroll = 0;
        });
        this.pickerSearchBox.setVisible(this.pickerOpen);
        addRenderableWidget(this.pickerSearchBox);

        // Floating inspector action buttons (shown dynamically only when a node is selected)
        int bx = this.inspX + 6;
        int bw = FLOATING_INSP_W - 12;
        if (this.editMode && this.activeTab == Tab.ACTIVE) {
            this.upgradeButton = addRenderableWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.link_parent"),
                btn -> toggleLinkModeForSelected()
            ).bounds(bx, this.inspY + this.inspH - 42, bw, 17)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.link_parent")))
                .build());
            this.equipButton = addRenderableWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.remove_node"),
                btn -> removeSelectedFromCustomTree()
            ).bounds(bx, this.inspY + this.inspH - 22, bw, 17)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.remove_node")))
                .build());
        } else if (this.activeTab == Tab.ACTIVE) {
            this.upgradeButton = addRenderableWidget(Button.builder(Component.literal("..."), btn -> onInspectorUpgrade())
                .bounds(bx, this.inspY + this.inspH - 42, bw, 17)
                .build());
            this.equipButton = addRenderableWidget(Button.builder(Component.literal("..."), btn -> onInspectorEquip())
                .bounds(bx, this.inspY + this.inspH - 22, bw, 17)
                .build());
        } else {
            this.upgradeButton = addRenderableWidget(Button.builder(Component.literal("..."), btn -> onInspectorUpgrade())
                .bounds(bx, this.inspY + this.inspH - 24, bw, 18)
                .build());
            this.equipButton = null;
        }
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
            this.setFocused(this.pickerSearchBox);
            this.pickerSearchBox.setFocused(true);
        }
    }

    private void closeSkillPicker() {
        this.pickerOpen = false;
        this.pickerPendingParentId = null;
        if (this.pickerSearchBox != null) {
            this.pickerSearchBox.setVisible(false);
            this.pickerSearchBox.setFocused(false);
        }
    }

    private void openContextMenu(int screenX, int screenY, TreeNode hitNode) {
        this.ctxEntries.clear();
        if (hitNode != null && hitNode.kind() == NodeKind.ACTIVE_SKILL && hitNode.activeSkill() != null && this.editDraft != null) {
            ResourceLocation id = hitNode.activeSkill().id();
            this.selectedNodeId = hitNode.nodeId();
            ActiveRule rule = this.editDraft.getActiveRule(id);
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
                    this.editDraft.setActiveRule(
                        id, rule.withValues(rule.mode().next(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost())
                    );
                    this.ctxOpen = false;
                }
            ));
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
            this.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("button.swampwanderer.remove_node"), 0xFFE06C6C,
                () -> {
                    this.editDraft.removeActiveNode(id);
                    if (id.equals(this.linkingChildSkillId)) {
                        this.linkingChildSkillId = null;
                    }
                    if (id.equals(this.incompatibleSourceSkillId)) {
                        this.incompatibleSourceSkillId = null;
                    }
                    this.selectedNodeId = null;
                    this.ctxOpen = false;
                    rebuildGraphAndSelection();
                }
            ));
        } else if (this.editDraft != null) {
            float wx = screenToWorldX(screenX);
            float wy = screenToWorldY(screenY);
            this.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("screen.swampwanderer.ctx.add_here"), 0xFF5CE072,
                () -> openSkillPicker(wx, wy, null)
            ));
            this.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("button.swampwanderer.starter_preset"), 0xFF53C9A3,
                () -> {
                    this.editDraft.applyStarterPreset();
                    this.ctxOpen = false;
                }
            ));
            this.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("button.swampwanderer.auto_layout"), 0xFF9EA4B3,
                () -> {
                    this.editDraft.setActiveTreeLayout(
                        ProgressionTreeLayout.exportDefaultActiveLayout(this.cachedSkills, this.editDraft)
                    );
                    this.editDraft.setCustomActiveTreeEnabled(true);
                    this.ctxOpen = false;
                    rebuildGraphAndSelection();
                }
            ));
            this.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("button.swampwanderer.clear_tree"), 0xFFE06C6C,
                () -> {
                    this.editDraft.setActiveTreeLayout(Map.of());
                    this.editDraft.setCustomActiveTreeEnabled(true);
                    this.selectedNodeId = null;
                    this.ctxOpen = false;
                    rebuildGraphAndSelection();
                }
            ));
        }
        int menuW = 156;
        int menuH = this.ctxEntries.size() * 18 + 4;
        this.ctxX = Math.max(4, Math.min(this.width - menuW - 4, screenX));
        this.ctxY = Math.max(TOP_BAR_H + 2, Math.min(this.height - menuH - 4, screenY));
        this.ctxOpen = !this.ctxEntries.isEmpty();
    }

    private void toggleLinkModeForSelected() {
        TreeNode selected = getSelectedNode();
        if (selected == null || selected.kind() != NodeKind.ACTIVE_SKILL || selected.activeSkill() == null) {
            return;
        }
        ResourceLocation id = selected.activeSkill().id();
        this.incompatibleSourceSkillId = null;
        this.linkingChildSkillId = id.equals(this.linkingChildSkillId) ? null : id;
    }

    private void removeSelectedFromCustomTree() {
        TreeNode selected = getSelectedNode();
        if (selected == null || selected.kind() != NodeKind.ACTIVE_SKILL || selected.activeSkill() == null || this.editDraft == null) {
            return;
        }
        ResourceLocation id = selected.activeSkill().id();
        this.editDraft.removeActiveNode(id);
        if (id.equals(this.linkingChildSkillId)) {
            this.linkingChildSkillId = null;
        }
        if (id.equals(this.incompatibleSourceSkillId)) {
            this.incompatibleSourceSkillId = null;
        }
        this.selectedNodeId = null;
        rebuildGraphAndSelection();
    }

    private void toggleDependency(ResourceLocation childId, ResourceLocation parentId) {
        if (this.editDraft == null || childId == null || parentId == null || childId.equals(parentId)) {
            return;
        }
        ActiveNodeLayout childLayout = this.editDraft.getActiveTreeLayoutView().get(childId);
        if (childLayout == null) {
            return;
        }
        List<ResourceLocation> deps = new ArrayList<>(childLayout.dependencies());
        if (deps.contains(parentId)) {
            deps.remove(parentId);
        } else if (!wouldCreateCycle(childId, parentId)) {
            deps.add(parentId);
        }
        this.editDraft.putActiveNode(childId, new ActiveNodeLayout(childLayout.x(), childLayout.y(), deps));
        rebuildGraphAndSelection();
    }

    private boolean wouldCreateCycle(ResourceLocation childId, ResourceLocation candidateParentId) {
        Map<ResourceLocation, ActiveNodeLayout> layout = this.editDraft.getActiveTreeLayoutView();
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

    private void onInspectorUpgrade() {
        TreeNode node = getSelectedNode();
        if (node == null) {
            return;
        }
        if (node.kind() == NodeKind.PASSIVE_STAT && node.passiveStat() != null) {
            this.pendingAdvanceStat = node.passiveStat();
            this.pendingAdvanceBeforeRank = ProgressionClientState.getPassiveRank(node.passiveStat());
            PacketDistributor.sendToServer(new UpgradePassivePayload(node.passiveStat().id()));
        } else if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            PacketDistributor.sendToServer(new ActiveSkillActionPayload(
                node.activeSkill().id(), ActiveSkillActionPayload.ACTION_UPGRADE
            ));
        }
    }

    private void onInspectorEquip() {
        TreeNode node = getSelectedNode();
        if (node == null || node.kind() != NodeKind.ACTIVE_SKILL || node.activeSkill() == null) {
            return;
        }
        boolean equipped = ProgressionClientState.isSkillEquipped(node.activeSkill().id());
        PacketDistributor.sendToServer(new ActiveSkillActionPayload(
            node.activeSkill().id(),
            equipped ? ActiveSkillActionPayload.ACTION_UNEQUIP : ActiveSkillActionPayload.ACTION_EQUIP
        ));
    }

    private TreeNode getSelectedNode() {
        return this.selectedNodeId != null ? this.currentGraph.byId().get(this.selectedNodeId) : null;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        ProgressionUi.drawFtbOverlayBackdrop(g, this.width, this.height, TOP_BAR_H, RAIL_W);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.customClicks.clear();
        this.hoverHints.clear();
        rebuildGraphAndSelection();
        syncInspectorButtons();

        super.render(g, mouseX, mouseY, partialTick);
        renderTopBarInfo(g);
        TreeNode hoveredNode = renderTreeCanvas(g, mouseX, mouseY);
        renderRailsAndDrawer(g, mouseX, mouseY);

        if (getSelectedNode() != null) {
            renderFloatingInspector(g, mouseX, mouseY);
        }

        if (this.pickerOpen) {
            renderSkillPickerModal(g, mouseX, mouseY);
        } else if (this.ctxOpen) {
            renderContextMenu(g, mouseX, mouseY);
        } else if (!renderActiveHoverHint(g, mouseX, mouseY) && hoveredNode != null && hoveredNode.selectable()) {
            renderNodeHoverTooltip(g, hoveredNode, mouseX, mouseY);
        }
    }

    private boolean renderActiveHoverHint(GuiGraphics g, int mouseX, int mouseY) {
        for (int i = this.hoverHints.size() - 1; i >= 0; i--) {
            HoverHint hint = this.hoverHints.get(i);
            if (ProgressionUi.contains(hint.x, hint.y, hint.w, hint.h, mouseX, mouseY)) {
                g.renderComponentTooltip(this.font, List.of(hint.text), mouseX, mouseY);
                return true;
            }
        }
        return false;
    }

    private void renderTopBarInfo(GuiGraphics g) {
        int points = this.activeTab == Tab.PASSIVE
            ? ProgressionClientState.getPassivePoints()
            : ProgressionClientState.getActivePoints();
        String key = this.activeTab == Tab.PASSIVE
            ? "screen.swampwanderer.points.passive"
            : "screen.swampwanderer.points.active";
        Component ptsText = ProgressionLocalization.tr(key, points);
        int w = this.font.width(ptsText);
        Player player = this.minecraft != null ? this.minecraft.player : null;
        boolean canEdit = ProgressionNetwork.canUseDevMenu(player);
        int rightReserve = 24 + 46 + (canEdit ? 36 : 0);
        int badgeX = this.width - rightReserve - w - 10;
        int bg = this.activeTab == Tab.PASSIVE ? 0xFF2B2024 : 0xFF1E2B26;
        int accent = this.activeTab == Tab.PASSIVE ? 0xFFE05A5A : 0xFF53C9A3;
        g.fill(badgeX, 5, badgeX + w + 8, 19, bg);
        g.fill(badgeX, 5, badgeX + w + 8, 6, accent);
        g.drawString(this.font, ptsText, badgeX + 4, 8, 0xFFF2F4F8);

        if (this.editMode && this.activeTab == Tab.ACTIVE) {
            g.fill(RAIL_W + 1, TOP_BAR_H + 1, this.width - RAIL_W - 1, TOP_BAR_H + 20, 0xE61C1E26);
            g.fill(RAIL_W + 1, TOP_BAR_H + 20, this.width - RAIL_W - 1, TOP_BAR_H + 21, 0xFF5A4932);
        }
    }

    private void renderRailsAndDrawer(GuiGraphics g, int mouseX, int mouseY) {
        // Left edge FTB Quests chapter toggle arrow
        int arrowY = this.height / 2 - 14;
        boolean hoverArrow = !this.pickerOpen && ProgressionUi.contains(0, arrowY, RAIL_W, 28, mouseX, mouseY);
        g.fill(1, arrowY, RAIL_W - 1, arrowY + 28, hoverArrow ? 0xFF2A2D38 : 0xFF1C1E25);
        g.drawCenteredString(this.font, this.chaptersOpen ? "◀" : "▶", RAIL_W / 2, arrowY + 10, 0xFFF2F4F8);
        this.customClicks.add(new UiClick(0, arrowY, RAIL_W, 28, () -> this.chaptersOpen = !this.chaptersOpen));
        this.hoverHints.add(new HoverHint(0, arrowY, RAIL_W, 28, ProgressionLocalization.tr("tip.swampwanderer.chapters")));

        // Bottom-right FTB Quests Edit Mode Pencil icon (only for Creative/OP on Active tab)
        Player player = this.minecraft != null ? this.minecraft.player : null;
        if (this.activeTab == Tab.ACTIVE && ProgressionNetwork.canUseDevMenu(player)) {
            int px = this.width - RAIL_W + 3;
            int py = this.height - 20;
            boolean hoverPen = !this.pickerOpen && ProgressionUi.contains(px - 2, py - 2, 18, 18, mouseX, mouseY);
            g.fill(px - 1, py - 1, px + 15, py + 15, this.editMode ? 0xFF3B3020 : (hoverPen ? 0xFF2A2D38 : 0xFF1C1E25));
            ProgressionUi.drawFtbPencilIcon(g, px + 2, py + 2, this.editMode);
            this.customClicks.add(new UiClick(px - 2, py - 2, 18, 18, this::toggleEditMode));
            this.hoverHints.add(new HoverHint(px - 2, py - 2, 18, 18, ProgressionLocalization.tr("tip.swampwanderer.pencil")));
        }

        // Collapsible Left Chapters Drawer (FTB Quests style)
        if (!this.chaptersOpen) {
            return;
        }
        int dx = RAIL_W + 1;
        int dy = this.canvasY;
        int dh = this.canvasH;
        g.fill(dx, dy, dx + DRAWER_W, dy + dh, 0xEE181A21);
        g.fill(dx + DRAWER_W - 1, dy, dx + DRAWER_W, dy + dh, 0xFF3A3C46);
        g.fill(dx, dy, dx + DRAWER_W, dy + 15, 0xFF23252F);
        g.drawString(this.font, ProgressionLocalization.tr("screen.swampwanderer.chapters"), dx + 6, dy + 4, 0xFFB8BDC9);

        int ry = dy + 18;
        int rowH = 18;
        if (this.activeTab == Tab.PASSIVE) {
            ry = addDrawerRow(g, dx + 4, ry, DRAWER_W - 8, rowH, "all",
                ProgressionLocalization.tr("filter.swampwanderer.all"), 0xFF9EA4B3, mouseX, mouseY);
            for (PassiveStat stat : PassiveStat.values()) {
                if (!activeConfig().getPassiveRule(stat).enabled()) {
                    continue;
                }
                ry = addDrawerRow(g, dx + 4, ry, DRAWER_W - 8, rowH, stat.id(),
                    ProgressionLocalization.tr(stat.titleKey()), stat.accentColor(), mouseX, mouseY);
            }
        } else {
            for (int i = 0; i < FILTER_KEYS.length; i++) {
                String key = FILTER_KEYS[i];
                ry = addDrawerRow(g, dx + 4, ry, DRAWER_W - 8, rowH, key,
                    ProgressionLocalization.tr("filter.swampwanderer." + key), FILTER_COLORS[i], mouseX, mouseY);
            }
        }
    }

    private int addDrawerRow(
        GuiGraphics g, int x, int y, int w, int h, String key, Component label, int accentColor, int mouseX, int mouseY
    ) {
        boolean selected = key.equals(this.focusCategory);
        boolean hovered = !this.pickerOpen && ProgressionUi.contains(x, y, w, h, mouseX, mouseY);
        int bg = selected ? 0xFF2B2E3A : (hovered ? 0xFF23252F : 0xFF1A1C23);
        int border = selected ? accentColor : (hovered ? 0xFF4C4F5E : 0xFF2C2E38);

        g.fill(x, y, x + w, y + h, bg);
        g.fill(x, y, x + 2, y + h, accentColor);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);

        String clipped = this.font.plainSubstrByWidth(label.getString(), w - 10);
        g.drawString(this.font, clipped, x + 6, y + 5, selected ? 0xFFF2F4F8 : 0xFFB0B4C0);

        this.customClicks.add(new UiClick(x, y, w, h, () -> {
            this.focusCategory = key;
            if (this.activeTab == Tab.PASSIVE && !"all".equals(key)) {
                PassiveStat stat = PassiveStat.byId(key);
                if (stat != null) {
                    String nextId = findNextPassiveStepId(stat, activeConfig());
                    if (nextId != null) {
                        this.selectedNodeId = nextId;
                    }
                }
            }
            this.chaptersOpen = false;
            resetCameraForTab();
        }));
        return y + h + 3;
    }

    private TreeNode renderTreeCanvas(GuiGraphics g, int mouseX, int mouseY) {
        int x1 = this.canvasX;
        int y1 = this.canvasY;
        int x2 = x1 + this.canvasW;
        int y2 = y1 + this.canvasH;

        float centerX = x1 + this.canvasW * 0.5f + this.panX * this.zoom;
        float centerY = y1 + this.canvasH * 0.5f + this.panY * this.zoom;

        TreeNode hovered = null;
        boolean insideCanvas = !this.pickerOpen
            && !(this.chaptersOpen && mouseX <= RAIL_W + DRAWER_W + 2)
            && !(getSelectedNode() != null && ProgressionUi.contains(this.inspX, this.inspY, FLOATING_INSP_W, this.inspH, mouseX, mouseY))
            && ProgressionUi.contains(x1, y1, this.canvasW, this.canvasH, mouseX, mouseY);
        ProgressionConfig config = activeConfig();

        g.enableScissor(x1, y1, x2, y2);

        // Subtle FTB Quests blueprint grid over semi-transparent world
        int gridStep = Math.max(10, Math.round(ProgressionTreeLayout.GRID_SNAP * this.zoom));
        int offX = Math.floorMod(Math.round(centerX), gridStep);
        int offY = Math.floorMod(Math.round(centerY), gridStep);
        for (int gx = x1 + offX; gx < x2; gx += gridStep) {
            g.fill(gx, y1, gx + 1, y2, 0x26FFFFFF);
        }
        for (int gy = y1 + offY; gy < y2; gy += gridStep) {
            g.fill(x1, gy, x2, gy + 1, 0x26FFFFFF);
        }

        if (this.currentGraph.nodes().isEmpty()) {
            Component emptyMsg = ProgressionLocalization.tr(
                this.activeTab == Tab.PASSIVE
                    ? "screen.swampwanderer.passives.empty"
                    : "screen.swampwanderer.no_skills"
            );
            g.drawCenteredString(this.font, emptyMsg, x1 + this.canvasW / 2, y1 + this.canvasH / 2 - 4, 0xFFD0D4DE);
            g.disableScissor();
            return null;
        }

        // Dependency lines
        boolean drawArrows = this.activeTab == Tab.ACTIVE;
        for (TreeNode node : this.currentGraph.nodes()) {
            for (String parentId : node.parentNodeIds()) {
                TreeNode parent = this.currentGraph.byId().get(parentId);
                if (parent == null) {
                    continue;
                }
                float sx1 = centerX + parent.x() * this.zoom;
                float sy1 = centerY + parent.y() * this.zoom;
                float sx2 = centerX + node.x() * this.zoom;
                float sy2 = centerY + node.y() * this.zoom;
                boolean activeEdge = isNodeUnlocked(node, config) && isNodeUnlocked(parent, config);
                boolean nextEdge = isNodeNextPassiveStep(node, config);
                int lineColor = activeEdge
                    ? 0xFF56C96E
                    : (nextEdge ? 0xFFC29842 : 0xFF565B6B);
                ProgressionUi.drawDependencyLine(g, sx1, sy1, sx2, sy2, lineColor, activeEdge ? 2.2f : 1.5f, drawArrows);
            }
        }

        // Live link preview line in Edit Mode
        if (this.editMode && (this.linkingChildSkillId != null || this.incompatibleSourceSkillId != null)) {
            ResourceLocation srcId = this.linkingChildSkillId != null ? this.linkingChildSkillId : this.incompatibleSourceSkillId;
            TreeNode srcNode = this.currentGraph.byId().get(ProgressionTreeLayout.activeSkillNodeId(srcId));
            if (srcNode != null) {
                float sx = centerX + srcNode.x() * this.zoom;
                float sy = centerY + srcNode.y() * this.zoom;
                int previewColor = this.linkingChildSkillId != null ? 0xFFF2C264 : 0xFFE06C6C;
                ProgressionUi.drawDependencyLine(g, mouseX, mouseY, sx, sy, previewColor, 2.0f, true);
            }
        }

        // Draw nodes
        for (TreeNode node : this.currentGraph.nodes()) {
            float nx = centerX + node.x() * this.zoom;
            float ny = centerY + node.y() * this.zoom;
            int half = Math.max(8, Math.round(node.size() * 0.5f * this.zoom));
            int bx1 = Math.round(nx) - half;
            int by1 = Math.round(ny) - half;
            int size = half * 2;
            if (by1 + size < y1 - 16 || by1 > y2 + 16 || bx1 + size < x1 - 40 || bx1 > x2 + 40) {
                continue;
            }

            boolean isHover = insideCanvas && ProgressionUi.contains(bx1, by1, size, size, mouseX, mouseY);
            if (isHover) {
                hovered = node;
            }
            boolean isSelected = node.nodeId().equals(this.selectedNodeId);
            renderTreeNode(g, node, bx1, by1, size, isHover, isSelected, config);
        }

        g.disableScissor();

        Component hint = ProgressionLocalization.tr(
            this.editMode ? "screen.swampwanderer.edit_hint" : "screen.swampwanderer.tree.hint"
        );
        g.drawString(this.font, hint, x1 + 6, y2 - 12, 0xFFA2A7B6);

        return hovered;
    }

    private void renderTreeNode(
        GuiGraphics g,
        TreeNode node,
        int x,
        int y,
        int size,
        boolean hovered,
        boolean selected,
        ProgressionConfig config
    ) {
        boolean unlocked = isNodeUnlocked(node, config);
        boolean nextPassiveStep = isNodeNextPassiveStep(node, config);
        boolean equipped = isNodeEquipped(node);
        boolean categoryFocusMatch = this.activeTab == Tab.ACTIVE
            && !"all".equals(this.focusCategory)
            && node.kind() == NodeKind.ACTIVE_SKILL
            && node.activeSkill() != null
            && this.focusCategory.equals(node.activeSkill().categoryKey());

        if (selected) {
            g.fill(x - 3, y - 3, x + size + 3, y + size + 3, 0x55FFD875);
        } else if (categoryFocusMatch) {
            g.fill(x - 2, y - 2, x + size + 2, y + size + 2, ((node.accentColor() & 0x00FFFFFF) | 0x44000000));
        } else if (hovered && (node.selectable() || (node.kind() == NodeKind.CATEGORY_HUB && node.passiveStat() != null))) {
            g.fill(x - 2, y - 2, x + size + 2, y + size + 2, 0x35FFFFFF);
        }

        int bg = equipped ? 0xD81D3028
            : (unlocked ? 0xD8233029
            : (nextPassiveStep ? 0xD8292732 : 0xD824262E));
        int border = selected ? 0xFFFFD875
            : (equipped ? 0xFF67F0B2
            : (unlocked ? 0xFF56C96E
            : (nextPassiveStep ? 0xFFD6A848 : 0xFF4C5060)));

        g.fill(x, y, x + size, y + size, bg);
        g.fill(x, y, x + size, y + 1, border);
        g.fill(x, y + size - 1, x + size, y + size, border);
        g.fill(x, y, x + 1, y + size, border);
        g.fill(x + size - 1, y, x + size, y + size, border);

        if (node.kind() == NodeKind.ACTIVE_SKILL && node.texture() != null) {
            int pad = Math.max(2, Math.round(size * 0.12f));
            int iconSize = Math.max(8, size - pad * 2);
            if (!unlocked && !this.editMode) {
                g.setColor(0.50f, 0.50f, 0.56f, 1.0f);
            }
            g.blit(node.texture(), x + pad, y + pad, iconSize, iconSize, 0.0f, 0.0f, 128, 128, 128, 128);
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        } else if (!node.iconStack().isEmpty()) {
            float itemScale = size / 24.0f;
            g.pose().pushPose();
            g.pose().translate(x + (size - 16.0f * itemScale) * 0.5f, y + (size - 16.0f * itemScale) * 0.5f, 0.0f);
            g.pose().scale(itemScale, itemScale, 1.0f);
            g.renderItem(node.iconStack(), 0, 0);
            g.pose().popPose();
        }

        if (node.kind() == NodeKind.CATEGORY_HUB) {
            if (node.passiveStat() != null) {
                g.drawCenteredString(this.font, node.label(), x + size / 2, y - 11, node.accentColor());
            } else {
                g.drawCenteredString(this.font, node.label(), x + size / 2, y + size + 2, node.accentColor());
            }
        }

        if (node.kind() == NodeKind.PASSIVE_STAT) {
            if (unlocked) {
                ProgressionUi.drawFtbCheckmark(g, x + size, y);
            }
        } else if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            if (unlocked) {
                ProgressionUi.drawFtbCheckmark(g, x + size, y);
            }
            if (equipped) {
                g.fill(x + 2, y + 2, x + 6, y + 6, 0xFF67F0B2);
            }
        }
    }

    private boolean isNodeUnlocked(TreeNode node, ProgressionConfig config) {
        if (node.kind() == NodeKind.ORIGIN) {
            return true;
        }
        if (node.kind() == NodeKind.CATEGORY_HUB) {
            if (node.passiveStat() != null) {
                return ProgressionClientState.getPassiveRank(node.passiveStat()) > 0;
            }
            return true;
        }
        if (node.kind() == NodeKind.PASSIVE_STAT && node.passiveStat() != null) {
            int max = config.getPassiveRule(node.passiveStat()).maxLevel();
            int rank = Math.min(ProgressionClientState.getPassiveRank(node.passiveStat()), max);
            return node.passiveStepRank() > 0 && rank >= node.passiveStepRank();
        }
        if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            SkillAvailability mode = config.getActiveRule(node.activeSkill().id()).mode();
            return mode == SkillAvailability.ALWAYS_ACTIVE
                || mode == SkillAvailability.STARTER_LEARNED
                || ProgressionClientState.isSkillLearned(node.activeSkill().id());
        }
        return false;
    }

    private boolean isNodeNextPassiveStep(TreeNode node, ProgressionConfig config) {
        if (node.kind() != NodeKind.PASSIVE_STAT || node.passiveStat() == null) {
            return false;
        }
        int max = config.getPassiveRule(node.passiveStat()).maxLevel();
        int rank = Math.min(ProgressionClientState.getPassiveRank(node.passiveStat()), max);
        return rank < max && node.passiveStepRank() == rank + 1;
    }

    private boolean isNodeEquipped(TreeNode node) {
        return node.kind() == NodeKind.ACTIVE_SKILL
            && node.activeSkill() != null
            && ProgressionClientState.isSkillEquipped(node.activeSkill().id());
    }

    private boolean areActivePrerequisitesMet(ResourceLocation skillId, ProgressionConfig config) {
        if (!config.isCustomActiveTreeEnabled()) {
            return true;
        }
        for (ResourceLocation depId : config.getPrerequisites(skillId)) {
            ActiveRule depRule = config.getActiveRule(depId);
            if (depRule.mode() == SkillAvailability.DISABLED
                || depRule.mode() == SkillAvailability.ALWAYS_ACTIVE
                || depRule.mode() == SkillAvailability.STARTER_LEARNED) {
                continue;
            }
            if (!ProgressionClientState.isSkillLearned(depId)) {
                return false;
            }
        }
        return true;
    }

    private void renderFloatingInspector(GuiGraphics g, int mouseX, int mouseY) {
        TreeNode node = getSelectedNode();
        if (node == null) {
            return;
        }
        int x1 = this.inspX;
        int y1 = this.inspY;
        int x2 = x1 + FLOATING_INSP_W;
        int y2 = y1 + this.inspH;

        g.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1, 0xFF0C0D11);
        g.fill(x1, y1, x2, y2, 0xF5191A21);
        g.fill(x1, y1, x2, y1 + 1, 0xFF424552);
        g.fill(x1, y2 - 1, x2, y2, 0xFF424552);
        g.fill(x1, y1, x1 + 1, y2, 0xFF424552);
        g.fill(x2 - 1, y1, x2, y2, 0xFF424552);

        // Close floating ViewQuest card button
        int closeX = x2 - 15;
        int closeY = y1 + 4;
        ProgressionUi.drawMiniButton(g, this.font, closeX, closeY, 11, 11, "x", true, mouseX, mouseY, 0xFF3E292E);
        this.customClicks.add(new UiClick(closeX, closeY, 11, 11, () -> {
            this.selectedNodeId = null;
            this.linkingChildSkillId = null;
            this.incompatibleSourceSkillId = null;
        }));

        ProgressionConfig config = activeConfig();
        int iconBox = 30;
        int ix = x1 + 7;
        int iy = y1 + 7;
        g.fill(ix, iy, ix + iconBox, iy + iconBox, 0xFF121318);
        g.fill(ix, iy, ix + iconBox, iy + 1, node.accentColor());
        g.fill(ix, iy + iconBox - 1, ix + iconBox, iy + iconBox, node.accentColor());
        g.fill(ix, iy, ix + 1, iy + iconBox, node.accentColor());
        g.fill(ix + iconBox - 1, iy, ix + iconBox, iy + iconBox, node.accentColor());

        if (node.kind() == NodeKind.ACTIVE_SKILL && node.texture() != null) {
            g.blit(node.texture(), ix + 3, iy + 3, 24, 24, 0.0f, 0.0f, 128, 128, 128, 128);
        } else if (!node.iconStack().isEmpty()) {
            float scale = 1.4f;
            g.pose().pushPose();
            g.pose().translate(ix + 4, iy + 4, 0.0f);
            g.pose().scale(scale, scale, 1.0f);
            g.renderItem(node.iconStack(), 0, 0);
            g.pose().popPose();
        }

        Component inspTitle = node.kind() == NodeKind.PASSIVE_STAT && node.passiveStepRank() > 0
            ? node.label().copy().append(" • " + node.passiveStepRank())
            : node.label();
        int titleX = ix + iconBox + 6;
        int titleW = FLOATING_INSP_W - (titleX - x1) - 18;
        List<FormattedCharSequence> titleLines = this.font.split(inspTitle, titleW);
        for (int i = 0; i < Math.min(3, titleLines.size()); i++) {
            g.drawString(this.font, titleLines.get(i), titleX, iy + 2 + i * 10, 0xFFF2F4F8);
        }

        int curY = iy + iconBox + 6;
        g.fill(x1 + 6, curY, x2 - 6, curY + 1, 0xFF2E303A);
        curY += 5;

        if (this.editMode && node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            renderEditInspector(g, node.activeSkill(), x1, curY, y2, mouseX, mouseY);
            return;
        }

        Component description;
        if (node.kind() == NodeKind.PASSIVE_STAT && node.passiveStat() != null) {
            PassiveStat stat = node.passiveStat();
            PassiveRule rule = config.getPassiveRule(stat);
            int rank = Math.min(ProgressionClientState.getPassiveRank(stat), rule.maxLevel());
            int stepRank = node.passiveStepRank();
            double totalBonus = PassiveStat.cumulativeBonus(rule.perLevel(), rank, rule.maxLevel());
            double stepAmount = PassiveStat.stepBonus(rule.perLevel(), stepRank, rule.maxLevel());
            double stepMult = PassiveStat.stepMultiplier(stepRank, rule.maxLevel());

            g.drawString(this.font, ProgressionLocalization.tr(
                "tooltip.swampwanderer.rank_info", rank, rule.maxLevel(), PassiveStat.formatAmount(totalBonus)
            ), x1 + 7, curY, 0xFF7BE3FF);
            curY += 10;
            g.drawString(this.font, ProgressionLocalization.tr(
                "tooltip.swampwanderer.step_bonus",
                stepRank, PassiveStat.formatAmount(stepAmount), PassiveStat.formatMultiplier(stepMult)
            ), x1 + 7, curY, 0xFF9DF09F);
            curY += 10;

            Component stepStatusLine;
            int stepStatusColor;
            if (stepRank <= rank) {
                stepStatusLine = ProgressionLocalization.tr("tooltip.swampwanderer.step_status.unlocked");
                stepStatusColor = 0xFF67F0B2;
            } else if (stepRank == rank + 1) {
                stepStatusLine = ProgressionLocalization.tr("tooltip.swampwanderer.step_status.next");
                stepStatusColor = 0xFFF2D272;
            } else {
                stepStatusLine = ProgressionLocalization.tr("tooltip.swampwanderer.step_status.locked", stepRank - 1);
                stepStatusColor = 0xFF8B8E9C;
            }
            g.drawString(this.font, stepStatusLine, x1 + 7, curY, stepStatusColor);
            curY += 10;
            g.drawString(this.font, ProgressionLocalization.tr("tooltip.swampwanderer.cost_points", rule.pointCost()),
                x1 + 7, curY, 0xFFE8C868);
            curY += 12;

            description = ProgressionLocalization.tr(stat.descKey(), PassiveStat.formatAmount(rule.perLevel()));
        } else if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            ActiveSkillView view = node.activeSkill();
            ActiveRule rule = config.getActiveRule(view.id());
            int rank = ProgressionClientState.getActiveRank(view.id());
            boolean alwaysActive = rule.mode() == SkillAvailability.ALWAYS_ACTIVE;
            boolean starter = rule.mode() == SkillAvailability.STARTER_LEARNED;
            boolean learned = alwaysActive || starter || ProgressionClientState.isSkillLearned(view.id());
            boolean equipped = ProgressionClientState.isSkillEquipped(view.id());
            boolean prereqsMet = areActivePrerequisitesMet(view.id(), config);

            g.drawString(this.font, view.categoryName(), x1 + 7, curY, view.accentColor());
            curY += 10;
            g.drawString(
                this.font,
                ProgressionLocalization.tr("mode.swampwanderer." + rule.mode().name()),
                x1 + 7, curY, alwaysActive ? 0xFF7DE8A5 : (starter ? 0xFF7BE3FF : 0xFFE8C868)
            );
            curY += 10;
            g.drawString(
                this.font,
                ProgressionLocalization.tr(rule.coexist() ? "button.swampwanderer.coexist_on" : "button.swampwanderer.coexist_off"),
                x1 + 7, curY, rule.coexist() ? 0xFF67F0B2 : 0xFF9EA4B3
            );
            curY += 10;
            String statusKey = equipped ? "status.swampwanderer.equipped"
                : (learned ? "status.swampwanderer.learned"
                : (!prereqsMet ? "status.swampwanderer.requires_parent" : "status.swampwanderer.locked"));
            int statusCol = equipped ? 0xFF67F0B2 : (learned ? 0xFFF2D272 : (!prereqsMet ? 0xFFE07A7A : 0xFF8B8E9C));
            g.drawString(this.font, ProgressionLocalization.tr(statusKey), x1 + 7, curY, statusCol);
            curY += 10;
            g.drawString(
                this.font,
                ProgressionLocalization.tr("screen.swampwanderer.active.rank", rank, rule.maxLevel())
                    .copy().append(" (-" + (rank * rule.reductionPerLevelPercent()) + "%)"),
                x1 + 7, curY, 0xFFD0A3FF
            );
            curY += 12;
            description = view.description().getString().isBlank()
                ? ProgressionLocalization.tr("screen.swampwanderer.no_description")
                : view.description();
        } else {
            return;
        }

        int actionTop = this.activeTab == Tab.ACTIVE ? (y2 - 46) : (y2 - 28);
        int descH = Math.max(12, actionTop - curY - 4);
        List<FormattedCharSequence> descLines = this.font.split(description, FLOATING_INSP_W - 14);
        int maxDescScroll = Math.max(0, descLines.size() * 10 - descH);
        this.descScroll = Math.max(0, Math.min(maxDescScroll, this.descScroll));

        g.enableScissor(x1 + 5, curY, x2 - 5, curY + descH);
        for (int i = 0; i < descLines.size(); i++) {
            int dy = curY + i * 10 - this.descScroll;
            if (dy + 10 >= curY && dy <= curY + descH) {
                g.drawString(this.font, descLines.get(i), x1 + 7, dy, 0xFFB5B9C6);
            }
        }
        g.disableScissor();
    }

    private void renderEditInspector(
        GuiGraphics g, ActiveSkillView view, int x1, int curY, int y2, int mouseX, int mouseY
    ) {
        ActiveNodeLayout layout = this.editDraft != null ? this.editDraft.getActiveTreeLayoutView().get(view.id()) : null;
        if (layout == null) {
            return;
        }
        ResourceLocation id = view.id();
        ActiveRule rule = this.editDraft.getActiveRule(id);
        int maxY = y2 - 46;

        // Mode & Coexist toggles side-by-side
        int halfW = (FLOATING_INSP_W - 16) / 2;
        int modeCol = switch (rule.mode()) {
            case ALWAYS_ACTIVE -> 0xFF2E6146;
            case STARTER_LEARNED -> 0xFF345E5A;
            case LEARNABLE -> 0xFF3E4F6E;
            case DISABLED -> 0xFF5E3131;
        };
        String modeTxt = ProgressionLocalization.tr("mode.swampwanderer.short." + rule.mode().name()).getString();
        ProgressionUi.drawMiniButton(g, this.font, x1 + 7, curY, halfW, 14, modeTxt, true, mouseX, mouseY, modeCol);
        this.customClicks.add(new UiClick(x1 + 7, curY, halfW, 14, () ->
            this.editDraft.setActiveRule(id, rule.withValues(rule.mode().next(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost()))
        ));
        this.hoverHints.add(new HoverHint(x1 + 7, curY, halfW, 14, ProgressionLocalization.tr("tip.swampwanderer.mode")));

        String stackTxt = ProgressionLocalization.tr(rule.coexist() ? "button.swampwanderer.coexist_on" : "button.swampwanderer.coexist_off").getString();
        ProgressionUi.drawMiniButton(
            g, this.font, x1 + 9 + halfW, curY, halfW, 14, stackTxt, true, mouseX, mouseY,
            rule.coexist() ? 0xFF2D5148 : 0xFF383A44
        );
        this.customClicks.add(new UiClick(x1 + 9 + halfW, curY, halfW, 14, () ->
            this.editDraft.setActiveRule(id, rule.withCoexist(!rule.coexist()))
        ));
        this.hoverHints.add(new HoverHint(x1 + 9 + halfW, curY, halfW, 14, ProgressionLocalization.tr("tip.swampwanderer.coexist")));
        curY += 17;

        curY = drawInspectorStepper(g, x1 + 7, curY, ProgressionLocalization.tr("dev.swampwanderer.max_level").getString(),
            String.valueOf(rule.maxLevel()), ProgressionLocalization.tr("tip.swampwanderer.max_level"), mouseX, mouseY,
            () -> this.editDraft.setActiveRule(id, rule.withValues(rule.mode(), rule.maxLevel() - 1, rule.reductionPerLevelPercent(), rule.pointCost())),
            () -> this.editDraft.setActiveRule(id, rule.withValues(rule.mode(), rule.maxLevel() + 1, rule.reductionPerLevelPercent(), rule.pointCost()))
        );
        curY = drawInspectorStepper(g, x1 + 7, curY, ProgressionLocalization.tr("dev.swampwanderer.cost").getString(),
            String.valueOf(rule.pointCost()), ProgressionLocalization.tr("tip.swampwanderer.cost"), mouseX, mouseY,
            () -> this.editDraft.setActiveRule(id, rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost() - 1)),
            () -> this.editDraft.setActiveRule(id, rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost() + 1))
        );
        curY = drawInspectorStepper(g, x1 + 7, curY, ProgressionLocalization.tr("dev.swampwanderer.reduction").getString(),
            rule.reductionPerLevelPercent() + "%", ProgressionLocalization.tr("tip.swampwanderer.reduction"), mouseX, mouseY,
            () -> this.editDraft.setActiveRule(id, rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent() - 1, rule.pointCost())),
            () -> this.editDraft.setActiveRule(id, rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent() + 1, rule.pointCost()))
        );

        curY += 3;
        g.drawString(this.font, ProgressionLocalization.tr("screen.swampwanderer.dependencies"), x1 + 7, curY, 0xFFF2C264);
        curY += 10;
        List<ResourceLocation> deps = layout.dependencies();
        if (deps.isEmpty() && curY + 11 <= maxY) {
            g.drawString(this.font, ProgressionLocalization.tr("screen.swampwanderer.no_dependencies"), x1 + 7, curY, 0xFF7B8090);
            curY += 11;
        } else {
            for (ResourceLocation depId : deps) {
                if (curY + 12 > maxY) {
                    break;
                }
                curY = drawRemovableRefRow(g, x1, curY, depId, mouseX, mouseY, () -> toggleDependency(id, depId));
            }
        }

        // Incompatible overrides (cleanly separated label + right-aligned button, zero overlap)
        if (curY + 24 <= maxY) {
            String incHeader = this.font.plainSubstrByWidth(
                ProgressionLocalization.tr("screen.swampwanderer.incompatible_list").getString(),
                FLOATING_INSP_W - 72
            );
            g.drawString(this.font, incHeader, x1 + 7, curY + 1, 0xFFE07A7A);
            String pickIncTxt = ProgressionLocalization.tr(
                id.equals(this.incompatibleSourceSkillId)
                    ? "button.swampwanderer.cancel_incompatible"
                    : "button.swampwanderer.add_incompatible"
            ).getString();
            int incBtnX = x1 + FLOATING_INSP_W - 60;
            ProgressionUi.drawMiniButton(
                g, this.font, incBtnX, curY - 1, 53, 12, pickIncTxt, true, mouseX, mouseY,
                id.equals(this.incompatibleSourceSkillId) ? 0xFF6B3232 : 0xFF333642
            );
            this.customClicks.add(new UiClick(incBtnX, curY - 1, 53, 12, () -> {
                this.linkingChildSkillId = null;
                this.incompatibleSourceSkillId = id.equals(this.incompatibleSourceSkillId) ? null : id;
            }));
            this.hoverHints.add(new HoverHint(incBtnX, curY - 1, 53, 12, ProgressionLocalization.tr("tip.swampwanderer.incompatible")));
            curY += 13;

            List<ResourceLocation> incList = rule.incompatibleWith();
            if (incList.isEmpty()) {
                g.drawString(this.font, ProgressionLocalization.tr("screen.swampwanderer.no_incompatible"), x1 + 7, curY, 0xFF7B8090);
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
        ActiveSkillView refView = this.skillsById.get(refId);
        String name = refView != null ? refView.displayName().getString() : refId.getPath();
        String clipped = this.font.plainSubstrByWidth(name, FLOATING_INSP_W - 32);
        g.fill(x1 + 6, curY, x1 + FLOATING_INSP_W - 6, curY + 11, 0xFF23252E);
        g.drawString(this.font, clipped, x1 + 9, curY + 2, 0xFFE3E6EE);
        int rx = x1 + FLOATING_INSP_W - 18;
        ProgressionUi.drawMiniButton(g, this.font, rx, curY, 11, 11, "x", true, mouseX, mouseY, 0xFF5E3131);
        this.customClicks.add(new UiClick(rx, curY, 11, 11, onRemove));
        return curY + 12;
    }

    private int drawInspectorStepper(
        GuiGraphics g, int x, int y, String label, String value, Component tip, int mouseX, int mouseY, Runnable onDec, Runnable onInc
    ) {
        g.drawString(this.font, label, x, y + 3, 0xFFB0B4C0);
        int bx = x + FLOATING_INSP_W - 68;
        ProgressionUi.drawMiniButton(g, this.font, bx, y, 13, 12, "-", true, mouseX, mouseY, 0xFF3E3540);
        this.customClicks.add(new UiClick(bx, y, 13, 12, onDec));
        g.drawCenteredString(this.font, value, bx + 26, y + 2, 0xFFF2F4F8);
        ProgressionUi.drawMiniButton(g, this.font, bx + 39, y, 13, 12, "+", true, mouseX, mouseY, 0xFF344C3B);
        this.customClicks.add(new UiClick(bx + 39, y, 13, 12, onInc));
        this.hoverHints.add(new HoverHint(x, y, FLOATING_INSP_W - 14, 12, tip));
        return y + 14;
    }

    private void renderContextMenu(GuiGraphics g, int mouseX, int mouseY) {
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
            String txt = this.font.plainSubstrByWidth(entry.label().getString(), menuW - 14);
            g.drawString(this.font, txt, this.ctxX + 8, ry + 5, hovered ? 0xFFFFFFFF : 0xFFE3E6EE);
            this.customClicks.add(new UiClick(this.ctxX + 2, ry, menuW - 4, rowH - 1, entry.action()));
            ry += rowH;
        }
    }

    private void renderSkillPickerModal(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(0, 0, this.width, this.height, 0x88090A0D);
        int mw = Math.min(320, this.width - 24);
        int mh = Math.min(236, this.height - 32);
        int mx = (this.width - mw) / 2;
        int my = (this.height - mh) / 2;

        ProgressionUi.drawPanelFrame(g, mx, my, mw, mh);
        g.drawString(this.font, ProgressionLocalization.tr("screen.swampwanderer.picker.title"), mx + 10, my + 8, 0xFFF2F4F8);

        int closeX = mx + mw - 19;
        ProgressionUi.drawMiniButton(g, this.font, closeX, my + 5, 14, 14, "x", true, mouseX, mouseY, 0xFF473136);
        this.customClicks.add(new UiClick(closeX, my + 5, 14, 14, this::closeSkillPicker));

        if (this.pickerSearchBox != null) {
            this.pickerSearchBox.setX(mx + 8);
            this.pickerSearchBox.setY(my + 27);
            this.pickerSearchBox.setWidth(mw - 16);
            this.pickerSearchBox.render(g, mouseX, mouseY, 0.0f);
        }

        int fx = mx + 8;
        int fy = my + 45;
        for (int i = 0; i < FILTER_KEYS.length; i++) {
            String key = FILTER_KEYS[i];
            Component lbl = ProgressionLocalization.tr("filter.swampwanderer." + key);
            int w = Math.max(24, this.font.width(lbl) + 8);
            if (fx + w > mx + mw - 8) {
                break;
            }
            boolean active = key.equals(this.pickerFilter);
            ProgressionUi.drawMiniButton(
                g, this.font, fx, fy, w, 14, lbl.getString(), true, mouseX, mouseY,
                active ? 0xFF2D4A3E : 0xFF252730
            );
            this.customClicks.add(new UiClick(fx, fy, w, 14, () -> {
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
        List<ActiveSkillView> list = new ArrayList<>();
        for (ActiveSkillView view : this.cachedSkills) {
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
            list.add(view);
        }

        int rowH = 22;
        int totalH = Math.max(0, list.size() * (rowH + 2) - 2);
        int maxScroll = Math.max(0, totalH - listH);
        this.pickerScroll = Math.max(0, Math.min(maxScroll, this.pickerScroll));

        Map<ResourceLocation, ActiveNodeLayout> placed = this.editDraft != null
            ? this.editDraft.getActiveTreeLayoutView()
            : Map.of();

        g.enableScissor(listX, listY, listX + listW, listY + listH);
        for (int i = 0; i < list.size(); i++) {
            ActiveSkillView view = list.get(i);
            int ry = listY + i * (rowH + 2) - this.pickerScroll;
            if (ry + rowH < listY || ry > listY + listH) {
                continue;
            }
            boolean hovered = ProgressionUi.contains(listX, Math.max(listY, ry), listW, Math.min(ry + rowH, listY + listH) - Math.max(listY, ry), mouseX, mouseY);
            boolean alreadyPlaced = placed.containsKey(view.id());

            g.fill(listX, ry, listX + listW, ry + rowH, hovered ? 0xFF2B2E3A : 0xFF21232B);
            g.fill(listX, ry, listX + 3, ry + rowH, view.accentColor());
            if (view.texture() != null) {
                g.blit(view.texture(), listX + 6, ry + 3, 16, 16, 0.0f, 0.0f, 128, 128, 128, 128);
            }
            String name = this.font.plainSubstrByWidth(view.displayName().getString(), listW - 86);
            g.drawString(this.font, name, listX + 26, ry + 7, 0xFFF2F4F8);
            if (alreadyPlaced) {
                g.drawString(this.font, "✓", listX + listW - 14, ry + 7, 0xFF5CE072);
            }

            if (ry + rowH > listY && ry < listY + listH) {
                int cy1 = Math.max(listY, ry);
                int cy2 = Math.min(listY + listH, ry + rowH);
                this.customClicks.add(new UiClick(listX, cy1, listW, cy2 - cy1, () -> {
                    if (this.editDraft != null) {
                        ActiveNodeLayout existing = this.editDraft.getActiveTreeLayoutView().get(view.id());
                        List<ResourceLocation> deps = existing != null
                            ? new ArrayList<>(existing.dependencies())
                            : new ArrayList<>();
                        if (this.pickerPendingParentId != null
                            && !this.pickerPendingParentId.equals(view.id())
                            && !deps.contains(this.pickerPendingParentId)
                            && !wouldCreateCycle(view.id(), this.pickerPendingParentId)) {
                            deps.add(this.pickerPendingParentId);
                        }
                        this.editDraft.putActiveNode(view.id(), new ActiveNodeLayout(this.pickerTargetX, this.pickerTargetY, deps));
                        this.selectedNodeId = ProgressionTreeLayout.activeSkillNodeId(view.id());
                        closeSkillPicker();
                        rebuildGraphAndSelection();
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
    }

    private void syncInspectorButtons() {
        TreeNode node = getSelectedNode();
        boolean showCard = node != null && node.selectable() && !this.pickerOpen;
        if (this.upgradeButton != null) {
            this.upgradeButton.visible = showCard;
        }
        if (this.equipButton != null) {
            this.equipButton.visible = showCard;
        }
        if (!showCard || this.upgradeButton == null) {
            return;
        }

        if (this.editMode && this.activeTab == Tab.ACTIVE) {
            this.upgradeButton.active = true;
            boolean isLinking = node.activeSkill() != null && node.activeSkill().id().equals(this.linkingChildSkillId);
            this.upgradeButton.setMessage(ProgressionLocalization.tr(
                isLinking ? "button.swampwanderer.link_cancel" : "button.swampwanderer.link_parent"
            ));
            if (this.equipButton != null) {
                this.equipButton.active = true;
                this.equipButton.setMessage(ProgressionLocalization.tr("button.swampwanderer.remove_node"));
            }
            return;
        }

        ProgressionConfig config = ProgressionClientState.getConfig();
        if (node.kind() == NodeKind.PASSIVE_STAT && node.passiveStat() != null) {
            PassiveRule rule = config.getPassiveRule(node.passiveStat());
            int rank = ProgressionClientState.getPassiveRank(node.passiveStat());
            int pts = ProgressionClientState.getPassivePoints();
            boolean maxed = rank >= rule.maxLevel();
            this.upgradeButton.active = !maxed && pts >= rule.pointCost();
            this.upgradeButton.setMessage(maxed
                ? ProgressionLocalization.tr("button.swampwanderer.max")
                : ProgressionLocalization.tr("button.swampwanderer.upgrade_pts", rule.pointCost()));
        } else if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            ActiveSkillView view = node.activeSkill();
            ActiveRule rule = config.getActiveRule(view.id());
            boolean alwaysActive = rule.mode() == SkillAvailability.ALWAYS_ACTIVE;
            boolean starter = rule.mode() == SkillAvailability.STARTER_LEARNED;
            boolean learned = alwaysActive || starter || ProgressionClientState.isSkillLearned(view.id());
            boolean equipped = ProgressionClientState.isSkillEquipped(view.id());
            boolean prereqsMet = areActivePrerequisitesMet(view.id(), config);
            int rank = ProgressionClientState.getActiveRank(view.id());
            int pts = ProgressionClientState.getActivePoints();

            boolean maxed = learned && rank >= rule.maxLevel();
            this.upgradeButton.active = !maxed && pts >= rule.pointCost() && (learned || prereqsMet);
            this.upgradeButton.setMessage(!learned
                ? (!prereqsMet
                    ? ProgressionLocalization.tr("button.swampwanderer.locked")
                    : ProgressionLocalization.tr("button.swampwanderer.learn_pts", rule.pointCost()))
                : (maxed
                    ? ProgressionLocalization.tr("button.swampwanderer.max")
                    : ProgressionLocalization.tr("button.swampwanderer.upgrade_pts", rule.pointCost())));

            if (this.equipButton != null) {
                this.equipButton.active = learned;
                this.equipButton.setMessage(ProgressionLocalization.tr(
                    equipped ? "button.swampwanderer.unequip"
                        : (learned ? "button.swampwanderer.equip" : "button.swampwanderer.locked")
                ));
            }
        }
    }

    private void renderNodeHoverTooltip(GuiGraphics g, TreeNode node, int mouseX, int mouseY) {
        ProgressionConfig config = activeConfig();
        List<Component> tip = new ArrayList<>();
        if (node.kind() == NodeKind.PASSIVE_STAT && node.passiveStat() != null) {
            PassiveRule rule = config.getPassiveRule(node.passiveStat());
            int rank = Math.min(ProgressionClientState.getPassiveRank(node.passiveStat()), rule.maxLevel());
            int stepRank = node.passiveStepRank();
            double totalBonus = PassiveStat.cumulativeBonus(rule.perLevel(), rank, rule.maxLevel());
            double stepAmount = PassiveStat.stepBonus(rule.perLevel(), stepRank, rule.maxLevel());
            double stepMult = PassiveStat.stepMultiplier(stepRank, rule.maxLevel());
            tip.add(node.label().copy().append(" • " + stepRank).withStyle(ChatFormatting.GOLD));
            tip.add(ProgressionLocalization.tr(
                "tooltip.swampwanderer.step_bonus",
                stepRank, PassiveStat.formatAmount(stepAmount), PassiveStat.formatMultiplier(stepMult)
            ).withStyle(ChatFormatting.GREEN));
            tip.add(ProgressionLocalization.tr(
                "tooltip.swampwanderer.rank_info",
                rank, rule.maxLevel(), PassiveStat.formatAmount(totalBonus)
            ).withStyle(ChatFormatting.AQUA));
            if (stepRank <= rank) {
                tip.add(ProgressionLocalization.tr("tooltip.swampwanderer.step_status.unlocked").withStyle(ChatFormatting.GREEN));
            } else if (stepRank == rank + 1) {
                tip.add(ProgressionLocalization.tr("tooltip.swampwanderer.step_status.next").withStyle(ChatFormatting.YELLOW));
            } else {
                tip.add(ProgressionLocalization.tr("tooltip.swampwanderer.step_status.locked", stepRank - 1).withStyle(ChatFormatting.GRAY));
            }
        } else if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            tip.add(node.label().copy().withStyle(ChatFormatting.GOLD));
            ActiveRule rule = config.getActiveRule(node.activeSkill().id());
            int rank = ProgressionClientState.getActiveRank(node.activeSkill().id());
            boolean equipped = ProgressionClientState.isSkillEquipped(node.activeSkill().id());
            boolean learned = rule.mode() == SkillAvailability.ALWAYS_ACTIVE
                || rule.mode() == SkillAvailability.STARTER_LEARNED
                || ProgressionClientState.isSkillLearned(node.activeSkill().id());
            tip.add(node.activeSkill().categoryName().copy().withStyle(ChatFormatting.AQUA));
            tip.add(ProgressionLocalization.tr(
                equipped ? "status.swampwanderer.equipped"
                    : (learned ? "status.swampwanderer.learned" : "status.swampwanderer.locked")
            ).withStyle(equipped ? ChatFormatting.GREEN : (learned ? ChatFormatting.YELLOW : ChatFormatting.GRAY)));
            tip.add(ProgressionLocalization.tr("screen.swampwanderer.active.rank", rank, rule.maxLevel()).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        g.renderComponentTooltip(this.font, tip, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.pickerOpen) {
            if (this.pickerSearchBox != null && this.pickerSearchBox.mouseClicked(mouseX, mouseY, button)) {
                this.setFocused(this.pickerSearchBox);
                return true;
            }
            if (button == 0) {
                for (UiClick click : this.customClicks) {
                    if (ProgressionUi.contains(click.x, click.y, click.w, click.h, mouseX, mouseY)) {
                        playClick();
                        click.action.run();
                        return true;
                    }
                }
            }
            return true;
        }

        if (this.ctxOpen) {
            if (button == 0) {
                for (UiClick click : this.customClicks) {
                    if (ProgressionUi.contains(click.x, click.y, click.w, click.h, mouseX, mouseY)) {
                        playClick();
                        click.action.run();
                        return true;
                    }
                }
            }
            this.ctxOpen = false;
            return true;
        }

        if (button == 0) {
            for (UiClick click : this.customClicks) {
                if (ProgressionUi.contains(click.x, click.y, click.w, click.h, mouseX, mouseY)) {
                    playClick();
                    click.action.run();
                    return true;
                }
            }
        }

        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        if (ProgressionUi.contains(this.canvasX, this.canvasY, this.canvasW, this.canvasH, mouseX, mouseY)) {
            TreeNode hit = findNodeAt(mouseX, mouseY);
            if (this.editMode && this.activeTab == Tab.ACTIVE) {
                if (button == 1) {
                    playClick();
                    openContextMenu((int) mouseX, (int) mouseY, hit);
                    return true;
                }
                if (button == 0 && hit != null && hit.kind() == NodeKind.ACTIVE_SKILL && hit.activeSkill() != null) {
                    ResourceLocation hitId = hit.activeSkill().id();
                    if (this.incompatibleSourceSkillId != null && this.editDraft != null) {
                        playClick();
                        this.editDraft.toggleIncompatiblePair(this.incompatibleSourceSkillId, hitId);
                        this.incompatibleSourceSkillId = null;
                        return true;
                    }
                    if (this.linkingChildSkillId != null) {
                        playClick();
                        toggleDependency(this.linkingChildSkillId, hitId);
                        this.linkingChildSkillId = null;
                        return true;
                    }
                    if (Screen.hasShiftDown() && getSelectedNode() != null
                        && getSelectedNode().kind() == NodeKind.ACTIVE_SKILL
                        && getSelectedNode().activeSkill() != null) {
                        playClick();
                        toggleDependency(getSelectedNode().activeSkill().id(), hitId);
                        return true;
                    }
                    this.draggingSkillId = hitId;
                    this.selectedNodeId = hit.nodeId();
                    this.totalDragDistance = 0.0;
                    return true;
                }
            }
            if (button == 0) {
                this.draggingCanvas = true;
                this.totalDragDistance = 0.0;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.pickerOpen) {
            return true;
        }
        if (this.draggingSkillId != null && button == 0 && this.editMode && this.editDraft != null) {
            this.totalDragDistance += Math.hypot(dragX, dragY);
            float wx = ProgressionTreeLayout.snapToGrid(screenToWorldX(mouseX));
            float wy = ProgressionTreeLayout.snapToGrid(screenToWorldY(mouseY));
            ActiveNodeLayout old = this.editDraft.getActiveTreeLayoutView().get(this.draggingSkillId);
            if (old != null) {
                this.editDraft.putActiveNode(this.draggingSkillId, new ActiveNodeLayout(wx, wy, old.dependencies()));
                rebuildGraphAndSelection();
            }
            return true;
        }
        if (this.draggingCanvas && button == 0) {
            this.totalDragDistance += Math.hypot(dragX, dragY);
            clampAndSetPan(this.panX + (float) dragX / this.zoom, this.panY + (float) dragY / this.zoom);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    private float screenToWorldX(double mouseX) {
        float centerX = this.canvasX + this.canvasW * 0.5f + this.panX * this.zoom;
        return (float) ((mouseX - centerX) / this.zoom);
    }

    private float screenToWorldY(double mouseY) {
        float centerY = this.canvasY + this.canvasH * 0.5f + this.panY * this.zoom;
        return (float) ((mouseY - centerY) / this.zoom);
    }

    private void clampAndSetPan(float targetX, float targetY) {
        float minX = 0.0f;
        float maxX = 0.0f;
        float minY = 0.0f;
        float maxY = 0.0f;
        for (TreeNode node : this.currentGraph.nodes()) {
            minX = Math.min(minX, node.x());
            maxX = Math.max(maxX, node.x());
            minY = Math.min(minY, node.y());
            maxY = Math.max(maxY, node.y());
        }
        float loX = Math.min(-420.0f, -maxX - 90.0f);
        float hiX = Math.max(420.0f, -minX + 90.0f);
        float loY = Math.min(-420.0f, -maxY - 90.0f);
        float hiY = Math.max(420.0f, -minY + 90.0f);
        this.panX = Math.max(loX, Math.min(hiX, targetX));
        this.panY = Math.max(loY, Math.min(hiY, targetY));
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && this.draggingSkillId != null) {
            this.draggingSkillId = null;
            playClick();
            return true;
        }
        if (button == 0 && this.draggingCanvas) {
            this.draggingCanvas = false;
            if (this.totalDragDistance < 5.0
                && ProgressionUi.contains(this.canvasX, this.canvasY, this.canvasW, this.canvasH, mouseX, mouseY)) {
                TreeNode clicked = findNodeAt(mouseX, mouseY);
                if (clicked != null && clicked.selectable()) {
                    playClick();
                    this.selectedNodeId = clicked.nodeId();
                    this.pendingAdvanceStat = null;
                    this.descScroll = 0;
                    syncInspectorButtons();
                    return true;
                } else if (clicked != null && clicked.kind() == NodeKind.CATEGORY_HUB && clicked.passiveStat() != null) {
                    String nextStepId = findNextPassiveStepId(clicked.passiveStat(), activeConfig());
                    if (nextStepId != null) {
                        playClick();
                        this.selectedNodeId = nextStepId;
                        this.pendingAdvanceStat = null;
                        this.descScroll = 0;
                        syncInspectorButtons();
                        return true;
                    }
                } else {
                    // Clicking empty canvas closes floating inspector like FTB Quests
                    this.selectedNodeId = null;
                    this.linkingChildSkillId = null;
                    this.incompatibleSourceSkillId = null;
                }
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private TreeNode findNodeAt(double mouseX, double mouseY) {
        float centerX = this.canvasX + this.canvasW * 0.5f + this.panX * this.zoom;
        float centerY = this.canvasY + this.canvasH * 0.5f + this.panY * this.zoom;
        for (int i = this.currentGraph.nodes().size() - 1; i >= 0; i--) {
            TreeNode node = this.currentGraph.nodes().get(i);
            float nx = centerX + node.x() * this.zoom;
            float ny = centerY + node.y() * this.zoom;
            int half = Math.max(8, Math.round(node.size() * 0.5f * this.zoom));
            if (ProgressionUi.contains(Math.round(nx) - half, Math.round(ny) - half, half * 2, half * 2, mouseX, mouseY)) {
                return node;
            }
        }
        return null;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.pickerOpen) {
            this.pickerScroll = Math.max(0, this.pickerScroll - (int) (scrollY * 18));
            return true;
        }
        if (getSelectedNode() != null
            && ProgressionUi.contains(this.inspX, this.inspY, FLOATING_INSP_W, this.inspH, mouseX, mouseY)) {
            this.descScroll = Math.max(0, this.descScroll - (int) (scrollY * 14));
            return true;
        }
        if (ProgressionUi.contains(this.canvasX, this.canvasY, this.canvasW, this.canvasH, mouseX, mouseY)) {
            float factor = scrollY > 0 ? 1.12f : 0.89f;
            this.zoom = Math.max(0.55f, Math.min(1.50f, this.zoom * factor));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.pickerOpen) {
            if (keyCode == 256) {
                closeSkillPicker();
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (this.ctxOpen && keyCode == 256) {
            this.ctxOpen = false;
            return true;
        }
        if (getSelectedNode() != null && keyCode == 256) {
            this.selectedNodeId = null;
            this.linkingChildSkillId = null;
            this.incompatibleSourceSkillId = null;
            return true;
        }
        Minecraft mc = this.minecraft;
        if (mc != null && (mc.options.keyInventory.matches(keyCode, scanCode)
            || InventoryTabsHandler.OPEN_PROGRESSION_KEY.matches(keyCode, scanCode))) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void playClick() {
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
