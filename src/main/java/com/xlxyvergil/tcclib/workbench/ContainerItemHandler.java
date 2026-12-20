package com.xlxyvergil.tcclib.workbench;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * 轻量 IItemHandler：固定槽位、每槽容量、可配置插入/取出规则。
 */
public class ContainerItemHandler implements IItemHandler {

    private final List<ItemStack> stacks = new ArrayList<>();
    private final int[] limits;
    private final BiPredicate<Integer, ItemStack> insertTest;
    private final BiPredicate<Integer, ItemStack> extractTest;
    // GUI 内容校验：自动化写入走 insertTest，但玩家手动放入必须允许暂存合法物品
    // （例如把物品临时放进汲取器输入格）。默认为 insertTest，需要放宽的方块自行覆盖。
    private BiPredicate<Integer, ItemStack> contentTest;
    // 变更回调：任何库存变更（自动化或 GUI）都必须通知 BlockEntity 落盘并广播。
    private Runnable changeListener = () -> {
    };

    public ContainerItemHandler(int size, int limit, BiPredicate<Integer, ItemStack> insertTest,
                                BiPredicate<Integer, ItemStack> extractTest) {
        this(size, limit, insertTest, extractTest, () -> {
        });
    }

    public ContainerItemHandler(int size, int limit, BiPredicate<Integer, ItemStack> insertTest,
                                BiPredicate<Integer, ItemStack> extractTest, Runnable changeListener) {
        this.limits = new int[size];
        for (int i = 0; i < size; i++) {
            this.stacks.add(ItemStack.EMPTY);
            this.limits[i] = limit;
        }
        this.insertTest = insertTest;
        this.extractTest = extractTest;
        this.contentTest = insertTest;
        this.changeListener = changeListener;
    }

    public ContainerItemHandler(int size, int[] limits, BiPredicate<Integer, ItemStack> insertTest,
                                BiPredicate<Integer, ItemStack> extractTest) {
        this(size, limits, insertTest, extractTest, () -> {
        });
    }

    public ContainerItemHandler(int size, int[] limits, BiPredicate<Integer, ItemStack> insertTest,
                                BiPredicate<Integer, ItemStack> extractTest, Runnable changeListener) {
        this.limits = new int[size];
        for (int i = 0; i < size; i++) {
            this.stacks.add(ItemStack.EMPTY);
            this.limits[i] = limits[Math.min(i, limits.length - 1)];
        }
        this.insertTest = insertTest;
        this.extractTest = extractTest;
        this.contentTest = insertTest;
        this.changeListener = changeListener;
    }

    public void setContentTest(BiPredicate<Integer, ItemStack> contentTest) {
        this.contentTest = contentTest;
    }

    public void setChangeListener(Runnable changeListener) {
        this.changeListener = changeListener;
    }

    @Override
    public int getSlots() {
        return this.stacks.size();
    }

    @Override
    @Nonnull
    public ItemStack getStackInSlot(int slot) {
        return slot >= 0 && slot < this.stacks.size() ? this.stacks.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        if (slot < 0 || slot >= this.limits.length) {
            return 0;
        }
        return this.limits[slot];
    }

    @Override
    public boolean isItemValid(int slot, @Nonnull ItemStack stack) {
        if (slot < 0 || slot >= this.stacks.size()) {
            return false;
        }
        if (!this.insertTest.test(slot, stack)) {
            return false;
        }
        ItemStack current = this.stacks.get(slot);
        return current.isEmpty() || ItemStack.isSameItemSameComponents(current, stack);
    }

    @Override
    @Nonnull
    public ItemStack insertItem(int slot, @Nonnull ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || !isItemValid(slot, stack)) {
            return stack;
        }
        ItemStack current = this.stacks.get(slot);
        int limit = Math.min(getSlotLimit(slot), stack.getMaxStackSize());
        if (!current.isEmpty()) {
            limit = Math.min(limit, current.getMaxStackSize());
        }
        int accepted = Math.min(limit, current.getCount() + stack.getCount());
        int inserted = Math.max(0, accepted - current.getCount());
        if (inserted <= 0) {
            return stack;
        }
        if (!simulate) {
            if (current.isEmpty()) {
                ItemStack copy = stack.copy();
                copy.setCount(inserted);
                this.stacks.set(slot, copy);
            } else {
                current.grow(inserted);
            }
            onChange();
        }
        ItemStack remainder = stack.copy();
        remainder.shrink(inserted);
        return remainder;
    }

    @Override
    @Nonnull
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot < 0 || slot >= this.stacks.size() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack current = this.stacks.get(slot);
        if (current.isEmpty() || !this.extractTest.test(slot, current)) {
            return ItemStack.EMPTY;
        }
        // IItemHandler 契约：单次抽取不得超过物品自身的最大堆叠数，也不能超过实际存量。
        int extracted = Math.min(amount, Math.min(current.getCount(), current.getMaxStackSize()));
        if (extracted <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack result = current.copy();
        result.setCount(extracted);
        if (!simulate) {
            ItemStack left = current.copy();
            left.shrink(extracted);
            this.stacks.set(slot, left.isEmpty() ? ItemStack.EMPTY : left);
            onChange();
        }
        return result;
    }

    public void setStackInSlot(int slot, ItemStack stack) {
        if (slot < 0 || slot >= this.stacks.size()) {
            throw new IllegalArgumentException("Slot " + slot + " out of bounds (size " + this.stacks.size() + ")");
        }
        if (!stack.isEmpty()) {
            if (!this.contentTest.test(slot, stack)) {
                throw new IllegalArgumentException("Item " + stack + " is not valid for slot " + slot);
            }
            int max = Math.min(getSlotLimit(slot), stack.getMaxStackSize());
            if (stack.getCount() > max) {
                throw new IllegalArgumentException("Stack size " + stack.getCount()
                        + " exceeds slot " + slot + " limit " + max);
            }
        }
        this.stacks.set(slot, stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
        onChange();
    }

    public int count() {
        int total = 0;
        for (ItemStack stack : this.stacks) {
            total += stack.getCount();
        }
        return total;
    }

    public int count(int fromSlot) {
        return count(fromSlot, stack -> true);
    }

    public int count(int fromSlot, Predicate<ItemStack> filter) {
        int total = 0;
        for (int i = Math.max(0, fromSlot); i < this.stacks.size(); i++) {
            ItemStack stack = this.stacks.get(i);
            if (filter.test(stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    public boolean hasCount(int fromSlot, int amount) {
        return count(fromSlot) >= amount;
    }

    public int consume(int fromSlot, int amount) {
        return consume(fromSlot, amount, stack -> true);
    }

    public int consume(int fromSlot, int amount, Predicate<ItemStack> filter) {
        int remaining = amount;
        for (int i = Math.max(0, fromSlot); i < this.stacks.size() && remaining > 0; i++) {
            ItemStack stack = this.stacks.get(i);
            if (stack.isEmpty() || !filter.test(stack)) {
                continue;
            }
            int taken = Math.min(remaining, stack.getCount());
            stack.shrink(taken);
            remaining -= taken;
            if (stack.isEmpty()) {
                this.stacks.set(i, ItemStack.EMPTY);
            }
        }
        if (remaining < amount) {
            onChange();
        }
        return amount - remaining;
    }

    public boolean supportsBlockInsertion() {
        return true;
    }

    // 由 HandlerSlot 等 GUI 槽位转发；必须跨包可见（menu 包调用 blocks 包）。
    public void onChange() {
        this.changeListener.run();
    }

    public CompoundTag save(net.minecraft.core.HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        for (int i = 0; i < this.stacks.size(); i++) {
            ItemStack stack = this.stacks.get(i);
            if (!stack.isEmpty()) {
                CompoundTag entry = new CompoundTag();
                entry.putByte("Slot", (byte) i);
                stack.save(provider, entry);
                list.add(entry);
            }
        }
        CompoundTag tag = new CompoundTag();
        tag.put("Items", list);
        return tag;
    }

    public void load(CompoundTag tag, net.minecraft.core.HolderLookup.Provider provider) {
        for (int i = 0; i < this.stacks.size(); i++) {
            this.stacks.set(i, ItemStack.EMPTY);
        }
        ListTag list = tag.getList("Items", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            int slot = entry.getByte("Slot") & 255;
            // 存档兼容：新槽数可能小于旧存档里的下标（或列表被扩写），越界条目直接跳过。
            if (i >= this.getSlots() || slot >= this.getSlots()) {
                continue;
            }
            this.stacks.set(slot, ItemStack.parseOptional(provider, entry));
        }
    }

    public static ContainerItemHandler empty(int size, int limit) {
        return new ContainerItemHandler(size, limit, (slot, stack) -> true, (slot, stack) -> true);
    }

    public void dropAll(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        // 方块 onRemove 客户端/服务端都会触发；只有服务端才允许掉落，否则会造成物品复制假象。
        if (level == null || level.isClientSide) {
            return;
        }
        for (ItemStack stack : this.stacks) {
            if (!stack.isEmpty()) {
                net.minecraft.world.Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
        }
        for (int i = 0; i < this.stacks.size(); i++) {
            this.stacks.set(i, ItemStack.EMPTY);
        }
    }

    public static boolean stackFits(ItemStack slot, ItemStack stack, int limit) {
        return slot.isEmpty() || (ItemStack.isSameItemSameComponents(slot, stack) && slot.getCount() + stack.getCount() <= limit);
    }
}
