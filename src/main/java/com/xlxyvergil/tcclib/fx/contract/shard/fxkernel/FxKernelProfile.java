package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

import com.xlxyvergil.tcclib.fx.contract.shard.fxmath.FxMath;
import com.xlxyvergil.tcclib.fx.contract.shard.fxmath.FxMathProfile;

/**
 * Numeric profile of the fx-kernel implementation. Pure data, no Minecraft types.
 *
 * <p>The same fx-kernel sources compile in both TCCLib projects. The profile selects the
 * oracle-calibrated fx-math instance and the registered emission timing strategy ids:</p>
 * <ul>
 *   <li>LEGACY_1_20_1: exacting integer-period catch-up ({@code photon-1.x-exacting}) and the
 *       random-fraction mode ({@code photon-1.x-random}); both sampled from Photon 1.1.17.</li>
 *   <li>MODERN_1_21_1: fractional accumulator ({@code photon-2.x-exact}) and the random-fraction
 *       mode ({@code photon-2.x-random}); derived from the Photon 2.2.12 runtime layout. The modern
 *       emission/lifecycle runtime itself is UNVERIFIED by a direct real-jar numeric sample
 *       (see C1-KERNEL-HANDOFF.md); legacy emission rows are the verified reference behaviour.</li>
 * </ul>
 */
public enum FxKernelProfile {
    LEGACY_1_20_1("legacy-1.20.1", "photon-1.x-exacting", "photon-1.x-random"),
    MODERN_1_21_1("modern-1.21.1", "photon-2.x-exact", "photon-2.x-random");

    private final String id;
    private final String exactTimingId;
    private final String randomTimingId;

    FxKernelProfile(String id, String exactTimingId, String randomTimingId) {
        this.id = id;
        this.exactTimingId = exactTimingId;
        this.randomTimingId = randomTimingId;
    }

    public String id() {
        return id;
    }

    public boolean isLegacy() {
        return this == LEGACY_1_20_1;
    }

    public FxMathProfile mathProfile() {
        return this == LEGACY_1_20_1 ? FxMathProfile.LEGACY_1_20_1 : FxMathProfile.MODERN_1_21_1;
    }

    public FxMath math() {
        return FxMath.forProfile(mathProfile());
    }

    /** Canonical deterministic timing profile id for this version. */
    public String exactTimingProfileId() {
        return exactTimingId;
    }

    /** Canonical stochastic timing profile id for this version. */
    public String randomTimingProfileId() {
        return randomTimingId;
    }

    public static FxKernelProfile forMathProfile(FxMathProfile profile) {
        if (profile == null) throw new NullPointerException("profile");
        return profile == FxMathProfile.LEGACY_1_20_1 ? LEGACY_1_20_1 : MODERN_1_21_1;
    }

    public static FxKernelProfile parse(String id) {
        if (id == null) throw new NullPointerException("id");
        for (FxKernelProfile p : values()) if (p.id.equals(id)) return p;
        throw new IllegalArgumentException("unknown fx-kernel profile: " + id);
    }

    /** True when {@code timingProfile} is one of the ids registered for this profile. */
    public boolean supportsTimingProfile(String timingProfile) {
        Timing timing = Timing.fromId(timingProfile);
        return timing != null && timing.profile == this;
    }

    /** Emission timing strategies registered by the kernel. Unknown or cross-version ids are rejected. */
    enum Timing {
        LEGACY_EXACTING(LEGACY_1_20_1),
        LEGACY_RANDOM(LEGACY_1_20_1),
        MODERN_EXACT(MODERN_1_21_1),
        MODERN_RANDOM(MODERN_1_21_1);

        final FxKernelProfile profile;

        Timing(FxKernelProfile profile) {
            this.profile = profile;
        }

        static Timing fromId(String id) {
            if (id == null) return null;
            switch (id) {
                case "photon-1.x-exacting":
                case "photon-1.x-exact":
                case "exacting":
                case "Exacting":
                    return LEGACY_EXACTING;
                case "photon-1.x-random":
                case "photon-1.x-Random":
                case "exacting-random":
                    return LEGACY_RANDOM;
                case "photon-2.x-exact":
                case "photon-2.x-accumulate":
                case "accumulate":
                    return MODERN_EXACT;
                case "photon-2.x-random":
                case "accumulate-random":
                    return MODERN_RANDOM;
                default:
                    return null;
            }
        }
    }

    Timing requireTiming(String timingProfile) {
        Timing timing = Timing.fromId(timingProfile);
        if (timing == null) {
            throw new IllegalArgumentException("unknown timingProfile '" + timingProfile
                    + "' (registered: " + exactTimingId + ", " + randomTimingId + ")");
        }
        if (timing.profile != this) {
            throw new IllegalArgumentException("timingProfile '" + timingProfile + "' belongs to " + timing.profile.id
                    + " and is not registered for " + id);
        }
        return timing;
    }
}
