package com.xlxyvergil.tcclib.fx.contract.shard.fxservice;

import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectId;
import com.xlxyvergil.tcclib.client.fx.api.FxFrameSnapshot;
import com.xlxyvergil.tcclib.client.fx.api.FxReloadKind;
import com.xlxyvergil.tcclib.client.fx.api.FxRuntimeStats;
import com.xlxyvergil.tcclib.client.fx.api.FxStopMode;
import com.xlxyvergil.tcclib.client.fx.api.FxWorldId;
import com.xlxyvergil.tcclib.fx.contract.shard.fxkernel.FxKernelProfile;
import com.xlxyvergil.tcclib.fx.contract.shard.fxkernel.FxKernelRuntime;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Shared pure-Java client FX service: ONE engine per client/version and one world identity
 * generation for every participating module (workbench now, altar glue later).
 *
 * <p>Ownership model:</p>
 * <ul>
 *   <li>the service owns the single {@link FxKernelRuntime} and the single active
 *       {@link FxWorldId}; modules never create a runtime, scene tick or backend of their own;</li>
 *   <li>a module ({@link #registerModule(String)}) owns exactly its registered immutable
 *       definitions and the instances it created through {@link FxClientModule#ensure}; a
 *       module-local stop/reload touches only that module's hosts/definitions;</li>
 *   <li>world switch (new level identity or dimension), unload/logout, global/resource reload and
 *       close are the only whole-service cleanups; each performs exactly one HARD_DISCARD pass over
 *       every module and closes the runtime scenes once;</li>
 *   <li>{@link #clientTick(long)} is the single simulation advance for all modules and ignores
 *       repeat calls for the same client tick (or a tick not newer than the last advanced one).</li>
 * </ul>
 *
 * <p>No Minecraft, GL or event-bus type is referenced here. The version-specific client adapter
 * {@code com.xlxyvergil.tcclib.client.fx.FxClientRuntime} confines every call to the client/render
 * thread and owns the single fx-render backend (one per-frame render/Bloom submission).</p>
 */
public final class FxClientService {

    /** Stable module id used by the workbench controller on both MC lines. */
    public static final String WORKBENCH_MODULE = "tcclib:workbench";
    /** Placeholder world id of an empty read-only capture when no world is bound. */
    public static final FxWorldId NO_WORLD = new FxWorldId("tcclib:client_none", 0L);

    private final FxKernelProfile profile;
    private final FxKernelRuntime runtime;
    private final LinkedHashMap<String, FxClientModule> modules = new LinkedHashMap<>();

    private FxWorldId world;
    private Object levelToken;
    private String levelDimension;
    private long nextIncarnation;
    private long lastAdvancedTick = Long.MIN_VALUE;
    private boolean closed;

    private long worldBindings;
    private long worldSwitches;
    private long worldUnloads;
    private long globalReloads;
    private long resourceReloads;
    private long closes;
    private long tickRequests;
    private long tickAdvances;

    public FxClientService(FxKernelProfile profile) {
        this.profile = Objects.requireNonNull(profile, "profile");
        this.runtime = new FxKernelRuntime(profile);
    }

    public FxKernelProfile profile() {
        return profile;
    }

    /** The single engine. Exposed read-only for diagnostics/tests; callers must not tick/reload it directly. */
    public FxKernelRuntime runtime() {
        return runtime;
    }

    public boolean isClosed() {
        return closed;
    }

    public FxWorldId world() {
        return world;
    }

    /** Monotonic world-generation counter; every bound/switched world consumes one incarnation. */
    public long worldGeneration() {
        return nextIncarnation;
    }

    // ------------------------------------------------------------------ modules

    /**
     * Registers (or returns the existing) module handle. Repeating this call for the same module id
     * is idempotent and returns the same handle, so repeated init calls never create a second owner.
     */
    public FxClientModule registerModule(String moduleId) {
        requireOpen();
        Objects.requireNonNull(moduleId, "moduleId");
        if (moduleId.isBlank()) throw new IllegalArgumentException("moduleId must not be blank");
        FxClientModule existing = modules.get(moduleId);
        if (existing != null) return existing;
        FxClientModule created = new FxClientModule(this, moduleId);
        modules.put(moduleId, created);
        return created;
    }

    public FxClientModule module(String moduleId) {
        Objects.requireNonNull(moduleId, "moduleId");
        return modules.get(moduleId);
    }

    /** Immutable snapshot of module handles in registration order. */
    public List<FxClientModule> modules() {
        return List.of(modules.values().toArray(new FxClientModule[0]));
    }

    public int moduleCount() {
        return modules.size();
    }

    // ------------------------------------------------------------------ world identity / generation

    /**
     * Binds the currently observed client level identity. The same level object and dimension keep
     * the same {@link FxWorldId}; a different level object (direct dimension switch replaces the
     * ClientLevel without a null tick) or a different dimension performs one whole-service cleanup
     * and creates the next world generation. Passing {@code null} is equivalent to unload.
     */
    public FxWorldId bindWorld(Object observedLevel, String dimension) {
        requireOpen();
        if (observedLevel == null) {
            unloadWorld();
            return null;
        }
        Objects.requireNonNull(dimension, "dimension");
        if (world != null && levelToken == observedLevel && dimension.equals(levelDimension)) return world;
        boolean hadWorld = world != null;
        if (hadWorld) {
            hardClearAll();
            worldSwitches++;
        }
        world = new FxWorldId(dimension, ++nextIncarnation);
        levelToken = observedLevel;
        levelDimension = dimension;
        lastAdvancedTick = Long.MIN_VALUE;
        worldBindings++;
        return world;
    }

    /**
     * Explicit world switch (also used by standalone controller tests). A new incarnation never
     * reuses instance/random identities of the previous world; null unloads.
     */
    public void switchWorld(FxWorldId newWorld) {
        requireOpen();
        if (Objects.equals(world, newWorld)) return;
        boolean hadWorld = world != null;
        if (hadWorld) hardClearAll();
        world = newWorld;
        levelToken = null;
        levelDimension = newWorld == null ? null : newWorld.dimension();
        lastAdvancedTick = Long.MIN_VALUE;
        if (newWorld != null) {
            nextIncarnation = Math.max(nextIncarnation, newWorld.incarnation());
            worldBindings++;
            if (hadWorld) worldSwitches++;
        } else if (hadWorld) {
            worldUnloads++;
        }
    }

    /** Level unload / logout / exit: whole-service HARD cleanup once; repeat calls are no-ops. */
    public boolean unloadWorld() {
        requireOpen();
        if (world == null && levelToken == null) return false;
        boolean hadWorld = world != null;
        if (hadWorld) {
            hardClearAll();
            worldUnloads++;
        }
        world = null;
        levelToken = null;
        levelDimension = null;
        lastAdvancedTick = Long.MIN_VALUE;
        return hadWorld;
    }

    /** Whole-service HARD cleanup: every module's own handles, then the runtime scenes once. */
    private void hardClearAll() {
        for (FxClientModule m : new ArrayList<>(modules.values())) m.clearHostsInternal(FxStopMode.HARD_DISCARD, true);
        runtime.closeAll(FxStopMode.HARD_DISCARD);
    }

    // ------------------------------------------------------------------ single tick / read-only frame

    /**
     * Advances the one shared engine exactly once for {@code clientTick}. Returns false when no
     * world is bound, after close, or for a repeat/older tick. All modules share this one advance.
     */
    public boolean clientTick(long clientTick) {
        tickRequests++;
        if (closed || world == null) return false;
        if (clientTick <= lastAdvancedTick) return false;
        runtime.tick(clientTick);
        lastAdvancedTick = clientTick;
        tickAdvances++;
        return true;
    }

    /** Read-only frame capture of the current world (all modules in one snapshot, one Bloom profile). */
    public FxFrameSnapshot capture(float partialTick) {
        FxWorldId id = world != null ? world : NO_WORLD;
        return runtime.frameSource().capture(id, partialTick);
    }

    public FxRuntimeStats stats() {
        return runtime.stats();
    }

    // ------------------------------------------------------------------ global reload / close

    /**
     * Global reload (for example a client resource reload): clears every module's hosts and all
     * scenes once, resets the world binding, reloads the runtime with {@code kind}, then re-registers
     * every module's stored immutable definitions. The next bind creates the next world generation.
     */
    public void reloadAll(FxReloadKind kind) {
        Objects.requireNonNull(kind, "kind");
        reloadInternal(kind, false);
    }

    /** Convenience for a resource-pack reload: same whole-service clear + model re-registration. */
    public void onResourceReload() {
        reloadInternal(FxReloadKind.ALL, true);
    }

    private void reloadInternal(FxReloadKind kind, boolean resource) {
        requireOpen();
        hardClearAll();
        world = null;
        levelToken = null;
        levelDimension = null;
        lastAdvancedTick = Long.MIN_VALUE;
        runtime.reload(kind);
        if (kind != FxReloadKind.ASSET_CACHES) {
            for (FxClientModule m : new ArrayList<>(modules.values())) {
                for (FxEffectDefinition def : m.definitionsInternal()) runtime.register(def);
            }
        }
        globalReloads++;
        if (resource) resourceReloads++;
    }

    /**
     * Closes the service: one whole-service cleanup, runtime definitions/scenes cleared. Idempotent.
     * The MC adapter calls this on the render/client thread and then closes its GL backend.
     */
    public void close() {
        if (closed) return;
        hardClearAll();
        world = null;
        levelToken = null;
        levelDimension = null;
        lastAdvancedTick = Long.MIN_VALUE;
        runtime.reload(FxReloadKind.ALL);
        closed = true;
        closes++;
    }

    // ------------------------------------------------------------------ stable diagnostics

    /**
     * Deterministic diagnostic lines in a fixed order (no timestamps, identity hashes or
     * per-frame duplicates). Repeated calls without state changes are equal.
     */
    public List<String> diagnosticLines() {
        List<String> out = new ArrayList<>();
        out.add("service profile=" + profile.id() + " state=" + (closed ? "CLOSED" : "OPEN")
                + " engines=1 modules=" + modules.size() + " definitions=" + runtime.definitions().size());
        out.add("lifecycle worldBindings=" + worldBindings + " worldSwitches=" + worldSwitches
                + " worldUnloads=" + worldUnloads + " globalReloads=" + globalReloads
                + " resourceReloads=" + resourceReloads + " closes=" + closes
                + " tickRequests=" + tickRequests + " tickAdvances=" + tickAdvances
                + " runtimeTicks=" + runtime.stats().ticksAdvanced());
        out.add("world id=" + (world == null ? "none" : world.dimension() + "#" + world.incarnation())
                + " generation=" + nextIncarnation + " lastAdvancedTick=" + (lastAdvancedTick == Long.MIN_VALUE ? "none" : lastAdvancedTick));
        for (FxClientModule m : modules.values()) out.add(m.diagnosticLine());
        FxRuntimeStats s = runtime.stats();
        out.add("stats openScenes=" + s.openScenes() + " activeInstances=" + s.activeInstances()
                + " liveParticles=" + s.liveParticles() + " liveRibbons=" + s.liveRibbons()
                + " liveRibbonPoints=" + s.liveRibbonPoints() + " emitted=" + s.emittedTotal()
                + " rejectedSpawnPoolFull=" + s.rejectedSpawnPoolFull()
                + " rejectedRibbonCapacity=" + s.rejectedRibbonCapacity()
                + " discardedResiduals=" + s.discardedResiduals());
        return List.copyOf(out);
    }

    // ------------------------------------------------------------------ package-private module hooks

    void requireOpen() {
        if (closed) throw new IllegalStateException("FxClientService is closed");
    }

    FxEffectDefinition otherModuleDefinition(FxClientModule except, FxEffectId id) {
        for (FxClientModule m : modules.values()) {
            if (m == except) continue;
            for (FxEffectDefinition d : m.definitionsInternal()) if (d.id().equals(id)) return d;
        }
        return null;
    }

    void addModuleDefinition(FxClientModule module, FxEffectDefinition def) {
        requireOpen();
        FxEffectDefinition other = otherModuleDefinition(module, def.id());
        if (other != null && !other.equals(def)) {
            throw new IllegalArgumentException("effect id " + def.id() + " is already registered by another module with a different definition");
        }
        runtime.register(def);
    }

    /**
     * Swaps only one module's definitions in the shared runtime, leaving other modules' definitions
     * registered and their instances untouched. Rolls back added/removed ids if registration rejects.
     */
    void swapModuleDefinitions(FxClientModule module, List<FxEffectDefinition> oldDefs, List<FxEffectDefinition> newDefs) {
        requireOpen();
        Objects.requireNonNull(newDefs, "newDefs");
        for (FxEffectDefinition def : newDefs) {
            Objects.requireNonNull(def, "definition");
            FxEffectDefinition other = otherModuleDefinition(module, def.id());
            if (other != null && !other.equals(def)) {
                throw new IllegalArgumentException("effect id " + def.id() + " is already registered by another module with a different definition");
            }
        }
        List<FxEffectId> removed = new ArrayList<>();
        for (FxEffectDefinition old : oldDefs) {
            if (otherModuleDefinition(module, old.id()) == null && runtime.definition(old.id()).isPresent()) {
                runtime.unregister(old.id());
                removed.add(old.id());
            }
        }
        List<FxEffectId> added = new ArrayList<>();
        try {
            for (FxEffectDefinition def : newDefs) {
                boolean already = runtime.definition(def.id()).isPresent();
                runtime.register(def);
                if (!already) added.add(def.id());
            }
        } catch (RuntimeException ex) {
            for (FxEffectId id : added) runtime.unregister(id);
            for (FxEffectDefinition old : oldDefs) {
                if (runtime.definition(old.id()).isEmpty()) {
                    try {
                        runtime.register(old);
                    } catch (RuntimeException ignored) {
                        // best-effort rollback; original validation error is rethrown below
                    }
                }
            }
            throw ex;
        }
    }

}
