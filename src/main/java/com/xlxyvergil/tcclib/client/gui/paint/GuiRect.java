package com.xlxyvergil.tcclib.client.gui.paint;

/**
 * Axis-aligned GUI rectangle in GUI-scaled logical pixels. Origin is the top-left of the GUI
 * coordinate space; x/y is the top-left corner, width/height extend right/down. Values are exact
 * floats with no implicit rounding or pixel snapping. right()/bottom() are exclusive edges.
 */
public record GuiRect(float x, float y, float width, float height) {

    public float right() {
        return x + width;
    }

    public float bottom() {
        return y + height;
    }

    public boolean isEmpty() {
        return width <= 0.0f || height <= 0.0f;
    }
}
