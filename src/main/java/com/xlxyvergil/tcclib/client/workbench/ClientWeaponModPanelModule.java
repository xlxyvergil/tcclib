package com.xlxyvergil.tcclib.client.workbench;

import com.xlxyvergil.tcclib.weapon.api.WeaponModPanelModule;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 槽位面板模块的客户端子接口（纯客户端；专用服务端不会加载本接口）。
 *
 * <p>模块在 {@link WeaponModPanelModule} 的公共契约之外实现绘制/输入钩子。库只在「改装页」分派这些钩子，
 * 全部有默认空实现。只有被模块认领且本次布局生效的槽位：库会跳过默认槽框/物品绘制并使用模块给出的 Slot 坐标，
 * 模块应在 {@link #renderForeground} 自己画槽框、物品与附加信息（物品栈可读
 * {@code view.menu().installedMod(ordinal)}）。原生点击/拖拽仍由库的真实 {@code Slot} 走原版路径，
 * 模块只在需要消费点击（按钮、图标、模态弹层）时从鼠标钩子返回 {@code true}。</p>
 *
 * <p>调用顺序与时机：</p>
 * <ul>
 *   <li>{@link #renderForeground}：TAB_MOD 的 WIDGET_Z 手绘段内，未认领/默认槽位画完之后、最终 flush 之前，
 *       位于光标携带物（z=232）之下。</li>
 *   <li>{@link #renderTooltip}：库自己的悬停提示之后。</li>
 *   <li>{@link #renderOverlay}：最后调用，适合画弹层/模态遮罩（需要更高层级时自行 pushPose，例如 z=600）。</li>
 *   <li>鼠标/键盘钩子按模块优先级顺序派发，任一返回 {@code true} 即消费、库不再走原有处理也不再派发给后续模块。</li>
 *   <li>{@link #onTabChanged}/{@link #onScreenClosed}：生命周期通知（上下文里的 tab 已是新页）。</li>
 * </ul>
 *
 * <p>安全兜底：任一钩子抛 {@link RuntimeException} 会被吞掉并打到标准错误（当次绘制跳过/输入当未消费），
 * 不破坏商店默认路径。</p>
 */
public interface ClientWeaponModPanelModule extends WeaponModPanelModule {

    /** 前景/槽位绘制：改模块认领的槽位（槽框 + 物品 + 图标/角标等）与其他 HUD 都在这里画。 */
    default void renderForeground(GuiGraphics g, WeaponModPanelView view, int mouseX, int mouseY,
                                  float partialTick) {
    }

    /** 库的悬停提示画完之后调用：适合画本模块的非物品提示。 */
    default void renderTooltip(GuiGraphics g, WeaponModPanelView view, int mouseX, int mouseY) {
    }

    /** 最上层覆盖绘制：适合模态弹层/遮罩。 */
    default void renderOverlay(GuiGraphics g, WeaponModPanelView view, int mouseX, int mouseY,
                               float partialTick) {
    }

    /** 鼠标按下（改装页）；返回 {@code true} 消费。 */
    default boolean mouseClicked(double mouseX, double mouseY, int button, WeaponModPanelView view) {
        return false;
    }

    /** 鼠标松开（改装页）；返回 {@code true} 消费。 */
    default boolean mouseReleased(double mouseX, double mouseY, int button, WeaponModPanelView view) {
        return false;
    }

    /** 滚轮（改装页）；返回 {@code true} 消费。 */
    default boolean mouseScrolled(double mouseX, double mouseY, double scrollY, WeaponModPanelView view) {
        return false;
    }

    /**
     * 是否正处于模态输入状态（例如打开了弹层/遮罩，需要接收面板任意位置的点击、滚轮与松开）。
     * 库对鼠标类钩子的默认派发条件是「指针落在该模块滚动后的可见区域内」；返回 {@code true} 时不受此限制，
     * 即使指针在模块可见区域之外也会派发，用于点弹层外关闭等交互。默认 {@code false}。
     */
    default boolean isModalActive(WeaponModPanelView view) {
        return false;
    }

    /** 键盘按下（改装页）；返回 {@code true} 消费。 */
    default boolean keyPressed(int keyCode, int scanCode, int modifiers, WeaponModPanelView view) {
        return false;
    }

    /** 页签切换完成、槽位已重排之后调用。 */
    default void onTabChanged(int oldTab, int newTab, WeaponModPanelView view) {
    }

    /** 界面关闭时调用（在库执行原版关闭逻辑之前）。 */
    default void onScreenClosed(WeaponModPanelView view) {
    }
}
