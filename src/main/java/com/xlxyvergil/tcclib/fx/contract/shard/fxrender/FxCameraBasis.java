package com.xlxyvergil.tcclib.fx.contract.shard.fxrender;

import com.xlxyvergil.tcclib.client.fx.api.FxMat4;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;

/**
 * Orthonormal camera basis in world space derived from the model-view matrix carried by
 * {@link com.xlxyvergil.tcclib.client.fx.api.FxRenderContext}. {@code FxMat4} is column-major:
 * element [col*4+row]. The view rotation rows give camera right / up / backward axes in world
 * space; forward (into the scene) is minus the third row.
 */
public final class FxCameraBasis {

    public static final FxCameraBasis IDENTITY = new FxCameraBasis(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, -1f);

    private final float rx, ry, rz;
    private final float ux, uy, uz;
    private final float fx, fy, fz;

    public FxCameraBasis(float rx, float ry, float rz, float ux, float uy, float uz, float fx, float fy, float fz) {
        this.rx = rx;
        this.ry = ry;
        this.rz = rz;
        this.ux = ux;
        this.uy = uy;
        this.uz = uz;
        this.fx = fx;
        this.fy = fy;
        this.fz = fz;
    }

    public static FxCameraBasis fromModelView(FxMat4 modelView) {
        float[] m = modelView.elements();
        // rows of the upper-left 3x3 of the world->view rotation
        float rx = m[0], ry = m[4], rz = m[8];
        float ux = m[1], uy = m[5], uz = m[9];
        float bx = m[2], by = m[6], bz = m[10];
        float rl = len(rx, ry, rz);
        float ul = len(ux, uy, uz);
        float bl = len(bx, by, bz);
        if (!(rl > 1e-12f) || !(ul > 1e-12f) || !(bl > 1e-12f) || !finite(rx, ry, rz, ux, uy, uz, bx, by, bz)) {
            return IDENTITY;
        }
        rx /= rl; ry /= rl; rz /= rl;
        ux /= ul; uy /= ul; uz /= ul;
        bx /= bl; by /= bl; bz /= bl;
        return new FxCameraBasis(rx, ry, rz, ux, uy, uz, -bx, -by, -bz);
    }

    public float rightX() { return rx; }
    public float rightY() { return ry; }
    public float rightZ() { return rz; }
    public float upX() { return ux; }
    public float upY() { return uy; }
    public float upZ() { return uz; }
    /** Forward view direction (from the camera into the scene). */
    public float forwardX() { return fx; }
    public float forwardY() { return fy; }
    public float forwardZ() { return fz; }

    public FxVec3 right() { return new FxVec3(rx, ry, rz); }
    public FxVec3 up() { return new FxVec3(ux, uy, uz); }
    public FxVec3 forward() { return new FxVec3(fx, fy, fz); }

    private static float len(float x, float y, float z) {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    private static boolean finite(float... v) {
        for (float f : v) if (!Float.isFinite(f)) return false;
        return true;
    }
}
