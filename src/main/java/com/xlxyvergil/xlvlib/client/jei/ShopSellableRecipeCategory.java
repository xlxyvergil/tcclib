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
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 泰辛工作台「出售」页的 JEI 类别：一页铺满「能卖的东西」，没有箭头、没有产物。
 *
 * <p><b>为什么是一页网格而不是一个物品一页：</b>这一页回答的是「什么能卖」，
 * 八十多件物品如果每件一页要翻八十多次。改成 8 列的网格后，一页按 JEI 允许的
 * 最大高度装下整批（见 {@link TeshinJeiRecipes#rows()}），翻页次数降到 1。</p>
 *
 * <p><b>售价由物品自身的普通 tooltip 提供：</b>出售价随改装件等级变化，所以条目不按等级穷举 ——
 * 网格只列各变体的 Lv.0 基础栈。悬停槽位时 JEI 会走与背包相同的物品 tooltip 流程，
 * 由 {@link com.xlxyvergil.xlvlib.client.ModdingItemTooltipHandler} 按该栈自身的等级调用
 * {@link com.xlxyvergil.xlvlib.fusion.FusionUpgradeUtil#sellValue(ItemStack)} 现算并追加
 * 「可换取 N 内融核心」。这里不再注册 JEI 专属的售价回调，避免两套逻辑漂移或同一行显示两次；
 * 因此在 JEI 里基础栈显示 Lv.0 基础售价，手里的升级卡显示对应等级的实际售价。</p>
 *
 * <p>没有产出槽是刻意的：卖出得到的是内融核心数值（进入工作台池），不是可展示的物品堆叠，
 * 价格已经由 tooltip 表达，补一个核心图标反而会让人误以为「固定给一个」。</p>
 */
public class ShopSellableRecipeCategory implements IRecipeCategory<ShopPageRecipe> {

    /** JEI 配方类型 id：{@code xlvlib:shop_sellable}。 */
    public static final RecipeType<ShopPageRecipe> TYPE =
            RecipeType.create(Xlvlib.MODID, "shop_sellable", ShopPageRecipe.class);

    /** 宽度：8 列 × 18 间距 + 左右各 8 = 160，与购买 / 强化页对齐。 */
    public static final int WIDTH = 8 + TeshinJeiRecipes.COLUMNS * 18 + 8;

    /** 网格以外的纵向预算：上下各 8 像素边距。 */
    private static final int VERTICAL_PADDING = 16;

    private static final int SLOT_X = 8;
    private static final int SLOT_Y = 8;
    private static final int SLOT_STEP = 18;

    private final IDrawable icon;

    public ShopSellableRecipeCategory(IGuiHelper guiHelper) {
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(LibContent.TESHIN_WORKBENCH_ITEM.get()));
    }

    @Override
    public RecipeType<ShopPageRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.xlvlib.shop_sellable");
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    /**
     * 高度跟着每页行数走（{@code 16 + 行数 × 18}）。
     *
     * <p>必须与 {@link TeshinJeiRecipes#pageSize()} 用同一个 {@link TeshinJeiRecipes#rows()}：
     * 分页按行数切开、类别按行数定高，两者取不同来源就会出现「切出 10 行但只画得下 7 行」的截断。
     * 每帧现算的开销只是一次 Optional 取值与一次除法，不值得缓存。</p>
     */
    @Override
    public int getHeight() {
        return VERTICAL_PADDING + Math.min(TeshinJeiRecipes.rows(), TeshinJeiRecipes.SELLABLE_MAX_ROWS) * SLOT_STEP;
    }

    @Override
    @Nullable
    public IDrawable getIcon() {
        return this.icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, ShopPageRecipe recipe, IFocusGroup focuses) {
        List<ItemStack> items = recipe.items();
        // 上限双保险：分页已按 pageSize 切好，这里再夹一次，防止将来有人改了分页而忘了改布局。
        int limit = Math.min(items.size(), TeshinJeiRecipes.pageSize());
        for (int i = 0; i < limit; i++) {
            ItemStack stack = items.get(i);
            if (stack.isEmpty()) {
                // 空栈不进槽（JEI 里空槽会画成空框，看起来像「缺失的配方」）。
                continue;
            }
            // 售价行由普通物品 tooltip（ModdingItemTooltipHandler）统一追加，JEI 不单独再加一行。
            builder.addInputSlot(slotX(i), slotY(i)).addItemStack(stack);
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

    // 不覆写 draw()：没有箭头/文字要画，父类默认实现是空操作。
}
