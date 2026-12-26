package com.swampwanderer.item;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.combat.BloodsandBastionCombat;
import com.swampwanderer.combat.CoopDownedSystem;
import com.swampwanderer.combat.WeaponAbilitySystem;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlotGroup;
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
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Gladiator Twin Hatchets — Berserker dual-hatchet weapon dropped by the Gladiator miniboss.
 * Right-click activates «Fury Flurry» (5s: +30% attack speed, +15% outgoing dmg, +10% incoming dmg).
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public class GladiatorHatchetsItem extends SwordItem {
    public static final String ABILITY_FURY_FLURRY = "gladiator_hatchets:fury_flurry";
    public static final String TAG_FURY_UNTIL = "swampwanderer_fury_flurry_until";
    private static final ResourceLocation FURY_ATK_SPEED_MOD =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "fury_flurry_attack_speed");

    private static final Tier ARENA_TIER = new Tier() {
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
            return Ingredient.of(Items.IRON_INGOT, Items.GOLD_INGOT);
        }
    };

    private ItemAttributeModifiers cachedModifiers;
    private int cachedConfigVersion = -1;

    public GladiatorHatchetsItem() {
        super(
            ARENA_TIER,
            new Item.Properties()
                .rarity(Rarity.EPIC)
                .stacksTo(1)
                .component(DataComponents.UNBREAKABLE, new Unbreakable(true))
                .attributes(SwordItem.createAttributes(ARENA_TIER, 13, -2.35f))
        );
    }

    private ItemAttributeModifiers getLiveModifiers() {
        int v = WeaponBalanceConfig.getVersion();
        if (this.cachedModifiers == null || this.cachedConfigVersion != v) {
            WeaponBalanceConfig wc = WeaponBalanceConfig.get();
            this.cachedModifiers = ItemAttributeModifiers.builder()
                .add(
                    Attributes.ATTACK_DAMAGE,
                    new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, Math.max(0.0, wc.gladiatorHatchetsDamage - 1.0), AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND
                )
                .add(
                    Attributes.ATTACK_SPEED,
                    new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, wc.gladiatorHatchetsAttackSpeed - 4.0, AttributeModifier.Operation.ADD_VALUE),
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
        if (WeaponAbilitySystem.isOnCooldown(sp, ABILITY_FURY_FLURRY)) {
            return InteractionResultHolder.pass(stack);
        }
        WeaponBalanceConfig wc = WeaponBalanceConfig.get();
        Boolean activated = WeaponAbilitySystem.call(sp, ABILITY_FURY_FLURRY, () -> {
            if (!sp.getAbilities().instabuild && IronsSpellbooksCompat.isLoaded()) {
                if (!WeaponAbilitySystem.tryConsumeMana(sp, ABILITY_FURY_FLURRY, (float) wc.gladiatorHatchetsFuryManaCost)) {
                    sp.displayClientMessage(Component.translatable("message.swampwanderer.gladiator_hatchets.no_mana").withStyle(ChatFormatting.RED), true);
                    return false;
                }
            }
            WeaponAbilitySystem.startCooldown(sp, ABILITY_FURY_FLURRY, wc.gladiatorHatchetsFuryCooldownTicks);
            sp.getCooldowns().addCooldown(this, wc.gladiatorHatchetsFuryCooldownTicks);
            sp.getPersistentData().putLong(TAG_FURY_UNTIL, level.getGameTime() + wc.gladiatorHatchetsFuryDurationTicks);
            AttributeInstance atkSpeed = sp.getAttribute(Attributes.ATTACK_SPEED);
            if (atkSpeed != null) {
                atkSpeed.removeModifier(FURY_ATK_SPEED_MOD);
                atkSpeed.addTransientModifier(new AttributeModifier(
                    FURY_ATK_SPEED_MOD,
                    wc.gladiatorHatchetsFuryAtkSpeedBonusPct,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
                ));
            }
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.FLAME, sp.getX(), sp.getY() + 1.0, sp.getZ(), 20, 0.6, 0.6, 0.6, 0.06);
                sl.sendParticles(ParticleTypes.CRIT, sp.getX(), sp.getY() + 1.0, sp.getZ(), 16, 0.5, 0.5, 0.5, 0.12);
                sl.sendParticles(ParticleTypes.LAVA, sp.getX(), sp.getY() + 0.9, sp.getZ(), 6, 0.4, 0.4, 0.4, 0.04);
            }
            level.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 0.7f, 1.25f);
            return true;
        });
        return Boolean.TRUE.equals(activated) ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.level().isClientSide()) {
            return;
        }
        long until = sp.getPersistentData().getLong(TAG_FURY_UNTIL);
        if (until <= 0L) {
            return;
        }
        long now = sp.level().getGameTime();
        if (now > until) {
            sp.getPersistentData().remove(TAG_FURY_UNTIL);
            AttributeInstance atkSpeed = sp.getAttribute(Attributes.ATTACK_SPEED);
            if (atkSpeed != null) {
                atkSpeed.removeModifier(FURY_ATK_SPEED_MOD);
            }
        } else if (now % 4L == 0L && sp.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.FLAME, sp.getX(), sp.getY() + 0.9, sp.getZ(), 2, 0.35, 0.45, 0.35, 0.02);
            sl.sendParticles(ParticleTypes.CRIT, sp.getX(), sp.getY() + 1.0, sp.getZ(), 1, 0.3, 0.35, 0.3, 0.04);
        }
    }

    @SubscribeEvent
    public static void onFuryDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        long now = event.getEntity().level().getGameTime();
        WeaponBalanceConfig wc = WeaponBalanceConfig.get();
        if (event.getSource().getEntity() instanceof ServerPlayer attacker
            && !WeaponAbilitySystem.isWeaponAbility(event.getSource())) {
            long until = attacker.getPersistentData().getLong(TAG_FURY_UNTIL);
            if (until > 0L && now <= until) {
                event.setNewDamage(event.getNewDamage() * (float) (1.0 + wc.gladiatorHatchetsFuryDamageBonusPct));
            }
        }
        if (event.getEntity() instanceof ServerPlayer victim) {
            long until = victim.getPersistentData().getLong(TAG_FURY_UNTIL);
            if (until > 0L && now <= until) {
                event.setNewDamage(event.getNewDamage() * (float) (1.0 + wc.gladiatorHatchetsFuryIncomingVulnPct));
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.swampwanderer.gladiator_hatchets.dual_wield").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.swampwanderer.gladiator_hatchets.fury_flurry").withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("tooltip.swampwanderer.gladiator_hatchets.fury_risk").withStyle(ChatFormatting.GRAY));
    }
}
