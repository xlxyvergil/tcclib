package com.xlxyvergil.tcclib.client.gui.paint;

/**
 * Raw RGBA color carrier for the GUI paint layer. Values are carried unchanged; conversion to
 * packed ARGB, per-channel rounding, clamping, alpha compositing and color-space interpolation are
 * responsibilities of the oracle-calibrated gui-paint implementation.
 */
public record GuiColor(float red, float green, float blue, float alpha) {
}
