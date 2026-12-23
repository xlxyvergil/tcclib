package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

import com.xlxyvergil.tcclib.client.fx.api.FxBeamSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxComponentHandle;
import com.xlxyvergil.tcclib.client.fx.api.FxComponentState;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectHandle;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectId;
import com.xlxyvergil.tcclib.client.fx.api.FxHostKey;
import com.xlxyvergil.tcclib.client.fx.api.FxInstanceId;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleEmitter;
import com.xlxyvergil.tcclib.client.fx.api.FxStopMode;
import com.xlxyvergil.tcclib.client.fx.api.FxTransform;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;
import com.xlxyvergil.tcclib.fx.contract.shard.fxmath.FxStableRandom;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Isolated effect instance for one (host, effectId) pair inside a SceneImpl. Owns its anchor table,
 * host pose, root random stream and component runtimes; definitions stay shared and immutable.
 */
final class FxInstanceImpl implements FxEffectHandle {

    final SceneImpl scene;
    final FxInstanceId id;
    final FxEffectDefinition definition;
    final FxHostKey host;
    final FxStableRandom rootRandom;
    final Map<String, FxComponentBase> components = new LinkedHashMap<>();
    final Map<String, FxEmitterRuntime> emitters = new LinkedHashMap<>();
    final Map<String, FxBeamRuntime> beams = new LinkedHashMap<>();
    final Map<String, FxVec3> anchors = new LinkedHashMap<>();
    FxTransform hostTransform = FxXform.IDENTITY;
    boolean hardDead;
    boolean engaged;

    FxInstanceImpl(SceneImpl scene, FxInstanceId id, FxHostKey host, FxEffectDefinition definition) {
        this.scene = scene;
        this.id = id;
        this.host = host;
        this.definition = definition;
        long h = definition.seed();
        h ^= mix(id.value() * 0x9E3779B97F4A7C15L);
        h ^= mix(FxParticle.salt(host.hostKind()) ^ host.blockX() ^ (host.blockY() * 31L) ^ (host.blockZ() * 131L));
        h ^= mix(FxParticle.salt(host.world().dimension()) ^ host.world().incarnation());
        this.rootRandom = FxStableRandom.ofSeed(h);
        for (FxParticleEmitter emitter : definition.particleEmitters()) {
            FxEmitterRuntime rt = new FxEmitterRuntime(this, emitter);
            emitters.put(emitter.id(), rt);
            components.put(emitter.id(), rt);
        }
        for (FxBeamSpec beam : definition.beams()) {
            FxBeamRuntime rt = new FxBeamRuntime(this, beam);
            beams.put(beam.id(), rt);
            components.put(beam.id(), rt);
        }
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    FxTransform emitterWorldTransform(FxEmitterRuntime er) {
        FxVec3 origin = null;
        if (er.spec.originAnchor().isPresent()) origin = anchors.get(er.spec.originAnchor().get());
        return FxXform.compose(hostTransform, er.spec.transform(), origin);
    }

    @Override
    public FxInstanceId id() {
        return id;
    }

    @Override
    public FxEffectId effectId() {
        return definition.id();
    }

    @Override
    public FxHostKey host() {
        return host;
    }

    @Override
    public boolean isAlive() {
        return !hardDead;
    }

    @Override
    public FxComponentState state(String componentId) {
        FxComponentBase c = components.get(Objects.requireNonNull(componentId, "componentId"));
        if (c == null) throw new IllegalArgumentException("unknown component '" + componentId + "' in effect " + definition.id());
        return c.state();
    }

    @Override
    public List<String> componentIds() {
        return List.copyOf(components.keySet());
    }

    @Override
    public FxComponentHandle component(String componentId) {
        if (hardDead) throw new IllegalStateException("effect handle is no longer alive: " + id);
        FxComponentBase c = components.get(Objects.requireNonNull(componentId, "componentId"));
        if (c == null) throw new IllegalArgumentException("unknown component '" + componentId + "' in effect " + definition.id());
        return c;
    }

    @Override
    public void setAnchor(String anchorId, FxVec3 worldPosition) {
        if (hardDead) throw new IllegalStateException("effect handle is no longer alive: " + id);
        Objects.requireNonNull(anchorId, "anchorId");
        Objects.requireNonNull(worldPosition, "worldPosition");
        anchors.put(anchorId, worldPosition);
    }

    @Override
    public Optional<FxVec3> anchor(String anchorId) {
        return Optional.ofNullable(anchors.get(Objects.requireNonNull(anchorId, "anchorId")));
    }

    @Override
    public void setHostTransform(FxTransform worldTransform) {
        if (hardDead) throw new IllegalStateException("effect handle is no longer alive: " + id);
        this.hostTransform = Objects.requireNonNull(worldTransform, "worldTransform");
    }

    @Override
    public void renew(long ticks) {
        if (ticks < 0L) throw new IllegalArgumentException("ticks must be >= 0: " + ticks);
        if (hardDead) throw new IllegalStateException("effect handle is no longer alive: " + id);
        for (FxComponentBase c : components.values()) c.renew(ticks);
    }

    @Override
    public void emitOnce() {
        if (hardDead) throw new IllegalStateException("effect handle is no longer alive: " + id);
        for (FxComponentBase c : components.values()) c.emitOnce();
    }

    @Override
    public void stopAll(FxStopMode mode) {
        Objects.requireNonNull(mode, "mode");
        if (hardDead) return;
        engaged = true;
        if (mode == FxStopMode.HARD_DISCARD) {
            for (FxComponentBase c : new ArrayList<>(components.values())) {
                c.state = FxComponentState.STOPPED;
                c.leaseRemaining = -1L;
                c.onHardDiscard();
            }
            hardDead = true;
            scene.removeInstance(this);
            return;
        }
        for (FxComponentBase c : new ArrayList<>(components.values())) c.stop(mode);
        checkDrained();
    }

    void afterComponentStopped() {
        if (hardDead) return;
        if (!engaged) return;
        for (FxComponentBase c : components.values()) if (c.state != FxComponentState.STOPPED) return;
        // every component explicitly stopped: no residual can remain (hard purged, residual components
        // only reach STOPPED once their children are gone)
        hardDead = true;
        scene.removeInstance(this);
    }

    void checkDrained() {
        if (hardDead || !engaged) return;
        for (FxComponentBase c : components.values()) if (c.state != FxComponentState.STOPPED) return;
        hardDead = true;
        scene.removeInstance(this);
    }

    /** End-of-tick state maintenance: residual emitters become STOPPED when their children are gone. */
    void onTickEnd() {
        if (hardDead) return;
        for (FxEmitterRuntime er : emitters.values()) {
            if (er.state == FxComponentState.RESIDUAL || er.state == FxComponentState.ACTIVE) er.checkResidualDone();
        }
        checkDrained();
    }

    void tickComponents() {
        if (hardDead) return;
        for (FxEmitterRuntime er : emitters.values()) er.tickComponent();
        for (FxBeamRuntime br : beams.values()) br.tickComponent();
    }
}
