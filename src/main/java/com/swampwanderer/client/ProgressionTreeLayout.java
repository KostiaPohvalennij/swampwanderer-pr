package com.swampwanderer.client;

import com.swampwanderer.compat.EpicFightSkillBridge.ActiveSkillView;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.progression.PassiveStat;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveNodeLayout;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Spatial node-and-edge layout builder for Passive (3 vertical columns) and Active (auto or custom FTB-style) trees.
 */
public final class ProgressionTreeLayout {
    public static final float GRID_SNAP = 16.0f;

    public enum NodeKind {
        ORIGIN,
        CATEGORY_HUB,
        PASSIVE_STAT,
        ACTIVE_SKILL,
        MAGIC_SPELL
    }

    public record TreeNode(
        String nodeId,
        NodeKind kind,
        float x,
        float y,
        int size,
        int accentColor,
        Component label,
        PassiveStat passiveStat,
        int passiveStepRank,
        ActiveSkillView activeSkill,
        MagicSpellView magicSpell,
        ResourceLocation texture,
        ItemStack iconStack,
        List<String> parentNodeIds
    ) {
        public boolean selectable() {
            return kind == NodeKind.PASSIVE_STAT || kind == NodeKind.ACTIVE_SKILL || kind == NodeKind.MAGIC_SPELL;
        }
    }

    public record TreeGraph(List<TreeNode> nodes, Map<String, TreeNode> byId) {}

    private ProgressionTreeLayout() {}

    public static float snapToGrid(float value) {
        return Math.round(value / GRID_SNAP) * GRID_SNAP;
    }

    public static String passiveStepNodeId(PassiveStat stat, int rank) {
        return "passive:" + stat.id() + ":" + rank;
    }

    public static String activeSkillNodeId(ResourceLocation skillId) {
        return "active:" + skillId;
    }

    public static String magicSpellNodeId(ResourceLocation spellId) {
        return "magic:" + spellId;
    }

    public static TreeGraph buildPassiveTree(ProgressionConfig config) {
        List<TreeNode> nodes = new ArrayList<>();
        Map<String, TreeNode> byId = new LinkedHashMap<>();

        List<PassiveStat> enabledStats = new ArrayList<>();
        for (PassiveStat stat : PassiveStat.values()) {
            if (config.getPassiveRule(stat).enabled()) {
                enabledStats.add(stat);
            }
        }
        if (enabledStats.isEmpty()) {
            return new TreeGraph(nodes, byId);
        }

        Map<PassiveStat, ItemStack> icons = Map.of(
            PassiveStat.HEALTH, new ItemStack(Items.GOLDEN_APPLE),
            PassiveStat.STAMINA, new ItemStack(Items.FEATHER),
            PassiveStat.MANA, new ItemStack(Items.LAPIS_LAZULI),
            PassiveStat.SPELL_SLOTS, new ItemStack(Items.ENCHANTED_BOOK)
        );

        float colSpacing = 104.0f;
        float startX = -(enabledStats.size() - 1) * 0.5f * colSpacing;
        float headerY = -72.0f;
        float firstStepY = -24.0f;
        float stepGapY = 34.0f;

        for (int col = 0; col < enabledStats.size(); col++) {
            PassiveStat stat = enabledStats.get(col);
            float colX = startX + col * colSpacing;
            ItemStack icon = icons.getOrDefault(stat, new ItemStack(Items.BOOK));
            ResourceLocation statTex = ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/passive_" + stat.id() + ".png");
            Component statTitle = ProgressionLocalization.tr(stat.titleKey());

            String hubId = "passive:hub:" + stat.id();
            TreeNode hubNode = new TreeNode(
                hubId,
                NodeKind.CATEGORY_HUB,
                colX,
                headerY,
                24,
                stat.accentColor(),
                statTitle,
                stat,
                0,
                null,
                null,
                statTex,
                icon.copy(),
                List.of()
            );
            nodes.add(hubNode);
            byId.put(hubId, hubNode);

            int maxLevel = Math.max(1, config.getPassiveRule(stat).maxLevel());
            for (int r = 1; r <= maxLevel; r++) {
                String stepId = passiveStepNodeId(stat, r);
                String parentId = r == 1 ? hubId : passiveStepNodeId(stat, r - 1);
                float ny = firstStepY + (r - 1) * stepGapY;
                TreeNode stepNode = new TreeNode(
                    stepId,
                    NodeKind.PASSIVE_STAT,
                    colX,
                    ny,
                    24,
                    stat.accentColor(),
                    statTitle,
                    stat,
                    r,
                    null,
                    null,
                    statTex,
                    icon.copy(),
                    List.of(parentId)
                );
                nodes.add(stepNode);
                byId.put(stepId, stepNode);
            }
        }

        return new TreeGraph(nodes, byId);
    }

    public static TreeGraph buildActiveTree(List<ActiveSkillView> allSkills, ProgressionConfig config) {
        if (config.isCustomActiveTreeEnabled()) {
            return buildCustomActiveTree(allSkills, config);
        }
        return buildDefaultActiveTree(allSkills, config);
    }

    private static TreeGraph buildCustomActiveTree(List<ActiveSkillView> allSkills, ProgressionConfig config) {
        List<TreeNode> nodes = new ArrayList<>();
        Map<String, TreeNode> byId = new LinkedHashMap<>();

        Map<ResourceLocation, ActiveSkillView> bySkillId = new HashMap<>();
        for (ActiveSkillView view : allSkills) {
            if (config.getActiveRule(view.id()).mode() != SkillAvailability.DISABLED) {
                bySkillId.put(view.id(), view);
            }
        }

        Map<ResourceLocation, ActiveNodeLayout> layout = config.getActiveTreeLayoutView();
        for (Map.Entry<ResourceLocation, ActiveNodeLayout> entry : layout.entrySet()) {
            ResourceLocation skillId = entry.getKey();
            ActiveSkillView view = bySkillId.get(skillId);
            if (view == null) {
                continue;
            }
            ActiveNodeLayout placed = entry.getValue();
            List<String> parents = new ArrayList<>();
            for (ResourceLocation dep : placed.dependencies()) {
                if (layout.containsKey(dep) && bySkillId.containsKey(dep) && !dep.equals(skillId)) {
                    parents.add(activeSkillNodeId(dep));
                }
            }
            String nodeId = activeSkillNodeId(skillId);
            TreeNode node = new TreeNode(
                nodeId,
                NodeKind.ACTIVE_SKILL,
                placed.x(),
                placed.y(),
                26,
                view.accentColor(),
                view.displayName(),
                null,
                0,
                view,
                null,
                view.texture(),
                ItemStack.EMPTY,
                List.copyOf(parents)
            );
            nodes.add(node);
            byId.put(nodeId, node);
        }
        return new TreeGraph(nodes, byId);
    }

    public static Map<ResourceLocation, ActiveNodeLayout> exportDefaultActiveLayout(
        List<ActiveSkillView> allSkills,
        ProgressionConfig config
    ) {
        TreeGraph defaultGraph = buildDefaultActiveTree(allSkills, config);
        Map<ResourceLocation, ActiveNodeLayout> out = new LinkedHashMap<>();
        for (TreeNode node : defaultGraph.nodes()) {
            if (node.kind() != NodeKind.ACTIVE_SKILL || node.activeSkill() == null) {
                continue;
            }
            List<ResourceLocation> deps = new ArrayList<>();
            for (String pid : node.parentNodeIds()) {
                TreeNode parent = defaultGraph.byId().get(pid);
                if (parent != null && parent.kind() == NodeKind.ACTIVE_SKILL && parent.activeSkill() != null) {
                    deps.add(parent.activeSkill().id());
                }
            }
            out.put(node.activeSkill().id(), new ActiveNodeLayout(snapToGrid(node.x()), snapToGrid(node.y()), deps));
        }
        return out;
    }

    private static TreeGraph buildDefaultActiveTree(List<ActiveSkillView> allSkills, ProgressionConfig config) {
        List<TreeNode> nodes = new ArrayList<>();
        Map<String, TreeNode> byId = new LinkedHashMap<>();

        TreeNode origin = new TreeNode(
            "active:origin",
            NodeKind.ORIGIN,
            0.0f,
            0.0f,
            26,
            0xFFC8A252,
            ProgressionLocalization.tr("node.swampwanderer.active_origin"),
            null,
            0,
            null,
            null,
            null,
            new ItemStack(Items.NETHERITE_SWORD),
            List.of()
        );
        nodes.add(origin);
        byId.put(origin.nodeId(), origin);

        String[] cats = {"dodge", "guard", "mover", "identity"};
        float[][] hubCoords = {
            {-64.0f, -48.0f},
            {64.0f, -48.0f},
            {-64.0f, 48.0f},
            {64.0f, 48.0f}
        };
        float[][] dirs = {
            {-1.0f, -1.0f},
            {1.0f, -1.0f},
            {-1.0f, 1.0f},
            {1.0f, 1.0f}
        };
        int[] catColors = {0xFF53C9A3, 0xFF6B9EFF, 0xFFF0B44E, 0xFFC76BFF};
        ItemStack[] catIcons = {
            new ItemStack(Items.FEATHER),
            new ItemStack(Items.SHIELD),
            new ItemStack(Items.WIND_CHARGE),
            new ItemStack(Items.AMETHYST_SHARD)
        };

        Map<String, List<ActiveSkillView>> grouped = new HashMap<>();
        Map<ResourceLocation, ActiveSkillView> enabledById = new HashMap<>();
        for (ActiveSkillView view : allSkills) {
            if (config.getActiveRule(view.id()).mode() == SkillAvailability.DISABLED) {
                continue;
            }
            grouped.computeIfAbsent(view.categoryKey(), k -> new ArrayList<>()).add(view);
            enabledById.put(view.id(), view);
        }

        for (int c = 0; c < cats.length; c++) {
            String catKey = cats[c];
            String hubId = "hub:" + catKey;
            float hx = hubCoords[c][0];
            float hy = hubCoords[c][1];
            TreeNode hub = new TreeNode(
                hubId,
                NodeKind.CATEGORY_HUB,
                hx,
                hy,
                22,
                catColors[c],
                ProgressionLocalization.tr("category.swampwanderer." + catKey),
                null,
                0,
                null,
                null,
                null,
                catIcons[c],
                List.of(origin.nodeId())
            );
            nodes.add(hub);
            byId.put(hubId, hub);

            List<ActiveSkillView> catSkills = grouped.getOrDefault(catKey, List.of());
            if (catSkills.isEmpty()) {
                continue;
            }

            List<ActiveSkillView> roots = new ArrayList<>();
            Map<ResourceLocation, List<ActiveSkillView>> children = new HashMap<>();
            for (ActiveSkillView view : catSkills) {
                ActiveSkillView prior = view.priorSkillId() != null ? enabledById.get(view.priorSkillId()) : null;
                if (prior != null && catKey.equals(prior.categoryKey()) && !prior.id().equals(view.id())) {
                    children.computeIfAbsent(prior.id(), k -> new ArrayList<>()).add(view);
                } else {
                    roots.add(view);
                }
            }

            float dirX = dirs[c][0];
            float dirY = dirs[c][1];
            float cursorY = hy + dirY * 14.0f;
            for (ActiveSkillView rootSkill : roots) {
                int span = countLeafSpan(rootSkill.id(), children);
                float rx = hx + dirX * 48.0f;
                float ry = cursorY + dirY * ((span - 1) * 20.0f);

                String nodeId = activeSkillNodeId(rootSkill.id());
                TreeNode rootNode = new TreeNode(
                    nodeId,
                    NodeKind.ACTIVE_SKILL,
                    rx,
                    ry,
                    26,
                    rootSkill.accentColor(),
                    rootSkill.displayName(),
                    null,
                    0,
                    rootSkill,
                    null,
                    rootSkill.texture(),
                    ItemStack.EMPTY,
                    List.of(hubId)
                );
                nodes.add(rootNode);
                byId.put(nodeId, rootNode);

                placeChildren(rootSkill, rootNode, dirX, dirY, cursorY, children, nodes, byId);
                cursorY += dirY * (span * 40.0f);
            }
        }

        return new TreeGraph(nodes, byId);
    }

    private static int countLeafSpan(ResourceLocation skillId, Map<ResourceLocation, List<ActiveSkillView>> childrenMap) {
        List<ActiveSkillView> kids = childrenMap.getOrDefault(skillId, List.of());
        if (kids.isEmpty()) {
            return 1;
        }
        int total = 0;
        for (ActiveSkillView child : kids) {
            total += countLeafSpan(child.id(), childrenMap);
        }
        return total;
    }

    private static void placeChildren(
        ActiveSkillView parent,
        TreeNode parentNode,
        float dirX,
        float dirY,
        float startY,
        Map<ResourceLocation, List<ActiveSkillView>> childrenMap,
        List<TreeNode> nodes,
        Map<String, TreeNode> byId
    ) {
        List<ActiveSkillView> kids = childrenMap.getOrDefault(parent.id(), List.of());
        float cursorY = startY;
        for (ActiveSkillView child : kids) {
            String childNodeId = activeSkillNodeId(child.id());
            if (byId.containsKey(childNodeId)) {
                continue;
            }
            int span = countLeafSpan(child.id(), childrenMap);
            float cx = parentNode.x() + dirX * 44.0f;
            float cy = cursorY + dirY * ((span - 1) * 20.0f);
            TreeNode childNode = new TreeNode(
                childNodeId,
                NodeKind.ACTIVE_SKILL,
                cx,
                cy,
                26,
                child.accentColor(),
                child.displayName(),
                null,
                0,
                child,
                null,
                child.texture(),
                ItemStack.EMPTY,
                List.of(parentNode.nodeId())
            );
            nodes.add(childNode);
            byId.put(childNodeId, childNode);
            placeChildren(child, childNode, dirX, dirY, cursorY, childrenMap, nodes, byId);
            cursorY += dirY * (span * 40.0f);
        }
    }

    public static TreeGraph buildMagicTree(List<MagicSpellView> allSpells, ProgressionConfig config) {
        if (config.isCustomMagicTreeEnabled()) {
            return buildCustomMagicTree(allSpells, config);
        }
        return buildDefaultMagicTree(allSpells, config);
    }

    private static TreeGraph buildCustomMagicTree(List<MagicSpellView> allSpells, ProgressionConfig config) {
        List<TreeNode> nodes = new ArrayList<>();
        Map<String, TreeNode> byId = new LinkedHashMap<>();

        Map<ResourceLocation, MagicSpellView> bySpellId = new HashMap<>();
        for (MagicSpellView view : allSpells) {
            if (config.getMagicRule(view.id()).mode() != SkillAvailability.DISABLED) {
                bySpellId.put(view.id(), view);
            }
        }

        Map<ResourceLocation, ActiveNodeLayout> layout = config.getMagicTreeLayoutView();
        for (Map.Entry<ResourceLocation, ActiveNodeLayout> entry : layout.entrySet()) {
            ResourceLocation spellId = entry.getKey();
            MagicSpellView view = bySpellId.get(spellId);
            if (view == null) {
                continue;
            }
            ActiveNodeLayout placed = entry.getValue();
            List<String> parents = new ArrayList<>();
            for (ResourceLocation dep : placed.dependencies()) {
                if (layout.containsKey(dep) && bySpellId.containsKey(dep) && !dep.equals(spellId)) {
                    parents.add(magicSpellNodeId(dep));
                }
            }
            String nodeId = magicSpellNodeId(spellId);
            TreeNode node = new TreeNode(
                nodeId,
                NodeKind.MAGIC_SPELL,
                placed.x(),
                placed.y(),
                26,
                view.accentColor(),
                view.displayName(),
                null,
                0,
                null,
                view,
                view.texture(),
                ItemStack.EMPTY,
                List.copyOf(parents)
            );
            nodes.add(node);
            byId.put(nodeId, node);
        }
        return new TreeGraph(nodes, byId);
    }

    public static Map<ResourceLocation, ActiveNodeLayout> exportDefaultMagicLayout(
        List<MagicSpellView> allSpells,
        ProgressionConfig config
    ) {
        TreeGraph defaultGraph = buildDefaultMagicTree(allSpells, config);
        Map<ResourceLocation, ActiveNodeLayout> out = new LinkedHashMap<>();
        for (TreeNode node : defaultGraph.nodes()) {
            if (node.kind() != NodeKind.MAGIC_SPELL || node.magicSpell() == null) {
                continue;
            }
            List<ResourceLocation> deps = new ArrayList<>();
            for (String pid : node.parentNodeIds()) {
                TreeNode parent = defaultGraph.byId().get(pid);
                if (parent != null && parent.kind() == NodeKind.MAGIC_SPELL && parent.magicSpell() != null) {
                    deps.add(parent.magicSpell().id());
                }
            }
            out.put(node.magicSpell().id(), new ActiveNodeLayout(snapToGrid(node.x()), snapToGrid(node.y()), deps));
        }
        return out;
    }

    private static TreeGraph buildDefaultMagicTree(List<MagicSpellView> allSpells, ProgressionConfig config) {
        List<TreeNode> nodes = new ArrayList<>();
        Map<String, TreeNode> byId = new LinkedHashMap<>();

        TreeNode origin = new TreeNode(
            "magic:origin",
            NodeKind.ORIGIN,
            0.0f,
            0.0f,
            26,
            0xFFB07CE8,
            ProgressionLocalization.tr("node.swampwanderer.magic_origin"),
            null,
            0,
            null,
            null,
            null,
            new ItemStack(Items.ENCHANTED_BOOK),
            List.of()
        );
        nodes.add(origin);
        byId.put(origin.nodeId(), origin);

        String[] roles = {"attack", "defense", "summon", "control", "utility"};
        float[][] hubCoords = {
            {-80.0f, -48.0f},
            {80.0f, -48.0f},
            {-80.0f, 48.0f},
            {80.0f, 48.0f},
            {0.0f, 96.0f}
        };
        float[][] dirs = {
            {-1.0f, -1.0f},
            {1.0f, -1.0f},
            {-1.0f, 1.0f},
            {1.0f, 1.0f},
            {0.0f, 1.0f}
        };
        int[] roleColors = {0xFFE06D53, 0xFF56C296, 0xFFB07CE8, 0xFFE6BA5C, 0xFF5AA9E6};
        ItemStack[] roleIcons = {
            new ItemStack(Items.BLAZE_POWDER),
            new ItemStack(Items.GOLDEN_APPLE),
            new ItemStack(Items.BONE),
            new ItemStack(Items.ENDER_PEARL),
            new ItemStack(Items.COMPASS)
        };

        Map<String, List<MagicSpellView>> grouped = new HashMap<>();
        for (MagicSpellView view : allSpells) {
            if (config.getMagicRule(view.id()).mode() == SkillAvailability.DISABLED) {
                continue;
            }
            grouped.computeIfAbsent(view.roleKey(), k -> new ArrayList<>()).add(view);
        }

        for (int c = 0; c < roles.length; c++) {
            String roleKey = roles[c];
            String hubId = "magic_hub:" + roleKey;
            float hx = hubCoords[c][0];
            float hy = hubCoords[c][1];
            TreeNode hub = new TreeNode(
                hubId,
                NodeKind.CATEGORY_HUB,
                hx,
                hy,
                22,
                roleColors[c],
                ProgressionLocalization.tr("magic_role.swampwanderer." + roleKey),
                null,
                0,
                null,
                null,
                null,
                roleIcons[c],
                List.of(origin.nodeId())
            );
            nodes.add(hub);
            byId.put(hubId, hub);

            List<MagicSpellView> roleSpells = grouped.getOrDefault(roleKey, List.of());
            int cols = roleKey.equals("utility") ? 4 : 3;
            for (int i = 0; i < roleSpells.size(); i++) {
                MagicSpellView spell = roleSpells.get(i);
                int col = i % cols;
                int row = i / cols;
                float sx;
                float sy;
                if (dirs[c][0] == 0.0f) {
                    sx = hx + (col - (cols - 1) * 0.5f) * 38.0f;
                    sy = hy + 42.0f + row * 38.0f;
                } else {
                    sx = hx + dirs[c][0] * (44.0f + col * 38.0f);
                    sy = hy + dirs[c][1] * (12.0f + row * 38.0f);
                }
                String nodeId = magicSpellNodeId(spell.id());
                TreeNode node = new TreeNode(
                    nodeId,
                    NodeKind.MAGIC_SPELL,
                    snapToGrid(sx),
                    snapToGrid(sy),
                    26,
                    spell.accentColor(),
                    spell.displayName(),
                    null,
                    0,
                    null,
                    spell,
                    spell.texture(),
                    ItemStack.EMPTY,
                    List.of(hubId)
                );
                nodes.add(node);
                byId.put(nodeId, node);
            }
        }

        return new TreeGraph(nodes, byId);
    }
}
