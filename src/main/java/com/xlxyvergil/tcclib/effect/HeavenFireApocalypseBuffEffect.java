package com.xlxyvergil.tcclib.effect;

import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.tcclib.util.LibEffectValues;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * 天火强化：枪械伤害提升。
 *
 * <p>每级按 {@link AttributeModifier.Operation#MULTIPLY_BASE} 加到 {@code BULLET_GUNDAMAGE}。
 * 旧实现直接引用 TAA 的 {@code EntityAttributeRegistry.BULLET_GUNDAMAGE}，迁入本库后统一走
 * {@link AttributeHelper#BULLET_GUNDAMAGE}（同一个属性实例，只是取用入口收敛）。
 * 数值不烘焙进实例：只留 {@link #DEFAULT_VALUE_PER_LEVEL} 作基线，施加时从
 * {@link LibEffectValues#value(String)} 读；UUID 沿用旧工程 tcc 的取值。</p>
 */
public class HeavenFireApocalypseBuffEffect extends MobEffect {

    /** 每级数值的编译期默认值（存档与平衡基线）；配置缺失或客户端未同步时回落到它。 */
    public static final double DEFAULT_VALUE_PER_LEVEL = 0.5D;

    /** 修饰符 UUID：必须与旧工程一致，否则存档里的旧修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "ba764054-9ad7-493e-b1bd-a6def116012d";

    public HeavenFireApocalypseBuffEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFF5555);
    }

    @Override
    public void addAttributeModifiers(LivingEntity entity, AttributeMap attributeMap, int amplifier) {
        LibEffectValues.applyModifier(entity, attributeMap, AttributeHelper.BULLET_GUNDAMAGE, MODIFIER_UUID,
            this::getDescriptionId, LibEffectValues.KEY_HEAVEN_FIRE_APOCALYPSE_BUFF, amplifier);
    }

    @Override
    public void removeAttributeModifiers(LivingEntity entity, AttributeMap attributeMap, int amplifier) {
        LibEffectValues.removeModifier(attributeMap, AttributeHelper.BULLET_GUNDAMAGE, MODIFIER_UUID);
    }
}
