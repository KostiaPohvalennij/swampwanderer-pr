package com.swampwanderer.client;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.item.ElementalMageArmorItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.NonNullList;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Fisk's Superheroes-style 2-column armor layout (4 pieces | 1 empty gap | 4 pieces)
 * and Class + Tier ComboBox filters for the "SW: Броня" Creative Tab.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, value = Dist.CLIENT)
public final class ArmorCreativeTabHelper {
    public enum ClassFilter {
        ALL("Всі класи"),
        WARRIOR("Воїн"),
        TANK("Танк"),
        BERSERK("Берсерк"),
        MONK("Монах"),
        BATTLE_MAGE("Бойовий маг"),
        MAGE("Маг"),
        ASSASSIN("Асасин"),
        ALCHEMIST("Алхімік"),
        HEALER("Хілер"),
        PYROMANCER("Піромант"),
        ELECTROMANCER("Електромант"),
        CRYOMANCER("Кріомант");

        public final String label;
        ClassFilter(String label) { this.label = label; }
    }

    public enum TierFilter {
        ALL("Всі тири"),
        STARTER("Початк."),
        TIER_1("Tier I"),
        TIER_2("Tier II"),
        TIER_3("Tier III"),
        LATE_T1("Лейт T1"),
        LATE_T2("Лейт T2");

        public final String label;
        TierFilter(String label) { this.label = label; }
    }

    private record ArmorSetEntry(
        ClassFilter cls,
        TierFilter tier,
        Supplier<? extends Item> helmet,
        Supplier<? extends Item> chest,
        Supplier<? extends Item> legs,
        Supplier<? extends Item> boots
    ) {}

    private static final int BOX_W = 102;
    private static final int BOX_H = 18;
    private static final int OPTION_H = 15;

    private static boolean armorTabActive = false;
    private static ClassFilter selectedClass = ClassFilter.ALL;
    private static TierFilter selectedTier = TierFilter.ALL;
    private static boolean classDropdownOpen = false;
    private static boolean tierDropdownOpen = false;

    private static List<ArmorSetEntry> cachedSets;

    private ArmorCreativeTabHelper() {}

    public static void setArmorTabActive(boolean active) {
        armorTabActive = active;
        if (!active) {
            classDropdownOpen = false;
            tierDropdownOpen = false;
        }
    }

    public static boolean isArmorTab(CreativeModeTab tab) {
        return tab != null && tab == SwampWandererMod.ARMOR_TAB.get();
    }

    private static List<ArmorSetEntry> getSets() {
        if (cachedSets != null) {
            return cachedSets;
        }
        List<ArmorSetEntry> list = new ArrayList<>();
        // Starters
        list.add(new ArmorSetEntry(ClassFilter.WARRIOR, TierFilter.STARTER,
            SwampWandererMod.WAYFARER_WARRIOR_HELMET, SwampWandererMod.WAYFARER_WARRIOR_CHESTPLATE,
            SwampWandererMod.WAYFARER_WARRIOR_LEGGINGS, SwampWandererMod.WAYFARER_WARRIOR_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.MAGE, TierFilter.STARTER,
            SwampWandererMod.APPRENTICE_MAGE_HELMET, SwampWandererMod.APPRENTICE_MAGE_CHESTPLATE,
            SwampWandererMod.APPRENTICE_MAGE_LEGGINGS, SwampWandererMod.APPRENTICE_MAGE_BOOTS));

        // Shadow Assassin T1-T3
        list.add(new ArmorSetEntry(ClassFilter.ASSASSIN, TierFilter.TIER_1,
            SwampWandererMod.SHADOW_ASSASSIN_T1_HELMET, SwampWandererMod.SHADOW_ASSASSIN_T1_CHESTPLATE,
            SwampWandererMod.SHADOW_ASSASSIN_T1_LEGGINGS, SwampWandererMod.SHADOW_ASSASSIN_T1_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.ASSASSIN, TierFilter.TIER_2,
            SwampWandererMod.SHADOW_ASSASSIN_T2_HELMET, SwampWandererMod.SHADOW_ASSASSIN_T2_CHESTPLATE,
            SwampWandererMod.SHADOW_ASSASSIN_T2_LEGGINGS, SwampWandererMod.SHADOW_ASSASSIN_T2_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.ASSASSIN, TierFilter.TIER_3,
            SwampWandererMod.SHADOW_ASSASSIN_T3_HELMET, SwampWandererMod.SHADOW_ASSASSIN_T3_CHESTPLATE,
            SwampWandererMod.SHADOW_ASSASSIN_T3_LEGGINGS, SwampWandererMod.SHADOW_ASSASSIN_T3_BOOTS));

        // Blight Shroud Late T1-T2
        list.add(new ArmorSetEntry(ClassFilter.ASSASSIN, TierFilter.LATE_T1,
            SwampWandererMod.BLIGHT_SHROUD_T1_HELMET, SwampWandererMod.BLIGHT_SHROUD_T1_CHESTPLATE,
            SwampWandererMod.BLIGHT_SHROUD_T1_LEGGINGS, SwampWandererMod.BLIGHT_SHROUD_T1_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.ASSASSIN, TierFilter.LATE_T2,
            SwampWandererMod.BLIGHT_SHROUD_T2_HELMET, SwampWandererMod.BLIGHT_SHROUD_T2_CHESTPLATE,
            SwampWandererMod.BLIGHT_SHROUD_T2_LEGGINGS, SwampWandererMod.BLIGHT_SHROUD_T2_BOOTS));

        // Elemental Mages (grouped consecutively: T1 -> T2 -> T3 -> Late T1 -> Late T2)
        List<? extends Supplier<? extends Item>> elem = SwampWandererMod.ELEMENTAL_ARMOR_ITEMS;
        TierFilter[] midTiers = {TierFilter.TIER_1, TierFilter.TIER_2, TierFilter.TIER_3};
        // Pyromancer T1-T3 + Late T1-T2
        for (int i = 0; i < 3 && i * 4 + 3 < elem.size(); i++) {
            int base = i * 4;
            list.add(new ArmorSetEntry(ClassFilter.PYROMANCER, midTiers[i], elem.get(base), elem.get(base + 1), elem.get(base + 2), elem.get(base + 3)));
        }
        list.add(new ArmorSetEntry(ClassFilter.PYROMANCER, TierFilter.LATE_T1,
            SwampWandererMod.CINDERWEAVER_HELMET, SwampWandererMod.CINDERWEAVER_CHESTPLATE,
            SwampWandererMod.CINDERWEAVER_LEGGINGS, SwampWandererMod.CINDERWEAVER_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.PYROMANCER, TierFilter.LATE_T2,
            SwampWandererMod.INFERNAL_PARAGON_HELMET, SwampWandererMod.INFERNAL_PARAGON_CHESTPLATE,
            SwampWandererMod.INFERNAL_PARAGON_LEGGINGS, SwampWandererMod.INFERNAL_PARAGON_BOOTS));

        // Electromancer T1-T3 + Late T1-T2
        for (int i = 0; i < 3 && (12 + i * 4 + 3) < elem.size(); i++) {
            int base = 12 + i * 4;
            list.add(new ArmorSetEntry(ClassFilter.ELECTROMANCER, midTiers[i], elem.get(base), elem.get(base + 1), elem.get(base + 2), elem.get(base + 3)));
        }
        list.add(new ArmorSetEntry(ClassFilter.ELECTROMANCER, TierFilter.LATE_T1,
            SwampWandererMod.STORMWEAVER_HELMET, SwampWandererMod.STORMWEAVER_CHESTPLATE,
            SwampWandererMod.STORMWEAVER_LEGGINGS, SwampWandererMod.STORMWEAVER_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.ELECTROMANCER, TierFilter.LATE_T2,
            SwampWandererMod.HIGH_VOLTAGE_PARAGON_HELMET, SwampWandererMod.HIGH_VOLTAGE_PARAGON_CHESTPLATE,
            SwampWandererMod.HIGH_VOLTAGE_PARAGON_LEGGINGS, SwampWandererMod.HIGH_VOLTAGE_PARAGON_BOOTS));

        // Cryomancer T1-T3 + Late T1-T2
        for (int i = 0; i < 3 && (24 + i * 4 + 3) < elem.size(); i++) {
            int base = 24 + i * 4;
            list.add(new ArmorSetEntry(ClassFilter.CRYOMANCER, midTiers[i], elem.get(base), elem.get(base + 1), elem.get(base + 2), elem.get(base + 3)));
        }
        list.add(new ArmorSetEntry(ClassFilter.CRYOMANCER, TierFilter.LATE_T1,
            SwampWandererMod.FROSTWEAVER_HELMET, SwampWandererMod.FROSTWEAVER_CHESTPLATE,
            SwampWandererMod.FROSTWEAVER_LEGGINGS, SwampWandererMod.FROSTWEAVER_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.CRYOMANCER, TierFilter.LATE_T2,
            SwampWandererMod.GLACIAL_PARAGON_HELMET, SwampWandererMod.GLACIAL_PARAGON_CHESTPLATE,
            SwampWandererMod.GLACIAL_PARAGON_LEGGINGS, SwampWandererMod.GLACIAL_PARAGON_BOOTS));

        // Alchemist T1-T3 + Late T1-T2
        list.add(new ArmorSetEntry(ClassFilter.ALCHEMIST, TierFilter.TIER_1,
            SwampWandererMod.PLAGUE_ALCHEMIST_T1_HELMET, SwampWandererMod.PLAGUE_ALCHEMIST_T1_CHESTPLATE,
            SwampWandererMod.PLAGUE_ALCHEMIST_T1_LEGGINGS, SwampWandererMod.PLAGUE_ALCHEMIST_T1_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.ALCHEMIST, TierFilter.TIER_2,
            SwampWandererMod.PLAGUE_ALCHEMIST_T2_HELMET, SwampWandererMod.PLAGUE_ALCHEMIST_T2_CHESTPLATE,
            SwampWandererMod.PLAGUE_ALCHEMIST_T2_LEGGINGS, SwampWandererMod.PLAGUE_ALCHEMIST_T2_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.ALCHEMIST, TierFilter.TIER_3,
            SwampWandererMod.PLAGUE_ALCHEMIST_T3_HELMET, SwampWandererMod.PLAGUE_ALCHEMIST_T3_CHESTPLATE,
            SwampWandererMod.PLAGUE_ALCHEMIST_T3_LEGGINGS, SwampWandererMod.PLAGUE_ALCHEMIST_T3_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.ALCHEMIST, TierFilter.LATE_T1,
            SwampWandererMod.VENOMWEAVER_HELMET, SwampWandererMod.VENOMWEAVER_CHESTPLATE,
            SwampWandererMod.VENOMWEAVER_LEGGINGS, SwampWandererMod.VENOMWEAVER_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.ALCHEMIST, TierFilter.LATE_T2,
            SwampWandererMod.PLAGUE_PARAGON_HELMET, SwampWandererMod.PLAGUE_PARAGON_CHESTPLATE,
            SwampWandererMod.PLAGUE_PARAGON_LEGGINGS, SwampWandererMod.PLAGUE_PARAGON_BOOTS));

        // Healer T1-T3 + Late T1-T2
        list.add(new ArmorSetEntry(ClassFilter.HEALER, TierFilter.TIER_1,
            SwampWandererMod.SANCTUARY_HEALER_T1_HELMET, SwampWandererMod.SANCTUARY_HEALER_T1_CHESTPLATE,
            SwampWandererMod.SANCTUARY_HEALER_T1_LEGGINGS, SwampWandererMod.SANCTUARY_HEALER_T1_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.HEALER, TierFilter.TIER_2,
            SwampWandererMod.SANCTUARY_HEALER_T2_HELMET, SwampWandererMod.SANCTUARY_HEALER_T2_CHESTPLATE,
            SwampWandererMod.SANCTUARY_HEALER_T2_LEGGINGS, SwampWandererMod.SANCTUARY_HEALER_T2_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.HEALER, TierFilter.TIER_3,
            SwampWandererMod.SANCTUARY_HEALER_T3_HELMET, SwampWandererMod.SANCTUARY_HEALER_T3_CHESTPLATE,
            SwampWandererMod.SANCTUARY_HEALER_T3_LEGGINGS, SwampWandererMod.SANCTUARY_HEALER_T3_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.HEALER, TierFilter.LATE_T1,
            SwampWandererMod.DAWNWEAVER_HELMET, SwampWandererMod.DAWNWEAVER_CHESTPLATE,
            SwampWandererMod.DAWNWEAVER_LEGGINGS, SwampWandererMod.DAWNWEAVER_BOOTS));
        list.add(new ArmorSetEntry(ClassFilter.HEALER, TierFilter.LATE_T2,
            SwampWandererMod.CELESTIAL_PARAGON_HELMET, SwampWandererMod.CELESTIAL_PARAGON_CHESTPLATE,
            SwampWandererMod.CELESTIAL_PARAGON_LEGGINGS, SwampWandererMod.CELESTIAL_PARAGON_BOOTS));

        // Tank (Goblin Slayer T1-T3, Ironclad Bastion, Dreadnought Paragon) & Berserker (Gladiator T1-T3, Bloodsand Champion, Crimson Paragon)
        List<? extends Supplier<? extends Item>> wItems = SwampWandererMod.WARRIOR_SUBCLASS_ARMOR_ITEMS;
        ClassFilter[] wClasses = {
            ClassFilter.TANK, ClassFilter.TANK, ClassFilter.TANK, ClassFilter.TANK, ClassFilter.TANK,
            ClassFilter.BERSERK, ClassFilter.BERSERK, ClassFilter.BERSERK, ClassFilter.BERSERK, ClassFilter.BERSERK
        };
        TierFilter[] wTiers = {
            TierFilter.TIER_1, TierFilter.TIER_2, TierFilter.TIER_3, TierFilter.LATE_T1, TierFilter.LATE_T2,
            TierFilter.TIER_1, TierFilter.TIER_2, TierFilter.TIER_3, TierFilter.LATE_T1, TierFilter.LATE_T2
        };
        for (int i = 0; i < wClasses.length && i * 4 + 3 < wItems.size(); i++) {
            int base = i * 4;
            list.add(new ArmorSetEntry(wClasses[i], wTiers[i], wItems.get(base), wItems.get(base + 1), wItems.get(base + 2), wItems.get(base + 3)));
        }

        // Monk (Pilgrim's Attire — late-game light armor)
        list.add(new ArmorSetEntry(ClassFilter.MONK, TierFilter.LATE_T1,
            SwampWandererMod.PILGRIM_ATTIRE_HELMET, SwampWandererMod.PILGRIM_ATTIRE_CHESTPLATE,
            SwampWandererMod.PILGRIM_ATTIRE_LEGGINGS, SwampWandererMod.PILGRIM_ATTIRE_BOOTS));

        // Battle Mage (Witcher Cat School — Lynx T1-T3, Mastercrafted Lynx, Grandmaster Lynx)
        List<? extends Supplier<? extends Item>> bmItems = SwampWandererMod.BATTLEMAGE_LYNX_ARMOR_ITEMS;
        TierFilter[] bmTiers = {TierFilter.TIER_1, TierFilter.TIER_2, TierFilter.TIER_3, TierFilter.LATE_T1, TierFilter.LATE_T2};
        for (int i = 0; i < bmTiers.length && i * 4 + 3 < bmItems.size(); i++) {
            int base = i * 4;
            list.add(new ArmorSetEntry(ClassFilter.BATTLE_MAGE, bmTiers[i], bmItems.get(base), bmItems.get(base + 1), bmItems.get(base + 2), bmItems.get(base + 3)));
        }

        cachedSets = List.copyOf(list);
        return cachedSets;
    }

    private static boolean isWarriorBranch(ClassFilter cls) {
        return cls == ClassFilter.WARRIOR || cls == ClassFilter.ASSASSIN || cls == ClassFilter.TANK || cls == ClassFilter.BERSERK || cls == ClassFilter.MONK || cls == ClassFilter.BATTLE_MAGE;
    }

    public static void applyLayout(CreativeModeInventoryScreen.ItemPickerMenu menu) {
        NonNullList<ItemStack> items = menu.items;
        items.clear();

        List<ArmorSetEntry> warriorCol = new ArrayList<>();
        List<ArmorSetEntry> mageCol = new ArrayList<>();

        for (ArmorSetEntry s : getSets()) {
            if (selectedClass != ClassFilter.ALL && s.cls != selectedClass) {
                continue;
            }
            if (selectedTier != TierFilter.ALL && s.tier != selectedTier) {
                continue;
            }
            if (isWarriorBranch(s.cls)) {
                warriorCol.add(s);
            } else {
                mageCol.add(s);
            }
        }

        // Left column (slots 0..3): Warrior branch, grouped consecutively by class
        // Center (slot 4): 1-slot empty gap
        // Right column (slots 5..8): Mage branch, grouped consecutively by class
        int rows = Math.max(warriorCol.size(), mageCol.size());
        for (int i = 0; i < rows; i++) {
            if (i < warriorCol.size()) {
                addSet(items, warriorCol.get(i));
            } else {
                addEmpty(items, 4);
            }
            items.add(ItemStack.EMPTY); // 1-slot gap in center
            if (i < mageCol.size()) {
                addSet(items, mageCol.get(i));
            } else {
                addEmpty(items, 4);
            }
        }

        // Put lore materials neatly at the bottom row when no filter is active
        if (selectedClass == ClassFilter.ALL && selectedTier == TierFilter.ALL) {
            items.add(new ItemStack(SwampWandererMod.SWAMP_ALLOY_INGOT.get()));
            items.add(new ItemStack(SwampWandererMod.CURSED_SWAMP_ROOTS.get()));
            items.add(new ItemStack(SwampWandererMod.NECROPOLIS_ASH.get()));
            items.add(new ItemStack(SwampWandererMod.LICH_PHYLACTERY_SHARD.get()));
            addEmpty(items, 5);
        }
    }

    private static void addSet(NonNullList<ItemStack> items, ArmorSetEntry set) {
        items.add(new ItemStack(set.helmet.get()));
        items.add(new ItemStack(set.chest.get()));
        items.add(new ItemStack(set.legs.get()));
        items.add(new ItemStack(set.boots.get()));
    }

    private static void addEmpty(NonNullList<ItemStack> items, int count) {
        for (int i = 0; i < count; i++) {
            items.add(ItemStack.EMPTY);
        }
    }

    private static int getPanelX(CreativeModeInventoryScreen screen) {
        return Math.max(4, screen.getGuiLeft() - BOX_W - 6);
    }

    private static int getClassBoxY(CreativeModeInventoryScreen screen) {
        return screen.getGuiTop() + 18;
    }

    private static int getTierBoxY(CreativeModeInventoryScreen screen) {
        return screen.getGuiTop() + 44;
    }

    @SubscribeEvent
    public static void onRenderPost(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof CreativeModeInventoryScreen screen) || !armorTabActive) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        int x = getPanelX(screen);
        int classY = getClassBoxY(screen);
        int tierY = getTierBoxY(screen);
        int mx = event.getMouseX();
        int my = event.getMouseY();

        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 350.0f);

        // Header label
        g.fill(x - 2, classY - 14, x + BOX_W + 2, tierY + BOX_H + 4, 0xCC14141A);
        g.renderOutline(x - 2, classY - 14, BOX_W + 4, (tierY + BOX_H + 4) - (classY - 14), 0xFF3E3E4E);
        g.drawString(font, "Фільтр броні", x + 4, classY - 11, 0xFFE6C87A, false);

        drawComboBox(g, font, x, classY, BOX_W, BOX_H, selectedClass.label, classDropdownOpen, mx, my);
        drawComboBox(g, font, x, tierY, BOX_W, BOX_H, selectedTier.label, tierDropdownOpen, mx, my);

        if (classDropdownOpen) {
            ClassFilter[] values = ClassFilter.values();
            String[] labels = new String[values.length];
            for (int i = 0; i < values.length; i++) labels[i] = values[i].label;
            drawDropdownList(g, font, x, classY + BOX_H, BOX_W, labels, selectedClass.ordinal(), mx, my);
        }
        if (tierDropdownOpen) {
            TierFilter[] values = TierFilter.values();
            String[] labels = new String[values.length];
            for (int i = 0; i < values.length; i++) labels[i] = values[i].label;
            drawDropdownList(g, font, x, tierY + BOX_H, BOX_W, labels, selectedTier.ordinal(), mx, my);
        }

        g.pose().popPose();
    }

    private static void drawComboBox(GuiGraphics g, Font font, int x, int y, int w, int h, String text, boolean open, int mx, int my) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        int bg = open ? 0xFF282838 : (hover ? 0xFF232330 : 0xFF1A1A24);
        int border = open ? 0xFFC9A24B : (hover ? 0xFF7B7B94 : 0xFF454558);
        g.fill(x, y, x + w, y + h, bg);
        g.renderOutline(x, y, w, h, border);
        g.drawString(font, text, x + 5, y + 5, 0xFFECECF2, false);
        g.drawString(font, open ? "▲" : "▼", x + w - 11, y + 5, 0xFFC9A24B, false);
    }

    private static void drawDropdownList(GuiGraphics g, Font font, int x, int y, int w, String[] labels, int selectedIdx, int mx, int my) {
        int totalH = labels.length * OPTION_H + 2;
        g.fill(x, y, x + w, y + totalH, 0xF215151E);
        g.renderOutline(x, y, w, totalH, 0xFF7B7B94);
        for (int i = 0; i < labels.length; i++) {
            int oy = y + 1 + i * OPTION_H;
            boolean hover = mx >= x && mx < x + w && my >= oy && my < oy + OPTION_H;
            if (i == selectedIdx) {
                g.fill(x + 1, oy, x + w - 1, oy + OPTION_H, 0xFF3A3220);
            } else if (hover) {
                g.fill(x + 1, oy, x + w - 1, oy + OPTION_H, 0xFF28283A);
            }
            int col = (i == selectedIdx) ? 0xFFFFD875 : 0xFFE2E2EA;
            g.drawString(font, labels[i], x + 5, oy + 4, col, false);
        }
    }

    @SubscribeEvent
    public static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof CreativeModeInventoryScreen screen) || !armorTabActive || event.getButton() != 0) {
            return;
        }
        double mx = event.getMouseX();
        double my = event.getMouseY();
        int x = getPanelX(screen);
        int classY = getClassBoxY(screen);
        int tierY = getTierBoxY(screen);

        // Class dropdown items
        if (classDropdownOpen) {
            ClassFilter[] values = ClassFilter.values();
            int listY = classY + BOX_H + 1;
            if (mx >= x && mx < x + BOX_W && my >= listY && my < listY + values.length * OPTION_H) {
                int idx = (int) ((my - listY) / OPTION_H);
                if (idx >= 0 && idx < values.length) {
                    selectedClass = values[idx];
                    classDropdownOpen = false;
                    playClick();
                    refreshScreen(screen);
                    event.setCanceled(true);
                    return;
                }
            }
        }

        // Tier dropdown items
        if (tierDropdownOpen) {
            TierFilter[] values = TierFilter.values();
            int listY = tierY + BOX_H + 1;
            if (mx >= x && mx < x + BOX_W && my >= listY && my < listY + values.length * OPTION_H) {
                int idx = (int) ((my - listY) / OPTION_H);
                if (idx >= 0 && idx < values.length) {
                    selectedTier = values[idx];
                    tierDropdownOpen = false;
                    playClick();
                    refreshScreen(screen);
                    event.setCanceled(true);
                    return;
                }
            }
        }

        // Toggle Class box
        if (mx >= x && mx < x + BOX_W && my >= classY && my < classY + BOX_H) {
            classDropdownOpen = !classDropdownOpen;
            tierDropdownOpen = false;
            playClick();
            event.setCanceled(true);
            return;
        }

        // Toggle Tier box
        if (mx >= x && mx < x + BOX_W && my >= tierY && my < tierY + BOX_H) {
            tierDropdownOpen = !tierDropdownOpen;
            classDropdownOpen = false;
            playClick();
            event.setCanceled(true);
            return;
        }

        // Click elsewhere closes open dropdowns
        if (classDropdownOpen || tierDropdownOpen) {
            classDropdownOpen = false;
            tierDropdownOpen = false;
        }
    }

    private static void refreshScreen(CreativeModeInventoryScreen screen) {
        applyLayout(screen.getMenu());
        screen.getMenu().scrollTo(0.0f);
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }
}
