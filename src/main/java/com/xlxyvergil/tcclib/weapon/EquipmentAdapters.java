package com.xlxyvergil.tcclib.weapon;

import com.xlxyvergil.tcclib.weapon.api.WeaponKind;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 通用装备适配器注册表（构造期注册、运行时只读）。
 *
 * <p>排序：priority 大者先；同优先级按 {@code id().toString()} 字典序，结果与注册先后无关。同 id 重复注册：
 * 同一实现类为幂等 no-op；不同实现类抛 {@link IllegalStateException}。适配器异常被捕获并跳过该适配器，
 * 不影响其余适配器与内置分类。</p>
 */
public final class EquipmentAdapters {

    private static final List<EquipmentAdapter> ADAPTERS = new CopyOnWriteArrayList<>();
    private static final Comparator<EquipmentAdapter> ORDER = Comparator
            .comparingInt(EquipmentAdapter::priority).reversed()
            .thenComparing(a -> a.id().toString());

    private EquipmentAdapters() {
    }

    /** 注册一个适配器（构造期调用；线程安全）。 */
    public static void register(EquipmentAdapter adapter) {
        if (adapter == null || adapter.id() == null) {
            throw new IllegalArgumentException("equipment adapter and its id cannot be null");
        }
        for (EquipmentAdapter existing : ADAPTERS) {
            if (existing.id().equals(adapter.id())) {
                if (existing.getClass() == adapter.getClass()) {
                    return; // 幂等
                }
                throw new IllegalStateException("equipment adapter id conflict: " + adapter.id()
                        + " already registered by " + existing.getClass().getName()
                        + ", incoming " + adapter.getClass().getName());
            }
        }
        ADAPTERS.add(adapter);
    }

    /** 当前全部适配器（按评估顺序的不可变副本）。 */
    public static List<EquipmentAdapter> ordered() {
        List<EquipmentAdapter> copy = new ArrayList<>(ADAPTERS);
        copy.sort(ORDER);
        return List.copyOf(copy);
    }

    /** 按顺序询问适配器；第一个 supports 为真的适配器给出分类；没有命中或异常返回 {@code null}。 */
    @Nullable
    public static WeaponKind classify(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || ADAPTERS.isEmpty()) {
            return null;
        }
        for (EquipmentAdapter adapter : ordered()) {
            try {
                if (!adapter.supports(stack)) {
                    continue;
                }
                WeaponKind kind = adapter.classify(stack);
                return kind != null ? kind : WeaponKind.equipment(adapter.id().toString());
            } catch (RuntimeException ignored) {
                // 单个适配器异常不影响其余适配器与内置分类
            }
        }
        return null;
    }
}
