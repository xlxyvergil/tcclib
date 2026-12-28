package com.xlxyvergil.xlvlib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 液压准心：暴击率提升。 */
public class HydraulicCrosshairEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.15D;

    /** 修饰符 UUID：保持固定不变，否则存档里已存在的同名修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "f32f9e0d-9078-4da4-985b-c3ac3636b349";

    public HydraulicCrosshairEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFF9944);
    }
}
