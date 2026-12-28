package com.xlxyvergil.xlvlib.client.jei;

import com.xlxyvergil.xlvlib.registry.LibContent;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.recipe.KuvaConversionRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * 赤毒转换类别：一页一条转换，左侧输入槽（一个材料）、中间箭头、右侧 {@code +<kuva>} 与 {@code <time>t}。
 *
 * <p>转换没有物品产出，因此不画输出槽。布局常量与旧工程 {@code xlcc.jei.KuvaConversionRecipeCategory}
 * 逐像素一致（宽度 96、高度 44）。</p>
 */
public class KuvaConversionRecipeCategory implements IRecipeCategory<KuvaConversionRecipe> {

    /** JEI 配方类型；ID 与数据包配方类型同名（JEI 自己的类型不走注册表，不会冲突）。 */
    public static final RecipeType<KuvaConversionRecipe> TYPE =
            RecipeType.create(Xlvlib.MODID, "kuva_conversion", KuvaConversionRecipe.class);

    public static final int WIDTH = 96;
    public static final int HEIGHT = 44;

    /** 输入槽位置（16x16）。 */
    private static final int INPUT_X = 8;
    private static final int INPUT_Y = 14;
    /** 箭头位置：紧贴输入槽右侧，垂直居中。 */
    private static final int ARROW_X = 30;
    private static final int ARROW_Y = 15;
    /** 文本列：箭头右侧，赤毒数在上、周期 tick 数在下。 */
    private static final int TEXT_X = 56;
    private static final int KUVA_TEXT_Y = 11;
    private static final int TIME_TEXT_Y = 27;

    private final IDrawable arrow;
    private final IDrawable icon;

    public KuvaConversionRecipeCategory(IGuiHelper guiHelper) {
        this.arrow = guiHelper.getRecipeArrow();
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(LibContent.RIVEN_WORKBENCH_ITEM.get()));
    }

    @Override
    public RecipeType<KuvaConversionRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.xlvlib.kuva_conversion");
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    @Nullable
    public IDrawable getIcon() {
        return this.icon;
    }

    /**
     * 输入槽只放一个材料；材料是 Ingredient（可能是标签），逐个展开成同槽候选。
     */
    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, KuvaConversionRecipe recipe, IFocusGroup focuses) {
        // 用 var 接收槽位构建器：JEI 的 IRecipeSlotBuilder 位于 gui.builder 包，交给编译器推导更稳。
        var slot = builder.addInputSlot(INPUT_X, INPUT_Y);
        for (ItemStack stack : recipe.ingredient().getItems()) {
            if (!stack.isEmpty()) {
                slot.addItemStack(stack);
            }
        }
    }

    @Override
    public void draw(KuvaConversionRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics,
                     double mouseX, double mouseY) {
        this.arrow.draw(guiGraphics, ARROW_X, ARROW_Y);

        // 数值文本：不走语言文件。
        guiGraphics.drawString(Minecraft.getInstance().font, Component.literal("+" + recipe.kuva()),
                TEXT_X, KUVA_TEXT_Y, 0x55FF55, false);
        guiGraphics.drawString(Minecraft.getInstance().font, Component.literal(recipe.time() + "t"),
                TEXT_X, TIME_TEXT_Y, 0xAAAAAA, false);
    }
}
