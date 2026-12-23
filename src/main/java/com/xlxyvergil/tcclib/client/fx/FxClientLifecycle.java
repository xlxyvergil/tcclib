package com.xlxyvergil.tcclib.client.fx;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.eventbus.api.IEventBus;

import java.util.Objects;

/**
 * Client-only lifecycle wiring for the shared {@link FxClientRuntime} (Forge 1.20.1).
 *
 * <p>This is an ordinary class; {@code Tcclib} calls {@link #install(IEventBus)} from its
 * constructor only when {@code FMLEnvironment.dist == Dist.CLIENT}, so a dedicated server never
 * loads it. Registration happens once per process (idempotent).</p>
 *
 * <ul>
 *   <li>Mod bus {@link RegisterClientReloadListenersEvent}: adds one stateless
 *       {@link ResourceManagerReloadListener}. Vanilla's {@code ResourceManagerReloadListener}
 *       runs {@code onResourceManagerReload} on {@code gameExecutor}, which
 *       {@code Minecraft.reloadResourcePacks()} supplies as the Minecraft client/render thread
 *       (the same pipeline as F3+T and the resource-pack screen). The callback only calls
 *       {@link FxClientRuntime#reloadSharedIfOpen()}: startup reloads and reloads without FX are
 *       no-ops and never create a runtime.</li>
 *   <li>Game bus {@link GameShuttingDownEvent}: posted by {@code Minecraft.stop()} on the render
 *       thread while the GL context is still current (window close / normal client stop).</li>
 *   <li>Game bus {@link ClientPlayerNetworkEvent.LoggingOut}: posted by {@code Minecraft.clearLevel}
 *       on the client thread when leaving a world or when the client shuts down.</li>
 * </ul>
 *
 * <p>Leak/shutdown safety: the registered callbacks are static method references or a small
 * listener holding only a static-method {@link Runnable}; none captures a runtime, world, module
 * or GL object. Closing is idempotent and exceptions are logged and contained so the FX cleanup
 * can never abort resource reload, disconnect or the other client shutdown listeners.</p>
 */
public final class FxClientLifecycle {

    /** Stable name of the client reload listener registered exactly once. */
    public static final String RELOAD_LISTENER_NAME = Tcclib.MODID + ":fx_client_runtime_lifecycle";

    private static boolean installed;

    private FxClientLifecycle() {
    }

    /**
     * Registers the client FX lifecycle callbacks on the mod bus (reload listener registration)
     * and on Forge's game bus (shutdown/disconnect cleanup). Safe to call again; only the first
     * call registers anything. Must only be called on the client distribution.
     */
    public static synchronized void install(IEventBus modBus) {
        install(modBus, MinecraftForge.EVENT_BUS, FxClientRuntime::reloadSharedIfOpen, FxClientRuntime::closeSharedIfOpen);
    }

    /** Test seam: same wiring against explicit buses/actions; returns false when already installed. */
    static synchronized boolean install(IEventBus modBus, IEventBus gameBus, Runnable reloadIfOpen, Runnable closeIfOpen) {
        Objects.requireNonNull(modBus, "modBus");
        Objects.requireNonNull(gameBus, "gameBus");
        Objects.requireNonNull(reloadIfOpen, "reloadIfOpen");
        Objects.requireNonNull(closeIfOpen, "closeIfOpen");
        if (installed) return false;
        installed = true;
        modBus.addListener((RegisterClientReloadListenersEvent event) -> event.registerReloadListener(new ReloadListener(reloadIfOpen)));
        gameBus.addListener((GameShuttingDownEvent event) -> closeSafely("GameShuttingDownEvent", closeIfOpen));
        gameBus.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> closeSafely("ClientPlayerNetworkEvent.LoggingOut", closeIfOpen));
        return true;
    }

    static boolean isInstalled() {
        return installed;
    }

    private static void closeSafely(String source, Runnable closeIfOpen) {
        try {
            closeIfOpen.run();
        } catch (Throwable t) {
            Tcclib.LOGGER.error("tcclib: client FX cleanup after {} failed; continuing the remaining client flow", source, t);
        }
    }

    /** Stateless reload callback; holds no runtime reference, so the resource manager cannot leak FX state. */
    static final class ReloadListener implements ResourceManagerReloadListener {

        private final Runnable reloadIfOpen;

        ReloadListener(Runnable reloadIfOpen) {
            this.reloadIfOpen = Objects.requireNonNull(reloadIfOpen, "reloadIfOpen");
        }

        @Override
        public void onResourceManagerReload(ResourceManager resourceManager) {
            try {
                reloadIfOpen.run();
            } catch (Throwable t) {
                Tcclib.LOGGER.error("tcclib: client FX cleanup during resource reload failed; reload continues", t);
            }
        }

        @Override
        public String getName() {
            return RELOAD_LISTENER_NAME;
        }
    }
}
