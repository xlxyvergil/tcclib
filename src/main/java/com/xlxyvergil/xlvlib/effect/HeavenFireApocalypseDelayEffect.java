package com.xlxyvergil.xlvlib.effect;

import com.xlxyvergil.xlvlib.registry.LibMobEffects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/**
 * 天火劫灭延迟标记：扣血后延迟施加流血，剩余 1 秒时施加天火流血。
 *
 * <p>与旧实现唯一的差别是「施加哪个流血效果」不再引用内容模组的 {@code XlccMobEffects}，
 * 而是本库注册表里的 {@link LibMobEffects#HEAVEN_FIRE_BLEEDING}。</p>
 */
public class HeavenFireApocalypseDelayEffect extends MobEffect {

    public HeavenFireApocalypseDelayEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFF8800);
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        MobEffectInstance effectInstance = entity.getEffect(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(this));
        if (effectInstance == null) {
            return true;
        }

        int remainingDuration = effectInstance.getDuration();

        // 剩余时间恰好 1 秒（20 tick）时施加天火流血（每轮只施加一次）。
        // 不能用 <= 20 并依赖 removeEffect 移除自身：效果保护会拒绝移除（旧实现由内容模组的
        // XlccAttributeEvents#onEffectRemove 拦截，迁移后保护逻辑仍留在内容模组侧），
        // 否则最后 1 秒内每 tick 重复施加流血并刷新持续时间为 200，使流血伤害每 tick 触发。
        if (remainingDuration == 20) {
            entity.addEffect(new MobEffectInstance(
                LibMobEffects.HEAVEN_FIRE_BLEEDING,
                200,  // 流血持续10秒(200tick)
                0,    // 固定0级(显示为1级)
                false,
                false,
                true
            ));
        }
        return true;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }
}
