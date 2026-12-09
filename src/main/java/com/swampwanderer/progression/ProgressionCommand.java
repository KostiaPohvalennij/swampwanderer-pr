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
                    .then(buildPoolBranch("passive", true))
                    .then(buildPoolBranch("active", false)))
        );
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> buildPoolBranch(
        String name,
        boolean passive
    ) {
        return Commands.literal(name)
            .then(Commands.literal("add")
                .then(Commands.argument("amount", IntegerArgumentType.integer(-1000, 1000))
                    .executes(ctx -> modifyPoints(
                        ctx.getSource(),
                        List.of(ctx.getSource().getPlayerOrException()),
                        passive,
                        false,
                        IntegerArgumentType.getInteger(ctx, "amount")
                    ))
                    .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> modifyPoints(
                            ctx.getSource(),
                            EntityArgument.getPlayers(ctx, "targets"),
                            passive,
                            false,
                            IntegerArgumentType.getInteger(ctx, "amount")
                        )))))
            .then(Commands.literal("set")
                .then(Commands.argument("amount", IntegerArgumentType.integer(0, 10000))
                    .executes(ctx -> modifyPoints(
                        ctx.getSource(),
                        List.of(ctx.getSource().getPlayerOrException()),
                        passive,
                        true,
                        IntegerArgumentType.getInteger(ctx, "amount")
                    ))
                    .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> modifyPoints(
                            ctx.getSource(),
                            EntityArgument.getPlayers(ctx, "targets"),
                            passive,
                            true,
                            IntegerArgumentType.getInteger(ctx, "amount")
                        )))));
    }

    private static int modifyPoints(
        CommandSourceStack source,
        Collection<ServerPlayer> players,
        boolean passive,
        boolean setExact,
        int amount
    ) {
        for (ServerPlayer player : players) {
            PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
            if (passive) {
                if (setExact) {
                    data.setPassivePoints(amount);
                } else {
                    data.addPassivePoints(amount);
                }
            } else {
                if (setExact) {
                    data.setActivePoints(amount);
                } else {
                    data.addActivePoints(amount);
                }
            }
            ProgressionNetwork.syncTo(player);
        }
        String key = passive ? "command.swampwanderer.points.passive" : "command.swampwanderer.points.active";
        source.sendSuccess(() -> Component.translatable(key, amount, players.size()), true);
        return players.size();
    }
}
