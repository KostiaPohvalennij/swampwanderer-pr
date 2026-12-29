/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.mojang.brigadier.CommandDispatcher
 *  com.mojang.brigadier.builder.LiteralArgumentBuilder
 *  net.minecraft.ChatFormatting
 *  net.minecraft.commands.CommandSourceStack
 *  net.minecraft.commands.Commands
 *  net.minecraft.core.BlockPos
 *  net.minecraft.core.BlockPos$MutableBlockPos
 *  net.minecraft.core.Holder
 *  net.minecraft.core.Holder$Reference
 *  net.minecraft.core.HolderLookup$RegistryLookup
 *  net.minecraft.core.Position
 *  net.minecraft.core.component.DataComponents
 *  net.minecraft.core.registries.Registries
 *  net.minecraft.nbt.CompoundTag
 *  net.minecraft.network.chat.ClickEvent
 *  net.minecraft.network.chat.ClickEvent$Action
 *  net.minecraft.network.chat.Component
 *  net.minecraft.network.chat.MutableComponent
 *  net.minecraft.network.chat.Style
 *  net.minecraft.server.level.ServerLevel
 *  net.minecraft.server.level.ServerPlayer
 *  net.minecraft.world.entity.AreaEffectCloud
 *  net.minecraft.world.entity.Entity
 *  net.minecraft.world.entity.EntityType
 *  net.minecraft.world.entity.EquipmentSlot
 *  net.minecraft.world.item.Item
 *  net.minecraft.world.item.ItemStack
 *  net.minecraft.world.item.Items
 *  net.minecraft.world.item.component.Unbreakable
 *  net.minecraft.world.item.enchantment.Enchantment
 *  net.minecraft.world.item.enchantment.Enchantments
 *  net.minecraft.world.level.ItemLike
 *  net.minecraft.world.level.Level
 *  net.minecraft.world.level.block.Blocks
 *  net.minecraft.world.level.block.StandingSignBlock
 *  net.minecraft.world.level.block.entity.BlockEntity
 *  net.minecraft.world.level.block.entity.SignBlockEntity
 *  net.minecraft.world.level.block.entity.SignText
 *  net.minecraft.world.level.block.state.BlockState
 *  net.minecraft.world.level.block.state.properties.Property
 *  net.minecraft.world.phys.AABB
 */
package com.swampwanderer.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.entity.ExplosiveBudEntity;
import com.swampwanderer.entity.ForgottenSwampWandererEntity;
import com.swampwanderer.entity.PetalProjectileEntity;
import com.swampwanderer.entity.RootLashProjectileEntity;
import com.swampwanderer.entity.SinkingMireZoneEntity;
import com.swampwanderer.entity.ToxicGlobEntity;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Position;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;

public class BossArenaCommand {
    private static final String TAG_ARENA_X = "swampwanderer_arena_x";
    private static final String TAG_ARENA_Y = "swampwanderer_arena_y";
    private static final String TAG_ARENA_Z = "swampwanderer_arena_z";

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal((String)"bossarena").requires(src -> src.hasPermission(2))).executes(ctx -> BossArenaCommand.generateArena((CommandSourceStack)ctx.getSource()))).then(Commands.literal((String)"spawn").executes(ctx -> BossArenaCommand.spawnBoss((CommandSourceStack)ctx.getSource())))).then(Commands.literal((String)"clear").executes(ctx -> BossArenaCommand.clearArena((CommandSourceStack)ctx.getSource())))).then(Commands.literal((String)"kit").executes(ctx -> BossArenaCommand.giveKit((CommandSourceStack)ctx.getSource()))));
    }

    private static int generateArena(CommandSourceStack source) {
        int[][] pillars;
        ServerLevel level = source.getLevel();
        BlockPos center = BlockPos.containing((Position)source.getPosition());
        int cx = center.getX();
        int floorY = Math.max(level.getMinBuildHeight() + 2, Math.min(level.getMaxBuildHeight() - 42, center.getY() - 1));
        int cz = center.getZ();
        Entity entity = source.getEntity();
        if (entity instanceof ServerPlayer) {
            ServerPlayer player = (ServerPlayer)entity;
            CompoundTag data = player.getPersistentData();
            data.putInt(TAG_ARENA_X, cx);
            data.putInt(TAG_ARENA_Y, floorY);
            data.putInt(TAG_ARENA_Z, cz);
        }
        int radius = 64;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int[][] pools = new int[][]{{24, 14}, {-24, -14}, {14, -24}, {-14, 24}};
        for (int dx = -radius; dx <= radius; ++dx) {
            for (int dz = -radius; dz <= radius; ++dz) {
                double distSq = dx * dx + dz * dz;
                if (distSq > (double)(radius * radius)) continue;
                int x = cx + dx;
                int z = cz + dz;
                for (int dy = 1; dy <= 40; ++dy) {
                    pos.set(x, floorY + dy, z);
                    if (level.getBlockState((BlockPos)pos).isAir()) continue;
                    level.setBlock((BlockPos)pos, Blocks.AIR.defaultBlockState(), 2);
                }
                pos.set(x, floorY - 1, z);
                level.setBlock((BlockPos)pos, Blocks.DEEPSLATE.defaultBlockState(), 2);
                boolean inPool = false;
                for (int[] p : pools) {
                    int px = dx - p[0];
                    int pz = dz - p[1];
                    if (px * px + pz * pz > 9) continue;
                    inPool = true;
                    break;
                }
                pos.set(x, floorY, z);
                if (inPool && distSq < 3600.0) {
                    level.setBlock((BlockPos)pos, Blocks.WATER.defaultBlockState(), 2);
                } else if (Math.floorMod(dx, 10) == 0 && Math.floorMod(dz, 10) == 0) {
                    level.setBlock(pos.below(), Blocks.SHROOMLIGHT.defaultBlockState(), 2);
                    level.setBlock((BlockPos)pos, (Math.abs(dx + dz) % 20 == 0 ? Blocks.GREEN_STAINED_GLASS : Blocks.BROWN_STAINED_GLASS).defaultBlockState(), 2);
                } else {
                    int hash = Math.abs(x * 31 + z * 17) % 10;
                    BlockState floorBlock = switch (hash) {
                        case 0, 1, 2 -> Blocks.MUD_BRICKS.defaultBlockState();
                        case 3, 4, 5 -> Blocks.PACKED_MUD.defaultBlockState();
                        case 6, 7 -> Blocks.MOSSY_COBBLESTONE.defaultBlockState();
                        default -> Blocks.ROOTED_DIRT.defaultBlockState();
                    };
                    level.setBlock((BlockPos)pos, floorBlock, 2);
                }
                if (!(distSq >= 3844.0)) continue;
                for (int dy = 1; dy <= 12; ++dy) {
                    pos.set(x, floorY + dy, z);
                    int h = Math.abs(x * 13 + dy * 7 + z * 19) % 6;
                    BlockState wall = h < 2 ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState() : (h < 4 ? Blocks.COBBLED_DEEPSLATE.defaultBlockState() : Blocks.CRACKED_STONE_BRICKS.defaultBlockState());
                    level.setBlock((BlockPos)pos, wall, 2);
                }
                if (distSq >= 3969.0 && Math.floorMod(dx + dz, 4) == 0) {
                    pos.set(x, floorY + 13, z);
                    level.setBlock((BlockPos)pos, Blocks.MANGROVE_ROOTS.defaultBlockState(), 2);
                    continue;
                }
                if (!(distSq < 3969.0) || Math.floorMod(dx + dz, 6) != 0) continue;
                pos.set(x, floorY + 13, z);
                level.setBlock((BlockPos)pos, Blocks.LANTERN.defaultBlockState(), 2);
            }
        }
        for (int[] pil : pillars = new int[][]{{16, 16}, {-16, 16}, {16, -16}, {-16, -16}}) {
            int px = cx + pil[0];
            int pz = cz + pil[1];
            for (int ox = -1; ox <= 1; ++ox) {
                for (int oz = -1; oz <= 1; ++oz) {
                    for (int dy = 1; dy <= 5; ++dy) {
                        pos.set(px + ox, floorY + dy, pz + oz);
                        BlockState b = dy == 5 ? Blocks.STONE_BRICK_SLAB.defaultBlockState() : (Math.abs(ox + oz + dy) % 2 == 0 ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState() : Blocks.CRACKED_STONE_BRICKS.defaultBlockState());
                        level.setBlock((BlockPos)pos, b, 2);
                    }
                    pos.set(px + ox, floorY + 6, pz + oz);
                    level.setBlock((BlockPos)pos, Blocks.BARRIER.defaultBlockState(), 2);
                }
            }
        }
        BossArenaCommand.buildControlStation(level, cx, floorY, cz + 56);
        source.sendSuccess(() -> Component.translatable("command.swampwanderer.bossarena.generated", cx, floorY, cz).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static void buildControlStation(ServerLevel level, int cx, int floorY, int sz) {
        int ox;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (ox = -4; ox <= 4; ++ox) {
            for (int oz = -2; oz <= 3; ++oz) {
                for (int dy = 1; dy <= 2; ++dy) {
                    pos.set(cx + ox, floorY + dy, sz + oz);
                    level.setBlock((BlockPos)pos, Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 2);
                }
            }
        }
        for (ox = -2; ox <= 2; ++ox) {
            pos.set(cx + ox, floorY + 1, sz - 3);
            level.setBlock((BlockPos)pos, Blocks.STONE_BRICK_STAIRS.defaultBlockState(), 2);
        }
        BossArenaCommand.placeCommandSign(level, new BlockPos(cx - 2, floorY + 3, sz), "SPAWN BOSS", "/bossarena spawn", ChatFormatting.DARK_GREEN);
        BossArenaCommand.placeCommandSign(level, new BlockPos(cx, floorY + 3, sz), "CLEAR ARENA", "/bossarena clear", ChatFormatting.DARK_RED);
        BossArenaCommand.placeCommandSign(level, new BlockPos(cx + 2, floorY + 3, sz), "TEST KIT", "/bossarena kit", ChatFormatting.DARK_BLUE);
    }

    private static void placeCommandSign(ServerLevel level, BlockPos pos, String label, String cmd, ChatFormatting color) {
        level.setBlock(pos, (BlockState)Blocks.OAK_SIGN.defaultBlockState().setValue((Property)StandingSignBlock.ROTATION, (Comparable)Integer.valueOf(8)), 2);
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof SignBlockEntity) {
            SignBlockEntity sign = (SignBlockEntity)blockEntity;
            MutableComponent line = Component.literal((String)("[" + label + "]")).withStyle(Style.EMPTY.withColor(color).withBold(Boolean.valueOf(true)).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd)));
            SignText text = new SignText().setMessage(0, (Component)Component.literal((String)"Swamp Arena")).setMessage(1, (Component)line).setMessage(2, (Component)Component.literal((String)cmd));
            sign.setText(text, true);
            sign.setChanged();
        }
    }

    private static BlockPos getArenaCenter(CommandSourceStack source) {
        ServerPlayer player;
        CompoundTag data;
        Entity entity = source.getEntity();
        if (entity instanceof ServerPlayer && (data = (player = (ServerPlayer)entity).getPersistentData()).contains(TAG_ARENA_X)) {
            return new BlockPos(data.getInt(TAG_ARENA_X), data.getInt(TAG_ARENA_Y), data.getInt(TAG_ARENA_Z));
        }
        BlockPos p = BlockPos.containing((Position)source.getPosition());
        return new BlockPos(p.getX(), p.getY() - 1, p.getZ());
    }

    private static int spawnBoss(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos c = BossArenaCommand.getArenaCenter(source);
        ForgottenSwampWandererEntity boss = (ForgottenSwampWandererEntity)((EntityType)SwampWandererMod.FORGOTTEN_SWAMP_WANDERER.get()).create((Level)level);
        if (boss == null) {
            return 0;
        }
        boss.moveTo((double)c.getX() + 0.5, (double)c.getY() + 1.0, (double)c.getZ() + 0.5, 0.0f, 0.0f);
        boss.setHealth(boss.getMaxHealth());
        boss.setPersistenceRequired();
        level.addFreshEntity((Entity)boss);
        source.sendSuccess(() -> Component.translatable("command.swampwanderer.bossarena.spawned").withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return 1;
    }

    private static int clearArena(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos c = BossArenaCommand.getArenaCenter(source);
        AABB box = new AABB(c).inflate(68.0, 48.0, 68.0);
        List<Entity> toRemove = level.getEntities((Entity)null, box, e -> e instanceof ForgottenSwampWandererEntity || e instanceof ExplosiveBudEntity || e instanceof SinkingMireZoneEntity || e instanceof ToxicGlobEntity || e instanceof PetalProjectileEntity || e instanceof RootLashProjectileEntity || e instanceof AreaEffectCloud);
        for (Entity e2 : toRemove) {
            e2.discard();
        }
        source.sendSuccess(() -> Component.translatable("command.swampwanderer.bossarena.cleared", toRemove.size()).withStyle(ChatFormatting.YELLOW), true);
        return toRemove.size();
    }

    private static int giveKit(CommandSourceStack source) {
        Entity entity = source.getEntity();
        if (!(entity instanceof ServerPlayer)) {
            source.sendFailure(Component.translatable("command.swampwanderer.bossarena.player_only"));
            return 0;
        }
        ServerPlayer player = (ServerPlayer)entity;
        ServerLevel level = source.getLevel();
        level.setDayTime(6000L);
        level.setWeatherParameters(6000, 0, false, false);
        HolderLookup.RegistryLookup enchReg = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        Holder.Reference prot4 = enchReg.getOrThrow(Enchantments.PROTECTION);
        player.getInventory().add(BossArenaCommand.makeUnbreakableProt4Armor(Items.NETHERITE_HELMET, (Holder<Enchantment>)prot4));
        player.getInventory().add(BossArenaCommand.makeUnbreakableProt4Armor(Items.NETHERITE_CHESTPLATE, (Holder<Enchantment>)prot4));
        player.getInventory().add(BossArenaCommand.makeUnbreakableProt4Armor(Items.NETHERITE_LEGGINGS, (Holder<Enchantment>)prot4));
        player.getInventory().add(BossArenaCommand.makeUnbreakableProt4Armor(Items.NETHERITE_BOOTS, (Holder<Enchantment>)prot4));
        ItemStack fangs = new ItemStack((ItemLike)SwampWandererMod.TWIN_BOG_IRON_FANGS.get());
        fangs.enchant((Holder)enchReg.getOrThrow(Enchantments.SHARPNESS), 4);
        player.getInventory().add(fangs);
        ItemStack fireSword = new ItemStack((ItemLike)Items.NETHERITE_SWORD);
        fireSword.enchant((Holder)enchReg.getOrThrow(Enchantments.FIRE_ASPECT), 2);
        player.getInventory().add(fireSword);
        ItemStack flameBow = new ItemStack((ItemLike)Items.BOW);
        flameBow.enchant((Holder)enchReg.getOrThrow(Enchantments.FLAME), 1);
        player.getInventory().add(flameBow);
        player.getInventory().add(new ItemStack((ItemLike)Items.SHIELD));
        player.getInventory().add(new ItemStack((ItemLike)Items.GOLDEN_APPLE, 16));
        player.getInventory().add(new ItemStack((ItemLike)Items.ARROW, 64));
        source.sendSuccess(() -> Component.translatable("command.swampwanderer.bossarena.kit_given").withStyle(ChatFormatting.AQUA), true);
        return 1;
    }

    private static ItemStack makeUnbreakableProt4Armor(Item armorItem, Holder<Enchantment> prot) {
        ItemStack stack = new ItemStack((ItemLike)armorItem);
        stack.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
        stack.enchant(prot, 4);
        return stack;
    }
}

