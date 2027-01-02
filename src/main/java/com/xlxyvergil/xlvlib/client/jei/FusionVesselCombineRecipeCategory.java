package com.xlxyvergil.xlvlib.client.jei;

import com.xlxyvergil.xlvlib.registry.LibContent;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.fusion.FusionVesselItem;
import com.xlxyvergil.xlvlib.recipe.FusionVesselCombineRecipe;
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
 * 融合容器合并类别：两个融合容器 → 一个核心数相加的容器。
 *
 * <p>配方 {@link FusionVesselCombineRecipe} 同样是 CustomRecipe，输入只需「≥2 个融合容器」，
 * 输出数量在合成时按实际核心数计算。类别用固定示例（16 + 16 → 32）展示形状，
 * 核心数走真实 NBT 写入，玩家能看到耐久条。</p>
 *
 * <p>布局：输入 A (8,8)、输入 B (34,8)、箭头 (58,8)、产物 (84,8)，底部两行说明从 y=34 开始。</p>
 */
public class FusionVesselCombineRecipeCategory implements IRecipeCategory<FusionVesselCombineRecipe> {

    /** JEI 配方类型 id：{@code xlvlib:fusion_vessel_combine}。 */
    public static final RecipeType<FusionVesselCombineRecipe> TYPE =
            RecipeType.create(Xlvlib.MODID, "fusion_vessel_combine", FusionVesselCombineRecipe.class);

    /** 两个输入与产物的公共槽位纵坐标。 */
    private static final int SLOT_Y = 8;
    private static final int INPUT_A_X = 8;
    private static final int INPUT_B_X = 34;
    private static final int ARROW_X = 58;
    private static final int ARROW_Y = 9;
    private static final int OUTPUT_X = 84;

    /** 说明文字：两行，宽度按当前语言实测。 */
    private static final int TEXT_X = 8;
    private static final int TEXT_Y = 34;
    private static final int LINE_STEP = 11;
    private static final int MIN_WIDTH = 176;
    private static final int HEIGHT = 54;
    private static final int COLOR_HINT = 0x404040;

    private static final String KEY_LINE1 = "jei.xlvlib.fusion_vessel_combine.line1";
    private static final String KEY_LINE2 = "jei.xlvlib.fusion_vessel_combine.line2";

    /** 示例：两个容器各 16 个核心，合并后 32 个。 */
    private static final int DEMO_INPUT_CORES = 16;

    private final IDrawable arrow;
    private final IDrawable icon;

    public FusionVesselCombineRecipeCategory(IGuiHelper guiHelper) {
        this.arrow = guiHelper.getRecipeArrow();
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(LibContent.FUSION_VESSEL.get()));
    }

    @Override
    public RecipeType<FusionVesselCombineRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.xlvlib.fusion_vessel_combine");
    }

    @Override
    public int getWidth() {
        return Math.max(MIN_WIDTH, TEXT_X * 2 + widestLine());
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

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, FusionVesselCombineRecipe recipe, IFocusGroup focuses) {
        builder.addInputSlot(INPUT_A_X, SLOT_Y).addItemStack(vesselWith(DEMO_INPUT_CORES));
        builder.addInputSlot(INPUT_B_X, SLOT_Y).addItemStack(vesselWith(DEMO_INPUT_CORES));
        builder.addOutputSlot(OUTPUT_X, SLOT_Y).addItemStack(vesselWith(DEMO_INPUT_CORES * 2));
    }

    @Override
    public void draw(FusionVesselCombineRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics,
                     double mouseX, double mouseY) {
        this.arrow.draw(guiGraphics, ARROW_X, ARROW_Y);
        guiGraphics.drawString(Minecraft.getInstance().font,
                Component.translatable(KEY_LINE1), TEXT_X, TEXT_Y, COLOR_HINT, false);
        guiGraphics.drawString(Minecraft.getInstance().font,
                Component.translatable(KEY_LINE2), TEXT_X, TEXT_Y + LINE_STEP, COLOR_HINT, false);
    }

    /**
     * 构造带示例核心数的真实融合容器栈。
     */
    private static ItemStack vesselWith(int cores) {
        ItemStack vessel = new ItemStack(LibContent.FUSION_VESSEL.get());
        FusionVesselItem.setFusionCount(vessel, cores);
        return vessel;
    }

    /**
     * 当前语言下两行说明里较宽的一行的像素宽度。
     */
    private static int widestLine() {
        var font = Minecraft.getInstance().font;
        return Math.max(font.width(Component.translatable(KEY_LINE1)),
                font.width(Component.translatable(KEY_LINE2)));
    }
}
