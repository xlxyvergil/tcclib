package com.xlxyvergil.tcclib.fusion;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

import javax.annotation.Nullable;

/**
 * 轻量级不可变快照，封装融合等级、稀有度与该栈实际生效的封顶等级/EBC；
 * 用 from(ItemStack) 从道具 NBT 与 {@code WeaponModRegistry} 等级规则读取生成，写入仍走 FusionUpgradeUtil.setLevel。
 */
public record FusionData(int level, @Nullable Rarity rarity, int maxLevel, int ebc) {

    /** 兼容旧调用：按稀有度默认口径解析封顶等级与 EBC（不读取物品级自定义规则）。 */
    public FusionData(int level, @Nullable Rarity rarity) {
        this(level, rarity, FusionUpgradeUtil.getMaxLevel(rarity), FusionUpgradeUtil.getEBC(rarity));
    }

    /** 从道具读取当前融合等级与稀有度；道具为空时返回 level=0 / rarity=null。 */
    public static FusionData from(ItemStack stack) {
        if (stack.isEmpty()) return new FusionData(0, null, 0, 0);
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
}
