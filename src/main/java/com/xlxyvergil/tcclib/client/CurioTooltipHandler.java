package com.xlxyvergil.tcclib.client;

import java.util.List;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.items.BaseCurioItem;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * 本库饰品 tooltip 的事件入口：把 {@link LibClientTooltip}（行为）、{@link TooltipBuilder}
 * （渲染）与 Forge 的 tooltip 事件串起来。
 *
 * <p>由旧工程的 {@code CurioFusionTooltipHandler} 移植而来。旧实现里「融合等级 / 稀有度」来自
 * 内容模组的数据（{@code FusionData}），本库不感知，改由内容模组通过
 * {@link LibClientTooltip#registerExtension} 或 {@link TooltipBuilder#rarity} 提供。</p>
 *
 * <h2>为什么服务端不会炸</h2>
 * <p>{@code @EventBusSubscriber(value = Dist.CLIENT, ...)} 由 Forge 在类扫描阶段按
 * {@code ModFileScanData} 里的 dist 标记过滤：专用服务端不会加载本类，也就不存在引用
 * {@code net.minecraft.client.*} 的 {@code NoClassDefFoundError}。</p>
 */
@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(value = Dist.CLIENT, modid = Tcclib.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class CurioTooltipHandler {

    /**
     * 本库饰品 tooltip 的宽度上限（像素）。取 160 与旧实现一致：其语言行宽度 p50=99、
     * p75=144、p80=159、p90=195，160 能让约 80% 的效果行不折行。
     */
    public static final int MAX_TOOLTIP_WIDTH = 160;

    /** 屏幕底部为其它模组的固定 UI（如 JEI 右下角面板）预留的高度，避免 tooltip 伸进去被盖住。 */
    private static final int RESERVED_BOTTOM = 64;

    private CurioTooltipHandler() {}

    /**
     * 主体：限制行插在物品名下方（index 1，旧行为），随后依次追加绑定提示与内容模组扩展行。
     */
    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || !(stack.getItem() instanceof BaseCurioItem)) {
            return;
        }
        List<Component> tooltip = event.getToolTip();

        // 1) 武器类型限制行：插在 index 1（旧实现如此，避免被属性行淹掉）
        List<Component> restrictions = LibClientTooltip.restrictionLines(stack);
        if (!restrictions.isEmpty()) {
            tooltip.addAll(Math.min(1, tooltip.size()), restrictions);
        }

        // 2) 已绑定提示（IBindable 驱动，不再 instanceof 具体绑定物品类）
        LibClientTooltip.appendBindHint(stack, tooltip);

        // 3) 内容模组扩展行
        TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
        LibClientTooltip.extraLines(stack, builder);
        builder.done();

        // 4) 摘掉 Curios 给「空属性段」画的段标题
        removeDanglingCurioModifierHeader(tooltip);
    }

    /**
     * 本库知道的饰品槽位 id；Curios 给每个槽位都定义了 {@code curios.modifiers.<id>} 段标题。
     *
     * <p>{@code tcc_tdk} 是 xlvb（神之键）的槽位，和本库共用，所以也列进来。</p>
     */
    private static final String[] CURIO_SLOTS = {"tcc_slot", "tcc_tdk", "tcc_3rd", "tcc_kb"};

    /**
     * 摘掉槽位属性段标题（{@code curios.modifiers.<槽位>}）。
     *
     * <p><b>无条件移除</b>：内容模组有自己的属性显示，Curios 的段标题一律不要 ——
     * 段为空时它只是一条光秃秃的标题（Curios 9.5.x 连空段都画），段有内容时它又和
     * 内容模组自己的属性行重复；而且槽位 lang 由各模组各自维护，删掉标题后还可能退化成
     * 原始 key（{@code curios.modifiers.tcc_tdk} 这种），比不显示更糟。</p>
     *
     * <p>段下面的 {@code AttributeModifier} 行保留：那是真实生效的原版属性，与标题无关。</p>
     */
    private static void removeDanglingCurioModifierHeader(List<Component> tooltip) {
        for (int i = tooltip.size() - 1; i >= 0; i--) {
            String text = tooltip.get(i).getString();
            for (String slot : CURIO_SLOTS) {
                if (text.equals(Component.translatable("curios.modifiers." + slot).getString())) {
                    tooltip.remove(i);
                    break;
                }
            }
        }
    }

    /** 限宽：本库饰品 tooltip 宽度压到 {@link #MAX_TOOLTIP_WIDTH} 以内，避免宽屏下伸进其它 mod UI。 */
    @SubscribeEvent
    public static void onGatherComponents(RenderTooltipEvent.GatherComponents event) {
        if (!(event.getItemStack().getItem() instanceof BaseCurioItem)) {
            return;
        }
        int max = event.getMaxWidth();
        if (max < 0 || max > MAX_TOOLTIP_WIDTH) {
            event.setMaxWidth(MAX_TOOLTIP_WIDTH);
        }
    }

    /**
     * 夹紧：把 tooltip 往上夹，底边不进入屏幕底部的预留区域（JEI 等固定 UI 所在处）。
     * <p>原版 {@code DefaultTooltipPositioner} 的最终 y 是「锚点 y - 12」，只在超出屏幕时才夹到
     * {@code screenHeight - height - 6}，所以这里提前把锚点降低，让最终位置落在预留区之上。</p>
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onTooltipPre(RenderTooltipEvent.Pre event) {
        if (!(event.getItemStack().getItem() instanceof BaseCurioItem)) {
            return;
        }
        Font font = event.getFont();
        int height = 8; // 上下内边距
        for (ClientTooltipComponent component : event.getComponents()) {
            height += component.getHeight();
        }
        int screenHeight = event.getScreenHeight();
        int desiredY = Math.max(4, screenHeight - RESERVED_BOTTOM - height);
        int maxAnchorY = desiredY + 12;
        if (event.getY() > maxAnchorY) {
            event.setY(maxAnchorY);
        }
    }
}
