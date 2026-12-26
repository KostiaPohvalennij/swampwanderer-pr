package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.swampwanderer.client.ProgressionScreen.Tab;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.progression.PassiveStat;
import com.swampwanderer.progression.PlayerProgressionData;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * Compact 3-frame FTB Inventory / Crafting tab layout positioning, top navigation tabs,
 * and container background rendering.
 */
final class InventoryFtbLayoutPanel {
    private static final String CURIOS_SCREEN_CLASS = "top.theillusivec4.curios.client.gui.CuriosScreen";
    private static final int TOP_BAR_H = 24;
    private static final int RAIL_W = 22;
    static final int LEFT_FRAME_W = 148;
    private static final int LEFT_PROGRESS_H = 27;
    static final int LEFT_BODY_OFFSET_Y = 35;
    static final int LEFT_ENTITY_H = 98;

    static boolean craftingMode = false;
    static final SharedBagGrid SHARED_BAG_GRID = new SharedBagGrid();
    static SharedBagGrid.Layout lastBagLayout = null;
    static MagicSlotsGrid.Layout lastMagicLayout = null;
    private static int lastHotbarSlotSize = 22;
    private static int lastCraftSlotSize = 22;
    static int curioScrollRow = 0;

    record CurioSlotEntry(String identifier, int index, ItemStack stack, Component slotName, boolean rendered) {}

    private InventoryFtbLayoutPanel() {}

    static boolean isInventoryOrCurios(Screen screen) {
        return screen instanceof InventoryScreen || CURIOS_SCREEN_CLASS.equals(screen.getClass().getName());
    }

    static boolean isStyledContainer(Screen screen) {
        return isInventoryOrCurios(screen) || screen instanceof CraftingScreen;
    }

    static List<CurioSlotEntry> collectCurioSlots(Player player) {
        List<CurioSlotEntry> list = new ArrayList<>();
        if (player == null) {
            return list;
        }
        CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
            for (Map.Entry<String, ICurioStacksHandler> entry : handler.getCurios().entrySet()) {
                String id = entry.getKey();
                ICurioStacksHandler stacksHandler = entry.getValue();
                if (!stacksHandler.isVisible()) {
                    continue;
                }
                IDynamicStackHandler stacks = stacksHandler.getStacks();
                Component label = Component.translatable("curios.identifier." + id);
                for (int i = 0; i < stacks.getSlots(); i++) {
                    boolean rendered = i >= stacksHandler.getRenders().size() || stacksHandler.getRenders().get(i);
                    list.add(new CurioSlotEntry(id, i, stacks.getStackInSlot(i), label, rendered));
                }
            }
        });
        return list;
    }

    private static int rightFrameX() {
        return LEFT_FRAME_W + 6;
    }

    static int unlockedBagSlots() {
        return SharedBagGrid.VANILLA_BAG_SLOTS + ProgressionClientState.getUnlockedExtraBagSlots();
    }

    static int maxBagSlots() {
        var cfg = ProgressionClientState.getConfig();
        var rule = cfg.getPassiveRule(PassiveStat.CARRY_CAPACITY);
        int maxExtra = Math.max(0, Math.min(
            PlayerProgressionData.EXTRA_BAG_SIZE,
            (int) Math.round(rule.cumulativeBonus(PassiveStat.CARRY_CAPACITY, rule.maxLevel()))
        ));
        return Math.max(unlockedBagSlots(), SharedBagGrid.VANILLA_BAG_SLOTS + maxExtra);
    }

    static int countUsedBagSlots(Player player) {
        if (player == null) {
            return 0;
        }
        int used = 0;
        for (int i = 9; i < 36; i++) {
            if (!player.getInventory().items.get(i).isEmpty()) {
                used++;
            }
        }
        int extra = ProgressionClientState.getUnlockedExtraBagSlots();
        for (int i = 0; i < extra; i++) {
            if (!ProgressionClientState.getExtraBagStack(i).isEmpty()) {
                used++;
            }
        }
        return used;
    }

    private static int computeBottomPanelHeight(int rw, int totalH) {
        int maxAllowed = Math.max(54, totalH - 96);
        int hotbarSize = Math.max(18, Math.min(26, (rw - 24 - 8 * 2) / 9));
        int magicMax = IronsSpellbooksCompat.isLoaded() ? Math.max(16, Math.min(24, (rw - 16 - 11 * 2) / 12)) : 0;
        int magicBlock = IronsSpellbooksCompat.isLoaded() ? (13 + magicMax + 6) : 0;
        int desired = magicBlock + 12 + hotbarSize + 6;
        return Math.max(54, Math.min(maxAllowed, desired));
    }

    private static void hideForeignWidgets(InventoryScreen inv) {
        for (GuiEventListener child : inv.children()) {
            if (child instanceof AbstractWidget w && !(w instanceof InventoryTabWidget)) {
                w.visible = false;
                w.active = false;
            }
        }
    }

    static void applyInventoryLayout(InventoryScreen inv) {
        if (!craftingMode) {
            inv.leftPos = 6;
            inv.topPos = 26;
            inv.imageWidth = Math.max(360, inv.width - 12);
            inv.imageHeight = Math.max(176, inv.height - 32);

            int rx = inv.leftPos + rightFrameX();
            int rw = inv.imageWidth - rightFrameX();
            int botH = computeBottomPanelHeight(rw, inv.imageHeight);
            int bagPanelH = Math.max(54, inv.imageHeight - botH - 6);

            int bagAreaX = rx + 6;
            int bagAreaY = inv.topPos + 28;
            int bagAreaW = rw - 12;
            int bagAreaH = Math.max(24, bagPanelH - 34);
            lastBagLayout = SHARED_BAG_GRID.compute(bagAreaX, bagAreaY, bagAreaW, bagAreaH, unlockedBagSlots());
            SHARED_BAG_GRID.applyVanillaBagSlots(inv.getMenu(), lastBagLayout, inv.leftPos, inv.topPos);

            int botTop = inv.topPos + inv.imageHeight - botH;
            int hbSlotSize = Math.max(18, Math.min(26, lastBagLayout.slotSize()));
            lastHotbarSlotSize = hbSlotSize;
            int hbPitch = hbSlotSize + 2;
            int hbTotalW = 9 * hbSlotSize + 8 * 2;
            int hbStartX = rx + Math.max(6, (rw - hbTotalW) / 2);
            int hbY = inv.topPos + inv.imageHeight - hbSlotSize - 6;

            if (IronsSpellbooksCompat.isLoaded()) {
                int magicAreaX = rx + 6;
                int magicAreaY = botTop + 13;
                int magicAreaW = rw - 12;
                int magicAreaH = Math.max(16, (hbY - 14) - magicAreaY);
                lastMagicLayout = MagicSlotsGrid.computeLayout(magicAreaX, magicAreaY, magicAreaW, magicAreaH, 12, 1, 2, 24);
            } else {
                lastMagicLayout = null;
            }

            int hbPad = Math.max(1, (hbSlotSize - 16) / 2);
            for (Slot slot : inv.getMenu().slots) {
                int idx = slot.index;
                if (idx >= 0 && idx <= 4) {
                    slot.x = -10000;
                    slot.y = -10000;
                } else if (idx >= 5 && idx <= 8) {
                    slot.x = 7;
                    slot.y = LEFT_BODY_OFFSET_Y + 1 + (idx - 5) * 20;
                } else if (idx == 45) {
                    slot.x = 7;
                    slot.y = LEFT_BODY_OFFSET_Y + 1 + 80;
                } else if (idx >= 36 && idx <= 44) {
                    int c = idx - 36;
                    slot.x = hbStartX - inv.leftPos + c * hbPitch + hbPad;
                    slot.y = hbY - inv.topPos + hbPad;
                }
            }
        } else {
            int jeiReserve = inv.width >= 520 ? 186 : Math.max(110, inv.width / 3);
            inv.leftPos = 6;
            inv.topPos = 26;
            inv.imageWidth = Math.max(204, inv.width - jeiReserve - 12);
            inv.imageHeight = Math.max(176, inv.height - 32);

            int craftSlotSize = Math.max(18, Math.min(24, (inv.imageWidth - 52) / 9));
            lastCraftSlotSize = craftSlotSize;
            int craftPitch = craftSlotSize + 2;
            int craftPad = Math.max(1, (craftSlotSize - 16) / 2);
            int craftBlockW = craftPitch * 2 + 24 + craftSlotSize;
            int craftStartX = Math.max(12, (inv.imageWidth - craftBlockW) / 2);
            int craftStartY = 8;

            int hbSlotSize = Math.max(18, Math.min(26, (inv.imageWidth - 22 - 8 * 2) / 9));
            int hbY = inv.topPos + inv.imageHeight - hbSlotSize - 6;

            int bagAreaX = inv.leftPos + 6;
            int bagAreaY = inv.topPos + craftStartY + craftPitch * 2 + 18;
            int bagAreaW = inv.imageWidth - 12;
            int bagAreaH = Math.max(24, (hbY - 10) - bagAreaY);
            lastBagLayout = SHARED_BAG_GRID.compute(bagAreaX, bagAreaY, bagAreaW, bagAreaH, unlockedBagSlots());
            SHARED_BAG_GRID.applyVanillaBagSlots(inv.getMenu(), lastBagLayout, inv.leftPos, inv.topPos);
            lastMagicLayout = null;

            hbSlotSize = lastBagLayout.slotSize();
            lastHotbarSlotSize = hbSlotSize;
            int hbPitch = hbSlotSize + 2;
            int hbTotalW = 9 * hbSlotSize + 8 * 2;
            int hbStartX = inv.leftPos + Math.max(6, (inv.imageWidth - hbTotalW) / 2);
            int hbPad = Math.max(1, (hbSlotSize - 16) / 2);

            for (Slot slot : inv.getMenu().slots) {
                int idx = slot.index;
                if (idx == 0) {
                    slot.x = craftStartX + craftPitch * 2 + 22 + craftPad;
                    slot.y = craftStartY + craftPitch / 2 + craftPad;
                } else if (idx >= 1 && idx <= 4) {
                    int r = (idx - 1) / 2;
                    int c = (idx - 1) % 2;
                    slot.x = craftStartX + c * craftPitch + craftPad;
                    slot.y = craftStartY + r * craftPitch + craftPad;
                } else if ((idx >= 5 && idx <= 8) || idx == 45) {
                    slot.x = -10000;
                    slot.y = -10000;
                } else if (idx >= 36 && idx <= 44) {
                    int c = idx - 36;
                    slot.x = hbStartX - inv.leftPos + c * hbPitch + hbPad;
                    slot.y = hbY - inv.topPos + hbPad;
                }
            }
        }
    }

    static void onScreenInitPost(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (isStyledContainer(screen)) {
            Minecraft mc = Minecraft.getInstance();
            boolean isCraftScreen = screen instanceof CraftingScreen;
            if (!isCraftScreen && screen instanceof InventoryScreen inv) {
                applyInventoryLayout(inv);
                hideForeignWidgets(inv);
            }

            boolean invTabActive = !isCraftScreen && !craftingMode;
            boolean craftTabActive = isCraftScreen || craftingMode;
            event.addListener(new InventoryTabWidget(
                () -> 0, () -> 0, 4, 2, 62, 20,
                ProgressionLocalization.tr("tab.swampwanderer.inventory"), invTabActive, InventoryThemeConfig.border(),
                () -> {
                    craftingMode = false;
                    if (isCraftScreen && mc.player != null) {
                        mc.setScreen(new InventoryScreen(mc.player));
                    } else if (screen instanceof InventoryScreen inv) {
                        inv.init(mc, inv.width, inv.height);
                    }
                }
            ));
            event.addListener(new InventoryTabWidget(
                () -> 0, () -> 0, 68, 2, 66, 20,
                ProgressionLocalization.tr("tab.swampwanderer.crafting"), craftTabActive, InventoryThemeConfig.accent(),
                () -> {
                    craftingMode = true;
                    if (isCraftScreen) {
                        return;
                    }
                    if (screen instanceof InventoryScreen inv) {
                        inv.init(mc, inv.width, inv.height);
                    } else if (mc.player != null) {
                        mc.setScreen(new InventoryScreen(mc.player));
                    }
                }
            ));
            event.addListener(new InventoryTabWidget(
                () -> 0, () -> 0, 136, 2, 74, 20,
                ProgressionLocalization.tr("tab.swampwanderer.progression_short"), false, InventoryThemeConfig.accent(),
                () -> mc.setScreen(new ProgressionScreen(Tab.PASSIVE))
            ));
            event.addListener(new InventoryTabWidget(
                () -> 0, () -> 0, 212, 2, 48, 20,
                ProgressionLocalization.tr("tab.swampwanderer.theme"), false, InventoryThemeConfig.accent(),
                () -> mc.setScreen(new InventoryThemeScreen(screen))
            ));
        } else if (screen instanceof CreativeModeInventoryScreen creative) {
            Minecraft mc = Minecraft.getInstance();
            event.addListener(new InventoryTabWidget(
                creative::getGuiLeft,
                creative::getGuiTop,
                -72,
                4,
                68,
                20,
                ProgressionLocalization.tr("tab.swampwanderer.progression_short"),
                false,
                InventoryThemeConfig.accent(),
                () -> mc.setScreen(new ProgressionScreen(Tab.PASSIVE))
            ));
        }
    }

    static void onScreenRenderPre(ScreenEvent.Render.Pre event) {
        Screen screen = event.getScreen();
        if (!isStyledContainer(screen)) {
            return;
        }
        if (screen instanceof InventoryScreen inv) {
            hideForeignWidgets(inv);
        }
        GuiGraphics g = event.getGuiGraphics();
        ProgressionUi.drawFtbOverlayBackdrop(g, screen.width, screen.height, TOP_BAR_H, RAIL_W);
    }

    static void onContainerBackground(ContainerScreenEvent.Render.Background event) {
        AbstractContainerScreen<?> screen = event.getContainerScreen();
        if (!isStyledContainer(screen)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        int left = screen.getGuiLeft();
        int top = screen.getGuiTop();
        int w = screen.getXSize();
        int h = screen.getYSize();

        if (screen instanceof InventoryScreen) {
            if (!craftingMode) {
                ProgressionUi.drawBoxFrame(g, left, top, LEFT_FRAME_W, h);

                int rpgLvl = ProgressionClientState.getRpgLevel();
                int rpgXp = ProgressionClientState.getRpgXp();
                int rpgNext = ProgressionClientState.getRpgXpNext();
                int pts = ProgressionClientState.getSkillPoints();
                int progX = left + 5;
                int progY = top + 5;
                int progW = LEFT_FRAME_W - 10;
                g.fill(progX, progY, progX + progW, progY + LEFT_PROGRESS_H, InventoryThemeConfig.panelAlt());
                g.renderOutline(progX, progY, progW, LEFT_PROGRESS_H, InventoryThemeConfig.borderSoft(0xBB));
                g.drawString(mc.font, "Рів. " + rpgLvl, progX + 4, progY + 2, InventoryThemeConfig.accent());
                String ptsStr = "Очки: " + pts;
                g.drawString(mc.font, ptsStr, progX + progW - mc.font.width(ptsStr) - 4, progY + 2, InventoryThemeConfig.textBright());
                g.drawString(mc.font, "Досвід: " + rpgXp + "/" + rpgNext, progX + 4, progY + 12, InventoryThemeConfig.xpText());
                int trackX = progX + 3;
                int trackY = progY + LEFT_PROGRESS_H - 4;
                int trackW = progW - 6;
                g.fill(trackX, trackY, trackX + trackW, trackY + 2, InventoryThemeConfig.xpBarTrack());
                float xpPct = Math.max(0.0f, Math.min(1.0f, (float) rpgXp / Math.max(1, rpgNext)));
                int xpFillW = Math.round(trackW * xpPct);
                if (xpFillW > 0) {
                    g.fill(trackX, trackY, trackX + xpFillW, trackY + 2, InventoryThemeConfig.xpBarFill());
                }
                g.fill(left + 6, top + 33, left + LEFT_FRAME_W - 6, top + 34, InventoryThemeConfig.divider());

                int px = left + 27;
                int py = top + LEFT_BODY_OFFSET_Y;
                int pw = 66;
                int ph = LEFT_ENTITY_H;
                g.fill(px, py, px + pw, py + ph, InventoryThemeConfig.slotBg());
                g.renderOutline(px, py, pw, ph, InventoryThemeConfig.border());
                if (mc.player != null) {
                    int entityScale = Math.max(28, Math.min(44, (ph - 8) / 2));
                    InventoryScreen.renderEntityInInventoryFollowsMouse(
                        g, px, py, px + pw, py + ph, entityScale, 0.0625F,
                        event.getMouseX(), event.getMouseY(), mc.player
                    );
                }

                List<CurioSlotEntry> curios = collectCurioSlots(mc.player);
                int curioMaxRows = 5;
                int maxCurioScroll = Math.max(0, (curios.size() + 1) / 2 - curioMaxRows);
                curioScrollRow = Math.max(0, Math.min(maxCurioScroll, curioScrollRow));
                int curioStart = curioScrollRow * 2;
                int curioShow = Math.min(curioMaxRows * 2, Math.max(0, curios.size() - curioStart));
                for (int i = 0; i < curioShow; i++) {
                    int cx = left + 97 + (i % 2) * 20;
                    int cy = top + LEFT_BODY_OFFSET_Y + (i / 2) * 20;
                    drawSlotBox(g, cx, cy, 18);
                }

                int statDivY = py + ph + 4;
                g.fill(left + 6, statDivY, left + LEFT_FRAME_W - 6, statDivY + 1, InventoryThemeConfig.divider());
                if (mc.player != null) {
                    InventoryStatsAndInteraction.renderGroupedStats(
                        g, mc, left + 6, statDivY + 3, LEFT_FRAME_W - 12,
                        Math.max(20, top + h - 5 - (statDivY + 3)), event.getMouseX(), event.getMouseY()
                    );
                }

                int rx = left + rightFrameX();
                int rw = w - rightFrameX();
                int botH = computeBottomPanelHeight(rw, h);
                int bagPanelH = Math.max(54, h - botH - 6);
                ProgressionUi.drawPanelFrame(g, rx, top, rw, bagPanelH);
                int usedBag = countUsedBagSlots(mc.player);
                String bagTitle = ProgressionLocalization.tr("screen.swampwanderer.bag_header").getString()
                    + " (" + usedBag + "/" + unlockedBagSlots() + ")";
                g.drawString(mc.font, bagTitle, rx + 8, top + 7, InventoryThemeConfig.text());

                if (lastBagLayout != null) {
                    SHARED_BAG_GRID.renderBackground(g, lastBagLayout, event.getMouseX(), event.getMouseY());
                }

                int botY = top + h - botH;
                ProgressionUi.drawBoxFrame(g, rx, botY, rw, botH);
                int hbY = top + h - lastHotbarSlotSize - 6;
                int divY = hbY - 12;
                if (IronsSpellbooksCompat.isLoaded()) {
                    String mLabel = "Магічні слоти (" + ProgressionClientState.getUnlockedSpellSlotCount() + "/" + MagicSlotsGrid.TOTAL_SLOTS + ")";
                    g.drawString(mc.font, mLabel, rx + 8, botY + 3, InventoryThemeConfig.accent());
                    g.fill(rx + 6, divY, rx + rw - 6, divY + 1, InventoryThemeConfig.divider());
                    g.fill(rx + 6, divY + 1, rx + rw - 6, divY + 2, InventoryThemeConfig.shadow(0x66));
                }
                g.drawString(mc.font, "Хотбар", rx + 8, hbY - 9, InventoryThemeConfig.textMuted());
            } else {
                ProgressionUi.drawBoxFrame(g, left, top, w, h);
                int craftPitch = lastCraftSlotSize + 2;
                int craftBlockW = craftPitch * 2 + 24 + lastCraftSlotSize;
                int craftStartX = Math.max(12, (w - craftBlockW) / 2);
                int craftStartY = 8;
                g.drawString(
                    mc.font,
                    "→",
                    left + craftStartX + craftPitch * 2 + 6,
                    top + craftStartY + craftPitch - 4,
                    InventoryThemeConfig.accent()
                );

                int bagHeaderY = top + craftStartY + craftPitch * 2 + 6;
                g.fill(left + 6, bagHeaderY, left + w - 6, bagHeaderY + 1, InventoryThemeConfig.divider());
                int usedBag = countUsedBagSlots(mc.player);
                g.drawString(
                    mc.font,
                    ProgressionLocalization.tr("screen.swampwanderer.bag_header").getString()
                        + " (" + usedBag + "/" + unlockedBagSlots() + ")",
                    left + 8, bagHeaderY + 3, InventoryThemeConfig.text()
                );

                if (lastBagLayout != null) {
                    SHARED_BAG_GRID.renderBackground(g, lastBagLayout, event.getMouseX(), event.getMouseY());
                }

                int hbY = top + h - lastHotbarSlotSize - 6;
                g.fill(left + 6, hbY - 4, left + w - 6, hbY - 3, InventoryThemeConfig.divider());
            }
        } else {
            RenderSystem.disableDepthTest();
            ProgressionUi.drawPanelFrame(g, left - 4, top - 4, w + 8, h + 8);
            g.fill(left, top, left + w, top + h, InventoryThemeConfig.panelAlt());
            RenderSystem.enableDepthTest();
        }

        for (Slot slot : screen.getMenu().slots) {
            if (slot.x < -1000 || slot.y < -1000) {
                continue;
            }
            if (screen instanceof InventoryScreen && slot.index >= 9 && slot.index <= 35) {
                continue;
            }
            if (screen instanceof InventoryScreen && slot.index >= 36 && slot.index <= 44) {
                int pad = Math.max(1, (lastHotbarSlotSize - 16) / 2);
                drawSlotBox(g, left + slot.x - pad, top + slot.y - pad, lastHotbarSlotSize);
            } else if (screen instanceof InventoryScreen && craftingMode && slot.index >= 0 && slot.index <= 4) {
                int pad = Math.max(1, (lastCraftSlotSize - 16) / 2);
                drawSlotBox(g, left + slot.x - pad, top + slot.y - pad, lastCraftSlotSize);
            } else {
                drawSlotBox(g, left + slot.x - 1, top + slot.y - 1, 18);
            }
        }
    }

    private static void drawSlotBox(GuiGraphics g, int sx, int sy, int size) {
        ProgressionUi.drawRecessedSlot(g, sx, sy, size, InventoryThemeConfig.slotBorder());
    }
}
