/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.minecraft.ChatFormatting
 *  net.minecraft.core.particles.DustParticleOptions
 *  net.minecraft.core.particles.ParticleOptions
 *  net.minecraft.nbt.CompoundTag
 *  net.minecraft.network.chat.Component
 *  net.minecraft.server.level.ServerLevel
 *  net.minecraft.tags.DamageTypeTags
 *  net.minecraft.world.InteractionHand
 *  net.minecraft.world.entity.Entity
 *  net.minecraft.world.entity.EquipmentSlot
 *  net.minecraft.world.entity.LivingEntity
 *  net.minecraft.world.entity.ai.attributes.AttributeInstance
 *  net.minecraft.world.entity.ai.attributes.Attributes
 *  net.minecraft.world.entity.item.ItemEntity
 *  net.minecraft.world.entity.player.Player
 *  net.minecraft.world.item.ItemStack
 *  net.minecraft.world.level.ItemLike
 *  net.minecraft.world.level.Level
 *  net.neoforged.bus.api.SubscribeEvent
 *  net.neoforged.fml.common.EventBusSubscriber
 *  net.neoforged.fml.common.EventBusSubscriber$Bus
 *  net.neoforged.neoforge.event.entity.EntityJoinLevelEvent
 *  net.neoforged.neoforge.event.entity.item.ItemTossEvent
 *  net.neoforged.neoforge.event.entity.living.LivingDamageEvent$Pre
 *  net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent$Start
 *  net.neoforged.neoforge.event.entity.player.PlayerInteractEvent$RightClickItem
 *  net.neoforged.neoforge.event.tick.EntityTickEvent$Post
 *  net.neoforged.neoforge.event.tick.PlayerTickEvent$Post
 *  org.joml.Vector3f
 */
package com.swampwanderer.event;

import com.swampwanderer.SwampBalance;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.item.TwinBogIronFangsItem;
import com.swampwanderer.item.TwinBogIronFangsOffhandItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.joml.Vector3f;

@EventBusSubscriber(modid = SwampWandererMod.MODID)
public class WeaponEvents {
    private static final String TAG_COMBO_STACKS = "swampwanderer_combo_stacks";
    private static final String TAG_LAST_HIT = "swampwanderer_last_hit";
    private static final DustParticleOptions ROSE_DUST = new DustParticleOptions(new Vector3f(0.56f, 0.26f, 0.35f), 1.0f);
    private static final DustParticleOptions AMBER_DUST = new DustParticleOptions(new Vector3f(0.64f, 0.48f, 0.19f), 1.0f);

    private static boolean holdingFangs(Player player) {
        return player.getMainHandItem().getItem() instanceof TwinBogIronFangsItem;
    }

    private static void sanitizeOffhandCopies(Player player, boolean allowOffhandSlot) {
        if (!allowOffhandSlot && player.getOffhandItem().getItem() instanceof TwinBogIronFangsOffhandItem) {
            player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        for (int i = 0; i < player.getInventory().items.size(); ++i) {
            if (player.getInventory().items.get(i).getItem() instanceof TwinBogIronFangsOffhandItem) {
                player.getInventory().items.set(i, ItemStack.EMPTY);
            }
        }
        if (player.containerMenu != null) {
            if (player.containerMenu.getCarried().getItem() instanceof TwinBogIronFangsOffhandItem) {
                player.containerMenu.setCarried(ItemStack.EMPTY);
            }
            for (Slot slot : player.containerMenu.slots) {
                if (slot.container != player.getInventory() && slot.getItem().getItem() instanceof TwinBogIronFangsOffhandItem) {
                    slot.set(ItemStack.EMPTY);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        CompoundTag data;
        int stacks;
        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        if (WeaponEvents.holdingFangs(player)) {
            ItemStack offhand = player.getOffhandItem();
            if (!(offhand.getItem() instanceof TwinBogIronFangsOffhandItem)) {
                if (!offhand.isEmpty()) {
                    ItemStack copy = offhand.copy();
                    player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                    if (!player.getInventory().add(copy)) {
                        player.drop(copy, false);
                    }
                    player.displayClientMessage(Component.translatable("message.swampwanderer.twin_fangs.two_handed").withStyle(ChatFormatting.RED), true);
                }
                player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack((ItemLike)SwampWandererMod.TWIN_BOG_IRON_FANGS_OFFHAND.get()));
            }
            WeaponEvents.sanitizeOffhandCopies(player, true);
        } else {
            WeaponEvents.sanitizeOffhandCopies(player, false);
        }
        if ((stacks = (data = player.getPersistentData()).getInt(TAG_COMBO_STACKS)) > 0) {
            long lastHit = data.getLong(TAG_LAST_HIT);
            if (player.level().getGameTime() - lastHit > SwampBalance.COMBO_WINDOW_TICKS) {
                data.putInt(TAG_COMBO_STACKS, 0);
            }
        }
    }

    @SubscribeEvent
    public static void onItemToss(ItemTossEvent event) {
        if (event.getEntity().getItem().getItem() instanceof TwinBogIronFangsOffhandItem) {
            event.setCanceled(true);
            event.getEntity().discard();
        }
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        ItemEntity itemEntity;
        Entity entity;
        if (!event.getLevel().isClientSide && (entity = event.getEntity()) instanceof ItemEntity && (itemEntity = (ItemEntity)entity).getItem().getItem() instanceof TwinBogIronFangsOffhandItem) {
            itemEntity.discard();
        }
    }

    @SubscribeEvent
    public static void onRightClickOffhand(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() == InteractionHand.OFF_HAND && WeaponEvents.holdingFangs(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onUseItemStart(LivingEntityUseItemEvent.Start event) {
        Player player;
        LivingEntity livingEntity = event.getEntity();
        if (livingEntity instanceof Player && WeaponEvents.holdingFangs(player = (Player)livingEntity) && event.getItem() == player.getOffhandItem() && !event.getItem().isEmpty()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        LivingEntity entity;
        block7: {
            block6: {
                Entity entity2 = event.getEntity();
                if (!(entity2 instanceof LivingEntity)) break block6;
                entity = (LivingEntity)entity2;
                if (!entity.level().isClientSide) break block7;
            }
            return;
        }
        CompoundTag data = entity.getPersistentData();
        if (data.contains("swampwanderer_armor_shred_expiry")) {
            long expiry = data.getLong("swampwanderer_armor_shred_expiry");
            if (entity.level().getGameTime() >= expiry) {
                AttributeInstance armor = entity.getAttribute(Attributes.ARMOR);
                if (armor != null) {
                    armor.removeModifier(TwinBogIronFangsItem.ARMOR_SHRED_ID);
                }
                data.remove("swampwanderer_armor_shred_expiry");
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        Entity entity = event.getSource().getEntity();
        if (!(entity instanceof Player)) {
            return;
        }
        Player player = (Player)entity;
        if (!WeaponEvents.holdingFangs(player)) {
            return;
        }
        if (event.getSource().is(DamageTypeTags.BYPASSES_ARMOR)
            || event.getSource().is(DamageTypeTags.IS_EXPLOSION)
            || event.getSource().is(DamageTypes.THORNS)) {
            return;
        }
        if (!event.getSource().isDirect() || event.getSource().getDirectEntity() != player) {
            return;
        }
        LivingEntity target = event.getEntity();
        long now = player.level().getGameTime();
        CompoundTag data = player.getPersistentData();
        long lastHit = data.getLong(TAG_LAST_HIT);
        int stacks = data.getInt(TAG_COMBO_STACKS);
        stacks = now - lastHit <= SwampBalance.COMBO_WINDOW_TICKS ? Math.min(SwampBalance.MAX_COMBO_STACKS, stacks + 1) : 1;
        data.putInt(TAG_COMBO_STACKS, stacks);
        data.putLong(TAG_LAST_HIT, now);
        float multiplier = 1.0f + SwampBalance.COMBO_BONUS_PER_STACK * (float)stacks;
        float armorBypassBonus = Math.max(0.5f, (float)target.getArmorValue() * 0.1f);
        event.setNewDamage(event.getOriginalDamage() * multiplier + armorBypassBonus);
        Level level = player.level();
        if (level instanceof ServerLevel) {
            ServerLevel serverLevel = (ServerLevel)level;
            int count = 4 + stacks * 4;
            for (int i = 0; i < count; ++i) {
                double ox = (serverLevel.random.nextDouble() - 0.5) * 1.1;
                double oy = serverLevel.random.nextDouble() * (double)target.getBbHeight() * 0.8 + 0.2;
                double oz = (serverLevel.random.nextDouble() - 0.5) * 1.1;
                serverLevel.sendParticles((ParticleOptions)(i % 2 == 0 ? ROSE_DUST : AMBER_DUST), target.getX() + ox, target.getY() + oy, target.getZ() + oz, 1, 0.0, 0.04, 0.0, 0.02);
            }
        }
        int pct = Math.round(stacks * SwampBalance.COMBO_BONUS_PER_STACK * 100.0f);
        String key = stacks >= SwampBalance.MAX_COMBO_STACKS
            ? "message.swampwanderer.twin_fangs.combo_max"
            : "message.swampwanderer.twin_fangs.combo";
        player.displayClientMessage(
            Component.translatable(key, stacks, pct)
                .withStyle(stacks >= SwampBalance.MAX_COMBO_STACKS ? ChatFormatting.GOLD : ChatFormatting.LIGHT_PURPLE),
            true
        );
    }
}

