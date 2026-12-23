package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Immutable spec of ONE authored beam emitter (one world-space ribbon between one source and one
 * destination anchor). It is one independently addressable component of its effect definition.
 *
 * <p>Both 1.20.1 and 1.21.1 workbench generators create four BeamEmitter objects in a loop, each
 * with its own source position and its own durationBase = base + k. The altar rune_beams definition
 * likewise contains twelve separate beam objects. Therefore the four/twelve sources are modelled
 * as four/twelve FxBeamSpec components in the definition list, each naming its own explicit
 * sourceAnchor, never as one spec whose anchor names are fabricated from a corner index. The host
 * integration binds each explicit anchor on the effect instance; a single-spec strip has no hidden
 * multi-source corners.
 *
 * @param id component id, unique within the effect definition (for example beam_0..beam_3)
 * @param enabled authored enable state; runtime windows may still keep it dormant
 * @param sourceAnchor explicit authored name of the source anchor for THIS beam
 * @param destinationAnchor explicit name of the destination anchor for THIS beam
 * @param width raw width function (curve lower/upper retained)
 * @param durationBase raw duration/period input for this authored beam (already includes its k)
 * @param color raw color source over beam time
 * @param uv raw texture offset/tiling functions, independent of width/pulse
 * @param kind strip topology
 * @param material own asset and render state
 * @param bloom per-layer Bloom binding (1.20 per-emitter; 1.21 global profile is on the definition)
 */
public record FxBeamSpec(String id, boolean enabled, String sourceAnchor, String destinationAnchor,
                         FxNumber width, FxNumber durationBase, FxColorSource color, FxUvAnimation uv,
                         FxBeamKind kind, FxMaterial material, FxBloomBinding bloom) {

    public FxBeamSpec {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) throw new IllegalArgumentException("beam id must not be blank");
        Objects.requireNonNull(sourceAnchor, "sourceAnchor");
        if (sourceAnchor.isBlank()) throw new IllegalArgumentException("beam sourceAnchor must not be blank");
        Objects.requireNonNull(destinationAnchor, "destinationAnchor");
        if (destinationAnchor.isBlank()) throw new IllegalArgumentException("beam destinationAnchor must not be blank");
        Objects.requireNonNull(width, "width");
        Objects.requireNonNull(durationBase, "durationBase");
        Objects.requireNonNull(color, "color");
        Objects.requireNonNull(uv, "uv");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(material, "material");
        Objects.requireNonNull(bloom, "bloom");
    }
}
