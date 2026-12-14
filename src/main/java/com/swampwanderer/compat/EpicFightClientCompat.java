package com.swampwanderer.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.swampwanderer.client.ProgressionClientState;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import com.swampwanderer.progression.ProgressionNetwork.GodOfWarDodgePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.client.camera.EpicFightCameraAPI;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.MathUtils;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.api.utils.math.Vec3f;
import yesman.epicfight.client.events.engine.ControlEngine;
import yesman.epicfight.client.input.EpicFightKeyMappings;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;
import yesman.epicfight.registry.EpicFightRegistries;
import yesman.epicfight.skill.Skill;
import yesman.epicfight.skill.SkillContainer;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Client-only optional Epic Fight integration:
 * 1) Aligns Curio head-slot rendering to Epic Fight's animated Head joint.
 * 2) Polls Epic Fight dodge keybind and dispatches double-tap / Enderstep dodge payloads.
 */
public final class EpicFightClientCompat {
    private EpicFightClientCompat() {}

    public static boolean applyEpicFightHeadTransform(LivingEntity entity, PoseStack poseStack) {
        if (!EpicFightSkillBridge.isLoaded() || entity == null) {
            return false;
        }
        return Internal.applyEpicFightHeadTransform(entity, poseStack);
    }

    public static void pollClientDodgeInput() {
        if (!EpicFightSkillBridge.isLoaded()) {
            return;
        }
        Internal.pollClientDodgeInput();
    }

    private static final class Internal {
        private static final ResourceLocation STEP_ID = ResourceLocation.fromNamespaceAndPath("epicfight", "step");
        private static final ResourceLocation ROLL_ID = ResourceLocation.fromNamespaceAndPath("epicfight", "roll");
        private static final ResourceLocation PRECISE_ROLL_ID = ResourceLocation.fromNamespaceAndPath("wom", "precise_roll");
        private static final ResourceLocation ENDERSTEP_ID = ResourceLocation.fromNamespaceAndPath("wom", "ender_step");
        private static long lastDodgeTapMs = 0L;

        private static boolean applyEpicFightHeadTransform(LivingEntity entity, PoseStack poseStack) {
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(entity, LivingEntityPatch.class);
            if (patch == null || !patch.overrideRender()) {
                return false;
            }
            Armature armature = patch.getArmature();
            if (armature == null) {
                return false;
            }
            OpenMatrix4f[] poses = armature.getPoseMatrices();
            Joint rootJoint = armature.searchJointByName("Root");
            Joint headJoint = armature.searchJointByName("Head");
            if (poses == null || rootJoint == null || headJoint == null) {
                return false;
            }
            int rootId = rootJoint.getId();
            int headId = headJoint.getId();
            if (rootId < 0 || rootId >= poses.length || headId < 0 || headId >= poses.length
                || poses[rootId] == null || poses[headId] == null) {
                return false;
            }

            OpenMatrix4f mCur = new OpenMatrix4f(poses[rootId])
                .translate(0.0f, 0.75f, 0.0f)
                .scale(new Vec3f(-1.0f, -1.0f, 1.0f));
            float det = mCur.determinant();
            // Epic Fight's OpenMatrix4f.invert(src, null) NPEs on singular matrices because it calls
            // dest.setIdentity() without allocating dest when determinant == 0; fall back to vanilla head.
            if (!Float.isFinite(det) || Math.abs(det) < 1.0e-6f) {
                return false;
            }
            OpenMatrix4f mCurInv = OpenMatrix4f.invert(mCur, new OpenMatrix4f());

            OpenMatrix4f mWant = new OpenMatrix4f()
                .scale(new Vec3f(-1.0f, -1.0f, 1.0f))
                .mulFront(poses[headId])
                .translate(0.0f, 0.02f, 0.0f);
            OpenMatrix4f mDelta = OpenMatrix4f.mul(mCurInv, mWant, new OpenMatrix4f());
            MathUtils.mulStack(poseStack, mDelta);
            return true;
        }

        private static void pollClientDodgeInput() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) {
                return;
            }
            while (EpicFightKeyMappings.DODGE.consumeClick()) {
                boolean useEnderstep = ProgressionClientState.shouldUseEnderstepDodge();
                long now = System.currentTimeMillis();
                boolean isDoubleTap = !useEnderstep && (now - lastDodgeTapMs) <= 380L;
                lastDodgeTapMs = (useEnderstep || isDoubleTap) ? 0L : now;
                if (isDoubleTap) {
                    SoundManager sm = mc.getSoundManager();
                    for (ResourceLocation soundId : EpicFightSkillBridge.getDodgeSoundIds()) {
                        sm.stop(soundId, SoundSource.PLAYERS);
                    }
                }
                CompoundTag args = new CompoundTag();
                LocalPlayerPatch localPatch = EpicFightCapabilities.getEntityPatch(mc.player, LocalPlayerPatch.class);
                if (localPatch != null) {
                    SkillContainer dodgeSlot = localPatch.getSkill(SkillSlots.DODGE);
                    ResourceLocation targetId;
                    if (useEnderstep) {
                        targetId = ENDERSTEP_ID;
                    } else if (isDoubleTap) {
                        ActiveRule preciseRule = ProgressionClientState.getConfig().getActiveRule(PRECISE_ROLL_ID);
                        Skill preciseSkill = EpicFightRegistries.SKILL.get(PRECISE_ROLL_ID);
                        boolean preciseEnabled = preciseSkill != null
                            && preciseRule.mode() != SkillAvailability.DISABLED
                            && (preciseRule.mode() == SkillAvailability.ALWAYS_ACTIVE
                                || preciseRule.mode() == SkillAvailability.STARTER_LEARNED
                                || ProgressionClientState.getActiveRank(PRECISE_ROLL_ID) > 0
                                || ProgressionClientState.getData().getLearnedMirror().contains(PRECISE_ROLL_ID)
                                || localPatch.getPlayerSkills().hasLearned(preciseSkill));
                        targetId = preciseEnabled ? PRECISE_ROLL_ID : ROLL_ID;
                    } else {
                        targetId = STEP_ID;
                    }
                    Skill gatherSkill = EpicFightRegistries.SKILL.get(targetId);
                    if (gatherSkill == null && dodgeSlot != null && dodgeSlot.hasSkill()) {
                        gatherSkill = dodgeSlot.getSkill();
                    }
                    if (dodgeSlot != null && gatherSkill != null) {
                        gatherSkill.gatherArguments(dodgeSlot, ControlEngine.getInstance(), args);
                        if (isDoubleTap && args.contains("yRot", Tag.TAG_ANY_NUMERIC)) {
                            float forwardYRot = EpicFightCameraAPI.getInstance().getForwardYRot();
                            float gatheredYRot = args.getFloat("yRot");
                            float mirrored = Mth.wrapDegrees(2.0f * forwardYRot - gatheredYRot);
                            args.putFloat("yRot", mirrored);
                        }
                    }
                }
                PacketDistributor.sendToServer(new GodOfWarDodgePayload(isDoubleTap, args));
            }
        }
    }
}
