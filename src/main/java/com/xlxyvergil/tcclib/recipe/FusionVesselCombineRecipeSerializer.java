package com.xlxyvergil.tcclib.recipe;

import com.mojang.serialization.MapCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * 融合容器合并配方的序列化器；无额外参数，逻辑由配方类动态判断。
 *
 * <p>1.21.1：序列化器只剩 {@code codec()} 与 {@code streamCodec()}；无参数的配方用
 * {@code MapCodec.unit} / {@code StreamCodec.unit} 即可，配方实例在构造时按 {@code MISC} 分类创建。</p>
 */
public class FusionVesselCombineRecipeSerializer implements RecipeSerializer<FusionVesselCombineRecipe> {

    private static final FusionVesselCombineRecipe INSTANCE = new FusionVesselCombineRecipe(CraftingBookCategory.MISC);

    public static final MapCodec<FusionVesselCombineRecipe> CODEC = MapCodec.unit(() -> INSTANCE);

    public static final StreamCodec<RegistryFriendlyByteBuf, FusionVesselCombineRecipe> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public MapCodec<FusionVesselCombineRecipe> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, FusionVesselCombineRecipe> streamCodec() {
        return STREAM_CODEC;
    }
}