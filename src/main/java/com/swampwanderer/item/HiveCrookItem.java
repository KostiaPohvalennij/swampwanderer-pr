package com.swampwanderer.item;

import com.swampwanderer.SwampWandererMod;
import io.redspace.ironsspellbooks.item.weapons.StaffItem;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.level.Level;

/**
 * The Hive-Crook — Bee Queen's druid staff with Iron's Spellbooks casting,
 * Honey Blessing passive regeneration, and Bee Venom melee poison.
 */
public class HiveCrookItem extends StaffItem {
    private static final ResourceLocation ISS_NATURE_POWER =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "nature_spell_power");
    private static final ResourceLocation ISS_SPELL_POWER =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "spell_power");
    private static final ResourceLocation ISS_MAX_MANA =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana");
    private static final ResourceLocation ISS_MANA_REGEN =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "mana_regen");
    private static final ResourceLocation ISS_COOLDOWN_REDUCTION =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "cooldown_reduction");

    private static final ResourceLocation NATURE_POWER_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "hive_crook_nature_power");
    private static final ResourceLocation SPELL_POWER_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "hive_crook_spell_power");
    private static final ResourceLocation MAX_MANA_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "hive_crook_max_mana");
    private static final ResourceLocation MANA_REGEN_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "hive_crook_mana_regen");
    private static final ResourceLocation CDR_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "hive_crook_cdr");

    public HiveCrookItem() {
        super(new Item.Properties()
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
            ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder()
                .add(
                    Attributes.ATTACK_DAMAGE,
                    new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, Math.max(0.0, wc.hiveCrookDamage - 1.0), AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
                )
                .add(
                    Attributes.ATTACK_SPEED,
                    new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, wc.hiveCrookAttackSpeed - 4.0, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
                );
            if (wc.hiveCrookNatureSpellPower > 0.0) {
                BuiltInRegistries.ATTRIBUTE.getHolder(ISS_NATURE_POWER).ifPresent(attr ->
                    builder.add(
                        attr,
                        new AttributeModifier(NATURE_POWER_MOD_ID, wc.hiveCrookNatureSpellPower, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                        EquipmentSlotGroup.MAINHAND
                    )
                );
            }
            if (wc.hiveCrookSpellPower > 0.0) {
                BuiltInRegistries.ATTRIBUTE.getHolder(ISS_SPELL_POWER).ifPresent(attr ->
                    builder.add(
                        attr,
                        new AttributeModifier(SPELL_POWER_MOD_ID, wc.hiveCrookSpellPower, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                        EquipmentSlotGroup.MAINHAND
                    )
                );
            }
            if (wc.hiveCrookMaxMana > 0.0) {
                BuiltInRegistries.ATTRIBUTE.getHolder(ISS_MAX_MANA).ifPresent(attr ->
                    builder.add(
                        attr,
                        new AttributeModifier(MAX_MANA_MOD_ID, wc.hiveCrookMaxMana, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND
                    )
                );
            }
            if (wc.hiveCrookManaRegen > 0.0) {
                BuiltInRegistries.ATTRIBUTE.getHolder(ISS_MANA_REGEN).ifPresent(attr ->
                    builder.add(
                        attr,
                        new AttributeModifier(MANA_REGEN_MOD_ID, wc.hiveCrookManaRegen, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                        EquipmentSlotGroup.MAINHAND
                    )
                );
            }
            if (wc.hiveCrookCooldownReduction > 0.0) {
                BuiltInRegistries.ATTRIBUTE.getHolder(ISS_COOLDOWN_REDUCTION).ifPresent(attr ->
                    builder.add(
                        attr,
                        new AttributeModifier(CDR_MOD_ID, wc.hiveCrookCooldownReduction, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                        EquipmentSlotGroup.MAINHAND
                    )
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
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (!level.isClientSide && entity instanceof LivingEntity living) {
            if ((isSelected || living.getOffhandItem() == stack)
                && living.tickCount % 40 == 0
                && living.getHealth() < living.getMaxHealth()) {
                living.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, true, false, true));
            }
        }
        super.inventoryTick(stack, level, entity, slotId, isSelected);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!target.level().isClientSide) {
            target.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 1));
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public boolean isDamageable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.swampwanderer.hive_crook.lore")
            .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.swampwanderer.hive_crook.passive")
            .withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.literal("M4: Коло заклинань • M5: Каст")
            .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("Blessing of Life • Healing Circle • Fortify • Firefly Swarm")
            .withStyle(ChatFormatting.GREEN));
    }
}
