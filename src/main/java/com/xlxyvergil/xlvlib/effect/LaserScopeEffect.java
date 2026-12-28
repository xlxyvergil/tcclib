package com.xlxyvergil.xlvlib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 雷射瞄具：暴击率提升。 */
public class LaserScopeEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.13D;

    /** 修饰符 UUID：保持固定不变，否则存档里已存在的同名修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "b9fb5573-bd2f-4c82-98e4-8eeb2b6b6169";

    public LaserScopeEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFF8844);
    }
}
