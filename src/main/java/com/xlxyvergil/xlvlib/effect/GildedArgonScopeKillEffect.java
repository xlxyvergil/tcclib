package com.xlxyvergil.xlvlib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 镀层氩晶瞄具·叠层：击杀叠加的暴击率。 */
public class GildedArgonScopeKillEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.033D;

    /** 修饰符 UUID：保持固定不变，否则存档里已存在的同名修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "3da691c2-0f73-48cc-938a-d8c9152ed1ee";

    public GildedArgonScopeKillEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFFBB44);
    }
}
