package com.xlxyvergil.xlvlib.weapon.api;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 已安装改装槽变动事件监听注册表（服务端、点击事务内、写回武器 NBT 之前同步派发）。
 *
 * <p>仅当一次真实点击经过权威 {@code Slot.set} 把某个原本非空的已安装槽清空或替换成不同内容时才派发；
 * {@code Slot.mayPlace}/准入试探、加载既有视图、纯 NBT 变化、客户端预测不派发。监听器可以调用
 * {@link WeaponModSlotChangeContext#uninstallInstalled(int)} 联动卸载其它槽位；返回 {@code false}
 * 或抛 RuntimeException 会让 XLVLib 恢复点击前快照（整笔点击取消）。</p>
 */
public final class WeaponModSlotChangeHooks {

    @FunctionalInterface
    public interface Listener {
        /**
         * @return true 继续本次点击提交；false 取消整笔点击并回滚
         */
        boolean onSlotChanged(WeaponModSlotChangeContext context);
    }

    private static final Object LOCK = new Object();
    private static final CopyOnWriteArrayList<Listener> LISTENERS = new CopyOnWriteArrayList<>();

    private WeaponModSlotChangeHooks() {
    }

    public static void register(Listener listener) {
        if (listener == null) {
            throw new IllegalArgumentException("slot change listener cannot be null");
        }
        synchronized (LOCK) {
            for (Listener existing : LISTENERS) {
                if (existing == listener || existing.getClass() == listener.getClass()) {
                    return;
                }
            }
            LISTENERS.add(listener);
        }
    }

    /** 注销同一实例或同一实现类的监听器；返回是否确实移除了注册。 */
    public static boolean unregister(Listener listener) {
        if (listener == null) {
            return false;
        }
        synchronized (LOCK) {
            return LISTENERS.removeIf(existing -> existing == listener || existing.getClass() == listener.getClass());
        }
    }

    /** @return true 仅当所有监听器都成功返回 true；任一 false/异常均为 false（调用方必须回滚整笔点击）。 */
    public static boolean fire(WeaponModSlotChangeContext context) {
        if (context == null) {
            return false;
        }
        boolean allOk = true;
        for (Listener listener : LISTENERS) {
            try {
                if (!listener.onSlotChanged(context)) {
                    allOk = false;
                }
            } catch (RuntimeException failure) {
                allOk = false;
            }
        }
        return allOk;
    }
}
