package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Immutable RGBA channels exactly as authored/observed. No implicit normalization, clamping,
 * premultiplication, channel swizzle or 8-bit rounding is performed by this carrier.
 */
public record FxColor(float red, float green, float blue, float alpha) {
}
