package com.xlxyvergil.xlvlib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 镀层液压准心·叠层：击杀叠加的暴击率。 */
public class GildedHydraulicCrosshairKillEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.033D;

    /** 修饰符 UUID：保持固定不变，否则存档里已存在的同名修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "410756c5-8d3b-4bcf-ab77-9bc3728175a2";

    public GildedHydraulicCrosshairKillEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFFCC44);
    }
}
