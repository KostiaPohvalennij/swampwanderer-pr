package com.swampwanderer.client;

import com.swampwanderer.classes.ClassConfig;
import com.swampwanderer.classes.ClassPerk;
import com.swampwanderer.classes.ClassStatCalculator;
import com.swampwanderer.classes.ClassType;
import com.swampwanderer.classes.ClassUniqueAbilityRegistry;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.classes.SubclassType;
import com.swampwanderer.progression.PassiveStat;
import com.swampwanderer.progression.ProgressionConfig;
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
                appendTreePerks(lines, "warrior", scale, cd, cfg);
            }
            case MAGE -> {
                double scale = (cd != null && cd.getCenterClass() == ClassType.MAGE && cd.getActiveMageSubclass() != null)
                    ? cfg.ratios.baseWithSubclass
                    : cfg.ratios.baseSolo;
                renderBaseEntries(lines, "mage", scale, cfg);
                appendTreePerks(lines, "mage", scale, cd, cfg);
            }
            case DUELIST -> {
                lines.add(new TraitLine("Мультиклас:", Kind.HEADER));
                lines.add(new TraitLine("+ Воїн-підклас " + pct(cfg.ratios.duelistWarrior) + "%", Kind.BONUS));
                lines.add(new TraitLine("+ Маг-підклас " + pct(cfg.ratios.duelistMage) + "%", Kind.BONUS));
                lines.add(new TraitLine("Без бази й дебафів підкласів", Kind.NOTE));
                appendTreePerks(lines, "duelist", 1.0, cd, cfg);
            }
            case BATTLE_MAGE -> {
                lines.add(new TraitLine("Мультиклас:", Kind.HEADER));
                lines.add(new TraitLine("+ Воїн-підклас " + pct(cfg.ratios.battleMageWarrior) + "%", Kind.BONUS));
                lines.add(new TraitLine("+ Маг-підклас " + pct(cfg.ratios.battleMageMage) + "%", Kind.BONUS));
                lines.add(new TraitLine("Без бази й дебафів підкласів", Kind.NOTE));
                appendTreePerks(lines, "battle_mage", 1.0, cd, cfg);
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
        lines.add(new TraitLine("Базові бонуси (" + pct(scale) + "%):", Kind.HEADER));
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
        if (subEntries.isEmpty()) {
            lines.add(new TraitLine("Статус:", Kind.HEADER));
            lines.add(new TraitLine("Прокачка у розробці (на майбутнє)", Kind.NOTE));
            if (sub == SubclassType.MONK) {
                lines.add(new TraitLine("Ресурс: Віра (при макс. = повний баф)", Kind.BONUS));
                lines.add(new TraitLine("Штраф: -50% макс. Віри з чужою зброєю", Kind.DEBUFF));
                appendTreePerks(lines, sub.id(), 1.0, cd, cfg);
                lines.add(new TraitLine("ПКМ по вузлу → дерево перків", Kind.NOTE));
            }
            lines.add(new TraitLine(" ", Kind.NOTE));
            lines.add(new TraitLine("ЛКМ по слоту → вставити", Kind.NOTE));
            return lines;
        }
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

        lines.add(new TraitLine("Базові бонуси (" + pct(scale) + "%):", Kind.HEADER));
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

        appendTreePerks(lines, sub.id(), scale, cd, cfg);

        lines.add(new TraitLine(" ", Kind.NOTE));
        lines.add(new TraitLine("ЛКМ по слоту → вставити", Kind.NOTE));
        lines.add(new TraitLine("ПКМ по вузлу → дерево перків", Kind.NOTE));
        return lines;
    }

    private static void appendTreePerks(List<TraitLine> lines, String treeId, double scale, PlayerClassData cd, ClassConfig cfg) {
        List<ClassPerk> perks = ClassPerk.forTree(treeId);
        if (perks.isEmpty()) {
            return;
        }
        lines.add(new TraitLine("Прокачка гілки:", Kind.HEADER));
        boolean any = false;
        for (ClassPerk p : perks) {
            int rank = cd != null ? cd.getPerkRank(p.id()) : 0;
            if (rank <= 0) {
                continue;
            }
            any = true;
            if (p.kind() == ClassPerk.Kind.PASSIVE) {
                double effScale = (p == ClassPerk.MONK_MELEE_MASTER || p == ClassPerk.MONK_PILLAR_OF_FAITH) ? 1.0 : scale;
                double val = p.valuePerRank(cfg) * rank * effScale;
                lines.add(new TraitLine("+ " + p.title() + " (" + rank + "/" + p.maxRank() + "): +" + p.formatValue(val), Kind.BONUS));
                if (p == ClassPerk.MONK_PILLAR_OF_FAITH && rank >= 5) {
                    int regenPct = pct(cfg.monk.pillarOfFaithRank5DecayReduction);
                    lines.add(new TraitLine("+ Реген Віри +" + regenPct + "%", Kind.BONUS));
                }
            } else {
                lines.add(new TraitLine("• " + p.title() + " (відкрито)", Kind.BONUS));
            }
        }
        if (!any) {
            lines.add(new TraitLine("Не прокачано", Kind.NOTE));
        }
    }

    private static void addSummaryPct(List<TraitLine> lines, String label, double v, boolean invertIsGood) {
        if (Math.abs(v) < 0.001) {
            return;
        }
        boolean good = invertIsGood ? v < 0.0 : v > 0.0;
        double shown = invertIsGood ? -v : v;
        lines.add(new TraitLine((good ? "+ " : "- ") + label + " " + fmtPct(shown), good ? Kind.BONUS : Kind.DEBUFF));
    }

    public static List<TraitLine> buildAllActiveBuffsSummary(PlayerClassData cd, ClassConfig cfg) {
        List<TraitLine> lines = new ArrayList<>();
        boolean hasClass = cd != null && cfg != null && cd.getCenterClass() != null;
        if (hasClass) {
            ClassStatCalculator.ComputedClassStats s = ClassStatCalculator.compute(cd, cfg);
            lines.add(new TraitLine("Класи та перки:", Kind.HEADER));
            int before = lines.size();
            addSummaryPct(lines, "HP", s.maxHealthMult(), false);
            addSummaryPct(lines, "Стаміна", s.staminaMult(), false);
            addSummaryPct(lines, "Реген стам.", s.staminaRegenMult(), false);
            addSummaryPct(lines, "Ближн. урон", s.meleeDamageMult(), false);
            addSummaryPct(lines, "Швидк. атаки", s.attackSpeedMult(), false);
            addSummaryPct(lines, "Броня", s.armorMult(), false);
            if (Math.abs(s.armorNegation()) >= 0.05) {
                lines.add(new TraitLine("+ Проб. броні " + String.format(Locale.ROOT, "%+.1f", s.armorNegation()), Kind.BONUS));
            }
            addSummaryPct(lines, "Імпакт", s.impactMult(), false);
            addSummaryPct(lines, "Стійк. стану", s.stunArmorMult(), false);
            addSummaryPct(lines, "Стійк. відк.", s.knockbackResist(), false);
            addSummaryPct(lines, "Швидк. руху", s.moveSpeedMult(), false);
            addSummaryPct(lines, "Мана", s.maxManaMult(), false);
            addSummaryPct(lines, "Реген мани", s.manaRegenMult(), false);
            addSummaryPct(lines, "Сила закл.", s.spellPowerMult(), false);
            addSummaryPct(lines, "Стих. закл.", s.elementalAttackPowerBonus(), false);
            addSummaryPct(lines, "Вогонь", s.fireSpellPowerMult(), false);
            addSummaryPct(lines, "Лід", s.iceSpellPowerMult(), false);
            addSummaryPct(lines, "Блискавка", s.lightningSpellPowerMult(), false);
            addSummaryPct(lines, "Природа", s.natureSpellPowerMult(), false);
            addSummaryPct(lines, "КД закл.", s.cooldownReduction(), false);
            addSummaryPct(lines, "Час касту", s.castTimeReduction(), false);
            if (Math.abs(s.critChanceBonus()) >= 0.05) {
                boolean good = s.critChanceBonus() > 0;
                lines.add(new TraitLine((good ? "+ " : "- ") + "Крит " + fmtPctPoints(s.critChanceBonus()), good ? Kind.BONUS : Kind.DEBUFF));
            }
            addSummaryPct(lines, "Бекстаб", s.backstabDamageBonus(), false);
            addSummaryPct(lines, "Дворуч.", s.twoHandedDamageBonus(), false);
            addSummaryPct(lines, "Низьке HP", s.lowHpMaxDamageBonus(), false);
            addSummaryPct(lines, "Вхідн. урон", s.incomingDamageMult() - 1.0, true);
            addSummaryPct(lines, "Лікування", s.healingBonus(), false);
            addSummaryPct(lines, "Трив. бафів", s.buffDurationBonus(), false);
            addSummaryPct(lines, "Трив. зілль", s.potionDurationBonus(), false);
            addSummaryPct(lines, "Отрути", s.poisonDebuffPowerBonus(), false);
            addSummaryPct(lines, "Вампіризм", s.lifestealRatio(), false);
            addSummaryPct(lines, "Кровотеча", s.bleedChance(), false);
            addSummaryPct(lines, "Шанс отрути", s.poisonChance(), false);
            addSummaryPct(lines, "Шанс стану", s.stunChance(), false);
            addSummaryPct(lines, "Опір контр.", s.ccResist(), false);
            addSummaryPct(lines, "Ухил. стам.", s.dodgeStaminaReduction(), false);
            addSummaryPct(lines, "Економ. мани", s.spellManaCostReduction(), false);
            addSummaryPct(lines, "Опір отруті", s.poisonResist(), false);

            if (cd.isSubclassActive(SubclassType.MONK)) {
                double maxF = Math.max(0.0, ProgressionClientState.getClientMaxFaith());
                double curF = Math.max(0.0, Math.min(maxF, ProgressionClientState.getClientFaith()));
                if (maxF > 0.001) {
                    double buff = ((maxF / 10.0) * cfg.monk.faithDamagePer10Max) * (0.5 + 0.5 * (curF / maxF));
                    addSummaryPct(lines, "Баф Віри", buff, false);
                }
                int mm = Math.min(ClassPerk.MONK_MELEE_MASTER.maxRank(), cd.getPerkRank(ClassPerk.MONK_MELEE_MASTER.id()));
                if (mm > 0) {
                    addSummaryPct(lines, "Ближн. бій", mm * cfg.monk.meleeMasterBonusPerRank, false);
                }
                int pf = Math.min(ClassPerk.MONK_PILLAR_OF_FAITH.maxRank(), cd.getPerkRank(ClassPerk.MONK_PILLAR_OF_FAITH.id()));
                if (pf > 0) {
                    lines.add(new TraitLine("+ Макс. Віра +" + Math.round(pf * cfg.monk.pillarOfFaithMaxPerRank), Kind.BONUS));
                }
            }
            if (lines.size() == before) {
                lines.add(new TraitLine("Немає активних бонусів", Kind.NOTE));
            }
        }

        ProgressionConfig pCfg = ProgressionClientState.getConfig();
        List<TraitLine> passiveLines = new ArrayList<>();
        for (PassiveStat stat : PassiveStat.values()) {
            int rank = ProgressionClientState.getPassiveRank(stat);
            if (rank <= 0) {
                continue;
            }
            ProgressionConfig.PassiveRule rule = pCfg.getPassiveRule(stat);
            double total = rule.cumulativeBonus(stat, rank);
            String label = switch (stat) {
                case HEALTH -> "Здоров'я";
                case STAMINA -> "Стаміна";
                case MANA -> "Мана";
                case SPELL_SLOTS -> "Слоти чар";
                case CRIT_CHANCE -> "Шанс криту";
                case CARRY_CAPACITY -> "Місткість";
            };
            String valStr = (stat == PassiveStat.CRIT_CHANCE)
                ? fmtPctPoints(total)
                : ((Math.abs(total - Math.rint(total)) < 0.05)
                    ? ("+" + Math.round(total))
                    : String.format(Locale.ROOT, "%+.1f", total));
            passiveLines.add(new TraitLine("+ " + label + " " + valStr, Kind.BONUS));
        }
        if (!passiveLines.isEmpty()) {
            lines.add(new TraitLine("Пасивні стати:", Kind.HEADER));
            lines.addAll(passiveLines);
        }

        if (lines.isEmpty()) {
            lines.add(new TraitLine("Немає активних бафів", Kind.NOTE));
        }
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
