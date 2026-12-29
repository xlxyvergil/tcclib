package com.xlxyvergil.xlvlib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 气息遮蔽。效果本身只是标记，不产生属性修饰、也不按 tick 结算。
 *
 * <p>基础隐身（可见度强制 {@code isInvisible()}=true 与护甲暴露面归零，即
 * {@code getArmorCoverPercentage()}=0）由本库的 {@code QiXiZheBiMixin} 提供；
 * 脱战/破隐、索敌拦截、渲染等进阶行为仍由下游内容模组的处理器、mixin 与渲染处理负责，
 * 它们按本效果实例（{@code xlvlib:qi_xi_zhe_bi}）判定。本库只提供注册、标记本体与基础隐身。</p>
 */
public class QiXiZheBiEffect extends MobEffect {

    public QiXiZheBiEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x6E7FA8);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return false;
    }
}
