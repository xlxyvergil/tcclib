package com.xlxyvergil.tcclib.fx.contract.shard.fxrender;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.xlxyvergil.tcclib.client.fx.api.FxBackendState;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomBinding;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomControl;
import com.xlxyvergil.tcclib.client.fx.api.FxColor;
import com.xlxyvergil.tcclib.client.fx.api.FxFrameSnapshot;
import com.xlxyvergil.tcclib.client.fx.api.FxMaterial;
import com.xlxyvergil.tcclib.client.fx.api.FxReloadKind;
import com.xlxyvergil.tcclib.client.fx.api.FxRenderBackend;
import com.xlxyvergil.tcclib.client.fx.api.FxRenderContext;
import com.xlxyvergil.tcclib.client.fx.api.FxTextureFilter;
import com.xlxyvergil.tcclib.fx.contract.FxRenderService;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Version-thin Minecraft/GL backend for fx-render (1.20.1 Forge and 1.21.1 NeoForge: the same
 * source compiles against both because it only uses members verified by javap to exist unchanged
 * on both lines' GlStateManager / RenderSystem / RenderTarget / Minecraft / ShaderInstance).
 *
 * <p>All methods are render-thread only. Construction allocates nothing on the GPU; programs,
 * own textures, VBO/VAO and FBOs are created lazily on the render thread at first
 * {@link #renderWorld}, disposed and rebuilt by {@link #onResourceReload}, recreated after
 * {@link #onViewportChanged}, and deleted by {@link #close}.</p>
 *
 * <p>Pipeline: CPU geometry batches are uploaded to a dynamic indexed VBO and drawn with an own
 * GLSL 150 world program into the current main world target (depth test against the world depth,
 * separate depth/cull/blend state per material). Real Bloom is an own offscreen chain whose input
 * is ALWAYS an independent emission mask written only by our own VFX geometry, never a bright-pass
 * of the main scene: 1.20 {@code PER_EMITTER} redraws only layers with an enabled
 * {@link FxBloomBinding}; the shared 1.21 {@code GLOBAL_POST} pass also redraws our own enabled VFX
 * layers into that mask (using a neutral layer tint; the modern channel tint is applied once in
 * the final composite). The mask FBO shares the main target's depth texture so occluded geometry
 * cannot glow. The mask is cleared every frame, empty/no-emissive submissions skip the chain, and
 * non-empty submissions are downsampled, separable-Gaussian blurred and upsampled through
 * independent RGBA8/RGBA16F mip levels and additively composited over the untouched main colour
 * background. A missing resource, failed program or incomplete target is reported through
 * {@link #diagnostics()} / {@link #state()} and never replaced by a fake fullbright or sprite
 * glow.</p>
 */
public final class FxRenderBackendImpl implements FxRenderBackend, FxRenderService {

    private static final int MAX_DIAGNOSTICS = 64;
    private static final String[] WORLD_ATTRIBS = {"aPos", "aUv", "aColor"};
    private static final String[] FULLSCREEN_ATTRIBS = {"aPos"};
    /** GLOBAL_POST shares one post-process: layer bindings gate emission, channel tint is applied once at composite. */
    private static final FxBloomBinding GLOBAL_MASK_NEUTRAL = new FxBloomBinding(true, new FxColor(1f, 1f, 1f, 1f), "global_mask_neutral");
    /** Real LWJGL-backed state access; tests substitute a pure-Java state model through the same seam. */
    private static final GlAccess REAL_GL = new RealGlAccess();

    private final FxRenderDefinitionResolver resolver;
    private final LinkedHashSet<String> diagnostics = new LinkedHashSet<>();
    private final LinkedHashMap<String, Integer> textures = new LinkedHashMap<>();
    private final LinkedHashMap<String, FxGlProgram> programs = new LinkedHashMap<>();

    private FxBackendState state = FxBackendState.READY;
    private boolean initialized;
    private boolean closed;
    private boolean bloomBroken;
    private boolean bloomOk;

    // dynamic geometry buffers
    private int meshVao, meshVbo, meshIbo;
    private int fsVao, fsVbo, fsIbo;
    private ByteBuffer vertexBytes = ByteBuffer.allocateDirect(4096).order(ByteOrder.nativeOrder());
    private ByteBuffer indexBytes = ByteBuffer.allocateDirect(4096).order(ByteOrder.nativeOrder());

    // bloom chain
    private BloomChain chain;
    private int chainWidth = -1, chainHeight = -1, chainDepthTex = -1;
    private int chainMips = -1;
    private boolean chainHdr;
    // Legacy-only per-emitter Bloom chain (RGBA8 mask + three RGBA8 H/V blur stages).
    private LegacyBloomChain legacyChain;
    private int legacyWidth = -1, legacyHeight = -1, legacyDepthTex = -1;

    public FxRenderBackendImpl(FxRenderDefinitionResolver resolver) {
        this.resolver = Objects.requireNonNull(resolver, "resolver");
    }

    // ------------------------------------------------------------------ FxRenderBackend

    @Override
    public void renderWorld(FxFrameSnapshot snapshot, FxRenderContext context) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(context, "context");
        if (closed) return;
        FxFrameGeometry geometry;
        try {
            geometry = new FxGeometryBuilder().build(snapshot, context, resolver);
        } catch (RuntimeException ex) {
            diag("geometry build failed: " + ex);
            return;
        }
        for (String d : geometry.diagnostics()) diag(d);
        // Capture the REAL caller GL state before ANY state change (including lazy init) and restore
        // it on every exit: normal completion, early return (failed init, unusable target, zero
        // viewport) and exceptions. No GL call is made when no context is current, so capture cannot
        // crash on a thread without a context and never leaves partially switched state behind.
        if (!runFrameWithGlStateRestore(REAL_GL, () -> renderFrame(geometry, snapshot, context))) {
            diag("no current OpenGL context; fx not drawn and caller GL state left untouched");
        }
    }

    /**
     * Production capture/restore guard. The frame body may return early or throw; the caller's GL
     * state is restored in {@code finally} in every case. Package-private so the zero-GPU regression
     * test can drive this exact guard with a pure-Java GL state model.
     */
    static boolean runFrameWithGlStateRestore(GlAccess gl, Runnable frame) {
        GlSnapshot saved = GlSnapshot.capture(gl);
        if (saved == null) return false;
        try {
            frame.run();
            return true;
        } finally {
            saved.restore();
        }
    }

    /** Frame body after caller state has been captured; every return/throw passes the outer finally. */
    private void renderFrame(FxFrameGeometry geometry, FxFrameSnapshot snapshot, FxRenderContext context) {
        ensureInitialized();
        if (!initialized || programs.size() < 7) return;
        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget target = minecraft == null ? null : minecraft.getMainRenderTarget();
        if (target == null || target.frameBufferId < 0) {
            state = FxBackendState.UNSUPPORTED_ENVIRONMENT;
            diag("main render target unavailable; fx not drawn");
            return;
        }
        int width = target.width, height = target.height;
        if (width <= 0 || height <= 0) return;
        FxBloomSettings settings = FxBloomSettings.from(snapshot.bloomProfile().orElse(null));
        if (settings.issueText().isPresent()) diag("bloom profile: " + settings.issueText().get());
        boolean ok = false;
        try {
            GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, target.frameBufferId);
            RenderSystem.viewport(0, 0, width, height);
            GlStateManager._glBindVertexArray(meshVao);
            drawMainPass(geometry, context, target, settings);
            bloomOk = !settings.enabled || bloomBroken;
            if (settings.enabled && !bloomBroken) {
                renderBloom(geometry, context, target, settings, width, height);
                if (bloomOk) ok = true;
            } else {
                ok = true;
            }
        } catch (FxGl.Failure f) {
            diag(f.getMessage());
        } catch (RuntimeException ex) {
            diag("render failed: " + ex);
        }
    }

    @Override
    public void onViewportChanged(int framebufferWidth, int framebufferHeight, int guiWidth, int guiHeight) {
        // targets are rebuilt lazily at the next renderWorld when the measured main target differs
        chainWidth = -1;
        legacyWidth = -1;
    }

    @Override
    public void onResourceReload(FxReloadKind kind) {
        Objects.requireNonNull(kind, "kind");
        if (closed) return;
        GlSnapshot saved = GlSnapshot.capture(REAL_GL);
        if (saved == null) {
            diag("resource reload without a current OpenGL context; GPU resources left untouched");
            return;
        }
        try {
            disposeGl();
        } finally {
            saved.restore();
        }
        initialized = false;
        bloomBroken = false;
        if (state == FxBackendState.SHADER_ERROR || state == FxBackendState.TARGET_INCOMPLETE) state = FxBackendState.READY;
        diag("resource reload (" + kind + "): GPU programs/textures/targets disposed and will be rebuilt");
    }

    @Override
    public FxBackendState state() {
        return state;
    }

    @Override
    public List<String> diagnostics() {
        synchronized (diagnostics) {
            return List.copyOf(diagnostics);
        }
    }

    @Override
    public void close() {
        if (closed) return;
        GlSnapshot saved = GlSnapshot.capture(REAL_GL);
        if (saved != null) {
            try {
                disposeGl();
            } finally {
                saved.restore();
            }
        } else {
            diag("close without a current OpenGL context; GPU resources were not deleted");
        }
        closed = true;
        initialized = false;
        state = FxBackendState.CLOSED;
    }

    // ------------------------------------------------------------------ init / dispose

    private void diag(String message) {
        synchronized (diagnostics) {
            if (diagnostics.contains(message)) return;
            if (diagnostics.size() >= MAX_DIAGNOSTICS) return;
            diagnostics.add(message);
        }
    }

    private void ensureInitialized() {
        if (initialized || closed) return;
        initialized = true;
        try {
            compilePrograms();
            createGeometryBuffers();
            loadTextures();
            if (state == FxBackendState.READY) {
                int err = drainGlErrors();
                if (err != 0) throw new FxGl.Failure("GL error 0x" + Integer.toHexString(err) + " during fx-render initialization");
            }
        } catch (FxGl.Failure f) {
            state = FxBackendState.SHADER_ERROR;
            diag(f.getMessage());
            disposeGl();
        } catch (RuntimeException ex) {
            state = FxBackendState.SHADER_ERROR;
            diag("fx-render initialization failed: " + ex);
            disposeGl();
        }
    }

    private void compilePrograms() {
        String worldV = resource(FxOwnAssets.WORLD_VERT);
        programs.put("world", FxGlProgram.compile("fx_world", worldV, resource(FxOwnAssets.WORLD_FRAG), WORLD_ATTRIBS));
        programs.put("mask", FxGlProgram.compile("fx_bloom_mask", worldV, resource(FxOwnAssets.MASK_FRAG), WORLD_ATTRIBS));
        String fsV = resource(FxOwnAssets.FULLSCREEN_VERT);
        programs.put("bright", FxGlProgram.compile("fx_bright", fsV, resource(FxOwnAssets.BRIGHT_FRAG), FULLSCREEN_ATTRIBS));
        programs.put("down", FxGlProgram.compile("fx_downsample", fsV, resource(FxOwnAssets.DOWNSAMPLE_FRAG), FULLSCREEN_ATTRIBS));
        programs.put("blur", FxGlProgram.compile("fx_blur", fsV, resource(FxOwnAssets.BLUR_FRAG), FULLSCREEN_ATTRIBS));
        programs.put("up", FxGlProgram.compile("fx_upsample", fsV, resource(FxOwnAssets.UPSAMPLE_FRAG), FULLSCREEN_ATTRIBS));
        programs.put("composite", FxGlProgram.compile("fx_composite", fsV, resource(FxOwnAssets.COMPOSITE_FRAG), FULLSCREEN_ATTRIBS));
        // Legacy 1.20.1 per-emitter pipeline (own shaders); never invoked by GLOBAL_POST.
        programs.put("peBlur", FxGlProgram.compile("fx_per_emitter_blur", fsV, resource(FxOwnAssets.PER_EMITTER_BLUR_FRAG), FULLSCREEN_ATTRIBS));
        programs.put("peResolve", FxGlProgram.compile("fx_per_emitter_resolve", fsV, resource(FxOwnAssets.PER_EMITTER_RESOLVE_FRAG), FULLSCREEN_ATTRIBS));
    }

    private static String resource(String path) {
        try (InputStream in = FxOwnAssets.class.getResourceAsStream(path)) {
            if (in == null) throw new FxGl.Failure("own shader resource missing: " + path);
            byte[] bytes = in.readAllBytes();
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new FxGl.Failure("own shader resource unreadable: " + path + " (" + ex + ")");
        }
    }

    private void createGeometryBuffers() {
        meshVao = GlStateManager._glGenVertexArrays();
        meshVbo = GlStateManager._glGenBuffers();
        meshIbo = GlStateManager._glGenBuffers();
        int prevVao = GlStateManager._getInteger(FxGl.VERTEX_ARRAY_BINDING);
        GlStateManager._glBindVertexArray(meshVao);
        GlStateManager._glBindBuffer(FxGl.ARRAY_BUFFER, meshVbo);
        int stride = FxGeometryBatch.FLOATS_PER_VERTEX * 4;
        GlStateManager._vertexAttribPointer(0, 3, FxGl.FLOAT, false, stride, 0L);
        GlStateManager._vertexAttribPointer(1, 2, FxGl.FLOAT, false, stride, 12L);
        GlStateManager._vertexAttribPointer(2, 4, FxGl.FLOAT, false, stride, 20L);
        GlStateManager._enableVertexAttribArray(0);
        GlStateManager._enableVertexAttribArray(1);
        GlStateManager._enableVertexAttribArray(2);
        GlStateManager._glBindBuffer(FxGl.ELEMENT_ARRAY_BUFFER, meshIbo);
        fsVao = GlStateManager._glGenVertexArrays();
        fsVbo = GlStateManager._glGenBuffers();
        fsIbo = GlStateManager._glGenBuffers();
        GlStateManager._glBindVertexArray(fsVao);
        GlStateManager._glBindBuffer(FxGl.ARRAY_BUFFER, fsVbo);
        float[] quad = {-1f, -1f, 1f, -1f, 1f, 1f, -1f, 1f};
        ByteBuffer qb = ByteBuffer.allocateDirect(quad.length * 4).order(ByteOrder.nativeOrder());
        for (float f : quad) qb.putFloat(f);
        qb.flip();
        GlStateManager._glBufferData(FxGl.ARRAY_BUFFER, qb, FxGl.STATIC_DRAW);
        GlStateManager._vertexAttribPointer(0, 2, FxGl.FLOAT, false, 8, 0L);
        GlStateManager._enableVertexAttribArray(0);
        GlStateManager._glBindBuffer(FxGl.ELEMENT_ARRAY_BUFFER, fsIbo);
        int[] qi = {0, 1, 2, 0, 2, 3};
        GlStateManager._glBufferData(FxGl.ELEMENT_ARRAY_BUFFER, intBytes(qi), FxGl.STATIC_DRAW);
        GlStateManager._glBindVertexArray(prevVao);
    }

    private void loadTextures() {
        for (Map.Entry<String, String> e : FxOwnAssets.supportedTextures().entrySet()) {
            String key = e.getKey();
            // key is "<namespace>:<path>" (e.g. tcclib:fx/glow_soft); the classpath resource is
            // /assets/<namespace>/textures/<path>.png. The earlier key.replace(':','/') form doubled
            // the path and produced /assets/tcclib/fx/glow_soft/textures/fx/glow_soft.png, so every
            // Own texture failed to load on the 1.20.1 client; keep this guard.
            int colon = key.indexOf(':');
            String path = "/assets/" + key.substring(0, colon) + "/textures/" + key.substring(colon + 1) + ".png";
            try (InputStream in = FxOwnAssets.class.getResourceAsStream(path)) {
                if (in == null) {
                    diag("own texture resource missing: " + path + "; layers using " + key + " are skipped");
                    continue;
                }
                FxPngDecoder.Image img;
                try {
                    img = FxPngDecoder.decode(in);
                } catch (IOException bad) {
                    diag("own texture not decodable: " + path + " (" + bad.getMessage() + "); layers using " + key + " are skipped");
                    continue;
                }
                int w = img.width, h = img.height;
                if (w <= 0 || h <= 0 || w > 4096 || h > 4096) {
                    diag("own texture has unsupported size " + w + "x" + h + ": " + path);
                    continue;
                }
                // decoder output is already R|G<<8|B<<16|A<<24 = memory bytes R,G,B,A on little-endian
                // hosts for GL_RGBA/GL_UNSIGNED_BYTE
                ByteBuffer raw = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
                for (int px : img.rgba) {
                    raw.put((byte) (px & 0xff));
                    raw.put((byte) ((px >>> 8) & 0xff));
                    raw.put((byte) ((px >>> 16) & 0xff));
                    raw.put((byte) ((px >>> 24) & 0xff));
                }
                raw.position(0).limit(w * h * 4);
                int tex = GlStateManager._genTexture();
                GlStateManager._bindTexture(tex);
                GlStateManager._pixelStore(FxGl.UNPACK_ALIGNMENT, 1);
                GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_WRAP_S, FxGl.CLAMP_TO_EDGE);
                GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_WRAP_T, FxGl.CLAMP_TO_EDGE);
                GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_MIN_FILTER, FxGl.LINEAR);
                GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_MAG_FILTER, FxGl.LINEAR);
                IntBuffer pixels = raw.asIntBuffer();
                pixels.position(0).limit(w * h);
                GlStateManager._texImage2D(FxGl.TEXTURE_2D, 0, FxGl.RGBA8, w, h, 0, FxGl.RGBA, FxGl.UNSIGNED_BYTE, pixels);
                textures.put(key, tex);
            } catch (IOException | RuntimeException ex) {
                diag("own texture " + path + " failed to load: " + ex);
            }
        }
    }

    private void disposeGl() {
        for (FxGlProgram p : programs.values()) {
            try {
                p.delete();
            } catch (RuntimeException ignored) {
            }
        }
        programs.clear();
        for (int tex : textures.values()) {
            try {
                GlStateManager._deleteTexture(tex);
            } catch (RuntimeException ignored) {
            }
        }
        textures.clear();
        disposeChain();
        try {
            if (meshVbo != 0) GlStateManager._glDeleteBuffers(meshVbo);
            if (meshIbo != 0) GlStateManager._glDeleteBuffers(meshIbo);
            if (fsVbo != 0) GlStateManager._glDeleteBuffers(fsVbo);
            if (fsIbo != 0) GlStateManager._glDeleteBuffers(fsIbo);
            if (meshVao != 0) GlStateManager._glDeleteVertexArrays(meshVao);
            if (fsVao != 0) GlStateManager._glDeleteVertexArrays(fsVao);
        } catch (RuntimeException ignored) {
        }
        meshVao = meshVbo = meshIbo = fsVao = fsVbo = fsIbo = 0;
    }

    // ------------------------------------------------------------------ main geometry pass

    private void drawMainPass(FxFrameGeometry geometry, FxRenderContext context, RenderTarget target, FxBloomSettings settings) {
        FxGlProgram world = programs.get("world");
        world.use();
        world.mat4("uModelView", context.modelView().elements());
        world.mat4("uProjection", context.projection().elements());
        world.u1i("uTex", 0);
        for (FxGeometryBatch batch : geometry.batches()) {
            drawBatch(world, batch, context, false, null);
        }
        // leave state consistent for following passes
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.colorMask(true, true, true, true);
    }

    private void drawBatch(FxGlProgram program, FxGeometryBatch batch, FxRenderContext context, boolean maskPass,
                           FxBloomBinding maskBinding) {
        FxMaterial material = batch.material();
        int tex = textures.getOrDefault(material.texture().namespace() + ":" + material.texture().path(), -1);
        if (tex < 0) {
            diag("texture " + material.texture().namespace() + ":" + material.texture().path() + " is not loaded; layer skipped");
            return;
        }
        RenderSystem.activeTexture(FxGl.TEXTURE0);
        GlStateManager._bindTexture(tex);
        int filter = material.filter() == FxTextureFilter.NEAREST ? FxGl.NEAREST : FxGl.LINEAR;
        GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_MAG_FILTER, filter);
        GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_MIN_FILTER, filter);
        int wrap = batch.repeatS() ? FxGl.REPEAT : FxGl.CLAMP_TO_EDGE;
        GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_WRAP_S, wrap);
        GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_WRAP_T, FxGl.CLAMP_TO_EDGE);

        if (material.cullBackFaces()) RenderSystem.enableCull();
        else RenderSystem.disableCull();
        if (maskPass) {
            RenderSystem.disableDepthTest();
            RenderSystem.depthFunc(FxGl.LEQUAL);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(FxGl.ONE, FxGl.ONE, FxGl.ONE, FxGl.ONE);
            FxColor tint = maskBinding.tint();
            program.u4f("uTint", tint.red(), tint.green(), tint.blue(), tint.alpha());
        } else {
            if (material.depthTest()) {
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(FxGl.LEQUAL);
            } else {
                RenderSystem.disableDepthTest();
            }
            RenderSystem.depthMask(material.depthWrite());
            switch (material.blend()) {
                case OPAQUE -> RenderSystem.disableBlend();
                case ALPHA -> {
                    RenderSystem.enableBlend();
                    RenderSystem.blendFuncSeparate(FxGl.SRC_ALPHA, FxGl.ONE_MINUS_SRC_ALPHA, FxGl.ONE, FxGl.ONE_MINUS_SRC_ALPHA);
                }
                case ADDITIVE -> {
                    RenderSystem.enableBlend();
                    RenderSystem.blendFuncSeparate(FxGl.SRC_ALPHA, FxGl.ONE, FxGl.ONE, FxGl.ONE);
                }
                default -> RenderSystem.disableBlend();
            }
        }
        GlStateManager._glBindBuffer(FxGl.ARRAY_BUFFER, meshVbo);
        GlStateManager._glBufferData(FxGl.ARRAY_BUFFER, toBytes(batch.vertexData()), FxGl.STREAM_DRAW);
        GlStateManager._glBindBuffer(FxGl.ELEMENT_ARRAY_BUFFER, meshIbo);
        GlStateManager._glBufferData(FxGl.ELEMENT_ARRAY_BUFFER, intBytes(batch.indexData()), FxGl.STREAM_DRAW);
        GlStateManager._drawElements(FxGl.TRIANGLES, batch.indexCount(), FxGl.UNSIGNED_INT, 0L);
    }

    private ByteBuffer toBytes(float[] data) {
        int need = data.length * 4;
        if (vertexBytes.capacity() < need) vertexBytes = ByteBuffer.allocateDirect(need).order(ByteOrder.nativeOrder());
        vertexBytes.clear();
        vertexBytes.order(ByteOrder.nativeOrder());
        vertexBytes.asFloatBuffer().put(data);
        vertexBytes.limit(need);
        vertexBytes.position(0);
        return vertexBytes;
    }

    private static ByteBuffer intBytes(int[] data) {
        ByteBuffer bb = ByteBuffer.allocateDirect(data.length * 4).order(ByteOrder.nativeOrder());
        bb.asIntBuffer().put(data);
        bb.limit(data.length * 4);
        bb.position(0);
        return bb;
    }

    // ------------------------------------------------------------------ bloom

    private void renderBloom(FxFrameGeometry geometry, FxRenderContext context, RenderTarget target,
                             FxBloomSettings settings, int width, int height) {
        bloomOk = false;
        int mainColorTex = target.getColorTextureId();
        int mainDepthTex = target.getDepthTextureId();
        boolean perEmitter = settings.control == FxBloomControl.PER_EMITTER;
        if (mainColorTex <= 0) {
            bloomFail("main render target has no colour texture id; real bloom unavailable");
            return;
        }
        if (perEmitter) {
            // legacy profile: the 1.20.1 runtime PER_EMITTER chain is not the generic
            // 5-mip tent-accumulation below. Keep that generic chain byte-for-byte for GLOBAL_POST
            // (modern 1.21.1) only; legacy uses its own RGBA8 three-stage + resolve implementation.
            renderLegacyPerEmitterBloom(geometry, context, target, settings, width, height, mainColorTex, mainDepthTex);
            return;
        }
        // GLOBAL_POST is one shared post-process, but its ONLY source is an independent mask written
        // by our own VFX geometry. Never bright-pass/sample the full main colour scene here: daylight
        // sky/terrain would otherwise bloom across the whole frame. The main colour target is only
        // the final composite background (the FBO we additively blend onto below).
        int emissiveBatches = 0;
        for (FxGeometryBatch batch : geometry.batches()) {
            if (settings.layerFeedsEmissionMask(batch.bloom())) emissiveBatches++;
        }
        if (emissiveBatches == 0) {
            // Empty geometry or no emissive submission: leave the main target untouched, allocate
            // nothing and run no fill-rate passes. Do not clear-and-composite a stale mask.
            bloomOk = true;
            diag("bloom skipped: no emissive VFX geometry submitted");
            return;
        }
        boolean needDepth = true;
        int depthTex = mainDepthTex;
        if (needDepth && depthTex <= 0) {
            bloomFail("main render target has no depth texture for the VFX emissive mask; real bloom unavailable");
            return;
        }
        try {
            ensureChain(width, height, settings, depthTex, needDepth);
        } catch (FxGl.Failure f) {
            bloomFail(f.getMessage());
            return;
        }
        FxGlProgram world = programs.get("world");
        FxGlProgram mask = programs.get("mask");
        FxGlProgram down = programs.get("down");
        FxGlProgram blur = programs.get("blur");
        FxGlProgram up = programs.get("up");
        FxGlProgram composite = programs.get("composite");
        BloomChain c = chain;
        // ---- independent emission mask: cleared every frame, written ONLY by our own VFX geometry.
        // It shares the main scene depth texture (verified on the vanilla main RenderTarget); this
        // does not assume anything about shader-pack/Fabulous depth attachments.
        GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, c.maskFbo);
        RenderSystem.viewport(0, 0, width, height);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.clearColor(0f, 0f, 0f, 0f);
        RenderSystem.clear(FxGl.COLOR_BUFFER_BIT, false);
        RenderSystem.colorMask(true, true, true, false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(FxGl.ONE, FxGl.ONE, FxGl.ONE, FxGl.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(FxGl.LEQUAL);
        RenderSystem.depthMask(false);
        mask.use();
        mask.mat4("uModelView", context.modelView().elements());
        mask.mat4("uProjection", context.projection().elements());
        mask.u1i("uTex", 0);
        GlStateManager._glBindVertexArray(meshVao);
        for (FxGeometryBatch batch : geometry.batches()) {
            if (!settings.layerFeedsEmissionMask(batch.bloom())) continue;
            // GLOBAL_POST: neutral per-layer tint in the mask; the single shared channel tint and
            // strength are applied once in the final composite below.
            drawBatch(mask, batch, context, true, GLOBAL_MASK_NEUTRAL);
        }
        RenderSystem.depthMask(true);
        // ---- downsample chain
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        down.use();
        down.u1i("uSrc", 0);
        for (int i = 0; i < c.mips; i++) {
            GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, c.mipFbo[i]);
            RenderSystem.viewport(0, 0, c.mipW[i], c.mipH[i]);
            int srcTex = i == 0 ? c.maskTex : c.mipTex[i - 1];
            float sw = i == 0 ? width : c.mipW[i - 1];
            float sh = i == 0 ? height : c.mipH[i - 1];
            down.u2f("uTexel", 1f / sw, 1f / sh);
            bindSource(srcTex);
            drawFullscreen();
        }
        // ---- separable gaussian per mip (H to scratch, V back to mip)
        blur.use();
        blur.u1i("uSrc", 0);
        for (int i = 0; i < c.mips; i++) {
            float tx = settings.radius / c.mipW[i];
            float ty = settings.radius / c.mipH[i];
            GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, c.tmpFbo[i]);
            RenderSystem.viewport(0, 0, c.mipW[i], c.mipH[i]);
            blur.u2f("uDirection", tx, 0f);
            bindSource(c.mipTex[i]);
            drawFullscreen();
            GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, c.mipFbo[i]);
            blur.u2f("uDirection", 0f, ty);
            bindSource(c.tmpTex[i]);
            drawFullscreen();
        }
        // ---- upsample accumulation (coarse added into finer)
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(FxGl.ONE, FxGl.ONE, FxGl.ONE, FxGl.ONE);
        up.use();
        up.u1i("uSrc", 0);
        for (int i = c.mips - 2; i >= 0; i--) {
            GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, c.mipFbo[i]);
            RenderSystem.viewport(0, 0, c.mipW[i], c.mipH[i]);
            up.u2f("uTexel", 1f / c.mipW[i + 1], 1f / c.mipH[i + 1]);
            bindSource(c.mipTex[i + 1]);
            drawFullscreen();
        }
        // ---- composite onto the main target
        GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, target.frameBufferId);
        RenderSystem.viewport(0, 0, width, height);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(FxGl.ONE, FxGl.ONE, FxGl.ONE, FxGl.ONE);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.colorMask(true, true, true, false);
        composite.use();
        composite.u1i("uSrc", 0);
        composite.u1f("uStrength", settings.strength);
        composite.u3f("uTint", settings.tintR, settings.tintG, settings.tintB);
        bindSource(c.mipTex[0]);
        drawFullscreen();
        int err = drainGlErrors();
        if (err != 0) {
            bloomFail("GL error 0x" + Integer.toHexString(err) + " during bloom passes; bloom disabled with diagnostic");
        } else {
            bloomOk = true;
        }
    }

    // ------------------------------------------------------------------ legacy per-emitter profile

    /**
     * 1.20.1 legacy (PER_EMITTER) Bloom implemented by this branch instead of the generic mip chain:
     * <ol>
     *   <li>Emission mask: only layers whose own binding is enabled are redrawn, still depth-tested
     *       against the main target's depth texture. RGB accumulates premultiplied emission
     *       {@code texel.rgb * vertex.rgb * texel.a * vertex.a * tint.rgb * tint.a} additively into
     *       an RGBA8 full-resolution target (alpha therefore multiplies the glow exactly once).</li>
     *   <li>Three sequential RGBA8 stages at 1/2, 1/4 and 1/8 of the framebuffer: horizontal
     *       Gaussian into a scratch target, then vertical Gaussian into the finished target of that
     *       stage. Every later stage reads the FINISHED previous stage with bilinear filtering at
     *       its own destination texel scale; the first stage reads the full-resolution mask.
     *       Sigmas are 3, 5 and 7 destination pixels, visiting taps 1..sigma-1.</li>
     *   <li>Resolve directly into the main target: additive blend of the tone-compressed weighted
     *       sum of the three finished stages (factors from {@link FxLegacyBloomModel}). Only RGB is
     *       touched; the base frame is already in the main target from the main pass.</li>
     * </ol>
     * No legacy numbers are applied to GLOBAL_POST, which returns earlier and never reaches here.
     */
    private void renderLegacyPerEmitterBloom(FxFrameGeometry geometry, FxRenderContext context, RenderTarget target,
                                             FxBloomSettings settings, int width, int height, int mainColorTex,
                                             int mainDepthTex) {
        bloomOk = false;
        if (mainDepthTex <= 0) {
            bloomFail("main render target has no depth texture for the emission mask; real bloom unavailable");
            return;
        }
        try {
            ensureLegacyChain(width, height, mainDepthTex);
        } catch (FxGl.Failure f) {
            bloomFail(f.getMessage());
            return;
        }
        FxGlProgram mask = programs.get("mask");
        FxGlProgram blur = programs.get("peBlur");
        FxGlProgram resolve = programs.get("peResolve");
        if (mask == null || blur == null || resolve == null) {
            bloomFail("legacy per-emitter bloom programs unavailable; real bloom disabled with diagnostic");
            return;
        }
        LegacyBloomChain c = legacyChain;

        // ---- 1. full-resolution RGBA8 emission mask (same layer selection/occlusion as before)
        GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, c.maskFbo);
        RenderSystem.viewport(0, 0, width, height);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.clearColor(0f, 0f, 0f, 0f);
        RenderSystem.clear(FxGl.COLOR_BUFFER_BIT, false);
        RenderSystem.colorMask(true, true, true, false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(FxGl.ONE, FxGl.ONE, FxGl.ONE, FxGl.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(FxGl.LEQUAL);
        RenderSystem.depthMask(false);
        mask.use();
        mask.mat4("uModelView", context.modelView().elements());
        mask.mat4("uProjection", context.projection().elements());
        mask.u1i("uTex", 0);
        GlStateManager._glBindVertexArray(meshVao);
        for (FxGeometryBatch batch : geometry.batches()) {
            if (!settings.layerFeedsEmissionMask(batch.bloom())) continue;
            drawBatch(mask, batch, context, true, batch.bloom());
        }
        RenderSystem.depthMask(true);

        // ---- 2. three separable-Gaussian stages on RGBA8 targets
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.colorMask(true, true, true, true);
        blur.use();
        blur.u1i("uSource", 0);
        for (int level = 0; level < FxLegacyBloomModel.LEVELS; level++) {
            int lw = c.levelW[level];
            int lh = c.levelH[level];
            float sigma = FxLegacyBloomModel.RADII[level];
            int reach = FxLegacyBloomModel.tapReach(level);
            int sourceTex = level == 0 ? c.maskTex : c.finalTex[level - 1];
            blur.u1f("uSigma", sigma);
            blur.u1i("uReach", reach);

            // horizontal pass: source stage -> this stage's scratch target
            GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, c.scratchFbo[level]);
            RenderSystem.viewport(0, 0, lw, lh);
            blur.u2f("uStep", 1f / lw, 0f);
            bindSource(sourceTex);
            drawFullscreen();

            // vertical pass: scratch -> finished target of this stage
            GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, c.finalFbo[level]);
            RenderSystem.viewport(0, 0, lw, lh);
            blur.u2f("uStep", 0f, 1f / lh);
            bindSource(c.scratchTex[level]);
            drawFullscreen();
        }

        // ---- 3. additive tone-compressed resolve on top of the already drawn main frame
        GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, target.frameBufferId);
        RenderSystem.viewport(0, 0, width, height);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(FxGl.ONE, FxGl.ONE, FxGl.ONE, FxGl.ONE);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.colorMask(true, true, true, false);
        resolve.use();
        resolve.u1i("uNear", 0);
        resolve.u1i("uMid", 1);
        resolve.u1i("uFar", 2);
        resolve.u1f("uIntensive", FxLegacyBloomModel.INTENSIVE);
        resolve.u1f("uRadius", FxLegacyBloomModel.BLOOM_RADIUS);
        bindSourceUnit(0, c.finalTex[0]);
        bindSourceUnit(1, c.finalTex[1]);
        bindSourceUnit(2, c.finalTex[2]);
        drawFullscreen();

        int err = drainGlErrors();
        if (err != 0) {
            bloomFail("GL error 0x" + Integer.toHexString(err) + " during legacy per-emitter bloom passes; bloom disabled with diagnostic");
        } else {
            bloomOk = true;
        }
    }

    /** Binds a source/finished stage texture to a chosen unit with linear filtering and clamp. */
    private void bindSourceUnit(int unit, int texture) {
        int target = unit == 0 ? FxGl.TEXTURE0 : unit == 1 ? FxGl.TEXTURE1 : FxGl.TEXTURE2;
        RenderSystem.activeTexture(target);
        GlStateManager._bindTexture(texture);
        GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_MIN_FILTER, FxGl.LINEAR);
        GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_MAG_FILTER, FxGl.LINEAR);
        GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_WRAP_S, FxGl.CLAMP_TO_EDGE);
        GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_WRAP_T, FxGl.CLAMP_TO_EDGE);
    }

    private void ensureLegacyChain(int width, int height, int depthTex) {
        if (legacyChain != null && legacyWidth == width && legacyHeight == height && legacyDepthTex == depthTex) return;
        disposeLegacyChain();
        legacyChain = LegacyBloomChain.create(width, height, depthTex);
        legacyWidth = width;
        legacyHeight = height;
        legacyDepthTex = depthTex;
        diag("legacy per-emitter bloom targets created " + width + "x" + height + " levels=" + FxLegacyBloomModel.LEVELS
                + " rgba8 radii=" + Arrays.toString(FxLegacyBloomModel.RADII));
    }

    private void disposeLegacyChain() {
        if (legacyChain != null) {
            legacyChain.dispose();
            legacyChain = null;
        }
        legacyWidth = legacyHeight = legacyDepthTex = -1;
    }

    private void bindSource(int texture) {
        RenderSystem.activeTexture(FxGl.TEXTURE0);
        GlStateManager._bindTexture(texture);
        GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_MIN_FILTER, FxGl.LINEAR);
        GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_MAG_FILTER, FxGl.LINEAR);
        GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_WRAP_S, FxGl.CLAMP_TO_EDGE);
        GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_WRAP_T, FxGl.CLAMP_TO_EDGE);
    }

    private void drawFullscreen() {
        GlStateManager._glBindVertexArray(fsVao);
        GlStateManager._drawElements(FxGl.TRIANGLES, 6, FxGl.UNSIGNED_INT, 0L);
        GlStateManager._glBindVertexArray(meshVao);
    }

    private void bloomFail(String message) {
        bloomBroken = true;
        if (state == FxBackendState.READY) state = FxBackendState.TARGET_INCOMPLETE;
        diag(message);
    }

    private void ensureChain(int width, int height, FxBloomSettings settings, int depthTex, boolean needDepth) {
        boolean same = chain != null && chainWidth == width && chainHeight == height && chainMips == settings.mips
                && chainHdr == settings.hdr && chainDepthTex == depthTex;
        if (same) return;
        disposeChain();
        chain = BloomChain.create(width, height, settings.mips, settings.hdr, depthTex, needDepth);
        chainWidth = width;
        chainHeight = height;
        chainMips = settings.mips;
        chainHdr = settings.hdr;
        chainDepthTex = depthTex;
        diag("bloom targets created " + width + "x" + height + " mips=" + settings.mips + " hdr=" + settings.hdr);
    }

    private void disposeChain() {
        if (chain != null) {
            chain.dispose();
            chain = null;
        }
        chainWidth = chainHeight = chainDepthTex = chainMips = -1;
        disposeLegacyChain();
    }


    /**
     * Narrow seam between the state snapshot and real OpenGL. Production uses {@link RealGlAccess},
     * whose methods delegate to the exact LWJGL / GlStateManager / RenderSystem entry points used
     * before; the zero-GPU regression test supplies a pure-Java state model on the same seam.
     */
    interface GlAccess {
        int getInteger(int pname);

        void getIntegerv(int pname, int[] params);

        void getFloatv(int pname, float[] params);

        void activeTexture(int texture);

        void bindTexture(int texture);

        void viewport(int x, int y, int width, int height);

        void enableScissor(int x, int y, int width, int height);

        void disableScissor();

        void bindFramebuffer(int target, int framebuffer);

        void useProgram(int program);

        void bindVertexArray(int vao);

        void bindBuffer(int target, int buffer);

        void blend(boolean enabled);

        void blendFuncSeparate(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha);

        void blendEquationSeparate(int rgb, int alpha);

        void depthTest(boolean enabled);

        void depthFunc(int func);

        void depthMask(boolean mask);

        void cull(boolean enabled);

        void colorMask(boolean red, boolean green, boolean blue, boolean alpha);

        void pixelStore(int pname, int value);

        void clearColor(float red, float green, float blue, float alpha);
    }

    /** Real GL state access for the render thread; no new wrapper or GL function is introduced. */
    private static final class RealGlAccess implements GlAccess {
        @Override public int getInteger(int pname) { return GlStateManager._getInteger(pname); }

        @Override public void getIntegerv(int pname, int[] params) { GL11.glGetIntegerv(pname, params); }

        @Override public void getFloatv(int pname, float[] params) { GL11.glGetFloatv(pname, params); }

        @Override public void activeTexture(int texture) { RenderSystem.activeTexture(texture); }

        @Override public void bindTexture(int texture) { GlStateManager._bindTexture(texture); }

        @Override public void viewport(int x, int y, int width, int height) { RenderSystem.viewport(x, y, width, height); }

        @Override public void enableScissor(int x, int y, int width, int height) { RenderSystem.enableScissor(x, y, width, height); }

        @Override public void disableScissor() { RenderSystem.disableScissor(); }

        @Override public void bindFramebuffer(int target, int framebuffer) { GlStateManager._glBindFramebuffer(target, framebuffer); }

        @Override public void useProgram(int program) { GlStateManager._glUseProgram(program); }

        @Override public void bindVertexArray(int vao) { GlStateManager._glBindVertexArray(vao); }

        @Override public void bindBuffer(int target, int buffer) { GlStateManager._glBindBuffer(target, buffer); }

        @Override public void blend(boolean enabled) {
            if (enabled) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
        }

        @Override public void blendFuncSeparate(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
        }

        @Override public void blendEquationSeparate(int rgb, int alpha) {
            if (rgb == alpha) {
                RenderSystem.blendEquation(rgb);
            } else {
                GL20.glBlendEquationSeparate(rgb, alpha);
            }
        }

        @Override public void depthTest(boolean enabled) {
            if (enabled) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
        }

        @Override public void depthFunc(int func) { RenderSystem.depthFunc(func); }

        @Override public void depthMask(boolean mask) { RenderSystem.depthMask(mask); }

        @Override public void cull(boolean enabled) {
            if (enabled) RenderSystem.enableCull(); else RenderSystem.disableCull();
        }

        @Override public void colorMask(boolean red, boolean green, boolean blue, boolean alpha) {
            RenderSystem.colorMask(red, green, blue, alpha);
        }

        @Override public void pixelStore(int pname, int value) { GlStateManager._pixelStore(pname, value); }

        @Override public void clearColor(float red, float green, float blue, float alpha) {
            RenderSystem.clearColor(red, green, blue, alpha);
        }
    }

    /**
     * Exact GL state captured from the caller BEFORE any fx-render state change and restored after
     * the frame (including lazy GPU init, texture/shader/FBO creation and every failure path).
     * Queries use the verified GlStateManager wrappers plus the LWJGL calls already used by this
     * backend; viewport, scissor box and colour mask are read as four ints and the clear colour as
     * four floats (GL_COLOR_CLEAR_VALUE is a float query). Besides bindings and pipeline switches
     * the snapshot includes UNPACK_ALIGNMENT (changed by own texture uploads), the clear colour
     * (changed by emission-mask clears) and the texture binding of the caller's active unit (which
     * lazy texture creation may overwrite on any unit, not only 0..2).
     */
    private static final class GlSnapshot {
        final GlAccess gl;
        final int readFbo, drawFbo, program, vao, arrayBuffer, elementBuffer, activeTexture, tex0, tex1, tex2, activeTex;
        final boolean blend, depthTest, cull, scissorEnabled;
        final int blendSrcRgb, blendDstRgb, blendSrcA, blendDstA, blendEqRgb, blendEqA;
        final int depthFunc, depthMask, unpackAlignment;
        final int[] colorMask, viewport, scissorBox;
        final float[] clearColor;

        private GlSnapshot(GlAccess gl, int readFbo, int drawFbo, int program, int vao, int arrayBuffer, int elementBuffer,
                           int activeTexture, int tex0, int tex1, int tex2, int activeTex,
                           boolean blend, boolean depthTest, boolean cull, boolean scissorEnabled,
                           int blendSrcRgb, int blendDstRgb, int blendSrcA, int blendDstA, int blendEqRgb, int blendEqA,
                           int depthFunc, int depthMask, int unpackAlignment,
                           int[] colorMask, int[] viewport, int[] scissorBox, float[] clearColor) {
            this.gl = gl;
            this.readFbo = readFbo; this.drawFbo = drawFbo; this.program = program; this.vao = vao; this.arrayBuffer = arrayBuffer;
            this.elementBuffer = elementBuffer; this.activeTexture = activeTexture; this.tex0 = tex0; this.blend = blend; this.depthTest = depthTest;
            this.tex1 = tex1; this.tex2 = tex2; this.activeTex = activeTex;
            this.cull = cull; this.scissorEnabled = scissorEnabled; this.blendSrcRgb = blendSrcRgb; this.blendDstRgb = blendDstRgb;
            this.blendSrcA = blendSrcA; this.blendDstA = blendDstA; this.blendEqRgb = blendEqRgb; this.blendEqA = blendEqA;
            this.depthFunc = depthFunc; this.depthMask = depthMask; this.unpackAlignment = unpackAlignment;
            this.colorMask = colorMask; this.viewport = viewport; this.scissorBox = scissorBox; this.clearColor = clearColor;
        }

        /**
         * Reads all state before anything is changed. Returns {@code null} when no GL context can be
         * queried (LWJGL IllegalStateException / missing GL library); any temporary texture-unit
         * switch made while reading is undone in {@code finally}.
         */
        static GlSnapshot capture(GlAccess gl) {
            if (gl == null) return null;
            int[] active = new int[1];
            try {
                gl.getIntegerv(FxGl.ACTIVE_TEXTURE, active);
            } catch (RuntimeException | LinkageError ex) {
                return null;
            }
            boolean switched = false;
            try {
                int read = gl.getInteger(FxGl.READ_FRAMEBUFFER_BINDING);
                int draw = gl.getInteger(FxGl.DRAW_FRAMEBUFFER_BINDING);
                int program = gl.getInteger(FxGl.CURRENT_PROGRAM);
                int vao = gl.getInteger(FxGl.VERTEX_ARRAY_BINDING);
                int array = gl.getInteger(FxGl.ARRAY_BUFFER_BINDING);
                int element = gl.getInteger(FxGl.ELEMENT_ARRAY_BUFFER_BINDING);
                int blend = gl.getInteger(FxGl.BLEND), depth = gl.getInteger(FxGl.DEPTH_TEST), cull = gl.getInteger(FxGl.CULL_FACE);
                int sc = gl.getInteger(FxGl.SCISSOR_TEST);
                int srcRgb = gl.getInteger(FxGl.BLEND_SRC_RGB), dstRgb = gl.getInteger(FxGl.BLEND_DST_RGB);
                int srcA = gl.getInteger(FxGl.BLEND_SRC_ALPHA), dstA = gl.getInteger(FxGl.BLEND_DST_ALPHA);
                int eqRgb = gl.getInteger(FxGl.BLEND_EQUATION_RGB), eqA = gl.getInteger(FxGl.BLEND_EQUATION_ALPHA);
                int dfunc = gl.getInteger(FxGl.DEPTH_FUNC), dmask = gl.getInteger(FxGl.DEPTH_WRITEMASK);
                int unpack = gl.getInteger(FxGl.UNPACK_ALIGNMENT);
                int[] viewport = new int[4], scissor = new int[4], colorMask = new int[4];
                float[] clearColor = new float[4];
                gl.getIntegerv(FxGl.VIEWPORT, viewport);
                gl.getIntegerv(FxGl.SCISSOR_BOX, scissor);
                gl.getIntegerv(FxGl.COLOR_WRITEMASK, colorMask);
                gl.getFloatv(GL11.GL_COLOR_CLEAR_VALUE, clearColor);
                // Binding of the caller's active unit (texture uploads bind there) and of units 0..2
                // (main/mask/blur and the legacy per-emitter resolve); the active unit is restored below.
                int activeTex = gl.getInteger(FxGl.TEXTURE_BINDING_2D);
                switched = true;
                gl.activeTexture(FxGl.TEXTURE0);
                int t0 = gl.getInteger(FxGl.TEXTURE_BINDING_2D);
                gl.activeTexture(FxGl.TEXTURE1);
                int t1 = gl.getInteger(FxGl.TEXTURE_BINDING_2D);
                gl.activeTexture(FxGl.TEXTURE2);
                int t2 = gl.getInteger(FxGl.TEXTURE_BINDING_2D);
                return new GlSnapshot(gl, read, draw, program, vao, array, element, active[0], t0, t1, t2, activeTex,
                        blend != 0, depth != 0, cull != 0, sc != 0, srcRgb, dstRgb, srcA, dstA, eqRgb, eqA,
                        dfunc, dmask, unpack, colorMask, viewport, scissor, clearColor);
            } catch (RuntimeException | LinkageError ex) {
                return null;
            } finally {
                if (switched) {
                    try {
                        gl.activeTexture(active[0]);
                    } catch (RuntimeException | LinkageError ignored) {
                    }
                }
            }
        }

        void restore() {
            try {
                // viewport / scissor box: exact values read from GL before any change
                gl.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
                if (scissorEnabled) gl.enableScissor(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3]);
                else gl.disableScissor();
                // render target / program / VAO / buffers
                gl.bindFramebuffer(FxGl.READ_FRAMEBUFFER, readFbo);
                gl.bindFramebuffer(FxGl.DRAW_FRAMEBUFFER, drawFbo);
                gl.useProgram(program);
                gl.bindVertexArray(vao);
                gl.bindBuffer(FxGl.ARRAY_BUFFER, arrayBuffer);
                gl.bindBuffer(FxGl.ELEMENT_ARRAY_BUFFER, elementBuffer);
                // texture unit bindings fx-render may touch, then the caller's active unit and its binding
                gl.activeTexture(FxGl.TEXTURE0);
                gl.bindTexture(tex0);
                gl.activeTexture(FxGl.TEXTURE1);
                gl.bindTexture(tex1);
                gl.activeTexture(FxGl.TEXTURE2);
                gl.bindTexture(tex2);
                gl.activeTexture(activeTexture);
                gl.bindTexture(activeTex);
                // pipeline switches restored from the snapshot
                gl.blend(blend);
                gl.blendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcA, blendDstA);
                gl.blendEquationSeparate(blendEqRgb, blendEqA);
                gl.depthTest(depthTest);
                gl.depthFunc(depthFunc);
                gl.depthMask(depthMask != 0);
                gl.cull(cull);
                gl.colorMask(colorMask[0] != 0, colorMask[1] != 0, colorMask[2] != 0, colorMask[3] != 0);
                // UNPACK_ALIGNMENT is changed by own texture uploads; clear colour by the bloom mask clear.
                gl.pixelStore(FxGl.UNPACK_ALIGNMENT, unpackAlignment);
                gl.clearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);
            } catch (RuntimeException | LinkageError ex) {
                System.err.println("[fx-render] state restore failed: " + ex);
            }
        }
    }

    private static int drainGlErrors() {
        int first = 0;
        for (int i = 0; i < 16; i++) {
            int e = GlStateManager._getError();
            if (e == 0) break;
            if (first == 0) first = e;
        }
        return first;
    }

    // ------------------------------------------------------------------ offscreen target chain

    /**
     * legacy-only RGBA8 targets: one full-resolution emission mask sharing the main depth
     * texture, plus one horizontal scratch and one finished colour target for each of the three
     * blur profile stages. No HDR formats, no extra mip levels, no tent accumulation target.
     */
    private static final class LegacyBloomChain {
        int maskFbo, maskTex;
        int[] scratchFbo, scratchTex, finalFbo, finalTex, levelW, levelH;

        static LegacyBloomChain create(int width, int height, int depthTex) {
            int levels = FxLegacyBloomModel.LEVELS;
            LegacyBloomChain c = new LegacyBloomChain();
            c.scratchFbo = new int[levels];
            c.scratchTex = new int[levels];
            c.finalFbo = new int[levels];
            c.finalTex = new int[levels];
            c.levelW = new int[levels];
            c.levelH = new int[levels];
            try {
                c.maskTex = BloomChain.createColorTexture(width, height, FxLegacyBloomModel.HDR);
                c.maskFbo = GlStateManager.glGenFramebuffers();
                GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, c.maskFbo);
                GlStateManager._glFramebufferTexture2D(FxGl.FRAMEBUFFER, FxGl.COLOR_ATTACHMENT0, FxGl.TEXTURE_2D, c.maskTex, 0);
                GlStateManager._glFramebufferTexture2D(FxGl.FRAMEBUFFER, FxGl.DEPTH_ATTACHMENT, FxGl.TEXTURE_2D, depthTex, 0);
                BloomChain.checkComplete("legacy per-emitter emission mask", true);
                for (int level = 0; level < levels; level++) {
                    int lw = FxLegacyBloomModel.levelWidth(width, level);
                    int lh = FxLegacyBloomModel.levelHeight(height, level);
                    c.levelW[level] = lw;
                    c.levelH[level] = lh;
                    c.scratchTex[level] = BloomChain.createColorTexture(lw, lh, FxLegacyBloomModel.HDR);
                    c.scratchFbo[level] = GlStateManager.glGenFramebuffers();
                    GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, c.scratchFbo[level]);
                    GlStateManager._glFramebufferTexture2D(FxGl.FRAMEBUFFER, FxGl.COLOR_ATTACHMENT0, FxGl.TEXTURE_2D, c.scratchTex[level], 0);
                    BloomChain.checkComplete("legacy per-emitter scratch stage " + level, false);
                    c.finalTex[level] = BloomChain.createColorTexture(lw, lh, FxLegacyBloomModel.HDR);
                    c.finalFbo[level] = GlStateManager.glGenFramebuffers();
                    GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, c.finalFbo[level]);
                    GlStateManager._glFramebufferTexture2D(FxGl.FRAMEBUFFER, FxGl.COLOR_ATTACHMENT0, FxGl.TEXTURE_2D, c.finalTex[level], 0);
                    BloomChain.checkComplete("legacy per-emitter finished stage " + level, false);
                }
                GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, 0);
                return c;
            } catch (FxGl.Failure f) {
                GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, 0);
                c.dispose();
                throw f;
            }
        }

        void dispose() {
            if (scratchFbo != null) {
                for (int fbo : scratchFbo) if (fbo != 0) GlStateManager._glDeleteFramebuffers(fbo);
                for (int fbo : finalFbo) if (fbo != 0) GlStateManager._glDeleteFramebuffers(fbo);
            }
            if (scratchTex != null) {
                for (int tex : scratchTex) if (tex != 0) GlStateManager._deleteTexture(tex);
                for (int tex : finalTex) if (tex != 0) GlStateManager._deleteTexture(tex);
            }
            if (maskFbo != 0) GlStateManager._glDeleteFramebuffers(maskFbo);
            if (maskTex != 0) GlStateManager._deleteTexture(maskTex);
            maskFbo = 0;
            maskTex = 0;
        }
    }

    private static final class BloomChain {
        int maskFbo, maskTex;
        int mips;
        int[] mipFbo, mipTex, tmpFbo, tmpTex, mipW, mipH;
        boolean hdr;

        static BloomChain create(int width, int height, int mips, boolean hdr, int depthTex, boolean needDepth) {
            int[] textures = new int[1 + 2 * mips];
            int[] framebuffers = new int[1 + mips];
            try {
                BloomChain c = new BloomChain();
                c.mips = mips;
                c.hdr = hdr;
                c.mipFbo = new int[mips];
                c.mipTex = new int[mips];
                c.tmpFbo = new int[mips];
                c.tmpTex = new int[mips];
                c.mipW = new int[mips];
                c.mipH = new int[mips];
                c.maskTex = createColorTexture(width, height, hdr);
                textures[0] = c.maskTex;
                c.maskFbo = GlStateManager.glGenFramebuffers();
                framebuffers[0] = c.maskFbo;
                GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, c.maskFbo);
                GlStateManager._glFramebufferTexture2D(FxGl.FRAMEBUFFER, FxGl.COLOR_ATTACHMENT0, FxGl.TEXTURE_2D, c.maskTex, 0);
                if (needDepth) {
                    GlStateManager._glFramebufferTexture2D(FxGl.FRAMEBUFFER, FxGl.DEPTH_ATTACHMENT, FxGl.TEXTURE_2D, depthTex, 0);
                }
                checkComplete("emission mask", needDepth);
                for (int i = 0; i < mips; i++) {
                    c.mipW[i] = Math.max(1, width >> (i + 1));
                    c.mipH[i] = Math.max(1, height >> (i + 1));
                    c.mipTex[i] = createColorTexture(c.mipW[i], c.mipH[i], hdr);
                    textures[1 + i * 2] = c.mipTex[i];
                    c.tmpTex[i] = createColorTexture(c.mipW[i], c.mipH[i], hdr);
                    textures[2 + i * 2] = c.tmpTex[i];
                    c.mipFbo[i] = createTarget("bloom mip " + i, c.mipTex[i]);
                    framebuffers[1 + i] = c.mipFbo[i];
                    c.tmpFbo[i] = createTarget("bloom scratch " + i, c.tmpTex[i]);
                }
                GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, 0);
                return c;
            } catch (FxGl.Failure f) {
                GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, 0);
                for (int fbo : framebuffers) if (fbo != 0) GlStateManager._glDeleteFramebuffers(fbo);
                for (int t : textures) if (t != 0) GlStateManager._deleteTexture(t);
                throw f;
            }
        }

        private static int createColorTexture(int w, int h, boolean hdr) {
            int tex = GlStateManager._genTexture();
            GlStateManager._bindTexture(tex);
            GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_WRAP_S, FxGl.CLAMP_TO_EDGE);
            GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_WRAP_T, FxGl.CLAMP_TO_EDGE);
            GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_MIN_FILTER, FxGl.LINEAR);
            GlStateManager._texParameter(FxGl.TEXTURE_2D, FxGl.TEXTURE_MAG_FILTER, FxGl.LINEAR);
            int internal = hdr ? FxGl.RGBA16F : FxGl.RGBA8;
            GlStateManager._texImage2D(FxGl.TEXTURE_2D, 0, internal, w, h, 0, FxGl.RGBA, hdr ? FxGl.FLOAT : FxGl.UNSIGNED_BYTE, (IntBuffer) null);
            return tex;
        }

        private static int createTarget(String label, int colorTex) {
            int fbo = GlStateManager.glGenFramebuffers();
            GlStateManager._glBindFramebuffer(FxGl.FRAMEBUFFER, fbo);
            GlStateManager._glFramebufferTexture2D(FxGl.FRAMEBUFFER, FxGl.COLOR_ATTACHMENT0, FxGl.TEXTURE_2D, colorTex, 0);
            checkComplete(label, false);
            return fbo;
        }

        private static void checkComplete(String label, boolean needDepth) {
            int status = GlStateManager.glCheckFramebufferStatus(FxGl.FRAMEBUFFER);
            if (status != FxGl.FRAMEBUFFER_COMPLETE) {
                throw new FxGl.Failure("framebuffer incomplete for " + label + " (status 0x" + Integer.toHexString(status) + "); real bloom unavailable");
            }
        }

        void dispose() {
            for (int i = 0; i < mips; i++) {
                if (mipFbo[i] != 0) GlStateManager._glDeleteFramebuffers(mipFbo[i]);
                if (tmpFbo[i] != 0) GlStateManager._glDeleteFramebuffers(tmpFbo[i]);
                if (mipTex[i] != 0) GlStateManager._deleteTexture(mipTex[i]);
                if (tmpTex[i] != 0) GlStateManager._deleteTexture(tmpTex[i]);
            }
            if (maskFbo != 0) GlStateManager._glDeleteFramebuffers(maskFbo);
            if (maskTex != 0) GlStateManager._deleteTexture(maskTex);
        }
    }
}
