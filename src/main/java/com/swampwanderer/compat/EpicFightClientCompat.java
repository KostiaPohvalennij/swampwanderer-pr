package com.swampwanderer.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.LivingEntity;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.MathUtils;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.api.utils.math.Vec3f;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Aligns Curio head-slot rendering to Epic Fight's animated Head joint
 * while Epic Fight overrides player rendering in battle mode.
 */
public final class EpicFightClientCompat {
    private EpicFightClientCompat() {}

    public static boolean applyEpicFightHeadTransform(LivingEntity entity, PoseStack poseStack) {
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
}
