package com.swampwanderer.entity;

import com.swampwanderer.SwampWandererMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Stationary high-HP target dummy for testing damage, crits, and combos.
 * Uses a virtual HP pool because vanilla Attributes.MAX_HEALTH is capped at 1024.
 */
public class TestDummyEntity extends PathfinderMob {
    private static final String TAG_VIRTUAL_HP = "VirtualHp";
    private static final String TAG_DUMMY_ARMOR = "DummyArmor";
    private static final String TAG_LOCKED_YAW = "LockedYaw";
    private static final double[] ARMOR_TIERS = {0.0, 20.0, 50.0};
    private float virtualHp = -1.0f;
    private double dummyArmor = 0.0;
    private float lockedYaw = Float.NaN;

    public TestDummyEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setCustomNameVisible(true);
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes(double maxHp) {
        return PathfinderMob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, Math.min(1000.0, maxHp))
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
            .add(Attributes.MOVEMENT_SPEED, 0.0)
            .add(Attributes.ARMOR, 0.0);
    }

    public float getTargetMaxHp() {
        EntityType<?> type = this.getType();
        if (type == SwampWandererMod.TEST_DUMMY_3000.get()) {
            return 3000.0f;
        }
        if (type == SwampWandererMod.TEST_DUMMY_2000.get()) {
            return 2000.0f;
        }
        return 1000.0f;
    }

    public double getDummyArmor() {
        return this.dummyArmor;
    }

    public void setDummyArmor(double armor) {
        this.dummyArmor = Math.max(0.0, Math.min(100.0, armor));
        var inst = this.getAttribute(Attributes.ARMOR);
        if (inst != null) {
            inst.setBaseValue(this.dummyArmor);
        }
        updateHpLabel();
    }

    public double cycleDummyArmor() {
        double next = ARMOR_TIERS[0];
        for (int i = 0; i < ARMOR_TIERS.length; i++) {
            if (Math.abs(this.dummyArmor - ARMOR_TIERS[i]) < 0.5) {
                next = ARMOR_TIERS[(i + 1) % ARMOR_TIERS.length];
                break;
            }
        }
        setDummyArmor(next);
        return next;
    }

    private void ensureInitialized() {
        if (this.virtualHp < 0.0f) {
            this.virtualHp = this.getTargetMaxHp();
        }
    }

    @Override
    protected void registerGoals() {
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (Float.isNaN(this.lockedYaw)) {
            this.lockedYaw = this.getYRot();
        }
        lockOrientation();
        if (!this.level().isClientSide) {
            ensureInitialized();
            syncRealHealthToVirtual();
            updateHpLabel();
        }
    }

    @Override
    protected void actuallyHurt(DamageSource source, float damageAmount) {
        if (this.isInvulnerableTo(source)) {
            return;
        }
        ensureInitialized();
        float realMax = this.getMaxHealth();
        float actualTaken;
        if (damageAmount < realMax - 1.0f) {
            this.setHealth(realMax);
            super.actuallyHurt(source, damageAmount);
            actualTaken = Math.max(0.0f, realMax - this.getHealth());
        } else {
            // Single hit >= 1000: let NeoForge damage hooks run safely, then record full hit.
            this.setHealth(realMax);
            super.actuallyHurt(source, 0.0f);
            actualTaken = Math.max(0.0f, damageAmount);
        }
        // Immortal training dummy: restore HP immediately after recording damage/procs
        this.virtualHp = this.getTargetMaxHp();
        this.setHealth(realMax);
        updateHpLabel();
        if (!this.level().isClientSide && actualTaken > 0.0f) {
            com.swampwanderer.combat.DummyDamageMeter.recordHit(this, source, actualTaken);
        }
    }

    @Override
    public void die(DamageSource source) {
        // Immortal dummy never dies
    }

    @Override
    public boolean isDeadOrDying() {
        return false;
    }

    @Override
    public void heal(float healAmount) {
        if (healAmount <= 0.0f || this.level().isClientSide) {
            return;
        }
        ensureInitialized();
        float targetMax = this.getTargetMaxHp();
        this.virtualHp = Math.min(targetMax, this.virtualHp + healAmount);
        syncRealHealthToVirtual();
        updateHpLabel();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return super.mobInteract(player, hand);
        }
        if (!this.level().isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) {
            if (player.isShiftKeyDown() && player.isCreative()) {
                this.discard();
                sp.displayClientMessage(Component.translatable("message.swampwanderer.dummy.removed"), true);
                return InteractionResult.SUCCESS;
            }
            if (player.isShiftKeyDown()) {
                this.virtualHp = this.getTargetMaxHp();
                this.setHealth(this.getMaxHealth());
                updateHpLabel();
                com.swampwanderer.combat.DummyDamageMeter.resetForPlayer(sp, this, true);
                return InteractionResult.SUCCESS;
            }
            net.minecraft.world.item.ItemStack held = player.getMainHandItem();
            if (held.isEmpty()
                || held.getItem() instanceof net.minecraft.world.item.ArmorItem
                || held.getItem() instanceof net.minecraft.world.item.ShieldItem
                || held.is(net.minecraft.world.item.Items.IRON_INGOT)) {
                double armor = cycleDummyArmor();
                sp.displayClientMessage(Component.translatable("message.swampwanderer.dummy.armor_set", Math.round(armor)), true);
                return InteractionResult.SUCCESS;
            }
            com.swampwanderer.combat.DummyDamageMeter.resetForPlayer(sp, this, false);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!this.level().isClientSide) {
            com.swampwanderer.combat.DummyDamageMeter.onDummyRemoved(this);
        }
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        ensureInitialized();
        tag.putFloat(TAG_VIRTUAL_HP, this.virtualHp);
        tag.putDouble(TAG_DUMMY_ARMOR, this.dummyArmor);
        if (!Float.isNaN(this.lockedYaw)) {
            tag.putFloat(TAG_LOCKED_YAW, this.lockedYaw);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(TAG_VIRTUAL_HP)) {
            this.virtualHp = Math.max(0.0f, Math.min(this.getTargetMaxHp(), tag.getFloat(TAG_VIRTUAL_HP)));
        } else {
            this.virtualHp = this.getTargetMaxHp();
        }
        if (tag.contains(TAG_DUMMY_ARMOR)) {
            this.dummyArmor = Math.max(0.0, Math.min(100.0, tag.getDouble(TAG_DUMMY_ARMOR)));
        } else {
            this.dummyArmor = 0.0;
        }
        if (tag.contains(TAG_LOCKED_YAW)) {
            this.lockedYaw = tag.getFloat(TAG_LOCKED_YAW);
        } else {
            this.lockedYaw = this.getYRot();
        }
        lockOrientation();
        if (!this.level().isClientSide) {
            var inst = this.getAttribute(Attributes.ARMOR);
            if (inst != null) {
                inst.setBaseValue(this.dummyArmor);
            }
            syncRealHealthToVirtual();
            updateHpLabel();
        }
    }

    private void lockOrientation() {
        float yaw = Float.isNaN(this.lockedYaw) ? 0.0f : this.lockedYaw;
        this.setYRot(yaw);
        this.yRotO = yaw;
        this.setXRot(0.0f);
        this.xRotO = 0.0f;
        this.setYHeadRot(yaw);
        this.yHeadRotO = yaw;
        this.yBodyRot = yaw;
        this.yBodyRotO = yaw;
    }

    @Override
    public void aiStep() {
        double ox = this.getX();
        double oy = this.getY();
        double oz = this.getZ();
        if (Float.isNaN(this.lockedYaw)) {
            this.lockedYaw = this.getYRot();
        }
        super.aiStep();
        // Absolute immobility & zero rotation while still ticking status effects/DoTs/hurt flash
        this.setPos(ox, oy, oz);
        this.setDeltaMovement(Vec3.ZERO);
        this.setNoGravity(true);
        lockOrientation();
    }

    @Override
    public void travel(Vec3 travelVector) {
        this.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public void knockback(double strength, double x, double z) {
        // Ignore all knockback
    }

    @Override
    public void push(double x, double y, double z) {
        // Ignore external pushes
    }

    @Override
    public void push(Entity entity) {
        // Ignore entity collisions
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    private void syncRealHealthToVirtual() {
        float targetMax = this.getTargetMaxHp();
        float ratio = Math.max(0.0f, Math.min(1.0f, this.virtualHp / targetMax));
        if (this.virtualHp > 0.0f) {
            this.setHealth(Math.max(1.0f, ratio * this.getMaxHealth()));
        }
    }

    private void updateHpLabel() {
        ensureInitialized();
        int cur = Math.max(0, Math.round(this.virtualHp));
        int max = Math.round(this.getTargetMaxHp());
        if (this.dummyArmor > 0.5) {
            this.setCustomName(Component.translatable("entity.swampwanderer.test_dummy.label_armor", cur, max, Math.round(this.dummyArmor)));
        } else {
            this.setCustomName(Component.translatable("entity.swampwanderer.test_dummy.label_plain", cur, max));
        }
    }
}
