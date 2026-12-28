package com.xlxyvergil.xlvlib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 破片射击：暴击伤害提升。 */
public class FragmentShotEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.11D;

    /** 修饰符 UUID：保持固定不变，否则存档里已存在的同名修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "05ef1a76-86f4-492f-adc0-3d78e54e52fd";

    public FragmentShotEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFF6644);
    }
}
