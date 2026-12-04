package com.xlxyvergil.tcclib.client;

import java.util.List;
import java.util.function.Consumer;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.items.BaseCurioItem;
import com.xlxyvergil.tcclib.registry.LibRarities;
import com.xlxyvergil.tcclib.util.LibTooltipValues;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * tooltip 链式构造器。
 *
 * <p>存在意义：旧工程里「13 条语句 / 9 条属性行、同一个 {@code damageReduction} 对 8 个属性名
 * 重复 8 次」的样板被复制了 175 次，任何一个格式改动都要改 175 处。这里把它塌成一次
 * {@link #modifierMulti(double, String, String...)} 调用。</p>
 *
 * <p><b>即时写入</b>：每个方法立刻往目标 list 里 append，所以 {@link #done()} 可以省略。</p>
 *
 * <pre>{@code
 * TooltipBuilder.of(stack, tooltip)
 *     .blank()
 *     .modifierMulti(reduction, "%.0f%%", reduction ? "attribute.name.armor" : ...)
 *     .line(Component.translatable("tcc.tooltip.something"))
 *     .rarity(LibRarities.RIFT_ID);
 * }</pre>
 *
 * <p><b>格式化一致性</b>：{@code modifier*} 全部委托 {@link BaseCurioItem#formatModifierTooltip}，
 * 输出的字节与旧实现完全相同（{@code attributeslib.modifier.plus}/{@code .take} 两个键，
 * 负数取绝对值），迁移后 tooltip 不会静默变样。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class TooltipBuilder {

    /** 属性行的默认颜色（旧工程 82 处 {@code .withStyle(ChatFormatting.GOLD)} 的多数派）。 */
    public static final ChatFormatting DEFAULT_MODIFIER_COLOR = ChatFormatting.GOLD;

    /** 小标题的默认颜色。 */
    public static final ChatFormatting DEFAULT_SECTION_COLOR = ChatFormatting.GRAY;

    private final ItemStack stack;
    private final List<Component> target;
    private boolean done;

    private TooltipBuilder(ItemStack stack, List<Component> target) {
        this.stack = stack;
        this.target = target;
    }

    /**
     * 开始构造。
     *
     * @param stack  正在渲染 tooltip 的物品（供内容模组做条件判断，可为 {@link ItemStack#EMPTY}）
     * @param target 目标行列表，通常是 {@code ItemTooltipEvent#getToolTip()}
     */
    public static TooltipBuilder of(ItemStack stack, List<Component> target) {
        return new TooltipBuilder(stack, target);
    }

    // ------------------------------------------------------------------ 基础行

    /** 一个空行（与旧实现同样是 {@code Component.literal("")}，保持行高一致）。 */
    public TooltipBuilder blank() {
        if (!isDone()) {
            target.add(Component.literal(""));
        }
        return this;
    }

    /** 原样追加一行；{@code null} 直接忽略（内容模组从 map 里取不到东西时不用自己判空）。 */
    public TooltipBuilder line(@Nullable Component line) {
        if (!isDone() && line != null) {
            target.add(line);
        }
        return this;
    }

    /** 便捷重载：追加一行翻译键。键不存在时渲染成键名本身，由调用方决定是否用 {@link #section} 的判重口径。 */
    public TooltipBuilder line(String langKey) {
        if (!isDone() && langKey != null && langExists(langKey)) {
            target.add(Component.translatable(langKey));
        }
        return this;
    }

    /** 一行金色文本（强制金色，调用方原有样式被覆盖在父层，参数段样式保留）。 */
    public TooltipBuilder gold(@Nullable Component line) {
        return gold(line, DEFAULT_MODIFIER_COLOR);
    }

    /** 一行指定颜色的文本。 */
    public TooltipBuilder gold(@Nullable Component line, ChatFormatting color) {
        if (!isDone() && line != null) {
            target.add(color == null ? line.copy() : line.copy().withStyle(color));
        }
        return this;
    }

    /** 便捷重载：金色翻译键行。 */
    public TooltipBuilder gold(String langKey) {
        if (!isDone() && langKey != null && langExists(langKey)) {
            target.add(Component.translatable(langKey).withStyle(DEFAULT_MODIFIER_COLOR));
        }
        return this;
    }

    /**
     * 小标题：先空一行，再输出标题。
     * 键不存在时<b>整段跳过</b>（连空行也不留），避免语言文件漏翻时 tooltip 里出现突兀的空隙。
     */
    public TooltipBuilder section(String langKey) {
        return section(langKey, DEFAULT_SECTION_COLOR);
    }

    /** 小标题（自定义颜色）。 */
    public TooltipBuilder section(String langKey, ChatFormatting color) {
        if (isDone() || langKey == null || !langExists(langKey)) {
            return this;
        }
        target.add(Component.literal(""));
        target.add(color == null ? Component.translatable(langKey)
                : Component.translatable(langKey).withStyle(color));
        return this;
    }

    /** 稀有度整行。未登记或缺语言键时什么都不加（安全回落，见 {@link LibRarities#line}). */
    public TooltipBuilder rarity(ResourceLocation rarityId) {
        if (!isDone() && rarityId != null) {
            target.addAll(LibRarities.lines(rarityId));
        }
        return this;
    }

    // ---------------------------------------------------------------- 属性行

    /**
     * 一条属性行（金色）。
     * 格式化与旧 {@code BaseCurioItem.formatModifierTooltip} 完全一致。
     *
     * @param value          数值；<b>正负号决定用 plus 还是 take 键</b>，负数会取绝对值
     * @param valueFormat    例如 {@code "%.0f%%"} / {@code "%.2f"}
     * @param attributeLangKey 属性描述键，通常是 {@code AttributeHelper.X.getDescriptionId()}
     */
    public TooltipBuilder modifier(double value, String valueFormat, String attributeLangKey) {
        return modifier(value, valueFormat, attributeLangKey, DEFAULT_MODIFIER_COLOR);
    }

    /** 一条属性行（指定颜色；传 {@code null} 表示不套颜色，保留 {@code attributeslib} 自带的样式）。 */
    public TooltipBuilder modifier(double value, String valueFormat, String attributeLangKey, @Nullable ChatFormatting color) {
        if (isDone() || valueFormat == null || attributeLangKey == null) {
            return this;
        }
        target.add(format(value, valueFormat, attributeLangKey, color));
        return this;
    }

    /**
     * 一次贴多行：同一个数值 + 同一个格式，对多个属性名重复。
     * 这就是旧样板「同一个 {@code damageReduction} 对 8 个属性名重复 8 次」的塌陷形态。
     */
    public TooltipBuilder modifierMulti(double value, String valueFormat, String... attributeLangKeys) {
        return modifierMulti(value, valueFormat, DEFAULT_MODIFIER_COLOR, attributeLangKeys);
    }

    /** 一次贴多行（指定颜色）。 */
    public TooltipBuilder modifierMulti(double value, String valueFormat, @Nullable ChatFormatting color, String... attributeLangKeys) {
        if (isDone() || attributeLangKeys == null || valueFormat == null) {
            return this;
        }
        for (String key : attributeLangKeys) {
            if (key != null) {
                target.add(format(value, valueFormat, key, color));
            }
        }
        return this;
    }

    /**
     * 百分比属性行。
     *
     * <p><b>入参是比率</b>：{@code 0.25} 表示 25%，内部先乘 100 再交给 {@link #modifier}。
     * 如果你的值本来就是「已经乘过 100 的百分数」，请直接用 {@link #modifier}，否则会变成 2500%。</p>
     */
    public TooltipBuilder modifierPercent(double value, String valueFormat, String attributeLangKey) {
        return modifier(value * 100.0D, valueFormat, attributeLangKey);
    }

    /** 百分比属性行（指定颜色）。 */
    public TooltipBuilder modifierPercent(double value, String valueFormat, String attributeLangKey, @Nullable ChatFormatting color) {
        return modifier(value * 100.0D, valueFormat, attributeLangKey, color);
    }

    // ------------------------------------------------------------- 声明式描述

    /**
     * 按声明式描述产出属性行：数值从 {@link LibTooltipValues} 按 {@link ModifierLine#configField()}
     * 取，同一行对多个属性名重复。
     *
     * <p>未登记的配置项<b>整行跳过</b>（内容模组没初始化完成时不会输出 0 值行）。</p>
     */
    public TooltipBuilder modifierLine(ModifierLine line) {
        if (isDone() || line == null) {
            return this;
        }
        if (!LibTooltipValues.isRegistered(line.configField())) {
            return this;
        }
        double value = LibTooltipValues.getOrDefault(line.configField(), 0.0D);
        return modifierMulti(value, line.valueFormat(), line.attributeIds().toArray(new String[0]));
    }

    /** 按声明式描述产出属性行，数值由调用方给定（同时忽略 {@code configField} 的登记要求）。 */
    public TooltipBuilder modifierLine(ModifierLine line, double value) {
        if (isDone() || line == null) {
            return this;
        }
        return modifierMulti(value, line.valueFormat(), line.attributeIds().toArray(new String[0]));
    }

    /** 让实现 {@link ModifierTooltipProvider} 的内容模组一次性贴出自己全部属性行。 */
    public TooltipBuilder provider(@Nullable ModifierTooltipProvider provider) {
        if (isDone() || provider == null) {
            return this;
        }
        List<ModifierLine> lines = provider.modifierLines();
        if (lines != null) {
            for (ModifierLine line : lines) {
                modifierLine(line);
            }
        }
        return this;
    }

    // ---------------------------------------------------------------- 条件分支

    /** 条件成立才执行分支；{@code branch} 为 {@code null} 时等价于空操作。 */
    public TooltipBuilder onlyIf(boolean condition, Consumer<TooltipBuilder> branch) {
        if (!isDone() && condition && branch != null) {
            branch.accept(this);
        }
        return this;
    }

    // -------------------------------------------------------------------- 收尾

    // TODO(P1d): SPLIT-PLAN §7.8 列的 `conflicts(...)`（属性冲突段）尚未实现。目前「哪两条属性互斥」
    //  只存在于内容模组的规则表里，本库没有通用的冲突 DSL；硬猜一个签名会把内容语义漏进基座。
    //  P2 迁移时若确实需要，按「内容模组传 List<String> 冲突描述键」的形式补上。

    /** 收尾。返回目标列表（同一个引用），可省略不调。调用后本 builder 变只读。 */
    public List<Component> done() {
        this.done = true;
        return target;
    }

    /** 当前是否已 {@link #done()}。 */
    public boolean isDone() {
        return done;
    }

    /** 本次构造关联的物品，用于内容模组做条件判断。 */
    public ItemStack stack() {
        return stack;
    }

    /** 目标行列表（构造过程中可读取已有行）。 */
    public List<Component> target() {
        return target;
    }

    // ------------------------------------------------------------------ 内部

    /** 唯一出口：保证所有 modifier* 的格式与旧实现逐字节一致。 */
    private static Component format(double value, String valueFormat, String attributeLangKey, @Nullable ChatFormatting color) {
        MutableComponent base = BaseCurioItem.formatModifierTooltip(value, valueFormat, Component.translatable(attributeLangKey));
        return color == null ? base : base.withStyle(color);
    }

    /** 语言键是否已加载（缺键时不输出原始键名）。 */
    private static boolean langExists(String langKey) {
        return net.minecraft.locale.Language.getInstance().has(langKey);
    }

    // ------------------------------------------------------------- 声明式类型

    /**
     * 一行属性行的声明式描述。
     *
     * @param configField  {@link LibTooltipValues} 登记的配置字段名
     * @param valueFormat  格式化串，例如 {@code "%.0f%%"}
     * @param attributeIds 属性描述键列表（{@code AttributeHelper.X.getDescriptionId()}）
     */
    public record ModifierLine(String configField, String valueFormat, List<String> attributeIds) {

        public ModifierLine {
            attributeIds = attributeIds == null ? List.of() : List.copyOf(attributeIds);
        }

        /** 便捷构造：{@code ModifierLine.of("damageReduction", "%.0f%%", key1, key2, ...)}。 */
        public static ModifierLine of(String configField, String valueFormat, String... attributeIds) {
            return new ModifierLine(configField, valueFormat, attributeIds == null ? List.of() : List.of(attributeIds));
        }
    }

    /** 内容模组实现它即可让自己的属性行自动产出（配合 {@link #provider(ModifierTooltipProvider)}）。 */
    public interface ModifierTooltipProvider {

        /** 本物品要输出的属性行描述；返回 {@code null} 或空列表表示没有。 */
        List<ModifierLine> modifierLines();
    }
}
