package com.swampwanderer.classes;

import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionAttachments;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;

/**
 * Registry and execution hook point for unique class abilities declared in ClassConfig.uniqueAbilities.
 * Supports inheritance into subclasses (while keeping multiclass isolated from base class abilities).
 * Zero client imports — safe on dedicated server.
 */
public final class ClassUniqueAbilityRegistry {
    public interface UniqueAbilityHandler {
        default boolean canExecute(ServerPlayer player, PlayerClassData classData) {
            return false;
        }

        void execute(ServerPlayer player, PlayerClassData classData);

        default void onTick(ServerPlayer player, PlayerClassData classData) {}
    }

    public static final String WARRIOR_GRAB_ID = "warrior:grab";

    private static final Map<String, UniqueAbilityHandler> HANDLERS = new ConcurrentHashMap<>();

    static {
        // Placeholder hook for Warrior's unique ability "Захват" (no mechanics or animations yet).
        register(WARRIOR_GRAB_ID, new UniqueAbilityHandler() {
            @Override
            public boolean canExecute(ServerPlayer player, PlayerClassData classData) {
                return false;
            }

            @Override
            public void execute(ServerPlayer player, PlayerClassData classData) {
                // Intentionally empty placeholder.
            }
        });
    }

    private ClassUniqueAbilityRegistry() {}

    public static void register(String id, UniqueAbilityHandler handler) {
        if (id == null || id.isBlank() || handler == null) {
            return;
        }
        HANDLERS.put(norm(id), handler);
    }

    public static UniqueAbilityHandler getHandler(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        return HANDLERS.get(norm(id));
    }

    /**
     * Returns unique abilities visible on a class or subclass card.
     * For a subclass with includeParentInherited=true, includes parent base class entries marked inheritInSubclasses.
     */
    public static List<ClassConfig.ClassUniqueAbilityEntry> getAbilitiesForDisplay(
        String nodeId,
        boolean includeParentInherited,
        ClassConfig cfg
    ) {
        List<ClassConfig.ClassUniqueAbilityEntry> out = new ArrayList<>();
        if (nodeId == null || nodeId.isBlank() || cfg == null || cfg.uniqueAbilities == null) {
            return out;
        }
        String normNode = norm(nodeId);
        String parentBase = null;
        if (includeParentInherited) {
            SubclassType sub = SubclassType.byId(normNode);
            if (sub != null) {
                parentBase = sub.isWarriorGroup() ? "warrior" : "mage";
            }
        }
        for (ClassConfig.ClassUniqueAbilityEntry entry : cfg.uniqueAbilities) {
            if (entry == null || entry.id == null || entry.id.isBlank() || entry.ownerClass == null) {
                continue;
            }
            String owner = norm(entry.ownerClass);
            if (owner.equals(normNode)) {
                out.add(entry);
            } else if (parentBase != null && owner.equals(parentBase) && entry.inheritInSubclasses) {
                out.add(entry);
            }
        }
        return out;
    }

    /**
     * Returns unique abilities currently granted to the player's active class/subclass build.
     * Multiclass NEVER inherits base class unique abilities.
     */
    public static List<ClassConfig.ClassUniqueAbilityEntry> getActiveAbilities(PlayerClassData data, ClassConfig cfg) {
        List<ClassConfig.ClassUniqueAbilityEntry> out = new ArrayList<>();
        if (data == null || cfg == null || data.getCenterClass() == null || cfg.uniqueAbilities == null) {
            return out;
        }
        ClassType center = data.getCenterClass();
        SubclassType activeWar = data.getActiveWarriorSubclass();
        SubclassType activeMage = data.getActiveMageSubclass();
        for (ClassConfig.ClassUniqueAbilityEntry entry : cfg.uniqueAbilities) {
            if (entry == null || entry.id == null || entry.id.isBlank() || entry.ownerClass == null) {
                continue;
            }
            String owner = norm(entry.ownerClass);
            boolean granted = switch (center) {
                case WARRIOR -> {
                    if ("warrior".equals(owner)) {
                        yield activeWar == null || entry.inheritInSubclasses;
                    }
                    yield activeWar != null && activeWar.id().equals(owner);
                }
                case MAGE -> {
                    if ("mage".equals(owner)) {
                        yield activeMage == null || entry.inheritInSubclasses;
                    }
                    yield activeMage != null && activeMage.id().equals(owner);
                }
                case DUELIST, BATTLE_MAGE -> (activeWar != null && activeWar.id().equals(owner))
                    || (activeMage != null && activeMage.id().equals(owner));
            };
            if (granted) {
                out.add(entry);
            }
        }
        return out;
    }

    public static boolean hasActiveAbility(PlayerClassData data, ClassConfig cfg, String abilityId) {
        if (abilityId == null || abilityId.isBlank()) {
            return false;
        }
        String target = norm(abilityId);
        for (ClassConfig.ClassUniqueAbilityEntry entry : getActiveAbilities(data, cfg)) {
            if (target.equals(norm(entry.id))) {
                return true;
            }
        }
        return false;
    }

    public static boolean tryExecute(ServerPlayer player, String abilityId) {
        if (player == null || abilityId == null || abilityId.isBlank()) {
            return false;
        }
        String target = norm(abilityId);
        ClassConfig cfg = ClassConfigManager.get();
        ClassConfig.ClassUniqueAbilityEntry found = null;
        for (ClassConfig.ClassUniqueAbilityEntry entry : cfg.uniqueAbilities) {
            if (entry != null && target.equals(norm(entry.id))) {
                found = entry;
                break;
            }
        }
        if (found == null || !found.enabled) {
            return false;
        }
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        PlayerClassData classData = data.getClassData();
        if (!hasActiveAbility(classData, cfg, target)) {
            return false;
        }
        UniqueAbilityHandler handler = getHandler(target);
        if (handler == null || !handler.canExecute(player, classData)) {
            return false;
        }
        handler.execute(player, classData);
        return true;
    }

    private static String norm(String s) {
        return s.trim().toLowerCase(Locale.ROOT);
    }
}
