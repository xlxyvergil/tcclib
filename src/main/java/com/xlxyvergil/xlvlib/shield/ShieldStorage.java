package com.xlxyvergil.xlvlib.shield;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

/** Versioned values use elapsed/remaining ticks, never another world's absolute clock. */
final class ShieldStorage {
    private static final String KEY = "xlvlib_shield";
    private static final long MAX_AGE = 3_456_000L;
    private ShieldStorage() { }
    private static long age(long elapsed) {
        return Math.max(0L, Math.min(MAX_AGE, elapsed));
    }
    static ShieldState decode(CompoundTag tag, long now) {
        ShieldState state = new ShieldState();
        if (tag == null) return state;
        int version = tag.getInt("version");
        if (version != 1 && version != 2) return state;
        state.current = ShieldMath.bounded(tag.getDouble("current"), ShieldMath.MAX_CAPACITY);
        state.gateReady = state.current > 0.0 && version >= 2 && tag.getBoolean("gateReady");
        state.depleted = tag.getBoolean("depleted");
        state.hasLastHit = tag.getBoolean("hasHit");
        state.lastHitTick = now - age(tag.getLong("hitAge"));
        state.hasLastEmpty = tag.getBoolean("hasEmpty");
        state.lastEmptyTick = state.hasLastEmpty ? now - age(tag.getLong("emptyAge")) : now;
        long remaining = Math.max(0L, Math.min(ShieldMath.MAX_GATE_TICKS, tag.getLong("gateRemaining")));
        state.gateEndPending = remaining > 0;
        state.gateEndTick = now + remaining;
        return state;
    }
    static CompoundTag encode(ShieldState state, long now) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", 2);
        tag.putBoolean("gateReady", state.gateReady);
        tag.putDouble("current", ShieldMath.bounded(state.current, ShieldMath.MAX_CAPACITY));
        tag.putBoolean("depleted", state.depleted);
        tag.putBoolean("hasHit", state.hasLastHit);
        tag.putLong("hitAge", state.hasLastHit ? age(now - state.lastHitTick) : 0L);
        tag.putBoolean("hasEmpty", state.hasLastEmpty);
        tag.putLong("emptyAge", state.hasLastEmpty ? age(now - state.lastEmptyTick) : 0L);
        tag.putLong("gateRemaining", state.gateEndPending
                ? Math.max(0L, Math.min(ShieldMath.MAX_GATE_TICKS, state.gateEndTick - now)) : 0L);
        return tag;
    }
    static ShieldState load(LivingEntity entity, long now) {
        CompoundTag root = entity.getPersistentData();
        if (!root.contains(KEY, 10)) return new ShieldState();
        return decode(root.getCompound(KEY), now);
    }
    static void transfer(LivingEntity original, LivingEntity replacement, boolean death) {
        CompoundTag data = replacement.getPersistentData();
        data.remove(KEY);
        CompoundTag source = original.getPersistentData();
        if (!death && source.contains(KEY, 10)) data.put(KEY, source.getCompound(KEY).copy());
    }
    static void save(LivingEntity entity, ShieldState state, long now) {
        entity.getPersistentData().put(KEY, encode(state, now));
    }
}
