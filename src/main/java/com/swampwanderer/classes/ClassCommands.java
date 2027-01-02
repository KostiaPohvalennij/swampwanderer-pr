package com.swampwanderer.classes;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionAttachments;
import com.swampwanderer.progression.ProgressionConfigManager;
import com.swampwanderer.progression.ProgressionNetwork;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Operator helper commands for testing and reloading the class system:
 * - /swampclass reload
 * - /swampclass level <1..max>
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID)
public final class ClassCommands {
    private ClassCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("swampclass")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("reload")
                    .executes(ctx -> {
                        ClassConfigManager.load();
                        for (ServerPlayer player : ctx.getSource().getServer().getPlayerList().getPlayers()) {
                            ProgressionConfigManager.applyToPlayer(player);
                            ProgressionNetwork.syncTo(player);
                        }
                        ctx.getSource().sendSuccess(
                            () -> Component.literal("Конфіг класів перезавантажено (swampwanderer-classes.json)."),
                            true
                        );
                        return 1;
                    }))
                .then(Commands.literal("points")
                    .then(Commands.argument("amount", IntegerArgumentType.integer(0, 500))
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            int pts = IntegerArgumentType.getInteger(ctx, "amount");
                            PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
                            data.setSkillPoints(pts);
                            ProgressionNetwork.syncTo(player);
                            ctx.getSource().sendSuccess(
                                () -> Component.literal("Вільні очки прокачки встановлено на " + pts + "."),
                                false
                            );
                            return 1;
                        })))
                .then(Commands.literal("level")
                    .then(Commands.argument("level", IntegerArgumentType.integer(1, 500))
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            int maxLv = ClassConfigManager.get().maxRpgLevel;
                            int target = Math.min(maxLv, IntegerArgumentType.getInteger(ctx, "level"));
                            PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
                            int oldLv = data.getRpgLevel();
                            data.setRpgLevel(target);
                            data.setRpgXp(0);
                            if (target > oldLv) {
                                data.addSkillPoints((target - oldLv) * ClassConfigManager.get().skillPointsPerLevel);
                            }
                            ProgressionConfigManager.applyToPlayer(player);
                            ProgressionNetwork.syncTo(player);
                            ctx.getSource().sendSuccess(
                                () -> Component.literal("RPG-рівень встановлено на " + target + " (кап " + maxLv + ")."),
                                false
                            );
                            return 1;
                        })))
                .then(Commands.literal("dummyarmor")
                    .then(Commands.argument("armor", IntegerArgumentType.integer(0, 100))
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            int armor = IntegerArgumentType.getInteger(ctx, "armor");
                            java.util.List<com.swampwanderer.entity.TestDummyEntity> dummies = player.level().getEntitiesOfClass(
                                com.swampwanderer.entity.TestDummyEntity.class,
                                player.getBoundingBox().inflate(8.0)
                            );
                            if (dummies.isEmpty()) {
                                ctx.getSource().sendFailure(Component.translatable("message.swampwanderer.dummy.not_found"));
                                return 0;
                            }
                            com.swampwanderer.entity.TestDummyEntity nearest = dummies.stream()
                                .min(java.util.Comparator.comparingDouble(d -> d.distanceToSqr(player)))
                                .orElse(dummies.get(0));
                            nearest.setDummyArmor(armor);
                            ctx.getSource().sendSuccess(
                                () -> Component.translatable("message.swampwanderer.dummy.armor_set", armor),
                                false
                            );
                            return 1;
                        })))
                .then(Commands.literal("dummyclear")
                    .executes(ctx -> {
                        ServerPlayer player = ctx.getSource().getPlayerOrException();
                        java.util.List<com.swampwanderer.entity.TestDummyEntity> dummies = player.level().getEntitiesOfClass(
                            com.swampwanderer.entity.TestDummyEntity.class,
                            player.getBoundingBox().inflate(16.0)
                        );
                        int removed = 0;
                        for (com.swampwanderer.entity.TestDummyEntity d : dummies) {
                            d.discard();
                            removed++;
                        }
                        int count = removed;
                        ctx.getSource().sendSuccess(
                            () -> Component.translatable("message.swampwanderer.dummy.cleared", count),
                            false
                        );
                        return count;
                    }))
                .then(Commands.literal("dps")
                    .then(Commands.literal("on").executes(ctx -> {
                        ServerPlayer player = ctx.getSource().getPlayerOrException();
                        com.swampwanderer.combat.DummyDamageMeter.setDevDpsEnabled(player, true);
                        ctx.getSource().sendSuccess(() -> Component.translatable("message.swampwanderer.dps.enabled"), false);
                        return 1;
                    }))
                    .then(Commands.literal("off").executes(ctx -> {
                        ServerPlayer player = ctx.getSource().getPlayerOrException();
                        com.swampwanderer.combat.DummyDamageMeter.setDevDpsEnabled(player, false);
                        ctx.getSource().sendSuccess(() -> Component.translatable("message.swampwanderer.dps.disabled"), false);
                        return 1;
                    }))
                    .then(Commands.literal("reset").executes(ctx -> {
                        ServerPlayer player = ctx.getSource().getPlayerOrException();
                        com.swampwanderer.combat.DummyDamageMeter.manualReset(player);
                        return 1;
                    })))
        );
    }
}
