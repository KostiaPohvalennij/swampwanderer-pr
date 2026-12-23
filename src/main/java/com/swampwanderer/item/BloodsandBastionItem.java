package com.swampwanderer.item;

import com.swampwanderer.SwampWandererMod;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EnchantmentTags;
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
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * Bloodsand Bastion — heavy two-handed gladiator trident with native Epic Fight spear support.
 */
public class BloodsandBastionItem extends SwordItem {
    private static final ResourceLocation RANGE_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "bloodsand_bastion_range");
    private static final ResourceLocation ARMOR_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "bloodsand_bastion_armor");
    private static final ResourceLocation KB_RES_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "bloodsand_bastion_kb_res");

    public BloodsandBastionItem() {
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
                    new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, Math.max(0.0, wc.bloodsandBastionDamage - 1.0), AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
                )
                .add(
                    Attributes.ATTACK_SPEED,
                    new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, wc.bloodsandBastionAttackSpeed - 4.0, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
                )
                .add(
                    Attributes.ENTITY_INTERACTION_RANGE,
                    new AttributeModifier(RANGE_MOD_ID, wc.bloodsandBastionRange, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
                )
                .add(
                    Attributes.ARMOR,
                    new AttributeModifier(ARMOR_MOD_ID, wc.bloodsandBastionArmor, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
                )
                .add(
                    Attributes.KNOCKBACK_RESISTANCE,
                    new AttributeModifier(KB_RES_MOD_ID, wc.bloodsandBastionKnockbackRes, AttributeModifier.Operation.ADD_VALUE),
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
    public UseAnim getUseAnimation(ItemStack stack) {
        // Matches vanilla Trident so Epic Fight's TridentCapability natively triggers LivingMotions.AIM (BIPED_JAVELIN_AIM)
        return UseAnim.SPEAR;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.swampwanderer.bloodsand_bastion.lore")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("tooltip.swampwanderer.bloodsand_bastion.abilities")
            .withStyle(ChatFormatting.AQUA));
    }
}
