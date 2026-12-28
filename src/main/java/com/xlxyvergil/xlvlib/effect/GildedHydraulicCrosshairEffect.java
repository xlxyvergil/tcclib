package com.xlxyvergil.xlvlib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 镀层液压准心：暴击率提升（比 {@link HydraulicCrosshairEffect} 低一档）。 */
public class GildedHydraulicCrosshairEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.11D;

    /** 修饰符 UUID：保持固定不变，否则存档里已存在的同名修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "2a51f151-cd51-4617-8192-af104611e7aa";

    public GildedHydraulicCrosshairEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFFBB66);
    }
}
