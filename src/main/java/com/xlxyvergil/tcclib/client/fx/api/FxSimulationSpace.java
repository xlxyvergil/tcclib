package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Simulation space of particles. WORLD fixes a particle's world transform at birth; LOCAL follows
 * the host transform according to oracle-verified semantics. The kernel must not conflate them.
 */
public enum FxSimulationSpace {
    WORLD,
    LOCAL
}
