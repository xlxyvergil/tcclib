package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Monotonic diagnostic counters plus current occupancy. Rejection counters make hard-budget or
 * history-capacity exhaustion observable; visual truncation is never silently hidden.
 */
public record FxRuntimeStats(int openScenes, int activeInstances, int liveParticles, int liveRibbons,
                             int liveRibbonPoints, long ticksAdvanced, long emittedTotal,
                             long rejectedSpawnPoolFull, long rejectedRibbonCapacity,
                             long discardedResiduals) {
}
