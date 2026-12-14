package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.swampwanderer.client.ProgressionTreeLayout.NodeKind;
import com.swampwanderer.client.ProgressionTreeLayout.TreeGraph;
import com.swampwanderer.client.ProgressionTreeLayout.TreeNode;
import com.swampwanderer.compat.EpicFightSkillBridge;
import com.swampwanderer.compat.EpicFightSkillBridge.ActiveSkillView;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.progression.PassiveStat;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import com.swampwanderer.progression.ProgressionNetwork;
import com.swampwanderer.progression.ProgressionNetwork.SelectSpecializationPayload;
import com.swampwanderer.progression.ProgressionNetwork.SetDodgeStylePayload;
import com.swampwanderer.progression.SpecializationType;
import com.swampwanderer.progression.SpecializationType.BaseClass;
import com.swampwanderer.progression.SpecializationType.Subclass;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

/**
 * Full-screen FTB Quests-style progression screen with semi-transparent canvas,
 * collapsible left chapter drawer, specialization slots, and pan/zoom tree navigation.
 * Delegates Magic Tab, Inspector/Tooltips, and FTB Edit Mode to focused collaborators.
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
    static final int DRAWER_W = 104;
    static final int FLOATING_INSP_W = 178;
    static final String[] FILTER_KEYS = {"all", "dodge", "guard", "mover", "identity"};
    static final String[] MAGIC_FILTER_KEYS = {"all", "attack", "defense", "summon", "control", "utility"};

    record UiClick(int x, int y, int w, int h, Runnable action) {}
    record HoverHint(int x, int y, int w, int h, Component text) {}

    Tab activeTab;
    String focusCategory = "all";
    String selectedNodeId;
    private boolean chaptersOpen = false;
    PassiveStat pendingAdvanceStat;
    int pendingAdvanceBeforeRank;

    float panX = 0.0f;
    float panY = 0.0f;
    float zoom = 1.0f;
    private boolean draggingCanvas = false;
    double totalDragDistance;

    int canvasX;
    int canvasY;
    int canvasW;
    int canvasH;

    ThemedButton dodgeStyleButton;

    List<ActiveSkillView> cachedSkills = List.of();
    Map<ResourceLocation, ActiveSkillView> skillsById = Map.of();
    List<MagicSpellView> cachedMagicSpells = List.of();
    Map<ResourceLocation, MagicSpellView> magicById = Map.of();
    private TreeGraph currentGraph = new TreeGraph(List.of(), Map.of());
    final List<UiClick> customClicks = new ArrayList<>();
    final List<UiClick> customRightClicks = new ArrayList<>();
    final List<HoverHint> hoverHints = new ArrayList<>();

    final ProgressionMagicTab magicTab = new ProgressionMagicTab(this);
    final ProgressionInspector inspector = new ProgressionInspector(this);
    final ProgressionTreeEditor treeEditor = new ProgressionTreeEditor(this);

    public ProgressionScreen(Tab initialTab) {
        super(ProgressionLocalization.tr("screen.swampwanderer.progression.title"));
        this.activeTab = initialTab;
    }

    Font uiFont() {
        return this.font;
    }

    <T extends GuiEventListener & Renderable & NarratableEntry> T addChildWidget(T widget) {
        return addRenderableWidget(widget);
    }

    void focusWidget(GuiEventListener listener) {
        this.setFocused(listener);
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

    boolean isTreeTab() {
        return this.activeTab == Tab.ACTIVE || this.activeTab == Tab.MAGIC;
    }

    void updateLayoutBounds() {
        this.canvasX = RAIL_W + 1;
        this.canvasY = TOP_BAR_H + (this.treeEditor.editMode && isTreeTab() ? 21 : 1);
        int specReserve = this.activeTab == Tab.SPECIALIZATION ? 54 : 0;
        this.canvasW = Math.max(120, this.width - (RAIL_W * 2) - 2 - specReserve);
        this.canvasH = Math.max(100, this.height - this.canvasY);
        this.inspector.updateBounds(this.treeEditor.editMode, isTreeTab());
    }

    ProgressionConfig activeConfig() {
        return this.treeEditor.editMode && this.treeEditor.editDraft != null
            ? this.treeEditor.editDraft
            : ProgressionClientState.getConfig();
    }

    private void switchTab(Tab tab) {
        if (this.activeTab == tab) {
            return;
        }
        this.activeTab = tab;
        this.treeEditor.resetState();
        this.focusCategory = "all";
        this.selectedNodeId = null;
        this.pendingAdvanceStat = null;
        this.inspector.descScroll = 0;
        this.magicTab.resetScroll();
        updateLayoutBounds();
        rebuildGraphAndSelection();
        resetCameraForTab();
        populateWidgets();
    }

    void rebuildGraphAndSelection() {
        ProgressionConfig config = activeConfig();
        this.currentGraph = switch (this.activeTab) {
            case PASSIVE -> ProgressionTreeLayout.buildPassiveTree(config);
            case ACTIVE -> ProgressionTreeLayout.buildActiveTree(this.cachedSkills, config);
            case MAGIC -> ProgressionTreeLayout.buildMagicTree(this.cachedMagicSpells, config);
            case SPECIALIZATION -> ProgressionTreeLayout.buildSpecializationTree();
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

    void populateWidgets() {
        this.clearWidgets();

        // Top navigation tabs integrated cleanly into FTB Quests top bar
        addRenderableWidget(new InventoryTabWidget(
            () -> 0, () -> 0, 4, 2, 62, 20,
            ProgressionLocalization.tr("tab.swampwanderer.inventory"), false, 0xFFB89B62,
            () -> {
                InventoryTabsHandler.setCraftingMode(false);
                if (this.minecraft != null && this.minecraft.player != null) {
                    this.minecraft.setScreen(new InventoryScreen(this.minecraft.player));
                }
            }
        ));
        addRenderableWidget(new InventoryTabWidget(
            () -> 0, () -> 0, 68, 2, 66, 20,
            ProgressionLocalization.tr("tab.swampwanderer.crafting"), false, 0xFFD49A4A,
            () -> {
                InventoryTabsHandler.setCraftingMode(true);
                if (this.minecraft != null && this.minecraft.player != null) {
                    this.minecraft.setScreen(new InventoryScreen(this.minecraft.player));
                }
            }
        ));
        addRenderableWidget(new InventoryTabWidget(
            () -> 0, () -> 0, 136, 2, 74, 20,
            ProgressionLocalization.tr("tab.swampwanderer.progression_short"), true, 0xFFD4AF37,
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

        this.treeEditor.addToolbarWidgets();

        this.dodgeStyleButton = new ThemedButton(
            RAIL_W + 8,
            TOP_BAR_H + 6,
            156,
            16,
            Component.literal("Ухилення"),
            btn -> PacketDistributor.sendToServer(
                new SetDodgeStylePayload(!ProgressionClientState.isMulticlassEnderstep())
            )
        );
        this.dodgeStyleButton.setTooltip(Tooltip.create(Component.literal(
            "Перемкнути тип ухилення для мультикласу:\n• Степ/Кувирок (2 етапи, витрачає стаміну)\n• Ендерстеп (1 натискання, витрачає ману)"
        )));
        this.dodgeStyleButton.visible = false;
        addRenderableWidget(this.dodgeStyleButton);

        this.treeEditor.initPickerSearchBox();
        this.inspector.createButtons(this.treeEditor.editMode, isTreeTab());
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
        rebuildGraphAndSelection();
        this.inspector.syncButtons();

        super.render(g, mouseX, mouseY, partialTick);
        renderTopBarInfo(g);
        TreeNode hoveredNode = null;
        if (this.activeTab == Tab.MAGIC && !this.treeEditor.editMode) {
            this.magicTab.render(g, mouseX, mouseY);
        } else {
            hoveredNode = renderTreeCanvas(g, mouseX, mouseY);
            if (this.activeTab == Tab.SPECIALIZATION) {
                renderSpecializationSlots(g, mouseX, mouseY);
            }
        }
        renderRailsAndDrawer(g, mouseX, mouseY);

        if (!this.treeEditor.pickerOpen && getSelectedNode() != null && !(this.activeTab == Tab.MAGIC && !this.treeEditor.editMode)) {
            this.inspector.renderFloatingInspector(g, mouseX, mouseY);
        }

        if (this.treeEditor.pickerOpen) {
            this.treeEditor.renderSkillPickerModal(g, mouseX, mouseY);
        } else if (this.treeEditor.ctxOpen) {
            this.treeEditor.renderContextMenu(g, mouseX, mouseY);
        } else if (!renderActiveHoverHint(g, mouseX, mouseY) && hoveredNode != null && hoveredNode.selectable()) {
            this.inspector.renderNodeHoverTooltip(g, hoveredNode, mouseX, mouseY);
        }
    }

    private void renderSpecializationSlots(GuiGraphics g, int mouseX, int mouseY) {
        BaseClass curBase = ProgressionClientState.getBaseClass();
        Subclass curMage = ProgressionClientState.getActiveMageSubclass();
        Subclass curWar = ProgressionClientState.getActiveWarriorSubclass();
        boolean isMulticlass = curBase != null && curBase.isHybridMulticlass();

        int panelW = 54;
        int px = this.width - RAIL_W - panelW;
        int py = this.canvasY;
        int panelH = this.height - py;

        // Solid dark background + vertical separator line from main canvas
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

        int topLineCol = curBase != null ? InventoryThemeConfig.accentSoft(0xCC) : 0xFF3A3D4A;
        int botLineCol = isMulticlass ? InventoryThemeConfig.accentSoft(0xCC) : 0xFF2B2D36;
        g.fill(cx - 1, cy1 + radius + 2, cx + 1, cyMid - radius - 2, topLineCol);
        g.fill(cx - 1, cyMid + radius + 2, cx + 1, cy2 - radius - 2, botLineCol);

        // Top Circle: Subclass 1
        Subclass slot1Sub = (curBase == BaseClass.WARRIOR) ? curWar : curMage;
        boolean slot1Locked = curBase == null;
        String slot1Hint = (curBase == BaseClass.WARRIOR)
            ? "Слот підкласу\n§7Асасин, Берсерк або Танк (Рів. 5+)"
            : (isMulticlass
                ? "Підклас 1 (Магія)\n§7Алхімік, Хілер або Маг Стихій (Рів. 5+)"
                : "Слот підкласу\n§7Алхімік, Хілер або Маг Стихій (Рів. 5+)");
        renderSpecEquipSlot(
            g, sx, sy1, slotSize,
            slot1Sub != null ? ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/spec_sub_" + slot1Sub.id() + ".png") : null,
            slot1Sub != null ? slot1Sub.fillColor() : InventoryThemeConfig.border(),
            slot1Sub != null ? (ProgressionClientState.getSubclassRank(slot1Sub) + "/" + slot1Sub.maxRank()) : "",
            slot1Locked,
            slot1Locked
                ? Component.literal("Слот підкласу 1\n§cСпочатку оберіть клас посередині")
                : (slot1Sub != null
                    ? Component.literal("Підклас: " + ProgressionLocalization.tr(slot1Sub.titleKey()).getString() + " (" + ProgressionClientState.getSubclassRank(slot1Sub) + "/" + slot1Sub.maxRank() + ")\n§7ЛКМ: інспектор • ПКМ: зняти")
                    : Component.literal(slot1Hint)),
            mouseX, mouseY,
            () -> {
                if (slot1Sub != null) {
                    this.selectedNodeId = "spec:sub:" + slot1Sub.id();
                    this.inspector.descScroll = 0;
                    this.inspector.syncButtons();
                }
            },
            () -> {
                if (slot1Sub != null) {
                    PacketDistributor.sendToServer(new SelectSpecializationPayload(curBase == null ? "" : curBase.id(), slot1Sub.id()));
                }
            }
        );

        // Middle Circle: Base Class / Multiclass
        renderSpecEquipSlot(
            g, sx, syMid, slotSize,
            curBase != null ? ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/spec_base_" + curBase.id() + ".png") : null,
            curBase != null ? curBase.ringColor() : InventoryThemeConfig.border(),
            curBase != null ? (ProgressionClientState.getBaseClassRank(curBase) + "/" + curBase.maxRank()) : "",
            false,
            curBase != null
                ? Component.literal((isMulticlass ? "Мультиклас: " : "Клас: ") + ProgressionLocalization.tr(curBase.titleKey()).getString() + " (" + ProgressionClientState.getBaseClassRank(curBase) + "/" + curBase.maxRank() + ")\n§7ЛКМ: інспектор • ПКМ: зняти")
                : Component.literal("Слот класу / мультикласу\n§7Оберіть Воїна, Мага, Дуелянта або Бойового Мага"),
            mouseX, mouseY,
            () -> {
                if (curBase != null) {
                    this.selectedNodeId = "spec:base:" + curBase.id();
                    this.inspector.descScroll = 0;
                    this.inspector.syncButtons();
                }
            },
            () -> {
                if (curBase != null) {
                    PacketDistributor.sendToServer(new SelectSpecializationPayload("", ""));
                }
            }
        );

        // Bottom Circle: Subclass 2 (Multiclass only; locked with padlock for Warrior/Mage)
        Subclass slot2Sub = isMulticlass ? curWar : null;
        boolean slot2Locked = !isMulticlass;
        renderSpecEquipSlot(
            g, sx, sy2, slotSize,
            slot2Sub != null ? ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/spec_sub_" + slot2Sub.id() + ".png") : null,
            slot2Sub != null ? slot2Sub.fillColor() : InventoryThemeConfig.border(),
            slot2Sub != null ? (ProgressionClientState.getSubclassRank(slot2Sub) + "/" + slot2Sub.maxRank()) : "",
            slot2Locked,
            slot2Locked
                ? Component.literal("Підклас 2 (Заблоковано 🔒)\n§cДоступно лише при виборі мультикласу (Дуелянт / Бойовий Маг)")
                : (slot2Sub != null
                    ? Component.literal("Підклас 2: " + ProgressionLocalization.tr(slot2Sub.titleKey()).getString() + " (" + ProgressionClientState.getSubclassRank(slot2Sub) + "/" + slot2Sub.maxRank() + ")\n§7ЛКМ: інспектор • ПКМ: зняти")
                    : Component.literal("Підклас 2 (Бій)\n§7Асасин, Берсерк або Танк (Рів. 5+)")),
            mouseX, mouseY,
            () -> {
                if (slot2Sub != null) {
                    this.selectedNodeId = "spec:sub:" + slot2Sub.id();
                    this.inspector.descScroll = 0;
                    this.inspector.syncButtons();
                }
            },
            () -> {
                if (slot2Sub != null) {
                    PacketDistributor.sendToServer(new SelectSpecializationPayload(curBase.id(), slot2Sub.id()));
                }
            }
        );
    }

    private void renderSpecEquipSlot(
        GuiGraphics g, int x, int y, int size,
        ResourceLocation tex, int borderColor, String rankLabel, boolean locked,
        Component tip, int mouseX, int mouseY,
        Runnable onLeft, Runnable onRight
    ) {
        int cx = x + size / 2;
        int cy = y + size / 2;
        int radius = size / 2;
        boolean hovered = ProgressionUi.contains(x, y, size, size, mouseX, mouseY);
        int ringCol = locked ? 0xFF3B3E4A : (hovered ? InventoryThemeConfig.accent() : borderColor);
        if (hovered && !locked) {
            drawCircleRing(g, cx, cy, radius + 2, 1.0f, 0x66FFFFFF);
        }
        drawCircleRing(g, cx, cy, radius, 1.4f, ringCol);

        if (tex != null && !locked) {
            int iconSize = Math.round(size * 0.68f);
            g.blit(tex, cx - iconSize / 2, cy - iconSize / 2, iconSize, iconSize, 0.0f, 0.0f, 64, 64, 64, 64);
            if (!rankLabel.isEmpty()) {
                g.drawCenteredString(this.font, rankLabel, cx, y + size + 2, 0xFFF2F4F8);
            }
        } else {
            g.drawCenteredString(this.font, locked ? "🔒" : "+", cx, cy - 4, locked ? 0xFF6B6F7E : 0xFF9EA4B3);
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
                g.renderComponentTooltip(this.font, List.of(hint.text), mouseX, mouseY);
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
        int bg = 0xFF1B1C24;
        int accent = 0xFFD4AF37;
        g.fill(badgeX, 5, badgeX + w + 8, 19, bg);
        g.fill(badgeX, 5, badgeX + w + 8, 6, accent);
        g.drawString(this.font, ptsText, badgeX + 4, 8, 0xFFF2F4F8);

        int rpgLvl = ProgressionClientState.getRpgLevel();
        int rpgXp = ProgressionClientState.getRpgXp();
        int rpgNext = ProgressionClientState.getRpgXpNext();
        Component lvlText = ProgressionLocalization.tr("screen.swampwanderer.rpg_level", rpgLvl, rpgXp, rpgNext);
        int lw = this.font.width(lvlText);
        int lvlX = badgeX - lw - 14;
        if (lvlX > 260) {
            g.fill(lvlX, 5, lvlX + lw + 8, 19, 0xFF1D1729);
            g.fill(lvlX, 5, lvlX + lw + 8, 6, 0xFFB07CE8);
            float pct = Math.max(0.0f, Math.min(1.0f, (float) rpgXp / Math.max(1, rpgNext)));
            int barW = Math.round((lw + 6) * pct);
            if (barW > 0) {
                g.fill(lvlX + 1, 17, lvlX + 1 + barW, 19, 0xFFB07CE8);
            }
            g.drawString(this.font, lvlText, lvlX + 4, 8, 0xFFEAD8FF);
        }

        if (this.treeEditor.editMode && isTreeTab()) {
            g.fill(RAIL_W + 1, TOP_BAR_H + 1, this.width - RAIL_W - 1, TOP_BAR_H + 20, 0xE61C1E26);
            g.fill(RAIL_W + 1, TOP_BAR_H + 20, this.width - RAIL_W - 1, TOP_BAR_H + 21, 0xFF5A4932);
        }
    }

    private void renderRailsAndDrawer(GuiGraphics g, int mouseX, int mouseY) {
        boolean pickerOpen = this.treeEditor.pickerOpen;

        // Left edge FTB Quests chapter toggle arrow
        int arrowY = this.height / 2 - 14;
        boolean hoverArrow = !pickerOpen && ProgressionUi.contains(0, arrowY, RAIL_W, 28, mouseX, mouseY);
        g.fill(1, arrowY, RAIL_W - 1, arrowY + 28, hoverArrow ? InventoryThemeConfig.buttonTop(false, true) : InventoryThemeConfig.buttonTop(false, false));
        g.drawCenteredString(this.font, this.chaptersOpen ? "◀" : "▶", RAIL_W / 2, arrowY + 10, InventoryThemeConfig.text());
        this.customClicks.add(new UiClick(0, arrowY, RAIL_W, 28, () -> this.chaptersOpen = !this.chaptersOpen));
        this.hoverHints.add(new HoverHint(0, arrowY, RAIL_W, 28, ProgressionLocalization.tr("tip.swampwanderer.chapters")));

        // Bottom-right FTB Quests Edit Mode Pencil icon (only for Creative/OP on Active/Magic tabs)
        Player player = this.minecraft != null ? this.minecraft.player : null;
        if (isTreeTab() && ProgressionNetwork.canUseDevMenu(player)) {
            int px = this.width - RAIL_W + 3;
            int py = this.height - 20;
            boolean hoverPen = !pickerOpen && ProgressionUi.contains(px - 2, py - 2, 18, 18, mouseX, mouseY);
            g.fill(px - 1, py - 1, px + 15, py + 15, this.treeEditor.editMode ? InventoryThemeConfig.buttonTop(true, false) : InventoryThemeConfig.buttonTop(false, hoverPen));
            ProgressionUi.drawFtbPencilIcon(g, px + 2, py + 2, this.treeEditor.editMode);
            this.customClicks.add(new UiClick(px - 2, py - 2, 18, 18, this.treeEditor::toggleEditMode));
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
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f pose = g.pose().last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        int steps = 48;
        for (int i = 0; i <= steps; i++) {
            double ang = (2.0 * Math.PI * i) / steps;
            float cos = (float) Math.cos(ang);
            float sin = (float) Math.sin(ang);
            buf.addVertex(pose, cx + cos * outer, cy + sin * outer, 0.0f).setColor(cr, cg, cb, a);
            buf.addVertex(pose, cx + cos * inner, cy + sin * inner, 0.0f).setColor(cr, cg, cb, a);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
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

    private int addDrawerTabRow(
        GuiGraphics g, int x, int y, int w, int h, Tab tab, Component label, int accentColor, int mouseX, int mouseY
    ) {
        boolean selected = this.activeTab == tab;
        boolean hovered = !this.treeEditor.pickerOpen && ProgressionUi.contains(x, y, w, h, mouseX, mouseY);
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

    private TreeNode renderTreeCanvas(GuiGraphics g, int mouseX, int mouseY) {
        int x1 = this.canvasX;
        int y1 = this.canvasY;
        int x2 = x1 + this.canvasW;
        int y2 = y1 + this.canvasH;

        float centerX = x1 + this.canvasW * 0.5f + this.panX * this.zoom;
        float centerY = y1 + this.canvasH * 0.5f + this.panY * this.zoom;

        TreeNode hovered = null;
        boolean insideCanvas = !this.treeEditor.pickerOpen
            && !(this.chaptersOpen && mouseX <= RAIL_W + DRAWER_W + 2)
            && !(getSelectedNode() != null && this.inspector.containsFloatingCard(mouseX, mouseY))
            && ProgressionUi.contains(x1, y1, this.canvasW, this.canvasH, mouseX, mouseY);
        ProgressionConfig config = activeConfig();

        g.enableScissor(x1, y1, x2, y2);

        // Solid deep matte dark background with subtle edge depth vignette
        g.fillGradient(x1, y1, x2, y2, 0xFF0B0B10, 0xFF060609);
        g.fill(x1, y1, x2, y1 + 4, 0x55000000);
        g.fill(x1, y2 - 4, x2, y2, 0x55000000);
        g.fill(x1, y1, x1 + 4, y2, 0x44000000);
        g.fill(x2 - 4, y1, x2, y2, 0x44000000);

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
                    lineColor = edgeFocus ? (activeEdge ? 0xDD56C96E : 0xDDFFD875) : 0x16FFFFFF;
                    thickness = edgeFocus ? 2.0f : 1.0f;
                } else {
                    lineColor = activeEdge
                        ? 0xFF56C96E
                        : (nextEdge ? 0xFFC29842 : 0xFF565B6B);
                    thickness = activeEdge ? 2.2f : 1.5f;
                }
                ProgressionUi.drawDependencyLine(g, sx1, sy1, sx2, sy2, lineColor, thickness, drawArrows);
            }
        }

        // Live link preview line in Edit Mode
        if (this.treeEditor.editMode && (this.treeEditor.linkingChildSkillId != null || this.treeEditor.incompatibleSourceSkillId != null)) {
            ResourceLocation srcId = this.treeEditor.linkingChildSkillId != null
                ? this.treeEditor.linkingChildSkillId
                : this.treeEditor.incompatibleSourceSkillId;
            TreeNode srcNode = this.currentGraph.byId().get(this.treeEditor.entryNodeIdForTab(srcId));
            if (srcNode != null) {
                float sx = centerX + srcNode.x() * this.zoom;
                float sy = centerY + srcNode.y() * this.zoom;
                int previewColor = this.treeEditor.linkingChildSkillId != null ? 0xFFF2C264 : 0xFFE06C6C;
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
            this.treeEditor.editMode ? "screen.swampwanderer.edit_hint" : "screen.swampwanderer.tree.hint"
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
            BaseClass curBase = ProgressionClientState.getBaseClass();
            boolean compatible;
            if (node.kind() == NodeKind.SPEC_BASE) {
                compatible = true;
            } else {
                Subclass sub = ProgressionTreeLayout.specSubclass(node);
                compatible = curBase == null || sub == null || SpecializationType.isCompatible(curBase, sub);
            }
            if (selected) {
                drawCircleRing(g, cx, cy, radius + 3, 1.2f, InventoryThemeConfig.accentSoft(0xCC));
            } else if (hovered) {
                drawCircleRing(g, cx, cy, radius + 2, 1.0f, 0x66FFFFFF);
            }
            int ringCol = unlocked ? InventoryThemeConfig.accent() : (compatible ? node.accentColor() : dimArgb(node.accentColor(), 0.38f));
            drawCircleRing(g, cx, cy, radius, 1.4f, ringCol);
            if (node.texture() != null) {
                int iconSize = Math.max(10, Math.round(size * 0.68f));
                if (!compatible) {
                    g.setColor(0.45f, 0.45f, 0.50f, 1.0f);
                }
                g.blit(node.texture(), cx - iconSize / 2, cy - iconSize / 2, iconSize, iconSize, 0.0f, 0.0f, 64, 64, 64, 64);
                g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
            }
            if (unlocked) {
                ProgressionUi.drawFtbCheckmark(g, x + size, y);
            }
            return;
        }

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
            if (!unlocked && !this.treeEditor.editMode) {
                g.setColor(0.50f, 0.50f, 0.56f, 1.0f);
            }
            g.blit(node.texture(), x + pad, y + pad, iconSize, iconSize, 0.0f, 0.0f, 128, 128, 128, 128);
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        } else if (node.kind() == NodeKind.MAGIC_SPELL && node.texture() != null) {
            int pad = Math.max(2, Math.round(size * 0.12f));
            int iconSize = Math.max(8, size - pad * 2);
            if (!unlocked && !this.treeEditor.editMode) {
                g.setColor(0.50f, 0.50f, 0.56f, 1.0f);
            }
            g.blit(node.texture(), x + pad, y + pad, iconSize, iconSize, 0.0f, 0.0f, 16, 16, 16, 16);
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        } else if (node.kind() == NodeKind.SPEC_PERK && node.texture() != null) {
            int pad = Math.max(2, Math.round(size * 0.10f));
            int iconSize = Math.max(8, size - pad * 2);
            if (!unlocked && !this.treeEditor.editMode) {
                g.setColor(0.55f, 0.55f, 0.62f, 1.0f);
            }
            g.blit(node.texture(), x + pad, y + pad, iconSize, iconSize, 0.0f, 0.0f, 64, 64, 64, 64);
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        } else if ((node.kind() == NodeKind.PASSIVE_STAT || (node.kind() == NodeKind.CATEGORY_HUB && node.passiveStat() != null)) && node.texture() != null) {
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
        } else if (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null) {
            if (unlocked) {
                ProgressionUi.drawFtbCheckmark(g, x + size, y);
            }
            if (equipped) {
                g.fill(x + 2, y + 2, x + 6, y + 6, 0xFF67F0B2);
            }
        }
    }

    boolean isNodeUnlocked(TreeNode node, ProgressionConfig config) {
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
            BaseClass b = ProgressionTreeLayout.specBase(node);
            return b != null && b == ProgressionClientState.getBaseClass();
        }
        if (node.kind() == NodeKind.SPEC_SUB) {
            Subclass s = ProgressionTreeLayout.specSubclass(node);
            return s != null && ProgressionClientState.isSubclassActive(s);
        }
        if (node.kind() == NodeKind.SPEC_PERK) {
            int rk = ProgressionTreeLayout.specPerkRank(node);
            BaseClass pb = ProgressionTreeLayout.specPerkBase(node);
            if (pb != null) {
                return rk <= ProgressionClientState.getBaseClassRank(pb);
            }
            Subclass ps = ProgressionTreeLayout.specPerkSub(node);
            if (ps != null) {
                return rk <= ProgressionClientState.getSubclassRank(ps);
            }
            return false;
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

    boolean areActivePrerequisitesMet(ResourceLocation skillId, ProgressionConfig config) {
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

    boolean areMagicPrerequisitesMet(ResourceLocation spellId, ProgressionConfig config) {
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

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.treeEditor.handleModalClick(mouseX, mouseY, button)) {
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
            if (this.treeEditor.handleCanvasClick(mouseX, mouseY, button, hit)) {
                return true;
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
        if (this.treeEditor.handleMouseDragged(mouseX, mouseY, button, dragX, dragY)) {
            return true;
        }
        if (this.draggingCanvas && button == 0) {
            this.totalDragDistance += Math.hypot(dragX, dragY);
            clampAndSetPan(this.panX + (float) dragX / this.zoom, this.panY + (float) dragY / this.zoom);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    float screenToWorldX(double mouseX) {
        float centerX = this.canvasX + this.canvasW * 0.5f + this.panX * this.zoom;
        return (float) ((mouseX - centerX) / this.zoom);
    }

    float screenToWorldY(double mouseY) {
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
        if (this.treeEditor.handleMouseReleased(button)) {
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
                    this.inspector.descScroll = 0;
                    this.inspector.syncButtons();
                    return true;
                } else if (clicked != null && clicked.kind() == NodeKind.CATEGORY_HUB && clicked.passiveStat() != null) {
                    String nextStepId = findNextPassiveStepId(clicked.passiveStat(), activeConfig());
                    if (nextStepId != null) {
                        playClick();
                        this.selectedNodeId = nextStepId;
                        this.pendingAdvanceStat = null;
                        this.inspector.descScroll = 0;
                        this.inspector.syncButtons();
                        return true;
                    }
                } else {
                    // Clicking empty canvas closes floating inspector like FTB Quests
                    this.selectedNodeId = null;
                    this.treeEditor.clearTransientLinks();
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
        if (this.treeEditor.handleMouseScrolled(scrollY)) {
            return true;
        }
        if (this.magicTab.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        if (this.inspector.mouseScrolled(mouseX, mouseY, scrollY)) {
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
        if (this.treeEditor.pickerOpen) {
            if (keyCode == 256) {
                this.treeEditor.closeSkillPicker();
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (this.treeEditor.handleKeyPressed(keyCode)) {
            return true;
        }
        if (getSelectedNode() != null && keyCode == 256) {
            this.selectedNodeId = null;
            this.treeEditor.clearTransientLinks();
            return true;
        }
        Minecraft mc = this.minecraft;
        if (mc != null && (mc.options.keyInventory.matches(keyCode, scanCode)
            || CombatKeyHandler.OPEN_PROGRESSION_KEY.matches(keyCode, scanCode))) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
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
