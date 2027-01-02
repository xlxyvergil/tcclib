package com.xlxyvergil.xlvlib.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;

import java.util.Optional;

/**
 * 商店商品条目的序列化器（1.21.1 形态：{@code codec()} + {@code streamCodec()}）。
 *
 * <p>数据包字段：</p>
 * <pre>{@code
 * {
 *   "type": "xlvlib:shop_entry",
 *   "shop": "xlvlib:buy",                 // 必填：所属商店 ID
 *   "item": "xlvlib:prophecy_pact",          // 商品物品 id（必填）
 *   "variant": "prophecy_pact",           // 可选：变体 id（不带命名空间，按 xlcc: 解析）
 *   "currency": "minecraft:netherite_scrap", // 货币物品 id（必填）
 *   "price": 2                            // 单价（必填，正整数）
 * }
 * }</pre>
 *
 * <p>没有排序号字段：目录顺序由价格与道具 id 决定（见 {@code ShopCatalogManager}）。</p>
 */
public class ShopEntryRecipeSerializer implements RecipeSerializer<ShopEntryRecipe> {

    public static final MapCodec<ShopEntryRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(ShopEntryRecipe::item),
            Codec.STRING.optionalFieldOf("variant").forGetter(recipe -> Optional.ofNullable(recipe.variantId())),
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("currency").forGetter(ShopEntryRecipe::currency),
            Codec.INT.fieldOf("price").forGetter(ShopEntryRecipe::price),
            net.minecraft.resources.ResourceLocation.CODEC.fieldOf("shop").forGetter(ShopEntryRecipe::shopId)
    ).apply(instance, ShopEntryRecipeSerializer::create));

    public static final StreamCodec<RegistryFriendlyByteBuf, ShopEntryRecipe> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.registry(Registries.ITEM), ShopEntryRecipe::item,
                    ByteBufCodecs.STRING_UTF8, recipe -> recipe.variantId() == null ? "" : recipe.variantId(),
                    ByteBufCodecs.registry(Registries.ITEM), ShopEntryRecipe::currency,
                    ByteBufCodecs.VAR_INT, ShopEntryRecipe::price,
                    net.minecraft.resources.ResourceLocation.STREAM_CODEC, ShopEntryRecipe::shopId,
                    ShopEntryRecipeSerializer::createFromStream);

    /**
     * 数据包读完后统一校验：物品与货币不能是空气、单价必须为正。
     * 写错的数据包应该在加载日志里显眼，而不是静默出一个买不到的商品。
     */
    private static ShopEntryRecipe create(Item item, Optional<String> variant, Item currency, int price,
                                          net.minecraft.resources.ResourceLocation shop) {
        if (shop == null) {
            throw new IllegalArgumentException("Shop entry needs a shop id");
        }
        if (item == Items.AIR) {
            throw new IllegalArgumentException("Shop entry needs a non-air item");
        }
        if (currency == Items.AIR) {
            throw new IllegalArgumentException("Shop entry needs a non-air currency");
        }
        if (price <= 0) {
            throw new IllegalArgumentException("Shop entry needs a positive price, was " + price);
        }
        return new ShopEntryRecipe(item, variant.orElse(null), currency, price, shop);
    }

    /** 网络端的空字符串表示「无变体」。 */
    private static ShopEntryRecipe createFromStream(Item item, String variant, Item currency, int price,
                                                    net.minecraft.resources.ResourceLocation shop) {
        return create(item, variant.isEmpty() ? Optional.empty() : Optional.of(variant), currency, price, shop);
    }

    @Override
    public MapCodec<ShopEntryRecipe> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, ShopEntryRecipe> streamCodec() {
        return STREAM_CODEC;
    }
}
