package com.swampwanderer.item;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.combat.BloodsandBastionCombat;
import com.swampwanderer.combat.CoopDownedSystem;
import com.swampwanderer.combat.ThreatSystem;
import com.swampwanderer.combat.WeaponAbilitySystem;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlotGroup;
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
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * Shadow Twin Tanto — reverse-grip dual blade dropped by the Shadow Assassin miniboss.
 * Right-click activates «Blind Spot» (smoke aggro drop, short invisibility & speed, +25% ambush hit).
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public class ShadowTantoItem extends SwordItem {
    public static final String ABILITY_BLIND_SPOT = "shadow_tanto:blind_spot";
    public static final String TAG_AMBUSH_UNTIL = "swampwanderer_blind_spot_until";

    private static final Tier TANTO_TIER = new Tier() {
        @Override
        public int getUses() {
            return 1561;
        }

        @Override
        public float getSpeed() {
            return 8.0f;
        }

        @Override
        public float getAttackDamageBonus() {
            return 0.0f;
        }

        @Override
        public TagKey<Block> getIncorrectBlocksForDrops() {
            return BlockTags.INCORRECT_FOR_NETHERITE_TOOL;
        }

        @Override
        public int getEnchantmentValue() {
            return 15;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.of(Items.IRON_INGOT, Items.AMETHYST_SHARD);
        }
    };

    private ItemAttributeModifiers cachedModifiers;
    private int cachedConfigVersion = -1;

    public ShadowTantoItem() {
        super(
            TANTO_TIER,
            new Item.Properties()
                .rarity(Rarity.EPIC)
                .stacksTo(1)
                .component(DataComponents.UNBREAKABLE, new Unbreakable(true))
                .attributes(SwordItem.createAttributes(TANTO_TIER, 11, -1.9f))
        );
    }

    private ItemAttributeModifiers getLiveModifiers() {
        int v = WeaponBalanceConfig.getVersion();
        if (this.cachedModifiers == null || this.cachedConfigVersion != v) {
            WeaponBalanceConfig wc = WeaponBalanceConfig.get();
            this.cachedModifiers = ItemAttributeModifiers.builder()
                .add(
                    Attributes.ATTACK_DAMAGE,
                    new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, Math.max(0.0, wc.shadowTantoDamage - 1.0), AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
                )
                .add(
                    Attributes.ATTACK_SPEED,
                    new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, wc.shadowTantoAttackSpeed - 4.0, AttributeModifier.Operation.ADD_VALUE),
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
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (!(player instanceof ServerPlayer sp)
            || !sp.isAlive()
            || sp.isSpectator()
            || CoopDownedSystem.isDowned(sp.getUUID())
            || BloodsandBastionCombat.isPlayerControlsLocked(sp)) {
            return InteractionResultHolder.pass(stack);
        }
        if (WeaponAbilitySystem.isOnCooldown(sp, ABILITY_BLIND_SPOT)) {
            return InteractionResultHolder.pass(stack);
        }
        WeaponBalanceConfig wc = WeaponBalanceConfig.get();
        Boolean activated = WeaponAbilitySystem.call(sp, ABILITY_BLIND_SPOT, () -> {
            if (!sp.getAbilities().instabuild && IronsSpellbooksCompat.isLoaded()) {
                if (!WeaponAbilitySystem.tryConsumeMana(sp, ABILITY_BLIND_SPOT, (float) wc.shadowTantoBlindSpotManaCost)) {
                    sp.displayClientMessage(Component.translatable("message.swampwanderer.shadow_tanto.no_mana").withStyle(ChatFormatting.RED), true);
                    return false;
                }
            }
            WeaponAbilitySystem.startCooldown(sp, ABILITY_BLIND_SPOT, wc.shadowTantoBlindSpotCooldownTicks);
            sp.getCooldowns().addCooldown(this, wc.shadowTantoBlindSpotCooldownTicks);
            ThreatSystem.clearPlayerThreat(sp, 24.0);
            WeaponAbilitySystem.applyEffect(sp, sp, ABILITY_BLIND_SPOT,
                new MobEffectInstance(MobEffects.INVISIBILITY, wc.shadowTantoSmokeDurationTicks, 0, false, false, true));
            WeaponAbilitySystem.applyEffect(sp, sp, ABILITY_BLIND_SPOT,
                new MobEffectInstance(MobEffects.MOVEMENT_SPEED, wc.shadowTantoSpeedDurationTicks, 1, false, true, true));
            sp.getPersistentData().putLong(TAG_AMBUSH_UNTIL, level.getGameTime() + wc.shadowTantoAmbushWindowTicks);
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.LARGE_SMOKE, sp.getX(), sp.getY() + 0.9, sp.getZ(), 24, 0.7, 0.6, 0.7, 0.03);
                sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, sp.getX(), sp.getY() + 0.8, sp.getZ(), 10, 0.5, 0.5, 0.5, 0.02);
                sl.sendParticles(ParticleTypes.PORTAL, sp.getX(), sp.getY() + 1.0, sp.getZ(), 18, 0.6, 0.6, 0.6, 0.4);
            }
            level.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.75f, 0.65f);
            level.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.45f, 1.35f);
            return true;
        });
        return Boolean.TRUE.equals(activated) ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
    }

    @SubscribeEvent
    public static void onAmbushHit(LivingDamageEvent.Pre event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide()) {
            return;
        }
        if (WeaponAbilitySystem.isWeaponAbility(event.getSource())) {
            return;
        }
        boolean holdingTanto = sp.getMainHandItem().getItem() instanceof ShadowTantoItem
            || sp.getOffhandItem().getItem() instanceof ShadowTantoItem;
        if (!holdingTanto) {
            return;
        }
        long until = sp.getPersistentData().getLong(TAG_AMBUSH_UNTIL);
        if (until <= 0L) {
            return;
        }
        if (sp.level().getGameTime() > until) {
            sp.getPersistentData().remove(TAG_AMBUSH_UNTIL);
            return;
        }
        sp.getPersistentData().remove(TAG_AMBUSH_UNTIL);
        sp.removeEffect(MobEffects.INVISIBILITY);
        float mult = 1.0f + (float) WeaponBalanceConfig.get().shadowTantoAmbushBonusPct;
        event.setNewDamage(event.getNewDamage() * mult);
        var target = event.getEntity();
        if (sp.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.WITCH, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 14, 0.35, 0.35, 0.35, 0.1);
            sl.sendParticles(ParticleTypes.SMOKE, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 10, 0.3, 0.3, 0.3, 0.04);
        }
        sp.level().playSound(null, target.getX(), target.getY(), target.getZ(),
            SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.95f, 1.25f);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.swampwanderer.shadow_tanto.dual_wield").withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.translatable("tooltip.swampwanderer.shadow_tanto.blind_spot").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.swampwanderer.shadow_tanto.ambush").withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
