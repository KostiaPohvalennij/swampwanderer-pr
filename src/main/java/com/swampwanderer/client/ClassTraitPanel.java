package com.swampwanderer.client;

import com.swampwanderer.classes.ClassConfig;
import com.swampwanderer.classes.ClassType;
import com.swampwanderer.classes.ClassUniqueAbilityRegistry;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.classes.SubclassType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;

/**
 * Shared UI component rendering class/subclass bonuses (green), debuffs (red),
 * and unique abilities strictly from ClassConfig.classTraits and ClassUniqueAbilityRegistry.
 * All colors come exclusively from InventoryThemeConfig.
 */
public final class ClassTraitPanel {
    public enum Kind {
        HEADER,
        BONUS,
        DEBUFF,
        NOTE
    }

    public record TraitLine(String text, Kind kind) {}

    private ClassTraitPanel() {}

    private static int pct(double ratio) {
        return (int) Math.round(ratio * 100.0);
    }

    private static String fmtPct(double ratio) {
        int v = pct(ratio);
        return (v >= 0 ? "+" : "") + v + "%";
    }

    private static String fmtPctPoints(double pts) {
        if (Math.abs(pts - Math.rint(pts)) < 0.05) {
            int v = (int) Math.round(pts);
            return (v >= 0 ? "+" : "") + v + "%";
        }
        return String.format(Locale.ROOT, "%+.1f%%", pts);
    }

    private static String formatValue(ClassConfig.ClassTraitEntry entry, double scale) {
        String stat = entry.stat != null ? entry.stat.trim().toLowerCase(Locale.ROOT) : "";
        double v = entry.value * scale;
        return switch (stat) {
            case "crit_chance" -> fmtPctPoints(v);
            case "elemental_attack_cooldown", "nature_cooldown", "cooldown_reduction", "cast_time_reduction" -> fmtPct(-v);
            default -> fmtPct(v);
        };
    }

    private static String resolveLabel(ClassConfig.ClassTraitEntry entry) {
        if (entry.label != null && !entry.label.isBlank()) {
            return entry.label;
        }
        return entry.stat != null ? entry.stat : "";
    }

    private static TraitLine formatTraitLine(ClassConfig.ClassTraitEntry entry, double scale, ClassConfig cfg) {
        String stat = entry.stat != null ? entry.stat.trim().toLowerCase(Locale.ROOT) : "";
        String prefix = entry.debuff ? "- " : "+ ";
        if ("low_hp_max_damage".equals(stat) && !entry.debuff) {
            String txt = "+ При низькому HP (" + pct(cfg.berserk.lowHpStartThreshold) + "%→"
                + pct(cfg.berserk.lowHpFullThreshold) + "%): до " + fmtPct(entry.value * scale);
            return new TraitLine(txt, Kind.BONUS);
        }
        return new TraitLine(prefix + resolveLabel(entry) + " " + formatValue(entry, scale),
            entry.debuff ? Kind.DEBUFF : Kind.BONUS);
    }

    private static void appendUniqueAbilities(
        List<TraitLine> lines,
        String nodeId,
        boolean includeParentInherited,
        ClassConfig cfg
    ) {
        List<ClassConfig.ClassUniqueAbilityEntry> abilities =
            ClassUniqueAbilityRegistry.getAbilitiesForDisplay(nodeId, includeParentInherited, cfg);
        if (abilities.isEmpty()) {
            return;
        }
        lines.add(new TraitLine("Унікальна здібність:", Kind.HEADER));
        for (ClassConfig.ClassUniqueAbilityEntry a : abilities) {
            String title = (a.name != null && !a.name.isBlank()) ? a.name : a.id;
            if (a.enabled) {
                lines.add(new TraitLine("• " + title, Kind.BONUS));
            } else {
                lines.add(new TraitLine("• " + title + " (у розробці)", Kind.NOTE));
            }
        }
    }

    public static List<TraitLine> buildForBaseClass(ClassType base, PlayerClassData cd, ClassConfig cfg) {
        List<TraitLine> lines = new ArrayList<>();
        if (base == null || cfg == null) {
            return lines;
        }
        switch (base) {
            case WARRIOR -> {
                double scale = (cd != null && cd.getCenterClass() == ClassType.WARRIOR && cd.getActiveWarriorSubclass() != null)
                    ? cfg.ratios.baseWithSubclass
                    : cfg.ratios.baseSolo;
                renderBaseEntries(lines, "warrior", scale, cfg);
            }
            case MAGE -> {
                double scale = (cd != null && cd.getCenterClass() == ClassType.MAGE && cd.getActiveMageSubclass() != null)
                    ? cfg.ratios.baseWithSubclass
                    : cfg.ratios.baseSolo;
                renderBaseEntries(lines, "mage", scale, cfg);
            }
            case DUELIST -> {
                lines.add(new TraitLine("Мультиклас:", Kind.HEADER));
                lines.add(new TraitLine("+ Воїн-підклас " + pct(cfg.ratios.duelistWarrior) + "%", Kind.BONUS));
                lines.add(new TraitLine("+ Маг-підклас " + pct(cfg.ratios.duelistMage) + "%", Kind.BONUS));
                lines.add(new TraitLine("Без бази й дебафів підкласів", Kind.NOTE));
            }
            case BATTLE_MAGE -> {
                lines.add(new TraitLine("Мультиклас:", Kind.HEADER));
                lines.add(new TraitLine("+ Воїн-підклас " + pct(cfg.ratios.battleMageWarrior) + "%", Kind.BONUS));
                lines.add(new TraitLine("+ Маг-підклас " + pct(cfg.ratios.battleMageMage) + "%", Kind.BONUS));
                lines.add(new TraitLine("Без бази й дебафів підкласів", Kind.NOTE));
            }
        }
        lines.add(new TraitLine(" ", Kind.NOTE));
        lines.add(new TraitLine("ЛКМ по слоту → вставити", Kind.NOTE));
        lines.add(new TraitLine("ПКМ по вузлу → дерево перків", Kind.NOTE));
        return lines;
    }

    private static void renderBaseEntries(List<TraitLine> lines, String baseId, double scale, ClassConfig cfg) {
        List<ClassConfig.ClassTraitEntry> entries = cfg.getTraitsFor(baseId);
        List<ClassConfig.ClassTraitEntry> bonuses = new ArrayList<>();
        List<ClassConfig.ClassTraitEntry> debuffs = new ArrayList<>();
        for (ClassConfig.ClassTraitEntry e : entries) {
            if (e.debuff) {
                debuffs.add(e);
            } else {
                bonuses.add(e);
            }
        }
        lines.add(new TraitLine("Бонуси (" + pct(scale) + "%):", Kind.HEADER));
        for (ClassConfig.ClassTraitEntry b : bonuses) {
            lines.add(formatTraitLine(b, scale, cfg));
        }
        if (!debuffs.isEmpty()) {
            lines.add(new TraitLine("Дебаф (" + pct(scale) + "%):", Kind.HEADER));
            for (ClassConfig.ClassTraitEntry d : debuffs) {
                lines.add(formatTraitLine(d, scale, cfg));
            }
        }
        appendUniqueAbilities(lines, baseId, false, cfg);
    }

    public static List<TraitLine> buildForSubclass(SubclassType sub, PlayerClassData cd, ClassConfig cfg) {
        List<TraitLine> lines = new ArrayList<>();
        if (sub == null || cfg == null) {
            return lines;
        }
        ClassType center = cd != null ? cd.getCenterClass() : null;
        boolean isMulti = center != null && center.isMulticlass();
        double scale = 1.0;
        if (isMulti) {
            if (center == ClassType.DUELIST) {
                scale = sub.isWarriorGroup() ? cfg.ratios.duelistWarrior : cfg.ratios.duelistMage;
            } else {
                scale = sub.isWarriorGroup() ? cfg.ratios.battleMageWarrior : cfg.ratios.battleMageMage;
            }
        }

        String parentId = sub.isWarriorGroup() ? "warrior" : "mage";
        String parentGenitive = sub.isWarriorGroup() ? "Воїна" : "Мага";
        double parentScale = cfg.ratios.baseWithSubclass;

        List<ClassConfig.ClassTraitEntry> subEntries = cfg.getTraitsFor(sub.id());
        List<ClassConfig.ClassTraitEntry> subBonuses = new ArrayList<>();
        List<ClassConfig.ClassTraitEntry> subDebuffs = new ArrayList<>();
        double subHpBonus = 0.0;
        for (ClassConfig.ClassTraitEntry e : subEntries) {
            if (e.debuff) {
                subDebuffs.add(e);
            } else {
                subBonuses.add(e);
                if ("max_health".equalsIgnoreCase(e.stat) || "hp".equalsIgnoreCase(e.stat)) {
                    subHpBonus += e.value * scale;
                }
            }
        }

        lines.add(new TraitLine("Бонуси (" + pct(scale) + "%):", Kind.HEADER));
        for (ClassConfig.ClassTraitEntry b : subBonuses) {
            lines.add(formatTraitLine(b, scale, cfg));
        }

        List<ClassConfig.ClassTraitEntry> parentDebuffs = new ArrayList<>();
        if (!isMulti) {
            List<String> parentBonusParts = new ArrayList<>();
            for (ClassConfig.ClassTraitEntry pe : cfg.getTraitsFor(parentId)) {
                if (pe.debuff) {
                    parentDebuffs.add(pe);
                } else {
                    String part = resolveLabel(pe) + " " + formatValue(pe, parentScale);
                    if (subHpBonus > 0.001 && ("max_health".equalsIgnoreCase(pe.stat) || "hp".equalsIgnoreCase(pe.stat))) {
                        part += " (разом HP " + fmtPct(subHpBonus + pe.value * parentScale) + ")";
                    }
                    parentBonusParts.add(part);
                }
            }
            if (!parentBonusParts.isEmpty()) {
                lines.add(new TraitLine("+ Від " + parentGenitive + " (" + pct(parentScale) + "%): "
                    + String.join(", ", parentBonusParts), Kind.BONUS));
            }
        }

        String debuffHeader = sub == SubclassType.ASSASSIN ? "Дебаф «Легка статура»:" : "Дебаф:";
        lines.add(new TraitLine(debuffHeader, Kind.HEADER));
        if (isMulti) {
            lines.add(new TraitLine("Не діє у мультикласі", Kind.NOTE));
        } else {
            double subOffDmgDebuff = 0.0;
            for (ClassConfig.ClassTraitEntry d : subDebuffs) {
                lines.add(formatTraitLine(d, 1.0, cfg));
                if ("offensive_damage".equalsIgnoreCase(d.stat)) {
                    subOffDmgDebuff += d.value;
                }
            }
            for (ClassConfig.ClassTraitEntry pd : parentDebuffs) {
                String line = "- Від " + parentGenitive + " (" + pct(parentScale) + "%): "
                    + resolveLabel(pd) + " " + formatValue(pd, parentScale);
                if (subOffDmgDebuff < -0.001 && "melee_damage".equalsIgnoreCase(pd.stat)) {
                    line += " (разом у ближн. бою " + fmtPct(subOffDmgDebuff + pd.value * parentScale) + ")";
                }
                lines.add(new TraitLine(line, Kind.DEBUFF));
            }
        }

        if (!isMulti) {
            appendUniqueAbilities(lines, sub.id(), true, cfg);
        }

        lines.add(new TraitLine(" ", Kind.NOTE));
        lines.add(new TraitLine("ЛКМ по слоту → вставити", Kind.NOTE));
        lines.add(new TraitLine("ПКМ по вузлу → дерево перків", Kind.NOTE));
        return lines;
    }

    /**
     * Renders colored wrapped trait lines inside a clipped scroll region.
     * @return maxScroll in pixels
     */
    public static int render(
        GuiGraphics g,
        Font font,
        List<TraitLine> lines,
        int x,
        int y,
        int width,
        int height,
        int scroll
    ) {
        record WrappedRow(FormattedCharSequence seq, int color) {}
        List<WrappedRow> rows = new ArrayList<>();
        for (TraitLine tl : lines) {
            int col = switch (tl.kind()) {
                case HEADER -> InventoryThemeConfig.accent();
                case BONUS -> InventoryThemeConfig.statusPositive();
                case DEBUFF -> InventoryThemeConfig.statusNegative();
                case NOTE -> InventoryThemeConfig.textDim();
            };
            List<FormattedCharSequence> wrapped = font.split(net.minecraft.network.chat.Component.literal(tl.text()), width);
            if (wrapped.isEmpty()) {
                rows.add(new WrappedRow(FormattedCharSequence.EMPTY, col));
            } else {
                for (FormattedCharSequence seq : wrapped) {
                    rows.add(new WrappedRow(seq, col));
                }
            }
        }
        int contentH = rows.size() * 10;
        int maxScroll = Math.max(0, contentH - height);
        int clampedScroll = Math.max(0, Math.min(maxScroll, scroll));

        g.enableScissor(x - 2, y, x + width + 2, y + height);
        for (int i = 0; i < rows.size(); i++) {
            int dy = y + i * 10 - clampedScroll;
            if (dy + 10 >= y && dy <= y + height) {
                g.drawString(font, rows.get(i).seq(), x, dy, rows.get(i).color());
            }
        }
        g.disableScissor();
        return maxScroll;
    }
}
