package com.swampwanderer.client;

import com.swampwanderer.classes.ClassConfig;
import com.swampwanderer.classes.ClassConfigManager;
import com.swampwanderer.classes.ClassPerk;
import com.swampwanderer.client.ProgressionTreeLayout.NodeKind;
import com.swampwanderer.client.ProgressionTreeLayout.TreeGraph;
import com.swampwanderer.client.ProgressionTreeLayout.TreeNode;
import com.swampwanderer.compat.EpicFightSkillBridge;
import com.swampwanderer.compat.EpicFightSkillBridge.ActiveSkillView;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.progression.PassiveStat;
import com.swampwanderer.progression.ProgressionCombatHudPayloads.UpgradeClassPerkPayload;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveNodeLayout;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionCorePayloads.ActiveSkillActionPayload;
import com.swampwanderer.progression.ProgressionCorePayloads.EquipBuiltInSpellPayload;
import com.swampwanderer.progression.ProgressionCorePayloads.UpgradePassivePayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Full-screen FTB Quests-style progression screen shell coordinating the tree canvas,
 * Witcher magic view, class specialization slots, floating inspector, edit-mode modals, and input.
 */
public class ProgressionScreen extends Screen {
    public enum Tab {
        PASSIVE,
        ACTIVE,
        MAGIC,
        SPECIALIZATION
    }

    static final int TOP_BAR_H = 24;
    static final int RAIL_W = 22;
    static final int DRAWER_W = 132;
    static final int FLOATING_INSP_W = 178;
    static final String[] FILTER_KEYS = {"all", "dodge", "guard", "mover", "identity"};
    static final String[] MAGIC_FILTER_KEYS = {"all", "attack", "defense", "summon", "control", "utility"};

    record UiClick(int x, int y, int w, int h, Runnable action) {}
    record HoverHint(int x, int y, int w, int h, List<FormattedCharSequence> lines) {
        HoverHint(int x, int y, int w, int h, Component text) {
            this(x, y, w, h, List.of(text.getVisualOrderText()));
        }
    }
    record CtxEntry(Component label, int accentColor, Runnable action) {}

    Tab activeTab;
    String focusCategory = "all";
    String selectedNodeId;
    boolean chaptersOpen = true;
    int drawerBuffsScroll = 0;
    int drawerBuffsMaxScroll = 0;
    PassiveStat pendingAdvanceStat;
    int pendingAdvanceBeforeRank;

    boolean editMode = false;
    ProgressionConfig editDraft;
    ResourceLocation draggingSkillId;
    ResourceLocation linkingChildSkillId;
    ResourceLocation incompatibleSourceSkillId;
    boolean pickerOpen = false;
    String pickerFilter = "all";
    String pickerQuery = "";
    int pickerScroll = 0;
    float pickerTargetX = 0.0f;
    float pickerTargetY = 0.0f;
    ResourceLocation pickerPendingParentId;
    EditBox pickerSearchBox;

    boolean ctxOpen = false;
    int ctxX = 0;
    int ctxY = 0;
    final List<CtxEntry> ctxEntries = new ArrayList<>();

    float panX = 0.0f;
    float panY = 0.0f;
    float zoom = 1.0f;
    boolean draggingCanvas = false;
    double totalDragDistance;

    int canvasX;
    int canvasY;
    int canvasW;
    int canvasH;

    int inspX;
    int inspY;
    int inspH;
    int descScroll = 0;
    int magicGridScroll = 0;
    ResourceLocation lastClickedMagicId = null;
    long lastClickedMagicMs = 0L;
    String selectedClassTreeId = "overview";
    byte editingClassSlot = -1;
    ThemedButton dodgeStyleButton;

    List<ActiveSkillView> cachedSkills = List.of();
    Map<ResourceLocation, ActiveSkillView> skillsById = Map.of();
    List<MagicSpellView> cachedMagicSpells = List.of();
    Map<ResourceLocation, MagicSpellView> magicById = Map.of();
    TreeGraph currentGraph = new TreeGraph(List.of(), Map.of());
    final List<UiClick> customClicks = new ArrayList<>();
    final List<UiClick> customRightClicks = new ArrayList<>();
    final List<HoverHint> hoverHints = new ArrayList<>();

    Button upgradeButton;
    Button equipButton;
    private long lastGraphSyncVersion = -1L;
    private Tab lastGraphTab = null;
    private String lastGraphClassTreeId = null;
    boolean graphDirty = true;

    public ProgressionScreen(Tab initialTab) {
        super(ProgressionLocalization.tr("screen.swampwanderer.progression.title"));
        this.activeTab = initialTab;
    }

    Font font() {
        return this.font;
    }

    Minecraft mc() {
        return this.minecraft;
    }

    void clearScreenWidgets() {
        this.clearWidgets();
    }

    <T extends GuiEventListener & Renderable & NarratableEntry> T attachWidget(T widget) {
        return this.addRenderableWidget(widget);
    }

    <T extends GuiEventListener & NarratableEntry> T attachManualRenderWidget(T widget) {
        return this.addWidget(widget);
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

    void populateWidgets() {
        ProgressionChromeAndWidgets.populateWidgets(this);
    }

    boolean isTreeTab() {
        return this.activeTab == Tab.ACTIVE || this.activeTab == Tab.MAGIC;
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

    String[] activeFilterKeys() {
        return this.activeTab == Tab.MAGIC ? MAGIC_FILTER_KEYS : FILTER_KEYS;
    }

    String activeFilterLocPrefix() {
        return this.activeTab == Tab.MAGIC ? "magic_role.swampwanderer." : "filter.swampwanderer.";
    }

    ActiveRule getRuleForTab(ProgressionConfig cfg, ResourceLocation id) {
        return this.activeTab == Tab.MAGIC ? cfg.getMagicRule(id) : cfg.getActiveRule(id);
    }

    void setRuleForTab(ProgressionConfig cfg, ResourceLocation id, ActiveRule rule) {
        if (this.activeTab == Tab.MAGIC) {
            cfg.setMagicRule(id, rule);
        } else {
            cfg.setActiveRule(id, rule);
        }
    }

    Map<ResourceLocation, ActiveNodeLayout> getLayoutViewForTab(ProgressionConfig cfg) {
        return this.activeTab == Tab.MAGIC ? cfg.getMagicTreeLayoutView() : cfg.getActiveTreeLayoutView();
    }

    void setLayoutForTab(ProgressionConfig cfg, Map<ResourceLocation, ActiveNodeLayout> layout) {
        if (this.activeTab == Tab.MAGIC) {
            cfg.setMagicTreeLayout(layout);
            cfg.setCustomMagicTreeEnabled(true);
        } else {
            cfg.setActiveTreeLayout(layout);
            cfg.setCustomActiveTreeEnabled(true);
        }
    }

    void putNodeForTab(ProgressionConfig cfg, ResourceLocation id, ActiveNodeLayout node) {
        if (this.activeTab == Tab.MAGIC) {
            cfg.putMagicNode(id, node);
        } else {
            cfg.putActiveNode(id, node);
        }
    }

    void removeNodeForTab(ProgressionConfig cfg, ResourceLocation id) {
        if (this.activeTab == Tab.MAGIC) {
            cfg.removeMagicNode(id);
        } else {
            cfg.removeActiveNode(id);
        }
    }

    Map<ResourceLocation, ActiveNodeLayout> exportDefaultLayoutForTab(ProgressionConfig cfg) {
        return this.activeTab == Tab.MAGIC
            ? ProgressionTreeLayout.exportDefaultMagicLayout(this.cachedMagicSpells, cfg)
            : ProgressionTreeLayout.exportDefaultActiveLayout(this.cachedSkills, cfg);
    }

    String entryNodeIdForTab(ResourceLocation id) {
        return this.activeTab == Tab.MAGIC
            ? ProgressionTreeLayout.magicSpellNodeId(id)
            : ProgressionTreeLayout.activeSkillNodeId(id);
    }

    void updateLayoutBounds() {
        this.canvasX = RAIL_W + DRAWER_W + 2;
        this.canvasY = TOP_BAR_H + (this.editMode && isTreeTab() ? 21 : 1);
        int specReserve = this.activeTab == Tab.SPECIALIZATION ? 54 : 0;
        this.canvasW = Math.max(120, this.width - (RAIL_W * 2) - DRAWER_W - 3 - specReserve);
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

    ProgressionConfig activeConfig() {
        return this.editMode && this.editDraft != null ? this.editDraft : ProgressionClientState.getConfig();
    }

    void switchTab(Tab tab) {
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
        ProgressionEditTreeController.closeSkillPicker(this);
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

    void rebuildGraphAndSelection() {
        this.graphDirty = false;
        this.lastGraphSyncVersion = ProgressionClientState.getSyncVersion();
        this.lastGraphTab = this.activeTab;
        this.lastGraphClassTreeId = this.selectedClassTreeId;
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

    String findNextPassiveStepId(PassiveStat stat, ProgressionConfig config) {
        int maxLevel = Math.max(1, config.getPassiveRule(stat).maxLevel());
        int rank = ProgressionClientState.getPassiveRank(stat);
        String candidate = ProgressionTreeLayout.passiveStepNodeId(stat, Math.min(maxLevel, rank + 1));
        return this.currentGraph.byId().containsKey(candidate) ? candidate : null;
    }

    void resetCameraForTab() {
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

    void onInspectorUpgrade() {
        TreeNode node = getSelectedNode();
        if (node == null) {
            return;
        }
        if (node.kind() == NodeKind.PASSIVE_STAT && node.passiveStat() != null) {
            this.pendingAdvanceStat = node.passiveStat();
            this.pendingAdvanceBeforeRank = ProgressionClientState.getPassiveRank(node.passiveStat());
            PacketDistributor.sendToServer(new UpgradePassivePayload(node.passiveStat().id(), Screen.hasShiftDown()));
        } else if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            PacketDistributor.sendToServer(new ActiveSkillActionPayload(
                node.activeSkill().id(), ActiveSkillActionPayload.ACTION_UPGRADE
            ));
        } else if (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null) {
            PacketDistributor.sendToServer(new ActiveSkillActionPayload(
                node.magicSpell().id(), ActiveSkillActionPayload.ACTION_UPGRADE_MAGIC
            ));
        } else if (node.kind() == NodeKind.SPEC_PERK) {
            ClassPerk perk = ProgressionTreeLayout.specPerk(node);
            if (perk != null && perk.isImplementedInCurrentStage()) {
                int rank = ProgressionClientState.getClassData().getPerkRank(perk.id());
                ClassConfig cfg = ClassConfigManager.get();
                if (rank < perk.maxRank()
                    && ProgressionClientState.getRpgLevel() >= perk.requiredLevel()
                    && ProgressionClientState.getSkillPoints() >= perk.pointCost(cfg)) {
                    PacketDistributor.sendToServer(new UpgradeClassPerkPayload(perk.id(), Screen.hasShiftDown()));
                }
            }
        }
    }

    void onInspectorEquip() {
        TreeNode node = getSelectedNode();
        if (node == null || node.kind() == NodeKind.SPEC_BASE || node.kind() == NodeKind.SPEC_SUB || node.kind() == NodeKind.SPEC_PERK) {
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

    TreeNode getSelectedNode() {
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
        if (this.graphDirty
                || this.lastGraphSyncVersion != ProgressionClientState.getSyncVersion()
                || this.lastGraphTab != this.activeTab
                || !java.util.Objects.equals(this.lastGraphClassTreeId, this.selectedClassTreeId)) {
            rebuildGraphAndSelection();
        }
        ProgressionInspectorView.syncInspectorButtons(this);

        super.render(g, mouseX, mouseY, partialTick);
        ProgressionChromeAndWidgets.renderTopBarInfo(this, g);
        TreeNode hoveredNode = null;
        if (this.activeTab == Tab.MAGIC && !this.editMode) {
            ProgressionMagicTabView.renderWitcherMagicScreen(this, g, mouseX, mouseY);
        } else {
            hoveredNode = ProgressionTreeCanvasView.renderTreeCanvas(this, g, mouseX, mouseY);
            if (this.activeTab == Tab.SPECIALIZATION) {
                ProgressionClassTabView.renderClassModeOverlay(this, g, mouseX, mouseY);
                ProgressionClassTabView.renderSpecializationSlots(this, g, mouseX, mouseY);
            }
        }
        ProgressionChromeAndWidgets.renderRailsAndDrawer(this, g, mouseX, mouseY);

        if (!this.pickerOpen && getSelectedNode() != null && !(this.activeTab == Tab.MAGIC && !this.editMode)) {
            ProgressionInspectorView.renderFloatingInspector(this, g, mouseX, mouseY);
        }

        if (this.pickerOpen) {
            ProgressionEditTreeController.renderSkillPickerModal(this, g, mouseX, mouseY);
        } else if (this.ctxOpen) {
            ProgressionEditTreeController.renderContextMenu(this, g, mouseX, mouseY);
        } else if (!ProgressionChromeAndWidgets.renderActiveHoverHint(this, g, mouseX, mouseY)
                && hoveredNode != null && hoveredNode.selectable()) {
            ProgressionTreeCanvasView.renderNodeHoverTooltip(this, g, hoveredNode, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean handled = ProgressionInputController.mouseClicked(this, mouseX, mouseY, button);
        if (this.editMode) {
            this.graphDirty = true;
        }
        return handled;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        boolean handled = ProgressionInputController.mouseDragged(this, mouseX, mouseY, button, dragX, dragY);
        if (this.editMode && this.draggingSkillId != null) {
            this.graphDirty = true;
        }
        return handled;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        boolean handled = ProgressionInputController.mouseReleased(this, mouseX, mouseY, button);
        if (this.editMode) {
            this.graphDirty = true;
        }
        return handled;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return ProgressionInputController.mouseScrolled(this, mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return ProgressionInputController.keyPressed(this, keyCode, scanCode, modifiers);
    }

    boolean superMouseClicked(double mx, double my, int btn) {
        return super.mouseClicked(mx, my, btn);
    }

    boolean superMouseDragged(double mx, double my, int btn, double dx, double dy) {
        return super.mouseDragged(mx, my, btn, dx, dy);
    }

    boolean superMouseReleased(double mx, double my, int btn) {
        return super.mouseReleased(mx, my, btn);
    }

    boolean superMouseScrolled(double mx, double my, double sx, double sy) {
        return super.mouseScrolled(mx, my, sx, sy);
    }

    boolean superKeyPressed(int kc, int sc, int mod) {
        return super.keyPressed(kc, sc, mod);
    }

    void playClick() {
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    static final class ThemedButton extends Button {
        ThemedButton(int x, int y, int width, int height, Component message, OnPress onPress) {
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
