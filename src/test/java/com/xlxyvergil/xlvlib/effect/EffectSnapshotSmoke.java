package com.xlxyvergil.xlvlib.effect;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Standalone regression entry point. No game registry bootstrap required. */
public final class EffectSnapshotSmoke {
    public static void main(String[] args) {
        stacks();
        snapshots();
        System.out.println("EffectSnapshotSmoke passed");
    }

    private static void stacks() {
        String entry = """
                {"trigger":"owner_kill","effects_by_rank":{"0":"test:a","1":"test:b"},
                 "max_stacks":256,"duration_seconds":1.1,"legacy_effects":["test:c"]}
                """;
        JsonObject raw = new JsonObject();
        List<Integer> bad = new ArrayList<>();
        raw.addProperty(StackEffectDefinitions.KEY, 1);
        StackEffectDefinitions.parseEntries(raw, 1, s -> true, (index, reason) -> bad.add(index));
        raw.add(StackEffectDefinitions.KEY, JsonParser.parseString("[" + entry + ",null,"
                + entry.replace("test:b", "test:missing") + "," + entry.replace("test:c", "test:missing") + "," + entry + "]"));
        try {
            StackEffectDefinitions.parse(raw, 1, s -> true);
            throw new AssertionError("strict parsing accepted null");
        } catch (IllegalArgumentException expected) { }
        var entries = StackEffectDefinitions.parseEntries(raw, 1, "owner_kill"::equals, (index, reason) -> bad.add(index));
        Integer amplifier = null;
        for (var item : entries) {
            try {
                var resolved = StackEffectPreflight.resolve(item.definition(), 0, id -> id.equals("test:missing") ? null : id);
                check(resolved.selected().equals("test:a"));
                amplifier = StackEffectPreflight.nextAmplifier(amplifier, item.definition().maxStacks());
            } catch (IllegalArgumentException expected) {
                bad.add(item.index());
            }
        }
        check(bad.equals(List.of(-1, 1, 2, 3)) && Integer.valueOf(1).equals(amplifier));
        check(StackEffectPreflight.resolve(entries.get(0).definition(), 1, id -> id).selected().equals("test:b"));
        check(StackEffectPreflight.nextAmplifier(254, 256) == 255 && StackEffectPreflight.nextAmplifier(255, 256) == 255);
    }

    private static void snapshots() {
        class TestSource extends ItemVariantDatapackSource {
            TestSource() { super("snapshot_smoke"); }
            void reload(ResourceLocation key, JsonObject data) { apply(Map.of(key, data), null, null); }
        }
        var source = new TestSource();
        ItemVariantDatapackSource.register(source);
        var id = ResourceLocation.tryParse("test:variant");
        var raw = JsonParser.parseString("""
                {"series":"smoke","translationKey":"test.name","rarity":"test:common","icon":"test:icon",
                 "modelPredicateValue":1,"maxLevel":1,
                 "xlvlib_triggered_effects":[{"id":"test:one","type":"test:late","effect":"test:unknown",
                 "baseLevel":1,"levelsPerRank":1,"params":{"durationSeconds":1}}]}
                """).getAsJsonObject();
        AtomicInteger reads = new AtomicInteger();
        ItemVariantDatapackSource.Field<Integer> field = (json, max) -> {
            reads.incrementAndGet();
            check(json.get("maxLevel").getAsInt() == max);
            return max;
        };
        source.reload(id, raw);
        raw.addProperty("maxLevel", 2);
        source.rawJson(id).remove("maxLevel");
        for (int n = 0; n < 100; n++) check(ItemVariantDatapackSource.field(id, field) == 1);
        check(reads.get() == 1);
        var identity = ItemVariantDatapackSource.findRawJson(id);
        check(identity != null && identity == ItemVariantDatapackSource.findRawJson(id));
        AtomicInteger lookups = new AtomicInteger();
        check(TriggeredEffects.resolve(id, effect -> { lookups.incrementAndGet(); return null; }).status() == TriggeredEffects.Status.INVALID);
        check(lookups.get() == 0);
        TriggeredEffects.registerType("test:late", Component.literal("Late"));
        for (int n = 0; n < 2; n++) TriggeredEffects.resolve(id, effect -> { lookups.incrementAndGet(); return null; });
        check(lookups.get() == 2);
        source.applySnapshot(Map.of(id, raw), "replacement");
        check(ItemVariantDatapackSource.field(id, field) == 2 && reads.get() == 2);
        source.applySnapshot(Map.of(), "empty");
        check(ItemVariantDatapackSource.field(id, field) == null);
        source.applySnapshot(Map.of(id, raw), "restored");
        check(ItemVariantDatapackSource.field(id, field) == 2 && reads.get() == 3);
        source.clear();
        check(ItemVariantDatapackSource.field(id, field) == null);
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }
}
