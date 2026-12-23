package com.xlxyvergil.tcclib.client.gui.paint;

/**
 * Numerical easing families required by the two migrated screens. QUAD_IN_OUT is evaluated by
 * GuiPaint.ease() against the original library profile; hover animation timing itself remains the
 * screens' existing wall-clock/hoverAnim logic and is never replaced by per-frame accumulation.
 */
public enum GuiEasing {
    QUAD_IN_OUT
}
