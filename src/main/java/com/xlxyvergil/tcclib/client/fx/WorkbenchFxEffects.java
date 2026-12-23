package com.xlxyvergil.tcclib.client.fx;

import com.xlxyvergil.tcclib.client.fx.api.FxStopMode;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Unified workbench FX facade used by {@code LibFxTickers}.
 *
 * <p>Since 0.4.0 this is the only path: every call is served by the workbench controller injected
 * into the client-wide shared {@link FxClientRuntime} (one engine, one world identity, one event
 * dispatch, one render backend and one per-frame Bloom submission for every module). There is no
 * external VFX backend and no mode switch. The {@code candidateSelected()} compatibility query is
 * kept only so existing diagnostics compile; it always reports {@code true}.</p>
 */
public final class WorkbenchFxEffects {

    /** Former dev switch name; retained only as a diagnostic constant. It no longer selects anything. */
    public static final String MODE_PROPERTY = "tcclib.fxWorkbench.mode";

    /** Compatibility lazy latch and diagnostic view; holds references owned by the shared runtime. */
    private static WorkbenchFxClientAdapter adapter;

    private WorkbenchFxEffects() {
    }

    /** The self-owned chain is always selected now; kept for existing diagnostic callers. */
    public static boolean candidateSelected() {
        return true;
    }

    /** Horizontal 64 block visibility range, identical to the original binding. */
    public static boolean inRenderRange(BlockPos pos) {
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double dx = pos.getX() + 0.5 - cam.x;
        double dz = pos.getZ() + 0.5 - cam.z;
        return dx * dx + dz * dz <= 64.0 * 64.0;
    }

    public static void clientTick(Level level, BlockPos pos, boolean riven, boolean converting, float spinDir) {
        if (!inRenderRange(pos)) {
            stopAll(pos);
            return;
        }
        adapter().hostTick(level, pos.getX(), pos.getY(), pos.getZ(), riven, converting, spinDir, level.getGameTime());
    }

    public static void stopConverting(BlockPos pos) {
        if (adapter != null) adapter.controller().stopConverting(pos.getX(), pos.getY(), pos.getZ());
    }

    public static void stopAll(BlockPos pos) {
        if (adapter != null) adapter.controller().stopHost(pos.getX(), pos.getY(), pos.getZ(), FxStopMode.HARD_DISCARD);
    }

    /**
     * Workbench-local definition rebuild: only workbench hosts/definitions are swapped inside the
     * shared service; other modules (altar later) keep their definitions and live instances.
     */
    public static boolean reloadDefinitions() {
        return adapter != null && adapter.controller().reloadDefinitions();
    }

    private static WorkbenchFxClientAdapter adapter() {
        FxClientRuntime runtime = FxClientRuntime.shared();
        if (adapter == null || adapter.runtime() != runtime) adapter = new WorkbenchFxClientAdapter(runtime);
        return adapter;
    }

    /** Clears the lazy diagnostic latch when its shared runtime is explicitly closed. */
    static void onRuntimeClosed(FxClientRuntime runtime) {
        if (adapter != null && adapter.runtime() == runtime) adapter = null;
    }
}
