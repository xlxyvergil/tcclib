package com.xlxyvergil.tcclib.effect;

import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.tcclib.util.LibEffectValues;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * 氩晶瞄具：暴击率提升。
 *
 * <p>每级按 {@link AttributeModifier.Operation#MULTIPLY_BASE} 加到 {@code CRIT_CHANCE}。
 * 数值<b>不烘焙进实例</b>：注册期读不到配置，所以这里只留 {@link #DEFAULT_VALUE_PER_LEVEL} 作基线，
 * 实际数值在施加时从 {@link LibEffectValues#value(String)} 读（两端同源：客户端登录后配置会被服务端整份覆盖），
 * 因此改配置后新施加的效果立即生效，不必重启。</p>
 *
 * <p>修饰符 UUID 沿用旧工程 tcc 的取值，保证已存档实体上的叠加结果不变——改了它，存档里的旧修饰符
 * 就不会被替换，而是和新修饰符叠加成双份。属性常量统一走本库 {@link AttributeHelper}，
 * 不再直接引用 taa / fusedcrit 的注册表类。</p>
 */
public class ArgonScopeEffect extends MobEffect {

    /** 每级数值的编译期默认值（存档与平衡基线）；配置缺失或客户端未同步时回落到它。 */
    public static final double DEFAULT_VALUE_PER_LEVEL = 0.15D;

    /** 修饰符 UUID：必须与旧工程一致，否则存档里的旧修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "a46002d7-028e-4b39-b90c-c7f949aee441";

    public ArgonScopeEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFFAA44);
    }

    @Override
    public void addAttributeModifiers(LivingEntity entity, AttributeMap attributeMap, int amplifier) {
        LibEffectValues.applyModifier(entity, attributeMap, AttributeHelper.CRIT_CHANCE, MODIFIER_UUID,
            this::getDescriptionId, LibEffectValues.KEY_ARGON_SCOPE, amplifier);
    }

    @Override
    public void removeAttributeModifiers(LivingEntity entity, AttributeMap attributeMap, int amplifier) {
        LibEffectValues.removeModifier(attributeMap, AttributeHelper.CRIT_CHANCE, MODIFIER_UUID);
    }
}
