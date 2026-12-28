package com.xlxyvergil.xlvlib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 氩晶瞄具：暴击率提升。 */
public class ArgonScopeEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.15D;

    /** 修饰符 UUID：保持固定不变，否则存档里已存在的同名修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "a46002d7-028e-4b39-b90c-c7f949aee441";

    public ArgonScopeEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFFAA44);
    }
}
