package com.xlxyvergil.xlvlib.client.jei;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.registry.LibContent;
import com.xlxyvergil.xlvlib.registry.LibRarities;
import net.minecraft.resources.ResourceLocation;
import java.util.Comparator;
import java.util.TreeMap;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 裂罅碎银的 JEI 类别：
 * 一张表一页，所有可能产出放在同一页的随机池里（连接器 + 18×18 槽位网格，超出滚动），
 * 概率与数量写在每个产物槽位的悬停提示里（如「概率：12.5%」「数量：1」）。
 *
 * <p>产物槽位用 {@code RENDER_ONLY} 角色绘制，另以隐形输入/输出
 * 登记裂罅碎银与全部产物，使「在裂罅碎银上按 U」「在产物上按 R」都能打开这一页。</p>
 */
public class RiftSilverRecipeCategory implements IRecipeCategory<RiftSilverPageRecipe> {

    /** JEI 配方类型 id：{@code xlvlib:rift_silver}（JEI 自己的类型不走注册表，不会冲突）。 */
    public static final RecipeType<RiftSilverPageRecipe> TYPE =
            RecipeType.create(Xlvlib.MODID, "rift_silver", RiftSilverPageRecipe.class);

    /** 页面宽度：9 列 18 像素。 */
    public static final int CATEGORY_WIDTH = 9 * 18;

    /**
     * 安全高度：7 行 18 像素。
     * JEI 的最小配方面板（175）扣除页眉、边距与配方边框后最多能放下 127，这里取 126 保证不被裁切。
     */
    public static final int MAX_SAFE_HEIGHT = 7 * 18;

    /** 右侧滚动条占位（8 宽 + 1 间隔 + 1 边距）。 */
    public static final int SCROLLBAR_EXTRA_WIDTH = 10;

    private static final int SLOT_SIZE = 18;
    private static final int CONNECTOR_WIDTH = 7;
    private static final int CONTENT_Y = 10;

    private static final String SLOT_NAME_PREFIX = "rift_silver_";

    private static final String KEY_TITLE = "jei.xlvlib.rift_silver";
    private static final String KEY_CHANCE = "jei.xlvlib.rift_silver.chance";
    private static final String KEY_COUNT = "jei.xlvlib.rift_silver.count";

    private final IGuiHelper guiHelper;
    private final IDrawable icon;

    public RiftSilverRecipeCategory(IGuiHelper guiHelper) {
        this.guiHelper = guiHelper;
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(LibContent.RIFT_SILVER.get()));
    }

    @Override
    public RecipeType<RiftSilverPageRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable(KEY_TITLE);
    }

    @Override
    public int getWidth() {
        return CATEGORY_WIDTH + SCROLLBAR_EXTRA_WIDTH;
    }

    @Override
    public int getHeight() {
        return MAX_SAFE_HEIGHT;
    }

    @Override
    @Nullable
    public IDrawable getIcon() {
        return this.icon;
    }

    /** 每行槽位数：连接器占最左 7 像素，其后按 18 像素排。 */
    static int columns() {
        return (CATEGORY_WIDTH - CONNECTOR_WIDTH) / SLOT_SIZE;
    }

    private record Group(ResourceLocation rarity, int weight) { }
    private record Cell(RiftSilverPageRecipe.Entry entry, int x, int y, boolean first) { }

    // 同一快照的分母相同，直接按权重分组，不受百分比舍入影响。
    private static List<Cell> layout(RiftSilverPageRecipe recipe) {
        Comparator<Group> order = Comparator.comparingInt((Group g) -> LibRarities.order(g.rarity()))
                .thenComparing(Group::rarity, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Comparator.comparingInt(Group::weight).reversed());
        var groups = new TreeMap<Group, List<RiftSilverPageRecipe.Entry>>(order);
        for (var entry : recipe.entries()) {
            if (entry.output().isEmpty()) continue;
            var key = new Group(LibRarities.rarityIdOf(entry.output()), entry.weight());
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(entry);
        }
        List<Cell> cells = new ArrayList<>(recipe.entries().size());
        int y = CONTENT_Y;
        for (var group : groups.values()) {
            y += 13; // 每个概率组独占标题行
            for (int i = 0; i < group.size(); i++) {
                cells.add(new Cell(group.get(i), CONNECTOR_WIDTH + i % columns() * SLOT_SIZE,
                        y + i / columns() * SLOT_SIZE, i == 0));
            }
            y += (group.size() + columns() - 1) / columns() * SLOT_SIZE;
        }
        return cells;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RiftSilverPageRecipe recipe, IFocusGroup focuses) {
        if (!recipe.input().isEmpty()) {
            builder.addInvisibleIngredients(RecipeIngredientRole.INPUT).addItemStack(recipe.input());
        }
        List<Cell> cells = layout(recipe);
        for (int i = 0; i < cells.size(); i++) {
            Cell cell = cells.get(i);
            var entry = cell.entry();
            ItemStack output = entry.output();
            // 可见槽位：只负责绘制与悬停提示，不参与 JEI 的合成匹配。
            builder.addSlot(RecipeIngredientRole.RENDER_ONLY, cell.x(), cell.y())
                    .setBackground(guiHelper.getSlotDrawable(), -1, -1)
                    .setSlotName(SLOT_NAME_PREFIX + i)
                    .addItemStack(output)
                    .addRichTooltipCallback((slotView, tooltip) -> addEntryTooltip(tooltip, entry));
            // 隐形输出：让玩家在产物上按 R 也能反查到裂罅碎银这一页。
            builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT).addItemStack(output);
        }
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, RiftSilverPageRecipe recipe, IFocusGroup focuses) {
        List<Cell> cells = layout(recipe);
        List<RiftSilverScrollWidget.Slot> slots = new ArrayList<>(cells.size());
        int contentHeight = CONTENT_Y;
        for (int i = 0; i < cells.size(); i++) {
            Cell cell = cells.get(i);
            contentHeight = cell.y() + SLOT_SIZE;
            Component label = Component.empty();
            String chance = "";
            if (cell.first()) {
                ResourceLocation id = LibRarities.rarityIdOf(cell.entry().output());
                if (id != null) {
                    label = LibRarities.line(id);
                    if (label.getString().isEmpty()) label = Component.literal(id.getPath());
                }
                chance = formatPercent(cell.entry().chance()) + "%";
            }
            var drawable = builder.getRecipeSlots().findSlotByName(SLOT_NAME_PREFIX + i);
            if (drawable.isPresent()) {
                slots.add(new RiftSilverScrollWidget.Slot(drawable.get(), cell.y(), label, chance));
            }
        }
        Component title = getTitle();
        RiftSilverScrollWidget scroll = new RiftSilverScrollWidget(
                getWidth(), MAX_SAFE_HEIGHT, contentHeight, title, slots);
        builder.addSlottedWidget(scroll, slots.stream().map(RiftSilverScrollWidget.Slot::drawable).toList());
        builder.addInputHandler(scroll);
    }

    /** 悬停提示：键为金色、值为水蓝色，先概率后数量。 */
    private static void addEntryTooltip(ITooltipBuilder tooltip, RiftSilverPageRecipe.Entry entry) {
        // 100% 必得时不显示概率行。
        if (entry.chance() <= 0.9999999) {
            tooltip.add(Component.translatable(KEY_CHANCE,
                            Component.literal(formatPercent(entry.chance()) + "%").withStyle(ChatFormatting.AQUA))
                    .withStyle(ChatFormatting.GOLD));
        }
        tooltip.add(Component.translatable(KEY_COUNT,
                        Component.literal("1").withStyle(ChatFormatting.AQUA))
                .withStyle(ChatFormatting.GOLD));
    }

    /**
     * 百分比格式：最多两位小数并去掉尾随零（{@code 25%}、{@code 12.5%}、
     * {@code 8.18%}），小于 1% 时自动增加小数位以保留精度。
     */
    static String formatPercent(double fraction) {
        double value = fraction * 100.0;
        double magnitude = Math.abs(value);
        int decimals = magnitude > 0 && magnitude < 1
                ? Math.max(2, 1 - (int) Math.floor(Math.log10(magnitude)))
                : 2;
        DecimalFormat format = new DecimalFormat("0." + "#".repeat(decimals),
                DecimalFormatSymbols.getInstance(Locale.ROOT));
        format.setRoundingMode(RoundingMode.HALF_UP);
        String text = format.format(value);
        if (text.equals("-0")) {
            return "0";
        }
        return text.startsWith("-") ? "−" + text.substring(1) : text;
    }
}
