package com.xlxyvergil.xlvlib.shield;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

/** Versioned values use elapsed/remaining ticks, never another world's absolute clock. */
final class ShieldStorage {
    private static final String KEY = "xlvlib_shield";
    private static final long MAX_AGE = 3_456_000L;
    private ShieldStorage() { }

    static ShieldState load(LivingEntity entity, long now) {
        ShieldState state = new ShieldState();
        CompoundTag root = entity.getPersistentData();
        if (!root.contains(KEY, 10)) return state;
        CompoundTag tag = root.getCompound(KEY);
        if (tag.getInt("version") != 1) return state;
        state.current = ShieldMath.bounded(tag.getDouble("current"), ShieldMath.MAX_CAPACITY);
        state.peak = ShieldMath.bounded(tag.getDouble("peak"), ShieldMath.MAX_CAPACITY);
        state.depleted = tag.getBoolean("depleted");
        state.hasLastHit = tag.getBoolean("hasHit");
        long age = Math.max(0, Math.min(MAX_AGE, tag.getLong("hitAge")));
        state.lastHitTick = now - age;
        long remaining = Math.max(0, Math.min(50, tag.getLong("gateRemaining")));
        state.gateEndPending = remaining > 0;
        state.gateEndTick = now + remaining;
        return state;
    }

    static void transfer(LivingEntity original, LivingEntity replacement, boolean death) {
        CompoundTag data = replacement.getPersistentData();
        data.remove(KEY);
        CompoundTag source = original.getPersistentData();
        if (!death && source.contains(KEY, 10)) data.put(KEY, source.getCompound(KEY).copy());
    }

    static void save(LivingEntity entity, ShieldState state, long now) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", 1);
        tag.putDouble("current", ShieldMath.bounded(state.current, ShieldMath.MAX_CAPACITY));
        tag.putDouble("peak", ShieldMath.bounded(state.peak, ShieldMath.MAX_CAPACITY));
        tag.putBoolean("depleted", state.depleted);
        tag.putBoolean("hasHit", state.hasLastHit);
        tag.putLong("hitAge", state.hasLastHit ? Math.max(0, Math.min(MAX_AGE, now - state.lastHitTick)) : 0);
        tag.putLong("gateRemaining", state.gateEndPending ? Math.max(0, Math.min(50, state.gateEndTick - now)) : 0);
        entity.getPersistentData().put(KEY, tag);
    }
}
