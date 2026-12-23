package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

import com.xlxyvergil.tcclib.client.fx.api.FxBloomProfile;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectId;
import com.xlxyvergil.tcclib.client.fx.api.FxFrameSnapshot;
import com.xlxyvergil.tcclib.client.fx.api.FxFrameSource;
import com.xlxyvergil.tcclib.client.fx.api.FxReloadKind;
import com.xlxyvergil.tcclib.client.fx.api.FxRuntime;
import com.xlxyvergil.tcclib.client.fx.api.FxRuntimeStats;
import com.xlxyvergil.tcclib.client.fx.api.FxScene;
import com.xlxyvergil.tcclib.client.fx.api.FxStopMode;
import com.xlxyvergil.tcclib.client.fx.api.FxWorldId;
import com.xlxyvergil.tcclib.fx.contract.FxKernelService;
import com.xlxyvergil.tcclib.fx.contract.shard.fxmath.FxMath;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Pure-Java fx-kernel runtime implementing the {@link FxRuntime} port and the
 * {@link FxKernelService} marker. No Minecraft, GL or third-party effects-library types are referenced.
 *
 * <p>Simulation advances only through {@link #tick(long)} (exactly one client tick per call,
 * 20 tps); {@link #frameSource()} capture is read-only interpolation for rendering and never
 * spawns, ages, reseeds or reorders simulation state. Each world incarnation is an isolated
 * {@link SceneImpl}; each (host, effectId) instance owns its random stream and state.</p>
 */
public final class FxKernelRuntime implements FxRuntime, FxKernelService {

    final FxKernelProfile profile;
    final FxKernelLimits limits;
    final FxMath math;

    private final LinkedHashMap<FxEffectId, FxEffectDefinition> definitions = new LinkedHashMap<>();
    private final LinkedHashMap<FxWorldId, SceneImpl> scenes = new LinkedHashMap<>();

    long nextInstanceId = 1L;
    long nextParticleSeq = 1L;
    long nextRibbonSeq = 1L;
    long ticksAdvanced;
    long emittedTotal;
    long rejectedSpawnPoolFull;
    long rejectedRibbonCapacity;
    long discardedResiduals;
    long liveRibbonPoints;
    /** Currently live particles across all open scenes; this is the only quantity charged against limits.maxTotalParticles. */
    long liveParticlesTracked;
    long lastClientTick;
    long snapshotRevision;
    long assetReloadCount;
    long runtimeReloadCount;

    public FxKernelRuntime(FxKernelProfile profile, FxKernelLimits limits) {
        this.profile = Objects.requireNonNull(profile, "profile");
        this.limits = Objects.requireNonNull(limits, "limits");
        this.math = profile.math();
    }

    public FxKernelRuntime(FxKernelProfile profile) {
        this(profile, FxKernelLimits.defaults());
    }

    public static FxKernelRuntime legacy() {
        return new FxKernelRuntime(FxKernelProfile.LEGACY_1_20_1);
    }

    public static FxKernelRuntime modern() {
        return new FxKernelRuntime(FxKernelProfile.MODERN_1_21_1);
    }

    public FxKernelProfile profile() {
        return profile;
    }

    public FxKernelLimits limits() {
        return limits;
    }

    public FxMath math() {
        return math;
    }

    FxEffectDefinition definitionInternal(FxEffectId id) {
        return definitions.get(id);
    }

    /** The single global Bloom profile shared by every registered definition (null when none). */
    FxBloomProfile sharedBloomProfile() {
        for (FxEffectDefinition d : definitions.values()) return d.bloomProfile();
        return null;
    }

    @Override
    public void register(FxEffectDefinition definition) {
        Objects.requireNonNull(definition, "definition");
        FxDefinitionValidator.validate(profile, definition);
        FxBloomProfile shared = sharedBloomProfile();
        if (shared != null && !shared.equals(definition.bloomProfile())) {
            throw new IllegalArgumentException("conflicting bloomProfile for " + definition.id()
                    + ": one runtime/scene uses a single shared global FxBloomProfile (existing '" + shared.profileId()
                    + "', new '" + definition.bloomProfile().profileId() + "'); per-layer FxBloomBinding stays independent, "
                    + "use a separate FxKernelRuntime for a different global profile");
        }
        FxEffectDefinition existing = definitions.get(definition.id());
        if (existing != null) {
            if (existing.equals(definition)) return;
            throw new IllegalArgumentException("effect id already registered with a different definition: " + definition.id());
        }
        definitions.put(definition.id(), definition);
    }

    @Override
    public boolean unregister(FxEffectId effectId) {
        Objects.requireNonNull(effectId, "effectId");
        return definitions.remove(effectId) != null;
    }

    @Override
    public Optional<FxEffectDefinition> definition(FxEffectId effectId) {
        Objects.requireNonNull(effectId, "effectId");
        return Optional.ofNullable(definitions.get(effectId));
    }

    @Override
    public List<FxEffectDefinition> definitions() {
        return Collections.unmodifiableList(new ArrayList<>(definitions.values()));
    }

    @Override
    public FxScene openScene(FxWorldId worldId) {
        Objects.requireNonNull(worldId, "worldId");
        SceneImpl scene = scenes.get(worldId);
        if (scene == null) {
            scene = new SceneImpl(this, worldId);
            scenes.put(worldId, scene);
        }
        return scene;
    }

    @Override
    public Optional<FxScene> findScene(FxWorldId worldId) {
        Objects.requireNonNull(worldId, "worldId");
        return Optional.ofNullable(scenes.get(worldId));
    }

    @Override
    public List<FxScene> openScenes() {
        return Collections.unmodifiableList(new ArrayList<>(scenes.values()));
    }

    @Override
    public void tick(long clientTick) {
        ticksAdvanced++;
        lastClientTick = clientTick;
        for (SceneImpl scene : new ArrayList<>(scenes.values())) scene.tick(clientTick);
    }

    /**
     * Reserves one slot in the runtime-wide pool of currently live particles. The budget is shared
     * by every scene, instance and emitter of this runtime and is returned whenever a particle
     * leaves the live set (natural death or hard discard). emittedTotal is a lifetime diagnostic
     * counter and is never a capacity budget.
     */
    boolean tryReserveParticleSlot() {
        if (liveParticlesTracked >= limits.maxTotalParticles) {
            rejectedSpawnPoolFull++;
            return false;
        }
        liveParticlesTracked++;
        return true;
    }

    /** Returns the slot of one particle that has just left its scene's live set. */
    void releaseParticleSlot() {
        if (liveParticlesTracked <= 0L) {
            throw new IllegalStateException("particle pool accounting underflow: release without a live reservation");
        }
        liveParticlesTracked--;
    }

    @Override
    public FxFrameSource frameSource() {
        return new FrameSourceImpl();
    }

    @Override
    public void closeScene(FxWorldId worldId, FxStopMode mode) {
        Objects.requireNonNull(worldId, "worldId");
        Objects.requireNonNull(mode, "mode");
        SceneImpl scene = scenes.remove(worldId);
        if (scene != null) scene.discardAll(mode);
    }

    @Override
    public void closeAll(FxStopMode mode) {
        Objects.requireNonNull(mode, "mode");
        for (FxWorldId id : new ArrayList<>(scenes.keySet())) {
            SceneImpl scene = scenes.remove(id);
            if (scene != null) scene.discardAll(mode);
        }
    }

    @Override
    public void reload(FxReloadKind kind) {
        Objects.requireNonNull(kind, "kind");
        if (kind == FxReloadKind.ASSET_CACHES || kind == FxReloadKind.ALL) assetReloadCount++;
        if (kind == FxReloadKind.RUNTIME_AND_BUILTINS || kind == FxReloadKind.ALL) {
            closeAll(FxStopMode.HARD_DISCARD);
            definitions.clear();
            runtimeReloadCount++;
        }
    }

    @Override
    public FxRuntimeStats stats() {
        int activeInstances = 0;
        int liveParticles = 0;
        int liveRibbons = 0;
        for (SceneImpl scene : scenes.values()) {
            for (FxInstanceImpl inst : scene.instances.values()) if (inst.isAlive()) activeInstances++;
            liveParticles += scene.particles.size();
            liveRibbons += scene.ribbons.size();
        }
        return new FxRuntimeStats(scenes.size(), activeInstances, liveParticles, liveRibbons, (int) Math.min(Integer.MAX_VALUE, liveRibbonPoints),
                ticksAdvanced, emittedTotal, rejectedSpawnPoolFull, rejectedRibbonCapacity, discardedResiduals);
    }

    private final class FrameSourceImpl implements FxFrameSource {
        @Override
        public List<FxWorldId> worlds() {
            return Collections.unmodifiableList(new ArrayList<>(scenes.keySet()));
        }

        @Override
        public FxFrameSnapshot capture(FxWorldId worldId, float partialTick) {
            Objects.requireNonNull(worldId, "worldId");
            if (Float.isNaN(partialTick)) partialTick = 0f;
            SceneImpl scene = scenes.get(worldId);
            long rev = ++snapshotRevision;
            if (scene == null) {
                return new SceneImpl.FrameSnapshotImpl(worldId, lastClientTick, partialTick, rev, List.of(), List.of(), List.of(),
                        Optional.empty(), stats());
            }
            return scene.capture(partialTick, rev, lastClientTick);
        }
    }
}
