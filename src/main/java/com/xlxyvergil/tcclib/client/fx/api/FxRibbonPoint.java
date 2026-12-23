package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * One simulated history point of an attached trail, stored oldest to newest. width/color are the
 * final values for this point after the verified width/alpha/color rules. A temporary interpolated
 * render head is NOT stored here and never advances history.
 *
 * @param position sampled world position
 * @param width final ribbon width at this point in the unit named by the parent view
 * @param color final RGBA at this point (history snapshot or live particle tint already applied)
 * @param normalizedPosition 0 at oldest surviving point, 1 at newest persistent point
 * @param ageTicks simulated age of this history sample
 */
public record FxRibbonPoint(FxVec3 position, float width, FxColor color,
                            float normalizedPosition, float ageTicks) {

    public FxRibbonPoint {
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(color, "color");
    }
}
