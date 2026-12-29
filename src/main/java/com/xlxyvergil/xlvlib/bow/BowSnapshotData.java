package com.xlxyvergil.xlvlib.bow;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** Versioned, bounded persistence for a shot's immutable neutral parameters. */
public final class BowSnapshotData {
    private BowSnapshotData() { }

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

    public static BowContracts.Snapshot sanitize(BowContracts.Snapshot s) {
        if (s == null || s.shooter() == null) return null;
        return new BowContracts.Snapshot(s.shooter(), bound(s.damageBonus(), -1, 100),
                bound(s.projectileSpeedBonus(), -1, 20), bound(s.drawSpeedBonus(), -0.95, 20),
                bound(s.extraArrows(), 0, 16), bound(s.penetration(), 0, 127),
                bound(s.headshotBonus(), 0, 100), sanitizeExtras(s.extras()));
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
        UUID id = t.getUUID("Shooter");
        return sanitize(new BowContracts.Snapshot(id, t.getDouble("Damage"), t.getDouble("ProjectileSpeed"),
                t.getDouble("DrawSpeed"), t.getDouble("ExtraArrows"), t.getDouble("Penetration"),
                t.getDouble("Headshot"), extras));
    }
}
