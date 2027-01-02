package com.xlxyvergil.xlvlib.util;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvlib.Xlvlib;

/**
 * tooltip 数值来源登记表。
 *
 * <p>内容模组把「某个配置项当前取值」登记成一个 {@link DoubleSupplier}，
 * {@code TooltipBuilder} 用配置字段名（{@link String}）去取，从而在<b>不引用内容模组任何类</b>、
 * <b>不用反射</b>的前提下渲染属性行。</p>
 *
 * <p>本类刻意放在 {@code util} 而不是 {@code client} 包：内容模组通常在公共初始化阶段登记，
 * 放到客户端包会让服务端的类加载直接炸 {@code NoClassDefFoundError}。</p>
 *
 * <p>用法（内容模组侧）：</p>
 * <pre>{@code
 * LibTooltipValues.register("accelerationRate", () -> MyModConfig.ACCELERATION_RATE.get());
 * }</pre>
 */
public final class LibTooltipValues {

    private static final Map<String, DoubleSupplier> SUPPLIERS = new LinkedHashMap<>();

    private LibTooltipValues() {}

    /**
     * 登记一个取值源。同名重复登记以最后一次为准（并打一条 warning，方便排查内容模组的键冲突）。
     *
     * @param name     配置字段名，例如 {@code "damageReduction"}
     * @param supplier 取值函数；<b>必须能在客户端主线程随时调用</b>
     */
    public static synchronized void register(String name, DoubleSupplier supplier) {
        if (name == null || supplier == null) {
            return;
        }
        if (SUPPLIERS.containsKey(name)) {
            Xlvlib.LOGGER.warn("[xlvlib] tooltip 取值源 '{}' 被覆盖登记（同名的两个配置项？保留最后一次）", name);
        }
        SUPPLIERS.put(name, supplier);
    }

    /** 取登记项；未登记返回 {@code null}。 */
    @Nullable
    public static synchronized DoubleSupplier get(String name) {
        return SUPPLIERS.get(name);
    }

    /** 是否已登记。 */
    public static synchronized boolean isRegistered(String name) {
        return SUPPLIERS.containsKey(name);
    }

    /**
     * 取当前值，未登记或取值抛异常时返回 {@code fallback}。
     * <p>tooltip 渲染不允许因为一个坏 supplier 拖垮整个界面，所以异常一律吞掉按缺省值处理。</p>
     */
    public static double getOrDefault(String name, double fallback) {
        DoubleSupplier supplier = get(name);
        if (supplier == null) {
            return fallback;
        }
        try {
            return supplier.getAsDouble();
        } catch (RuntimeException e) {
            Xlvlib.LOGGER.warn("[xlvlib] tooltip 取值源 '{}' 抛异常，按 {} 处理", name, fallback, e);
            return fallback;
        }
    }

    /** 清空登记（仅供测试/重载场景）。 */
    public static synchronized void clear() {
        SUPPLIERS.clear();
    }
}
