package com.xlxyvergil.tcclib.effect;

import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.tcclib.util.LibEffectValues;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * 破片射击：暴击伤害提升。
 *
 * <p>每级按 {@link AttributeModifier.Operation#MULTIPLY_BASE} 加到 {@code CRIT_DAMAGE}。
 * 数值不烘焙进实例：注册期读不到配置，所以这里只留 {@link #DEFAULT_VALUE_PER_LEVEL} 作基线，
 * 实际数值在施加时从 {@link LibEffectValues#value(String)} 读（两端同源：客户端登录后配置会被服务端整份覆盖）。
 * 修饰符 UUID 沿用旧工程 tcc 的取值。</p>
 */
public class FragmentShotEffect extends MobEffect {

    /** 每级数值的编译期默认值（存档与平衡基线）；配置缺失或客户端未同步时回落到它。 */
    public static final double DEFAULT_VALUE_PER_LEVEL = 0.11D;

    /** 修饰符 UUID：必须与旧工程一致，否则存档里的旧修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "05ef1a76-86f4-492f-adc0-3d78e54e52fd";

    public FragmentShotEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFF6644);
    }

    @Override
    public void addAttributeModifiers(LivingEntity entity, AttributeMap attributeMap, int amplifier) {
        LibEffectValues.applyModifier(entity, attributeMap, AttributeHelper.CRIT_DAMAGE, MODIFIER_UUID,
            this::getDescriptionId, LibEffectValues.KEY_FRAGMENT_SHOT, amplifier);
    }

    @Override
    public void removeAttributeModifiers(LivingEntity entity, AttributeMap attributeMap, int amplifier) {
        LibEffectValues.removeModifier(attributeMap, AttributeHelper.CRIT_DAMAGE, MODIFIER_UUID);
    }
}
