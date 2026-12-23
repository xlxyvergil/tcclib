package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Raw shape parameters. {@code radius}/{@code angle} are carried in authoring units; the kernel
 * converts them using the oracle-verified convention (for example any tick-unit factor on Cone
 * initial velocity must be applied exactly once and only where measured).
 *
 * @param shape DOT/CIRCLE/CONE/SPHERE
 * @param radius raw radius (Cone base radius, Circle/Sphere radius)
 * @param angle raw Cone angle in authoring convention
 * @param axis raw orientation axis in the parent local frame
 * @param distribution explicit radial law
 * @param radiusThickness explicit annular thickness in authoring units: 1 means the full
 *        disc/volume from the centre to {@code radius}, 0 means only the outer shell at
 *        {@code radius}. It is a required explicit value (no hidden default) because authored
 *        definitions differ (for example teshin_spark authors 0.3 on its Circle); the kernel
 *        evaluates the real-jar radial law with this thickness for VERSION_PROFILE.
 */
public record FxSpawnShapeSpec(FxSpawnShape shape, float radius, float angle, FxVec3 axis,
                               FxRadialDistribution distribution, float radiusThickness) {

    public FxSpawnShapeSpec {
        Objects.requireNonNull(shape, "shape");
        Objects.requireNonNull(axis, "axis");
        Objects.requireNonNull(distribution, "distribution");
    }
}
