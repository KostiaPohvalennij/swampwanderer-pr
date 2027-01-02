package com.swampwanderer.classes;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.item.CombatWrapsItem;
import com.swampwanderer.item.MonkCurioItem;
import com.swampwanderer.item.PilgrimAttireArmorItem;
import com.swampwanderer.item.WeaponBalanceConfig;
import com.swampwanderer.progression.ProgressionAttachments;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-authoritative "Faith" ("Віра") resource exclusively for the Monk subclass:
 * - Bare hands, bandages & knuckles (monk tag) generate +3..5 Faith/hit.
 * - Epic Fight dodges / parries generate +10..15 Faith.
 * - Non-Monk combat weapons in main or off hand halve effective maxFaith (-50%).
 * - Out of combat Faith gradually decays; damage scaling never drops below 50% of ceiling.
 * Zero client imports — safe on dedicated server.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class MonkFaithSystem {
    private static final float DEFAULT_MAX_FAITH = 100.0f;
    private static final float DEFAULT_FAITH_REGEN = 2.0f;
    private static final float SYNC_EPSILON = 0.05f;
    private static final ResourceLocation PILLAR_MAX_FAITH_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "monk_pillar_of_faith_max");
    private static final ResourceLocation PILGRIM_SET_MAX_FAITH_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "pilgrim_attire_set_max_faith");

    private record SyncedSnapshot(float faith, float maxFaith) {}

    private static final Map<UUID, SyncedSnapshot> LAST_SYNCED = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_COMBAT_TICK = new ConcurrentHashMap<>();

    private MonkFaithSystem() {}

    public static void clearAllRuntimeState() {
        LAST_SYNCED.clear();
        LAST_COMBAT_TICK.clear();
    }

    public static boolean isMonk(Player player) {
        if (player == null) {
            return false;
        }
        return player.getData(ProgressionAttachments.PLAYER_PROGRESSION)
            .getClassData()
            .isSubclassActive(SubclassType.MONK);
    }

    public static boolean isMonkWeapon(ItemStack stack) {
        return stack == null || stack.isEmpty() || stack.is(ClassWeaponTags.MONK);
    }

    private static boolean isCombatWeapon(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.is(ClassWeaponTags.COMBAT_WEAPONS)) {
            return true;
        }
        Item item = stack.getItem();
        if (item instanceof SwordItem
                || item instanceof AxeItem
                || item instanceof TridentItem
                || item instanceof ProjectileWeaponItem
                || item instanceof MaceItem) {
            return true;
        }
        boolean[] hasDmg = {false};
        stack.forEachModifier(EquipmentSlotGroup.MAINHAND, (attr, mod) -> {
            if (attr.is(Attributes.ATTACK_DAMAGE) && mod.amount() > 0.0) {
                hasDmg[0] = true;
            }
        });
        return hasDmg[0];
    }

    public static boolean hasNonMonkWeaponPenalty(Player player) {
        if (player == null) {
            return false;
        }
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        return (!isMonkWeapon(main) && isCombatWeapon(main))
            || (!isMonkWeapon(off) && isCombatWeapon(off));
    }

    public static float getBaseMaxFaith(Player player) {
        if (player == null) {
            return DEFAULT_MAX_FAITH;
        }
        AttributeInstance inst = player.getAttribute(SwampWandererMod.MAX_FAITH);
        if (inst == null) {
            return DEFAULT_MAX_FAITH;
        }
        return Math.max(0.0f, (float) inst.getValue());
    }

    public static float getMaxFaith(Player player) {
        float base = getBaseMaxFaith(player);
        if (player != null && hasNonMonkWeaponPenalty(player)) {
            double penalty = ClassConfigManager.get().monk.nonMonkWeaponMaxFaithPenalty;
            return Math.max(0.0f, base * (float) (1.0 - Math.max(0.0, Math.min(1.0, penalty))));
        }
        return base;
    }

    public static float getFaithRegen(Player player) {
        if (player == null) {
            return DEFAULT_FAITH_REGEN;
        }
        AttributeInstance inst = player.getAttribute(SwampWandererMod.FAITH_REGEN);
        if (inst == null) {
            return DEFAULT_FAITH_REGEN;
        }
        return Math.max(0.0f, (float) inst.getValue());
    }

    public static float getFaith(Player player) {
        if (player == null) {
            return 0.0f;
        }
        float max = getMaxFaith(player);
        float cur = player.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData().getFaith();
        if (cur < 0.0f) {
            return max;
        }
        return Math.max(0.0f, Math.min(max, cur));
    }

    public static double computeActiveFaithBuff(Player player) {
        if (!isMonk(player)) {
            return 0.0;
        }
        double effMax = getMaxFaith(player);
        if (effMax <= 0.001) {
            return 0.0;
        }
        double cur = getFaith(player);
        ClassConfig.MonkCfg cfg = ClassConfigManager.get().monk;
        double maxBuff = (effMax / 10.0) * cfg.faithDamagePer10Max;
        double ratio = Math.max(0.0, Math.min(1.0, cur / effMax));
        // Scales from 100% of ceiling at full Faith down to 50% at 0 Faith
        double buff = maxBuff * (0.5 + 0.5 * ratio);
        if (PilgrimAttireArmorItem.hasFullSet(player)) {
            buff *= (1.0 + cfg.pilgrimSetFaithBuffMult);
        }
        return buff;
    }

    public static int getPillarOfFaithRank(Player player) {
        if (!isMonk(player)) {
            return 0;
        }
        PlayerClassData cd = player.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData();
        return Math.min(ClassPerk.MONK_PILLAR_OF_FAITH.maxRank(), cd.getPerkRank(ClassPerk.MONK_PILLAR_OF_FAITH.id()));
    }

    public static void syncDynamicMaxFaithModifiers(Player player) {
        if (player == null) {
            return;
        }
        AttributeInstance inst = player.getAttribute(SwampWandererMod.MAX_FAITH);
        if (inst == null) {
            return;
        }
        ClassConfig.MonkCfg cfg = ClassConfigManager.get().monk;
        double pillarBonus = isMonk(player) ? getPillarOfFaithRank(player) * cfg.pillarOfFaithMaxPerRank : 0.0;
        double setBonus = PilgrimAttireArmorItem.hasFullSet(player) ? cfg.pilgrimSetMaxFaithBonus : 0.0;
        syncFlatModifier(inst, PILLAR_MAX_FAITH_MOD_ID, pillarBonus);
        syncFlatModifier(inst, PILGRIM_SET_MAX_FAITH_MOD_ID, setBonus);
    }

    private static void syncFlatModifier(AttributeInstance inst, ResourceLocation id, double amount) {
        AttributeModifier existing = inst.getModifier(id);
        if (Math.abs(amount) < 1.0e-4) {
            if (existing != null) {
                inst.removeModifier(id);
            }
            return;
        }
        if (existing != null && Math.abs(existing.amount() - amount) < 1.0e-4) {
            return;
        }
        if (existing != null) {
            inst.removeModifier(id);
        }
        inst.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
    }

    public static double computeMeleeMasterBonus(Player player) {
        if (!isMonk(player) || !isMonkWeapon(player.getMainHandItem())) {
            return 0.0;
        }
        PlayerClassData cd = player.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData();
        int rank = Math.min(ClassPerk.MONK_MELEE_MASTER.maxRank(), cd.getPerkRank(ClassPerk.MONK_MELEE_MASTER.id()));
        return rank * ClassConfigManager.get().monk.meleeMasterBonusPerRank;
    }

    public static float computeMonkDamageMultiplier(Player player, boolean isDirectMelee) {
        if (!isMonk(player)) {
            return 1.0f;
        }
        double faithBuff = computeActiveFaithBuff(player);
        double meleeBuff = isDirectMelee ? computeMeleeMasterBonus(player) : 0.0;
        // Toggle additive vs multiplicative stacking in ClassConfig.monk for Berserk < Monk < Assassin tuning
        if (ClassConfigManager.get().monk.multiplicativeFaithAndMeleeMaster) {
            return (float) ((1.0 + faithBuff) * (1.0 + meleeBuff));
        }
        return (float) (1.0 + faithBuff + meleeBuff);
    }

    public static boolean hasFaith(Player player, float cost) {
        if (cost <= 0.0f) {
            return true;
        }
        return isMonk(player) && getFaith(player) >= cost;
    }

    public static boolean consumeFaith(ServerPlayer player, float cost) {
        if (player == null) {
            return false;
        }
        if (cost <= 0.0f) {
            return true;
        }
        if (!isMonk(player)) {
            return false;
        }
        float max = getMaxFaith(player);
        PlayerClassData cd = player.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData();
        float cur = Math.max(0.0f, Math.min(max, cd.getFaith()));
        if (cur < cost) {
            return false;
        }
        cd.setFaith(cur - cost);
        syncToClient(player);
        return true;
    }

    public static void addFaith(ServerPlayer player, float amount) {
        if (player == null || amount == 0.0f) {
            return;
        }
        setFaith(player, getFaith(player) + amount);
    }

    public static void setFaith(ServerPlayer player, float value) {
        if (player == null) {
            return;
        }
        float max = getMaxFaith(player);
        float clamped = Math.max(0.0f, Math.min(max, value));
        player.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData().setFaith(clamped);
        syncToClient(player);
    }

    public static void onMonkMeleeHit(ServerPlayer player) {
        if (!isMonk(player) || !isMonkWeapon(player.getMainHandItem())) {
            return;
        }
        LAST_COMBAT_TICK.put(player.getUUID(), player.level().getGameTime());
        ClassConfig.MonkCfg cfg = ClassConfigManager.get().monk;
        float gain = randomBetween(player, cfg.faithGainPerHitMin, cfg.faithGainPerHitMax);
        double genMult = 1.0;
        if (player.getMainHandItem().getItem() instanceof CombatWrapsItem) {
            genMult += WeaponBalanceConfig.get().combatWrapsFaithGenBonusPct;
        }
        if (MonkCurioItem.isEquipped(player, MonkCurioItem.Kind.ASCETIC_PRAYER_BEADS)) {
            genMult += cfg.asceticBeadsFaithGenBonusPct;
        }
        addFaith(player, gain * (float) genMult);
    }

    public static void onMonkDodgeOrParry(ServerPlayer player) {
        onMonkDodgeOrParry(player, false);
    }

    public static void onMonkDodgeOrParry(ServerPlayer player, boolean isDodge) {
        if (!isMonk(player)) {
            return;
        }
        LAST_COMBAT_TICK.put(player.getUUID(), player.level().getGameTime());
        ClassConfig.MonkCfg cfg = ClassConfigManager.get().monk;
        float gain = randomBetween(player, cfg.faithGainPerDodgeParryMin, cfg.faithGainPerDodgeParryMax);
        if (isDodge && MonkCurioItem.isEquipped(player, MonkCurioItem.Kind.CRACKED_BELL)) {
            gain += (float) cfg.crackedBellDodgeFaithBonus;
        }
        addFaith(player, gain);
    }

    private static float randomBetween(ServerPlayer player, double min, double max) {
        if (max <= min) {
            return (float) min;
        }
        return (float) (min + player.getRandom().nextDouble() * (max - min));
    }

    public static void syncToClient(ServerPlayer player) {
        if (player == null) {
            return;
        }
        float faith = getFaith(player);
        float maxFaith = getMaxFaith(player);
        LAST_SYNCED.put(player.getUUID(), new SyncedSnapshot(faith, maxFaith));
        PacketDistributor.sendToPlayer(player, new ProgressionNetwork.FaithSyncPayload(faith, maxFaith));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 5 != 0) {
            return;
        }
        ClassConfig.MonkCfg cfg = ClassConfigManager.get().monk;
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (!sp.isAlive()) {
                continue;
            }
            syncDynamicMaxFaithModifiers(sp);
            if (!isMonk(sp)) {
                continue;
            }
            long now = sp.level().getGameTime();
            float max = getMaxFaith(sp);
            PlayerClassData cd = sp.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData();
            float rawCur = cd.getFaith();
            float cur = rawCur < 0.0f ? max : Math.max(0.0f, Math.min(max, rawCur));
            // Faith defaults to MAX and regenerates back toward MAX instead of decaying
            if (cur < max) {
                double regenScale = getPillarOfFaithRank(sp) >= 5 ? (1.0 + cfg.pillarOfFaithRank5DecayReduction) : 1.0;
                cur = Math.min(max, cur + (float) (getFaithRegen(sp) * regenScale * 0.25));
            }
            if (Math.abs(cur - rawCur) > 1.0e-4f) {
                cd.setFaith(cur);
            }
            SyncedSnapshot prev = LAST_SYNCED.get(sp.getUUID());
            if (prev == null
                    || Math.abs(prev.faith() - cur) >= SYNC_EPSILON
                    || Math.abs(prev.maxFaith() - max) >= SYNC_EPSILON) {
                syncToClient(sp);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncDynamicMaxFaithModifiers(sp);
            PlayerClassData cd = sp.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData();
            if (cd.getFaith() < 0.0f) {
                cd.setFaith(getMaxFaith(sp));
            }
            syncToClient(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncDynamicMaxFaithModifiers(sp);
            sp.getData(ProgressionAttachments.PLAYER_PROGRESSION).getClassData().setFaith(getMaxFaith(sp));
            LAST_COMBAT_TICK.remove(sp.getUUID());
            syncToClient(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        LAST_SYNCED.remove(id);
        LAST_COMBAT_TICK.remove(id);
    }
}
