package com.swampwanderer.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * Quen-style protective golden barrier effect; damage absorption and shatter shockwave
 * are handled in ProgressionEvents.
 */
public class QuenShieldEffect extends MobEffect {
    public QuenShieldEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFFFFB830);
    }
}
