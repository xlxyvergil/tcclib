package com.xlxyvergil.xlvlib.modding;

/**
 * 标记由 Lib 统一追加通用 tooltip 行的道具（包括普通材料、消耗品、工具与方块物品）。
 *
 * <p>Lib 会按声明逐行渲染：稀有度与名称颜色、等级（仅声明了 {@code maxLevel}）、
 * 极性/基础容量（仅声明了 {@code xlvlib_modding}）、槽位/限定（仅有变体定义时）、
 * 可出售价值（仅可分解或内融容器）。未声明的行不会显示，物品自身说明仍由
 * {@code appendHoverText} 提供。实现本接口的道具必须声明稀有度（{@code Item.Properties#rarity}）。</p>
 */
public interface LibTooltipItem {
}
