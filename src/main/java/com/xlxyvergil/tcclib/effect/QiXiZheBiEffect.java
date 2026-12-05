package com.xlxyvergil.tcclib.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 气息遮蔽。效果本身只是标记，不产生属性修饰、也不按 tick 结算。
 *
 * <p>行为逻辑不在本库：脱战/破隐、护甲侦测、渲染分别由下游内容模组的处理器、mixin 与渲染处理负责，
 * 它们按本效果实例（{@code tcclib:qi_xi_zhe_bi}）判定。本库只提供注册与标记本体。</p>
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
