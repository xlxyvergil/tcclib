package com.xlxyvergil.tcclib.fusion;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

import javax.annotation.Nullable;

/**
 * 轻量级不可变快照，封装融合等级、稀有度与该栈实际生效的封顶等级/EBC；
 * 用 from(ItemStack) 从道具 NBT 与当前变体定义 JSON 的 {@code maxLevel} 读取生成，写入仍走 FusionUpgradeUtil.setLevel。
 */
public record FusionData(int level, @Nullable Rarity rarity, int maxLevel, int ebc) {

    /** 兼容旧调用：不读取变体定义，maxLevel 为 0（没有等级系统）；EBC 仍按稀有度口径。 */
    public FusionData(int level, @Nullable Rarity rarity) {
        this(level, rarity, 0, FusionUpgradeUtil.getEBC(rarity));
    }

    /**
     * 从道具读取当前融合等级、稀有度、封顶等级与 EBC；封顶等级唯一来自当前变体定义 JSON 的 maxLevel，
     * 无定义/缺省/非法 → maxLevel=0（没有等级系统）。道具为空时返回 level=0 / rarity=null。
     */
    public static FusionData from(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return new FusionData(0, null, 0, 0);
        return new FusionData(
                FusionUpgradeUtil.getLevel(stack),
                stack.getItem().getRarity(stack),
                FusionUpgradeUtil.getMaxLevel(stack),
                FusionUpgradeUtil.getEBC(stack)
        );
    }

    /** 是否可升级（封顶等级 > 0）。 */
    public boolean isUpgradeable() {
        return maxLevel() > 0;
    }

    /** 按 0 级基础 Config 值换算当前等级实际值，等价于 FusionUpgradeUtil.getActualValue(double, int, Rarity)。 */
    public double getActualValue(double baseValue) {
        return FusionUpgradeUtil.getActualValue(baseValue, level, rarity);
    }

    // ------------------------------------------------------------------ 显示层换算（纯呈现，不改内部值）

    /** 当前显示偏移（来自 {@link EngineSettings#displayRankOffset()}，默认 0）。 */
    public int displayOffset() {
        return EngineSettings.displayRankOffset();
    }

    /** 显示等级 = 内部等级 + 显示偏移。内部 0 在偏移 1 时显示为 1；record 组件 {@link #level()} 不变。 */
    public int displayLevel() {
        return this.level + this.displayOffset();
    }

    /** 显示等级上限：不可升级（{@code maxLevel <= 0}）仍为 0，否则 {@code maxLevel + 偏移}。 */
    public int displayMaxLevel() {
        int max = this.maxLevel;
        return max > 0 ? (int) Math.min(Integer.MAX_VALUE, (long) max + this.displayOffset()) : 0;
    }

    /** 把界面上的显示等级换回内部 0-based 等级（{@code display - 偏移}），不夹紧，夹紧由调用方负责。 */
    public int toInternalLevel(int displayLevel) {
        return displayLevel - this.displayOffset();
    }
}
