package com.swampwanderer.compat;

import com.swampwanderer.classes.ClassCombatCoreHandler;
import com.swampwanderer.classes.ClassRules;
import com.swampwanderer.compat.IronsSpellbooksCompat.GrimoireBuff;
import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionAttachments;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import com.swampwanderer.progression.ProgressionConfigManager;
import com.swampwanderer.progression.ProgressionNetwork;
import io.redspace.ironsspellbooks.api.events.ChangeManaEvent;
import io.redspace.ironsspellbooks.api.events.SpellCooldownAddedEvent;
import io.redspace.ironsspellbooks.api.events.SpellDamageEvent;
import io.redspace.ironsspellbooks.api.events.SpellHealEvent;
import io.redspace.ironsspellbooks.api.events.SpellOnCastEvent;
import io.redspace.ironsspellbooks.api.events.SpellPreCastEvent;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.spells.SpellData;
import io.redspace.ironsspellbooks.entity.spells.root.RootEntity;
import io.redspace.ironsspellbooks.item.Scroll;
import io.redspace.ironsspellbooks.item.SpellBook;
import io.redspace.ironsspellbooks.item.weapons.StaffItem;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;

/**
 * Iron's Spellbooks combat/event hooks, grimoire buff matching, and scroll learning.
 * Zero client imports — safe on dedicated server.
 */
final class IssCombatHooks {
    static final ResourceLocation ROOT_SPELL_ID = ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "root");
    static final Set<UUID> ACTIVE_WEAPON_ROOT_CASTERS = ConcurrentHashMap.newKeySet();
    static final Set<UUID> ACTIVE_HIVE_CROOK_CASTERS = ConcurrentHashMap.newKeySet();

    private IssCombatHooks() {}

    static boolean isStaffItem(ItemStack stack) {
        return stack.getItem() instanceof StaffItem;
    }

    static GrimoireBuff getBuffForStack(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof SpellBook)) {
            return null;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        GrimoireBuffConfig.GrimoireEntry e = GrimoireBuffConfig.get().getForBookPath(itemId.getPath());
        return new GrimoireBuff(
            e.roleKey != null ? e.roleKey : "",
            e.schoolKey != null ? e.schoolKey : "",
            e.damagePct,
            e.bonusLevel,
            e.cooldownPct,
            e.manaPct
        );
    }

    static GrimoireBuff getActiveGrimoireBuff(Player player) {
        if (player == null) {
            return null;
        }
        GrimoireBuff main = getBuffForStack(player.getMainHandItem());
        if (main != null) {
            return main;
        }
        GrimoireBuff off = getBuffForStack(player.getOffhandItem());
        if (off != null) {
            return off;
        }
        if (ModList.get().isLoaded("curios")) {
            Optional<SlotResult> curio = CuriosApi.getCuriosInventory(player)
                .flatMap(inv -> inv.findFirstCurio(st -> st.getItem() instanceof SpellBook));
            if (curio.isPresent()) {
                return getBuffForStack(curio.get().stack());
            }
        }
        return null;
    }

    static boolean matchesBuff(GrimoireBuff buff, AbstractSpell spell) {
        if (buff == null || spell == null || spell.getSpellResource() == null) {
            return false;
        }
        String role = IssManaAndSpells.resolveRoleKey(spell.getSpellResource().getPath());
        String school = spell.getSchoolType() != null && spell.getSchoolType().getId() != null
            ? spell.getSchoolType().getId().getPath()
            : "";
        return (!buff.roleKey().isEmpty() && buff.roleKey().equals(role))
            || (!buff.schoolKey().isEmpty() && buff.schoolKey().equals(school));
    }

    static String getActiveWeaponCastAbilityId(Player player) {
        if (!(player instanceof ServerPlayer sp)) {
            return null;
        }
        MagicData magic = MagicData.getPlayerMagicData(sp);
        if (magic == null || !magic.isCasting()) {
            return null;
        }
        String slot = magic.getCastingEquipmentSlot();
        if ("swampwanderer_weapon_root".equals(slot)) {
            return "twin_bog_iron_fangs:root";
        }
        if ("swampwanderer_hive_crook".equals(slot)) {
            String spellIdStr = magic.getCastingSpellId();
            ResourceLocation spellId = spellIdStr != null ? ResourceLocation.tryParse(spellIdStr) : null;
            return spellId != null ? "hive_crook:" + spellId.getPath() : "hive_crook:spell";
        }
        return null;
    }

    static void registerHooks() {
        NeoForge.EVENT_BUS.addListener((ChangeManaEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer sp
                    && (sp.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD)
                        || sp.getPersistentData().getBoolean("swampwanderer_shadow_step_hold"))
                    && event.getNewMana() > event.getOldMana()) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (event.getLevel().isClientSide() || !(event.getEntity() instanceof RootEntity root)) {
                return;
            }
            if (!root.getPersistentData().getBoolean("swampwanderer_dur_scaled")) {
                CompoundTag nbt = new CompoundTag();
                root.addAdditionalSaveData(nbt);
                int dur = nbt.getInt("Duration");
                if (dur > 0) {
                    root.setDuration(Math.max(10, Math.round(dur / 3.0f)));
                }
                root.getPersistentData().putBoolean("swampwanderer_dur_scaled", true);
            }
        });

        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem event) -> {
            if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)) {
                return;
            }
            ItemStack stack = event.getItemStack();
            if (!(stack.getItem() instanceof Scroll)) {
                return;
            }
            ISpellContainer container = ISpellContainer.get(stack);
            if (container == null || container.isEmpty()) {
                return;
            }
            SpellData spellData = container.getSpellAtIndex(0);
            if (spellData == null || spellData.getSpell() == null || !spellData.getSpell().isEnabled()) {
                return;
            }
            ResourceLocation spellId = spellData.getSpell().getSpellResource();
            if (ROOT_SPELL_ID.equals(spellId)) {
                return;
            }
            ProgressionConfig config = ProgressionConfigManager.get();
            if (config.getMagicRule(spellId).mode() != SkillAvailability.LEARNABLE) {
                return;
            }
            PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
            if (!data.isMagicScrollUnlocked(spellId)) {
                data.unlockMagicScroll(spellId);
                if (data.getMagicRank(spellId) <= 0) {
                    data.setMagicRank(spellId, 1);
                }
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                player.level().playSound(
                    null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.9f, 1.15f
                );
                player.displayClientMessage(
                    Component.literal("Вивчено заклинання: ")
                        .append(spellData.getSpell().getDisplayName(player))
                        .append("! Тепер його можна прокачувати.")
                        .withStyle(ChatFormatting.GOLD),
                    true
                );
                ProgressionNetwork.syncTo(player);
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        });

        NeoForge.EVENT_BUS.addListener((SpellPreCastEvent event) -> {
            if (!(event.getEntity() instanceof ServerPlayer player)) {
                return;
            }
            ResourceLocation spellId = ResourceLocation.tryParse(event.getSpellId());
            if (spellId == null) {
                return;
            }
            if (ROOT_SPELL_ID.equals(spellId)) {
                if (!ACTIVE_WEAPON_ROOT_CASTERS.contains(player.getUUID())) {
                    event.setCanceled(true);
                    player.displayClientMessage(
                        Component.literal("Заклинання коренів доступне лише через Парні Іржаві Болотні Ікла.").withStyle(ChatFormatting.DARK_GREEN),
                        true
                    );
                }
                return;
            }
            if (ACTIVE_HIVE_CROOK_CASTERS.contains(player.getUUID()) && IronsSpellbooksCompat.HIVE_CROOK_SPELLS.contains(spellId)) {
                return;
            }
            ProgressionConfig config = ProgressionConfigManager.get();
            ActiveRule rule = config.getMagicRule(spellId);
            if (rule.mode() == SkillAvailability.DISABLED) {
                event.setCanceled(true);
                player.displayClientMessage(
                    Component.translatable("message.swampwanderer.magic_disabled").withStyle(ChatFormatting.RED),
                    true
                );
                return;
            }
            if (rule.mode() == SkillAvailability.LEARNABLE && event.getCastSource() != CastSource.SCROLL) {
                PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
                if (data.getMagicRank(spellId) <= 0) {
                    event.setCanceled(true);
                    player.displayClientMessage(
                        Component.translatable("message.swampwanderer.magic_locked").withStyle(ChatFormatting.GOLD),
                        true
                    );
                }
            }
        });

        NeoForge.EVENT_BUS.addListener((SpellOnCastEvent event) -> {
            if (!(event.getEntity() instanceof ServerPlayer player)) {
                return;
            }
            ResourceLocation spellId = ResourceLocation.tryParse(event.getSpellId());
            if (spellId == null) {
                return;
            }
            ProgressionConfig config = ProgressionConfigManager.get();
            ActiveRule rule = config.getMagicRule(spellId);
            if (rule.mode() == SkillAvailability.DISABLED) {
                return;
            }
            com.swampwanderer.item.ElementalEndgameArmorItem.triggerEquippedBonus(player);
            PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
            int rank = Math.min(data.getMagicRank(spellId), ClassRules.getEffectiveMagicMaxLevel(data, spellId, rule.maxLevel()));
            if (rank <= 0 && (rule.mode() == SkillAvailability.ALWAYS_ACTIVE || rule.mode() == SkillAvailability.STARTER_LEARNED)) {
                rank = 1;
            }
            String waId = com.swampwanderer.combat.WeaponAbilitySystem.getActiveAbilityId(player);
            boolean allowClassRes = (waId == null) || com.swampwanderer.combat.WeaponAbilitySystem.allowsClassResource(waId);
            boolean allowClassTriggers = (waId == null) || com.swampwanderer.combat.WeaponAbilitySystem.allowsClassTriggers(waId);
            int reductionPct = rank > 0 ? rank * rule.reductionPerLevelPercent() : 0;
            if (allowClassRes
                && ClassRules.INVISIBILITY_SPELL_ID.equals(spellId)
                && ClassRules.hasFullInvisibilityUnlocked(data)) {
                reductionPct += 50;
            }

            AbstractSpell spell = SpellRegistry.getSpell(spellId);
            GrimoireBuff buff = getActiveGrimoireBuff(player);
            if (matchesBuff(buff, spell)) {
                reductionPct += buff.manaPct();
                if (buff.bonusLevel() > 0) {
                    event.setSpellLevel(event.getSpellLevel() + buff.bonusLevel());
                }
            }
            if (reductionPct > 0) {
                float factor = Math.max(0.20f, 1.0f - (reductionPct / 100.0f));
                event.setManaCost(Math.max(0, Math.round(event.getManaCost() * factor)));
            }
            double reforgeManaPenalty = com.swampwanderer.reforge.ReforgeHelper.collectEquippedBonuses(player).manaCostPenalty();
            if (reforgeManaPenalty > 0.001) {
                event.setManaCost(Math.max(0, Math.round(event.getManaCost() * (float) (1.0 + reforgeManaPenalty))));
            }
            event.setManaCost(ClassCombatCoreHandler.modifySpellManaCost(player, spellId, event.getManaCost()));
            if (allowClassRes) {
                event.setManaCost(com.swampwanderer.classes.ClassDuelistHandler.applyFocusManaReduction(player, event.getManaCost()));
            }
            if (allowClassTriggers) {
                com.swampwanderer.classes.ClassDuelistHandler.onSpellCast(
                    player,
                    spellId,
                    event.getSpellLevel(),
                    event.getSchoolType() != null ? event.getSchoolType().getId() : null
                );
                com.swampwanderer.item.BattlemageArmorItem.onSpellCast(player);
            }
            ClassCombatCoreHandler.recordSupportSpellCast(player, spellId);
        });

        NeoForge.EVENT_BUS.addListener((SpellCooldownAddedEvent.Pre event) -> {
            if (!(event.getEntity() instanceof ServerPlayer player)) {
                return;
            }
            if (event.getSpell() != null && ROOT_SPELL_ID.equals(event.getSpell().getSpellResource())) {
                event.setEffectiveCooldown(Math.max(1, Math.round(event.getEffectiveCooldown() / 3.0f)));
                return;
            }
            String waId = com.swampwanderer.combat.WeaponAbilitySystem.getActiveAbilityId(player);
            boolean allowClassCd = (waId == null) || com.swampwanderer.combat.WeaponAbilitySystem.allowsClassCooldown(waId);
            if (allowClassCd && event.getSpell() != null && ClassRules.INVISIBILITY_SPELL_ID.equals(event.getSpell().getSpellResource())) {
                PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
                if (ClassRules.hasFullInvisibilityUnlocked(data)) {
                    event.setEffectiveCooldown(Math.max(1, Math.round(event.getEffectiveCooldown() * 0.65f)));
                    return;
                }
            }
            GrimoireBuff buff = getActiveGrimoireBuff(player);
            int cd = event.getEffectiveCooldown();
            if (buff != null && buff.cooldownPct() > 0 && matchesBuff(buff, event.getSpell())) {
                float factor = Math.max(0.25f, 1.0f - (buff.cooldownPct() / 100.0f));
                cd = Math.max(1, Math.round(cd * factor));
            }
            if (event.getSpell() != null) {
                String schoolPath = (event.getSpell().getSchoolType() != null && event.getSpell().getSchoolType().getId() != null)
                    ? event.getSpell().getSchoolType().getId().getPath()
                    : null;
                cd = ClassCombatCoreHandler.modifySpellCooldown(player, event.getSpell().getSpellResource(), schoolPath, cd);
            }
            event.setEffectiveCooldown(cd);
        });

        NeoForge.EVENT_BUS.addListener((SpellHealEvent event) -> {
            ClassCombatCoreHandler.recordSpellHeal(event.getEntity(), event.getTargetEntity(), event.getHealAmount());
        });

        NeoForge.EVENT_BUS.addListener((SpellDamageEvent event) -> {
            if (event.getSpellDamageSource() == null) {
                return;
            }
            if (!(event.getSpellDamageSource().getEntity() instanceof ServerPlayer attacker)) {
                return;
            }
            if (com.swampwanderer.classes.ClassDuelistHandler.isArcaneEchoDamage(attacker, event.getSpellDamageSource())) {
                return;
            }
            AbstractSpell spell = event.getSpellDamageSource().spell();
            GrimoireBuff buff = getActiveGrimoireBuff(attacker);
            float dmg = event.getAmount();
            if (buff != null && buff.damagePct() > 0 && matchesBuff(buff, spell)) {
                dmg *= (1.0f + buff.damagePct() / 100.0f);
            }
            ResourceLocation spellId = spell != null ? spell.getSpellResource() : null;
            String schoolPath = (spell != null && spell.getSchoolType() != null && spell.getSchoolType().getId() != null)
                ? spell.getSchoolType().getId().getPath()
                : null;
            String waId = com.swampwanderer.combat.WeaponAbilitySystem.getAbilityId(event.getSpellDamageSource());
            if (waId == null) {
                waId = com.swampwanderer.combat.WeaponAbilitySystem.getActiveAbilityId(attacker);
            }
            if (waId == null || com.swampwanderer.combat.WeaponAbilitySystem.allowsClassDamage(waId)) {
                dmg = ClassCombatCoreHandler.modifySpellDamage(attacker, event.getEntity(), spellId, schoolPath, dmg);
            }
            event.setAmount(dmg);
            if (schoolPath != null && !schoolPath.isEmpty()) {
                com.swampwanderer.combat.ElementalReactionSystem.applyElement(event.getEntity(), attacker, schoolPath, dmg);
            }
        });

        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event) -> {
            ItemStack stack = event.getItemStack();
            if (IronsSpellbooksCompat.isGenericIronsStaff(stack)) {
                event.getToolTip().add(Component.translatable("tooltip.swampwanderer.staff_wheel.controls").withStyle(ChatFormatting.AQUA));
                List<ResourceLocation> bound = IronsSpellbooksCompat.getStaffBoundSpells(stack);
                boolean any = false;
                for (int i = 0; i < bound.size(); i++) {
                    ResourceLocation bid = bound.get(i);
                    if (bid != null) {
                        any = true;
                        event.getToolTip().add(Component.translatable(
                            "tooltip.swampwanderer.staff_wheel.slot",
                            i + 1,
                            Component.translatable("spell." + bid.getNamespace() + "." + bid.getPath())
                        ).withStyle(ChatFormatting.GREEN));
                    }
                }
                if (!any) {
                    event.getToolTip().add(Component.translatable("tooltip.swampwanderer.staff_wheel.empty").withStyle(ChatFormatting.DARK_GRAY));
                }
                return;
            }
            GrimoireBuff buff = getBuffForStack(stack);
            if (buff == null) {
                return;
            }
            event.getToolTip().add(Component.translatable("tooltip.swampwanderer.grimoire_header").withStyle(ChatFormatting.LIGHT_PURPLE));
            event.getToolTip().add(Component.translatable("tooltip.swampwanderer.grimoire_catalyst_hint").withStyle(ChatFormatting.DARK_GRAY));
            if (!buff.roleKey().isEmpty()) {
                event.getToolTip().add(Component.translatable(
                    "tooltip.swampwanderer.grimoire_role",
                    Component.translatable("magic_role.swampwanderer." + buff.roleKey())
                ).withStyle(ChatFormatting.AQUA));
            }
            if (!buff.schoolKey().isEmpty()) {
                event.getToolTip().add(Component.translatable(
                    "tooltip.swampwanderer.grimoire_school",
                    Component.translatable("school.irons_spellbooks." + buff.schoolKey())
                ).withStyle(ChatFormatting.GOLD));
            }
            if (buff.damagePct() > 0) {
                event.getToolTip().add(Component.translatable("tooltip.swampwanderer.grimoire_dmg", buff.damagePct()).withStyle(ChatFormatting.GREEN));
            }
            if (buff.bonusLevel() > 0) {
                event.getToolTip().add(Component.translatable("tooltip.swampwanderer.grimoire_lvl", buff.bonusLevel()).withStyle(ChatFormatting.GREEN));
            }
            if (buff.cooldownPct() > 0) {
                event.getToolTip().add(Component.translatable("tooltip.swampwanderer.grimoire_cd", buff.cooldownPct()).withStyle(ChatFormatting.GREEN));
            }
            if (buff.manaPct() > 0) {
                event.getToolTip().add(Component.translatable("tooltip.swampwanderer.grimoire_mana", buff.manaPct()).withStyle(ChatFormatting.GREEN));
            }
        });
    }
}
