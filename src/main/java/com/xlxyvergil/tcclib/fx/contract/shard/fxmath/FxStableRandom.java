package com.xlxyvergil.tcclib.fx.contract.shard.fxmath;

import com.xlxyvergil.tcclib.client.fx.api.FxRandomSource;

import java.util.HashMap;
import java.util.Map;

/**
 * Owner-scoped deterministic random stream with a stable decision cache. This is an independent
 * generator (SplitMix64-derived stream); it does NOT claim to reproduce runtime's or Minecraft's
 * RNG sequence. It implements the fx.api contract that random choices are injected through
 * {@link FxRandomSource}, isolated per effect instance / emitter / particle, and sampled once for
 * the decision's owner rather than once per tick or render frame.
 *
 * <p>Typical kernel use: create one root from the injected instance source, derive one child per
 * emitter and one per spawned particle during creation, store those objects with the owner.
 * {@link #decision(long)} then caches by explicit salt for that owner. This class is not
 * synchronized: the simulation is single-threaded (client thread / one owner thread).</p>
 */
public final class FxStableRandom implements FxRandomSource {

    private static final long GAMMA = 0x9E3779B97F4A7C15L;
    private static final long MIX_A = 0xBF58476D1CE4E5B9L;
    private static final long MIX_B = 0x94D049BB133111EBL;

    private final FxRandomSource source;
    private final Map<Long, Float> stableDecisions = new HashMap<>();

    public FxStableRandom(FxRandomSource source) {
        if (source == null) throw new NullPointerException("source");
        this.source = source;
    }

    /** Independent deterministic stream from a 64-bit seed; no global state. */
    public static FxStableRandom ofSeed(long seed) {
        return new FxStableRandom(new SplitMix64(seed));
    }

    /**
     * Derives a child stream for a child owner (emitter or particle) from this owner's injected
     * source. The child has its own state/cache; draws from it do not advance this owner's stream
     * after derivation. Derive deterministically at owner creation and store the child.
     */
    public FxStableRandom derive(long streamSalt) {
        long mixed = mix(source.nextLong() ^ (streamSalt * GAMMA));
        return new FxStableRandom(new SplitMix64(mixed));
    }

    /**
     * Stable coefficient in [0,1) for an explicit decision salt; the underlying source is queried
     * exactly once per salt for this owner. Repeated ticks/frames return the cached float bits.
     */
    public float decision(long salt) {
        Float cached = stableDecisions.get(salt);
        if (cached != null) return cached.floatValue();
        float value = source.nextFloat();
        stableDecisions.put(salt, value);
        return value;
    }

    /** Number of distinct stable decisions cached for this owner (diagnostics/tests). */
    public int cachedDecisionCount() {
        return stableDecisions.size();
    }

    /** One raw draw for a birth-only quantity; callers must store the result with the owner/particle. */
    @Override
    public float nextFloat() {
        return source.nextFloat();
    }

    @Override
    public double nextDouble() {
        return source.nextDouble();
    }

    @Override
    public long nextLong() {
        return source.nextLong();
    }

    @Override
    public int nextInt(int bound) {
        return source.nextInt(bound);
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * MIX_A;
        z = (z ^ (z >>> 27)) * MIX_B;
        return z ^ (z >>> 31);
    }

    /** SplitMix64 with unbiased bound rejection. Independent of java.util.Random sequences. */
    private static final class SplitMix64 implements FxRandomSource {
        private long state;

        SplitMix64(long seed) {
            this.state = seed;
        }

        @Override
        public long nextLong() {
            state += GAMMA;
            return mix(state);
        }

        @Override
        public float nextFloat() {
            // top 24 bits -> [0,1), same granularity convention as common float RNGs
            return (nextLong() >>> 40) * 0x1.0p-24f;
        }

        @Override
        public double nextDouble() {
            return (nextLong() >>> 11) * 0x1.0p-53;
        }

        @Override
        public int nextInt(int bound) {
            if (bound <= 0) throw new IllegalArgumentException("bound must be positive: " + bound);
            int m = bound - 1;
            if ((bound & m) == 0) {
                return (int) ((nextLong() >>> 1) & m);
            }
            for (;;) {
                long u = nextLong() >>> 1;
                int r = (int) (u % bound);
                if (u - r + m >= 0) return r;
            }
        }
    }
}
