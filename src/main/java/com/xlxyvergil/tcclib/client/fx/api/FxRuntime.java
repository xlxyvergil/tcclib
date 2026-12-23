package com.xlxyvergil.tcclib.client.fx.api;

import java.util.List;
import java.util.Optional;

/**
 * Shared client-only effects runtime access point for one TCCLib version. The concrete provider
 * is installed by the implementation in the integration layer; this contract itself contains no runtime or effects implementation.
 * All calls and ticks are main/client-thread ordered; there is no async worker. Simulation advances
 * only in {@link #tick(long)} at the client 20 tps cadence; rendering only reads frame snapshots.
 */
public interface FxRuntime {

    /** Registers an immutable built-in definition (shared by all instances of its id). */
    void register(FxEffectDefinition definition);

    boolean unregister(FxEffectId effectId);

    Optional<FxEffectDefinition> definition(FxEffectId effectId);

    List<FxEffectDefinition> definitions();

    /** Returns the scene for this world incarnation, opening it if necessary. */
    FxScene openScene(FxWorldId worldId);

    Optional<FxScene> findScene(FxWorldId worldId);

    List<FxScene> openScenes();

    /** Advances every open scene by exactly one client tick; never called by a render frame. */
    void tick(long clientTick);

    /** Read-only frame snapshots for renderers; capture must not mutate simulation or history. */
    FxFrameSource frameSource();

    /** World exit/dimension change/detach: removes the scene and all its state with the given mode. */
    void closeScene(FxWorldId worldId, FxStopMode mode);

    void closeAll(FxStopMode mode);

    /** Applies a self-owned cache/instance reload scope; GPU work stays on the render thread. */
    void reload(FxReloadKind kind);

    FxRuntimeStats stats();
}
