package com.xlxyvergil.tcclib.client.workbench;

import com.xlxyvergil.tcclib.weapon.api.WeaponModPanelFrame;
import com.xlxyvergil.tcclib.weapon.api.WeaponModPanelResolution;
import com.xlxyvergil.tcclib.workbench.menu.TeshinShopMenu;
import net.minecraft.client.gui.Font;
import net.minecraft.resources.ResourceLocation;

/**
 * {@link ClientWeaponModPanelModule} 的客户端只读视图（纯呈现；仅物理客户端加载）。
 *
 * <p>库在每个钩子调用时构造一份快照。扩展只应读取它来绘制/命中判定/发意图包；不得通过它修改武器 NBT、
 * 预测扣料或改动菜单状态（服务端事务才是权威）。</p>
 *
 * <p>坐标约定：{@code leftPos/topPos} 是面板左上角的 GUI 绝对坐标；{@code panelW/panelH/modInventoryX}
 * 与 {@code resolution} 内全部是面板相对坐标（屏幕坐标 = leftPos/topPos + 面板相对坐标）。
 * {@code resolution} 是已应用模块区垂直滚动偏移的视图：{@code moduleBox(id)} 与各槽位 Y 已是当前屏幕位置，
 * 但模块内容只在 {@code [resolution.viewportTop(), resolution.viewportBottom())} 内可见（库负责裁剪绘制）。
 * 在 {@code init()} 的 {@code super.init()} 之前完成布局时 {@code leftPos/topPos} 可能尚未居中，
 * 因此 {@code layout(WeaponModPanelFrame)} 不使用它们。</p>
 *
 * @param menu          当前界面绑定的菜单
 * @param font          当前界面字体
 * @param leftPos       面板左上角 GUI 绝对 X
 * @param topPos        面板左上角 GUI 绝对 Y
 * @param panelW        面板宽
 * @param panelH        面板高
 * @param modInventoryX 改装页实际下发的背包网格左缘（面板相对，已右移并夹紧）
 * @param tab           当前页签（{@link TeshinShopMenu#TAB_BUY} 等）
 * @param resolution    本页布局解析结果（含各模块布局、槽位/武器坐标、认领信息）
 */
public record WeaponModPanelView(TeshinShopMenu menu, Font font, int leftPos, int topPos,
                                 int panelW, int panelH, int modInventoryX, int tab,
                                 WeaponModPanelResolution resolution) {

    /** 解析所用的页面框架（含居中背包坐标与派生量）。 */
    public WeaponModPanelFrame frame() {
        return this.resolution.frame();
    }

    /**
     * 指针（GUI 绝对坐标）是否落在某模块当前可见的矩形内：模块滚动后的盒子与滚动视口取交集。
     * 模块的鼠标/滚轮/提示钩子应先用它判断，避免命中被裁剪到视口外、却被映射到页签/武器格/背包上的隐藏区域。
     */
    public boolean isPointerOverVisibleModule(ResourceLocation moduleId, double mouseX, double mouseY) {
        com.xlxyvergil.tcclib.weapon.api.WeaponModPanelModuleBox box = this.resolution.moduleBox(moduleId);
        if (box == null) {
            return false;
        }
        int visibleTop = Math.max(this.topPos + box.y(), this.topPos + this.resolution.viewportTop());
        int visibleBottom = Math.min(this.topPos + box.y() + box.height(),
                this.topPos + this.resolution.viewportBottom());
        int left = this.leftPos + box.x();
        int right = left + box.width();
        return mouseX >= left && mouseX < right && mouseY >= visibleTop && mouseY < visibleBottom;
    }
}
