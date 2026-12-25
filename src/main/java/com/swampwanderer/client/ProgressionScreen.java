package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.swampwanderer.client.ProgressionTreeLayout.NodeKind;
import com.swampwanderer.client.ProgressionTreeLayout.TreeGraph;
import com.swampwanderer.client.ProgressionTreeLayout.TreeNode;
import com.swampwanderer.compat.EpicFightSkillBridge;
import com.swampwanderer.compat.EpicFightSkillBridge.ActiveSkillView;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.progression.PassiveStat;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveNodeLayout;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionConfig.PassiveRule;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import com.swampwanderer.progression.ProgressionNetwork;
import com.swampwanderer.progression.ProgressionNetwork.ActiveSkillActionPayload;
import com.swampwanderer.progression.ProgressionNetwork.EquipBuiltInSpellPayload;
import com.swampwanderer.progression.ProgressionNetwork.SaveDevConfigPayload;
import com.swampwanderer.classes.ClassConfig;
import com.swampwanderer.classes.ClassConfigManager;
import com.swampwanderer.classes.ClassPerk;
import com.swampwanderer.classes.ClassRules;
import com.swampwanderer.classes.ClassStatCalculator;
import com.swampwanderer.classes.ClassType;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.classes.SubclassType;
import com.swampwanderer.progression.ProgressionNetwork.SwitchClassSlotPayload;
import com.swampwanderer.progression.ProgressionNetwork.UpgradeClassPerkPayload;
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
        ACTIVE,
        MAGIC,
        SPECIALIZATION
    }

    private static final int TOP_BAR_H = 24;
    private static final int RAIL_W = 22;
    private static final int DRAWER_W = 104;
    private static final int FLOATING_INSP_W = 178;
    private static final String[] FILTER_KEYS = {"all", "dodge", "guard", "mover", "identity"};
    private static final int[] FILTER_COLORS = {0xFF9EA4B3, 0xFF53C9A3, 0xFF6B9EFF, 0xFFF0B44E, 0xFFC76BFF};
    private static final String[] MAGIC_FILTER_KEYS = {"all", "attack", "defense", "summon", "control", "utility"};
    private static final int[] MAGIC_FILTER_COLORS = {0xFF9EA4B3, 0xFFE06D53, 0xFF56C296, 0xFFB07CE8, 0xFFE6BA5C, 0xFF5AA9E6};

    private record UiClick(int x, int y, int w, int h, Runnable action) {}
    private record HoverHint(int x, int y, int w, int h, List<FormattedCharSequence> lines) {
        HoverHint(int x, int y, int w, int h, Component text) {
            this(x, y, w, h, List.of(text.getVisualOrderText()));
        }
    }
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
    private int magicGridScroll = 0;
    private ResourceLocation lastClickedMagicId = null;
    private long lastClickedMagicMs = 0L;
    private String selectedClassTreeId = "overview";
    private byte editingClassSlot = -1;
    private ThemedButton dodgeStyleButton;

    private List<ActiveSkillView> cachedSkills = List.of();
    private Map<ResourceLocation, ActiveSkillView> skillsById = Map.of();
    private List<MagicSpellView> cachedMagicSpells = List.of();
    private Map<ResourceLocation, MagicSpellView> magicById = Map.of();
    private TreeGraph currentGraph = new TreeGraph(List.of(), Map.of());
    private final List<UiClick> customClicks = new ArrayList<>();
    private final List<UiClick> customRightClicks = new ArrayList<>();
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

        this.cachedMagicSpells = IronsSpellbooksCompat.listMagicSpells();
        Map<ResourceLocation, MagicSpellView> mById = new HashMap<>();
        for (MagicSpellView spell : this.cachedMagicSpells) {
            mById.put(spell.id(), spell);
        }
        this.magicById = Map.copyOf(mById);

        rebuildGraphAndSelection();
        resetCameraForTab();
        populateWidgets();
    }

    private boolean isTreeTab() {
        return this.activeTab == Tab.ACTIVE || this.activeTab == Tab.MAGIC;
    }

    private boolean isEditableNode(TreeNode node) {
        return node != null && (
            (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null)
            || (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null)
        );
    }

    private ResourceLocation nodeEntryId(TreeNode node) {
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

    private String[] activeFilterKeys() {
        return this.activeTab == Tab.MAGIC ? MAGIC_FILTER_KEYS : FILTER_KEYS;
    }

    private int[] activeFilterColors() {
        return this.activeTab == Tab.MAGIC ? MAGIC_FILTER_COLORS : FILTER_COLORS;
    }

    private String activeFilterLocPrefix() {
        return this.activeTab == Tab.MAGIC ? "magic_role.swampwanderer." : "filter.swampwanderer.";
    }

    private ActiveRule getRuleForTab(ProgressionConfig cfg, ResourceLocation id) {
        return this.activeTab == Tab.MAGIC ? cfg.getMagicRule(id) : cfg.getActiveRule(id);
    }

    private void setRuleForTab(ProgressionConfig cfg, ResourceLocation id, ActiveRule rule) {
        if (this.activeTab == Tab.MAGIC) {
            cfg.setMagicRule(id, rule);
        } else {
            cfg.setActiveRule(id, rule);
        }
    }

    private Map<ResourceLocation, ActiveNodeLayout> getLayoutViewForTab(ProgressionConfig cfg) {
        return this.activeTab == Tab.MAGIC ? cfg.getMagicTreeLayoutView() : cfg.getActiveTreeLayoutView();
    }

    private void setLayoutForTab(ProgressionConfig cfg, Map<ResourceLocation, ActiveNodeLayout> layout) {
        if (this.activeTab == Tab.MAGIC) {
            cfg.setMagicTreeLayout(layout);
            cfg.setCustomMagicTreeEnabled(true);
        } else {
            cfg.setActiveTreeLayout(layout);
            cfg.setCustomActiveTreeEnabled(true);
        }
    }

    private void putNodeForTab(ProgressionConfig cfg, ResourceLocation id, ActiveNodeLayout node) {
        if (this.activeTab == Tab.MAGIC) {
            cfg.putMagicNode(id, node);
        } else {
            cfg.putActiveNode(id, node);
        }
    }

    private void removeNodeForTab(ProgressionConfig cfg, ResourceLocation id) {
        if (this.activeTab == Tab.MAGIC) {
            cfg.removeMagicNode(id);
        } else {
            cfg.removeActiveNode(id);
        }
    }

    private Map<ResourceLocation, ActiveNodeLayout> exportDefaultLayoutForTab(ProgressionConfig cfg) {
        return this.activeTab == Tab.MAGIC
            ? ProgressionTreeLayout.exportDefaultMagicLayout(this.cachedMagicSpells, cfg)
            : ProgressionTreeLayout.exportDefaultActiveLayout(this.cachedSkills, cfg);
    }

    private String entryNodeIdForTab(ResourceLocation id) {
        return this.activeTab == Tab.MAGIC
            ? ProgressionTreeLayout.magicSpellNodeId(id)
            : ProgressionTreeLayout.activeSkillNodeId(id);
    }

    private void updateLayoutBounds() {
        this.canvasX = RAIL_W + 1;
        this.canvasY = TOP_BAR_H + (this.editMode && isTreeTab() ? 21 : 1);
        int specReserve = this.activeTab == Tab.SPECIALIZATION ? 54 : 0;
        this.canvasW = Math.max(120, this.width - (RAIL_W * 2) - 2 - specReserve);
        this.canvasH = Math.max(100, this.height - this.canvasY);

        this.inspX = this.canvasX + this.canvasW - FLOATING_INSP_W - 6;
        this.inspY = this.canvasY + 6;
        this.inspH = Math.min(this.editMode ? 248 : 206, this.canvasH - 14);
        if (this.activeTab == Tab.MAGIC && !this.editMode) {
            int leftW = Math.min(220, Math.max(150, (int) (this.canvasW * 0.42f)));
            int rightX = this.canvasX + 6 + leftW + 8;
            this.inspX = rightX;
            this.inspY = this.canvasY + 6;
            this.inspH = Math.max(120, this.canvasH - 12);
        }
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
        this.magicGridScroll = 0;
        this.selectedClassTreeId = "overview";
        this.editingClassSlot = -1;
        updateLayoutBounds();
        rebuildGraphAndSelection();
        resetCameraForTab();
        populateWidgets();
    }

    private void toggleEditMode() {
        if (!isTreeTab()) {
            return;
        }
        if (!this.editMode) {
            this.editDraft = ProgressionClientState.getConfig().copy();
            boolean customEnabled = this.activeTab == Tab.MAGIC
                ? this.editDraft.isCustomMagicTreeEnabled()
                : this.editDraft.isCustomActiveTreeEnabled();
            if (!customEnabled) {
                setLayoutForTab(this.editDraft, exportDefaultLayoutForTab(this.editDraft));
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
        this.currentGraph = switch (this.activeTab) {
            case PASSIVE -> ProgressionTreeLayout.buildPassiveTree(config);
            case ACTIVE -> ProgressionTreeLayout.buildActiveTree(this.cachedSkills, config);
            case MAGIC -> ProgressionTreeLayout.buildMagicTree(this.cachedMagicSpells, config);
            case SPECIALIZATION -> ProgressionTreeLayout.buildClassPerkTree(this.selectedClassTreeId);
        };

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
            if (this.activeTab == Tab.ACTIVE && !this.currentGraph.nodes().isEmpty()) {
                float sumX = 0.0f;
                float sumY = 0.0f;
                for (TreeNode n : this.currentGraph.nodes()) {
                    sumX += n.x();
                    sumY += n.y();
                }
                this.panX = -(sumX / this.currentGraph.nodes().size());
                this.panY = -(sumY / this.currentGraph.nodes().size());
                this.zoom = 1.0f;
                return;
            }
            this.panX = 0.0f;
            this.panY = 0.0f;
            this.zoom = 0.90f;
            return;
        }
        float sumX = 0.0f;
        float sumY = 0.0f;
        int count = 0;
        for (TreeNode node : this.currentGraph.nodes()) {
            boolean matches = (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null
                && this.focusCategory.equals(node.activeSkill().categoryKey()))
                || (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null
                && this.focusCategory.equals(node.magicSpell().roleKey()));
            if (matches) {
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
            () -> 0, () -> 0, 4, 2, 62, 20,
            ProgressionLocalization.tr("tab.swampwanderer.inventory"), false, InventoryThemeConfig.border(),
            () -> {
                InventoryTabsHandler.setCraftingMode(false);
                if (this.minecraft != null && this.minecraft.player != null) {
                    this.minecraft.setScreen(new InventoryScreen(this.minecraft.player));
                }
            }
        ));
        addRenderableWidget(new InventoryTabWidget(
            () -> 0, () -> 0, 68, 2, 66, 20,
            ProgressionLocalization.tr("tab.swampwanderer.crafting"), false, InventoryThemeConfig.accent(),
            () -> {
                InventoryTabsHandler.setCraftingMode(true);
                if (this.minecraft != null && this.minecraft.player != null) {
                    this.minecraft.setScreen(new InventoryScreen(this.minecraft.player));
                }
            }
        ));
        addRenderableWidget(new InventoryTabWidget(
            () -> 0, () -> 0, 136, 2, 74, 20,
            ProgressionLocalization.tr("tab.swampwanderer.progression_short"), true, InventoryThemeConfig.accent(),
            () -> {}
        ));

        Player player = this.minecraft != null ? this.minecraft.player : null;
        boolean canEdit = ProgressionNetwork.canUseDevMenu(player);
        int rx = this.width - 20;
        addRenderableWidget(new ThemedButton(
            rx, 4, 16, 16, Component.literal("✕"), btn -> this.onClose()
        ));

        if (canEdit) {
            rx -= 40;
            ThemedButton devBtn = new ThemedButton(
                rx, 4, 38, 16,
                Component.literal("⚙ ").append(ProgressionLocalization.tr("button.swampwanderer.dev")),
                btn -> {
                    if (this.minecraft != null) {
                        this.minecraft.setScreen(new ProgressionDevScreen(this.activeTab));
                    }
                }
            );
            devBtn.setTooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.dev_btn")));
            addRenderableWidget(devBtn);
        }

        rx -= 52;
        ThemedButton centerBtn = new ThemedButton(
            rx, 4, 50, 16,
            Component.literal("⌖ ").append(ProgressionLocalization.tr("button.swampwanderer.center")),
            btn -> {
                this.focusCategory = "all";
                resetCameraForTab();
            }
        );
        centerBtn.setTooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.center")));
        addRenderableWidget(centerBtn);

        if (this.editMode && isTreeTab()) {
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
            if (this.activeTab == Tab.ACTIVE) {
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
            }
            addRenderableWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.auto_layout"),
                btn -> {
                    setLayoutForTab(this.editDraft, exportDefaultLayoutForTab(this.editDraft));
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
                    setLayoutForTab(this.editDraft, Map.of());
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

        this.dodgeStyleButton = new ThemedButton(
            RAIL_W + 6,
            TOP_BAR_H + 24,
            168,
            16,
            Component.literal("Ухилення"),
            btn -> PacketDistributor.sendToServer(
                new ProgressionNetwork.SetDodgeStylePayload(!ProgressionClientState.isMulticlassEnderstep())
            )
        );
        this.dodgeStyleButton.setTooltip(Tooltip.create(Component.literal(
            "Перемкнути тип ухилення для мультикласу:\n• Степ/Кувирок (2 етапи, витрачає стаміну)\n• Ендерстеп (1 натискання, витрачає ману)"
        )));
        this.dodgeStyleButton.visible = false;
        addRenderableWidget(this.dodgeStyleButton);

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
        if (this.editMode && isTreeTab()) {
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
        } else if (isTreeTab()) {
            int inspW = (this.activeTab == Tab.MAGIC && !this.editMode)
                ? Math.max(150, this.canvasX + this.canvasW - this.inspX - 6)
                : FLOATING_INSP_W;
            int btnW = (this.activeTab == Tab.MAGIC && !this.editMode) ? Math.max(70, (inspW - 18) / 2) : bw;
            if (this.activeTab == Tab.MAGIC && !this.editMode) {
                this.upgradeButton = addRenderableWidget(new ThemedButton(bx, this.inspY + this.inspH - 32, btnW, 18, Component.literal("..."), btn -> onInspectorUpgrade()));
                this.equipButton = addRenderableWidget(new ThemedButton(bx + btnW + 6, this.inspY + this.inspH - 32, btnW, 18, Component.literal("..."), btn -> onInspectorEquip()));
            } else {
                this.upgradeButton = addRenderableWidget(new ThemedButton(bx, this.inspY + this.inspH - 42, bw, 17, Component.literal("..."), btn -> onInspectorUpgrade()));
                this.equipButton = addRenderableWidget(new ThemedButton(bx, this.inspY + this.inspH - 22, bw, 17, Component.literal("..."), btn -> onInspectorEquip()));
            }
        } else {
            this.upgradeButton = addRenderableWidget(new ThemedButton(bx, this.inspY + this.inspH - 24, bw, 18, Component.literal("..."), btn -> onInspectorUpgrade()));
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
        if (isEditableNode(hitNode) && this.editDraft != null) {
            ResourceLocation id = nodeEntryId(hitNode);
            this.selectedNodeId = hitNode.nodeId();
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
            if (this.activeTab == Tab.ACTIVE) {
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
            if (this.activeTab == Tab.ACTIVE) {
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
                    rebuildGraphAndSelection();
                }
            ));
            this.ctxEntries.add(new CtxEntry(
                ProgressionLocalization.tr("button.swampwanderer.clear_tree"), 0xFFE06C6C,
                () -> {
                    setLayoutForTab(this.editDraft, Map.of());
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
        if (!isEditableNode(selected)) {
            return;
        }
        ResourceLocation id = nodeEntryId(selected);
        this.incompatibleSourceSkillId = null;
        this.linkingChildSkillId = id.equals(this.linkingChildSkillId) ? null : id;
    }

    private void removeSelectedFromCustomTree() {
        TreeNode selected = getSelectedNode();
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
        this.selectedNodeId = null;
        rebuildGraphAndSelection();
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
        rebuildGraphAndSelection();
    }

    private boolean wouldCreateCycle(ResourceLocation childId, ResourceLocation candidateParentId) {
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
        } else if (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null) {
            PacketDistributor.sendToServer(new ActiveSkillActionPayload(
                node.magicSpell().id(), ActiveSkillActionPayload.ACTION_UPGRADE_MAGIC
            ));
        } else if (node.kind() == NodeKind.SPEC_BASE || node.kind() == NodeKind.SPEC_SUB) {
            // Equipping is performed only by selecting a class slot on the right panel first.
            return;
        } else if (node.kind() == NodeKind.SPEC_PERK) {
            ClassPerk perk = ProgressionTreeLayout.specPerk(node);
            if (perk != null && perk.isImplementedInCurrentStage()) {
                int rank = ProgressionClientState.getClassData().getPerkRank(perk.id());
                ClassConfig cfg = ClassConfigManager.get();
                if (rank < perk.maxRank()
                    && ProgressionClientState.getRpgLevel() >= perk.requiredLevel()
                    && ProgressionClientState.getSkillPoints() >= perk.pointCost(cfg)) {
                    PacketDistributor.sendToServer(new UpgradeClassPerkPayload(perk.id()));
                }
            }
        }
    }

    private void onInspectorEquip() {
        TreeNode node = getSelectedNode();
        if (node == null) {
            return;
        }
        if (node.kind() == NodeKind.SPEC_BASE || node.kind() == NodeKind.SPEC_SUB || node.kind() == NodeKind.SPEC_PERK) {
            return;
        }
        if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            boolean equipped = ProgressionClientState.isSkillEquipped(node.activeSkill().id());
            PacketDistributor.sendToServer(new ActiveSkillActionPayload(
                node.activeSkill().id(),
                equipped ? ActiveSkillActionPayload.ACTION_UNEQUIP : ActiveSkillActionPayload.ACTION_EQUIP
            ));
        } else if (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null) {
            ResourceLocation spellId = node.magicSpell().id();
            int existingSlot = ProgressionClientState.findSpellSlot(spellId);
            if (existingSlot >= 0) {
                PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(existingSlot, EquipBuiltInSpellPayload.EMPTY_ID));
            } else {
                PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(-1, spellId));
            }
        }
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
        this.customRightClicks.clear();
        this.hoverHints.clear();
        rebuildGraphAndSelection();
        syncInspectorButtons();

        super.render(g, mouseX, mouseY, partialTick);
        renderTopBarInfo(g);
        TreeNode hoveredNode = null;
        if (this.activeTab == Tab.MAGIC && !this.editMode) {
            renderWitcherMagicScreen(g, mouseX, mouseY);
        } else {
            hoveredNode = renderTreeCanvas(g, mouseX, mouseY);
            if (this.activeTab == Tab.SPECIALIZATION) {
                renderClassModeOverlay(g, mouseX, mouseY);
                renderSpecializationSlots(g, mouseX, mouseY);
            }
        }
        renderRailsAndDrawer(g, mouseX, mouseY);

        if (!this.pickerOpen && getSelectedNode() != null && !(this.activeTab == Tab.MAGIC && !this.editMode)) {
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

    private boolean isNodeEligibleForSlot(TreeNode node, byte slot) {
        if (node == null || slot < 0) {
            return false;
        }
        if (slot == SwitchClassSlotPayload.SLOT_CENTER) {
            return node.kind() == NodeKind.SPEC_BASE && ProgressionTreeLayout.specBase(node) != null;
        }
        if (node.kind() != NodeKind.SPEC_SUB) {
            return false;
        }
        SubclassType sub = ProgressionTreeLayout.specSubclass(node);
        if (sub == null) {
            return false;
        }
        return slot == SwitchClassSlotPayload.SLOT_WARRIOR ? sub.isWarriorGroup() : sub.isMageGroup();
    }

    private void renderClassModeOverlay(GuiGraphics g, int mouseX, int mouseY) {
        int ox = this.canvasX + 6;
        int oy = this.canvasY + 6;
        int h = 16;

        if (!"overview".equals(this.selectedClassTreeId)) {
            String lbl = "← До класів";
            int w = Math.max(76, this.font.width(lbl) + 12);
            boolean hov = ProgressionUi.contains(ox, oy, w, h, mouseX, mouseY);
            int bg = hov ? InventoryThemeConfig.buttonTop(true, false) : InventoryThemeConfig.buttonBottom(false, false);
            int border = hov ? InventoryThemeConfig.accent() : InventoryThemeConfig.border();
            g.fill(ox, oy, ox + w, oy + h, bg);
            g.fill(ox, oy, ox + w, oy + 1, border);
            g.fill(ox, oy + h - 1, ox + w, oy + h, border);
            g.fill(ox, oy, ox + 1, oy + h, border);
            g.fill(ox + w - 1, oy, ox + w, oy + h, border);
            g.drawString(this.font, lbl, ox + (w - this.font.width(lbl)) / 2, oy + 4, hov ? InventoryThemeConfig.accent() : InventoryThemeConfig.text());
            this.customClicks.add(new UiClick(ox, oy, w, h, () -> {
                this.selectedClassTreeId = "overview";
                this.selectedNodeId = null;
                this.panX = 0.0f;
                this.panY = 0.0f;
                this.descScroll = 0;
                rebuildGraphAndSelection();
                syncInspectorButtons();
            }));
            return;
        }

        if (this.editingClassSlot != -1) {
            String lbl = switch (this.editingClassSlot) {
                case SwitchClassSlotPayload.SLOT_CENTER -> "Оберіть клас для центру (ПКМ — скас.)";
                case SwitchClassSlotPayload.SLOT_WARRIOR -> "Оберіть підклас Воїна (ПКМ — скас.)";
                case SwitchClassSlotPayload.SLOT_MAGE -> "Оберіть підклас Мага (ПКМ — скас.)";
                default -> "Оберіть клас";
            };
            int maxW = Math.max(120, this.canvasW - 12);
            int w = Math.min(maxW, this.font.width(lbl) + 12);
            String shown = this.font.width(lbl) > w - 8 ? this.font.plainSubstrByWidth(lbl, w - 8) : lbl;
            g.fill(ox, oy, ox + w, oy + h, InventoryThemeConfig.panelTop());
            int border = InventoryThemeConfig.accent();
            g.fill(ox, oy, ox + w, oy + 1, border);
            g.fill(ox, oy + h - 1, ox + w, oy + h, border);
            g.fill(ox, oy, ox + 1, oy + h, border);
            g.fill(ox + w - 1, oy, ox + w, oy + h, border);
            g.drawString(this.font, shown, ox + 6, oy + 4, InventoryThemeConfig.accent());
            this.customClicks.add(new UiClick(ox, oy, w, h, () -> {
                this.editingClassSlot = -1;
            }));
        }
    }

    private void renderSpecializationSlots(GuiGraphics g, int mouseX, int mouseY) {
        PlayerClassData cd = ProgressionClientState.getClassData();
        ClassType curBase = cd.getCenterClass();
        SubclassType storedMage = cd.getStoredMageSubclass();
        SubclassType storedWar = cd.getStoredWarriorSubclass();
        boolean mageLocked = cd.isMageSlotLocked();
        boolean warLocked = cd.isWarriorSlotLocked();
        boolean isMulticlass = curBase != null && curBase.isMulticlass();

        int panelW = 54;
        int px = this.width - RAIL_W - panelW;
        int py = this.canvasY;
        int panelH = this.height - py;

        g.fill(px, py, px + panelW, py + panelH, InventoryThemeConfig.panelBottom());
        g.fill(px, py, px + 1, py + panelH, InventoryThemeConfig.border());

        int slotSize = 32;
        int radius = slotSize / 2;
        int cx = px + panelW / 2;
        int sx = cx - radius;

        int topPad = 24;
        int botPad = 24;
        int cy1 = py + topPad;
        int cy2 = py + panelH - botPad;
        int cyMid = (cy1 + cy2) / 2;

        int sy1 = cy1 - radius;
        int syMid = cyMid - radius;
        int sy2 = cy2 - radius;

        int topLineCol = !warLocked ? InventoryThemeConfig.accentSoft(0xCC) : InventoryThemeConfig.border();
        int botLineCol = !mageLocked ? InventoryThemeConfig.accentSoft(0xCC) : InventoryThemeConfig.border();
        g.fill(cx - 1, cy1 + radius + 2, cx + 1, cyMid - radius - 2, topLineCol);
        g.fill(cx - 1, cyMid + radius + 2, cx + 1, cy2 - radius - 2, botLineCol);

        // Top slot: Warrior subclass (keeps stored subclass even when locked!)
        renderSpecEquipSlot(
            g, sx, sy1, slotSize,
            storedWar != null ? ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/spec_sub_" + storedWar.id() + ".png") : null,
            storedWar != null && !warLocked ? InventoryThemeConfig.hpText() : InventoryThemeConfig.border(),
            warLocked && storedWar != null ? "🔒" : "",
            warLocked,
            this.editingClassSlot == SwitchClassSlotPayload.SLOT_WARRIOR,
            warLocked
                ? Component.literal("Слот Воїна (заблоковано)\n" + (storedWar != null ? "Збережено: " + storedWar.displayName() + " (неактивний)" : "Оберіть Воїна / Мультиклас"))
                : (storedWar != null
                    ? Component.literal("Воїн: " + storedWar.displayName() + "\nЛКМ: обрати слот для вставки • ПКМ: зняти")
                    : Component.literal("Слот підкласу Воїна\nЛКМ: обрати слот для вставки")),
            mouseX, mouseY,
            () -> {
                if (!warLocked) {
                    this.editingClassSlot = this.editingClassSlot == SwitchClassSlotPayload.SLOT_WARRIOR
                        ? -1 : SwitchClassSlotPayload.SLOT_WARRIOR;
                    this.selectedClassTreeId = "overview";
                    this.selectedNodeId = null;
                    this.panX = 0.0f;
                    this.panY = 0.0f;
                    this.descScroll = 0;
                    rebuildGraphAndSelection();
                    syncInspectorButtons();
                }
            },
            () -> {
                if (storedWar != null && !warLocked) {
                    this.editingClassSlot = -1;
                    PacketDistributor.sendToServer(new SwitchClassSlotPayload(SwitchClassSlotPayload.SLOT_WARRIOR, ""));
                }
            }
        );

        // Center slot: Base class / Multiclass
        renderSpecEquipSlot(
            g, sx, syMid, slotSize,
            curBase != null ? ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/spec_base_" + curBase.id() + ".png") : null,
            curBase != null ? InventoryThemeConfig.accent() : InventoryThemeConfig.border(),
            "",
            false,
            this.editingClassSlot == SwitchClassSlotPayload.SLOT_CENTER,
            curBase != null
                ? Component.literal((isMulticlass ? "Мультиклас: " : "Клас: ") + curBase.displayName() + "\nЛКМ: обрати слот для вставки • ПКМ: зняти")
                : Component.literal("Центральний слот\nЛКМ: обрати слот для вставки"),
            mouseX, mouseY,
            () -> {
                this.editingClassSlot = this.editingClassSlot == SwitchClassSlotPayload.SLOT_CENTER
                    ? -1 : SwitchClassSlotPayload.SLOT_CENTER;
                this.selectedClassTreeId = "overview";
                this.selectedNodeId = null;
                this.panX = 0.0f;
                this.panY = 0.0f;
                this.descScroll = 0;
                rebuildGraphAndSelection();
                syncInspectorButtons();
            },
            () -> {
                if (curBase != null) {
                    this.editingClassSlot = -1;
                    PacketDistributor.sendToServer(new SwitchClassSlotPayload(SwitchClassSlotPayload.SLOT_CENTER, ""));
                }
            }
        );

        // Bottom slot: Mage subclass (keeps stored subclass even when locked!)
        renderSpecEquipSlot(
            g, sx, sy2, slotSize,
            storedMage != null ? ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/spec_sub_" + storedMage.id() + ".png") : null,
            storedMage != null && !mageLocked ? InventoryThemeConfig.manaText() : InventoryThemeConfig.border(),
            mageLocked && storedMage != null ? "🔒" : "",
            mageLocked,
            this.editingClassSlot == SwitchClassSlotPayload.SLOT_MAGE,
            mageLocked
                ? Component.literal("Слот Мага (заблоковано)\n" + (storedMage != null ? "Збережено: " + storedMage.displayName() + " (неактивний)" : "Оберіть Мага / Мультиклас"))
                : (storedMage != null
                    ? Component.literal("Маг: " + storedMage.displayName() + "\nЛКМ: обрати слот для вставки • ПКМ: зняти")
                    : Component.literal("Слот підкласу Мага\nЛКМ: обрати слот для вставки")),
            mouseX, mouseY,
            () -> {
                if (!mageLocked) {
                    this.editingClassSlot = this.editingClassSlot == SwitchClassSlotPayload.SLOT_MAGE
                        ? -1 : SwitchClassSlotPayload.SLOT_MAGE;
                    this.selectedClassTreeId = "overview";
                    this.selectedNodeId = null;
                    this.panX = 0.0f;
                    this.panY = 0.0f;
                    this.descScroll = 0;
                    rebuildGraphAndSelection();
                    syncInspectorButtons();
                }
            },
            () -> {
                if (storedMage != null && !mageLocked) {
                    this.editingClassSlot = -1;
                    PacketDistributor.sendToServer(new SwitchClassSlotPayload(SwitchClassSlotPayload.SLOT_MAGE, ""));
                }
            }
        );
    }

    private void renderSpecEquipSlot(
        GuiGraphics g, int x, int y, int size,
        ResourceLocation tex, int borderColor, String rankLabel, boolean locked, boolean slotSelected,
        Component tip, int mouseX, int mouseY,
        Runnable onLeft, Runnable onRight
    ) {
        int cx = x + size / 2;
        int cy = y + size / 2;
        int radius = size / 2;
        boolean hovered = ProgressionUi.contains(x, y, size, size, mouseX, mouseY);
        int ringCol = locked ? InventoryThemeConfig.disabledBorder()
            : ((slotSelected || hovered) ? InventoryThemeConfig.accent() : borderColor);
        if (slotSelected && !locked) {
            drawCircleRing(g, cx, cy, radius + 4, 1.5f, InventoryThemeConfig.accentSoft(0x99));
            drawCircleRing(g, cx, cy, radius + 2, 1.3f, InventoryThemeConfig.accent());
        } else if (hovered && !locked) {
            drawCircleRing(g, cx, cy, radius + 2, 1.0f, InventoryThemeConfig.accentSoft(0x77));
        }
        drawCircleRing(g, cx, cy, radius, 1.4f, ringCol);

        if (tex != null && !locked) {
            int iconSize = Math.round(size * 0.68f);
            g.blit(tex, cx - iconSize / 2, cy - iconSize / 2, iconSize, iconSize, 0.0f, 0.0f, 64, 64, 64, 64);
            if (!rankLabel.isEmpty()) {
                g.drawCenteredString(this.font, rankLabel, cx, y + size + 2, InventoryThemeConfig.textBright());
            }
        } else {
            g.drawCenteredString(this.font, locked ? "🔒" : "+", cx, cy - 4, locked ? InventoryThemeConfig.textDim() : InventoryThemeConfig.text());
        }

        this.hoverHints.add(new HoverHint(x, y, size, size, tip));
        this.customClicks.add(new UiClick(x, y, size, size, onLeft));
        this.customRightClicks.add(new UiClick(x, y, size, size, onRight));
    }

    private boolean renderActiveHoverHint(GuiGraphics g, int mouseX, int mouseY) {
        if (this.chaptersOpen && ProgressionUi.contains(RAIL_W + 1, this.canvasY, DRAWER_W, this.canvasH, mouseX, mouseY)) {
            return false;
        }
        for (int i = this.hoverHints.size() - 1; i >= 0; i--) {
            HoverHint hint = this.hoverHints.get(i);
            if (ProgressionUi.contains(hint.x, hint.y, hint.w, hint.h, mouseX, mouseY)) {
                g.renderTooltip(this.font, hint.lines, mouseX, mouseY);
                return true;
            }
        }
        return false;
    }

    private void renderTopBarInfo(GuiGraphics g) {
        int points = ProgressionClientState.getSkillPoints();
        Component ptsText = ProgressionLocalization.tr("screen.swampwanderer.points.unified", points);
        int w = this.font.width(ptsText);
        Player player = this.minecraft != null ? this.minecraft.player : null;
        boolean canEdit = ProgressionNetwork.canUseDevMenu(player);
        int rightReserve = 24 + 54 + (canEdit ? 42 : 0);
        int badgeX = this.width - rightReserve - w - 10;
        g.fill(badgeX, 5, badgeX + w + 8, 19, InventoryThemeConfig.panelAlt());
        g.fill(badgeX, 5, badgeX + w + 8, 6, InventoryThemeConfig.accent());
        g.drawString(this.font, ptsText, badgeX + 4, 8, InventoryThemeConfig.textBright());

        int rpgLvl = ProgressionClientState.getRpgLevel();
        int rpgXp = ProgressionClientState.getRpgXp();
        int rpgNext = ProgressionClientState.getRpgXpNext();
        Component lvlText = ProgressionLocalization.tr("screen.swampwanderer.rpg_level", rpgLvl, rpgXp, rpgNext);
        int lw = this.font.width(lvlText);
        int lvlX = badgeX - lw - 14;
        if (lvlX > 260) {
            g.fill(lvlX, 5, lvlX + lw + 8, 19, InventoryThemeConfig.xpBarTrack());
            g.fill(lvlX, 5, lvlX + lw + 8, 6, InventoryThemeConfig.xpBarFill());
            float pct = Math.max(0.0f, Math.min(1.0f, (float) rpgXp / Math.max(1, rpgNext)));
            int barW = Math.round((lw + 6) * pct);
            if (barW > 0) {
                g.fill(lvlX + 1, 17, lvlX + 1 + barW, 19, InventoryThemeConfig.xpBarFill());
            }
            g.drawString(this.font, lvlText, lvlX + 4, 8, InventoryThemeConfig.xpText());
        }

        if (this.editMode && isTreeTab()) {
            g.fill(RAIL_W + 1, TOP_BAR_H + 1, this.width - RAIL_W - 1, TOP_BAR_H + 20, InventoryThemeConfig.panelOverlay(0xE6));
            g.fill(RAIL_W + 1, TOP_BAR_H + 20, this.width - RAIL_W - 1, TOP_BAR_H + 21, InventoryThemeConfig.border());
        }
    }

    private void renderRailsAndDrawer(GuiGraphics g, int mouseX, int mouseY) {
        // Left edge FTB Quests chapter toggle arrow
        int arrowY = this.height / 2 - 14;
        boolean hoverArrow = !this.pickerOpen && ProgressionUi.contains(0, arrowY, RAIL_W, 28, mouseX, mouseY);
        g.fill(1, arrowY, RAIL_W - 1, arrowY + 28, hoverArrow ? InventoryThemeConfig.buttonTop(false, true) : InventoryThemeConfig.buttonTop(false, false));
        g.drawCenteredString(this.font, this.chaptersOpen ? "◀" : "▶", RAIL_W / 2, arrowY + 10, InventoryThemeConfig.text());
        this.customClicks.add(new UiClick(0, arrowY, RAIL_W, 28, () -> this.chaptersOpen = !this.chaptersOpen));
        this.hoverHints.add(new HoverHint(0, arrowY, RAIL_W, 28, ProgressionLocalization.tr("tip.swampwanderer.chapters")));

        // Bottom-right FTB Quests Edit Mode Pencil icon (only for Creative/OP on Active/Magic tabs)
        Player player = this.minecraft != null ? this.minecraft.player : null;
        if (isTreeTab() && ProgressionNetwork.canUseDevMenu(player)) {
            int px = this.width - RAIL_W + 3;
            int py = this.height - 20;
            boolean hoverPen = !this.pickerOpen && ProgressionUi.contains(px - 2, py - 2, 18, 18, mouseX, mouseY);
            g.fill(px - 1, py - 1, px + 15, py + 15, this.editMode ? InventoryThemeConfig.buttonTop(true, false) : InventoryThemeConfig.buttonTop(false, hoverPen));
            ProgressionUi.drawFtbPencilIcon(g, px + 2, py + 2, this.editMode);
            this.customClicks.add(new UiClick(px - 2, py - 2, 18, 18, this::toggleEditMode));
            this.hoverHints.add(new HoverHint(px - 2, py - 2, 18, 18, ProgressionLocalization.tr("tip.swampwanderer.pencil")));
        }

        // Collapsible Left Chapters Drawer (FTB Quests style, rendered above 3D tree icons)
        if (!this.chaptersOpen) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 400.0F);
        int dx = RAIL_W + 1;
        int dy = this.canvasY;
        int dh = this.canvasH;
        g.fill(dx, dy, dx + DRAWER_W, dy + dh, InventoryThemeConfig.panelBottom());
        g.fill(dx + DRAWER_W - 1, dy, dx + DRAWER_W, dy + dh, InventoryThemeConfig.border());
        g.fill(dx, dy, dx + DRAWER_W, dy + 15, InventoryThemeConfig.headerTop());
        g.fill(dx, dy + 15, dx + DRAWER_W, dy + 16, InventoryThemeConfig.border());
        g.drawString(this.font, ProgressionLocalization.tr("screen.swampwanderer.chapters"), dx + 6, dy + 4, InventoryThemeConfig.text());

        int ry = dy + 19;
        int rowH = 18;
        ry = addDrawerTabRow(g, dx + 4, ry, DRAWER_W - 8, rowH, Tab.PASSIVE,
            ProgressionLocalization.tr("tab.swampwanderer.passive"), 0xFFE05A5A, mouseX, mouseY);
        ry = addDrawerTabRow(g, dx + 4, ry, DRAWER_W - 8, rowH, Tab.ACTIVE,
            ProgressionLocalization.tr("tab.swampwanderer.active"), 0xFF53C9A3, mouseX, mouseY);
        ry = addDrawerTabRow(g, dx + 4, ry, DRAWER_W - 8, rowH, Tab.MAGIC,
            ProgressionLocalization.tr("tab.swampwanderer.magic"), 0xFFB07CE8, mouseX, mouseY);
        addDrawerTabRow(g, dx + 4, ry, DRAWER_W - 8, rowH, Tab.SPECIALIZATION,
            ProgressionLocalization.tr("tab.swampwanderer.specialization"), 0xFFE8B04A, mouseX, mouseY);
        g.pose().popPose();
    }

    private static void drawFilledCircle(GuiGraphics g, int cx, int cy, int r, int color) {
        if (r <= 0) return;
        int a = (color >>> 24) & 0xFF;
        int cr = (color >>> 16) & 0xFF;
        int cg = (color >>> 8) & 0xFF;
        int cb = color & 0xFF;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        org.joml.Matrix4f pose = g.pose().last().pose();
        com.mojang.blaze3d.vertex.Tesselator tess = com.mojang.blaze3d.vertex.Tesselator.getInstance();
        com.mojang.blaze3d.vertex.BufferBuilder buf = tess.begin(
            com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLE_FAN,
            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR
        );
        buf.addVertex(pose, cx, cy, 0.0f).setColor(cr, cg, cb, a);
        int steps = 48;
        for (int i = 0; i <= steps; i++) {
            double ang = (2.0 * Math.PI * i) / steps;
            buf.addVertex(pose, cx + (float) Math.cos(ang) * r, cy + (float) Math.sin(ang) * r, 0.0f)
                .setColor(cr, cg, cb, a);
        }
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void drawCircleRing(GuiGraphics g, int cx, int cy, int r, float thickness, int color) {
        if (r <= 0 || thickness <= 0.0f) return;
        float inner = Math.max(0.0f, r - thickness);
        float outer = r;
        int a = (color >>> 24) & 0xFF;
        int cr = (color >>> 16) & 0xFF;
        int cg = (color >>> 8) & 0xFF;
        int cb = color & 0xFF;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        org.joml.Matrix4f pose = g.pose().last().pose();
        com.mojang.blaze3d.vertex.Tesselator tess = com.mojang.blaze3d.vertex.Tesselator.getInstance();
        com.mojang.blaze3d.vertex.BufferBuilder buf = tess.begin(
            com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLE_STRIP,
            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR
        );
        int steps = 48;
        for (int i = 0; i <= steps; i++) {
            double ang = (2.0 * Math.PI * i) / steps;
            float cos = (float) Math.cos(ang);
            float sin = (float) Math.sin(ang);
            buf.addVertex(pose, cx + cos * outer, cy + sin * outer, 0.0f).setColor(cr, cg, cb, a);
            buf.addVertex(pose, cx + cos * inner, cy + sin * inner, 0.0f).setColor(cr, cg, cb, a);
        }
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void drawSpecLine(GuiGraphics g, int x0, int y0, int x1, int y1, int color, int thickness) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1.0E-4f) return;
        float half = thickness * 0.5f;
        float nx = (-dy / len) * half;
        float ny = (dx / len) * half;
        int a = (color >>> 24) & 0xFF;
        int cr = (color >>> 16) & 0xFF;
        int cg = (color >>> 8) & 0xFF;
        int cb = color & 0xFF;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        org.joml.Matrix4f pose = g.pose().last().pose();
        com.mojang.blaze3d.vertex.Tesselator tess = com.mojang.blaze3d.vertex.Tesselator.getInstance();
        com.mojang.blaze3d.vertex.BufferBuilder buf = tess.begin(
            com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR
        );
        buf.addVertex(pose, x0 + nx, y0 + ny, 0.0f).setColor(cr, cg, cb, a);
        buf.addVertex(pose, x0 - nx, y0 - ny, 0.0f).setColor(cr, cg, cb, a);
        buf.addVertex(pose, x1 - nx, y1 - ny, 0.0f).setColor(cr, cg, cb, a);
        buf.addVertex(pose, x1 + nx, y1 + ny, 0.0f).setColor(cr, cg, cb, a);
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static int dimArgb(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.round(((argb >> 16) & 0xFF) * factor);
        int g = Math.round(((argb >> 8) & 0xFF) * factor);
        int b = Math.round((argb & 0xFF) * factor);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private int addDrawerRow(
        GuiGraphics g, int x, int y, int w, int h, String key, Component label, int accentColor, int mouseX, int mouseY
    ) {
        boolean selected = key.equals(this.focusCategory);
        boolean hovered = !this.pickerOpen && ProgressionUi.contains(x, y, w, h, mouseX, mouseY);
        int bg = selected ? InventoryThemeConfig.buttonTop(true, false) : (hovered ? InventoryThemeConfig.buttonTop(false, true) : InventoryThemeConfig.panelAlt());
        int border = selected ? InventoryThemeConfig.accent() : (hovered ? InventoryThemeConfig.border() : InventoryThemeConfig.borderDim());

        g.fill(x, y, x + w, y + h, bg);
        g.fill(x, y, x + 2, y + h, accentColor);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);

        String clipped = this.font.plainSubstrByWidth(label.getString(), w - 10);
        g.drawString(this.font, clipped, x + 6, y + 5, selected ? InventoryThemeConfig.textBright() : InventoryThemeConfig.textDim());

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

    private int addDrawerTabRow(
        GuiGraphics g, int x, int y, int w, int h, Tab tab, Component label, int accentColor, int mouseX, int mouseY
    ) {
        boolean selected = this.activeTab == tab;
        boolean hovered = !this.pickerOpen && ProgressionUi.contains(x, y, w, h, mouseX, mouseY);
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

        String clipped = this.font.plainSubstrByWidth(label.getString(), w - 10);
        g.drawString(this.font, clipped, x + 7, y + 5, selected ? InventoryThemeConfig.text() : InventoryThemeConfig.textDim());

        this.customClicks.add(new UiClick(x, y, w, h, () -> {
            this.chaptersOpen = false;
            switchTab(tab);
        }));
        return y + h + 3;
    }

    private void renderWitcherMagicScreen(GuiGraphics g, int mouseX, int mouseY) {
        ProgressionConfig config = activeConfig();
        int leftX = this.canvasX + 6;
        int leftY = this.canvasY + 6;
        int leftW = Math.min(220, Math.max(150, (int) (this.canvasW * 0.42f)));
        int leftH = this.canvasH - 12;

        // Left Panel: icon-based role filters + spell grid + points footer
        ProgressionUi.drawPanelFrame(g, leftX, leftY, leftW, leftH);

        int fx = leftX + 6;
        int fy = leftY + 3;
        int tabW = Math.max(20, (leftW - 12 - (MAGIC_FILTER_KEYS.length - 1) * 3) / MAGIC_FILTER_KEYS.length);
        int tabH = 18;
        for (int i = 0; i < MAGIC_FILTER_KEYS.length; i++) {
            String key = MAGIC_FILTER_KEYS[i];
            String locKey = "all".equals(key) ? "filter.swampwanderer.all" : ("magic_role.swampwanderer." + key);
            Component lbl = ProgressionLocalization.tr(locKey);
            boolean active = key.equals(this.focusCategory);
            boolean hov = ProgressionUi.contains(fx, fy, tabW, tabH, mouseX, mouseY);
            int bgTop = InventoryThemeConfig.buttonTop(active, hov);
            int bgBottom = InventoryThemeConfig.buttonBottom(active, hov);
            int border = active ? InventoryThemeConfig.accent() : (hov ? InventoryThemeConfig.accentSoft(0xCC) : InventoryThemeConfig.border());
            g.fillGradient(fx, fy, fx + tabW, fy + tabH, bgTop, bgBottom);
            g.fill(fx + 1, fy + 1, fx + tabW - 1, fy + 2, InventoryThemeConfig.accentSoft(0x28));
            g.fill(fx + 1, fy + tabH - 2, fx + tabW - 1, fy + tabH - 1, InventoryThemeConfig.shadow(0x88));
            g.fill(fx, fy, fx + tabW, fy + 1, border);
            g.fill(fx, fy + tabH - 1, fx + tabW, fy + tabH, border);
            g.fill(fx, fy, fx + 1, fy + tabH, border);
            g.fill(fx + tabW - 1, fy, fx + tabW, fy + tabH, border);
            ResourceLocation catTex = ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/magic_cat_" + key + ".png");
            g.blit(catTex, fx + (tabW - 16) / 2, fy + 1, 16, 16, 0.0f, 0.0f, 16, 16, 16, 16);
            this.customClicks.add(new UiClick(fx, fy, tabW, tabH, () -> {
                this.focusCategory = key;
                this.magicGridScroll = 0;
            }));
            this.hoverHints.add(new HoverHint(fx, fy, tabW, tabH, lbl));
            fx += tabW + 3;
        }

        int barX = leftX + leftW - 9;
        int gridX = leftX + 6;
        int gridY = leftY + 29;
        int gridW = Math.max(80, barX - gridX - 3);
        int gridH = Math.max(40, (leftY + leftH - 22) - gridY);

        List<MagicSpellView> filtered = new ArrayList<>();
        for (MagicSpellView spell : this.cachedMagicSpells) {
            if (config.getMagicRule(spell.id()).mode() == SkillAvailability.DISABLED) {
                continue;
            }
            if (!"all".equals(this.focusCategory) && !this.focusCategory.equals(spell.roleKey())) {
                continue;
            }
            filtered.add(spell);
        }

        int gap = 4;
        int minCell = 32;
        int cols = Math.max(3, (gridW + gap) / (minCell + gap));
        int cellW = Math.max(26, (gridW - (cols - 1) * gap) / cols);
        int cellH = Math.max(32, Math.min(40, cellW));
        int usedGridW = cols * cellW + (cols - 1) * gap;
        int gridStartX = gridX + Math.max(0, (gridW - usedGridW) / 2);
        int rows = Math.max(1, (filtered.size() + cols - 1) / cols);
        int totalH = rows * (cellH + gap) - gap;
        int maxScroll = Math.max(0, totalH - gridH);
        this.magicGridScroll = Math.max(0, Math.min(maxScroll, this.magicGridScroll));

        TreeNode selNode = getSelectedNode();
        if ((selNode == null || selNode.kind() != NodeKind.MAGIC_SPELL) && !filtered.isEmpty()) {
            this.selectedNodeId = ProgressionTreeLayout.magicSpellNodeId(filtered.get(0).id());
            selNode = getSelectedNode();
        }
        ResourceLocation selectedSpellId = (selNode != null && selNode.kind() == NodeKind.MAGIC_SPELL && selNode.magicSpell() != null)
            ? selNode.magicSpell().id()
            : null;

        g.enableScissor(gridX, gridY, gridX + gridW, gridY + gridH);
        for (int i = 0; i < filtered.size(); i++) {
            MagicSpellView spell = filtered.get(i);
            int col = i % cols;
            int row = i / cols;
            int cx = gridStartX + col * (cellW + gap);
            int cy = gridY + row * (cellH + gap) - this.magicGridScroll;
            if (cy + cellH < gridY || cy > gridY + gridH) {
                continue;
            }
            ActiveRule rule = config.getMagicRule(spell.id());
            boolean scrollUnlocked = ProgressionClientState.isMagicScrollUnlocked(spell.id());
            boolean learned = rule.mode() == SkillAvailability.ALWAYS_ACTIVE
                || rule.mode() == SkillAvailability.STARTER_LEARNED
                || ProgressionClientState.isMagicLearned(spell.id());
            boolean equipped = ProgressionClientState.isSpellEquipped(spell.id());
            boolean isSel = spell.id().equals(selectedSpellId);
            boolean hovered = ProgressionUi.contains(cx, Math.max(gridY, cy), cellW, Math.min(cy + cellH, gridY + gridH) - Math.max(gridY, cy), mouseX, mouseY);

            int bg = isSel
                ? InventoryThemeConfig.buttonTop(true, false)
                : (learned
                    ? InventoryThemeConfig.statusPositiveBg()
                    : (scrollUnlocked
                        ? (hovered ? InventoryThemeConfig.buttonTop(false, true) : InventoryThemeConfig.slotBg())
                        : InventoryThemeConfig.disabledBgBottom()));
            int border = isSel
                ? InventoryThemeConfig.accent()
                : (equipped
                    ? InventoryThemeConfig.statusPositive()
                    : (learned ? InventoryThemeConfig.border() : (scrollUnlocked ? InventoryThemeConfig.slotBorder() : InventoryThemeConfig.disabledBorder())));
            g.fill(cx, cy, cx + cellW, cy + cellH, bg);
            g.fill(cx, cy, cx + cellW, cy + 1, border);
            g.fill(cx, cy + cellH - 1, cx + cellW, cy + cellH, border);
            g.fill(cx, cy, cx + 1, cy + cellH, border);
            g.fill(cx + cellW - 1, cy, cx + cellW, cy + cellH, border);

            if (!scrollUnlocked) {
                g.drawCenteredString(this.font, "?", cx + cellW / 2, cy + (cellH - 8) / 2, InventoryThemeConfig.textMuted());
            } else {
                if (spell.texture() != null) {
                    if (!learned) {
                        g.setColor(0.55f, 0.55f, 0.62f, 1.0f);
                    }
                    int iconX = cx + (cellW - 16) / 2;
                    int iconY = cy + Math.max(3, (cellH - 26) / 2);
                    g.blit(spell.texture(), iconX, iconY, 16, 16, 0.0f, 0.0f, 16, 16, 16, 16);
                    g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
                }

                int rank = ProgressionClientState.getMagicRank(spell.id());
                String rankStr = rank + "/" + rule.maxLevel();
                g.drawCenteredString(this.font, rankStr, cx + cellW / 2, cy + cellH - 10, learned ? InventoryThemeConfig.textBright() : InventoryThemeConfig.textDim());
            }

            if (equipped) {
                g.fill(cx + 2, cy + 2, cx + 6, cy + 6, InventoryThemeConfig.statusPositive());
            }

            if (cy + cellH > gridY && cy < gridY + gridH) {
                int cy1 = Math.max(gridY, cy);
                int cy2 = Math.min(gridY + gridH, cy + cellH);
                this.customClicks.add(new UiClick(cx, cy1, cellW, cy2 - cy1, () -> {
                    long now = System.currentTimeMillis();
                    boolean isDoubleClick = spell.id().equals(this.lastClickedMagicId) && (now - this.lastClickedMagicMs) <= 350L;
                    this.lastClickedMagicId = spell.id();
                    this.lastClickedMagicMs = now;
                    this.selectedNodeId = ProgressionTreeLayout.magicSpellNodeId(spell.id());
                    this.descScroll = 0;
                    syncInspectorButtons();

                    if (Screen.hasShiftDown() && scrollUnlocked) {
                        int rawRank = ProgressionClientState.getMagicRank(spell.id());
                        int effectiveMax = ClassRules.getEffectiveMagicMaxLevel(ProgressionClientState.getData(), spell.id(), rule.maxLevel());
                        boolean maxed = learned && rawRank >= effectiveMax;
                        boolean prereqsMet = areMagicPrerequisitesMet(spell.id(), config);
                        if (!maxed && ProgressionClientState.getMagicPoints() >= rule.pointCost() && (learned || prereqsMet)) {
                            PacketDistributor.sendToServer(new ActiveSkillActionPayload(spell.id(), ActiveSkillActionPayload.ACTION_UPGRADE_MAGIC));
                        }
                    } else if (isDoubleClick && learned) {
                        int existingSlot = ProgressionClientState.findSpellSlot(spell.id());
                        if (existingSlot >= 0) {
                            PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(existingSlot, EquipBuiltInSpellPayload.EMPTY_ID));
                        } else {
                            PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(-1, spell.id()));
                        }
                    }
                }));
            }
            if (hovered) {
                int maxTipW = Math.max(120, Math.min(220, this.width - 24));
                List<FormattedCharSequence> tipLines = scrollUnlocked
                    ? MagicSlotsGrid.buildSpellTooltip(
                        this.font, spell, config, maxTipW,
                        "ЛКМ — обрати · Shift+ЛКМ — покращити · 2×ЛКМ — у слот/зняти"
                    )
                    : MagicSlotsGrid.wrapComponents(this.font, List.of(
                        Component.literal("Ще не вивчено").withStyle(ChatFormatting.GOLD),
                        Component.literal("Потрібен сувій заклинання Iron's Spells").withStyle(ChatFormatting.GRAY)
                    ), maxTipW);
                this.hoverHints.add(new HoverHint(cx, cy, cellW, cellH, tipLines));
            }
        }
        g.disableScissor();

        boolean gridSbHov = ProgressionUi.contains(barX, gridY, 5, gridH, mouseX, mouseY);
        ProgressionUi.drawScrollbar(g, barX, gridY, 5, gridH, this.magicGridScroll, maxScroll, gridH, totalH, gridSbHov);

        // Left panel footer: points available
        g.fill(leftX + 1, leftY + leftH - 18, leftX + leftW - 1, leftY + leftH - 1, InventoryThemeConfig.panelAlt());
        g.drawString(
            this.font,
            ProgressionLocalization.tr("screen.swampwanderer.points.magic", ProgressionClientState.getMagicPoints()),
            leftX + 8, leftY + leftH - 13, InventoryThemeConfig.accent()
        );

        // Right Panel (Witcher 3 style): full-height 4 groups x 3 slots (2x2), NO permanent description panel
        int rightX = leftX + leftW + 8;
        int rightW = Math.max(150, this.canvasX + this.canvasW - rightX - 6);
        ProgressionUi.drawPanelFrame(g, rightX, leftY, rightW, leftH);

        int unlockedSlots = ProgressionClientState.getUnlockedSpellSlotCount();
        String slotHeader = "Магічні слоти (" + unlockedSlots + "/" + MagicSlotsGrid.TOTAL_SLOTS + ")";
        g.drawString(this.font, slotHeader, rightX + 8, leftY + 7, InventoryThemeConfig.text());
        if (selNode != null && selNode.kind() == NodeKind.MAGIC_SPELL && selNode.magicSpell() != null) {
            MagicSpellView selSpell = selNode.magicSpell();
            String selName = ProgressionClientState.isMagicScrollUnlocked(selSpell.id())
                ? selSpell.displayName().getString()
                : "Ще не вивчено";
            int maxSelW = Math.max(40, rightW - this.font.width(slotHeader) - 24);
            String clipped = this.font.plainSubstrByWidth(selName, maxSelW);
            g.drawString(this.font, clipped, rightX + rightW - this.font.width(clipped) - 8, leftY + 7, InventoryThemeConfig.accent());
        }

        int slotAreaTop = leftY + 28;
        int slotAreaH = Math.max(60, leftH - 68);
        MagicSlotsGrid.Layout slotsLayout = MagicSlotsGrid.computeWitcherGroups2x2Layout(
            rightX + 8, slotAreaTop, rightW - 16, slotAreaH, 32
        );

        boolean selectedIsLearned = selectedSpellId != null && (
            config.getMagicRule(selectedSpellId).mode() == SkillAvailability.ALWAYS_ACTIVE
            || config.getMagicRule(selectedSpellId).mode() == SkillAvailability.STARTER_LEARNED
            || ProgressionClientState.isMagicLearned(selectedSpellId)
        );

        List<FormattedCharSequence> hoveredSlotTip = MagicSlotsGrid.render(
            g, this.font, slotsLayout, this.magicById, this.width, mouseX, mouseY,
            "ЛКМ — призначити/обрати · ПКМ — зняти",
            "ЛКМ — призначити обране заклинання"
        );
        for (int slotIdx = 0; slotIdx < MagicSlotsGrid.TOTAL_SLOTS; slotIdx++) {
            final int finalSlotIdx = slotIdx;
            int sx = slotsLayout.slotX(slotIdx);
            int sy = slotsLayout.slotY(slotIdx);
            int ss = slotsLayout.slotSize();
            if (slotIdx < unlockedSlots) {
                ResourceLocation eqId = ProgressionClientState.getEquippedSpellInSlot(slotIdx);
                if (eqId != null) {
                    this.customClicks.add(new UiClick(sx, sy, ss, ss, () -> {
                        if (selectedIsLearned && !selectedSpellId.equals(eqId)) {
                            PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(finalSlotIdx, selectedSpellId));
                        } else {
                            ProgressionClientState.setSelectedSpellSlotLocal(finalSlotIdx);
                            this.selectedNodeId = ProgressionTreeLayout.magicSpellNodeId(eqId);
                            this.descScroll = 0;
                            syncInspectorButtons();
                        }
                    }));
                    this.customRightClicks.add(new UiClick(sx, sy, ss, ss, () ->
                        PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(finalSlotIdx, EquipBuiltInSpellPayload.EMPTY_ID))
                    ));
                } else {
                    this.customClicks.add(new UiClick(sx, sy, ss, ss, () -> {
                        ProgressionClientState.setSelectedSpellSlotLocal(finalSlotIdx);
                        if (selectedIsLearned) {
                            PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(finalSlotIdx, selectedSpellId));
                        }
                    }));
                }
            }
        }
        if (hoveredSlotTip != null) {
            this.hoverHints.add(new HoverHint(mouseX - 1, mouseY - 1, 2, 2, hoveredSlotTip));
        }

        // Compact bottom action bar (buttons only, NO description panel)
        int barTop = leftY + leftH - 36;
        g.fill(rightX + 6, barTop, rightX + rightW - 6, barTop + 1, InventoryThemeConfig.divider());
        String actionHint = "Shift+ЛКМ: покр. · 2×ЛКМ: слот · ПКМ: зняти";
        int hintW = this.font.width(actionHint);
        int availHintW = Math.max(40, rightW - 12);
        if (hintW <= availHintW) {
            g.drawCenteredString(this.font, actionHint, rightX + rightW / 2, leftY + leftH - 11, InventoryThemeConfig.textMuted());
        } else {
            float s = Math.max(0.68f, availHintW / (float) hintW);
            g.pose().pushPose();
            g.pose().translate(rightX + rightW * 0.5f, leftY + leftH - 10, 0.0f);
            g.pose().scale(s, s, 1.0f);
            g.drawString(this.font, actionHint, -hintW / 2, 0, InventoryThemeConfig.textMuted(), false);
            g.pose().popPose();
        }

        // Always render themed "Покращити" / "Зняти" buttons cleanly ON TOP
        RenderSystem.disableDepthTest();
        int btnW = Math.max(70, (rightW - 18) / 2);
        int btnY = leftY + leftH - 32;
        if (this.upgradeButton != null && this.upgradeButton.visible) {
            this.upgradeButton.setPosition(rightX + 6, btnY);
            this.upgradeButton.setWidth(btnW);
            this.upgradeButton.render(g, mouseX, mouseY, 0.0f);
        }
        if (this.equipButton != null && this.equipButton.visible) {
            this.equipButton.setPosition(rightX + 12 + btnW, btnY);
            this.equipButton.setWidth(btnW);
            this.equipButton.render(g, mouseX, mouseY, 0.0f);
        }
        RenderSystem.enableDepthTest();
    }

    private TreeNode renderTreeCanvas(GuiGraphics g, int mouseX, int mouseY) {
        int x1 = this.canvasX;
        int y1 = this.canvasY;
        int x2 = x1 + this.canvasW;
        int y2 = y1 + this.canvasH;
        int footerH = 16;
        int viewY2 = Math.max(y1 + 20, y2 - footerH);

        float centerX = x1 + this.canvasW * 0.5f + this.panX * this.zoom;
        float centerY = y1 + (viewY2 - y1) * 0.5f + this.panY * this.zoom;

        TreeNode hovered = null;
        boolean insideCanvas = !this.pickerOpen
            && !(this.chaptersOpen && mouseX <= RAIL_W + DRAWER_W + 2)
            && !(getSelectedNode() != null && ProgressionUi.contains(this.inspX, this.inspY, FLOATING_INSP_W, this.inspH, mouseX, mouseY))
            && ProgressionUi.contains(x1, y1, this.canvasW, viewY2 - y1, mouseX, mouseY);
        ProgressionConfig config = activeConfig();

        g.enableScissor(x1, y1, x2, viewY2);

        // Deep matte themed background with subtle edge vignette
        g.fillGradient(x1, y1, x2, viewY2, InventoryThemeConfig.panelBottom(), InventoryThemeConfig.slotBg());
        g.fill(x1, y1, x2, y1 + 4, InventoryThemeConfig.shadow(0x55));
        g.fill(x1, viewY2 - 4, x2, viewY2, InventoryThemeConfig.shadow(0x55));
        g.fill(x1, y1, x1 + 4, viewY2, InventoryThemeConfig.shadow(0x44));
        g.fill(x2 - 4, y1, x2, viewY2, InventoryThemeConfig.shadow(0x44));

        if (this.currentGraph.nodes().isEmpty()) {
            int cardW = Math.min(240, this.canvasW - 24);
            int cardH = 56;
            int cardX = x1 + (this.canvasW - cardW) / 2;
            int cardY = y1 + (viewY2 - y1 - cardH) / 2;
            ProgressionUi.drawBoxFrame(g, cardX, cardY, cardW, cardH);
            Component title = this.activeTab == Tab.ACTIVE
                ? Component.literal("Активні навички")
                : ProgressionLocalization.tr("tab.swampwanderer.passive");
            Component emptyMsg = this.activeTab == Tab.ACTIVE
                ? Component.literal("Поки що немає активних навичок")
                : ProgressionLocalization.tr("screen.swampwanderer.passives.empty");
            g.drawCenteredString(this.font, title, cardX + cardW / 2, cardY + 14, InventoryThemeConfig.accent());
            g.drawCenteredString(this.font, emptyMsg, cardX + cardW / 2, cardY + 32, InventoryThemeConfig.textDim());
            g.disableScissor();
            renderTreeFooterBar(g, x1, viewY2, x2, y2);
            return null;
        }

        // Dependency lines
        boolean drawArrows = isTreeTab();
        TreeNode hoveredForEdges = findNodeAt(mouseX, mouseY);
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
                boolean specClassEdge = parent.kind() == NodeKind.SPEC_BASE && node.kind() == NodeKind.SPEC_SUB;
                int lineColor;
                float thickness;
                if (specClassEdge) {
                    boolean edgeFocus = hoveredForEdges == parent || hoveredForEdges == node
                        || parent.nodeId().equals(this.selectedNodeId) || node.nodeId().equals(this.selectedNodeId);
                    lineColor = edgeFocus ? (activeEdge ? InventoryThemeConfig.statusPositive() : InventoryThemeConfig.accent()) : InventoryThemeConfig.borderSoft(0x33);
                    thickness = edgeFocus ? 2.0f : 1.0f;
                } else {
                    lineColor = activeEdge
                        ? InventoryThemeConfig.statusPositive()
                        : (nextEdge ? InventoryThemeConfig.accent() : InventoryThemeConfig.disabledBorder());
                    thickness = activeEdge ? 2.2f : 1.5f;
                }
                ProgressionUi.drawDependencyLine(g, sx1, sy1, sx2, sy2, lineColor, thickness, drawArrows);
            }
        }

        // Live link preview line in Edit Mode
        if (this.editMode && (this.linkingChildSkillId != null || this.incompatibleSourceSkillId != null)) {
            ResourceLocation srcId = this.linkingChildSkillId != null ? this.linkingChildSkillId : this.incompatibleSourceSkillId;
            TreeNode srcNode = this.currentGraph.byId().get(entryNodeIdForTab(srcId));
            if (srcNode != null) {
                float sx = centerX + srcNode.x() * this.zoom;
                float sy = centerY + srcNode.y() * this.zoom;
                int previewColor = this.linkingChildSkillId != null ? InventoryThemeConfig.accent() : InventoryThemeConfig.statusNegative();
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
            if (by1 + size < y1 - 16 || by1 > viewY2 + 16 || bx1 + size < x1 - 40 || bx1 > x2 + 40) {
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
        renderTreeFooterBar(g, x1, viewY2, x2, y2);
        return hovered;
    }

    private void renderTreeFooterBar(GuiGraphics g, int x1, int barY, int x2, int y2) {
        g.fill(x1, barY, x2, y2, InventoryThemeConfig.panelAlt());
        g.fill(x1, barY, x2, barY + 1, InventoryThemeConfig.border());
        Component hint = ProgressionLocalization.tr(
            this.editMode ? "screen.swampwanderer.edit_hint" : "screen.swampwanderer.tree.hint"
        );
        int maxTextW = Math.max(40, x2 - x1 - 16);
        String rightBadge = (this.activeTab == Tab.ACTIVE && !this.editMode)
            ? ("Навичок: " + this.currentGraph.nodes().size())
            : "";
        if (!rightBadge.isEmpty()) {
            int rw = this.font.width(rightBadge);
            g.drawString(this.font, rightBadge, x2 - rw - 8, barY + 4, InventoryThemeConfig.textMuted());
            maxTextW -= rw + 12;
        }
        String clipped = this.font.plainSubstrByWidth(hint.getString(), maxTextW);
        g.drawString(this.font, clipped, x1 + 6, barY + 4, InventoryThemeConfig.textDim());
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
        boolean categoryFocusMatch = !"all".equals(this.focusCategory) && (
            (this.activeTab == Tab.ACTIVE && node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null
                && this.focusCategory.equals(node.activeSkill().categoryKey()))
            || (this.activeTab == Tab.MAGIC && node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null
                && this.focusCategory.equals(node.magicSpell().roleKey()))
        );

        if (node.kind() == NodeKind.SPEC_BASE || node.kind() == NodeKind.SPEC_SUB) {
            int cx = x + size / 2;
            int cy = y + size / 2;
            int radius = Math.max(10, size / 2);
            PlayerClassData cd = ProgressionClientState.getClassData();
            boolean compatible = true;
            if (node.kind() == NodeKind.SPEC_SUB) {
                SubclassType sub = ProgressionTreeLayout.specSubclass(node);
                compatible = sub != null && (sub.isWarriorGroup() ? !cd.isWarriorSlotLocked() : !cd.isMageSlotLocked());
            }
            boolean slotMode = this.editingClassSlot != -1 && "overview".equals(this.selectedClassTreeId);
            boolean eligible = slotMode && isNodeEligibleForSlot(node, this.editingClassSlot);
            int reqLv = node.kind() == NodeKind.SPEC_BASE
                ? ProgressionTreeLayout.specBase(node).requiredLevel()
                : ProgressionTreeLayout.specSubclass(node).requiredLevel();
            boolean lvOk = ProgressionClientState.getRpgLevel() >= reqLv;

            if (slotMode && eligible) {
                int glowCol = lvOk ? InventoryThemeConfig.accent() : InventoryThemeConfig.statusWarning();
                drawCircleRing(g, cx, cy, radius + 5, 1.5f, InventoryThemeConfig.withAlpha(glowCol, 0x88));
                drawCircleRing(g, cx, cy, radius + 2, 1.4f, glowCol);
            } else if (selected) {
                drawCircleRing(g, cx, cy, radius + 3, 1.2f, InventoryThemeConfig.accentSoft(0xCC));
            } else if (hovered && (!slotMode || eligible)) {
                drawCircleRing(g, cx, cy, radius + 2, 1.0f, InventoryThemeConfig.accentSoft(0x66));
            }
            int ringCol = (slotMode && !eligible)
                ? InventoryThemeConfig.borderDim()
                : (slotMode && eligible
                    ? (lvOk ? InventoryThemeConfig.accent() : InventoryThemeConfig.statusWarning())
                    : (unlocked ? InventoryThemeConfig.accent() : (compatible ? node.accentColor() : dimArgb(node.accentColor(), 0.38f))));
            drawCircleRing(g, cx, cy, radius, 1.4f, ringCol);
            if (node.texture() != null) {
                int iconSize = Math.max(10, Math.round(size * 0.68f));
                if (slotMode && !eligible) {
                    g.setColor(0.30f, 0.30f, 0.34f, 0.75f);
                } else if (!compatible && !slotMode) {
                    g.setColor(0.45f, 0.45f, 0.50f, 1.0f);
                }
                g.blit(node.texture(), cx - iconSize / 2, cy - iconSize / 2, iconSize, iconSize, 0.0f, 0.0f, 64, 64, 64, 64);
                g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
            }
            if (unlocked && !(slotMode && !eligible)) {
                ProgressionUi.drawFtbCheckmark(g, x + size, y);
            }
            return;
        }

        if (selected) {
            g.fill(x - 3, y - 3, x + size + 3, y + size + 3, InventoryThemeConfig.accentSoft(0x55));
        } else if (categoryFocusMatch) {
            g.fill(x - 2, y - 2, x + size + 2, y + size + 2, InventoryThemeConfig.withAlpha(node.accentColor(), 0x44));
        } else if (hovered && (node.selectable() || (node.kind() == NodeKind.CATEGORY_HUB && node.passiveStat() != null))) {
            g.fill(x - 2, y - 2, x + size + 2, y + size + 2, InventoryThemeConfig.hoverFill());
        }

        int bg = equipped ? InventoryThemeConfig.statusPositiveBg()
            : (unlocked ? InventoryThemeConfig.statusPositiveBg()
            : (nextPassiveStep ? InventoryThemeConfig.buttonTop(false, false) : InventoryThemeConfig.slotBg()));
        int border = selected ? InventoryThemeConfig.accent()
            : (equipped ? InventoryThemeConfig.statusPositive()
            : (unlocked ? InventoryThemeConfig.statusPositive()
            : (nextPassiveStep ? InventoryThemeConfig.accent() : InventoryThemeConfig.disabledBorder())));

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
        } else if (node.kind() == NodeKind.MAGIC_SPELL && node.texture() != null) {
            int pad = Math.max(2, Math.round(size * 0.12f));
            int iconSize = Math.max(8, size - pad * 2);
            if (!unlocked && !this.editMode) {
                g.setColor(0.50f, 0.50f, 0.56f, 1.0f);
            }
            g.blit(node.texture(), x + pad, y + pad, iconSize, iconSize, 0.0f, 0.0f, 16, 16, 16, 16);
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        } else if (node.kind() == NodeKind.SPEC_PERK) {
            ClassPerk perk = ProgressionTreeLayout.specPerk(node);
            if (perk != null) {
                int rank = ProgressionClientState.getClassData().getPerkRank(perk.id());
                String badge;
                int badgeCol;
                if (perk.kind() == ClassPerk.Kind.PASSIVE) {
                    badge = rank + "/" + perk.maxRank();
                    badgeCol = rank >= perk.maxRank() ? InventoryThemeConfig.statusPositive()
                        : (rank > 0 ? InventoryThemeConfig.accent() : InventoryThemeConfig.textBright());
                } else {
                    badge = perk.requiredLevel() + "р";
                    badgeCol = InventoryThemeConfig.statusWarning();
                }
                g.drawCenteredString(this.font, badge, x + size / 2, y + size / 2 - 4, badgeCol);
                String shortLbl = perk.shortLabel();
                int lw = this.font.width(shortLbl);
                g.drawString(this.font, shortLbl, x + (size - lw) / 2, y + size + 2, InventoryThemeConfig.textDim());
                if (rank >= perk.maxRank() && perk.kind() == ClassPerk.Kind.PASSIVE) {
                    ProgressionUi.drawFtbCheckmark(g, x + size, y);
                }
            }
        } else if (node.kind() == NodeKind.PASSIVE_STAT && node.texture() != null) {
            int pad = Math.max(2, Math.round(size * 0.12f));
            int iconSize = Math.max(8, size - pad * 2);
            // Slightly dim passive emblem behind the readable level number
            float shade = unlocked ? 0.68f : (nextPassiveStep ? 0.58f : 0.42f);
            g.setColor(shade, shade, shade, 1.0f);
            g.blit(node.texture(), x + pad, y + pad, iconSize, iconSize, 0.0f, 0.0f, 16, 16, 16, 16);
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        } else if (node.kind() == NodeKind.CATEGORY_HUB && node.passiveStat() != null && node.texture() != null) {
            int pad = Math.max(2, Math.round(size * 0.12f));
            int iconSize = Math.max(8, size - pad * 2);
            g.blit(node.texture(), x + pad, y + pad, iconSize, iconSize, 0.0f, 0.0f, 16, 16, 16, 16);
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
                int maxTitleW = Math.max(66, Math.round(114 * this.zoom));
                List<FormattedCharSequence> titleLines = this.font.split(node.label(), maxTitleW);
                int showLines = Math.min(2, titleLines.size());
                for (int i = 0; i < showLines; i++) {
                    FormattedCharSequence line = titleLines.get(i);
                    int lw = this.font.width(line);
                    g.drawString(this.font, line, x + size / 2 - lw / 2, y - 10 - (showLines - 1 - i) * 9, InventoryThemeConfig.text(), true);
                }
                int rank = ProgressionClientState.getPassiveRank(node.passiveStat());
                int max = config.getPassiveRule(node.passiveStat()).maxLevel();
                String prog = rank + "/" + max;
                int pw = this.font.width(prog);
                g.fill(x + size / 2 - pw / 2 - 2, y + size + 1, x + size / 2 + pw / 2 + 2, y + size + 11, InventoryThemeConfig.panelOverlay(0xCC));
                g.drawCenteredString(this.font, prog, x + size / 2, y + size + 2, rank >= max ? InventoryThemeConfig.statusPositive() : InventoryThemeConfig.accent());
            } else {
                g.drawCenteredString(this.font, node.label(), x + size / 2, y + size + 2, InventoryThemeConfig.text());
            }
        }

        if (node.kind() == NodeKind.PASSIVE_STAT) {
            // Crisp readable level number pill right on the passive node
            String lvlStr = String.valueOf(node.passiveStepRank());
            int lw = this.font.width(lvlStr);
            int cx = x + size / 2;
            int cy = y + size / 2;
            g.fill(cx - lw / 2 - 2, cy - 5, cx + lw / 2 + 2, cy + 5, InventoryThemeConfig.panelOverlay(0xCC));
            int numCol = unlocked
                ? InventoryThemeConfig.statusPositive()
                : (nextPassiveStep ? InventoryThemeConfig.accent() : InventoryThemeConfig.textBright());
            g.drawCenteredString(this.font, lvlStr, cx, cy - 4, numCol);
            if (unlocked) {
                ProgressionUi.drawFtbCheckmark(g, x + size, y);
            }
        } else if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            if (unlocked) {
                ProgressionUi.drawFtbCheckmark(g, x + size, y);
            }
            if (equipped) {
                g.fill(x + 2, y + 2, x + 6, y + 6, InventoryThemeConfig.statusPositive());
            }
        } else if (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null) {
            if (unlocked) {
                ProgressionUi.drawFtbCheckmark(g, x + size, y);
            }
            if (equipped) {
                g.fill(x + 2, y + 2, x + 6, y + 6, InventoryThemeConfig.statusPositive());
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
        if (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null) {
            SkillAvailability mode = config.getMagicRule(node.magicSpell().id()).mode();
            return mode == SkillAvailability.ALWAYS_ACTIVE
                || mode == SkillAvailability.STARTER_LEARNED
                || ProgressionClientState.isMagicLearned(node.magicSpell().id());
        }
        if (node.kind() == NodeKind.SPEC_BASE) {
            ClassType b = ProgressionTreeLayout.specBase(node);
            return b != null && b == ProgressionClientState.getCenterClass();
        }
        if (node.kind() == NodeKind.SPEC_SUB) {
            SubclassType s = ProgressionTreeLayout.specSubclass(node);
            return s != null && ProgressionClientState.isSubclassActive(s);
        }
        if (node.kind() == NodeKind.SPEC_PERK) {
            ClassPerk perk = ProgressionTreeLayout.specPerk(node);
            return perk != null && ProgressionClientState.getClassData().getPerkRank(perk.id()) > 0;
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
        if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            return ProgressionClientState.isSkillEquipped(node.activeSkill().id());
        }
        if (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null) {
            return ProgressionClientState.isSpellEquipped(node.magicSpell().id());
        }
        return false;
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

    private boolean areMagicPrerequisitesMet(ResourceLocation spellId, ProgressionConfig config) {
        if (!config.isCustomMagicTreeEnabled()) {
            return true;
        }
        for (ResourceLocation depId : config.getMagicPrerequisites(spellId)) {
            ActiveRule depRule = config.getMagicRule(depId);
            if (depRule.mode() == SkillAvailability.DISABLED
                || depRule.mode() == SkillAvailability.ALWAYS_ACTIVE
                || depRule.mode() == SkillAvailability.STARTER_LEARNED) {
                continue;
            }
            if (!ProgressionClientState.isMagicLearned(depId)) {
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
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 500.0f);
        RenderSystem.disableDepthTest();
        try {
            renderFloatingInspectorInner(g, node, mouseX, mouseY);
            if (this.upgradeButton != null && this.upgradeButton.visible) {
                this.upgradeButton.render(g, mouseX, mouseY, 0.0f);
            }
            if (this.equipButton != null && this.equipButton.visible) {
                this.equipButton.render(g, mouseX, mouseY, 0.0f);
            }
        } finally {
            RenderSystem.enableDepthTest();
            g.pose().popPose();
        }
    }

    private void renderFloatingInspectorInner(GuiGraphics g, TreeNode node, int mouseX, int mouseY) {
        int x1 = this.inspX;
        int y1 = this.inspY;
        int x2 = x1 + FLOATING_INSP_W;
        int y2 = y1 + this.inspH;

        g.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1, InventoryThemeConfig.outlineDark());
        g.fill(x1, y1, x2, y2, InventoryThemeConfig.panelOverlay(0xF5));
        g.fill(x1, y1, x2, y1 + 1, InventoryThemeConfig.border());
        g.fill(x1, y2 - 1, x2, y2, InventoryThemeConfig.border());
        g.fill(x1, y1, x1 + 1, y2, InventoryThemeConfig.border());
        g.fill(x2 - 1, y1, x2, y2, InventoryThemeConfig.border());

        // Close floating ViewQuest card button
        int closeX = x2 - 15;
        int closeY = y1 + 4;
        ProgressionUi.drawMiniButton(g, this.font, closeX, closeY, 11, 11, "x", true, mouseX, mouseY, InventoryThemeConfig.statusNegativeBg());
        this.customClicks.add(new UiClick(closeX, closeY, 11, 11, () -> {
            this.selectedNodeId = null;
            this.linkingChildSkillId = null;
            this.incompatibleSourceSkillId = null;
        }));

        ProgressionConfig config = activeConfig();
        int iconBox = 30;
        int ix = x1 + 7;
        int iy = y1 + 7;
        g.fill(ix, iy, ix + iconBox, iy + iconBox, InventoryThemeConfig.slotBg());
        g.fill(ix, iy, ix + iconBox, iy + 1, InventoryThemeConfig.border());
        g.fill(ix, iy + iconBox - 1, ix + iconBox, iy + iconBox, InventoryThemeConfig.border());
        g.fill(ix, iy, ix + 1, iy + iconBox, InventoryThemeConfig.border());
        g.fill(ix + iconBox - 1, iy, ix + iconBox, iy + iconBox, InventoryThemeConfig.border());

        if (node.kind() == NodeKind.ACTIVE_SKILL && node.texture() != null) {
            g.blit(node.texture(), ix + 3, iy + 3, 24, 24, 0.0f, 0.0f, 128, 128, 128, 128);
        } else if ((node.kind() == NodeKind.SPEC_BASE || node.kind() == NodeKind.SPEC_SUB || node.kind() == NodeKind.SPEC_PERK) && node.texture() != null) {
            g.blit(node.texture(), ix + 3, iy + 3, 24, 24, 0.0f, 0.0f, 64, 64, 64, 64);
        } else if ((node.kind() == NodeKind.MAGIC_SPELL || node.kind() == NodeKind.PASSIVE_STAT) && node.texture() != null) {
            g.blit(node.texture(), ix + 3, iy + 3, 24, 24, 0.0f, 0.0f, 16, 16, 16, 16);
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
            g.drawString(this.font, titleLines.get(i), titleX, iy + 2 + i * 10, InventoryThemeConfig.textBright());
        }

        int curY = iy + iconBox + 6;
        g.fill(x1 + 6, curY, x2 - 6, curY + 1, InventoryThemeConfig.divider());
        curY += 5;

        if (this.editMode && isEditableNode(node)) {
            renderEditInspector(g, nodeEntryId(node), x1, curY, y2, mouseX, mouseY);
            return;
        }

        Component description;
        if (node.kind() == NodeKind.PASSIVE_STAT && node.passiveStat() != null) {
            PassiveStat stat = node.passiveStat();
            PassiveRule rule = config.getPassiveRule(stat);
            int rank = Math.min(ProgressionClientState.getPassiveRank(stat), rule.maxLevel());
            int stepRank = node.passiveStepRank();
            double totalBonus = rule.cumulativeBonus(stat, rank);
            double stepAmount = rule.stepBonus(stat, stepRank);
            double stepMult = PassiveStat.stepMultiplier(stat, stepRank, rule.maxLevel());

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
        } else if (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null) {
            MagicSpellView view = node.magicSpell();
            ActiveRule rule = config.getMagicRule(view.id());
            int rank = ProgressionClientState.getMagicRank(view.id());
            boolean alwaysActive = rule.mode() == SkillAvailability.ALWAYS_ACTIVE;
            boolean starter = rule.mode() == SkillAvailability.STARTER_LEARNED;
            boolean learned = alwaysActive || starter || ProgressionClientState.isMagicLearned(view.id());
            boolean prereqsMet = areMagicPrerequisitesMet(view.id(), config);

            g.drawString(this.font, view.roleName().copy().append(" • ").append(view.schoolName()), x1 + 7, curY, view.accentColor());
            curY += 10;
            g.drawString(
                this.font,
                ProgressionLocalization.tr("mode.swampwanderer." + rule.mode().name()),
                x1 + 7, curY, alwaysActive ? 0xFF7DE8A5 : (starter ? 0xFF7BE3FF : 0xFFE8C868)
            );
            curY += 10;
            String statusKey = learned ? "status.swampwanderer.learned"
                : (!prereqsMet ? "status.swampwanderer.requires_parent" : "status.swampwanderer.locked");
            int statusCol = learned ? 0xFFF2D272 : (!prereqsMet ? 0xFFE07A7A : 0xFF8B8E9C);
            g.drawString(this.font, ProgressionLocalization.tr(statusKey), x1 + 7, curY, statusCol);
            curY += 10;
            g.drawString(
                this.font,
                ProgressionLocalization.tr("screen.swampwanderer.active.rank", rank, rule.maxLevel())
                    .copy().append(" (-" + (rank * rule.reductionPerLevelPercent()) + "% мана)"),
                x1 + 7, curY, 0xFFD0A3FF
            );
            curY += 12;
            description = view.description().getString().isBlank()
                ? ProgressionLocalization.tr("screen.swampwanderer.no_magic_description")
                : view.description();
        } else if (node.kind() == NodeKind.SPEC_BASE || node.kind() == NodeKind.SPEC_SUB) {
            PlayerClassData cd = ProgressionClientState.getClassData();
            ClassConfig classCfg = ClassConfigManager.get();
            ClassType curBase = cd.getCenterClass();
            boolean isActive = isNodeUnlocked(node, config);
            int reqLv = node.kind() == NodeKind.SPEC_BASE
                ? ProgressionTreeLayout.specBase(node).requiredLevel()
                : ProgressionTreeLayout.specSubclass(node).requiredLevel();
            boolean slotLocked = node.kind() == NodeKind.SPEC_SUB && (
                ProgressionTreeLayout.specSubclass(node).isWarriorGroup()
                    ? cd.isWarriorSlotLocked()
                    : cd.isMageSlotLocked()
            );
            boolean lockedByLevel = !isActive && ProgressionClientState.getRpgLevel() < reqLv;

            g.drawString(
                this.font,
                Component.literal(node.kind() == NodeKind.SPEC_BASE
                    ? (ProgressionTreeLayout.specBase(node).isMulticlass() ? "Мультиклас" : "Базовий клас")
                    : (ProgressionTreeLayout.specSubclass(node).isWarriorGroup() ? "Підклас Воїна" : "Підклас Мага")),
                x1 + 7, curY, node.accentColor()
            );
            curY += 11;

            String statusText = isActive
                ? "Статус: Активний"
                : (slotLocked ? "Слот заблоковано"
                    : (lockedByLevel ? "Потрібен Рів. " + reqLv + "+" : "Статус: Доступно"));
            int statusCol = isActive ? InventoryThemeConfig.statusPositive()
                : ((slotLocked || lockedByLevel) ? InventoryThemeConfig.statusWarning() : InventoryThemeConfig.textDim());
            g.drawString(this.font, Component.literal(statusText), x1 + 7, curY, statusCol);
            curY += 11;

            ClassStatCalculator.ComputedClassStats cs = ClassStatCalculator.compute(cd, classCfg);
            if (curBase != null) {
                String ratioStr = curBase.isMulticlass()
                    ? String.format(Locale.ROOT, "Воїн: %d%% • Маг: %d%% (без бази/дебафів)",
                        (int) Math.round(cs.warriorSubScale() * 100.0), (int) Math.round(cs.mageSubScale() * 100.0))
                    : String.format(Locale.ROOT, "База: %d%% • Підклас: %d%%",
                        (int) Math.round(Math.max(cs.warriorBaseScale(), cs.mageBaseScale()) * 100.0),
                        (int) Math.round(Math.max(cs.warriorSubScale(), cs.mageSubScale()) * 100.0));
                g.drawString(this.font, Component.literal(ratioStr), x1 + 7, curY, InventoryThemeConfig.accent());
                curY += 11;
            }

            List<ClassTraitPanel.TraitLine> traits = node.kind() == NodeKind.SPEC_BASE
                ? ClassTraitPanel.buildForBaseClass(ProgressionTreeLayout.specBase(node), cd, classCfg)
                : ClassTraitPanel.buildForSubclass(ProgressionTreeLayout.specSubclass(node), cd, classCfg);
            int actionTop = y2 - 10;
            int descH = Math.max(12, actionTop - curY - 2);
            int maxScroll = ClassTraitPanel.render(g, this.font, traits, x1 + 7, curY, FLOATING_INSP_W - 14, descH, this.descScroll);
            this.descScroll = Math.max(0, Math.min(maxScroll, this.descScroll));
            return;
        } else if (node.kind() == NodeKind.SPEC_PERK) {
            ClassPerk perk = ProgressionTreeLayout.specPerk(node);
            if (perk == null) {
                return;
            }
            PlayerClassData cd = ProgressionClientState.getClassData();
            ClassConfig classCfg = ClassConfigManager.get();
            int rank = cd.getPerkRank(perk.id());
            int cost = perk.pointCost(classCfg);
            double scale = ClassStatCalculator.getTreeScale(cd, classCfg, perk.treeId());
            int rpgLv = ProgressionClientState.getRpgLevel();

            g.drawString(this.font, Component.literal("Ранг: " + rank + "/" + perk.maxRank() + " • Ціна: " + cost + " очк."), x1 + 7, curY, InventoryThemeConfig.accent());
            curY += 11;
            String reqStr = "Рів. " + perk.requiredLevel() + "+";
            String scaleStr = scale > 0.0
                ? String.format(Locale.ROOT, "Активний (%d%%)", (int) Math.round(scale * 100.0))
                : "Неактивне дерево (збережеться)";
            int scaleCol = scale > 0.0 ? InventoryThemeConfig.statusPositive() : InventoryThemeConfig.textDim();
            g.drawString(this.font, Component.literal(reqStr + " • " + scaleStr), x1 + 7, curY, rpgLv >= perk.requiredLevel() ? scaleCol : InventoryThemeConfig.statusWarning());
            curY += 11;

            StringBuilder sb = new StringBuilder(perk.description());
            if (perk.kind() == ClassPerk.Kind.PASSIVE) {
                double perRank = perk.valuePerRank(classCfg);
                double curRaw = rank * perRank;
                double nextRaw = Math.min(perk.maxRank(), rank + 1) * perRank;
                if (scale > 0.0 && Math.abs(scale - 1.0) > 0.001) {
                    sb.append("\n\nПоточне: +").append(perk.formatValue(curRaw * scale))
                        .append(" (база +").append(perk.formatValue(curRaw)).append(")");
                    if (rank < perk.maxRank()) {
                        sb.append("\nНаступне: +").append(perk.formatValue(nextRaw * scale))
                            .append(" (база +").append(perk.formatValue(nextRaw)).append(")");
                    }
                } else {
                    sb.append("\n\nПоточне: +").append(perk.formatValue(curRaw));
                    if (rank < perk.maxRank()) {
                        sb.append("\nНаступне: +").append(perk.formatValue(nextRaw));
                    }
                }
            } else {
                boolean isMulti = cd.getCenterClass() != null && cd.getCenterClass().isMulticlass();
                ClassPerk prereq = perk.prerequisitePerk();
                if (perk.kind() == ClassPerk.Kind.FINAL_50) {
                    if (prereq != null && cd.getPerkRank(prereq.id()) < 1) {
                        sb.append("\n\nВимога: спочатку вивчіть «").append(prereq.title()).append("».");
                    } else if (isMulti && !"duelist".equals(perk.treeId()) && !"battle_mage".equals(perk.treeId())) {
                        sb.append("\n\nНеактивний у мультикласі (куплений ранг збережеться).");
                    }
                }
                if (this.minecraft != null && this.minecraft.level != null) {
                    long cdEnd = cd.getSkillCooldownEndTick(perk.id());
                    long now = this.minecraft.level.getGameTime();
                    if (cdEnd > now) {
                        sb.append(String.format(Locale.ROOT, "\nПерезарядка: %.1f с", (cdEnd - now) / 20.0));
                    }
                }
            }
            description = Component.literal(sb.toString());
        } else {
            return;
        }

        int actionTop = isTreeTab() ? (y2 - 46) : (y2 - 28);
        int descH = Math.max(12, actionTop - curY - 4);
        List<FormattedCharSequence> descLines = this.font.split(description, FLOATING_INSP_W - 14);
        int maxDescScroll = Math.max(0, descLines.size() * 10 - descH);
        this.descScroll = Math.max(0, Math.min(maxDescScroll, this.descScroll));

        g.enableScissor(x1 + 5, curY, x2 - 5, curY + descH);
        for (int i = 0; i < descLines.size(); i++) {
            int dy = curY + i * 10 - this.descScroll;
            if (dy + 10 >= curY && dy <= curY + descH) {
                g.drawString(this.font, descLines.get(i), x1 + 7, dy, InventoryThemeConfig.textDim());
            }
        }
        g.disableScissor();
    }

    private void renderEditInspector(
        GuiGraphics g, ResourceLocation id, int x1, int curY, int y2, int mouseX, int mouseY
    ) {
        ActiveNodeLayout layout = this.editDraft != null ? getLayoutViewForTab(this.editDraft).get(id) : null;
        if (layout == null) {
            return;
        }
        ActiveRule rule = getRuleForTab(this.editDraft, id);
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
        ProgressionUi.drawMiniButton(g, this.font, x1 + 7, curY, this.activeTab == Tab.ACTIVE ? halfW : FLOATING_INSP_W - 14, 14, modeTxt, true, mouseX, mouseY, modeCol);
        this.customClicks.add(new UiClick(x1 + 7, curY, this.activeTab == Tab.ACTIVE ? halfW : FLOATING_INSP_W - 14, 14, () ->
            setRuleForTab(this.editDraft, id, rule.withValues(rule.mode().next(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost()))
        ));
        this.hoverHints.add(new HoverHint(x1 + 7, curY, this.activeTab == Tab.ACTIVE ? halfW : FLOATING_INSP_W - 14, 14, ProgressionLocalization.tr("tip.swampwanderer.mode")));

        if (this.activeTab == Tab.ACTIVE) {
            String stackTxt = ProgressionLocalization.tr(rule.coexist() ? "button.swampwanderer.coexist_on" : "button.swampwanderer.coexist_off").getString();
            ProgressionUi.drawMiniButton(
                g, this.font, x1 + 9 + halfW, curY, halfW, 14, stackTxt, true, mouseX, mouseY,
                rule.coexist() ? 0xFF2D5148 : 0xFF383A44
            );
            this.customClicks.add(new UiClick(x1 + 9 + halfW, curY, halfW, 14, () ->
                this.editDraft.setActiveRule(id, rule.withCoexist(!rule.coexist()))
            ));
            this.hoverHints.add(new HoverHint(x1 + 9 + halfW, curY, halfW, 14, ProgressionLocalization.tr("tip.swampwanderer.coexist")));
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

        // Incompatible overrides (only on Active tab)
        if (this.activeTab == Tab.ACTIVE && curY + 24 <= maxY) {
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
        MagicSpellView magicView = this.magicById.get(refId);
        String name = refView != null ? refView.displayName().getString()
            : (magicView != null ? magicView.displayName().getString() : refId.getPath());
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
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 550.0f);
        RenderSystem.disableDepthTest();
        try {
        g.fill(0, 0, this.width, this.height, 0x88090A0D);
        int mw = Math.min(320, this.width - 24);
        int mh = Math.min(220, this.height - this.canvasY - 34);
        int mx = (this.width - mw) / 2;
        int my = Math.max(this.canvasY + 24, (this.height - mh) / 2);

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
        String[] filterKeys = activeFilterKeys();
        String locPrefix = activeFilterLocPrefix();
        for (int i = 0; i < filterKeys.length; i++) {
            String key = filterKeys[i];
            String locKey = (this.activeTab == Tab.MAGIC && "all".equals(key)) ? "filter.swampwanderer.all" : (locPrefix + key);
            Component lbl = ProgressionLocalization.tr(locKey);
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
        record PickerItem(ResourceLocation id, Component name, int color, ResourceLocation tex, boolean isMagic) {}
        List<PickerItem> list = new ArrayList<>();
        if (this.activeTab == Tab.MAGIC) {
            for (MagicSpellView spell : this.cachedMagicSpells) {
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
            String name = this.font.plainSubstrByWidth(item.name().getString(), listW - 86);
            g.drawString(this.font, name, listX + 26, ry + 7, 0xFFF2F4F8);
            if (alreadyPlaced) {
                g.drawString(this.font, "✓", listX + listW - 14, ry + 7, 0xFF5CE072);
            }

            if (ry + rowH > listY && ry < listY + listH) {
                int cy1 = Math.max(listY, ry);
                int cy2 = Math.min(listY + listH, ry + rowH);
                this.customClicks.add(new UiClick(listX, cy1, listW, cy2 - cy1, () -> {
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
                        this.selectedNodeId = entryNodeIdForTab(item.id());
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
        } finally {
            RenderSystem.enableDepthTest();
            g.pose().popPose();
        }
    }

    private void syncInspectorButtons() {
        if (this.dodgeStyleButton != null) {
            ClassType curBase = ProgressionClientState.getCenterClass();
            boolean showDodgeToggle = this.activeTab == Tab.SPECIALIZATION
                && !this.pickerOpen
                && curBase != null
                && curBase.isMulticlass();
            this.dodgeStyleButton.visible = showDodgeToggle;
            if (showDodgeToggle) {
                Component msg = Component.literal(
                    ProgressionClientState.isMulticlassEnderstep()
                        ? "✦ Ухил.: Ендерстеп (Мана)"
                        : "✦ Ухил.: Степ/Кувирок (Стам.)"
                );
                this.dodgeStyleButton.setMessage(msg);
                int dynW = Math.min(Math.max(120, this.canvasW - 12), Math.max(150, this.font.width(msg) + 14));
                this.dodgeStyleButton.setWidth(dynW);
                this.dodgeStyleButton.setX(this.canvasX + 6);
                boolean hasTopOverlay = !"overview".equals(this.selectedClassTreeId) || this.editingClassSlot != -1;
                this.dodgeStyleButton.setY(hasTopOverlay ? this.canvasY + 26 : this.canvasY + 6);
            }
        }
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

        if (this.editMode && isTreeTab()) {
            this.upgradeButton.active = true;
            ResourceLocation selId = nodeEntryId(node);
            boolean isLinking = selId != null && selId.equals(this.linkingChildSkillId);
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
        } else if (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null) {
            MagicSpellView view = node.magicSpell();
            ActiveRule rule = config.getMagicRule(view.id());
            boolean scrollUnlocked = ProgressionClientState.isMagicScrollUnlocked(view.id());
            if (!scrollUnlocked) {
                this.upgradeButton.active = false;
                this.upgradeButton.setMessage(Component.literal("Ще не вивчено"));
                if (this.equipButton != null) {
                    this.equipButton.active = false;
                    this.equipButton.setMessage(ProgressionLocalization.tr("button.swampwanderer.locked"));
                }
                return;
            }
            boolean alwaysActive = rule.mode() == SkillAvailability.ALWAYS_ACTIVE;
            boolean starter = rule.mode() == SkillAvailability.STARTER_LEARNED;
            boolean learned = alwaysActive || starter || ProgressionClientState.isMagicLearned(view.id());
            boolean prereqsMet = areMagicPrerequisitesMet(view.id(), config);
            int rawRank = ProgressionClientState.getMagicRank(view.id());
            int effectiveMax = ClassRules.getEffectiveMagicMaxLevel(ProgressionClientState.getData(), view.id(), rule.maxLevel());
            int rank = Math.min(rawRank, effectiveMax);
            int pts = ProgressionClientState.getMagicPoints();

            boolean maxed = learned && rank >= effectiveMax;
            this.upgradeButton.active = !maxed && pts >= rule.pointCost() && (learned || prereqsMet);
            this.upgradeButton.setMessage(!learned
                ? (!prereqsMet
                    ? ProgressionLocalization.tr("button.swampwanderer.locked")
                    : ProgressionLocalization.tr("button.swampwanderer.learn_pts", rule.pointCost()))
                : (maxed
                    ? (effectiveMax < rule.maxLevel()
                        ? Component.literal("🔒 Асасин (Перк 8)")
                        : ProgressionLocalization.tr("button.swampwanderer.max"))
                    : ProgressionLocalization.tr("button.swampwanderer.upgrade_pts", rule.pointCost())));
            if (this.equipButton != null) {
                boolean equipped = ProgressionClientState.isSpellEquipped(view.id());
                this.equipButton.active = learned;
                this.equipButton.setMessage(ProgressionLocalization.tr(
                    equipped ? "button.swampwanderer.unequip"
                        : (learned ? "button.swampwanderer.equip" : "button.swampwanderer.locked")
                ));
            }
        } else if (node.kind() == NodeKind.SPEC_BASE || node.kind() == NodeKind.SPEC_SUB) {
            if (this.upgradeButton != null) {
                this.upgradeButton.visible = false;
            }
            if (this.equipButton != null) {
                this.equipButton.visible = false;
            }
        } else if (node.kind() == NodeKind.SPEC_PERK) {
            ClassPerk perk = ProgressionTreeLayout.specPerk(node);
            if (perk != null) {
                ClassConfig classCfg = ClassConfigManager.get();
                int rank = ProgressionClientState.getClassData().getPerkRank(perk.id());
                int cost = perk.pointCost(classCfg);
                boolean maxed = rank >= perk.maxRank();
                boolean stageOk = perk.isImplementedInCurrentStage();
                ClassPerk prereq = perk.prerequisitePerk();
                boolean prereqOk = prereq == null || ProgressionClientState.getClassData().getPerkRank(prereq.id()) >= 1;
                boolean lvOk = ProgressionClientState.getRpgLevel() >= perk.requiredLevel();
                boolean ptsOk = ProgressionClientState.getSkillPoints() >= cost;
                this.upgradeButton.active = stageOk && !maxed && prereqOk && lvOk && ptsOk;
                this.upgradeButton.setMessage(Component.literal(
                    !stageOk ? "⏳ Етап 4"
                        : (maxed ? "✓ Макс."
                            : (!prereqOk ? "🔒 Потр. 35р."
                                : (!lvOk ? "🔒 Рів. " + perk.requiredLevel() + "+"
                                    : (!ptsOk ? "🔒 " + cost + " очк."
                                        : "▲ Покращити (" + cost + " очк.)"))))
                ));
            } else {
                this.upgradeButton.active = false;
            }
            if (this.equipButton != null) {
                this.equipButton.visible = false;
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
            double totalBonus = rule.cumulativeBonus(node.passiveStat(), rank);
            double stepAmount = rule.stepBonus(node.passiveStat(), stepRank);
            double stepMult = PassiveStat.stepMultiplier(node.passiveStat(), stepRank, rule.maxLevel());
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
        } else if (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null) {
            MagicSpellView spell = node.magicSpell();
            tip.add(node.label().copy().withStyle(ChatFormatting.GOLD));
            ActiveRule rule = config.getMagicRule(spell.id());
            int rank = ProgressionClientState.getMagicRank(spell.id());
            boolean learned = rule.mode() == SkillAvailability.ALWAYS_ACTIVE
                || rule.mode() == SkillAvailability.STARTER_LEARNED
                || ProgressionClientState.isMagicLearned(spell.id());
            tip.add(spell.roleName().copy().append(" • ").append(spell.schoolName()).withStyle(ChatFormatting.AQUA));
            tip.add(ProgressionLocalization.tr(
                learned ? "status.swampwanderer.learned" : "status.swampwanderer.locked"
            ).withStyle(learned ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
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
            for (int i = this.customClicks.size() - 1; i >= 0; i--) {
                UiClick click = this.customClicks.get(i);
                if (ProgressionUi.contains(click.x, click.y, click.w, click.h, mouseX, mouseY)) {
                    playClick();
                    click.action.run();
                    return true;
                }
            }
        } else if (button == 1) {
            for (int i = this.customRightClicks.size() - 1; i >= 0; i--) {
                UiClick click = this.customRightClicks.get(i);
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
            if (this.editMode && isTreeTab()) {
                if (button == 1) {
                    playClick();
                    openContextMenu((int) mouseX, (int) mouseY, hit);
                    return true;
                }
                if (button == 0 && isEditableNode(hit)) {
                    ResourceLocation hitId = nodeEntryId(hit);
                    if (this.incompatibleSourceSkillId != null && this.editDraft != null && this.activeTab == Tab.ACTIVE) {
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
                    if (Screen.hasShiftDown() && isEditableNode(getSelectedNode())) {
                        playClick();
                        toggleDependency(nodeEntryId(getSelectedNode()), hitId);
                        return true;
                    }
                    this.draggingSkillId = hitId;
                    this.selectedNodeId = hit.nodeId();
                    this.totalDragDistance = 0.0;
                    return true;
                }
            }
            if (this.activeTab == Tab.SPECIALIZATION && button == 1) {
                if (this.editingClassSlot != -1) {
                    this.editingClassSlot = -1;
                    playClick();
                    return true;
                }
                if ("overview".equals(this.selectedClassTreeId) && hit != null) {
                    if (hit.kind() == NodeKind.SPEC_BASE) {
                        ClassType base = ProgressionTreeLayout.specBase(hit);
                        if (base == ClassType.WARRIOR || base == ClassType.MAGE || base == ClassType.DUELIST || base == ClassType.BATTLE_MAGE) {
                            this.selectedClassTreeId = base.id();
                            this.selectedNodeId = null;
                            this.panX = 0.0f;
                            this.panY = 0.0f;
                            this.descScroll = 0;
                            rebuildGraphAndSelection();
                            syncInspectorButtons();
                            playClick();
                            return true;
                        }
                    } else if (hit.kind() == NodeKind.SPEC_SUB) {
                        SubclassType sub = ProgressionTreeLayout.specSubclass(hit);
                        if (sub != null) {
                            this.selectedClassTreeId = sub.id();
                            this.selectedNodeId = null;
                            this.panX = 0.0f;
                            this.panY = 0.0f;
                            this.descScroll = 0;
                            rebuildGraphAndSelection();
                            syncInspectorButtons();
                            playClick();
                            return true;
                        }
                    }
                } else if (!"overview".equals(this.selectedClassTreeId) && hit == null) {
                    this.selectedClassTreeId = "overview";
                    this.selectedNodeId = null;
                    this.panX = 0.0f;
                    this.panY = 0.0f;
                    this.descScroll = 0;
                    rebuildGraphAndSelection();
                    syncInspectorButtons();
                    playClick();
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
            ActiveNodeLayout old = getLayoutViewForTab(this.editDraft).get(this.draggingSkillId);
            if (old != null) {
                putNodeForTab(this.editDraft, this.draggingSkillId, new ActiveNodeLayout(wx, wy, old.dependencies()));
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
                if (this.activeTab == Tab.SPECIALIZATION && "overview".equals(this.selectedClassTreeId) && this.editingClassSlot != -1) {
                    if (clicked != null && isNodeEligibleForSlot(clicked, this.editingClassSlot)) {
                        int reqLv = clicked.kind() == NodeKind.SPEC_BASE
                            ? ProgressionTreeLayout.specBase(clicked).requiredLevel()
                            : ProgressionTreeLayout.specSubclass(clicked).requiredLevel();
                        if (ProgressionClientState.getRpgLevel() >= reqLv) {
                            String targetId = clicked.kind() == NodeKind.SPEC_BASE
                                ? ProgressionTreeLayout.specBase(clicked).id()
                                : ProgressionTreeLayout.specSubclass(clicked).id();
                            PacketDistributor.sendToServer(new SwitchClassSlotPayload(this.editingClassSlot, targetId));
                            this.editingClassSlot = -1;
                            this.selectedNodeId = null;
                            playClick();
                            syncInspectorButtons();
                            return true;
                        }
                    }
                    this.editingClassSlot = -1;
                    playClick();
                    return true;
                }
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
        if (this.activeTab == Tab.MAGIC && !this.editMode) {
            int leftW = Math.min(220, Math.max(150, (int) (this.canvasW * 0.42f)));
            int leftX = this.canvasX + 6;
            if (ProgressionUi.contains(leftX, this.canvasY + 6, leftW, this.canvasH - 12, mouseX, mouseY)) {
                this.magicGridScroll = Math.max(0, this.magicGridScroll - (int) (scrollY * 22));
                return true;
            }
            if (ProgressionUi.contains(this.inspX, this.inspY, this.canvasX + this.canvasW - 6 - this.inspX, this.inspH, mouseX, mouseY)) {
                this.descScroll = Math.max(0, this.descScroll - (int) (scrollY * 14));
                return true;
            }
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

    private static final class ThemedButton extends Button {
        private ThemedButton(int x, int y, int width, int height, Component message, OnPress onPress) {
            super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            ProgressionUi.drawThemedWidgetButton(
                g,
                Minecraft.getInstance().font,
                getX(),
                getY(),
                getWidth(),
                getHeight(),
                getMessage(),
                this.active,
                this.active && isHoveredOrFocused()
            );
        }
    }
}
