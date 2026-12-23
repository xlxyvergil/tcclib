package com.xlxyvergil.tcclib.fx.contract.shard.fxrender;

import com.xlxyvergil.tcclib.client.fx.api.FxBloomBinding;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomChannel;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomControl;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomProfile;
import com.xlxyvergil.tcclib.client.fx.api.FxColor;
import com.xlxyvergil.tcclib.client.fx.api.FxNumber;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Parsed, CPU-testable render parameters of a frozen {@link FxBloomProfile}. The profile carries
 * raw oracle values as {@code FxNumber}s; the backend only understands constant numbers under the
 * documented keys below. Missing keys use the documented backend defaults, which are CANDIDATE
 * values until calibrated against the real baseline (never a claim of visual equality).
 *
 * <p>Keys: {@code strength} (default 1.0), {@code threshold} (0.0), {@code softKnee} (0.5),
 * {@code radius} (1.0, blur spread multiplier), {@code exposure} (1.0, applied before threshold),
 * {@code mips} (5, clamped 1..7), {@code hdr} (0 => RGBA8 targets, 1 => RGBA16F targets).
 * Channel parameters (GLOBAL_POST) override profile parameters of the same key; the channel tint
 * colours the shared glow once at final composite. Modern GLOBAL_POST no longer bright-passes the
 * main scene: its input is the independent emissive mask written only by our own VFX geometry.</p>
 */
public final class FxBloomSettings {

    public static final String KEY_STRENGTH = "strength";
    public static final String KEY_THRESHOLD = "threshold";
    public static final String KEY_SOFT_KNEE = "softKnee";
    public static final String KEY_RADIUS = "radius";
    public static final String KEY_EXPOSURE = "exposure";
    public static final String KEY_MIPS = "mips";
    public static final String KEY_HDR = "hdr";

    private static final FxBloomSettings DISABLED = new FxBloomSettings("", FxBloomControl.PER_EMITTER, false, 1f, 0f, 0.5f, 1f, 1f, 5, false,
            1f, 1f, 1f, "", Collections.emptyList());

    public final String profileId;
    public final FxBloomControl control;
    public final boolean enabled;
    public final float strength;
    public final float threshold;
    public final float softKnee;
    public final float radius;
    public final float exposure;
    public final int mips;
    public final boolean hdr;
    public final float tintR;
    public final float tintG;
    public final float tintB;
    public final String channelId;
    public final List<String> issues;

    private FxBloomSettings(String profileId, FxBloomControl control, boolean enabled, float strength, float threshold,
                            float softKnee, float radius, float exposure, int mips, boolean hdr, float tintR, float tintG,
                            float tintB, String channelId, List<String> issues) {
        this.profileId = profileId;
        this.control = control;
        this.enabled = enabled;
        this.strength = strength;
        this.threshold = threshold;
        this.softKnee = softKnee;
        this.radius = radius;
        this.exposure = exposure;
        this.mips = mips;
        this.hdr = hdr;
        this.tintR = tintR;
        this.tintG = tintG;
        this.tintB = tintB;
        this.channelId = channelId;
        this.issues = Collections.unmodifiableList(new ArrayList<>(issues));
    }

    public static FxBloomSettings disabled() {
        return DISABLED;
    }

    public static FxBloomSettings from(FxBloomProfile profile) {
        if (profile == null) return DISABLED;
        List<String> issues = new ArrayList<>();
        Map<String, FxNumber> base = profile.parameters();
        FxBloomChannel channel = null;
        String channelId = "";
        if (profile.control() == FxBloomControl.GLOBAL_POST) {
            for (FxBloomChannel c : profile.channels()) {
                if (c.enabled()) {
                    channel = c;
                    break;
                }
            }
            if (channel == null && !profile.channels().isEmpty()) {
                channel = profile.channels().get(0);
                issues.add("bloom profile '" + profile.profileId() + "': no enabled GLOBAL_POST channel");
            }
            if (channel != null) channelId = channel.id();
        }
        Map<String, FxNumber> override = channel == null ? Map.of() : channel.parameters();
        float strength = number(override, base, KEY_STRENGTH, 1f, issues);
        float threshold = number(override, base, KEY_THRESHOLD, 0f, issues);
        float softKnee = number(override, base, KEY_SOFT_KNEE, 0.5f, issues);
        float radius = number(override, base, KEY_RADIUS, 1f, issues);
        float exposure = number(override, base, KEY_EXPOSURE, 1f, issues);
        int mips = Math.max(1, Math.min(7, Math.round(number(override, base, KEY_MIPS, 5f, issues))));
        boolean hdr = number(override, base, KEY_HDR, 0f, issues) > 0.5f;
        float tr = 1f, tg = 1f, tb = 1f;
        if (channel != null) {
            FxColor tint = channel.tint();
            tr = tint.red();
            tg = tint.green();
            tb = tint.blue();
        }
        boolean active = profile.enabled() && (profile.control() != FxBloomControl.GLOBAL_POST || channel != null && channel.enabled());
        if (profile.control() == FxBloomControl.GLOBAL_POST && profile.channels().isEmpty()) {
            issues.add("bloom profile '" + profile.profileId() + "': GLOBAL_POST without channels");
            active = false;
        }
        return new FxBloomSettings(profile.profileId(), profile.control(), active, strength, threshold, softKnee, radius,
                exposure, mips, hdr, tr, tg, tb, channelId, issues);
    }

    private static float number(Map<String, FxNumber> override, Map<String, FxNumber> base, String key, float def, List<String> issues) {
        FxNumber n = override.get(key);
        if (n == null) n = base.get(key);
        if (n == null) return def;
        if (n instanceof FxNumber.Constant c) {
            float v = c.value();
            if (Float.isFinite(v)) return v;
            issues.add("bloom parameter '" + key + "' is not finite; default " + def + " used");
            return def;
        }
        issues.add("bloom parameter '" + key + "' is not a constant FxNumber; default " + def + " used");
        return def;
    }

    /**
     * Both controls feed an independent emission mask written only by our own VFX geometry:
     * enabled bindings contribute, disabled/null bindings never do. PER_EMITTER applies its
     * per-layer binding tint directly. GLOBAL_POST is still one shared post-process (single mask,
     * blur chain and composite); its layer bindings only gate which own VFX layers emit, and its
     * single channel tint is applied once in the final composite.
     */
    public boolean layerFeedsEmissionMask(FxBloomBinding binding) {
        if (!enabled || binding == null) return false;
        return binding.enabled();
    }

    public Optional<String> issueText() {
        return issues.isEmpty() ? Optional.empty() : Optional.of(String.join("; ", issues));
    }
}
