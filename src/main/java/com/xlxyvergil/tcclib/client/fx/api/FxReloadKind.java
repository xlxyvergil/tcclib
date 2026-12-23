package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Self-owned runtime reload scopes. Reload never reads external Photon .fx/.fxproj files or
 * user game-directory packs. ASSET_CACHES invalidates texture/shader/material caches while keeping
 * simulation and definition identity; RUNTIME_AND_BUILTINS resets active instances/runtime caches
 * and rebuilds built-in definitions (the /xlvb fx reload meaning, with its int return documented
 * by the facade); ALL performs both. GPU objects are only touched on the render thread.
 */
public enum FxReloadKind {
    ASSET_CACHES,
    RUNTIME_AND_BUILTINS,
    ALL
}
