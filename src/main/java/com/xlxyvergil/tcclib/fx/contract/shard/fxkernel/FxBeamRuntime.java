package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

import com.xlxyvergil.tcclib.client.fx.api.FxBeamSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxComponentState;
import com.xlxyvergil.tcclib.client.fx.api.FxNumber;
import com.xlxyvergil.tcclib.client.fx.api.FxVec2;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;
import com.xlxyvergil.tcclib.fx.contract.shard.fxmath.FxMath;
import com.xlxyvergil.tcclib.fx.contract.shard.fxmath.FxStableRandom;

/**
 * Beam component state. While ACTIVE its time functions (width, color, UV offsets) are evaluated
 * once per simulated tick into stored fields; frame capture only reads them and the host-bound
 * anchors, so capture never resamples random curves or mutates the beam clock.
 *
 * <p>Status: the beam time/UV/corner layout is an IMPLEMENTED CANDIDATE. The legacy emission and
 * particle samples do not cover BeamEmitter/BeamParticle pixels; C1-KERNEL-HANDOFF.md lists exactly
 * what remains UNVERIFIED for fx-render/fx-workbench calibration.</p>
 */
final class FxBeamRuntime extends FxComponentBase {

    final FxBeamSpec spec;
    final FxStableRandom beamRandom;
    final FxMath math;
    final FxKernelProfile profile;
    long elapsedTicks;
    boolean evalReady;
    float curWidth;
    int curArgb;
    float curU;
    float curV;

    FxBeamRuntime(FxInstanceImpl instance, FxBeamSpec spec) {
        super(instance, spec.id());
        this.spec = spec;
        this.math = instance.scene.math;
        this.profile = instance.scene.profile;
        this.beamRandom = instance.rootRandom.derive(FxParticle.salt("beam:" + spec.id()));
    }

    @Override
    protected boolean enabledInDefinition() {
        return spec.enabled();
    }

    @Override
    protected void onStart() {
        elapsedTicks = 0L;
        evaluate();
    }

    @Override
    protected void onActiveTick() {
        elapsedTicks++;
        evaluate();
    }

    @Override
    protected void onEmitOnce() {
        elapsedTicks = 0L;
        evaluate();
    }

    @Override
    protected void onResidualEntry(boolean fromLeaseExpiry) {
        // beams have no persistent residual geometry
        state = FxComponentState.STOPPED;
        instance.checkDrained();
    }

    @Override
    protected void onHardDiscard() {
        evalReady = false;
    }

    private float eval(FxNumber number, float t, String slot) {
        float u = 0f;
        if (number instanceof FxNumber.RandomRange || number instanceof FxNumber.RandomCurve) {
            u = beamRandom.decision(FxParticle.salt(slot));
        }
        return math.evalNumber(number, t, u);
    }

    private void evaluate() {
        float durationF = eval(spec.durationBase(), 0f, "beam-duration");
        int duration = (int) durationF;
        float t = duration > 0 ? (elapsedTicks % duration) / (float) duration : 0f;
        curWidth = eval(spec.width(), t, "beam-width");
        curArgb = math.evalColor(spec.color(), t, instance.rootRandom, beamRandom, beamRandom);
        // C3b real-jar beam vertex oracle: authored emit-rate/uv-offset curves grow 0..1, but
        // BeamParticle.render uses offset = -getRealEmit(partialTicks) as the longitudinal U
        // offset of BOTH ends (source samples u0+offset, destination u1+offset). Store the signed
        // offset here so the geometry stage only has to lay out U along source->destination.
        curU = -eval(spec.uv().offsetU(), t, "beam-uv-u");
        curV = eval(spec.uv().offsetV(), t, "beam-uv-v");
        evalReady = true;
    }

    FxVec3 source() {
        return instance.anchors.get(spec.sourceAnchor());
    }

    FxVec3 destination() {
        return instance.anchors.get(spec.destinationAnchor());
    }

    FxVec2 tiling() {
        return spec.uv().tiling();
    }
}
