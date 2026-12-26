package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.swampwanderer.classes.ClassConfigManager;
import com.swampwanderer.client.InventoryFtbLayoutPanel.CurioSlotEntry;
import com.swampwanderer.combat.ArmorWeightSystem;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.event.ArmorDefenseHandler;
import com.swampwanderer.progression.ProgressionCorePayloads.CurioSwapPayload;
import com.swampwanderer.progression.ProgressionCorePayloads.EquipBuiltInSpellPayload;
import com.swampwanderer.progression.ProgressionCorePayloads.ExtraBagActionPayload;
import com.swampwanderer.progression.ProgressionCorePayloads.ExtraBagClickPayload;
import com.swampwanderer.progression.ProgressionEvents;
import com.swampwanderer.reforge.ReforgeHelper;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;
import top.theillusivec4.curios.common.network.client.CPacketToggleRender;

/**
 * Grouped stats panel, Curios/ExtraBag/MagicSlots foreground rendering, and mouse/key/scroll handlers
 * for the styled FTB Inventory screen.
 */
final class InventoryStatsAndInteraction {
    private static int statsScroll = 0;
    private static int statsMaxScroll = 0;

    private InventoryStatsAndInteraction() {}

    static void renderGroupedStats(
        GuiGraphics g, Minecraft mc, int areaX, int areaY, int areaW, int areaH, int mouseX, int mouseY
    ) {
        if (mc.player == null || areaH <= 8) {
            return;
        }
        int hp = Math.round(mc.player.getHealth());
        int maxHp = Math.round(mc.player.getMaxHealth());
        int armor = mc.player.getArmorValue();
        double physDrPct = ArmorDefenseHandler.getPhysicalDamageReduction(mc.player) * 100.0;
        double magicDrPct = ArmorDefenseHandler.getMagicDamageReduction(mc.player) * 100.0;
        String physDrStr = Math.abs(physDrPct) < 0.05 ? "0%" : String.format(Locale.ROOT, "-%.1f%%", physDrPct);
        String magicDrStr = Math.abs(magicDrPct) < 0.05 ? "0%" : String.format(Locale.ROOT, "-%.1f%%", magicDrPct);

        int stamina = InventoryTabsHandler.cachedAttr(InventoryTabsHandler.ATTR_EF_STAMINA)
            .map(attr -> (int) Math.round(mc.player.getAttributeValue(attr)))
            .orElse(0);
        int maxMana = InventoryTabsHandler.cachedAttr(InventoryTabsHandler.ATTR_ISS_MAX_MANA)
            .map(attr -> (int) Math.round(mc.player.getAttributeValue(attr)))
            .orElse(0);
        int curMana = Math.max(0, Math.min(maxMana, IronsSpellbooksCompat.getClientMana()));

        double atkDmg = mc.player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double atkSpd = mc.player.getAttributeValue(Attributes.ATTACK_SPEED);
        double critPct = ProgressionEvents.computeCritChance(
            mc.player,
            ProgressionClientState.getData(),
            ProgressionClientState.getConfig(),
            false
        );
        double spellPowerPct = IronsSpellbooksCompat.isLoaded()
            ? InventoryTabsHandler.cachedAttr(InventoryTabsHandler.ATTR_ISS_SPELL_POWER)
                .map(attr -> mc.player.getAttributeValue(attr) * 100.0)
                .orElse(100.0)
            : 0.0;
        int moveSpdPct = (int) Math.round((mc.player.getAttributeValue(Attributes.MOVEMENT_SPEED) / 0.10) * 100.0);
        boolean showMoveSpd = moveSpdPct != 100;
        int kbResistPct = (int) Math.round(mc.player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) * 100.0);
        boolean showKbResist = kbResistPct >= 1;
        var armorWeight = ArmorWeightSystem.getWeightClass(mc.player);
        double gearAffinity = ArmorWeightSystem.computeClassGearAffinity(mc.player, ProgressionClientState.getClassData());
        boolean showGearAffinity = ProgressionClientState.getClassData().getCenterClass() != null && gearAffinity < 0.99;
        double externalLifeSteal = InventoryTabsHandler.cachedAttr(InventoryTabsHandler.ATTR_APOTHIC_LIFESTEAL)
            .map(mc.player::getAttribute)
            .map(inst -> Math.max(0.0, inst.getValue() - inst.getBaseValue()))
            .orElse(0.0);
        double reforgeLifeSteal = ReforgeHelper.collectEquippedBonuses(mc.player).lifestealRatio();
        double totalLifeStealPct = (externalLifeSteal + reforgeLifeSteal) * 100.0;
        boolean showLifeSteal = totalLifeStealPct >= 0.05;
        double luckVal = mc.player.getAttributeValue(Attributes.LUCK);
        boolean showLuck = Math.abs(luckVal) >= 0.05;
        int equippedCurios = 0;
        int equippedRelicsOrArtifacts = 0;
        var curiosOpt = CuriosApi.getCuriosInventory(mc.player);
        if (curiosOpt.isPresent()) {
            for (ICurioStacksHandler handler : curiosOpt.get().getCurios().values()) {
                IDynamicStackHandler stacks = handler.getStacks();
                for (int i = 0; i < stacks.getSlots(); i++) {
                    ItemStack curioStack = stacks.getStackInSlot(i);
                    if (!curioStack.isEmpty()) {
                        equippedCurios++;
                        String ns = BuiltInRegistries.ITEM.getKey(curioStack.getItem()).getNamespace();
                        if ("relics".equals(ns) || "artifacts".equals(ns)) {
                            equippedRelicsOrArtifacts++;
                        }
                    }
                }
            }
        }
        boolean showRelicsSection = equippedCurios > 0 || showLuck;

        int usedBag = InventoryFtbLayoutPanel.countUsedBagSlots(mc.player);
        int unlockedBag = InventoryFtbLayoutPanel.unlockedBagSlots();
        int maxBag = InventoryFtbLayoutPanel.maxBagSlots();

        int contentH = 0;
        contentH += 10 + 10 + 10 + (maxMana > 0 ? 10 : 0) + (showMoveSpd ? 10 : 0) + 2;
        contentH += 10 + 10 + (magicDrPct >= 0.05 ? 10 : 0) + (showKbResist ? 10 : 0) + 10 + (showGearAffinity ? 10 : 0) + 2;
        contentH += 10 + 10 + 10 + (IronsSpellbooksCompat.isLoaded() ? 10 : 0) + (showLifeSteal ? 10 : 0) + 2;
        if (showRelicsSection) {
            contentH += 10 + (equippedCurios > 0 ? 10 : 0) + (showLuck ? 10 : 0) + 2;
        }
        contentH += 10 + 10;

        statsMaxScroll = Math.max(0, contentH - areaH);
        statsScroll = Math.max(0, Math.min(statsMaxScroll, statsScroll));

        g.enableScissor(areaX, areaY, areaX + areaW, areaY + areaH);
        int y = areaY - statsScroll;
        int accent = InventoryThemeConfig.accent();
        int text = InventoryThemeConfig.text();
        int dim = InventoryThemeConfig.textDim();

        g.drawString(mc.font, "Основні", areaX + 2, y, accent); y += 10;
        g.drawString(mc.font, "HP: " + hp + "/" + maxHp, areaX + 4, y, InventoryThemeConfig.hpText()); y += 10;
        g.drawString(mc.font, "Витрив.: " + stamina, areaX + 4, y, InventoryThemeConfig.staminaText()); y += 10;
        if (maxMana > 0) {
            g.drawString(mc.font, "Мана: " + curMana + "/" + maxMana, areaX + 4, y, InventoryThemeConfig.manaText()); y += 10;
        }
        if (showMoveSpd) {
            g.drawString(mc.font, Component.translatable("ui.swampwanderer.inv.move_speed", moveSpdPct), areaX + 4, y, text); y += 10;
        }
        y += 2;

        g.drawString(mc.font, "Захист", areaX + 2, y, accent); y += 10;
        g.drawString(mc.font, "Броня: " + armor + " (" + physDrStr + ")", areaX + 4, y, text); y += 10;
        if (magicDrPct >= 0.05) {
            g.drawString(mc.font, "Маг. опір: " + magicDrStr, areaX + 4, y, InventoryThemeConfig.manaText()); y += 10;
        }
        if (showKbResist) {
            g.drawString(mc.font, Component.translatable("ui.swampwanderer.inv.kb_resist", kbResistPct), areaX + 4, y, text); y += 10;
        }
        Component weightLabel = Component.translatable("ui.swampwanderer.weight." + armorWeight.name().toLowerCase(Locale.ROOT));
        g.drawString(mc.font, Component.translatable("ui.swampwanderer.inv.armor_weight", weightLabel), areaX + 4, y, dim); y += 10;
        if (showGearAffinity) {
            g.drawString(mc.font, Component.translatable("ui.swampwanderer.inv.gear_affinity", Math.round(gearAffinity * 100.0)), areaX + 4, y, InventoryThemeConfig.statusWarning()); y += 10;
        }
        y += 2;

        g.drawString(mc.font, "Атака", areaX + 2, y, accent); y += 10;
        g.drawString(mc.font, String.format(Locale.ROOT, "Шкода: %.1f  Шв.: %.1f", atkDmg, atkSpd), areaX + 4, y, text); y += 10;
        double critCap = ClassConfigManager.get().critChanceCapPercent;
        double critUncapped = ProgressionEvents.computeUncappedCritChance(
            mc.player,
            ProgressionClientState.getData(),
            ProgressionClientState.getConfig()
        );
        String critLine = critUncapped >= critCap
            ? String.format(Locale.ROOT, "Крит: %.1f%% (макс. %d%%)", critPct, (int) Math.round(critCap))
            : String.format(Locale.ROOT, "Крит: %.1f%%", critPct);
        g.drawString(mc.font, critLine, areaX + 4, y, InventoryThemeConfig.statusWarning()); y += 10;
        if (IronsSpellbooksCompat.isLoaded()) {
            g.drawString(mc.font, String.format(Locale.ROOT, "Сила магії: %d%%", Math.round(spellPowerPct)), areaX + 4, y, InventoryThemeConfig.xpText()); y += 10;
        }
        if (showLifeSteal) {
            g.drawString(
                mc.font,
                Component.translatable("ui.swampwanderer.inv.lifesteal", String.format(Locale.ROOT, "%.1f", totalLifeStealPct)),
                areaX + 4, y, InventoryThemeConfig.hpText()
            );
            y += 10;
        }
        y += 2;

        if (showRelicsSection) {
            g.drawString(mc.font, Component.translatable("ui.swampwanderer.inv.section.relics"), areaX + 2, y, accent); y += 10;
            if (equippedCurios > 0) {
                Component eqLine = equippedRelicsOrArtifacts > 0
                    ? Component.translatable("ui.swampwanderer.inv.curios_equipped_detail", equippedCurios, equippedRelicsOrArtifacts)
                    : Component.translatable("ui.swampwanderer.inv.curios_equipped", equippedCurios);
                g.drawString(mc.font, eqLine, areaX + 4, y, text); y += 10;
            }
            if (showLuck) {
                String sign = luckVal > 0 ? "+" : "";
                g.drawString(
                    mc.font,
                    Component.translatable("ui.swampwanderer.inv.luck", sign + String.format(Locale.ROOT, "%.1f", luckVal)),
                    areaX + 4, y, InventoryThemeConfig.xpText()
                );
                y += 10;
            }
            y += 2;
        }

        g.drawString(mc.font, "Вантажність", areaX + 2, y, accent); y += 10;
        g.drawString(mc.font, "Слоти: " + usedBag + "/" + unlockedBag + " (макс. " + maxBag + ")", areaX + 4, y, dim);

        g.disableScissor();

        if (statsMaxScroll > 0) {
            boolean sbHov = ProgressionUi.contains(areaX + areaW - 5, areaY, 5, areaH, mouseX, mouseY);
            ProgressionUi.drawScrollbar(
                g, areaX + areaW - 5, areaY, 4, areaH, statsScroll, statsMaxScroll, areaH, contentH, sbHov
            );
        }
    }

    static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        Screen screen = event.getScreen();
        if (!InventoryFtbLayoutPanel.isInventoryOrCurios(screen)) {
            return;
        }
        AbstractContainerScreen<?> container = (AbstractContainerScreen<?>) screen;
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        int mouseX = event.getMouseX();
        int mouseY = event.getMouseY();

        if (!InventoryFtbLayoutPanel.craftingMode && screen instanceof InventoryScreen) {
            int left = container.getGuiLeft();
            int top = container.getGuiTop();

            List<CurioSlotEntry> curios = InventoryFtbLayoutPanel.collectCurioSlots(mc.player);
            int curioMaxRows = 5;
            int curioStart = InventoryFtbLayoutPanel.curioScrollRow * 2;
            int curioShow = Math.min(curioMaxRows * 2, Math.max(0, curios.size() - curioStart));
            for (int i = 0; i < curioShow; i++) {
                CurioSlotEntry entry = curios.get(curioStart + i);
                int cx = left + 97 + (i % 2) * 20;
                int cy = top + InventoryFtbLayoutPanel.LEFT_BODY_OFFSET_Y + (i / 2) * 20;
                boolean hovered = ProgressionUi.contains(cx, cy, 18, 18, mouseX, mouseY);
                if (hovered) {
                    g.fill(cx + 1, cy + 1, cx + 17, cy + 17, InventoryThemeConfig.hoverFill());
                }
                if (!entry.stack().isEmpty()) {
                    g.renderItem(entry.stack(), cx + 1, cy + 1);
                    g.renderItemDecorations(mc.font, entry.stack(), cx + 1, cy + 1);
                } else {
                    ResourceLocation icon = CuriosApi.getSlotIcon(entry.identifier());
                    if (icon != null) {
                        RenderSystem.enableBlend();
                        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.45F);
                        TextureAtlasSprite sprite = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(icon);
                        if (sprite != null && !sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation())) {
                            g.blit(cx + 1, cy + 1, 0, 16, 16, sprite);
                        } else {
                            ResourceLocation tex = icon.getPath().endsWith(".png")
                                ? icon
                                : ResourceLocation.fromNamespaceAndPath(icon.getNamespace(), "textures/" + icon.getPath() + ".png");
                            g.blit(tex, cx + 1, cy + 1, 0, 0, 16, 16, 16, 16);
                        }
                        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                    }
                }
                g.fill(cx + 13, cy + 2, cx + 16, cy + 5, entry.rendered() ? InventoryThemeConfig.curioVisibleDot() : InventoryThemeConfig.curioHiddenDot());
                if (hovered) {
                    List<Component> lines = new ArrayList<>();
                    if (!entry.stack().isEmpty()) {
                        lines.addAll(Screen.getTooltipFromItem(mc, entry.stack()));
                    } else {
                        lines.add(entry.slotName());
                    }
                    lines.add(Component.literal(
                        entry.rendered() ? "Відображення: Увімк. (ПКМ — сховати)" : "Відображення: Приховано (ПКМ — показати)"
                    ).withStyle(entry.rendered() ? ChatFormatting.GOLD : ChatFormatting.RED));
                    g.renderComponentTooltip(mc.font, lines, mouseX, mouseY);
                }
            }

            if (InventoryFtbLayoutPanel.lastBagLayout != null) {
                InventoryFtbLayoutPanel.SHARED_BAG_GRID.renderExtraItemsAndTooltip(
                    g, mc, InventoryFtbLayoutPanel.lastBagLayout, mouseX, mouseY
                );
            }

            if (IronsSpellbooksCompat.isLoaded() && InventoryFtbLayoutPanel.lastMagicLayout != null) {
                List<FormattedCharSequence> tip = MagicSlotsGrid.render(
                    g, mc.font, InventoryFtbLayoutPanel.lastMagicLayout, InventoryTabsHandler.getSpellsById(),
                    screen.width, mouseX, mouseY,
                    "ЛКМ — обрати · ПКМ — зняти",
                    "Призначається у Прокачка → Магія"
                );
                if (tip != null) {
                    g.renderTooltip(mc.font, tip, mouseX, mouseY);
                }
            }
        } else if (InventoryFtbLayoutPanel.craftingMode && screen instanceof InventoryScreen
                && InventoryFtbLayoutPanel.lastBagLayout != null) {
            InventoryFtbLayoutPanel.SHARED_BAG_GRID.renderExtraItemsAndTooltip(
                g, mc, InventoryFtbLayoutPanel.lastBagLayout, mouseX, mouseY
            );
        }
    }

    static void onScreenMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof InventoryScreen inv)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        int left = inv.getGuiLeft();
        int top = inv.getGuiTop();
        double mx = event.getMouseX();
        double my = event.getMouseY();

        if (InventoryFtbLayoutPanel.SHARED_BAG_GRID.onMousePressed(InventoryFtbLayoutPanel.lastBagLayout, mx, my, event.getButton())) {
            InventoryFtbLayoutPanel.applyInventoryLayout(inv);
            event.setCanceled(true);
            return;
        }

        if (!InventoryFtbLayoutPanel.craftingMode) {
            List<CurioSlotEntry> curios = InventoryFtbLayoutPanel.collectCurioSlots(mc.player);
            int curioMaxRows = 5;
            int curioStart = InventoryFtbLayoutPanel.curioScrollRow * 2;
            int curioShow = Math.min(curioMaxRows * 2, Math.max(0, curios.size() - curioStart));
            for (int i = 0; i < curioShow; i++) {
                int cx = left + 97 + (i % 2) * 20;
                int cy = top + InventoryFtbLayoutPanel.LEFT_BODY_OFFSET_Y + (i / 2) * 20;
                if (ProgressionUi.contains(cx, cy, 18, 18, mx, my)) {
                    CurioSlotEntry entry = curios.get(curioStart + i);
                    if (event.getButton() == 1) {
                        PacketDistributor.sendToServer(new CPacketToggleRender(entry.identifier(), entry.index()));
                    } else {
                        PacketDistributor.sendToServer(new CurioSwapPayload(entry.identifier(), entry.index(), event.getButton()));
                    }
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    event.setCanceled(true);
                    return;
                }
            }
        }

        int extraIdx = InventoryFtbLayoutPanel.SHARED_BAG_GRID.hitTestExtraSlot(InventoryFtbLayoutPanel.lastBagLayout, mx, my);
        if (extraIdx >= 0) {
            PacketDistributor.sendToServer(new ExtraBagClickPayload(extraIdx, event.getButton(), Screen.hasShiftDown()));
            event.setCanceled(true);
            return;
        }

        if (Screen.hasShiftDown() && event.getButton() == 0 && ProgressionClientState.getUnlockedExtraBagSlots() > 0 && mc.player != null) {
            Slot hovered = inv.getSlotUnderMouse();
            if (hovered != null && hovered.hasItem() && hovered.index >= 9 && hovered.index <= 44) {
                ItemStack stack = hovered.getItem();
                int start = hovered.index >= 36 ? 9 : 0;
                int end = hovered.index >= 36 ? 36 : 9;
                boolean vanillaHasRoom = false;
                for (int i = start; i < end; i++) {
                    ItemStack dst = mc.player.getInventory().items.get(i);
                    if (dst.isEmpty() || (ItemStack.isSameItemSameComponents(dst, stack) && dst.getCount() < dst.getMaxStackSize())) {
                        vanillaHasRoom = true;
                        break;
                    }
                }
                if (!vanillaHasRoom) {
                    PacketDistributor.sendToServer(new ExtraBagActionPayload(
                        hovered.getContainerSlot(),
                        ExtraBagActionPayload.ACTION_DEPOSIT_VANILLA,
                        0
                    ));
                    event.setCanceled(true);
                    return;
                }
            }
        }

        if (!InventoryFtbLayoutPanel.craftingMode && IronsSpellbooksCompat.isLoaded() && InventoryFtbLayoutPanel.lastMagicLayout != null) {
            int slotIdx = MagicSlotsGrid.hitTest(InventoryFtbLayoutPanel.lastMagicLayout, mx, my);
            int maxSlots = ProgressionClientState.getUnlockedSpellSlotCount();
            if (slotIdx >= 0 && slotIdx < maxSlots) {
                if (event.getButton() == 1) {
                    PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(slotIdx, EquipBuiltInSpellPayload.EMPTY_ID));
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    event.setCanceled(true);
                    return;
                }
                if (event.getButton() == 0) {
                    ProgressionClientState.setSelectedSpellSlotLocal(slotIdx);
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    event.setCanceled(true);
                }
            }
        }
    }

    static void onScreenMouseDragged(ScreenEvent.MouseDragged.Pre event) {
        if (!(event.getScreen() instanceof InventoryScreen inv)) {
            return;
        }
        if (InventoryFtbLayoutPanel.SHARED_BAG_GRID.onMouseDragged(InventoryFtbLayoutPanel.lastBagLayout, event.getMouseY())) {
            InventoryFtbLayoutPanel.applyInventoryLayout(inv);
            event.setCanceled(true);
        }
    }

    static void onScreenMouseReleased() {
        InventoryFtbLayoutPanel.SHARED_BAG_GRID.onMouseReleased();
    }

    static void onScreenKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (!(event.getScreen() instanceof InventoryScreen)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        double mx = mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / Math.max(1, mc.getWindow().getScreenWidth());
        double my = mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / Math.max(1, mc.getWindow().getScreenHeight());
        int extraIdx = InventoryFtbLayoutPanel.SHARED_BAG_GRID.hitTestExtraSlot(InventoryFtbLayoutPanel.lastBagLayout, mx, my);
        if (extraIdx < 0) {
            return;
        }
        if (mc.options.keyDrop.matches(event.getKeyCode(), event.getScanCode())) {
            int action = Screen.hasControlDown()
                ? ExtraBagActionPayload.ACTION_DROP_STACK
                : ExtraBagActionPayload.ACTION_DROP_ONE;
            PacketDistributor.sendToServer(new ExtraBagActionPayload(extraIdx, action, 0));
            event.setCanceled(true);
            return;
        }
        if (mc.options.keySwapOffhand.matches(event.getKeyCode(), event.getScanCode())) {
            PacketDistributor.sendToServer(new ExtraBagActionPayload(
                extraIdx, ExtraBagActionPayload.ACTION_SWAP_OFFHAND, 0
            ));
            event.setCanceled(true);
            return;
        }
        for (int i = 0; i < 9; i++) {
            if (mc.options.keyHotbarSlots[i].matches(event.getKeyCode(), event.getScanCode())) {
                PacketDistributor.sendToServer(new ExtraBagActionPayload(
                    extraIdx, ExtraBagActionPayload.ACTION_SWAP_HOTBAR, i
                ));
                event.setCanceled(true);
                return;
            }
        }
    }

    static void onScreenMouseScrolled(ScreenEvent.MouseScrolled.Pre event) {
        if (!(event.getScreen() instanceof InventoryScreen inv)) {
            return;
        }
        double mx = event.getMouseX();
        double my = event.getMouseY();

        if (InventoryFtbLayoutPanel.SHARED_BAG_GRID.onMouseScrolled(InventoryFtbLayoutPanel.lastBagLayout, mx, my, event.getScrollDeltaY())) {
            InventoryFtbLayoutPanel.applyInventoryLayout(inv);
            event.setCanceled(true);
            return;
        }
        var layout = InventoryFtbLayoutPanel.lastBagLayout;
        if (layout != null && ProgressionUi.contains(layout.areaX(), layout.areaY(), layout.areaW(), layout.areaH(), mx, my)) {
            event.setCanceled(true);
            return;
        }

        if (!InventoryFtbLayoutPanel.craftingMode) {
            int left = inv.getGuiLeft();
            int top = inv.getGuiTop();
            int h = inv.getYSize();
            int delta = event.getScrollDeltaY() > 0 ? -1 : 1;

            if (ProgressionUi.contains(
                    left + 95,
                    top + InventoryFtbLayoutPanel.LEFT_BODY_OFFSET_Y - 2,
                    48,
                    InventoryFtbLayoutPanel.LEFT_ENTITY_H + 4,
                    mx, my)) {
                List<CurioSlotEntry> curios = InventoryFtbLayoutPanel.collectCurioSlots(Minecraft.getInstance().player);
                int curioMaxRows = 5;
                int maxCurioRows = Math.max(0, (curios.size() + 1) / 2 - curioMaxRows);
                InventoryFtbLayoutPanel.curioScrollRow = Math.max(0, Math.min(maxCurioRows, InventoryFtbLayoutPanel.curioScrollRow + delta));
                event.setCanceled(true);
                return;
            }
            int statTop = top + InventoryFtbLayoutPanel.LEFT_BODY_OFFSET_Y + InventoryFtbLayoutPanel.LEFT_ENTITY_H + 7;
            if (statsMaxScroll > 0 && ProgressionUi.contains(left + 4, statTop, InventoryFtbLayoutPanel.LEFT_FRAME_W - 8, top + h - statTop, mx, my)) {
                statsScroll = Math.max(0, Math.min(statsMaxScroll, statsScroll + delta * 12));
                event.setCanceled(true);
            }
        }
    }
}
