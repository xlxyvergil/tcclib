package com.xlxyvergil.tcclib.fx.contract.shard.fxrender;

import com.xlxyvergil.tcclib.client.fx.api.FxAssetId;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Registry of the fx-render runtime's own procedural assets (all under the {@code tcclib}
 * namespace). Materials in effect definitions refer to these ids through
 * {@link FxAssetId}; anything else is reported as an unsupported asset and its layer is skipped
 * instead of silently drawing a substituted texture.
 *
 * <p>Texture convention shared by the shaders: straight (non-premultiplied) RGBA, origin top-left
 * in the PNG, GL v=0 at the PNG top row. glow/spark/ring/trail are white RGB masks with the shape
 * carried by alpha; {@link #BEAM_STREAK} (azure sheath / warm opal core) and {@link #BEAM_OPAL}
 * (pale ice-blue sheath / white-hot core, R below G/B for red-authored ember beams) are the own
 * coloured beam materials with alpha soft ACROSS V and periodic light pulses ALONG U.
 * {@link #BEAM_NEEDLE} is the separate Riven-corner-only material: same pale filter and longitudinal
 * flow, but its own faster-decaying cross-section; {@link #BEAM_OPAL} and the central Riven
 * twin-column are untouched. {@link #SPARK_STAR} is the original 8x8 four-point spark sprite:
 * opaque texels carry their own analytic grayscale hot-centre shading, transparent texels are zero,
 * sampled NEAREST. None is copied from a third party.</p>
 */
public final class FxOwnAssets {

    private FxOwnAssets() {
    }

    public static final FxAssetId GLOW_SOFT = new FxAssetId("tcclib", "fx/glow_soft");
    public static final FxAssetId SPARK_CORE = new FxAssetId("tcclib", "fx/spark_core");
    public static final FxAssetId BEAM_STREAK = new FxAssetId("tcclib", "fx/beam_streak");
    public static final FxAssetId BEAM_OPAL = new FxAssetId("tcclib", "fx/beam_opal");
    /** Riven corner beams only: own pale ember material whose cross-section decays faster than {@link #BEAM_OPAL} (never used by the central twin-column). */
    public static final FxAssetId BEAM_NEEDLE = new FxAssetId("tcclib", "fx/beam_needle");
    public static final FxAssetId TRAIL_SOFT = new FxAssetId("tcclib", "fx/trail_soft");
    public static final FxAssetId RING_SOFT = new FxAssetId("tcclib", "fx/ring_soft");
    /** Teshin spark + attached short-trail sprite: crisp 8x8 four-point star with its own grayscale shading. */
    public static final FxAssetId SPARK_STAR = new FxAssetId("tcclib", "fx/spark_star");
    /** Optional explicit material shader id meaning "the backend's built-in world shader". */
    public static final FxAssetId BUILTIN_WORLD_SHADER = new FxAssetId("tcclib", "fx/builtin_world");

    private static final Map<String, String> TEXTURE_RESOURCES;
    private static final Map<String, String> OWN_TEXTURES;

    static {
        Map<String, String> res = new LinkedHashMap<>();
        Map<String, String> own = new LinkedHashMap<>();
        for (FxAssetId id : List.of(GLOW_SOFT, SPARK_CORE, BEAM_STREAK, BEAM_OPAL, BEAM_NEEDLE, TRAIL_SOFT, RING_SOFT, SPARK_STAR)) {
            String resource = "/assets/" + id.namespace() + "/textures/" + id.path() + ".png";
            res.put(id.namespace() + ":" + id.path(), resource);
            own.put(id.namespace() + ":" + id.path(), id.path());
        }
        TEXTURE_RESOURCES = Collections.unmodifiableMap(res);
        OWN_TEXTURES = Collections.unmodifiableMap(own);
    }

    public static boolean isSupportedTexture(FxAssetId id) {
        return id != null && TEXTURE_RESOURCES.containsKey(id.namespace() + ":" + id.path());
    }

    public static Optional<String> textureResource(FxAssetId id) {
        if (id == null) return Optional.empty();
        return Optional.ofNullable(TEXTURE_RESOURCES.get(id.namespace() + ":" + id.path()));
    }

    public static Map<String, String> supportedTextures() {
        return OWN_TEXTURES;
    }

    public static boolean isSupportedShader(Optional<FxAssetId> shader) {
        return shader.isEmpty() || BUILTIN_WORLD_SHADER.equals(shader.get());
    }

    /** Classpath resources of the own GLSL programs (version-neutral GLSL 150 core). */
    public static final String SHADER_DIR = "/assets/tcclib/shaders/fx/";
    public static final String WORLD_VERT = SHADER_DIR + "fx_world.vsh";
    public static final String WORLD_FRAG = SHADER_DIR + "fx_world.fsh";
    public static final String MASK_FRAG = SHADER_DIR + "fx_bloom_mask.fsh";
    public static final String FULLSCREEN_VERT = SHADER_DIR + "fx_fullscreen.vsh";
    public static final String BRIGHT_FRAG = SHADER_DIR + "fx_bright.fsh";
    public static final String DOWNSAMPLE_FRAG = SHADER_DIR + "fx_downsample.fsh";
    public static final String BLUR_FRAG = SHADER_DIR + "fx_blur.fsh";
    public static final String UPSAMPLE_FRAG = SHADER_DIR + "fx_upsample.fsh";
    public static final String COMPOSITE_FRAG = SHADER_DIR + "fx_composite.fsh";
    /** Legacy-only per-emitter stages (GLSL 150): own separable Gaussian + own resolve. */
    public static final String PER_EMITTER_BLUR_FRAG = SHADER_DIR + "fx_per_emitter_blur.fsh";
    public static final String PER_EMITTER_RESOLVE_FRAG = SHADER_DIR + "fx_per_emitter_resolve.fsh";
}
