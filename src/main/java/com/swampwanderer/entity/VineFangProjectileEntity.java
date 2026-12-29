package com.swampwanderer.entity;

import com.swampwanderer.SwampWandererMod;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Thrown Twin Bog-Iron Fang tethered to the player by a swamp vine.
 * Supports pulling to blocks/mobs, poisoning hit mobs, and Spider-Man pendulum swinging while holding Shift.
 */
public class VineFangProjectileEntity extends Entity {
    public static final byte STATE_FLYING = 0;
    public static final byte STATE_ANCHORED_BLOCK = 1;
    public static final byte STATE_PULLING_MOB = 2;
    public static final byte STATE_RETURNING = 3;

    private static final double MAX_RANGE = 26.0;
    private static final double FLIGHT_SPEED = 2.4;

    private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
            SynchedEntityData.defineId(VineFangProjectileEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_LEFT_HAND =
            SynchedEntityData.defineId(VineFangProjectileEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> DATA_STATE =
            SynchedEntityData.defineId(VineFangProjectileEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Vector3f> DATA_ANCHOR =
            SynchedEntityData.defineId(VineFangProjectileEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> DATA_ROPE_LENGTH =
            SynchedEntityData.defineId(VineFangProjectileEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_HIT_ENTITY_ID =
            SynchedEntityData.defineId(VineFangProjectileEntity.class, EntityDataSerializers.INT);

    public static float clientSteerX = 0.0f;
    public static float clientSteerZ = 0.0f;

    private UUID ownerUuid;
    private int activePullTicks = 0;
    private boolean suppressAnimReset = false;

    public void discardWithoutAnimReset() {
        this.suppressAnimReset = true;
        this.discard();
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        if (!this.level().isClientSide && !this.suppressAnimReset) {
            if (getOwnerPlayer() instanceof ServerPlayer sp && net.neoforged.fml.ModList.get().isLoaded("epicfight")) {
                EfAnimBridge.stopFangThrow(sp);
            }
        }
    }

    private static final class EfAnimBridge {
        static void stopFangThrow(ServerPlayer sp) {
            com.swampwanderer.compat.EpicFightCompat.stopFangThrowAnimation(sp);
        }
    }

    public VineFangProjectileEntity(EntityType<? extends VineFangProjectileEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static VineFangProjectileEntity create(Level level, Player owner, boolean leftHand, Vec3 lookDir) {
        VineFangProjectileEntity proj = new VineFangProjectileEntity(SwampWandererMod.VINE_FANG.get(), level);
        proj.ownerUuid = owner.getUUID();
        proj.setOwnerId(owner.getId());
        proj.setLeftHand(leftHand);
        proj.setState(STATE_FLYING);

        Vec3 rightVec = lookDir.cross(new Vec3(0.0, 1.0, 0.0));
        if (rightVec.lengthSqr() < 1.0E-4) {
            rightVec = new Vec3(1.0, 0.0, 0.0);
        } else {
            rightVec = rightVec.normalize();
        }
        double sideOffset = leftHand ? -0.35 : 0.35;
        Vec3 startPos = owner.getEyePosition().add(rightVec.scale(sideOffset)).add(lookDir.scale(0.5));
        proj.setPos(startPos);
        proj.setDeltaMovement(lookDir.normalize().scale(FLIGHT_SPEED));
        proj.updateRotationFromVec(lookDir);
        return proj;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_OWNER_ID, -1);
        builder.define(DATA_LEFT_HAND, false);
        builder.define(DATA_STATE, STATE_FLYING);
        builder.define(DATA_ANCHOR, new Vector3f());
        builder.define(DATA_ROPE_LENGTH, 8.0f);
        builder.define(DATA_HIT_ENTITY_ID, -1);
    }

    public int getOwnerId() {
        return this.entityData.get(DATA_OWNER_ID);
    }

    public void setOwnerId(int id) {
        this.entityData.set(DATA_OWNER_ID, id);
    }

    public boolean isLeftHand() {
        return this.entityData.get(DATA_LEFT_HAND);
    }

    public void setLeftHand(boolean left) {
        this.entityData.set(DATA_LEFT_HAND, left);
    }

    public byte getState() {
        return this.entityData.get(DATA_STATE);
    }

    public void setState(byte state) {
        this.entityData.set(DATA_STATE, state);
    }

    public Vec3 getAnchorPos() {
        Vector3f v = this.entityData.get(DATA_ANCHOR);
        return new Vec3(v.x, v.y, v.z);
    }

    public void setAnchorPos(Vec3 pos) {
        this.entityData.set(DATA_ANCHOR, new Vector3f((float) pos.x, (float) pos.y, (float) pos.z));
    }

    public float getRopeLength() {
        return this.entityData.get(DATA_ROPE_LENGTH);
    }

    public void setRopeLength(float len) {
        this.entityData.set(DATA_ROPE_LENGTH, len);
    }

    public Player getOwnerPlayer() {
        Entity e = this.level().getEntity(getOwnerId());
        if (e instanceof Player p) {
            return p;
        }
        if (this.ownerUuid != null) {
            Player byUuid = this.level().getPlayerByUUID(this.ownerUuid);
            if (byUuid != null) {
                if (!this.level().isClientSide && getOwnerId() != byUuid.getId()) {
                    setOwnerId(byUuid.getId());
                }
                return byUuid;
            }
        }
        return null;
    }

    private void updateRotationFromVec(Vec3 vec) {
        double horiz = Math.sqrt(vec.x * vec.x + vec.z * vec.z);
        this.setYRot((float) (Mth.atan2(vec.x, vec.z) * (180.0 / Math.PI)));
        this.setXRot((float) (Mth.atan2(vec.y, horiz) * (180.0 / Math.PI)));
        this.yRotO = this.getYRot();
        this.xRotO = this.getXRot();
    }

    @Override
    public void tick() {
        super.tick();
        Player owner = getOwnerPlayer();
        if (owner == null || !owner.isAlive() || owner.isRemoved()) {
            if (!this.level().isClientSide) {
                this.discard();
            }
            return;
        }

        byte state = getState();
        if (state == STATE_FLYING) {
            tickFlying(owner);
        } else if (state == STATE_ANCHORED_BLOCK) {
            tickAnchoredBlock(owner);
        } else if (state == STATE_PULLING_MOB) {
            tickPullingMob(owner);
        } else if (state == STATE_RETURNING) {
            tickReturning(owner);
        }
    }

    private void tickFlying(Player owner) {
        Vec3 curPos = this.position();
        Vec3 vel = this.getDeltaMovement();
        Vec3 nextPos = curPos.add(vel);

        if (!this.level().isClientSide) {
            if (com.swampwanderer.block.LocationBarrierBlock.crossesBarrier(this.level(), curPos.x, curPos.z, nextPos.x, nextPos.z)) {
                setState(STATE_RETURNING);
                return;
            }
            EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                this.level(), this, curPos, nextPos,
                this.getBoundingBox().expandTowards(vel).inflate(0.65),
                e -> e instanceof LivingEntity le
                    && le.isAlive()
                    && e != owner
                    && !e.isSpectator()
                    && !(le instanceof Player p && p.isCreative())
                    && !(owner instanceof ServerPlayer sp && com.swampwanderer.classes.ClassAllyHelper.isAlly(sp, le))
            );

            if (entityHit != null && entityHit.getEntity() instanceof LivingEntity target) {
                onHitMob(owner, target, entityHit.getLocation());
                return;
            }

            BlockHitResult blockHit = this.level().clip(new ClipContext(
                curPos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
            ));
            if (blockHit.getType() != HitResult.Type.MISS) {
                onHitBlock(owner, blockHit.getLocation());
                return;
            }

            if (curPos.distanceTo(owner.getEyePosition()) > MAX_RANGE || this.tickCount > 24) {
                setState(STATE_RETURNING);
                return;
            }
        }

        this.setPos(nextPos);
        updateRotationFromVec(vel);
    }

    private void onHitMob(Player owner, LivingEntity target, Vec3 hitPos) {
        com.swampwanderer.combat.WeaponAbilitySystem.dealDamage(
            owner, target, com.swampwanderer.item.TwinBogIronFangsItem.ABILITY_VINE_FANG,
            this.damageSources().mobProjectile(this, owner), 6.0f
        );
        com.swampwanderer.combat.WeaponAbilitySystem.applyEffect(
            owner, target, com.swampwanderer.item.TwinBogIronFangsItem.ABILITY_VINE_FANG,
            new MobEffectInstance(MobEffects.POISON, 100, 1)
        );
        this.level().playSound(null, hitPos.x, hitPos.y, hitPos.z, SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 1.0f, 1.15f);
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.ITEM_SLIME, hitPos.x, hitPos.y, hitPos.z, 10, 0.25, 0.25, 0.25, 0.08);
        }
        this.entityData.set(DATA_HIT_ENTITY_ID, target.getId());
        Vec3 anchor = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
        setAnchorPos(anchor);
        this.setPos(anchor);
        setState(STATE_PULLING_MOB);
        this.activePullTicks = 0;
    }

    private void onHitBlock(Player owner, Vec3 hitPos) {
        this.level().playSound(null, hitPos.x, hitPos.y, hitPos.z, SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 1.0f, 1.1f);
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.COMPOSTER, hitPos.x, hitPos.y, hitPos.z, 8, 0.2, 0.2, 0.2, 0.05);
        }
        setAnchorPos(hitPos);
        this.setPos(hitPos);
        float dist = (float) Mth.clamp(owner.getEyePosition().distanceTo(hitPos), 2.5, MAX_RANGE);
        setRopeLength(dist);
        setState(STATE_ANCHORED_BLOCK);
        this.activePullTicks = 0;
    }

    private void tickAnchoredBlock(Player owner) {
        Vec3 anchor = getAnchorPos();
        this.setPos(anchor);
        this.activePullTicks++;
        owner.fallDistance = 0.0f;

        boolean isLocal = this.level().isClientSide && owner.isLocalPlayer();
        boolean isServer = !this.level().isClientSide;
        if (!isLocal && !isServer) {
            return;
        }

        if (owner.isUsingItem()) {
            // Grappling hook / Spider-Man swing mode while Right-Click is held.
            // Server must NOT overwrite player deltaMovement with hurtMarked=true during swing,
            // otherwise it wipes out client-side WASD steering every tick.
            if (isServer) {
                double dist = owner.position().add(0.0, 1.0, 0.0).distanceTo(anchor);
                if (dist > MAX_RANGE + 6.0 || this.activePullTicks > 20 * 25) {
                    this.discard();
                }
                return;
            }

            float ropeLen = Math.max(2.5f, getRopeLength());
            Vec3 pivot = owner.position().add(0.0, 1.0, 0.0);
            Vec3 fromAnchor = pivot.subtract(anchor);
            double dist = fromAnchor.length();
            Vec3 vel = owner.getDeltaMovement();

            // Compensate vanilla 0.91 horizontal air drag while swinging in mid-air
            if (!owner.onGround()) {
                vel = new Vec3(vel.x * 1.06, vel.y, vel.z * 1.06);
            }

            // Tangential WASD steering while swinging (raw client keys, bypassing 0.2x item-use slowdown)
            Vec3 look = owner.getLookAngle();
            Vec3 flatFwd = new Vec3(look.x, 0.0, look.z);
            if (flatFwd.lengthSqr() > 1.0E-4) {
                flatFwd = flatFwd.normalize();
                Vec3 flatRight = new Vec3(-flatFwd.z, 0.0, flatFwd.x);
                double steerX = clientSteerX;
                double steerZ = clientSteerZ;
                if (Math.abs(steerX) > 0.05 || Math.abs(steerZ) > 0.05) {
                    Vec3 steer = flatFwd.scale(steerZ * 0.11).add(flatRight.scale(-steerX * 0.11));
                    vel = vel.add(steer);
                    if (owner.onGround() && dist > ropeLen * 0.65) {
                        vel = new Vec3(vel.x, Math.max(vel.y, 0.12), vel.z);
                    }
                }
            }

            if (dist > ropeLen && dist > 1.0E-4) {
                Vec3 radialOut = fromAnchor.scale(1.0 / dist);
                double outwardSpeed = vel.dot(radialOut);
                if (outwardSpeed > 0.0) {
                    vel = vel.subtract(radialOut.scale(outwardSpeed));
                }
                double excess = Math.min(2.5, dist - ropeLen);
                vel = vel.subtract(radialOut.scale(excess * 0.22));
                vel = vel.scale(0.994);
            }

            // Cap horizontal swing speed to keep control smooth
            double hSq = vel.x * vel.x + vel.z * vel.z;
            if (hSq > 1.45 * 1.45) {
                double scale = 1.45 / Math.sqrt(hSq);
                vel = new Vec3(vel.x * scale, vel.y, vel.z * scale);
            }

            // Gentle hang / swing kick if nearly stationary and no WASD pressed
            if (vel.horizontalDistanceSqr() < 0.0015 && Math.abs(vel.y) < 0.04
                && Math.abs(clientSteerX) < 0.05 && Math.abs(clientSteerZ) < 0.05) {
                Vec3 lookH = new Vec3(look.x, 0.0, look.z);
                if (lookH.lengthSqr() > 1.0E-4) {
                    vel = vel.add(lookH.normalize().scale(0.025));
                }
            }
            owner.setDeltaMovement(vel);
            return;
        }

        Vec3 ownerCenter = owner.position().add(0.0, 0.8, 0.0);
        Vec3 toAnchor = anchor.subtract(ownerCenter);
        double dist = toAnchor.length();
        if (dist <= 2.3 || this.activePullTicks > 26) {
            if (anchor.y >= owner.getY() - 0.5) {
                Vec3 cur = owner.getDeltaMovement();
                owner.setDeltaMovement(cur.x * 0.55, Math.max(cur.y, 0.45), cur.z * 0.55);
                owner.hurtMarked = true;
            }
            if (isServer) {
                this.discard();
            }
            return;
        }

        Vec3 pullVel = toAnchor.normalize().scale(Math.min(1.55, Math.max(0.75, dist * 0.35)));
        owner.setDeltaMovement(pullVel);
        owner.hurtMarked = true;
    }

    private void tickPullingMob(Player owner) {
        this.activePullTicks++;
        owner.fallDistance = 0.0f;

        Entity target = this.level().getEntity(this.entityData.get(DATA_HIT_ENTITY_ID));
        Vec3 anchor = target instanceof LivingEntity le && le.isAlive()
            ? le.position().add(0.0, le.getBbHeight() * 0.55, 0.0)
            : getAnchorPos();
        if (!this.level().isClientSide) {
            setAnchorPos(anchor);
        }
        this.setPos(anchor);

        boolean isLocal = this.level().isClientSide && owner.isLocalPlayer();
        boolean isServer = !this.level().isClientSide;
        if (!isLocal && !isServer) {
            return;
        }

        double maxHoldDist = MAX_RANGE + 6.0;
        boolean invalidTarget = !(target instanceof LivingEntity aliveTarget && aliveTarget.isAlive())
            || target.level() != owner.level()
            || com.swampwanderer.block.LocationBarrierBlock.crossesBarrier(this.level(), owner.getX(), owner.getZ(), anchor.x, anchor.z);
        if (invalidTarget || this.activePullTicks > 20 * 12 || owner.distanceToSqr(anchor) > maxHoldDist * maxHoldDist) {
            if (isServer) {
                this.discard();
            }
            return;
        }

        if (owner.isUsingItem()) {
            // Hold to stay anchored near the mob
            owner.setDeltaMovement(owner.getDeltaMovement().scale(0.92));
            owner.hurtMarked = true;
            return;
        }

        Vec3 ownerCenter = owner.position().add(0.0, 0.8, 0.0);
        Vec3 toAnchor = anchor.subtract(ownerCenter);
        double dist = toAnchor.length();
        if (dist <= 2.4 || this.activePullTicks > 20 || target == null || !target.isAlive()) {
            Vec3 cur = owner.getDeltaMovement();
            owner.setDeltaMovement(cur.x * 0.45, Math.max(cur.y, 0.25), cur.z * 0.45);
            owner.hurtMarked = true;
            if (isServer) {
                this.discard();
            }
            return;
        }

        Vec3 pullVel = toAnchor.normalize().scale(Math.min(1.65, Math.max(0.85, dist * 0.4)));
        owner.setDeltaMovement(pullVel);
        owner.hurtMarked = true;
    }

    private void tickReturning(Player owner) {
        Vec3 handPos = owner.getEyePosition().add(0.0, -0.35, 0.0);
        Vec3 toOwner = handPos.subtract(this.position());
        double dist = toOwner.length();
        if (dist <= 1.5 || this.tickCount > 45) {
            if (!this.level().isClientSide) {
                this.discard();
            }
            return;
        }
        Vec3 step = toOwner.normalize().scale(2.8);
        this.setPos(this.position().add(step));
        updateRotationFromVec(step.scale(-1.0));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("OwnerUUID")) this.ownerUuid = tag.getUUID("OwnerUUID");
        if (tag.contains("OwnerId")) setOwnerId(tag.getInt("OwnerId"));
        if (tag.contains("LeftHand")) setLeftHand(tag.getBoolean("LeftHand"));
        if (tag.contains("State")) setState(tag.getByte("State"));
        if (tag.contains("RopeLen")) setRopeLength(tag.getFloat("RopeLen"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.ownerUuid != null) tag.putUUID("OwnerUUID", this.ownerUuid);
        tag.putInt("OwnerId", getOwnerId());
        tag.putBoolean("LeftHand", isLeftHand());
        tag.putByte("State", getState());
        tag.putFloat("RopeLen", getRopeLength());
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 16384.0;
    }
}
