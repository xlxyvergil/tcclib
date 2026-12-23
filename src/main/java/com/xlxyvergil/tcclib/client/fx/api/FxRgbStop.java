package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Raw RGB-plane control point of a gradient. the runtime's GradientColor keeps RGB and alpha control
 * points in independent planes, so this stop deliberately has NO alpha component. Values and the
 * position are carried exactly as authored/exported in the owning plane; no sort, merge or delta is
 * applied here. Duplicate positions and their authored order are preserved by the enclosing list.
 */
public record FxRgbStop(float position, float red, float green, float blue) {
}
