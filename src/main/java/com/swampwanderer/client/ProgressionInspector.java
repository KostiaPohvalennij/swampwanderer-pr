package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.swampwanderer.client.ProgressionScreen.Tab;
import com.swampwanderer.client.ProgressionScreen.ThemedButton;
import com.swampwanderer.client.ProgressionScreen.UiClick;
import com.swampwanderer.client.ProgressionTreeLayout.NodeKind;
import com.swampwanderer.client.ProgressionTreeLayout.TreeNode;
import com.swampwanderer.compat.EpicFightSkillBridge.ActiveSkillView;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.progression.PassiveStat;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionConfig.PassiveRule;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import com.swampwanderer.progression.ProgressionNetwork.ActiveSkillActionPayload;
import com.swampwanderer.progression.ProgressionNetwork.EquipBuiltInSpellPayload;
import com.swampwanderer.progression.ProgressionNetwork.SelectSpecializationPayload;
import com.swampwanderer.progression.ProgressionNetwork.UpgradePassivePayload;
import com.swampwanderer.progression.ProgressionNetwork.UpgradeSpecNodePayload;
import com.swampwanderer.progression.SpecializationText;
import com.swampwanderer.progression.SpecializationType;
import com.swampwanderer.progression.SpecializationType.BaseClass;
import com.swampwanderer.progression.SpecializationType.Subclass;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Floating node inspector card, action buttons (learn/upgrade/equip/spec),
 * and hover tooltips for {@link ProgressionScreen}.
 */
final class ProgressionInspector {
    private final ProgressionScreen screen;
    Button upgradeButton;
    Button equipButton;
    int inspX;
    int inspY;
    int inspH;
    int descScroll = 0;

    ProgressionInspector(ProgressionScreen screen) {
        this.screen = screen;
    }

    void updateBounds(boolean editMode, boolean isTreeTab) {
        this.inspX = this.screen.canvasX + this.screen.canvasW - ProgressionScreen.FLOATING_INSP_W - 6;
        this.inspY = this.screen.canvasY + 6;
        this.inspH = Math.min(editMode ? 248 : 206, this.screen.canvasH - 14);
        if (this.screen.activeTab == Tab.MAGIC && !editMode) {
            int leftW = Math.min(220, Math.max(150, (int) (this.screen.canvasW * 0.42f)));
            int rightX = this.screen.canvasX + 6 + leftW + 8;
            this.inspX = rightX;
            this.inspH = Math.min(116, Math.max(94, (int) (this.screen.canvasH * 0.38f)));
            this.inspY = this.screen.canvasY + this.screen.canvasH - this.inspH - 6;
        }
    }

    void createButtons(boolean editMode, boolean isTreeTab) {
        int bx = this.inspX + 6;
        int bw = ProgressionScreen.FLOATING_INSP_W - 12;
        if (editMode && isTreeTab) {
            this.upgradeButton = this.screen.addChildWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.link_parent"),
                btn -> this.screen.treeEditor.toggleLinkModeForSelected()
            ).bounds(bx, this.inspY + this.inspH - 42, bw, 17)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.link_parent")))
                .build());
            this.equipButton = this.screen.addChildWidget(Button.builder(
                ProgressionLocalization.tr("button.swampwanderer.remove_node"),
                btn -> this.screen.treeEditor.removeSelectedFromCustomTree()
            ).bounds(bx, this.inspY + this.inspH - 22, bw, 17)
                .tooltip(Tooltip.create(ProgressionLocalization.tr("tip.swampwanderer.remove_node")))
                .build());
        } else if (isTreeTab) {
            int inspW = (this.screen.activeTab == Tab.MAGIC && !editMode)
                ? Math.max(150, this.screen.canvasX + this.screen.canvasW - this.inspX - 6)
                : ProgressionScreen.FLOATING_INSP_W;
            int btnW = (this.screen.activeTab == Tab.MAGIC && !editMode) ? Math.max(70, (inspW - 18) / 2) : bw;
            if (this.screen.activeTab == Tab.MAGIC && !editMode) {
                this.upgradeButton = this.screen.addChildWidget(new ThemedButton(bx, this.inspY + this.inspH - 22, btnW, 17, Component.literal("..."), btn -> onUpgrade()));
                this.equipButton = this.screen.addChildWidget(new ThemedButton(bx + btnW + 6, this.inspY + this.inspH - 22, btnW, 17, Component.literal("..."), btn -> onEquip()));
            } else {
                this.upgradeButton = this.screen.addChildWidget(new ThemedButton(bx, this.inspY + this.inspH - 42, bw, 17, Component.literal("..."), btn -> onUpgrade()));
                this.equipButton = this.screen.addChildWidget(new ThemedButton(bx, this.inspY + this.inspH - 22, bw, 17, Component.literal("..."), btn -> onEquip()));
            }
        } else {
            this.upgradeButton = this.screen.addChildWidget(new ThemedButton(bx, this.inspY + this.inspH - 24, bw, 18, Component.literal("..."), btn -> onUpgrade()));
            this.equipButton = null;
        }
    }

    boolean containsFloatingCard(double mouseX, double mouseY) {
        return ProgressionUi.contains(this.inspX, this.inspY, ProgressionScreen.FLOATING_INSP_W, this.inspH, mouseX, mouseY);
    }

    boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (this.screen.getSelectedNode() != null && containsFloatingCard(mouseX, mouseY)) {
            this.descScroll = Math.max(0, this.descScroll - (int) (scrollY * 14));
            return true;
        }
        return false;
    }

    void onUpgrade() {
        TreeNode node = this.screen.getSelectedNode();
        if (node == null) {
            return;
        }
        if (node.kind() == NodeKind.PASSIVE_STAT && node.passiveStat() != null) {
            this.screen.pendingAdvanceStat = node.passiveStat();
            this.screen.pendingAdvanceBeforeRank = ProgressionClientState.getPassiveRank(node.passiveStat());
            PacketDistributor.sendToServer(new UpgradePassivePayload(node.passiveStat().id()));
        } else if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            PacketDistributor.sendToServer(new ActiveSkillActionPayload(
                node.activeSkill().id(), ActiveSkillActionPayload.ACTION_UPGRADE
            ));
        } else if (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null) {
            PacketDistributor.sendToServer(new ActiveSkillActionPayload(
                node.magicSpell().id(), ActiveSkillActionPayload.ACTION_UPGRADE_MAGIC
            ));
        } else if (node.kind() == NodeKind.SPEC_BASE) {
            BaseClass base = ProgressionTreeLayout.specBase(node);
            if (base != null) {
                BaseClass curBase = ProgressionClientState.getBaseClass();
                BaseClass nextBase = (curBase == base) ? null : base;
                PacketDistributor.sendToServer(new SelectSpecializationPayload(
                    nextBase == null ? "" : nextBase.id(),
                    ""
                ));
            }
        } else if (node.kind() == NodeKind.SPEC_SUB) {
            Subclass sub = ProgressionTreeLayout.specSubclass(node);
            if (sub != null) {
                BaseClass curBase = ProgressionClientState.getBaseClass();
                if (curBase != null && !SpecializationType.isCompatible(curBase, sub)) {
                    return;
                }
                if (!ProgressionClientState.isSubclassActive(sub)
                    && !SpecializationType.canUnlockSubclass(ProgressionClientState.getRpgLevel())) {
                    return;
                }
                PacketDistributor.sendToServer(new SelectSpecializationPayload(
                    curBase == null ? "" : curBase.id(),
                    sub.id()
                ));
            }
        } else if (node.kind() == NodeKind.SPEC_PERK) {
            BaseClass perkBase = ProgressionTreeLayout.specPerkBase(node);
            Subclass perkSub = ProgressionTreeLayout.specPerkSub(node);
            int perkRank = ProgressionTreeLayout.specPerkRank(node);
            if (perkBase != null && perkBase == ProgressionClientState.getBaseClass()) {
                if (perkRank == ProgressionClientState.getBaseClassRank(perkBase) + 1) {
                    PacketDistributor.sendToServer(new UpgradeSpecNodePayload(UpgradeSpecNodePayload.TARGET_BASE));
                }
            } else if (perkSub != null && ProgressionClientState.isSubclassActive(perkSub)) {
                if (perkRank == ProgressionClientState.getSubclassRank(perkSub) + 1) {
                    byte target = perkSub.isMageGroup() ? UpgradeSpecNodePayload.TARGET_SUBCLASS : UpgradeSpecNodePayload.TARGET_BRIDGE;
                    PacketDistributor.sendToServer(new UpgradeSpecNodePayload(target));
                }
            }
        }
    }

    void onEquip() {
        TreeNode node = this.screen.getSelectedNode();
        if (node == null) {
            return;
        }
        if (node.kind() == NodeKind.SPEC_BASE) {
            BaseClass base = ProgressionTreeLayout.specBase(node);
            if (base != null && base == ProgressionClientState.getBaseClass()) {
                PacketDistributor.sendToServer(new UpgradeSpecNodePayload(UpgradeSpecNodePayload.TARGET_BASE));
            }
            return;
        }
        if (node.kind() == NodeKind.SPEC_SUB) {
            Subclass sub = ProgressionTreeLayout.specSubclass(node);
            if (sub != null && ProgressionClientState.isSubclassActive(sub)) {
                byte target = sub.isMageGroup() ? UpgradeSpecNodePayload.TARGET_SUBCLASS : UpgradeSpecNodePayload.TARGET_BRIDGE;
                PacketDistributor.sendToServer(new UpgradeSpecNodePayload(target));
            }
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

    void renderFloatingInspector(GuiGraphics g, int mouseX, int mouseY) {
        TreeNode node = this.screen.getSelectedNode();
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
        Font font = this.screen.uiFont();
        int x1 = this.inspX;
        int y1 = this.inspY;
        int x2 = x1 + ProgressionScreen.FLOATING_INSP_W;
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
        ProgressionUi.drawMiniButton(g, font, closeX, closeY, 11, 11, "x", true, mouseX, mouseY, 0xFF3E292E);
        this.screen.customClicks.add(new UiClick(closeX, closeY, 11, 11, () -> {
            this.screen.selectedNodeId = null;
            this.screen.treeEditor.clearTransientLinks();
        }));

        ProgressionConfig config = this.screen.activeConfig();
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
        int titleW = ProgressionScreen.FLOATING_INSP_W - (titleX - x1) - 18;
        List<FormattedCharSequence> titleLines = font.split(inspTitle, titleW);
        for (int i = 0; i < Math.min(3, titleLines.size()); i++) {
            g.drawString(font, titleLines.get(i), titleX, iy + 2 + i * 10, 0xFFF2F4F8);
        }

        int curY = iy + iconBox + 6;
        g.fill(x1 + 6, curY, x2 - 6, curY + 1, 0xFF2E303A);
        curY += 5;

        if (this.screen.treeEditor.editMode && this.screen.treeEditor.isEditableNode(node)) {
            this.screen.treeEditor.renderEditInspector(g, this.screen.treeEditor.nodeEntryId(node), x1, curY, y2, mouseX, mouseY);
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

            g.drawString(font, ProgressionLocalization.tr(
                "tooltip.swampwanderer.rank_info", rank, rule.maxLevel(), PassiveStat.formatAmount(totalBonus)
            ), x1 + 7, curY, 0xFF7BE3FF);
            curY += 10;
            g.drawString(font, ProgressionLocalization.tr(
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
            g.drawString(font, stepStatusLine, x1 + 7, curY, stepStatusColor);
            curY += 10;
            g.drawString(font, ProgressionLocalization.tr("tooltip.swampwanderer.cost_points", rule.pointCost()),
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
            boolean prereqsMet = this.screen.areActivePrerequisitesMet(view.id(), config);

            g.drawString(font, view.categoryName(), x1 + 7, curY, view.accentColor());
            curY += 10;
            g.drawString(
                font,
                ProgressionLocalization.tr("mode.swampwanderer." + rule.mode().name()),
                x1 + 7, curY, alwaysActive ? 0xFF7DE8A5 : (starter ? 0xFF7BE3FF : 0xFFE8C868)
            );
            curY += 10;
            g.drawString(
                font,
                ProgressionLocalization.tr(rule.coexist() ? "button.swampwanderer.coexist_on" : "button.swampwanderer.coexist_off"),
                x1 + 7, curY, rule.coexist() ? 0xFF67F0B2 : 0xFF9EA4B3
            );
            curY += 10;
            String statusKey = equipped ? "status.swampwanderer.equipped"
                : (learned ? "status.swampwanderer.learned"
                : (!prereqsMet ? "status.swampwanderer.requires_parent" : "status.swampwanderer.locked"));
            int statusCol = equipped ? 0xFF67F0B2 : (learned ? 0xFFF2D272 : (!prereqsMet ? 0xFFE07A7A : 0xFF8B8E9C));
            g.drawString(font, ProgressionLocalization.tr(statusKey), x1 + 7, curY, statusCol);
            curY += 10;
            g.drawString(
                font,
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
            boolean prereqsMet = this.screen.areMagicPrerequisitesMet(view.id(), config);

            g.drawString(font, view.roleName().copy().append(" • ").append(view.schoolName()), x1 + 7, curY, view.accentColor());
            curY += 10;
            g.drawString(
                font,
                ProgressionLocalization.tr("mode.swampwanderer." + rule.mode().name()),
                x1 + 7, curY, alwaysActive ? 0xFF7DE8A5 : (starter ? 0xFF7BE3FF : 0xFFE8C868)
            );
            curY += 10;
            String statusKey = learned ? "status.swampwanderer.learned"
                : (!prereqsMet ? "status.swampwanderer.requires_parent" : "status.swampwanderer.locked");
            int statusCol = learned ? 0xFFF2D272 : (!prereqsMet ? 0xFFE07A7A : 0xFF8B8E9C);
            g.drawString(font, ProgressionLocalization.tr(statusKey), x1 + 7, curY, statusCol);
            curY += 10;
            g.drawString(
                font,
                ProgressionLocalization.tr("screen.swampwanderer.active.rank", rank, rule.maxLevel())
                    .copy().append(" (-" + (rank * rule.reductionPerLevelPercent()) + "% мана)"),
                x1 + 7, curY, 0xFFD0A3FF
            );
            curY += 12;
            description = view.description().getString().isBlank()
                ? ProgressionLocalization.tr("screen.swampwanderer.no_magic_description")
                : view.description();
        } else if (node.kind() == NodeKind.SPEC_BASE || node.kind() == NodeKind.SPEC_SUB) {
            BaseClass curBase = ProgressionClientState.getBaseClass();
            boolean isActive = this.screen.isNodeUnlocked(node, config);
            g.drawString(
                font,
                Component.literal(node.kind() == NodeKind.SPEC_BASE
                    ? (ProgressionTreeLayout.specBase(node).isHybridMulticlass() ? "Мультиклас" : "Базовий клас")
                    : "Підспеціалізація"),
                x1 + 7, curY, node.accentColor()
            );
            curY += 11;
            boolean lockedByLevel = node.kind() == NodeKind.SPEC_SUB
                && !isActive
                && !SpecializationType.canUnlockSubclass(ProgressionClientState.getRpgLevel());
            String statusText = isActive
                ? "Статус: Обрано"
                : (lockedByLevel ? "Статус: Потрібен Рів. " + SpecializationType.SUBCLASS_UNLOCK_LEVEL : "Статус: Доступно");
            int statusCol = isActive ? 0xFF67F0B2 : (lockedByLevel ? 0xFFE89A4A : 0xFF9EA4B3);
            g.drawString(font, Component.literal(statusText), x1 + 7, curY, statusCol);
            curY += 11;
            if (node.kind() == NodeKind.SPEC_BASE) {
                BaseClass b = ProgressionTreeLayout.specBase(node);
                int rk = ProgressionClientState.getBaseClassRank(b);
                String lbl = rk > 0 ? (SpecializationText.getNodeTitle(b, rk) + " (" + rk + "/" + b.maxRank() + ")") : ("Перки: 0/" + b.maxRank());
                g.drawString(font, Component.literal(lbl), x1 + 7, curY, InventoryThemeConfig.accent());
                curY += 11;
            } else if (node.kind() == NodeKind.SPEC_SUB) {
                Subclass s = ProgressionTreeLayout.specSubclass(node);
                int rk = ProgressionClientState.getSubclassRank(s);
                String lbl = rk > 0 ? (SpecializationText.getNodeTitle(s, rk) + " (" + rk + "/" + s.maxRank() + ")") : ("Перки: 0/" + s.maxRank());
                g.drawString(font, Component.literal(lbl), x1 + 7, curY, InventoryThemeConfig.accent());
                curY += 11;
            }
            boolean anySubActive = ProgressionClientState.getActiveMageSubclass() != null || ProgressionClientState.getActiveWarriorSubclass() != null;
            if (curBase != null && anySubActive) {
                String ratioStr = curBase.isHybridMulticlass() ? "Спадок: 50% • Гілки: 80%" : "Спадок: 50% • Підклас: 100%";
                g.drawString(font, Component.literal(ratioStr), x1 + 7, curY, InventoryThemeConfig.accent());
                curY += 11;
            }
            String descKey = node.kind() == NodeKind.SPEC_BASE
                ? ProgressionTreeLayout.specBase(node).descKey()
                : ProgressionTreeLayout.specSubclass(node).descKey();
            StringBuilder sb = new StringBuilder(ProgressionLocalization.tr(descKey).getString());
            List<String> buffs = SpecializationText.buildBuffSummaryLines(ProgressionClientState.getData());
            if (!buffs.isEmpty()) {
                sb.append("\n\n§rАктивні ефекти:");
                for (String b : buffs) {
                    String col = b.startsWith("Дебаф") ? "§c" : "§a";
                    sb.append("\n").append(col).append("• ").append(b);
                }
            }
            description = Component.literal(sb.toString());
        } else if (node.kind() == NodeKind.SPEC_PERK) {
            BaseClass pb = ProgressionTreeLayout.specPerkBase(node);
            Subclass ps = ProgressionTreeLayout.specPerkSub(node);
            int rk = ProgressionTreeLayout.specPerkRank(node);
            boolean unlocked = this.screen.isNodeUnlocked(node, config);
            String ownerName = pb != null ? ProgressionLocalization.tr(pb.titleKey()).getString()
                : (ps != null ? ProgressionLocalization.tr(ps.titleKey()).getString() : "");
            g.drawString(font, Component.literal(ownerName + " • Перк " + rk), x1 + 7, curY, node.accentColor());
            curY += 11;
            g.drawString(
                font,
                Component.literal(unlocked ? "Статус: Вивчено" : "Статус: Доступно після попереднього"),
                x1 + 7, curY, unlocked ? 0xFF67F0B2 : 0xFF9EA4B3
            );
            curY += 11;
            List<String> buffs = pb != null
                ? SpecializationText.buildPerkSummaryLines(pb, rk)
                : SpecializationText.buildPerkSummaryLines(ps, rk);
            StringBuilder sb = new StringBuilder();
            for (String b : buffs) {
                if (!sb.isEmpty()) sb.append("\n");
                sb.append("§a• ").append(b);
            }
            description = Component.literal(sb.toString());
        } else {
            return;
        }

        int actionTop = this.screen.isTreeTab() ? (y2 - 46) : (y2 - 28);
        int descH = Math.max(12, actionTop - curY - 4);
        List<FormattedCharSequence> descLines = font.split(description, ProgressionScreen.FLOATING_INSP_W - 14);
        int maxDescScroll = Math.max(0, descLines.size() * 10 - descH);
        this.descScroll = Math.max(0, Math.min(maxDescScroll, this.descScroll));

        g.enableScissor(x1 + 5, curY, x2 - 5, curY + descH);
        for (int i = 0; i < descLines.size(); i++) {
            int dy = curY + i * 10 - this.descScroll;
            if (dy + 10 >= curY && dy <= curY + descH) {
                g.drawString(font, descLines.get(i), x1 + 7, dy, 0xFFB5B9C6);
            }
        }
        g.disableScissor();
    }

    void syncButtons() {
        boolean pickerOpen = this.screen.treeEditor.pickerOpen;
        if (this.screen.dodgeStyleButton != null) {
            BaseClass curBase = ProgressionClientState.getBaseClass();
            boolean showDodgeToggle = this.screen.activeTab == Tab.SPECIALIZATION
                && !pickerOpen
                && curBase != null
                && curBase.isHybridMulticlass();
            this.screen.dodgeStyleButton.visible = showDodgeToggle;
            if (showDodgeToggle) {
                this.screen.dodgeStyleButton.setMessage(Component.literal(
                    ProgressionClientState.isMulticlassEnderstep()
                        ? "✦ Ухилення: Ендерстеп (Мана)"
                        : "✦ Ухилення: Степ/Кувирок (Стам.)"
                ));
            }
        }
        TreeNode node = this.screen.getSelectedNode();
        boolean showCard = node != null && node.selectable() && !pickerOpen;
        if (this.upgradeButton != null) {
            this.upgradeButton.visible = showCard;
        }
        if (this.equipButton != null) {
            this.equipButton.visible = showCard;
        }
        if (!showCard || this.upgradeButton == null) {
            return;
        }

        if (this.screen.treeEditor.editMode && this.screen.isTreeTab()) {
            this.upgradeButton.active = true;
            ResourceLocation selId = this.screen.treeEditor.nodeEntryId(node);
            boolean isLinking = selId != null && selId.equals(this.screen.treeEditor.linkingChildSkillId);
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
            boolean prereqsMet = this.screen.areActivePrerequisitesMet(view.id(), config);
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
            boolean alwaysActive = rule.mode() == SkillAvailability.ALWAYS_ACTIVE;
            boolean starter = rule.mode() == SkillAvailability.STARTER_LEARNED;
            boolean learned = alwaysActive || starter || ProgressionClientState.isMagicLearned(view.id());
            boolean prereqsMet = this.screen.areMagicPrerequisitesMet(view.id(), config);
            int rawRank = ProgressionClientState.getMagicRank(view.id());
            int effectiveMax = SpecializationType.getEffectiveMagicMaxLevel(ProgressionClientState.getData(), view.id(), rule.maxLevel());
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
            boolean isActive = this.screen.isNodeUnlocked(node, config);
            BaseClass curBase = ProgressionClientState.getBaseClass();
            boolean incompatible = node.kind() == NodeKind.SPEC_SUB
                && curBase != null
                && !SpecializationType.isCompatible(curBase, ProgressionTreeLayout.specSubclass(node));
            boolean lockedByLevel = node.kind() == NodeKind.SPEC_SUB
                && !isActive
                && !SpecializationType.canUnlockSubclass(ProgressionClientState.getRpgLevel());
            this.upgradeButton.active = !lockedByLevel && !incompatible;
            this.upgradeButton.setMessage(Component.literal(
                isActive ? "✕ Зняти"
                    : (incompatible ? "🔒 Несумісно"
                        : (lockedByLevel ? "🔒 Рів. " + SpecializationType.SUBCLASS_UNLOCK_LEVEL + "+" : "✦ Обрати"))
            ));
            if (this.equipButton != null) {
                this.equipButton.visible = false;
            }
        } else if (node.kind() == NodeKind.SPEC_PERK) {
            BaseClass pb = ProgressionTreeLayout.specPerkBase(node);
            Subclass ps = ProgressionTreeLayout.specPerkSub(node);
            int rk = ProgressionTreeLayout.specPerkRank(node);
            int curRk = 0;
            boolean ownerActive = false;
            if (pb != null) {
                ownerActive = (pb == ProgressionClientState.getBaseClass());
                curRk = ProgressionClientState.getBaseClassRank(pb);
            } else if (ps != null) {
                ownerActive = ProgressionClientState.isSubclassActive(ps);
                curRk = ProgressionClientState.getSubclassRank(ps);
            }
            boolean learned = rk <= curRk;
            boolean nextStep = ownerActive && rk == curRk + 1;
            boolean canAfford = ProgressionClientState.getSkillPoints() >= 1;
            this.upgradeButton.active = nextStep && canAfford;
            this.upgradeButton.setMessage(Component.literal(
                learned ? "✓ Вивчено"
                    : (!ownerActive ? "🔒 Спочатку клас"
                        : (nextStep ? "▲ Вивчити (1 очк.)" : "🔒 Потрібен вузол " + (rk - 1)))
            ));
            if (this.equipButton != null) {
                this.equipButton.visible = false;
            }
        }
    }

    void renderNodeHoverTooltip(GuiGraphics g, TreeNode node, int mouseX, int mouseY) {
        ProgressionConfig config = this.screen.activeConfig();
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
        g.renderComponentTooltip(this.screen.uiFont(), tip, mouseX, mouseY);
    }
}
