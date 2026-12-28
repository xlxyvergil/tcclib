package com.xlxyvergil.xlvlib.modding;

import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlots;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;

/**
 * XLCC 改装容量的唯一公式与纯函数汇总（客户端显示与服务端结算共用同一份）。
 *
 * <p>核心公式（{@code L} 为卡牌内部及显示使用的 0-based 等级 0..12；容量成长档位
 * {@code R = L + 1}，即 0 级按第 1 档计）：</p>
 * <pre>
 * base = capacityCost + (R - 1) * capacityPerLevel = capacityCost + L * capacityPerLevel
 * 计入容量的槽组（xlvlib:normal / xlcc:special）且卡为合法 XLCC 元数据：
 *   槽或卡为 none      : actual = base（NEUTRAL）
 *   两者同极性（均有效）: actual = ceil(base * 0.50) = base - floor(base / 2)（MATCHED）
 *   两者异极性（均有效）: actual = ceil(base * 1.25) = (base * 5 + 3) / 4（MISMATCHED）
 * xlcc:arcane 槽 / 未知槽组 : actual = 0（EXEMPT），不参与匹配增减
 * 非 XLCC 卡（豁免）        : actual = 0（EXEMPT）
 * XLCC 卡元数据缺失/非法     : actual = 0（INVALID，仅供诊断）；校验器 fail-closed
 * 上限 capacity = catalyzed ? 60 : 30；used = Σ 全部计入槽位 actual（实时计算，永不存盘）
 * </pre>
 *
 * <p>溢出安全：全部用 {@code long} 计算并饱和到 {@link #MAX_COST}（999_999），
 * 非法/负数/极端输入不会溢出为负或抛异常。默认数据最大 19，理论元数据上界 220/张，远低于饱和值。</p>
 */
public final class ModdingCapacity {

    /** 未催化武器的固定容量上限。 */
    public static final long BASE_CAPACITY = 30L;
    /** 已永久催化武器的固定容量上限。 */
    public static final long CATALYZED_CAPACITY = 60L;
    /** 成本显示饱和上限（任何 base/actual/used 都不会超过它）。 */
    public static final long MAX_COST = 999_999L;
    /** 同极性实付百分比（向上取整）。 */
    public static final int SAME_POLARITY_PERCENT = 50;
    /** 异极性实付百分比（向上取整，不四舍五入）。 */
    public static final int OPPOSITE_POLARITY_PERCENT = 125;

    /** 匹配类型。 */
    public enum MatchKind {
        /** 卡与槽均为有效极性且相同：实付 ceil(base × 50%)。 */
        MATCHED,
        /** 卡与槽均为有效极性且不同：实付 ceil(base × 125%)。 */
        MISMATCHED,
        /** 槽为空极性或卡为无极性：实付原价。 */
        NEUTRAL,
        /** 不计入：非 XLCC 豁免卡、赋能槽、未知槽组或空槽；actual 恒为 0。 */
        EXEMPT,
        /** XLCC 卡元数据缺失/非法：actual 记 0 仅供诊断，校验 fail-closed。 */
        INVALID
    }

    /**
     * 单个槽位的报价。
     *
     * @param base   基础容量消耗（饱和到 0..{@link #MAX_COST}）
     * @param actual 实际计入值（饱和到 0..{@link #MAX_COST}）
     * @param kind   匹配/豁免/非法类型
     */
    public record SlotQuote(long base, long actual, MatchKind kind) {

        /** 空槽 / 非 XLCC 豁免卡 / 不计费槽的零报价。 */
        public static final SlotQuote EMPTY = new SlotQuote(0L, 0L, MatchKind.EXEMPT);
        /** 元数据非法的 XLCC 卡的诊断报价。 */
        public static final SlotQuote INVALID = new SlotQuote(0L, 0L, MatchKind.INVALID);

        public SlotQuote {
            base = clampCost(base);
            actual = clampCost(actual);
            if (kind == null) {
                kind = MatchKind.INVALID;
                base = 0L;
                actual = 0L;
            }
            if (kind == MatchKind.EXEMPT || kind == MatchKind.INVALID) {
                actual = 0L;
            }
        }

        /** 是否计入容量（MATCHED / MISMATCHED / NEUTRAL）。 */
        public boolean countsTowardCapacity() {
            return this.kind == MatchKind.MATCHED || this.kind == MatchKind.MISMATCHED
                    || this.kind == MatchKind.NEUTRAL;
        }

        public boolean isMatched() {
            return this.kind == MatchKind.MATCHED;
        }

        public boolean isMismatched() {
            return this.kind == MatchKind.MISMATCHED;
        }

        public boolean isNeutral() {
            return this.kind == MatchKind.NEUTRAL;
        }

        public boolean isExempt() {
            return this.kind == MatchKind.EXEMPT;
        }

        public boolean isInvalid() {
            return this.kind == MatchKind.INVALID;
        }
    }

    /**
     * 一把武器当前安装视图的容量汇总。
     *
     * @param used          已用容量（所有计入槽位 actual 之和，饱和加法）
     * @param capacity      上限（30 或 60）
     * @param catalyzed     是否已催化
     * @param overCapacity  {@code used > capacity}
     * @param quotes        按全局 ordinal 排列的逐槽报价（长度 = 当前改装位总数；访问器返回副本）
     * @param hasInvalidMetadata 是否存在元数据缺失/非法的已有 XLCC 卡（已知槽组内）
     * @param stateValid    武器 XLCC 状态是否合法（损坏态为 false）
     */
    public record Summary(long used, long capacity, boolean catalyzed, boolean overCapacity,
                          SlotQuote[] quotes, boolean hasInvalidMetadata, boolean stateValid) {

        public Summary {
            quotes = quotes == null ? new SlotQuote[0] : quotes.clone();
            for (int i = 0; i < quotes.length; i++) {
                if (quotes[i] == null) {
                    quotes[i] = SlotQuote.EMPTY;
                }
            }
        }

        /** 逐槽报价的防御性副本。 */
        @Override
        public SlotQuote[] quotes() {
            return this.quotes.clone();
        }

        /** 第 {@code ordinal} 个改装位的报价；越界返回零豁免报价。 */
        public SlotQuote quote(int ordinal) {
            return ordinal >= 0 && ordinal < this.quotes.length ? this.quotes[ordinal] : SlotQuote.EMPTY;
        }

        /** 改装位总数。 */
        public int slotCount() {
            return this.quotes.length;
        }

        /** 剩余容量（可能为负，表示超出上限多少）。 */
        public long remaining() {
            return this.capacity - this.used;
        }
    }

    private ModdingCapacity() {
    }

    // ------------------------------------------------------------------ 纯函数公式

    /** 未催化 30 / 已催化 60。 */
    public static long capacityFor(boolean catalyzed) {
        return catalyzed ? ModdingRules.catalyzedCapacity() : ModdingRules.baseCapacity();
    }

    /** 该槽组是否计入容量（按 {@link ModdingRules} 配置的角色槽组）。 */
    public static boolean isCountedGroup(@Nullable ResourceLocation groupId) {
        return ModdingSlots.isCountedGroup(groupId);
    }

    /** 把任意 long 饱和/夹紧到 {@code [0, MAX_COST]}；负数按 0。 */
    public static long clampCost(long value) {
        if (value <= 0L) {
            return 0L;
        }
        return Math.min(value, MAX_COST);
    }

    /** 饱和加法：两个非负成本相加，溢出或超上限都夹到 {@link #MAX_COST}。 */
    public static long saturatedAdd(long left, long right) {
        long a = clampCost(left);
        long b = clampCost(right);
        return a > MAX_COST - b ? MAX_COST : a + b;
    }

    /**
 * 基础容量消耗：{@code capacityCost + (R - 1) * capacityPerLevel}，{@code R = 内部等级 + 1}
 * （卡牌显示仍为 0..12 级，容量成长把 0 级当作第 1 档）。
     *
     * <p>显示等级 &lt; 1（例如配置关闭等级或未启用偏移）时按 0 级增量处理（不扣减）；用 long 乘法前先做
     * 溢出判定，结果饱和到 {@link #MAX_COST}。{@code meta == null} 返回 0。</p>
     */
    public static long baseCost(@Nullable ModdingMetadata meta, int capacityRank) {
        if (meta == null) {
            return 0L;
        }
        long perLevel = meta.capacityPerLevel();
        long levels = Math.max(0L, (long) capacityRank - 1L);
        long extra;
        if (perLevel <= 0L || levels == 0L) {
            extra = 0L;
        } else if (levels > MAX_COST / perLevel) {
            extra = MAX_COST;
        } else {
            extra = levels * perLevel;
        }
        return clampCost((long) meta.capacityCost() + extra);
    }

    /**
     * 从真实卡栈读取内部等级（唯一入口 {@link FusionData#from(ItemStack)}），
     * 按容量档位 {@code 内部等级 + 1} 计算基础消耗。
     * {@code meta} 或卡栈为空时返回 0。
     */
    public static long baseCost(@Nullable ModdingMetadata meta, @Nullable ItemStack card) {
        if (meta == null || card == null || card.isEmpty()) {
            return 0L;
        }
        return baseCost(meta, Math.max(0, FusionData.from(card).level()) + 1);
    }

    /**
     * 对已算出的基础消耗报价（纯函数，无世界/注册表依赖）。
     *
     * @param base          基础消耗；负数/越界饱和到 0..{@link #MAX_COST}
     * @param cardPolarity  卡极性（{@code null} 视为 none）
     * @param slotPolarity  槽极性（{@code null} 视为 none）
     * @param participates  该槽是否计入容量（仅 normal / special 为 true；arcane / 未知组 / 非 XLCC 为 false）
     * @return base 为夹紧后的基础值；EXEMPT/INVALID 时 actual=0；MATCHED/NEUTRAL/MISMATCHED 时 actual 为实付（均饱和）
     */
    public static SlotQuote quote(long base, @Nullable ModdingPolarity cardPolarity,
                                  @Nullable ModdingPolarity slotPolarity, boolean participates) {
        long normalizedBase = clampCost(base);
        ModdingPolarity card = cardPolarity == null ? ModdingPolarity.NONE : cardPolarity;
        ModdingPolarity slot = slotPolarity == null ? ModdingPolarity.NONE : slotPolarity;
        if (!participates) {
            return new SlotQuote(normalizedBase, 0L, MatchKind.EXEMPT);
        }
        if (card.isNone() || slot.isNone()) {
            return new SlotQuote(normalizedBase, normalizedBase, MatchKind.NEUTRAL);
        }
        if (card == slot) {
            // ceil(base * 0.5)：base - floor(base / 2)，对非负 long 无溢出
            long actual = normalizedBase - normalizedBase / 2L;
            return new SlotQuote(normalizedBase, clampCost(actual), MatchKind.MATCHED);
        }
        // ceil(base * 1.25) = (base * 5 + 3) / 4 的整数除法；normalizedBase <= 999_999，long 乘法绝不溢出
        long actual = (normalizedBase * 5L + 3L) / 4L;
        return new SlotQuote(normalizedBase, clampCost(actual), MatchKind.MISMATCHED);
    }

    /**
     * 元数据 + 显示等级 + 槽极性的便捷报价：{@code meta == null}（元数据非法/缺失）返回
     * {@link SlotQuote#INVALID}；其余委托 {@link #quote(long, ModdingPolarity, ModdingPolarity, boolean)}。
     */
    public static SlotQuote quote(@Nullable ModdingMetadata meta, int capacityRank,
                                  @Nullable ModdingPolarity slotPolarity, boolean participates) {
        if (meta == null) {
            return SlotQuote.INVALID;
        }
        return quote(baseCost(meta, capacityRank), meta.polarity(), slotPolarity, participates);
    }

    // ------------------------------------------------------------------ 实时汇总

    /** 实时汇总武器当前安装视图（数组可为 null/短于总格数，缺失视为空槽）。只读，不改任何 NBT。 */
    public static Summary summarize(@Nullable ItemStack weapon, @Nullable ItemStack[] installedView) {
        int count = WeaponModSlots.totalSlots();
        WeaponModdingState state = ModdingStateNbt.read(weapon);
        boolean stateValid = state.isValid();
        SlotQuote[] quotes = new SlotQuote[count];
        Arrays.fill(quotes, SlotQuote.EMPTY);
        long used = 0L;
        boolean hasInvalidMetadata = false;
        for (int ordinal = 0; ordinal < count; ordinal++) {
            ItemStack card = installedView != null && ordinal < installedView.length ? installedView[ordinal] : null;
            if (card == null || card.isEmpty()) {
                continue;
            }
            WeaponModSlotGroup group = WeaponModSlots.groupOfOrdinal(ordinal);
            if (group == null) {
                continue;
            }
            ResourceLocation groupId = group.id();
            int groupIndex = ModdingSlots.groupIndex(groupId);
            boolean knownGroup = groupIndex >= 0;
            ModdingMetadataResolver.Resolution resolution = ModdingMetadataResolver.resolve(card);
            if (resolution.isMissingMetadata()) {
                if (knownGroup) {
                    quotes[ordinal] = SlotQuote.INVALID;
                    hasInvalidMetadata = true;
                }
                continue;
            }
            if (!resolution.isValid()) {
                // 非 XLCC 卡：豁免，actual 0，角标不显示
                continue;
            }
            ModdingMetadata meta = resolution.metadata();
            if (meta == null) {
                // 防御：Resolution 保证 VALID 时非 null；万一为空按非法处理
                if (knownGroup) {
                    quotes[ordinal] = SlotQuote.INVALID;
                    hasInvalidMetadata = true;
                }
                continue;
            }
                int capacityRank = Math.max(0, FusionData.from(card).level()) + 1;
                long base = baseCost(meta, capacityRank);
            boolean participates = knownGroup && ModdingSlots.isCountedGroup(groupId);
            ModdingPolarity slotPolarity = knownGroup
                    ? state.polarity(groupIndex, WeaponModSlots.indexInGroup(ordinal))
                    : ModdingPolarity.NONE;
            SlotQuote quote = quote(base, meta.polarity(), slotPolarity, participates);
            quotes[ordinal] = quote;
            if (participates) {
                used = saturatedAdd(used, quote.actual());
            }
        }
        long capacity = capacityFor(state.isCatalyzed());
        return new Summary(used, capacity, state.isCatalyzed(), used > capacity, quotes, hasInvalidMetadata, stateValid);
    }

    /** {@link #summarize(ItemStack, ItemStack[])} 的 List 重载（例如 XLVLib 安装上下文的只读槽快照）。 */
    public static Summary summarize(@Nullable ItemStack weapon, @Nullable List<ItemStack> installedView) {
        if (installedView == null) {
            return summarize(weapon, (ItemStack[]) null);
        }
        return summarize(weapon, installedView.toArray(new ItemStack[0]));
    }
}
