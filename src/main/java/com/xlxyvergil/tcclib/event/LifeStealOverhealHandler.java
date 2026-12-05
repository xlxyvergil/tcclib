package com.xlxyvergil.tcclib.event;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.attribute.LibAttributes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * tcclib:life_steal / tcclib:overheal 的结算。
 *
 * <p>语义：
 * <ul>
 *   <li>LIFE_STEAL：伤害的 x% 转化为攻击者治疗；</li>
 *   <li>OVERHEAL：伤害的 x% 转化为攻击者的伤害吸收（金心），上限为攻击者最大生命的一半。</li>
 * </ul>
 * 基数取 {@code min(本次伤害, 目标剩余血量)}，避免溢出倒杀的虚高转化。
 *
 * <p>P1b：旧实现的第二个入口 {@code applyImaginary}（虚数伤害经抗性结算后再结算吸血/溢疗）
 * 属于虚数体系，随虚数效果迁往 xlvergilbaubles，故本类只保留通用伤害入口。
 * 优先级固定 LOWEST：任何需要按最终伤害结算的模组都要在此之后。
 */
@EventBusSubscriber(modid = Tcclib.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class LifeStealOverhealHandler {

    private LifeStealOverhealHandler() {
    }

    /**
     * 所有伤害入口：近战/生物攻击取 {@code directEntity}；
     * 弹体、投掷物、法术等直接来源不是生物的，退回到 {@code getEntity()}（射手 / 施法者）。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide) {
            return;
        }
        DamageSource source = event.getSource();
        LivingEntity attacker = resolveAttacker(source);
        if (attacker == null || attacker == target) {
            return;
        }
        apply(attacker, target, event.getAmount());
    }

    /** 近战/生物攻击取直接来源；弹体、投掷物、法术等退回伤害归属实体（射手 / 施法者）。 */
    private static LivingEntity resolveAttacker(DamageSource source) {
        if (source.getDirectEntity() instanceof LivingEntity direct) {
            return direct;
        }
        return source.getEntity() instanceof LivingEntity owner ? owner : null;
    }

    private static void apply(LivingEntity attacker, LivingEntity target, float damage) {
        if (damage <= 0) {
            return;
        }
        double base = Math.min(damage, target.getHealth());
        if (base <= 0) {
            return;
        }

        AttributeInstance lifeStealInst = attacker.getAttribute(LibAttributes.LIFE_STEAL);
        if (lifeStealInst == null) {
            return;
        }
        double lifeSteal = lifeStealInst.getValue();
        if (lifeSteal > 0.001D) {
            attacker.heal((float) (base * lifeSteal));
        }

        AttributeInstance overhealInst = attacker.getAttribute(LibAttributes.OVERHEAL);
        if (overhealInst == null) {
            return;
        }
        double overheal = overhealInst.getValue();
        double cap = attacker.getMaxHealth() * 0.5D;
        if (overheal > 0.0D && attacker.getAbsorptionAmount() < cap) {
            attacker.setAbsorptionAmount((float) Math.min(cap, attacker.getAbsorptionAmount() + base * overheal));
        }
    }
}
