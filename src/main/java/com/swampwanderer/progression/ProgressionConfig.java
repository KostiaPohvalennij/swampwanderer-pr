package com.swampwanderer.progression;

import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Editable progression rules configured via in-game Dev Menu and persisted to config JSON.
 */
public final class ProgressionConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger(ProgressionConfig.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "swampwanderer-progression.json";
    private static final int CURRENT_SCHEMA_VERSION = 2;
    private static final int MAX_RULES_ENTRIES = 512;
    private static final int MAX_NODE_LINKS = 64;
    public static final int DEFAULT_MAGIC_GROUP_SYNERGY_PERCENT = 15;

    public enum SkillAvailability {
        LEARNABLE,
        STARTER_LEARNED,
        ALWAYS_ACTIVE,
        DISABLED;

        public SkillAvailability next() {
            SkillAvailability[] all = values();
            return all[(this.ordinal() + 1) % all.length];
        }

        public static SkillAvailability byNameOrDefault(String name) {
            if (name != null) {
                for (SkillAvailability value : values()) {
                    if (value.name().equalsIgnoreCase(name)) {
                        return value;
                    }
                }
            }
            return LEARNABLE;
        }
    }

    public record PassiveRule(boolean enabled, double perLevel, int maxLevel, int pointCost, List<Double> levelValues) {
        public PassiveRule(boolean enabled, double perLevel, int maxLevel, int pointCost) {
            this(enabled, perLevel, maxLevel, pointCost, List.of());
        }

        public PassiveRule {
            levelValues = levelValues == null ? List.of() : List.copyOf(levelValues);
        }

        public PassiveRule clamped(PassiveStat stat) {
            double safePer = Double.isFinite(perLevel) ? perLevel : stat.defaultPerLevel();
            double clampedPer = Math.max(stat.minPerLevel(), Math.min(stat.maxPerLevel(), safePer));
            clampedPer = Math.round(clampedPer * 10.0) / 10.0;
            int clampedMax = Math.max(1, Math.min(100, maxLevel));
            int clampedCost = Math.max(1, Math.min(20, pointCost));
            List<Double> cleanVals = levelValues;
            if (!levelValues.isEmpty()) {
                List<Double> list = new ArrayList<>(Math.min(clampedMax, levelValues.size()));
                for (int i = 0; i < Math.min(clampedMax, levelValues.size()); i++) {
                    Double rawObj = levelValues.get(i);
                    double raw = (rawObj != null && Double.isFinite(rawObj)) ? rawObj : 0.0;
                    double v = Math.max(0.0, Math.min(stat.maxPerLevel() * 10.0, raw));
                    list.add(Math.round(v * 1000.0) / 1000.0);
                }
                cleanVals = List.copyOf(list);
            }
            return new PassiveRule(enabled, clampedPer, clampedMax, clampedCost, cleanVals);
        }

        public double stepBonus(PassiveStat stat, int stepRank) {
            if (stepRank <= 0 || maxLevel <= 0) {
                return 0.0;
            }
            int idx = stepRank - 1;
            if (idx < levelValues.size()) {
                return levelValues.get(idx);
            }
            return PassiveStat.stepBonus(stat, perLevel, stepRank, maxLevel);
        }

        public double cumulativeBonus(PassiveStat stat, int rank) {
            int clamped = Math.max(0, Math.min(rank, maxLevel));
            double total = 0.0;
            for (int r = 1; r <= clamped; r++) {
                total += stepBonus(stat, r);
            }
            return Math.round(total * 10000.0) / 10000.0;
        }

        public PassiveRule withLevelValues(List<Double> newValues) {
            return new PassiveRule(enabled, perLevel, maxLevel, pointCost, newValues);
        }
    }

    public record ActiveRule(
        SkillAvailability mode,
        int maxLevel,
        int reductionPerLevelPercent,
        int pointCost,
        boolean coexist,
        List<ResourceLocation> incompatibleWith
    ) {
        public static final ActiveRule DEFAULT = new ActiveRule(SkillAvailability.LEARNABLE, 5, 6, 1, false, List.of());

        public ActiveRule(SkillAvailability mode, int maxLevel, int reductionPerLevelPercent, int pointCost) {
            this(mode, maxLevel, reductionPerLevelPercent, pointCost, false, List.of());
        }

        public ActiveRule {
            incompatibleWith = incompatibleWith == null ? List.of() : List.copyOf(incompatibleWith);
        }

        public ActiveRule clamped() {
            int clampedMax = Math.max(1, Math.min(20, maxLevel));
            int clampedReduction = Math.max(0, Math.min(15, reductionPerLevelPercent));
            int clampedCost = Math.max(1, Math.min(10, pointCost));
            return new ActiveRule(
                mode == null ? SkillAvailability.LEARNABLE : mode,
                clampedMax,
                clampedReduction,
                clampedCost,
                coexist,
                incompatibleWith
            );
        }

        public ActiveRule withValues(SkillAvailability newMode, int newMax, int newRed, int newCost) {
            return new ActiveRule(newMode, newMax, newRed, newCost, this.coexist, this.incompatibleWith);
        }

        public ActiveRule withCoexist(boolean newCoexist) {
            return new ActiveRule(this.mode, this.maxLevel, this.reductionPerLevelPercent, this.pointCost, newCoexist, this.incompatibleWith);
        }

        public ActiveRule withIncompatibleWith(List<ResourceLocation> list) {
            return new ActiveRule(this.mode, this.maxLevel, this.reductionPerLevelPercent, this.pointCost, this.coexist, list);
        }
    }

    public record ActiveNodeLayout(float x, float y, List<ResourceLocation> dependencies) {
        public ActiveNodeLayout {
            x = Float.isFinite(x) ? Math.max(-10000.0f, Math.min(10000.0f, x)) : 0.0f;
            y = Float.isFinite(y) ? Math.max(-10000.0f, Math.min(10000.0f, y)) : 0.0f;
            dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
        }
    }

    private final EnumMap<PassiveStat, PassiveRule> passiveRules = new EnumMap<>(PassiveStat.class);
    private final Map<ResourceLocation, ActiveRule> activeRules = new HashMap<>();
    private final Map<ResourceLocation, ActiveRule> magicRules = new HashMap<>();
    private boolean customActiveTreeEnabled = false;
    private boolean customMagicTreeEnabled = false;
    private int magicGroupSynergyPercent = DEFAULT_MAGIC_GROUP_SYNERGY_PERCENT;
    private final Map<ResourceLocation, ActiveNodeLayout> activeTreeLayout = new LinkedHashMap<>();
    private final Map<ResourceLocation, ActiveNodeLayout> magicTreeLayout = new LinkedHashMap<>();

    public ProgressionConfig() {
        resetDefaults();
    }

    public void resetDefaults() {
        magicGroupSynergyPercent = DEFAULT_MAGIC_GROUP_SYNERGY_PERCENT;
        for (PassiveStat stat : PassiveStat.values()) {
            passiveRules.put(stat, new PassiveRule(true, stat.defaultPerLevel(), stat.defaultMaxLevel(), 1));
        }
        activeRules.clear();
        ActiveRule baseActive = new ActiveRule(SkillAvailability.ALWAYS_ACTIVE, 5, 6, 1, true, List.of());
        activeRules.put(ResourceLocation.fromNamespaceAndPath("epicfight", "guard"), baseActive);
        activeRules.put(ResourceLocation.fromNamespaceAndPath("epicfight", "step"), baseActive);
        activeRules.put(ResourceLocation.fromNamespaceAndPath("epicfight", "roll"), baseActive);
        activeRules.put(
            ResourceLocation.fromNamespaceAndPath("wom", "ender_step"),
            new ActiveRule(SkillAvailability.DISABLED, 5, 6, 1, false, List.of())
        );
        magicRules.clear();
        customActiveTreeEnabled = false;
        customMagicTreeEnabled = false;
        activeTreeLayout.clear();
        magicTreeLayout.clear();
    }

    public ProgressionConfig copy() {
        ProgressionConfig copy = new ProgressionConfig();
        copy.fromTag(this.toTag());
        return copy;
    }

    public PassiveRule getPassiveRule(PassiveStat stat) {
        return passiveRules.getOrDefault(stat, new PassiveRule(true, stat.defaultPerLevel(), stat.defaultMaxLevel(), 1));
    }

    public void setPassiveRule(PassiveStat stat, PassiveRule rule) {
        passiveRules.put(stat, rule.clamped(stat));
    }

    public ActiveRule getActiveRule(ResourceLocation skillId) {
        if (skillId == null) {
            return ActiveRule.DEFAULT;
        }
        return activeRules.getOrDefault(skillId, ActiveRule.DEFAULT);
    }

    public void setActiveRule(ResourceLocation skillId, ActiveRule rule) {
        if (skillId != null) {
            activeRules.put(skillId, rule.clamped());
        }
    }

    public Map<ResourceLocation, ActiveRule> getActiveRulesView() {
        return Map.copyOf(activeRules);
    }

    public boolean isCustomActiveTreeEnabled() {
        return customActiveTreeEnabled;
    }

    public void setCustomActiveTreeEnabled(boolean enabled) {
        this.customActiveTreeEnabled = enabled;
    }

    public Map<ResourceLocation, ActiveNodeLayout> getActiveTreeLayoutView() {
        return Map.copyOf(activeTreeLayout);
    }

    public void setActiveTreeLayout(Map<ResourceLocation, ActiveNodeLayout> layout) {
        activeTreeLayout.clear();
        if (layout != null) {
            layout.forEach((id, node) -> {
                if (id != null && node != null) {
                    activeTreeLayout.put(id, node);
                }
            });
        }
    }

    public void putActiveNode(ResourceLocation skillId, ActiveNodeLayout node) {
        if (skillId != null && node != null) {
            activeTreeLayout.put(skillId, node);
        }
    }

    public void removeActiveNode(ResourceLocation skillId) {
        if (skillId == null) {
            return;
        }
        activeTreeLayout.remove(skillId);
        // Clean dangling dependency references from remaining nodes
        for (Map.Entry<ResourceLocation, ActiveNodeLayout> entry : new ArrayList<>(activeTreeLayout.entrySet())) {
            ActiveNodeLayout old = entry.getValue();
            if (old.dependencies().contains(skillId)) {
                List<ResourceLocation> filtered = new ArrayList<>(old.dependencies());
                filtered.remove(skillId);
                activeTreeLayout.put(entry.getKey(), new ActiveNodeLayout(old.x(), old.y(), filtered));
            }
        }
    }

    public List<ResourceLocation> getPrerequisites(ResourceLocation skillId) {
        if (!customActiveTreeEnabled || skillId == null) {
            return List.of();
        }
        ActiveNodeLayout node = activeTreeLayout.get(skillId);
        return node != null ? node.dependencies() : List.of();
    }

    public ActiveRule getMagicRule(ResourceLocation spellId) {
        if (spellId == null) {
            return ActiveRule.DEFAULT;
        }
        ActiveRule existing = magicRules.get(spellId);
        if (existing != null) {
            return existing;
        }
        int defMax = IronsSpellbooksCompat.getDefaultMaxLevel(spellId);
        return new ActiveRule(SkillAvailability.LEARNABLE, defMax, ActiveRule.DEFAULT.reductionPerLevelPercent(), ActiveRule.DEFAULT.pointCost(), false, List.of());
    }

    public void setMagicRule(ResourceLocation spellId, ActiveRule rule) {
        if (spellId != null) {
            magicRules.put(spellId, rule.clamped());
        }
    }

    public Map<ResourceLocation, ActiveRule> getMagicRulesView() {
        return Map.copyOf(magicRules);
    }

    public boolean isCustomMagicTreeEnabled() {
        return customMagicTreeEnabled;
    }

    public void setCustomMagicTreeEnabled(boolean enabled) {
        this.customMagicTreeEnabled = enabled;
    }

    public Map<ResourceLocation, ActiveNodeLayout> getMagicTreeLayoutView() {
        return Map.copyOf(magicTreeLayout);
    }

    public void setMagicTreeLayout(Map<ResourceLocation, ActiveNodeLayout> layout) {
        magicTreeLayout.clear();
        if (layout != null) {
            layout.forEach((id, node) -> {
                if (id != null && node != null) {
                    magicTreeLayout.put(id, node);
                }
            });
        }
    }

    public void putMagicNode(ResourceLocation spellId, ActiveNodeLayout node) {
        if (spellId != null && node != null) {
            magicTreeLayout.put(spellId, node);
        }
    }

    public void removeMagicNode(ResourceLocation spellId) {
        if (spellId == null) {
            return;
        }
        magicTreeLayout.remove(spellId);
        for (Map.Entry<ResourceLocation, ActiveNodeLayout> entry : new ArrayList<>(magicTreeLayout.entrySet())) {
            ActiveNodeLayout old = entry.getValue();
            if (old.dependencies().contains(spellId)) {
                List<ResourceLocation> filtered = new ArrayList<>(old.dependencies());
                filtered.remove(spellId);
                magicTreeLayout.put(entry.getKey(), new ActiveNodeLayout(old.x(), old.y(), filtered));
            }
        }
    }

    public int getMagicGroupSynergyPercent() {
        return magicGroupSynergyPercent;
    }

    public void setMagicGroupSynergyPercent(int pct) {
        this.magicGroupSynergyPercent = Math.max(0, Math.min(200, pct));
    }

    public List<ResourceLocation> getMagicPrerequisites(ResourceLocation spellId) {
        if (!customMagicTreeEnabled || spellId == null) {
            return List.of();
        }
        ActiveNodeLayout node = magicTreeLayout.get(spellId);
        return node != null ? node.dependencies() : List.of();
    }

    public boolean conflictsWith(ResourceLocation a, ResourceLocation b, boolean sameCategory) {
        if (a == null || b == null || a.equals(b)) {
            return false;
        }
        ActiveRule ra = getActiveRule(a);
        ActiveRule rb = getActiveRule(b);
        if (ra.incompatibleWith().contains(b) || rb.incompatibleWith().contains(a)) {
            return true;
        }
        return sameCategory && (!ra.coexist() || !rb.coexist());
    }

    public void toggleIncompatiblePair(ResourceLocation a, ResourceLocation b) {
        if (a == null || b == null || a.equals(b)) {
            return;
        }
        ActiveRule ra = getActiveRule(a);
        List<ResourceLocation> list = new ArrayList<>(ra.incompatibleWith());
        if (list.contains(b)) {
            list.remove(b);
        } else {
            list.add(b);
        }
        setActiveRule(a, ra.withIncompatibleWith(list));
    }

    public void applyStarterPreset() {
        String[] starterSkills = {"epicfight:roll", "epicfight:step", "epicfight:guard"};
        for (String idStr : starterSkills) {
            ResourceLocation id = ResourceLocation.parse(idStr);
            ActiveRule cur = getActiveRule(id);
            setActiveRule(id, cur.withValues(SkillAvailability.ALWAYS_ACTIVE, cur.maxLevel(), cur.reductionPerLevelPercent(), cur.pointCost()));
        }
        ResourceLocation enderstepId = ResourceLocation.fromNamespaceAndPath("wom", "ender_step");
        ActiveRule enderCur = getActiveRule(enderstepId);
        setActiveRule(enderstepId, enderCur.withValues(SkillAvailability.DISABLED, enderCur.maxLevel(), enderCur.reductionPerLevelPercent(), enderCur.pointCost()));
    }

    public CompoundTag toTag() {
        CompoundTag root = new CompoundTag();
        CompoundTag passivesTag = new CompoundTag();
        for (PassiveStat stat : PassiveStat.values()) {
            PassiveRule rule = getPassiveRule(stat);
            CompoundTag r = new CompoundTag();
            r.putBoolean("enabled", rule.enabled());
            r.putDouble("perLevel", rule.perLevel());
            r.putInt("maxLevel", rule.maxLevel());
            r.putInt("pointCost", rule.pointCost());
            if (!rule.levelValues().isEmpty()) {
                ListTag vals = new ListTag();
                for (Double d : rule.levelValues()) {
                    vals.add(net.minecraft.nbt.DoubleTag.valueOf(d));
                }
                r.put("levelValues", vals);
            }
            passivesTag.put(stat.id(), r);
        }
        root.put("passives", passivesTag);

        root.put("actives", writeRulesTag(activeRules));
        root.putBoolean("customActiveTree", customActiveTreeEnabled);
        root.put("activeTree", writeTreeTag(activeTreeLayout));
        root.put("magics", writeRulesTag(magicRules));
        root.putBoolean("customMagicTree", customMagicTreeEnabled);
        root.put("magicTree", writeTreeTag(magicTreeLayout));
        root.putInt("magicGroupSynergyPercent", magicGroupSynergyPercent);
        return root;
    }

    private static CompoundTag writeRulesTag(Map<ResourceLocation, ActiveRule> map) {
        CompoundTag out = new CompoundTag();
        for (Map.Entry<ResourceLocation, ActiveRule> entry : map.entrySet()) {
            ActiveRule rule = entry.getValue();
            CompoundTag r = new CompoundTag();
            r.putString("mode", rule.mode().name());
            r.putInt("maxLevel", rule.maxLevel());
            r.putInt("reductionPct", rule.reductionPerLevelPercent());
            r.putInt("pointCost", rule.pointCost());
            r.putBoolean("coexist", rule.coexist());
            ListTag incTag = new ListTag();
            for (ResourceLocation inc : rule.incompatibleWith()) {
                incTag.add(StringTag.valueOf(inc.toString()));
            }
            r.put("incompatible", incTag);
            out.put(entry.getKey().toString(), r);
        }
        return out;
    }

    private static CompoundTag writeTreeTag(Map<ResourceLocation, ActiveNodeLayout> map) {
        CompoundTag out = new CompoundTag();
        for (Map.Entry<ResourceLocation, ActiveNodeLayout> entry : map.entrySet()) {
            ActiveNodeLayout node = entry.getValue();
            CompoundTag n = new CompoundTag();
            n.putFloat("x", node.x());
            n.putFloat("y", node.y());
            ListTag depsTag = new ListTag();
            for (ResourceLocation dep : node.dependencies()) {
                depsTag.add(StringTag.valueOf(dep.toString()));
            }
            n.put("deps", depsTag);
            out.put(entry.getKey().toString(), n);
        }
        return out;
    }

    public void fromTag(CompoundTag root) {
        resetDefaults();
        if (root == null) {
            return;
        }
        if (root.contains("passives", Tag.TAG_COMPOUND)) {
            CompoundTag passivesTag = root.getCompound("passives");
            for (PassiveStat stat : PassiveStat.values()) {
                if (passivesTag.contains(stat.id(), Tag.TAG_COMPOUND)) {
                    CompoundTag r = passivesTag.getCompound(stat.id());
                    boolean enabled = !r.contains("enabled") || r.getBoolean("enabled");
                    double per = r.contains("perLevel") ? r.getDouble("perLevel") : stat.defaultPerLevel();
                    int max = r.contains("maxLevel") ? r.getInt("maxLevel") : stat.defaultMaxLevel();
                    int cost = r.contains("pointCost") ? r.getInt("pointCost") : 1;
                    List<Double> vals = List.of();
                    if (r.contains("levelValues", Tag.TAG_LIST)) {
                        ListTag list = r.getList("levelValues", Tag.TAG_DOUBLE);
                        List<Double> tmp = new ArrayList<>(list.size());
                        for (int idx = 0; idx < list.size(); idx++) {
                            tmp.add(list.getDouble(idx));
                        }
                        vals = tmp;
                    }
                    setPassiveRule(stat, new PassiveRule(enabled, per, max, cost, vals));
                }
            }
        }
        if (root.contains("actives", Tag.TAG_COMPOUND)) {
            readRulesTag(root.getCompound("actives"), activeRules);
        }
        customActiveTreeEnabled = root.getBoolean("customActiveTree");
        if (root.contains("activeTree", Tag.TAG_COMPOUND)) {
            readTreeTag(root.getCompound("activeTree"), activeTreeLayout);
        }
        if (root.contains("magics", Tag.TAG_COMPOUND)) {
            readRulesTag(root.getCompound("magics"), magicRules);
        }
        customMagicTreeEnabled = root.getBoolean("customMagicTree");
        if (root.contains("magicTree", Tag.TAG_COMPOUND)) {
            readTreeTag(root.getCompound("magicTree"), magicTreeLayout);
        }
        magicGroupSynergyPercent = root.contains("magicGroupSynergyPercent")
            ? Math.max(0, Math.min(200, root.getInt("magicGroupSynergyPercent")))
            : DEFAULT_MAGIC_GROUP_SYNERGY_PERCENT;
    }

    private static void readRulesTag(CompoundTag tag, Map<ResourceLocation, ActiveRule> dest) {
        for (String key : tag.getAllKeys()) {
            if (dest.size() >= MAX_RULES_ENTRIES) {
                break;
            }
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null && tag.contains(key, Tag.TAG_COMPOUND)) {
                CompoundTag r = tag.getCompound(key);
                SkillAvailability mode = SkillAvailability.byNameOrDefault(r.getString("mode"));
                int max = r.contains("maxLevel") ? r.getInt("maxLevel") : ActiveRule.DEFAULT.maxLevel();
                int red = r.contains("reductionPct") ? r.getInt("reductionPct") : ActiveRule.DEFAULT.reductionPerLevelPercent();
                int cost = r.contains("pointCost") ? r.getInt("pointCost") : ActiveRule.DEFAULT.pointCost();
                boolean coexist = r.getBoolean("coexist");
                List<ResourceLocation> inc = new ArrayList<>();
                if (r.contains("incompatible", Tag.TAG_LIST)) {
                    ListTag incTag = r.getList("incompatible", Tag.TAG_STRING);
                    int limit = Math.min(MAX_NODE_LINKS, incTag.size());
                    for (int i = 0; i < limit; i++) {
                        ResourceLocation incId = ResourceLocation.tryParse(incTag.getString(i));
                        if (incId != null && !incId.equals(id)) {
                            inc.add(incId);
                        }
                    }
                }
                dest.put(id, new ActiveRule(mode, max, red, cost, coexist, inc).clamped());
            }
        }
    }

    private static void readTreeTag(CompoundTag tag, Map<ResourceLocation, ActiveNodeLayout> dest) {
        for (String key : tag.getAllKeys()) {
            if (dest.size() >= MAX_RULES_ENTRIES) {
                break;
            }
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null && tag.contains(key, Tag.TAG_COMPOUND)) {
                CompoundTag n = tag.getCompound(key);
                float nx = n.getFloat("x");
                float ny = n.getFloat("y");
                List<ResourceLocation> deps = new ArrayList<>();
                if (n.contains("deps", Tag.TAG_LIST)) {
                    ListTag depsTag = n.getList("deps", Tag.TAG_STRING);
                    int limit = Math.min(MAX_NODE_LINKS, depsTag.size());
                    for (int i = 0; i < limit; i++) {
                        ResourceLocation depId = ResourceLocation.tryParse(depsTag.getString(i));
                        if (depId != null && !depId.equals(id)) {
                            deps.add(depId);
                        }
                    }
                }
                dest.put(id, new ActiveNodeLayout(nx, ny, deps));
            }
        }
    }

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("schemaVersion", CURRENT_SCHEMA_VERSION);
        JsonObject passivesJson = new JsonObject();
        for (PassiveStat stat : PassiveStat.values()) {
            PassiveRule rule = getPassiveRule(stat);
            JsonObject obj = new JsonObject();
            obj.addProperty("enabled", rule.enabled());
            obj.addProperty("perLevel", rule.perLevel());
            obj.addProperty("maxLevel", rule.maxLevel());
            obj.addProperty("pointCost", rule.pointCost());
            if (!rule.levelValues().isEmpty()) {
                JsonArray arr = new JsonArray();
                for (Double d : rule.levelValues()) {
                    arr.add(d);
                }
                obj.add("levelValues", arr);
            }
            passivesJson.add(stat.id(), obj);
        }
        root.add("passives", passivesJson);

        root.add("actives", writeRulesJson(activeRules));
        root.addProperty("customActiveTree", customActiveTreeEnabled);
        root.add("activeTree", writeTreeJson(activeTreeLayout));
        root.add("magics", writeRulesJson(magicRules));
        root.addProperty("customMagicTree", customMagicTreeEnabled);
        root.add("magicTree", writeTreeJson(magicTreeLayout));
        root.addProperty("magicGroupSynergyPercent", magicGroupSynergyPercent);
        return root;
    }

    private static JsonObject writeRulesJson(Map<ResourceLocation, ActiveRule> map) {
        JsonObject out = new JsonObject();
        for (Map.Entry<ResourceLocation, ActiveRule> entry : map.entrySet()) {
            ActiveRule rule = entry.getValue();
            JsonObject obj = new JsonObject();
            obj.addProperty("mode", rule.mode().name());
            obj.addProperty("maxLevel", rule.maxLevel());
            obj.addProperty("reductionPerLevelPercent", rule.reductionPerLevelPercent());
            obj.addProperty("pointCost", rule.pointCost());
            obj.addProperty("coexist", rule.coexist());
            JsonArray incArr = new JsonArray();
            for (ResourceLocation inc : rule.incompatibleWith()) {
                incArr.add(inc.toString());
            }
            obj.add("incompatibleWith", incArr);
            out.add(entry.getKey().toString(), obj);
        }
        return out;
    }

    private static JsonObject writeTreeJson(Map<ResourceLocation, ActiveNodeLayout> map) {
        JsonObject out = new JsonObject();
        for (Map.Entry<ResourceLocation, ActiveNodeLayout> entry : map.entrySet()) {
            ActiveNodeLayout node = entry.getValue();
            JsonObject obj = new JsonObject();
            obj.addProperty("x", node.x());
            obj.addProperty("y", node.y());
            JsonArray depsArr = new JsonArray();
            for (ResourceLocation dep : node.dependencies()) {
                depsArr.add(dep.toString());
            }
            obj.add("deps", depsArr);
            out.add(entry.getKey().toString(), obj);
        }
        return out;
    }

    public void fromJson(JsonObject root) {
        resetDefaults();
        if (root == null) {
            return;
        }
        int schemaVersion = root.has("schemaVersion") ? root.get("schemaVersion").getAsInt() : 1;
        if (root.has("passives") && root.get("passives").isJsonObject()) {
            JsonObject passivesJson = root.getAsJsonObject("passives");
            for (PassiveStat stat : PassiveStat.values()) {
                if (passivesJson.has(stat.id()) && passivesJson.get(stat.id()).isJsonObject()) {
                    JsonObject obj = passivesJson.getAsJsonObject(stat.id());
                    boolean enabled = !obj.has("enabled") || obj.get("enabled").getAsBoolean();
                    double per = obj.has("perLevel") ? obj.get("perLevel").getAsDouble() : stat.defaultPerLevel();
                    int max = obj.has("maxLevel") ? obj.get("maxLevel").getAsInt() : stat.defaultMaxLevel();
                    // Migrate v1 configs that had old flat 20-level default to new 10-level tiered progression.
                    if (schemaVersion < 2 && max == 20) {
                        max = stat.defaultMaxLevel();
                    }
                    int cost = obj.has("pointCost") ? obj.get("pointCost").getAsInt() : 1;
                    List<Double> vals = List.of();
                    if (obj.has("levelValues") && obj.get("levelValues").isJsonArray()) {
                        JsonArray arr = obj.getAsJsonArray("levelValues");
                        List<Double> tmp = new ArrayList<>(arr.size());
                        for (int idx = 0; idx < arr.size(); idx++) {
                            tmp.add(arr.get(idx).getAsDouble());
                        }
                        vals = tmp;
                    }
                    setPassiveRule(stat, new PassiveRule(enabled, per, max, cost, vals));
                }
            }
        }
        if (root.has("actives") && root.get("actives").isJsonObject()) {
            readRulesJson(root.getAsJsonObject("actives"), activeRules);
        }
        customActiveTreeEnabled = root.has("customActiveTree") && root.get("customActiveTree").getAsBoolean();
        if (root.has("activeTree") && root.get("activeTree").isJsonObject()) {
            readTreeJson(root.getAsJsonObject("activeTree"), activeTreeLayout);
        }
        if (root.has("magics") && root.get("magics").isJsonObject()) {
            readRulesJson(root.getAsJsonObject("magics"), magicRules);
        }
        customMagicTreeEnabled = root.has("customMagicTree") && root.get("customMagicTree").getAsBoolean();
        if (root.has("magicTree") && root.get("magicTree").isJsonObject()) {
            readTreeJson(root.getAsJsonObject("magicTree"), magicTreeLayout);
        }
        if (root.has("magicGroupSynergyPercent")) {
            setMagicGroupSynergyPercent(root.get("magicGroupSynergyPercent").getAsInt());
        }
    }

    private static void readRulesJson(JsonObject json, Map<ResourceLocation, ActiveRule> dest) {
        for (String key : json.keySet()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null && json.get(key).isJsonObject()) {
                JsonObject obj = json.getAsJsonObject(key);
                SkillAvailability mode = obj.has("mode")
                    ? SkillAvailability.byNameOrDefault(obj.get("mode").getAsString())
                    : SkillAvailability.LEARNABLE;
                int max = obj.has("maxLevel") ? obj.get("maxLevel").getAsInt() : ActiveRule.DEFAULT.maxLevel();
                int red = obj.has("reductionPerLevelPercent")
                    ? obj.get("reductionPerLevelPercent").getAsInt()
                    : ActiveRule.DEFAULT.reductionPerLevelPercent();
                int cost = obj.has("pointCost") ? obj.get("pointCost").getAsInt() : ActiveRule.DEFAULT.pointCost();
                boolean coexist = obj.has("coexist") && obj.get("coexist").getAsBoolean();
                List<ResourceLocation> inc = new ArrayList<>();
                if (obj.has("incompatibleWith") && obj.get("incompatibleWith").isJsonArray()) {
                    for (JsonElement el : obj.getAsJsonArray("incompatibleWith")) {
                        ResourceLocation incId = ResourceLocation.tryParse(el.getAsString());
                        if (incId != null && !incId.equals(id)) {
                            inc.add(incId);
                        }
                    }
                }
                dest.put(id, new ActiveRule(mode, max, red, cost, coexist, inc).clamped());
            }
        }
    }

    private static void readTreeJson(JsonObject json, Map<ResourceLocation, ActiveNodeLayout> dest) {
        for (String key : json.keySet()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null && json.get(key).isJsonObject()) {
                JsonObject obj = json.getAsJsonObject(key);
                float nx = obj.has("x") ? obj.get("x").getAsFloat() : 0.0f;
                float ny = obj.has("y") ? obj.get("y").getAsFloat() : 0.0f;
                List<ResourceLocation> deps = new ArrayList<>();
                if (obj.has("deps") && obj.get("deps").isJsonArray()) {
                    for (JsonElement el : obj.getAsJsonArray("deps")) {
                        ResourceLocation depId = ResourceLocation.tryParse(el.getAsString());
                        if (depId != null && !depId.equals(id)) {
                            deps.add(depId);
                        }
                    }
                }
                dest.put(id, new ActiveNodeLayout(nx, ny, deps));
            }
        }
    }

    public static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve(FILE_NAME);
    }

    public void saveToDisk() {
        Path path = configPath();
        Path tmp = path.resolveSibling(FILE_NAME + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(tmp, GSON.toJson(toJson()), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.error("Failed to save progression config to {}", path, e);
        }
    }

    public void loadFromDisk() {
        Path path = configPath();
        if (!Files.exists(path)) {
            saveToDisk();
            return;
        }
        try {
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
            int schemaVersion = obj.has("schemaVersion") ? obj.get("schemaVersion").getAsInt() : 1;
            boolean needsSynergySave = !obj.has("magicGroupSynergyPercent");
            fromJson(obj);
            if (schemaVersion < CURRENT_SCHEMA_VERSION || needsSynergySave) {
                saveToDisk();
            }
        } catch (Exception e) {
            LOGGER.error("Failed to parse progression config {}, using defaults", path, e);
            resetDefaults();
        }
    }
}
