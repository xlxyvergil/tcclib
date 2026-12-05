package com.xlxyvergil.tcclib.event;

import com.xlxyvergil.tcclib.registry.LibMobEffects;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.bus.api.SubscribeEvent;

/**
 * 天火流血的事件侧逻辑（<b>静态监听类</b>）。
 *
 * <p>旧实现把 {@code NeoForge.EVENT_BUS.register(this)} 写在
 * {@code HeavenFireBleedingEffect} 的构造器里，结果是每一个效果实例都成为监听器、
 * 且监听逻辑绑死在效果对象上。迁移后：效果类只剩纯数据/纯 tick 逻辑，事件订阅集中在本类，
 * 由 {@link com.xlxyvergil.tcclib.Tcclib} 构造器统一注册到 {@code NeoForge.EVENT_BUS}。</p>
 *
 * <p>行为与原实现一致：只在天火流血<b>真正到期</b>时投递一次
 * {@link HeavenFireBleedingSettlementEvent}；被其它效果/命令提前移除时
 * {@link MobEffectEvent.Expired} 也会触发，但此时 {@code getEffectInstance().getEffect()}
 * 已不是天火流血，直接跳过。</p>
 */
public final class HeavenFireBleedingHandler {

    private HeavenFireBleedingHandler() {
    }

    /** 天火流血到期：投递结算事件给下游。 */
    @SubscribeEvent
    public static void onEffectExpired(MobEffectEvent.Expired event) {
        MobEffectInstance instance = event.getEffectInstance();
        if (instance == null) {
            return;
        }
        // 注册表里的单例比较：只有天火流血到期才结算
        // 1.21.1：MobEffectInstance#getEffect() 返回 Holder<MobEffect>，取值要过 .value()
        if (instance.getEffect().value() != LibMobEffects.HEAVEN_FIRE_BLEEDING.get()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        NeoForge.EVENT_BUS.post(new HeavenFireBleedingSettlementEvent(entity, entity.isDeadOrDying()));
    }
}
