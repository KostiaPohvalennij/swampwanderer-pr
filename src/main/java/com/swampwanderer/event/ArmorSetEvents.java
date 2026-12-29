package com.swampwanderer.event;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.combat.WeaponAbilitySystem;
import com.swampwanderer.item.ArmorBalanceConfig;
import com.swampwanderer.item.BattlemageArmorItem;
import com.swampwanderer.item.BattlemageArmorItem.LynxSet;
import com.swampwanderer.item.ClassGeoArmorItem;
import com.swampwanderer.item.ClassGeoArmorItem.ArmorRole;
import com.swampwanderer.item.ElementalEndgameArmorItem;
import com.swampwanderer.item.WarriorSubclassArmorItem;
import com.swampwanderer.item.WarriorSubclassArmorItem.WarriorSet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;

/**
 * Passive poison/wither resistance and T3 own-cloud immunity for Alchemist armor.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID)
public final class ArmorSetEvents {
    private ArmorSetEvents() {}

    @SubscribeEvent
    public static void onMobEffectApplicable(MobEffectEvent.Applicable event) {
        LivingEntity entity = event.getEntity();
        // Alchemist T3 / Venomweaver / Plague Paragon: immune to own AreaEffectCloud
        if (event.getEffectInstance().getEffect().value().getCategory() == MobEffectCategory.HARMFUL
            && (ClassGeoArmorItem.getEquippedSetTier(entity, ArmorRole.ALCHEMIST) >= 3
                || ElementalEndgameArmorItem.hasAlchemistCloudImmunity(entity))) {
            boolean inOwnCloud = !entity.level().getEntitiesOfClass(
                AreaEffectCloud.class,
                entity.getBoundingBox().inflate(0.5),
                c -> c.isAlive() && c.getOwner() == entity
            ).isEmpty();
            if (inOwnCloud) {
                event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            }
        }
    }

    @SubscribeEvent
    public static void onMobEffectAdded(MobEffectEvent.Added event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || entity.getPersistentData().getBoolean("swampwanderer_alch_dur_guard")) {
            return;
        }
        int alchTier = ClassGeoArmorItem.getEquippedSetTier(entity, ArmorRole.ALCHEMIST);
        double endgameRed = ElementalEndgameArmorItem.getAlchemistPoisonReduction(entity);
        if (alchTier <= 0 && endgameRed <= 0.0) {
            return;
        }
        MobEffectInstance inst = event.getEffectInstance();
        var eff = inst.getEffect();
        if (eff == MobEffects.POISON || eff == MobEffects.WITHER || eff == SwampWandererMod.BLIGHT_CORROSION) {
            double midRed = alchTier > 0 ? ArmorBalanceConfig.get().getAlchemist(alchTier).poisonWitherReductionPct : 0.0;
            double reduction = Math.max(midRed, endgameRed);
            if (reduction > 0.0 && inst.getDuration() > 5) {
                int newDur = Math.max(1, (int) Math.round(inst.getDuration() * (1.0 - reduction)));
                if (newDur < inst.getDuration()) {
                    entity.getPersistentData().putBoolean("swampwanderer_alch_dur_guard", true);
                    try {
                        entity.removeEffect(eff);
                        entity.addEffect(new MobEffectInstance(
                            eff, newDur, inst.getAmplifier(),
                            inst.isAmbient(), inst.isVisible(), inst.showIcon()
                        ));
                    } finally {
                        entity.getPersistentData().putBoolean("swampwanderer_alch_dur_guard", false);
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        if (event.getNewDamage() <= 0.0F) {
            return;
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker
            && event.getEntity() != attacker
            && !WeaponAbilitySystem.isWeaponAbility(event.getSource())
            && BattlemageArmorItem.hasFullSet(attacker, LynxSet.GRANDMASTER_LYNX)) {
            float mul = BattlemageArmorItem.consumeSpellEmpowerMultiplier(attacker);
            if (mul != 1.0f) {
                event.setNewDamage(event.getNewDamage() * mul);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0.0F) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer victim) {
            if (ElementalEndgameArmorItem.getFullTier2Set(victim) == ElementalEndgameArmorItem.EndgameTier.PLAGUE_PARAGON) {
                ElementalEndgameArmorItem.triggerVenomNova(victim);
            }
            if (WarriorSubclassArmorItem.hasFullSet(victim, WarriorSet.DREADNOUGHT_PARAGON)) {
                WarriorSubclassArmorItem.triggerTankBulwark(victim);
            }
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker
            && event.getEntity() != attacker) {
            if (!WeaponAbilitySystem.isWeaponAbility(event.getSource())
                && WarriorSubclassArmorItem.hasFullSet(attacker, WarriorSet.CRIMSON_PARAGON)) {
                WarriorSubclassArmorItem.triggerBerserkBloodlust(attacker);
            }
            if (!WeaponAbilitySystem.isWeaponAbility(event.getSource())
                && BattlemageArmorItem.hasFullSet(attacker, LynxSet.GRANDMASTER_LYNX)) {
                BattlemageArmorItem.onNormalMeleeHit(attacker);
            }
        }
    }
}
