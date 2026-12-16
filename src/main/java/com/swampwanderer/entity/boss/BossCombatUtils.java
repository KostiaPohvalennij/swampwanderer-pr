package com.swampwanderer.entity.boss;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

public final class BossCombatUtils {
    private BossCombatUtils() {
    }

    public static void applyClampedKnockback(LivingEntity target, double originX, double originZ, double strength) {
        double clamped = Math.max(0.8, Math.min(1.4, strength));
        double dx = originX - target.getX();
        double dz = originZ - target.getZ();
        if (dx * dx + dz * dz < 1.0E-4) {
            dx = 1.0;
            dz = 0.0;
        }
        target.knockback(clamped, dx, dz);
        Vec3 vel = target.getDeltaMovement();
        double horiz = Math.hypot(vel.x, vel.z);
        double vx = vel.x;
        double vz = vel.z;
        if (horiz > 1.5) {
            double scale = 1.5 / horiz;
            vx *= scale;
            vz *= scale;
        }
        double vy = Math.min(vel.y, 0.65);
        target.setDeltaMovement(vx, vy, vz);
        target.hurtMarked = true;
    }

    public static Vec3 clampTurnDirection(Vec3 currentDir, Vec3 targetDir, double maxAngleRad, double minDot) {
        double dot = Mth.clamp(currentDir.dot(targetDir), -1.0, 1.0);
        if (dot < minDot) {
            return null;
        }
        double angle = Math.acos(dot);
        if (angle < 1.0E-4) {
            return currentDir;
        }
        double t = Math.min(1.0, maxAngleRad / angle);
        double sinAngle = Math.sin(angle);
        if (sinAngle < 1.0E-4) {
            return currentDir.lerp(targetDir, t).normalize();
        }
        double w0 = Math.sin((1.0 - t) * angle) / sinAngle;
        double w1 = Math.sin(t * angle) / sinAngle;
        return currentDir.scale(w0).add(targetDir.scale(w1)).normalize();
    }

    public static Vec3 steerSoftHoming(Vec3 velocity, Vec3 pos, LivingEntity target, int tickCount, int maxHomingTicks, double maxTurnRad) {
        if (target == null || !target.isAlive() || tickCount > maxHomingTicks) {
            return null;
        }
        double speed = velocity.length();
        if (speed < 1.0E-4) {
            return null;
        }
        Vec3 toTarget = target.getBoundingBox().getCenter().subtract(pos);
        double distSqr = toTarget.lengthSqr();
        if (distSqr < 1.0E-4) {
            return null;
        }
        Vec3 curDir = velocity.scale(1.0 / speed);
        Vec3 targetDir = toTarget.scale(1.0 / Math.sqrt(distSqr));
        Vec3 steeredDir = clampTurnDirection(curDir, targetDir, maxTurnRad, 0.64278761);
        return steeredDir != null ? steeredDir.scale(speed) : null;
    }

    public static Vec3 predictTargetPos(LivingEntity target, Vec3 origin, double projectileSpeed, double leadFactor) {
        Vec3 center = target.getBoundingBox().getCenter();
        double dist = origin.distanceTo(center);
        double travelTime = dist / Math.max(0.5, projectileSpeed);
        return center.add(target.getDeltaMovement().scale(leadFactor * travelTime));
    }

    public static boolean isFireOrFireSpellDamage(DamageSource source) {
        if (source.is(DamageTypeTags.IS_FIRE)) {
            return true;
        }
        Optional<?> optKey = source.typeHolder().unwrapKey();
        if (optKey.isPresent()) {
            ResourceLocation loc = ((ResourceKey<?>) optKey.get()).location();
            if ("irons_spellbooks".equals(loc.getNamespace())) {
                String path = loc.getPath();
                if ("fire_magic".equals(path) || path.contains("fire") || path.contains("flame") || path.contains("magma") || path.contains("scorch")) {
                    return true;
                }
            }
        }
        String msgId = source.getMsgId();
        return msgId != null && (msgId.contains("fire_magic") || msgId.contains("irons_spellbooks.fire"));
    }

    public static boolean isMobileCastAbility(String ability) {
        return ability.equals("attack_root_lash")
            || ability.equals("attack_toxic_spit")
            || ability.equals("attack_toxic_spit_left")
            || ability.equals("attack_petal_nova")
            || ability.equals("attack_sakura_bloom")
            || ability.equals("attack_explosive_bud");
    }

    public static Vec3 getHorizontalForward(LivingEntity self, LivingEntity target) {
        if (target != null) {
            Vec3 delta = target.position().subtract(self.position());
            Vec3 flat = new Vec3(delta.x, 0.0, delta.z);
            if (flat.lengthSqr() > 1.0E-4) {
                return flat.normalize();
            }
        }
        float rad = self.yBodyRot * ((float) Math.PI / 180.0f);
        return new Vec3(-Math.sin(rad), 0.0, Math.cos(rad));
    }
}
