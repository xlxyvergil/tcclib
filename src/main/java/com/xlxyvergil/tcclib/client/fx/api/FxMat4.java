package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Arrays;

/**
 * Immutable 4x4 float matrix in column-major order, matching the neutral render-context boundary.
 * The backend adapter maps engine matrices into this carrier; no matrix math is frozen here.
 */
public final class FxMat4 {

    private final float[] elements;

    public FxMat4(float[] columnMajor) {
        if (columnMajor == null || columnMajor.length != 16) {
            throw new IllegalArgumentException("a 4x4 matrix needs exactly 16 floats");
        }
        this.elements = columnMajor.clone();
    }

    public float[] elements() {
        return elements.clone();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FxMat4 m && Arrays.equals(elements, m.elements);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(elements);
    }
}
