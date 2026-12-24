package com.xlxyvergil.tcclib.client.jei;

import com.xlxyvergil.tcclib.registry.LibContent;

import com.xlxyvergil.tcclib.Tcclib;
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
 * <p><b>售价挂在悬停 tooltip 上：</b>出售价随改装件等级变化，所以条目不按等级穷举 ——
 * 网格只列各变体的 Lv.0 基础栈；悬停某个槽时，由 {@link TeshinJeiRecipes#sellValue(ItemStack)}
 * 按该槽卡牌自身的等级现算实际售价（Lv.0 即基础售价），内融容器示例按内部核心数显示。
 * 口径与服务端 {@link com.xlxyvergil.tcclib.fusion.FusionUpgradeUtil#sellValue(ItemStack)} 一致。</p>
 *
 * <p>没有产出槽是刻意的：卖出得到的是内融核心数值（进入工作台池），不是可展示的物品堆叠，
 * 价格已经由 tooltip 表达，补一个核心图标反而会让人误以为「固定给一个」。</p>
 */
public class ShopSellableRecipeCategory implements IRecipeCategory<ShopPageRecipe> {

    /** JEI 配方类型 id：{@code tcc:shop_sellable}。 */
    public static final RecipeType<ShopPageRecipe> TYPE =
            RecipeType.create(Tcclib.MODID, "shop_sellable", ShopPageRecipe.class);

    /** 宽度：8 列 × 18 间距 + 左右各 8 = 160，与购买 / 强化页对齐。 */
    public static final int WIDTH = 8 + TeshinJeiRecipes.COLUMNS * 18 + 8;

    /** 网格以外的纵向预算：上下各 8 像素边距。 */
    private static final int VERTICAL_PADDING = 16;

    private static final int SLOT_X = 8;
    private static final int SLOT_Y = 8;
    private static final int SLOT_STEP = 18;

    /** 出售价 tooltip 文案键；参数是「可换取多少个内融核心」，与工作台出售区悬停文案共用。 */
    private static final String KEY_SELL_VALUE = "tcclib.shop.sell.value";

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
        return Component.translatable("jei.tcclib.shop_sellable");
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
            builder.addInputSlot(slotX(i), slotY(i)).addItemStack(stack)
                    // 售价在悬停时按当前槽内卡牌的等级现算：Lv.0 基础栈显示基础售价，
                    // 带等级 NBT 的栈显示该等级的实际售价；内融容器按内部核心数计价。
                    .addRichTooltipCallback((slotView, tooltip) -> {
                        int value = TeshinJeiRecipes.sellValue(stack);
                        if (value > 0) {
                            tooltip.add(Component.translatable(KEY_SELL_VALUE, value));
                        }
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

    // 不覆写 draw()：没有箭头/文字要画，父类默认实现是空操作。
}
