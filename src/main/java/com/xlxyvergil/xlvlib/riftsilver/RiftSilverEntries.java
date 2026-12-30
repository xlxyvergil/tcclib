package com.xlxyvergil.xlvlib.riftsilver;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantStacks;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** One immutable snapshot of all namespace contributions; variant checks are deferred until use. */
public final class RiftSilverEntries extends SimpleJsonResourceReloadListener {
    public static final String RESOURCE_PATH = "rift_silver/entries.json";
    public static final RiftSilverEntries INSTANCE = new RiftSilverEntries();
    public record Entry(ResourceLocation item, ResourceLocation variant, long weight) { }
    public record Contributor(ResourceLocation resource, List<Entry> entries) {
        public Contributor { entries = List.copyOf(entries); }
    }
    private volatile List<Contributor> snapshot = List.of();
    private RiftSilverEntries() { super(new Gson(), "rift_silver"); }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager manager, ProfilerFiller profiler) {
        List<Contributor> next = new ArrayList<>();
        for (var source : new TreeMap<>(objects).entrySet()) {
            if (!source.getKey().getPath().equals("entries")) continue;
            List<Entry> entries = new ArrayList<>();
            try {
                JsonObject root = source.getValue().getAsJsonObject();
                for (JsonElement element : root.getAsJsonArray("entries")) {
                    try {
                        JsonObject object = element.getAsJsonObject();
                        if (!object.get("item").isJsonPrimitive() || !object.getAsJsonPrimitive("item").isString()
                                || !object.get("variant").isJsonPrimitive() || !object.getAsJsonPrimitive("variant").isString()) throw new IllegalArgumentException("item/variant must be strings");
                        String itemText = object.get("item").getAsString();
                        String variantText = object.get("variant").getAsString();
                        ResourceLocation item = itemText.contains(":") ? ResourceLocation.tryParse(itemText) : null;
                        ResourceLocation variant = variantText.contains(":") ? ResourceLocation.tryParse(variantText) : null;
                        JsonElement weight = object.get("weight");
                        if (item == null || variant == null) throw new IllegalArgumentException("invalid id");
                        int value = Weights.parse(weight);
                        entries.add(new Entry(item, variant, value));
                    } catch (RuntimeException ex) {
                        Xlvlib.LOGGER.warn("Invalid rift silver entry in {}: {}", source.getKey(), ex.toString());
                    }
                }
                next.add(new Contributor(source.getKey(), entries));
            } catch (RuntimeException ex) {
                Xlvlib.LOGGER.warn("Invalid rift silver resource {}: {}", source.getKey(), ex.toString());
            }
        }
        snapshot = List.copyOf(next);
    }

    /** Pure parsing and boundary selection, usable without initializing Minecraft. */
    static final class Weights {
        static int parse(JsonElement value) {
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
                    || !value.getAsString().matches("[1-9][0-9]*")) throw new IllegalArgumentException("invalid weight");
            return Integer.parseInt(value.getAsString());
        }
        static int index(List<Integer> ends, int roll) {
            for (int i = 0; i < ends.size(); i++) if (roll < ends.get(i)) return i;
            return -1;
        }
    }

    /** 一条通过当前全部校验的条目：原始条目 + 已构造好的产物栈。 */
    public record Resolved(Entry entry, ItemStack stack) { }

    /** 当前有效池：抽取顺序的条目与总权重；抽取与 JEI 展示共用同一套口径。 */
    public record Pool(List<Resolved> entries, int totalWeight) {
        public Pool { entries = List.copyOf(entries); }
    }

    /** Build the current valid pool (same validation and order as {@link #draw}). */
    public Pool buildPool() {
        List<Resolved> resolved = new ArrayList<>();
        int total = 0;
        for (Contributor source : snapshot) for (Entry entry : source.entries()) {
            try {
                if (!BuiltInRegistries.ITEM.containsKey(entry.item())) throw new IllegalArgumentException("missing item");
                Item item = BuiltInRegistries.ITEM.get(entry.item());
                if (!(item instanceof WeaponModItem mod)) throw new IllegalArgumentException("invalid item");
                ItemStack candidate = ItemVariantStacks.of(item, entry.variant());
                if (candidate.isEmpty() || mod.profileOf(candidate) == null) throw new IllegalArgumentException("invalid host or variant");
                int next = Math.addExact(total, (int) entry.weight());
                resolved.add(new Resolved(entry, candidate));
                total = next;
            } catch (RuntimeException ex) {
                Xlvlib.LOGGER.warn("Skipping rift silver entry {} / {} in {}: {}", entry.item(), entry.variant(), source.resource(), ex.toString());
            }
        }
        return new Pool(resolved, total);
    }

    /** 当前有效条目的同步快照（服务端在数据包同步时下发给客户端，供 JEI 展示概率）。 */
    public List<RiftSilverSynced.Entry> syncedEntries() {
        List<Resolved> resolved = buildPool().entries();
        List<RiftSilverSynced.Entry> list = new ArrayList<>(resolved.size());
        for (Resolved entry : resolved) {
            list.add(new RiftSilverSynced.Entry(entry.entry().item(), entry.entry().variant(), (int) entry.entry().weight()));
        }
        return List.copyOf(list);
    }

    /** Build the current valid pool first, then perform exactly one weighted draw. */
    public ItemStack draw(RandomSource random) {
        Pool pool = buildPool();
        if (pool.totalWeight() == 0) return ItemStack.EMPTY;
        List<Integer> ends = new ArrayList<>(pool.entries().size());
        int total = 0;
        for (Resolved resolved : pool.entries()) {
            total += (int) resolved.entry().weight();
            ends.add(total);
        }
        int roll = random.nextInt(pool.totalWeight());
        int selected = Weights.index(ends, roll);
        return selected < 0 ? ItemStack.EMPTY : pool.entries().get(selected).stack();
    }
}
