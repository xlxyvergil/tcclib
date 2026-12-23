package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Neutral per-frame render context: engine adapters supply the matrices/camera/target size here.
 * No Minecraft/OpenGL type crosses this boundary; fx-render maps it to version-specific APIs.
 */
public record FxRenderContext(long frameId, long clientTick, float partialTick, FxMat4 modelView,
                              FxMat4 projection, FxVec3 cameraPosition, int framebufferWidth,
                              int framebufferHeight) {

    public FxRenderContext {
        Objects.requireNonNull(modelView, "modelView");
        Objects.requireNonNull(projection, "projection");
        Objects.requireNonNull(cameraPosition, "cameraPosition");
    }
}
