package com.xlxyvergil.xlvlib.client.modding;

import com.xlxyvergil.xlvlib.modding.ModdingPolarity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

/**
 * 物品 tooltip 中的「极性标签 + 极性图标」行（纯数据组件；渲染由客户端 {@link ClientPolarityTooltipComponent} 负责）。
 *
 * <p>由 {@code ModdingItemTooltipHandler} 在 {@code RenderTooltipEvent.GatherComponents} 中把 合法元数据卡的
 * 极性文本行替换为本组件（至多一次）。{@code label} 是已本地化的标签文案（可含原版 {@code §} 颜色码，例如
 * 「§7极性：」），极性名不再以文字重复，改由标签右侧的图标表达；图标使用亮色 tint、按用户原图原生尺寸整图缩放到 10×10。</p>
 *
 * @param polarity 要显示的极性（通常为卡元数据的极性；有效极性绘制真实图标，{@code none} 退化为空标记）
 * @param label    要显示在图标左侧的标签文案（已本地化，例如「§7极性：」）
 */
public record PolarityTooltipComponent(ModdingPolarity polarity, Component label) implements TooltipComponent {

    public PolarityTooltipComponent {
        if (polarity == null) {
            throw new IllegalArgumentException("polarity 不能为空");
        }
        if (label == null) {
            throw new IllegalArgumentException("label 不能为空");
        }
    }
}
