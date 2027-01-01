package com.xlxyvergil.xlvlib.workbench.menu;

import com.xlxyvergil.xlvlib.modding.ModdingCapacity.SlotQuote;
import com.xlxyvergil.xlvlib.modding.ModdingPolarity;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Objects;

/** Pure page-local adapter. Never owns a live stack, inventory, material debit or packet. */
public interface NativeHostAdapter {
    /** Recognize a single host by type, including read-only damaged hosts. */
    boolean accepts(ItemStack host);
    /** Compare successive tokens with equals; even an equal-content reload must change the token. */
    Object generation();
    /** Both logical sides on their main thread. */
    HostView inspect(ItemStack host);
    /** Server main thread only. Revalidate a copy; return a candidate, never publish. */
    Proposal stage(ItemStack expected, Edit edit);

    /** How the panel formats a stat amount: percentages of base or flat points. */
    enum StatFormat { PERCENT, FLAT }

    /** One aggregated bonus shown in the left stats column of a native page. */
    record Stat(Holder<Attribute> attribute, double amount, StatFormat format) {
        public Stat {
            Objects.requireNonNull(attribute);
            Objects.requireNonNull(format);
        }
    }

    /** Read-only bonus summary for the panel column; empty for pages without stats. Default keeps old adapters valid. */
    default List<Stat> stats(ItemStack host) { return List.of(); }

    /** Item consumed once for capacity doubling on this page. Default is the library's Orokin Catalyst. */
    default net.minecraft.world.item.Item catalyzeMaterial() {
        return com.xlxyvergil.xlvlib.registry.LibContent.OROKIN_CATALYST.get();
    }

    enum Status { OK, INVALID_HOST, READ_ONLY, INVALID_SLOT, LOCKED, INVALID_CARD,
                  OVER_CAPACITY, NO_CHANGE, ALREADY_CATALYZED, INVALID_STATE }

    /** Capacity bonuses are separate from spend quotes and never clamped by SlotQuote. */
    record SlotView(ItemStack card, boolean locked, ModdingPolarity polarity, SlotQuote quote, long bonus) {
        public SlotView {
            card = card.copy();
            Objects.requireNonNull(polarity);
            Objects.requireNonNull(quote);
        }
        @Override public ItemStack card() { return card.copy(); }
    }

    /** OK: one entry per ordinal. Failure: no projections; the whole host remains retrievable. */
    record HostView(Status status, List<SlotView> slots, long used, long capacity, boolean catalyzed) {
        public HostView {
            Objects.requireNonNull(status);
            slots = List.copyOf(slots);
            if (status != Status.OK && !slots.isEmpty()) throw new IllegalArgumentException("failed view has slots");
        }
    }

    sealed interface Edit permits Replace, Polarize, Catalyze {}
    record Replace(int ordinal, ItemStack card) implements Edit {
        public Replace { card = card.copy(); }
        @Override public ItemStack card() { return card.copy(); }
    }
    record Polarize(int ordinal, ModdingPolarity polarity) implements Edit {}
    record Catalyze() implements Edit {}

    /** unloadOrdinal = -1 except a successful polarize auto-unloading its own target. */
    record Proposal(Status status, ItemStack candidate, int unloadOrdinal) {
        public Proposal {
            Objects.requireNonNull(status);
            candidate = candidate.copy();
            if (status != Status.OK && (!candidate.isEmpty() || unloadOrdinal != -1))
                throw new IllegalArgumentException("failed proposal has output");
        }
        @Override public ItemStack candidate() { return candidate.copy(); }
    }
}
