package com.xlxyvergil.tcclib.client.fx;

import com.xlxyvergil.tcclib.fx.contract.shard.fxrender.FxRenderBackendImpl;
import com.xlxyvergil.tcclib.fx.contract.shard.fxworkbench.FxWorkbenchController;
import net.minecraft.world.level.Level;

/**
 * Thin development diagnostic view over the shared {@link FxClientRuntime}. It owns no backend, no tick
 * and no event registration: {@code controller} and {@code backend} are references to the single
 * shared workbench module controller and the single shared fx-render backend. The two field names
 * are kept for existing read-only diagnostics that reflect on them; they are never a
 * second engine. The static field {@code WorkbenchFxEffects.adapter} still exists only as the
 * lazy compatibility-initialisation latch for those diagnostics.
 */
final class WorkbenchFxClientAdapter {

    private final FxWorkbenchController controller;
    private final FxRenderBackendImpl backend;
    private final FxClientRuntime runtime;

    WorkbenchFxClientAdapter(FxClientRuntime runtime) {
        this.runtime = runtime;
        this.controller = runtime.workbenchController();
        this.backend = runtime.backend();
    }

    FxWorkbenchController controller() {
        return controller;
    }

    FxClientRuntime runtime() {
        return runtime;
    }

    void hostTick(Level level, long x, long y, long z, boolean riven, boolean converting, float spinDir, float gameTime) {
        runtime.hostTick(level, x, y, z, riven, converting, spinDir, gameTime);
    }
}
