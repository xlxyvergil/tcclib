package com.xlxyvergil.xlvlib.weapon.api;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * 属性修饰符输出口：宿主在 {@code collectModifiers} 里通过它输出原生物品属性修饰符。
 *
 * <p>约束：{@code attribute}/{@code operation}/{@code key} 非空；{@code amount} 必须有限
 * （非有限值由引擎忽略并 warn 一次）；同一改装件内 {@code key} 必须唯一。
 * 引擎会把 {@code key} 拼成逻辑键 {@code xlvlib:mod/<slot>/<variantId>/<key>} 并派生确定性 UUID。</p>
 */
@FunctionalInterface
public interface ModifierSink {

    /**
     * 输出一条修饰符。
     *
     * @param attribute 目标属性
     * @param operation 运算方式
     * @param amount    数值（可为负；必须有限）
     * @param key       同一改装件内唯一的短键（如 {@code crit_chance}）
     */
    void add(Holder<Attribute> attribute, AttributeModifier.Operation operation, double amount, String key);
}
