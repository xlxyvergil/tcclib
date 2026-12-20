package com.xlxyvergil.tcclib.currency;

/**
 * {@link IKuvaStorage} 的默认实现：
 * 能力对象长期持有在方块实体里，任何真实变更后回调 {@code onChange}（由方块实体触发
 * {@code setChanged()} 与方块更新）。
 */
public class KuvaStorage implements IKuvaStorage {

    private final long capacity;
    private final Runnable onChange;

    private long kuva;

    public KuvaStorage(long capacity, Runnable onChange) {
        this.capacity = Math.max(0L, capacity);
        this.onChange = onChange;
    }

    @Override
    public long getKuva() {
        return this.kuva;
    }

    @Override
    public void setKuva(long amount) {
        long clamped = clamp(amount);
        if (clamped == this.kuva) {
            return;
        }
        this.kuva = clamped;
        onContentsChanged();
    }

    /**
     * 读档用：直接写入且不通知 listener。
     *
     * <p>读档期间发方块更新没有意义（区块还没进场），也会让每个工作台在读档时多排一次包；
     * NBT 反序列化后由区块自身标脏。
     */
    public void setKuvaSilently(long amount) {
        this.kuva = clamp(amount);
    }

    @Override
    public long getCapacity() {
        return this.capacity;
    }

    @Override
    public long insert(long amount, boolean simulate) {
        if (amount <= 0L || !canInsert()) {
            return 0L;
        }
        long accepted = Math.min(amount, this.capacity - this.kuva);
        if (accepted <= 0L) {
            return 0L;
        }
        if (!simulate) {
            this.kuva += accepted;
            onContentsChanged();
        }
        return accepted;
    }

    @Override
    public long extract(long amount, boolean simulate) {
        if (!canExtract() || amount <= 0L) {
            return 0L;
        }
        long taken = Math.min(amount, this.kuva);
        if (taken <= 0L) {
            return 0L;
        }
        if (!simulate) {
            this.kuva -= taken;
            onContentsChanged();
        }
        return taken;
    }

    @Override
    public boolean canExtract() {
        return false;
    }

    @Override
    public boolean canInsert() {
        return true;
    }

    private void onContentsChanged() {
        if (this.onChange != null) {
            this.onChange.run();
        }
    }

    private long clamp(long amount) {
        if (amount <= 0L) {
            return 0L;
        }
        return Math.min(amount, this.capacity);
    }
}
