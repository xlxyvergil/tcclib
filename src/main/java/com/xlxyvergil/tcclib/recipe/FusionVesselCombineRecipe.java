package com.xlxyvergil.tcclib.recipe;

import com.xlxyvergil.tcclib.registry.LibContent;

import com.xlxyvergil.tcclib.fusion.FusionVesselItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 融合容器合并配方：将多个容器合并为一个，内融核心数量为各容器之和。
 *
 * <p>1.21.1 迁移：构造器只收 {@code CraftingBookCategory}（id 由 {@code RecipeHolder} 提供），
 * 输入改为 {@code CraftingInput}，{@code RegistryAccess} 改为 {@code HolderLookup.Provider}。</p>
 */
public class FusionVesselCombineRecipe extends CustomRecipe {

    public FusionVesselCombineRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        int vesselCount = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.getItem() == LibContent.FUSION_VESSEL.get()) {
                vesselCount++;
            } else {
                return false; // 有不认识的物品
            }
        }
        return vesselCount >= 2;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider provider) {
        int total = 0;
        int count = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.getItem() == LibContent.FUSION_VESSEL.get()) {
                total += FusionVesselItem.getFusionCount(stack);
                count++;
            }
        }
        if (count < 2) return ItemStack.EMPTY;

        ItemStack result = new ItemStack(LibContent.FUSION_VESSEL.get(), 1);
        FusionVesselItem.setFusionCount(result, total);
        return result;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return LibContent.FUSION_VESSEL_COMBINE.get();
    }

    /** 所有融合容器全部消耗 */
    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        return NonNullList.withSize(input.size(), ItemStack.EMPTY);
    }
}
