package com.swampwanderer.classes;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.combat.WeaponAbilitySystem;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionAttachments;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Server-authoritative runtime handler for all 5 Duelist perks:
 * 1) "Чергування" (Alternation) — spell -> next normal melee hit +20%, CD = max(6s, 6s * baseDmg / 16).
 * 2) "Зосередження" (Focus) — 3 normal melee hits -> next ISS spell costs -25% mana.
 * 3) "Ритм" (Rhythm) — normal melee hits stack attack speed up to +10%; reset on taking damage.
 * 4) "Бліц" (Blitz) — close-range normal dodge reduces ISS spell cooldowns by 1s (5s ICD).
 * 5) "Танець клинка" (Blade Dance, final Lv 50) — 8s, every 3rd normal melee hit adds 30% damage of last spell's school.
 *    CD = clamp(baseDmg * 1.875, 20, 60) seconds.
 *
 * Strictly isolated from weapon abilities (revolver, teleport/backstab, Quen, weapon dodges, trident throw).
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID)
public final class ClassDuelistHandler {
    private static final ResourceLocation RHYTHM_SPD_MOD_ID =
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "class_duelist_rhythm_spd");
    private static final ResourceLocation BM_RESONANCE_SP_MOD_ID =
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "class_bm_resonance_sp");
    private static final ResourceLocation ISS_SPELL_POWER_ATTR =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "spell_power");
    private static final String TAG_ARCANE_ECHO = "swampwanderer_arcane_echo";

    private record PendingEcho(ResourceLocation spellId, int spellLevel, long execTick) {}

    private static final Map<UUID, ResourceLocation> LAST_SPELL_SCHOOL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> ALT_READY_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> ALT_CD_UNTIL = new ConcurrentHashMap<>();

    private static final Map<UUID, Integer> FOCUS_HITS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> FOCUS_EXPIRE_TICK = new ConcurrentHashMap<>();

    private static final Map<UUID, Integer> RHYTHM_STACKS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> RHYTHM_EXPIRE_TICK = new ConcurrentHashMap<>();

    private static final Map<UUID, Long> BLITZ_ICD_UNTIL = new ConcurrentHashMap<>();

    private static final Map<UUID, Long> BLADE_DANCE_END_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> BLADE_DANCE_HITS = new ConcurrentHashMap<>();
    private static final Set<UUID> IN_BLADE_DANCE_PROC = ConcurrentHashMap.newKeySet();

    // ── Battle Mage mirrored state ──
    private static final Map<UUID, Long> CONDUIT_READY_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> CONDUIT_CD_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> CONDUIT_ACTIVE_TICK = new ConcurrentHashMap<>();

    private static final Map<UUID, Integer> SHARPEN_SPELLS = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> SHARPEN_CHARGES = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> SHARPEN_EXPIRE_TICK = new ConcurrentHashMap<>();

    private static final Map<UUID, Integer> RESONANCE_STACKS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> RESONANCE_EXPIRE_TICK = new ConcurrentHashMap<>();

    private static final Map<UUID, Long> RETREAT_ICD_UNTIL = new ConcurrentHashMap<>();

    private static final Map<UUID, Long> ARCANE_BLADE_END_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> ARCANE_BLADE_SPELLS = new ConcurrentHashMap<>();
    private static final Map<UUID, List<PendingEcho>> PENDING_ARCANE_ECHOES = new ConcurrentHashMap<>();
    private static final Set<UUID> IN_ARCANE_BLADE_ECHO = ConcurrentHashMap.newKeySet();

    private ClassDuelistHandler() {}

    public static boolean isInBladeDanceProc(ServerPlayer player) {
        return player != null && IN_BLADE_DANCE_PROC.contains(player.getUUID());
    }

    public static boolean isInArcaneBladeEcho(ServerPlayer player) {
        return player != null && IN_ARCANE_BLADE_ECHO.contains(player.getUUID());
    }

    public static void clearAllRuntimeState() {
        LAST_SPELL_SCHOOL.clear();
        ALT_READY_UNTIL.clear();
        ALT_CD_UNTIL.clear();
        FOCUS_HITS.clear();
        FOCUS_EXPIRE_TICK.clear();
        RHYTHM_STACKS.clear();
        RHYTHM_EXPIRE_TICK.clear();
        BLITZ_ICD_UNTIL.clear();
        BLADE_DANCE_END_TICK.clear();
        BLADE_DANCE_HITS.clear();
        IN_BLADE_DANCE_PROC.clear();
        CONDUIT_READY_UNTIL.clear();
        CONDUIT_CD_UNTIL.clear();
        CONDUIT_ACTIVE_TICK.clear();
        SHARPEN_SPELLS.clear();
        SHARPEN_CHARGES.clear();
        SHARPEN_EXPIRE_TICK.clear();
        RESONANCE_STACKS.clear();
        RESONANCE_EXPIRE_TICK.clear();
        RETREAT_ICD_UNTIL.clear();
        ARCANE_BLADE_END_TICK.clear();
        ARCANE_BLADE_SPELLS.clear();
        PENDING_ARCANE_ECHOES.clear();
        IN_ARCANE_BLADE_ECHO.clear();
    }

    public static List<HudProcSnapshot> collectHudProcs(ServerPlayer player) {
        List<HudProcSnapshot> out = new ArrayList<>();
        if (player == null) {
            return out;
        }
        UUID id = player.getUUID();
        long now = player.level().getGameTime();
        int rStacks = RHYTHM_STACKS.getOrDefault(id, 0);
        Long rExp = RHYTHM_EXPIRE_TICK.get(id);
        if (rStacks > 0 && rExp != null && rExp > now) {
            out.add(new HudProcSnapshot("rhythm", "RT", rStacks, (int) (rExp - now), false));
        }
        Long altUntil = ALT_READY_UNTIL.get(id);
        if (altUntil != null && altUntil > now) {
            out.add(new HudProcSnapshot("alternation", "CH", 0, (int) (altUntil - now), false));
        }
        int fHits = FOCUS_HITS.getOrDefault(id, 0);
        Long fExp = FOCUS_EXPIRE_TICK.get(id);
        if (fHits > 0 && fExp != null && fExp > now) {
            out.add(new HudProcSnapshot("focus", "FC", fHits, (int) (fExp - now), false));
        }
        Long bdEnd = BLADE_DANCE_END_TICK.get(id);
        if (bdEnd != null && bdEnd > now) {
            out.add(new HudProcSnapshot("blade_dance", "BD", 0, (int) (bdEnd - now), false));
        }
        int resStacks = RESONANCE_STACKS.getOrDefault(id, 0);
        Long resExp = RESONANCE_EXPIRE_TICK.get(id);
        if (resStacks > 0 && resExp != null && resExp > now) {
            out.add(new HudProcSnapshot("resonance", "RS", resStacks, (int) (resExp - now), false));
        }
        Long cUntil = CONDUIT_READY_UNTIL.get(id);
        if (cUntil != null && cUntil > now) {
            out.add(new HudProcSnapshot("conduit", "PR", 0, (int) (cUntil - now), false));
        }
        int sCharges = SHARPEN_CHARGES.getOrDefault(id, 0);
        Long sExp = SHARPEN_EXPIRE_TICK.get(id);
        if (sCharges > 0 && sExp != null && sExp > now) {
            out.add(new HudProcSnapshot("sharpen", "ZT", sCharges, (int) (sExp - now), false));
        }
        Long abEnd = ARCANE_BLADE_END_TICK.get(id);
        if (abEnd != null && abEnd > now) {
            out.add(new HudProcSnapshot("arcane_blade", "AB", 0, (int) (abEnd - now), false));
        }
        return out;
    }

    public record HudProcSnapshot(String id, String badge, int stacks, int ticksLeft, boolean isCooldown) {}

    public static boolean isArcaneEchoDamage(ServerPlayer attacker, DamageSource source) {
        if (attacker != null && IN_ARCANE_BLADE_ECHO.contains(attacker.getUUID())) {
            return true;
        }
        return source != null
            && source.getDirectEntity() != null
            && source.getDirectEntity().getPersistentData().getBoolean(TAG_ARCANE_ECHO);
    }

    public static double getActiveConduitMultiplier(ServerPlayer player) {
        if (player == null) {
            return 1.0;
        }
        Long activeTick = CONDUIT_ACTIVE_TICK.get(player.getUUID());
        if (activeTick != null && activeTick == player.level().getGameTime()) {
            return 1.0 + ClassConfigManager.get().battleMagePerks.conduitSpellBonus;
        }
        return 1.0;
    }

    private static double calcScaledCooldownSec(double baseDmg, double baseCdSec, double refDmg, double minCdSec) {
        return Math.max(minCdSec, baseCdSec * (baseDmg / Math.max(1.0, refDmg)));
    }

    private static double calcFinalCooldownSec(double baseDmg, double perDmgSec, double minCdSec, double maxCdSec) {
        return Mth.clamp(baseDmg * perDmgSec, minCdSec, maxCdSec);
    }

    private static boolean isBattleMagePerkActive(ServerPlayer player, ClassPerk perk) {
        if (player == null || perk == null) {
            return false;
        }
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        PlayerClassData cd = data.getClassData();
        return cd.getCenterClass() == ClassType.BATTLE_MAGE && cd.getPerkRank(perk.id()) >= 1;
    }

    private static double getStackBaseWeaponDamage(ItemStack stack) {
        double base = 1.0;
        if (stack != null && !stack.isEmpty()) {
            ItemAttributeModifiers mods = stack.getItem().getDefaultAttributeModifiers(stack);
            for (ItemAttributeModifiers.Entry entry : mods.modifiers()) {
                if (entry.attribute().is(Attributes.ATTACK_DAMAGE)
                    && entry.slot().test(EquipmentSlot.MAINHAND)
                    && entry.modifier().operation() == AttributeModifier.Operation.ADD_VALUE) {
                    base += entry.modifier().amount();
                }
            }
        }
        return Math.max(1.0, base);
    }

    /**
     * Returns base weapon damage from item default attributes (MAINHAND ADD_VALUE + player base 1.0),
     * ignoring all buffs, potions, reforges, class bonuses, crits, and enchantments.
     */
    public static double getBaseWeaponDamage(ServerPlayer player) {
        return player == null ? 1.0 : getStackBaseWeaponDamage(player.getMainHandItem());
    }

    /**
     * Prevents weapon-swap ult cooldown bypass by taking the highest base weapon damage across hotbar (0..8) and offhand.
     */
    public static double getMaxHotbarOrHandWeaponDamage(ServerPlayer player) {
        if (player == null) {
            return 1.0;
        }
        double best = getStackBaseWeaponDamage(player.getMainHandItem());
        best = Math.max(best, getStackBaseWeaponDamage(player.getOffhandItem()));
        var items = player.getInventory().items;
        int limit = Math.min(9, items.size());
        for (int i = 0; i < limit; i++) {
            best = Math.max(best, getStackBaseWeaponDamage(items.get(i)));
        }
        return best;
    }

    public static int getExtraParryWindowTicks(ServerPlayer player) {
        if (!isDuelistPerkActive(player, ClassPerk.DUELIST_PARRY_WINDOW)) {
            return 0;
        }
        return Math.max(0, ClassConfigManager.get().duelistPerks.parryWindowBonusTicks);
    }

    private static boolean isDuelistPerkActive(ServerPlayer player, ClassPerk perk) {
        if (player == null || perk == null) {
            return false;
        }
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        PlayerClassData cd = data.getClassData();
        return cd.getCenterClass() == ClassType.DUELIST && cd.getPerkRank(perk.id()) >= 1;
    }

    private static boolean isSpellDamageSource(DamageSource source) {
        return source != null && (
            WeaponAbilitySystem.isSpellDamageSource(source)
                || source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.INDIRECT_MAGIC)
        );
    }

    private static boolean isNormalMeleeHit(ServerPlayer attacker, DamageSource source) {
        if (attacker == null || source == null) {
            return false;
        }
        if (source.getDirectEntity() != attacker) {
            return false;
        }
        if (isSpellDamageSource(source)) {
            return false;
        }
        String waId = WeaponAbilitySystem.getAbilityId(source);
        if (waId != null && !WeaponAbilitySystem.allowsClassTriggers(waId)) {
            return false;
        }
        String activeWa = WeaponAbilitySystem.getActiveAbilityId(attacker);
        if (activeWa != null && !WeaponAbilitySystem.allowsClassTriggers(activeWa)) {
            return false;
        }
        if (isInBladeDanceProc(attacker) || WeaponAbilitySystem.isClassProcDamage(attacker, source)) {
            return false;
        }
        return true;
    }

    /**
     * Called from IronsSpellbooksCompat on SpellOnCastEvent (excluding weapon-sourced casts).
     */
    public static int applyFocusManaReduction(ServerPlayer player, int manaCost) {
        if (player == null || manaCost <= 0 || !isDuelistPerkActive(player, ClassPerk.DUELIST_FOCUS)) {
            return manaCost;
        }
        String waId = WeaponAbilitySystem.getActiveAbilityId(player);
        if (waId != null && !WeaponAbilitySystem.allowsClassResource(waId)) {
            return manaCost;
        }
        UUID id = player.getUUID();
        ClassConfig.DuelistPerksCfg cfg = ClassConfigManager.get().duelistPerks;
        long now = player.level().getGameTime();
        Long exp = FOCUS_EXPIRE_TICK.get(id);
        int hits = FOCUS_HITS.getOrDefault(id, 0);
        if (exp == null || now > exp || hits < cfg.focusHitsRequired) {
            return manaCost;
        }
        FOCUS_HITS.remove(id);
        FOCUS_EXPIRE_TICK.remove(id);
        float factor = (float) Math.max(0.10, 1.0 - cfg.focusManaReduction);
        return Math.max(0, Math.round(manaCost * factor));
    }

    /**
     * Called from IronsSpellbooksCompat on SpellOnCastEvent (excluding weapon-sourced casts).
     */
    public static void onSpellCast(ServerPlayer player, ResourceLocation spellId, int spellLevel, ResourceLocation schoolId) {
        if (player == null || isInArcaneBladeEcho(player)) {
            return;
        }
        String waId = WeaponAbilitySystem.getActiveAbilityId(player);
        if (waId != null && !WeaponAbilitySystem.allowsClassTriggers(waId)) {
            return;
        }
        UUID id = player.getUUID();
        long now = player.level().getGameTime();
        if (schoolId != null) {
            LAST_SPELL_SCHOOL.put(id, schoolId);
        }

        // Duelist: "Чергування"
        if (isDuelistPerkActive(player, ClassPerk.DUELIST_ALTERNATION)
            && now >= ALT_CD_UNTIL.getOrDefault(id, 0L)) {
            ClassConfig.DuelistPerksCfg cfg = ClassConfigManager.get().duelistPerks;
            ALT_READY_UNTIL.put(id, now + Math.max(20L, Math.round(cfg.alternationWindowSec * 20.0)));
        }

        // Battle Mage mirrored triggers
        ClassConfig.BattleMagePerksCfg bm = ClassConfigManager.get().battleMagePerks;
        if (isBattleMagePerkActive(player, ClassPerk.BM_CONDUIT)) {
            Long readyUntil = CONDUIT_READY_UNTIL.get(id);
            if (readyUntil != null && now <= readyUntil) {
                CONDUIT_READY_UNTIL.remove(id);
                CONDUIT_ACTIVE_TICK.put(id, now);
                double cdSec = calcScaledCooldownSec(getBaseWeaponDamage(player), bm.conduitBaseCdSec, bm.conduitWeaponRef, bm.conduitMinCdSec);
                CONDUIT_CD_UNTIL.put(id, now + Math.max(20L, Math.round(cdSec * 20.0)));
            }
        }
        if (isBattleMagePerkActive(player, ClassPerk.BM_SHARPEN)) {
            int next = SHARPEN_SPELLS.getOrDefault(id, 0) + 1;
            SHARPEN_EXPIRE_TICK.put(id, now + Math.max(20L, Math.round(bm.sharpenDecaySec * 20.0)));
            if (next >= bm.sharpenSpellsRequired) {
                SHARPEN_SPELLS.put(id, 0);
                SHARPEN_CHARGES.put(id, bm.sharpenMeleeCharges);
            } else {
                SHARPEN_SPELLS.put(id, next);
            }
        }
        if (isBattleMagePerkActive(player, ClassPerk.BM_RESONANCE)) {
            int next = Math.min(bm.resonanceMaxStacks, RESONANCE_STACKS.getOrDefault(id, 0) + 1);
            RESONANCE_STACKS.put(id, next);
            RESONANCE_EXPIRE_TICK.put(id, now + Math.max(20L, Math.round(bm.resonanceDecaySec * 20.0)));
            applyResonanceModifier(player, next * bm.resonanceBonusPerStack);
        }
        Long abEnd = ARCANE_BLADE_END_TICK.get(id);
        if (abEnd != null && now <= abEnd
            && spellId != null
            && IronsSpellbooksCompat.isAttackSpell(spellId)
            && isBattleMagePerkActive(player, ClassPerk.BM_F50)) {
            int count = ARCANE_BLADE_SPELLS.getOrDefault(id, 0) + 1;
            if (count >= bm.arcaneBladeEveryNSpells) {
                ARCANE_BLADE_SPELLS.put(id, 0);
                PENDING_ARCANE_ECHOES
                    .computeIfAbsent(id, k -> new ArrayList<>())
                    .add(new PendingEcho(spellId, Math.max(1, spellLevel), now + Math.max(1, bm.arcaneBladeEchoDelayTicks)));
            } else {
                ARCANE_BLADE_SPELLS.put(id, count);
            }
        }
    }

    /**
     * Called from ClassCombatCoreHandler.onLivingIncomingDamage for melee attacker hits.
     */
    public static float applyAlternationBonus(ServerPlayer attacker, DamageSource source, float amount) {
        if (attacker == null || amount <= 0.0f) {
            return amount;
        }
        String waId = WeaponAbilitySystem.getAbilityId(source);
        if (waId != null && !WeaponAbilitySystem.allowsClassDamage(waId)) {
            return amount;
        }
        if (!isNormalMeleeHit(attacker, source)) {
            return amount;
        }
        UUID id = attacker.getUUID();
        long now = attacker.level().getGameTime();
        float totalMult = 1.0f;

        if (isDuelistPerkActive(attacker, ClassPerk.DUELIST_ALTERNATION)) {
            Long readyUntil = ALT_READY_UNTIL.get(id);
            if (readyUntil != null && now <= readyUntil) {
                ALT_READY_UNTIL.remove(id);
                ClassConfig.DuelistPerksCfg cfg = ClassConfigManager.get().duelistPerks;
                double cdSec = calcScaledCooldownSec(getBaseWeaponDamage(attacker), cfg.alternationBaseCdSec, cfg.alternationWeaponRef, cfg.alternationMinCdSec);
                ALT_CD_UNTIL.put(id, now + Math.max(20L, Math.round(cdSec * 20.0)));
                totalMult *= (float) (1.0 + cfg.alternationDamageBonus);
            } else if (readyUntil != null) {
                ALT_READY_UNTIL.remove(id);
            }
        }

        if (isBattleMagePerkActive(attacker, ClassPerk.BM_SHARPEN)) {
            int charges = SHARPEN_CHARGES.getOrDefault(id, 0);
            Long exp = SHARPEN_EXPIRE_TICK.get(id);
            if (charges > 0 && exp != null && now <= exp) {
                if (charges <= 1) {
                    SHARPEN_CHARGES.remove(id);
                } else {
                    SHARPEN_CHARGES.put(id, charges - 1);
                }
                ClassConfig.BattleMagePerksCfg bm = ClassConfigManager.get().battleMagePerks;
                totalMult *= (float) (1.0 + bm.sharpenMeleeBonus);
            } else if (exp != null && now > exp) {
                SHARPEN_CHARGES.remove(id);
            }
        }

        if (totalMult > 1.0f) {
            WeaponAbilitySystem.recordClassDamageMultiplier(attacker, totalMult);
            return amount * totalMult;
        }
        return amount;
    }

    /**
     * Called from EpicFightSkillBridge after a standard (non-weapon) dodge succeeds.
     */
    public static void onPlayerDodge(ServerPlayer player) {
        if (player == null || !isDuelistPerkActive(player, ClassPerk.DUELIST_BLITZ)) {
            return;
        }
        String waId = WeaponAbilitySystem.getActiveAbilityId(player);
        if (waId != null && !WeaponAbilitySystem.allowsClassTriggers(waId)) {
            return;
        }
        UUID id = player.getUUID();
        long now = player.level().getGameTime();
        if (now < BLITZ_ICD_UNTIL.getOrDefault(id, 0L)) {
            return;
        }
        ClassConfig.DuelistPerksCfg cfg = ClassConfigManager.get().duelistPerks;
        double range = cfg.blitzCloseRange;
        boolean enemyClose = !player.level().getEntitiesOfClass(
            LivingEntity.class,
            player.getBoundingBox().inflate(range),
            e -> e != player && e.isAlive() && (e instanceof Enemy || (e instanceof Mob m && m.getTarget() == player))
        ).isEmpty();
        if (!enemyClose) {
            return;
        }
        int reduceTicks = Math.max(1, (int) Math.round(cfg.blitzCooldownReduceSec * 20.0));
        if (IronsSpellbooksCompat.reduceAllSpellCooldowns(player, reduceTicks)) {
            BLITZ_ICD_UNTIL.put(id, now + Math.max(20L, Math.round(cfg.blitzIcdSec * 20.0)));
            ServerLevel srv = player.serverLevel();
            srv.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.45f, 1.6f);
            srv.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1.0, player.getZ(), 8, 0.35, 0.4, 0.35, 0.08);
        }
    }

    /**
     * Called from ClassActiveSkillsHandler.handleActivate(player, SLOT_FINAL_50) for DUELIST_F50.
     */
    public static void tryActivateBladeDance(ServerPlayer player, PlayerClassData cd, ClassConfig cfg, long now) {
        long cdEnd = cd.getSkillCooldownEndTick(ClassPerk.DUELIST_F50.id());
        if (cdEnd > now) {
            double left = (cdEnd - now) / 20.0;
            player.displayClientMessage(
                Component.literal(String.format(Locale.ROOT, "Танець клинка на перезарядці: %.1f с", left))
                    .withStyle(ChatFormatting.RED),
                true
            );
            return;
        }
        ClassConfig.DuelistPerksCfg dc = cfg.duelistPerks;
        double baseDmg = getMaxHotbarOrHandWeaponDamage(player);
        double cdSec = calcFinalCooldownSec(baseDmg, dc.bladeDanceCdPerWeaponDmg, dc.bladeDanceMinCdSec, dc.bladeDanceMaxCdSec);
        long durTicks = Math.max(20L, Math.round(dc.bladeDanceDurationSec * 20.0));

        UUID id = player.getUUID();
        BLADE_DANCE_END_TICK.put(id, now + durTicks);
        BLADE_DANCE_HITS.put(id, 0);
        cd.setSkillCooldownEndTick(ClassPerk.DUELIST_F50.id(), now + Math.max(20L, Math.round(cdSec * 20.0)));
        ProgressionNetwork.syncTo(player);

        ServerLevel srv = player.serverLevel();
        srv.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 1.35f);
        srv.sendParticles(ParticleTypes.SWEEP_ATTACK, player.getX(), player.getY() + 1.1, player.getZ(), 6, 0.7, 0.4, 0.7, 0.0);
        player.displayClientMessage(
            Component.literal(String.format(Locale.ROOT, "Танець клинка! (%.0f с, КД %.1f с)", dc.bladeDanceDurationSec, cdSec))
                .withStyle(ChatFormatting.GOLD),
            true
        );
    }

    /**
     * Called from ClassActiveSkillsHandler.handleActivate(player, SLOT_FINAL_50) for BM_F50.
     */
    public static void tryActivateArcaneBlade(ServerPlayer player, PlayerClassData cd, ClassConfig cfg, long now) {
        long cdEnd = cd.getSkillCooldownEndTick(ClassPerk.BM_F50.id());
        if (cdEnd > now) {
            double left = (cdEnd - now) / 20.0;
            player.displayClientMessage(
                Component.literal(String.format(Locale.ROOT, "Арканний клинок на перезарядці: %.1f с", left))
                    .withStyle(ChatFormatting.RED),
                true
            );
            return;
        }
        ClassConfig.BattleMagePerksCfg bm = cfg.battleMagePerks;
        double baseDmg = getMaxHotbarOrHandWeaponDamage(player);
        double cdSec = calcFinalCooldownSec(baseDmg, bm.arcaneBladeCdPerWeaponDmg, bm.arcaneBladeMinCdSec, bm.arcaneBladeMaxCdSec);
        long durTicks = Math.max(20L, Math.round(bm.arcaneBladeDurationSec * 20.0));

        UUID id = player.getUUID();
        ARCANE_BLADE_END_TICK.put(id, now + durTicks);
        ARCANE_BLADE_SPELLS.put(id, 0);
        cd.setSkillCooldownEndTick(ClassPerk.BM_F50.id(), now + Math.max(20L, Math.round(cdSec * 20.0)));
        ProgressionNetwork.syncTo(player);

        ServerLevel srv = player.serverLevel();
        srv.playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0f, 1.25f);
        srv.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.1, player.getZ(), 20, 0.6, 0.6, 0.6, 0.2);
        player.displayClientMessage(
            Component.literal(String.format(Locale.ROOT, "Арканний клинок! (%.0f с, КД %.1f с)", bm.arcaneBladeDurationSec, cdSec))
                .withStyle(ChatFormatting.LIGHT_PURPLE),
            true
        );
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || IN_ARCANE_BLADE_ECHO.isEmpty()) {
            return;
        }
        Entity ent = event.getEntity();
        Entity owner = null;
        if (ent instanceof Projectile proj) {
            owner = proj.getOwner();
        } else if (ent instanceof AreaEffectCloud cloud) {
            owner = cloud.getOwner();
        } else if (ent instanceof TraceableEntity traceable) {
            owner = traceable.getOwner();
        }
        if (owner instanceof ServerPlayer sp && IN_ARCANE_BLADE_ECHO.contains(sp.getUUID())) {
            ent.getPersistentData().putBoolean(TAG_ARCANE_ECHO, true);
        }
    }

    @SubscribeEvent
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide() || event.getNewDamage() <= 0.0f) {
            return;
        }
        // Reset Rhythm (Duelist) & Resonance (Battle Mage) stacks immediately when taking any damage
        if (event.getEntity() instanceof ServerPlayer victim) {
            resetRhythm(victim);
            resetResonance(victim);
        }
        // Track confirmed normal melee hits for Focus, Rhythm, and Blade Dance
        if (event.getSource().getEntity() instanceof ServerPlayer attacker
            && event.getEntity() != attacker
            && isNormalMeleeHit(attacker, event.getSource())) {
            UUID id = attacker.getUUID();
            long now = attacker.level().getGameTime();
            ClassConfig.DuelistPerksCfg cfg = ClassConfigManager.get().duelistPerks;

            if (isDuelistPerkActive(attacker, ClassPerk.DUELIST_FOCUS)) {
                int next = Math.min(cfg.focusHitsRequired, FOCUS_HITS.getOrDefault(id, 0) + 1);
                FOCUS_HITS.put(id, next);
                FOCUS_EXPIRE_TICK.put(id, now + Math.max(20L, Math.round(cfg.focusDecaySec * 20.0)));
            }

            if (isDuelistPerkActive(attacker, ClassPerk.DUELIST_RHYTHM)) {
                int next = Math.min(cfg.rhythmMaxStacks, RHYTHM_STACKS.getOrDefault(id, 0) + 1);
                RHYTHM_STACKS.put(id, next);
                RHYTHM_EXPIRE_TICK.put(id, now + Math.max(20L, Math.round(cfg.rhythmDecaySec * 20.0)));
                applyRhythmModifier(attacker, (next / (double) cfg.rhythmMaxStacks) * cfg.rhythmMaxBonus);
            }

            Long bdEnd = BLADE_DANCE_END_TICK.get(id);
            if (bdEnd != null && now <= bdEnd && isDuelistPerkActive(attacker, ClassPerk.DUELIST_F50)) {
                int hitNum = BLADE_DANCE_HITS.getOrDefault(id, 0) + 1;
                if (hitNum >= cfg.bladeDanceEveryNHits) {
                    BLADE_DANCE_HITS.put(id, 0);
                    float bonusDmg = (float) (event.getNewDamage() * cfg.bladeDanceBonusDamageRatio);
                    if (bonusDmg > 0.05f && event.getEntity().isAlive()) {
                        IN_BLADE_DANCE_PROC.add(id);
                        try {
                            WeaponAbilitySystem.runAsClassProc(attacker, () ->
                                IronsSpellbooksCompat.dealSchoolDamage(
                                    attacker,
                                    event.getEntity(),
                                    LAST_SPELL_SCHOOL.get(id),
                                    bonusDmg
                                )
                            );
                        } finally {
                            IN_BLADE_DANCE_PROC.remove(id);
                        }
                    }
                } else {
                    BLADE_DANCE_HITS.put(id, hitNum);
                }
            }

            // Battle Mage mirrored normal-melee triggers: "Провідник" & "Відступ"
            ClassConfig.BattleMagePerksCfg bm = ClassConfigManager.get().battleMagePerks;
            if (isBattleMagePerkActive(attacker, ClassPerk.BM_CONDUIT)
                && now >= CONDUIT_CD_UNTIL.getOrDefault(id, 0L)) {
                CONDUIT_READY_UNTIL.put(id, now + Math.max(20L, Math.round(bm.conduitWindowSec * 20.0)));
            }
            if (isBattleMagePerkActive(attacker, ClassPerk.BM_RETREAT)
                && now >= RETREAT_ICD_UNTIL.getOrDefault(id, 0L)) {
                int reduceTicks = Math.max(1, (int) Math.round(bm.retreatCooldownReduceSec * 20.0));
                if (IronsSpellbooksCompat.reduceAllSpellCooldowns(attacker, reduceTicks)) {
                    RETREAT_ICD_UNTIL.put(id, now + Math.max(20L, Math.round(bm.retreatIcdSec * 20.0)));
                    ServerLevel srv = attacker.serverLevel();
                    srv.playSound(null, attacker.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.45f, 1.45f);
                    srv.sendParticles(ParticleTypes.ENCHANT, attacker.getX(), attacker.getY() + 1.0, attacker.getZ(), 8, 0.35, 0.4, 0.35, 0.1);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        UUID id = player.getUUID();
        long now = player.level().getGameTime();

        Long rExp = RHYTHM_EXPIRE_TICK.get(id);
        if (rExp != null && now > rExp) {
            resetRhythm(player);
        }
        Long fExp = FOCUS_EXPIRE_TICK.get(id);
        if (fExp != null && now > fExp) {
            FOCUS_HITS.remove(id);
            FOCUS_EXPIRE_TICK.remove(id);
        }
        Long aExp = ALT_READY_UNTIL.get(id);
        if (aExp != null && now > aExp) {
            ALT_READY_UNTIL.remove(id);
        }
        Long bdEnd = BLADE_DANCE_END_TICK.get(id);
        if (bdEnd != null && now > bdEnd) {
            BLADE_DANCE_END_TICK.remove(id);
            BLADE_DANCE_HITS.remove(id);
        }

        // Battle Mage decay & scheduled Arcane Blade echoes
        Long resExp = RESONANCE_EXPIRE_TICK.get(id);
        if (resExp != null && now > resExp) {
            resetResonance(player);
        }
        Long shExp = SHARPEN_EXPIRE_TICK.get(id);
        if (shExp != null && now > shExp) {
            SHARPEN_SPELLS.remove(id);
            SHARPEN_CHARGES.remove(id);
            SHARPEN_EXPIRE_TICK.remove(id);
        }
        Long cExp = CONDUIT_READY_UNTIL.get(id);
        if (cExp != null && now > cExp) {
            CONDUIT_READY_UNTIL.remove(id);
        }
        Long cAct = CONDUIT_ACTIVE_TICK.get(id);
        if (cAct != null && now > cAct) {
            CONDUIT_ACTIVE_TICK.remove(id);
        }
        Long abEnd = ARCANE_BLADE_END_TICK.get(id);
        if (abEnd != null && now > abEnd) {
            ARCANE_BLADE_END_TICK.remove(id);
            ARCANE_BLADE_SPELLS.remove(id);
        }

        List<PendingEcho> echoes = PENDING_ARCANE_ECHOES.get(id);
        if (echoes != null && !echoes.isEmpty() && player.isAlive()) {
            List<PendingEcho> due = null;
            var it = echoes.iterator();
            while (it.hasNext()) {
                PendingEcho echo = it.next();
                if (now >= echo.execTick()) {
                    if (due == null) {
                        due = new ArrayList<>();
                    }
                    due.add(echo);
                    it.remove();
                }
            }
            if (echoes.isEmpty()) {
                PENDING_ARCANE_ECHOES.remove(id);
            }
            if (due != null) {
                IN_ARCANE_BLADE_ECHO.add(id);
                final List<PendingEcho> dueEchoes = due;
                try {
                    WeaponAbilitySystem.runAsClassProc(player, () -> {
                        for (PendingEcho echo : dueEchoes) {
                            IronsSpellbooksCompat.castEchoSpellFree(player, echo.spellId(), echo.spellLevel());
                        }
                    });
                } finally {
                    IN_ARCANE_BLADE_ECHO.remove(id);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearStates(player);
            UUID id = player.getUUID();
            LAST_SPELL_SCHOOL.remove(id);
            ALT_CD_UNTIL.remove(id);
            BLITZ_ICD_UNTIL.remove(id);
            CONDUIT_CD_UNTIL.remove(id);
            RETREAT_ICD_UNTIL.remove(id);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearStates(player);
        }
    }

    /**
     * Strips all runtime Duelist perk buffs/stacks on class switch, death, or logout.
     * NEVER touches PlayerClassData.skillCooldownEndTicks!
     */
    public static void clearStates(ServerPlayer player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUUID();
        ALT_READY_UNTIL.remove(id);
        FOCUS_HITS.remove(id);
        FOCUS_EXPIRE_TICK.remove(id);
        BLADE_DANCE_END_TICK.remove(id);
        BLADE_DANCE_HITS.remove(id);
        IN_BLADE_DANCE_PROC.remove(id);
        resetRhythm(player);

        CONDUIT_READY_UNTIL.remove(id);
        CONDUIT_ACTIVE_TICK.remove(id);
        SHARPEN_SPELLS.remove(id);
        SHARPEN_CHARGES.remove(id);
        SHARPEN_EXPIRE_TICK.remove(id);
        ARCANE_BLADE_END_TICK.remove(id);
        ARCANE_BLADE_SPELLS.remove(id);
        PENDING_ARCANE_ECHOES.remove(id);
        IN_ARCANE_BLADE_ECHO.remove(id);
        resetResonance(player);
    }

    private static void resetResonance(ServerPlayer player) {
        UUID id = player.getUUID();
        RESONANCE_STACKS.remove(id);
        RESONANCE_EXPIRE_TICK.remove(id);
        BuiltInRegistries.ATTRIBUTE.getHolder(ISS_SPELL_POWER_ATTR).ifPresent(holder -> {
            AttributeInstance inst = player.getAttribute(holder);
            if (inst != null) {
                inst.removeModifier(BM_RESONANCE_SP_MOD_ID);
            }
        });
    }

    private static void applyResonanceModifier(ServerPlayer player, double bonus) {
        BuiltInRegistries.ATTRIBUTE.getHolder(ISS_SPELL_POWER_ATTR).ifPresent(holder -> {
            AttributeInstance inst = player.getAttribute(holder);
            if (inst == null) {
                return;
            }
            inst.removeModifier(BM_RESONANCE_SP_MOD_ID);
            if (bonus > 1.0E-5) {
                inst.addTransientModifier(new AttributeModifier(
                    BM_RESONANCE_SP_MOD_ID, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_BASE
                ));
            }
        });
    }

    private static void resetRhythm(ServerPlayer player) {
        UUID id = player.getUUID();
        RHYTHM_STACKS.remove(id);
        RHYTHM_EXPIRE_TICK.remove(id);
        AttributeInstance inst = player.getAttribute(Attributes.ATTACK_SPEED);
        if (inst != null) {
            inst.removeModifier(RHYTHM_SPD_MOD_ID);
        }
    }

    private static void applyRhythmModifier(ServerPlayer player, double bonus) {
        AttributeInstance inst = player.getAttribute(Attributes.ATTACK_SPEED);
        if (inst == null) {
            return;
        }
        inst.removeModifier(RHYTHM_SPD_MOD_ID);
        if (bonus > 1.0E-5) {
            inst.addTransientModifier(new AttributeModifier(
                RHYTHM_SPD_MOD_ID, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_BASE
            ));
        }
    }
}
