package com.swampwanderer.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * Basic Witcher-style Quen ward for mages: absorbs a single incoming hit completely
 * and renders custom body-hugging golden arcs and particles around the player.
 */
public class MageQuenWardEffect extends MobEffect {
    public MageQuenWardEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFFF2B736);
    }
}
