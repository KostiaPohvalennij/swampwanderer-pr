package com.swampwanderer.compat;

import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionAttachments;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import com.swampwanderer.progression.ProgressionConfigManager;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import yesman.epicfight.api.animation.LivingMotions;
import yesman.epicfight.api.event.EpicFightEventHooks;
import yesman.epicfight.api.utils.AttackResult;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.registry.entries.EpicFightSkills;
import yesman.epicfight.registry.entries.EpicFightSounds;
import yesman.epicfight.skill.Skill;
import yesman.epicfight.skill.SkillCategories;
import yesman.epicfight.skill.guard.GuardSkill;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;
import yesman.epicfight.world.capabilities.item.CapabilityItem;
import yesman.epicfight.world.capabilities.item.WeaponCategory;
import yesman.epicfight.world.damagesource.StunType;

/**
 * Epic Fight combat event hooks, stamina/guard/stun helpers, and dodge sound IDs.
 * Only loaded when Epic Fight is installed.
 */
final class EfCombatHooks {
    private static final Logger LOGGER = LoggerFactory.getLogger("SwampWandererEfCombat");
    private static volatile boolean unarmedGuardRegistered = false;

    private EfCombatHooks() {}

    @SuppressWarnings("unchecked")
    private static synchronized void ensureUnarmedGuardRegistered() {
        if (unarmedGuardRegistered) {
            return;
        }
        try {
            Field guardField = GuardSkill.class.getDeclaredField("guardMotions");
            Field advField = GuardSkill.class.getDeclaredField("advancedGuardMotions");
            Field breakField = GuardSkill.class.getDeclaredField("guardBreakMotions");
            guardField.setAccessible(true);
            advField.setAccessible(true);
            breakField.setAccessible(true);

            GuardSkill[] skills = {
                EpicFightSkills.GUARD.get(),
                EpicFightSkills.IMPACT_GUARD.get(),
                EpicFightSkills.PARRYING.get()
            };
            BiFunction<CapabilityItem, PlayerPatch<?>, ?> fistGuard = (item, player) -> Animations.SWORD_DUAL_GUARD_HIT;
            BiFunction<CapabilityItem, PlayerPatch<?>, ?> fistAdv = (item, player) -> List.of(
                Animations.SWORD_GUARD_ACTIVE_HIT1, Animations.SWORD_GUARD_ACTIVE_HIT2);
            BiFunction<CapabilityItem, PlayerPatch<?>, ?> fistBreak = (item, player) -> Animations.BIPED_COMMON_NEUTRALIZED;

            for (GuardSkill gs : skills) {
                if (gs == null) continue;
                ((Map<WeaponCategory, BiFunction<CapabilityItem, PlayerPatch<?>, ?>>) guardField.get(gs))
                    .putIfAbsent(CapabilityItem.WeaponCategories.FIST, fistGuard);
                ((Map<WeaponCategory, BiFunction<CapabilityItem, PlayerPatch<?>, ?>>) advField.get(gs))
                    .putIfAbsent(CapabilityItem.WeaponCategories.FIST, fistAdv);
                ((Map<WeaponCategory, BiFunction<CapabilityItem, PlayerPatch<?>, ?>>) breakField.get(gs))
                    .putIfAbsent(CapabilityItem.WeaponCategories.FIST, fistBreak);
            }
            unarmedGuardRegistered = true;
        } catch (Throwable t) {
            LOGGER.warn("[EfCombatHooks] Failed to enable unarmed FIST guard on Epic Fight skills", t);
        }
    }

    private static final class ClientUnarmedGuard {
        static void register() {
            yesman.epicfight.api.client.event.EpicFightClientEventHooks.Entity.MODIFY_PLAYER_LIVING_MOTION_COMPOSITE
                .registerEvent(event -> {
                    if (event.getMotion() == LivingMotions.BLOCK) {
                        var patch = event.getPlayerPatch();
                        if (patch != null && patch.getOriginal().getMainHandItem().isEmpty()
                                && Animations.SWORD_DUAL_GUARD != null) {
                            patch.getClientAnimator().addLivingAnimation(LivingMotions.BLOCK, Animations.SWORD_DUAL_GUARD);
                        }
                    }
                });
        }

        static boolean isClientControlsLocked() {
            return com.swampwanderer.client.BloodsandBastionClientHandler.isLocalPlayerControlsLocked()
                || com.swampwanderer.client.GrabClientHandler.isLocalPlayerGrabbed();
        }

        static boolean shouldUseClientEnderstep() {
            return com.swampwanderer.client.ProgressionClientState.shouldUseEnderstepDodge();
        }
    }

    static List<ResourceLocation> getDodgeSoundIds() {
        return List.of(
            EpicFightSounds.WHOOSH.get().getLocation(),
            EpicFightSounds.WHOOSH_SMALL.get().getLocation(),
            EpicFightSounds.WHOOSH_BIG.get().getLocation(),
            EpicFightSounds.WHOOSH_SHARP.get().getLocation(),
            EpicFightSounds.ROLL.get().getLocation()
        );
    }

    static void playGuardBreak(ServerPlayer player) {
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch != null && Animations.BIPED_COMMON_NEUTRALIZED != null) {
            patch.playAnimationSynchronized(Animations.BIPED_COMMON_NEUTRALIZED, 0.0f);
        }
    }

    static boolean isHoldingGuard(ServerPlayer player) {
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        return patch != null && patch.getHoldingSkill() instanceof GuardSkill;
    }

    static void addStamina(ServerPlayer player, float amount) {
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch != null) {
            patch.setStamina(Math.min(patch.getMaxStamina(), patch.getStamina() + amount));
        }
    }

    static void restoreFullStamina(ServerPlayer player) {
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch != null) {
            patch.setStamina(patch.getMaxStamina());
        }
    }

    static boolean consumeStamina(ServerPlayer player, float amount) {
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch == null) {
            return true;
        }
        if (!patch.hasStamina(amount)) {
            return false;
        }
        patch.setStamina(Math.max(0.0f, patch.getStamina() - amount));
        return true;
    }

    static void applyNeutralizeStun(LivingEntity target, float seconds) {
        applyStun(target, StunType.NEUTRALIZE, seconds);
    }

    static void applyShortStun(LivingEntity target, float seconds) {
        applyStun(target, StunType.SHORT, seconds);
    }

    static void applyLongStun(LivingEntity target, float seconds) {
        applyStun(target, StunType.LONG, seconds);
    }

    static boolean isStunned(LivingEntity target) {
        var patch = EpicFightCapabilities.getEntityPatch(target, LivingEntityPatch.class);
        return patch != null && patch.isStunned();
    }

    private static void applyStun(LivingEntity target, StunType type, float seconds) {
        var patch = EpicFightCapabilities.getEntityPatch(target, LivingEntityPatch.class);
        if (patch != null) {
            patch.applyStun(type, seconds);
        }
    }

    static void playHeavySwing(ServerPlayer player) {
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch != null) {
            var anim = Animations.GREATSWORD_DASH;
            if (anim != null) {
                patch.playAnimationSynchronized(anim, 0.05f);
            }
        }
    }

    private static boolean isBloodsandControlsLocked(Object entityObj) {
        if (entityObj instanceof ServerPlayer sp) {
            return com.swampwanderer.combat.CoopDownedSystem.isDowned(sp.getUUID())
                || com.swampwanderer.combat.BloodsandBastionCombat.isPlayerControlsLocked(sp)
                || com.swampwanderer.combat.GrabCombatSystem.isGrabbed(sp)
                || sp.hasEffect(com.swampwanderer.SwampWandererMod.ROOT_STUN)
                || com.swampwanderer.combat.PostureCombatSystem.isStaggered(sp);
        }
        if (entityObj instanceof Player p
                && p.level().isClientSide
                && FMLEnvironment.dist.isClient()) {
            return ClientUnarmedGuard.isClientControlsLocked()
                || p.hasEffect(com.swampwanderer.SwampWandererMod.ROOT_STUN);
        }
        return false;
    }

    static void registerHooks() {
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (!unarmedGuardRegistered && event.getEntity() instanceof Player) {
                ensureUnarmedGuardRegistered();
            }
        });
        if (FMLEnvironment.dist.isClient()) {
            ClientUnarmedGuard.register();
        }
        NeoForge.EVENT_BUS.addListener((LivingEquipmentChangeEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer sp
                    && event.getSlot() == EquipmentSlot.MAINHAND
                    && event.getFrom().getItem() instanceof com.swampwanderer.item.LichBlackKatanaItem
                    && !(event.getTo().getItem() instanceof com.swampwanderer.item.LichBlackKatanaItem)) {
                LichKatanaCombat.cancelAllKatanaActions(sp, true);
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (LivingIncomingDamageEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer sp) {
                ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(sp, ServerPlayerPatch.class);
                long teleportInvulnUntil = sp.getPersistentData().getLong("swampwanderer_lich_step_invuln_until");
                if (LichKatanaCombat.isTimeTravelActive(sp)
                        || sp.level().getGameTime() <= teleportInvulnUntil
                        || (patch != null && (EfDodgeAndStep.isPlayingShadowStep(patch)
                            || EfDodgeAndStep.isPlayingEnderStep(patch)))) {
                    event.setCanceled(true);
                }
            }
        });
        EpicFightEventHooks.Player.CAST_SKILL.registerEvent(event -> {
            var container = event.getSkillContainer();
            var skill = container != null ? container.getSkill() : null;
            var cat = skill != null ? skill.getCategory() : null;
            if (isBloodsandControlsLocked(event.getPlayerPatch().getOriginal())) {
                if (cat != SkillCategories.PASSIVE && cat != SkillCategories.WEAPON_PASSIVE) {
                    event.setSkillExecutable(false);
                    event.setStateExecutable(false);
                    event.cancel();
                }
                return;
            }
            if (cat == SkillCategories.DODGE
                    && event.getPlayerPatch().getOriginal() instanceof ServerPlayer sp
                    && !(sp.getMainHandItem().getItem() instanceof com.swampwanderer.item.LichBlackKatanaItem)
                    && !EfDodgeAndStep.isExemptTeleportDodge(skill.getRegistryName())) {
                com.swampwanderer.combat.DodgeIFrameTracker.onDodgeStarted(sp);
            }
        });
        EpicFightEventHooks.Player.COMBO_ATTACK.registerEvent(event -> {
            if (isBloodsandControlsLocked(event.getPlayerPatch().getOriginal())) {
                event.cancel();
                return;
            }
            if (event.getPlayerPatch().getOriginal() instanceof ServerPlayer sp) {
                com.swampwanderer.combat.LichVampirismSystem.onKatanaAttackStarted(sp);
            }
        });
        EpicFightEventHooks.Player.CONSUME_SKILL.registerEvent(event -> {
            Skill skill = event.getSkill();
            if (skill == null || skill.getRegistryName() == null) {
                return;
            }
            if (isBloodsandControlsLocked(event.getEntityPatch().getOriginal())
                    && skill.getCategory() != SkillCategories.PASSIVE
                    && skill.getCategory() != SkillCategories.WEAPON_PASSIVE) {
                event.cancel();
                return;
            }
            if (skill.getRegistryName().equals(EfDodgeAndStep.ENDERSTEP_ID)) {
                boolean useEnderstep = false;
                if (event.getEntityPatch().getOriginal() instanceof ServerPlayer sp) {
                    useEnderstep = sp.getData(ProgressionAttachments.PLAYER_PROGRESSION).shouldUseEnderstepDodge();
                    if (useEnderstep) {
                        Integer prevTick = EfDodgeAndStep.LAST_ENDERSTEP_MANA_TICK.get(sp.getUUID());
                        if (prevTick == null || prevTick != sp.tickCount) {
                            if (!IronsSpellbooksCompat.consumeMana(sp, EfDodgeAndStep.ENDERSTEP_MANA_COST)) {
                                event.cancel();
                                return;
                            }
                            EfDodgeAndStep.LAST_ENDERSTEP_MANA_TICK.put(sp.getUUID(), sp.tickCount);
                        }
                    }
                } else if (event.getEntityPatch().getOriginal().level().isClientSide
                        && FMLEnvironment.dist.isClient()) {
                    useEnderstep = ClientUnarmedGuard.shouldUseClientEnderstep();
                    if (useEnderstep && IronsSpellbooksCompat.getClientMana() < EfDodgeAndStep.ENDERSTEP_MANA_COST) {
                        event.cancel();
                        return;
                    }
                }
                if (useEnderstep) {
                    event.setAmount(0.0f);
                    event.setResourceType(Skill.Resource.NONE);
                    return;
                }
            }
            if (!(event.getEntityPatch().getOriginal() instanceof ServerPlayer player)) {
                return;
            }
            if (player.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD)) {
                if (skill.getCategory() == SkillCategories.GUARD) {
                    // Quen is a standalone magical shield: never drain Epic Fight guard stamina
                    event.setAmount(0.0f);
                    event.setResourceType(Skill.Resource.NONE);
                    return;
                }
                event.cancel();
                return;
            }
            if (player.getMainHandItem().getItem() instanceof com.swampwanderer.item.LichBlackKatanaItem
                    && skill.getCategory() == SkillCategories.WEAPON_INNATE) {
                event.cancel();
                return;
            }
            if (player.getPersistentData().getBoolean("swampwanderer_revolver_stance")
                    && skill.getCategory() != SkillCategories.DODGE) {
                event.cancel();
                return;
            }
            ProgressionConfig config = ProgressionConfigManager.get();
            ActiveRule rule = config.getActiveRule(skill.getRegistryName());
            if (rule.mode() == SkillAvailability.DISABLED) {
                return;
            }
            PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
            int rank = Math.min(data.getActiveRank(skill.getRegistryName()), rule.maxLevel());
            float factor = 1.0f;
            if (rank > 0 && rule.reductionPerLevelPercent() > 0) {
                factor *= Math.max(0.20f, 1.0f - (rank * rule.reductionPerLevelPercent() / 100.0f));
            }
            com.swampwanderer.classes.ClassStatCalculator.ComputedClassStats classStats =
                com.swampwanderer.classes.ClassCombatCoreHandler.getStats(player);
            String waId = com.swampwanderer.combat.WeaponAbilitySystem.getActiveAbilityId(player);
            boolean applyClassStamina = (waId == null)
                || com.swampwanderer.combat.WeaponAbilitySystem.allowsClassResource(waId);
            if (skill.getCategory() == SkillCategories.GUARD) {
                if (applyClassStamina && classStats.blockStaminaReduction() > 0.001) {
                    factor *= (float) Math.max(0.20, 1.0 - classStats.blockStaminaReduction());
                }
                factor *= (float) com.swampwanderer.combat.ArmorWeightSystem.getBlockStaminaMult(player);
            } else if (skill.getCategory() == SkillCategories.DODGE) {
                if (applyClassStamina && classStats.dodgeStaminaReduction() > 0.001) {
                    factor *= (float) Math.max(0.20, 1.0 - classStats.dodgeStaminaReduction());
                }
                factor *= (float) com.swampwanderer.combat.ArmorWeightSystem.getDodgeStaminaMult(player);
                double reforgeDodgeDiscount = com.swampwanderer.reforge.ReforgeHelper.collectEquippedBonuses(player).dodgeStaminaDiscount();
                if (reforgeDodgeDiscount > 0.001) {
                    factor *= (float) Math.max(0.20, 1.0 - reforgeDodgeDiscount);
                }
                float setDodgeDiscount = Math.max(
                    com.swampwanderer.item.ShadowAssassinArmorItem.getSetDodgeStaminaDiscount(
                        com.swampwanderer.item.ShadowAssassinArmorItem.getEquippedSetTier(player)),
                    com.swampwanderer.item.BlightShroudArmorItem.getSetDodgeStaminaDiscount(
                        com.swampwanderer.item.BlightShroudArmorItem.getEquippedSetTier(player))
                );
                if (setDodgeDiscount > 0.0f) {
                    factor *= (1.0f - setDodgeDiscount);
                }
            } else if (skill.getCategory() == SkillCategories.BASIC_ATTACK
                || skill.getCategory() == SkillCategories.WEAPON_INNATE) {
                if (applyClassStamina && classStats.attackStaminaReduction() > 0.001) {
                    factor *= (float) Math.max(0.20, 1.0 - classStats.attackStaminaReduction());
                }
            }
            if (factor != 1.0f) {
                event.setAmount(event.getAmount() * factor);
            }
        });
        EpicFightEventHooks.Entity.APPLY_STUN.registerEvent(event -> {
            if (event.getEntityPatch().getOriginal() instanceof ServerPlayer player) {
                if (player.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD)) {
                    // Quen completely absorbs hit impact; never kneel/stun player while active
                    event.setStunTime(0.0f);
                    return;
                }
                var st = com.swampwanderer.classes.ClassCombatCoreHandler.getStats(player);
                float factor = (float) (Math.max(0.20, 1.0 - st.ccResist()) * st.incomingStunTimeMult());
                if (Math.abs(factor - 1.0f) > 0.001f) {
                    event.setStunTime(event.getStunTime() * factor);
                }
            } else if (event.getEntityPatch().getOriginal() instanceof LivingEntity mob
                    && !com.swampwanderer.combat.PostureCombatSystem.isApplyingInternalStun()
                    && !com.swampwanderer.combat.PostureCombatSystem.isStaggered(mob)) {
                StunType stunType = event.getStunType();
                int severity = switch (stunType) {
                    case LONG, HOLD -> com.swampwanderer.combat.PostureCombatSystem.STUN_SEVERITY_MEDIUM;
                    case KNOCKDOWN, NEUTRALIZE, FALL -> com.swampwanderer.combat.PostureCombatSystem.STUN_SEVERITY_HEAVY;
                    default -> 0;
                };
                if (severity > 0) {
                    com.swampwanderer.combat.PostureCombatSystem.onExternalStunApplied(mob, severity, event.getStunTime());
                }
                if (stunType == StunType.SHORT) {
                    // Dampen weak random Epic Fight micro-stuns so Sekiro Posture Breaks remain meaningful
                    event.setStunTime(event.getStunTime() * 0.25f);
                }
            }
        });
        // Priority 10 runs BEFORE Epic Fight's GuardSkill (priority 1) so Quen & Perfect Parry intercept first
        EpicFightEventHooks.Entity.TAKE_DAMAGE_INCOME.registerEvent(event -> {
            if (event.getEntityPatch().getOriginal() instanceof ServerPlayer defender) {
                if (com.swampwanderer.combat.MageQuenSystem.handleIncomingDamage(
                        defender, event.getDamageSource(), event.getDamage())) {
                    event.setResult(AttackResult.ResultType.MISSED);
                    event.cancel();
                    return;
                }
                if (defender.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD)) {
                    if (com.swampwanderer.progression.ProgressionEvents.handleQuenIncomingDamage(
                            defender, event.getDamageSource(), event.getDamage())) {
                        event.setResult(AttackResult.ResultType.MISSED);
                        event.cancel();
                        return;
                    }
                }
                if (isHoldingGuard(defender)) {
                    if (com.swampwanderer.combat.PostureCombatSystem.tryHandlePerfectGuard(
                            defender, event.getDamageSource(), event.getDamage())) {
                        event.setResult(AttackResult.ResultType.BLOCKED);
                        event.setParried(true);
                        event.cancel();
                    }
                }
            }
        }, 10);
        // Priority -10 (context-aware) runs AFTER GuardSkill even when GuardSkill cancels the event as BLOCKED
        EpicFightEventHooks.Entity.TAKE_DAMAGE_INCOME.registerContextAwareEvent((event, ctx) -> {
            if (event.getEntityPatch().getOriginal() instanceof ServerPlayer defender
                    && !defender.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD)
                    && event.getResult() == AttackResult.ResultType.BLOCKED
                    && !com.swampwanderer.combat.PostureCombatSystem.justPerfectGuarded(defender)) {
                if (event.isParried()) {
                    // Epic Fight ParryingSkill active parry -> same 1/3 posture reward as our Perfect Parry
                    com.swampwanderer.combat.PostureCombatSystem.triggerPerfectParryEffects(defender, event.getDamageSource());
                } else {
                    // Regular guard block -> small posture build + immediately reveal posture bar
                    com.swampwanderer.combat.PostureCombatSystem.onNormalBlock(defender, event.getDamageSource());
                }
            }
        }, -10);
        EpicFightEventHooks.Entity.TAKE_DAMAGE_POST.registerEvent(event -> {
            if (event.getEntityPatch() instanceof ServerPlayerPatch spp
                    && spp.getOriginal() instanceof ServerPlayer defender
                    && !defender.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD)
                    && isHoldingGuard(defender)
                    && !com.swampwanderer.combat.PostureCombatSystem.justPerfectGuarded(defender)
                    && spp.getStamina() <= 0.5f) {
                ServerPlayer atk = event.getDamageSource().getEntity() instanceof ServerPlayer sp ? sp : null;
                com.swampwanderer.combat.PostureCombatSystem.triggerGuardBreak(defender, atk);
            }
        });
        EpicFightEventHooks.Entity.ON_DODGE.registerEvent(event -> {
            if (event.getEntityPatch().getOriginal() instanceof ServerPlayer sp) {
                PlayerProgressionData pData = sp.getData(ProgressionAttachments.PLAYER_PROGRESSION);
                boolean useMana = pData.isMulticlassEnderstep()
                    && pData.getClassData().getCenterClass() != null
                    && pData.getClassData().getCenterClass().isMulticlass();
                com.swampwanderer.combat.PostureCombatSystem.onPerfectDodge(
                    sp,
                    (float) com.swampwanderer.combat.CombatCoreConfig.get().perfectDodgeStaminaRefund,
                    useMana
                );
            }
        });
    }
}
