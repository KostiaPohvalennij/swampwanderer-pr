package com.swampwanderer.progression;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.swampwanderer.SwampWandererMod;
import java.util.Collection;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Registers /progression points command for granting or setting category points.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID)
public final class ProgressionCommand {
    private ProgressionCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("progression")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("points")
                    .then(buildPoolBranch("passive", 0))
                    .then(buildPoolBranch("active", 1))
                    .then(buildPoolBranch("magic", 2)))
        );
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> buildPoolBranch(
        String name,
        int pool
    ) {
        return Commands.literal(name)
            .then(Commands.literal("add")
                .then(Commands.argument("amount", IntegerArgumentType.integer(-1000, 1000))
                    .executes(ctx -> modifyPoints(
                        ctx.getSource(),
                        List.of(ctx.getSource().getPlayerOrException()),
                        pool,
                        false,
                        IntegerArgumentType.getInteger(ctx, "amount")
                    ))
                    .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> modifyPoints(
                            ctx.getSource(),
                            EntityArgument.getPlayers(ctx, "targets"),
                            pool,
                            false,
                            IntegerArgumentType.getInteger(ctx, "amount")
                        )))))
            .then(Commands.literal("set")
                .then(Commands.argument("amount", IntegerArgumentType.integer(0, 10000))
                    .executes(ctx -> modifyPoints(
                        ctx.getSource(),
                        List.of(ctx.getSource().getPlayerOrException()),
                        pool,
                        true,
                        IntegerArgumentType.getInteger(ctx, "amount")
                    ))
                    .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> modifyPoints(
                            ctx.getSource(),
                            EntityArgument.getPlayers(ctx, "targets"),
                            pool,
                            true,
                            IntegerArgumentType.getInteger(ctx, "amount")
                        )))));
    }

    private static int modifyPoints(
        CommandSourceStack source,
        Collection<ServerPlayer> players,
        int pool,
        boolean setExact,
        int amount
    ) {
        for (ServerPlayer player : players) {
            PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
            if (pool == 0) {
                if (setExact) {
                    data.setPassivePoints(amount);
                } else {
                    data.addPassivePoints(amount);
                }
            } else if (pool == 1) {
                if (setExact) {
                    data.setActivePoints(amount);
                } else {
                    data.addActivePoints(amount);
                }
            } else {
                if (setExact) {
                    data.setMagicPoints(amount);
                } else {
                    data.addMagicPoints(amount);
                }
            }
            ProgressionNetwork.syncTo(player);
        }
        String key = switch (pool) {
            case 0 -> "command.swampwanderer.points.passive";
            case 1 -> "command.swampwanderer.points.active";
            default -> "command.swampwanderer.points.magic";
        };
        source.sendSuccess(() -> Component.translatable(key, amount, players.size()), true);
        return players.size();
    }
}
