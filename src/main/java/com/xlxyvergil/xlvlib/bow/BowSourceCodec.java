package com.xlxyvergil.xlvlib.bow;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Ordered shot identity only. Ranks and resolved effects belong to impact time. */
final class BowSourceCodec {
    private BowSourceCodec() { }

    // Slot groups have at most 64 positions; group count and definitions per variant
    // are extensible. Allow 16 full groups, with an independent total trigger budget.
    static final int MAX_SOURCES = 1024;
    static final int MAX_TRIGGERS = 4096;
    static final int MAX_BYTES = 1024 * 1024;

    record Trigger(String definition, String type, boolean headshotOnly) { }
    record Slot(String group, int index, String variant, List<Trigger> triggers) {
        Slot { triggers = List.copyOf(triggers); }
    }
    record Shot(String weapon, List<Slot> sources) {
        Shot { sources = List.copyOf(sources); }
    }
    private record Position(String group, int index) { }

    static void require(boolean valid, String reason) {
        if (!valid) throw new IllegalArgumentException(reason);
    }

    private static void validate(Shot shot) {
        require(shot.sources().size() <= MAX_SOURCES, "too many source slots");
        checkString(shot.weapon(), 512);
        Set<Position> seen = new HashSet<>();
        int remaining = MAX_TRIGGERS;
        for (Slot slot : shot.sources()) {
            checkString(slot.group(), 512);
            checkString(slot.variant(), 512);
            require(slot.index() >= 0 && slot.index() < 64 && seen.add(new Position(slot.group(), slot.index())),
                    "invalid or repeated slot");
            require(!slot.triggers().isEmpty() && slot.triggers().size() <= remaining, "invalid trigger count");
            remaining -= slot.triggers().size();
            Set<String> definitions = new HashSet<>();
            for (Trigger trigger : slot.triggers()) {
                checkString(trigger.definition(), 512);
                checkString(trigger.type(), 128);
                require(definitions.add(trigger.definition()), "duplicate definition in slot");
            }
        }
    }

    private static void checkString(String value, int limit) {
        require(!value.isEmpty() && value.length() <= limit, "invalid identity length");
    }

    static CompoundTag encode(Shot shot) {
        validate(shot);
        CompoundTag result = new CompoundTag();
        result.putString("Weapon", shot.weapon());
        ListTag sources = new ListTag();
        for (Slot slot : shot.sources()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Group", slot.group());
            entry.putInt("Index", slot.index());
            entry.putString("Variant", slot.variant());
            ListTag triggers = new ListTag();
            for (Trigger trigger : slot.triggers()) {
                CompoundTag child = new CompoundTag();
                child.putString("Definition", trigger.definition());
                child.putString("Type", trigger.type());
                child.putBoolean("HeadshotOnly", trigger.headshotOnly());
                triggers.add(child);
            }
            entry.put("Triggers", triggers);
            sources.add(entry);
        }
        result.put("Sources", sources);
        require(result.sizeInBytes() <= MAX_BYTES, "NBT budget exceeded");
        return result;
    }

    static Shot decode(CompoundTag tag) {
        require(tag.size() == 2 && tag.contains("Weapon", Tag.TAG_STRING), "invalid shot");
        ListTag sources = compounds(tag, "Sources", MAX_TRIGGERS);
        boolean grouped = !sources.isEmpty() && sources.getCompound(0).contains("Triggers");
        List<Slot> slots = new ArrayList<>();
        int remaining = MAX_TRIGGERS;
        for (int i = 0; i < sources.size();) {
            require(slots.size() < MAX_SOURCES, "too many source slots");
            CompoundTag entry = sources.getCompound(i++);
            String group = entry.getString("Group");
            String variant = entry.getString("Variant");
            int index = entry.getInt("Index");
            require(entry.contains("Index", Tag.TAG_INT), "invalid slot index");
            List<Trigger> triggers = new ArrayList<>();
            if (grouped) {
                require(entry.size() == 4, "invalid source");
                ListTag children = compounds(entry, "Triggers", remaining);
                for (int j = 0; j < children.size(); j++) triggers.add(trigger(children.getCompound(j), 3));
            } else {
                // Old writers emitted adjacent definitions for each installed card.
                triggers.add(trigger(entry, 6));
                while (i < sources.size()) {
                    CompoundTag next = sources.getCompound(i);
                    if (!group.equals(next.getString("Group")) || !variant.equals(next.getString("Variant"))
                            || !next.contains("Index", Tag.TAG_INT) || index != next.getInt("Index")) break;
                    triggers.add(trigger(next, 6));
                    i++;
                }
            }
            remaining -= triggers.size();
            slots.add(new Slot(group, index, variant, triggers));
        }
        Shot shot = new Shot(tag.getString("Weapon"), slots);
        validate(shot);
        // Only traverse size after bounding depth, field set, counts and string lengths.
        require(tag.sizeInBytes() <= MAX_BYTES, "NBT budget exceeded");
        return shot;
    }

    private static ListTag compounds(CompoundTag parent, String key, int limit) {
        require(parent.get(key) instanceof ListTag, "missing list");
        ListTag list = (ListTag) parent.get(key);
        require(list.size() <= limit && (list.isEmpty() || list.getElementType() == Tag.TAG_COMPOUND), "invalid list");
        return list;
    }

    private static Trigger trigger(CompoundTag tag, int fields) {
        require(tag.size() == fields && tag.contains("HeadshotOnly", Tag.TAG_BYTE)
                && (tag.getByte("HeadshotOnly") & ~1) == 0, "invalid trigger");
        return new Trigger(tag.getString("Definition"), tag.getString("Type"), tag.getBoolean("HeadshotOnly"));
    }
}
