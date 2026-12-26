package com.swampwanderer.client;

import com.swampwanderer.classes.ClassPerk;
import com.swampwanderer.classes.ClassType;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.classes.SubclassType;
import com.swampwanderer.client.ProgressionScreen.Tab;
import com.swampwanderer.client.ProgressionTreeLayout.NodeKind;
import com.swampwanderer.client.ProgressionTreeLayout.TreeNode;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.progression.PassiveStat;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionConfig.PassiveRule;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/**
 * Interactive 2D skill-tree canvas renderer (dependency lines, live link preview,
 * passive/active/magic/class nodes, footer bar, and node hover tooltips).
 */
final class ProgressionTreeCanvasView {
    private ProgressionTreeCanvasView() {}

    static TreeNode renderTreeCanvas(ProgressionScreen s, GuiGraphics g, int mouseX, int mouseY) {
        int x1 = s.canvasX;
        int y1 = s.canvasY;
        int x2 = x1 + s.canvasW;
        int y2 = y1 + s.canvasH;
        int footerH = 16;
        int viewY2 = Math.max(y1 + 20, y2 - footerH);

        float centerX = x1 + s.canvasW * 0.5f + s.panX * s.zoom;
        float centerY = y1 + (viewY2 - y1) * 0.5f + s.panY * s.zoom;

        TreeNode hovered = null;
        boolean insideCanvas = !s.pickerOpen
            && !(s.chaptersOpen && mouseX <= ProgressionScreen.RAIL_W + ProgressionScreen.DRAWER_W + 2)
            && !(s.getSelectedNode() != null && ProgressionUi.contains(s.inspX, s.inspY, ProgressionScreen.FLOATING_INSP_W, s.inspH, mouseX, mouseY))
            && ProgressionUi.contains(x1, y1, s.canvasW, viewY2 - y1, mouseX, mouseY);
        ProgressionConfig config = s.activeConfig();

        g.enableScissor(x1, y1, x2, viewY2);

        g.fillGradient(x1, y1, x2, viewY2, InventoryThemeConfig.panelBottom(), InventoryThemeConfig.slotBg());
        g.fill(x1, y1, x2, y1 + 4, InventoryThemeConfig.shadow(0x55));
        g.fill(x1, viewY2 - 4, x2, viewY2, InventoryThemeConfig.shadow(0x55));
        g.fill(x1, y1, x1 + 4, viewY2, InventoryThemeConfig.shadow(0x44));
        g.fill(x2 - 4, y1, x2, viewY2, InventoryThemeConfig.shadow(0x44));

        if (s.currentGraph.nodes().isEmpty()) {
            int cardW = Math.min(240, s.canvasW - 24);
            int cardH = 56;
            int cardX = x1 + (s.canvasW - cardW) / 2;
            int cardY = y1 + (viewY2 - y1 - cardH) / 2;
            ProgressionUi.drawBoxFrame(g, cardX, cardY, cardW, cardH);
            Component title = s.activeTab == Tab.ACTIVE
                ? Component.literal("Активні навички")
                : ProgressionLocalization.tr("tab.swampwanderer.passive");
            Component emptyMsg = s.activeTab == Tab.ACTIVE
                ? Component.literal("Поки що немає активних навичок")
                : ProgressionLocalization.tr("screen.swampwanderer.passives.empty");
            g.drawCenteredString(s.font(), title, cardX + cardW / 2, cardY + 14, InventoryThemeConfig.accent());
            g.drawCenteredString(s.font(), emptyMsg, cardX + cardW / 2, cardY + 32, InventoryThemeConfig.textDim());
            g.disableScissor();
            renderTreeFooterBar(s, g, x1, viewY2, x2, y2);
            return null;
        }

        boolean drawArrows = s.isTreeTab();
        TreeNode hoveredForEdges = ProgressionInputController.findNodeAt(s, mouseX, mouseY);
        for (TreeNode node : s.currentGraph.nodes()) {
            for (String parentId : node.parentNodeIds()) {
                TreeNode parent = s.currentGraph.byId().get(parentId);
                if (parent == null) {
                    continue;
                }
                float sx1 = centerX + parent.x() * s.zoom;
                float sy1 = centerY + parent.y() * s.zoom;
                float sx2 = centerX + node.x() * s.zoom;
                float sy2 = centerY + node.y() * s.zoom;
                boolean activeEdge = isNodeUnlocked(node, config) && isNodeUnlocked(parent, config);
                boolean nextEdge = isNodeNextPassiveStep(node, config);
                boolean specClassEdge = parent.kind() == NodeKind.SPEC_BASE && node.kind() == NodeKind.SPEC_SUB;
                int lineColor;
                float thickness;
                if (specClassEdge) {
                    boolean edgeFocus = hoveredForEdges == parent || hoveredForEdges == node
                        || parent.nodeId().equals(s.selectedNodeId) || node.nodeId().equals(s.selectedNodeId);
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

        if (s.editMode && (s.linkingChildSkillId != null || s.incompatibleSourceSkillId != null)) {
            ResourceLocation srcId = s.linkingChildSkillId != null ? s.linkingChildSkillId : s.incompatibleSourceSkillId;
            TreeNode srcNode = s.currentGraph.byId().get(s.entryNodeIdForTab(srcId));
            if (srcNode != null) {
                float sx = centerX + srcNode.x() * s.zoom;
                float sy = centerY + srcNode.y() * s.zoom;
                int previewColor = s.linkingChildSkillId != null ? InventoryThemeConfig.accent() : InventoryThemeConfig.statusNegative();
                ProgressionUi.drawDependencyLine(g, mouseX, mouseY, sx, sy, previewColor, 2.0f, true);
            }
        }

        for (TreeNode node : s.currentGraph.nodes()) {
            float nx = centerX + node.x() * s.zoom;
            float ny = centerY + node.y() * s.zoom;
            int half = Math.max(8, Math.round(node.size() * 0.5f * s.zoom));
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
            boolean isSelected = node.nodeId().equals(s.selectedNodeId);
            renderTreeNode(s, g, node, bx1, by1, size, isHover, isSelected, config);
        }

        g.disableScissor();
        renderTreeFooterBar(s, g, x1, viewY2, x2, y2);
        return hovered;
    }

    private static void renderTreeFooterBar(ProgressionScreen s, GuiGraphics g, int x1, int barY, int x2, int y2) {
        g.fill(x1, barY, x2, y2, InventoryThemeConfig.panelAlt());
        g.fill(x1, barY, x2, barY + 1, InventoryThemeConfig.border());
        Component hint = ProgressionLocalization.tr(
            s.editMode ? "screen.swampwanderer.edit_hint" : "screen.swampwanderer.tree.hint"
        );
        int maxTextW = Math.max(40, x2 - x1 - 16);
        String rightBadge = (s.activeTab == Tab.ACTIVE && !s.editMode)
            ? ("Навичок: " + s.currentGraph.nodes().size())
            : "";
        if (!rightBadge.isEmpty()) {
            int rw = s.font().width(rightBadge);
            g.drawString(s.font(), rightBadge, x2 - rw - 8, barY + 4, InventoryThemeConfig.textMuted());
            maxTextW -= rw + 12;
        }
        String clipped = s.font().plainSubstrByWidth(hint.getString(), maxTextW);
        g.drawString(s.font(), clipped, x1 + 6, barY + 4, InventoryThemeConfig.textDim());
    }

    private static void renderTreeNode(
        ProgressionScreen s,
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
        boolean categoryFocusMatch = !"all".equals(s.focusCategory) && (
            (s.activeTab == Tab.ACTIVE && node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null
                && s.focusCategory.equals(node.activeSkill().categoryKey()))
            || (s.activeTab == Tab.MAGIC && node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null
                && s.focusCategory.equals(node.magicSpell().roleKey()))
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
            boolean slotMode = s.editingClassSlot != -1 && "overview".equals(s.selectedClassTreeId);
            boolean eligible = slotMode && ProgressionClassTabView.isNodeEligibleForSlot(node, s.editingClassSlot);
            int reqLv = node.kind() == NodeKind.SPEC_BASE
                ? ProgressionTreeLayout.specBase(node).requiredLevel()
                : ProgressionTreeLayout.specSubclass(node).requiredLevel();
            boolean lvOk = ProgressionClientState.getRpgLevel() >= reqLv;

            if (slotMode && eligible) {
                int glowCol = lvOk ? InventoryThemeConfig.accent() : InventoryThemeConfig.statusWarning();
                ProgressionClassTabView.drawCircleRing(g, cx, cy, radius + 5, 1.5f, InventoryThemeConfig.withAlpha(glowCol, 0x88));
                ProgressionClassTabView.drawCircleRing(g, cx, cy, radius + 2, 1.4f, glowCol);
            } else if (selected) {
                ProgressionClassTabView.drawCircleRing(g, cx, cy, radius + 3, 1.2f, InventoryThemeConfig.accentSoft(0xCC));
            } else if (hovered && (!slotMode || eligible)) {
                ProgressionClassTabView.drawCircleRing(g, cx, cy, radius + 2, 1.0f, InventoryThemeConfig.accentSoft(0x66));
            }
            int ringCol = (slotMode && !eligible)
                ? InventoryThemeConfig.borderDim()
                : (slotMode && eligible
                    ? (lvOk ? InventoryThemeConfig.accent() : InventoryThemeConfig.statusWarning())
                    : (unlocked ? InventoryThemeConfig.accent() : (compatible ? node.accentColor() : ProgressionClassTabView.dimArgb(node.accentColor(), 0.38f))));
            ProgressionClassTabView.drawCircleRing(g, cx, cy, radius, 1.4f, ringCol);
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
            if (!unlocked && !s.editMode) {
                g.setColor(0.50f, 0.50f, 0.56f, 1.0f);
            }
            g.blit(node.texture(), x + pad, y + pad, iconSize, iconSize, 0.0f, 0.0f, 128, 128, 128, 128);
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        } else if (node.kind() == NodeKind.MAGIC_SPELL && node.texture() != null) {
            int pad = Math.max(2, Math.round(size * 0.12f));
            int iconSize = Math.max(8, size - pad * 2);
            if (!unlocked && !s.editMode) {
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
                g.drawCenteredString(s.font(), badge, x + size / 2, y + size / 2 - 4, badgeCol);
                String shortLbl = perk.shortLabel();
                int lw = s.font().width(shortLbl);
                g.drawString(s.font(), shortLbl, x + (size - lw) / 2, y + size + 2, InventoryThemeConfig.textDim());
                if (rank >= perk.maxRank() && perk.kind() == ClassPerk.Kind.PASSIVE) {
                    ProgressionUi.drawFtbCheckmark(g, x + size, y);
                }
            }
        } else if (node.kind() == NodeKind.PASSIVE_STAT && node.texture() != null) {
            int pad = Math.max(2, Math.round(size * 0.12f));
            int iconSize = Math.max(8, size - pad * 2);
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
                int maxTitleW = Math.max(66, Math.round(114 * s.zoom));
                List<FormattedCharSequence> titleLines = s.font().split(node.label(), maxTitleW);
                int showLines = Math.min(2, titleLines.size());
                for (int i = 0; i < showLines; i++) {
                    FormattedCharSequence line = titleLines.get(i);
                    int lw = s.font().width(line);
                    g.drawString(s.font(), line, x + size / 2 - lw / 2, y - 10 - (showLines - 1 - i) * 9, InventoryThemeConfig.text(), true);
                }
                int rank = ProgressionClientState.getPassiveRank(node.passiveStat());
                int max = config.getPassiveRule(node.passiveStat()).maxLevel();
                String prog = rank + "/" + max;
                int pw = s.font().width(prog);
                g.fill(x + size / 2 - pw / 2 - 2, y + size + 1, x + size / 2 + pw / 2 + 2, y + size + 11, InventoryThemeConfig.panelOverlay(0xCC));
                g.drawCenteredString(s.font(), prog, x + size / 2, y + size + 2, rank >= max ? InventoryThemeConfig.statusPositive() : InventoryThemeConfig.accent());
            } else {
                g.drawCenteredString(s.font(), node.label(), x + size / 2, y + size + 2, InventoryThemeConfig.text());
            }
        }

        if (node.kind() == NodeKind.PASSIVE_STAT) {
            String lvlStr = String.valueOf(node.passiveStepRank());
            int lw = s.font().width(lvlStr);
            int cx = x + size / 2;
            int cy = y + size / 2;
            g.fill(cx - lw / 2 - 2, cy - 5, cx + lw / 2 + 2, cy + 5, InventoryThemeConfig.panelOverlay(0xCC));
            int numCol = unlocked
                ? InventoryThemeConfig.statusPositive()
                : (nextPassiveStep ? InventoryThemeConfig.accent() : InventoryThemeConfig.textBright());
            g.drawCenteredString(s.font(), lvlStr, cx, cy - 4, numCol);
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

    static boolean isNodeUnlocked(TreeNode node, ProgressionConfig config) {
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
            SubclassType sub = ProgressionTreeLayout.specSubclass(node);
            return sub != null && ProgressionClientState.isSubclassActive(sub);
        }
        if (node.kind() == NodeKind.SPEC_PERK) {
            ClassPerk perk = ProgressionTreeLayout.specPerk(node);
            return perk != null && ProgressionClientState.getClassData().getPerkRank(perk.id()) > 0;
        }
        return false;
    }

    static boolean isNodeNextPassiveStep(TreeNode node, ProgressionConfig config) {
        if (node.kind() != NodeKind.PASSIVE_STAT || node.passiveStat() == null) {
            return false;
        }
        int max = config.getPassiveRule(node.passiveStat()).maxLevel();
        int rank = Math.min(ProgressionClientState.getPassiveRank(node.passiveStat()), max);
        return rank < max && node.passiveStepRank() == rank + 1;
    }

    static boolean isNodeEquipped(TreeNode node) {
        if (node.kind() == NodeKind.ACTIVE_SKILL && node.activeSkill() != null) {
            return ProgressionClientState.isSkillEquipped(node.activeSkill().id());
        }
        if (node.kind() == NodeKind.MAGIC_SPELL && node.magicSpell() != null) {
            return ProgressionClientState.isSpellEquipped(node.magicSpell().id());
        }
        return false;
    }

    static boolean areActivePrerequisitesMet(ResourceLocation skillId, ProgressionConfig config) {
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

    static boolean areMagicPrerequisitesMet(ResourceLocation spellId, ProgressionConfig config) {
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

    static void renderNodeHoverTooltip(ProgressionScreen s, GuiGraphics g, TreeNode node, int mouseX, int mouseY) {
        ProgressionConfig config = s.activeConfig();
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
        g.renderComponentTooltip(s.font(), tip, mouseX, mouseY);
    }
}
