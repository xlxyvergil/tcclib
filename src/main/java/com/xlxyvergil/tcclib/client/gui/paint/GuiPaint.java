package com.xlxyvergil.tcclib.client.gui.paint;

/**
 * GUI decoration paint layer for the workbench screens. It deliberately has no Minecraft,
 * GuiGraphics, GL or legacy GUI library types in its signature: the version-specific gui-paint
 * implementation adapts these operations to the GuiGraphics/framebuffer, while the screens keep
 * all layout, widgets, hit tests, menus, item rendering and z-order policy.
 *
 * <p>Geometry uses GuiRect's logical pixel semantics. Colors are raw GuiColor values; alpha
 * compositing, interpolation space, rounding and border/glow pixel footprints must match the
 * profile's pixel behavior. Draw calls are ordered by the caller exactly where the decoration is
 * drawn; the layer does not introduce a deferred overlay queue or frame-accumulated timers.
 */
public interface GuiPaint {

    /** Fills the full rectangle with a solid RGBA color (including translucent colors). */
    void fillRect(GuiRect rect, GuiColor color);

    /** Fills the rectangle with a two-endpoint linear gradient along the given direction. */
    void fillGradient(GuiRect rect, GuiGradient gradient);

    /**
     * Draws a 1px-equivalent border around the rectangle's outer footprint using the verified
     * coordinate/alpha semantics. The thickness argument is in logical pixels and must be > 0.
     */
    void strokeRect(GuiRect rect, float thickness, GuiColor color);

    /**
     * Draws the semi-transparent outer glow used around panels/buttons. {@code outwardSpread} is in
     * logical pixels outside the core rect; the falloff/footprint is implemented by the paint backend.
     */
    void fillOuterGlow(GuiRect core, float outwardSpread, GuiColor tint);

    /** Numerical easing used for hoverAnim color blending; evaluated for t in [0,1] per the active profile. */
    float ease(GuiEasing easing, float t);

    /** Blends two raw colors by a hover/easing factor using the profile's interpolation semantics. */
    GuiColor mix(GuiColor from, GuiColor to, float t);

    /** Composites source over destination with the original library's alpha semantics. */
    GuiColor over(GuiColor destination, GuiColor source);
}
