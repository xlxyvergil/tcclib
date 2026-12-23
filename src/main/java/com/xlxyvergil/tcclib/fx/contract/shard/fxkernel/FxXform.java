package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

import com.xlxyvergil.tcclib.client.fx.api.FxQuat;
import com.xlxyvergil.tcclib.client.fx.api.FxTransform;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;

/**
 * Small independent affine transform helpers for the kernel. A transform is rotation * scale
 * followed by translation (the column order used by the observed local-to-world matrices).
 */
final class FxXform {

    static final FxTransform IDENTITY = new FxTransform(FxVec3.ZERO, FxQuat.IDENTITY, new FxVec3(1.0f, 1.0f, 1.0f));

    private FxXform() {
    }

    private static float[] normalizedQuat(FxQuat q) {
        double x = q.x();
        double y = q.y();
        double z = q.z();
        double w = q.w();
        double n = Math.sqrt(x * x + y * y + z * z + w * w);
        if (!(n > 1.0e-9d)) return new float[]{0f, 0f, 0f, 1f};
        return new float[]{(float) (x / n), (float) (y / n), (float) (z / n), (float) (w / n)};
    }

    /** Rotates a vector by a (normalized) quaternion; out = [x,y,z]. */
    static float[] rotate(FxQuat q, float vx, float vy, float vz) {
        float[] n = normalizedQuat(q);
        float qx = n[0], qy = n[1], qz = n[2], qw = n[3];
        // t = 2 * cross(q.xyz, v)
        float tx = 2f * (qy * vz - qz * vy);
        float ty = 2f * (qz * vx - qx * vz);
        float tz = 2f * (qx * vy - qy * vx);
        // v' = v + w*t + cross(q.xyz, t)
        return new float[]{
                vx + qw * tx + (qy * tz - qz * ty),
                vy + qw * ty + (qz * tx - qx * tz),
                vz + qw * tz + (qx * ty - qy * tx)
        };
    }

    /** Unit rotation part of a quaternion (identity when degenerate); mirrors a pure-rotation extraction. */
    static FxQuat pureRotation(FxQuat q) {
        float[] n = normalizedQuat(q);
        return new FxQuat(n[0], n[1], n[2], n[3]);
    }

    static float[] transformPosition(FxTransform t, float x, float y, float z) {
        float sx = t.scale().x() * x;
        float sy = t.scale().y() * y;
        float sz = t.scale().z() * z;
        float[] r = rotate(t.rotation(), sx, sy, sz);
        return new float[]{r[0] + t.translation().x(), r[1] + t.translation().y(), r[2] + t.translation().z()};
    }

    static float[] transformDirection(FxTransform t, float x, float y, float z) {
        return rotate(t.rotation(), t.scale().x() * x, t.scale().y() * y, t.scale().z() * z);
    }

    static float[] inverseTransformDirection(FxTransform t, float x, float y, float z) {
        FxQuat q = t.rotation();
        float[] inv = rotate(new FxQuat(-q.x(), -q.y(), -q.z(), q.w()), x, y, z);
        float sx = t.scale().x(), sy = t.scale().y(), sz = t.scale().z();
        if (Math.abs(sx) < 1.0e-12f || Math.abs(sy) < 1.0e-12f || Math.abs(sz) < 1.0e-12f) {
            throw new IllegalArgumentException("transform scale is singular for direction inversion: " + t.scale());
        }
        return new float[]{inv[0] / sx, inv[1] / sy, inv[2] / sz};
    }

    static FxQuat multiply(FxQuat a, FxQuat b) {
        float[] x = normalizedQuat(a), y = normalizedQuat(b);
        float ax = x[0], ay = x[1], az = x[2], aw = x[3];
        float bx = y[0], by = y[1], bz = y[2], bw = y[3];
        return new FxQuat(
                aw * bx + ax * bw + ay * bz - az * by,
                aw * by - ax * bz + ay * bw + az * bx,
                aw * bz + ax * by - ay * bx + az * bw,
                aw * bw - ax * bx - ay * by - az * bz);
    }

    /**
     * Composes host pose with an emitter's local transform. With an anchor bound, the anchor
     * replaces the host origin as the emitter origin; the local offset is still rotated/scaled by
     * the host pose.
     */
    static FxTransform compose(FxTransform host, FxTransform local, FxVec3 origin) {
        FxQuat rot = multiply(host.rotation(), local.rotation());
        FxVec3 scale = new FxVec3(host.scale().x() * local.scale().x(), host.scale().y() * local.scale().y(),
                host.scale().z() * local.scale().z());
        FxVec3 originVec = origin != null ? origin : host.translation();
        float[] off = transformDirection(host, local.translation().x(), local.translation().y(), local.translation().z());
        FxVec3 trans = new FxVec3(originVec.x() + off[0], originVec.y() + off[1], originVec.z() + off[2]);
        return new FxTransform(trans, rot, scale);
    }
}
