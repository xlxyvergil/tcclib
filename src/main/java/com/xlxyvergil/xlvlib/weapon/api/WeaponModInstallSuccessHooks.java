package com.xlxyvergil.xlvlib.weapon.api;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 安装成功事务回调：只在服务端一次真实容器点击（原版 clicked/doClick）完整结束后、且该点击确实把新栈放入/替换了
 * 已安装槽（点击期间经过权威 {@code Slot.set}，相对点击前快照内容改变且非空）时，由 TeshinModSession 在点击事务边界同步调用，
 * 随后才写回武器 NBT。监听器必须返回是否成功（例如安装者属性快照已成功写入 installed NBT）；返回 false 或抛异常即视为安装失败，
 * 会话在点击结束后把整笔点击（已安装容器、光标、玩家背包）恢复为点击前快照并恢复武器旧 NBT，绝不单独「退还/复制」物品。
 * 不在 Slot.mayPlace/准入试探、加载既有槽、外部刷新时调用；纯 NBT 更新不是安装事件。
 */
public final class WeaponModInstallSuccessHooks {

    @FunctionalInterface
    public interface Listener {
        boolean onInstalled(@Nullable Player installer, int ordinal, ItemStack installed);
    }

    private static final CopyOnWriteArrayList<Listener> LISTENERS = new CopyOnWriteArrayList<>();

    private WeaponModInstallSuccessHooks() {
    }

    public static void register(Listener listener) {
        if (listener == null) {
            throw new IllegalArgumentException("install success listener cannot be null");
        }
        for (Listener existing : LISTENERS) {
            if (existing == listener || existing.getClass() == listener.getClass()) {
                return;
            }
        }
        LISTENERS.add(listener);
    }

    /** @return true 仅当所有监听器都成功返回 true；任一 false/异常均为 false（调用方必须回滚安装）。 */
    public static boolean fire(@Nullable Player installer, int ordinal, ItemStack installed) {
        if (installed == null || installed.isEmpty()) {
            return false;
        }
        boolean allOk = true;
        com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition definition =
                WeaponModItem.definitionOf(installed);
        VariantBehavior behavior = definition == null ? null : VariantBehaviors.get(definition.id());
        if (behavior != null) {
            try {
                if (!behavior.onInstalled(installer, ordinal, installed, definition)) {
                    allOk = false;
                }
            } catch (RuntimeException failure) {
                allOk = false;
            }
        }
        for (Listener listener : LISTENERS) {
            try {
                if (!listener.onInstalled(installer, ordinal, installed)) {
                    allOk = false;
                }
            } catch (RuntimeException failure) {
                allOk = false;
            }
        }
        return allOk;
    }
}
