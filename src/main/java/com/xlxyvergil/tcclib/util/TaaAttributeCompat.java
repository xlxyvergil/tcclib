package com.xlxyvergil.tcclib.util;

import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraftforge.fml.ModList;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 可选 TAA 属性适配：仅在检测到 {@code taa} 时通过反射读取 {@code EntityAttributeRegistry} 的公开静态字段，
 * 未安装时返回 {@code null}。因此 {@link AttributeHelper} 不再 import TAA 类型，无 TAA 环境也能加载；
 * 依赖 TAA 专属属性的修饰符在缺失时被安全跳过（{@link AttributeHelper#getInstance} 对 null 属性返回 null）。
 */
public final class TaaAttributeCompat {

    private static final Object ABSENT = new Object();
    private static final boolean PRESENT = ModList.get().isLoaded("taa");
    private static final String REGISTRY = "com.xlxyvergil.taa.attribute.EntityAttributeRegistry";
    private static final Map<String, Object> CACHE = new ConcurrentHashMap<>();

    private TaaAttributeCompat() {
    }

    private static Object raw(String name) {
        return CACHE.computeIfAbsent(name, n -> {
            if (!PRESENT) {
                return ABSENT;
            }
            try {
                Class<?> registry = Class.forName(REGISTRY);
                Field field = registry.getField(n);
                Object value = field.get(null);
                if (value instanceof Supplier<?> supplier) {
                    value = supplier.get();
                }
                return value instanceof Attribute ? value : ABSENT;
            } catch (Throwable ignored) {
                return ABSENT;
            }
        });
    }

    /** TAA 是否已安装。 */
    public static boolean isPresent() {
        return PRESENT;
    }

    /** 读取 TAA 属性 {@code Attribute}；未安装 TAA 或字段缺失返回 {@code null}。 */
    @Nullable
    public static Attribute get(String name) {
        Object value = raw(name);
        return value instanceof Attribute attribute ? attribute : null;
    }
}
