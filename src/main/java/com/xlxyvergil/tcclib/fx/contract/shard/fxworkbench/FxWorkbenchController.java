package com.xlxyvergil.tcclib.fx.contract.shard.fxworkbench;

import com.xlxyvergil.tcclib.client.fx.api.FxComponentHandle;
import com.xlxyvergil.tcclib.client.fx.api.FxComponentState;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectHandle;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectId;
import com.xlxyvergil.tcclib.client.fx.api.FxFrameSnapshot;
import com.xlxyvergil.tcclib.client.fx.api.FxHostKey;
import com.xlxyvergil.tcclib.client.fx.api.FxRuntimeStats;
import com.xlxyvergil.tcclib.client.fx.api.FxQuat;
import com.xlxyvergil.tcclib.client.fx.api.FxStopMode;
import com.xlxyvergil.tcclib.client.fx.api.FxTransform;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;
import com.xlxyvergil.tcclib.client.fx.api.FxWorldId;
import com.xlxyvergil.tcclib.fx.contract.shard.fxkernel.FxKernelProfile;
import com.xlxyvergil.tcclib.fx.contract.shard.fxkernel.FxKernelRuntime;
import com.xlxyvergil.tcclib.fx.contract.shard.fxservice.FxClientModule;
import com.xlxyvergil.tcclib.fx.contract.shard.fxservice.FxClientService;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure-Java controller for the workbench effects. It participates as the
 * {@link FxClientService#WORKBENCH_MODULE} module of the shared {@link FxClientService}: the
 * service owns the single {@link FxKernelRuntime} per client (profile = this MC line), the world
 * identity/tick and (in the client adapter) the single render backend. The controller registers
 * the five immutable definitions of the store, binds every
 * host's world anchors and drives ACTIVE transitions with the original ordering:
 *
 * <ul>
 *   <li>ambient: teshin = teshin_beam + teshin_spark; riven = riven_beam;</li>
 *   <li>riven ACTIVE enter: old normal stream is stopped with RESIDUAL_FADE, then riven_beam_active
 *       and riven_pillar (two nested central FxColumnStream layers + the kuva_spiral emitter) are
 *       ensured and started; the central streams therefore never exist while the workbench is idle;</li>
 *   <li>riven ACTIVE exit: pillar (both central stream layers + spiral) and active corner streams stop
 *       with RESIDUAL_FADE: already-born central particles keep travelling up the column and fade out
 *       within their 18-tick lifetime while the spiral keeps aging naturally, then normal riven_beam
 *       is started again; residual pillar handles stay bookmarked so a later HARD stop discards them;</li>
 *   <li>range exit / unload / reload: HARD_DISCARD removes residual particles and ribbons.</li>
 * </ul>
 *
 * <p>One simulation tick per client tick: {@link #hostTick} only updates per-host state/anchors;
 * {@link #endClientTick(long)} delegates to the shared service, which advances the kernel exactly
 * once for that client tick, no matter how many hosts/modules ticked. Rendering calls
 * {@link #capture(float)} which is read-only. All geometry (coreY, source offsets, pillar base)
 * comes from the injected {@link WorkbenchGeometry}, so the MC facade is the only place that
 * reads {@code WorkbenchCoreMath}.</p>
 *
 * <p>Module isolation: {@link #stopHost}, {@link #stopConverting} and {@link #reloadDefinitions}
 * touch only workbench hosts/definitions through {@link FxClientModule}; they never reload or
 * close the shared runtime, so another module's (for example altar) definitions and instances
 * survive. {@link #unloadWorld}/{@link #switchWorld} are whole-service operations reserved for
 * world exit/switch.</p>
 */
public final class FxWorkbenchController {

    /** Live geometry provider implemented by the MC facade using WorkbenchCoreMath. */
    public interface WorkbenchGeometry {
        float coreY(float gameTime);

        float sourceX(int corner);

        float sourceY();

        float sourceZ(int corner);

        float pillarBaseY();
    }

    private final FxClientService service;
    private final FxClientModule module;
    private final FxKernelProfile profile;
    private final FxWorkbenchDefinitionStore store;
    private final WorkbenchGeometry geometry;
    private final FxEffectId teshinBeamId = FxWorkbenchDefinitions.id(FxWorkbenchDefinitions.TESHIN_BEAM);
    private final FxEffectId teshinSparkId = FxWorkbenchDefinitions.id(FxWorkbenchDefinitions.TESHIN_SPARK);
    private final FxEffectId rivenBeamId = FxWorkbenchDefinitions.id(FxWorkbenchDefinitions.RIVEN_BEAM);
    private final FxEffectId rivenActiveId = FxWorkbenchDefinitions.id(FxWorkbenchDefinitions.RIVEN_BEAM_ACTIVE);
    private final FxEffectId rivenPillarId = FxWorkbenchDefinitions.id(FxWorkbenchDefinitions.RIVEN_PILLAR);
    private final Map<PosKey, Host> hosts = new LinkedHashMap<>();

    private long advancedCount;

    /**
     * Standalone convenience constructor (unit tests, isolated pure-Java use): creates a private
     * single-module {@link FxClientService}. Production client wiring injects the shared service
     * through {@link #FxWorkbenchController(FxClientService, WorkbenchGeometry)}.
     */
    public FxWorkbenchController(FxKernelProfile profile, WorkbenchGeometry geometry) {
        this(new FxClientService(Objects.requireNonNull(profile, "profile")), geometry);
    }

    /** Injects the client-wide shared service; the controller never creates a second runtime/backend. */
    public FxWorkbenchController(FxClientService service, WorkbenchGeometry geometry) {
        this.service = Objects.requireNonNull(service, "service");
        this.profile = service.profile();
        this.geometry = Objects.requireNonNull(geometry, "geometry");
        this.store = new FxWorkbenchDefinitionStore(profile);
        this.module = service.registerModule(FxClientService.WORKBENCH_MODULE);
        module.registerDefinitions(store.definitions());
        module.addClearListener(hosts::clear);
    }

    public FxKernelProfile profile() {
        return profile;
    }

    public FxKernelRuntime runtime() {
        return service.runtime();
    }

    /** The shared client FX service this controller is attached to. */
    public FxClientService service() {
        return service;
    }

    /** The workbench's own module handle in the shared service. */
    public FxClientModule module() {
        return module;
    }

    public FxWorkbenchDefinitionStore store() {
        return store;
    }

    /** Number of hosts currently tracked by the controller (residual-only instances excluded). */
    public int hostCount() {
        return hosts.size();
    }

    public FxRuntimeStats stats() {
        return service.stats();
    }

    public long advancedCount() {
        return advancedCount;
    }

    public FxWorldId world() {
        return service.world();
    }

    // ------------------------------------------------------------------ world lifecycle

    /**
     * Switches the active world identity. Any previous world's hosts are HARD_DISCARDed and its
     * scene closed; instance ids / random streams of a new incarnation never collide with old ones.
     */
    public void switchWorld(FxWorldId newWorld) {
        service.switchWorld(newWorld);
        hosts.clear();
    }

    /** Level unload / logout: hard clear of everything, no survivor from the old world. */
    public void unloadWorld() {
        service.unloadWorld();
        hosts.clear();
    }

    /**
     * Workbench-local definition reload: stops only workbench hosts, rebuilds the definition table
     * and swaps only workbench effect ids in the shared runtime. Other modules' definitions and
     * live instances are untouched (no whole-runtime reload here).
     */
    public boolean reloadDefinitions() {
        boolean changed = store.reload();
        if (!changed) return false;
        module.replaceDefinitions(store.definitions());
        return true;
    }

    // ------------------------------------------------------------------ per-host tick

    /**
     * Client tick entry for one BlockEntity ticker call. Must be invoked once per host per client
     * tick; simulation advances only in {@link #endClientTick(long)}.
     */
    public void hostTick(FxWorldId worldId, long x, long y, long z, boolean riven, boolean converting, float spinDir, float gameTime) {
        Objects.requireNonNull(worldId, "worldId");
        if (!worldId.equals(service.world())) switchWorld(worldId);
        PosKey key = new PosKey(x, y, z);
        Host h = hosts.get(key);
        if (h != null && h.riven != riven) {
            stopHandles(h, FxStopMode.HARD_DISCARD);
            hosts.remove(key);
            h = null;
        }
        if (h == null) {
            h = new Host(key, worldId, riven, spinDir, new FxHostKey(worldId, riven ? "riven_workbench" : "teshin_workbench", x, y, z));
            hosts.put(key, h);
            ensureAmbient(h);
        }
        h.lastGameTime = gameTime;
        applyHostTransform(h);
        applyAnchors(h, gameTime);

        if (riven) {
            if (converting && !h.converting) {
                startConverting(h, gameTime);
            } else if (!converting && h.converting) {
                stopConverting(h, gameTime);
            }
        }
    }

    /**
     * Advances the shared service exactly once for the given client tick (repeat calls for the
     * same tick or calls from other modules are ignored by the service's single tick owner).
     * Candidate client wiring ticks through the shared adapter; this method stays as the
     * compatibility entry used by standalone regressions.
     */
    public boolean endClientTick(long clientTick) {
        if (service.clientTick(clientTick)) {
            advancedCount++;
            return true;
        }
        return false;
    }

    /** Read-only frame capture of the current world. */
    public FxFrameSnapshot capture(float partialTick) {
        return service.capture(partialTick);
    }

    // ------------------------------------------------------------------ original transition ordering

    private void ensureAmbient(Host h) {
        if (h.riven) {
            h.ambient = module.ensure(h.key, rivenBeamId);
            startAll(h.ambient);
        } else {
            h.spark = module.ensure(h.key, teshinSparkId);
            startAll(h.spark);
            h.ambient = module.ensure(h.key, teshinBeamId);
            startAll(h.ambient);
        }
    }

    private void startConverting(Host h, float gameTime) {
        if (h.ambient != null) {
            // old normal beams naturally fade out first (same order as the original binding)
            retire(h, h.ambient);
            h.ambient = null;
        }
        pruneResidual(h);
        h.active = module.ensure(h.key, rivenActiveId);
        h.residual.remove(h.active);
        startAll(h.active);
        if (h.pillar == null) {
            h.pillar = module.ensure(h.key, rivenPillarId);
            h.residual.remove(h.pillar);
            startAll(h.pillar);
        }
        h.converting = true;
        applyHostTransform(h);
        applyAnchors(h, gameTime);
    }

    private void stopConverting(Host h, float gameTime) {
        if (h.pillar != null) {
            retire(h, h.pillar);
            h.pillar = null;
        }
        if (h.active != null) {
            retire(h, h.active);
            h.active = null;
        }
        pruneResidual(h);
        h.ambient = module.ensure(h.key, rivenBeamId);
        h.residual.remove(h.ambient);
        startAll(h.ambient);
        h.converting = false;
        applyHostTransform(h);
        applyAnchors(h, gameTime);
    }

    /** External hook: stop only the conversion overlay of one host, ambient stays. */
    public void stopConverting(long x, long y, long z) {
        Host h = hosts.get(new PosKey(x, y, z));
        if (h != null && h.converting && service.world() != null) stopConverting(h, h.lastGameTime);
    }

    /** Hard stop of one host: removal, chunk unload, range exit. Residuals are discarded. */
    public void stopHost(long x, long y, long z, FxStopMode mode) {
        Host h = hosts.remove(new PosKey(x, y, z));
        if (h != null) stopHandles(h, mode);
    }

    /** Hard stop of every host in a world (e.g. logout while keeping the runtime object). */
    public void stopAllInWorld(FxWorldId worldId, FxStopMode mode) {
        for (PosKey k : new ArrayList<>(hosts.keySet())) {
            Host h = hosts.get(k);
            if (h != null && h.world.equals(worldId)) {
                hosts.remove(k);
                stopHandles(h, mode);
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private void startAll(FxEffectHandle handle) {
        for (String componentId : handle.componentIds()) {
            FxComponentHandle c = handle.component(componentId);
            if (c.state() != FxComponentState.ACTIVE) c.start();
        }
    }

    private void stopHandles(Host h, FxStopMode mode) {
        List<FxEffectHandle> live = new ArrayList<>(handles(h));
        if (h.residual != null) live.addAll(h.residual);
        for (FxEffectHandle handle : live) {
            if (handle != null && handle.isAlive()) handle.stopAll(mode);
        }
        if (mode == FxStopMode.HARD_DISCARD && h.residual != null) h.residual.clear();
    }

    /**
     * Stops one handle with RESIDUAL_FADE and remembers it as a draining residual of this host when
     * its particles/ribbons are still alive. Residuals are no longer referenced as ambient/active/
     * pillar, so without this bookkeeping a HARD host stop (block removal, chunk unload, range exit)
     * would leave the replaced stream's particles flying at the old location until their natural
     * lifetime ended. HARD_DISCARD always clears the remembered residuals together with the active handles.
     */
    private void retire(Host h, FxEffectHandle handle) {
        if (handle == null) return;
        handle.stopAll(FxStopMode.RESIDUAL_FADE);
        if (handle.isAlive() && !h.residual.contains(handle)) h.residual.add(handle);
    }

    /** Drops drained residual handles from a host's bookkeeping list. */
    private void pruneResidual(Host h) {
        h.residual.removeIf(handle -> !handle.isAlive());
    }

    private List<FxEffectHandle> handles(Host h) {
        List<FxEffectHandle> out = new ArrayList<>(4);
        if (h.ambient != null) out.add(h.ambient);
        if (h.spark != null) out.add(h.spark);
        if (h.active != null) out.add(h.active);
        if (h.pillar != null) out.add(h.pillar);
        return out;
    }

    private void applyHostTransform(Host h) {
        for (FxEffectHandle handle : handles(h)) {
            if (!handle.isAlive()) continue;
            handle.setHostTransform(new FxTransform(
                    new FxVec3(h.pos.x + 0.5f, h.pos.y, h.pos.z + 0.5f), FxQuat.IDENTITY, new FxVec3(1f, 1f, 1f)));
        }
    }

    private void applyAnchors(Host h, float gameTime) {
        FxVec3 core = new FxVec3(h.pos.x + 0.5f, h.pos.y + geometry.coreY(gameTime), h.pos.z + 0.5f);
        FxVec3 base = new FxVec3(h.pos.x + 0.5f, h.pos.y + geometry.pillarBaseY(), h.pos.z + 0.5f);
        for (FxEffectHandle handle : handles(h)) {
            if (!handle.isAlive()) continue;
            handle.setAnchor(FxWorkbenchDefinitions.ANCHOR_CORE, core);
            handle.setAnchor(FxWorkbenchDefinitions.ANCHOR_PILLAR_BASE, base);
            for (int k = 0; k < FxWorkbenchDefinitions.BEAM_COUNT; k++) {
                handle.setAnchor(FxWorkbenchDefinitions.SOURCE_ANCHOR_PREFIX + k,
                        new FxVec3(h.pos.x + 0.5f + geometry.sourceX(k), h.pos.y + geometry.sourceY(), h.pos.z + 0.5f + geometry.sourceZ(k)));
            }
        }
    }

    private static final class PosKey {
        final long x, y, z;

        PosKey(long x, long y, long z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof PosKey other)) return false;
            return x == other.x && y == other.y && z == other.z;
        }

        @Override
        public int hashCode() {
            long h = x * 73856093L ^ y * 19349663L ^ z * 83492791L;
            return (int) (h ^ (h >>> 32));
        }
    }

    private static final class Host {
        final PosKey pos;
        final FxWorldId world;
        final boolean riven;
        final float spinDir;
        final FxHostKey key;
        boolean converting;
        float lastGameTime;
        FxEffectHandle ambient;
        FxEffectHandle spark;
        FxEffectHandle active;
        FxEffectHandle pillar;
        /** Handles replaced with RESIDUAL_FADE that still own live residual particles/ribbons. */
        final List<FxEffectHandle> residual = new ArrayList<>();

        Host(PosKey pos, FxWorldId world, boolean riven, float spinDir, FxHostKey key) {
            this.pos = pos;
            this.world = world;
            this.riven = riven;
            this.spinDir = spinDir;
            this.key = key;
        }
    }
}
