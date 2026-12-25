package com.swampwanderer.combat;

import net.minecraft.world.damagesource.DamageSource;

/**
 * Unmistakable marker wrapper for damage dealt by a weapon ability.
 * Preserves the exact underlying DamageType, directEntity, causingEntity, and sourcePosition
 * so armor/magic/knockback/death messages behave identically while allowing class systems
 * to distinguish weapon-ability damage from normal melee hits and Iron's Spellbooks spells.
 */
public final class WeaponAbilityDamageSource extends DamageSource {
    private final String abilityId;

    public WeaponAbilityDamageSource(DamageSource base, String abilityId) {
        super(base.typeHolder(), base.getDirectEntity(), base.getEntity(), base.sourcePositionRaw());
        this.abilityId = abilityId;
    }

    public String getAbilityId() {
        return abilityId;
    }
}
