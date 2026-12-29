package com.xlxyvergil.xlvlib.bow;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** Versioned, bounded persistence for a shot's immutable neutral parameters. */
public final class BowSnapshotData {
    private BowSnapshotData() { }

    private static final int MAX_TRIGGERED_EFFECTS = 32;

    private static double bound(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : 0.0;
    }

    private static Map<String, Double> sanitizeExtras(Map<String, Double> input) {
        if (input == null || input.isEmpty()) return Map.of();
        Map<String, Double> sorted = new TreeMap<>();
        for (Map.Entry<String, Double> entry : input.entrySet()) {
            String key = entry.getKey();
            Double value = entry.getValue();
            if (key == null || key.isEmpty() || key.length() > 128 || value == null || !Double.isFinite(value)) continue;
            if (sorted.size() >= 64 && !sorted.containsKey(key)) continue;
            sorted.put(key, bound(value, -1.0e6D, 1.0e6D));
        }
        return sorted.isEmpty() ? Map.of() : new LinkedHashMap<>(sorted);
    }

    private static List<BowContracts.TriggeredEffect> sanitizeTriggered(List<BowContracts.TriggeredEffect> input) {
        if (input == null || input.isEmpty()) return List.of();
        List<BowContracts.TriggeredEffect> result = new ArrayList<>();
        for (BowContracts.TriggeredEffect effect : input) {
            if (effect == null || effect.effectId() == null) continue;
            if (result.size() >= MAX_TRIGGERED_EFFECTS) break;
            int amplifier = Math.max(0, Math.min(127, effect.amplifier()));
            int duration = Math.max(1, effect.durationTicks());
            result.add(new BowContracts.TriggeredEffect(effect.effectId(), amplifier, duration, effect.headshotOnly()));
        }
        return result.isEmpty() ? List.of() : List.copyOf(result);
    }

    public static BowContracts.Snapshot sanitize(BowContracts.Snapshot s) {
        if (s == null || s.shooter() == null) return null;
        return new BowContracts.Snapshot(s.shooter(), bound(s.damageBonus(), -1, 100),
                bound(s.projectileSpeedBonus(), -1, 20), bound(s.drawSpeedBonus(), -0.95, 20),
                bound(s.extraArrows(), 0, 16), bound(s.penetration(), 0, 127),
                bound(s.headshotBonus(), 0, 100), sanitizeExtras(s.extras()),
                sanitizeTriggered(s.triggeredEffects()));
    }

    public static CompoundTag write(BowContracts.Snapshot original) {
        BowContracts.Snapshot s = sanitize(original);
        if (s == null) throw new IllegalArgumentException("snapshot requires shooter identity");
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 2);
        tag.putUUID("Shooter", s.shooter());
        tag.putDouble("Damage", s.damageBonus());
        tag.putDouble("ProjectileSpeed", s.projectileSpeedBonus());
        tag.putDouble("DrawSpeed", s.drawSpeedBonus());
        tag.putDouble("ExtraArrows", s.extraArrows());
        tag.putDouble("Penetration", s.penetration());
        tag.putDouble("Headshot", s.headshotBonus());
        CompoundTag extras = new CompoundTag();
        for (Map.Entry<String, Double> entry : s.extras().entrySet()) extras.putDouble(entry.getKey(), entry.getValue());
        tag.put("Extras", extras);
        if (!s.triggeredEffects().isEmpty()) {
            ListTag triggered = new ListTag();
            for (BowContracts.TriggeredEffect effect : s.triggeredEffects()) {
                CompoundTag entry = new CompoundTag();
                entry.putString("Effect", effect.effectId().toString());
                entry.putInt("Amplifier", effect.amplifier());
                entry.putInt("Duration", effect.durationTicks());
                entry.putBoolean("HeadshotOnly", effect.headshotOnly());
                triggered.add(entry);
            }
            tag.put("Triggered", triggered);
        }
        return tag;
    }

    public static BowContracts.Snapshot read(CompoundTag t) {
        if (t.getInt("Version") != 2 || !t.hasUUID("Shooter")) return null;
        String[] numbers = {"Damage", "ProjectileSpeed", "DrawSpeed", "ExtraArrows", "Penetration", "Headshot"};
        for (String key : numbers) if (!t.contains(key, Tag.TAG_ANY_NUMERIC)) return null;
        Map<String, Double> extras = new LinkedHashMap<>();
        if (t.contains("Extras", Tag.TAG_COMPOUND)) {
            CompoundTag extraTag = t.getCompound("Extras");
            for (String key : extraTag.getAllKeys()) {
                if (extraTag.contains(key, Tag.TAG_ANY_NUMERIC)) extras.put(key, extraTag.getDouble(key));
            }
        }
        List<BowContracts.TriggeredEffect> triggered = new ArrayList<>();
        if (t.contains("Triggered", Tag.TAG_LIST)) {
            ListTag list = t.getList("Triggered", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                ResourceLocation effectId = ResourceLocation.tryParse(entry.getString("Effect"));
                if (effectId == null || !entry.contains("Amplifier", Tag.TAG_ANY_NUMERIC)
                        || !entry.contains("Duration", Tag.TAG_ANY_NUMERIC)) continue;
                triggered.add(new BowContracts.TriggeredEffect(effectId, entry.getInt("Amplifier"),
                        entry.getInt("Duration"), entry.getBoolean("HeadshotOnly")));
            }
        }
        UUID id = t.getUUID("Shooter");
        return sanitize(new BowContracts.Snapshot(id, t.getDouble("Damage"), t.getDouble("ProjectileSpeed"),
                t.getDouble("DrawSpeed"), t.getDouble("ExtraArrows"), t.getDouble("Penetration"),
                t.getDouble("Headshot"), extras, triggered));
    }
}
