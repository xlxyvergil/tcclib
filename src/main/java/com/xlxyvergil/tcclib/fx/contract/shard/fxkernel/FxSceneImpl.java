package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

import com.xlxyvergil.tcclib.client.fx.api.FxBeamCornerView;
import com.xlxyvergil.tcclib.client.fx.api.FxBeamSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxBeamView;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomProfile;
import com.xlxyvergil.tcclib.client.fx.api.FxColor;
import com.xlxyvergil.tcclib.client.fx.api.FxComponentState;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectHandle;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectId;
import com.xlxyvergil.tcclib.client.fx.api.FxFrameSnapshot;
import com.xlxyvergil.tcclib.client.fx.api.FxHostKey;
import com.xlxyvergil.tcclib.client.fx.api.FxInstanceId;
import com.xlxyvergil.tcclib.client.fx.api.FxMaterial;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleEmitter;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleView;
import com.xlxyvergil.tcclib.client.fx.api.FxRibbonPoint;
import com.xlxyvergil.tcclib.client.fx.api.FxRibbonView;
import com.xlxyvergil.tcclib.client.fx.api.FxRuntimeStats;
import com.xlxyvergil.tcclib.client.fx.api.FxScene;
import com.xlxyvergil.tcclib.client.fx.api.FxStopMode;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailUvMode;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailWidthBasis;
import com.xlxyvergil.tcclib.client.fx.api.FxVec2;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;
import com.xlxyvergil.tcclib.client.fx.api.FxWorldId;
import com.xlxyvergil.tcclib.fx.contract.shard.fxmath.FxMath;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Mutable state of exactly one world incarnation. All particle, ribbon, instance and endpoint state
 * is per scene; definitions are shared read-only. Ticking is main-thread ordered and fixed at one
 * client tick per {@link #tick(long)}; capture is read-only.
 */
final class SceneImpl implements FxScene {

    final FxKernelRuntime runtime;
    final FxWorldId worldId;
    final FxKernelProfile profile;
    final FxMath math;
    final FxKernelLimits limits;

    final LinkedHashMap<Long, FxInstanceImpl> instances = new LinkedHashMap<>();
    final ArrayList<FxParticle> particles = new ArrayList<>();
    final ArrayList<FxRibbon> ribbons = new ArrayList<>();
    long lastClientTick;

    SceneImpl(FxKernelRuntime runtime, FxWorldId worldId) {
        this.runtime = runtime;
        this.worldId = worldId;
        this.profile = runtime.profile;
        this.math = runtime.math;
        this.limits = runtime.limits;
    }

    @Override
    public FxWorldId worldId() {
        return worldId;
    }

    @Override
    public FxEffectHandle ensure(FxHostKey host, FxEffectId effectId) {
        Objects.requireNonNull(host, "host");
        Objects.requireNonNull(effectId, "effectId");
        if (!worldId.equals(host.world())) {
            throw new IllegalArgumentException("host world " + host.world() + " does not belong to scene " + worldId);
        }
        FxEffectDefinition def = runtime.definitionInternal(effectId);
        if (def == null) throw new IllegalArgumentException("effect definition is not registered: " + effectId);
        FxBloomProfile shared = runtime.sharedBloomProfile();
        if (shared == null || !shared.equals(def.bloomProfile())) {
            throw new IllegalStateException("scene global bloomProfile mismatch for " + effectId + " (kernel register enforces one shared profile)");
        }
        FxInstanceImpl existing = findLive(host, effectId);
        if (existing != null) return existing;
        long iid = runtime.nextInstanceId++;
        FxInstanceImpl inst = new FxInstanceImpl(this, new FxInstanceId(iid), host, def);
        instances.put(iid, inst);
        return inst;
    }

    private FxInstanceImpl findLive(FxHostKey host, FxEffectId effectId) {
        for (FxInstanceImpl inst : instances.values()) {
            if (inst.isAlive() && inst.host.equals(host) && inst.definition.id().equals(effectId)) return inst;
        }
        return null;
    }

    @Override
    public Optional<FxEffectHandle> find(FxHostKey host, FxEffectId effectId) {
        Objects.requireNonNull(host, "host");
        Objects.requireNonNull(effectId, "effectId");
        FxInstanceImpl inst = findLive(host, effectId);
        return Optional.ofNullable(inst);
    }

    @Override
    public List<FxEffectHandle> handles() {
        ArrayList<FxEffectHandle> out = new ArrayList<>();
        for (FxInstanceImpl inst : instances.values()) if (inst.isAlive()) out.add(inst);
        return Collections.unmodifiableList(out);
    }

    @Override
    public List<FxEffectHandle> handlesFor(FxHostKey host) {
        Objects.requireNonNull(host, "host");
        ArrayList<FxEffectHandle> out = new ArrayList<>();
        for (FxInstanceImpl inst : instances.values()) if (inst.isAlive() && inst.host.equals(host)) out.add(inst);
        return Collections.unmodifiableList(out);
    }

    @Override
    public boolean isEmpty() {
        for (FxInstanceImpl inst : instances.values()) if (inst.isAlive()) return false;
        return instances.isEmpty();
    }

    private FxInstanceImpl requireInstance(FxEffectHandle handle) {
        Objects.requireNonNull(handle, "handle");
        if (!(handle instanceof FxInstanceImpl)) throw new IllegalArgumentException("handle does not belong to this kernel runtime");
        FxInstanceImpl inst = (FxInstanceImpl) handle;
        if (inst.scene != this) throw new IllegalArgumentException("handle belongs to another scene/world");
        return inst;
    }

    @Override
    public void stop(FxEffectHandle handle, FxStopMode mode) {
        Objects.requireNonNull(mode, "mode");
        FxInstanceImpl inst = requireInstance(handle);
        inst.stopAll(mode);
    }

    @Override
    public void stopHost(FxHostKey host, FxStopMode mode) {
        Objects.requireNonNull(host, "host");
        Objects.requireNonNull(mode, "mode");
        for (FxInstanceImpl inst : new ArrayList<>(instances.values())) {
            if (inst.isAlive() && inst.host.equals(host)) inst.stopAll(mode);
        }
    }

    @Override
    public void stopAll(FxStopMode mode) {
        Objects.requireNonNull(mode, "mode");
        for (FxInstanceImpl inst : new ArrayList<>(instances.values())) {
            if (inst.isAlive()) inst.stopAll(mode);
        }
    }

    @Override
    public int cullBeyond(FxVec3 viewpoint, double maxHorizontalDistance, double maxVerticalDistance, FxStopMode mode) {
        Objects.requireNonNull(viewpoint, "viewpoint");
        Objects.requireNonNull(mode, "mode");
        if (!(maxHorizontalDistance >= 0.0d) || Double.isNaN(maxHorizontalDistance) || Double.isInfinite(maxHorizontalDistance)
                || !(maxVerticalDistance >= 0.0d) || Double.isNaN(maxVerticalDistance) || Double.isInfinite(maxVerticalDistance)) {
            throw new IllegalArgumentException("cull distances must be finite and >= 0");
        }
        int entered = 0;
        for (FxInstanceImpl inst : new ArrayList<>(instances.values())) {
            if (!inst.isAlive()) continue;
            double dx = inst.host.blockX() - viewpoint.x();
            double dz = inst.host.blockZ() - viewpoint.z();
            double dy = inst.host.blockY() - viewpoint.y();
            double horiz = Math.sqrt(dx * dx + dz * dz);
            if (horiz > maxHorizontalDistance || Math.abs(dy) > maxVerticalDistance) {
                boolean wasEmitting = false;
                for (FxComponentBase c : inst.components.values()) if (c.state == FxComponentState.ACTIVE) wasEmitting = true;
                inst.stopAll(mode);
                if (wasEmitting) entered++;
            }
        }
        return entered;
    }

    // ------------------------------------------------------------------ simulation tick

    void tick(long clientTick) {
        if (!profile.isLegacy()) {
            tickModern(clientTick);
            return;
        }
        lastClientTick = clientTick;
        // 1. emitter/beam component step (emission spawns particles and trail ribbons into this scene)
        for (FxInstanceImpl inst : new ArrayList<>(instances.values())) {
            if (inst.isAlive()) inst.tickComponents();
        }
        // 2. legacy attached trails tick BEFORE their parents. Real TrailsSetting.setup emits the trail
        // into ParticleEmitter.waitToAdded from inside TileParticle.setup, so the trail sits ahead of its
        // parent in the real queue; its head sample is the parent origin and it is only flagged removed
        // by onUpdate after the parent's removal was observed. Modern keeps its own order below.
        int ribbonCount = ribbons.size();
        if (profile.isLegacy()) {
            for (int i = 0; i < ribbonCount; i++) {
                FxRibbon r = ribbons.get(i);
                if (!r.discarded) r.tick();
            }
        }
        // 3. simulation tick of every live particle, including those born this tick (Emitter.update order)
        int particleCount = particles.size();
        for (int i = 0; i < particleCount; i++) {
            FxParticle p = particles.get(i);
            if (!p.discarded) p.tick();
        }
        // 4. modern ribbon histories after their parents moved (legacy ticked in step 2)
        if (!profile.isLegacy()) {
            for (int i = 0; i < ribbonCount; i++) {
                FxRibbon r = ribbons.get(i);
                if (!r.discarded) r.tick();
            }
        }
        // 4. reap dead/discarded particles
        for (int i = particles.size() - 1; i >= 0; i--) {
            FxParticle p = particles.get(i);
            if (p.discarded || p.removed) {
                particles.remove(i);
                if (!p.discarded) {
                    p.owner.onParticleGone(p);
                    runtime.releaseParticleSlot();
                }
            }
        }
        // 5. reap dead ribbons
        for (int i = ribbons.size() - 1; i >= 0; i--) {
            FxRibbon r = ribbons.get(i);
            if (r.dead || r.discarded) {
                if (!r.discarded) {
                    r.owner.scene.runtime.liveRibbonPoints -= r.size;
                    r.size = 0;
                }
                ribbons.remove(i);
                r.owner.onRibbonGone(r);
            }
        }
        // 6. component residual -> stopped and instance drain
        for (FxInstanceImpl inst : new ArrayList<>(instances.values())) {
            if (inst.isAlive()) inst.onTickEnd();
        }
    }

    /**
     * Modern 2.2.12 per-emitter tick order: each emitter first updates its already-live particles by the
     * full dt=1, then runs its emission slice (newborn particles are advanced by their own
     * (1-birthFraction)*dt inside spawnParticleModern). Legacy keeps the original emit-then-tick-all
     * ordering in tick(long) above bit-for-bit.
     */
    private void tickModern(long clientTick) {
        lastClientTick = clientTick;
        ArrayList<FxParticle> existing = new ArrayList<>(particles);
        for (FxInstanceImpl inst : new ArrayList<>(instances.values())) {
            if (!inst.isAlive()) continue;
            for (FxEmitterRuntime er : inst.emitters.values()) {
                for (FxParticle p : existing) {
                    if (!p.discarded && p.owner == er) p.tickModern(1f);
                }
                er.tickComponent();
            }
            for (FxBeamRuntime br : inst.beams.values()) br.tickComponent();
        }
        int ribbonCount = ribbons.size();
        for (int i = 0; i < ribbonCount; i++) {
            FxRibbon r = ribbons.get(i);
            if (!r.discarded) r.tick();
        }
        for (int i = particles.size() - 1; i >= 0; i--) {
            FxParticle p = particles.get(i);
            if (p.discarded || p.removed) {
                particles.remove(i);
                if (!p.discarded) {
                    p.owner.onParticleGone(p);
                    runtime.releaseParticleSlot();
                }
            }
        }
        for (int i = ribbons.size() - 1; i >= 0; i--) {
            FxRibbon r = ribbons.get(i);
            if (r.dead || r.discarded) {
                if (!r.discarded) {
                    runtime.liveRibbonPoints -= r.size;
                    r.size = 0;
                }
                ribbons.remove(i);
                r.owner.onRibbonGone(r);
            }
        }
        for (FxInstanceImpl inst : new ArrayList<>(instances.values())) {
            if (inst.isAlive()) inst.onTickEnd();
        }
    }

    /** Hard purge of all particles of one emitter, counted as discarded residuals. */
    void purgeParticlesOf(FxEmitterRuntime owner) {
        int removedCount = 0;
        Iterator<FxParticle> it = particles.iterator();
        while (it.hasNext()) {
            FxParticle p = it.next();
            if (p.owner == owner) {
                it.remove();
                if (!p.discarded) {
                    if (!p.removed) removedCount++;
                    p.discarded = true;
                    runtime.releaseParticleSlot();
                }
            }
        }
        runtime.discardedResiduals += removedCount;
    }

    /** Hard purge of all ribbons of one emitter. */
    void purgeRibbonsOf(FxEmitterRuntime owner) {
        ArrayList<FxRibbon> victims = new ArrayList<>();
        for (FxRibbon r : ribbons) if (r.owner == owner) victims.add(r);
        for (FxRibbon r : victims) {
            if (!r.discarded && r.size > 0) runtime.discardedResiduals++;
            r.discard();
            ribbons.remove(r);
        }
    }

    void removeInstance(FxInstanceImpl inst) {
        // defensive: remove any child state still attached to a hard-dead instance
        for (FxEmitterRuntime er : inst.emitters.values()) {
            purgeParticlesOf(er);
            purgeRibbonsOf(er);
        }
        instances.remove(inst.id.value());
    }

    /** Discards the complete scene state (world close); every remaining child is a forced residual discard. */
    void discardAll(FxStopMode mode) {
        for (FxParticle p : particles) {
            if (!p.discarded) {
                if (!p.removed) runtime.discardedResiduals++;
                p.discarded = true;
                runtime.releaseParticleSlot();
            }
        }
        particles.clear();
        for (FxRibbon r : ribbons) {
            if (!r.discarded && r.size > 0) runtime.discardedResiduals++;
            r.discard();
        }
        ribbons.clear();
        instances.clear();
    }

    // ------------------------------------------------------------------ read-only frame capture

    FxFrameSnapshot capture(float partialTick, long revision, long clientTick) {
        ArrayList<FxParticleView> particleViews = new ArrayList<>();
        ArrayList<FxRibbonView> ribbonViews = new ArrayList<>();
        ArrayList<FxBeamView> beamViews = new ArrayList<>();
        FxBloomProfile bloomProfile = null;
        ArrayList<FxInstanceImpl> snapshotInstances = new ArrayList<>(instances.values());
        for (FxInstanceImpl inst : snapshotInstances) {
            if (!inst.isAlive()) continue;
            if (bloomProfile == null) bloomProfile = inst.definition.bloomProfile();
            FxInstanceId iid = inst.id;
            for (FxEmitterRuntime er : inst.emitters.values()) {
                FxParticleEmitter spec = er.spec;
                for (FxParticle p : particles) {
                    if (p.owner != er || p.removed || p.discarded) continue;
                    float[] pos = p.worldPosition(partialTick);
                    float[] prev = p.previousWorldPosition();
                    // Real legacy TileParticle.getRealSize(partial)/getRealColor(partial) interpolate the
                    // stored origin (previous state) to the current state. partial=0 is the origin, 0.5 the
                    // midpoint and 1 the current state (trail-phase profile TILE_PARTIAL rows). Modern
                    // frame exposure is intentionally unchanged.
                    float shownSize = p.sizeX;
                    float shownR = p.r, shownG = p.g, shownB = p.b, shownA = p.a;
                    if (profile.isLegacy()) {
                        shownSize = p.prevSizeX + (p.sizeX - p.prevSizeX) * partialTick;
                        shownR = p.prevR + (p.r - p.prevR) * partialTick;
                        shownG = p.prevG + (p.g - p.prevG) * partialTick;
                        shownB = p.prevB + (p.b - p.prevB) * partialTick;
                        shownA = p.prevA + (p.a - p.prevA) * partialTick;
                    }
                    particleViews.add(new FxParticleView(iid, spec.id(), new FxVec3(pos[0], pos[1], pos[2]),
                            new FxVec3(prev[0], prev[1], prev[2]), p.age, p.lifetime, shownSize, p.rotX,
                            new FxColor(shownR, shownG, shownB, shownA), spec.material(), spec.bloom()));
                }
            }
            for (FxBeamRuntime br : inst.beams.values()) {
                if (br.state != FxComponentState.ACTIVE || !br.evalReady) continue;
                FxVec3 source = br.source();
                FxVec3 destination = br.destination();
                if (source == null || destination == null) continue;
                FxBeamSpec spec = br.spec;
                FxColor color = new FxColor(((br.curArgb >> 16) & 0xff) / 255f, ((br.curArgb >> 8) & 0xff) / 255f,
                        (br.curArgb & 0xff) / 255f, ((br.curArgb >>> 24) & 0xff) / 255f);
                FxVec2 tiling = spec.uv().tiling();
                ArrayList<FxBeamCornerView> corners = new ArrayList<>(4);
                for (int c = 0; c < 4; c++) {
                    float vOff = br.curV + (c < 2 ? 0f : tiling.y());
                    corners.add(new FxBeamCornerView(c, br.curWidth, color, new FxVec2(br.curU, vOff), br.elapsedTicks));
                }
                beamViews.add(new FxBeamView(iid, spec.id(), source, destination, corners, spec.kind(), spec.material(), spec.bloom()));
            }
        }
        for (FxRibbon r : ribbons) {
            if (r.dead || r.discarded || r.size == 0) continue;
            FxInstanceImpl inst = r.owner.instance;
            if (!inst.isAlive()) continue;
            FxRibbonPoint[] pts = new FxRibbonPoint[r.size];
            int n = r.size;
            boolean legacyTrail = r.profile.isLegacy();
            float liveLr = 1f, liveLg = 1f, liveLb = 1f, liveLa = 1f;
            float parentR = 1f, parentG = 1f, parentB = 1f, parentA = 1f;
            if (legacyTrail) {
                // TrailParticle.getRealColor(partial): real render-time trail-lifetime color evaluated
                // at the parent's getT(partial) = t + partial/lifetime, and (inheritParticleColor) the
                // live parent getRealColor(partial) = lerp(origin, current, partial). Raw point colors
                // are never baked with a parent color, so a brand-new tail point has no white origin.
                FxParticle par = r.parent;
                float trailT = par.lifetime > 0 ? par.t + partialTick / (float) par.lifetime : par.t;
                int liveArgb = r.math.evalColor(r.spec.colorOverLifetime(), trailT, r.owner.instance.rootRandom, r.owner.emitterRandom, par.random);
                liveLr = ((liveArgb >> 16) & 0xff) / 255f;
                liveLg = ((liveArgb >> 8) & 0xff) / 255f;
                liveLb = (liveArgb & 0xff) / 255f;
                liveLa = ((liveArgb >>> 24) & 0xff) / 255f;
                if (r.spec.inheritParticleColor()) {
                    parentR = par.prevR + (par.r - par.prevR) * partialTick;
                    parentG = par.prevG + (par.g - par.prevG) * partialTick;
                    parentB = par.prevB + (par.b - par.prevB) * partialTick;
                    parentA = par.prevA + (par.a - par.prevA) * partialTick;
                }
            }
            for (int i = 0; i < n; i++) {
                float cr, cg, cb, ca;
                if (legacyTrail) {
                    cr = r.rawFacR[i] * liveLr * parentR;
                    cg = r.rawFacG[i] * liveLg * parentG;
                    cb = r.rawFacB[i] * liveLb * parentB;
                    ca = r.rawFacA[i] * liveLa * parentA;
                } else {
                    cr = r.prevR[i] + (r.curR[i] - r.prevR[i]) * partialTick;
                    cg = r.prevG[i] + (r.curG[i] - r.prevG[i]) * partialTick;
                    cb = r.prevB[i] + (r.curB[i] - r.prevB[i]) * partialTick;
                    ca = r.prevA[i] + (r.curA[i] - r.prevA[i]) * partialTick;
                }
                float norm = n <= 1 ? 0f : i / (float) (n - 1);
                pts[i] = new FxRibbonPoint(new FxVec3(r.px[i], r.py[i], r.pz[i]), r.width[i], new FxColor(cr, cg, cb, ca),
                        norm, r.ageTicks[i]);
            }
            FxTrailSpec spec = r.spec;
            FxTrailWidthBasis basis = spec.widthBasis() == FxTrailWidthBasis.VERSION_PROFILE ? FxTrailWidthBasis.WORLD_HALF_WIDTH : spec.widthBasis();
            FxTrailUvMode uvMode = spec.uvMode() == FxTrailUvMode.VERSION_PROFILE ? FxTrailUvMode.STRETCH : spec.uvMode();
            FxMaterial material = spec.material();
            ribbonViews.add(new FxRibbonView(inst.id, r.owner.id, List.of(pts), basis, material, spec.bloom(), uvMode, spec.uvTiling()));
        }
        return new FrameSnapshotImpl(worldId, clientTick, partialTick, revision, particleViews, ribbonViews, beamViews,
                Optional.ofNullable(bloomProfile), runtime.stats());
    }

    static final class FrameSnapshotImpl implements FxFrameSnapshot {
        private final FxWorldId worldId;
        private final long clientTick;
        private final float partialTick;
        private final long revision;
        private final List<FxParticleView> particles;
        private final List<FxRibbonView> ribbons;
        private final List<FxBeamView> beams;
        private final Optional<FxBloomProfile> bloomProfile;
        private final FxRuntimeStats stats;

        FrameSnapshotImpl(FxWorldId worldId, long clientTick, float partialTick, long revision, List<FxParticleView> particles,
                          List<FxRibbonView> ribbons, List<FxBeamView> beams, Optional<FxBloomProfile> bloomProfile, FxRuntimeStats stats) {
            this.worldId = worldId;
            this.clientTick = clientTick;
            this.partialTick = partialTick;
            this.revision = revision;
            this.particles = Collections.unmodifiableList(new ArrayList<>(particles));
            this.ribbons = Collections.unmodifiableList(new ArrayList<>(ribbons));
            this.beams = Collections.unmodifiableList(new ArrayList<>(beams));
            this.bloomProfile = bloomProfile;
            this.stats = stats;
        }

        @Override public FxWorldId worldId() { return worldId; }
        @Override public long clientTick() { return clientTick; }
        @Override public float partialTick() { return partialTick; }
        @Override public long revision() { return revision; }
        @Override public List<FxParticleView> particles() { return particles; }
        @Override public List<FxRibbonView> ribbons() { return ribbons; }
        @Override public List<FxBeamView> beams() { return beams; }
        @Override public Optional<FxBloomProfile> bloomProfile() { return bloomProfile; }
        @Override public FxRuntimeStats stats() { return stats; }
    }
}
