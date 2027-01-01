package com.xlxyvergil.xlvlib.riven;

import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.weapon.WeaponModNbt;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Display-only network boundary: type, aggregate weight and one marked sample, never pool definitions. */
public final class RivenDisplaySnapshot {
    public static final String DISPLAY_KEY = "xlvlib_riven_display";
    public static final String CHANCE_KEY = "xlvlib_riven_display_chance";
    private static volatile List<Entry> current = List.of();
    private RivenDisplaySnapshot() { }

    public record Entry(ResourceLocation type, double weight, ItemStack sample) {
        public Entry {
            if (type == null || !type.getNamespace().equals("xlvlib") || !Double.isFinite(weight) || weight <= 0
                    || sample == null || sample.isEmpty() || sample.getCount() != 1
                    || !sample.is(com.xlxyvergil.xlvlib.registry.LibContent.RIVEN.get()) || !type.equals(WeaponModNbt.readVariantId(sample))
                    || !isDisplay(sample)) throw new IllegalArgumentException("Invalid riven display entry");
            double chance = ItemNbtHelper.getTag(sample).getDouble(CHANCE_KEY);
            ItemStack clean = new ItemStack(com.xlxyvergil.xlvlib.registry.LibContent.RIVEN.get());
            WeaponModNbt.writeVariant(clean, type, RivenData.SERIES_ID);
            ItemNbtHelper.updateTag(clean, tag -> {
                tag.putBoolean(DISPLAY_KEY, true);
                if (Double.isFinite(chance) && chance >= 0 && chance <= 1) tag.putDouble(CHANCE_KEY, chance);
            });
            sample = clean;
        }
        @Override public ItemStack sample() { return sample.copy(); }
    }

    public static boolean isDisplay(ItemStack stack) {
        return stack != null && !stack.isEmpty() && ItemNbtHelper.getTag(stack).getBoolean(DISPLAY_KEY);
    }

    /** Called on server after candidate validation. One deterministic sample per complete type ID. */
    public static List<Entry> createServerSnapshot() {
        Map<ResourceLocation, Double> weights = RivenPoolManager.revealWeights();
        if (weights.isEmpty()) return List.of();
        double total = 0;
        for (double weight : weights.values()) total += weight;
        if (!Double.isFinite(total) || total <= 0) return List.of();
        Map<ResourceLocation, RivenPoolManager.Candidate> first = new TreeMap<>();
        for (var candidate : RivenPoolManager.candidates()) first.putIfAbsent(candidate.type(), candidate);
        List<Entry> result = new ArrayList<>();
        for (var weight : new TreeMap<>(weights).entrySet()) {
            ItemStack sample = RivenGenerator.sample(first.get(weight.getKey()));
            if (sample.isEmpty()) return List.of();
            double chance = weight.getValue() / total;
            ItemNbtHelper.updateTag(sample, tag -> tag.putDouble(CHANCE_KEY, chance));
            result.add(new Entry(weight.getKey(), weight.getValue(), sample));
        }
        return List.copyOf(result);
    }

    /** Atomic replacement after a complete validated network generation; an empty list clears stale data. */
    public static void publish(List<Entry> entries) {
        TreeMap<ResourceLocation, Entry> ordered = new TreeMap<>();
        double total = 0;
        for (Entry entry : entries) {
            Entry copy = new Entry(entry.type(), entry.weight(), entry.sample());
            if (ordered.putIfAbsent(copy.type(), copy) != null) throw new IllegalArgumentException("Duplicate riven type");
            total += copy.weight();
            if (!Double.isFinite(total)) throw new IllegalArgumentException("Riven weight overflow");
        }
        List<Entry> checked = new ArrayList<>();
        for (Entry entry : ordered.values()) {
            ItemStack sample = entry.sample();
            double chance = entry.weight() / total;
            ItemNbtHelper.updateTag(sample, tag -> tag.putDouble(CHANCE_KEY, chance));
            checked.add(new Entry(entry.type(), entry.weight(), sample));
        }
        current = List.copyOf(checked);
    }

    public static List<Entry> snapshot() { return current; }
    public static void clear() { current = List.of(); }
}
