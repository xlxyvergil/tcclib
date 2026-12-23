package com.xlxyvergil.tcclib.fx.contract.shard.guipaint;

import com.xlxyvergil.tcclib.client.gui.paint.GuiColor;
import com.xlxyvergil.tcclib.client.gui.paint.GuiEasing;
import com.xlxyvergil.tcclib.client.gui.paint.GuiGradient;
import com.xlxyvergil.tcclib.client.gui.paint.GuiGradientDirection;
import com.xlxyvergil.tcclib.client.gui.paint.GuiPaint;
import com.xlxyvergil.tcclib.client.gui.paint.GuiRect;
import com.xlxyvergil.tcclib.fx.contract.GuiPaintService;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Objects;

/**
 * C4 {@code gui-paint} implementation: the two workbench screens' former LDLib/LDLib2 decoration
 * layer redrawn with stock {@link GuiGraphics} only (no third-party GUI types, textures or shaders).
 *
 * <p>Numerics are derived from the installed libraries' bytecode / a real-jar reflection oracle
 * (handoff {@code gui-paint-oracle/}):</p>
 * <ul>
 *   <li>{@code Eases.EaseQuadInOut.getInterpolation} (LDLib 1.0.52.a) and
 *       {@code Eases.QUAD_IN_OUT.interpolate} (LDLib2) are the same float expression, reproduced
 *       operation-for-operation in {@link #ease(GuiEasing, float)}; inputs are not re-clamped here,
 *       callers keep their existing {@code Mth.clamp}.</li>
 *   <li>{@code ColorUtils.blendColor}/{@code blendRGBColor} linearly interpolate straight RGBA
 *       channels in sRGB byte space with {@code start + t * (end - start)}; {@link #mix} keeps that
 *       raw float result and {@link #toArgb} packs channels with {@code (int)(c * 255)} truncation
 *       and an upper clamp, exactly like {@code ColorUtils.color(float,float,float,float)}.</li>
 *   <li>{@code ColorRectTexture}/{@code ColorBorderTexture}/{@code ColorRectAndBorderTexture} with
 *       radius 0 draw a solid inner rect and an <em>outside</em> 1px border through
 *       {@code DrawerHelper.drawSolidRect/drawBorder}. {@link #fillRect} and {@link #strokeRect}
 *       reproduce those integer footprints with {@code GuiGraphics.fill}.</li>
 *   <li>Vertical gradients use {@code GuiGraphics.fillGradient} (same top-to-bottom vertex colour
 *       order as {@code DrawerHelper.drawGradientRect(..., horizontal=false)}). Stock
 *       {@code fillGradient} has no horizontal variant, so left/right gradients are emitted as
 *       one-logical-pixel columns with the vertex interpolation sampled at each pixel centre.</li>
 * </ul>
 *
 * <p>The object is a per-screen, render-thread scratch adapter: call {@link #bind(GuiGraphics)}
 * with the {@code GuiGraphics} of the current frame before any drawing operation. Pure operations
 * ({@link #ease}, {@link #mix}, {@link #over}, {@link #argb}, {@link #toArgb}) never need a binding.
 * {@link #over} is straight-alpha Porter-Duff source-over in the same sRGB space (the port's
 * compositing helper; the shipped screens keep using native {@code GuiGraphics} alpha blending).</p>
 */
public final class VanillaGuiPaint implements GuiPaint, GuiPaintService {

    private GuiGraphics graphics;

    /** Binds this adapter to the current frame's vanilla {@code GuiGraphics}. */
    public VanillaGuiPaint bind(GuiGraphics graphics) {
        this.graphics = Objects.requireNonNull(graphics, "graphics");
        return this;
    }

    /** Drops the frame binding (no GL/Minecraft state is touched). */
    public void unbind() {
        this.graphics = null;
    }

    private GuiGraphics bound() {
        GuiGraphics g = this.graphics;
        if (g == null) {
            throw new IllegalStateException("VanillaGuiPaint is not bound to a GuiGraphics for this frame");
        }
        return g;
    }

    // ── colour conversion (oracle: LDLib ColorUtils.alpha/red/green/blue/color) ──

    /** Converts packed ARGB to raw channels in [0,1] (byte / 255f, identical to ColorUtils). */
    public static GuiColor argb(int argb) {
        return new GuiColor(
                ((argb >> 16) & 0xFF) / 255.0f,
                ((argb >> 8) & 0xFF) / 255.0f,
                (argb & 0xFF) / 255.0f,
                ((argb >>> 24) & 0xFF) / 255.0f);
    }

    /** Packs raw channels the way ColorUtils.color(float,float,float,float) does: truncation, upper clamp 255. */
    public static int toArgb(GuiColor color) {
        Objects.requireNonNull(color, "color");
        return (channel(color.alpha()) << 24) | (channel(color.red()) << 16)
                | (channel(color.green()) << 8) | channel(color.blue());
    }

    private static int channel(float value) {
        if (Float.isNaN(value) || value <= 0.0f) {
            return 0;
        }
        if (value >= 1.0f) {
            return 255;
        }
        int v = (int) (value * 255.0f);
        return Math.min(255, v);
    }

    private static float channelFloat(int value) {
        return value / 255.0f;
    }

    // ── pure numerics ──

    /** Exact LDLib / LDLib2 QUAD_IN_OUT float arithmetic (see oracle-extracted samples in tests). */
    public static float easeQuadInOut(float t) {
        float x = t / 0.5f;
        if (x < 1.0f) {
            return 0.5f * x * x;
        }
        float y = x - 1.0f;
        return -0.5f * (y * (y - 2.0f) - 1.0f);
    }

    /** Raw per-channel sRGB float lerp: {@code from + t * (to - from)} (Mth.lerp in ColorUtils.blendColor). */
    public static GuiColor mixRaw(GuiColor from, GuiColor to, float t) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        return new GuiColor(
                from.red() + t * (to.red() - from.red()),
                from.green() + t * (to.green() - from.green()),
                from.blue() + t * (to.blue() - from.blue()),
                from.alpha() + t * (to.alpha() - from.alpha()));
    }

    /** Straight-alpha Porter-Duff source-over in sRGB, returning an un-premultiplied GuiColor. */
    public static GuiColor overRaw(GuiColor destination, GuiColor source) {
        Objects.requireNonNull(destination, "destination");
        Objects.requireNonNull(source, "source");
        float sa = source.alpha();
        float da = destination.alpha();
        float dw = da * (1.0f - sa);
        float outA = sa + dw;
        if (outA <= 0.0f) {
            return new GuiColor(0.0f, 0.0f, 0.0f, 0.0f);
        }
        float inv = 1.0f / outA;
        return new GuiColor(
                (source.red() * sa + destination.red() * dw) * inv,
                (source.green() * sa + destination.green() * dw) * inv,
                (source.blue() * sa + destination.blue() * dw) * inv,
                outA);
    }

    @Override
    public float ease(GuiEasing easing, float t) {
        Objects.requireNonNull(easing, "easing");
        switch (easing) {
            case QUAD_IN_OUT:
                return easeQuadInOut(t);
            default:
                throw new IllegalArgumentException("Unsupported easing: " + easing);
        }
    }

    @Override
    public GuiColor mix(GuiColor from, GuiColor to, float t) {
        return mixRaw(from, to, t);
    }

    @Override
    public GuiColor over(GuiColor destination, GuiColor source) {
        return overRaw(destination, source);
    }

    // ── drawing: port methods (GuiColor) ──

    @Override
    public void fillRect(GuiRect rect, GuiColor color) {
        Objects.requireNonNull(rect, "rect");
        fillRect(rect, toArgb(Objects.requireNonNull(color, "color")));
    }

    @Override
    public void fillGradient(GuiRect rect, GuiGradient gradient) {
        Objects.requireNonNull(gradient, "gradient");
        fillGradient(rect, toArgb(gradient.from()), toArgb(gradient.to()), gradient.direction());
    }

    @Override
    public void strokeRect(GuiRect rect, float thickness, GuiColor color) {
        Objects.requireNonNull(rect, "rect");
        strokeRect(rect, thickness, toArgb(Objects.requireNonNull(color, "color")));
    }

    @Override
    public void fillOuterGlow(GuiRect core, float outwardSpread, GuiColor tint) {
        Objects.requireNonNull(core, "core");
        Objects.requireNonNull(tint, "tint");
        if (core.isEmpty() || outwardSpread <= 0.0f) {
            return;
        }
        // Two-layer outer glow of the screens' drawGlow: outer band at half tint alpha, inner band at full tint alpha.
        GuiColor outer = new GuiColor(tint.red(), tint.green(), tint.blue(), tint.alpha() * 0.5f);
        fillRect(expand(core, outwardSpread), outer);
        fillRect(expand(core, outwardSpread * 0.5f), tint);
    }

    // ── drawing: integer convenience overloads used by the two screens (no float round-trip on ARGB) ──

    /** Solid rect via {@code GuiGraphics.fill} with the packed ARGB passed through unchanged. */
    public void fillRect(GuiRect rect, int argb) {
        Objects.requireNonNull(rect, "rect");
        if (rect.isEmpty()) {
            return;
        }
        int x0 = pixels(rect.x());
        int y0 = pixels(rect.y());
        int x1 = pixels(rect.right());
        int y1 = pixels(rect.bottom());
        if (x1 <= x0 || y1 <= y0) {
            return;
        }
        bound().fill(x0, y0, x1, y1, argb);
    }

    /**
     * Two-endpoint linear gradient. Top-to-bottom maps directly onto stock
     * {@code GuiGraphics.fillGradient}; left/right directions draw one-pixel columns.
     */
    public void fillGradient(GuiRect rect, int fromArgb, int toArgb, GuiGradientDirection direction) {
        Objects.requireNonNull(rect, "rect");
        Objects.requireNonNull(direction, "direction");
        if (rect.isEmpty()) {
            return;
        }
        int x0 = pixels(rect.x());
        int y0 = pixels(rect.y());
        int x1 = pixels(rect.right());
        int y1 = pixels(rect.bottom());
        if (x1 <= x0 || y1 <= y0) {
            return;
        }
        GuiGraphics g = bound();
        switch (direction) {
            case TOP_TO_BOTTOM:
                g.fillGradient(x0, y0, x1, y1, fromArgb, toArgb);
                break;
            case BOTTOM_TO_TOP:
                g.fillGradient(x0, y0, x1, y1, toArgb, fromArgb);
                break;
            case LEFT_TO_RIGHT:
            case RIGHT_TO_LEFT: {
                int width = x1 - x0;
                for (int i = 0; i < width; i++) {
                    float t = (i + 0.5f) / width;
                    if (direction == GuiGradientDirection.RIGHT_TO_LEFT) {
                        t = 1.0f - t;
                    }
                    g.fill(x0 + i, y0, x0 + i + 1, y1, lerpArgb(fromArgb, toArgb, t));
                }
                break;
            }
            default:
                throw new IllegalArgumentException("Unsupported gradient direction: " + direction);
        }
    }

    /**
     * Outside border footprint of LDLib {@code DrawerHelper.drawBorder} / LDLib2
     * {@code ColorBorderTexture(border, colour)} with an integer pixel thickness.
     */
    public void strokeRect(GuiRect rect, float thickness, int argb) {
        Objects.requireNonNull(rect, "rect");
        if (!(thickness > 0.0f)) {
            throw new IllegalArgumentException("thickness must be > 0: " + thickness);
        }
        if (rect.isEmpty()) {
            return;
        }
        int x = pixels(rect.x());
        int y = pixels(rect.y());
        int w = pixels(rect.right()) - x;
        int h = pixels(rect.bottom()) - y;
        if (w <= 0 || h <= 0) {
            return;
        }
        int t = Math.max(1, Math.round(thickness));
        GuiGraphics g = bound();
        // Same disjoint strips as DrawerHelper.drawBorder: top/bottom include the corner squares.
        g.fill(x - t, y - t, x + w + t, y, argb);
        g.fill(x - t, y + h, x + w + t, y + h + t, argb);
        g.fill(x - t, y, x, y + h, argb);
        g.fill(x + w, y, x + w + t, y + h, argb);
    }

    /** The screens' former ColorRectAndBorderTexture(radius=0): solid fill then 1px outside border. */
    public void rectAndBorder(GuiRect rect, int fillArgb, int borderArgb) {
        fillRect(rect, fillArgb);
        strokeRect(rect, 1.0f, borderArgb);
    }

    /** Two-layer glow using integer ARGB values (outer alpha is passed separately to avoid float round-trips). */
    public void outerGlow(GuiRect core, int outerArgb, int innerArgb) {
        fillRect(expand(core, 2.0f), outerArgb);
        fillRect(expand(core, 1.0f), innerArgb);
    }

    private static GuiRect expand(GuiRect core, float spread) {
        return new GuiRect(core.x() - spread, core.y() - spread,
                core.width() + spread * 2.0f, core.height() + spread * 2.0f);
    }

    // ── raster helpers ──

    /** LDLib's float-to-int coordinate cast (f2i truncates toward zero); real call sites use integers. */
    private static int pixels(float coordinate) {
        return (int) coordinate;
    }

    /** Per-pixel-centre vertex interpolation for horizontal gradients (round-to-nearest like the GPU). */
    private static int lerpArgb(int fromArgb, int toArgb, float t) {
        int a = lerpChannel((fromArgb >>> 24) & 0xFF, (toArgb >>> 24) & 0xFF, t);
        int r = lerpChannel((fromArgb >> 16) & 0xFF, (toArgb >> 16) & 0xFF, t);
        int g = lerpChannel((fromArgb >> 8) & 0xFF, (toArgb >> 8) & 0xFF, t);
        int b = lerpChannel(fromArgb & 0xFF, toArgb & 0xFF, t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int lerpChannel(int from, int to, float t) {
        float a = channelFloat(from);
        float b = channelFloat(to);
        float v = a + t * (b - a);
        int out = Math.round(v * 255.0f);
        return Math.max(0, Math.min(255, out));
    }
}
