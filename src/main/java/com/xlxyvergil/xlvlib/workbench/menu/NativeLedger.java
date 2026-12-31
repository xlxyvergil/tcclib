package com.xlxyvergil.xlvlib.workbench.menu;

import com.xlxyvergil.xlvlib.modding.ModdingTransaction;
import java.util.*;
import java.util.function.*;

/** Menu-thread snapshot of host, projections, cursor and main inventory. No external callbacks on writes. */
final class NativeLedger<T> {
    private final List<Cell<T>> cells = new ArrayList<>();
    private final BiPredicate<T,T> same;
    private final UnaryOperator<T> copy;
    private boolean closed;
    record Cell<T>(Supplier<T> read, Consumer<T> write) {}
    NativeLedger(BiPredicate<T,T> same, UnaryOperator<T> copy) { this.same = same; this.copy = copy; }
    void bind(Supplier<T> read, Consumer<T> write) { cells.add(new Cell<>(read, write)); }
    void close(Runnable release) {
        if (closed) return;
        closed = true;
        release.run();
    }
    final class Plan {
        private final List<T> before = cells.stream().map(c -> copy.apply(c.read.get())).toList();
        final List<T> after = new ArrayList<>(before.stream().map(copy).toList());
        T original(int i) { return copy.apply(before.get(i)); }
        private boolean matches(List<T> expected) {
            for (int i = 0; i < cells.size(); i++)
                if (!same.test(cells.get(i).read.get(), expected.get(i))) return false;
            return true;
        }
        private void apply(List<T> target) {
            for (int i = 0; i < cells.size(); i++) {
                Cell<T> cell = cells.get(i);
                if (!same.test(cell.read.get(), target.get(i))) cell.write.accept(copy.apply(target.get(i)));
            }
        }
        boolean publish(BooleanSupplier valid, BooleanSupplier readBack) {
            if (closed || !valid.getAsBoolean() || !matches(before)) return false;
            return ModdingTransaction.writeOrRefund(() -> {
                apply(after);
                return !closed && readBack.getAsBoolean() && matches(after);
            }, () -> {
                apply(before);
                if (!matches(before)) throw new IllegalStateException("Teshin rollback failed");
            });
        }
    }
}
