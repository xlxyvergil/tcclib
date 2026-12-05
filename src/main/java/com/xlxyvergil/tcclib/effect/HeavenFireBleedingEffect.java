package com.xlxyvergil.tcclib.effect;

import com.xlxyvergil.tcclib.config.LibConfig;
import com.xlxyvergil.tcclib.util.LibDamageSources;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/**
 * 天火流血：每 2 秒按目标最大生命值比例扣血。
 *
 * <p><b>本类不是事件监听器</b>。旧实现把 {@code NeoForge.EVENT_BUS.register(this)} 写进构造器，
 * 于是每个效果实例（连同注册表里的单例）都变成监听器；迁移后过期结算搬到了独立静态监听类
 * {@link com.xlxyvergil.tcclib.event.HeavenFireBleedingHandler}，由主类统一注册事件总线。</p>
 *
 * <p>伤害比例来自 {@link LibConfig#heavenFireBleedingDamagePerLevel()}，配置<b>存负数</b>
 * （默认 {@code -0.1}，范围 {@code [-1, 0]}），本类取负后当作正的百分比使用；
 * 服务端早退判断保证只有服务端读配置。</p>
 */
public class HeavenFireBleedingEffect extends MobEffect {

    public HeavenFireBleedingEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFF4500);
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        // 配置只在服务端读，客户端必须原样早退。
        if (entity.level().isClientSide) {
            return true;
        }
        // 配置存负数（-0.1），取负得到正的伤害比例（0.1）。
        double damagePerLevel = -LibConfig.heavenFireBleedingDamagePerLevel();
        float maxHealth = entity.getMaxHealth();
        float damage = (float) ((float) Math.round(maxHealth * damagePerLevel * (amplifier + 1) * 10000.0) / 10000.0);
        entity.hurt(LibDamageSources.heavenFireBleeding(entity.level(), entity.getLastAttacker()), damage);
        return true;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration % 40 == 0;
    }
}
