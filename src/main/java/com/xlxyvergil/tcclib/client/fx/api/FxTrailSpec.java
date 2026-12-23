package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Historical ribbon attached to a ratio-selected subset of an emitter's particles. The kernel keeps
 * a bounded per-particle history ring sampled on simulation ticks and ordered oldest to newest;
 * rendering may add a temporary interpolated head but must never write it back or advance age.
 * A disabled trail is represented by {@code Optional.empty()} on FxParticleEmitter, not by a dummy
 * FxTrailSpec. When present, this record carries the trail's own authored/resolved fields; none of
 * the color/material/Bloom fields implicitly inherits from the owning particle.
 *
 * @param ratio raw trail ratio (for example .9/.85/.7/.6 on the archive candidates; 1 means every
 *              particle, fractional values select only a subset). It is not clamped or rounded here
 *              and the selection algorithm/order is oracle-calibrated.
 * @param lifetime trail lifetime rule (fixed ticks or fraction of particle life)
 * @param configuredTimeTicks raw configured trail time, retained even when an override wins
 * @param width raw width function (lower/upper and Bezier handled by FxNumber/FxCurve)
 * @param widthBasis explicit half/full/factor meaning
 * @param sizeAffectsWidth whether owning particle size multiplies width
 * @param dieWithParticles whether the trail is removed with its particle versus allowed to fade
 * @param inheritParticleColor raw {@code trails.inheritParticleColor}: when true the owning
 *        particle's live color participates in trail coloring (the oracle may tint the whole tail
 *        each frame rather than freezing per-point birth colors); when false the trail uses its own
 *        colorOverTrail/colorOverLifetime inputs. The exact multiplication order/alpha rules are
 *        oracle-calibrated. Do not fold this boolean into a guessed color-model enum.
 * @param colorOverTrail the trail's own color/alpha function along normalized trail position
 *        (the 1.20 candidates store a GradientColor here, including the alpha fade stops)
 * @param colorOverLifetime the trail's own color/alpha function over lifetime (the candidates carry
 *        a separate gradient here; it is NOT the particle's colorOverLifetime)
 * @param material the trail's own material/texture/blend/depth/cull/filter state
 * @param bloom the trail's own Bloom binding (for example the 1.20 dark pillar trail can disable
 *        Bloom independently from its particle layer)
 * @param smooth raw smoothing request; smoothing algorithm/radius is oracle-calibrated
 * @param minVertexDistance raw minimum spacing before appending geometry
 * @param uvMode stretch or tile UV generation
 * @param uvTiling raw tiling factors when tiling
 * @param parallelRendering raw authored parallelRendering flag (varies between the 1.20 workbench
 *        spiral/spark and altar trails); its scheduling meaning is oracle-calibrated, not guessed
 * @param residualFade keep residual ribbon fading after normal stop (false for hard semantics)
 */
public record FxTrailSpec(float ratio, FxTrailLifetime lifetime, FxNumber configuredTimeTicks,
                          FxNumber width, FxTrailWidthBasis widthBasis, boolean sizeAffectsWidth,
                          boolean dieWithParticles, boolean inheritParticleColor,
                          FxColorSource colorOverTrail, FxColorSource colorOverLifetime,
                          FxMaterial material, FxBloomBinding bloom, boolean smooth,
                          float minVertexDistance, FxTrailUvMode uvMode, FxVec2 uvTiling,
                          boolean parallelRendering, boolean residualFade) {

    public FxTrailSpec {
        Objects.requireNonNull(lifetime, "lifetime");
        Objects.requireNonNull(configuredTimeTicks, "configuredTimeTicks");
        Objects.requireNonNull(width, "width");
        Objects.requireNonNull(widthBasis, "widthBasis");
        Objects.requireNonNull(colorOverTrail, "colorOverTrail");
        Objects.requireNonNull(colorOverLifetime, "colorOverLifetime");
        Objects.requireNonNull(material, "material");
        Objects.requireNonNull(bloom, "bloom");
        Objects.requireNonNull(uvMode, "uvMode");
        Objects.requireNonNull(uvTiling, "uvTiling");
    }
}
