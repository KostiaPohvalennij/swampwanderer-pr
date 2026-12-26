package com.swampwanderer.client;

import com.swampwanderer.compat.EpicFightSkillBridge;
import com.swampwanderer.compat.EpicFightSkillBridge.ActiveSkillView;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.progression.PassiveStat;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.ProgressionConfig.ActiveRule;
import com.swampwanderer.progression.ProgressionConfig.PassiveRule;
import com.swampwanderer.progression.ProgressionConfig.SkillAvailability;
import com.swampwanderer.progression.ProgressionCorePayloads.DevActionPayload;
import com.swampwanderer.progression.ProgressionCorePayloads.SaveDevConfigPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * In-game Dev Menu for tuning Passive Stat scaling/caps, Active Skill availability
 * (always active vs learnable vs disabled), max ranks, and category test points.
 */
public class ProgressionDevScreen extends Screen {
    private static final int DEV_ACTIVE_ROW_H = 38;
    private static final int DEV_ACTIVE_GAP = 4;
    private static final String[] FILTER_KEYS = {"all", "dodge", "guard", "mover", "identity"};
    private static final String[] MAGIC_FILTER_KEYS = {"all", "attack", "defense", "summon", "control", "utility"};

    private final ProgressionScreen.Tab returnTab;
    private ProgressionScreen.Tab devTab;
    private ProgressionConfig draft;
    private String activeFilter = "all";
    private int scrollOffset = 0;
    private PassiveStat expandedLevelsStat = null;

    private int left;
    private int top;
    private int panelW;
    private int panelH;

    private List<ActiveSkillView> cachedSkills = List.of();
    private List<MagicSpellView> cachedMagicSpells = List.of();
    private final List<ClickAction> clickActions = new ArrayList<>();
    private final List<HoverTip> hoverTips = new ArrayList<>();

    private record ClickAction(int x, int y, int w, int h, Runnable action) {}
    private record HoverTip(int x, int y, int w, int h, Component text) {}

    public ProgressionDevScreen(ProgressionScreen.Tab returnTab) {
        super(ProgressionLocalization.tr("screen.swampwanderer.dev.title"));
        this.returnTab = returnTab;
        this.devTab = returnTab;
        this.draft = ProgressionClientState.getConfig().copy();
    }

    @Override
    protected void init() {
        super.init();
        this.panelW = Math.max(320, this.width - 8);
        this.panelH = Math.max(220, this.height - 28);
        this.left = 4;
        this.top = 24;
        this.cachedSkills = ProgressionLocalization.localizeActiveSkills(EpicFightSkillBridge.listActiveSkills());
        this.cachedMagicSpells = IronsSpellbooksCompat.listMagicSpells();
        populateWidgets();
    }

    private void populateWidgets() {
        this.clearWidgets();

        addRenderableWidget(new InventoryTabWidget(
            () -> this.left, () -> this.top, 4, -21, 74, 21,
            ProgressionLocalization.tr("button.swampwanderer.back"), false, 0xFFB89B62,
            () -> {
                if (this.minecraft != null) {
                    this.minecraft.setScreen(new ProgressionScreen(this.returnTab));
                }
            }
        ));
        addRenderableWidget(new InventoryTabWidget(
            () -> this.left, () -> this.top, 80, -21, 102, 21,
            ProgressionLocalization.tr("tab.swampwanderer.dev_passive"), this.devTab == ProgressionScreen.Tab.PASSIVE, 0xFFE05A5A,
            () -> switchDevTab(ProgressionScreen.Tab.PASSIVE)
        ));
        addRenderableWidget(new InventoryTabWidget(
            () -> this.left, () -> this.top, 184, -21, 102, 21,
            ProgressionLocalization.tr("tab.swampwanderer.dev_active"), this.devTab == ProgressionScreen.Tab.ACTIVE, 0xFF53C9A3,
            () -> switchDevTab(ProgressionScreen.Tab.ACTIVE)
        ));
        addRenderableWidget(new InventoryTabWidget(
            () -> this.left, () -> this.top, 288, -21, 96, 21,
            ProgressionLocalization.tr("tab.swampwanderer.dev_magic"), this.devTab == ProgressionScreen.Tab.MAGIC, 0xFFB07CE8,
            () -> switchDevTab(ProgressionScreen.Tab.MAGIC)
        ));

        addRenderableWidget(Button.builder(Component.literal("x"), btn -> this.onClose())
            .bounds(this.left + this.panelW - 20, this.top + 6, 14, 14)
            .build());

        if (this.devTab == ProgressionScreen.Tab.ACTIVE || this.devTab == ProgressionScreen.Tab.MAGIC) {
            int fx = this.left + 10;
            int fy = this.top + 30;
            String[] keys = this.devTab == ProgressionScreen.Tab.MAGIC ? MAGIC_FILTER_KEYS : FILTER_KEYS;
            int color = this.devTab == ProgressionScreen.Tab.MAGIC ? 0xFFB07CE8 : 0xFF53C9A3;
            for (String key : keys) {
                String locKey = this.devTab == ProgressionScreen.Tab.MAGIC && !"all".equals(key)
                    ? "magic_role.swampwanderer." + key
                    : "filter.swampwanderer." + key;
                Component lbl = ProgressionLocalization.tr(locKey);
                int w = Math.max(34, this.font.width(lbl) + 12);
                addRenderableWidget(new InventoryTabWidget(
                    () -> this.left, () -> this.top, fx - this.left, fy - this.top, w, 16,
                    lbl, key.equals(this.activeFilter), color,
                    () -> {
                        this.activeFilter = key;
                        this.scrollOffset = 0;
                        populateWidgets();
                    }
                ));
                fx += w + 4;
            }
        }

        // Bottom toolbar: unified point / XP grant + Reset + Save buttons
        int by = this.top + this.panelH - 26;
        addRenderableWidget(Button.builder(ProgressionLocalization.tr("button.swampwanderer.dev_add_point_1"), btn ->
            PacketDistributor.sendToServer(new DevActionPayload(DevActionPayload.GRANT_PASSIVE_POINTS, 1))
        ).bounds(this.left + 10, by, 62, 18).build());

        addRenderableWidget(Button.builder(ProgressionLocalization.tr("button.swampwanderer.dev_add_point_5"), btn ->
            PacketDistributor.sendToServer(new DevActionPayload(DevActionPayload.GRANT_PASSIVE_POINTS, 5))
        ).bounds(this.left + 76, by, 64, 18).build());

        addRenderableWidget(Button.builder(ProgressionLocalization.tr("button.swampwanderer.dev_add_xp"), btn ->
            PacketDistributor.sendToServer(new DevActionPayload(DevActionPayload.GRANT_RPG_XP, 50))
        ).bounds(this.left + 144, by, 72, 18).build());

        addRenderableWidget(Button.builder(ProgressionLocalization.tr("button.swampwanderer.dev_reset"), btn ->
            PacketDistributor.sendToServer(new DevActionPayload(DevActionPayload.RESET_OWN_RANKS, 0))
        ).bounds(this.left + 220, by, 64, 18).build());

        addRenderableWidget(Button.builder(ProgressionLocalization.tr("button.swampwanderer.dev_save"), btn ->
            PacketDistributor.sendToServer(new SaveDevConfigPayload(this.draft.toTag()))
        ).bounds(this.left + this.panelW - 88, by, 78, 18).build());
    }

    private void switchDevTab(ProgressionScreen.Tab tab) {
        if (this.devTab == tab) {
            return;
        }
        this.devTab = tab;
        this.activeFilter = "all";
        this.scrollOffset = 0;
        populateWidgets();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        ProgressionUi.drawPanelFrame(g, this.left, this.top, this.panelW, this.panelH);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.clickActions.clear();
        this.hoverTips.clear();
        super.render(g, mouseX, mouseY, partialTick);

        g.drawString(this.font, ProgressionLocalization.tr("screen.swampwanderer.dev.header"), this.left + 12, this.top + 9, 0xFFF3E2BC);

        String ptsSummary = ProgressionLocalization.tr(
            "screen.swampwanderer.dev.points_summary",
            ProgressionClientState.getRpgLevel(),
            ProgressionClientState.getRpgXp(),
            ProgressionClientState.getRpgXpNext(),
            ProgressionClientState.getSkillPoints()
        ).getString();
        g.drawString(this.font, ptsSummary, this.left + 138, this.top + 9, 0xFF9DF09F);

        if (this.devTab == ProgressionScreen.Tab.PASSIVE) {
            renderPassiveDevRows(g, mouseX, mouseY);
        } else {
            renderRuleDevRows(g, mouseX, mouseY, this.devTab == ProgressionScreen.Tab.MAGIC);
        }
        for (int i = this.hoverTips.size() - 1; i >= 0; i--) {
            HoverTip tip = this.hoverTips.get(i);
            if (ProgressionUi.contains(tip.x, tip.y, tip.w, tip.h, mouseX, mouseY)) {
                g.renderComponentTooltip(this.font, List.of(tip.text), mouseX, mouseY);
                break;
            }
        }
    }

    private void renderPassiveDevRows(GuiGraphics g, int mouseX, int mouseY) {
        int listX = this.left + 10;
        int listY = this.top + 34;
        int listW = this.panelW - 26;
        int listH = Math.max(40, this.panelH - 80);
        int rowH = 42;
        int gap = 4;

        PassiveStat[] stats = PassiveStat.values();
        int totalH = 0;
        for (int i = 0; i < stats.length; i++) {
            totalH += rowH + extraLevelsHeight(stats[i]) + gap;
        }
        totalH = Math.max(0, totalH - gap);
        int maxScroll = Math.max(0, totalH - listH);
        this.scrollOffset = Math.max(0, Math.min(maxScroll, this.scrollOffset));

        g.enableScissor(listX, listY, listX + listW, listY + listH);
        int curY = listY - this.scrollOffset;
        for (int i = 0; i < stats.length; i++) {
            PassiveStat stat = stats[i];
            int extraH = extraLevelsHeight(stat);
            int curRowH = rowH + extraH;
            int ry = curY;
            curY += curRowH + gap;
            if (ry + curRowH < listY || ry > listY + listH) {
                continue;
            }
            PassiveRule rule = this.draft.getPassiveRule(stat);
            g.fill(listX, ry, listX + listW, ry + curRowH, 0xFF1A171E);
            g.fill(listX, ry, listX + 3, ry + curRowH, stat.accentColor());
            g.fill(listX, ry + curRowH - 1, listX + listW, ry + curRowH, 0xFF332B24);

            g.drawString(this.font, ProgressionLocalization.tr(stat.titleKey()), listX + 10, ry + 5, 0xFFF5ECD8);
            double maxTotal = rule.cumulativeBonus(stat, rule.maxLevel());
            g.drawString(
                this.font,
                ProgressionLocalization.tr("dev.swampwanderer.max_total", PassiveStat.formatAmount(maxTotal)),
                listX + 102, ry + 5, 0xFF7BE3FF
            );

            boolean isExpanded = this.expandedLevelsStat == stat;
            addScissoredButton(
                g, listX, listY, listW, listH,
                listX + listW - 116, ry + 3, 48, 13, "Рівні",
                isExpanded ? 0xFF3D3456 : (rule.levelValues().isEmpty() ? 0xFF282430 : 0xFF2D4A3E),
                mouseX, mouseY,
                () -> this.expandedLevelsStat = (this.expandedLevelsStat == stat ? null : stat)
            );

            String toggleTxt = ProgressionLocalization.tr(
                rule.enabled() ? "button.swampwanderer.enabled" : "button.swampwanderer.disabled"
            ).getString();
            addScissoredButton(
                g, listX, listY, listW, listH,
                listX + listW - 64, ry + 3, 56, 13, toggleTxt,
                rule.enabled() ? 0xFF2F5E3F : 0xFF633232, mouseX, mouseY,
                () -> this.draft.setPassiveRule(stat, new PassiveRule(!rule.enabled(), rule.perLevel(), rule.maxLevel(), rule.pointCost(), rule.levelValues()))
            );
            addScissoredHoverTip(listX, listY, listW, listH, listX + listW - 64, ry + 3, 56, 13, ProgressionLocalization.tr("tip.swampwanderer.enabled"));

            int sy = ry + 22;
            double stepPer = Screen.hasShiftDown() ? stat.stepAmount() * 5.0 : stat.stepAmount();
            drawScissoredStepper(
                g, listX, listY, listW, listH,
                listX + 8, sy,
                ProgressionLocalization.tr("dev.swampwanderer.per_level").getString(),
                PassiveStat.formatAmount(rule.perLevel()),
                mouseX, mouseY,
                () -> this.draft.setPassiveRule(stat, new PassiveRule(rule.enabled(), rule.perLevel() - stepPer, rule.maxLevel(), rule.pointCost(), rule.levelValues())),
                () -> this.draft.setPassiveRule(stat, new PassiveRule(rule.enabled(), rule.perLevel() + stepPer, rule.maxLevel(), rule.pointCost(), rule.levelValues()))
            );
            addScissoredHoverTip(listX, listY, listW, listH, listX + 8, sy, 92, 13, ProgressionLocalization.tr("tip.swampwanderer.per_level"));

            int stepMax = Screen.hasShiftDown() ? 5 : 1;
            drawScissoredStepper(
                g, listX, listY, listW, listH,
                listX + 108, sy,
                ProgressionLocalization.tr("dev.swampwanderer.max_level").getString(),
                String.valueOf(rule.maxLevel()),
                mouseX, mouseY,
                () -> this.draft.setPassiveRule(stat, new PassiveRule(rule.enabled(), rule.perLevel(), rule.maxLevel() - stepMax, rule.pointCost(), rule.levelValues())),
                () -> this.draft.setPassiveRule(stat, new PassiveRule(rule.enabled(), rule.perLevel(), rule.maxLevel() + stepMax, rule.pointCost(), rule.levelValues()))
            );
            addScissoredHoverTip(listX, listY, listW, listH, listX + 108, sy, 92, 13, ProgressionLocalization.tr("tip.swampwanderer.max_level"));

            drawScissoredStepper(
                g, listX, listY, listW, listH,
                listX + 206, sy,
                ProgressionLocalization.tr("dev.swampwanderer.cost").getString(),
                String.valueOf(rule.pointCost()),
                mouseX, mouseY,
                () -> this.draft.setPassiveRule(stat, new PassiveRule(rule.enabled(), rule.perLevel(), rule.maxLevel(), rule.pointCost() - 1, rule.levelValues())),
                () -> this.draft.setPassiveRule(stat, new PassiveRule(rule.enabled(), rule.perLevel(), rule.maxLevel(), rule.pointCost() + 1, rule.levelValues()))
            );
            addScissoredHoverTip(listX, listY, listW, listH, listX + 206, sy, 92, 13, ProgressionLocalization.tr("tip.swampwanderer.cost"));

            if (isExpanded) {
                int ey = ry + rowH + 2;
                g.fill(listX + 6, ey - 2, listX + listW - 6, ey - 1, 0xFF3A3244);
                g.drawString(this.font, "Значення по рівнях:", listX + 10, ey + 2, 0xFFD4AF37);
                addScissoredButton(
                    g, listX, listY, listW, listH,
                    listX + listW - 72, ey, 64, 12, "Скинути",
                    0xFF473136, mouseX, mouseY,
                    () -> this.draft.setPassiveRule(stat, rule.withLevelValues(List.of()))
                );
                int cols = 3;
                int colW = Math.max(88, (listW - 20) / cols);
                for (int r = 1; r <= rule.maxLevel(); r++) {
                    int idx = r - 1;
                    int gx = listX + 8 + (idx % cols) * colW;
                    int gy = ey + 16 + (idx / cols) * 16;
                    if (gy + 14 < listY || gy > listY + listH) {
                        continue;
                    }
                    final int targetRank = r;
                    double val = rule.stepBonus(stat, r);
                    drawScissoredStepper(
                        g, listX, listY, listW, listH,
                        gx, gy,
                        "Р" + r + ":",
                        PassiveStat.formatAmount(val),
                        mouseX, mouseY,
                        () -> adjustPassiveLevelValue(stat, rule, targetRank, -stepPer),
                        () -> adjustPassiveLevelValue(stat, rule, targetRank, stepPer)
                    );
                }
            }
        }
        g.disableScissor();

        int barX = listX + listW + 4;
        g.fill(barX, listY, barX + 4, listY + listH, 0xFF131116);
        if (maxScroll > 0) {
            int thumbH = Math.max(18, Math.round((listH / (float) totalH) * listH));
            int thumbY = listY + Math.round((this.scrollOffset / (float) maxScroll) * (listH - thumbH));
            g.fill(barX, thumbY, barX + 4, thumbY + thumbH, 0xFFC8A252);
        }

        g.drawCenteredString(
            this.font,
            ProgressionLocalization.tr("dev.swampwanderer.shift_hint"),
            this.left + this.panelW / 2,
            this.top + this.panelH - 40,
            0xFF9A9080
        );
    }

    private int extraLevelsHeight(PassiveStat stat) {
        if (this.expandedLevelsStat != stat) {
            return 0;
        }
        int maxLvl = Math.max(1, this.draft.getPassiveRule(stat).maxLevel());
        int rows = (maxLvl + 2) / 3;
        return 20 + rows * 16;
    }

    private void adjustPassiveLevelValue(PassiveStat stat, PassiveRule rule, int targetRank, double delta) {
        int maxLvl = Math.max(1, rule.maxLevel());
        List<Double> vals = new ArrayList<>(maxLvl);
        for (int r = 1; r <= maxLvl; r++) {
            vals.add(rule.stepBonus(stat, r));
        }
        int idx = targetRank - 1;
        if (idx >= 0 && idx < vals.size()) {
            double updated = Math.max(0.0, Math.round((vals.get(idx) + delta) * 1000.0) / 1000.0);
            vals.set(idx, updated);
            this.draft.setPassiveRule(stat, rule.withLevelValues(vals));
        }
    }

    private List<ActiveSkillView> getFilteredSkills() {
        if ("all".equals(this.activeFilter)) {
            return this.cachedSkills;
        }
        List<ActiveSkillView> out = new ArrayList<>();
        for (ActiveSkillView view : this.cachedSkills) {
            if (this.activeFilter.equals(view.categoryKey())) {
                out.add(view);
            }
        }
        return out;
    }

    private record DevRuleEntry(ResourceLocation id, Component displayName, int accentColor) {}

    private List<DevRuleEntry> getFilteredDevEntries(boolean magic) {
        List<DevRuleEntry> out = new ArrayList<>();
        if (magic) {
            for (MagicSpellView spell : this.cachedMagicSpells) {
                if ("all".equals(this.activeFilter) || this.activeFilter.equals(spell.roleKey())) {
                    out.add(new DevRuleEntry(spell.id(), spell.displayName(), spell.accentColor()));
                }
            }
        } else {
            for (ActiveSkillView view : this.cachedSkills) {
                if ("all".equals(this.activeFilter) || this.activeFilter.equals(view.categoryKey())) {
                    out.add(new DevRuleEntry(view.id(), view.displayName(), view.accentColor()));
                }
            }
        }
        return out;
    }

    private void renderRuleDevRows(GuiGraphics g, int mouseX, int mouseY, boolean magic) {
        int listX = this.left + 10;
        int listY = this.top + 51;
        int listW = this.panelW - 26;
        int listH = this.panelH - 84;

        List<DevRuleEntry> entries = getFilteredDevEntries(magic);
        if (entries.isEmpty()) {
            g.drawCenteredString(this.font, ProgressionLocalization.tr("screen.swampwanderer.no_skills"), this.left + this.panelW / 2, listY + 42, 0xFFAAAAAA);
            return;
        }

        int totalH = entries.size() * (DEV_ACTIVE_ROW_H + DEV_ACTIVE_GAP) - DEV_ACTIVE_GAP;
        int maxScroll = Math.max(0, totalH - listH);
        this.scrollOffset = Math.max(0, Math.min(maxScroll, this.scrollOffset));

        g.enableScissor(listX, listY, listX + listW, listY + listH);
        for (int i = 0; i < entries.size(); i++) {
            DevRuleEntry view = entries.get(i);
            int ry = listY + i * (DEV_ACTIVE_ROW_H + DEV_ACTIVE_GAP) - this.scrollOffset;
            if (ry + DEV_ACTIVE_ROW_H < listY || ry > listY + listH) {
                continue;
            }

            ResourceLocation id = view.id();
            ActiveRule rule = magic ? this.draft.getMagicRule(id) : this.draft.getActiveRule(id);

            g.fill(listX, ry, listX + listW, ry + DEV_ACTIVE_ROW_H, 0xFF1A171E);
            g.fill(listX, ry, listX + 3, ry + DEV_ACTIVE_ROW_H, view.accentColor());
            g.fill(listX, ry + DEV_ACTIVE_ROW_H - 1, listX + listW, ry + DEV_ACTIVE_ROW_H, 0xFF332B24);

            String clippedName = this.font.plainSubstrByWidth(view.displayName().getString(), listW - (magic ? 100 : 180));
            g.drawString(this.font, clippedName, listX + 8, ry + 4, 0xFFF5ECD8);

            // Availability mode cycler
            int modeColor = switch (rule.mode()) {
                case ALWAYS_ACTIVE -> 0xFF2E6146;
                case STARTER_LEARNED -> 0xFF3E635A;
                case LEARNABLE -> 0xFF3E4F6E;
                case DISABLED -> 0xFF5E3131;
            };
            String modeTxt = ProgressionLocalization.tr("mode.swampwanderer.short." + rule.mode().name()).getString();
            addScissoredButton(
                g, listX, listY, listW, listH,
                listX + listW - 86, ry + 3, 82, 13, modeTxt, modeColor, mouseX, mouseY,
                () -> {
                    ActiveRule updated = rule.withValues(rule.mode().next(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost());
                    if (magic) this.draft.setMagicRule(id, updated); else this.draft.setActiveRule(id, updated);
                }
            );
            addScissoredHoverTip(listX, listY, listW, listH, listX + listW - 86, ry + 3, 82, 13, ProgressionLocalization.tr("tip.swampwanderer.mode"));

            if (!magic) {
                String stackTxt = ProgressionLocalization.tr(rule.coexist() ? "button.swampwanderer.coexist_on" : "button.swampwanderer.coexist_off").getString();
                addScissoredButton(
                    g, listX, listY, listW, listH,
                    listX + listW - 166, ry + 3, 76, 13, stackTxt, rule.coexist() ? 0xFF2D5148 : 0xFF383A44, mouseX, mouseY,
                    () -> this.draft.setActiveRule(id, rule.withCoexist(!rule.coexist()))
                );
                addScissoredHoverTip(listX, listY, listW, listH, listX + listW - 166, ry + 3, 76, 13, ProgressionLocalization.tr("tip.swampwanderer.coexist"));
            }

            int sy = ry + 20;
            drawScissoredStepper(
                g, listX, listY, listW, listH,
                listX + 8, sy,
                ProgressionLocalization.tr("dev.swampwanderer.max_level").getString(),
                String.valueOf(rule.maxLevel()),
                mouseX, mouseY,
                () -> {
                    ActiveRule u = rule.withValues(rule.mode(), rule.maxLevel() - 1, rule.reductionPerLevelPercent(), rule.pointCost());
                    if (magic) this.draft.setMagicRule(id, u); else this.draft.setActiveRule(id, u);
                },
                () -> {
                    ActiveRule u = rule.withValues(rule.mode(), rule.maxLevel() + 1, rule.reductionPerLevelPercent(), rule.pointCost());
                    if (magic) this.draft.setMagicRule(id, u); else this.draft.setActiveRule(id, u);
                }
            );
            addScissoredHoverTip(listX, listY, listW, listH, listX + 8, sy, 92, 13, ProgressionLocalization.tr("tip.swampwanderer.max_level"));

            drawScissoredStepper(
                g, listX, listY, listW, listH,
                listX + 106, sy,
                ProgressionLocalization.tr("dev.swampwanderer.reduction").getString(),
                rule.reductionPerLevelPercent() + "%",
                mouseX, mouseY,
                () -> {
                    ActiveRule u = rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent() - 1, rule.pointCost());
                    if (magic) this.draft.setMagicRule(id, u); else this.draft.setActiveRule(id, u);
                },
                () -> {
                    ActiveRule u = rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent() + 1, rule.pointCost());
                    if (magic) this.draft.setMagicRule(id, u); else this.draft.setActiveRule(id, u);
                }
            );
            addScissoredHoverTip(listX, listY, listW, listH, listX + 106, sy, 92, 13, ProgressionLocalization.tr("tip.swampwanderer.reduction"));

            drawScissoredStepper(
                g, listX, listY, listW, listH,
                listX + 208, sy,
                ProgressionLocalization.tr("dev.swampwanderer.cost").getString(),
                String.valueOf(rule.pointCost()),
                mouseX, mouseY,
                () -> {
                    ActiveRule u = rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost() - 1);
                    if (magic) this.draft.setMagicRule(id, u); else this.draft.setActiveRule(id, u);
                },
                () -> {
                    ActiveRule u = rule.withValues(rule.mode(), rule.maxLevel(), rule.reductionPerLevelPercent(), rule.pointCost() + 1);
                    if (magic) this.draft.setMagicRule(id, u); else this.draft.setActiveRule(id, u);
                }
            );
            addScissoredHoverTip(listX, listY, listW, listH, listX + 208, sy, 92, 13, ProgressionLocalization.tr("tip.swampwanderer.cost"));
        }
        g.disableScissor();

        int barX = listX + listW + 4;
        g.fill(barX, listY, barX + 4, listY + listH, 0xFF131116);
        if (maxScroll > 0) {
            int thumbH = Math.max(18, Math.round((listH / (float) totalH) * listH));
            int thumbY = listY + Math.round((this.scrollOffset / (float) maxScroll) * (listH - thumbH));
            g.fill(barX, thumbY, barX + 4, thumbY + thumbH, magic ? 0xFFB07CE8 : 0xFFC8A252);
        }
    }

    private void drawStepper(
        GuiGraphics g, int x, int y, String label, String value, int mouseX, int mouseY, Runnable onDec, Runnable onInc
    ) {
        g.drawString(this.font, label, x, y + 3, 0xFFB8B0A0);
        int bx = x + 32;
        addClickableButton(g, bx, y, 13, 14, "-", 0xFF3E3540, mouseX, mouseY, onDec);
        g.drawCenteredString(this.font, value, bx + 26, y + 3, 0xFFF7ECD4);
        addClickableButton(g, bx + 40, y, 13, 14, "+", 0xFF344C3B, mouseX, mouseY, onInc);
    }

    private void drawScissoredStepper(
        GuiGraphics g, int sx, int sy, int sw, int sh,
        int x, int y, String label, String value, int mouseX, int mouseY, Runnable onDec, Runnable onInc
    ) {
        g.drawString(this.font, label, x, y + 3, 0xFFB8B0A0);
        int bx = x + 34;
        addScissoredButton(g, sx, sy, sw, sh, bx, y, 12, 13, "-", 0xFF3E3540, mouseX, mouseY, onDec);
        g.drawCenteredString(this.font, value, bx + 25, y + 3, 0xFFF7ECD4);
        addScissoredButton(g, sx, sy, sw, sh, bx + 38, y, 12, 13, "+", 0xFF344C3B, mouseX, mouseY, onInc);
    }

    private void addClickableButton(
        GuiGraphics g, int x, int y, int w, int h, String text, int fill, int mouseX, int mouseY, Runnable action
    ) {
        ProgressionUi.drawMiniButton(g, this.font, x, y, w, h, text, true, mouseX, mouseY, fill);
        this.clickActions.add(new ClickAction(x, y, w, h, action));
    }

    private void addScissoredButton(
        GuiGraphics g, int sx, int sy, int sw, int sh,
        int x, int y, int w, int h, String text, int fill, int mouseX, int mouseY, Runnable action
    ) {
        boolean insideScissor = mouseY >= sy && mouseY <= sy + sh && mouseX >= sx && mouseX <= sx + sw;
        ProgressionUi.drawMiniButton(g, this.font, x, y, w, h, text, true, insideScissor ? mouseX : -1, insideScissor ? mouseY : -1, fill);
        int cy1 = Math.max(sy, y);
        int cy2 = Math.min(sy + sh, y + h);
        if (cy2 > cy1) {
            this.clickActions.add(new ClickAction(x, cy1, w, cy2 - cy1, action));
        }
    }

    private void addScissoredHoverTip(int sx, int sy, int sw, int sh, int x, int y, int w, int h, Component tip) {
        int cy1 = Math.max(sy, y);
        int cy2 = Math.min(sy + sh, y + h);
        int cx1 = Math.max(sx, x);
        int cx2 = Math.min(sx + sw, x + w);
        if (cy2 > cy1 && cx2 > cx1) {
            this.hoverTips.add(new HoverTip(cx1, cy1, cx2 - cx1, cy2 - cy1, tip));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (ClickAction item : this.clickActions) {
                if (ProgressionUi.contains(item.x, item.y, item.w, item.h, mouseX, mouseY)) {
                    if (this.minecraft != null) {
                        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    }
                    item.action.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.devTab == ProgressionScreen.Tab.PASSIVE) {
            int listH = Math.max(40, this.panelH - 80);
            int totalH = PassiveStat.values().length * (42 + 4) - 4;
            int maxScroll = Math.max(0, totalH - listH);
            this.scrollOffset = Math.max(0, Math.min(maxScroll, this.scrollOffset - (int) (scrollY * 18)));
            return true;
        }
        if (this.devTab == ProgressionScreen.Tab.ACTIVE || this.devTab == ProgressionScreen.Tab.MAGIC) {
            int listH = this.panelH - 84;
            List<DevRuleEntry> entries = getFilteredDevEntries(this.devTab == ProgressionScreen.Tab.MAGIC);
            int totalH = entries.size() * (DEV_ACTIVE_ROW_H + DEV_ACTIVE_GAP) - DEV_ACTIVE_GAP;
            int maxScroll = Math.max(0, totalH - listH);
            this.scrollOffset = Math.max(0, Math.min(maxScroll, this.scrollOffset - (int) (scrollY * 18)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        Minecraft mc = this.minecraft;
        if (mc != null && InventoryTabsHandler.OPEN_PROGRESSION_KEY.matches(keyCode, scanCode)) {
            mc.setScreen(new ProgressionScreen(this.returnTab));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
