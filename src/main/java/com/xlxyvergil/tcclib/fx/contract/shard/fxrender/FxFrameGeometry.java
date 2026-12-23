package com.xlxyvergil.tcclib.fx.contract.shard.fxrender;

import com.xlxyvergil.tcclib.client.fx.api.FxBloomProfile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Immutable output of one CPU geometry pass over a frozen {@code FxFrameSnapshot}. Batches are
 * already ordered for drawing: opaque batches first in stable first-seen order, then transparent
 * (ALPHA / ADDITIVE kept as distinct materials) sorted back-to-front by their farthest vertex
 * distance from the camera. The geometry pass never stores anything back into simulation state.
 */
public final class FxFrameGeometry {

    private final List<FxGeometryBatch> batches;
    private final List<String> diagnostics;
    private final Optional<FxBloomProfile> bloomProfile;
    private final int particleInputs;
    private final int ribbonInputs;
    private final int beamInputs;
    private final FxCameraBasis camera;

    FxFrameGeometry(List<FxGeometryBatch> batches, List<String> diagnostics, Optional<FxBloomProfile> bloomProfile,
                    int particleInputs, int ribbonInputs, int beamInputs, FxCameraBasis camera) {
        this.batches = Collections.unmodifiableList(new ArrayList<>(batches));
        this.diagnostics = Collections.unmodifiableList(new ArrayList<>(diagnostics));
        this.bloomProfile = bloomProfile;
        this.particleInputs = particleInputs;
        this.ribbonInputs = ribbonInputs;
        this.beamInputs = beamInputs;
        this.camera = camera;
    }

    public List<FxGeometryBatch> batches() {
        return batches;
    }

    public List<String> diagnostics() {
        return diagnostics;
    }

    public Optional<FxBloomProfile> bloomProfile() {
        return bloomProfile;
    }

    public int particleInputs() { return particleInputs; }
    public int ribbonInputs() { return ribbonInputs; }
    public int beamInputs() { return beamInputs; }
    public FxCameraBasis camera() { return camera; }

    public int totalVertices() {
        int n = 0;
        for (FxGeometryBatch b : batches) n += b.vertexCount();
        return n;
    }

    public int totalTriangles() {
        int n = 0;
        for (FxGeometryBatch b : batches) n += b.triangleCount();
        return n;
    }

    public int batchCount() {
        return batches.size();
    }
}
