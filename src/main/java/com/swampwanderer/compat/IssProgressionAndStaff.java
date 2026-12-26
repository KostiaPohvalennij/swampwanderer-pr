package com.swampwanderer.compat;

import com.swampwanderer.classes.ClassRules;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.item.TwinBogIronFangsItem;
import com.swampwanderer.item.TwinBogIronFangsOffhandItem;
import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionAttachments;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import com.swampwanderer.progression.ProgressionConfigManager;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SchoolRegistry;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.SchoolType;
import io.redspace.ironsspellbooks.entity.spells.root.RootEntity;
import io.redspace.ironsspellbooks.network.casting.UpdateCastingStatePacket;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Iron's Spellbooks progression catalog, slot-group synergy, built-in slot casting,
 * weapon spells (Root / Hive-Crook), and staff spell wheel server logic.
 * Zero client imports — safe on dedicated server.
 */
final class IssProgressionAndStaff {
    private IssProgressionAndStaff() {}

    static List<MagicSpellView> listMagicSpells() {
        List<MagicSpellView> out = new ArrayList<>();
        for (AbstractSpell spell : SpellRegistry.REGISTRY) {
            if (spell == null || !spell.isEnabled()) {
                continue;
            }
            ResourceLocation id = spell.getSpellResource();
            if (id == null || "none".equals(id.getPath()) || "creeper_revenge".equals(id.getPath()) || "root".equals(id.getPath())) {
                continue;
            }
            String path = id.getPath();
            String roleKey = IssManaAndSpells.resolveRoleKey(path);
            SchoolType school = spell.getSchoolType();
            String schoolKey = school != null && school.getId() != null ? school.getId().getPath() : "other";
            Component roleName = Component.translatable("magic_role.swampwanderer." + roleKey);
            Component schoolName = school != null ? school.getDisplayName() : Component.literal(schoolKey);
            Component displayName = spell.getDisplayName(null);
            Component description = Component.translatable("spell." + id.getNamespace() + "." + path + ".guide");
            out.add(new MagicSpellView(
                id,
                roleKey,
                schoolKey,
                roleName,
                schoolName,
                displayName,
                description,
                IssManaAndSpells.roleColor(roleKey),
                spell.getSpellIconResource()
            ));
        }
        out.sort(Comparator.comparingInt((MagicSpellView v) -> IssManaAndSpells.roleOrder(v.roleKey()))
            .thenComparing(v -> v.displayName().getString(), String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    static void applyConfigToPlayer(ServerPlayer player, ProgressionConfig config) {
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        for (AbstractSpell spell : SpellRegistry.REGISTRY) {
            if (spell == null || !spell.isEnabled()) {
                continue;
            }
            ResourceLocation id = spell.getSpellResource();
            if (id == null || "none".equals(id.getPath())) {
                continue;
            }
            ActiveRule rule = config.getMagicRule(id);
            if (rule.mode() == SkillAvailability.ALWAYS_ACTIVE || rule.mode() == SkillAvailability.STARTER_LEARNED) {
                if (data.getMagicRank(id) < 1) {
                    data.setMagicRank(id, 1);
                }
            }
        }
        applySlotGroupSynergyBonuses(player, config);
    }

    private static ResourceLocation synergyModifierId(ResourceLocation schoolId) {
        return ResourceLocation.fromNamespaceAndPath(
            "swampwanderer",
            "magic_group_synergy_" + schoolId.getNamespace() + "_" + schoolId.getPath()
        );
    }

    static void applySlotGroupSynergyBonuses(ServerPlayer player, ProgressionConfig config) {
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        int unlockedSlots = data.getUnlockedSpellSlotCount(config);
        double bonusPerGroup = Math.max(0, config.getMagicGroupSynergyPercent()) / 100.0;

        Map<ResourceLocation, Integer> schoolGroupCounts = new HashMap<>();
        for (int g = 0; g < 4; g++) {
            int base = g * 3;
            if (base + 2 >= unlockedSlots) {
                continue;
            }
            ResourceLocation groupSchoolId = null;
            boolean match = true;
            for (int k = 0; k < 3; k++) {
                ResourceLocation spellId = data.getEquippedSpellInSlot(base + k);
                if (spellId == null || !isSpellLearnedForPlayer(data, config, spellId)) {
                    match = false;
                    break;
                }
                AbstractSpell spell = SpellRegistry.getSpell(spellId);
                SchoolType school = (spell != null && spell.isEnabled()) ? spell.getSchoolType() : null;
                ResourceLocation sid = school != null ? school.getId() : null;
                if (sid == null) {
                    match = false;
                    break;
                }
                if (groupSchoolId == null) {
                    groupSchoolId = sid;
                } else if (!groupSchoolId.equals(sid)) {
                    match = false;
                    break;
                }
            }
            if (match && groupSchoolId != null) {
                schoolGroupCounts.merge(groupSchoolId, 1, Integer::sum);
            }
        }

        // Always remove previous synergy modifiers on every school first so bonuses never stack/leak
        for (SchoolType school : SchoolRegistry.REGISTRY) {
            if (school == null || school.getId() == null) {
                continue;
            }
            ResourceLocation schoolId = school.getId();
            ResourceLocation attrId = ResourceLocation.fromNamespaceAndPath(
                schoolId.getNamespace(), schoolId.getPath() + "_spell_power"
            );
            var attrHolder = BuiltInRegistries.ATTRIBUTE.getHolder(attrId);
            if (attrHolder.isEmpty()) {
                continue;
            }
            AttributeInstance inst = player.getAttribute(attrHolder.get());
            if (inst == null) {
                continue;
            }
            ResourceLocation modId = synergyModifierId(schoolId);
            inst.removeModifier(modId);
            int count = schoolGroupCounts.getOrDefault(schoolId, 0);
            if (count > 0 && bonusPerGroup > 0.0) {
                inst.addTransientModifier(new AttributeModifier(
                    modId,
                    count * bonusPerGroup,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE
                ));
            }
        }
    }

    static boolean isSpellLearnedForPlayer(
        PlayerProgressionData data,
        ProgressionConfig config,
        ResourceLocation spellId
    ) {
        AbstractSpell spell = SpellRegistry.getSpell(spellId);
        if (spell == null || !spell.isEnabled()) {
            return false;
        }
        ActiveRule rule = config.getMagicRule(spellId);
        if (rule.mode() == SkillAvailability.DISABLED) {
            return false;
        }
        return rule.mode() == SkillAvailability.ALWAYS_ACTIVE
            || rule.mode() == SkillAvailability.STARTER_LEARNED
            || data.getMagicRank(spellId) > 0;
    }

    static void castBuiltInSlot(ServerPlayer player, int slot) {
        if (!player.isAlive() || player.isSpectator()
            || com.swampwanderer.combat.BloodsandBastionCombat.isPlayerControlsLocked(player)) {
            return;
        }
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        ProgressionConfig config = ProgressionConfigManager.get();
        int maxSlots = data.getUnlockedSpellSlotCount(config);
        if (slot < 0 || slot >= maxSlots) {
            return;
        }
        ResourceLocation spellId = data.getEquippedSpellInSlot(slot);
        if (spellId == null || !isSpellLearnedForPlayer(data, config, spellId)) {
            return;
        }
        AbstractSpell spell = SpellRegistry.getSpell(spellId);
        if (spell == null) {
            return;
        }
        int allowedMax = ClassRules.getEffectiveMagicMaxLevel(data, spellId, spell.getMaxLevel());
        int rank = Math.max(1, Math.min(data.getMagicRank(spellId), allowedMax));
        spell.attemptInitiateCast(
            ItemStack.EMPTY,
            rank,
            player.level(),
            player,
            CastSource.SPELLBOOK,
            true,
            "swampwanderer_slot_" + slot
        );
    }

    static boolean isRooted(LivingEntity entity) {
        Entity vehicle = entity.getVehicle();
        return vehicle instanceof RootEntity;
    }

    static void breakRoots(LivingEntity entity) {
        Entity vehicle = entity.getVehicle();
        if (vehicle instanceof RootEntity root) {
            entity.stopRiding();
            root.discard();
        }
    }

    static void castWeaponRootSpell(ServerPlayer player) {
        boolean holdingFangs = player.getMainHandItem().getItem() instanceof TwinBogIronFangsItem
            || player.getOffhandItem().getItem() instanceof TwinBogIronFangsOffhandItem;
        if (!holdingFangs) {
            return;
        }
        AbstractSpell rootSpell = SpellRegistry.getSpell(IssCombatHooks.ROOT_SPELL_ID);
        if (rootSpell == null || !rootSpell.isEnabled()) {
            return;
        }
        int maxLvl = Math.max(1, rootSpell.getMaxLevel());
        IssCombatHooks.ACTIVE_WEAPON_ROOT_CASTERS.add(player.getUUID());
        try {
            com.swampwanderer.combat.WeaponAbilitySystem.run(player, "twin_bog_iron_fangs:root", () -> {
                boolean initiated = rootSpell.attemptInitiateCast(
                    player.getMainHandItem(),
                    maxLvl,
                    player.level(),
                    player,
                    CastSource.SPELLBOOK,
                    true,
                    "swampwanderer_weapon_root"
                );
                if (initiated) {
                    MagicData magic = MagicData.getPlayerMagicData(player);
                    if (magic.isCasting()) {
                        magic.initiateCast(rootSpell, maxLvl, 5, CastSource.SPELLBOOK, "swampwanderer_weapon_root");
                        PacketDistributor.sendToPlayer(
                            player,
                            new UpdateCastingStatePacket(rootSpell.getSpellId(), maxLvl, 5, CastSource.SPELLBOOK, "swampwanderer_weapon_root")
                        );
                    }
                }
            });
        } finally {
            IssCombatHooks.ACTIVE_WEAPON_ROOT_CASTERS.remove(player.getUUID());
        }
    }

    static void handleStaffWheelAction(ServerPlayer player, byte action, int slot, String spellIdStr) {
        if (!player.isAlive() || player.isSpectator() || slot < 0 || slot >= IronsSpellbooksCompat.STAFF_WHEEL_SLOTS) {
            return;
        }
        ItemStack staffStack = ItemStack.EMPTY;
        if (IronsSpellbooksCompat.isGenericIronsStaff(player.getMainHandItem())) {
            staffStack = player.getMainHandItem();
        } else if (IronsSpellbooksCompat.isGenericIronsStaff(player.getOffhandItem())) {
            staffStack = player.getOffhandItem();
        }
        if (staffStack.isEmpty()) {
            return;
        }
        List<ResourceLocation> bound = IronsSpellbooksCompat.getStaffBoundSpells(staffStack);
        int sel = IronsSpellbooksCompat.getStaffSelectedSlot(staffStack);
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        ProgressionConfig config = ProgressionConfigManager.get();

        if (action == IronsSpellbooksCompat.STAFF_ACTION_SELECT) {
            IronsSpellbooksCompat.saveStaffData(staffStack, bound, slot);
            return;
        }
        if (action == IronsSpellbooksCompat.STAFF_ACTION_CLEAR) {
            bound.set(slot, null);
            IronsSpellbooksCompat.saveStaffData(staffStack, bound, sel);
            return;
        }
        if (action == IronsSpellbooksCompat.STAFF_ACTION_BIND) {
            ResourceLocation spellId = ResourceLocation.tryParse(spellIdStr != null ? spellIdStr : "");
            if (spellId == null || !isSpellLearnedForPlayer(data, config, spellId)) {
                return;
            }
            bound.set(slot, spellId);
            IronsSpellbooksCompat.saveStaffData(staffStack, bound, slot);
            return;
        }
        if (action == IronsSpellbooksCompat.STAFF_ACTION_CAST) {
            if (com.swampwanderer.combat.BloodsandBastionCombat.isPlayerControlsLocked(player)) {
                return;
            }
            ResourceLocation spellId = bound.get(slot);
            if (spellId == null || !isSpellLearnedForPlayer(data, config, spellId)) {
                return;
            }
            AbstractSpell spell = SpellRegistry.getSpell(spellId);
            if (spell == null || !spell.isEnabled()) {
                return;
            }
            int maxLvl = Math.max(1, spell.getMaxLevel());
            int allowedMax = ClassRules.getEffectiveMagicMaxLevel(data, spellId, maxLvl);
            int spellLevel = Math.max(1, Math.min(Math.max(1, data.getMagicRank(spellId)), allowedMax));
            spell.attemptInitiateCast(
                staffStack,
                spellLevel,
                player.level(),
                player,
                CastSource.SPELLBOOK,
                true,
                "swampwanderer_staff_wheel"
            );
        }
    }

    static void castHiveCrookSpell(ServerPlayer player, int spellIndex) {
        if (!player.isAlive() || player.isSpectator()
                || spellIndex < 0 || spellIndex >= IronsSpellbooksCompat.HIVE_CROOK_SPELLS.size()) {
            return;
        }
        ItemStack staffStack = ItemStack.EMPTY;
        if (player.getMainHandItem().getItem() instanceof com.swampwanderer.item.HiveCrookItem) {
            staffStack = player.getMainHandItem();
        } else if (player.getOffhandItem().getItem() instanceof com.swampwanderer.item.HiveCrookItem) {
            staffStack = player.getOffhandItem();
        }
        if (staffStack.isEmpty()) {
            return;
        }
        ResourceLocation spellId = IronsSpellbooksCompat.HIVE_CROOK_SPELLS.get(spellIndex);
        AbstractSpell spell = SpellRegistry.getSpell(spellId);
        if (spell == null || !spell.isEnabled()) {
            return;
        }
        int maxLvl = Math.max(1, spell.getMaxLevel());
        int spellLevel = Math.min(5, maxLvl);
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        if (data != null) {
            int allowedMax = ClassRules.getEffectiveMagicMaxLevel(data, spellId, maxLvl);
            int playerRank = Math.min(data.getMagicRank(spellId), allowedMax);
            if (playerRank > spellLevel) {
                spellLevel = playerRank;
            }
        }
        final ItemStack finalStaffStack = staffStack;
        final int finalSpellLevel = spellLevel;
        IssCombatHooks.ACTIVE_HIVE_CROOK_CASTERS.add(player.getUUID());
        try {
            com.swampwanderer.combat.WeaponAbilitySystem.run(player, "hive_crook:" + spellId.getPath(), () ->
                spell.attemptInitiateCast(
                    finalStaffStack,
                    finalSpellLevel,
                    player.level(),
                    player,
                    CastSource.SPELLBOOK,
                    true,
                    "swampwanderer_hive_crook"
                )
            );
        } finally {
            IssCombatHooks.ACTIVE_HIVE_CROOK_CASTERS.remove(player.getUUID());
        }
    }

    static boolean handleAction(
        ServerPlayer player,
        PlayerProgressionData data,
        ProgressionConfig config,
        ResourceLocation spellId,
        byte action
    ) {
        if (action != IronsSpellbooksCompat.ACTION_UPGRADE) {
            return false;
        }
        AbstractSpell spell = SpellRegistry.getSpell(spellId);
        if (spell == null || !spell.isEnabled()) {
            return false;
        }
        ActiveRule rule = config.getMagicRule(spellId);
        if (rule.mode() == SkillAvailability.DISABLED) {
            return false;
        }
        int allowedMax = ClassRules.getEffectiveMagicMaxLevel(data, spellId, rule.maxLevel());
        int currentRank = Math.min(data.getMagicRank(spellId), allowedMax);
        if (currentRank <= 0 && (rule.mode() == SkillAvailability.ALWAYS_ACTIVE || rule.mode() == SkillAvailability.STARTER_LEARNED)) {
            currentRank = 1;
        }
        if (currentRank >= allowedMax) {
            return false;
        }
        if (currentRank == 0) {
            if (rule.mode() == SkillAvailability.LEARNABLE && !data.isMagicScrollUnlocked(spellId)) {
                return false;
            }
            for (ResourceLocation depId : config.getMagicPrerequisites(spellId)) {
                ActiveRule depRule = config.getMagicRule(depId);
                if (depRule.mode() == SkillAvailability.DISABLED) {
                    continue;
                }
                int depRank = data.getMagicRank(depId);
                boolean depUnlocked = depRank > 0
                    || depRule.mode() == SkillAvailability.ALWAYS_ACTIVE
                    || depRule.mode() == SkillAvailability.STARTER_LEARNED;
                if (!depUnlocked) {
                    return false;
                }
            }
        }
        int cost = rule.pointCost();
        if (data.getMagicPoints() < cost) {
            return false;
        }
        data.addMagicPoints(-cost);
        data.setMagicRank(spellId, currentRank + 1);
        return true;
    }
}
