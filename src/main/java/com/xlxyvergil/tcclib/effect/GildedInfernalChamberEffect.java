package com.xlxyvergil.tcclib.effect;

import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.tcclib.util.LibEffectValues;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * 镀层地狱弹膛：弹丸数量提升。
 *
 * <p>每级按 {@link AttributeModifier.Operation#MULTIPLY_BASE} 加到 {@code BULLET_COUNT}。
 * 数值不烘焙进实例：只留 {@link #DEFAULT_VALUE_PER_LEVEL} 作基线，施加时从
 * {@link LibEffectValues#value(String)} 读；UUID 沿用旧工程 tcc 的取值。</p>
 */
public class GildedInfernalChamberEffect extends MobEffect {

    /** 每级数值的编译期默认值（存档与平衡基线）；配置缺失或客户端未同步时回落到它。 */
    public static final double DEFAULT_VALUE_PER_LEVEL = 0.025D;

    /** 修饰符 UUID：必须与旧工程一致，否则存档里的旧修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "d64182ae-c6b7-43b3-a451-f6844b197823";

    public GildedInfernalChamberEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x44AAFF);
    }

    @Override
    public void addAttributeModifiers(LivingEntity entity, AttributeMap attributeMap, int amplifier) {
        LibEffectValues.applyModifier(entity, attributeMap, AttributeHelper.BULLET_COUNT, MODIFIER_UUID,
            this::getDescriptionId, LibEffectValues.KEY_GILDED_INFERNAL_CHAMBER, amplifier);
    }

    @Override
    public void removeAttributeModifiers(LivingEntity entity, AttributeMap attributeMap, int amplifier) {
        LibEffectValues.removeModifier(attributeMap, AttributeHelper.BULLET_COUNT, MODIFIER_UUID);
    }
}
