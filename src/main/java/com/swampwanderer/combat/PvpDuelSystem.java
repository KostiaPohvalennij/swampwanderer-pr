package com.swampwanderer.combat;

import com.swampwanderer.SwampWandererMod;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Friendly 1v1 Duel system & global Player->Player damage multiplier (#35).
 * Stops duels at 1 HP with zero loot/XP loss and restores HP afterwards.
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class PvpDuelSystem {
    private record PendingRequest(UUID challengerId, long expireTick) {}

    private record ActiveDuel(UUID p1, UUID p2, Vec3 origin, float p1PreHp, float p2PreHp) {
        UUID opponent(UUID id) {
            return p1.equals(id) ? p2 : p1;
        }
        float preHp(UUID id) {
            return p1.equals(id) ? p1PreHp : p2PreHp;
        }
    }

    private static final Map<UUID, PendingRequest> PENDING = new ConcurrentHashMap<>();
    private static final Map<UUID, ActiveDuel> ACTIVE = new ConcurrentHashMap<>();

    private PvpDuelSystem() {}

    public static void clearAllRuntimeState() {
        PENDING.clear();
        ACTIVE.clear();
    }

    public static boolean isInDuel(UUID playerId) {
        return playerId != null && ACTIVE.containsKey(playerId);
    }

    public static boolean areInDuel(UUID a, UUID b) {
        if (a == null || b == null) {
            return false;
        }
        ActiveDuel d = ACTIVE.get(a);
        return d != null && d.opponent(a).equals(b);
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("duel")
                .then(Commands.literal("accept")
                    .executes(ctx -> {
                        acceptDuel(ctx.getSource().getPlayerOrException());
                        return 1;
                    }))
                .then(Commands.literal("decline")
                    .executes(ctx -> {
                        declineDuel(ctx.getSource().getPlayerOrException());
                        return 1;
                    }))
                .then(Commands.literal("cancel")
                    .executes(ctx -> {
                        cancelDuel(ctx.getSource().getPlayerOrException());
                        return 1;
                    }))
                .then(Commands.argument("target", EntityArgument.player())
                    .executes(ctx -> {
                        ServerPlayer challenger = ctx.getSource().getPlayerOrException();
                        ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                        challengePlayer(challenger, target);
                        return 1;
                    }))
        );
    }

    private static void challengePlayer(ServerPlayer challenger, ServerPlayer target) {
        if (challenger == target) {
            challenger.displayClientMessage(Component.translatable("message.swampwanderer.duel.self"), false);
            return;
        }
        if (ACTIVE.containsKey(challenger.getUUID()) || ACTIVE.containsKey(target.getUUID())) {
            challenger.displayClientMessage(Component.translatable("message.swampwanderer.duel.busy"), false);
            return;
        }
        CombatCoreConfig ccfg = CombatCoreConfig.get();
        if (challenger.level() != target.level() || challenger.distanceToSqr(target) > ccfg.duelMaxRadius * ccfg.duelMaxRadius) {
            challenger.displayClientMessage(Component.translatable("message.swampwanderer.duel.too_far"), false);
            return;
        }
        long expire = challenger.level().getGameTime() + Math.max(100, ccfg.duelRequestTimeoutTicks);
        PENDING.put(target.getUUID(), new PendingRequest(challenger.getUUID(), expire));
        challenger.displayClientMessage(Component.translatable("message.swampwanderer.duel.sent", target.getScoreboardName()), false);
        target.sendSystemMessage(Component.translatable("message.swampwanderer.duel.received", challenger.getScoreboardName()));
    }

    private static void acceptDuel(ServerPlayer target) {
        PendingRequest req = PENDING.remove(target.getUUID());
        if (req == null || target.level().getGameTime() > req.expireTick()) {
            target.displayClientMessage(Component.translatable("message.swampwanderer.duel.none"), false);
            return;
        }
        ServerPlayer challenger = target.serverLevel().getServer().getPlayerList().getPlayer(req.challengerId());
        double maxR = CombatCoreConfig.get().duelMaxRadius;
        if (challenger == null
                || !challenger.isAlive()
                || !target.isAlive()
                || CoopDownedSystem.isDowned(challenger.getUUID())
                || CoopDownedSystem.isDowned(target.getUUID())
                || challenger.level() != target.level()
                || challenger.distanceToSqr(target) > maxR * maxR) {
            target.displayClientMessage(Component.translatable("message.swampwanderer.duel.unavailable"), false);
            return;
        }
        if (ACTIVE.containsKey(challenger.getUUID()) || ACTIVE.containsKey(target.getUUID())) {
            target.displayClientMessage(Component.translatable("message.swampwanderer.duel.busy"), false);
            return;
        }
        Vec3 origin = challenger.position().add(target.position()).scale(0.5);
        ActiveDuel duel = new ActiveDuel(
            challenger.getUUID(),
            target.getUUID(),
            origin,
            challenger.getHealth(),
            target.getHealth()
        );
        ACTIVE.put(challenger.getUUID(), duel);
        ACTIVE.put(target.getUUID(), duel);
        challenger.serverLevel().playSound(null, origin.x, origin.y, origin.z, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 1.0f, 1.0f);
        challenger.displayClientMessage(Component.translatable("message.swampwanderer.duel.started", target.getScoreboardName()), true);
        target.displayClientMessage(Component.translatable("message.swampwanderer.duel.started", challenger.getScoreboardName()), true);
    }

    private static void declineDuel(ServerPlayer target) {
        PendingRequest req = PENDING.remove(target.getUUID());
        if (req == null) {
            target.displayClientMessage(Component.translatable("message.swampwanderer.duel.none"), false);
            return;
        }
        ServerPlayer challenger = target.serverLevel().getServer().getPlayerList().getPlayer(req.challengerId());
        if (challenger != null) {
            challenger.displayClientMessage(Component.translatable("message.swampwanderer.duel.declined", target.getScoreboardName()), false);
        }
        target.displayClientMessage(Component.translatable("message.swampwanderer.duel.declined_self"), false);
    }

    private static void cancelDuel(ServerPlayer player) {
        UUID id = player.getUUID();
        boolean removedPending = PENDING.entrySet().removeIf(e -> id.equals(e.getKey()) || id.equals(e.getValue().challengerId()));
        ActiveDuel duel = ACTIVE.get(id);
        if (duel != null) {
            UUID oppId = duel.opponent(id);
            finishDuel(player.serverLevel().getServer(), duel, oppId, id, false);
            return;
        }
        if (removedPending) {
            player.displayClientMessage(Component.translatable("message.swampwanderer.duel.canceled"), false);
        } else {
            player.displayClientMessage(Component.translatable("message.swampwanderer.duel.none"), false);
        }
    }

    private static void finishDuel(MinecraftServer server, ActiveDuel duel, UUID winnerId, UUID loserId, boolean outOfRange) {
        ACTIVE.remove(duel.p1());
        ACTIVE.remove(duel.p2());

        ServerPlayer p1 = server.getPlayerList().getPlayer(duel.p1());
        ServerPlayer p2 = server.getPlayerList().getPlayer(duel.p2());
        restoreAfterDuel(p1, duel.preHp(duel.p1()));
        restoreAfterDuel(p2, duel.preHp(duel.p2()));

        if (outOfRange) {
            if (p1 != null) p1.sendSystemMessage(Component.translatable("message.swampwanderer.duel.out_of_range"));
            if (p2 != null) p2.sendSystemMessage(Component.translatable("message.swampwanderer.duel.out_of_range"));
            return;
        }

        ServerPlayer winner = server.getPlayerList().getPlayer(winnerId);
        ServerPlayer loser = server.getPlayerList().getPlayer(loserId);
        String winName = winner != null ? winner.getScoreboardName() : "?";
        String loseName = loser != null ? loser.getScoreboardName() : "?";
        if (winner != null) {
            winner.serverLevel().playSound(null, winner.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9f, 1.2f);
            winner.sendSystemMessage(Component.translatable("message.swampwanderer.duel.won", loseName));
        }
        if (loser != null) {
            loser.sendSystemMessage(Component.translatable("message.swampwanderer.duel.lost", winName));
        }
    }

    private static void restoreAfterDuel(ServerPlayer player, float preHp) {
        if (player == null || !player.isAlive()) {
            return;
        }
        player.setHealth(Math.max(player.getHealth(), Math.min(player.getMaxHealth(), Math.max(preHp, player.getMaxHealth() * 0.5f))));
        player.clearFire();
        for (MobEffectInstance eff : new ArrayList<>(player.getActiveEffects())) {
            if (eff.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                player.removeEffect(eff.getEffect());
            }
        }
    }

    // Global Player->Player damage multiplier (#35) + third-party duel protection
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide() || event.getAmount() <= 0.0f) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer victim)) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker) || attacker == victim) {
            return;
        }
        ActiveDuel vDuel = ACTIVE.get(victim.getUUID());
        ActiveDuel aDuel = ACTIVE.get(attacker.getUUID());
        if (vDuel != null && !vDuel.opponent(victim.getUUID()).equals(attacker.getUUID())) {
            event.setCanceled(true);
            return;
        }
        if (aDuel != null && !aDuel.opponent(attacker.getUUID()).equals(victim.getUUID())) {
            event.setCanceled(true);
            return;
        }
        double mult = Math.max(0.05, Math.min(2.0, CombatCoreConfig.get().pvpDamageMultiplier));
        event.setAmount((float) (event.getAmount() * mult));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer victim) || victim.level().isClientSide()) {
            return;
        }
        if (event.getSource().is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) {
            return;
        }
        ActiveDuel duel = ACTIVE.get(victim.getUUID());
        if (duel == null) {
            return;
        }
        if (victim.getHealth() - event.getNewDamage() <= 1.0f) {
            event.setNewDamage(0.0f);
            victim.setHealth(1.0f);
            finishDuel(victim.serverLevel().getServer(), duel, duel.opponent(victim.getUUID()), victim.getUUID(), false);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim) || victim.level().isClientSide()) {
            return;
        }
        if (event.getSource().is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) {
            ActiveDuel duel = ACTIVE.get(victim.getUUID());
            if (duel != null) {
                ACTIVE.remove(duel.p1());
                ACTIVE.remove(duel.p2());
            }
            return;
        }
        ActiveDuel duel = ACTIVE.get(victim.getUUID());
        if (duel != null) {
            event.setCanceled(true);
            victim.setHealth(1.0f);
            finishDuel(victim.serverLevel().getServer(), duel, duel.opponent(victim.getUUID()), victim.getUUID(), false);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 10 != 0) {
            return;
        }
        if (!PENDING.isEmpty()) {
            long now = server.overworld().getGameTime();
            PENDING.entrySet().removeIf(e -> {
                ServerPlayer target = server.getPlayerList().getPlayer(e.getKey());
                return target == null || target.level().getGameTime() > e.getValue().expireTick();
            });
        }
        if (!ACTIVE.isEmpty()) {
            double maxR2 = CombatCoreConfig.get().duelMaxRadius * CombatCoreConfig.get().duelMaxRadius;
            for (ActiveDuel duel : new ArrayList<>(ACTIVE.values())) {
                if (!ACTIVE.containsKey(duel.p1())) {
                    continue;
                }
                ServerPlayer p1 = server.getPlayerList().getPlayer(duel.p1());
                ServerPlayer p2 = server.getPlayerList().getPlayer(duel.p2());
                if (p1 == null || p2 == null || p1.level() != p2.level()) {
                    finishDuel(server, duel, p1 != null ? duel.p1() : duel.p2(), p1 != null ? duel.p2() : duel.p1(), false);
                } else if (p1.distanceToSqr(duel.origin()) > maxR2 || p2.distanceToSqr(duel.origin()) > maxR2) {
                    finishDuel(server, duel, duel.p1(), duel.p2(), true);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        UUID id = sp.getUUID();
        PENDING.remove(id);
        PENDING.entrySet().removeIf(e -> id.equals(e.getValue().challengerId()));
        ActiveDuel duel = ACTIVE.get(id);
        if (duel != null) {
            finishDuel(sp.serverLevel().getServer(), duel, duel.opponent(id), id, false);
        }
    }
}
