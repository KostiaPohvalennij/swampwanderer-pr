package com.swampwanderer.item;

import com.swampwanderer.classes.ClassCombatCoreHandler;
import com.swampwanderer.combat.CombatCoreConfig;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

/**
 * Dark Souls-style rechargeable Estus Flask in 3 upgrade tiers:
 * - Tier 1: 15% max HP, 3 charges
 * - Tier 2: 24% max HP, 3 charges
 * - Tier 3: 33% max HP, 3 charges
 * After spending all 3 charges, the flask goes on a 2-minute (2400 ticks) cooldown
 * and automatically refills to 3/3 once the cooldown expires.
 */
public class EstusFlaskItem extends Item {
    public static final int MAX_CHARGES = 3;
    public static final int RECHARGE_COOLDOWN_TICKS = 2400; // 2 minutes
    private static final String TAG_CHARGES = "sw_flask_charges";

    public enum Tier {
        T1(1, 0.15, Rarity.UNCOMMON),
        T2(2, 0.24, Rarity.RARE),
        T3(3, 0.33, Rarity.EPIC);

        public final int level;
        public final double healRatio;
        public final Rarity rarity;

        Tier(int level, double healRatio, Rarity rarity) {
            this.level = level;
            this.healRatio = healRatio;
            this.rarity = rarity;
        }

        public int healPercent() {
            return (int) Math.round(healRatio * 100.0);
        }
    }

    private final Tier tier;

    public EstusFlaskItem(Tier tier) {
        super(new Properties().stacksTo(1).rarity(tier.rarity));
        this.tier = tier;
    }

    public Tier getTier() {
        return tier;
    }

    public static int getCharges(ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null) {
            return MAX_CHARGES;
        }
        CompoundTag tag = cd.copyTag();
        return tag.contains(TAG_CHARGES) ? Mth.clamp(tag.getInt(TAG_CHARGES), 0, MAX_CHARGES) : MAX_CHARGES;
    }

    public static void setCharges(ItemStack stack, int charges) {
        int clamped = Mth.clamp(charges, 0, MAX_CHARGES);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(TAG_CHARGES, clamped));
    }

    private void tryAutoRefill(ItemStack stack, Player player) {
        if (getCharges(stack) <= 0 && !player.getCooldowns().isOnCooldown(this)) {
            setCharges(stack, MAX_CHARGES);
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (!level.isClientSide && entity instanceof Player player) {
            tryAutoRefill(stack, player);
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        tryAutoRefill(stack, player);
        if (getCharges(stack) <= 0 || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!(entity instanceof Player player)) {
            return stack;
        }
        if (!level.isClientSide) {
            tryAutoRefill(stack, player);
            int cur = getCharges(stack);
            if (cur <= 0) {
                return stack;
            }
            float healAmount = (float) (player.getMaxHealth() * tier.healRatio);
            if (player instanceof ServerPlayer sp) {
                ClassCombatCoreHandler.markHealingPotionUsed(sp);
            }
            player.heal(healAmount);

            if (level instanceof ServerLevel sl) {
                sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.35f, 1.45f);
                sl.sendParticles(ParticleTypes.FLAME,
                    player.getX(), player.getY() + 1.0, player.getZ(), 10, 0.3, 0.45, 0.3, 0.03);
                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    player.getX(), player.getY() + 1.1, player.getZ(), 6, 0.35, 0.4, 0.35, 0.04);
            }

            if (!player.getAbilities().instabuild) {
                int next = cur - 1;
                setCharges(stack, next);
                if (next <= 0) {
                    player.getCooldowns().addCooldown(this, RECHARGE_COOLDOWN_TICKS);
                }
            }
        }
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return Math.max(6, CombatCoreConfig.get().healingPotionDrinkTicks);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public SoundEvent getDrinkingSound() {
        return SoundEvents.GENERIC_DRINK;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0f * getCharges(stack) / (float) MAX_CHARGES);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return getCharges(stack) > 0 ? 0xFFF2A629 : 0xFF6B4E2A;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int cur = getCharges(stack);
        tooltip.add(Component.translatable("tooltip.swampwanderer.estus.heal", tier.healPercent())
            .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.swampwanderer.estus.charges", cur, MAX_CHARGES)
            .withStyle(cur > 0 ? ChatFormatting.YELLOW : ChatFormatting.RED));
        tooltip.add(Component.translatable("tooltip.swampwanderer.estus.cooldown")
            .withStyle(ChatFormatting.GRAY));
    }
}
