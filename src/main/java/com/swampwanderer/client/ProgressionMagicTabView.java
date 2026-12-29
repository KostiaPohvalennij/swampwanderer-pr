package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.swampwanderer.classes.ClassRules;
import com.swampwanderer.client.ProgressionScreen.HoverHint;
import com.swampwanderer.client.ProgressionScreen.UiClick;
import com.swampwanderer.client.ProgressionTreeLayout.NodeKind;
import com.swampwanderer.client.ProgressionTreeLayout.TreeNode;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import com.swampwanderer.progression.ProgressionCorePayloads.ActiveSkillActionPayload;
import com.swampwanderer.progression.ProgressionCorePayloads.EquipBuiltInSpellPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Witcher 3 style split Magic screen: left icon role filters + scrollable spell grid,
 * right 4x3 built-in spell slots + compact bottom upgrade/equip action bar.
 */
final class ProgressionMagicTabView {
    private static final Map<String, ResourceLocation> MAGIC_CAT_TEXTURES = new ConcurrentHashMap<>();

    private ProgressionMagicTabView() {}

    private static ResourceLocation magicCatTexture(String key) {
        return MAGIC_CAT_TEXTURES.computeIfAbsent(
            key, k -> ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/magic_cat_" + k + ".png")
        );
    }

    static void renderWitcherMagicScreen(ProgressionScreen s, GuiGraphics g, int mouseX, int mouseY) {
        ProgressionConfig config = s.activeConfig();
        int leftX = s.canvasX + 6;
        int leftY = s.canvasY + 6;
        int leftW = Math.min(220, Math.max(150, (int) (s.canvasW * 0.42f)));
        int leftH = s.canvasH - 12;

        ProgressionUi.drawPanelFrame(g, leftX, leftY, leftW, leftH);

        int fx = leftX + 6;
        int fy = leftY + 3;
        String[] keys = ProgressionScreen.MAGIC_FILTER_KEYS;
        int tabW = Math.max(20, (leftW - 12 - (keys.length - 1) * 3) / keys.length);
        int tabH = 18;
        for (String key : keys) {
            String locKey = "all".equals(key) ? "filter.swampwanderer.all" : ("magic_role.swampwanderer." + key);
            Component lbl = ProgressionLocalization.tr(locKey);
            boolean active = key.equals(s.focusCategory);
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
            ResourceLocation catTex = magicCatTexture(key);
            g.blit(catTex, fx + (tabW - 16) / 2, fy + 1, 16, 16, 0.0f, 0.0f, 16, 16, 16, 16);
            s.customClicks.add(new UiClick(fx, fy, tabW, tabH, () -> {
                s.focusCategory = key;
                s.magicGridScroll = 0;
            }));
            s.hoverHints.add(new HoverHint(fx, fy, tabW, tabH, lbl));
            fx += tabW + 3;
        }

        int barX = leftX + leftW - 9;
        int gridX = leftX + 6;
        int gridY = leftY + 29;
        int gridW = Math.max(80, barX - gridX - 3);
        int gridH = Math.max(40, (leftY + leftH - 22) - gridY);

        List<MagicSpellView> filtered = new ArrayList<>();
        for (MagicSpellView spell : s.cachedMagicSpells) {
            if (config.getMagicRule(spell.id()).mode() == SkillAvailability.DISABLED) {
                continue;
            }
            if (!"all".equals(s.focusCategory) && !s.focusCategory.equals(spell.roleKey())) {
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
        s.magicGridScroll = Math.max(0, Math.min(maxScroll, s.magicGridScroll));

        TreeNode selNode = s.getSelectedNode();
        if ((selNode == null || selNode.kind() != NodeKind.MAGIC_SPELL) && !filtered.isEmpty()) {
            s.selectedNodeId = ProgressionTreeLayout.magicSpellNodeId(filtered.get(0).id());
            selNode = s.getSelectedNode();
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
            int cy = gridY + row * (cellH + gap) - s.magicGridScroll;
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
                g.drawCenteredString(s.font(), "?", cx + cellW / 2, cy + (cellH - 8) / 2, InventoryThemeConfig.textMuted());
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
                g.drawCenteredString(s.font(), rankStr, cx + cellW / 2, cy + cellH - 10, learned ? InventoryThemeConfig.textBright() : InventoryThemeConfig.textDim());
            }

            if (equipped) {
                g.fill(cx + 2, cy + 2, cx + 6, cy + 6, InventoryThemeConfig.statusPositive());
            }

            if (cy + cellH > gridY && cy < gridY + gridH) {
                int cy1 = Math.max(gridY, cy);
                int cy2 = Math.min(gridY + gridH, cy + cellH);
                s.customClicks.add(new UiClick(cx, cy1, cellW, cy2 - cy1, () -> {
                    long now = System.currentTimeMillis();
                    boolean isDoubleClick = spell.id().equals(s.lastClickedMagicId) && (now - s.lastClickedMagicMs) <= 350L;
                    s.lastClickedMagicId = spell.id();
                    s.lastClickedMagicMs = now;
                    s.selectedNodeId = ProgressionTreeLayout.magicSpellNodeId(spell.id());
                    s.descScroll = 0;
                    ProgressionInspectorView.syncInspectorButtons(s);

                    if (Screen.hasShiftDown() && scrollUnlocked) {
                        int rawRank = ProgressionClientState.getMagicRank(spell.id());
                        int effectiveMax = ClassRules.getEffectiveMagicMaxLevel(ProgressionClientState.getData(), spell.id(), rule.maxLevel());
                        boolean maxed = learned && rawRank >= effectiveMax;
                        boolean prereqsMet = ProgressionTreeCanvasView.areMagicPrerequisitesMet(spell.id(), config);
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
                int maxTipW = Math.max(120, Math.min(220, s.width - 24));
                List<FormattedCharSequence> tipLines = scrollUnlocked
                    ? MagicSlotsGrid.buildSpellTooltip(
                        s.font(), spell, config, maxTipW,
                        "ЛКМ — обрати · Shift+ЛКМ — покращити · 2×ЛКМ — у слот/зняти"
                    )
                    : MagicSlotsGrid.wrapComponents(s.font(), List.of(
                        Component.literal("Ще не вивчено").withStyle(ChatFormatting.GOLD),
                        Component.literal("Потрібен сувій заклинання Iron's Spells").withStyle(ChatFormatting.GRAY)
                    ), maxTipW);
                s.hoverHints.add(new HoverHint(cx, cy, cellW, cellH, tipLines));
            }
        }
        g.disableScissor();

        boolean gridSbHov = ProgressionUi.contains(barX, gridY, 5, gridH, mouseX, mouseY);
        ProgressionUi.drawScrollbar(g, barX, gridY, 5, gridH, s.magicGridScroll, maxScroll, gridH, totalH, gridSbHov);

        g.fill(leftX + 1, leftY + leftH - 18, leftX + leftW - 1, leftY + leftH - 1, InventoryThemeConfig.panelAlt());
        g.drawString(
            s.font(),
            ProgressionLocalization.tr("screen.swampwanderer.points.magic", ProgressionClientState.getMagicPoints()),
            leftX + 8, leftY + leftH - 13, InventoryThemeConfig.accent()
        );

        int rightX = leftX + leftW + 8;
        int rightW = Math.max(150, s.canvasX + s.canvasW - rightX - 6);
        ProgressionUi.drawPanelFrame(g, rightX, leftY, rightW, leftH);

        int unlockedSlots = ProgressionClientState.getUnlockedSpellSlotCount();
        String slotHeader = "Магічні слоти (" + unlockedSlots + "/" + MagicSlotsGrid.TOTAL_SLOTS + ")";
        g.drawString(s.font(), slotHeader, rightX + 8, leftY + 7, InventoryThemeConfig.text());
        if (selNode != null && selNode.kind() == NodeKind.MAGIC_SPELL && selNode.magicSpell() != null) {
            MagicSpellView selSpell = selNode.magicSpell();
            String selName = ProgressionClientState.isMagicScrollUnlocked(selSpell.id())
                ? selSpell.displayName().getString()
                : "Ще не вивчено";
            int maxSelW = Math.max(40, rightW - s.font().width(slotHeader) - 24);
            String clipped = s.font().plainSubstrByWidth(selName, maxSelW);
            g.drawString(s.font(), clipped, rightX + rightW - s.font().width(clipped) - 8, leftY + 7, InventoryThemeConfig.accent());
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
            g, s.font(), slotsLayout, s.magicById, s.width, mouseX, mouseY,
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
                    s.customClicks.add(new UiClick(sx, sy, ss, ss, () -> {
                        if (selectedIsLearned && !selectedSpellId.equals(eqId)) {
                            PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(finalSlotIdx, selectedSpellId));
                        } else {
                            ProgressionClientState.setSelectedSpellSlotLocal(finalSlotIdx);
                            s.selectedNodeId = ProgressionTreeLayout.magicSpellNodeId(eqId);
                            s.descScroll = 0;
                            ProgressionInspectorView.syncInspectorButtons(s);
                        }
                    }));
                    s.customRightClicks.add(new UiClick(sx, sy, ss, ss, () ->
                        PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(finalSlotIdx, EquipBuiltInSpellPayload.EMPTY_ID))
                    ));
                } else {
                    s.customClicks.add(new UiClick(sx, sy, ss, ss, () -> {
                        ProgressionClientState.setSelectedSpellSlotLocal(finalSlotIdx);
                        if (selectedIsLearned) {
                            PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(finalSlotIdx, selectedSpellId));
                        }
                    }));
                }
            }
        }
        if (hoveredSlotTip != null) {
            s.hoverHints.add(new HoverHint(mouseX - 1, mouseY - 1, 2, 2, hoveredSlotTip));
        }

        int barTop = leftY + leftH - 36;
        g.fill(rightX + 6, barTop, rightX + rightW - 6, barTop + 1, InventoryThemeConfig.divider());
        String actionHint = "Shift+ЛКМ: покр. · 2×ЛКМ: слот · ПКМ: зняти";
        int hintW = s.font().width(actionHint);
        int availHintW = Math.max(40, rightW - 12);
        if (hintW <= availHintW) {
            g.drawCenteredString(s.font(), actionHint, rightX + rightW / 2, leftY + leftH - 11, InventoryThemeConfig.textMuted());
        } else {
            float sc = Math.max(0.68f, availHintW / (float) hintW);
            g.pose().pushPose();
            g.pose().translate(rightX + rightW * 0.5f, leftY + leftH - 10, 0.0f);
            g.pose().scale(sc, sc, 1.0f);
            g.drawString(s.font(), actionHint, -hintW / 2, 0, InventoryThemeConfig.textMuted(), false);
            g.pose().popPose();
        }

        RenderSystem.disableDepthTest();
        int btnW = Math.max(70, (rightW - 18) / 2);
        int btnY = leftY + leftH - 32;
        if (s.upgradeButton != null && s.upgradeButton.visible) {
            s.upgradeButton.setPosition(rightX + 6, btnY);
            s.upgradeButton.setWidth(btnW);
            s.upgradeButton.render(g, mouseX, mouseY, 0.0f);
        }
        if (s.equipButton != null && s.equipButton.visible) {
            s.equipButton.setPosition(rightX + 12 + btnW, btnY);
            s.equipButton.setWidth(btnW);
            s.equipButton.render(g, mouseX, mouseY, 0.0f);
        }
        RenderSystem.enableDepthTest();
    }
}
