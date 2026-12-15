package com.swampwanderer.reforge;

import com.mojang.serialization.MapCodec;
import com.swampwanderer.SwampWandererMod;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.Level;

/**
 * Allows applying any Reforge Stone or Recombobulator to compatible gear
 * on the vanilla Smithing Table (catalyst in either Template or Addition slot).
 */
public class ReforgeSmithingRecipe implements SmithingRecipe {
    public static final ReforgeSmithingRecipe INSTANCE = new ReforgeSmithingRecipe();
    @Override
    public boolean matches(SmithingRecipeInput input, Level level) {
        ItemStack base = input.base();
        if (!ReforgeHelper.isReforgeable(base)) {
            return false;
        }
        ItemStack catalyst = resolveCatalyst(input);
        if (catalyst.isEmpty()) {
            return false;
        }
        if (catalyst.getItem() instanceof RecombobulatorItem) {
            ReforgeComponent comp = ReforgeHelper.getOrDefaultComponent(base);
            return comp != null && !comp.recombobulated() && comp.effectiveRarity() != ItemRarity.MYTHIC;
        }
        if (catalyst.getItem() instanceof ReforgeSlotExpanderItem) {
            ReforgeComponent comp = ReforgeHelper.getOrDefaultComponent(base);
            return comp != null && comp.canExpandSlots();
        }
        if (catalyst.getItem() instanceof ReforgeStoneItem stone) {
            ReforgeModifier mod = ReforgeModifier.byId(stone.getReforgeId());
            ReforgeComponent comp = ReforgeHelper.getOrDefaultComponent(base);
            return mod != null && mod.category == ReforgeHelper.getCategory(base)
                && (comp == null || !comp.hasReforgeId(stone.getReforgeId()));
        }
        return false;
    }

    @Override
    public ItemStack assemble(SmithingRecipeInput input, HolderLookup.Provider registries) {
        ItemStack base = input.base();
        ItemStack catalyst = resolveCatalyst(input);
        ReforgeComponent comp = ReforgeHelper.getOrDefaultComponent(base);
        if (comp == null || catalyst.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack out = base.copy();
        out.setCount(1);
        if (catalyst.getItem() instanceof RecombobulatorItem) {
            ReforgeHelper.ensureAndUpdateComponent(out, comp.withRecombobulated());
            return out;
        }
        if (catalyst.getItem() instanceof ReforgeSlotExpanderItem) {
            ReforgeHelper.ensureAndUpdateComponent(out, comp.withExpandedSlot());
            return out;
        }
        if (catalyst.getItem() instanceof ReforgeStoneItem stone) {
            ReforgeHelper.ensureAndUpdateComponent(out, comp.withReforge(stone.getReforgeId()));
            return out;
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack resolveCatalyst(SmithingRecipeInput input) {
        ItemStack tpl = input.template();
        ItemStack add = input.addition();
        if (isCatalyst(tpl) && add.isEmpty()) {
            return tpl;
        }
        if (isCatalyst(add) && tpl.isEmpty()) {
            return add;
        }
        return ItemStack.EMPTY;
    }

    private static boolean isCatalyst(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof ReforgeStoneItem
            || stack.getItem() instanceof RecombobulatorItem
            || stack.getItem() instanceof ReforgeSlotExpanderItem);
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean isTemplateIngredient(ItemStack stack) {
        return isCatalyst(stack);
    }

    @Override
    public boolean isBaseIngredient(ItemStack stack) {
        return ReforgeHelper.isReforgeable(stack);
    }

    @Override
    public boolean isAdditionIngredient(ItemStack stack) {
        return isCatalyst(stack);
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SwampWandererMod.REFORGE_SMITHING_SERIALIZER.get();
    }

    public static final class Serializer implements RecipeSerializer<ReforgeSmithingRecipe> {
        public static final MapCodec<ReforgeSmithingRecipe> CODEC = MapCodec.unit(INSTANCE);
        public static final StreamCodec<RegistryFriendlyByteBuf, ReforgeSmithingRecipe> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

        @Override
        public MapCodec<ReforgeSmithingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ReforgeSmithingRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
