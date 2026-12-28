# XLVLib 0.3.1 槽位面板模块 API（1.21.1 NeoForge：严格序号 + 自身尺寸，无旧布局回退）

适用于 XLVLib 0.3.1 的 **1.21.1 NeoForge** 分支；同一套严格模块契约也存在于 1.20.1 Forge 分支。本文描述的是 1.21.1 NeoForge 的事件、注册与网络用法。旧 `TeshinModPageExtension` 与旧 `priority()` 模块契约均已删除。

## 1. 核心规则

每个公共模块实现 `com.xlxyvergil.xlvlib.weapon.api.WeaponModPanelModule`；需要在改装页绘制/接收输入的模块再实现客户端子接口 `com.xlxyvergil.xlvlib.client.workbench.ClientWeaponModPanelModule`（客户端接口只在物理客户端加载）：

```java
public interface WeaponModPanelModule {
    ResourceLocation id();
    int order();                                        // 全页唯一正整数；数值小在上
    WeaponModPanelSize size(WeaponModPanelFrame frame); // 本模块自身占用的宽高，必须为正
    Set<ResourceLocation> claimedGroups();              // 本模块完整负责的槽组 id
    default boolean claims(@Nullable ResourceLocation groupId) {
        return groupId != null && this.claimedGroups().contains(groupId);
    }
    @Nullable
    WeaponModPanelLayout layout(WeaponModPanelFrame frame); // 相对本模块盒左上角的本地坐标
    default boolean canInstall(WeaponModInstallContext context) { return true; }
}
```

- **唯一正整数 `order`**：`WeaponModPanelModules.register` 要求 `order() > 0`；其它模块已占用相同序号时直接抛 `IllegalArgumentException`。不再按 id 字典序或注册先后兜底。
- **`order` 的用途**：认领冲突时序号小者拥有该槽组；生效模块的矩形区域按序号从小到大自上而下排列；默认托盘、前景绘制与输入派发同样按序号升序。
- **`id` 规则**：`xlvlib:default` 是库保留 id，不能使用；同一实例重复注册被忽略；同一 id 注册不同实例时保留先注册者并记录日志。
- **认领 `claimedGroups` / `claims`**：模块只应声明自己完整负责的槽组（按 `group id + 组内 index` 布局）。未写模块的槽组由库内置默认模块（不认领任何组）按默认托盘规则放置。
- **示例序号**：XLCC 的 `xlcc:modding_panel` 使用 `order = 1`；xlvb 等后续模块使用更大的唯一序号（例如 `order = 2`）排在其下方。
- **模块尺寸上限**：每个模块 `size(frame)` 声明的宽度和高度都**不得超过 180×96 GUI 像素**（与库内置默认模块在固定面板 341×240 下的声明尺寸一致）；库内部按该上限裁剪，超出部分不参与布局，不抛异常。

## 2. 库如何分配区域

解析 `WeaponModPanelModules.resolve(frame)` 时只处理“至少认领了一个当前已注册槽组”的模块：

1. 可用区域为改装页内容区中武器格下方的部分：左缘 `regionX = frame.modInventoryX()`，顶部 `regionY = frame.moduleTop()`，宽度上限 `frame.panelW() - PANEL_PAD(8) - frame.modInventoryX()`，高度上限 `frame.contentBottom() - regionY`。
   - `WeaponModPanelFrame.CONTENT_TOP = 26`，`WEAPON_SLOT_SIZE = 18`，`WEAPON_MODULE_GAP = 10`，因此 `frame.moduleTop() = 26 + 18 + 10 = 54`。
   - 武器格归 XLVLib 所有：固定放在**全部模块上方**，Y = `frame.weaponY() = frame.contentTop() = 26`，X = `frame.weaponX() = frame.inventoryCenterX() - 9`。它不属于任何模块盒，也不在模块布局中声明。
2. 按 `order` 升序依次询问每个生效模块的 `size(frame)` 与 `layout(frame)`；`size` 的宽高必须为正且不超出可用区域，累计高度（含模块间隔）不得溢出。
3. 相邻生效模块之间由库统一留出 `WeaponModPanelModules.MODULE_GAP = 10` px 的垂直间隔；首块之前、末块之后不额外占位。
4. 每块区域宽高即模块声明的 `WeaponModPanelSize(width, height)`：
   - **所有模块盒与武器格都对齐同一条玩家背包网格中轴** `frame.inventoryCenterX() = frame.modInventoryX() + 81`：`boxX = frame.inventoryCenterX() - width / 2`（整数除法）。这是全页唯一的水平居中基准。
   - 第一块 `boxY = frame.moduleTop() = 54`（武器格底边 44 下方恰好 10px）；之后每块 `boxY = 前一块 boxY + 前一块 height + MODULE_GAP(10)`。
5. 模块的 `layout(frame)` 返回**相对自己盒子左上角**的本地坐标；库把盒子原点 `(boxX, boxY)` 加到认领槽位和默认托盘上得到最终面板坐标。`slotX(ordinal)/slotY(ordinal)` 是加过原点的最终面板坐标；屏幕坐标 = `leftPos/topPos + 面板坐标`。左侧属性列仍由库从内容顶部 `contentTop()` 独立绘制。
6. 各模块只需声明自己真正占用的矩形并给出自己的本地布局；区域互不重叠由库的序号堆叠与 10px 间隔保证，模块不需要猜其它模块的位置。

`WeaponModPanelResolution.moduleBox(moduleId)` 返回 `WeaponModPanelModuleBox(x, y, width, height)`（面板相对坐标，未生效返回 `null`）；`layoutOf(moduleId)` 返回该模块提交的本地布局；`isModuleActive(moduleId)` 表示模块本次是否生效；`isModuleOwned(ordinal)` / `ownerOf(ordinal)` 给出槽位归属。

## 3. 严格失败：没有旧布局回退

以下任一情况解析直接抛 `IllegalStateException`（带模块 id 或原因），**不回到旧绝对坐标、不隐藏槽位、不继续半套布局**：

- 没有任何已注册槽组或模块，或没有模块认领当前已注册槽组；
- `size(frame)`、`layout(frame)` 返回 `null` 或抛异常；尺寸非正；
- 模块宽高超出可用区域，或按序号累计高度（含相邻模块的 `MODULE_GAP = 10`）溢出；
- 认领的槽组未被完整覆盖，或声明了不归自己的槽组坐标；
- 槽位或默认托盘格超出该模块声明的区域；
- 模块仍调用旧 `weaponSlot(int, int)` 声明武器格——武器格必须由库统一管理，发现即拒绝；
- 未认领槽位的默认托盘容量不足。

因此正式整合中必须加载符合本 API 的模块实现（例如 XLCC 必须在客户端 setup 注册 `xlcc:modding_panel`），旧模块不能继续注册或运行。

## 4. 布局对象 `WeaponModPanelLayout`

坐标全部为**模块盒内本地坐标**：

```java
WeaponModPanelLayout.builder()
    .slots(groupId, new int[]{localX}, new int[]{localY})     // 覆盖且仅覆盖自己认领的组
    .defaultTray(localX, localY, cols, rows, pitchX, pitchY)  // 可选：给未认领组的默认托盘
    .build();
```

- `slots(groupId, xs, ys)` 的数组长度必须等于该组当前 `count`；只能声明由本模块拥有的已注册槽组。
- `defaultTray(...)` 只用于摆放**未被任何模块认领**的槽组：库按槽组注册顺序、组内 index 升序，把未认领槽位依次填入各生效模块按 `order` 提供的托盘（`columns × rows` 容量、行优先，`pitchX/pitchY` 为步进）；每个托盘都必须完整落在所属模块盒内。它是未认领槽位的归属规则，不是旧布局回退。
- `layout.hasWeaponSlot()` / `layout.weaponX()` / `layout.weaponY()` 仅为二进制兼容保留；任何调用 `weaponSlot(...)` 的模块都会被解析拒绝。武器格位置一律读取 `WeaponModPanelFrame#weaponX()/weaponY()`（或解析结果的 `weaponX()/weaponY()`）。
- 属性列（左侧武器属性名单）始终由库按 `frame.statsX()` 等默认几何绘制，不从模块读取。

## 5. 客户端接口与只读视图

```java
public interface ClientWeaponModPanelModule extends WeaponModPanelModule {
    default void renderForeground(GuiGraphics g, WeaponModPanelView view, int mouseX, int mouseY, float partialTick) {}
    default void renderTooltip(GuiGraphics g, WeaponModPanelView view, int mouseX, int mouseY) {}
    default void renderOverlay(GuiGraphics g, WeaponModPanelView view, int mouseX, int mouseY, float partialTick) {}
    default boolean mouseClicked(double mouseX, double mouseY, int button, WeaponModPanelView view) { return false; }
    default boolean mouseReleased(double mouseX, double mouseY, int button, WeaponModPanelView view) { return false; }
    default boolean mouseScrolled(double mouseX, double mouseY, double scrollY, WeaponModPanelView view) { return false; }
    default boolean keyPressed(int keyCode, int scanCode, int modifiers, WeaponModPanelView view) { return false; }
    default void onTabChanged(int oldTab, int newTab, WeaponModPanelView view) {}
    default void onScreenClosed(WeaponModPanelView view) {}
}
```

只读视图是 `WeaponModPanelView(menu, font, leftPos, topPos, panelW, panelH, modInventoryX, tab, resolution)`。客户端从自己分到的盒子取原点：

```java
WeaponModPanelModuleBox box = view.resolution().moduleBox(MODULE_ID);
int originX = view.leftPos() + box.x();
int originY = view.topPos() + box.y();
int localRelX = mouseX - originX;
int localRelY = mouseY - originY;
```

渲染/命中坐标均用相对盒子的本地坐标，再叠加盒原点；`layoutOf(MODULE_ID)` 是模块提交的本地布局，`resolution.slotX(ordinal)` 是含原点的最终面板坐标。归属槽位用 `WeaponModSlots.ordinalOf(groupId, index)` 动态取 ordinal，不要写死全局序号。

### 1.21.1 NeoForge 注册方式

客户端面板模块只在物理客户端加载，必须在 `FMLClientSetupEvent#enqueueWork` 中注册实现 `ClientWeaponModPanelModule` 的同一实例（早于任何商店界面打开）：

```java
import com.xlxyvergil.xlvlib.weapon.api.WeaponModPanelModules;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = "mycards", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MyCardsClientSetup {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            // 自己的模型谓词等客户端注册……
            // 内部按 order() 排序并检查唯一序号冲突；order 全页只能有一个模块使用
            WeaponModPanelModules.register(new MyPanelModule());
        });
    }
}
```

1.21.1 使用 `ResourceLocation.fromNamespaceAndPath(namespace, path)` 构造资源位置（不要用已移除的 `new ResourceLocation(...)`）。如果模块还提供自定义 `TooltipComponent`，其渲染工厂挂在 MOD 总线的 `RegisterClientTooltipComponentFactoriesEvent`（`event.register(MyTooltipComponent.class, ClientMyTooltipComponent::new)`），例如 XLCC 的极性 tooltip 图标。

## 6. 安装校验链 `canInstall` / `WeaponModInstallRules`

服务端权威安装路径 `TeshinModSession.canInstall(ordinal, stack)` 的顺序：

1. 库原有准入检查（槽位/槽组有效、武器可改装且可写、候选数量为 1 且为 `WeaponModItem`、画像合法、裂罅词条数据存在、槽组归属与武器类型允许、跨槽同物品互斥）全部通过；
2. 构造只读 `WeaponModInstallContext(weapon, ordinal, groupId, index, candidate, currentSlots, viewer)`；
3. 调用 `WeaponModPanelModules.canInstall(context)`：交给**目标槽组的拥有者模块**的 `canInstall`；无人认领时是内置默认模块（恒放行）。模块返回 `false` 或抛异常（含 `RuntimeException`/`Error`）一律拒绝；
4. 再调用 `WeaponModInstallRules.canInstall(context)`：按注册 `priority` 升序调用通用校验器（同优先级按注册先后），全部返回 `true` 才放行；任一返回 `false` 或抛异常（含 `Error`）即拒绝。

注意：`ClientWeaponModPanelModule` 通常在客户端 setup 才注册，仅靠模块级 `canInstall` 不足以约束专用服务端。需要双端生效的准入规则（如 XLCC 的容量校验器）应通过 `WeaponModInstallRules.register(priority, validator)` 在 common 初始化阶段登记，并可复用同一纯逻辑作为模块级 `canInstall`。优先级数值越小越先执行。

## 7. 显示偏移 `displayRankOffset`

`EngineSettings.Provider#displayRankOffset()` 默认返回 `0`（旧实现无需覆写）；`EngineSettings.displayRankOffset()` 读取当前 provider，provider 为 null、抛异常或 `LinkageError` 时回退 `0`。

- 它是**纯呈现层偏移**：只影响 `FusionData.displayOffset/displayLevel/displayMaxLevel` 及强化页显示/输入框的显示值换算（`toInternalLevel`），不改变内部 0-based 等级、NBT、属性倍率、融合费用或任何网络字段。
- 库存/存档仍使用内部等级；例如默认 offset=0 时显示等级 0..12 与内部等级一致。XLCC 不覆写该偏移，保持 0。

## 8. 渲染与交互注意

- 库负责页签、面板底、属性列、背包/快捷栏、未认领槽位与真实 `Slot` 物品交互。认领槽位由拥有者模块自绘槽框、底图、物品、装饰、hover 与附加 HUD/弹层；库跳过这些槽位的默认绘制但仍创建真实 `Slot`，原生物品拖拽继续走原版路径。
- 每个实际生效的模块盒子可显示一圈 1px 金色调试外框，紧贴盒子外侧、不占模块内部坐标也不拦截点击；模块间 `10px` 间隔让相邻金边彼此分开，模块不需要自己画外框。该外框仅用于调试，由 `xlvlib-common.toml` 的 `weapon_mod_panel.show_module_frame` 控制，**默认 `false` 不显示**，设为 `true` 后才绘制；模块到武器格之间同样保留 10px 间距。
- `fill` 是缓冲绘制，`blit` 是立即绘制；绘槽位底图前先 `g.flush()`，扩展示例见 XLCC 的 `XlccModdingPanelModule`。弹层/更高层绘制可自行 `pushPose` 抬 Z（如 XLCC 极性选择弹层用 z=600，扩展 tooltip 用 z≈550），并在 `finally` 中 `flush + popPose` 保持姿态栈平衡。
- 模块没有自己的按钮/弹层时不要消费鼠标/键盘事件，返回 `false` 让 XLVLib 菜单的真实 `Slot` 继续处理原生物品搬运；打开模态弹层期间应消费全部输入并阻止穿透。
- 模块只读视图、可发已定义意图包；不得客户端写 NBT、预测扣料或改菜单状态。服务端结果/背包同步才是权威。
- 钩子抛 `RuntimeException` 时库会吞掉并打到标准错误（当次绘制跳过/输入当未消费），不破坏商店默认路径；但严格布局解析失败仍会直接抛 `IllegalStateException`。

## 9. 1.21.1 网络说明

- 1.21.1 NeoForge 不使用旧版的单通道编号消息模型；每个包实现 `CustomPacketPayload`（自带 `Type` 与 `StreamCodec`），在 MOD 总线的 `RegisterPayloadHandlersEvent` 中用 `PayloadRegistrar#playToClient / playToServer` 注册，发送用 `PacketDistributor`。
- XLVLib 0.3.1 在 1.21.1 只有**统一的 `xlvlib:main` 协议注册器，协议版本 `8`**（`LibNet.PROTOCOL_VERSION = "8"`）：配置同步、通用物品变体定义同步、数据包槽组定义同步与工作台商店的 5 个载荷（`WorkbenchNet.register(registrar)`）全部并入这一注册器；不存在另一个独立的工作台通道或注册器。
- 槽位面板模块 API 本身不新增 XLVLib 网络载荷；槽位定义仍由数据包同步。需要自有网络的内容模组应注册自己的 `CustomPacketPayload`（例如 XLCC 的改装请求/结果使用独立的 `xlcc:modding` 协议 `1`，不修改 `xlvlib:main`）。
