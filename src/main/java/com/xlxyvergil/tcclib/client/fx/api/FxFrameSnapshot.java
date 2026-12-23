package com.xlxyvergil.tcclib.client.fx.api;

import java.util.List;
import java.util.Optional;

/**
 * Immutable, read-only frame snapshot produced from the last simulated ticks for one world.
 * Lists are unmodifiable/read-only views; renderers only read. Simulation never observes render
 * output, temporary interpolated ribbon heads or GL state.
 */
public interface FxFrameSnapshot {

    FxWorldId worldId();

    long clientTick();

    float partialTick();

    /** Monotonic snapshot revision for diagnostics/tests. */
    long revision();

    List<FxParticleView> particles();

    List<FxRibbonView> ribbons();

    List<FxBeamView> beams();

    Optional<FxBloomProfile> bloomProfile();

    FxRuntimeStats stats();
}
