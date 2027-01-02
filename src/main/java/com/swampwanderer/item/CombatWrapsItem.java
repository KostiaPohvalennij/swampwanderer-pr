package com.swampwanderer.item;

import com.swampwanderer.SwampWandererMod;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Unbreakable;

/**
 * Late-game Monk weapon ("Бойові обмотки").
 * Tagged in #swampwanderer:monk_weapons and #swampwanderer:class_weapons/monk.
 * Uses Epic Fight fist capability. Zero client imports — safe on dedicated server.
 */
public class CombatWrapsItem extends Item {
    private static final ResourceLocation MAX_FAITH_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "combat_wraps_max_faith");

    private ItemAttributeModifiers cachedModifiers;
    private int cachedConfigVersion = -1;

    public CombatWrapsItem() {
        super(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.EPIC)
            .component(DataComponents.UNBREAKABLE, new Unbreakable(true)));
    }

    private ItemAttributeModifiers getLiveModifiers() {
        int v = WeaponBalanceConfig.getVersion();
        if (this.cachedModifiers == null || this.cachedConfigVersion != v) {
            WeaponBalanceConfig wc = WeaponBalanceConfig.get();
            ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder()
                .add(
                    Attributes.ATTACK_DAMAGE,
                    new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, Math.max(0.0, wc.combatWrapsDamage - 1.0), AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
                )
                .add(
                    SwampWandererMod.MAX_FAITH,
                    new AttributeModifier(MAX_FAITH_MOD_ID, wc.combatWrapsMaxFaith, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
                );
            if (Math.abs(wc.combatWrapsAttackSpeed - 4.0) > 1.0e-4) {
                builder.add(
                    Attributes.ATTACK_SPEED,
                    new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, wc.combatWrapsAttackSpeed - 4.0, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
                );
            }
            this.cachedModifiers = builder.build();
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
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        WeaponBalanceConfig wc = WeaponBalanceConfig.get();
        int genPct = (int) Math.round(wc.combatWrapsFaithGenBonusPct * 100.0);
        int maxFaith = (int) Math.round(wc.combatWrapsMaxFaith);
        tooltip.add(Component.translatable("tooltip.swampwanderer.combat_wraps.class").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.swampwanderer.combat_wraps.max_faith", maxFaith).withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("tooltip.swampwanderer.combat_wraps.faith_gen", genPct).withStyle(ChatFormatting.GREEN));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
