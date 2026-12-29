package com.swampwanderer.combat;

import com.swampwanderer.SwampWandererMod;
import java.util.Collections;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Modular Elemental Reaction Framework (#22).
 * Tracks active element primers on entities and dispatches registered unordered element-pair reactions.
 * Intentionally ships with an empty reaction registry until concrete combos are designed.
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class ElementalReactionSystem {
    public record ElementAura(String element, UUID sourcePlayerId, long expiresAtTick) {}

    public record ReactionContext(
        ServerLevel level,
        LivingEntity target,
        ServerPlayer triggerPlayer,
        String primerElement,
        String incomingElement,
        float triggerDamage
    ) {}

    @FunctionalInterface
    public interface ReactionHandler {
        void onReact(ReactionContext ctx);
    }

    public record ReactionDefinition(
        String id,
        String elementA,
        String elementB,
        int icdTicks,
        ReactionHandler handler
    ) {}

    private static final Map<String, ReactionDefinition> REGISTRY = new ConcurrentHashMap<>();
    private static final Map<UUID, ElementAura> ACTIVE_PRIMERS = new ConcurrentHashMap<>();
    private static final Map<String, Long> REACTION_ICD = new ConcurrentHashMap<>();

    private ElementalReactionSystem() {}

    public static void clearAllRuntimeState() {
        ACTIVE_PRIMERS.clear();
        REACTION_ICD.clear();
    }

    private static String normalize(String elem) {
        return elem == null ? "" : elem.trim().toLowerCase(Locale.ROOT);
    }

    private static String pairKey(String a, String b) {
        String na = normalize(a);
        String nb = normalize(b);
        return na.compareTo(nb) <= 0 ? (na + "+" + nb) : (nb + "+" + na);
    }

    public static void registerReaction(
        String elementA,
        String elementB,
        String id,
        int icdTicks,
        ReactionHandler handler
    ) {
        String na = normalize(elementA);
        String nb = normalize(elementB);
        if (na.isEmpty() || nb.isEmpty() || na.equals(nb) || handler == null) {
            return;
        }
        REGISTRY.put(pairKey(na, nb), new ReactionDefinition(id, na, nb, Math.max(0, icdTicks), handler));
    }

    public static Map<String, ReactionDefinition> getRegisteredReactions() {
        return Collections.unmodifiableMap(REGISTRY);
    }

    public static ElementAura getActivePrimer(LivingEntity target) {
        if (target == null) {
            return null;
        }
        ElementAura aura = ACTIVE_PRIMERS.get(target.getUUID());
        if (aura == null) {
            return null;
        }
        if (target.level().getGameTime() >= aura.expiresAtTick()) {
            ACTIVE_PRIMERS.remove(target.getUUID(), aura);
            return null;
        }
        return aura;
    }

    public static void applyElement(LivingEntity target, ServerPlayer source, String element, float triggerDamage) {
        if (target == null || !target.isAlive() || !(target.level() instanceof ServerLevel sl)) {
            return;
        }
        CombatCoreConfig cfg = CombatCoreConfig.get();
        if (!cfg.elementalReactionsEnabled) {
            return;
        }
        String elem = normalize(element);
        if (elem.isEmpty()) {
            return;
        }
        long now = sl.getGameTime();
        UUID targetId = target.getUUID();
        ElementAura existing = getActivePrimer(target);
        if (existing != null && !existing.element().equals(elem)) {
            String pKey = pairKey(existing.element(), elem);
            ReactionDefinition def = REGISTRY.get(pKey);
            if (def != null) {
                String icdKey = targetId + "|" + pKey;
                Long readyAt = REACTION_ICD.get(icdKey);
                if (readyAt == null || now >= readyAt) {
                    ACTIVE_PRIMERS.remove(targetId);
                    if (def.icdTicks() > 0) {
                        REACTION_ICD.put(icdKey, now + def.icdTicks());
                    }
                    def.handler().onReact(new ReactionContext(sl, target, source, existing.element(), elem, triggerDamage));
                    return;
                }
            }
        }
        UUID srcId = source != null ? source.getUUID() : null;
        ACTIVE_PRIMERS.put(targetId, new ElementAura(elem, srcId, now + Math.max(20, cfg.elementAuraDurationTicks)));
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        UUID id = event.getEntity().getUUID();
        ACTIVE_PRIMERS.remove(id);
        String prefix = id.toString() + "|";
        REACTION_ICD.keySet().removeIf(k -> k.startsWith(prefix));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 100 != 0) {
            return;
        }
        if (ACTIVE_PRIMERS.isEmpty() && REACTION_ICD.isEmpty()) {
            return;
        }
        long fallbackNow = server.overworld().getGameTime();
        Iterator<Map.Entry<UUID, ElementAura>> it = ACTIVE_PRIMERS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ElementAura> e = it.next();
            boolean expired = fallbackNow >= e.getValue().expiresAtTick();
            if (!expired) {
                boolean alive = false;
                for (ServerLevel sl : server.getAllLevels()) {
                    Entity ent = sl.getEntity(e.getKey());
                    if (ent instanceof LivingEntity le && le.isAlive()) {
                        alive = true;
                        if (sl.getGameTime() >= e.getValue().expiresAtTick()) {
                            expired = true;
                        }
                        break;
                    }
                }
                if (!alive) {
                    expired = true;
                }
            }
            if (expired) {
                it.remove();
            }
        }
        REACTION_ICD.entrySet().removeIf(e -> fallbackNow >= e.getValue());
    }
}
