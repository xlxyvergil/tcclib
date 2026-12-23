package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Spawn/direction shape families actually used by the formal effects. Only these four are in
 * scope; each version's geometry, radial distribution, local offset and initial-velocity mapping
 * are calibrated independently.
 */
public enum FxSpawnShape {
    DOT,
    CIRCLE,
    CONE,
    SPHERE
}
