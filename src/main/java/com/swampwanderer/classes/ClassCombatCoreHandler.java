package com.swampwanderer.classes;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.combat.WeaponAbilitySystem;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionAttachments;
import com.swampwanderer.progression.ProgressionEvents;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Server-authoritative combat & effect handler for Stage 2 base/subclass bonuses/debuffs
 * and all 58 Stage 3 passive perks (zero client imports).
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID)
public final class ClassCombatCoreHandler {
    private static final ThreadLocal<Boolean> ADJUSTING_EFFECT = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final Map<UUID, Long> RECENT_POTION_DRINK_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> RECENT_HEALING_POTION_TICK = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> IN_ALCHEMIST_POTION_SHARE = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final Map<UUID, Long> RECENT_SPELL_HEAL_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Double> RECENT_SPELL_HEAL_BONUS = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> RECENT_SPELL_HEAL_CASTER_ID = new ConcurrentHashMap<>();
    private static final Map<UUID, String> LAST_ELEMENT_SCHOOL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_ELEMENT_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> RECENT_BUFF_SPELL_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> RECENT_BUFF_SPELL_CASTER_ID = new ConcurrentHashMap<>();
    private static final java.util.Set<UUID> ACTIVE_BLEED_ENTITIES = ConcurrentHashMap.newKeySet();

    private static final String KEY_LAST_COMBAT = "swampwanderer_last_combat_tick";
    private static final String KEY_BLEED_UNTIL = "swampwanderer_bleed_until";
    private static final String KEY_BLEED_TICK = "swampwanderer_bleed_next_tick";
    private static final String KEY_BLEED_ATTACKER = "swampwanderer_bleed_attacker";
    private static final String KEY_STUN_ICD = "swampwanderer_class_stun_icd";

    private ClassCombatCoreHandler() {}

    public static void clearAllRuntimeState() {
        RECENT_POTION_DRINK_TICK.clear();
        RECENT_HEALING_POTION_TICK.clear();
        RECENT_SPELL_HEAL_TICK.clear();
        RECENT_SPELL_HEAL_BONUS.clear();
        RECENT_SPELL_HEAL_CASTER_ID.clear();
        LAST_ELEMENT_SCHOOL.clear();
        LAST_ELEMENT_TICK.clear();
        RECENT_BUFF_SPELL_TICK.clear();
        RECENT_BUFF_SPELL_CASTER_ID.clear();
        ACTIVE_BLEED_ENTITIES.clear();
    }

    public static ClassStatCalculator.ComputedClassStats getStats(ServerPlayer player) {
        if (player == null) {
            return ClassStatCalculator.ComputedClassStats.zero();
        }
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        return ClassStatCalculator.compute(data.getClassData(), ClassConfigManager.get());
    }

    /**
     * Called from IronsSpellbooksCompat when SpellHealEvent fires (since ISS SpellHealEvent is immutable).
     */
    public static void recordSpellHeal(LivingEntity caster, LivingEntity target, float amount) {
        if (caster instanceof ServerPlayer sp && target != null && !target.level().isClientSide()) {
            String waId = WeaponAbilitySystem.getActiveAbilityId(sp);
            if (waId != null && !WeaponAbilitySystem.allowsClassDamage(waId)) {
                return;
            }
            ClassStatCalculator.ComputedClassStats stats = getStats(sp);
            if (Math.abs(stats.healingBonus()) > 0.001 || stats.cleanseOnHealChance() > 0.001) {
                RECENT_SPELL_HEAL_TICK.put(target.getUUID(), target.level().getGameTime());
                RECENT_SPELL_HEAL_BONUS.put(target.getUUID(), stats.healingBonus());
                RECENT_SPELL_HEAL_CASTER_ID.put(target.getUUID(), sp.getUUID());
            }
        }
    }

    /**
     * Called from IronsSpellbooksCompat when SpellOnCastEvent fires for non-attacking spells,
     * so buffs applied without an effectSource entity (e.g. target.addEffect) still inherit
     * the caster's Healer buff duration and shield bonuses.
     */
    public static void recordSupportSpellCast(ServerPlayer caster, ResourceLocation spellId) {
        if (caster == null || spellId == null || IronsSpellbooksCompat.isAttackSpell(spellId)) {
            return;
        }
        String waId = WeaponAbilitySystem.getActiveAbilityId(caster);
        if (waId != null && !WeaponAbilitySystem.allowsClassEffects(waId)) {
            return;
        }
        ClassStatCalculator.ComputedClassStats stats = getStats(caster);
        if (Math.abs(stats.buffDurationBonus()) > 0.001 || stats.shieldBonus() > 0.001) {
            RECENT_BUFF_SPELL_TICK.put(caster.getUUID(), caster.level().getGameTime());
            RECENT_BUFF_SPELL_CASTER_ID.put(caster.getUUID(), caster.getUUID());
        }
    }

    /**
     * Called from IronsSpellbooksCompat when SpellOnCastEvent fires.
     */
    public static int modifySpellManaCost(ServerPlayer player, ResourceLocation spellId, int manaCost) {
        if (player == null || manaCost <= 0) {
            return manaCost;
        }
        String waId = WeaponAbilitySystem.getActiveAbilityId(player);
        if (waId != null && !WeaponAbilitySystem.allowsClassResource(waId)) {
            return manaCost;
        }
        ClassConfig cfg = ClassConfigManager.get();
        ClassStatCalculator.ComputedClassStats stats = getStats(player);
        double red = stats.spellManaCostReduction();
        if (spellId != null && cfg.isHealingSpell(spellId)) {
            red += stats.healSpellCostReduction();
        }
        if (red > 0.001) {
            float factor = (float) Math.max(0.20, 1.0 - red);
            manaCost = Math.max(0, Math.round(manaCost * factor));
        }
        if (spellId != null && ClassActiveSkillsHandler.isOverloadActive(player)) {
            var spell = io.redspace.ironsspellbooks.api.registry.SpellRegistry.getSpell(spellId);
            String schoolPath = (spell != null && spell.getSchoolType() != null && spell.getSchoolType().getId() != null)
                ? spell.getSchoolType().getId().getPath()
                : null;
            if (cfg.isElementalSchool(schoolPath)) {
                manaCost = Math.max(0, (int) Math.round(manaCost * cfg.specialFinal.overloadManaMultiplier));
            }
        }
        return manaCost;
    }

    /**
     * Called from SpellPowerClassMixin on AbstractSpell#getSpellPower and #getEntityPowerMultiplier.
     * Applies Elemental Mage attacking spell power bonus strictly to elemental attacking spells,
     * and non-attacking spell power debuff strictly to non-attacking spells (disabled in multiclass).
     */
    public static float getSpellPowerClassMultiplier(Player player, ResourceLocation spellId, String schoolPath) {
        if (player == null || spellId == null) {
            return 1.0f;
        }
        String waId = WeaponAbilitySystem.getActiveAbilityId(player);
        if (waId != null && !WeaponAbilitySystem.allowsClassDamage(waId)) {
            return 1.0f;
        }
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        ClassConfig cfg = ClassConfigManager.get();
        ClassStatCalculator.ComputedClassStats stats = ClassStatCalculator.compute(data.getClassData(), cfg);
        boolean isAttack = IronsSpellbooksCompat.isAttackSpell(spellId);
        boolean isElemental = schoolPath != null && cfg.isElementalSchool(schoolPath);
        boolean isNature = "nature".equalsIgnoreCase(schoolPath);
        double mult = 1.0;
        if (isAttack && isElemental && Math.abs(stats.elementalAttackPowerBonus()) > 1.0E-5) {
            mult *= (1.0 + stats.elementalAttackPowerBonus());
        }
        if (!isAttack && Math.abs(stats.nonAttackSpellPowerMult() - 1.0) > 1.0E-5) {
            mult *= stats.nonAttackSpellPowerMult();
        }
        if (isAttack && !isNature
            && Math.abs(stats.directOffensiveSpellMult() - 1.0) > 1.0E-5
            && cfg.isDirectOffensiveSpell(spellId)) {
            mult *= stats.directOffensiveSpellMult();
        }
        if (player instanceof ServerPlayer sp) {
            if (ClassDuelistHandler.isInArcaneBladeEcho(sp)) {
                return (float) (mult * cfg.battleMagePerks.arcaneBladeEchoPowerRatio);
            }
            mult *= ClassDuelistHandler.getActiveConduitMultiplier(sp);
        }
        return (float) mult;
    }

    /**
     * Called from IronsSpellbooksCompat when SpellCooldownAddedEvent.Pre fires.
     */
    public static int modifySpellCooldown(ServerPlayer player, ResourceLocation spellId, String schoolPath, int cooldownTicks) {
        if (player == null || cooldownTicks <= 1 || spellId == null) {
            return cooldownTicks;
        }
        String waId = WeaponAbilitySystem.getActiveAbilityId(player);
        if (waId != null && !WeaponAbilitySystem.allowsClassCooldown(waId)) {
            return cooldownTicks;
        }
        ClassConfig cfg = ClassConfigManager.get();
        ClassStatCalculator.ComputedClassStats stats = getStats(player);
        boolean isAttack = IronsSpellbooksCompat.isAttackSpell(spellId);
        boolean isElemental = schoolPath != null && cfg.isElementalSchool(schoolPath);
        boolean isNature = "nature".equalsIgnoreCase(schoolPath);
        double red = 0.0;
        if (cfg.isHealingSpell(spellId)) {
            red += stats.healSpellCdReduction();
        } else {
            if (isElemental && ClassActiveSkillsHandler.isOverloadActive(player)) {
                return 0;
            }
            if (isAttack && isElemental) {
                red += stats.elementalAttackCooldownBonus();
                red += stats.elemAttackCdReduction();
            }
        }
        if (isNature && stats.natureCooldownReduction() > 0.001) {
            red += stats.natureCooldownReduction();
        }
        if (red <= 0.001) {
            return cooldownTicks;
        }
        float factor = (float) Math.max(0.20, 1.0 - red);
        return Math.max(0, Math.round(cooldownTicks * factor));
    }

    /**
     * Called from IronsSpellbooksCompat when SpellDamageEvent fires.
     */
    public static float modifySpellDamage(LivingEntity caster, LivingEntity target, ResourceLocation spellId, String schoolPath, float amount) {
        if (!(caster instanceof ServerPlayer sp) || amount <= 0.0f) {
            return amount;
        }
        String waId = WeaponAbilitySystem.getActiveAbilityId(sp);
        if (waId != null && !WeaponAbilitySystem.allowsClassDamage(waId)) {
            return amount;
        }
        ClassConfig cfg = ClassConfigManager.get();
        ClassStatCalculator.ComputedClassStats stats = getStats(sp);
        float mult = 1.0f;

        if (Math.abs(stats.outgoingOffensiveDamageMult() - 1.0) > 0.001
            && (spellId == null || IronsSpellbooksCompat.isAttackSpell(spellId))) {
            mult *= (float) stats.outgoingOffensiveDamageMult();
        }
        if (spellId != null) {
            boolean isAoe = cfg.isAoESpell(spellId);
            boolean isElemental = schoolPath != null && cfg.isElementalSchool(schoolPath);
            if (isElemental && isAoe && stats.elemAoeBonus() > 0.001) {
                mult *= (float) (1.0 + stats.elemAoeBonus());
            }
            if (isElemental && !isAoe && stats.elemSingleBonus() > 0.001) {
                mult *= (float) (1.0 + stats.elemSingleBonus());
            }
            if (Math.abs(stats.poisonDebuffPowerBonus()) > 0.001 && cfg.isPoisonDebuffSpell(spellId)) {
                mult *= (float) (1.0 + stats.poisonDebuffPowerBonus());
            }
        }
        // Elemental combo perk (+5%/rank when casting a different element within 6s)
        if (stats.elemComboBonus() > 0.001 && schoolPath != null && cfg.isElementalSchool(schoolPath)) {
            long now = sp.level().getGameTime();
            String prevSchool = LAST_ELEMENT_SCHOOL.get(sp.getUUID());
            Long prevTick = LAST_ELEMENT_TICK.get(sp.getUUID());
            if (prevSchool != null && !prevSchool.equalsIgnoreCase(schoolPath)
                && prevTick != null && (now - prevTick) <= 120L) {
                mult *= (float) (1.0 + stats.elemComboBonus());
            }
            LAST_ELEMENT_SCHOOL.put(sp.getUUID(), schoolPath);
            LAST_ELEMENT_TICK.put(sp.getUUID(), now);
        }
        // Alchemist boss-debuff bonus (+4%/rank dmg vs debuffed bosses)
        if (stats.bossDebuffBonus() > 0.001 && target != null && ProgressionEvents.isBossEntity(target) && hasHarmfulEffect(target)) {
            mult *= (float) (1.0 + stats.bossDebuffBonus());
        }
        // Monk active Faith scaling on skills/spells
        if (MonkFaithSystem.isMonk(sp)) {
            mult *= MonkFaithSystem.computeMonkDamageMultiplier(sp, false);
        }
        float finalDmg = Math.max(0.0f, amount * mult);
        if (waId == null || WeaponAbilitySystem.allowsClassTriggers(waId)) {
            ClassActiveSkillsHandler.handleElementalResonance(sp, target, schoolPath, finalDmg);
        }
        return finalDmg;
    }

    @SubscribeEvent
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide() || event.getAmount() <= 0.0f) {
            return;
        }
        ClassConfig cfg = ClassConfigManager.get();
        DamageSource source = event.getSource();
        LivingEntity victim = event.getEntity();
        long now = victim.level().getGameTime();

        // Attacker modifiers
        if (source.getEntity() instanceof ServerPlayer attacker && attacker != victim) {
            attacker.getPersistentData().putLong(KEY_LAST_COMBAT, now);
            String waId = WeaponAbilitySystem.getAbilityId(source);
            boolean allowClassDmg = (waId == null) || WeaponAbilitySystem.allowsClassDamage(waId);
            boolean allowClassTriggers = (waId == null) || WeaponAbilitySystem.allowsClassTriggers(waId);
            ClassStatCalculator.ComputedClassStats atkStats = getStats(attacker);
            float mult = 1.0f;

            if (allowClassDmg) {
                // Healer offensive damage debuff (-15%: melee applied additively on generic.attack_damage in ClassAttributeApplier,
                // attacking spells applied once in modifySpellDamage; ranged/projectile weapons applied here)
                if (Math.abs(atkStats.outgoingOffensiveDamageMult() - 1.0) > 0.001
                    && !isSpellDamageSource(source)
                    && source.getDirectEntity() != attacker) {
                    mult *= (float) atkStats.outgoingOffensiveDamageMult();
                }

                // Berserk 2H weapon bonus (+15% base +3%/rank perk)
                if (Math.abs(atkStats.twoHandedDamageBonus()) > 0.001
                    && attacker.getMainHandItem().is(ClassWeaponTags.BERSERK)) {
                    mult *= (float) (1.0 + atkStats.twoHandedDamageBonus());
                }

                // Berserk low-HP scaling (0% at startThreshold, ramps smoothly to max at fullThreshold)
                if (Math.abs(atkStats.lowHpMaxDamageBonus()) > 0.001) {
                    double maxHp = Math.max(1.0, attacker.getMaxHealth());
                    double hpRatio = attacker.getHealth() / maxHp;
                    double start = cfg.berserk.lowHpStartThreshold;
                    double full = cfg.berserk.lowHpFullThreshold;
                    if (hpRatio < start) {
                        double span = Math.max(0.01, start - full);
                        double ratio = Mth.clamp((start - hpRatio) / span, 0.0, 1.0);
                        mult *= (float) (1.0 + atkStats.lowHpMaxDamageBonus() * ratio);
                    }
                }

                // Berserk <40% HP perk (+4%/rank)
                if (atkStats.berserkLowHp40Bonus() > 0.001
                    && attacker.getHealth() / Math.max(1.0f, attacker.getMaxHealth()) < 0.40f) {
                    mult *= (float) (1.0 + atkStats.berserkLowHp40Bonus());
                }

                // Assassin backstab damage (+20% base +4%/rank perk)
                if (source.getDirectEntity() == attacker
                    && atkStats.backstabDamageBonus() > 0.001
                    && ProgressionEvents.isBehindTarget(attacker, victim)) {
                    mult *= (float) (1.0 + atkStats.backstabDamageBonus());
                }

                // Alchemist poison/debuff DoT power bonus
                if (Math.abs(atkStats.poisonDebuffPowerBonus()) > 0.001 && isPoisonOrDebuffDamage(source)) {
                    mult *= (float) (1.0 + atkStats.poisonDebuffPowerBonus());
                }

                // Alchemist boss-debuff bonus
                if (atkStats.bossDebuffBonus() > 0.001 && ProgressionEvents.isBossEntity(victim) && hasHarmfulEffect(victim)) {
                    mult *= (float) (1.0 + atkStats.bossDebuffBonus());
                }

                // Monk active Faith buff + Melee Master perk
                if (MonkFaithSystem.isMonk(attacker)) {
                    mult *= MonkFaithSystem.computeMonkDamageMultiplier(attacker, source.getDirectEntity() == attacker);
                }

                if (mult != 1.0f) {
                    event.setAmount(event.getAmount() * mult);
                    if (mult > 1.0f && waId == null) {
                        WeaponAbilitySystem.recordClassDamageMultiplier(attacker, mult);
                    }
                }
                if (source.getDirectEntity() == attacker) {
                    event.setAmount(ClassDuelistHandler.applyAlternationBonus(attacker, source, event.getAmount()));
                }
            }

            // Direct melee procs
            if (allowClassTriggers && source.getDirectEntity() == attacker) {
                MonkFaithSystem.onMonkMeleeHit(attacker);
                // Berserk lifesteal (+1%/rank)
                if (atkStats.lifestealRatio() > 0.001 && event.getAmount() > 0.0f) {
                    attacker.heal((float) (event.getAmount() * atkStats.lifestealRatio()));
                }
                // Assassin bleed (+5%/rank, 4s DoT)
                if (atkStats.bleedChance() > 0.001 && attacker.getRandom().nextDouble() < atkStats.bleedChance()) {
                    victim.getPersistentData().putLong(KEY_BLEED_UNTIL, now + 80L);
                    victim.getPersistentData().putUUID(KEY_BLEED_ATTACKER, attacker.getUUID());
                    if (victim.getPersistentData().getLong(KEY_BLEED_TICK) < now) {
                        victim.getPersistentData().putLong(KEY_BLEED_TICK, now + 20L);
                    }
                    ACTIVE_BLEED_ENTITIES.add(victim.getUUID());
                }
                // Assassin poison (+5%/rank)
                if (atkStats.poisonChance() > 0.001 && attacker.getRandom().nextDouble() < atkStats.poisonChance()) {
                    victim.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0, false, true, true));
                }
                // Berserk stun (+5%/rank, 1.2s with 3s ICD per target)
                if (atkStats.stunChance() > 0.001
                    && victim.getPersistentData().getLong(KEY_STUN_ICD) <= now
                    && attacker.getRandom().nextDouble() < atkStats.stunChance()) {
                    victim.getPersistentData().putLong(KEY_STUN_ICD, now + 60L);
                    victim.addEffect(new MobEffectInstance(SwampWandererMod.ROOT_STUN, 24, 0, false, true, true));
                    victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 24, 3, false, false, false));
                }
                // Tank boss/mob threat boost (+10%/rank chance to pull aggro)
                if (atkStats.bossThreatBonus() > 0.001 && victim instanceof Mob mob && mob.getTarget() != attacker) {
                    double chance = Math.min(1.0, 0.35 + atkStats.bossThreatBonus());
                    if (attacker.getRandom().nextDouble() < chance) {
                        mob.setTarget(attacker);
                    }
                }
            }
        }

        // Defender modifiers
        if (victim instanceof ServerPlayer defender) {
            defender.getPersistentData().putLong(KEY_LAST_COMBAT, now);
            ClassStatCalculator.ComputedClassStats defStats = getStats(defender);
            float inMult = 1.0f;
            if (Math.abs(defStats.incomingDamageMult() - 1.0) > 0.001) {
                inMult *= (float) defStats.incomingDamageMult();
            }
            // Tank block DR (-3%/rank while blocking; weapon-ability shields do not inherit class DR)
            if (defStats.blockDamageReduction() > 0.001 && defender.isBlocking()) {
                inMult *= (float) Math.max(0.20, 1.0 - defStats.blockDamageReduction());
            }
            // Alchemist poison resistance (-10%/rank)
            if (defStats.poisonResist() > 0.001 && isPoisonOrDebuffDamage(source)) {
                double keep = Math.max(0.0, 1.0 - defStats.poisonResist());
                if (keep <= 0.001) {
                    event.setCanceled(true);
                    return;
                }
                inMult *= (float) keep;
            }
            if (inMult != 1.0f) {
                event.setAmount(event.getAmount() * inMult);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingKnockBack(net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent event) {
        if (event.getEntity().level().isClientSide() || !(event.getEntity() instanceof ServerPlayer defender)) {
            return;
        }
        double kbMult = getStats(defender).incomingKnockbackMult();
        if (Math.abs(kbMult - 1.0) > 0.001) {
            event.setStrength(event.getStrength() * (float) kbMult);
        }
    }

    @SubscribeEvent
    public static void onLivingHeal(LivingHealEvent event) {
        if (event.getEntity().level().isClientSide() || event.getAmount() <= 0.0f) {
            return;
        }
        LivingEntity target = event.getEntity();
        long now = target.level().getGameTime();
        Long healTick = RECENT_SPELL_HEAL_TICK.get(target.getUUID());
        if (healTick != null) {
            Double bonus = RECENT_SPELL_HEAL_BONUS.remove(target.getUUID());
            UUID casterId = RECENT_SPELL_HEAL_CASTER_ID.remove(target.getUUID());
            RECENT_SPELL_HEAL_TICK.remove(target.getUUID());
            if (now - healTick <= 2L) {
                if (bonus != null && Math.abs(bonus) > 0.001) {
                    event.setAmount(Math.max(0.0f, event.getAmount() * (float) (1.0 + bonus)));
                }
                ServerPlayer caster = (casterId != null && target.getServer() != null)
                    ? target.getServer().getPlayerList().getPlayer(casterId)
                    : null;
                if (caster != null) {
                    ClassActiveSkillsHandler.handleOverhealShield(caster, target, event.getAmount());
                    tryCleanseDebuff(caster, target);
                    com.swampwanderer.combat.ThreatSystem.addHealThreat(caster, target, event.getAmount());
                }
                return;
            }
        }
        // Self-healing bonus for Healer + out-of-combat regen bonus for Tank
        if (target instanceof ServerPlayer sp) {
            ClassStatCalculator.ComputedClassStats stats = getStats(sp);
            double mult = 1.0 + stats.healingBonus();
            if (stats.oocRegenBonus() > 0.001 && (now - sp.getPersistentData().getLong(KEY_LAST_COMBAT)) >= 120L) {
                mult *= (1.0 + stats.oocRegenBonus());
            }
            if (Math.abs(mult - 1.0) > 0.001) {
                event.setAmount(Math.max(0.0f, event.getAmount() * (float) mult));
            }
            ClassActiveSkillsHandler.handleOverhealShield(sp, sp, event.getAmount());
            if (stats.cleanseOnHealChance() > 0.001) {
                tryCleanseDebuff(sp, sp);
            }
            // Alchemist passive (#10): share 25%..70% (scales with RPG level 1..50) of healing-potion HP to nearby allies
            if (!IN_ALCHEMIST_POTION_SHARE.get()
                && event.getAmount() > 0.05f
                && !ClassActiveSkillsHandler.isPhilosopherStoneActive(sp)) {
                Long potHealTick = RECENT_HEALING_POTION_TICK.remove(sp.getUUID());
                if (potHealTick != null && (now - potHealTick) <= 2L) {
                    PlayerProgressionData pData = sp.getData(ProgressionAttachments.PLAYER_PROGRESSION);
                    if (pData.getClassData().isSubclassActive(SubclassType.ALCHEMIST)) {
                        var ccfg = com.swampwanderer.combat.CombatCoreConfig.get();
                        int rpgLvl = Math.max(1, pData.getRpgLevel());
                        double prog = Math.min(1.0, Math.max(0.0, (rpgLvl - 1) / 49.0));
                        double shareRatio = ccfg.alchemistPotionHealMinShare
                            + (ccfg.alchemistPotionHealMaxShare - ccfg.alchemistPotionHealMinShare) * prog;
                        float allyHeal = (float) (event.getAmount() * shareRatio);
                        if (allyHeal > 0.05f) {
                            double rad = ccfg.alchemistPotionHealRadius * (1.0 + stats.supportRadiusBonus());
                            List<LivingEntity> nearby = sp.level().getEntitiesOfClass(
                                LivingEntity.class,
                                sp.getBoundingBox().inflate(rad),
                                e -> e != sp && e.isAlive() && e.getHealth() < e.getMaxHealth()
                            );
                            boolean healedAny = false;
                            IN_ALCHEMIST_POTION_SHARE.set(Boolean.TRUE);
                            try {
                                for (LivingEntity ally : nearby) {
                                    if (ClassAllyHelper.isAlly(sp, ally)) {
                                        ally.heal(allyHeal);
                                        com.swampwanderer.combat.ThreatSystem.addHealThreat(sp, ally, allyHeal);
                                        healedAny = true;
                                        if (sp.level() instanceof ServerLevel sl) {
                                            sl.sendParticles(
                                                net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                                                ally.getX(), ally.getY() + ally.getBbHeight() * 0.7, ally.getZ(),
                                                6, 0.3, 0.3, 0.3, 0.04
                                            );
                                        }
                                    }
                                }
                            } finally {
                                IN_ALCHEMIST_POTION_SHARE.set(Boolean.FALSE);
                            }
                            if (healedAny && sp.level() instanceof ServerLevel sl) {
                                sl.playSound(
                                    null, sp.getX(), sp.getY(), sp.getZ(),
                                    net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                                    net.minecraft.sounds.SoundSource.PLAYERS,
                                    0.6f, 1.3f
                                );
                            }
                        }
                    }
                }
            }
        }
    }

    private static void tryCleanseDebuff(ServerPlayer healer, LivingEntity target) {
        ClassStatCalculator.ComputedClassStats stats = getStats(healer);
        if (stats.cleanseOnHealChance() <= 0.001 || healer.getRandom().nextDouble() >= stats.cleanseOnHealChance()) {
            return;
        }
        for (MobEffectInstance eff : new ArrayList<>(target.getActiveEffects())) {
            if (eff.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                target.removeEffect(eff.getEffect());
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) {
            return;
        }
        long now = player.level().getGameTime();
        if (now % 20L != 0L) {
            return;
        }
        ClassStatCalculator.ComputedClassStats stats = getStats(player);

        // Tank out-of-combat regeneration (+8%/rank)
        if (stats.oocRegenBonus() > 0.001 && now % 40L == 0L
            && (now - player.getPersistentData().getLong(KEY_LAST_COMBAT)) >= 120L
            && player.getHealth() < player.getMaxHealth()) {
            float heal = (float) (player.getMaxHealth() * 0.015 * stats.oocRegenBonus());
            if (heal > 0.05f) {
                player.heal(heal);
            }
        }

        // Healer passive ally regen aura (+0.2 HP/sec/rank within 8 * (1 + supportRadiusBonus))
        if (stats.allyRegenPerSec() > 0.001 && now % 20L == 0L) {
            double rad = 8.0 * (1.0 + stats.supportRadiusBonus());
            AABB box = player.getBoundingBox().inflate(rad);
            List<LivingEntity> nearby = player.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && e.getHealth() < e.getMaxHealth());
            for (LivingEntity cand : nearby) {
                if (ClassAllyHelper.isAlly(player, cand)) {
                    cand.heal((float) stats.allyRegenPerSec());
                }
            }
        }
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (ACTIVE_BLEED_ENTITIES.isEmpty()) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide()) {
            return;
        }
        if (!ACTIVE_BLEED_ENTITIES.contains(entity.getUUID())) {
            return;
        }
        if (!entity.isAlive()) {
            ACTIVE_BLEED_ENTITIES.remove(entity.getUUID());
            return;
        }
        long bleedUntil = entity.getPersistentData().getLong(KEY_BLEED_UNTIL);
        if (bleedUntil <= 0L) {
            ACTIVE_BLEED_ENTITIES.remove(entity.getUUID());
            return;
        }
        long now = entity.level().getGameTime();
        if (now > bleedUntil) {
            entity.getPersistentData().remove(KEY_BLEED_UNTIL);
            entity.getPersistentData().remove(KEY_BLEED_TICK);
            entity.getPersistentData().remove(KEY_BLEED_ATTACKER);
            ACTIVE_BLEED_ENTITIES.remove(entity.getUUID());
            return;
        }
        long nextTick = entity.getPersistentData().getLong(KEY_BLEED_TICK);
        if (now >= nextTick) {
            entity.getPersistentData().putLong(KEY_BLEED_TICK, now + 20L);
            ServerPlayer bleedAttacker = null;
            if (entity.getPersistentData().hasUUID(KEY_BLEED_ATTACKER) && entity.getServer() != null) {
                bleedAttacker = entity.getServer().getPlayerList().getPlayer(
                    entity.getPersistentData().getUUID(KEY_BLEED_ATTACKER)
                );
            }
            DamageSource bleedSrc = bleedAttacker != null
                ? entity.damageSources().indirectMagic(bleedAttacker, bleedAttacker)
                : entity.damageSources().generic();
            entity.hurt(bleedSrc, 1.5f);
            if (entity.level() instanceof ServerLevel srv) {
                srv.sendParticles(
                    ParticleTypes.DAMAGE_INDICATOR,
                    entity.getX(), entity.getY() + entity.getBbHeight() * 0.55, entity.getZ(),
                    3, 0.2, 0.2, 0.2, 0.05
                );
            }
        }
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        // Healer support radius scales AreaEffectClouds owned by the Healer (e.g. Healing Circle)
        if (event.getEntity() instanceof AreaEffectCloud cloud && cloud.getOwner() instanceof ServerPlayer sp) {
            ClassStatCalculator.ComputedClassStats stats = getStats(sp);
            if (stats.supportRadiusBonus() > 0.001 && !cloud.getPersistentData().getBoolean("swampwanderer_rad_scaled")) {
                cloud.getPersistentData().putBoolean("swampwanderer_rad_scaled", true);
                cloud.setRadius(cloud.getRadius() * (float) (1.0 + stats.supportRadiusBonus()));
            }
        }
    }

    private static boolean isHealingPotion(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof PotionItem)) {
            return false;
        }
        String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (path.contains("healing_potion")) {
            return true;
        }
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents != null) {
            for (MobEffectInstance eff : contents.getAllEffects()) {
                if (eff.getEffect().equals(MobEffects.HEAL)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static void markHealingPotionUsed(ServerPlayer sp) {
        if (sp != null) {
            RECENT_HEALING_POTION_TICK.put(sp.getUUID(), sp.level().getGameTime());
        }
    }

    @SubscribeEvent
    public static void onPotionStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof ServerPlayer sp
                && (event.getItem().getItem() instanceof PotionItem
                    || event.getItem().getItem() instanceof com.swampwanderer.item.EstusFlaskItem)) {
            int baseDur = event.getDuration();
            if (isHealingPotion(event.getItem())
                    || event.getItem().getItem() instanceof com.swampwanderer.item.EstusFlaskItem) {
                baseDur = Math.min(baseDur, com.swampwanderer.combat.CombatCoreConfig.get().healingPotionDrinkTicks);
            }
            double speedBonus = getStats(sp).drinkSpeedBonus();
            int newDur = speedBonus > 0.001
                ? Math.max(4, (int) Math.round(baseDur / (1.0 + speedBonus)))
                : Math.max(4, baseDur);
            if (newDur != event.getDuration()) {
                event.setDuration(newDur);
            }
        }
    }

    @SubscribeEvent
    public static void onPotionFinish(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || !(event.getItem().getItem() instanceof PotionItem)) {
            return;
        }
        long now = sp.level().getGameTime();
        RECENT_POTION_DRINK_TICK.put(sp.getUUID(), now);
        if (isHealingPotion(event.getItem())) {
            RECENT_HEALING_POTION_TICK.put(sp.getUUID(), now);
        }
        ClassStatCalculator.ComputedClassStats stats = getStats(sp);

        // Alchemist save potion chance (+5%/rank)
        if (!sp.getAbilities().instabuild
                && stats.savePotionChance() > 0.001
                && sp.getRandom().nextDouble() < stats.savePotionChance()) {
            ItemStack refund = event.getItem().copy();
            refund.setCount(1);
            if (!sp.getInventory().add(refund)) {
                sp.drop(refund, false);
            }
        }

        // Alchemist 50: "Філософський камінь" (100% potion effects to entire team in dimension)
        if (ClassActiveSkillsHandler.isPhilosopherStoneActive(sp)) {
            PotionContents contents = event.getItem().get(DataComponents.POTION_CONTENTS);
            if (contents != null) {
                for (ServerPlayer ally : sp.serverLevel().getPlayers(p -> p != sp && p.isAlive())) {
                    if (!ClassAllyHelper.isAlly(sp, ally)) continue;
                    for (MobEffectInstance eff : contents.getAllEffects()) {
                        if (eff.getEffect().value().getCategory() == MobEffectCategory.BENEFICIAL) {
                            if (eff.getEffect().value().isInstantenous()) {
                                eff.getEffect().value().applyInstantenousEffect(sp, sp, ally, eff.getAmplifier(), 1.0);
                            } else {
                                ally.addEffect(new MobEffectInstance(
                                    eff.getEffect(), eff.getDuration(), eff.getAmplifier(),
                                    eff.isAmbient(), eff.isVisible(), eff.showIcon()
                                ));
                            }
                        }
                    }
                }
            }
        } else if (stats.teamPotionBuffBonus() > 0.001) {
            PotionContents contents = event.getItem().get(DataComponents.POTION_CONTENTS);
            if (contents != null) {
                double shareRatio = Math.min(1.0, 0.25 + stats.teamPotionBuffBonus());
                double rad = 8.0 * (1.0 + stats.supportRadiusBonus());
                List<LivingEntity> nearby = sp.level().getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(rad),
                    e -> e != sp && e.isAlive());
                for (LivingEntity ally : nearby) {
                    if (!ClassAllyHelper.isAlly(sp, ally)) {
                        continue;
                    }
                    for (MobEffectInstance eff : contents.getAllEffects()) {
                        if (eff.getEffect().value().getCategory() == MobEffectCategory.BENEFICIAL) {
                            int dur = Math.max(20, (int) Math.round(eff.getDuration() * shareRatio));
                            ally.addEffect(new MobEffectInstance(
                                eff.getEffect(), dur, eff.getAmplifier(),
                                eff.isAmbient(), eff.isVisible(), eff.showIcon()
                            ));
                        }
                    }
                }
            }
        }
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onRightClickThrowablePotion(PlayerInteractEvent.RightClickItem event) {
        if (event.isCanceled()
                || !(event.getEntity() instanceof ServerPlayer sp)
                || !(event.getItemStack().getItem() instanceof ThrowablePotionItem)) {
            return;
        }
        if (!sp.isAlive()
                || sp.isSpectator()
                || sp.getAbilities().instabuild
                || sp.getCooldowns().isOnCooldown(event.getItemStack().getItem())
                || com.swampwanderer.combat.CoopDownedSystem.isDowned(sp.getUUID())
                || com.swampwanderer.combat.BloodsandBastionCombat.isPlayerControlsLocked(sp)
                || com.swampwanderer.combat.GrabCombatSystem.isGrabbed(sp)) {
            return;
        }
        double saveChance = getStats(sp).savePotionChance();
        if (saveChance > 0.001 && sp.getRandom().nextDouble() < saveChance) {
            ItemStack refund = event.getItemStack().copy();
            refund.setCount(1);
            sp.getServer().execute(() -> {
                if (sp.isAlive() && !sp.getInventory().add(refund)) {
                    sp.drop(refund, false);
                }
            });
        }
    }

    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (event.getEntity().level().isClientSide() || !(event.getEntity() instanceof ThrownPotion potion)) {
            return;
        }
        if (!(potion.getOwner() instanceof ServerPlayer owner)) {
            return;
        }
        ClassStatCalculator.ComputedClassStats stats = getStats(owner);
        PotionContents contents = potion.getItem().get(DataComponents.POTION_CONTENTS);
        if (contents == null) {
            return;
        }
        // Alchemist 35: "Токсична хмара" (leaves 5s cloud)
        ClassActiveSkillsHandler.handleAlchemistCloud(owner, potion, contents);
        if (stats.splashRadiusBonus() <= 0.001) {
            return;
        }
        double extraRadius = 4.0 * (1.0 + stats.splashRadiusBonus());
        AABB expanded = potion.getBoundingBox().inflate(extraRadius, 2.0 + extraRadius * 0.35, extraRadius);
        List<LivingEntity> targets = potion.level().getEntitiesOfClass(LivingEntity.class, expanded, LivingEntity::isAlive);
        for (LivingEntity target : targets) {
            double distSqr = target.distanceToSqr(potion);
            if (distSqr <= 16.0 || distSqr > extraRadius * extraRadius) {
                continue;
            }
            for (MobEffectInstance eff : contents.getAllEffects()) {
                if (eff.getEffect().value().isInstantenous()) {
                    eff.getEffect().value().applyInstantenousEffect(potion, owner, target, eff.getAmplifier(), 0.75);
                } else {
                    int dur = Math.max(20, (int) Math.round(eff.getDuration() * 0.75));
                    target.addEffect(new MobEffectInstance(
                        eff.getEffect(), dur, eff.getAmplifier(),
                        eff.isAmbient(), eff.isVisible(), eff.showIcon()
                    ), potion);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onMobEffectAdded(MobEffectEvent.Added event) {
        if (Boolean.TRUE.equals(ADJUSTING_EFFECT.get())) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        MobEffectInstance cur = event.getEffectInstance();
        if (cur == null || cur.isInfiniteDuration() || cur.getDuration() <= 10) {
            return;
        }
        ClassConfig cfg = ClassConfigManager.get();
        double durationMult = 1.0;
        int extraAmplifier = 0;

        // Beneficial effects: Healer buff duration & shield bonus, Alchemist potion duration
        if (cur.getEffect().value().getCategory() == MobEffectCategory.BENEFICIAL) {
            ServerPlayer buffCaster = resolveBuffCaster(event, entity);
            if (buffCaster != null) {
                String waId = WeaponAbilitySystem.getActiveAbilityId(buffCaster);
                if (waId == null || WeaponAbilitySystem.allowsClassEffects(waId)) {
                    ClassStatCalculator.ComputedClassStats stats = getStats(buffCaster);
                    if (Math.abs(stats.buffDurationBonus()) > 0.001) {
                        durationMult *= (1.0 + stats.buffDurationBonus());
                    }
                    if (stats.shieldBonus() > 0.001 && cur.is(MobEffects.ABSORPTION)) {
                        durationMult *= (1.0 + stats.shieldBonus());
                        float cappedTarget = (float) ((cur.getAmplifier() + 1) * 4.0 * (1.0 + stats.shieldBonus()));
                        entity.setAbsorptionAmount(Math.max(entity.getAbsorptionAmount(), cappedTarget));
                    }
                }
            }
            ServerPlayer potionOwner = null;
            boolean fromPotionEntity = false;
            if (event.getEffectSource() instanceof ThrownPotion tp) {
                fromPotionEntity = true;
                if (tp.getOwner() instanceof ServerPlayer owner) {
                    potionOwner = owner;
                }
            } else if (event.getEffectSource() instanceof AreaEffectCloud cloud) {
                fromPotionEntity = true;
                if (cloud.getOwner() instanceof ServerPlayer owner) {
                    potionOwner = owner;
                }
            }
            if (potionOwner != null) {
                double potBonus = getStats(potionOwner).potionDurationBonus();
                if (Math.abs(potBonus) > 0.001) {
                    durationMult *= (1.0 + potBonus);
                }
            } else if (entity instanceof ServerPlayer sp) {
                double potBonus = getStats(sp).potionDurationBonus();
                if (Math.abs(potBonus) > 0.001) {
                    Long drinkTick = RECENT_POTION_DRINK_TICK.get(sp.getUUID());
                    boolean isPotion = fromPotionEntity
                        || (drinkTick != null && sp.level().getGameTime() - drinkTick <= 4L);
                    if (isPotion) {
                        durationMult *= (1.0 + potBonus);
                    }
                }
            }
        }

        // Harmful effects: Alchemist duration bonus (general & vs boss) + Defender resists (Tank/Berserk/Alchemist)
        if (cur.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
            ServerPlayer applier = null;
            if (event.getEffectSource() instanceof ServerPlayer sp) {
                applier = sp;
            } else if (event.getEffectSource() instanceof ThrownPotion tp && tp.getOwner() instanceof ServerPlayer sp) {
                applier = sp;
            } else if (event.getEffectSource() instanceof AreaEffectCloud cloud && cloud.getOwner() instanceof ServerPlayer sp) {
                applier = sp;
            } else if (entity.getLastHurtByMob() instanceof ServerPlayer sp && entity.getLastHurtByMobTimestamp() > entity.tickCount - 40) {
                applier = sp;
            }
            if (applier != null && applier != entity) {
                String waId = WeaponAbilitySystem.getActiveAbilityId(applier);
                if (waId == null || WeaponAbilitySystem.allowsClassEffects(waId)) {
                    ClassStatCalculator.ComputedClassStats stats = getStats(applier);
                    if (Math.abs(stats.poisonDebuffPowerBonus()) > 0.001) {
                        durationMult *= (1.0 + stats.poisonDebuffPowerBonus());
                    }
                    if (stats.bossDebuffBonus() > 0.001 && ProgressionEvents.isBossEntity(entity)) {
                        durationMult *= (1.0 + stats.bossDebuffBonus());
                    }
                }
            }
            if (entity instanceof ServerPlayer defender) {
                ClassStatCalculator.ComputedClassStats defStats = getStats(defender);
                if (defStats.debuffResist() > 0.001) {
                    durationMult *= Math.max(0.20, 1.0 - defStats.debuffResist());
                }
                if (defStats.ccResist() > 0.001 && isCrowdControlEffect(cur)) {
                    durationMult *= Math.max(0.20, 1.0 - defStats.ccResist());
                }
                if (defStats.poisonResist() > 0.001 && cur.is(MobEffects.POISON)) {
                    durationMult *= Math.max(0.10, 1.0 - defStats.poisonResist());
                }
            }
        }

        if (Math.abs(durationMult - 1.0) > 0.005 || extraAmplifier != 0) {
            int newDuration = Math.max(1, (int) Math.round(cur.getDuration() * durationMult));
            int newAmp = Math.max(0, cur.getAmplifier() + extraAmplifier);
            boolean mustReplace = newDuration < cur.getDuration() || newAmp < cur.getAmplifier();
            ADJUSTING_EFFECT.set(Boolean.TRUE);
            try {
                if (mustReplace) {
                    entity.removeEffect(cur.getEffect());
                }
                entity.addEffect(new MobEffectInstance(
                    cur.getEffect(),
                    newDuration,
                    newAmp,
                    cur.isAmbient(),
                    cur.isVisible(),
                    cur.showIcon()
                ));
            } finally {
                ADJUSTING_EFFECT.set(Boolean.FALSE);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        RECENT_POTION_DRINK_TICK.remove(id);
        RECENT_HEALING_POTION_TICK.remove(id);
        RECENT_SPELL_HEAL_TICK.remove(id);
        RECENT_SPELL_HEAL_BONUS.remove(id);
        RECENT_SPELL_HEAL_CASTER_ID.remove(id);
        RECENT_SPELL_HEAL_CASTER_ID.entrySet().removeIf(e -> {
            if (id.equals(e.getValue())) {
                RECENT_SPELL_HEAL_TICK.remove(e.getKey());
                RECENT_SPELL_HEAL_BONUS.remove(e.getKey());
                return true;
            }
            return false;
        });
        LAST_ELEMENT_SCHOOL.remove(id);
        LAST_ELEMENT_TICK.remove(id);
        RECENT_BUFF_SPELL_TICK.remove(id);
        RECENT_BUFF_SPELL_CASTER_ID.remove(id);
    }

    private static boolean isSpellDamageSource(DamageSource source) {
        return WeaponAbilitySystem.isSpellDamageSource(source);
    }

    private static ServerPlayer resolveBuffCaster(MobEffectEvent.Added event, LivingEntity entity) {
        if (event.getEffectSource() instanceof ServerPlayer src) {
            return src;
        }
        if (event.getEffectSource() instanceof AreaEffectCloud cloud && cloud.getOwner() instanceof ServerPlayer src) {
            return src;
        }
        if (event.getEffectSource() instanceof ThrownPotion potion && potion.getOwner() instanceof ServerPlayer src) {
            return src;
        }
        if (event.getEffectSource() instanceof net.minecraft.world.entity.projectile.Projectile proj
            && proj.getOwner() instanceof ServerPlayer src) {
            return src;
        }
        long now = entity.level().getGameTime();
        ServerPlayer closest = null;
        double bestDistSq = 256.0;
        for (Map.Entry<UUID, Long> entry : RECENT_BUFF_SPELL_TICK.entrySet()) {
            Long castTick = entry.getValue();
            if (castTick == null || now - castTick > 2L) {
                RECENT_BUFF_SPELL_TICK.remove(entry.getKey(), castTick);
                RECENT_BUFF_SPELL_CASTER_ID.remove(entry.getKey());
                continue;
            }
            UUID casterId = RECENT_BUFF_SPELL_CASTER_ID.get(entry.getKey());
            ServerPlayer caster = (casterId != null && entity.getServer() != null)
                ? entity.getServer().getPlayerList().getPlayer(casterId)
                : null;
            if (caster == null || !caster.isAlive() || caster.level() != entity.level()) {
                continue;
            }
            if (caster == entity) {
                return caster;
            }
            double distSq = caster.distanceToSqr(entity);
            if (distSq <= bestDistSq) {
                bestDistSq = distSq;
                closest = caster;
            }
        }
        if (closest != null) {
            return closest;
        }
        return entity instanceof ServerPlayer sp ? sp : null;
    }

    private static boolean hasHarmfulEffect(LivingEntity entity) {
        for (MobEffectInstance eff : entity.getActiveEffects()) {
            if (eff.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCrowdControlEffect(MobEffectInstance cur) {
        return cur.is(MobEffects.MOVEMENT_SLOWDOWN)
            || cur.is(MobEffects.WEAKNESS)
            || cur.is(MobEffects.BLINDNESS)
            || cur.is(MobEffects.LEVITATION)
            || cur.is(SwampWandererMod.ROOT_STUN);
    }

    private static boolean isPoisonOrDebuffDamage(DamageSource source) {
        return source.is(DamageTypes.WITHER)
            || source.is(DamageTypes.MAGIC)
            || source.getDirectEntity() instanceof AreaEffectCloud;
    }
}
