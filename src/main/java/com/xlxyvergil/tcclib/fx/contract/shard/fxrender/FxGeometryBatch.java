package com.xlxyvergil.tcclib.fx.contract.shard.fxrender;

import com.xlxyvergil.tcclib.client.fx.api.FxBlendMode;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomBinding;
import com.xlxyvergil.tcclib.client.fx.api.FxMaterial;

import java.util.Arrays;

/**
 * One immutable render batch of the CPU geometry stage: all quads/triangles that share the exact
 * same {@link FxMaterial} and {@link FxBloomBinding}. Vertex layout is interleaved float
 * {@code x,y,z, u,v, r,g,b,a} (9 floats, 36 bytes). Colors are final RGBA floats read from the
 * frozen views and are never re-multiplied by the renderer. Indices are triangle-list indices
 * local to this batch.
 */
public final class FxGeometryBatch {

    public static final int FLOATS_PER_VERTEX = 9;

    private final FxMaterial material;
    private final FxBloomBinding bloom;
    private final float[] vertices;
    private final int[] indices;
    private final int firstOrder;
    private final float cameraDistance;
    private final boolean repeatS;

    FxGeometryBatch(FxMaterial material, FxBloomBinding bloom, float[] vertices, int[] indices, int firstOrder, float cameraDistance, boolean repeatS) {
        this.material = material;
        this.bloom = bloom;
        this.vertices = vertices;
        this.indices = indices;
        this.firstOrder = firstOrder;
        this.cameraDistance = cameraDistance;
        this.repeatS = repeatS;
    }

    public FxMaterial material() {
        return material;
    }

    public FxBloomBinding bloom() {
        return bloom;
    }

    public FxBlendMode blend() {
        return material.blend();
    }

    /** Interleaved vertex data (defensive copy). */
    public float[] vertices() {
        return vertices.clone();
    }

    /** Triangle-list indices (defensive copy). */
    public int[] indices() {
        return indices.clone();
    }

    /** Read-only view for the GL uploader (render thread only; the batch is immutable). */
    float[] vertexData() {
        return vertices;
    }

    int[] indexData() {
        return indices;
    }

    public int vertexCount() {
        return vertices.length / FLOATS_PER_VERTEX;
    }

    public int indexCount() {
        return indices.length;
    }

    public int triangleCount() {
        return indices.length / 3;
    }

    public int firstOrder() {
        return firstOrder;
    }

    /** Maximum distance of any vertex of this batch from the camera position used to build it. */
    public float cameraDistance() {
        return cameraDistance;
    }

    /** Texture wrap S is REPEAT instead of CLAMP_TO_EDGE (tiling ribbons and C3b lengthwise-scrolling beams). */
    public boolean repeatS() {
        return repeatS;
    }

    public boolean isOpaque() {
        return material.blend() == FxBlendMode.OPAQUE;
    }

    @Override
    public String toString() {
        return "FxGeometryBatch[texture=" + material.texture() + ", blend=" + material.blend() + ", vertices=" + vertexCount()
                + ", triangles=" + triangleCount() + ", distance=" + Float.toString(cameraDistance) + "]";
    }

    /** Structural compare helper used by tests (NaN-safe). */
    boolean sameGeometry(FxGeometryBatch other) {
        return other != null && material.equals(other.material) && bloom.equals(other.bloom)
                && Arrays.equals(vertices, other.vertices) && Arrays.equals(indices, other.indices);
    }
}
