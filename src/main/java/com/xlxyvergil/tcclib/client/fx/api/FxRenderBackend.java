package com.xlxyvergil.tcclib.client.fx.api;

import java.util.List;

/**
 * Thin version-specific graphics adapter port, implemented only by fx-render. It consumes read-only
 * frame snapshots and owns GL state save/restore, batched particle/ribbon/beam meshes, own textures
 * and GLSL, multi-pass offscreen Bloom, depth occlusion, resize/reload/pause and GPU cleanup.
 * It must never advance simulation or mutate history. All methods are render-thread only.
 */
public interface FxRenderBackend extends AutoCloseable {

    /** Draws one world's snapshot. Must restore framebuffer/state so GUI and later passes are intact. */
    void renderWorld(FxFrameSnapshot snapshot, FxRenderContext context);

    /** Window/framebuffer resize notification (rebuild targets, keep GL objects render-thread bound). */
    void onViewportChanged(int framebufferWidth, int framebufferHeight, int guiWidth, int guiHeight);

    /** Reload own texture/shader/material caches for the requested scope; never reads external .fx. */
    void onResourceReload(FxReloadKind kind);

    FxBackendState state();

    /** Human-readable initialization/shader/target problems for logs and client diagnostics. */
    List<String> diagnostics();

    @Override
    void close();
}
