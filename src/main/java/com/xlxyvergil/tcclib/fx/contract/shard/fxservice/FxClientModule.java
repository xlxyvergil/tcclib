package com.xlxyvergil.tcclib.fx.contract.shard.fxservice;

import com.xlxyvergil.tcclib.client.fx.api.FxComponentHandle;
import com.xlxyvergil.tcclib.client.fx.api.FxComponentState;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectHandle;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectId;
import com.xlxyvergil.tcclib.client.fx.api.FxHostKey;
import com.xlxyvergil.tcclib.client.fx.api.FxScene;
import com.xlxyvergil.tcclib.client.fx.api.FxStopMode;
import com.xlxyvergil.tcclib.client.fx.api.FxTransform;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;
import com.xlxyvergil.tcclib.client.fx.api.FxWorldId;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One owner's handle on the shared {@link FxClientService}. A module (for example the workbench
 * controller or, in a later slice, an XLVB altar controller) declares immutable definitions and
 * registers its hosts/instances through this single entry. Every operation here is scoped to this
 * module's own definitions and handles: another module's definitions and live instances are never
 * stopped, unregistered or mutated.
 */
public final class FxClientModule {

    private final FxClientService service;
    private final String id;
    private final LinkedHashSet<FxEffectHandle> handles = new LinkedHashSet<>();
    private final List<Runnable> clearListeners = new ArrayList<>();
    private List<FxEffectDefinition> definitions = List.of();
    private long generation;

    FxClientModule(FxClientService service, String id) {
        this.service = service;
        this.id = id;
    }

    public String id() {
        return id;
    }

    // ------------------------------------------------------------------ definitions (module-owned)

    public List<FxEffectDefinition> definitions() {
        return definitions;
    }

    List<FxEffectDefinition> definitionsInternal() {
        return definitions;
    }

    public long definitionGeneration() {
        return generation;
    }

    public List<FxEffectId> definitionIds() {
        List<FxEffectId> out = new ArrayList<>();
        for (FxEffectDefinition d : definitions) out.add(d.id());
        return List.of(out.toArray(new FxEffectId[0]));
    }

    /**
     * Incrementally adds one definition. Re-adding the identical definition is idempotent (false);
     * a different definition under the same id must go through {@link #replaceDefinitions(List)}.
     */
    public boolean addDefinition(FxEffectDefinition definition) {
        service.requireOpen();
        Objects.requireNonNull(definition, "definition");
        for (FxEffectDefinition d : definitions) {
            if (d.id().equals(definition.id())) {
                if (d.equals(definition)) return false;
                throw new IllegalArgumentException("module " + id + " already declares " + definition.id() + " with a different definition");
            }
        }
        service.addModuleDefinition(this, definition);
        List<FxEffectDefinition> next = new ArrayList<>(definitions);
        next.add(definition);
        definitions = List.copyOf(next);
        generation++;
        return true;
    }

    /** Adds every definition in authored order; identical re-registration is idempotent. */
    public boolean registerDefinitions(List<FxEffectDefinition> newDefinitions) {
        return replaceDefinitions(newDefinitions);
    }

    /**
     * Module-local definition reload: stops ONLY this module's hosts (HARD_DISCARD), swaps ONLY
     * this module's effect ids in the shared runtime, and leaves other modules' definitions and
     * live instances untouched. Returns true when the published table changed.
     */
    public boolean replaceDefinitions(List<FxEffectDefinition> rebuilt) {
        service.requireOpen();
        Objects.requireNonNull(rebuilt, "rebuilt");
        List<FxEffectDefinition> next = List.copyOf(rebuilt);
        LinkedHashSet<FxEffectId> seen = new LinkedHashSet<>();
        for (FxEffectDefinition d : next) {
            Objects.requireNonNull(d, "definition");
            if (!seen.add(d.id())) throw new IllegalArgumentException("module " + id + " declares duplicate effect id " + d.id());
        }
        if (next.equals(definitions)) return false;
        clearHostsInternal(FxStopMode.HARD_DISCARD, true);
        service.swapModuleDefinitions(this, definitions, next);
        definitions = next;
        generation++;
        return true;
    }

    // ------------------------------------------------------------------ hosts / instances (one entry)

    /**
     * The single instance registration entry: ensures the live instance of one declared effect
     * under one declared host. Repeating the call returns the same live handle (idempotent).
     */
    public FxEffectHandle ensure(FxHostKey host, FxEffectId effectId) {
        service.requireOpen();
        Objects.requireNonNull(host, "host");
        Objects.requireNonNull(effectId, "effectId");
        if (!ownsDefinition(effectId)) {
            throw new IllegalArgumentException("module " + id + " has not declared effect definition " + effectId);
        }
        FxWorldId active = service.world();
        if (active == null) throw new IllegalStateException("module " + id + " cannot register a host without a bound client world");
        if (!active.equals(host.world())) {
            throw new IllegalArgumentException("host world " + host.world() + " is not the active service world " + active);
        }
        FxScene scene = service.runtime().findScene(active).orElseGet(() -> service.runtime().openScene(active));
        FxEffectHandle handle = scene.ensure(host, effectId);
        pruneDead();
        handles.add(handle);
        return handle;
    }

    public Optional<FxEffectHandle> find(FxHostKey host, FxEffectId effectId) {
        Objects.requireNonNull(host, "host");
        Objects.requireNonNull(effectId, "effectId");
        for (FxEffectHandle h : handles) {
            if (h.isAlive() && h.host().equals(host) && h.effectId().equals(effectId)) return Optional.of(h);
        }
        return Optional.empty();
    }

    /** This module's live handles in the current world, in creation order. */
    public List<FxEffectHandle> handles() {
        List<FxEffectHandle> out = new ArrayList<>();
        for (FxEffectHandle h : handles) if (h.isAlive()) out.add(h);
        return List.of(out.toArray(new FxEffectHandle[0]));
    }

    public List<FxEffectHandle> handlesFor(FxHostKey host) {
        Objects.requireNonNull(host, "host");
        List<FxEffectHandle> out = new ArrayList<>();
        for (FxEffectHandle h : handles) if (h.isAlive() && h.host().equals(host)) out.add(h);
        return List.of(out.toArray(new FxEffectHandle[0]));
    }

    /** Number of distinct hosts currently owning at least one live instance of this module. */
    public int hostCount() {
        LinkedHashSet<FxHostKey> keys = new LinkedHashSet<>();
        for (FxEffectHandle h : handles) if (h.isAlive()) keys.add(h.host());
        return keys.size();
    }

    public int liveHandleCount() {
        int n = 0;
        for (FxEffectHandle h : handles) if (h.isAlive()) n++;
        return n;
    }

    public boolean ownsDefinition(FxEffectId effectId) {
        for (FxEffectDefinition d : definitions) if (d.id().equals(effectId)) return true;
        return false;
    }

    // ------------------------------------------------------------------ anchors / transforms / component state

    public int setHostTransform(FxHostKey host, FxTransform worldTransform) {
        Objects.requireNonNull(host, "host");
        Objects.requireNonNull(worldTransform, "worldTransform");
        int n = 0;
        for (FxEffectHandle h : handles) {
            if (h.isAlive() && h.host().equals(host)) {
                h.setHostTransform(worldTransform);
                n++;
            }
        }
        return n;
    }

    public int setAnchor(FxHostKey host, String anchorId, FxVec3 worldPosition) {
        Objects.requireNonNull(host, "host");
        Objects.requireNonNull(anchorId, "anchorId");
        Objects.requireNonNull(worldPosition, "worldPosition");
        int n = 0;
        for (FxEffectHandle h : handles) {
            if (h.isAlive() && h.host().equals(host)) {
                h.setAnchor(anchorId, worldPosition);
                n++;
            }
        }
        return n;
    }

    /** Starts every component of this module's live instance under the host. */
    public boolean startEffect(FxHostKey host, FxEffectId effectId) {
        FxEffectHandle h = live(host, effectId);
        if (h == null) return false;
        for (String componentId : h.componentIds()) {
            FxComponentHandle c = h.component(componentId);
            if (c.state() != FxComponentState.ACTIVE) c.start();
        }
        return true;
    }

    /** Starts one component of this module's live instance; returns false when not found/already active. */
    public boolean startComponent(FxHostKey host, FxEffectId effectId, String componentId) {
        FxEffectHandle h = live(host, effectId);
        if (h == null || !h.componentIds().contains(componentId)) return false;
        FxComponentHandle c = h.component(componentId);
        if (c.state() == FxComponentState.ACTIVE) return false;
        c.start();
        return true;
    }

    /** Stops one component with the requested residual mode; returns false when not found. */
    public boolean stopComponent(FxHostKey host, FxEffectId effectId, String componentId, FxStopMode mode) {
        Objects.requireNonNull(mode, "mode");
        FxEffectHandle h = live(host, effectId);
        if (h == null || !h.componentIds().contains(componentId)) return false;
        h.component(componentId).stop(mode);
        return true;
    }

    /** Stops one effect instance of this module under the host; returns false when not found. */
    public boolean stopEffect(FxHostKey host, FxEffectId effectId, FxStopMode mode) {
        Objects.requireNonNull(mode, "mode");
        FxEffectHandle h = live(host, effectId);
        if (h == null) return false;
        h.stopAll(mode);
        pruneDead();
        return true;
    }

    /** Stops only this module's live handles under one host; other hosts/modules are untouched. */
    public void stopHost(FxHostKey host, FxStopMode mode) {
        Objects.requireNonNull(host, "host");
        Objects.requireNonNull(mode, "mode");
        for (FxEffectHandle h : new ArrayList<>(handles)) {
            if (h.host().equals(host)) {
                if (h.isAlive()) h.stopAll(mode);
                handles.remove(h);
            }
        }
        pruneDead();
    }

    /** Stops all of THIS module's handles in the current world; other modules keep running. */
    public void stopAll(FxStopMode mode) {
        Objects.requireNonNull(mode, "mode");
        clearHostsInternal(mode, true);
    }

    /** Registers a callback invoked whenever this module's hosts are cleared by the service. */
    public void addClearListener(Runnable listener) {
        clearListeners.add(Objects.requireNonNull(listener, "listener"));
    }

    /** Used by the service for whole-service cleanup/reload (notify owner so cached host tables clear). */
    void clearHostsInternal(FxStopMode mode, boolean notifyOwners) {
        for (FxEffectHandle h : new ArrayList<>(handles)) {
            if (h.isAlive()) h.stopAll(mode);
        }
        handles.clear();
        if (notifyOwners) {
            for (Runnable r : new ArrayList<>(clearListeners)) r.run();
        }
    }

    private FxEffectHandle live(FxHostKey host, FxEffectId effectId) {
        Objects.requireNonNull(host, "host");
        Objects.requireNonNull(effectId, "effectId");
        for (FxEffectHandle h : handles) {
            if (h.isAlive() && h.host().equals(host) && h.effectId().equals(effectId)) return h;
        }
        return null;
    }

    private void pruneDead() {
        handles.removeIf(h -> !h.isAlive());
    }

    String diagnosticLine() {
        StringBuilder ids = new StringBuilder();
        for (FxEffectDefinition d : definitions) {
            if (ids.length() > 0) ids.append(',');
            ids.append(d.id());
        }
        return "module id=" + id + " definitions=" + definitions.size() + " generation=" + generation
                + " hosts=" + hostCount() + " handles=" + liveHandleCount() + " ids=[" + ids + "]";
    }

}
