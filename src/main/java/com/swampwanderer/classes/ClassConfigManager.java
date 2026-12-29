package com.swampwanderer.classes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads, saves, and holds the active ClassConfig (config/swampwanderer-classes.json).
 */
public final class ClassConfigManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(ClassConfigManager.class);
    private static final String FILE_NAME = "swampwanderer-classes.json";
    private static ClassConfig active = ClassConfig.defaults();

    private ClassConfigManager() {}

    public static ClassConfig get() {
        return active;
    }

    public static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve(FILE_NAME);
    }

    public static void load() {
        Path path = configPath();
        try {
            if (!Files.exists(path)) {
                active = ClassConfig.defaults();
                save();
                LOGGER.info("Created default class config at {}", path);
                return;
            }
            String json = Files.readString(path, StandardCharsets.UTF_8);
            active = ClassConfig.fromJson(json);
            if (active.schemaVersion < ClassConfig.CURRENT_SCHEMA_VERSION) {
                if (active.schemaVersion < 7) {
                    active.elementalMage = new ClassConfig.ElementalMageCfg();
                    active.spellCategories.elementalSchools.removeIf(s -> s != null && "nature".equalsIgnoreCase(s.trim()));
                    if (active.spellCategories.elementalSchools.isEmpty()) {
                        active.spellCategories.elementalSchools.addAll(java.util.List.of("fire", "ice", "lightning"));
                    }
                }
                if (active.schemaVersion < 8) {
                    active.spellCategories.elementalSchools.removeIf(s -> s != null && "nature".equalsIgnoreCase(s.trim()));
                    if (active.spellCategories.elementalSchools.isEmpty()) {
                        active.spellCategories.elementalSchools.addAll(java.util.List.of("fire", "ice", "lightning"));
                    }
                    if (Math.abs(active.alchemist.natureSpellPowerBonus) < 1.0E-5) {
                        active.alchemist.natureSpellPowerBonus = 0.15;
                    }
                    if (Math.abs(active.alchemist.natureCooldownBonus) < 1.0E-5) {
                        active.alchemist.natureCooldownBonus = 0.10;
                    }
                }
                if (active.schemaVersion < 9) {
                    java.util.Map<String, java.util.List<ClassConfig.ClassTraitEntry>> defTraits = ClassConfig.defaultClassTraits();
                    if (active.classTraits == null) {
                        active.classTraits = defTraits;
                    } else {
                        for (java.util.Map.Entry<String, java.util.List<ClassConfig.ClassTraitEntry>> e : defTraits.entrySet()) {
                            active.classTraits.putIfAbsent(e.getKey(), e.getValue());
                        }
                        java.util.List<ClassConfig.ClassTraitEntry> warTraits = active.classTraits.get("warrior");
                        boolean hasSpellDebuff = warTraits != null && warTraits.stream()
                            .anyMatch(t -> t != null && "spell_power".equalsIgnoreCase(t.stat) && t.debuff);
                        if (!hasSpellDebuff) {
                            active.classTraits.put("warrior", defTraits.get("warrior"));
                        }
                    }
                    if (active.uniqueAbilities == null) {
                        active.uniqueAbilities = ClassConfig.defaultUniqueAbilities();
                    } else {
                        boolean hasGrab = active.uniqueAbilities.stream()
                            .anyMatch(a -> a != null && ClassUniqueAbilityRegistry.WARRIOR_GRAB_ID.equalsIgnoreCase(a.id));
                        if (!hasGrab) {
                            active.uniqueAbilities.addAll(ClassConfig.defaultUniqueAbilities());
                        }
                    }
                }
                if (active.schemaVersion < 10) {
                    if (active.classTraits == null) {
                        active.classTraits = ClassConfig.defaultClassTraits();
                    }
                    java.util.List<ClassConfig.ClassTraitEntry> mageTraits = active.classTraits.computeIfAbsent(
                        "mage",
                        k -> ClassConfig.defaultClassTraits().get("mage")
                    );
                    boolean hasMeleeDebuff = mageTraits.stream()
                        .anyMatch(t -> t != null && "melee_damage".equalsIgnoreCase(t.stat) && t.debuff);
                    if (!hasMeleeDebuff) {
                        mageTraits.add(new ClassConfig.ClassTraitEntry("melee_damage", -0.20, true, "Шкода ближн."));
                    }
                }
                if (active.schemaVersion < 11) {
                    if (active.duelistPerks == null) {
                        active.duelistPerks = new ClassConfig.DuelistPerksCfg();
                    }
                }
                if (active.schemaVersion < 12) {
                    if (active.battleMagePerks == null) {
                        active.battleMagePerks = new ClassConfig.BattleMagePerksCfg();
                    }
                }
                if (active.schemaVersion < 13) {
                    if (active.weaponAbilityExceptions == null) {
                        active.weaponAbilityExceptions = new java.util.LinkedHashMap<>();
                    }
                }
                active.schemaVersion = ClassConfig.CURRENT_SCHEMA_VERSION;
                active.sanitize();
                save();
                LOGGER.info("Migrated class config at {} to schemaVersion {}", path, ClassConfig.CURRENT_SCHEMA_VERSION);
            } else {
                LOGGER.info("Loaded class config from {}", path);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to load class config from {}, using defaults", path, e);
            active = ClassConfig.defaults();
        }
    }

    public static void save() {
        Path path = configPath();
        Path tmp = path.resolveSibling(FILE_NAME + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(tmp, active.toJson(), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.error("Failed to save class config to {}", path, e);
        }
    }

    public static void applySyncedJson(String json) {
        try {
            active = ClassConfig.fromJson(json);
        } catch (Exception e) {
            LOGGER.error("Failed to parse synced class config JSON", e);
        }
    }
}
