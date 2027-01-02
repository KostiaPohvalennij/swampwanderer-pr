package com.swampwanderer.compat;

import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionAttachments;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import com.swampwanderer.progression.ProgressionConfigManager;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.registry.EpicFightRegistries;
import yesman.epicfight.skill.Skill;
import yesman.epicfight.skill.SkillContainer;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/**
 * Epic Fight God-of-War dodge routing, Enderstep mana handling, and Lich Katana step/Shadow Step.
 * Only loaded when Epic Fight is installed.
 */
final class EfDodgeAndStep {
    private static final Map<UUID, Long> LAST_DOUBLE_TAP_MS = new ConcurrentHashMap<>();
    static final Map<UUID, Integer> LAST_ENDERSTEP_MANA_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_LICH_STEP_MS = new ConcurrentHashMap<>();
    private static final Map<UUID, Float> LAST_LICH_STEP_COST = new ConcurrentHashMap<>();

    private static final ResourceLocation STEP_ID = ResourceLocation.fromNamespaceAndPath("epicfight", "step");
    private static final ResourceLocation ROLL_ID = ResourceLocation.fromNamespaceAndPath("epicfight", "roll");
    private static final ResourceLocation PRECISE_ROLL_ID = ResourceLocation.fromNamespaceAndPath("wom", "precise_roll");
    static final ResourceLocation ENDERSTEP_ID = ResourceLocation.fromNamespaceAndPath("wom", "ender_step");
    private static final ResourceLocation SHADOW_STEP_ID = ResourceLocation.fromNamespaceAndPath("wom", "shadow_step");
    static final float ENDERSTEP_MANA_COST = 20.0f;

    private EfDodgeAndStep() {}

    static void clearPlayerState(UUID playerId) {
        LAST_DOUBLE_TAP_MS.remove(playerId);
        LAST_ENDERSTEP_MANA_TICK.remove(playerId);
        LAST_LICH_STEP_MS.remove(playerId);
        LAST_LICH_STEP_COST.remove(playerId);
    }

    static void clearAllState() {
        LAST_DOUBLE_TAP_MS.clear();
        LAST_ENDERSTEP_MANA_TICK.clear();
        LAST_LICH_STEP_MS.clear();
        LAST_LICH_STEP_COST.clear();
    }

    static boolean isPlayingShadowStep(ServerPlayerPatch patch) {
        var animAccessor = patch.getServerAnimator().animationPlayer.getAnimation();
        if (animAccessor == null || animAccessor.registryName() == null) {
            return false;
        }
        return animAccessor.registryName().getPath().contains("shadow_step");
    }

    static boolean isPlayingEnderStep(ServerPlayerPatch patch) {
        var animAccessor = patch.getServerAnimator().animationPlayer.getAnimation();
        if (animAccessor == null || animAccessor.registryName() == null) {
            return false;
        }
        String path = animAccessor.registryName().getPath();
        return path.contains("ender_step") || path.contains("enderstep");
    }

    static boolean isExemptTeleportDodge(ResourceLocation skillId) {
        return ENDERSTEP_ID.equals(skillId) || SHADOW_STEP_ID.equals(skillId);
    }

    static boolean isPlayingDodgeStep(ServerPlayerPatch patch) {
        var animAccessor = patch.getServerAnimator().animationPlayer.getAnimation();
        if (animAccessor == null || animAccessor.registryName() == null) {
            return false;
        }
        String path = animAccessor.registryName().getPath();
        return path.contains("step") || path.contains("roll");
    }

    static void executeGodOfWarDodge(ServerPlayer player, boolean isDoubleTap, CompoundTag clientArgs) {
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch == null || !patch.isEpicFightMode()) {
            return;
        }
        if (player.getMainHandItem().getItem() instanceof com.swampwanderer.item.LichBlackKatanaItem) {
            executeLichKatanaDodge(player, patch, isDoubleTap, clientArgs);
            return;
        }
        ProgressionConfig config = ProgressionConfigManager.get();
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);

        if (data.shouldUseEnderstepDodge()) {
            Skill enderSkill = EpicFightRegistries.SKILL.get(ENDERSTEP_ID);
            if (enderSkill != null) {
                if (!IronsSpellbooksCompat.hasMana(player, ENDERSTEP_MANA_COST)) {
                    player.displayClientMessage(
                        Component.literal("Недостатньо мани для Ендерстепу!")
                            .withStyle(ChatFormatting.AQUA),
                        true
                    );
                    return;
                }
                SkillContainer dodgeSlot = patch.getSkill(SkillSlots.DODGE);
                if (dodgeSlot == null) {
                    return;
                }
                if (dodgeSlot.getSkill() != enderSkill) {
                    dodgeSlot.setSkill(enderSkill, true);
                    EfActiveSkills.syncSlot(player, dodgeSlot);
                }
                CompoundTag args = new CompoundTag();
                int dir = clientArgs != null ? Math.max(0, Math.min(3, clientArgs.getInt("direction"))) : 0;
                float yRot = (clientArgs != null && clientArgs.contains("yRot", Tag.TAG_ANY_NUMERIC))
                    ? clientArgs.getFloat("yRot")
                    : player.getYRot();
                if (!Float.isFinite(yRot)) {
                    yRot = player.getYRot();
                }
                args.putInt("direction", dir);
                args.putFloat("yRot", yRot);
                // Sync model facing before animation packet is dispatched so client/server root motion stay aligned.
                patch.setModelYRot(yRot, true);

                boolean casted = dodgeSlot.requestCasting(patch, args);
                if (!casted && !patch.getEntityState().inaction()) {
                    enderSkill.executeOnServer(dodgeSlot, args);
                    casted = true;
                }
                if (casted) {
                    long gameTime = player.level().getGameTime();
                    player.getPersistentData().putLong("swampwanderer_last_dodge_tick", gameTime);
                    player.getPersistentData().putLong("swampwanderer_lich_step_invuln_until", gameTime + 14L);
                    Integer prevManaTick = LAST_ENDERSTEP_MANA_TICK.get(player.getUUID());
                    if (prevManaTick == null || prevManaTick != player.tickCount) {
                        IronsSpellbooksCompat.consumeMana(player, ENDERSTEP_MANA_COST);
                        LAST_ENDERSTEP_MANA_TICK.put(player.getUUID(), player.tickCount);
                    }
                    com.swampwanderer.classes.ClassDuelistHandler.onPlayerDodge(player);
                }
                return;
            }
        }

        ResourceLocation targetId = STEP_ID;
        if (isDoubleTap) {
            targetId = ROLL_ID;
            Skill preciseSkill = EpicFightRegistries.SKILL.get(PRECISE_ROLL_ID);
            ActiveRule preciseRule = config.getActiveRule(PRECISE_ROLL_ID);
            if (preciseSkill != null && preciseRule.mode() != SkillAvailability.DISABLED) {
                boolean hasPrecise = preciseRule.mode() == SkillAvailability.ALWAYS_ACTIVE
                    || preciseRule.mode() == SkillAvailability.STARTER_LEARNED
                    || data.getActiveRank(PRECISE_ROLL_ID) > 0
                    || data.getLearnedMirror().contains(PRECISE_ROLL_ID)
                    || patch.getPlayerSkills().hasLearned(preciseSkill);
                if (hasPrecise) {
                    targetId = PRECISE_ROLL_ID;
                }
            }
        }

        if (config.getActiveRule(targetId).mode() == SkillAvailability.DISABLED) {
            return;
        }
        Skill skill = EpicFightRegistries.SKILL.get(targetId);
        if (skill == null) {
            return;
        }
        SkillContainer dodgeSlot = patch.getSkill(SkillSlots.DODGE);
        if (dodgeSlot == null) {
            return;
        }
        if (dodgeSlot.getSkill() != skill) {
            dodgeSlot.setSkill(skill, true);
            EfActiveSkills.syncSlot(player, dodgeSlot);
        }
        if (isDoubleTap) {
            for (ResourceLocation soundId : EfCombatHooks.getDodgeSoundIds()) {
                player.connection.send(new ClientboundStopSoundPacket(soundId, SoundSource.PLAYERS));
            }
        }
        CompoundTag args = new CompoundTag();
        int maxDir = (isDoubleTap && ROLL_ID.equals(targetId)) ? 1 : 3;
        int dir = clientArgs != null ? Math.max(0, Math.min(maxDir, clientArgs.getInt("direction"))) : 0;
        float yRot = (clientArgs != null && clientArgs.contains("yRot", Tag.TAG_ANY_NUMERIC))
            ? clientArgs.getFloat("yRot")
            : player.getYRot();
        if (!Float.isFinite(yRot)) {
            yRot = player.getYRot();
        }
        args.putInt("direction", dir);
        args.putFloat("yRot", yRot);

        boolean casted = dodgeSlot.requestCasting(patch, args);
        if (!casted && isDoubleTap) {
            long now = System.currentTimeMillis();
            long prev = LAST_DOUBLE_TAP_MS.getOrDefault(player.getUUID(), 0L);
            if (now - prev >= 350L && patch.hasStamina(skill.getConsumption())) {
                LAST_DOUBLE_TAP_MS.put(player.getUUID(), now);
                skill.executeOnServer(dodgeSlot, args);
                casted = true;
            }
        }
        if (casted) {
            com.swampwanderer.combat.DodgeIFrameTracker.onDodgeStarted(player);
            com.swampwanderer.classes.ClassDuelistHandler.onPlayerDodge(player);
        }
    }

    private static void executeLichKatanaDodge(ServerPlayer player, ServerPlayerPatch patch, boolean isDoubleTap, CompoundTag clientArgs) {
        SkillContainer dodgeSlot = patch.getSkill(SkillSlots.DODGE);
        if (dodgeSlot == null) {
            return;
        }
        if (clientArgs != null && clientArgs.getBoolean("hasShadowStepHold")) {
            boolean wantHold = clientArgs.getBoolean("shadowStepHold");
            if (!wantHold || isPlayingShadowStep(patch)) {
                player.getPersistentData().putBoolean("swampwanderer_shadow_step_hold", wantHold);
            }
            return;
        }
        boolean cancelRequested = clientArgs != null && clientArgs.getBoolean("cancelShadowStep");
        if (isPlayingShadowStep(patch)) {
            player.getPersistentData().putBoolean("swampwanderer_shadow_step_hold", false);
            player.getPersistentData().putBoolean("swampwanderer_shadow_step_nograv", false);
            player.setNoGravity(false);
            var vel = player.getDeltaMovement();
            player.setDeltaMovement(vel.x * 0.2, 0.0, vel.z * 0.2);
            player.hurtMarked = true;
            var idleAnim = EpicFightCompat.LICH_KATANA_IDLE != null
                ? EpicFightCompat.LICH_KATANA_IDLE
                : Animations.BIPED_IDLE;
            if (idleAnim != null) {
                patch.playAnimationSynchronized(idleAnim, 0.05f);
            }
            if (player.level() instanceof ServerLevel sl) {
                spawnDenseShadowCloak(sl, player.getX(), player.getY() + 0.9, player.getZ(), 22, 0.55);
            }
            return;
        }
        if (cancelRequested) {
            return;
        }

        float yRot = (clientArgs != null && clientArgs.contains("yRot", Tag.TAG_ANY_NUMERIC))
            ? clientArgs.getFloat("yRot")
            : player.getYRot();
        if (!Float.isFinite(yRot)) {
            yRot = player.getYRot();
        }
        int dir = clientArgs != null ? Math.max(0, Math.min(3, clientArgs.getInt("direction"))) : 0;
        CompoundTag args = new CompoundTag();
        args.putInt("direction", dir);
        args.putFloat("yRot", yRot);

        if (isDoubleTap) {
            Skill shadowStep = EpicFightRegistries.SKILL.get(SHADOW_STEP_ID);
            if (shadowStep == null) {
                return;
            }
            if (dodgeSlot.getSkill() != shadowStep) {
                dodgeSlot.setSkill(shadowStep, true);
                EfActiveSkills.syncSlot(player, dodgeSlot);
            }
            for (ResourceLocation soundId : EfCombatHooks.getDodgeSoundIds()) {
                player.connection.send(new ClientboundStopSoundPacket(soundId, SoundSource.PLAYERS));
            }
            float faceYaw = (clientArgs != null && clientArgs.contains("faceYaw", Tag.TAG_ANY_NUMERIC))
                ? clientArgs.getFloat("faceYaw")
                : player.getYRot();
            if (!Float.isFinite(faceYaw)) {
                faceYaw = player.getYRot();
            }
            float moveYaw = (clientArgs != null && clientArgs.contains("moveYaw", Tag.TAG_ANY_NUMERIC))
                ? clientArgs.getFloat("moveYaw")
                : yRot;
            if (!Float.isFinite(moveYaw)) {
                moveYaw = yRot;
            }
            patch.setModelYRot(faceYaw, true);
            player.getPersistentData().putFloat("swampwanderer_shadow_step_yrot", moveYaw);
            long stepNow = System.currentTimeMillis();
            Long lastStepMs = LAST_LICH_STEP_MS.remove(player.getUUID());
            Float lastStepCost = LAST_LICH_STEP_COST.remove(player.getUUID());
            if (lastStepMs != null && lastStepCost != null && stepNow - lastStepMs <= 400L && lastStepCost > 0.0f) {
                patch.setStamina(Math.min(patch.getMaxStamina(), patch.getStamina() + lastStepCost));
            }
            com.swampwanderer.combat.WeaponAbilitySystem.run(player, LichKatanaCombat.ABILITY_SHADOW_STEP, () -> {
                boolean executed = dodgeSlot.requestCasting(patch, args);
                if (!executed) {
                    long now = System.currentTimeMillis();
                    long prev = LAST_DOUBLE_TAP_MS.getOrDefault(player.getUUID(), 0L);
                    if (now - prev >= 350L && patch.hasStamina(shadowStep.getConsumption())) {
                        LAST_DOUBLE_TAP_MS.put(player.getUUID(), now);
                        shadowStep.executeOnServer(dodgeSlot, args);
                        executed = true;
                    }
                }
                if (executed) {
                    long gameTime = player.level().getGameTime();
                    int extraI = com.swampwanderer.combat.ArmorWeightSystem.getExtraDodgeIFrames(player);
                    player.getPersistentData().putLong("swampwanderer_last_dodge_tick", gameTime);
                    player.getPersistentData().putLong("swampwanderer_lich_step_invuln_until", gameTime + 18L + extraI);
                }
            });
            return;
        }

        Skill stepSkill = EpicFightRegistries.SKILL.get(STEP_ID);
        if (stepSkill == null) {
            return;
        }
        if (dodgeSlot.getSkill() != stepSkill) {
            dodgeSlot.setSkill(stepSkill, true);
            EfActiveSkills.syncSlot(player, dodgeSlot);
        }
        float stepFaceYaw = (clientArgs != null && clientArgs.contains("faceYaw", Tag.TAG_ANY_NUMERIC))
            ? clientArgs.getFloat("faceYaw")
            : player.getYRot();
        if (!Float.isFinite(stepFaceYaw)) {
            stepFaceYaw = player.getYRot();
        }
        patch.setModelYRot(stepFaceYaw, true);
        final float finalYRot = yRot;
        com.swampwanderer.combat.WeaponAbilitySystem.run(player, LichKatanaCombat.ABILITY_STEP, () -> {
            boolean casted = dodgeSlot.requestCasting(patch, args);
            if (!casted && !patch.getEntityState().inaction() && patch.hasStamina(stepSkill.getConsumption())) {
                stepSkill.executeOnServer(dodgeSlot, args);
                casted = true;
            }
            if (casted) {
                LAST_LICH_STEP_MS.put(player.getUUID(), System.currentTimeMillis());
                LAST_LICH_STEP_COST.put(player.getUUID(), stepSkill.getConsumption());
                int stepDist = (clientArgs != null && clientArgs.contains("stepDist", Tag.TAG_ANY_NUMERIC))
                    ? Mth.clamp(clientArgs.getInt("stepDist"), 1, 4)
                    : 3;
                long gameTime = player.level().getGameTime();
                int extraI = com.swampwanderer.combat.ArmorWeightSystem.getExtraDodgeIFrames(player);
                player.getPersistentData().putLong("swampwanderer_last_dodge_tick", gameTime);
                player.getPersistentData().putLong("swampwanderer_lich_step_invuln_until", gameTime + 10L + extraI);
                performBlackSmokeStepTeleport(player, dir, finalYRot, stepDist);
            }
        });
    }

    private static void performBlackSmokeStepTeleport(ServerPlayer player, int dir, float yRot, int stepDist) {
        if (!(player.level() instanceof ServerLevel sl)) {
            return;
        }
        double startX = player.getX();
        double startY = player.getY();
        double startZ = player.getZ();

        // When stepping backward (dir == 1), Epic Fight keeps yRot facing forward while root-motion moves backward.
        float moveYaw = (dir == 1) ? (yRot + 180.0f) : yRot;
        double rad = Math.toRadians(moveYaw);
        double dx = -Math.sin(rad);
        double dz = Math.cos(rad);
        double maxDist = (double) stepDist;
        int steps = Math.max(4, stepDist * 3);
        double stepLen = maxDist / steps;

        double targetX = startX;
        double targetY = startY;
        double targetZ = startZ;

        for (int i = 1; i <= steps; i++) {
            double nx = startX + dx * stepLen * i;
            double nz = startZ + dz * stepLen * i;
            AABB box = player.getBoundingBox().move(nx - startX, 0.05, nz - startZ);
            if (sl.noCollision(player, box)) {
                targetX = nx;
                targetZ = nz;
            } else {
                break;
            }
        }

        // Custom black-smoke ribbon + wisp trail from exact origin to destination (no silhouette, no red effects)
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            player,
            new ProgressionNetwork.LichStepVfxPayload(
                player.getId(), startX, startY, startZ, targetX, targetY, targetZ
            )
        );

        // Mark active step duration so ShadowStepAirFix wraps the player in dense moving shadow smoke the whole dash
        player.getPersistentData().putInt("swampwanderer_lich_step_smoke_ticks", 14);
        // Dense custom black-smoke + shadow-aura cloak completely enveloping the player at origin and destination
        spawnDenseShadowCloak(sl, startX, startY + 0.9, startZ, 30, 0.55);
        if (targetX != startX || targetZ != startZ) {
            player.teleportTo(targetX, targetY, targetZ);
        }
        spawnDenseShadowCloak(sl, targetX, targetY + 0.9, targetZ, 36, 0.60);
        sl.playSound(
            null,
            targetX, targetY, targetZ,
            SoundEvents.PHANTOM_FLAP,
            SoundSource.PLAYERS,
            0.45f,
            1.55f
        );
    }

    private static void spawnDenseShadowCloak(ServerLevel sl, double cx, double cy, double cz, int count, double radius) {
        var wisp = com.swampwanderer.SwampWandererMod.BLACK_SMOKE_WISP.get();
        var aura = com.swampwanderer.SwampWandererMod.SHADOW_AURA.get();
        // Thick outer shell ring wrapping the entire height of the player
        for (int i = 0; i < count; i++) {
            double ang = (Math.PI * 2.0 * i) / count;
            double px = cx + Math.cos(ang) * radius;
            double pz = cz + Math.sin(ang) * radius;
            sl.sendParticles(wisp, px, cy, pz, 2, 0.14, 0.55, 0.14, 0.015);
            sl.sendParticles(aura, px, cy, pz, 2, 0.16, 0.55, 0.16, 0.01);
        }
        // Dense inner core right over the character silhouette so they almost disappear
        sl.sendParticles(wisp, cx, cy, cz, 18, 0.28, 0.58, 0.28, 0.012);
        sl.sendParticles(aura, cx, cy, cz, 18, 0.30, 0.60, 0.30, 0.008);
    }
}
