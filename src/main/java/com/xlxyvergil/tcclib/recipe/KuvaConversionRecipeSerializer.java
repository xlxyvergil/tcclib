package com.xlxyvergil.tcclib.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * 赤毒转换配方的序列化器（1.21.1 形态：{@code codec()} + {@code streamCodec()}）。
 *
 * <p>1.21.1 的 {@code RecipeSerializer} 只有两个抽象方法：{@code MapCodec codec()} 与
 * {@code StreamCodec<RegistryFriendlyByteBuf, T> streamCodec()}，旧的 fromJson/toNetwork 全部移除。
 * {@code ingredient} 走原版 {@link Ingredient#CODEC_NONEMPTY}（物品、标签、数组三种写法都支持），
 * {@code kuva} 与 {@code time} 在读完参数后统一校验，语义与原 fromJson 完全一致。</p>
 */
public class KuvaConversionRecipeSerializer implements RecipeSerializer<KuvaConversionRecipe> {

    public static final MapCodec<KuvaConversionRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(KuvaConversionRecipe::ingredient),
            Codec.INT.fieldOf("kuva").forGetter(KuvaConversionRecipe::kuva),
            Codec.INT.optionalFieldOf("time", 40).forGetter(KuvaConversionRecipe::time)
    ).apply(instance, KuvaConversionRecipeSerializer::create));

    public static final StreamCodec<RegistryFriendlyByteBuf, KuvaConversionRecipe> STREAM_CODEC =
            StreamCodec.composite(
                    Ingredient.CONTENTS_STREAM_CODEC, KuvaConversionRecipe::ingredient,
                    ByteBufCodecs.VAR_INT, KuvaConversionRecipe::kuva,
                    ByteBufCodecs.VAR_INT, KuvaConversionRecipe::time,
                    KuvaConversionRecipeSerializer::create);

    /**
     * 从数据包读完参数后统一校验：材料不能为空、赤毒产量必须为正、时间至少 1 tick。
     */
    private static KuvaConversionRecipe create(Ingredient ingredient, int kuva, int time) {
        if (ingredient.isEmpty()) {
            throw new IllegalArgumentException("Kuva conversion recipe has an empty ingredient");
        }
        if (kuva <= 0) {
            throw new IllegalArgumentException("Kuva conversion needs a positive kuva value, was " + kuva);
        }
        return new KuvaConversionRecipe(ingredient, kuva, Math.max(1, time));
    }

    @Override
    public MapCodec<KuvaConversionRecipe> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, KuvaConversionRecipe> streamCodec() {
        return STREAM_CODEC;
    }
}
