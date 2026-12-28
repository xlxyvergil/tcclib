package com.xlxyvergil.xlvlib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 尖刃弹头：暴击伤害提升。 */
public class SharpBulletEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.13D;

    /** 修饰符 UUID：保持固定不变，否则存档里已存在的同名修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "7de1fac5-2f2f-4462-b6b2-1ab5d1b88194";

    public SharpBulletEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFF6644);
    }
}
