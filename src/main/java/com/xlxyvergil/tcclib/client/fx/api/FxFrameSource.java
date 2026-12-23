package com.xlxyvergil.tcclib.client.fx.api;

import java.util.List;

/**
 * Read-only bridge from the simulation kernel to the thin render backend. capture() returns an
 * immutable snapshot for rendering at {@code partialTick} between the last two simulation ticks;
 * it must not spawn, age, re-seed, reorder or otherwise write back to simulation/history buffers.
 */
public interface FxFrameSource {

    List<FxWorldId> worlds();

    FxFrameSnapshot capture(FxWorldId worldId, float partialTick);
}
