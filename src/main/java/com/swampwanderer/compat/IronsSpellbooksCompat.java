package com.swampwanderer.compat;

import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * Optional Iron's Spellbooks facade. Implementation is split across:
 * - IssCombatHooks (event listeners, scroll learning, grimoire buffs)
 * - IssManaAndSpells (mana, cooldowns, school damage, particles, role metadata)
 * - IssProgressionAndStaff (catalog, slot synergies, built-in slots, weapon spells, staff wheel)
 */
public final class IronsSpellbooksCompat {
    public static final byte ACTION_UPGRADE = 0;

    public static final int STAFF_WHEEL_SLOTS = 4;
    public static final byte STAFF_ACTION_SELECT = 0;
    public static final byte STAFF_ACTION_BIND = 1;
    public static final byte STAFF_ACTION_CLEAR = 2;
    public static final byte STAFF_ACTION_CAST = 3;
    private static final String TAG_STAFF_SPELLS = "swampwanderer_staff_spells";
    private static final String TAG_STAFF_SEL = "swampwanderer_staff_sel";

    public static final List<ResourceLocation> HIVE_CROOK_SPELLS = List.of(
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "blessing_of_life"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "healing_circle"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "fortify"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "firefly_swarm")
    );

    public record MagicSpellView(
        ResourceLocation id,
        String roleKey,
        String schoolKey,
        Component roleName,
        Component schoolName,
        Component displayName,
        Component description,
        int accentColor,
        ResourceLocation texture
    ) {}

    public record GrimoireBuff(
        String roleKey,
        String schoolKey,
        int damagePct,
        int bonusLevel,
        int cooldownPct,
        int manaPct
    ) {}

    private IronsSpellbooksCompat() {}

    public static boolean isLoaded() {
        return ModList.get().isLoaded("irons_spellbooks");
    }

    public static void registerCombatHooks() {
        if (isLoaded()) {
            IssCombatHooks.registerHooks();
        }
    }

    public static void unlockEldritchSpells(ServerPlayer player) {
        if (player != null && isLoaded()) {
            IssManaAndSpells.unlockEldritchSpells(player);
        }
    }

    public static void restoreFullMana(ServerPlayer player) {
        if (player != null && isLoaded()) {
            IssManaAndSpells.restoreFullMana(player);
        }
    }

    public static void syncMana(ServerPlayer player) {
        if (player != null && isLoaded()) {
            IssManaAndSpells.syncMana(player);
        }
    }

    public static float getMaxMana(ServerPlayer player) {
        return (player != null && isLoaded()) ? IssManaAndSpells.getMaxMana(player) : 100.0f;
    }

    public static float getMana(ServerPlayer player) {
        return (player != null && isLoaded()) ? IssManaAndSpells.getMana(player) : 0.0f;
    }

    public static void setMana(ServerPlayer player, float mana) {
        if (player != null && isLoaded()) {
            IssManaAndSpells.setMana(player, mana);
        }
    }

    public static boolean hasMana(ServerPlayer player, float amount) {
        return player != null && isLoaded() && IssManaAndSpells.hasMana(player, amount);
    }

    public static boolean consumeMana(ServerPlayer player, float amount) {
        return player != null && isLoaded() && IssManaAndSpells.consumeMana(player, amount);
    }

    public static void drainAllMana(ServerPlayer player) {
        if (player != null && isLoaded()) {
            IssManaAndSpells.drainAllMana(player);
        }
    }

    public static boolean reduceAllSpellCooldowns(ServerPlayer player, int ticks) {
        return player != null && ticks > 0 && isLoaded() && IssManaAndSpells.reduceAllSpellCooldowns(player, ticks);
    }

    public static void dealSchoolDamage(ServerPlayer attacker, LivingEntity target, ResourceLocation schoolId, float amount) {
        if (attacker == null || target == null || amount <= 0.0f) {
            return;
        }
        if (isLoaded()) {
            IssManaAndSpells.dealSchoolDamage(attacker, target, schoolId, amount);
        } else {
            target.invulnerableTime = 0;
            target.hurt(attacker.damageSources().indirectMagic(attacker, attacker), amount);
        }
    }

    public static void castEchoSpellFree(ServerPlayer player, ResourceLocation spellId, int spellLevel) {
        if (player != null && spellId != null && isLoaded()) {
            IssManaAndSpells.castEchoSpellFree(player, spellId, spellLevel);
        }
    }

    public static void spawnZapArc(ServerLevel level, double sx, double sy, double sz, double ex, double ey, double ez) {
        if (level != null && isLoaded()) {
            IssManaAndSpells.spawnZapArc(level, sx, sy, sz, ex, ey, ez);
        }
    }

    public static void spawnSparkParticle(ServerLevel level, double x, double y, double z, float r, float g, float b) {
        if (level != null && isLoaded()) {
            IssManaAndSpells.spawnSparkParticle(level, x, y, z, r, g, b);
        }
    }

    public static int getClientMana() {
        return (isLoaded() && FMLEnvironment.dist.isClient()) ? ClientOnly.getClientMana() : 0;
    }

    public static float getClientCooldownPercent(ResourceLocation spellId) {
        return (spellId != null && isLoaded() && FMLEnvironment.dist.isClient()) ? ClientOnly.getClientCooldownPercent(spellId) : 0.0f;
    }

    public static ResourceLocation getSpellIcon(ResourceLocation spellId) {
        return (isLoaded() && spellId != null) ? IssManaAndSpells.getSpellIcon(spellId) : null;
    }

    public static int getSpellManaCost(ResourceLocation spellId, int rank, int reductionPercent) {
        return (isLoaded() && spellId != null) ? IssManaAndSpells.getSpellManaCost(spellId, rank, reductionPercent) : 0;
    }

    public static float getSpellCooldownSeconds(ResourceLocation spellId) {
        return (isLoaded() && spellId != null) ? IssManaAndSpells.getSpellCooldownSeconds(spellId) : 0.0f;
    }

    public static int getDefaultMaxLevel(ResourceLocation spellId) {
        return (spellId != null && isLoaded()) ? IssManaAndSpells.getDefaultMaxLevel(spellId) : 5;
    }

    public static String resolveRoleKey(ResourceLocation spellId) {
        return spellId == null ? "attack" : IssManaAndSpells.resolveRoleKey(spellId.getPath());
    }

    public static boolean isAttackSpell(ResourceLocation spellId) {
        return "attack".equals(resolveRoleKey(spellId));
    }

    public static List<MagicSpellView> listMagicSpells() {
        return isLoaded() ? IssProgressionAndStaff.listMagicSpells() : List.of();
    }

    public static void applyConfigToPlayer(ServerPlayer player, ProgressionConfig config) {
        if (player != null && config != null && isLoaded()) {
            IssProgressionAndStaff.applyConfigToPlayer(player, config);
        }
    }

    public static void applySlotGroupSynergyBonuses(ServerPlayer player, ProgressionConfig config) {
        if (player != null && config != null && isLoaded()) {
            IssProgressionAndStaff.applySlotGroupSynergyBonuses(player, config);
        }
    }

    public static boolean handleAction(
        ServerPlayer player,
        PlayerProgressionData data,
        ProgressionConfig config,
        ResourceLocation spellId,
        byte action
    ) {
        if (player == null || data == null || config == null || spellId == null || !isLoaded()) {
            return false;
        }
        return IssProgressionAndStaff.handleAction(player, data, config, spellId, action);
    }

    public static boolean isSpellLearnedForPlayer(
        PlayerProgressionData data,
        ProgressionConfig config,
        ResourceLocation spellId
    ) {
        return data != null && config != null && spellId != null && isLoaded()
            && IssProgressionAndStaff.isSpellLearnedForPlayer(data, config, spellId);
    }

    public static String getActiveWeaponCastAbilityId(Player player) {
        return (player != null && isLoaded()) ? IssCombatHooks.getActiveWeaponCastAbilityId(player) : null;
    }

    public static void castBuiltInSlot(ServerPlayer player, int slot) {
        if (player != null && isLoaded()) {
            IssProgressionAndStaff.castBuiltInSlot(player, slot);
        }
    }

    public static boolean isRooted(LivingEntity entity) {
        return entity != null && isLoaded() && IssProgressionAndStaff.isRooted(entity);
    }

    public static void breakRoots(LivingEntity entity) {
        if (entity != null && isLoaded()) {
            IssProgressionAndStaff.breakRoots(entity);
        }
    }

    public static void castWeaponRootSpell(ServerPlayer player) {
        if (player != null && isLoaded()) {
            IssProgressionAndStaff.castWeaponRootSpell(player);
        }
    }

    public static boolean isGenericIronsStaff(ItemStack stack) {
        return isLoaded()
            && stack != null
            && !stack.isEmpty()
            && !(stack.getItem() instanceof com.swampwanderer.item.HiveCrookItem)
            && IssCombatHooks.isStaffItem(stack);
    }

    public static List<ResourceLocation> getStaffBoundSpells(ItemStack stack) {
        List<ResourceLocation> out = new ArrayList<>(STAFF_WHEEL_SLOTS);
        for (int i = 0; i < STAFF_WHEEL_SLOTS; i++) {
            out.add(null);
        }
        if (stack == null || stack.isEmpty()) {
            return out;
        }
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) {
            return out;
        }
        CompoundTag tag = customData.copyTag();
        if (tag.contains(TAG_STAFF_SPELLS, Tag.TAG_LIST)) {
            ListTag list = tag.getList(TAG_STAFF_SPELLS, Tag.TAG_STRING);
            for (int i = 0; i < Math.min(STAFF_WHEEL_SLOTS, list.size()); i++) {
                String s = list.getString(i);
                if (s != null && !s.isBlank()) {
                    out.set(i, ResourceLocation.tryParse(s));
                }
            }
        }
        return out;
    }

    public static int getStaffSelectedSlot(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) {
            return 0;
        }
        return Math.max(0, Math.min(STAFF_WHEEL_SLOTS - 1, customData.copyTag().getInt(TAG_STAFF_SEL)));
    }

    static void saveStaffData(ItemStack stack, List<ResourceLocation> spells, int selectedSlot) {
        CustomData.update(
            DataComponents.CUSTOM_DATA,
            stack,
            tag -> {
                ListTag list = new ListTag();
                for (int i = 0; i < STAFF_WHEEL_SLOTS; i++) {
                    ResourceLocation id = i < spells.size() ? spells.get(i) : null;
                    list.add(StringTag.valueOf(id != null ? id.toString() : ""));
                }
                tag.put(TAG_STAFF_SPELLS, list);
                tag.putInt(TAG_STAFF_SEL, Math.max(0, Math.min(STAFF_WHEEL_SLOTS - 1, selectedSlot)));
            }
        );
    }

    public static void handleStaffWheelAction(ServerPlayer player, byte action, int slot, String spellIdStr) {
        if (player != null && isLoaded()) {
            IssProgressionAndStaff.handleStaffWheelAction(player, action, slot, spellIdStr);
        }
    }

    public static void castHiveCrookSpell(ServerPlayer player, int spellIndex) {
        if (player != null && isLoaded()) {
            IssProgressionAndStaff.castHiveCrookSpell(player, spellIndex);
        }
    }

    private static final class ClientOnly {
        private static float getClientCooldownPercent(ResourceLocation spellId) {
            var spell = io.redspace.ironsspellbooks.api.registry.SpellRegistry.getSpell(spellId);
            if (spell == null) {
                return 0.0f;
            }
            return io.redspace.ironsspellbooks.player.ClientMagicData.getCooldownPercent(spell);
        }

        private static int getClientMana() {
            return io.redspace.ironsspellbooks.player.ClientMagicData.getPlayerMana();
        }
    }
}
