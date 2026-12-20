package com.xlxyvergil.tcclib.currency;

/**
 * 内融核心（Endo）数量账本：工作台池与容器共用的内融核心增减 / 封顶 / 扣除 / 返还原语。
 *
 * <p>余额恒在 {@code [0, Long.MAX_VALUE]}：入账饱和到上限并返回实际接受量；扣除不足时
 * 什么都不改并返回 {@code false}；返还即入账（上限 {@code Long.MAX_VALUE}）。</p>
 */
public final class EndoLedger {

    private long balance;
    private final Runnable onChange;

    public EndoLedger(Runnable onChange) {
        this.onChange = onChange;
    }

    public long balance() {
        return this.balance;
    }

    /** 累加（封顶到 Long.MAX_VALUE），返回实际接受的量。 */
    public long deposit(long amount) {
        if (amount <= 0L) {
            return 0L;
        }
        long room = Long.MAX_VALUE - this.balance;
        if (room <= 0L) {
            return 0L;
        }
        long accepted = Math.min(room, amount);
        this.balance += accepted;
        this.notifyChanged();
        return accepted;
    }

    /** 扣除：余额不足返回 false 且不修改；成功返回 true。 */
    public boolean withdraw(long amount) {
        if (amount <= 0L || this.balance < amount) {
            return false;
        }
        this.balance -= amount;
        this.notifyChanged();
        return true;
    }

    /** 返还：等价于入账，返回实际接受量。 */
    public long refund(long amount) {
        return this.deposit(amount);
    }

    /** 读档用：静默设置余额（不发变更通知）。 */
    public void setSilently(long amount) {
        this.balance = Math.max(0L, amount);
    }

    /** 直接设置余额（钳到非负，发变更通知）。 */
    public void set(long amount) {
        long clamped = Math.max(0L, amount);
        if (clamped != this.balance) {
            this.balance = clamped;
            this.notifyChanged();
        }
    }

    private void notifyChanged() {
        if (this.onChange != null) {
            this.onChange.run();
        }
    }
}
