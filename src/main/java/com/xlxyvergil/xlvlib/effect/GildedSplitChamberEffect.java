package com.xlxyvergil.xlvlib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 镀层分裂膛室：弹丸数量提升。 */
public class GildedSplitChamberEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.025D;

    /** 修饰符 UUID：保持固定不变，否则存档里已存在的同名修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "0f372759-929e-4699-b253-dc73336e8a01";

    public GildedSplitChamberEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x44AAFF);
    }
}
