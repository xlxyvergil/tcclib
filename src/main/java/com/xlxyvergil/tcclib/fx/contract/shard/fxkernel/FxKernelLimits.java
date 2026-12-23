package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

/**
 * Hard capacity budgets of the kernel. Per-emitter {@code FxEmission.maxParticles} is enforced
 * exactly as the active profile shows (requested spawns are clamped to the free slots; denied spawns are
 * counted in {@code rejectedSpawnPoolFull}). On top of that the kernel keeps bounded global pools
 * so a hostile/many-instance scene cannot grow without bound; overflow is always counted in
 * {@link com.xlxyvergil.tcclib.client.fx.api.FxRuntimeStats} and never silently hidden.
 *
 * <p>Particle capacity is a concurrency bound on the currently live set, not a lifetime emission
 * quota: {@code emittedTotal} keeps growing as particles are born and die, while a slot freed by
 * natural death or discard becomes available to later emissions of the same runtime.</p>
 */
public final class FxKernelLimits {

    /** Maximum raw history points kept per attached ribbon. */
    public final int maxPointsPerRibbon;
    /** Maximum total raw history points across all ribbons of all open scenes. */
    public final int maxTotalRibbonPoints;
    /** Maximum concurrently live particles across all open scenes of one runtime. */
    public final int maxTotalParticles;

    public FxKernelLimits(int maxPointsPerRibbon, int maxTotalRibbonPoints, int maxTotalParticles) {
        if (maxPointsPerRibbon < 1) throw new IllegalArgumentException("maxPointsPerRibbon must be >= 1");
        if (maxTotalRibbonPoints < 1) throw new IllegalArgumentException("maxTotalRibbonPoints must be >= 1");
        if (maxTotalParticles < 1) throw new IllegalArgumentException("maxTotalParticles must be >= 1");
        this.maxPointsPerRibbon = maxPointsPerRibbon;
        this.maxTotalRibbonPoints = maxTotalRibbonPoints;
        this.maxTotalParticles = maxTotalParticles;
    }

    public static FxKernelLimits defaults() {
        return new FxKernelLimits(64, 131072, 262144);
    }
}
