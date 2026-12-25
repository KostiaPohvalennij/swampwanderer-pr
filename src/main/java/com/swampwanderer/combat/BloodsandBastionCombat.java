package com.swampwanderer.combat;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.entity.ForgottenSwampWandererEntity;
import com.swampwanderer.entity.SlimeTridentProjectileEntity;
import com.swampwanderer.item.BloodsandBastionItem;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Combat & ability manager for Bloodsand Bastion (Тризубець Славути):
 * - Hold RMB: aims with Epic Fight's javelin/trident aiming animation; releasing throws after windup.
 * - Quick tap RMB: plays the throw animation fast and launches the trident ONLY after windup completes.
 * - Hold Shift + RMB: plants the trident in the ground and holds the blue Viscous Armor shield active.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class BloodsandBastionCombat {
    public static final byte ACTION_THROW_FAST = 0;
    public static final byte ACTION_VISCOUS_START = 1;
    public static final byte ACTION_VISCOUS_STOP = 2;
    public static final byte ACTION_AIM_START = 3;
    public static final byte ACTION_THROW_RELEASE = 4;

    public static final String ABILITY_THROW = "bloodsand_bastion:throw";
    public static final String ABILITY_VISCOUS_ARMOR = "bloodsand_bastion:viscous_armor";

    public static final int THROW_COOLDOWN_TICKS = 40;      // 2.0s
    public static final float VISCOUS_DAMAGE_MULT = 0.40f;  // 60% damage absorption

    // Manual exclusion list of bosses and mini-bosses that CANNOT be pulled (take x3 throw damage = 30)
    public static final Set<EntityType<?>> UNPULLABLE_TYPES = Set.of(
        EntityType.WITHER,
        EntityType.ENDER_DRAGON,
        EntityType.WARDEN,
        EntityType.ELDER_GUARDIAN
    );

    private static final Map<UUID, Long> LAST_THROW_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> PENDING_THROW_TICKS = new ConcurrentHashMap<>();
    private static final Set<UUID> HOLDING_VISCOUS = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> HOLDING_AIM = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> ACTIVE_THROWN_OWNERS = ConcurrentHashMap.newKeySet();

    private BloodsandBastionCombat() {}

    public static boolean isPlayerShielding(net.minecraft.world.entity.player.Player player) {
        return player != null && HOLDING_VISCOUS.contains(player.getUUID());
    }

    public static boolean isPlayerAiming(net.minecraft.world.entity.player.Player player) {
        return player != null && HOLDING_AIM.contains(player.getUUID());
    }

    public static boolean isPlayerControlsLocked(net.minecraft.world.entity.player.Player player) {
        return isPlayerShielding(player) || isPlayerAiming(player);
    }

    private static void stopActiveEpicFightGuardOrHold(ServerPlayer player) {
        if (player == null || !ModList.get().isLoaded("epicfight")) return;
        try {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                player, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
            if (patch == null) return;
            if (patch.isHoldingAny()) {
                patch.resetHolding();
            }
            var guardSlot = patch.getSkill(yesman.epicfight.skill.SkillSlots.GUARD);
            if (guardSlot != null && guardSlot.isActivated()) {
                guardSlot.deactivate();
            }
        } catch (Throwable t) {
            // Optional Epic Fight bridge
            LOGGER.warn("[BloodsandBastion] Failed to stop active Epic Fight guard/holding for {}", player.getScoreboardName(), t);
        }
    }

    public static boolean isUnpullable(LivingEntity target) {
        if (target == null) return true;
        return target instanceof WitherBoss
            || target instanceof EnderDragon
            || target instanceof ForgottenSwampWandererEntity
            || UNPULLABLE_TYPES.contains(target.getType());
    }

    public static void setTridentThrown(ServerPlayer owner, boolean thrown) {
        if (owner == null) return;
        if (thrown) {
            ACTIVE_THROWN_OWNERS.add(owner.getUUID());
        } else {
            ACTIVE_THROWN_OWNERS.remove(owner.getUUID());
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            owner,
            new ProgressionNetwork.BloodsandThrownPayload(owner.getId(), thrown)
        );
    }

    public static void handleAction(ServerPlayer player, byte action) {
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return;
        }
        switch (action) {
            case ACTION_AIM_START -> {
                if (HOLDING_VISCOUS.contains(player.getUUID())) {
                    return;
                }
                if (isHolding(player) && !ACTIVE_THROWN_OWNERS.contains(player.getUUID())) {
                    stopActiveEpicFightGuardOrHold(player);
                    HOLDING_AIM.add(player.getUUID());
                }
            }
            case ACTION_THROW_RELEASE -> {
                if (HOLDING_VISCOUS.contains(player.getUUID())) {
                    return;
                }
                HOLDING_AIM.remove(player.getUUID());
                // javelin_throw_mid.json is 0.583s (~11.7 ticks) -> launch at 2 ticks (~0.48s before anim end)
                scheduleThrow(player, 2);
            }
            case ACTION_THROW_FAST -> {
                if (HOLDING_VISCOUS.contains(player.getUUID())) {
                    return;
                }
                HOLDING_AIM.remove(player.getUUID());
                // Quick tap: launch at 3 ticks (~0.43s before anim end)
                scheduleThrow(player, 3);
            }
            case ACTION_VISCOUS_START -> {
                if (HOLDING_AIM.contains(player.getUUID())) {
                    return;
                }
                startViscousArmor(player);
            }
            case ACTION_VISCOUS_STOP -> stopViscousArmor(player);
            default -> {}
        }
    }

    private static boolean isHolding(ServerPlayer player) {
        return player.getMainHandItem().getItem() instanceof BloodsandBastionItem;
    }

    private static void scheduleThrow(ServerPlayer player, int windupTicks) {
        if (!isHolding(player) || ACTIVE_THROWN_OWNERS.contains(player.getUUID())) {
            return;
        }
        ServerLevel sl = player.serverLevel();
        long now = sl.getGameTime();
        long last = LAST_THROW_TICK.getOrDefault(player.getUUID(), -200L);
        if (now - last < THROW_COOLDOWN_TICKS
                || WeaponAbilitySystem.isOnCooldown(player, ABILITY_THROW)
                || PENDING_THROW_TICKS.containsKey(player.getUUID())) {
            return;
        }
        // Play Epic Fight javelin/trident throw animation; projectile spawns ONLY once windup ticks elapse
        playEfAnim(player, false);
        PENDING_THROW_TICKS.put(player.getUUID(), Math.max(2, windupTicks));
    }

    private static void launchTridentNow(ServerPlayer player) {
        if (!isHolding(player) || ACTIVE_THROWN_OWNERS.contains(player.getUUID())) {
            return;
        }
        ServerLevel sl = player.serverLevel();
        LAST_THROW_TICK.put(player.getUUID(), sl.getGameTime());
        WeaponAbilitySystem.startCooldown(player, ABILITY_THROW, THROW_COOLDOWN_TICKS);
        SlimeTridentProjectileEntity proj = new SlimeTridentProjectileEntity(sl, player, player.getLookAngle());
        WeaponAbilitySystem.run(player, ABILITY_THROW, () -> {
            WeaponAbilitySystem.tagEntity(proj, ABILITY_THROW);
            sl.addFreshEntity(proj);
        });
        setTridentThrown(player, true);
        sl.playSound(null, player.getX(), player.getY() + 1.2, player.getZ(),
            SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.95f, 0.95f);
        sl.sendParticles(ParticleTypes.ITEM_SLIME, player.getX(), player.getY() + 1.2, player.getZ(), 8, 0.25, 0.25, 0.25, 0.08);
    }

    private static void startViscousArmor(ServerPlayer player) {
        if (!isHolding(player)) {
            return;
        }
        if (HOLDING_VISCOUS.add(player.getUUID())) {
            stopActiveEpicFightGuardOrHold(player);
            ServerLevel sl = player.serverLevel();
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.0f, 0.72f);
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.35f, 0.65f);
            sl.sendParticles(ParticleTypes.ITEM_SLIME, player.getX(), player.getY() + 0.15, player.getZ(), 22, 0.85, 0.15, 0.85, 0.12);
            playGuardAnim(player);
        }
        WeaponAbilitySystem.applyEffect(player, player, ABILITY_VISCOUS_ARMOR,
            new MobEffectInstance(SwampWandererMod.VISCOUS_ARMOR, 14, 0, false, true, true));
    }

    private static void stopViscousArmor(ServerPlayer player) {
        if (HOLDING_VISCOUS.remove(player.getUUID())) {
            player.removeEffect(SwampWandererMod.VISCOUS_ARMOR);
            stopGuardAnim(player);
        }
    }

    private static void stopGuardAnim(ServerPlayer player) {
        if (!ModList.get().isLoaded("epicfight")) return;
        try {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                player, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
            if (patch == null) return;
            if (yesman.epicfight.gameasset.Animations.SPEAR_GUARD != null) {
                patch.getAnimator().stopPlaying(yesman.epicfight.gameasset.Animations.SPEAR_GUARD);
            }
        } catch (Throwable t) {
            // Optional Epic Fight bridge
            LOGGER.warn("[BloodsandBastion] Failed to stop Epic Fight SPEAR_GUARD animation for {}", player.getScoreboardName(), t);
        }
    }

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("BloodsandBastion");
    private static final java.util.Set<Class<?>> LOGGED_GUARD_SKILLS = ConcurrentHashMap.newKeySet();
    private static final java.util.Set<Class<?>> PATCHED_GUARD_SKILLS = ConcurrentHashMap.newKeySet();
    private static final java.util.Set<Object> PATCHED_RANGED_CAPS = java.util.Collections.synchronizedSet(
        java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>())
    );
    private static final java.util.Set<String> LOGGED_ERRORS = ConcurrentHashMap.newKeySet();

    private static volatile boolean guardFieldsResolved = false;
    private static java.lang.reflect.Field GUARD_MOTIONS_FIELD;
    private static java.lang.reflect.Field ADV_GUARD_MOTIONS_FIELD;
    private static java.lang.reflect.Field GUARD_BREAK_MOTIONS_FIELD;
    private static java.lang.reflect.Field RANGE_ANIM_MODS_FIELD;

    private static void resolveGuardFieldsOnce() {
        if (guardFieldsResolved) return;
        synchronized (BloodsandBastionCombat.class) {
            if (guardFieldsResolved) return;
            try {
                GUARD_MOTIONS_FIELD = yesman.epicfight.skill.guard.GuardSkill.class.getDeclaredField("guardMotions");
                GUARD_MOTIONS_FIELD.setAccessible(true);
                ADV_GUARD_MOTIONS_FIELD = yesman.epicfight.skill.guard.GuardSkill.class.getDeclaredField("advancedGuardMotions");
                ADV_GUARD_MOTIONS_FIELD.setAccessible(true);
                GUARD_BREAK_MOTIONS_FIELD = yesman.epicfight.skill.guard.GuardSkill.class.getDeclaredField("guardBreakMotions");
                GUARD_BREAK_MOTIONS_FIELD.setAccessible(true);
                RANGE_ANIM_MODS_FIELD = yesman.epicfight.world.capabilities.item.RangedWeaponCapability.class.getDeclaredField("rangeAnimationModifiers");
                RANGE_ANIM_MODS_FIELD.setAccessible(true);
            } catch (Throwable t) {
                if (LOGGED_ERRORS.add("resolveGuardFields")) {
                    LOGGER.warn("[BloodsandBastion] Failed to resolve Epic Fight guard reflection fields", t);
                }
            } finally {
                guardFieldsResolved = true;
            }
        }
    }

    private static final class ClientGuardBridge {
        private static boolean ensureBlockMotion(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch<?> patch) {
            if (patch.getAnimator() instanceof yesman.epicfight.api.client.animation.ClientAnimator clientAnim) {
                if (clientAnim.getCompositeLivingMotion(yesman.epicfight.api.animation.LivingMotions.BLOCK) != yesman.epicfight.gameasset.Animations.SPEAR_GUARD) {
                    clientAnim.addLivingAnimation(yesman.epicfight.api.animation.LivingMotions.BLOCK, yesman.epicfight.gameasset.Animations.SPEAR_GUARD);
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * Epic Fight 21.17.3.1 omits WeaponCategories.SPEAR from GuardSkill.guardMotions by default
     * (ImpactGuardSkill only puts SPEAR into advancedGuardMotions, NOT guardMotions!).
     * Registers SPEAR -> SPEAR_GUARD_HIT on BOTH maps directly with cached reflection fields.
     */
    @SuppressWarnings("unchecked")
    public static void ensureSpearGuardEnabled(Object playerPatchObj) {
        if (!ModList.get().isLoaded("epicfight") || playerPatchObj == null) return;
        try {
            var patch = (yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch<?>) playerPatchObj;
            var container = patch.getSkill(yesman.epicfight.skill.SkillSlots.GUARD);
            if (container == null || container.isEmpty()) return;
            var skill = container.getSkill();
            if (!(skill instanceof yesman.epicfight.skill.guard.GuardSkill)) return;

            boolean changed = false;
            boolean needSkillPatch = !PATCHED_GUARD_SKILLS.contains(skill.getClass());
            var mainCap = patch.getHoldingItemCapability(net.minecraft.world.InteractionHand.MAIN_HAND);
            boolean needCapPatch = (mainCap instanceof yesman.epicfight.world.capabilities.item.RangedWeaponCapability)
                && !PATCHED_RANGED_CAPS.contains(mainCap);

            if (needSkillPatch || needCapPatch) {
                resolveGuardFieldsOnce();
                if (needSkillPatch && GUARD_MOTIONS_FIELD != null && ADV_GUARD_MOTIONS_FIELD != null && GUARD_BREAK_MOTIONS_FIELD != null) {
                    var categories = new yesman.epicfight.world.capabilities.item.WeaponCategory[]{
                        yesman.epicfight.world.capabilities.item.CapabilityItem.WeaponCategories.SPEAR,
                        yesman.epicfight.world.capabilities.item.CapabilityItem.WeaponCategories.TRIDENT
                    };
                    java.util.function.BiFunction<
                        yesman.epicfight.world.capabilities.item.CapabilityItem,
                        yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch<?>,
                        Object
                    > hitFn = (cap, pp) -> yesman.epicfight.gameasset.Animations.SPEAR_GUARD_HIT;
                    java.util.function.BiFunction<
                        yesman.epicfight.world.capabilities.item.CapabilityItem,
                        yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch<?>,
                        Object
                    > breakFn = (cap, pp) -> yesman.epicfight.gameasset.Animations.BIPED_COMMON_NEUTRALIZED;

                    java.lang.reflect.Field[] fields = { GUARD_MOTIONS_FIELD, ADV_GUARD_MOTIONS_FIELD, GUARD_BREAK_MOTIONS_FIELD };
                    for (int i = 0; i < fields.length; i++) {
                        java.util.Map<Object, Object> map = (java.util.Map<Object, Object>) fields[i].get(skill);
                        if (map != null) {
                            var fn = (i == 2) ? breakFn : hitFn;
                            for (var cat : categories) {
                                if (!map.containsKey(cat)) {
                                    map.put(cat, fn);
                                    changed = true;
                                }
                            }
                        }
                    }
                    PATCHED_GUARD_SKILLS.add(skill.getClass());
                }

                // Ensure RangedWeaponCapability (TridentCapability) provides LivingMotions.BLOCK -> SPEAR_GUARD
                if (needCapPatch && RANGE_ANIM_MODS_FIELD != null) {
                    java.util.Map<Object, Object> modMap = (java.util.Map<Object, Object>) RANGE_ANIM_MODS_FIELD.get(mainCap);
                    if (modMap == null || !modMap.containsKey(yesman.epicfight.api.animation.LivingMotions.BLOCK)) {
                        java.util.Map<Object, Object> mutable = new java.util.HashMap<>(modMap != null ? modMap : java.util.Map.of());
                        mutable.put(yesman.epicfight.api.animation.LivingMotions.BLOCK, yesman.epicfight.gameasset.Animations.SPEAR_GUARD);
                        RANGE_ANIM_MODS_FIELD.set(mainCap, mutable);
                        changed = true;
                    }
                    PATCHED_RANGED_CAPS.add(mainCap);
                }
            }

            if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
                if (ClientGuardBridge.ensureBlockMotion(patch)) {
                    changed = true;
                }
            }

            if (changed || LOGGED_GUARD_SKILLS.add(skill.getClass())) {
                LOGGER.info("[BloodsandBastion] Ensured SPEAR/TRIDENT guard & BLOCK motion enabled on {} (changed={})", skill.getClass().getSimpleName(), changed);
            }
        } catch (Throwable t) {
            if (LOGGED_GUARD_SKILLS.add(Object.class)) {
                LOGGER.warn("[BloodsandBastion] Failed to enable SPEAR guard", t);
            }
        }
    }

    private static void playEfAnim(ServerPlayer player, boolean aim) {
        if (!ModList.get().isLoaded("epicfight")) return;
        try {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                player, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
            if (patch == null) return;
            var anim = aim ? yesman.epicfight.gameasset.Animations.BIPED_JAVELIN_AIM : yesman.epicfight.gameasset.Animations.BIPED_JAVELIN_THROW;
            if (anim != null) {
                patch.playAnimationSynchronized(anim, aim ? 0.06f : 0.02f);
            }
        } catch (Throwable t) {
            // Optional Epic Fight bridge
            LOGGER.warn("[BloodsandBastion] Failed to play Epic Fight javelin {} animation for {}", aim ? "aim" : "throw", player.getScoreboardName(), t);
        }
    }

    private static void playGuardAnim(ServerPlayer player) {
        if (!ModList.get().isLoaded("epicfight")) return;
        try {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                player, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
            if (patch == null) return;
            if (yesman.epicfight.gameasset.Animations.SPEAR_GUARD != null) {
                patch.playAnimationSynchronized(yesman.epicfight.gameasset.Animations.SPEAR_GUARD, 0.06f);
            }
        } catch (Throwable t) {
            // Optional Epic Fight bridge
            LOGGER.warn("[BloodsandBastion] Failed to play Epic Fight SPEAR_GUARD animation for {}", player.getScoreboardName(), t);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer sp && isHolding(sp) && ModList.get().isLoaded("epicfight")) {
            try {
                var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                    sp, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
                if (patch != null) {
                    ensureSpearGuardEnabled(patch);
                }
            } catch (Throwable t) {
                // Optional Epic Fight bridge; per-tick log-once
                if (LOGGED_ERRORS.add("playerTickGuard")) {
                    LOGGER.warn("[BloodsandBastion] Failed to ensure Epic Fight spear guard on player tick", t);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING_THROW_TICKS.isEmpty() && HOLDING_VISCOUS.isEmpty() && HOLDING_AIM.isEmpty()) {
            return;
        }
        var server = event.getServer();
        for (UUID id : new java.util.ArrayList<>(HOLDING_AIM)) {
            ServerPlayer sp = server.getPlayerList().getPlayer(id);
            if (sp == null || !sp.isAlive() || !isHolding(sp) || ACTIVE_THROWN_OWNERS.contains(id)) {
                HOLDING_AIM.remove(id);
                continue;
            }
            if (ModList.get().isLoaded("epicfight")) {
                try {
                    var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                        sp, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
                    if (patch != null) {
                        ensureSpearGuardEnabled(patch);
                    }
                } catch (Throwable t) {
                    // Optional Epic Fight bridge; per-tick log-once
                    if (LOGGED_ERRORS.add("serverTickAimGuard")) {
                        LOGGER.warn("[BloodsandBastion] Failed to ensure Epic Fight spear guard while aiming on server tick", t);
                    }
                }
            }
        }
        for (UUID id : new java.util.ArrayList<>(PENDING_THROW_TICKS.keySet())) {
            int rem = PENDING_THROW_TICKS.getOrDefault(id, 0) - 1;
            if (rem <= 0) {
                PENDING_THROW_TICKS.remove(id);
                ServerPlayer sp = server.getPlayerList().getPlayer(id);
                if (sp != null && sp.isAlive()) {
                    launchTridentNow(sp);
                }
            } else {
                PENDING_THROW_TICKS.put(id, rem);
            }
        }
        for (UUID id : new java.util.ArrayList<>(HOLDING_VISCOUS)) {
            ServerPlayer sp = server.getPlayerList().getPlayer(id);
            if (sp == null || !sp.isAlive() || !isHolding(sp)) {
                HOLDING_VISCOUS.remove(id);
                if (sp != null) {
                    sp.removeEffect(SwampWandererMod.VISCOUS_ARMOR);
                    stopGuardAnim(sp);
                }
                continue;
            }
            // Keep Viscous Armor active while Shift + RMB is held
            WeaponAbilitySystem.applyEffect(sp, sp, ABILITY_VISCOUS_ARMOR,
                new MobEffectInstance(SwampWandererMod.VISCOUS_ARMOR, 14, 0, false, true, true));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            PENDING_THROW_TICKS.remove(sp.getUUID());
            HOLDING_VISCOUS.remove(sp.getUUID());
            HOLDING_AIM.remove(sp.getUUID());
            ACTIVE_THROWN_OWNERS.remove(sp.getUUID());
        }
    }

    @SubscribeEvent
    public static void onAttackEntity(net.neoforged.neoforge.event.entity.player.AttackEntityEvent event) {
        if (!event.getEntity().level().isClientSide && isPlayerControlsLocked(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLeftClickBlock(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock event) {
        if (!event.getEntity().level().isClientSide && isPlayerControlsLocked(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem event) {
        if (!event.getEntity().level().isClientSide && isPlayerControlsLocked(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().level().isClientSide && isPlayerControlsLocked(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        if (!event.getEntity().level().isClientSide && isPlayerControlsLocked(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific event) {
        if (!event.getEntity().level().isClientSide && isPlayerControlsLocked(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!player.hasEffect(SwampWandererMod.VISCOUS_ARMOR)) {
            return;
        }
        // 60% damage absorption
        event.setAmount(event.getAmount() * VISCOUS_DAMAGE_MULT);

        // Melee attacks have a 50% chance to "stick" in the slime and slow the attacker
        if (event.getSource().getDirectEntity() instanceof LivingEntity attacker
                && attacker != player
                && player.getRandom().nextFloat() < 0.50f) {
            attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1));
            if (player.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.ITEM_SLIME, attacker.getX(), attacker.getY() + attacker.getBbHeight() * 0.5, attacker.getZ(), 10, 0.3, 0.3, 0.3, 0.08);
                sl.playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(), SoundEvents.SLIME_ATTACK, SoundSource.PLAYERS, 0.7f, 0.85f);
            }
        }
    }
}
