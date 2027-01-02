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
 * 泰辛工作台「强化」页的 JEI 类别：一页铺满「能强化的东西」，没有箭头、没有产物。
 *
 * <p><b>为什么是一页网格：</b>同「出售」页，八十多件变体如果每件一页要翻八十多次；
 * 现在按 JEI 允许的最大高度铺成 8 列网格，一页装完（见 {@link TeshinJeiRecipes#rows()}）。</p>
 *
 * <p><b>为什么没有消耗数字：</b>强化消耗是 {@code EBC × (2^目标等级 - 1)}，
 * 目标等级取决于玩家当前等级，展开后是「同一件物品 × 若干等级」的笛卡尔积；
 * 本版只列物品，每个等级要多少核心由工作台界面现算，避免 JEI 里出现几百条同物异价的条目。</p>
 *
 * <p>星辉档 {@code kikaku_ichijin} 不出现在这里：判定用的是「封顶等级 &gt; 0」，
 * 它的封顶等级为 0，天然被排除。</p>
 */
public class ShopUpgradeableRecipeCategory implements IRecipeCategory<ShopPageRecipe> {

    /** JEI 配方类型 id：{@code xlvlib:shop_upgradeable}。 */
    public static final RecipeType<ShopPageRecipe> TYPE =
            RecipeType.create(Xlvlib.MODID, "shop_upgradeable", ShopPageRecipe.class);

    /** 宽度：8 列 × 18 间距 + 左右各 8 = 160，与购买 / 出售页对齐。 */
    public static final int WIDTH = 8 + TeshinJeiRecipes.COLUMNS * 18 + 8;

    /** 网格以外的纵向预算：上下各 8 像素边距。 */
    private static final int VERTICAL_PADDING = 16;

    private static final int SLOT_X = 8;
    private static final int SLOT_Y = 8;
    private static final int SLOT_STEP = 18;

    private final IDrawable icon;

    public ShopUpgradeableRecipeCategory(IGuiHelper guiHelper) {
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(LibContent.TESHIN_WORKBENCH_ITEM.get()));
    }

    @Override
    public RecipeType<ShopPageRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.xlvlib.shop_upgradeable");
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    /**
     * 高度跟着每页行数走（{@code 16 + 行数 × 18}），与 {@link TeshinJeiRecipes#pageSize()} 同源，
     * 否则切出来的行数会超出类别高度被裁掉。
     */
    @Override
    public int getHeight() {
        return VERTICAL_PADDING + Math.min(TeshinJeiRecipes.rows(), TeshinJeiRecipes.UPGRADEABLE_MAX_ROWS) * SLOT_STEP;
    }

    @Override
    @Nullable
    public IDrawable getIcon() {
        return this.icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, ShopPageRecipe recipe, IFocusGroup focuses) {
        List<ItemStack> items = recipe.items();
        // 上限双保险：分页已按 pageSize 切好，这里再夹一次。
        int limit = Math.min(items.size(), TeshinJeiRecipes.pageSize());
        for (int i = 0; i < limit; i++) {
            ItemStack stack = items.get(i);
            if (stack.isEmpty()) {
                // 空栈不进槽（JEI 里空槽会画成空框，看起来像「缺失的配方」）。
                continue;
            }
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
