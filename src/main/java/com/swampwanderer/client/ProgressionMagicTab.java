package com.swampwanderer.client;

import com.swampwanderer.client.ProgressionScreen.HoverHint;
import com.swampwanderer.client.ProgressionScreen.Tab;
import com.swampwanderer.client.ProgressionScreen.UiClick;
import com.swampwanderer.client.ProgressionTreeLayout.NodeKind;
import com.swampwanderer.client.ProgressionTreeLayout.TreeNode;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import com.swampwanderer.progression.ProgressionNetwork.EquipBuiltInSpellPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Witcher-style Magic Tab UI: role filter tabs, spell grid, 12 built-in spell slots,
 * and bottom magic spell inspector.
 */
final class ProgressionMagicTab {
    private final ProgressionScreen screen;
    private int magicGridScroll = 0;

    ProgressionMagicTab(ProgressionScreen screen) {
        this.screen = screen;
    }

    void resetScroll() {
        this.magicGridScroll = 0;
    }

    void render(GuiGraphics g, int mouseX, int mouseY) {
        Font font = this.screen.uiFont();
        ProgressionConfig config = this.screen.activeConfig();
        ProgressionInspector insp = this.screen.inspector;

        int leftX = this.screen.canvasX + 6;
        int leftY = this.screen.canvasY + 6;
        int leftW = Math.min(220, Math.max(150, (int) (this.screen.canvasW * 0.42f)));
        int leftH = this.screen.canvasH - 12;

        // Left Panel: icon-based role filters + spell grid + points footer
        ProgressionUi.drawPanelFrame(g, leftX, leftY, leftW, leftH);

        int fx = leftX + 6;
        int fy = leftY + 3;
        int tabW = Math.max(20, (leftW - 12 - (ProgressionScreen.MAGIC_FILTER_KEYS.length - 1) * 3) / ProgressionScreen.MAGIC_FILTER_KEYS.length);
        int tabH = 18;
        for (int i = 0; i < ProgressionScreen.MAGIC_FILTER_KEYS.length; i++) {
            String key = ProgressionScreen.MAGIC_FILTER_KEYS[i];
            String locKey = "all".equals(key) ? "filter.swampwanderer.all" : ("magic_role.swampwanderer." + key);
            Component lbl = ProgressionLocalization.tr(locKey);
            boolean active = key.equals(this.screen.focusCategory);
            boolean hov = ProgressionUi.contains(fx, fy, tabW, tabH, mouseX, mouseY);
            int bgTop = InventoryThemeConfig.buttonTop(active, hov);
            int bgBottom = InventoryThemeConfig.buttonBottom(active, hov);
            int border = active ? InventoryThemeConfig.accent() : (hov ? InventoryThemeConfig.accentSoft(0xCC) : InventoryThemeConfig.border());
            g.fillGradient(fx, fy, fx + tabW, fy + tabH, bgTop, bgBottom);
            g.fill(fx + 1, fy + 1, fx + tabW - 1, fy + 2, InventoryThemeConfig.accentSoft(0x28));
            g.fill(fx + 1, fy + tabH - 2, fx + tabW - 1, fy + tabH - 1, 0x88000000);
            g.fill(fx, fy, fx + tabW, fy + 1, border);
            g.fill(fx, fy + tabH - 1, fx + tabW, fy + tabH, border);
            g.fill(fx, fy, fx + 1, fy + tabH, border);
            g.fill(fx + tabW - 1, fy, fx + tabW, fy + tabH, border);
            ResourceLocation catTex = ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/magic_cat_" + key + ".png");
            g.blit(catTex, fx + (tabW - 16) / 2, fy + 1, 16, 16, 0.0f, 0.0f, 16, 16, 16, 16);
            this.screen.customClicks.add(new UiClick(fx, fy, tabW, tabH, () -> {
                this.screen.focusCategory = key;
                this.magicGridScroll = 0;
            }));
            this.screen.hoverHints.add(new HoverHint(fx, fy, tabW, tabH, lbl));
            fx += tabW + 3;
        }

        int gridX = leftX + 6;
        int gridY = leftY + 29;
        int gridW = leftW - 18;
        int gridH = Math.max(40, (leftY + leftH - 22) - gridY);

        List<MagicSpellView> filtered = new ArrayList<>();
        for (MagicSpellView spell : this.screen.cachedMagicSpells) {
            if (config.getMagicRule(spell.id()).mode() == SkillAvailability.DISABLED) {
                continue;
            }
            if (!"all".equals(this.screen.focusCategory) && !this.screen.focusCategory.equals(spell.roleKey())) {
                continue;
            }
            filtered.add(spell);
        }

        int cellW = 34;
        int cellH = 34;
        int gap = 4;
        int cols = Math.max(3, (gridW + gap) / (cellW + gap));
        int rows = Math.max(1, (filtered.size() + cols - 1) / cols);
        int totalH = rows * (cellH + gap) - gap;
        int maxScroll = Math.max(0, totalH - gridH);
        this.magicGridScroll = Math.max(0, Math.min(maxScroll, this.magicGridScroll));

        // Auto-select first visible spell if nothing is selected so "Select node" never appears
        TreeNode selNode = this.screen.getSelectedNode();
        if ((selNode == null || selNode.kind() != NodeKind.MAGIC_SPELL) && !filtered.isEmpty()) {
            this.screen.selectedNodeId = ProgressionTreeLayout.magicSpellNodeId(filtered.get(0).id());
            selNode = this.screen.getSelectedNode();
        }
        ResourceLocation selectedSpellId = (selNode != null && selNode.kind() == NodeKind.MAGIC_SPELL && selNode.magicSpell() != null)
            ? selNode.magicSpell().id()
            : null;

        g.enableScissor(gridX, gridY, gridX + gridW, gridY + gridH);
        for (int i = 0; i < filtered.size(); i++) {
            MagicSpellView spell = filtered.get(i);
            int col = i % cols;
            int row = i / cols;
            int cx = gridX + col * (cellW + gap);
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

            int bg = isSel ? 0xFF2B2438 : (learned ? 0xFF1E2926 : (scrollUnlocked ? (hovered ? 0xFF232530 : 0xFF16171E) : 0xFF0D0E12));
            int border = isSel ? 0xFFFFD875 : (equipped ? 0xFF67F0B2 : (learned ? spell.accentColor() : (scrollUnlocked ? 0xFF4C5062 : 0xFF282A34)));
            g.fill(cx, cy, cx + cellW, cy + cellH, bg);
            g.fill(cx, cy, cx + cellW, cy + 1, border);
            g.fill(cx, cy + cellH - 1, cx + cellW, cy + cellH, border);
            g.fill(cx, cy, cx + 1, cy + cellH, border);
            g.fill(cx + cellW - 1, cy, cx + cellW, cy + cellH, border);

            if (!scrollUnlocked) {
                g.drawCenteredString(font, "?", cx + cellW / 2, cy + 12, 0xFF7D6129);
            } else {
                if (spell.texture() != null) {
                    if (!learned) {
                        g.setColor(0.55f, 0.55f, 0.62f, 1.0f);
                    }
                    g.blit(spell.texture(), cx + 9, cy + 4, 16, 16, 0.0f, 0.0f, 16, 16, 16, 16);
                    g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
                }

                int rank = ProgressionClientState.getMagicRank(spell.id());
                String rankStr = rank + "/" + rule.maxLevel();
                g.drawCenteredString(font, rankStr, cx + cellW / 2, cy + 23, learned ? 0xFFD8E4FF : 0xFF9EA4B3);
            }

            if (equipped) {
                g.fill(cx + 2, cy + 2, cx + 6, cy + 6, 0xFF67F0B2);
            }

            if (cy + cellH > gridY && cy < gridY + gridH) {
                int cy1 = Math.max(gridY, cy);
                int cy2 = Math.min(gridY + gridH, cy + cellH);
                this.screen.customClicks.add(new UiClick(cx, cy1, cellW, cy2 - cy1, () -> {
                    this.screen.selectedNodeId = ProgressionTreeLayout.magicSpellNodeId(spell.id());
                    insp.descScroll = 0;
                    insp.syncButtons();
                }));
            }
            if (hovered) {
                this.screen.hoverHints.add(new HoverHint(cx, cy, cellW, cellH,
                    scrollUnlocked
                        ? spell.displayName().copy().append(" • ").append(spell.roleName())
                        : Component.literal("???")
                ));
            }
        }
        g.disableScissor();

        int barX = gridX + gridW + 3;
        g.fill(barX, gridY, barX + 4, gridY + gridH, 0xFF121318);
        if (maxScroll > 0) {
            int thumbH = Math.max(16, Math.round((gridH / (float) totalH) * gridH));
            int thumbY = gridY + Math.round((this.magicGridScroll / (float) maxScroll) * (gridH - thumbH));
            g.fill(barX, thumbY, barX + 4, thumbY + thumbH, 0xFFB07CE8);
        }

        // Left panel footer: points available
        g.fill(leftX + 1, leftY + leftH - 18, leftX + leftW - 1, leftY + leftH - 1, 0xFF161820);
        g.drawString(
            font,
            ProgressionLocalization.tr("screen.swampwanderer.points.magic", ProgressionClientState.getMagicPoints()),
            leftX + 8, leftY + leftH - 13, 0xFFE8C868
        );

        // Right Top Panel: 12 Built-in Spell Slots (6x2)
        int rightX = leftX + leftW + 8;
        int rightW = Math.max(150, this.screen.canvasX + this.screen.canvasW - rightX - 6);
        int topH = Math.max(120, insp.inspY - leftY - 6);
        ProgressionUi.drawPanelFrame(g, rightX, leftY, rightW, topH);

        int unlockedSlots = ProgressionClientState.getUnlockedSpellSlotCount();
        int selectedSlot = ProgressionClientState.getSelectedSpellSlot();
        int slotAreaTop = leftY + 22;
        int slotAreaH = Math.max(76, topH - 28);
        g.drawString(font, Component.literal("Слоти"), rightX + 8, leftY + 7, 0xFFD4AF37);

        int slotCols = 6;
        int slotRows = 2;
        int padX = 10;
        int padY = 6;
        int slotGap = 6;
        int maxWSize = (rightW - padX * 2 - (slotCols - 1) * slotGap) / slotCols;
        int maxHSize = (slotAreaH - padY * 2 - (slotRows - 1) * slotGap) / slotRows;
        int slotSize = Math.max(24, Math.min(maxWSize, maxHSize));
        int slotsGridW = slotCols * slotSize + (slotCols - 1) * slotGap;
        int slotsGridH = slotRows * slotSize + (slotRows - 1) * slotGap;
        int startX = rightX + Math.max(padX, (rightW - slotsGridW) / 2);
        int startY = slotAreaTop + Math.max(padY, (slotAreaH - slotsGridH) / 2);
        int iconSize = Math.max(16, slotSize - 8);

        boolean selectedIsLearned = selectedSpellId != null && (
            config.getMagicRule(selectedSpellId).mode() == SkillAvailability.ALWAYS_ACTIVE
            || config.getMagicRule(selectedSpellId).mode() == SkillAvailability.STARTER_LEARNED
            || ProgressionClientState.isMagicLearned(selectedSpellId)
        );

        for (int slotIdx = 0; slotIdx < 12; slotIdx++) {
            int sc = slotIdx % slotCols;
            int sr = slotIdx / slotCols;
            int sx = startX + sc * (slotSize + slotGap);
            int sy = startY + sr * (slotSize + slotGap);
            final int finalSlotIdx = slotIdx;
            boolean unlocked = slotIdx < unlockedSlots;
            boolean hovered = ProgressionUi.contains(sx, sy, slotSize, slotSize, mouseX, mouseY);
            ResourceLocation eqId = unlocked ? ProgressionClientState.getEquippedSpellInSlot(slotIdx) : null;
            MagicSpellView eqView = eqId != null ? this.screen.magicById.get(eqId) : null;
            boolean isActiveSlot = unlocked && slotIdx == selectedSlot;

            int border = !unlocked ? 0xFF2B261C : (isActiveSlot ? 0xFFFFD875 : (eqView != null ? eqView.accentColor() : 0xFF5A451E));
            ProgressionUi.drawRecessedSlot(g, sx, sy, slotSize, border);
            if (isActiveSlot) {
                g.fill(sx + 1, sy + 1, sx + slotSize - 1, sy + slotSize - 1, 0x26FFD875);
            } else if (hovered && unlocked) {
                g.fill(sx + 1, sy + 1, sx + slotSize - 1, sy + slotSize - 1, 0x1EFFFFFF);
            }

            if (!unlocked) {
                g.drawCenteredString(font, "x", sx + slotSize / 2, sy + slotSize / 2 - 4, 0xFF555866);
                this.screen.hoverHints.add(new HoverHint(sx, sy, slotSize, slotSize,
                    ProgressionLocalization.tr("stat.swampwanderer.spell_slots")
                ));
            } else if (eqView != null && eqView.texture() != null) {
                int ix = sx + (slotSize - iconSize) / 2;
                int iy = sy + (slotSize - iconSize) / 2;
                g.blit(eqView.texture(), ix, iy, iconSize, iconSize, 0.0f, 0.0f, 16, 16, 16, 16);
                this.screen.hoverHints.add(new HoverHint(sx, sy, slotSize, slotSize,
                    eqView.displayName().copy().append(" (ПКМ — зняти)")
                ));
                this.screen.customClicks.add(new UiClick(sx, sy, slotSize, slotSize, () -> {
                    if (selectedIsLearned && !selectedSpellId.equals(eqId)) {
                        PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(finalSlotIdx, selectedSpellId));
                    } else {
                        ProgressionClientState.setSelectedSpellSlotLocal(finalSlotIdx);
                        this.screen.selectedNodeId = ProgressionTreeLayout.magicSpellNodeId(eqId);
                        insp.descScroll = 0;
                        insp.syncButtons();
                    }
                }));
                this.screen.customRightClicks.add(new UiClick(sx, sy, slotSize, slotSize, () ->
                    PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(finalSlotIdx, EquipBuiltInSpellPayload.EMPTY_ID))
                ));
            } else {
                g.drawCenteredString(font, String.valueOf(slotIdx + 1), sx + slotSize / 2, sy + slotSize / 2 - 4, 0xFF7D6129);
                this.screen.hoverHints.add(new HoverHint(sx, sy, slotSize, slotSize,
                    ProgressionLocalization.tr("tooltip.swampwanderer.slot_empty", slotIdx + 1)
                ));
                this.screen.customClicks.add(new UiClick(sx, sy, slotSize, slotSize, () -> {
                    ProgressionClientState.setSelectedSpellSlotLocal(finalSlotIdx);
                    if (selectedIsLearned) {
                        PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(finalSlotIdx, selectedSpellId));
                    }
                }));
            }
        }

        // Right Bottom Panel: Selected Spell Inspector
        ProgressionUi.drawPanelFrame(g, insp.inspX, insp.inspY, rightW, insp.inspH);
        if (selNode != null && selNode.kind() == NodeKind.MAGIC_SPELL && selNode.magicSpell() != null) {
            MagicSpellView spell = selNode.magicSpell();
            ActiveRule rule = config.getMagicRule(spell.id());
            int rank = ProgressionClientState.getMagicRank(spell.id());
            boolean learned = rule.mode() == SkillAvailability.ALWAYS_ACTIVE
                || rule.mode() == SkillAvailability.STARTER_LEARNED
                || ProgressionClientState.isMagicLearned(spell.id());

            boolean scrollUnlocked = ProgressionClientState.isMagicScrollUnlocked(spell.id());
            if (!scrollUnlocked) {
                g.drawString(font, "???", insp.inspX + 8, insp.inspY + 8, 0xFF7D6129);
                g.fill(insp.inspX + 8, insp.inspY + 29, insp.inspX + 30, insp.inspY + 51, 0xFF0A0A0E);
                g.drawCenteredString(font, "?", insp.inspX + 19, insp.inspY + 36, 0xFF7D6129);
                g.drawString(font, "??? • ???", insp.inspX + 36, insp.inspY + 36, 0xFF6B5B3E);
                g.drawString(font, "???", insp.inspX + 8, insp.inspY + 57, 0xFF838794);
                g.drawString(font, "Потрібен світок Iron's Spells", insp.inspX + 8, insp.inspY + 70, 0xFFFFB84D);
            } else {
                g.drawString(font, spell.displayName(), insp.inspX + 8, insp.inspY + 8, 0xFFD4AF37);
                g.fill(insp.inspX + 8, insp.inspY + 29, insp.inspX + 30, insp.inspY + 51, 0xFF0A0A0E);
                if (spell.texture() != null) {
                    g.blit(spell.texture(), insp.inspX + 11, insp.inspY + 32, 16, 16, 0.0f, 0.0f, 16, 16, 16, 16);
                }
                g.drawString(
                    font,
                    spell.roleName().copy().append(" • ").append(spell.schoolName())
                        .append(" • ").append(ProgressionLocalization.tr("screen.swampwanderer.active.rank", rank, rule.maxLevel())),
                    insp.inspX + 36, insp.inspY + 36, spell.accentColor()
                );

                int descY = insp.inspY + 55;
                int descH = Math.max(16, (insp.inspY + insp.inspH - 26) - descY);
                Component desc = spell.description().getString().isBlank()
                    ? ProgressionLocalization.tr("screen.swampwanderer.no_magic_description")
                    : spell.description();
                List<FormattedCharSequence> lines = font.split(desc, rightW - 16);
                int maxDescScroll = Math.max(0, lines.size() * 10 - descH);
                insp.descScroll = Math.max(0, Math.min(maxDescScroll, insp.descScroll));
                g.enableScissor(insp.inspX + 6, descY, insp.inspX + rightW - 6, descY + descH);
                for (int i = 0; i < lines.size(); i++) {
                    int dy = descY + i * 10 - insp.descScroll;
                    if (dy + 10 >= descY && dy <= descY + descH) {
                        g.drawString(font, lines.get(i), insp.inspX + 8, dy, learned ? 0xFFB8BCC8 : 0xFF838794);
                    }
                }
                g.disableScissor();
            }
        } else {
            g.drawCenteredString(
                font,
                ProgressionLocalization.tr("screen.swampwanderer.select_node"),
                insp.inspX + rightW / 2,
                insp.inspY + insp.inspH / 2 - 4,
                0xFF7B8090
            );
        }
    }

    boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (this.screen.activeTab != Tab.MAGIC || this.screen.treeEditor.editMode) {
            return false;
        }
        ProgressionInspector insp = this.screen.inspector;
        int leftW = Math.min(230, Math.max(150, (int) (this.screen.canvasW * 0.43f)));
        int leftX = this.screen.canvasX + 6;
        if (ProgressionUi.contains(leftX, this.screen.canvasY + 6, leftW, this.screen.canvasH - 12, mouseX, mouseY)) {
            this.magicGridScroll = Math.max(0, this.magicGridScroll - (int) (scrollY * 22));
            return true;
        }
        if (ProgressionUi.contains(insp.inspX, insp.inspY, this.screen.width - ProgressionScreen.RAIL_W - 6 - insp.inspX, insp.inspH, mouseX, mouseY)) {
            insp.descScroll = Math.max(0, insp.descScroll - (int) (scrollY * 14));
            return true;
        }
        return true;
    }
}
