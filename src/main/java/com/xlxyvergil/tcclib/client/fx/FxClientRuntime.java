package com.xlxyvergil.tcclib.client.fx;

import com.xlxyvergil.tcclib.client.fx.api.FxBeamView;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomProfile;
import com.xlxyvergil.tcclib.client.fx.api.FxFrameSnapshot;
import com.xlxyvergil.tcclib.client.fx.api.FxMat4;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleView;
import com.xlxyvergil.tcclib.client.fx.api.FxReloadKind;
import com.xlxyvergil.tcclib.client.fx.api.FxRenderContext;
import com.xlxyvergil.tcclib.client.fx.api.FxRibbonView;
import com.xlxyvergil.tcclib.client.fx.api.FxRuntimeStats;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;
import com.xlxyvergil.tcclib.client.fx.api.FxWorldId;
import com.xlxyvergil.tcclib.client.workbench.WorkbenchCoreMath;
import com.xlxyvergil.tcclib.fx.contract.shard.fxkernel.FxKernelProfile;
import com.xlxyvergil.tcclib.fx.contract.shard.fxrender.FxRenderBackendImpl;
import com.xlxyvergil.tcclib.fx.contract.shard.fxrender.FxRuntimeDefinitionResolver;
import com.xlxyvergil.tcclib.fx.contract.shard.fxservice.FxClientModule;
import com.xlxyvergil.tcclib.fx.contract.shard.fxservice.FxClientService;
import com.xlxyvergil.tcclib.fx.contract.shard.fxworkbench.FxWorkbenchController;
import com.xlxyvergil.tcclib.fx.contract.shard.fxworkbench.FxWorkbenchDefinitions;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * NeoForge 1.21.1 client runtime: the single owner of the shared {@link FxClientService} (one
 * kernel engine, one world identity/generation, one instance entry per module and one tick per
 * client tick) plus the single {@link FxRenderBackendImpl} used for one render submission and one
 * Bloom pass per frame. The workbench controller is injected with the shared service; it no
 * longer owns a runtime, tick or backend of its own.
 *
 * <p>Thread/GL boundary: this object is created on the client (render) thread and captures that
 * thread as owner. {@link #hostTick}, {@link #onClientTick}, {@link #onRenderLevelStage},
 * {@link #onResourceReload} and {@link #close} are client/render-thread confined; explicit calls
 * from another thread fail with {@link IllegalStateException} instead of touching GL. Simulation
 * (service) is pure Java and only advances from {@link #onClientTick}; rendering reads a
 * read-only capture in {@link #onRenderLevelStage} after the level stage and never ticks or
 * mutates simulation state. Resource reload and close are explicit client-thread entries that
 * clear the whole service once and dispose/rebuild the backend GL objects; close is idempotent.</p>
 */
public final class FxClientRuntime {

    private static FxClientRuntime shared;

    private final Thread ownerThread;
    private final FxClientService service;
    private final FxWorkbenchController controller;
    private final FxRenderBackendImpl backend;
    private final WorkbenchFxClientAdapter bridge;

    private ClientLevel trackedLevel;
    private boolean hadLevel;
    private boolean closed;
    private long frameId;
    private int lastW = -1;
    private int lastH = -1;
    private long renderCalls;
    private long bloomProfileFrames;
    private long viewportChanges;
    private long resourceReloadCalls;
    private long closeCalls;

    private FxClientRuntime() {
        this.ownerThread = Thread.currentThread();
        this.service = new FxClientService(FxKernelProfile.MODERN_1_21_1);
        this.controller = new FxWorkbenchController(service, new Geometry());
        this.backend = new FxRenderBackendImpl(new FxRuntimeDefinitionResolver(service.runtime()));
        this.bridge = new WorkbenchFxClientAdapter(this);
        NeoForge.EVENT_BUS.register(this);
    }

    /** The one client runtime per client/version; recreated only after an explicit close. */
    public static synchronized FxClientRuntime shared() {
        if (shared == null || shared.closed) shared = new FxClientRuntime();
        return shared;
    }

    /** Closes the shared runtime if one is open; safe to call repeatedly on the client thread. */
    public static synchronized void closeSharedIfOpen() {
        if (shared != null && !shared.closed) shared.close();
    }

    /**
     * Runs the global resource-reload cleanup only when a shared runtime is already open; never
     * creates one. Called by {@link FxClientLifecycle} from the client resource-reload callback on
     * the client/render thread. Startup reloads and reloads without FX are therefore no-ops.
     */
    public static synchronized void reloadSharedIfOpen() {
        if (shared != null && !shared.closed) shared.onResourceReload();
    }

    public FxClientService service() {
        return service;
    }

    public FxWorkbenchController workbenchController() {
        return controller;
    }

    public FxRenderBackendImpl backend() {
        return backend;
    }

    WorkbenchFxClientAdapter workbenchAdapter() {
        return bridge;
    }

    /** Registers/returns a module on the shared service (used by later content glue). */
    public FxClientModule registerModule(String moduleId) {
        requireClientThread("registerModule");
        return service.registerModule(moduleId);
    }

    /**
     * Binds the currently displayed client level to the service's single world identity. Returns
     * null when {@code level} is not the current client level (stale ticker call) or the runtime is
     * closed. A new ClientLevel object or dimension allocates the next world generation and clears
     * every module once.
     */
    public FxWorldId bindLevel(Level level) {
        requireClientThread("bindLevel");
        if (closed) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || level == null || level != mc.level) return null;
        FxWorldId id = service.bindWorld(mc.level, mc.level.dimension().location().toString());
        trackedLevel = mc.level;
        hadLevel = true;
        return id;
    }

    /** Host tick forwarded from the workbench facade; simulation advances only in onClientTick. */
    boolean hostTick(Level level, long x, long y, long z, boolean riven, boolean converting, float spinDir, float gameTime) {
        requireClientThread("hostTick");
        if (closed) return false;
        FxWorldId world = bindLevel(level);
        if (world == null) return false;
        controller.hostTick(world, x, y, z, riven, converting, spinDir, gameTime);
        return true;
    }

    @SubscribeEvent
    public void onClientTick(ClientTickEvent.Post event) {
        if (Thread.currentThread() != ownerThread) return;
        if (closed) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        ClientLevel level = mc.level;
        if (level == null) {
            if (trackedLevel != null || hadLevel || service.world() != null) {
                service.unloadWorld();
                trackedLevel = null;
                hadLevel = false;
            }
            return;
        }
        if (level != trackedLevel || service.world() == null) {
            service.bindWorld(level, level.dimension().location().toString());
            trackedLevel = level;
        }
        hadLevel = true;
        service.clientTick(level.getGameTime());
    }

    @SubscribeEvent
    public void onRenderLevelStage(RenderLevelStageEvent event) {
        // Fabulous composites translucency back into the main target, clearing its terrain depth.
        // Draw both FX geometry and its bloom while the original main-target depth is still intact.
        var stage = Minecraft.useShaderTransparency()
                ? RenderLevelStageEvent.Stage.AFTER_PARTICLES : RenderLevelStageEvent.Stage.AFTER_LEVEL;
        if (event.getStage() != stage) return;
        if (Thread.currentThread() != ownerThread) return;
        if (closed) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null) return;
        if (mc.level != trackedLevel || service.world() == null) {
            service.bindWorld(mc.level, mc.level.dimension().location().toString());
            trackedLevel = mc.level;
            hadLevel = true;
        }
        if (service.world() == null) return;
        var target = mc.getMainRenderTarget();
        if (target == null || target.frameBufferId < 0) return;
        int w = target.width, h = target.height;
        if (lastW > 0 && (w != lastW || h != lastH)) {
            backend.onViewportChanged(w, h, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            viewportChanges++;
        }
        lastW = w;
        lastH = h;
        Camera camera = event.getCamera();
        float[] mv = cameraViewMatrix(camera);
        float[] proj = event.getProjectionMatrix().get(new float[16]);
        Vec3 cam = camera.getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        FxRenderContext ctx = new FxRenderContext(++frameId, mc.level.getGameTime(), partial,
                new FxMat4(mv), new FxMat4(proj), new FxVec3((float) cam.x, (float) cam.y, (float) cam.z), w, h);
        FxFrameSnapshot snapshot = service.capture(partial);
        if (Boolean.getBoolean("tcclib.fxWbCalibration.bloomOff")) snapshot = new BloomOffDiagnosticSnapshot(snapshot);
        if (Boolean.getBoolean("tcclib.fxWbCalibration.sparkOnly")) snapshot = new SparkOnlyDiagnosticSnapshot(snapshot);
        if (Boolean.getBoolean("tcclib.fxWbCalibration.rivenSpiralOnly")) snapshot = new RivenSpiralOnlyDiagnosticSnapshot(snapshot);
        if (Boolean.getBoolean("tcclib.fxWbCalibration.suppressFx")) snapshot = new EmptyDiagnosticSnapshot(snapshot);
        // Dev-only read-only isolation for the P0 pillar-fix ON/OFF captures; absent properties are a no-op.
        if (Boolean.getBoolean("tcclib.fxWbCalibration.rivenPillarOnly")) snapshot = new RivenPillarOnlyDiagnosticSnapshot(snapshot);
        if (Boolean.getBoolean("tcclib.fxWbCalibration.cornerBeamsOnly")) snapshot = new CornerBeamsOnlyDiagnosticSnapshot(snapshot);
        boolean hasBloomProfile = snapshot.bloomProfile().isPresent();
        backend.renderWorld(snapshot, ctx);
        renderCalls++;
        if (hasBloomProfile) bloomProfileFrames++;
    }

    /**
     * Global client resource reload entry (render/client thread only): whole-service HARD clear +
     * model re-registration once, then backend GL caches disposed and lazily rebuilt next frame.
     * The next client tick binds a fresh world generation.
     */
    public void onResourceReload() {
        requireClientThread("onResourceReload");
        if (closed) return;
        service.onResourceReload();
        backend.onResourceReload(FxReloadKind.ALL);
        trackedLevel = null;
        hadLevel = false;
        lastW = -1;
        lastH = -1;
        resourceReloadCalls++;
    }

    /**
     * Closes the runtime on the client/render thread: clears every module/scene once, closes the
     * backend GL objects, unregisters this listener and clears the lazy facade latch. Idempotent.
     */
    public void close() {
        requireClientThread("close");
        if (closed) return;
        closed = true;
        try {
            service.close();
        } finally {
            try {
                backend.close();
            } finally {
                NeoForge.EVENT_BUS.unregister(this);
                trackedLevel = null;
                hadLevel = false;
                closeCalls++;
                WorkbenchFxEffects.onRuntimeClosed(this);
                synchronized (FxClientRuntime.class) {
                    if (shared == this) shared = null;
                }
            }
        }
    }

    /** Deterministic diagnostic snapshot: lifecycle counters, service/module lines, backend lines. */
    public List<String> diagnostics() {
        List<String> out = new ArrayList<>();
        out.add("clientRuntime profile=" + service.profile().id() + " state=" + (closed ? "CLOSED" : "OPEN")
                + " ownerThreadIsCurrent=" + (Thread.currentThread() == ownerThread)
                + " renderCalls=" + renderCalls + " bloomProfileFrames=" + bloomProfileFrames
                + " viewportChanges=" + viewportChanges + " resourceReloadCalls=" + resourceReloadCalls
                + " closes=" + closeCalls + " viewport=" + lastW + "x" + lastH
                + " backendState=" + backend.state());
        out.addAll(service.diagnosticLines());
        List<String> backendDiags = backend.diagnostics();
        out.add("backend diagnostics=" + backendDiags.size());
        for (String d : backendDiags) out.add("backend " + d);
        return List.copyOf(out);
    }

    private void requireClientThread(String operation) {
        if (Thread.currentThread() != ownerThread) {
            throw new IllegalStateException("FxClientRuntime." + operation + " must be called on the client/render thread that owns GL state");
        }
    }

    /** Live geometry from WorkbenchCoreMath (single source of truth for core bob and pillar tips). */
    private static final class Geometry implements FxWorkbenchController.WorkbenchGeometry {
        @Override
        public float coreY(float gameTime) {
            return WorkbenchCoreMath.coreY(gameTime);
        }

        @Override
        public float sourceX(int corner) {
            return WorkbenchCoreMath.sourceOffset(corner).x;
        }

        @Override
        public float sourceY() {
            return WorkbenchCoreMath.SOURCE_Y;
        }

        @Override
        public float sourceZ(int corner) {
            return WorkbenchCoreMath.sourceOffset(corner).z;
        }

        @Override
        public float pillarBaseY() {
            return FxWorkbenchDefinitions.PILLAR_BASE_Y;
        }
    }

    /** Dev-only read-only spark isolation snapshot (never a normal product picture). */
    private record SparkOnlyDiagnosticSnapshot(FxFrameSnapshot delegate) implements FxFrameSnapshot {
        @Override public FxWorldId worldId() { return delegate.worldId(); }
        @Override public long clientTick() { return delegate.clientTick(); }
        @Override public float partialTick() { return delegate.partialTick(); }
        @Override public long revision() { return delegate.revision(); }
        @Override public List<FxParticleView> particles() {
            return delegate.particles().stream().filter(p -> "teshin_spark".equals(p.emitterId())).toList();
        }
        @Override public List<FxRibbonView> ribbons() {
            return delegate.ribbons().stream().filter(r -> "teshin_spark".equals(r.emitterId())).toList();
        }
        @Override public List<FxBeamView> beams() { return List.of(); }
        @Override public Optional<FxBloomProfile> bloomProfile() { return delegate.bloomProfile(); }
        @Override public FxRuntimeStats stats() { return delegate.stats(); }
    }

    /** Dev-only snapshot decorator that removes the shared Bloom profile (main geometry pass only). */
    private record BloomOffDiagnosticSnapshot(FxFrameSnapshot delegate) implements FxFrameSnapshot {
        @Override public FxWorldId worldId() { return delegate.worldId(); }
        @Override public long clientTick() { return delegate.clientTick(); }
        @Override public float partialTick() { return delegate.partialTick(); }
        @Override public long revision() { return delegate.revision(); }
        @Override public List<FxParticleView> particles() { return delegate.particles(); }
        @Override public List<FxRibbonView> ribbons() { return delegate.ribbons(); }
        @Override public List<FxBeamView> beams() { return delegate.beams(); }
        @Override public Optional<FxBloomProfile> bloomProfile() { return Optional.empty(); }
        @Override public FxRuntimeStats stats() { return delegate.stats(); }
    }

    /** Dev-only read-only Riven spiral isolation snapshot (never a normal product picture). */
    private record RivenSpiralOnlyDiagnosticSnapshot(FxFrameSnapshot delegate) implements FxFrameSnapshot {
        @Override public FxWorldId worldId() { return delegate.worldId(); }
        @Override public long clientTick() { return delegate.clientTick(); }
        @Override public float partialTick() { return delegate.partialTick(); }
        @Override public long revision() { return delegate.revision(); }
        @Override public List<FxParticleView> particles() {
            return delegate.particles().stream().filter(p -> "kuva_spiral".equals(p.emitterId())).toList();
        }
        @Override public List<FxRibbonView> ribbons() {
            return delegate.ribbons().stream().filter(r -> "kuva_spiral".equals(r.emitterId())).toList();
        }
        @Override public List<FxBeamView> beams() { return List.of(); }
        @Override public Optional<FxBloomProfile> bloomProfile() { return delegate.bloomProfile(); }
        @Override public FxRuntimeStats stats() { return delegate.stats(); }
    }

    /** Dev-only empty-view control (no particles, ribbons or beams); real BER/model and world remain. */
    private record EmptyDiagnosticSnapshot(FxFrameSnapshot delegate) implements FxFrameSnapshot {
        @Override public FxWorldId worldId() { return delegate.worldId(); }
        @Override public long clientTick() { return delegate.clientTick(); }
        @Override public float partialTick() { return delegate.partialTick(); }
        @Override public long revision() { return delegate.revision(); }
        @Override public List<FxParticleView> particles() { return List.of(); }
        @Override public List<FxRibbonView> ribbons() { return List.of(); }
        @Override public List<FxBeamView> beams() { return List.of(); }
        @Override public Optional<FxBloomProfile> bloomProfile() { return delegate.bloomProfile(); }
        @Override public FxRuntimeStats stats() { return delegate.stats(); }
    }

    /** Dev-only read-only Riven center isolation: kuva_pillar/kuva_pillar_core + kuva_spiral body/trail only. */
    private record RivenPillarOnlyDiagnosticSnapshot(FxFrameSnapshot delegate) implements FxFrameSnapshot {
        @Override public FxWorldId worldId() { return delegate.worldId(); }
        @Override public long clientTick() { return delegate.clientTick(); }
        @Override public float partialTick() { return delegate.partialTick(); }
        @Override public long revision() { return delegate.revision(); }
        @Override public List<FxParticleView> particles() {
            return delegate.particles().stream().filter(p -> "kuva_spiral".equals(p.emitterId())).toList();
        }
        @Override public List<FxRibbonView> ribbons() {
            return delegate.ribbons().stream().filter(r -> "kuva_spiral".equals(r.emitterId())).toList();
        }
        @Override public List<FxBeamView> beams() {
            return delegate.beams().stream().filter(b -> b.emitterId().startsWith("kuva_pillar")).toList();
        }
        @Override public Optional<FxBloomProfile> bloomProfile() { return delegate.bloomProfile(); }
        @Override public FxRuntimeStats stats() { return delegate.stats(); }
    }

    /** Dev-only read-only isolation of the four corner beams (beam_0..3); particles, trails and pillar beams removed. */
    private record CornerBeamsOnlyDiagnosticSnapshot(FxFrameSnapshot delegate) implements FxFrameSnapshot {
        @Override public FxWorldId worldId() { return delegate.worldId(); }
        @Override public long clientTick() { return delegate.clientTick(); }
        @Override public float partialTick() { return delegate.partialTick(); }
        @Override public long revision() { return delegate.revision(); }
        @Override public List<FxParticleView> particles() { return List.of(); }
        @Override public List<FxRibbonView> ribbons() { return List.of(); }
        @Override public List<FxBeamView> beams() {
            return delegate.beams().stream().filter(b -> b.emitterId().startsWith("beam_")).toList();
        }
        @Override public Optional<FxBloomProfile> bloomProfile() { return delegate.bloomProfile(); }
        @Override public FxRuntimeStats stats() { return delegate.stats(); }
    }

    /** World-to-view matrix from the Camera look/up/left vectors and eye position (column-major). */
    private static float[] cameraViewMatrix(Camera camera) {
        Vector3f l = camera.getLeftVector();
        Vector3f u = camera.getUpVector();
        Vector3f f = camera.getLookVector();
        float rx = -l.x, ry = -l.y, rz = -l.z;
        float ux = u.x, uy = u.y, uz = u.z;
        float fx = f.x, fy = f.y, fz = f.z;
        float rl = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        float fl = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        if (rl > 1e-6f) { rx /= rl; ry /= rl; rz /= rl; }
        if (ul > 1e-6f) { ux /= ul; uy /= ul; uz /= ul; }
        if (fl > 1e-6f) { fx /= fl; fy /= fl; fz /= fl; }
        Vec3 cam = camera.getPosition();
        float cx = (float) cam.x, cy = (float) cam.y, cz = (float) cam.z;
        float[] m = new float[16];
        m[0] = rx; m[1] = ux; m[2] = -fx; m[3] = 0f;
        m[4] = ry; m[5] = uy; m[6] = -fy; m[7] = 0f;
        m[8] = rz; m[9] = uz; m[10] = -fz; m[11] = 0f;
        m[12] = -(rx * cx + ry * cy + rz * cz);
        m[13] = -(ux * cx + uy * cy + uz * cz);
        m[14] = fx * cx + fy * cy + fz * cz;
        m[15] = 1f;
        return m;
    }
}
