package com.xlxyvergil.xlvlib.client.jei;

import com.xlxyvergil.xlvlib.registry.LibContent;

import com.xlxyvergil.xlvlib.Xlvlib;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 泰辛工作台「购买」页的 JEI 类别：一页网格里的每个商品，各自带自己的单价。
 *
 * <p><b>为什么不再画「货币 → 箭头 → 商品」：</b>那种布局一页只能表达一笔交易，
 * 37 条商品就是 37 页。改成网格后一页能放满整批，代价是「单价」没有地方放数字 ——
 * 于是单价改挂在每个商品槽的 tooltip 上：一个槽 = 一个商品，悬停就能看到它自己要多少货币。</p>
 *
 * <p><b>为什么单价不进槽位数字：</b>槽位上的数量属于商品本身（例如「3 个裂罅碎银」），
 * 拿它表示价格会直接和商品数量混淆；而且同一页里价格各不相同，画在别处也无法对应。</p>
 *
 * <p>商品走 {@link ShopPurchasePageRecipe#results()}，来自数据包商品表的 {@code Entry#stack()}，
 * 带变体 {@code xlvlib_variant}；用 {@code new ItemStack(host)} 的话是紫黑格，玩家也搜不到。</p>
 */
public class ShopPurchaseRecipeCategory implements IRecipeCategory<ShopPurchasePageRecipe> {

    /** JEI 配方类型 id：{@code xlvlib:shop_purchase}（JEI 自己的类型不走注册表，不会冲突）。 */
    public static final RecipeType<ShopPurchasePageRecipe> TYPE =
            RecipeType.create(Xlvlib.MODID, "shop_purchase", ShopPurchasePageRecipe.class);

    /** 宽度：8 列 × 18 间距 + 左右各 8 = 160，与出售 / 强化页对齐。 */
    public static final int WIDTH = 8 + TeshinJeiRecipes.COLUMNS * 18 + 8;

    /** 网格以外的纵向预算：上下各 8 像素边距。 */
    private static final int VERTICAL_PADDING = 16;

    private static final int SLOT_X = 8;
    private static final int SLOT_Y = 8;
    private static final int SLOT_STEP = 18;

    /** 单价的 tooltip 文案键；参数是「多少个货币物品」。 */
    private static final String KEY_PRICE = "jei.xlvlib.shop_purchase.price";

    private final IDrawable icon;

    public ShopPurchaseRecipeCategory(IGuiHelper guiHelper) {
        // 图标用泰辛工作台本体：这一页的工作站点，不是任何一个商品。
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(LibContent.TESHIN_WORKBENCH_ITEM.get()));
    }

    @Override
    public RecipeType<ShopPurchasePageRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.xlvlib.shop_purchase");
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    /**
     * 高度跟着购买页行数走（{@code 16 + 行数 × 18}）。
     *
     * <p>购买页行数上限是 5（37 条商品够用），所以这一页比出售 / 强化页矮得多，
     * 但两者都与 {@link TeshinJeiRecipes#purchasePageSize()} 同源，切页与定高不会错位。</p>
     */
    @Override
    public int getHeight() {
        return VERTICAL_PADDING + TeshinJeiRecipes.purchaseRows() * SLOT_STEP;
    }

    @Override
    @Nullable
    public IDrawable getIcon() {
        return this.icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, ShopPurchasePageRecipe recipe, IFocusGroup focuses) {
        List<ItemStack> results = recipe.results();
        List<Integer> costs = recipe.costs();
        // 货币逐条给（数据包允许每条商品用不同货币），只用来取货币名，不单独占槽。
        List<ItemStack> currencies = recipe.currencies();
        // 上限双保险：分页已按 purchasePageSize 切好，这里再夹一次。
        int limit = Math.min(results.size(), TeshinJeiRecipes.purchasePageSize());
        for (int i = 0; i < limit; i++) {
            ItemStack result = results.get(i);
            if (result.isEmpty()) {
                // 空栈不进槽（JEI 里空槽会画成空框，看起来像「缺失的配方」）。
                continue;
            }
            int cost = costs.get(i);
            ItemStack currency = i < currencies.size() ? currencies.get(i) : ItemStack.EMPTY;
            // 商品必须是**输出槽**：JEI 的「用途 / 怎么获得」(R) 只认输出槽，
            // 放成输入槽的话玩家在商品上按 R 什么都不会出现（实测就是这个问题）。
            builder.addOutputSlot(slotX(i), slotY(i))
                    .addItemStack(result)
                    // 富文本 tooltip：JEI 15.12.3 起 addTooltipCallback 已废弃，这里用新接口，
                    // 签名是 (IRecipeSlotView, ITooltipBuilder)，往 builder 里 add(Component) 即可。
                    .addRichTooltipCallback((slotView, tooltip) -> {
                        MutableComponent line = Component.translatable(KEY_PRICE, cost);
                        if (!currency.isEmpty()) {
                            // 货币名由物品自身语言键提供（数据包可能换成别的物品），不写死译文。
                            line.append(" ").append(currency.getHoverName());
                        }
                        tooltip.add(line);
                    });
        }
    }

    /** 网格横坐标：8 列一行，列宽 18。 */
    private static int slotX(int index) {
        return SLOT_X + (index % TeshinJeiRecipes.COLUMNS) * SLOT_STEP;
    }

    /** 网格纵坐标：每 8 个换一行。 */
    private static int slotY(int index) {
        return SLOT_Y + (index / TeshinJeiRecipes.COLUMNS) * SLOT_STEP;
    }

    // 不覆写 draw()：没有箭头要画，父类默认实现是空操作。
}
