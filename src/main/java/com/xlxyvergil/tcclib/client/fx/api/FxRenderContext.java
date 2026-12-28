package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Neutral per-frame render context: engine adapters supply the matrices/camera/target size here.
 * No Minecraft/OpenGL type crosses this boundary; fx-render maps it to version-specific APIs.
 */
public record FxRenderContext(long frameId, long clientTick, float partialTick, FxMat4 modelView,
                              FxMat4 projection, FxVec3 cameraPosition, int framebufferWidth,
                              int framebufferHeight, FxVec3 vertexOrigin) {

    /** Original callers supply a full world-to-view matrix and do not rebase vertices. */
    public FxRenderContext(long frameId, long clientTick, float partialTick, FxMat4 modelView,
                           FxMat4 projection, FxVec3 cameraPosition, int framebufferWidth, int framebufferHeight) {
        this(frameId, clientTick, partialTick, modelView, projection, cameraPosition,
                framebufferWidth, framebufferHeight, new FxVec3(0f, 0f, 0f));
    }

    public FxRenderContext {
        Objects.requireNonNull(vertexOrigin, "vertexOrigin");
        Objects.requireNonNull(modelView, "modelView");
        Objects.requireNonNull(projection, "projection");
        Objects.requireNonNull(cameraPosition, "cameraPosition");
    }
}
