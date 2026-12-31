package com.xlxyvergil.xlvlib.workbench.menu;

import com.xlxyvergil.xlvlib.modding.*;
import com.xlxyvergil.xlvlib.modding.net.ModdingResultS2CPacket.Status;
import com.xlxyvergil.xlvlib.workbench.menu.NativeHostAdapter.*;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinActionContext.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.*;
import java.util.function.*;

/** One fixed, page-private host. Its NBT owns the cards; all other page slots are projections. */
final class NativeSession {
    final NativePage page;
    final int base;
    private final NativeHostAdapter adapter;
    private final Object token;
    private final SimpleContainer host = new SimpleContainer(1);
    private final SimpleContainer projection;
    private final NativeLedger<ItemStack> ledger = new NativeLedger<>(ItemStack::matches, ItemStack::copy);
    private final int cursor, inventory;
    private ItemStack baseline = ItemStack.EMPTY;
    private final BooleanSupplier valid;

    NativeSession(NativePage page, int base, Supplier<ItemStack> carried, Consumer<ItemStack> setCarried,
                  List<ItemStack> items, BooleanSupplier valid) {
        this.page = page;
        this.base = base;
        this.valid = valid;
        adapter = page.adapter();
        token = Objects.requireNonNull(adapter.generation());
        projection = new SimpleContainer(page.slots().size());
        ledger.bind(() -> host.getItem(0), s -> host.setItem(0, s));
        cursor = page.slots().size() + 1;
        inventory = cursor + 1;
        for (int i = 0; i < cursor - 1; i++) {
            int n = i;
            ledger.bind(() -> projection.getItem(n), s -> projection.setItem(n, s));
        }
        ledger.bind(carried, setCarried);
        for (int i = 0; i < 36; i++) {
            int n = i;
            ledger.bind(() -> items.get(n), s -> items.set(n, s));
        }
    }
    boolean current() { return token.equals(adapter.generation()); }
    ItemStack stack() { return host.getItem(0).copy(); }
    Slot slot(int local, int x, int y) {
        Slot result = new Slot(local == 0 ? host : projection, Math.max(0, local - 1), x, y) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
            @Override public boolean mayPickup(Player player) { return false; }
            @Override public ItemStack remove(int count) { return ItemStack.EMPTY; }
            @Override public boolean isActive() { return x != -10000; }
            @Override public int getMaxStackSize() { return 1; }
        };
        result.index = base + local;
        return result;
    }
    void finishInto(List<ItemStack> returns) {
        ledger.close(() -> {
            projection.clearContent();
            if (!host.isEmpty()) returns.add(host.removeItemNoUpdate(0));
            baseline = ItemStack.EMPTY;
        });
    }
    private HostView inspect(ItemStack item) {
        if (item.isEmpty()) return new HostView(NativeHostAdapter.Status.INVALID_HOST, List.of(), 0, 0, false);
        HostView view = adapter.inspect(item.copy());
        if (view.status() == NativeHostAdapter.Status.OK && (view.slots().size() != cursor - 1
                || view.used() < 0 || view.used() > view.capacity()
                || view.slots().stream().anyMatch(s -> s.card().getCount() > 1)))
            throw new IllegalStateException("Invalid projection for " + page.id());
        return view;
    }
    private static ItemStack card(HostView view, int i) {
        return view.slots().isEmpty() ? ItemStack.EMPTY : view.slots().get(i).card();
    }
    private boolean consistent(HostView view) {
        for (int i = 0; i < cursor - 1; i++)
            if (!ItemStack.matches(projection.getItem(i), card(view, i))) return false;
        return true;
    }
    private boolean publish(NativeLedger<ItemStack>.Plan plan, HostView next) {
        for (int i = 0; i < cursor - 1; i++) plan.after.set(i + 1, card(next, i));
        ItemStack expected = plan.after.get(0).copy();
        boolean ok = plan.publish(() -> valid.getAsBoolean() && current() && ItemStack.matches(baseline, host.getItem(0)),
                () -> {
                    HostView read = inspect(stack());
                    if (read.slots().size() != next.slots().size()) return false;
                    for (int i = 0; i < read.slots().size(); i++) {
                        var a = read.slots().get(i);
                        var b = next.slots().get(i);
                        if (a.locked() != b.locked() || a.polarity() != b.polarity() || !a.quote().equals(b.quote())
                                || a.bonus() != b.bonus() || !ItemStack.matches(a.card(), b.card())) return false;
                    }
                    return read.status() == next.status() && read.used() == next.used() && read.capacity() == next.capacity()
                            && read.catalyzed() == next.catalyzed() && consistent(read) && current() && valid.getAsBoolean();
                });
        if (ok) baseline = expected;
        return ok;
    }
    private static Status map(NativeHostAdapter.Status status) {
        return switch (status) {
            case READ_ONLY -> Status.READ_ONLY_MODS;
            case LOCKED, INVALID_SLOT -> Status.INVALID_SLOT;
            case NO_CHANGE -> Status.NO_CHANGE;
            case ALREADY_CATALYZED -> Status.ALREADY_CATALYZED;
            default -> Status.INVALID_STATE;
        };
    }
    private record Preview(Status status, ItemStack host, HostView view, ItemStack unload) {
        Preview(Status failure) { this(failure, ItemStack.EMPTY, null, ItemStack.EMPTY); }
    }
    private Preview preview(ItemStack old, HostView before, Edit edit) {
        if (before.status() != NativeHostAdapter.Status.OK) return new Preview(map(before.status()));
        int target = edit instanceof Replace r ? r.ordinal() : edit instanceof Polarize p ? p.ordinal() : -1;
        if (edit instanceof Catalyze && before.catalyzed()) return new Preview(Status.ALREADY_CATALYZED);
        if (target >= 0 && before.slots().get(target).locked()) return new Preview(Status.INVALID_SLOT);
        if (edit instanceof Polarize p) {
            if (!page.slots().get(target).polarizable() || p.polarity() == null || p.polarity() == ModdingPolarity.NONE)
                return new Preview(Status.INVALID_SLOT);
            if (before.slots().get(target).polarity() == p.polarity()) return new Preview(Status.NO_CHANGE);
        }
        Proposal staged = adapter.stage(old.copy(), edit);
        if (staged.status() != NativeHostAdapter.Status.OK) return new Preview(map(staged.status()));
        ItemStack candidate = staged.candidate();
        Preview bad = new Preview(Status.INVALID_STATE);
        if (candidate.getCount() != 1 || !ItemStack.isSameItem(old, candidate) || !adapter.accepts(candidate.copy())) return bad;
        HostView next = inspect(candidate);
        if (next.status() != NativeHostAdapter.Status.OK || next.catalyzed() != (before.catalyzed() || edit instanceof Catalyze)) return bad;
        ItemStack unload = ItemStack.EMPTY;
        if (staged.unloadOrdinal() != -1) {
            if (!(edit instanceof Polarize) || target != staged.unloadOrdinal()
                    || !before.slots().get(target).quote().countsTowardCapacity()) return bad;
            unload = card(before, target);
            if (unload.isEmpty()) return bad;
        }
        for (int i = 0; i < cursor - 1; i++) {
            var a = before.slots().get(i);
            var b = next.slots().get(i);
            ItemStack expected = i == target && edit instanceof Replace r ? r.card()
                    : i == staged.unloadOrdinal() ? ItemStack.EMPTY : a.card();
            if (!ItemStack.matches(expected, b.card()) || a.locked() != b.locked()
                    || b.polarity() != (i == target && edit instanceof Polarize p ? p.polarity() : a.polarity())) return bad;
        }
        return new Preview(Status.OK, candidate, next, unload);
    }
    Status paid(Item material, ResourceLocation group, int index, ModdingPolarity polarity, Consumer<ItemStack> overflow) {
        var plan = ledger.new Plan();
        ItemStack old = plan.original(0);
        HostView before = inspect(old);
        if (!consistent(before)) return Status.INVALID_STATE;
        Edit edit = new Catalyze();
        if (group != null) {
            var spec = page.slots().stream().filter(s -> s.group().equals(group) && s.index() == index).findFirst().orElse(null);
            if (spec == null || !spec.polarizable()) return Status.INVALID_SLOT;
            edit = new Polarize(spec.ordinal(), polarity);
        }
        Preview next = preview(old, before, edit);
        if (next.status != Status.OK) return next.status;
        // Debit the draft only. The same snapshot commits (or restores) host, materials and return slot.
        var items = plan.after.subList(inventory, inventory + 36);
        if (ModdingMaterials.count(items, material) == 0 || !ModdingMaterials.consumeOne(items, material))
            return group == null ? Status.NO_CATALYST : Status.NO_FORMA;
        plan.after.set(0, next.host);
        ItemStack extra = next.unload;
        if (!extra.isEmpty()) for (int i = 0; i < items.size(); i++) if (items.get(i).isEmpty()) {
            items.set(i, extra); extra = ItemStack.EMPTY; break;
        }
        if (!publish(plan, next.view)) return Status.INVALID_STATE;
        if (!extra.isEmpty()) overflow.accept(extra);
        return Status.OK;
    }
    boolean exchange(Exchange request) {
        int index = request.index();
        boolean hot = request.operation() == Operation.HOTBAR;
        if (index < 0 || index >= switch (request.endpoint()) { case HOST -> 1; case INVENTORY -> 36; case INSTALLED -> cursor - 1; }
                || (hot ? request.hotbar() < 0 || request.hotbar() > 8 : request.hotbar() != -1)) return false;
        var plan = ledger.new Plan();
        ItemStack old = plan.original(0);
        HostView before = inspect(old);
        if (!consistent(before)) return false;
        int other = hot ? inventory + request.hotbar() : cursor;
        boolean shift = request.operation() == Operation.SHIFT;
        if (request.endpoint() == Endpoint.INVENTORY) {
            int source = inventory + index;
            ItemStack input = plan.original(source);
            if (!shift) {
                if (source == other) return false;
                Collections.swap(plan.after, source, other);
                return publish(plan, before);
            }
            if (input.getCount() != 1) return false;
            if (old.isEmpty() && adapter.accepts(input.copy())) {
                Collections.swap(plan.after, 0, source);
                return publish(plan, inspect(input));
            }
            for (int i = 0; i < before.slots().size(); i++) {
                if (!card(before, i).isEmpty()) continue;
                Preview next = preview(old, before, new Replace(i, input));
                if (next.status != Status.OK) continue;
                plan.after.set(0, next.host); plan.after.set(source, ItemStack.EMPTY);
                return publish(plan, next.view);
            }
            return false;
        }
        if (shift) {
            other = inventory;
            while (other < inventory + 36 && !plan.after.get(other).isEmpty()) other++;
            if (other == inventory + 36) return false;
        }
        ItemStack incoming = plan.original(other);
        if (incoming.getCount() > 1) return false;
        if (request.endpoint() == Endpoint.HOST) {
            if (incoming.isEmpty() ? old.isEmpty() : !adapter.accepts(incoming.copy())) return false;
            Collections.swap(plan.after, 0, other);
            return publish(plan, inspect(incoming));
        }
        ItemStack displaced = card(before, index);
        if (incoming.isEmpty() && displaced.isEmpty()) return false;
        Preview next = preview(old, before, new Replace(index, incoming));
        if (next.status != Status.OK) return false;
        plan.after.set(0, next.host); plan.after.set(other, displaced);
        return publish(plan, next.view);
    }
}
