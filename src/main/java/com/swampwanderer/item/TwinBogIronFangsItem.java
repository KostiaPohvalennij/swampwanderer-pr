/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.ChatFormatting
 *  net.minecraft.core.Holder
 *  net.minecraft.network.chat.Component
 *  net.minecraft.resources.ResourceLocation
 *  net.minecraft.tags.BlockTags
 *  net.minecraft.tags.EnchantmentTags
 *  net.minecraft.tags.TagKey
 *  net.minecraft.world.effect.MobEffectInstance
 *  net.minecraft.world.effect.MobEffects
 *  net.minecraft.world.entity.Entity
 *  net.minecraft.world.entity.EquipmentSlot
 *  net.minecraft.world.entity.LivingEntity
 *  net.minecraft.world.entity.ai.attributes.AttributeInstance
 *  net.minecraft.world.entity.ai.attributes.AttributeModifier
 *  net.minecraft.world.entity.ai.attributes.AttributeModifier$Operation
 *  net.minecraft.world.entity.ai.attributes.Attributes
 *  net.minecraft.world.entity.player.Player
 *  net.minecraft.world.item.Item$Properties
 *  net.minecraft.world.item.Item$TooltipContext
 *  net.minecraft.world.item.ItemStack
 *  net.minecraft.world.item.Items
 *  net.minecraft.world.item.Rarity
 *  net.minecraft.world.item.SwordItem
 *  net.minecraft.world.item.Tier
 *  net.minecraft.world.item.TooltipFlag
 *  net.minecraft.world.item.crafting.Ingredient
 *  net.minecraft.world.item.enchantment.Enchantment
 *  net.minecraft.world.item.enchantment.Enchantments
 *  net.minecraft.world.level.ItemLike
 *  net.minecraft.world.level.Level
 *  net.minecraft.world.level.block.Block
 *  software.bernie.geckolib.animatable.GeoAnimatable
 *  software.bernie.geckolib.animatable.GeoItem
 *  software.bernie.geckolib.animatable.instance.AnimatableInstanceCache
 *  software.bernie.geckolib.animation.AnimatableManager$ControllerRegistrar
 *  software.bernie.geckolib.util.GeckoLibUtil
 */
package com.swampwanderer.item;

import com.swampwanderer.compat.EpicFightCompat;
import com.swampwanderer.entity.VineFangProjectileEntity;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.UseAnim;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

public class TwinBogIronFangsItem
extends SwordItem
implements GeoItem {
    public static final String ABILITY_VINE_FANG = "twin_fangs:vine_fang";
    public static final String ABILITY_ARMOR_SHRED = "twin_fangs:armor_shred";
    public static final ResourceLocation ARMOR_SHRED_ID = ResourceLocation.fromNamespaceAndPath((String)"swampwanderer", (String)"armor_shred");
    public static final String TAG_SHRED_EXPIRY = "swampwanderer_armor_shred_expiry";
    private static final Tier BOG_IRON_TIER = new Tier(){

        public int getUses() {
            return 1561;
        }

        public float getSpeed() {
            return 8.0f;
        }

        public float getAttackDamageBonus() {
            return 0.0f;
        }

        public TagKey<Block> getIncorrectBlocksForDrops() {
            return BlockTags.INCORRECT_FOR_NETHERITE_TOOL;
        }

        public int getEnchantmentValue() {
            return 15;
        }

        public Ingredient getRepairIngredient() {
            return Ingredient.of((ItemLike[])new ItemLike[]{Items.IRON_INGOT, Items.NETHERITE_SCRAP});
        }
    };
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache((GeoAnimatable)this);

    public TwinBogIronFangsItem() {
        super(BOG_IRON_TIER, new Item.Properties().rarity(Rarity.EPIC).stacksTo(1)
            .component(DataComponents.UNBREAKABLE, new Unbreakable(true))
            .attributes(SwordItem.createAttributes((Tier)BOG_IRON_TIER, (int)5, (float)-2.0f)));
    }

    private net.minecraft.world.item.component.ItemAttributeModifiers cachedModifiers;
    private int cachedConfigVersion = -1;

    private net.minecraft.world.item.component.ItemAttributeModifiers getLiveModifiers() {
        int v = WeaponBalanceConfig.getVersion();
        if (this.cachedModifiers == null || this.cachedConfigVersion != v) {
            WeaponBalanceConfig wc = WeaponBalanceConfig.get();
            this.cachedModifiers = net.minecraft.world.item.component.ItemAttributeModifiers.builder()
                .add(
                    Attributes.ATTACK_DAMAGE,
                    new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, Math.max(0.0, wc.twinFangsDamage - 1.0), AttributeModifier.Operation.ADD_VALUE),
                    net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND
                )
                .add(
                    Attributes.ATTACK_SPEED,
                    new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, wc.twinFangsAttackSpeed - 4.0, AttributeModifier.Operation.ADD_VALUE),
                    net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND
                )
                .build();
            this.cachedConfigVersion = v;
        }
        return this.cachedModifiers;
    }

    @Override
    public net.minecraft.world.item.component.ItemAttributeModifiers getDefaultAttributeModifiers() {
        return getLiveModifiers();
    }

    @Override
    public net.minecraft.world.item.component.ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return getLiveModifiers();
    }

    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return super.supportsEnchantment(stack, enchantment) || enchantment.is(Enchantments.SHARPNESS) || enchantment.is(Enchantments.SMITE) || enchantment.is(Enchantments.BANE_OF_ARTHROPODS) || enchantment.is(Enchantments.FIRE_ASPECT) || enchantment.is(Enchantments.LOOTING) || enchantment.is(Enchantments.SWEEPING_EDGE) || enchantment.is(Enchantments.KNOCKBACK) || enchantment.is(Enchantments.UNBREAKING) || enchantment.is(Enchantments.MENDING) || enchantment.is(Enchantments.VANISHING_CURSE);
    }

    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return true;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !player.isAlive() || player.isSpectator()) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide && (com.swampwanderer.combat.CoopDownedSystem.isDowned(player.getUUID())
                || com.swampwanderer.combat.BloodsandBastionCombat.isPlayerControlsLocked(player)
                || com.swampwanderer.combat.GrabCombatSystem.isGrabbed(player))) {
            return InteractionResultHolder.pass(stack);
        }

        // If already tethered to a block/mob, holding right-click again pauses pull and enters hang/swing mode.
        VineFangProjectileEntity activeAnchored = null;
        for (VineFangProjectileEntity p : level.getEntitiesOfClass(
                VineFangProjectileEntity.class, player.getBoundingBox().inflate(48.0))) {
            if (p.getOwnerId() == player.getId()
                && (p.getState() == VineFangProjectileEntity.STATE_ANCHORED_BLOCK
                    || p.getState() == VineFangProjectileEntity.STATE_PULLING_MOB)) {
                activeAnchored = p;
                break;
            }
        }
        if (activeAnchored != null) {
            player.startUsingItem(hand);
            if (!level.isClientSide) {
                float curDist = (float) Mth.clamp(player.getEyePosition().distanceTo(activeAnchored.getAnchorPos()), 2.5, 26.0);
                activeAnchored.setRopeLength(curDist);
            }
            return InteractionResultHolder.consume(stack);
        }

        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }

        player.startUsingItem(hand);
        boolean useLeftHand = player.getPersistentData().getBoolean("swampwanderer_next_fang_left");
        player.getPersistentData().putBoolean("swampwanderer_next_fang_left", !useLeftHand);

        if (!level.isClientSide) {
            for (VineFangProjectileEntity existing : level.getEntitiesOfClass(
                    VineFangProjectileEntity.class, player.getBoundingBox().inflate(48.0),
                    p -> p.getOwnerId() == player.getId())) {
                existing.discardWithoutAnimReset();
            }
            VineFangProjectileEntity proj = VineFangProjectileEntity.create(level, player, useLeftHand, player.getLookAngle());
            com.swampwanderer.combat.WeaponAbilitySystem.run(player, ABILITY_VINE_FANG, () -> {
                com.swampwanderer.combat.WeaponAbilitySystem.tagEntity(proj, ABILITY_VINE_FANG);
                level.addFreshEntity(proj);
            });
            if (player instanceof ServerPlayer sp && net.neoforged.fml.ModList.get().isLoaded("epicfight")) {
                EpicFightCompat.playFangThrowAnimation(sp, useLeftHand);
            }
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 0.85f, useLeftHand ? 1.25f : 1.1f);
            player.getCooldowns().addCooldown(this, 6);
        }
        return InteractionResultHolder.consume(stack);
    }

    public static void applyArmorShredHit(LivingEntity target, LivingEntity attacker) {
        if (target == null || target.level().isClientSide) {
            return;
        }
        double shredPct = Math.max(0.01, Math.min(0.90, WeaponBalanceConfig.get().twinFangsArmorShredPct));
        AttributeInstance armorAttr = target.getAttribute(Attributes.ARMOR);
        if (armorAttr != null) {
            armorAttr.removeModifier(ARMOR_SHRED_ID);
            armorAttr.addTransientModifier(new AttributeModifier(ARMOR_SHRED_ID, -shredPct, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            target.getPersistentData().putLong(TAG_SHRED_EXPIRY, target.level().getGameTime() + 60L);
            com.swampwanderer.event.WeaponEvents.markArmorShredded(target.getUUID());
        }
        float armorBypassBonus = Math.max(0.5f, (float) (target.getArmorValue() * shredPct));
        Player playerAttacker = attacker instanceof Player p ? p : null;
        var src = attacker != null ? target.damageSources().indirectMagic(attacker, attacker) : target.damageSources().magic();
        com.swampwanderer.combat.WeaponAbilitySystem.dealDamage(
            playerAttacker, target, ABILITY_ARMOR_SHRED, src, armorBypassBonus
        );
        com.swampwanderer.combat.WeaponAbilitySystem.applyEffect(
            playerAttacker, target, ABILITY_ARMOR_SHRED, new MobEffectInstance(MobEffects.POISON, 80, 0)
        );
    }

    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        applyArmorShredHit(target, attacker);
        return super.hurtEnemy(stack, target, attacker);
    }

    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        Player player;
        super.inventoryTick(stack, level, entity, slotId, isSelected);
        if (!level.isClientSide && entity instanceof Player && (player = (Player)entity).getOffhandItem() == stack) {
            player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
    }

    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.swampwanderer.twin_bog_iron_fangs.dual_wield").withStyle(ChatFormatting.DARK_RED));
        tooltip.add(Component.translatable("tooltip.swampwanderer.twin_bog_iron_fangs.armor_shred").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.swampwanderer.twin_bog_iron_fangs.combo").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tooltip.swampwanderer.twin_bog_iron_fangs.crit").withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("tooltip.swampwanderer.twin_bog_iron_fangs.root_ability").withStyle(ChatFormatting.DARK_GREEN));
        tooltip.add(Component.translatable("tooltip.swampwanderer.twin_bog_iron_fangs.vine_grapple").withStyle(ChatFormatting.GREEN));
    }

    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
