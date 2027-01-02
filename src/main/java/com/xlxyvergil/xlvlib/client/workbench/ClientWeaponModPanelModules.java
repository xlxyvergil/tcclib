package com.xlxyvergil.xlvlib.client.workbench;

import com.xlxyvergil.xlvlib.weapon.api.WeaponModPanelModule;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModPanelModules;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/**
 * {@link ClientWeaponModPanelModule} 钩子的客户端派发器（纯客户端；库内部使用）。
 *
 * <p>按 {@link WeaponModPanelModules#registered()} 的顺序（唯一序号升序）派发给实现了
 * 客户端子接口的模块。没有客户端模块时所有方法立即返回；任一钩子抛出 {@link RuntimeException} 被吞掉并记日志，
 * 当次绘制跳过/输入当未消费。鼠标与键盘布尔钩子在任一模块返回 {@code true} 时立即短路（已消费）。</p>
 */
public final class ClientWeaponModPanelModules {

    private ClientWeaponModPanelModules() {
    }

    /** 当前已注册且实现客户端子接口的模块（有序快照）。 */
    public static List<ClientWeaponModPanelModule> clientModules() {
        List<ClientWeaponModPanelModule> out = new ArrayList<>();
        for (WeaponModPanelModule module : WeaponModPanelModules.registered()) {
            if (module instanceof ClientWeaponModPanelModule client) {
                out.add(client);
            }
        }
        return out;
    }

    /** 是否有任何客户端模块（没有时界面完全跳过派发）。 */
    public static boolean isEmpty() {
        for (WeaponModPanelModule module : WeaponModPanelModules.registered()) {
            if (module instanceof ClientWeaponModPanelModule) {
                return false;
            }
        }
        return true;
    }

    private static List<? extends WeaponModPanelModule> modules(int tab) {
        return com.xlxyvergil.xlvlib.workbench.menu.TeshinPages.isNativeTab(tab)
                ? NativePanels.modules(com.xlxyvergil.xlvlib.workbench.menu.TeshinPages.pageId(tab))
                : tab == 3 ? WeaponModPanelModules.registered() : List.of();
    }

    public static void renderForeground(GuiGraphics g, WeaponModPanelView view, int mouseX, int mouseY,
                                        float partialTick) {
        for (WeaponModPanelModule module : modules(view.tab())) {
            if (module instanceof ClientWeaponModPanelModule client && isActiveOnPage(module, view)) {
                try {
                    client.renderForeground(g, view, mouseX, mouseY, partialTick);
                } catch (RuntimeException failure) {
                    logFailure(module, "renderForeground", failure);
                }
            }
        }
    }

    public static void renderTooltip(GuiGraphics g, WeaponModPanelView view, int mouseX, int mouseY) {
        for (WeaponModPanelModule module : modules(view.tab())) {
            if (module instanceof ClientWeaponModPanelModule client
                    && shouldDispatchPointer(module, client, view, mouseX, mouseY)) {
                try {
                    client.renderTooltip(g, view, mouseX, mouseY);
                } catch (RuntimeException failure) {
                    logFailure(module, "renderTooltip", failure);
                }
            }
        }
    }

    public static void renderOverlay(GuiGraphics g, WeaponModPanelView view, int mouseX, int mouseY,
                                     float partialTick) {
        for (WeaponModPanelModule module : modules(view.tab())) {
            if (module instanceof ClientWeaponModPanelModule client && isActiveOnPage(module, view)) {
                try {
                    client.renderOverlay(g, view, mouseX, mouseY, partialTick);
                } catch (RuntimeException failure) {
                    logFailure(module, "renderOverlay", failure);
                }
            }
        }
    }

    public static boolean mouseClicked(double mouseX, double mouseY, int button, WeaponModPanelView view) {
        for (WeaponModPanelModule module : modules(view.tab())) {
            if (module instanceof ClientWeaponModPanelModule client
                    && shouldDispatchPointer(module, client, view, mouseX, mouseY)) {
                try {
                    if (client.mouseClicked(mouseX, mouseY, button, view)) {
                        return true;
                    }
                } catch (RuntimeException failure) {
                    logFailure(module, "mouseClicked", failure);
                }
            }
        }
        return false;
    }

    public static boolean mouseReleased(double mouseX, double mouseY, int button, WeaponModPanelView view) {
        for (WeaponModPanelModule module : modules(view.tab())) {
            if (module instanceof ClientWeaponModPanelModule client
                    && shouldDispatchPointer(module, client, view, mouseX, mouseY)) {
                try {
                    if (client.mouseReleased(mouseX, mouseY, button, view)) {
                        return true;
                    }
                } catch (RuntimeException failure) {
                    logFailure(module, "mouseReleased", failure);
                }
            }
        }
        return false;
    }

    public static boolean mouseScrolled(double mouseX, double mouseY, double scrollY, WeaponModPanelView view) {
        for (WeaponModPanelModule module : modules(view.tab())) {
            if (module instanceof ClientWeaponModPanelModule client
                    && shouldDispatchPointer(module, client, view, mouseX, mouseY)) {
                try {
                    if (client.mouseScrolled(mouseX, mouseY, scrollY, view)) {
                        return true;
                    }
                } catch (RuntimeException failure) {
                    logFailure(module, "mouseScrolled", failure);
                }
            }
        }
        return false;
    }

    /**
     * 鼠标类钩子的派发条件：模块处于模态输入状态（由模块自行判断并返回 true），或指针落在模块滚动后的
     * 可见矩形（模块盒 ∩ 内容区视口）内。被滚出视口的模块不接收指针事件，避免隐藏区域与页签/武器格/背包重叠命中。
     */
    private static boolean shouldDispatchPointer(WeaponModPanelModule module, ClientWeaponModPanelModule client,
                                                 WeaponModPanelView view, double mouseX, double mouseY) {
        if (!isActiveOnPage(module, view)) {
            return false;
        }
        try {
            if (client.isModalActive(view)) {
                return true;
            }
        } catch (RuntimeException failure) {
            logFailure(module, "isModalActive", failure);
        }
        return view.isPointerOverVisibleModule(module.id(), mouseX, mouseY);
    }

    public static boolean keyPressed(int keyCode, int scanCode, int modifiers, WeaponModPanelView view) {
        for (WeaponModPanelModule module : modules(view.tab())) {
            if (module instanceof ClientWeaponModPanelModule client && isActiveOnPage(module, view)) {
                try {
                    if (client.keyPressed(keyCode, scanCode, modifiers, view)) {
                        return true;
                    }
                } catch (RuntimeException failure) {
                    logFailure(module, "keyPressed", failure);
                }
            }
        }
        return false;
    }

    public static void onTabChanged(int oldTab, int newTab, WeaponModPanelView view) {
        var changed = new java.util.LinkedHashSet<WeaponModPanelModule>(modules(oldTab));
        changed.addAll(modules(newTab));
        for (WeaponModPanelModule module : changed) {
            if (module instanceof ClientWeaponModPanelModule client) {
                try {
                    client.onTabChanged(oldTab, newTab, view);
                } catch (RuntimeException failure) {
                    logFailure(module, "onTabChanged", failure);
                }
            }
        }
    }

    public static void onScreenClosed(WeaponModPanelView view) {
        for (WeaponModPanelModule module : modules(view.tab())) {
            if (module instanceof ClientWeaponModPanelModule client) {
                try {
                    client.onScreenClosed(view);
                } catch (RuntimeException failure) {
                    logFailure(module, "onScreenClosed", failure);
                }
            }
        }
    }

    /**
     * 只有在该视图的解析里实际生效的模块才接收绘制/输入派发。分页解析每页只激活当前页模块，
     * 其它模块既不绘制也不接收鼠标/键盘；旧的整体解析所有生效模块都激活，行为不变。
     */
    private static boolean isActiveOnPage(WeaponModPanelModule module, WeaponModPanelView view) {
        return view != null && view.resolution() != null && view.resolution().isModuleActive(module.id());
    }

    private static void logFailure(WeaponModPanelModule module, String hook, RuntimeException failure) {
        System.err.println("[XLVLib] 面板模块 " + module.getClass().getName()
                + " 在 " + hook + " 抛出异常，已忽略: " + failure);
    }
}
