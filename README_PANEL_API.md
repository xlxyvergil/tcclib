# XLVLib 1.20.1 槽位面板模块 API（严格序号 + 自身尺寸，无旧布局回退）

适用于 XLVLib 0.3.2 的 **1.20.1 Forge** 分支。旧 `TeshinModPageExtension` 与旧 `priority()` 模块契约均已删除。

## 1. 核心规则

每个客户端/公共面板模块必须声明：

```java
public interface WeaponModPanelModule {
    ResourceLocation id();
    int order();                              // 唯一正整数序号，全页不能重复；数值小在上
    WeaponModPanelSize size(WeaponModPanelFrame frame); // 本模块占用的宽高，必须为正
    Set<ResourceLocation> claimedGroups();
    default boolean claims(@Nullable ResourceLocation g) { ... }
    @Nullable WeaponModPanelLayout layout(WeaponModPanelFrame frame);
    default boolean canInstall(WeaponModInstallContext context) { return true; }
}
```

- **序号唯一**：`WeaponModPanelModules.register` 检查 `order() > 0`，其它模块已占用相同序号时直接抛 `IllegalArgumentException`。不再按 id 字典序兜底，也不按注册先后排序。
- **序号用途**：认领冲突时序号小者生效；模块区域从上到下按序号排列；默认托盘、前景绘制与输入派发也全部按序号。
- **例**：XLCC `order = 1`，xlvb `order = 2`。
- **模块尺寸上限**：每个模块 `size(frame)` 声明的宽度和高度都**不得超过 180×96 GUI 像素**（与库内置默认模块在固定面板 341×240 下的声明尺寸一致）；库内部按该上限裁剪，超出部分不参与布局，不抛异常。

## 2. 库如何分配区域

解析时只处理“至少认领了一个当前已注册槽组”的模块：

1. 取模块区域顶部与尺寸上限：顶部 `Y = frame.moduleTop()`（内容顶部先由库保留 18px 武器格与 10px 间距，即 `26 + 18 + 10 = 54`），可视高度 `frame.contentBottom() - Y`；宽度上限为 `frame.panelW() - 8 - frame.modInventoryX()`。
2. 按序号升序依次询问 `size(frame)`。
3. 相邻模块之间由库统一留出 `WeaponModPanelModules.MODULE_GAP = 10` px 垂直间隔；第一块之前和最后一块之后不额外占位。
4. 每块区域宽高即模块声明的 `WeaponModPanelSize(width,height)`，其 `boxY` 为前一块盒子底边加 `MODULE_GAP`：
   - 水平以玩家背包网格中轴居中：`boxX = frame.inventoryCenterX() - width / 2`，其中 `inventoryCenterX() = modInventoryX() + 81`。XLCC、xlvb 等全部模块盒与武器格共用这一条中轴，不再按右侧剩余区域居中。
   - 垂直排列：第一块 `boxY = regionY`，之后每块 `boxY = 前一块 boxY + 前一块 height + MODULE_GAP`
5. 模块的 `layout(frame)` 返回**相对自己区域左上角**的坐标；库将区域原点加到槽位与托盘坐标上。武器格不属于任何模块，由库固定在全部模块上方、右侧模块区域水平居中（`frame.weaponX()/weaponY()`）；所有模块从武器格下方 `frame.moduleTop()` 开始。左侧属性列仍从内容顶部 `contentTop()` 独立绘制。
6. 区域互不重叠由库的堆叠与间隔保证：模块只需声明自己真正占用的最小矩形，不再自己猜其它模块位置。
7. **纵向滚动**：所有生效模块始终按自身声明尺寸完整堆叠，累计高度**可以超过**可视高度，不再因此报错。右侧模块区整体是一个竖向滚动视口：滚轮在视口列内上下滚动、右侧滚动条可拖拽，切页/开屏回到顶部。`WeaponModPanelModules.resolve(frame)` 返回顶部（偏移 0）的基准结果；界面当前使用的是 `base.atScroll(offset)` 派生结果：`moduleBox(id)`、`moduleBoxes()`、`slotX/Y(ordinal)` 的 Y 已减去偏移，是屏幕上的实际面板相对坐标；`viewportTop()/viewportBottom()/viewportHeight()/contentHeight()/maxScroll()/scrollOffset()/isScrollable()` 描述滚动视口。盒子宽高与武器格/属性列不随滚动变化。

`WeaponModPanelResolution.moduleBox(moduleId)` 返回 `WeaponModPanelModuleBox(x,y,width,height)`（面板相对坐标）。`slotX(ordinal)/slotY(ordinal)` 已是加过原点的最终面板坐标。

## 3. 严格失败：没有旧布局回退

以下任一情况解析直接抛 `IllegalStateException`（带模块 id/原因），**不回到旧坐标、不隐藏槽位、不继续半套布局**：

- 没有任何已注册槽组/模块，或没有模块认领当前槽组；
- `size(frame)`、`layout(frame)` 返回 `null` 或抛异常；尺寸非正；
- 模块宽或高非正，或宽度超出右侧内容区；（纵向累计高度超出可视高度属于可滚动情况，不失败）
- 认领的槽组未完整覆盖，或声明了不归自己的组坐标；
- 槽位、默认托盘格超出该模块声明区域；
- 模块仍调用旧 `weaponSlot(...)` 声明武器格（武器格必须由库管理）；
- 未认领槽位的托盘不足。

因此正式整合中必须加载符合新 API 的模块实现；旧模块不能继续注册或运行。

## 4. 布局对象 `WeaponModPanelLayout`

坐标全部为**模块盒内相对坐标**：

```java
WeaponModPanelLayout.builder()
    .slots(groupId, new int[]{localX}, new int[]{localY}) // 覆盖且仅覆盖自己认领的组
    .defaultTray(localX, localY, cols, rows, pitchX, pitchY) // 可选，给未认领组的托盘
    .build();
```

`slotX(group,index)`/`slotY(group,index)`、`coversGroup`、`defaultTrays` 语义不变，只是原点改为模块区域。武器格由库的 `WeaponModPanelFrame#weaponX()/weaponY()` 提供，不再从模块布局读取。

## 5. 客户端接口与视图

```java
public interface ClientWeaponModPanelModule extends WeaponModPanelModule {
    default void renderForeground(GuiGraphics g, WeaponModPanelView view, int mouseX, int mouseY, float partialTick) {}
    default void renderTooltip(GuiGraphics g, WeaponModPanelView view, int mouseX, int mouseY) {}
    default void renderOverlay(GuiGraphics g, WeaponModPanelView view, int mouseX, int mouseY, float partialTick) {}
    default boolean mouseClicked(double mouseX, double mouseY, int button, WeaponModPanelView view) { return false; }
    default boolean mouseReleased(double mouseX, double mouseY, int button, WeaponModPanelView view) { return false; }
    default boolean mouseScrolled(double mouseX, double mouseY, double scrollY, WeaponModPanelView view) { return false; }
    default boolean isModalActive(WeaponModPanelView view) { return false; }
    default boolean keyPressed(int keyCode, int scanCode, int modifiers, WeaponModPanelView view) { return false; }
    default void onTabChanged(int oldTab, int newTab, WeaponModPanelView view) {}
    default void onScreenClosed(WeaponModPanelView view) {}
}
```

只读视图仍是 `WeaponModPanelView(menu,font,leftPos,topPos,panelW,panelH,modInventoryX,tab,resolution)`。客户端取自己区域：

```java
WeaponModPanelModuleBox box = view.resolution().moduleBox(MODULE_ID);
int originX = view.leftPos() + box.x();
int originY = view.topPos() + box.y();
```

`layoutOf(MODULE_ID)` 是模块提交的本地布局；`resolution.slotX(ordinal)` 是含原点的最终面板坐标（Y 已含当前滚动偏移）。渲染归属槽位用 `WeaponModSlots.ordinalOf(groupId,index)` 动态取 ordinal，不要写死全局序号。

**滚动感知（模块必须遵守）**：

- 库只在视口内裁剪绘制模块前景：渲染前后库会先 `flush` 再 `enableScissor(面板横向全宽 × [viewportTop, viewportBottom))`，模块照常用 `leftPos/topPos + moduleBox(id).x()/y()` 作为原点绘制即可，不要自己再加减滚动偏移。
- 鼠标类钩子（`mouseClicked/mouseReleased/mouseScrolled/renderTooltip`）默认只在指针落在「模块滚动后的盒子 ∩ 滚动视口」内时派发；模块内自定义命中区也要用 `view.isPointerOverVisibleModule(id, mouseX, mouseY)` 自查，避免命中被裁剪到视口外的按钮/图标。
- 模态弹层（如 XLCC 极性选择）覆写 `isModalActive(view)` 返回 `true`，库仍会在任意位置派发鼠标/滚轮/松开；`renderOverlay` 始终派发且不被裁剪，适合画遮罩与弹层。
- 被滚动**完整**露出的已认领槽位才会摆到真实 `Slot` 坐标并接收原版点击/悬停；部分可见或完全滚出视口的槽位在菜单里是屏外坐标，但仍按滚动后坐标由模块自绘可见部分（裁剪显示）。`resolution.isSlotInViewport(ordinal)` 可查交互可见性。

模块必须在 `FMLClientSetupEvent#enqueueWork` 注册实现客户端接口的同一实例：

```java
WeaponModPanelModules.register(new MyPanelModule()); // 内部按 order() 排序并检查冲突
```

## 6. 边界与渲染注意

- 库继续负责页签、面板底、属性列、背包/快捷栏、未认领槽位与真实 `Slot` 物品交互。
- 库可给每个实际生效的模块盒子绘一圈 1px 金色外框，紧贴盒子外侧、不占模块内部坐标也不拦截点击；模块间 10px 间隔让金边彼此分开，模块不需要自己画外框。该外框仅用于调试，由 `xlvlib-common.toml` 的 `weapon_mod_panel.show_module_frame` 控制，**默认 `false` 不显示**，设为 `true` 后才绘制。
- 认领槽位由模块自绘槽框、背景、物品、装饰与 hover；`fill` 是缓冲绘制，`blit` 是立即绘制，绘底图前需 `g.flush()`。
- 模块没有自己的按钮/弹层时不要消费鼠标/键盘事件，返回 `false` 让 XLVLib 菜单的真实 `Slot` 继续处理原生物品搬运。
- 模块只读视图、可发已定义意图包；不得客户端写 NBT、预测扣料或改菜单状态。
- `canInstall`/`WeaponModInstallRules` 与安装校验链未改；本 API 重构不改网络协议（`xlvlib:main` 8、`xlvlib:workbench` 6）。
