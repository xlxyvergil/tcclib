package com.xlxyvergil.tcclib.client.gui.paint;

import java.util.Objects;

/**
 * Two-endpoint linear GUI gradient. It carries raw endpoint colors and direction only; stop
 * positions fixed at the rect edges, interpolation space, alpha handling and rounding are pinned
 * by the gui-paint oracle/pixel comparison, not assumed by this carrier.
 */
public record GuiGradient(GuiColor from, GuiColor to, GuiGradientDirection direction) {

    public GuiGradient {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(direction, "direction");
    }
}
