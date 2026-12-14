package com.swampwanderer.progression;

import com.swampwanderer.progression.SpecializationType.BaseClass;
import com.swampwanderer.progression.SpecializationType.StatProfile;
import com.swampwanderer.progression.SpecializationType.Subclass;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * UI titles and localized perk/stat summary formatting for SpecializationType.
 */
public final class SpecializationText {
    private SpecializationText() {}

    public static String getNodeTitle(BaseClass base, int rank) {
        if (base == null) return "";
        int r = Math.max(1, Math.min(base.maxRank(), rank));
        return switch (base) {
            case WARRIOR -> switch (r) {
                case 1 -> "Шлях Воїна";
                case 2 -> "Витривалість бійця";
                case 3 -> "Поставлений удар";
                case 4 -> "Захисна стійка";
                default -> "Загартування тіла";
            };
            case MAGE -> switch (r) {
                case 1 -> "Шлях Мага";
                case 2 -> "Магічний потік";
                case 3 -> "Арканна концентрація";
                case 4 -> "Швидкий відкат";
                default -> "Майстерність магії";
            };
            case DUELIST -> switch (r) {
                case 1 -> "Шлях Клинка і Іскри";
                case 2 -> "Темп бою";
                case 3 -> "Тактичний міст";
                case 4 -> "Вивірений випад";
                case 5 -> "Гнучкість стійки";
                default -> "Абсолютний ритм";
            };
            case BATTLE_MAGE -> switch (r) {
                case 1 -> "Шлях Чародійського Клинка";
                case 2 -> "Арканний потік";
                case 3 -> "Арканний міст";
                case 4 -> "Бойова концентрація";
                case 5 -> "Стихійна гнучкість";
                default -> "Резонанс клинка і закляття";
            };
        };
    }

    public static String getNodeTitle(Subclass sub, int rank) {
        if (sub == null) return "";
        int r = Math.max(1, Math.min(sub.maxRank(), rank));
        return switch (sub) {
            case ASSASSIN -> switch (r) {
                case 1 -> "Шлях Тіні";
                case 2 -> "Гострий погляд I";
                case 3 -> "Живучість тіні";
                case 4 -> "Токсичне лезо";
                case 5 -> "Гострий погляд II";
                case 6 -> "Майстер клинка і тіні";
                case 7 -> "Безшумна хода";
                case 8 -> "Володар невидимості";
                case 9 -> "Привид тіні";
                default -> "Смертельний вирок";
            };
            case BERSERK -> switch (r) {
                case 1 -> "Шлях Люті";
                case 2 -> "Живучість звіра I";
                case 3 -> "Нестримний натиск";
                case 4 -> "Живучість звіра II";
                case 5 -> "Загартована шкіра";
                default -> "Апогей люті";
            };
            case TANK -> switch (r) {
                case 1 -> "Шлях Бастіону";
                case 2 -> "Титанова плита I";
                case 3 -> "Глуха оборона";
                case 4 -> "Титанова плита II";
                case 5 -> "Непохитний оплот";
                default -> "Жива фортеця";
            };
            case ELEMENTAL_MAGE -> switch (r) {
                case 1 -> "Шлях Стихій";
                case 2 -> "Арканна міць I";
                case 3 -> "Елементальний резонанс";
                case 4 -> "Арканна міць II";
                case 5 -> "Зосередження";
                default -> "Володар стихій";
            };
            case HEALER -> switch (r) {
                case 1 -> "Шлях Милосердя";
                case 2 -> "Чистий розум I";
                case 3 -> "Аура очищення";
                case 4 -> "Благословення життя";
                case 5 -> "Чистий розум II";
                default -> "Аватар світла";
            };
            case ALCHEMIST -> switch (r) {
                case 1 -> "Шлях Еліксирів";
                case 2 -> "Стійка формула I";
                case 3 -> "Ощадливий варщик";
                case 4 -> "Їдкий концентрат";
                case 5 -> "Чистий організм";
                default -> "Каталізатор";
            };
        };
    }

    public static List<String> buildPerkSummaryLines(BaseClass base, int rank) {
        if (base == null || rank <= 0) return List.of();
        List<String> lines = new ArrayList<>(buildBuffSummaryLines(SpecializationType.basePerkDelta(base, rank)));
        if (base == BaseClass.DUELIST && rank == 3) {
            lines.add("Відкриття Тактичного мосту (сумісність із гілкою Воїна та Мага на 80%)");
        } else if (base == BaseClass.BATTLE_MAGE && rank == 3) {
            lines.add("Відкриття Арканного мосту (сумісність із гілкою Мага та Воїна на 80%)");
        }
        return lines;
    }

    public static List<String> buildPerkSummaryLines(Subclass sub, int rank) {
        if (sub == null || rank <= 0) return List.of();
        return buildBuffSummaryLines(SpecializationType.subclassPerkDelta(sub, rank));
    }

    public static List<String> buildBuffSummaryLines(PlayerProgressionData data) {
        if (data == null || data.getBaseClass() == null) {
            return List.of();
        }
        return buildBuffSummaryLines(SpecializationType.computeCombinedProfile(data));
    }

    private static List<String> buildBuffSummaryLines(StatProfile total) {
        List<String> lines = new ArrayList<>();

        if (total.maxHealthMult() > 0.001) lines.add("+" + pct(total.maxHealthMult()) + "% Макс. HP");
        if (total.maxStaminaMult() > 0.001) lines.add("+" + pct(total.maxStaminaMult()) + "% Стаміна");
        if (total.staminaRegenMult() > 0.001) lines.add("+" + pct(total.staminaRegenMult()) + "% Реген стаміни");
        if (total.attackDamageMult() > 0.001) lines.add("+" + pct(total.attackDamageMult()) + "% Фіз. шкода");
        if (total.attackSpeedMult() > 0.001) lines.add("+" + pct(total.attackSpeedMult()) + "% Шв. атаки");
        if (total.armorMult() > 0.001) lines.add("+" + pct(total.armorMult()) + "% Броня");
        if (total.knockbackRes() > 0.001) lines.add("+" + pct(total.knockbackRes()) + "% Стійкість до відкид.");
        if (total.moveSpeedMult() > 0.001) lines.add("+" + pct(total.moveSpeedMult()) + "% Швидкість");
        if (total.maxManaMult() > 0.001) lines.add("+" + pct(total.maxManaMult()) + "% Мана");
        if (total.manaRegenMult() > 0.001) lines.add("+" + pct(total.manaRegenMult()) + "% Реген мани");
        if (total.spellPowerMult() > 0.001) lines.add("+" + pct(total.spellPowerMult()) + "% Сила закл.");
        if (total.castTimeReduction() > 0.001) lines.add("-" + pct(total.castTimeReduction()) + "% Час касту");
        if (total.spellCooldownReduction() > 0.001) lines.add("+" + pct(total.spellCooldownReduction()) + "% CDR");
        if (total.spellResist() > 0.001) lines.add("+" + pct(total.spellResist()) + "% Опір магії");
        if (total.extraCritChance() > 0.001) lines.add("+" + fmt1(total.extraCritChance()) + "% Кріт шанс");
        if (total.backstabCritChance() > 0.001) lines.add("+" + fmt1(total.backstabCritChance()) + "% Кріт у спину");
        if (total.toxicBladeBonus() > 0.001) lines.add("+" + pct(total.toxicBladeBonus()) + "% Шкода по отруєних");
        if (total.dodgeStaminaCostDelta() < -0.001) lines.add("-" + pct(-total.dodgeStaminaCostDelta()) + "% Стам. на dodge");
        if (total.guardStaminaCostDelta() < -0.001) lines.add("-" + pct(-total.guardStaminaCostDelta()) + "% Стам. на блок");
        if (total.bloodlustMaxStacks() > 0) lines.add("Жага бою: до " + total.bloodlustMaxStacks() + " стаків");
        if (total.outgoingHealBonus() > 0.001) lines.add("+" + pct(total.outgoingHealBonus()) + "% Сила хілу");
        if (total.buffPotionDurationBonus() > 0.001) lines.add("+" + pct(total.buffPotionDurationBonus()) + "% Тривалість бафів");
        if (total.enemyDebuffDurationBonus() > 0.001) lines.add("+" + pct(total.enemyDebuffDurationBonus()) + "% Трив. дебафів на ворогах");
        if (total.debuffDurationSelfReduction() > 0.001) lines.add("-" + pct(total.debuffDurationSelfReduction()) + "% Трив. дебафів на собі");
        if (total.incomingCritDamageReduction() > 0.001) lines.add("-" + pct(total.incomingCritDamageReduction()) + "% Вхідний кріт-урон");
        if (total.poisonAcidResist() > 0.001) lines.add("+" + pct(total.poisonAcidResist()) + "% Опір отруті й кислоті");
        if (total.stepSoundReduction() >= 0.99) lines.add("Повне гасіння звуку кроків (100%)");
        else if (total.stepSoundReduction() > 0.001) lines.add("-" + pct(total.stepSoundReduction()) + "% Гучність кроків");
        if (total.hyperarmor()) lines.add("Гіперброня проти легких атак");
        if (total.parryWeakness()) lines.add("Парирування накладає Слабкість на ворога");
        if (total.elementalResonance()) lines.add("Елементальний резонанс (+15% урону при зміні стихії)");
        if (total.supportAura()) lines.add("Аура очищення (8 бл.: +10% хілу та -15% дебафів союзникам)");
        if (total.frugalBrewer()) lines.add("Ощадливий варщик (25% шанс не витратити зілля)");
        if (total.catalyst()) lines.add("Каталізатор (+10% урону рейду по ворогах із 2+ дебафами)");
        if (total.duelistTempo()) lines.add("Темп бою (кожен 3-й удар відновлює 10% мани)");
        if (total.duelistFlexStance()) lines.add("Гнучкість стійки: зменшує штраф від натовпу (3+) до +10%");
        if (total.duelistAbsoluteRhythm()) lines.add("Абсолютний ритм: каст відновлює 15% стаміни, парирування -1.5с КД");
        if (total.battleMageArcaneFlow()) lines.add("Арканний потік (удар відновлює 8% мани та -0.5с КД)");
        if (total.battleMageCloseCast()) lines.add("Бойова концентрація (-15% касту в ближньому бою)");
        if (total.battleMageResonance()) lines.add("Резонанс клинка і закляття: крит здешевлює (-25% мана) і прискорює (+15%) наступний каст");
        if (total.invisibilityMastery()) lines.add("Володар Невидимості: повна прокачка закл., -50% мани, -35% КД, +100% трив., +25% урону в невидимості");
        if (total.phantomStrikes()) lines.add("Привид тіні: перші 3 удари не розкривають позицію мобам");
        if (total.instantKillChance() > 0.0001) lines.add("1% шанс миттєвого вбивства (не діє на босів)");

        if (total.maxManaMult() < -0.001) lines.add("Дебаф: -" + pct(-total.maxManaMult()) + "% Мана");
        if (total.manaRegenMult() < -0.001) lines.add("Дебаф: -" + pct(-total.manaRegenMult()) + "% Реген мани");
        if (total.spellPowerMult() < -0.001) lines.add("Дебаф: -" + pct(-total.spellPowerMult()) + "% Сила закл.");
        if (total.attackDamageMult() < -0.001) lines.add("Дебаф: -" + pct(-total.attackDamageMult()) + "% Вихідний урон");
        if (total.maxStaminaMult() < -0.001) lines.add("Дебаф: -" + pct(-total.maxStaminaMult()) + "% Стаміна");
        if (total.moveSpeedMult() < -0.001) lines.add("Дебаф: -" + pct(-total.moveSpeedMult()) + "% Швидкість");
        if (total.spellResist() < -0.001) lines.add("Дебаф: -" + pct(-total.spellResist()) + "% Опір магії");
        if (total.dodgeStaminaCostDelta() > 0.001) lines.add("Дебаф: +" + pct(total.dodgeStaminaCostDelta()) + "% Стам. на dodge");
        if (total.guardStaminaCostDelta() > 0.001) lines.add("Дебаф: +" + pct(total.guardStaminaCostDelta()) + "% Стам. на блок");
        if (total.aoeIncomingDamageMult() > 0.001) lines.add("Дебаф: +" + pct(total.aoeIncomingDamageMult()) + "% Вхідний AoE урон");
        if (total.incomingPhysicalDamageMult() > 0.001) lines.add("Дебаф: +" + pct(total.incomingPhysicalDamageMult()) + "% Вхідний фіз. урон");
        if (total.lowHpIncomingDamageMult() > 0.001) lines.add("Дебаф: +" + pct(total.lowHpIncomingDamageMult()) + "% Вхідний урон при HP<40%");
        if (total.incomingHealDelta() < -0.001) lines.add("Дебаф: -" + pct(-total.incomingHealDelta()) + "% Вхідне лікування");
        if (total.crowdVulnerability() > 0.001) lines.add("Дебаф: +" + pct(total.crowdVulnerability()) + "% Урон від натовпу (3+)");

        return lines;
    }

    private static String pct(double val) {
        return fmt1(val * 100.0);
    }

    private static String fmt1(double val) {
        if (Math.abs(val - Math.round(val)) < 0.05) {
            return String.valueOf(Math.round(val));
        }
        return String.format(Locale.ROOT, "%.1f", val);
    }
}
