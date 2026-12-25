package com.swampwanderer.client;

import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.classes.ClassRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/**
 * Single shared magic slots component used identically by:
 * - Inventory screen (1 row x 12 columns)
 * - Progression -> Magic screen (4 groups x 3 vertical slots, laid out 2x2)
 */
public final class MagicSlotsGrid {
    public static final int TOTAL_SLOTS = 12;
    private static final String[] GROUP_LABELS = {"I", "II", "III", "IV"};

    public record GroupRect(int x, int y, int w, int h, String label) {}

    public record GroupSynergy(String schoolKey, Component schoolName, int bonusPercent) {}

    public record Layout(int[] slotXs, int[] slotYs, int slotSize, List<GroupRect> groups) {
        public int slotX(int index) {
            return this.slotXs[index];
        }

        public int slotY(int index) {
            return this.slotYs[index];
        }
    }

    private MagicSlotsGrid() {}

    public static Layout computeLayout(
        int areaX, int areaY, int areaW, int areaH, int cols, int rows, int gap, int maxSlotSize
    ) {
        int safeCols = Math.max(1, cols);
        int safeRows = Math.max(1, rows);
        int safeGap = Math.max(1, gap);
        int maxW = (areaW - (safeCols - 1) * safeGap) / safeCols;
        int maxH = (areaH - (safeRows - 1) * safeGap) / safeRows;
        int slotSize = Math.max(14, Math.min(maxSlotSize, Math.min(maxW, maxH)));
        int totalW = safeCols * slotSize + (safeCols - 1) * safeGap;
        int totalH = safeRows * slotSize + (safeRows - 1) * safeGap;
        int startX = areaX + Math.max(0, (areaW - totalW) / 2);
        int startY = areaY + Math.max(0, (areaH - totalH) / 2);

        int[] xs = new int[TOTAL_SLOTS];
        int[] ys = new int[TOTAL_SLOTS];
        for (int i = 0; i < TOTAL_SLOTS; i++) {
            xs[i] = startX + (i % safeCols) * (slotSize + safeGap);
            ys[i] = startY + (i / safeCols) * (slotSize + safeGap);
        }
        return new Layout(xs, ys, slotSize, List.of());
    }

    /**
     * Witcher 3 layout: 4 groups of 3 vertical slots arranged 2x2 (no mutagens).
     * Order strictly matches Inventory: I=(1..3), II=(4..6), III=(7..9), IV=(10..12).
     */
    public static Layout computeWitcherGroups2x2Layout(
        int areaX, int areaY, int areaW, int areaH, int maxSlotSize
    ) {
        int groupPadX = 10;
        int groupPadTop = 12;
        int groupPadBot = 6;
        int slotGap = 4;
        int groupGapX = Math.max(10, Math.min(26, areaW / 10));
        int groupGapY = Math.max(8, Math.min(18, areaH / 14));

        int maxByH = (areaH - groupGapY - 2 * (groupPadTop + groupPadBot) - 4 * slotGap) / 6;
        int maxByW = (areaW - groupGapX - 4 * groupPadX) / 2;
        int slotSize = Math.max(14, Math.min(maxSlotSize, Math.min(maxByW, maxByH)));

        int groupW = Math.max(slotSize + groupPadX * 2, Math.min(slotSize + 36, (areaW - groupGapX) / 2));
        int groupH = groupPadTop + 3 * slotSize + 2 * slotGap + groupPadBot;

        int totalW = 2 * groupW + groupGapX;
        int totalH = 2 * groupH + groupGapY;
        int originX = areaX + Math.max(0, (areaW - totalW) / 2);
        int originY = areaY + Math.max(0, (areaH - totalH) / 2);

        List<GroupRect> groups = new ArrayList<>(4);
        int[] xs = new int[TOTAL_SLOTS];
        int[] ys = new int[TOTAL_SLOTS];
        for (int grp = 0; grp < 4; grp++) {
            int gc = grp % 2;
            int gr = grp / 2;
            int gx = originX + gc * (groupW + groupGapX);
            int gy = originY + gr * (groupH + groupGapY);
            groups.add(new GroupRect(gx, gy, groupW, groupH, GROUP_LABELS[grp]));
            int sx = gx + (groupW - slotSize) / 2;
            for (int k = 0; k < 3; k++) {
                int idx = grp * 3 + k;
                xs[idx] = sx;
                ys[idx] = gy + groupPadTop + k * (slotSize + slotGap);
            }
        }
        return new Layout(xs, ys, slotSize, List.copyOf(groups));
    }

    private static GroupSynergy[] computeGroupSynergies(
        Map<ResourceLocation, MagicSpellView> spellsById, int unlockedSlots, ProgressionConfig config
    ) {
        GroupSynergy[] out = new GroupSynergy[4];
        int pct = Math.max(0, config.getMagicGroupSynergyPercent());
        if (pct <= 0) {
            return out;
        }
        for (int g = 0; g < 4; g++) {
            int base = g * 3;
            if (base + 2 >= unlockedSlots) {
                continue;
            }
            String schoolKey = null;
            Component schoolName = null;
            boolean match = true;
            for (int k = 0; k < 3; k++) {
                ResourceLocation spellId = ProgressionClientState.getEquippedSpellInSlot(base + k);
                MagicSpellView view = spellId != null ? spellsById.get(spellId) : null;
                if (view == null || view.schoolKey() == null || view.schoolKey().isBlank()) {
                    match = false;
                    break;
                }
                if (schoolKey == null) {
                    schoolKey = view.schoolKey();
                    schoolName = view.schoolName();
                } else if (!schoolKey.equals(view.schoolKey())) {
                    match = false;
                    break;
                }
            }
            if (match && schoolKey != null) {
                out[g] = new GroupSynergy(schoolKey, schoolName, pct);
            }
        }
        return out;
    }

    public static List<FormattedCharSequence> render(
        GuiGraphics g,
        Font font,
        Layout layout,
        Map<ResourceLocation, MagicSpellView> spellsById,
        int screenWidth,
        int mouseX,
        int mouseY,
        String filledActionHint,
        String emptyActionHint
    ) {
        int unlockedSlots = ProgressionClientState.getUnlockedSpellSlotCount();
        int selectedSlot = ProgressionClientState.getSelectedSpellSlot();
        ProgressionConfig config = ProgressionClientState.getConfig();
        int maxTipW = Math.max(120, Math.min(220, screenWidth - 24));

        GroupSynergy[] synergies = computeGroupSynergies(spellsById, unlockedSlots, config);
        Map<String, Integer> schoolTotalBonus = new HashMap<>();
        for (GroupSynergy syn : synergies) {
            if (syn != null) {
                schoolTotalBonus.merge(syn.schoolKey(), syn.bonusPercent(), Integer::sum);
            }
        }

        // Draw Witcher 3 group container cards when present (highlighted in theme accent when synergy is active!)
        for (int grpIdx = 0; grpIdx < layout.groups().size(); grpIdx++) {
            GroupRect grp = layout.groups().get(grpIdx);
            GroupSynergy syn = grpIdx < synergies.length ? synergies[grpIdx] : null;
            boolean active = syn != null;

            g.fill(grp.x(), grp.y(), grp.x() + grp.w(), grp.y() + grp.h(), InventoryThemeConfig.panelAlt());
            if (active) {
                g.fill(grp.x() + 1, grp.y() + 1, grp.x() + grp.w() - 1, grp.y() + grp.h() - 1, InventoryThemeConfig.selectedFill());
                g.renderOutline(grp.x(), grp.y(), grp.w(), grp.h(), InventoryThemeConfig.accent());
                g.renderOutline(grp.x() + 1, grp.y() + 1, grp.w() - 2, grp.h() - 2, InventoryThemeConfig.accentSoft(0x77));
            } else {
                g.renderOutline(grp.x(), grp.y(), grp.w(), grp.h(), InventoryThemeConfig.borderSoft(0xBB));
            }
            int corner = active ? InventoryThemeConfig.accent() : InventoryThemeConfig.accentSoft(0xCC);
            g.fill(grp.x(), grp.y(), grp.x() + 4, grp.y() + 1, corner);
            g.fill(grp.x(), grp.y(), grp.x() + 1, grp.y() + 4, corner);
            g.fill(grp.x() + grp.w() - 4, grp.y(), grp.x() + grp.w(), grp.y() + 1, corner);
            g.fill(grp.x() + grp.w() - 1, grp.y(), grp.x() + grp.w(), grp.y() + 4, corner);
            g.fill(grp.x(), grp.y() + grp.h() - 1, grp.x() + 4, grp.y() + grp.h(), corner);
            g.fill(grp.x(), grp.y() + grp.h() - 4, grp.x() + 1, grp.y() + grp.h(), corner);
            g.fill(grp.x() + grp.w() - 4, grp.y() + grp.h() - 1, grp.x() + grp.w(), grp.y() + grp.h(), corner);
            g.fill(grp.x() + grp.w() - 1, grp.y() + grp.h() - 4, grp.x() + grp.w(), grp.y() + grp.h(), corner);

            String headerText = active ? (grp.label() + " +" + syn.bonusPercent() + "%") : grp.label();
            g.drawCenteredString(
                font,
                headerText,
                grp.x() + grp.w() / 2,
                grp.y() + 2,
                active ? InventoryThemeConfig.accent() : InventoryThemeConfig.textMuted()
            );
        }

        List<FormattedCharSequence> hoveredTooltip = null;
        int size = layout.slotSize();
        int iconSize = Math.max(10, size - 6);

        for (int i = 0; i < TOTAL_SLOTS; i++) {
            int sx = layout.slotX(i);
            int sy = layout.slotY(i);
            boolean unlocked = i < unlockedSlots;
            boolean isSelected = unlocked && i == selectedSlot;
            boolean hovered = ProgressionUi.contains(sx, sy, size, size, mouseX, mouseY);
            ResourceLocation spellId = unlocked ? ProgressionClientState.getEquippedSpellInSlot(i) : null;
            MagicSpellView view = spellId != null ? spellsById.get(spellId) : null;
            GroupSynergy groupSyn = synergies[i / 3];

            int border = !unlocked
                ? InventoryThemeConfig.disabledBorder()
                : (isSelected
                    ? InventoryThemeConfig.accent()
                    : (hovered
                        ? InventoryThemeConfig.accentSoft(0xCC)
                        : (groupSyn != null ? InventoryThemeConfig.accentSoft(0xAA) : InventoryThemeConfig.slotBorder())));
            ProgressionUi.drawRecessedSlot(g, sx, sy, size, border);

            if (!unlocked) {
                g.fill(sx + 1, sy + 1, sx + size - 1, sy + size - 1, InventoryThemeConfig.shadow(0x55));
                ProgressionUi.drawLockIcon(g, sx + size / 2, sy + size / 2, InventoryThemeConfig.disabledText());
            } else {
                if (isSelected) {
                    g.fill(sx + 1, sy + 1, sx + size - 1, sy + size - 1, InventoryThemeConfig.selectedFill());
                    g.renderOutline(sx + 1, sy + 1, size - 2, size - 2, InventoryThemeConfig.accentSoft(0xAA));
                } else if (hovered) {
                    g.fill(sx + 1, sy + 1, sx + size - 1, sy + size - 1, InventoryThemeConfig.hoverFill());
                }

                if (view != null && view.texture() != null) {
                    int ix = sx + (size - iconSize) / 2;
                    int iy = sy + (size - iconSize) / 2;
                    g.blit(view.texture(), ix, iy, iconSize, iconSize, 0.0f, 0.0f, 16, 16, 16, 16);
                } else {
                    g.drawCenteredString(
                        font,
                        String.valueOf(i + 1),
                        sx + size / 2,
                        sy + size / 2 - 4,
                        isSelected ? InventoryThemeConfig.text() : InventoryThemeConfig.textMuted()
                    );
                }
            }

            if (hovered) {
                List<FormattedCharSequence> tip = new ArrayList<>(
                    buildSlotTooltip(font, i, unlocked, view, config, maxTipW, filledActionHint, emptyActionHint)
                );
                if (groupSyn != null) {
                    int totalPct = schoolTotalBonus.getOrDefault(groupSyn.schoolKey(), groupSyn.bonusPercent());
                    String synText = "Бонус групи " + GROUP_LABELS[i / 3] + ": +" + groupSyn.bonusPercent()
                        + "% (" + groupSyn.schoolName().getString() + ")"
                        + (totalPct > groupSyn.bonusPercent() ? (" · усього +" + totalPct + "%") : "");
                    tip.addAll(font.split(Component.literal(synText).withStyle(ChatFormatting.GREEN), maxTipW));
                }
                hoveredTooltip = tip;
            }
        }

        // If hovering a group card background/header (outside individual slots), show group synergy tooltip
        if (hoveredTooltip == null) {
            for (int grpIdx = 0; grpIdx < layout.groups().size(); grpIdx++) {
                GroupRect grp = layout.groups().get(grpIdx);
                if (!ProgressionUi.contains(grp.x(), grp.y(), grp.w(), grp.h(), mouseX, mouseY)) {
                    continue;
                }
                GroupSynergy syn = grpIdx < synergies.length ? synergies[grpIdx] : null;
                List<Component> lines = new ArrayList<>();
                if (syn != null) {
                    lines.add(Component.literal("Група " + grp.label() + " · Бонус активний").withStyle(ChatFormatting.GOLD));
                    lines.add(Component.literal("Школа: " + syn.schoolName().getString()).withStyle(ChatFormatting.AQUA));
                    lines.add(Component.literal("Бонус: +" + syn.bonusPercent() + "% сили заклинань").withStyle(ChatFormatting.GREEN));
                    int totalPct = schoolTotalBonus.getOrDefault(syn.schoolKey(), syn.bonusPercent());
                    if (totalPct > syn.bonusPercent()) {
                        lines.add(Component.literal("Усього для школи: +" + totalPct + "%").withStyle(ChatFormatting.YELLOW));
                    }
                } else {
                    lines.add(Component.literal("Група " + grp.label()).withStyle(ChatFormatting.GOLD));
                    lines.add(Component.literal(
                        "3 заклинання однієї школи дають +" + config.getMagicGroupSynergyPercent() + "% сили цієї школи"
                    ).withStyle(ChatFormatting.GRAY));
                }
                hoveredTooltip = wrapComponents(font, lines, maxTipW);
                break;
            }
        }
        return hoveredTooltip;
    }

    public static int hitTest(Layout layout, double mx, double my) {
        int size = layout.slotSize();
        for (int i = 0; i < TOTAL_SLOTS; i++) {
            if (ProgressionUi.contains(layout.slotX(i), layout.slotY(i), size, size, mx, my)) {
                return i;
            }
        }
        return -1;
    }

    public static String formatSeconds(float sec) {
        if (Math.abs(sec - Math.rint(sec)) < 0.05f) {
            return String.valueOf(Math.round(sec));
        }
        return String.format(Locale.ROOT, "%.1f", sec);
    }

    public static List<FormattedCharSequence> wrapComponents(Font font, List<Component> components, int maxWidth) {
        int safeW = Math.max(96, maxWidth);
        List<FormattedCharSequence> out = new ArrayList<>();
        for (Component c : components) {
            List<FormattedCharSequence> split = font.split(c, safeW);
            if (split.isEmpty()) {
                out.add(FormattedCharSequence.EMPTY);
            } else {
                out.addAll(split);
            }
        }
        return out;
    }

    public static List<FormattedCharSequence> buildSpellTooltip(
        Font font, MagicSpellView view, ProgressionConfig config, int maxWidth, String actionHint
    ) {
        ActiveRule rule = config.getMagicRule(view.id());
        int rawRank = ProgressionClientState.getMagicRank(view.id());
        int effectiveMax = ClassRules.getEffectiveMagicMaxLevel(ProgressionClientState.getData(), view.id(), rule.maxLevel());
        int rank = Math.max(1, Math.min(rawRank, effectiveMax));
        int manaCost = IronsSpellbooksCompat.getSpellManaCost(view.id(), rank, rule.reductionPerLevelPercent());
        float cdSec = IronsSpellbooksCompat.getSpellCooldownSeconds(view.id());
        Component desc = view.description().getString().isBlank()
            ? ProgressionLocalization.tr("screen.swampwanderer.no_magic_description")
            : view.description();

        List<Component> lines = new ArrayList<>();
        lines.add(view.displayName().copy().withStyle(ChatFormatting.GOLD));
        lines.add(view.roleName().copy().append(" • ").append(view.schoolName()).withStyle(ChatFormatting.YELLOW));
        lines.add(Component.literal("Рівень: " + rawRank + "/" + effectiveMax).withStyle(ChatFormatting.AQUA));
        lines.add(Component.literal("Мана: " + manaCost + "  ·  Кулдаун: " + formatSeconds(cdSec) + " с").withStyle(ChatFormatting.BLUE));
        lines.add(desc.copy().withStyle(ChatFormatting.GRAY));
        if (actionHint != null && !actionHint.isBlank()) {
            lines.add(Component.literal(actionHint).withStyle(ChatFormatting.DARK_GRAY));
        }
        return wrapComponents(font, lines, maxWidth);
    }

    private static List<FormattedCharSequence> buildSlotTooltip(
        Font font,
        int slotIndex,
        boolean unlocked,
        MagicSpellView view,
        ProgressionConfig config,
        int maxWidth,
        String filledActionHint,
        String emptyActionHint
    ) {
        if (!unlocked) {
            return wrapComponents(font, List.of(
                Component.literal("Магічний слот #" + (slotIndex + 1) + " (Заблоковано)").withStyle(ChatFormatting.GRAY),
                Component.literal("Відкривається у Прокачка → Пасивні → Слоти заклинань").withStyle(ChatFormatting.YELLOW)
            ), maxWidth);
        }
        if (view == null) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Порожній магічний слот #" + (slotIndex + 1)).withStyle(ChatFormatting.GOLD));
            if (emptyActionHint != null && !emptyActionHint.isBlank()) {
                lines.add(Component.literal(emptyActionHint).withStyle(ChatFormatting.GRAY));
            }
            return wrapComponents(font, lines, maxWidth);
        }
        return buildSpellTooltip(font, view, config, maxWidth, filledActionHint);
    }
}
