package com.xlxyvergil.xlvlib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 尖锐子弹：暴击伤害提升。 */
public class SharpAmmoEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.08D;

    /** 修饰符 UUID：保持固定不变，否则存档里已存在的同名修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "7ebabc7f-2ccd-4217-8602-ea39b9263673";

    public SharpAmmoEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFF6644);
    }
}
