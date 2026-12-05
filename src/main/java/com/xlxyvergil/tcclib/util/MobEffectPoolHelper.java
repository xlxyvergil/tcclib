package com.xlxyvergil.tcclib.util;

import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.registries.BuiltInRegistries;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 运行时枚举全部注册效果（BuiltInRegistries.MOB_EFFECT），按 MobEffectCategory 严格分为正面/负面/中性三类池。
 * <p>P1b：原实现的 golden_buff_blacklist / discipline_buff_blacklist 两个黑名单来自配置层，
 * 配置黑名单尚未搬入本库（属 LibEffects 范围），故当前池不做黑名单过滤。</p>
 */
public final class MobEffectPoolHelper {

    private MobEffectPoolHelper() {
    }

    public static List<MobEffect> getAllBeneficialEffects() {
        return BuiltInRegistries.MOB_EFFECT.stream()
                .filter(effect -> effect.getCategory() == MobEffectCategory.BENEFICIAL)
                .toList();
    }

    public static List<MobEffect> getAllHarmfulEffects() {
        return BuiltInRegistries.MOB_EFFECT.stream()
                .filter(effect -> effect.getCategory() == MobEffectCategory.HARMFUL)
                .toList();
    }

    public static List<MobEffect> getAllNeutralEffects() {
        return BuiltInRegistries.MOB_EFFECT.stream()
                .filter(effect -> effect.getCategory() == MobEffectCategory.NEUTRAL)
                .toList();
    }

    /** 正面效果池（P1b：黑名单未接入，等同全量正面池）。 */
    private static List<MobEffect> getAllowedBeneficialEffects() {
        return getAllBeneficialEffects();
    }

    /** 从正面池随机抽 1 个效果，池为空返回 null。 */
    @Nullable
    public static MobEffect randomBeneficial(RandomSource random) {
        List<MobEffect> pool = getAllowedBeneficialEffects();
        return pool.isEmpty() ? null : pool.get(random.nextInt(pool.size()));
    }

    /** 负面效果池（P1b：黑名单未接入，等同全量负面池）。 */
    private static List<MobEffect> getAllowedHarmfulEffects() {
        return getAllHarmfulEffects();
    }

    /** 从负面池随机抽 1 个效果，池为空返回 null。 */
    @Nullable
    public static MobEffect randomHarmful(RandomSource random) {
        List<MobEffect> pool = getAllowedHarmfulEffects();
        return pool.isEmpty() ? null : pool.get(random.nextInt(pool.size()));
    }

    /**
     * 向目标施加效果（隐藏粒子）。
     */
    public static void applyEffect(LivingEntity target, MobEffect effect, int durationTicks, int amplifier, @Nullable LivingEntity source) {
        if (target == null || effect == null) {
            return;
        }
        target.addEffect(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect),
                durationTicks, amplifier, false, false, true), source);
    }
}
