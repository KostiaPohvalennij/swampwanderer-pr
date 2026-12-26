package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.swampwanderer.classes.ClassConfig;
import com.swampwanderer.classes.ClassConfigManager;
import com.swampwanderer.classes.ClassPerk;
import com.swampwanderer.classes.ClassRules;
import com.swampwanderer.classes.ClassStatCalculator;
import com.swampwanderer.classes.ClassType;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.client.ProgressionScreen.Tab;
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
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/**
 * Floating FTB Quests ViewQuest inspector card and dynamic Upgrade/Equip/DodgeStyle button sync.
 */
final class ProgressionInspectorView {
    private ProgressionInspectorView() {}

    static void renderFloatingInspector(ProgressionScreen s, GuiGraphics g, int mouseX, int mouseY) {
        TreeNode node = s.getSelectedNode();
        if (node == null) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 500.0f);
        RenderSystem.disableDepthTest();
        try {
            renderFloatingInspectorInner(s, g, node, mouseX, mouseY);
            if (s.upgradeButton != null && s.upgradeButton.visible) {
                s.upgradeButton.render(g, mouseX, mouseY, 0.0f);
            }
            if (s.equipButton != null && s.equipButton.visible) {
                s.equipButton.render(g, mouseX, mouseY, 0.0f);
            }
        } finally {
            RenderSystem.enableDepthTest();
            g.pose().popPose();
        }
    }

    private static void renderFloatingInspectorInner(ProgressionScreen s, GuiGraphics g, TreeNode node, int mouseX, int mouseY) {
        int x1 = s.inspX;
        int y1 = s.inspY;
        int x2 = x1 + ProgressionScreen.FLOATING_INSP_W;
        int y2 = y1 + s.inspH;

        g.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1, InventoryThemeConfig.outlineDark());
        g.fill(x1, y1, x2, y2, InventoryThemeConfig.panelOverlay(0xF5));
        g.fill(x1, y1, x2, y1 + 1, InventoryThemeConfig.border());
        g.fill(x1, y2 - 1, x2, y2, InventoryThemeConfig.border());
        g.fill(x1, y1, x1 + 1, y2, InventoryThemeConfig.border());
        g.fill(x2 - 1, y1, x2, y2, InventoryThemeConfig.border());

        int closeX = x2 - 15;
        int closeY = y1 + 4;
        ProgressionUi.drawMiniButton(g, s.font(), closeX, closeY, 11, 11, "x", true, mouseX, mouseY, InventoryThemeConfig.statusNegativeBg());
        s.customClicks.add(new UiClick(closeX, closeY, 11, 11, () -> {
            s.selectedNodeId = null;
            s.linkingChildSkillId = null;
            s.incompatibleSourceSkillId = null;
        }));

        ProgressionConfig config = s.activeConfig();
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
        int titleW = ProgressionScreen.FLOATING_INSP_W - (titleX - x1) - 18;
        List<FormattedCharSequence> titleLines = s.font().split(inspTitle, titleW);
        for (int i = 0; i < Math.min(3, titleLines.size()); i++) {
            g.drawString(s.font(), titleLines.get(i), titleX, iy + 2 + i * 10, InventoryThemeConfig.textBright());
        }

        int curY = iy + iconBox + 6;
        g.fill(x1 + 6, curY, x2 - 6, curY + 1, InventoryThemeConfig.divider());
        curY += 5;

        if (s.editMode && s.isEditableNode(node)) {
            ProgressionEditTreeController.renderEditInspector(s, g, s.nodeEntryId(node), x1, curY, y2, mouseX, mouseY);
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

            g.drawString(s.font(), ProgressionLocalization.tr(
                "tooltip.swampwanderer.rank_info", rank, rule.maxLevel(), PassiveStat.formatAmount(totalBonus)
            ), x1 + 7, curY, 0xFF7BE3FF);
            curY += 10;
            g.drawString(s.font(), ProgressionLocalization.tr(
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
            g.drawString(s.font(), stepStatusLine, x1 + 7, curY, stepStatusColor);
            curY += 10;
            g.drawString(s.font(), ProgressionLocalization.tr("tooltip.swampwanderer.cost_points", rule.pointCost()),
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
            boolean prereqsMet = ProgressionTreeCanvasView.areActivePrerequisitesMet(view.id(), config);

            g.drawString(s.font(), view.categoryName(), x1 + 7, curY, view.accentColor());
            curY += 10;
            g.drawString(
                s.font(),
                ProgressionLocalization.tr("mode.swampwanderer." + rule.mode().name()),
                x1 + 7, curY, alwaysActive ? 0xFF7DE8A5 : (starter ? 0xFF7BE3FF : 0xFFE8C868)
            );
            curY += 10;
            g.drawString(
                s.font(),
                ProgressionLocalization.tr(rule.coexist() ? "button.swampwanderer.coexist_on" : "button.swampwanderer.coexist_off"),
                x1 + 7, curY, rule.coexist() ? 0xFF67F0B2 : 0xFF9EA4B3
            );
            curY += 10;
            String statusKey = equipped ? "status.swampwanderer.equipped"
                : (learned ? "status.swampwanderer.learned"
                : (!prereqsMet ? "status.swampwanderer.requires_parent" : "status.swampwanderer.locked"));
            int statusCol = equipped ? 0xFF67F0B2 : (learned ? 0xFFF2D272 : (!prereqsMet ? 0xFFE07A7A : 0xFF8B8E9C));
            g.drawString(s.font(), ProgressionLocalization.tr(statusKey), x1 + 7, curY, statusCol);
            curY += 10;
            g.drawString(
                s.font(),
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
            boolean prereqsMet = ProgressionTreeCanvasView.areMagicPrerequisitesMet(view.id(), config);

            g.drawString(s.font(), view.roleName().copy().append(" • ").append(view.schoolName()), x1 + 7, curY, view.accentColor());
            curY += 10;
            g.drawString(
                s.font(),
                ProgressionLocalization.tr("mode.swampwanderer." + rule.mode().name()),
                x1 + 7, curY, alwaysActive ? 0xFF7DE8A5 : (starter ? 0xFF7BE3FF : 0xFFE8C868)
            );
            curY += 10;
            String statusKey = learned ? "status.swampwanderer.learned"
                : (!prereqsMet ? "status.swampwanderer.requires_parent" : "status.swampwanderer.locked");
            int statusCol = learned ? 0xFFF2D272 : (!prereqsMet ? 0xFFE07A7A : 0xFF8B8E9C);
            g.drawString(s.font(), ProgressionLocalization.tr(statusKey), x1 + 7, curY, statusCol);
            curY += 10;
            g.drawString(
                s.font(),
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
            boolean isActive = ProgressionTreeCanvasView.isNodeUnlocked(node, config);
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
                s.font(),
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
            g.drawString(s.font(), Component.literal(statusText), x1 + 7, curY, statusCol);
            curY += 11;

            ClassStatCalculator.ComputedClassStats cs = ClassStatCalculator.compute(cd, classCfg);
            if (curBase != null) {
                String ratioStr = curBase.isMulticlass()
                    ? String.format(Locale.ROOT, "Воїн: %d%% • Маг: %d%% (без бази/дебафів)",
                        (int) Math.round(cs.warriorSubScale() * 100.0), (int) Math.round(cs.mageSubScale() * 100.0))
                    : String.format(Locale.ROOT, "База: %d%% • Підклас: %d%%",
                        (int) Math.round(Math.max(cs.warriorBaseScale(), cs.mageBaseScale()) * 100.0),
                        (int) Math.round(Math.max(cs.warriorSubScale(), cs.mageSubScale()) * 100.0));
                g.drawString(s.font(), Component.literal(ratioStr), x1 + 7, curY, InventoryThemeConfig.accent());
                curY += 11;
            }

            List<ClassTraitPanel.TraitLine> traits = node.kind() == NodeKind.SPEC_BASE
                ? ClassTraitPanel.buildForBaseClass(ProgressionTreeLayout.specBase(node), cd, classCfg)
                : ClassTraitPanel.buildForSubclass(ProgressionTreeLayout.specSubclass(node), cd, classCfg);
            int actionTop = y2 - 10;
            int descH = Math.max(12, actionTop - curY - 2);
            int maxScroll = ClassTraitPanel.render(g, s.font(), traits, x1 + 7, curY, ProgressionScreen.FLOATING_INSP_W - 14, descH, s.descScroll);
            s.descScroll = Math.max(0, Math.min(maxScroll, s.descScroll));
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

            g.drawString(s.font(), Component.literal("Ранг: " + rank + "/" + perk.maxRank() + " • Ціна: " + cost + " очк."), x1 + 7, curY, InventoryThemeConfig.accent());
            curY += 11;
            String reqStr = "Рів. " + perk.requiredLevel() + "+";
            String scaleStr = scale > 0.0
                ? String.format(Locale.ROOT, "Активний (%d%%)", (int) Math.round(scale * 100.0))
                : "Неактивне дерево (збережеться)";
            int scaleCol = scale > 0.0 ? InventoryThemeConfig.statusPositive() : InventoryThemeConfig.textDim();
            g.drawString(s.font(), Component.literal(reqStr + " • " + scaleStr), x1 + 7, curY, rpgLv >= perk.requiredLevel() ? scaleCol : InventoryThemeConfig.statusWarning());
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
                if (s.mc() != null && s.mc().level != null) {
                    long cdEnd = cd.getSkillCooldownEndTick(perk.id());
                    long now = s.mc().level.getGameTime();
                    if (cdEnd > now) {
                        sb.append(String.format(Locale.ROOT, "\nПерезарядка: %.1f с", (cdEnd - now) / 20.0));
                    }
                }
            }
            description = Component.literal(sb.toString());
        } else {
            return;
        }

        int actionTop = s.isTreeTab() ? (y2 - 46) : (y2 - 28);
        int descH = Math.max(12, actionTop - curY - 4);
        List<FormattedCharSequence> descLines = s.font().split(description, ProgressionScreen.FLOATING_INSP_W - 14);
        int maxDescScroll = Math.max(0, descLines.size() * 10 - descH);
        s.descScroll = Math.max(0, Math.min(maxDescScroll, s.descScroll));

        g.enableScissor(x1 + 5, curY, x2 - 5, curY + descH);
        for (int i = 0; i < descLines.size(); i++) {
            int dy = curY + i * 10 - s.descScroll;
            if (dy + 10 >= curY && dy <= curY + descH) {
                g.drawString(s.font(), descLines.get(i), x1 + 7, dy, InventoryThemeConfig.textDim());
            }
        }
        g.disableScissor();
    }

    static void syncInspectorButtons(ProgressionScreen s) {
        if (s.dodgeStyleButton != null) {
            ClassType curBase = ProgressionClientState.getCenterClass();
            boolean showDodgeToggle = s.activeTab == Tab.SPECIALIZATION
                && !s.pickerOpen
                && curBase != null
                && curBase.isMulticlass();
            s.dodgeStyleButton.visible = showDodgeToggle;
            if (showDodgeToggle) {
                Component msg = Component.literal(
                    ProgressionClientState.isMulticlassEnderstep()
                        ? "✦ Ухил.: Ендерстеп (Мана)"
                        : "✦ Ухил.: Степ/Кувирок (Стам.)"
                );
                s.dodgeStyleButton.setMessage(msg);
                int dynW = Math.min(Math.max(120, s.canvasW - 12), Math.max(150, s.font().width(msg) + 14));
                s.dodgeStyleButton.setWidth(dynW);
                s.dodgeStyleButton.setX(s.canvasX + 6);
                boolean hasTopOverlay = !"overview".equals(s.selectedClassTreeId) || s.editingClassSlot != -1;
                s.dodgeStyleButton.setY(hasTopOverlay ? s.canvasY + 26 : s.canvasY + 6);
            }
        }
        TreeNode node = s.getSelectedNode();
        boolean showCard = node != null && node.selectable() && !s.pickerOpen;
        if (s.upgradeButton != null) {
            s.upgradeButton.visible = showCard;
        }
        if (s.equipButton != null) {
            s.equipButton.visible = showCard;
        }
        if (!showCard || s.upgradeButton == null) {
            return;
        }

        if (s.editMode && s.isTreeTab()) {
            s.upgradeButton.active = true;
            ResourceLocation selId = s.nodeEntryId(node);
            boolean isLinking = selId != null && selId.equals(s.linkingChildSkillId);
            s.upgradeButton.setMessage(ProgressionLocalization.tr(
                isLinking ? "button.swampwanderer.link_cancel" : "button.swampwanderer.link_parent"
            ));
            if (s.equipButton != null) {
                s.equipButton.active = true;
                s.equipButton.setMessage(ProgressionLocalization.tr("button.swampwanderer.remove_node"));
            }
            return;
        }

        ProgressionConfig config = ProgressionClientState.getConfig();
        if (node.kind() == NodeKind.PASSIVE_STAT && node.passiveStat() != null) {
            PassiveRule rule = config.getPassiveRule(node.passiveStat());
            int rank = ProgressionClientState.getPassiveRank(node.passiveStat());
            int pts = ProgressionClientState.getPassivePoints();
            boolean maxed = rank >= rule.maxLevel();
            s.upgradeButton.active = !maxed && pts >= rule.pointCost();
            s.upgradeButton.setMessage(maxed
                ? ProgressionLocalization.tr("button.swampwanderer.max")
                : ProgressionLocalization.tr("button.swampwanderer.upgrade_pts", rule.pointCost()));
        } else if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            ActiveSkillView view = node.activeSkill();
            ActiveRule rule = config.getActiveRule(view.id());
            boolean alwaysActive = rule.mode() == SkillAvailability.ALWAYS_ACTIVE;
            boolean starter = rule.mode() == SkillAvailability.STARTER_LEARNED;
            boolean learned = alwaysActive || starter || ProgressionClientState.isSkillLearned(view.id());
            boolean equipped = ProgressionClientState.isSkillEquipped(view.id());
            boolean prereqsMet = ProgressionTreeCanvasView.areActivePrerequisitesMet(view.id(), config);
            int rank = ProgressionClientState.getActiveRank(view.id());
            int pts = ProgressionClientState.getActivePoints();

            boolean maxed = learned && rank >= rule.maxLevel();
            s.upgradeButton.active = !maxed && pts >= rule.pointCost() && (learned || prereqsMet);
            s.upgradeButton.setMessage(!learned
                ? (!prereqsMet
                    ? ProgressionLocalization.tr("button.swampwanderer.locked")
                    : ProgressionLocalization.tr("button.swampwanderer.learn_pts", rule.pointCost()))
                : (maxed
                    ? ProgressionLocalization.tr("button.swampwanderer.max")
                    : ProgressionLocalization.tr("button.swampwanderer.upgrade_pts", rule.pointCost())));

            if (s.equipButton != null) {
                s.equipButton.active = learned;
                s.equipButton.setMessage(ProgressionLocalization.tr(
                    equipped ? "button.swampwanderer.unequip"
                        : (learned ? "button.swampwanderer.equip" : "button.swampwanderer.locked")
                ));
            }
        } else if (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null) {
            MagicSpellView view = node.magicSpell();
            ActiveRule rule = config.getMagicRule(view.id());
            boolean scrollUnlocked = ProgressionClientState.isMagicScrollUnlocked(view.id());
            if (!scrollUnlocked) {
                s.upgradeButton.active = false;
                s.upgradeButton.setMessage(Component.literal("Ще не вивчено"));
                if (s.equipButton != null) {
                    s.equipButton.active = false;
                    s.equipButton.setMessage(ProgressionLocalization.tr("button.swampwanderer.locked"));
                }
                return;
            }
            boolean alwaysActive = rule.mode() == SkillAvailability.ALWAYS_ACTIVE;
            boolean starter = rule.mode() == SkillAvailability.STARTER_LEARNED;
            boolean learned = alwaysActive || starter || ProgressionClientState.isMagicLearned(view.id());
            boolean prereqsMet = ProgressionTreeCanvasView.areMagicPrerequisitesMet(view.id(), config);
            int rawRank = ProgressionClientState.getMagicRank(view.id());
            int effectiveMax = ClassRules.getEffectiveMagicMaxLevel(ProgressionClientState.getData(), view.id(), rule.maxLevel());
            int rank = Math.min(rawRank, effectiveMax);
            int pts = ProgressionClientState.getMagicPoints();

            boolean maxed = learned && rank >= effectiveMax;
            s.upgradeButton.active = !maxed && pts >= rule.pointCost() && (learned || prereqsMet);
            s.upgradeButton.setMessage(!learned
                ? (!prereqsMet
                    ? ProgressionLocalization.tr("button.swampwanderer.locked")
                    : ProgressionLocalization.tr("button.swampwanderer.learn_pts", rule.pointCost()))
                : (maxed
                    ? (effectiveMax < rule.maxLevel()
                        ? Component.literal("🔒 Асасин (Перк 8)")
                        : ProgressionLocalization.tr("button.swampwanderer.max"))
                    : ProgressionLocalization.tr("button.swampwanderer.upgrade_pts", rule.pointCost())));
            if (s.equipButton != null) {
                boolean equipped = ProgressionClientState.isSpellEquipped(view.id());
                s.equipButton.active = learned;
                s.equipButton.setMessage(ProgressionLocalization.tr(
                    equipped ? "button.swampwanderer.unequip"
                        : (learned ? "button.swampwanderer.equip" : "button.swampwanderer.locked")
                ));
            }
        } else if (node.kind() == NodeKind.SPEC_BASE || node.kind() == NodeKind.SPEC_SUB) {
            s.upgradeButton.visible = false;
            if (s.equipButton != null) {
                s.equipButton.visible = false;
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
                s.upgradeButton.active = stageOk && !maxed && prereqOk && lvOk && ptsOk;
                s.upgradeButton.setMessage(Component.literal(
                    !stageOk ? "⏳ Етап 4"
                        : (maxed ? "✓ Макс."
                            : (!prereqOk ? "🔒 Потр. 35р."
                                : (!lvOk ? "🔒 Рів. " + perk.requiredLevel() + "+"
                                    : (!ptsOk ? "🔒 " + cost + " очк."
                                        : "▲ Покращити (" + cost + " очк.)"))))
                ));
            } else {
                s.upgradeButton.active = false;
            }
            if (s.equipButton != null) {
                s.equipButton.visible = false;
            }
        }
    }
}
