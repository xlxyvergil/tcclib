package com.xlxyvergil.xlvlib.recipe;

import com.xlxyvergil.xlvlib.registry.LibContent;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

/**
 * 赤毒转换配方：材料每 {@code time} tick 被消耗 1 个，直接产出 {@code kuva} 点赤毒。
 * 产物不是物品（赤毒是方块实体上的内部整数），{@link #assemble} 与 {@link #getResultItem} 一律返回
 * {@link ItemStack#EMPTY}，计时与扣料由工作台读 {@link #kuva()} / {@link #time()} 自行处理。
 * 数据包位置 data/xlvlib/recipe/kuva_conversion/*.json，字段为 ingredient、kuva、time。
 *
 * <p>1.21.1 迁移：{@code Recipe<Container>} 不再是合法类型（{@code Recipe} 的类型参数必须实现
 * {@code RecipeInput}），单物品配方统一用 {@code SingleRecipeInput}；{@code RegistryAccess}
 * 改为 {@code HolderLookup.Provider}；配方不再自带 id（由 {@code RecipeHolder} 提供）。</p>
 */
public class KuvaConversionRecipe implements Recipe<SingleRecipeInput> {

    /** 工作台读取材料的槽位：输入格的第一个。 */
    public static final int INPUT_SLOT = 0;

    private final Ingredient ingredient;
    private final int kuva;
    private final int time;

    public KuvaConversionRecipe(Ingredient ingredient, int kuva, int time) {
        this.ingredient = ingredient;
        this.kuva = kuva;
        this.time = time;
    }

    public Ingredient ingredient() {
        return this.ingredient;
    }

    public int kuva() {
        return this.kuva;
    }

    public int time() {
        return this.time;
    }

    /** 单物品匹配：方块实体与菜单直接拿手上的物品来问，不必构造 {@code SingleRecipeInput}。 */
    public boolean matches(ItemStack stack) {
        return !stack.isEmpty() && this.ingredient.test(stack);
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return this.matches(input.item());
    }

    /** 没有物品产出：赤毒由方块实体直接累加。 */
    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider provider) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider provider) {
        return ItemStack.EMPTY;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return LibContent.KUVA_CONVERSION.get();
    }

    @Override
    public RecipeType<?> getType() {
        return LibContent.KUVA_CONVERSION_TYPE.get();
    }

    /** 不进配方书：转换台不走原版配方书合成。 */
    @Override
    public boolean isSpecial() {
        return true;
    }
}
