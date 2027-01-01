package com.xlxyvergil.xlvlib.modding;

import net.minecraft.world.item.Item;

/** 接入 Lib 统一 tooltip 的普通物品基类。 */
public class LibItem extends Item implements LibTooltipItem {
    public LibItem(Properties properties) {
        super(properties);
    }
}
