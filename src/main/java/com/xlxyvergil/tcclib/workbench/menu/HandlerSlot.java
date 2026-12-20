package com.xlxyvergil.tcclib.workbench.menu;

import com.xlxyvergil.tcclib.workbench.ContainerItemHandler;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 直接读写 ContainerItemHandler 的槽位；用于绕开 capability 的插入/取出限制（GUI 仍受 mayPlace 约束）。
 */
public class HandlerSlot extends Slot {

    private final ContainerItemHandler handler;
    private final int index;

    public HandlerSlot(ContainerItemHandler handler, int index, int x, int y) {
        super(new SimpleContainer(1), 0, x, y);
        this.handler = handler;
        this.index = index;
    }

    @Override
    public ItemStack getItem() {
        return this.handler.getStackInSlot(this.index);
    }

    @Override
    public void set(ItemStack stack) {
        this.handler.setStackInSlot(this.index, stack);
    }

    @Override
    public void setChanged() {
        super.setChanged();
        // 转发到 handler：GUI Shift-click / 拖拽写入后必须让 BlockEntity setChanged() 落盘并广播。
        this.handler.onChange();
    }

    @Override
    public boolean hasItem() {
        return !getItem().isEmpty();
    }

    @Override
    public int getMaxStackSize() {
        return this.handler.getSlotLimit(this.index);
    }

    @Override
    public ItemStack remove(int amount) {
        ItemStack stack = getItem();
        if (stack.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack split = stack.copy();
        ItemStack result = split.split(amount);
        this.handler.setStackInSlot(this.index, split);
        return result;
    }

    @Override
    public boolean mayPickup(Player player) {
        return true;
    }
}
