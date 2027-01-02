package com.xlxyvergil.xlvlib.client.jei;

import com.xlxyvergil.xlvlib.registry.LibContent;

import com.xlxyvergil.xlvlib.Xlvlib;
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
import java.util.List;

/**
 * 裂罅工作台「揭示」的 JEI 类别：一个未揭秘的裂罅 → 8 个裂罅类型。
 *
 * <p>布局沿用「输入 → 箭头 → 输出」：输入槽 (8,8)、箭头 (32,9)、输出网格从 (56,8) 起
 * 按 4 列 × 2 行排列。高度取 58、说明行落在 y=46（输出网格占 y=8..44，说明行必须在它下面）
 * —— 这一页的产物是随机的，不写出来玩家会以为 JEI 里那几条就是唯一产物；
 * 而说明行压到 34 会盖住输出网格的第二行槽位。</p>
 *
 * <p><b>为什么 8 个类型挤一页而不是每个类型一页：</b>8 个类型的输入完全相同，
 * 分成 8 页等于把同一个输入画 8 遍；合成一页后玩家一眼就能看到「任何类型都能开出来」，
 * 还能在左侧按类型检索。</p>
 *
 * <p>产物走 {@link RivenRevealPageRecipe#outputs()}，由 {@code ItemVariantStacks#of} 造出带
 * {@code xlvlib_variant} 的栈；用 {@code new ItemStack(host)} 的话是紫黑格，玩家也搜不到。</p>
 *
 * <p><b>刻意不画货币</b>：{@code RivenWorkbenchMenu#reveal} 不消耗赤毒（只有 {@code reroll} 收），
 * 所以这里没有任何输入 2 槽或费用文字，避免把循环的成本错安到揭示上。</p>
 */
public class RivenRevealRecipeCategory implements IRecipeCategory<RivenRevealPageRecipe> {

    /** JEI 配方类型 id：{@code xlvlib:riven_reveal}（JEI 自己的类型不走注册表，不会冲突）。 */
    public static final RecipeType<RivenRevealPageRecipe> TYPE =
            RecipeType.create(Xlvlib.MODID, "riven_reveal", RivenRevealPageRecipe.class);

    /** 基准宽度：输出网格从 56 起 + 4 列 × 18 + 右边距 8 = 136。 */
    public static final int WIDTH = 136;

    /** 输出网格占 y=8..44，说明行落在 46，所以高度取 58（44 + 说明行 8 + 底部边距）。 */
    public static final int HEIGHT = 58;

    /** 输入槽（未揭秘裂罅）与输出网格的纵坐标；箭头比槽位低 1 像素，视觉上居中。 */
    private static final int SLOT_Y = 8;
    private static final int INPUT_X = 8;
    private static final int ARROW_X = 32;
    private static final int ARROW_Y = 9;

    /** 输出网格：从 (56,8) 起，4 列 × 2 行，间距 18（8 个类型正好铺满）。 */
    private static final int OUTPUT_X = 56;
    private static final int OUTPUT_COLUMNS = 4;
    private static final int OUTPUT_ROWS = 2;
    private static final int SLOT_STEP = 18;

    /** 单页输出的槽位上限：网格就 4 × 2 = 8 格，多的不画。 */
    private static final int MAX_OUTPUTS = OUTPUT_COLUMNS * OUTPUT_ROWS;

    /** 底部说明行的位置与颜色，写法照 {@link FusionVesselCombineRecipeCategory}。
     *  y=46 是因为右侧输出是 4×2 网格（y=8..44），34 会压住第二行槽位。 */
    private static final int TEXT_X = 8;
    private static final int TEXT_Y = 46;
    private static final int COLOR_HINT = 0x404040;

    private static final String KEY_NOTE = "jei.xlvlib.riven_reveal.note";

    private final IDrawable arrow;
    private final IDrawable icon;

    public RivenRevealRecipeCategory(IGuiHelper guiHelper) {
        this.arrow = guiHelper.getRecipeArrow();
        // 图标用裂罅工作台本体：这一页的工作站点，不是任何一种裂罅。
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(LibContent.RIVEN_WORKBENCH_ITEM.get()));
    }

    @Override
    public RecipeType<RivenRevealPageRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.xlvlib.riven_reveal");
    }

    /**
     * 宽度取 {@value #WIDTH} 为下限，说明行文字更宽时按实测像素撑开。
     *
     * <p>英文说明行比中文宽得多，定宽会让文字溢出到相邻类别，
     * 所以沿用 {@link FusionVesselCombineRecipeCategory} 的「按当前语言实测最宽行」写法，
     * 只是把下限钉在 136 上以容纳 4 列输出网格。</p>
     */
    @Override
    public int getWidth() {
        return Math.max(WIDTH, TEXT_X * 2 + noteWidth());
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
    public void setRecipe(IRecipeLayoutBuilder builder, RivenRevealPageRecipe recipe, IFocusGroup focuses) {
        // 空栈不进槽（JEI 里空槽会画成空框，看起来像「缺失的配方」）。
        if (!recipe.input().isEmpty()) {
            builder.addInputSlot(INPUT_X, SLOT_Y).addItemStack(recipe.input());
        }
        List<ItemStack> outputs = recipe.outputs();
        int limit = Math.min(outputs.size(), MAX_OUTPUTS);
        for (int i = 0; i < limit; i++) {
            ItemStack output = outputs.get(i);
            if (output.isEmpty()) {
                continue;
            }
            // 归一化到 4 列的局部网格：第 i 个落在 (56 + (i%4)*18, 8 + (i/4)*18)。
            int col = i % OUTPUT_COLUMNS;
            int row = i / OUTPUT_COLUMNS;
            builder.addOutputSlot(OUTPUT_X + col * SLOT_STEP, SLOT_Y + row * SLOT_STEP).addItemStack(output);
        }
    }

    @Override
    public void draw(RivenRevealPageRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics,
                     double mouseX, double mouseY) {
        this.arrow.draw(guiGraphics, ARROW_X, ARROW_Y);
        guiGraphics.drawString(Minecraft.getInstance().font,
                Component.translatable(KEY_NOTE), TEXT_X, TEXT_Y, COLOR_HINT, false);
    }

    /**
     * 当前语言下说明行的像素宽度。
     */
    private static int noteWidth() {
        return Minecraft.getInstance().font.width(Component.translatable(KEY_NOTE));
    }
}
