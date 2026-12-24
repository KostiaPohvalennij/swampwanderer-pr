package com.swampwanderer.mixin;

import com.swampwanderer.classes.ClassCombatCoreHandler;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies role- and school-scoped class spell power multipliers (e.g. Elemental Mage
 * +20% elemental attacking spell power, -10% non-attacking spell power debuff).
 * Safe on dedicated server (zero client imports).
 */
@Mixin(value = AbstractSpell.class, remap = false)
public abstract class SpellPowerClassMixin {

    @Inject(method = "getSpellPower", at = @At("RETURN"), cancellable = true)
    private void swampwanderer$applyClassSpellPower(int spellLevel, Entity sourceEntity, CallbackInfoReturnable<Float> cir) {
        if (!(sourceEntity instanceof Player player)) {
            return;
        }
        AbstractSpell self = (AbstractSpell) (Object) this;
        String schoolPath = (self.getSchoolType() != null && self.getSchoolType().getId() != null)
            ? self.getSchoolType().getId().getPath()
            : null;
        float mult = ClassCombatCoreHandler.getSpellPowerClassMultiplier(player, self.getSpellResource(), schoolPath);
        if (Math.abs(mult - 1.0f) > 1.0E-4f) {
            cir.setReturnValue(cir.getReturnValue() * mult);
        }
    }

    @Inject(method = "getEntityPowerMultiplier", at = @At("RETURN"), cancellable = true)
    private void swampwanderer$applyClassEntityPowerMultiplier(LivingEntity entity, CallbackInfoReturnable<Float> cir) {
        if (!(entity instanceof Player player)) {
            return;
        }
        AbstractSpell self = (AbstractSpell) (Object) this;
        String schoolPath = (self.getSchoolType() != null && self.getSchoolType().getId() != null)
            ? self.getSchoolType().getId().getPath()
            : null;
        float mult = ClassCombatCoreHandler.getSpellPowerClassMultiplier(player, self.getSpellResource(), schoolPath);
        if (Math.abs(mult - 1.0f) > 1.0E-4f) {
            cir.setReturnValue(cir.getReturnValue() * mult);
        }
    }
}
