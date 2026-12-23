package com.xlxyvergil.tcclib.client.modding;

import com.xlxyvergil.tcclib.modding.ModdingPolarity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.Map;

/**
 * 极性图标绘制器（PLAN 9.2 / 9.4 / 9.5）。
 *
 * <p>直接引用用户提供的 {@code assets/tcclib/textures/gui/polarity/*.png} 白色透明原图，只读、绝不重存/
 * 改名/覆盖。每张图按自己的<b>原生尺寸</b>整图缩放绘制到目标正方形：实测 PNG 头为
 * Madurai/Naramon/Unairu/Vazarin/Zenurik = 50×50，Umbra = 64×64（RGBA/灰度+alpha/索引色各有不同，
 * 全部交给原版纹理管线处理）。因此 Umbra 的 64×64 图仍按整张图等比缩到 10×10/12×12，不裁切、不假定 256。</p>
 *
 * <p>绘制流程严格为：{@code g.setColor(r,g,b,a)} → {@code g.blit(...)} → {@code finally g.setColor(1,1,1,1)}，
 * 即使绘制抛异常也会恢复着色器颜色，后续 GUI 不会被染色。</p>
 */
public final class PolarityIconRenderer {

    /** HUD 极性格边长（10×10，位于槽位上方）。 */
    public static final int GUI_SIZE = 10;
    /** 物品 tooltip 极性格/亮色图标边长（10×10）。 */
    public static final int TOOLTIP_SIZE = 10;
    /** 极性选择弹层选项图标边长（12×12）。 */
    public static final int CHOOSER_SIZE = 12;

    /** 空槽短横尺寸（在目标正方形内居中）。 */
    public static final int EMPTY_MARK_WIDTH = 6;
    public static final int EMPTY_MARK_HEIGHT = 2;

    private static final String NAMESPACE = "tcclib";
    private static final String TEXTURE_DIR = "textures/gui/polarity/";

    /**
     * 一张用户贴图的只读描述。
     *
     * @param location 原图资源位置（不复制、不改名）
     * @param width    原图真实宽度（来自 PNG IHDR）
     * @param height   原图真实高度（来自 PNG IHDR）
     */
    private record IconTexture(ResourceLocation location, int width, int height) {
    }

    private static final Map<ModdingPolarity, IconTexture> TEXTURES = createTextures();

    private PolarityIconRenderer() {
    }

    private static Map<ModdingPolarity, IconTexture> createTextures() {
        Map<ModdingPolarity, IconTexture> map = new EnumMap<>(ModdingPolarity.class);
        // 原生尺寸实测：五张 50×50；Umbra 64×64（palette 索引色）。不写死 256，也不按 50 裁切 Umbra。
        map.put(ModdingPolarity.MADURAI, new IconTexture(texture("madurai"), 50, 50));
        map.put(ModdingPolarity.VAZARIN, new IconTexture(texture("vazarin"), 50, 50));
        map.put(ModdingPolarity.NARAMON, new IconTexture(texture("naramon"), 50, 50));
        map.put(ModdingPolarity.ZENURIK, new IconTexture(texture("zenurik"), 50, 50));
        map.put(ModdingPolarity.UNAIRU, new IconTexture(texture("unairu"), 50, 50));
        map.put(ModdingPolarity.UMBRA, new IconTexture(texture("umbra"), 64, 64));
        return map;
    }

    private static ResourceLocation texture(String id) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, TEXTURE_DIR + id + ".png");
    }

    /**
     * 按 GUI 暗色 tint 绘制一个极性格（{@value #GUI_SIZE}×{@value #GUI_SIZE}）。
     * {@code null}/{@link ModdingPolarity#NONE} 不加载纹理，改画空槽灰色短横。
     */
    public static void renderGui(GuiGraphics g, @Nullable ModdingPolarity polarity, int x, int y) {
        ModdingPolarity p = polarity == null ? ModdingPolarity.NONE : polarity;
        if (p.isNone()) {
            renderEmptyMarker(g, x, y, GUI_SIZE, ModdingPalette.EMPTY_MARKER);
            return;
        }
        renderTinted(g, p, x, y, GUI_SIZE, ModdingPalette.guiTint(p));
    }

    /**
     * 按亮色 tint 绘制（深色物品 tooltip 用 {@value #TOOLTIP_SIZE}，极性选择弹层选项用 {@value #CHOOSER_SIZE}）。
     * {@code null}/{@link ModdingPolarity#NONE} 画空标记（弹层没有 none 选项，正常不会走到）。
     */
    public static void renderBright(GuiGraphics g, @Nullable ModdingPolarity polarity, int x, int y, int size) {
        ModdingPolarity p = polarity == null ? ModdingPolarity.NONE : polarity;
        if (p.isNone()) {
            renderEmptyMarker(g, x, y, size, ModdingPalette.EMPTY_MARKER);
            return;
        }
        renderTinted(g, p, x, y, size, ModdingPalette.brightTint(p));
    }

    /**
     * 用指定 ARGB tint 把整张原图缩放绘制到 {@code size×size}。{@code NONE}/未知极性不绘制任何东西
     * （空标记由 {@link #renderEmptyMarker} 或 {@link #renderGui}/{@link #renderBright} 负责）。
     * tint 在 {@code finally} 中无条件复位为 {@code (1,1,1,1)}。
     */
    public static void renderTinted(GuiGraphics g, @Nullable ModdingPolarity polarity, int x, int y,
                                    int size, int argb) {
        if (g == null || polarity == null || polarity.isNone() || size <= 0) {
            return;
        }
        IconTexture icon = TEXTURES.get(polarity);
        if (icon == null) {
            return;
        }
        float alpha = ((argb >>> 24) & 0xFF) / 255.0F;
        float red = ((argb >>> 16) & 0xFF) / 255.0F;
        float green = ((argb >>> 8) & 0xFF) / 255.0F;
        float blue = (argb & 0xFF) / 255.0F;
        try {
            g.setColor(red, green, blue, alpha);
            // 整张原图（uWidth/vHeight = 原生宽高，纹理尺寸 = 原生尺寸）缩放到 size×size。
            g.blit(icon.location(), x, y, size, size, 0.0F, 0.0F,
                    icon.width(), icon.height(), icon.width(), icon.height());
        } finally {
            g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    /**
     * 在 {@code size×size} 区域正中央画 {@value #EMPTY_MARK_WIDTH}×{@value #EMPTY_MARK_HEIGHT} 的实心短横，
     * 不加载任何纹理、不改着色器颜色。
     */
    public static void renderEmptyMarker(GuiGraphics g, int x, int y, int size, int argb) {
        if (g == null || size <= 0) {
            return;
        }
        int width = Math.min(EMPTY_MARK_WIDTH, size);
        int height = Math.min(EMPTY_MARK_HEIGHT, size);
        int left = x + (size - width) / 2;
        int top = y + (size - height) / 2;
        g.fill(left, top, left + width, top + height, argb);
    }

    /** 返回某极性的原生纹理宽高（数组 {@code [width, height]}）；空极性返回 {@code null}。 */
    @Nullable
    public static int[] nativeSize(@Nullable ModdingPolarity polarity) {
        if (polarity == null) {
            return null;
        }
        IconTexture icon = TEXTURES.get(polarity);
        return icon == null ? null : new int[]{icon.width(), icon.height()};
    }
}
