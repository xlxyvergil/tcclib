package com.xlxyvergil.tcclib.weapon.api;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 改装件安装校验器的通用注册表（中性：库本身不注册任何校验器，因此默认恒放行）。
 *
 * <p>调用顺序：按 {@code priority} 升序依次调用，同一优先级按注册先后；全部返回 {@code true} 才放行。
 * 任一校验器返回 {@code false} 立即拒绝；抛出异常（含 {@link Error}）也按拒绝处理，绝不因异常意外放行。</p>
 *
 * <p>线程安全：已排序的不可变快照存放在 volatile 字段里，注册时整体替换（写时复制），
 * 派发只读一次快照、不持锁回调校验器。</p>
 */
public final class WeaponModInstallRules {

    private record Entry(int priority, long sequence, WeaponModInstallValidator validator) {
    }

    private static final Object REGISTER_LOCK = new Object();
    private static volatile List<Entry> validators = List.of();
    private static long sequence;

    private WeaponModInstallRules() {
    }

    /**
     * 注册一个安装校验器。同一实例重复注册只保留先到的一条（不会覆盖原优先级）。
     *
     * @param priority  优先级，数值越小越先调用
     * @param validator 校验器，{@code null} 忽略
     */
    public static void register(int priority, WeaponModInstallValidator validator) {
        if (validator == null) {
            return;
        }
        synchronized (REGISTER_LOCK) {
            List<Entry> current = validators;
            for (Entry existing : current) {
                if (existing.validator() == validator) {
                    return;
                }
            }
            List<Entry> next = new ArrayList<>(current.size() + 1);
            next.addAll(current);
            next.add(new Entry(priority, sequence++, validator));
            // List.sort 是稳定排序：同优先级保持注册先后
            next.sort(Comparator.comparingInt(Entry::priority).thenComparingLong(Entry::sequence));
            validators = List.copyOf(next);
        }
    }

    /**
     * 询问全部已注册校验器是否允许本次放入。
     *
     * @param context 安装上下文；{@code null} 直接拒绝
     * @return 没有任何校验器时恒为 {@code true}；否则全部通过才为 {@code true}
     */
    public static boolean canInstall(WeaponModInstallContext context) {
        if (context == null) {
            return false;
        }
        for (Entry entry : validators) {
            try {
                if (!entry.validator().canInstall(context)) {
                    return false;
                }
            } catch (Throwable failure) {
                // 校验器异常一律当拒绝：宁可拦下这次放入，也不能让异常变成放行
                return false;
            }
        }
        return true;
    }
}
