package com.xlxyvergil.xlvlib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 镀层弹头扩散：弹丸数量提升。 */
public class GildedBulletSpreadEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.025D;

    /** 修饰符 UUID：保持固定不变，否则存档里已存在的同名修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "78e5804f-3c3c-4563-a6e9-589d540f52ee";

    public GildedBulletSpreadEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x44AAFF);
    }
}
