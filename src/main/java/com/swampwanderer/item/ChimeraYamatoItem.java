package com.swampwanderer.item;

import com.swampwanderer.SwampWandererMod;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Chimera Rider's Yamato — two-handed lightning odachi-katana with native Epic Fight uchigatana support.
 */
public class ChimeraYamatoItem extends SwordItem {
    private static final ResourceLocation RANGE_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "chimera_yamato_range");

    public ChimeraYamatoItem() {
        super(Tiers.NETHERITE, new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.EPIC)
            .component(DataComponents.UNBREAKABLE, new Unbreakable(true)));
    }

    private ItemAttributeModifiers cachedModifiers;
    private int cachedConfigVersion = -1;

    private ItemAttributeModifiers getLiveModifiers() {
        int v = WeaponBalanceConfig.getVersion();
        if (this.cachedModifiers == null || this.cachedConfigVersion != v) {
            WeaponBalanceConfig wc = WeaponBalanceConfig.get();
            this.cachedModifiers = ItemAttributeModifiers.builder()
                .add(
                    Attributes.ATTACK_DAMAGE,
                    new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, Math.max(0.0, wc.chimeraYamatoDamage - 1.0), AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
                )
                .add(
                    Attributes.ATTACK_SPEED,
                    new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, wc.chimeraYamatoAttackSpeed - 4.0, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
                )
                .add(
                    Attributes.ENTITY_INTERACTION_RANGE,
                    new AttributeModifier(RANGE_MOD_ID, wc.chimeraYamatoRange, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
                )
                .build();
            this.cachedConfigVersion = v;
        }
        return this.cachedModifiers;
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        return getLiveModifiers();
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return getLiveModifiers();
    }

    @Override
    public boolean isDamageable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return super.supportsEnchantment(stack, enchantment)
            || enchantment.is(EnchantmentTags.IN_ENCHANTING_TABLE)
            || enchantment.is(Enchantments.SHARPNESS)
            || enchantment.is(Enchantments.SMITE)
            || enchantment.is(Enchantments.BANE_OF_ARTHROPODS)
            || enchantment.is(Enchantments.FIRE_ASPECT)
            || enchantment.is(Enchantments.LOOTING)
            || enchantment.is(Enchantments.SWEEPING_EDGE)
            || enchantment.is(Enchantments.KNOCKBACK)
            || enchantment.is(Enchantments.UNBREAKING)
            || enchantment.is(Enchantments.MENDING)
            || enchantment.is(Enchantments.VANISHING_CURSE);
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return true;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!target.level().isClientSide && target.level() instanceof ServerLevel serverLevel) {
            int prevInvuln = target.invulnerableTime;
            target.invulnerableTime = 0;
            target.hurt(target.damageSources().lightningBolt(), (float) WeaponBalanceConfig.get().chimeraYamatoLightningDamage);
            target.invulnerableTime = prevInvuln;

            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1));
            serverLevel.sendParticles(
                ParticleTypes.ELECTRIC_SPARK,
                target.getX(),
                target.getY() + target.getBbHeight() * 0.55,
                target.getZ(),
                8,
                0.35, 0.45, 0.35,
                0.18
            );
            serverLevel.playSound(
                null,
                target.getX(), target.getY(), target.getZ(),
                SoundEvents.TRIDENT_THUNDER.value(),
                SoundSource.PLAYERS,
                0.30f,
                1.9f
            );
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (isSelected && level.isClientSide && entity instanceof LivingEntity holder && (holder.tickCount % 4 == 0)) {
            if (net.neoforged.fml.ModList.get().isLoaded("epicfight") && ClientSheathCheck.isSheathed(holder)) {
                return;
            }
            Vec3 look = holder.getLookAngle();
            Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
            if (right.lengthSqr() > 1.0E-4) {
                right = right.normalize();
            }
            var rng = holder.getRandom();
            Vec3 pos = holder.getEyePosition()
                .add(look.scale(0.65 + rng.nextDouble() * 0.85))
                .add(right.scale(0.28 + (rng.nextDouble() - 0.5) * 0.18))
                .add(0.0, -0.35 + (rng.nextDouble() - 0.5) * 0.35, 0.0);
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y, pos.z, 0.0, 0.02, 0.0);
        }
    }

    // Isolated so dedicated servers never load client renderer / Epic Fight classes.
    private static final class ClientSheathCheck {
        private static boolean isSheathed(LivingEntity holder) {
            return com.swampwanderer.client.RenderChimeraYamato.isLivingSheathed(holder);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.swampwanderer.chimera_yamato.lore")
            .withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("tooltip.swampwanderer.chimera_yamato.lightning")
            .withStyle(ChatFormatting.BLUE));
    }
}
