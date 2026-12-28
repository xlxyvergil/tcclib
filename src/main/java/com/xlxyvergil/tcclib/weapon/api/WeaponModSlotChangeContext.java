package com.xlxyvergil.tcclib.weapon.api;

import com.xlxyvergil.tcclib.workbench.menu.TeshinModSession;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * 泰辛工作台改装页「已安装槽位变动」事件上下文。
 *
 * <p>每次服务端点击事务中，已安装槽里的旧物品被取下或替换成不同内容（经过权威 {@code Slot.set}）后，由
 * {@link WeaponModSlotChangeHooks} 在写回武器 NBT 之前同步派发。监听器可以只读查看本次变动，也可以调用
 * {@link #uninstallInstalled(int)} 在同一笔点击事务内联动卸载其它已安装槽位（原物返还到玩家背包/快捷栏的空格），
 * 或者返回 {@code false} 取消整笔点击（库恢复点击前快照，包括已安装槽、光标、玩家背包与武器旧 NBT）。</p>
 *
 * <p>上下文只在回调期间有效；不要在回调之外保存或延迟使用。</p>
 */
public final class WeaponModSlotChangeContext {

    @Nullable
    private final Player player;
    private final int ordinal;
    private final ItemStack removed;
    private final ItemStack current;
    private final TeshinModSession session;

    public WeaponModSlotChangeContext(@Nullable Player player, int ordinal, ItemStack removed, ItemStack current,
                                      TeshinModSession session) {
        this.player = player;
        this.ordinal = ordinal;
        this.removed = removed == null || removed.isEmpty() ? ItemStack.EMPTY : removed.copy();
        this.current = current == null || current.isEmpty() ? ItemStack.EMPTY : current.copy();
        this.session = session;
    }

    /** 执行点击的玩家（服务端）。 */
    @Nullable
    public Player player() {
        return this.player;
    }

    /** 本次变动的已安装槽 ordinal。 */
    public int ordinal() {
        return this.ordinal;
    }

    /** 点击前该槽里的旧物品副本（非空）。 */
    public ItemStack removed() {
        return this.removed.isEmpty() ? ItemStack.EMPTY : this.removed.copy();
    }

    /** 点击后该槽当前物品副本；被取下时为空栈。 */
    public ItemStack current() {
        return this.current.isEmpty() ? ItemStack.EMPTY : this.current.copy();
    }

    /** 该槽是否被完全取下（点击后为空）。 */
    public boolean isRemoved() {
        return this.current.isEmpty();
    }

    /**
     * 在当前会话里卸载指定已安装槽，并把原物返还到玩家主背包/快捷栏（0..35）的第一个空格。
     * 点击事务内只修改会话视图，由本次点击统一写回并校验；槽位本来为空视为成功。
     *
     * @return true 表示该槽现在为空且原物已返还；false 表示 ordinal 无效、玩家为空、没有空格或写回失败
     */
    public boolean uninstallInstalled(int ordinal) {
        return this.session != null && this.session.uninstallInstalled(ordinal, this.player);
    }

    /** 点击前玩家主背包 + 快捷栏（0..35）的空格数。 */
    public int emptyStorageSlotsBeforeClick() {
        return this.session == null ? 0 : this.session.emptyStorageSlotsBeforeClick();
    }

    /** 点击前玩家主背包 + 快捷栏的空格是否不少于 {@code required}。 */
    public boolean hasEmptyStorageSlotsBeforeClick(int required) {
        return this.emptyStorageSlotsBeforeClick() >= required;
    }
}
