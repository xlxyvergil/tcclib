package com.xlxyvergil.xlvlib.client.modding;

import com.xlxyvergil.xlvlib.modding.ModdingPolarity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

/**
 * 物品 tooltip 中的「极性图标 + 极性名」行（纯数据组件；渲染由客户端 {@link ClientPolarityTooltipComponent} 负责）。
 *
 * <p>由 {@code WeaponModTooltipHandler} 在 {@code RenderTooltipEvent.GatherComponents} 中把 XLCC 合法元数据卡的
 * 极性文本行替换为本组件（至多一次）。{@code text} 是已本地化的完整一行（可含原版 {@code §} 颜色码，
 * 与普通文本行同一份字符串），图标使用亮色 tint、按用户原图原生尺寸整图缩放到 10×10。</p>
 *
 * @param polarity 要显示的极性（通常为卡元数据的极性；有效极性绘制真实图标，{@code none} 退化为空标记）
 * @param text     要显示在图标右侧的文案（已本地化，例如「极性：Madurai」）
 */
public record PolarityTooltipComponent(ModdingPolarity polarity, Component text) implements TooltipComponent {

    public PolarityTooltipComponent {
        if (polarity == null) {
            throw new IllegalArgumentException("polarity 不能为空");
        }
        if (text == null) {
            throw new IllegalArgumentException("text 不能为空");
        }
    }
}
