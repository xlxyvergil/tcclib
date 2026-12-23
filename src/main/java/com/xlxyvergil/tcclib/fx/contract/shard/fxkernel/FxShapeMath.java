package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

import com.xlxyvergil.tcclib.client.fx.api.FxQuat;
import com.xlxyvergil.tcclib.client.fx.api.FxRadialDistribution;
import com.xlxyvergil.tcclib.client.fx.api.FxRandomSource;
import com.xlxyvergil.tcclib.client.fx.api.FxSpawnShape;
import com.xlxyvergil.tcclib.client.fx.api.FxSpawnShapeSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;

/**
 * Birth position/direction sampling for the four used shape families.
 *
 * <p>VERIFIED against real Photon 1.1.17 samples (kernel-shape-legacy.tsv):</p>
 * <ul>
 *   <li>Circle: u1 radius, u2 angle; r = sqrt(u1)*radius (uniform area, thickness 1); pos on XZ plane;
 *       initial internal velocity = normalize(pos) * 0.05 (multipled later by startSpeed).</li>
 *   <li>Cone: same base disk; direction = +Y rotated about -Z by (r/radius)*angle radians, then about -Y
 *       by theta; normalize * 0.05. With angle=0 the direction is exactly +Y.</li>
 *   <li>Sphere: r = cbrt(u1)*radius; theta = acos(2*u2-1); phi = u3*2PI; initial velocity =
 *       normalize(pos) * 0.05.</li>
 *   <li>Dot: zero offset, zero internal velocity; spawnOffset is still added.</li>
 * </ul>
 *
 * Explicit non-default {@link FxRadialDistribution} laws are implemented as candidates and marked
 * UNVERIFIED by a jar sample; VERSION_PROFILE resolves to the measured per-shape law above. The
 * orientation {@code axis} is only exercised at its default (+Y/zero) by the oracle; other axes are
 * rotated by the shortest-arc quaternion (candidate). {@code radiusThickness} is an explicit required
 * field applied to VERSION_PROFILE (and the candidate area/volume laws): Circle/Cone
 * r = sqrt(inner^2 + u*(outer^2-inner^2)), Sphere r = cbrt(inner^3 + u*(outer^3-inner^3)) with
 * inner=(1-thickness)*radius. Real 1.21.1 Photon 2.2.12 shape_setup rows verify thickness 1 / 0.3 / 0
 * (modern-spawn.tsv, modern.spawn.shape.*); thickness 1 is identical to the legacy 1.1.17 law. Modern
 * thickness 0 is a full outer shell: it consumes no radial draw and uses the first draw as the angular
 * parameter; modern Sphere places +Y on the polar axis (legacy 1.x keeps its verified X/Z/Y permutation).
 * arc remains 360 (not authored).
 */
final class FxShapeMath {

    static final class Sample {
        final float px, py, pz, vx, vy, vz;

        Sample(float px, float py, float pz, float vx, float vy, float vz) {
            this.px = px;
            this.py = py;
            this.pz = pz;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
        }
    }

    private FxShapeMath() {
    }

    /** Validates that an explicit distribution law is meaningful for the shape. */
    static void validateDistribution(FxKernelProfile profile, FxSpawnShapeSpec spec, String where) {
        if (Float.isNaN(spec.radiusThickness()) || Float.isInfinite(spec.radiusThickness())) {
            throw new IllegalArgumentException(where + ": radiusThickness must be finite");
        }
        FxRadialDistribution d = effectiveDistribution(profile, spec);
        if (spec.shape() == FxSpawnShape.DOT) return;
        if (spec.shape() == FxSpawnShape.SPHERE) {
            if (d == FxRadialDistribution.UNIFORM_AREA) {
                throw new IllegalArgumentException(where + ": SPHERE with UNIFORM_AREA is not a supported combination; use VOLUME/SURFACE/UNIFORM_RADIUS/VERSION_PROFILE");
            }
        } else {
            if (d == FxRadialDistribution.VOLUME) {
                throw new IllegalArgumentException(where + ": " + spec.shape() + " with VOLUME is not a supported combination");
            }
        }
    }

    static FxRadialDistribution effectiveDistribution(FxKernelProfile profile, FxSpawnShapeSpec spec) {
        if (spec.distribution() != FxRadialDistribution.VERSION_PROFILE) return spec.distribution();
        switch (spec.shape()) {
            case DOT:
                return FxRadialDistribution.UNIFORM_RADIUS;
            case SPHERE:
                return FxRadialDistribution.VOLUME;
            case CIRCLE:
            case CONE:
            default:
                return FxRadialDistribution.UNIFORM_AREA;
        }
    }

    private static float[] rodrigues(float vx, float vy, float vz, float ax, float ay, float az, float angle) {
        float len = (float) Math.sqrt(ax * ax + ay * ay + az * az);
        if (len < 1.0e-12f || angle == 0f) return new float[]{vx, vy, vz};
        ax /= len;
        ay /= len;
        az /= len;
        float c = (float) Math.cos(angle);
        float s = (float) Math.sin(angle);
        float dot = ax * vx + ay * vy + az * vz;
        float cx = ay * vz - az * vy;
        float cy = az * vx - ax * vz;
        float cz = ax * vy - ay * vx;
        return new float[]{
                vx * c + cx * s + ax * dot * (1f - c),
                vy * c + cy * s + ay * dot * (1f - c),
                vz * c + cz * s + az * dot * (1f - c)
        };
    }

    /** Shortest-arc rotation taking the canonical +Y axis to {@code axis}; identity for zero/+Y. */
    private static FxQuat axisRotation(FxVec3 axis) {
        if (axis == null) return FxQuat.IDENTITY;
        float x = axis.x(), y = axis.y(), z = axis.z();
        float len = (float) Math.sqrt(x * x + y * y + z * z);
        if (len < 1.0e-9f) return FxQuat.IDENTITY;
        x /= len;
        y /= len;
        z /= len;
        float dot = y; // dot((0,1,0), axis)
        if (dot > 1.0f - 1.0e-7f) return FxQuat.IDENTITY;
        if (dot < -1.0f + 1.0e-7f) return new FxQuat(1.0f, 0.0f, 0.0f, 0.0f);
        // cross((0,1,0), axis) = (z, 0, -x)
        return new FxQuat(z, 0.0f, -x, 1.0f + dot);
    }

    /**
     * Samples one birth position offset and internal velocity (already including the 0.05 tick
     * factor, not yet multiplied by startSpeed) in the emitter-local frame. Draw order follows the
     * measured shapes: radius first, then angular draws.
     */
    static Sample sample(FxKernelProfile profile, FxSpawnShapeSpec spec, FxRandomSource random, FxVec3 spawnOffset) {
        FxSpawnShape shape = spec.shape();
        float radius = spec.radius();
        float sx = spawnOffset != null ? spawnOffset.x() : 0f;
        float sy = spawnOffset != null ? spawnOffset.y() : 0f;
        float sz = spawnOffset != null ? spawnOffset.z() : 0f;
        if (shape == FxSpawnShape.DOT) {
            return new Sample(sx, sy, sz, 0f, 0f, 0f);
        }
        FxRadialDistribution dist = effectiveDistribution(profile, spec);
        double r;
        boolean modern = !profile.isLegacy();
        boolean versionLaw = spec.distribution() == FxRadialDistribution.VERSION_PROFILE;
        double thickness = spec.radiusThickness();
        double inner = (1.0d - thickness) * radius;
        double outer = radius;
        if (shape == FxSpawnShape.SPHERE) {
            double u1 = random.nextDouble();
            // Real 2.2.12 shape_setup rows: thickness 0 uses the first draw as the polar angle
            // (a full outer shell needs no radial draw); thickness 1 / 0.3 draw radius first.
            boolean shellFirstDraw = modern && versionLaw && thickness <= 0f;
            double u2;
            double u3;
            if (shellFirstDraw) {
                r = outer;
                u2 = u1;
                u3 = random.nextDouble();
            } else {
                if (dist == FxRadialDistribution.SURFACE) r = radius;
                else if (dist == FxRadialDistribution.UNIFORM_RADIUS) r = u1 * radius;
                else {
                // measured jar law: r = cbrt(inner^3 + u*(outer^3 - inner^3)); thickness 1 => cbrt(u)*R,
                // thickness 0 => outer shell at radius
                    if (outer == inner) r = outer;
                    else r = Math.cbrt(inner * inner * inner + u1 * (outer * outer * outer - inner * inner * inner));
                }
                u2 = random.nextDouble();
                u3 = random.nextDouble();
            }
            double phi = u3 * Math.PI * 2.0d;
            float px;
            float py;
            float pz;
            if (modern) {
                // Real 2.2.12 Sphere orientation (shape_Sphere rows): +Y is the polar axis and the
                // azimuth spans X/Z. Legacy 1.x samples used the (X, Z, Y) permutation below.
                double cosTheta = 2.0d * u2 - 1.0d;
                double sinTheta = Math.sqrt(Math.max(0.0d, 1.0d - cosTheta * cosTheta));
                px = (float) (r * sinTheta * Math.cos(phi));
                py = (float) (r * cosTheta);
                pz = (float) (r * sinTheta * Math.sin(phi));
            } else {
                double theta = Math.acos(2.0d * u2 - 1.0d);
                px = (float) (r * Math.sin(theta) * Math.cos(phi));
                py = (float) (r * Math.sin(theta) * Math.sin(phi));
                pz = (float) (r * Math.cos(theta));
            }
            double len = Math.sqrt(px * px + py * py + pz * pz);
            float vx = len > 1.0e-12d ? (float) (px / len * 0.05d) : 0f;
            float vy = len > 1.0e-12d ? (float) (py / len * 0.05d) : 0f;
            float vz = len > 1.0e-12d ? (float) (pz / len * 0.05d) : 0f;
            float[] rp = FxXform.rotate(axisRotation(spec.axis()), px, py, pz);
            float[] rv = FxXform.rotate(axisRotation(spec.axis()), vx, vy, vz);
            return new Sample(rp[0] + sx, rp[1] + sy, rp[2] + sz, rv[0], rv[1], rv[2]);
        }
        // CIRCLE / CONE
        double u1 = random.nextDouble();
        double u2;
        boolean shellFirstDraw = modern && versionLaw && thickness <= 0f;
        if (shellFirstDraw) {
            r = outer;
            u2 = u1;
        } else {
            if (dist == FxRadialDistribution.SURFACE) r = radius;
            else if (dist == FxRadialDistribution.UNIFORM_RADIUS) r = u1 * radius;
            else {
            // measured jar law: r = sqrt(inner^2 + u*(outer^2 - inner^2)); thickness 1 => sqrt(u)*R,
            // thickness 0 => outer shell at radius
                if (outer == inner) r = outer;
                else r = Math.sqrt(inner * inner + u1 * (outer * outer - inner * inner));
            }
            u2 = random.nextDouble();
        }
        double theta = u2 * Math.PI * 2.0d;
        float px = (float) (r * Math.cos(theta));
        float py = 0f;
        float pz = (float) (r * Math.sin(theta));
        float vx, vy, vz;
        if (shape == FxSpawnShape.CONE) {
            double ratio = radius != 0f ? r / radius : 0.0d;
            float tilt = (float) ((ratio) * Math.toRadians(spec.angle()));
            float[] dir = rodrigues(0f, 1f, 0f, 0f, 0f, -1f, tilt);
            dir = rodrigues(dir[0], dir[1], dir[2], 0f, -1f, 0f, (float) theta);
            float len = (float) Math.sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2]);
            if (len > 1.0e-12f) {
                vx = dir[0] / len * 0.05f;
                vy = dir[1] / len * 0.05f;
                vz = dir[2] / len * 0.05f;
            } else {
                vx = 0f;
                vy = 0.05f;
                vz = 0f;
            }
        } else {
            float len = (float) Math.sqrt(px * px + py * py + pz * pz);
            if (len > 1.0e-12f) {
                vx = px / len * 0.05f;
                vy = py / len * 0.05f;
                vz = pz / len * 0.05f;
            } else {
                vx = 0f;
                vy = 0f;
                vz = 0f;
            }
        }
        float[] rp = FxXform.rotate(axisRotation(spec.axis()), px, py, pz);
        float[] rv = FxXform.rotate(axisRotation(spec.axis()), vx, vy, vz);
        return new Sample(rp[0] + sx, rp[1] + sy, rp[2] + sz, rv[0], rv[1], rv[2]);
    }
}
