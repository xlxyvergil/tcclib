package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Raw alpha-plane control point of a gradient at its own position. Alpha stops are independent of
 * RGB stops; the list preserves authored order and duplicate positions without deduplication.
 */
public record FxAlphaStop(float position, float alpha) {
}
