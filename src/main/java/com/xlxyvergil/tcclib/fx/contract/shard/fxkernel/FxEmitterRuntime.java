package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

import com.xlxyvergil.tcclib.client.fx.api.FxBurst;
import com.xlxyvergil.tcclib.client.fx.api.FxComponentState;
import com.xlxyvergil.tcclib.client.fx.api.FxEmission;
import com.xlxyvergil.tcclib.client.fx.api.FxNumber;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleEmitter;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxTransform;
import com.xlxyvergil.tcclib.fx.contract.shard.fxmath.FxMath;
import com.xlxyvergil.tcclib.fx.contract.shard.fxmath.FxStableRandom;

import java.util.ArrayList;

/**
 * Emitter component runtime: bounded per-emitter emission according to the registered timing
 * profile, particle spawning and residual ownership.
 *
 * <p>Legacy (Photon 1.1.17) rules verified against real EmissionSetting samples (kernel-emission-legacy.tsv):
 * count = (int)rate plus one when frac&gt;0 and age % (int)(1/frac) == 0 (Exacting); Random mode adds
 * one when nextFloat() &lt; frac. Bursts fire at age = startDelay + k*interval while
 * (cycles == 0 unlimited or k &lt; cycles); cycles=0 is unbounded, not zero repetitions. The
 * emitter clamps requested spawns to free slots (maxParticles minus live particles and trails) and
 * only then advances age/t (Emitter.update semantics verified from the real jar bytecode).</p>
 */
final class FxEmitterRuntime extends FxComponentBase {

    final FxParticleEmitter spec;
    final FxKernelProfile profile;
    final FxMath math;
    final FxStableRandom emitterRandom;
    final FxKernelProfile.Timing timing;
    final SceneImpl scene;

    int age;
    float ageF;
    float t;
    int delayRemaining;
    float modernAccum;
    boolean removed;
    int pendingOneShot;
    private final ArrayList<Float> modernFractionScratch = new ArrayList<>();
    int liveCount;
    int ownedRibbons;

    FxEmitterRuntime(FxInstanceImpl instance, FxParticleEmitter spec) {
        super(instance, spec.id());
        this.spec = spec;
        this.profile = instance.scene.profile;
        this.math = instance.scene.math;
        this.emitterRandom = instance.rootRandom.derive(FxParticle.salt("emitter:" + spec.id()));
        this.timing = profile.requireTiming(spec.emission().timingProfile());
        this.scene = instance.scene;
    }

    @Override
    protected boolean enabledInDefinition() {
        return spec.enabled();
    }

    FxTransform currentWorldTransform() {
        return instance.emitterWorldTransform(this);
    }

    @Override
    protected void onStart() {
        FxEmission em = spec.emission();
        age = 0;
        ageF = 0f;
        t = 0f;
        delayRemaining = em.startDelayTicks();
        modernAccum = 0f;
        removed = false;
        pendingOneShot = 0;
    }

    @Override
    protected void onEmitOnce() {
        if (pendingOneShot < 1024) pendingOneShot++;
    }

    @Override
    protected void onResidualEntry(boolean fromLeaseExpiry) {
        FxTrailSpec trail = spec.trail().orElse(null);
        if (trail != null && !trail.residualFade()) {
            // explicit hard residual semantics for the ribbon layer: drop histories immediately
            ArrayList<FxRibbon> victims = new ArrayList<>();
            for (FxRibbon r : instance.scene.ribbons) if (r.owner == this) victims.add(r);
            for (FxRibbon r : victims) {
                r.discard();
                ownedRibbons--;
                instance.scene.ribbons.remove(r);
                instance.scene.runtime.discardedResiduals++;
            }
        }
        checkResidualDone();
    }

    @Override
    protected void onHardDiscard() {
        instance.scene.purgeParticlesOf(this);
        instance.scene.purgeRibbonsOf(this);
        liveCount = 0;
        ownedRibbons = 0;
    }

    @Override
    protected void onActiveTick() {
        if (removed) {
            enterResidual(false);
            return;
        }
        if (delayRemaining > 0) {
            delayRemaining--;
            return;
        }
        boolean modern = timing == FxKernelProfile.Timing.MODERN_EXACT || timing == FxKernelProfile.Timing.MODERN_RANDOM;
        FxEmission em = spec.emission();
        ArrayList<Float> fractions = null;
        long scheduled;
        if (modern) {
            modernFractionScratch.clear();
            scheduled = modernCollectBirthFractions(1f, modernFractionScratch);
            fractions = modernFractionScratch;
        } else {
            scheduled = legacyScheduledStep();
        }
        if (pendingOneShot > 0) {
            FxBurst burst = em.burst().orElse(null);
            long wave = burst != null ? evalBurstCount(burst) : 1L;
            if (wave > 0L) {
                if (modern) for (long k = 0; k < wave * pendingOneShot; k++) modernFractionScratch.add(1f);
                scheduled += wave * pendingOneShot;
            }
            pendingOneShot = 0;
        }
        if (scheduled < 0L) scheduled = 0L;
        int max = em.maxParticles();
        int occupied = liveCount + ownedRibbons;
        int available = Math.max(0, max - occupied);
        int accepted = (int) Math.min(scheduled, (long) available);
        if (scheduled > accepted) {
            instance.scene.runtime.rejectedSpawnPoolFull += (scheduled - accepted);
        }
        for (int i = 0; i < accepted; i++) {
            if (modern) {
                float birthFraction = fractions != null && i < fractions.size() ? fractions.get(i) : 1f;
                spawnParticleModern(birthFraction, 1f);
            } else {
                spawnParticle();
            }
        }
        if (!modern) {
            int duration = em.durationTicks();
            if (age >= duration && !em.looping()) removed = true;
            age++;
            if (duration > 0) t = (age % duration) * 1f / duration;
        } else {
            int duration = em.durationTicks();
            ageF += 1f;
            age = (int) ageF;
            if (duration > 0) {
                if (em.looping()) t = (ageF % duration) / (float) duration;
                else t = Math.min(ageF / (float) duration, 1f);
            }
            if (ageF >= (float) duration && !em.looping()) removed = true;
        }
        if (removed) {
            enterResidual(false);
            checkResidualDone();
        }
    }

    private static boolean randomKind(FxNumber n) {
        return n instanceof FxNumber.RandomRange || n instanceof FxNumber.RandomCurve;
    }

    private long legacyScheduledStep() {
        FxEmission em = spec.emission();
        float rate = math.evalNumber(em.rate(), t, emitterRandom.decision(FxParticle.salt("emission-rate")));
        int count = (int) rate;
        float frac = rate - (float) count;
        if (timing == FxKernelProfile.Timing.LEGACY_EXACTING) {
            if (frac > 0f) {
                int period = (int) (1.0f / frac);
                if (period > 0 && age % period == 0) count++;
            }
        } else {
            if (emitterRandom.nextFloat() < frac) count++;
        }
        FxBurst burst = em.burst().orElse(null);
        if (burst != null) count += legacyBurst(burst);
        return count;
    }

    private long legacyBurst(FxBurst burst) {
        int d = age - burst.startDelayTicks();
        if (d < 0) return 0L;
        int interval = (int) math.evalNumber(burst.intervalTicks(), t, emitterRandom.decision(FxParticle.salt("burst-interval")));
        if (interval <= 0) throw new IllegalArgumentException("burst interval must be positive at tick " + age + ": " + interval);
        if (d % interval != 0) return 0L;
        if (burst.cycles() != 0 && (d / interval) >= burst.cycles()) return 0L;
        return evalBurstCount(burst);
    }

    private long evalBurstCount(FxBurst burst) {
        float u = randomKind(burst.count()) ? emitterRandom.nextFloat() : 0f;
        return (int) math.evalNumber(burst.count(), t, u);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    /**
     * Modern 2.2.12 EmissionSetting.Runtime.collectBirthFractions for one slice of length dt:
     * time-rate accumulator emits whole particles with birth fractions ((i+1)-oldAcc)/gain clamped,
     * then burst triggers append offsetInSlice/totalDt fractions. Returns total particle count and
     * fills out in emission order (time-rate first, then bursts in authored order).
     */
    /** Package-private for the real-jar fraction fixture; production callers use the dt=1 emitter tick. */
    int modernCollectBirthFractions(float dt, ArrayList<Float> out) {
        FxEmission em = spec.emission();
        if (!(dt > 0f)) return 0;
        float rate = math.evalNumber(em.rate(), t, emitterRandom.decision(FxParticle.salt("emission-rate")));
        if (!(rate > 0f)) rate = 0f;
        float timeGain = rate * dt;
        float oldAcc = modernAccum;
        float acc = oldAcc + timeGain;
        int timeCount;
        if (timing == FxKernelProfile.Timing.MODERN_RANDOM) {
            int whole = (int) acc;
            float frac = acc - whole;
            acc -= whole;
            if (emitterRandom.nextFloat() < frac) {
                whole++;
                acc -= 1f;
            }
            modernAccum = acc;
            timeCount = whole;
        } else {
            timeCount = (int) acc;
            modernAccum = acc - timeCount;
        }
        int total = 0;
        if (timeCount > 0) {
            total += timeCount;
            for (int i = 0; i < timeCount; i++) {
                float frac = timeGain > 1.0e-6f ? clamp01(((i + 1) - oldAcc) / timeGain) : 1f;
                out.add(frac);
            }
        }
        FxBurst burst = em.burst().orElse(null);
        if (burst != null) {
            float ageStart = ageF;
            float ageEnd = ageF + dt;
            int duration = em.durationTicks();
            boolean looping = em.looping() && duration > 0;
            if (looping) {
                float clampedDt = Math.min(ageEnd - ageStart, (float) duration);
                float loopedStart = ageStart % duration;
                float loopedEnd = loopedStart + clampedDt;
                total += modernBurstWindow(burst, duration, t, loopedStart, Math.min(loopedEnd, (float) duration), 0f, dt, out);
                if (loopedEnd > duration) {
                    float firstWindowLen = duration - loopedStart;
                    total += modernBurstWindow(burst, duration, t, 0f, loopedEnd - duration, firstWindowLen, dt, out);
                }
            } else {
                total += modernBurstWindow(burst, duration, t, ageStart, ageEnd, 0f, dt, out);
            }
        }
        return total;
    }

    private int modernBurstWindow(FxBurst burst, int duration, float fallbackT, float start, float end, float sliceOffset, float totalDt, ArrayList<Float> out) {
        if (!(end > start)) return 0;
        float time = (float) burst.startDelayTicks();
        if (burst.cycles() == 1) {
            if (time >= start && time < end) {
                return modernEmitBurstTrigger(burst, duration, fallbackT, time, sliceOffset + (time - start), totalDt, out);
            }
            return 0;
        }
        float interval = math.evalNumber(burst.intervalTicks(), t, emitterRandom.decision(FxParticle.salt("burst-interval")));
        if (interval < 1.0e-4f) interval = 1.0e-4f;
        int firstK = (int) Math.ceil((start - time) / interval);
        if (firstK < 0) firstK = 0;
        int total = 0;
        for (int k = firstK; k < 1000000; k++) {
            if (burst.cycles() > 0 && k >= burst.cycles()) break;
            float triggerAge = time + k * interval;
            if (triggerAge < start) continue;
            if (triggerAge >= end) break;
            total += modernEmitBurstTrigger(burst, duration, fallbackT, triggerAge, sliceOffset + (triggerAge - start), totalDt, out);
        }
        return total;
    }

    private int modernEmitBurstTrigger(FxBurst burst, int duration, float fallbackT, float triggerAge, float offsetInSlice, float totalDt, ArrayList<Float> out) {
        // FxBurst carries no probability field: every archived candidate has probability 1 (real draw still consumed).
        if (emitterRandom.nextFloat() >= 1f) return 0;
        float triggerT = duration > 0 ? Math.max(0f, Math.min(1f, triggerAge / (float) duration)) : fallbackT;
        float u = randomKind(burst.count()) ? emitterRandom.nextFloat() : 0f;
        int count = Math.max(0, (int) math.evalNumber(burst.count(), triggerT, u));
        if (count > 0) {
            float frac = totalDt > 1.0e-6f ? clamp01(offsetInSlice / totalDt) : 1f;
            for (int i = 0; i < count; i++) out.add(frac);
        }
        return count;
    }

    private void spawnParticleModern(float birthFraction, float dt) {
        SceneImpl scene = instance.scene;
        FxKernelRuntime rt = scene.runtime;
        if (rt.liveParticlesTracked >= scene.limits.maxTotalParticles) {
            rt.rejectedSpawnPoolFull++;
            return;
        }
        FxParticle p = FxParticle.birth(this, currentWorldTransform());
        scene.particles.add(p);
        liveCount++;
        rt.liveParticlesTracked++;
        rt.emittedTotal++;
        float remainingDt = (1f - birthFraction) * dt;
        if (remainingDt > 1.0e-6f) {
            p.tickModern(remainingDt);
        }
    }

    private void spawnParticle() {
        SceneImpl scene = instance.scene;
        FxKernelRuntime rt = scene.runtime;
        if (rt.liveParticlesTracked >= scene.limits.maxTotalParticles) {
            rt.rejectedSpawnPoolFull++;
            return;
        }
        FxParticle p = FxParticle.birth(this, currentWorldTransform());
        scene.particles.add(p);
        liveCount++;
        rt.liveParticlesTracked++;
        rt.emittedTotal++;
    }

    void onParticleGone(FxParticle p) {
        liveCount--;
    }

    void onRibbonGone(FxRibbon r) {
        ownedRibbons--;
        checkResidualDone();
    }

    void checkResidualDone() {
        if (state == FxComponentState.RESIDUAL && liveCount == 0 && ownedRibbons == 0) {
            state = FxComponentState.STOPPED;
        }
    }
}
