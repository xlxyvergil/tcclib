package com.xlxyvergil.xlvlib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 镀层氩晶瞄具：暴击率提升（比 {@link ArgonScopeEffect} 低一档）。 */
public class GildedArgonScopeEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.11D;

    /** 修饰符 UUID：保持固定不变，否则存档里已存在的同名修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "cf77490e-6c8f-41b6-b363-3faa0a08474c";

    public GildedArgonScopeEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFFCC66);
    }
}
