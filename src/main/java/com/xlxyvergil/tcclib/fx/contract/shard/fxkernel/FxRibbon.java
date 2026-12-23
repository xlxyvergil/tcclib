package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

import com.xlxyvergil.tcclib.client.fx.api.FxTrailLifetime;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailSpec;
import com.xlxyvergil.tcclib.fx.contract.shard.fxmath.FxMath;

/**
 * Historical attached-trail state of one ratio-selected particle. The raw history ring is sampled
 * on simulation ticks only (oldest index 0 to newest index size-1). Widths and final point colors
 * are recomputed from the recorded history at simulated ticks and stored; frame capture only reads
 * them (linear display interpolation between the previous and current stored colors), never mutates
 * history, ages or random streams.
 *
 * <p>Verified real-jar rules (Photon 1.1.17 TrailParticle/TrailsSetting, see C1-KERNEL-HANDOFF.md):
 * per tick every existing point loses 1 tick of life and expires at <=0; while the parent is not
 * removed a new head point is appended when the history is empty or the head moved at least
 * minVertexDistance; normalized position is index/(count-1) (0 when a single point exists); point
 * color = colorOverTrail(normalized) * colorOverLifetime(parent lifetime t) * inherit?(parent live
 * color):1, all channel products kept as raw floats; width = widthOverTrail(normalized) *
 * (sizeAffectsWidth ? max parent size : 1). dieWithParticles=true drops the ribbon as soon as its
 * particle is removed; false lets the remaining points decay naturally (residual tail).</p>
 */
final class FxRibbon {

    final FxEmitterRuntime owner;
    final FxParticle parent;
    final FxTrailSpec spec;
    final FxKernelProfile profile;
    final FxMath math;
    final long sequence;

    int size;
    float[] px = new float[8];
    float[] py = new float[8];
    float[] pz = new float[8];
    float[] life = new float[8];
    float[] ageTicks = new float[8];
    float[] curR = new float[8], curG = new float[8], curB = new float[8], curA = new float[8];
    float[] prevR = new float[8], prevG = new float[8], prevB = new float[8], prevA = new float[8];
    // Legacy raw tail properties: colorOverTrail(normalized position) only. Real TrailParticle keeps
    // these raw per-point colors in TailArray.colorR/G/B/A (white for Riven) and multiplies them at
    // render time by TrailParticle.getRealColor(partialTicks), whose colorMultiplier lambda reads the
    // live parent TileParticle.getRealColor(partialTicks) when inheritParticleColor=true. They are
    // never baked with a parent color; see C3B-TRAIL-PHASE-HANDOFF.md.
    float[] rawFacR = new float[8], rawFacG = new float[8], rawFacB = new float[8], rawFacA = new float[8];
    float[] width = new float[8];
    boolean removed;
    boolean dead;
    boolean discarded;
    int delay;

    FxRibbon(FxEmitterRuntime owner, FxParticle parent, FxTrailSpec spec, long sequence) {
        this.owner = owner;
        this.parent = parent;
        this.spec = spec;
        this.profile = owner.profile;
        this.math = owner.math;
        this.sequence = sequence;
        this.delay = 0;
    }

    private void ensureCapacity(int need) {
        if (need <= px.length) return;
        int nc = Math.max(need, px.length * 2);
        px = java.util.Arrays.copyOf(px, nc);
        py = java.util.Arrays.copyOf(py, nc);
        pz = java.util.Arrays.copyOf(pz, nc);
        life = java.util.Arrays.copyOf(life, nc);
        ageTicks = java.util.Arrays.copyOf(ageTicks, nc);
        curR = java.util.Arrays.copyOf(curR, nc);
        curG = java.util.Arrays.copyOf(curG, nc);
        curB = java.util.Arrays.copyOf(curB, nc);
        curA = java.util.Arrays.copyOf(curA, nc);
        prevR = java.util.Arrays.copyOf(prevR, nc);
        prevG = java.util.Arrays.copyOf(prevG, nc);
        prevB = java.util.Arrays.copyOf(prevB, nc);
        prevA = java.util.Arrays.copyOf(prevA, nc);
        rawFacR = java.util.Arrays.copyOf(rawFacR, nc);
        rawFacG = java.util.Arrays.copyOf(rawFacG, nc);
        rawFacB = java.util.Arrays.copyOf(rawFacB, nc);
        rawFacA = java.util.Arrays.copyOf(rawFacA, nc);
        width = java.util.Arrays.copyOf(width, nc);
    }

    private void removeAt(int index) {
        int tail = size - index - 1;
        if (tail > 0) {
            System.arraycopy(px, index + 1, px, index, tail);
            System.arraycopy(py, index + 1, py, index, tail);
            System.arraycopy(pz, index + 1, pz, index, tail);
            System.arraycopy(life, index + 1, life, index, tail);
            System.arraycopy(ageTicks, index + 1, ageTicks, index, tail);
            System.arraycopy(curR, index + 1, curR, index, tail);
            System.arraycopy(curG, index + 1, curG, index, tail);
            System.arraycopy(curB, index + 1, curB, index, tail);
            System.arraycopy(curA, index + 1, curA, index, tail);
            System.arraycopy(prevR, index + 1, prevR, index, tail);
            System.arraycopy(prevG, index + 1, prevG, index, tail);
            System.arraycopy(prevB, index + 1, prevB, index, tail);
            System.arraycopy(prevA, index + 1, prevA, index, tail);
            System.arraycopy(rawFacR, index + 1, rawFacR, index, tail);
            System.arraycopy(rawFacG, index + 1, rawFacG, index, tail);
            System.arraycopy(rawFacB, index + 1, rawFacB, index, tail);
            System.arraycopy(rawFacA, index + 1, rawFacA, index, tail);
            System.arraycopy(width, index + 1, width, index, tail);
        }
        size--;
    }

    private float lifetimeForNewPoint() {
        FxTrailLifetime rule = spec.lifetime();
        if (rule instanceof FxTrailLifetime.FixedTicks) {
            return parent.eval(((FxTrailLifetime.FixedTicks) rule).ticks(), parent.t, "trail-lifetime");
        }
        FxTrailLifetime.FractionOfParticleLife frac = (FxTrailLifetime.FractionOfParticleLife) rule;
        if (frac.overridesConfiguredTime()) {
            return parent.eval(frac.fraction(), parent.t, "trail-lifetime") * parent.lifetime;
        }
        return parent.eval(spec.configuredTimeTicks(), parent.t, "trail-lifetime");
    }

    /** One simulated tick. */
    void tick() {
        if (discarded) return;
        if (delay > 0) {
            delay--;
            return;
        }
        boolean legacy = profile.isLegacy();
        if (!legacy && (parent.removed || parent.discarded)) removed = true;
        // 1. age and expire existing raw points
        for (int i = size - 1; i >= 0; i--) {
            float nl = life[i] - 1f;
            if (nl <= 0f) {
                removeAt(i);
                owner.scene.runtime.liveRibbonPoints--;
            } else {
                life[i] = nl;
                ageTicks[i] += 1f;
            }
        }
        // 2. append the current head while the tail is alive
        if (!removed) {
            // Real legacy TrailsSetting binds the head supplier to TileParticle.getWorldPos(float) and
            // TrailParticle.updateTails() samples it at partial=0, i.e. the parent's origin (previous)
            // position. SceneImpl ticks legacy ribbons before their parents so this origin still belongs
            // to the previous parent tick and the new point is not one tick ahead. Modern keeps its own
            // established order/sampling untouched.
            float[] head = legacy ? parent.worldPosition(0f) : parent.worldPositionNow();
            boolean shouldAdd = true;
            if (size > 0) {
                float dx = head[0] - px[size - 1];
                float dy = head[1] - py[size - 1];
                float dz = head[2] - pz[size - 1];
                float minD = spec.minVertexDistance();
                if (dx * dx + dy * dy + dz * dz < minD * minD) shouldAdd = false;
            }
            if (shouldAdd) {
                int cap = owner.scene.limits.maxPointsPerRibbon;
                if (size >= cap) {
                    // bounded raw history: drop the oldest sample and make the overflow observable
                    removeAt(0);
                    owner.scene.runtime.liveRibbonPoints--;
                    owner.scene.runtime.rejectedRibbonCapacity++;
                }
                if (owner.scene.runtime.liveRibbonPoints >= owner.scene.limits.maxTotalRibbonPoints) {
                    owner.scene.runtime.rejectedRibbonCapacity++;
                } else {
                    ensureCapacity(size + 1);
                    int i = size;
                    px[i] = head[0];
                    py[i] = head[1];
                    pz[i] = head[2];
                    life[i] = lifetimeForNewPoint();
                    ageTicks[i] = 0f;
                    prevR[i] = 1f;
                    prevG[i] = 1f;
                    prevB[i] = 1f;
                    prevA[i] = 1f;
                    curR[i] = 1f;
                    curG[i] = 1f;
                    curB[i] = 1f;
                    curA[i] = 1f;
                    rawFacR[i] = 1f;
                    rawFacG[i] = 1f;
                    rawFacB[i] = 1f;
                    rawFacA[i] = 1f;
                    width[i] = 0f;
                    size++;
                    owner.scene.runtime.liveRibbonPoints++;
                }
            }
        }
        // 3. store previous colors and recompute final point values for the current history
        for (int i = 0; i < size; i++) {
            prevR[i] = curR[i];
            prevG[i] = curG[i];
            prevB[i] = curB[i];
            prevA[i] = curA[i];
        }
        recomputeProperties();
        // 4. legacy onUpdate callback: after this trail's own update it flags itself removed once the
        // parent is removed. It still appended/aged during this tick; dieWithParticles=true then makes
        // isAlive() false immediately, otherwise the residual stays alive until its last point expires.
        if (legacy && (parent.removed || parent.discarded)) removed = true;
        // natural / residual death
        if (removed && (spec.dieWithParticles() || size == 0)) {
            dead = true;
        }
    }

    private void recomputeProperties() {
        if (size == 0) return;
        int n = size;
        int ltArgb = math.evalColor(spec.colorOverLifetime(), parent.t, owner.instance.rootRandom, owner.emitterRandom, parent.random);
        float lr = ((ltArgb >> 16) & 0xff) / 255f;
        float lg = ((ltArgb >> 8) & 0xff) / 255f;
        float lb = (ltArgb & 0xff) / 255f;
        float la = ((ltArgb >>> 24) & 0xff) / 255f;
        float mult = spec.sizeAffectsWidth() ? parent.maxSize() : 1f;
        for (int i = 0; i < n; i++) {
            float norm = n <= 1 ? 0f : i / (float) (n - 1);
            int ctArgb = math.evalColor(spec.colorOverTrail(), norm, owner.instance.rootRandom, owner.emitterRandom, parent.random);
            float cr = ((ctArgb >> 16) & 0xff) / 255f;
            float cg = ((ctArgb >> 8) & 0xff) / 255f;
            float cb = (ctArgb & 0xff) / 255f;
            float ca = ((ctArgb >>> 24) & 0xff) / 255f;
            float fr = cr * lr;
            float fg = cg * lg;
            float fb = cb * lb;
            float fa = ca * la;
            rawFacR[i] = cr;
            rawFacG[i] = cg;
            rawFacB[i] = cb;
            rawFacA[i] = ca;
            if (spec.inheritParticleColor()) {
                fr *= parent.r;
                fg *= parent.g;
                fb *= parent.b;
                fa *= parent.a;
            }
            curR[i] = fr;
            curG[i] = fg;
            curB[i] = fb;
            curA[i] = fa;
            float wRaw = parent.eval(spec.width(), norm, "trail-width");
            width[i] = wRaw * mult;
        }
    }

    /** Hard removal: releases every history point immediately. */
    void discard() {
        if (discarded) return;
        owner.scene.runtime.liveRibbonPoints -= size;
        size = 0;
        discarded = true;
        dead = true;
    }
}
