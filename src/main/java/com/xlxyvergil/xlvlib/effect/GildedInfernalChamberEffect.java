package com.xlxyvergil.xlvlib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 镀层地狱弹膛：弹丸数量提升。 */
public class GildedInfernalChamberEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.025D;

    /** 修饰符 UUID：保持固定不变，否则存档里已存在的同名修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "d64182ae-c6b7-43b3-a451-f6844b197823";

    public GildedInfernalChamberEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x44AAFF);
    }
}
