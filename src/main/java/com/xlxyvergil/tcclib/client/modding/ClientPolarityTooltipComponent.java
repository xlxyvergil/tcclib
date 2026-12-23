package com.xlxyvergil.tcclib.client.modding;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

import java.util.Objects;

/**
 * {@link PolarityTooltipComponent} 的客户端渲染器（由 {@code RegisterClientTooltipComponentFactoriesEvent} 注册）。
 *
 * <p>布局：左侧亮色 tint 的 10×10 极性图标（{@link PolarityIconRenderer#renderBright} 按每张用户原图的
 * 原生尺寸整图缩放，绘制后在其 {@code finally} 中复位着色器颜色；这里再兜底复位一次），右侧隔 2px 画文案。
 * 行尺寸：宽 {@code 12 + font.width(text)}、高 {@code 10}，与普通 10px 文本行同高，不改变原有限宽/底部夹紧。</p>
 */
public final class ClientPolarityTooltipComponent implements ClientTooltipComponent {

    /** 图标边长＝行高（10×10，PLAN 9.5）。 */
    private static final int ROW_HEIGHT = PolarityIconRenderer.TOOLTIP_SIZE;
    /** 图标与右侧文案的间距。 */
    private static final int ICON_TEXT_GAP = 2;
    /** 文案相对行顶的垂直偏移：10px 行内居中 8px 字体。 */
    private static final int TEXT_Y_OFFSET = 1;
    /** 基础文字颜色（白色；文案里的原版 § 颜色码会按行内样式覆盖）。 */
    private static final int BASE_TEXT_COLOR = 0xFFFFFFFF;

    private final PolarityTooltipComponent component;

    public ClientPolarityTooltipComponent(PolarityTooltipComponent component) {
        this.component = Objects.requireNonNull(component, "component");
    }

    /** 对应的纯数据组件。 */
    public PolarityTooltipComponent component() {
        return this.component;
    }

    @Override
    public int getHeight() {
        return ROW_HEIGHT;
    }

    @Override
    public int getWidth(Font font) {
        int textWidth = font == null ? 0 : font.width(this.component.text());
        return ROW_HEIGHT + ICON_TEXT_GAP + textWidth;
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics guiGraphics) {
        if (font == null || guiGraphics == null) {
            return;
        }
        try {
            // 亮色 tint；PolarityIconRenderer 内部 try/finally 复位 setColor，外层 finally 再兜底一次。
            PolarityIconRenderer.renderBright(guiGraphics, this.component.polarity(), x, y, ROW_HEIGHT);
        } finally {
            guiGraphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
        // 与普通 tooltip 文本行一致的投影渲染；文字内的 § 颜色码由 Component 渲染管线处理。
        guiGraphics.drawString(font, this.component.text(), x + ROW_HEIGHT + ICON_TEXT_GAP, y + TEXT_Y_OFFSET,
                BASE_TEXT_COLOR, true);
    }
}
