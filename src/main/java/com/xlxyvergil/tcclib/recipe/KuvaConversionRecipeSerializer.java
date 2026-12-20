package com.xlxyvergil.tcclib.recipe;

import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * 赤毒转换配方的序列化器（1.20.1 形态：fromJson / toJson / fromNetwork / toNetwork）。
 * {@code ingredient} 走原版 {@link Ingredient#fromJson}，物品、标签、数组三种写法都支持。
 */
public class KuvaConversionRecipeSerializer implements RecipeSerializer<KuvaConversionRecipe> {

    @Override
    public KuvaConversionRecipe fromJson(ResourceLocation id, JsonObject json) {
        Ingredient ingredient = Ingredient.fromJson(GsonHelper.getNonNull(json, "ingredient"));
        if (ingredient.isEmpty()) {
            throw new IllegalArgumentException("Kuva conversion " + id + " has an empty ingredient");
        }
        // 每次转换产出的赤毒数量，必须 > 0。
        int kuva = GsonHelper.getAsInt(json, "kuva", 0);
        if (kuva <= 0) {
            throw new IllegalArgumentException("Kuva conversion " + id + " needs a positive kuva value, was " + kuva);
        }
        int time = Math.max(1, GsonHelper.getAsInt(json, "time", 40));
        return new KuvaConversionRecipe(id, ingredient, kuva, time);
    }

    @Override
    public KuvaConversionRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
        Ingredient ingredient = Ingredient.fromNetwork(buf);
        int kuva = buf.readVarInt();
        int time = buf.readVarInt();
        return new KuvaConversionRecipe(id, ingredient, kuva, time);
    }

    @Override
    public void toNetwork(FriendlyByteBuf buf, KuvaConversionRecipe recipe) {
        recipe.ingredient().toNetwork(buf);
        buf.writeVarInt(recipe.kuva());
        buf.writeVarInt(recipe.time());
    }
}
