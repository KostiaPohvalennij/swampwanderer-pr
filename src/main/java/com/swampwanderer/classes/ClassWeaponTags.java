package com.swampwanderer.classes;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * Data-driven item tags for class weapon mastery.
 * Any new weapon added to data/swampwanderer/tags/item/class_weapons/*.json works automatically with zero code changes.
 */
public final class ClassWeaponTags {
    public static final TagKey<Item> ASSASSIN = tag("assassin");
    public static final TagKey<Item> BERSERK = tag("berserk");
    public static final TagKey<Item> TANK = tag("tank");
    public static final TagKey<Item> MAGE = tag("mage");
    public static final TagKey<Item> DUELIST_BATTLEMAGE = tag("duelist_battlemage");
    public static final TagKey<Item> MONK = tag("monk");
    public static final TagKey<Item> COMBAT_WEAPONS = tag("combat_weapons");

    private ClassWeaponTags() {}

    private static TagKey<Item> tag(String name) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("swampwanderer", "class_weapons/" + name));
    }
}
