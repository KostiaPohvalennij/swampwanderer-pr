package com.swampwanderer.compat;

import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SchoolRegistry;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.SchoolType;
import io.redspace.ironsspellbooks.capabilities.magic.SyncedSpellData;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import io.redspace.ironsspellbooks.particle.SparkParticleOptions;
import io.redspace.ironsspellbooks.particle.ZapParticleOption;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Iron's Spellbooks mana, cooldown, school damage, particles, and spell role helpers.
 * Zero client imports — safe on dedicated server.
 */
final class IssManaAndSpells {
    private static final ResourceLocation ATTR_MAX_MANA =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana");

    private static final Set<String> SUMMON_SPELLS = Set.of(
        "raise_dead", "summon_vex", "summon_horse", "summon_polar_bear",
        "summon_swords", "scapegoat", "sacrifice"
    );
    private static final Set<String> DEFENSE_SPELLS = Set.of(
        "heal", "greater_heal", "blessing_of_life", "cloud_of_regeneration",
        "healing_circle", "cleanse", "fortify", "oakskin", "ice_tomb",
        "shield", "heartstop", "abyssal_shroud", "counterspell"
    );
    private static final Set<String> CONTROL_SPELLS = Set.of(
        "root", "slow", "haste", "charge", "invisibility", "planar_sight",
        "spider_aspect", "echoing_strikes", "frostbite", "blight", "frostwave",
        "gravity_fissure", "arcane_shackle", "telekinesis", "guiding_bolt"
    );
    private static final Set<String> UTILITY_SPELLS = Set.of(
        "portal", "recall", "summon_ender_chest", "spectral_hammer", "touch_dig",
        "angel_wing", "ascension", "gluttony", "pocket_dimension", "throw", "wololo"
    );

    private IssManaAndSpells() {}

    static float getMaxMana(ServerPlayer player) {
        float maxMana = BuiltInRegistries.ATTRIBUTE
            .getHolder(ATTR_MAX_MANA)
            .map(attr -> (float) player.getAttributeValue(attr))
            .orElse(100.0f);
        return Math.max(1.0f, maxMana);
    }

    static float getMana(ServerPlayer player) {
        return Math.max(0.0f, MagicData.getPlayerMagicData(player).getMana());
    }

    static void setMana(ServerPlayer player, float mana) {
        float maxMana = getMaxMana(player);
        MagicData magic = MagicData.getPlayerMagicData(player);
        magic.setMana(Math.max(0.0f, Math.min(maxMana, mana)));
        PacketDistributor.sendToPlayer(player, new SyncManaPacket(magic));
    }

    static void restoreFullMana(ServerPlayer player) {
        float maxMana = BuiltInRegistries.ATTRIBUTE
            .getHolder(ATTR_MAX_MANA)
            .map(attr -> (float) player.getAttributeValue(attr))
            .orElse(100.0f);
        MagicData magic = MagicData.getPlayerMagicData(player);
        magic.setMana(Math.max(0.0f, maxMana));
        magic.getSyncedData().doSync();
        PacketDistributor.sendToPlayer(player, new SyncManaPacket(magic));
    }

    static void syncMana(ServerPlayer player) {
        float maxMana = BuiltInRegistries.ATTRIBUTE
            .getHolder(ATTR_MAX_MANA)
            .map(attr -> (float) player.getAttributeValue(attr))
            .orElse(100.0f);
        MagicData magic = MagicData.getPlayerMagicData(player);
        if (magic.getMana() > maxMana) {
            magic.setMana(Math.max(0.0f, maxMana));
        }
        PacketDistributor.sendToPlayer(player, new SyncManaPacket(magic));
    }

    static boolean hasMana(ServerPlayer player, float amount) {
        return MagicData.getPlayerMagicData(player).getMana() >= amount;
    }

    static boolean consumeMana(ServerPlayer player, float amount) {
        MagicData magic = MagicData.getPlayerMagicData(player);
        if (magic.getMana() < amount) {
            return false;
        }
        magic.setMana(Math.max(0.0f, magic.getMana() - amount));
        PacketDistributor.sendToPlayer(player, new SyncManaPacket(magic));
        return true;
    }

    static void drainAllMana(ServerPlayer player) {
        MagicData magic = MagicData.getPlayerMagicData(player);
        magic.setMana(0.0f);
        PacketDistributor.sendToPlayer(player, new SyncManaPacket(magic));
    }

    static boolean reduceAllSpellCooldowns(ServerPlayer player, int ticks) {
        MagicData magic = MagicData.getPlayerMagicData(player);
        var cooldowns = magic.getPlayerCooldowns();
        if (!cooldowns.hasCooldownsActive()) {
            return false;
        }
        cooldowns.tick(ticks);
        cooldowns.syncToPlayer(player);
        return true;
    }

    static void dealSchoolDamage(ServerPlayer attacker, LivingEntity target, ResourceLocation schoolId, float amount) {
        DamageSource src = null;
        if (schoolId != null) {
            SchoolType school = SchoolRegistry.getSchool(schoolId);
            if (school != null && school.getDamageType() != null) {
                var holder = attacker.registryAccess()
                    .registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolder(school.getDamageType());
                if (holder.isPresent()) {
                    src = new DamageSource(holder.get(), attacker);
                }
            }
        }
        if (src == null) {
            src = attacker.damageSources().indirectMagic(attacker, attacker);
        }
        target.invulnerableTime = 0;
        target.hurt(src, amount);
    }

    static void castEchoSpellFree(ServerPlayer player, ResourceLocation spellId, int spellLevel) {
        AbstractSpell spell = SpellRegistry.getSpell(spellId);
        if (spell == null || !spell.isEnabled()) {
            return;
        }
        int clampedLvl = Math.max(1, Math.min(spell.getMaxLevel(), spellLevel));
        MagicData tempMagic = new MagicData(player);
        if (spell.checkPreCastConditions(player.serverLevel(), clampedLvl, player, tempMagic)) {
            spell.onCast(player.serverLevel(), clampedLvl, player, CastSource.COMMAND, tempMagic);
        }
    }

    private static final java.util.Set<String> LOGGED_PARTICLE_ERRORS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static void spawnZapArc(ServerLevel level, double sx, double sy, double sz, double ex, double ey, double ez) {
        try {
            var opt = new ZapParticleOption(new Vec3(ex, ey, ez));
            level.sendParticles(opt, sx, sy, sz, 1, 0.0, 0.0, 0.0, 0.0);
        } catch (Throwable t) {
            if (LOGGED_PARTICLE_ERRORS.add("zap")) {
                org.slf4j.LoggerFactory.getLogger(IssManaAndSpells.class)
                    .warn("Failed to spawn Iron's Spellbooks zap particle", t);
            }
        }
    }

    static void spawnSparkParticle(ServerLevel level, double x, double y, double z, float r, float g, float b) {
        try {
            var opt = new SparkParticleOptions(r, g, b);
            level.sendParticles(opt, x, y, z, 1, 0.12, 0.12, 0.12, 0.05);
        } catch (Throwable t) {
            if (LOGGED_PARTICLE_ERRORS.add("spark")) {
                org.slf4j.LoggerFactory.getLogger(IssManaAndSpells.class)
                    .warn("Failed to spawn Iron's Spellbooks spark particle", t);
            }
        }
    }

    static void unlockEldritchSpells(ServerPlayer player) {
        SyncedSpellData synced = MagicData.getPlayerMagicData(player).getSyncedData();
        boolean changed = false;
        for (AbstractSpell spell : SpellRegistry.REGISTRY) {
            if (spell != null && spell.requiresLearning() && !synced.isSpellLearned(spell)) {
                synced.learnSpell(spell, false);
                changed = true;
            }
        }
        if (changed) {
            synced.doSync();
        }
    }

    static ResourceLocation getSpellIcon(ResourceLocation spellId) {
        AbstractSpell spell = SpellRegistry.getSpell(spellId);
        return spell != null ? spell.getSpellIconResource() : null;
    }

    static int getSpellManaCost(ResourceLocation spellId, int rank, int reductionPercent) {
        AbstractSpell spell = SpellRegistry.getSpell(spellId);
        if (spell == null) {
            return 0;
        }
        int base = spell.getManaCost(Math.max(1, rank));
        float factor = Math.max(0.1f, 1.0f - (Math.max(0, rank) * Math.max(0, reductionPercent)) / 100.0f);
        return Math.max(0, Math.round(base * factor));
    }

    static float getSpellCooldownSeconds(ResourceLocation spellId) {
        AbstractSpell spell = SpellRegistry.getSpell(spellId);
        return spell != null ? spell.getSpellCooldown() / 20.0f : 0.0f;
    }

    static int getDefaultMaxLevel(ResourceLocation spellId) {
        AbstractSpell spell = SpellRegistry.getSpell(spellId);
        return spell != null ? Math.max(1, spell.getMaxLevel()) : 5;
    }

    static String resolveRoleKey(String path) {
        if (SUMMON_SPELLS.contains(path)) return "summon";
        if (DEFENSE_SPELLS.contains(path)) return "defense";
        if (CONTROL_SPELLS.contains(path)) return "control";
        if (UTILITY_SPELLS.contains(path)) return "utility";
        return "attack";
    }

    static int roleOrder(String roleKey) {
        return switch (roleKey) {
            case "attack" -> 0;
            case "defense" -> 1;
            case "summon" -> 2;
            case "control" -> 3;
            case "utility" -> 4;
            default -> 9;
        };
    }

    static int roleColor(String roleKey) {
        return switch (roleKey) {
            case "attack" -> 0xFFE06D53;
            case "defense" -> 0xFF56C296;
            case "summon" -> 0xFFB07CE8;
            case "control" -> 0xFFE6BA5C;
            case "utility" -> 0xFF5AA9E6;
            default -> 0xFF9AA1B2;
        };
    }
}
