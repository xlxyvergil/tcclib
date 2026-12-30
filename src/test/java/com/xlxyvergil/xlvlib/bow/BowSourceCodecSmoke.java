package com.xlxyvergil.xlvlib.bow;

import java.util.List;
import java.util.stream.IntStream;

/** Standalone smoke-test entry point, not a JUnit test. */
public final class BowSourceCodecSmoke {
    public static void main(String[] args) {
        var triggers = IntStream.range(0, 33)
                .mapToObj(i -> new BowSourceCodec.Trigger("test:d" + i, "on_hit", false)).toList();
        var slot = new BowSourceCodec.Slot("test:group", 0, "test:variant", triggers);
        var shot = new BowSourceCodec.Shot("minecraft:bow", List.of(slot));
        if (!shot.equals(BowSourceCodec.decode(BowSourceCodec.encode(shot)))) {
            throw new AssertionError("Single-slot source round trip lost identity or order");
        }
        var second = new BowSourceCodec.Slot(slot.group(), 1, slot.variant(), triggers);
        var multi = new BowSourceCodec.Shot(shot.weapon(), List.of(slot, second));
        if (!multi.equals(BowSourceCodec.decode(BowSourceCodec.encode(multi)))) throw new AssertionError("multiple slots");
        var legacy = new net.minecraft.nbt.CompoundTag();
        legacy.putString("Weapon", shot.weapon());
        var sources = new net.minecraft.nbt.ListTag();
        legacy.put("Sources", sources);
        for (var t : triggers.subList(0, 2)) {
            var entry = new net.minecraft.nbt.CompoundTag();
            entry.putString("Group", slot.group());
            entry.putInt("Index", slot.index());
            entry.putString("Variant", slot.variant());
            entry.putString("Definition", t.definition());
            entry.putString("Type", t.type());
            entry.putBoolean("HeadshotOnly", t.headshotOnly());
            sources.add(entry);
        }
        if (!BowSourceCodec.decode(legacy).sources().get(0).triggers().equals(triggers.subList(0, 2)))
            throw new AssertionError("legacy sources");
        sources.add(new net.minecraft.nbt.CompoundTag());
        try {
            BowSourceCodec.decode(legacy);
            throw new AssertionError("accepted malformed suffix");
        } catch (IllegalArgumentException expected) { }
        try {
            var huge = new BowSourceCodec.Slot(slot.group(), 0, slot.variant(),
                    java.util.Collections.nCopies(BowSourceCodec.MAX_TRIGGERS + 1, triggers.get(0)));
            BowSourceCodec.encode(new BowSourceCodec.Shot(shot.weapon(), List.of(huge)));
            throw new AssertionError("accepted excess triggers");
        } catch (IllegalArgumentException expected) { }
    }
}
