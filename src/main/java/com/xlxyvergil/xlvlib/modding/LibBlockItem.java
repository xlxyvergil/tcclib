package com.xlxyvergil.xlvlib.modding;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;

/** 接入 Lib 统一 tooltip 的方块物品基类。 */
public class LibBlockItem extends BlockItem implements LibTooltipItem {
    public LibBlockItem(Block block, Properties properties) {
        super(block, properties);
    }
}
