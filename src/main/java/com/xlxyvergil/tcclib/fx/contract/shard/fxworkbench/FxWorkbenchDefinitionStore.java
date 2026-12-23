package com.xlxyvergil.tcclib.fx.contract.shard.fxworkbench;

import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectId;
import com.xlxyvergil.tcclib.fx.contract.shard.fxkernel.FxKernelProfile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Reloadable, immutable-by-snapshot definition registry for the workbench effects.
 *
 * <p>All five definitions of one store share exactly one global Bloom profile (PER_EMITTER on
 * 1.20.1, GLOBAL_POST on 1.21.1) as required by the kernel register contract; per-layer
 * {@code FxBloomBinding}s remain independent. Conflict policy (never first-wins): registering a
 * different definition under an existing effect id is rejected with
 * {@link IllegalArgumentException}; a changed built-in table takes effect only through
 * {@link #reload()}, whose generation counter lets the controller perform a clean runtime reload
 * (HARD_DISCARD of all scenes, unregister + register) instead of silently keeping the old table.</p>
 *
 * <p>No external {@code .fx} parser is used. The authored table lives in
 * {@link FxWorkbenchDefinitions}; user resource differences for L20/L21 were NOT captured by the
 * baseline archive (zero generated .fx files existed in L20/L21 run directories), so no user edit
 * is claimed to be migrated.</p>
 */
public final class FxWorkbenchDefinitionStore {

    private final FxKernelProfile profile;
    private List<FxEffectDefinition> snapshot;
    private Map<FxEffectId, FxEffectDefinition> byId;
    private long generation;

    public FxWorkbenchDefinitionStore(FxKernelProfile profile) {
        this.profile = Objects.requireNonNull(profile, "profile");
        this.snapshot = FxWorkbenchDefinitions.definitions(profile);
        this.byId = index(snapshot);
        this.generation = 1L;
    }

    private static Map<FxEffectId, FxEffectDefinition> index(List<FxEffectDefinition> defs) {
        Map<FxEffectId, FxEffectDefinition> map = new LinkedHashMap<>();
        for (FxEffectDefinition d : defs) map.put(d.id(), d);
        return Collections.unmodifiableMap(map);
    }

    public FxKernelProfile profile() {
        return profile;
    }

    public long generation() {
        return generation;
    }

    public List<FxEffectDefinition> definitions() {
        return snapshot;
    }

    public Optional<FxEffectDefinition> definition(FxEffectId id) {
        return Optional.ofNullable(byId.get(Objects.requireNonNull(id, "id")));
    }

    public FxEffectDefinition require(FxEffectId id) {
        FxEffectDefinition d = byId.get(Objects.requireNonNull(id, "id"));
        if (d == null) throw new IllegalArgumentException("workbench definition not in store: " + id);
        return d;
    }

    /**
     * Rebuilds the table from the authored source and publishes a new immutable snapshot.
     * Returns true when the published table differs from the previous one.
     */
    public synchronized boolean reload() {
        List<FxEffectDefinition> rebuilt = FxWorkbenchDefinitions.definitions(profile);
        if (rebuilt.equals(snapshot)) return false;
        snapshot = rebuilt;
        byId = index(rebuilt);
        generation++;
        return true;
    }

    /** Stable authored ids in table order. */
    public List<FxEffectId> ids() {
        List<FxEffectId> out = new ArrayList<>();
        for (FxEffectDefinition d : snapshot) out.add(d.id());
        return Collections.unmodifiableList(out);
    }
}
