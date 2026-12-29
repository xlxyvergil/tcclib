package com.xlxyvergil.xlvlib.bow;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import java.util.UUID;

/** Versioned, bounded persistence for a shot's immutable neutral parameters. */
public final class BowSnapshotData {
    private BowSnapshotData() { }

    private static double bound(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : 0.0;
    }

    public static BowContracts.Snapshot sanitize(BowContracts.Snapshot s) {
        if (s == null || s.shooter() == null || (s.broadheadActive() && !Double.isFinite(s.broadheadDistance()))) return null;
        return new BowContracts.Snapshot(s.shooter(), bound(s.damageBonus(), -1, 100),
                bound(s.projectileSpeedBonus(), -1, 20), bound(s.drawSpeedBonus(), -0.95, 20),
                bound(s.extraArrows(), 0, 16), bound(s.penetration(), 0, 127),
                bound(s.headshotBonus(), 0, 100), bound(s.primaryCritBonus(), 0, 100),
                s.broadheadActive(), bound(s.broadheadDistance(), 0, 100000),
                bound(s.spectralBonus(), 0, 100), bound(s.harmfulEffectBonus(), 0, 100),
                bound(s.tempoSpeed(), 0, 20), Math.max(0, Math.min(72000, s.tempoTicks())));
    }

    public static CompoundTag write(BowContracts.Snapshot original) {
        BowContracts.Snapshot s = sanitize(original);
        if (s == null) throw new IllegalArgumentException("snapshot requires shooter identity");
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 1);
        tag.putUUID("Shooter", s.shooter());
        tag.putDouble("Damage", s.damageBonus());
        tag.putDouble("ProjectileSpeed", s.projectileSpeedBonus());
        tag.putDouble("DrawSpeed", s.drawSpeedBonus());
        tag.putDouble("ExtraArrows", s.extraArrows());
        tag.putDouble("Penetration", s.penetration());
        tag.putDouble("Headshot", s.headshotBonus());
        tag.putDouble("Crit", s.primaryCritBonus());
        tag.putBoolean("BroadheadActive", s.broadheadActive());
        tag.putDouble("BroadheadDistance", s.broadheadDistance());
        tag.putDouble("Spectral", s.spectralBonus());
        tag.putDouble("Harmful", s.harmfulEffectBonus());
        tag.putDouble("TempoSpeed", s.tempoSpeed());
        tag.putInt("TempoTicks", s.tempoTicks());
        return tag;
    }

    public static BowContracts.Snapshot read(CompoundTag t) {
        if (t.getInt("Version") != 1 || !t.hasUUID("Shooter")) return null;
        if (!t.contains("BroadheadActive", Tag.TAG_BYTE)) return null;
        String[] numbers = {"Damage", "ProjectileSpeed", "DrawSpeed", "ExtraArrows", "Penetration",
                "Headshot", "Crit", "BroadheadDistance", "Spectral", "Harmful", "TempoSpeed", "TempoTicks"};
        for (String key : numbers) if (!t.contains(key, Tag.TAG_ANY_NUMERIC)) return null;
        UUID id = t.getUUID("Shooter");
        return sanitize(new BowContracts.Snapshot(id, t.getDouble("Damage"), t.getDouble("ProjectileSpeed"),
                t.getDouble("DrawSpeed"), t.getDouble("ExtraArrows"), t.getDouble("Penetration"),
                t.getDouble("Headshot"), t.getDouble("Crit"), t.getBoolean("BroadheadActive"),
                t.getDouble("BroadheadDistance"), t.getDouble("Spectral"), t.getDouble("Harmful"),
                t.getDouble("TempoSpeed"), t.getInt("TempoTicks")));
    }
}
