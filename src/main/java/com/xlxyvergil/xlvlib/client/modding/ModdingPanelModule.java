package com.xlxyvergil.xlvlib.client.modding;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.modding.ModdingCapacity;
import com.xlxyvergil.xlvlib.workbench.menu.NativePage;
import com.xlxyvergil.xlvlib.workbench.menu.NativeHostAdapter;
import com.xlxyvergil.xlvlib.modding.ModdingMaterials;
import com.xlxyvergil.xlvlib.modding.ModdingMetadataResolver;
import com.xlxyvergil.xlvlib.modding.ModdingPolarity;
import com.xlxyvergil.xlvlib.modding.ModdingSlots;
import com.xlxyvergil.xlvlib.modding.ModdingStateNbt;
import com.xlxyvergil.xlvlib.modding.ModdingInstallValidator;
import com.xlxyvergil.xlvlib.modding.WeaponModdingState;
import com.xlxyvergil.xlvlib.modding.net.ModdingNet;
import com.xlxyvergil.xlvlib.modding.net.ModdingResultS2CPacket;
import com.xlxyvergil.xlvlib.registry.LibContent;
import com.xlxyvergil.xlvlib.client.workbench.ClientWeaponModPanelModule;
import com.xlxyvergil.xlvlib.client.workbench.WeaponModPanelView;
import com.xlxyvergil.xlvlib.weapon.WeaponModCompatibility;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlots;
import com.xlxyvergil.xlvlib.weapon.WeaponMods;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModInstallContext;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModPanelFrame;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModPanelLayout;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModPanelModuleBox;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModPanelSize;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinShopMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * XLCC 自己的改装槽位面板模块（{@link ClientWeaponModPanelModule}，客户端单例；仅物理客户端加载）。
 *
 * <p><b>模块边界：</b>只认领 {@code xlvlib:normal} / {@code xlcc:special} / {@code xlcc:arcane} 三个槽组
 * （{@link #claimedGroups()}），不检查总槽位数、不读取也不绘制其它模组的额外未认领槽组；那三格由 XLVLib
 * 默认模块放进本模块 {@link #layout} 声明的 {@code defaultTray} 空隙竖列。安装准入的权威容量规则仍是
 * {@code ModdingInstallValidator}（经 XLVLib 通用校验器链在双端生效），本模块只是在客户端
 * 同时把它暴露为模块级 {@link #canInstall}。</p>
 *
 * <p><b>严格槽位面板模块契约：</b>{@link #order()} 固定为 {@value #MODULE_ORDER}
 * （全页唯一正整数序号；XLCC 在最上，xlvb order=2 等后续模块由库紧贴排在本模块盒下方）；
 * {@link #size(WeaponModPanelFrame)} 声明本模块盒占用的宽高（右侧内容区全宽 × 内容区顶部到 XLCC 槽群下沿）；
 * {@link #layout(WeaponModPanelFrame)} 与全部渲染/命中坐标均为相对本模块盒左上角的本地坐标，库统一把
 * {@code resolution.moduleBox(id())} 的原点加回槽位、武器格与默认托盘。重复/非正序号注册、任何尺寸/
 * 布局/越界错误都会由库直接抛 {@link IllegalStateException}。</p>
 *
 * <p><b>槽位与 HUD：</b></p>
 * <ul>
 *   <li>{@link #layout(WeaponModPanelFrame)}：按 为三个自有槽组按「组 id + 组内 index」返回盒内本地坐标、
 *       武器格位置与默认托盘；仅当自有三组为 normal 8 / special 1 / arcane 1 且面板 ≥ 300×224 时接管，
 *       否则返回 {@code null}（库视为硬错误并抛 {@code IllegalStateException}）。</li>
 *   <li>{@link #renderForeground}：本模块认领的 10 槽由 XLCC 自绘（库已跳过其默认绘制）：槽框/底图/物品/
 *       悬停高亮，随后画紧贴武器槽上方的容量状态行（已用/上限 + 超容短词）、其上方的 Orokin Catalyst 按钮、10 个极性格
 *       （含 hover 淡底/外框）与普通/特殊槽右下角容量角标。</li>
 *   <li>{@link #renderTooltip}：极性格 / Catalyst 按钮 / 容量汇总的说明提示（z≈550；文字全部来自现有 lang 键）。</li>
 *   <li>{@link #mouseClicked}：Catalyst 按钮点击（主背包 36 格材料与 pending 校验通过才发
 *       {@code ModdingNet.sendCatalyze(requestId, containerId)}）；极性格命中区消费点击并交给
 *       {@link #handlePolarityIconClick}（损坏态给动作栏提示；任意槽位（含已安装改装件）都可打开极性选择弹层）。</li>
 *   <li>生命周期：菜单实例变化、切离/进入改装页、界面关闭时清理弹层与全部待回请求。</li>
 * </ul>
 *
 * <p><b>客户端只读：</b>不改任何物品 NBT、不预测扣料。催化成功后按钮/状态自动变化完全依赖服务端
 * {@code broadcastChanges()} 同步下来的武器 NBT 与背包。</p>
 *
 * <p><b>极性选择弹层（模态，OVERLAY_Z=600）：</b></p>
 * <ul>
 *   <li>点击任一槽位上方极性格打开（已安装改装件的槽位同样可更换极性）；状态只存在客户端：{@code openTargetOrdinal/group/index}、当前极性、
 *       选中极性（初值 = 当前，空白槽为 none）与 {@code pendingPolarityRequestId}（等待服务端结果）。</li>
 *   <li>2 列 × 3 行仅六个有效极性（Madurai/Vazarin/Naramon/Zenurik/Unairu/Umbra，按枚举顺序，没有 none），
 *       显示当前/选中/悬停与实时 Forma 持有数；确认可用才发 {@link ModdingNet#sendSetPolarity}，进入 awaiting 防连点。</li>
 *   <li>弹层打开时点击/释放/滚轮/键盘全部模态消费；取消、点弹层外、Esc 只关弹层不发包。切页签/关屏/菜单变化
 *       清空弹层与 pending。结果由 {@link #onSetPolarityResult} 按 requestId + containerId 匹配处理。</li>
 *   <li>客户端只持有选择状态，绝不写物品 NBT、不预测扣 Forma；一切以服务端同步为准。</li>
 * </ul>
 */
public final class ModdingPanelModule implements ClientWeaponModPanelModule {

    /** 模块稳定 id（面板模块注册表/布局解析结果按它索引）。 */
    public static final ResourceLocation MODULE_ID = ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "modding_panel");

    /** 全局唯一实例（在 XlccClientSetup 的 enqueueWork 里注册）。 */
    public static final ModdingPanelModule INSTANCE = new ModdingPanelModule();

    /** 扩展 tooltip 的 z 抬升（相对 CONTENT/WIDGET；≈550，低于 OVERLAY_Z=600）。 */
    private static final double EXT_TOOLTIP_Z = 550.0D;

    /** 状态行中容量文字与“超容”短词的间距。 */
    private static final int OVERCAP_GAP = 4;
    /** 角标：右下角深色小底约 11×9；数字更长时按字体宽度加宽。 */
    private static final int BADGE_H = 9;
    private static final int BADGE_MIN_W = 11;
    private static final int BADGE_TEXT_PAD = 4;
    /** 角标右缘/下缘相对槽位左上角的偏移（落在 16×16 内容区右下角）。 */
    private static final int BADGE_RIGHT_FROM_SLOT = 16;
    private static final int BADGE_BOTTOM_FROM_SLOT = 16;

    // ------------------------------------------------------------------ 极性选择弹层几何（全部面板相对）

    /** 弹层整体抬升 z（高于库 tooltip z=500 与原版物品提示）。 */
    private static final double OVERLAY_Z = 600.0D;
    /** 弹层尺寸：176×136（默认 300×224 面板也能完整居中放下）。 */
    private static final int CHOOSER_W = 176;
    private static final int CHOOSER_H = 136;
    /** 选项格 2 列 × 3 行，格 74×20；起点 (ox+10, oy+24)，列距 82、行距 24。 */
    private static final int CHOOSER_COLS = 2;
    private static final int CHOOSER_CELL_W = 74;
    private static final int CHOOSER_CELL_H = 20;
    private static final int CHOOSER_GRID_X = 10;
    private static final int CHOOSER_GRID_Y = 24;
    private static final int CHOOSER_COL_PITCH = 82;
    private static final int CHOOSER_ROW_PITCH = 24;
    /** 选项格内：左侧 12×12 图标（垂直居中），右侧名称。 */
    private static final int CHOOSER_ICON_DX = 4;
    private static final int CHOOSER_ICON_DY = (CHOOSER_CELL_H - PolarityIconRenderer.CHOOSER_SIZE) / 2;
    private static final int CHOOSER_TEXT_DX = 20;
    /** 两行排布（名称 + “当前”小字）时相对格顶的偏移；单行名称垂直居中。 */
    private static final int CHOOSER_CURRENT_NAME_DY = 2;
    private static final int CHOOSER_CURRENT_TAG_DY = 10;
    /** 标题、信息行、底部按钮的 Y 偏移（相对 oy）。 */
    private static final int CHOOSER_TITLE_Y = 8;
    private static final int CHOOSER_INFO_Y = 99;
    private static final int CHOOSER_BUTTON_Y = 112;
    /** 底部按钮：取消 x=ox+24，确认 x=ox+96，各宽 56、高 16。 */
    private static final int CHOOSER_BUTTON_W = 56;
    private static final int CHOOSER_BUTTON_H = 16;
    private static final int CHOOSER_CANCEL_X = 24;
    private static final int CHOOSER_CONFIRM_X = 96;
    /** MC 字体单行字高。 */
    private static final int FONT_LINE_HEIGHT = 8;
    /** 信息行两段之间的分隔符（纯标点，不含任何语言文本）。 */
    private static final String CHOOSER_INFO_SEPARATOR = " · ";

    /** 六个有效极性的展示顺序 = 枚举声明顺序（Madurai/Vazarin/Naramon/Zenurik/Unairu/Umbra），永不含 none。 */
    private static final ModdingPolarity[] SELECTABLE_POLARITIES = buildSelectablePolarities();

    private static ModdingPolarity[] buildSelectablePolarities() {
        List<ModdingPolarity> selectable = new ArrayList<>(ModdingPolarity.SELECTABLE_COUNT);
        for (ModdingPolarity polarity : ModdingPolarity.values()) {
            if (polarity.isSelectable()) {
                selectable.add(polarity);
            }
        }
        return selectable.toArray(new ModdingPolarity[0]);
    }

    /** 当前绑定的菜单实例（变化即清理全部临时请求状态）。 */
    @Nullable
    private TeshinShopMenu boundMenu;

    /** 单调递增的客户端请求序号；旧结果靠 requestId 不匹配被忽略，关闭界面不重置以免旧包撞号。 */
    private long boundRevision = -1;
    /** 待回催化请求的 requestId；-1 表示没有 pending。 */
    private int pendingCatalyzeRequestId = -1;
    /** 待回催化请求发起时的菜单 id。 */
    private int pendingCatalyzeContainerId = -1;

    /** 待回极性请求的 requestId；-1 表示没有 pending。与弹层是否仍打开无关（等待中取消只关弹层，不清 pending）。 */
    private int pendingPolarityRequestId = -1;
    /** 待回极性请求发起时的菜单 id。 */
    private int pendingPolarityContainerId = -1;
    /** 待回极性请求的目标极性（用于 OK 提示里的极性名；结果到达后清为 none）。 */
    private ModdingPolarity pendingPolarityTarget = ModdingPolarity.NONE;

    /** 当前打开的极性选择弹层；{@code null} 表示没有弹层（此时所有输入走 HUD 行为）。 */
    @Nullable
    private Chooser chooser;

    /**
     * 一次极性选择弹层的客户端选择状态（不写任何物品）。
     * <ul>
     *   <li>{@code ordinal}：目标槽全局 ordinal（0..9）；</li>
     *   <li>{@code group}/{@code groupIndex}/{@code index}：目标槽组 id（{@code xlvlib:normal}/{@code xlcc:special}/
     *       {@code xlcc:arcane}）、状态内组下标（0..2）与组内下标；</li>
     *   <li>{@code current}：打开时该槽的当前极性（空白为 none；每帧按同步状态刷新）；</li>
     *   <li>{@code selected}：当前选中的目标极性（初值 = current；永远只可能是六种有效极性或 none）；</li>
     *   <li>{@code errorKey}：服务端最近一次 NO_FORMA 的红字提示键（保留弹层时在信息行位置显示）；其它情况为 null。</li>
     * </ul>
     */
    private static final class Chooser {
        final int ordinal;
        final ResourceLocation group;
        final int groupIndex;
        final int index;
        ModdingPolarity current;
        ModdingPolarity selected;
        @Nullable
        String errorKey;

        Chooser(int ordinal, ResourceLocation group, int groupIndex, int index, ModdingPolarity current) {
            this.ordinal = ordinal;
            this.group = group;
            this.groupIndex = groupIndex;
            this.index = index;
            this.current = current == null ? ModdingPolarity.NONE : current;
            this.selected = this.current;
            this.errorKey = null;
        }
    }

    private final NativePage local;
    private final ModdingPageLayout grid;
    private ModdingPanelModule() { local = null; grid = null; }
    public ModdingPanelModule(NativePage page, int columns, List<Integer> order) {
        local = page;
        boolean[] polarizable = new boolean[page.slots().size()];
        for (var slot : page.slots()) polarizable[slot.ordinal()] = slot.polarizable();
        grid = ModdingPageLayout.grid(columns, order, polarizable);
    }
    private int tab() { return local == null ? TeshinShopMenu.TAB_MOD : local.button(); }

    // ================================================================== 模块契约（common 布局 + 客户端渲染子接口）

    /** 本模块只认领 XLCC 自己的三个槽组；其它模组注册的额外槽组不归 XLCC 管、也不进入 XLCC 渲染/点击/容量。 */
    public static final Set<ResourceLocation> CLAIMED_GROUPS = Set.of(
            ModdingSlots.idOf(ModdingSlots.ROLE_NORMAL), ModdingSlots.idOf(ModdingSlots.ROLE_SPECIAL), ModdingSlots.idOf(ModdingSlots.ROLE_ARCANE));

    /** 模块序号：全页唯一正整数，数值越小越靠上（XLCC 固定 1；xlvb 等后续模块用更大的序号排在本盒下方）。 */
    public static final int MODULE_ORDER = 1;

    /** 给未被任何模块认领的额外槽组预留的默认托盘：武器格右侧、普通首列左侧的竖向空隙列。 */
    private static final int DEFAULT_TRAY_ROWS = 3;
    /**
     * 默认托盘行距：18px 槽高 + 6px 呼吸位。三行占 18 + 2×24 = 66px，恰好等于槽群高
     * {@link ModdingPageLayout#CLUSTER_HEIGHT}，保证托盘完整落在本模块声明的盒高内（新库严格校验托盘越界）。
     */
    private static final int DEFAULT_TRAY_ROW_PITCH = 24;

    @Override
    public ResourceLocation id() {
        return local == null ? MODULE_ID : local.id();
    }

    @Override
    public int order() {
        return MODULE_ORDER;
    }

    /**
     * 声明 XLCC 模块盒的宽高（库据此按序号从上到下分配区域，本模块 order=1 排在最上）：
     * <ul>
     *   <li>宽 = 右侧内容区全宽 {@code frame.panelW() - WeaponModPanelFrame.PANEL_PAD - frame.modInventoryX()}
     *       （= {@link ModdingPageLayout#availW()}）。与库的 regionW 相等，水平居中偏移为 0，
     *       因此盒 x 就是 {@code modInventoryX}（= {@code regionLeft}）；盒宽覆盖状态行、Catalyst 按钮
     *       与两排槽的整个右侧内容区。</li>
     *   <li>高 = 内容区顶部（盒上沿 {@code frame.contentTop()}）到 XLCC 槽群下沿（面板坐标 clusterBottom）：
     *       本地 {@link ModdingPageLayout#clusterBottom()}，涵盖状态行、Catalyst 按钮、极性格与两排槽，
     *       并恰好容纳 defaultTray 的三行托盘；盒下方剩余高度留给 order=2 的 xlvb 模块。</li>
     * </ul>
     * 面板过小（{@code < 300×224} 或右侧内容区不足）时没有合法正尺寸可声明，直接抛
     * {@link IllegalStateException}；解析失败属于硬错误。
     */
    @Override
    public WeaponModPanelSize size(WeaponModPanelFrame frame) {
        if (grid != null) return new WeaponModPanelSize(grid.availW(), grid.clusterBottom());
        if (frame == null) {
            throw new IllegalStateException("XLCC 面板模块无法声明尺寸：frame 为 null");
        }
        ModdingPageLayout layout = ModdingPageLayout.compute(frame.panelW(), frame.panelH(), frame.modInventoryX());
        if (layout == null) {
            throw new IllegalStateException("XLCC 面板模块无法声明尺寸：面板 " + frame.panelW() + "x" + frame.panelH()
                    + "（modInventoryX=" + frame.modInventoryX() + "）过小或非法");
        }
        int width = frame.panelW() - WeaponModPanelFrame.PANEL_PAD - frame.modInventoryX();
        // 盒上沿 = 内容区顶部 frame.contentTop()；ModdingPageLayout 的坐标已是盒内本地坐标，
        // 所以本地 clusterBottom() 就是「面板坐标 clusterBottom - frame.contentTop()」这段高度。
        int height = layout.clusterBottom();
        return new WeaponModPanelSize(width, height);
    }

    @Override
    public Set<ResourceLocation> claimedGroups() {
        return local == null ? CLAIMED_GROUPS : local.slots().stream().map(NativePage.SlotSpec::group)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    /**
     * 模块级安装准入：目标槽组归 XLCC 认领时复用 {@link ModdingInstallValidator} 的容量校验（与服务端通用 validator 同一份纯 common 逻辑）。
     * 服务端权威始终由 Xlcc 构造器注册的 {@code WeaponModInstallRules} 校验器保证。
     */
    @Override
    public boolean canInstall(WeaponModInstallContext context) {
        return local == null && ModdingInstallValidator.canInstall(context);
    }

    /**
     * 返回 XLCC 自己三个槽组的分散布局。只按 ResourceLocation 槽组 id 读取并校验自己的
     * normal(8格)/special(1格)/arcane(1格) 计数，不检查总槽位数、也不触碰任何额外槽组；
     * 额外未认领槽组由库放进 {@link #defaultTray} 声明的空隙竖列。
     * 所有坐标均为相对本模块盒左上角（面板相对 {@code (modInventoryX, contentTop)}）的本地坐标：库解析时
     * 统一加盒原点，真实 {@code Slot} 落在最终面板坐标上；XLCC 只声明自己的三组、武器格与托盘，不声明 xlvb 的组。
     * 自己的三个组不完整或面板过小（&lt;300×224）时返回 {@code null}，库会将其视为硬错误并抛
     * {@code IllegalStateException}。
     */
    @Override
    @Nullable
    public WeaponModPanelLayout layout(WeaponModPanelFrame frame) {
        if (grid != null) {
            var builder = WeaponModPanelLayout.builder();
            for (var group : claimedGroups()) {
                var ordinals = local.slots().stream().filter(s -> s.group().equals(group)).toList();
                builder.slots(group, ordinals.stream().mapToInt(s -> grid.slotX(s.ordinal())).toArray(),
                        ordinals.stream().mapToInt(s -> grid.slotY(s.ordinal())).toArray());
            }
            return builder.build();
        }
        if (frame == null || !hasExpectedOwnGroups()) {
            return null;
        }
        ModdingPageLayout layout = ModdingPageLayout.compute(frame.panelW(), frame.panelH(), frame.modInventoryX());
        if (layout == null) {
            return null;
        }
        int[] normalX = new int[ModdingPageLayout.NORMAL_COUNT];
        int[] normalY = new int[ModdingPageLayout.NORMAL_COUNT];
        for (int i = 0; i < ModdingPageLayout.NORMAL_COUNT; i++) {
            normalX[i] = layout.slotX(i);
            normalY[i] = layout.slotY(i);
        }
        int[] specialX = {layout.slotX(ModdingPageLayout.SPECIAL_ORDINAL)};
        int[] specialY = {layout.slotY(ModdingPageLayout.SPECIAL_ORDINAL)};
        int[] arcaneX = {layout.slotX(ModdingPageLayout.ARCANE_ORDINAL)};
        int[] arcaneY = {layout.slotY(ModdingPageLayout.ARCANE_ORDINAL)};
        return WeaponModPanelLayout.builder()
                .slots(ModdingSlots.idOf(ModdingSlots.ROLE_NORMAL), normalX, normalY)
                .slots(ModdingSlots.idOf(ModdingSlots.ROLE_SPECIAL), specialX, specialY)
                .slots(ModdingSlots.idOf(ModdingSlots.ROLE_ARCANE), arcaneX, arcaneY)
                // 盒内本地坐标：托盘在槽群左侧空隙列（武器格右侧、普通首列左侧），三行恰好落在盒高之内。
                .defaultTray(layout.clusterLeft() + ModdingPageLayout.SLOT_SIZE, layout.clusterTop(),
                        1, DEFAULT_TRAY_ROWS, ModdingPageLayout.SLOT_SIZE, DEFAULT_TRAY_ROW_PITCH)
                .build();
    }

    /** 只校验 XLCC 自己认领的三个槽组是否按预期格数注册；不看其它槽组。 */
    private static boolean hasExpectedOwnGroups() {
        WeaponModSlotGroup normal = WeaponModSlots.get(ModdingSlots.idOf(ModdingSlots.ROLE_NORMAL));
        WeaponModSlotGroup special = WeaponModSlots.get(ModdingSlots.idOf(ModdingSlots.ROLE_SPECIAL));
        WeaponModSlotGroup arcane = WeaponModSlots.get(ModdingSlots.idOf(ModdingSlots.ROLE_ARCANE));
        return normal != null && normal.count() == ModdingPageLayout.NORMAL_COUNT
                && special != null && special.count() == 1
                && arcane != null && arcane.count() == 1;
    }

    /**
     * 当前帧的 XLCC 模块视图：盒内本地几何 + 模块盒原点的 GUI 绝对坐标。
     * 原点一律取库解析结果 {@code resolution.moduleBox(id())} 的 (x, y) 再加 {@code leftPos/topPos}；
     * 渲染、tooltip 命中与鼠标相对坐标全部以它为基准，不再直接使用面板左上角。
     */
    private record ModuleFrame(ModdingPageLayout layout, int originX, int originY) {
        /** 绝对 GUI 鼠标 X → 盒内本地坐标 X。 */
        int relX(int mouseX) {
            return mouseX - this.originX;
        }

        /** 绝对 GUI 鼠标 Y → 盒内本地坐标 Y。 */
        int relY(int mouseY) {
            return mouseY - this.originY;
        }

        /** 绝对浮点 GUI 鼠标 X → 盒内本地整数坐标 X（向下取整，与原版槽位命中一致）。 */
        int relX(double mouseX) {
            return (int) Math.floor(mouseX) - this.originX;
        }

        /** 绝对浮点 GUI 鼠标 Y → 盒内本地整数坐标 Y（向下取整）。 */
        int relY(double mouseY) {
            return (int) Math.floor(mouseY) - this.originY;
        }
    }

    /**
     * 取当前帧生效的 XLCC 模块视图：只有库解析结果确认本模块生效（{@code resolution.isModuleActive}）、
     * 能取到分配给本模块的盒矩形（{@code resolution.moduleBox(id())}）、自己的三个槽组结构与尺寸仍满足、
     * 且本地几何可计算时才返回；否则返回 {@code null}（XLCC 不画任何 UI / 不消费输入）。
     */
    @Nullable
    private ModuleFrame resolveFrame(@Nullable WeaponModPanelView ctx) {
        if (ctx == null || ctx.resolution() == null || !ctx.resolution().isModuleActive(id())
                || local == null && !hasExpectedOwnGroups()) {
            return null;
        }
        WeaponModPanelModuleBox box = ctx.resolution().moduleBox(id());
        if (box == null) {
            return null;
        }
        ModdingPageLayout layout = grid != null ? grid : ModdingPageLayout.compute(ctx.panelW(), ctx.panelH(), ctx.modInventoryX());
        if (layout == null) {
            return null;
        }
        return new ModuleFrame(layout, ctx.leftPos() + box.x(), ctx.topPos() + box.y());
    }

    /** XLCC 视觉槽位下标（0..7 normal 的 index、8 special、9 arcane）→ 当前注册表的全局 ordinal；无效返回 -1。 */
    private int xlccOrdinal(int visualIndex) {
        if (local != null) return visualIndex >= 0 && visualIndex < grid.count() ? visualIndex : -1;
        if (visualIndex < 0 || visualIndex >= ModdingPageLayout.MOD_SLOT_COUNT) {
            return -1;
        }
        if (visualIndex < ModdingPageLayout.NORMAL_COUNT) {
            return ModdingSlots.ordinalOf(ModdingSlots.idOf(ModdingSlots.ROLE_NORMAL), visualIndex);
        }
        if (visualIndex == ModdingPageLayout.SPECIAL_ORDINAL) {
            return ModdingSlots.ordinalOf(ModdingSlots.idOf(ModdingSlots.ROLE_SPECIAL), 0);
        }
        return ModdingSlots.ordinalOf(ModdingSlots.idOf(ModdingSlots.ROLE_ARCANE), 0);
    }

    /**
     * 指针（GUI 绝对坐标）是否落在 XLCC 模块滚动后的盒子与内容区滚动视口的交集内。
     * 仅用 0.3.1 已公开的 {@code moduleBox} / {@code frame.moduleTop()} / {@code frame.contentBottom()}，
     * 新库返回的 {@code moduleBox} 已带当前滚动偏移，因此这里得到的就是屏幕上的可见范围。
     */
    private boolean isPointerOverVisibleModule(WeaponModPanelView ctx, double mouseX, double mouseY) {
        if (ctx == null || ctx.resolution() == null) {
            return false;
        }
        WeaponModPanelModuleBox box = ctx.resolution().moduleBox(id());
        if (box == null) {
            return false;
        }
        WeaponModPanelFrame frame = ctx.frame();
        int visibleTop = ctx.topPos() + Math.max(box.y(), frame.moduleTop());
        int visibleBottom = ctx.topPos() + Math.min(box.y() + box.height(), frame.contentBottom());
        int left = ctx.leftPos() + box.x();
        int right = left + box.width();
        return mouseX >= left && mouseX < right && mouseY >= visibleTop && mouseY < visibleBottom;
    }

    // ================================================================== HUD 前景绘制（WIDGET_Z）

    @Override
    public void renderForeground(GuiGraphics g, WeaponModPanelView ctx, int mouseX, int mouseY,
                                  float partialTick) {
        if (g == null || ctx == null) {
            return;
        }
        ensureBound(ctx.menu());
        if (ctx.tab() != tab()) {
            return;
        }
        ModuleFrame frame = resolveFrame(ctx);
        TeshinShopMenu menu = ctx.menu();
        Font font = ctx.font();
        if (frame == null || menu == null || font == null) {
            return;
        }
        ItemStack weapon = menu.panelStack();
        if (weapon == null || weapon.isEmpty()) {
            // 空武器：不画槽位/状态/按钮/图标/角标，保留库的“空武器”提示。
            return;
        }
        ModdingPageLayout layout = frame.layout();
        // 盒原点：库分配的 moduleBox(id()) 面板相对坐标 + 面板左上角；本地布局坐标再叠加到它上面。
        int originX = frame.originX();
        int originY = frame.originY();
        int relX = frame.relX(mouseX);
        int relY = frame.relY(mouseY);

        // 槽位面板模块全权负责自己认领的 10 个槽位：库已跳过默认槽框/物品绘制，这里由 XLCC 自己画
        // （槽框配色/底图沿用槽组数据包定义，物品读客户端同步的菜单视图，原版点击/拖拽仍走真实 Slot）。
        drawOwnedSlots(g, ctx, menu, layout, originX, originY, relX, relY);

        HudSnapshot hud = snapshot(menu);
        if (local != null && !hud.summary().stateValid()) {
            g.drawString(font, Component.translatable("xlvlib.modding.msg.invalid"), originX + 4, originY + 6,
                    ModdingPalette.CAPACITY_OVER, false);
            return;
        }
        drawCapacityStatus(g, font, hud.summary(), layout, originX, originY);
        drawCatalystButton(g, font, menu, hud, layout, originX, originY, relX, relY);
        drawPolarityIcons(g, hud, layout, originX, originY, relX, relY);
        drawCapacityBadges(g, font, hud, layout, originX, originY);
    }

    /**
     * 绘制 XLCC 认领的 10 个槽位（8 普通 + 特殊 + 赋能）：槽框 + 分组底图 + 物品图标/数量装饰 + 悬停高亮。
     * 视觉与库默认真实槽位绘制保持一致：外缘悬停能量蓝辉光、1px 槽组边框色、16×16 槽组底色、可选 256 纹理整图缩放。
     * 槽位坐标按 XLCC 视觉下标取布局值，槽位内容按「槽组 id + 组内 index → 全局 ordinal」读取，不假设 ordinal 连续。
     */
    private void drawOwnedSlots(GuiGraphics g, WeaponModPanelView ctx, TeshinShopMenu menu,
                                       ModdingPageLayout layout, int originX, int originY, int relX, int relY) {
        Font font = ctx.font();
        for (int visual = 0; visual < layout.count(); visual++) {
            int ordinal = xlccOrdinal(visual);
            if (ordinal < 0) {
                continue;
            }
            int sx = layout.slotX(visual);
            int sy = layout.slotY(visual);
            int ax = originX + sx - 1;
            int ay = originY + sy - 1;
            boolean hovered = relX >= sx - 1 && relX < sx + 17 && relY >= sy - 1 && relY < sy + 17;
            if (hovered) {
                g.fill(ax - 1, ay - 1, ax + 19, ay + 19, ModdingPalette.SLOT_HOVER_GLOW);
            }
            WeaponModSlotGroup group = local == null ? WeaponModSlots.groupOfOrdinal(ordinal) : null;
            int border = group == null ? ModdingPalette.SLOT_BORDER
                    : (hovered ? group.hoverBorderColor() : group.borderColor());
            int fill = group == null ? ModdingPalette.SLOT_FILL
                    : (hovered ? group.hoverFillColor() : group.fillColor());
            g.fill(ax, ay, ax + ModdingPageLayout.SLOT_SIZE, ay + ModdingPageLayout.SLOT_SIZE, border);
            g.fill(ax + 1, ay + 1, ax + ModdingPageLayout.SLOT_SIZE - 1, ay + ModdingPageLayout.SLOT_SIZE - 1, fill);
            ResourceLocation slotTexture = group == null ? null : group.texture();
            if (slotTexture != null) {
                g.flush();
                g.blit(slotTexture, ax, ay, ModdingPageLayout.SLOT_SIZE, ModdingPageLayout.SLOT_SIZE,
                        0.0F, 0.0F, 256, 256, 256, 256);
            }
            ItemStack stack = menu.getSlot(menu.hostIndex() + 1 + ordinal).getItem();
            if (stack != null && !stack.isEmpty()) {
                g.renderItem(stack, originX + sx, originY + sy);
                g.renderItemDecorations(font, stack, originX + sx, originY + sy);
            }
        }
    }

    /** 容量状态行：已用/上限（绿/金/红）+ 空间允许时追加“超容/OVER”短词；无进度条。 */
    private static void drawCapacityStatus(GuiGraphics g, Font font, ModdingCapacity.Summary summary,
                                           ModdingPageLayout layout, int originX, int originY) {
        int color = capacityColor(summary);
        Component text = capacityText(summary);
        int capW = font.width(text);
        boolean showOver = overcapFits(font, summary, layout);
        int overW = showOver ? OVERCAP_GAP + font.width(Component.translatable("xlvlib.modding.overcap")) : 0;
        int x = originX + layout.hudCenterX() - (capW + overW) / 2;
        int y = originY + layout.statusTextY();
        g.drawString(font, text, x, y, color, false);
        if (showOver) {
            int overX = x + capW + OVERCAP_GAP;
            g.drawString(font, Component.translatable("xlvlib.modding.overcap"), overX, y,
                    ModdingPalette.CAPACITY_OVER, false);
        }
    }

    private static Component capacityText(ModdingCapacity.Summary summary) {
        return Component.translatable("xlvlib.modding.capacity", Long.toString(summary.used()),
                Long.toString(summary.capacity()));
    }

    private static int capacityColor(ModdingCapacity.Summary summary) {
        if (summary.used() < summary.capacity()) {
            return ModdingPalette.CAPACITY_OK;
        }
        if (summary.used() == summary.capacity()) {
            return ModdingPalette.CAPACITY_FULL;
        }
        return ModdingPalette.CAPACITY_OVER;
    }

    /** 只有超容且容量文字 + 间距 + “超容”短词能完全放进模块盒宽度时才追加短词。 */
    private static boolean overcapFits(Font font, ModdingCapacity.Summary summary, ModdingPageLayout layout) {
        if (!summary.overCapacity()) {
            return false;
        }
        int capW = font.width(capacityText(summary));
        int overW = font.width(Component.translatable("xlvlib.modding.overcap"));
        int totalW = capW + OVERCAP_GAP + overW;
        int left = layout.hudCenterX() - totalW / 2;
        return left >= 0 && left + totalW <= layout.availW();
    }

    /**
     * 武器槽上方 Catalyst 按钮：仅未催化、武器合法（{@link WeaponModCompatibility#isModifiable}）且状态 valid 时绘制。
     * enabled = !catalyzed &amp;&amp; 主背包 36 格催化剂≥1 &amp;&amp; !pending &amp;&amp; stateValid；
     * 材料不足/pending 是禁用态（灰底灰字、点击不发包），悬停由 tooltip 解释；
     * 已催化（已安装）时整颗按钮不再显示、不命中、不弹提示，只保留其下方的容量显示。
     */
    private void drawCatalystButton(GuiGraphics g, Font font, TeshinShopMenu menu, HudSnapshot hud,
                                    ModdingPageLayout layout, int originX, int originY, int relX, int relY) {
        if (!hud.summary().stateValid() || !isWeaponEligible(menu) || hud.summary().catalyzed()) {
            return;
        }
        boolean enabled = isCatalystEnabled(hud, menu);
        boolean hovered = enabled && layout.isOverButton(relX, relY);
        int background;
        int border;
        int textColor;
        if (enabled) {
            background = hovered ? ModdingPalette.BUTTON_HOVER_BG : ModdingPalette.BUTTON_BG;
            border = hovered ? ModdingPalette.BUTTON_HOVER_BORDER : ModdingPalette.BUTTON_BORDER;
            textColor = ModdingPalette.BUTTON_TEXT;
        } else {
            background = ModdingPalette.BUTTON_DISABLED_BG;
            border = ModdingPalette.BUTTON_DISABLED_BORDER;
            textColor = ModdingPalette.BUTTON_DISABLED_TEXT;
        }
        int x = originX + layout.buttonX();
        int y = originY + layout.buttonY();
        int w = layout.buttonW();
        int h = layout.buttonH();
        // 1px 暖金描边 + 象牙底；按钮在 WIDGET_Z（槽位物品之后）绘制。
        g.fill(x, y, x + w, y + h, border);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, background);
        Component label = menu.nativeActive()
                ? Component.translatable(menu.panelCatalyzeMaterial().getDescriptionId())
                : Component.translatable("xlvlib.modding.catalyze");
        int textW = font.width(label);
        g.drawString(font, label, x + (w - textW) / 2, y + (h - 8) / 2, textColor, false);
    }

    private boolean isCatalystEnabled(HudSnapshot hud, TeshinShopMenu menu) {
        ModdingCapacity.Summary summary = hud.summary();
        return menu.ready() && summary.stateValid() && isWeaponEligible(menu) && !summary.catalyzed()
                && hud.catalystCount() >= 1L && !isCatalystPending(menu);
    }

    /** 菜单武器格里的物品是否为服务端同样认可的可改装武器（非空、单枚、枪械/弓弩/合格近战）。 */
    private static boolean isWeaponEligible(TeshinShopMenu menu) {
        return menu != null && (menu.nativeActive() || WeaponModCompatibility.isModifiable(menu.panelStack()));
    }

    private boolean isCatalystPending(TeshinShopMenu menu) {
        return this.pendingCatalyzeRequestId >= 0 && this.pendingCatalyzeContainerId == menu.containerId;
    }

    /** 9 个极性格：普通 8 槽与特殊功能槽上方；赋能槽没有极性、不绘制也不可点击。 */
    private void drawPolarityIcons(GuiGraphics g, HudSnapshot hud, ModdingPageLayout layout,
                                          int originX, int originY, int relX, int relY) {
        for (int visual = 0; visual < layout.count(); visual++) {
            if (!layout.polarizable(visual)) continue;
            int ordinal = xlccOrdinal(visual);
            if (ordinal < 0) {
                continue;
            }
            int x = originX + layout.iconX(visual);
            int y = originY + layout.iconY(visual);
            ModdingPolarity polarity = hud.polarity(ordinal);
            if (layout.isOverIcon(visual, relX, relY)) {
                int accent = ModdingPalette.guiTint(polarity);
                int left = x - 1;
                int top = y - 1;
                int right = x + ModdingPageLayout.ICON_SIZE + 1;
                int bottom = y + ModdingPageLayout.ICON_SIZE + 1;
                g.fill(left, top, right, bottom, ModdingPalette.withAlpha(accent, ModdingPalette.ICON_HOVER_BG_ALPHA));
                drawOutline(g, left, top, right, bottom, accent);
            }
            PolarityIconRenderer.renderGui(g, polarity, x, y);
        }
    }

    private static void drawOutline(GuiGraphics g, int left, int top, int right, int bottom, int color) {
        g.fill(left, top, right, top + 1, color);
        g.fill(left, bottom - 1, right, bottom, color);
        g.fill(left, top + 1, left + 1, bottom - 1, color);
        g.fill(right - 1, top + 1, right, bottom - 1, color);
    }

    /**
     * 槽位容量角标：仅 normal(0..7)/special(8) 中“已安装卡 + 元数据合法 XLCC 卡 + 计入容量”的槽显示 actual；
     * 赋能(9)、非 XLCC 豁免卡、元数据缺失/非法、空槽一律不显示。角标在物品之后绘制，不遮上方极性格。
     */
    private void drawCapacityBadges(GuiGraphics g, Font font, HudSnapshot hud, ModdingPageLayout layout,
                                           int originX, int originY) {
        for (int visual = 0; visual < layout.count(); visual++) {
            // 覆盖全部 10 个内置视觉槽位（含 arcane）；是否显示角标完全由实际报价 countsTowardCapacity() 决定，跟随 ModdingSlots counted 配置
            int ordinal = xlccOrdinal(visual);
            if (ordinal < 0) {
                continue;
            }
            ItemStack card = hud.installed()[ordinal];
            if (card == null || card.isEmpty()) {
                continue;
            }
            if (local == null && !ModdingMetadataResolver.resolve(card).isValid()) {
                continue; // 非 XLCC 豁免，或 XLCC 元数据缺失/非法：不画数字角标
            }
            ModdingCapacity.SlotQuote quote = hud.summary().quote(ordinal);
            if (!quote.countsTowardCapacity()) {
                continue;
            }
            int background;
            int textColor;
            switch (quote.kind()) {
                case MATCHED -> {
                    background = ModdingPalette.BADGE_MATCHED_BG;
                    textColor = ModdingPalette.BADGE_MATCHED_TEXT;
                }
                case MISMATCHED -> {
                    background = ModdingPalette.BADGE_MISMATCHED_BG;
                    textColor = ModdingPalette.BADGE_MISMATCHED_TEXT;
                }
                case NEUTRAL -> {
                    background = ModdingPalette.BADGE_NEUTRAL_BG;
                    textColor = ModdingPalette.BADGE_NEUTRAL_TEXT;
                }
                default -> {
                    continue;
                }
            }
            String text = Long.toString(quote.actual());
            int textW = font.width(text);
            int badgeW = Math.max(BADGE_MIN_W, textW + BADGE_TEXT_PAD);
            if (local != null && badgeW > 18) continue;
            int right = originX + layout.slotX(visual) + BADGE_RIGHT_FROM_SLOT;
            int bottom = originY + layout.slotY(visual) + BADGE_BOTTOM_FROM_SLOT;
            int x = right - badgeW;
            int y = bottom - BADGE_H;
            g.fill(x, y, x + badgeW, y + BADGE_H, background);
            g.drawString(font, text, x + (badgeW - textW) / 2, y, textColor, false);
        }
    }

    // ================================================================== 扩展 tooltip（z≈550）

    @Override
    public void renderTooltip(GuiGraphics g, WeaponModPanelView ctx, int mouseX, int mouseY) {
        if (g == null || ctx == null) {
            return;
        }
        ensureBound(ctx.menu());
        if (ctx.tab() != tab()) {
            return;
        }
        if (this.chooser != null) {
            // 模态弹层打开时，遮罩下的极性格/按钮/容量悬停提示不再绘制（避免盖住弹层或透出）。
            return;
        }
        // 模块区可纵向滚动：盒子可能被视口裁掉一部分甚至完全滚出视口。库已按滚动后的盒子原点绘制/裁剪前景，
        // 这里只对「指针落在本模块当前可见矩形内」的情况做悬停命中，避免隐藏区域在页签/武器格/背包上错误弹出提示。
        if (!isPointerOverVisibleModule(ctx, mouseX, mouseY)) {
            return;
        }
        ModuleFrame frame = resolveFrame(ctx);
        TeshinShopMenu menu = ctx.menu();
        Font font = ctx.font();
        if (frame == null || menu == null || font == null) {
            return;
        }
        ItemStack weapon = menu.panelStack();
        if (weapon == null || weapon.isEmpty()) {
            return;
        }
        ModdingPageLayout layout = frame.layout();
        HudSnapshot hud = snapshot(menu);
        int relX = frame.relX(mouseX);
        int relY = frame.relY(mouseY);

        List<Component> lines = null;
        if (hud.summary().stateValid() && !hud.summary().catalyzed()
                && isWeaponEligible(menu) && layout.isOverButton(relX, relY)) {
            lines = catalystTooltip(hud, menu);
        }
        if (lines == null) {
            int visual = layout.iconAt(relX, relY);
            int ordinal = xlccOrdinal(visual);
            if (visual >= 0 && ordinal >= 0) {
                lines = polarityTooltip(hud, ordinal, visual);
            }
        }
        if (lines == null) {
            int hitWidth = capacityHitWidth(font, hud.summary(), layout);
            if (layout.isOverStatusText(relX, relY, hitWidth)) {
                lines = capacityTooltip(hud.summary());
            }
        }
        if (lines != null && !lines.isEmpty()) {
            drawExtensionTooltip(g, font, lines, mouseX, mouseY);
        }
    }

    /** 悬停极性格：极性名/未设置 → 点击说明 → 赋能槽附不参与容量结算。 */
    private List<Component> polarityTooltip(HudSnapshot hud, int ordinal,
                                                   int visualIndex) {
        List<Component> lines = new ArrayList<>(4);
        ModdingPolarity polarity = hud.polarity(ordinal);
        if (polarity == null || polarity.isNone()) {
            lines.add(Component.translatable("xlvlib.tooltip.polarity_empty"));
        } else {
            lines.add(Component.translatable("xlvlib.tooltip.mod_polarity",
                    Component.translatable(polarity.translationKey())));
        }
        int role = visualIndex < ModdingPageLayout.SPECIAL_ORDINAL ? ModdingSlots.ROLE_NORMAL
                : (visualIndex == ModdingPageLayout.SPECIAL_ORDINAL ? ModdingSlots.ROLE_SPECIAL : ModdingSlots.ROLE_ARCANE);
        boolean counted = local != null ? local.slots().get(ordinal).polarizable() : ModdingSlots.isCountedRole(role);
        if (counted) {
            lines.add(Component.translatable("xlvlib.tooltip.click_set"));
        }
        if (!counted) {
            lines.add(Component.translatable("xlvlib.tooltip.arcane_exempt"));
        }
        return lines;
    }

    /**
     * 悬停 Catalyst 按钮：已催化 / 材料不足（需要 1、持有 N）/ 可催化（作用、消耗、持有数）。
     * lang 里的多行提示按显式 '\n' 拆成独立 tooltip 行，不依赖原版对换行符的排版行为。
     */
    private List<Component> catalystTooltip(HudSnapshot hud, TeshinShopMenu menu) {
        ModdingCapacity.Summary summary = hud.summary();
        Component line;
        if (local != null) {
            Component material = Component.translatable(menu.panelCatalyzeMaterial().getDescriptionId());
            line = Component.translatable("xlvlib.modding.native.cost_item", material, Long.toString(hud.catalystCount()));
        } else if (summary.catalyzed()) {
            line = Component.translatable("xlvlib.modding.catalyst.tip_done");
        } else if (hud.catalystCount() <= 0L) {
            line = Component.translatable("xlvlib.modding.catalyst.tip_no_material",
                    Long.toString(hud.catalystCount()));
        } else {
            line = Component.translatable("xlvlib.modding.catalyst.tip_ready", Long.toString(hud.catalystCount()));
        }
        String resolved = line.getString();
        if (resolved.indexOf('\n') < 0) {
            return List.of(line);
        }
        String[] parts = resolved.split("\n", -1);
        List<Component> lines = new ArrayList<>(parts.length);
        for (String part : parts) {
            String trimmed = part.endsWith("\r") ? part.substring(0, part.length() - 1) : part;
            if (!trimmed.isEmpty()) {
                lines.add(Component.literal(trimmed));
            }
        }
        return lines;
    }

    /** 悬停容量汇总：当前 已用/上限 + 现有 lang 的灰字说明（赋能槽不参与容量结算）。 */
    private List<Component> capacityTooltip(ModdingCapacity.Summary summary) {
        List<Component> lines = new ArrayList<>(2);
        lines.add(capacityText(summary));
        // 仅当确有任一角色槽组被配置为不计费时提示“不参与容量结算”（默认 arcane 不计费）；全部计费时不显示
        if (local != null || !ModdingSlots.isCountedRole(ModdingSlots.ROLE_NORMAL) || !ModdingSlots.isCountedRole(ModdingSlots.ROLE_SPECIAL)
                || !ModdingSlots.isCountedRole(ModdingSlots.ROLE_ARCANE)) {
            lines.add(Component.translatable("xlvlib.tooltip.arcane_exempt"));
        }
        return lines;
    }

    /** 容量汇总可悬停文字的实际像素宽（容量文字，加上确实画出来的“超容”短词）。 */
    private static int capacityHitWidth(Font font, ModdingCapacity.Summary summary, ModdingPageLayout layout) {
        int width = font.width(capacityText(summary));
        if (overcapFits(font, summary, layout)) {
            width += OVERCAP_GAP + font.width(Component.translatable("xlvlib.modding.overcap"));
        }
        return width;
    }

    /** flush → pushPose z≈550 → renderTooltip → flush → popPose（finally 保证姿态栈平衡）。 */
    private static void drawExtensionTooltip(GuiGraphics g, Font font, List<Component> lines,
                                              int mouseX, int mouseY) {
        g.flush();
        g.pose().pushPose();
        try {
            g.pose().translate(0.0D, 0.0D, EXT_TOOLTIP_Z);
            g.renderTooltip(font, lines, Optional.empty(), mouseX, mouseY);
        } finally {
            g.flush();
            g.pose().popPose();
        }
    }

    // ================================================================== 输入（HUD 按钮/极性格 + 模态弹层）

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button, WeaponModPanelView ctx) {
        if (ctx == null) {
            return false;
        }
        ensureBound(ctx.menu());
        if (ctx.tab() != tab()) {
            return false;
        }
        if (this.chooser != null) {
            // 有弹层：任何按键/位置都模态消费，不穿透到槽位、背包、按钮或属性栏拖拽。
            return handleChooserClick(ctx, mouseX, mouseY, button);
        }
        if (button != 0) {
            return false;
        }
        // 非模态时只响应本模块滚动后可见矩形内的点击；被视口裁掉的按钮/极性格不可命中。
        if (!isPointerOverVisibleModule(ctx, mouseX, mouseY)) {
            return false;
        }
        ModuleFrame frame = resolveFrame(ctx);
        TeshinShopMenu menu = ctx.menu();
        if (frame == null || menu == null) {
            return false;
        }
        ItemStack weapon = menu.panelStack();
        if (weapon == null || weapon.isEmpty()) {
            return false;
        }
        ModdingPageLayout layout = frame.layout();
        int relX = frame.relX(mouseX);
        int relY = frame.relY(mouseY);

        if (layout.isOverButton(relX, relY)) {
            HudSnapshot hud = snapshot(menu);
            if (!hud.summary().stateValid() || !isWeaponEligible(menu) || hud.summary().catalyzed()) {
                return false; // 按钮未显示（状态损坏、武器不可改装或已催化不再显示）
            }
            if (isCatalystEnabled(hud, menu)) {
                var request = menu.request();
                if (request == null) return true;
                int requestId = request.requestId();
                this.pendingCatalyzeRequestId = requestId;
                this.pendingCatalyzeContainerId = menu.containerId;
                // 只发意图与请求序号；材料/状态/扣料/写 NBT 全部由服务端权威处理。
                ModdingNet.sendCatalyze(request);
            }
            // 按钮可见时（无论可用/禁用/pending）都消费点击，避免穿透到下层。
            return true;
        }
        // 极性格命中返回 XLCC 视觉下标（0..9），映射回当前注册表的全局 ordinal 再处理
        int visual = layout.iconAt(relX, relY);
        int ordinal = xlccOrdinal(visual);
        if (visual >= 0 && ordinal >= 0) {
            return handlePolarityIconClick(menu, ordinal);
        }
        return false;
    }

    /**
     * 极性格点击处理：损坏态给无效提示；任意槽位（含已安装改装件的槽位）都可打开极性选择弹层
     * （初值：current = 该槽当前极性，selected = current；空白槽均为 none）。
     * 返回 true 表示这次点击归扩展处理。
     */
    private boolean handlePolarityIconClick(TeshinShopMenu menu, int ordinal) {
        ItemStack weapon = menu.panelStack();
        if (weapon == null || weapon.isEmpty()) {
            return false;
        }
        if (!menu.ready()) return true;
        if (local != null) {
            var spec = local.slots().get(ordinal);
            var view = local.adapter().inspect(weapon.copy());
            if (view.status() == NativeHostAdapter.Status.OK && spec.polarizable() && !view.slots().get(ordinal).locked())
                chooser = new Chooser(ordinal, spec.group(), -1, spec.index(), view.slots().get(ordinal).polarity());
            return true;
        }
        WeaponModdingState state = ModdingStateNbt.read(weapon);
        if (!state.isValid()) {
            ModdingClientHandler.showActionBar(Component.translatable("xlvlib.modding.msg.invalid"));
            return true;
        }
        if (isPolarityPending(menu)) {
            // 上一次极化请求仍在等待结果（例如等待中取消后）：不叠加新弹层，等终态后再操作。
            return true;
        }
        WeaponModSlotGroup slotGroup = WeaponModSlots.groupOfOrdinal(ordinal);
        if (slotGroup == null) {
            return true;
        }
        int groupIndex = ModdingSlots.groupIndex(slotGroup.id());
        int index = WeaponModSlots.indexInGroup(ordinal);
        if (groupIndex < 0 || index < 0 || index >= state.count(groupIndex) || index >= slotGroup.count()) {
            ModdingClientHandler.showActionBar(Component.translatable("xlvlib.modding.msg.invalid"));
            return true;
        }
        // 与服务端 ModdingServerHandler.setPolarity 同口径：只有被配置为计入容量的角色槽组才可设置/更换极性；未计费角色直接提示并拒绝打开弹层
        if (!ModdingSlots.isCountedRole(groupIndex)) {
            ModdingClientHandler.showActionBar(Component.translatable("xlvlib.tooltip.arcane_exempt"));
            return true;
        }
        ModdingPolarity current = state.polarity(groupIndex, index);
        this.chooser = new Chooser(ordinal, slotGroup.id(), groupIndex, index, current);
        return true;
    }

    /**
     * 弹层模态点击：左键选项选择（等待结果时不改选择）；取消/确认按钮；点面板外只关弹层不发包。
     * 右键/中键与面板内其它位置只消费。等待结果时确认无效（防连点），取消/点外仍可关闭 UI（pending 保留等结果提示）。
     */
    private boolean handleChooserClick(WeaponModPanelView ctx, double mouseX, double mouseY, int button) {
        Chooser active = this.chooser;
        if (active == null) {
            return true;
        }
        TeshinShopMenu menu = ctx.menu();
        int originX = chooserOriginX(ctx);
        int originY = chooserOriginY(ctx);
        int mx = (int) Math.floor(mouseX);
        int my = (int) Math.floor(mouseY);
        if (!insideRect(mx, my, originX, originY, CHOOSER_W, CHOOSER_H)) {
            closeChooserOnly();
            return true;
        }
        if (button != 0 || menu == null) {
            return true;
        }
        boolean pending = isPolarityPending(menu);
        int option = optionIndexAt(mx, my, originX, originY);
        if (option >= 0) {
            if (!pending) {
                active.selected = SELECTABLE_POLARITIES[option];
                active.errorKey = null;
            }
            return true;
        }
        if (insideRect(mx, my, originX + CHOOSER_CANCEL_X, originY + CHOOSER_BUTTON_Y,
                CHOOSER_BUTTON_W, CHOOSER_BUTTON_H)) {
            closeChooserOnly();
            return true;
        }
        if (insideRect(mx, my, originX + CHOOSER_CONFIRM_X, originY + CHOOSER_BUTTON_Y,
                CHOOSER_BUTTON_W, CHOOSER_BUTTON_H)) {
            if (!pending) {
                active.errorKey = null;
                confirmPolarity(menu);
            }
            return true;
        }
        return true;
    }

    /** 有弹层时鼠标释放一律消费，避免误触库的槽位/拖拽释放逻辑。 */
    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button, WeaponModPanelView ctx) {
        if (ctx == null) {
            return false;
        }
        ensureBound(ctx.menu());
        if (ctx.tab() != tab()) {
            return false;
        }
        return this.chooser != null;
    }

    /** 有弹层时滚轮消费，不滚动左侧属性栏。 */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY, WeaponModPanelView ctx) {
        if (ctx == null) {
            return false;
        }
        ensureBound(ctx.menu());
        if (ctx.tab() != tab()) {
            return false;
        }
        return this.chooser != null;
    }

    /**
     * 新库（带模块区滚动的 XLVLib 0.3.2）{@code ClientWeaponModPanelModule#isModalActive} 的运行时覆写：极性选择弹层打开时，
     * 即使指针在 XLCC 模块可见区域之外（弹层居中覆盖整个面板，选项/取消/确认/点外关闭都可能落在盒子外），
     * 也必须继续接收鼠标点击/滚轮/松开。此处不加 {@code @Override}，源码可继续用 0.3.1 发布构件编译；
     * 运行时由新库的接口默认方法按虚分派命中本方法。
     */
    public boolean isModalActive(@Nullable WeaponModPanelView ctx) {
        if (ctx == null) {
            return false;
        }
        ensureBound(ctx.menu());
        return ctx.tab() == tab() && this.chooser != null;
    }

    /** 有弹层时任意键先被模态消费；Esc 只关弹层不发包（再按一次才由库交给原版关闭界面）。 */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers, WeaponModPanelView ctx) {
        if (ctx == null) {
            return false;
        }
        ensureBound(ctx.menu());
        if (ctx.tab() != tab() || this.chooser == null) {
            return false;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            closeChooserOnly();
        }
        return true;
    }

    /**
     * 确认：再次核对全部可用条件后只发意图包 {@code SetPolarityC2S(requestId, containerId, group, index, selected.networkId())}，
     * 并记下 pending（awaiting）防止连点。客户端不写 NBT、不扣料、不预测结果。
     */
    private void confirmPolarity(TeshinShopMenu menu) {
        Chooser active = this.chooser;
        if (active == null || menu == null || isPolarityPending(menu)) {
            return;
        }
        ItemStack weapon = menu.panelStack();
        if (weapon == null || weapon.isEmpty()) {
            closeChooserOnly();
            return;
        }
        HudSnapshot state = snapshot(menu);
        long heldForma = countForma();
        if (!canConfirmPolarity(menu, weapon, state, heldForma, active, false)) {
            return;
        }
        ModdingPolarity target = active.selected;
        var request = menu.request();
        if (request == null) return;
        int requestId = request.requestId();
        this.pendingPolarityRequestId = requestId;
        this.pendingPolarityContainerId = menu.containerId;
        this.pendingPolarityTarget = target;
        active.errorKey = null;
        try {
            ModdingNet.sendSetPolarity(request, active.group, active.index, target.networkId());
        } catch (RuntimeException failure) {
            // 发送失败（如连接已断开）：回滚 awaiting，不留下永远等不到结果的 pending。
            this.pendingPolarityRequestId = -1;
            this.pendingPolarityContainerId = -1;
            this.pendingPolarityTarget = ModdingPolarity.NONE;
            throw failure;
        }
    }

    /**
     * 确认按钮可用条件（全部实时只读）：非 awaiting、选中项为六种有效极性之一且不等于当前极性、
     * 主背包 Forma ≥ 1、武器仍非空且 XLCC 状态合法（目标槽已安装改装件也不阻止确认）。
     * 服务端仍会独立重查材料/状态并权威裁决；改后容量不足时由服务端自动卸下该槽改装件。
     */
    private static boolean canConfirmPolarity(@Nullable TeshinShopMenu menu, @Nullable ItemStack weapon,
                                               @Nullable HudSnapshot state, long heldForma,
                                               @Nullable Chooser active, boolean pending) {
        if (pending || menu == null || active == null || weapon == null || weapon.isEmpty()) {
            return false;
        }
        if (!menu.ready() || state == null || !state.summary.stateValid()) {
            return false;
        }
        ModdingPolarity selected = active.selected;
        if (selected == null || !selected.isSelectable() || selected == ModdingPolarity.NONE) {
            return false;
        }
        ModdingPolarity current = state.polarity(active.ordinal);
        if (selected == current) {
            return false;
        }
        if (heldForma < 1L) {
            return false;
        }
        return true;
    }

    /** 实时统计玩家主背包 + 快捷栏（Inventory.items 前 36 格）的 Forma 总数；仅用于展示与确认可用态。 */
    private static long countForma() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.player == null) {
            return 0L;
        }
        return ModdingMaterials.count(minecraft.player.getInventory().items, LibContent.FORMA.get());
    }

    // ================================================================== 服务端结果（催化 / 设置极性）

    /**
     * 处理服务端回传的催化终态。仅当 requestId 与 containerId 都与当前 pending 完全匹配才接受；
     * 旧请求/已关闭界面/未打开界面时静默忽略，不崩溃。不改任何物品 NBT：OK 后的“已催化/上限 60”
     * 完全由服务端同步的武器 NBT 驱动下一帧 HUD。
     */
    public void onCatalyzeResult(int requestId, int containerId, @Nullable ModdingResultS2CPacket.Status status) {
        if (status == null) {
            return;
        }
        if (this.pendingCatalyzeRequestId < 0 || requestId != this.pendingCatalyzeRequestId
                || containerId != this.pendingCatalyzeContainerId) {
            return; // 过期/不匹配的响应
        }
        this.pendingCatalyzeRequestId = -1;
        this.pendingCatalyzeContainerId = -1;
        String key;
        ChatFormatting color;
        switch (status) {
            case OK -> {
                key = local == null ? "xlvlib.modding.msg.catalyzed" : "xlvlib.modding.catalyzed";
                color = ChatFormatting.GREEN;
            }
            case ALREADY_CATALYZED -> {
                key = local == null ? "xlvlib.modding.msg.already_catalyzed" : "xlvlib.modding.catalyzed";
                color = ChatFormatting.GOLD;
            }
            case NO_CATALYST -> {
                key = "xlvlib.modding.msg.no_catalyst";
                color = ChatFormatting.RED;
            }
            default -> {
                key = "xlvlib.modding.msg.invalid";
                color = ChatFormatting.RED;
            }
        }
        ModdingClientHandler.showActionBar(Component.translatable(key).withStyle(color));
    }

    /**
     * 处理服务端回传的极性设置终态（{@code ACTION_SET_POLARITY}）。仅当 requestId 与 containerId 都与当前 pending
     * 完全匹配才接受；旧请求/不匹配响应静默忽略，绝不误关新弹层。匹配后清 pending，再按状态处理：
     * <ul>
     *   <li>{@code OK}：动作栏绿字 {@code xlcc.modding.msg.polarized}（带目标极性名）并关弹层；物品 NBT/背包由服务端同步；</li>
     *   <li>{@code NO_CHANGE}：关弹层、不扣料，动作栏提示；</li>
     *   <li>{@code NO_FORMA}：动作栏红字、不扣料；弹层保留，并在弹层信息行位置显示红字直到玩家改选/取消；</li>
     *   <li>{@code SLOT_OCCUPIED}：历史状态（新服务端不再返回，旧服务端兼容），关弹层、不扣料并提示；</li>
     *   <li>其他失败/未知状态：关弹层、不扣料，红字通用失败提示。</li>
     * </ul>
     * 本方法只清 pending / 关弹层 / 提示，不写任何 NBT、不扣物预测。
     */
    public void onSetPolarityResult(int requestId, int containerId, @Nullable ModdingResultS2CPacket.Status status) {
        if (status == null) {
            return;
        }
        if (this.pendingPolarityRequestId < 0 || requestId != this.pendingPolarityRequestId
                || containerId != this.pendingPolarityContainerId) {
            return; // 过期/不匹配的响应
        }
        ModdingPolarity target = this.pendingPolarityTarget == null
                ? ModdingPolarity.NONE : this.pendingPolarityTarget;
        this.pendingPolarityRequestId = -1;
        this.pendingPolarityContainerId = -1;
        this.pendingPolarityTarget = ModdingPolarity.NONE;
        Component message;
        switch (status) {
            case OK -> {
                closeChooserOnly();
                message = Component.translatable("xlvlib.modding.msg.polarized",
                        Component.translatable(target.translationKey())).withStyle(ChatFormatting.GREEN);
            }
            case NO_CHANGE -> {
                closeChooserOnly();
                message = Component.translatable("xlvlib.modding.msg.no_change").withStyle(ChatFormatting.GOLD);
            }
            case NO_FORMA -> {
                // 保留弹层（若仍在）：材料行位置红字提示；若等待中已被取消则只给动作栏红字。
                if (this.chooser != null) {
                    this.chooser.errorKey = "xlvlib.modding.msg.no_forma";
                }
                message = Component.translatable("xlvlib.modding.msg.no_forma").withStyle(ChatFormatting.RED);
            }
            case SLOT_OCCUPIED -> {
                closeChooserOnly();
                message = Component.translatable("xlvlib.modding.msg.slot_occupied").withStyle(ChatFormatting.RED);
            }
            default -> {
                closeChooserOnly();
                message = Component.translatable("xlvlib.modding.msg.invalid").withStyle(ChatFormatting.RED);
            }
        }
        ModdingClientHandler.showActionBar(message);
    }

    // ================================================================== 模态弹层绘制（OVERLAY_Z=600）

    /**
     * 极性选择弹层：仅在 TAB_MOD、当前菜单武器非空、结构仍采用 XLCC 分散布局且已有打开状态时绘制。
     * 先 flush，再抬 z=600：面板范围淡暗遮罩 → 象牙底/暖金边弹层 → 标题 → 2×3 选项 → 材料信息行 → 取消/确认按钮；
     * 最后无条件 flush + popPose。弹层期间 HUD 扩展提示（z≈550）被抑制，库的物品提示被遮罩压暗。
     */
    @Override
    public void renderOverlay(GuiGraphics g, WeaponModPanelView ctx, int mouseX, int mouseY, float partialTick) {
        if (g == null || ctx == null) {
            return;
        }
        ensureBound(ctx.menu());
        if (ctx.tab() != tab()) {
            return;
        }
        Chooser active = this.chooser;
        if (active == null) {
            return;
        }
        TeshinShopMenu menu = ctx.menu();
        Font font = ctx.font();
        if (menu == null || font == null) {
            return;
        }
        if (resolveFrame(ctx) == null) {
            closeChooserOnly(); // 本模块不再生效/几何不可用：关闭弹层（解析失败会直接抛异常）
            return;
        }
        ItemStack weapon = menu.panelStack();
        if (weapon == null || weapon.isEmpty()) {
            closeChooserOnly();
            return;
        }
        HudSnapshot state = snapshot(menu);
        if (state.summary.stateValid()) {
            active.current = state.polarity(active.ordinal);
        }
        long heldForma = countForma();
        boolean pending = isPolarityPending(menu);
        int originX = chooserOriginX(ctx);
        int originY = chooserOriginY(ctx);
        g.flush();
        g.pose().pushPose();
        try {
            g.pose().translate(0.0D, 0.0D, OVERLAY_Z);
            // 遮罩只铺面板范围（alpha 0x50），再画 176×136 弹层：1px 暖金描边 + 象牙底。
            g.fill(ctx.leftPos(), ctx.topPos(), ctx.leftPos() + ctx.panelW(), ctx.topPos() + ctx.panelH(),
                    ModdingPalette.OVERLAY_MASK);
            g.fill(originX, originY, originX + CHOOSER_W, originY + CHOOSER_H, ModdingPalette.CHOOSER_BORDER);
            g.fill(originX + 1, originY + 1, originX + CHOOSER_W - 1, originY + CHOOSER_H - 1,
                    ModdingPalette.CHOOSER_BG);
            Component title = Component.translatable("xlvlib.modding.chooser.title");
            g.drawString(font, title, originX + (CHOOSER_W - font.width(title)) / 2, originY + CHOOSER_TITLE_Y,
                    ModdingPalette.CHOOSER_TITLE, false);
            drawChooserOptions(g, font, active, originX, originY, mouseX, mouseY);
            drawChooserInfoLine(g, font, active, heldForma, originX, originY);
            drawChooserButtons(g, font, menu, weapon, state, active, heldForma, pending, originX, originY,
                    mouseX, mouseY);
        } finally {
            g.flush();
            g.pose().popPose();
        }
    }

    /** 六个选项：2 列 × 3 行，按枚举顺序；每格左侧 12×12 亮色 tint 图标、右侧名称；标出当前/选中/悬停。 */
    private static void drawChooserOptions(GuiGraphics g, Font font, Chooser active, int originX, int originY,
                                           int mouseX, int mouseY) {
        int count = Math.min(SELECTABLE_POLARITIES.length, CHOOSER_COLS * 3);
        for (int i = 0; i < count; i++) {
            ModdingPolarity polarity = SELECTABLE_POLARITIES[i];
            int col = i % CHOOSER_COLS;
            int row = i / CHOOSER_COLS;
            int cellX = originX + CHOOSER_GRID_X + col * CHOOSER_COL_PITCH;
            int cellY = originY + CHOOSER_GRID_Y + row * CHOOSER_ROW_PITCH;
            boolean selected = polarity == active.selected;
            boolean current = polarity == active.current;
            boolean hovered = insideRect(mouseX, mouseY, cellX, cellY, CHOOSER_CELL_W, CHOOSER_CELL_H);
            int border;
            int background;
            if (selected) {
                border = ModdingPalette.CHOOSER_OPTION_SELECTED_BORDER;
                background = ModdingPalette.CHOOSER_OPTION_SELECTED_BG;
            } else if (current) {
                border = ModdingPalette.CHOOSER_CURRENT_BORDER;
                background = hovered ? ModdingPalette.CHOOSER_OPTION_HOVER_BG : ModdingPalette.CHOOSER_OPTION_BG;
            } else if (hovered) {
                border = ModdingPalette.CHOOSER_CURRENT_BORDER;
                background = ModdingPalette.CHOOSER_OPTION_HOVER_BG;
            } else {
                border = ModdingPalette.CHOOSER_OPTION_BORDER;
                background = ModdingPalette.CHOOSER_OPTION_BG;
            }
            g.fill(cellX, cellY, cellX + CHOOSER_CELL_W, cellY + CHOOSER_CELL_H, border);
            g.fill(cellX + 1, cellY + 1, cellX + CHOOSER_CELL_W - 1, cellY + CHOOSER_CELL_H - 1, background);
            PolarityIconRenderer.renderBright(g, polarity, cellX + CHOOSER_ICON_DX, cellY + CHOOSER_ICON_DY,
                    PolarityIconRenderer.CHOOSER_SIZE);
            Component name = Component.translatable(polarity.translationKey());
            int nameColor = selected ? ModdingPalette.CHOOSER_TITLE : ModdingPalette.CHOOSER_TEXT;
            if (current) {
                // 当前槽已有极性：名称下方一行深金“当前/Current”小字（中英文都能放进 74px 格）。
                g.drawString(font, name, cellX + CHOOSER_TEXT_DX, cellY + CHOOSER_CURRENT_NAME_DY, nameColor, false);
                g.drawString(font, Component.translatable("xlvlib.modding.chooser.current"),
                        cellX + CHOOSER_TEXT_DX, cellY + CHOOSER_CURRENT_TAG_DY,
                        ModdingPalette.CHOOSER_CURRENT_TEXT, false);
            } else {
                g.drawString(font, name, cellX + CHOOSER_TEXT_DX,
                        cellY + (CHOOSER_CELL_H - FONT_LINE_HEIGHT) / 2, nameColor, false);
            }
        }
    }

    /**
     * 信息行（居中 oy+99）：实时 Forma 持有数；≥1 深绿、0 深红。服务端回 NO_FORMA 且弹层保留时，同一位置改为
     * 红字错误提示，直到玩家改选/再次确认/取消。
     */
    private static void drawChooserInfoLine(GuiGraphics g, Font font, Chooser active, long heldForma,
                                            int originX, int originY) {
        Component info;
        int color;
        if (active.errorKey != null) {
            info = Component.translatable(active.errorKey);
            color = ModdingPalette.CHOOSER_TEXT_ERROR;
        } else {
            MutableComponent line = Component.translatable("xlvlib.modding.chooser.need_forma");
            line.append(CHOOSER_INFO_SEPARATOR);
            line.append(Component.translatable("xlvlib.modding.chooser.held", Long.toString(heldForma)));
            info = line;
            color = heldForma >= 1L ? ModdingPalette.CHOOSER_TEXT_OK : ModdingPalette.CHOOSER_TEXT_ERROR;
        }
        g.drawString(font, info, originX + (CHOOSER_W - font.width(info)) / 2, originY + CHOOSER_INFO_Y, color, false);
    }

    /** 底部按钮（oy+112，高 16）：取消 x=ox+24，确认 x=ox+96，各宽 56。等待结果/条件不满足时确认呈禁用样式且点击无效。 */
    private static void drawChooserButtons(GuiGraphics g, Font font, TeshinShopMenu menu, ItemStack weapon,
                                           HudSnapshot state, Chooser active, long heldForma, boolean pending,
                                           int originX, int originY, int mouseX, int mouseY) {
        int buttonY = originY + CHOOSER_BUTTON_Y;
        int cancelX = originX + CHOOSER_CANCEL_X;
        boolean cancelHovered = insideRect(mouseX, mouseY, cancelX, buttonY, CHOOSER_BUTTON_W, CHOOSER_BUTTON_H);
        drawChooserButton(g, font, cancelX, buttonY, CHOOSER_BUTTON_W, CHOOSER_BUTTON_H,
                Component.translatable("xlvlib.modding.chooser.cancel"),
                cancelHovered ? ModdingPalette.CHOOSER_CURRENT_BORDER : ModdingPalette.CHOOSER_BORDER,
                cancelHovered ? ModdingPalette.CHOOSER_OPTION_HOVER_BG : ModdingPalette.CHOOSER_OPTION_BG,
                ModdingPalette.CHOOSER_TEXT);
        int confirmX = originX + CHOOSER_CONFIRM_X;
        boolean enabled = canConfirmPolarity(menu, weapon, state, heldForma, active, pending);
        boolean confirmHovered = enabled
                && insideRect(mouseX, mouseY, confirmX, buttonY, CHOOSER_BUTTON_W, CHOOSER_BUTTON_H);
        int border;
        int background;
        int textColor;
        if (enabled) {
            border = ModdingPalette.CHOOSER_CONFIRM_BORDER;
            background = confirmHovered
                    ? ModdingPalette.CHOOSER_CONFIRM_HOVER_BG : ModdingPalette.CHOOSER_CONFIRM_BG;
            textColor = ModdingPalette.CHOOSER_CONFIRM_TEXT;
        } else {
            // 禁用态同时覆盖 awaiting（等待服务端结果，防连点）。
            border = ModdingPalette.CHOOSER_CONFIRM_DISABLED_BORDER;
            background = ModdingPalette.CHOOSER_CONFIRM_DISABLED_BG;
            textColor = ModdingPalette.CHOOSER_CONFIRM_DISABLED_TEXT;
        }
        drawChooserButton(g, font, confirmX, buttonY, CHOOSER_BUTTON_W, CHOOSER_BUTTON_H,
                Component.translatable("xlvlib.modding.chooser.confirm"), border, background, textColor);
    }

    private static void drawChooserButton(GuiGraphics g, Font font, int x, int y, int w, int h, Component label,
                                          int border, int background, int textColor) {
        g.fill(x, y, x + w, y + h, border);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, background);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + (h - FONT_LINE_HEIGHT) / 2, textColor, false);
    }

    /** 弹层左上角 GUI 绝对 X = leftPos + floor((panelW - 176) / 2)。 */
    private static int chooserOriginX(WeaponModPanelView ctx) {
        return ctx.leftPos() + Math.floorDiv(ctx.panelW() - CHOOSER_W, 2);
    }

    /** 弹层左上角 GUI 绝对 Y = topPos + floor((panelH - 136) / 2)。 */
    private static int chooserOriginY(WeaponModPanelView ctx) {
        return ctx.topPos() + Math.floorDiv(ctx.panelH() - CHOOSER_H, 2);
    }

    /** 命中的选项下标（0..5，按 {@link #SELECTABLE_POLARITIES} 顺序）；无命中返回 -1。 */
    private static int optionIndexAt(int mouseX, int mouseY, int originX, int originY) {
        int count = Math.min(SELECTABLE_POLARITIES.length, CHOOSER_COLS * 3);
        for (int i = 0; i < count; i++) {
            int col = i % CHOOSER_COLS;
            int row = i / CHOOSER_COLS;
            int cellX = originX + CHOOSER_GRID_X + col * CHOOSER_COL_PITCH;
            int cellY = originY + CHOOSER_GRID_Y + row * CHOOSER_ROW_PITCH;
            if (insideRect(mouseX, mouseY, cellX, cellY, CHOOSER_CELL_W, CHOOSER_CELL_H)) {
                return i;
            }
        }
        return -1;
    }

    /** 半开矩形命中：[left, left+w) × [top, top+h)。 */
    private static boolean insideRect(int x, int y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    // ================================================================== 生命周期

    @Override
    public void onTabChanged(int oldTab, int newTab, WeaponModPanelView ctx) {
        if (ctx == null) {
            clearTransientState();
            return;
        }
        ensureBound(ctx.menu());
        if (oldTab != tab() || newTab != tab()) {
            clearTransientState();
        }
    }

    @Override
    public void onScreenClosed(WeaponModPanelView ctx) {
        clearTransientState();
        this.boundMenu = null;
    }

    /** 菜单实例变化时清理全部临时请求状态（含极性选择弹层/pending）。 */
    private void ensureBound(@Nullable TeshinShopMenu menu) {
        if (this.boundMenu != menu || menu != null && boundRevision != menu.context().revision()) {
            boundRevision = menu == null ? -1 : menu.context().revision();
            clearTransientState();
            this.boundMenu = menu;
        }
    }

    /** 只关闭弹层选择状态（不发包、不清 pending）：取消/点外/Esc/终态结果/结构失效时使用。 */
    private void closeChooserOnly() {
        this.chooser = null;
    }

    /** 是否已有等待服务端结果的极性请求（与当前菜单 containerId 匹配）；等待期间确认禁用防连点。 */
    private boolean isPolarityPending(@Nullable TeshinShopMenu menu) {
        return menu != null && this.pendingPolarityRequestId >= 0
                && this.pendingPolarityContainerId == menu.containerId;
    }

    /**
     * 清理弹层选择与全部待回请求（催化 + 极性）；在菜单实例变化、切离/进入改装页、界面关闭时调用。
     * requestId 计数不回退，避免旧响应撞号被新请求误接收。
     */
    private void clearTransientState() {
        this.pendingCatalyzeRequestId = -1;
        this.pendingCatalyzeContainerId = -1;
        this.pendingPolarityRequestId = -1;
        this.pendingPolarityContainerId = -1;
        this.pendingPolarityTarget = ModdingPolarity.NONE;
        this.chooser = null;
    }

    // ================================================================== 实时只读快照

    /**
     * 一帧用的只读视图：武器状态、菜单已安装改装位快照、容量公式汇总、玩家主背包 36 格催化剂持有数。
     * 全部实时读取，不缓存跨帧、不写任何 NBT。
     */
    private record HudSnapshot(WeaponModdingState state, ModdingCapacity.Summary summary,
                               long catalystCount, ItemStack[] installed, NativeHostAdapter.HostView nativeView) {
        ModdingPolarity polarity(int ordinal) {
            if (nativeView == null) return ModdingSlots.slotPolarity(state, ordinal);
            return ordinal < nativeView.slots().size() ? nativeView.slots().get(ordinal).polarity() : ModdingPolarity.NONE;
        }
    }

    private HudSnapshot snapshot(TeshinShopMenu menu) {
        ItemStack weapon = menu.panelStack();
        long catalystCount = 0L;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            var material = menu.nativeActive() ? menu.panelCatalyzeMaterial() : LibContent.OROKIN_CATALYST.get();
            catalystCount = ModdingMaterials.count(minecraft.player.getInventory().items, material);
        }
        if (local != null) {
            var view = local.adapter().inspect(weapon.copy());
            var quotes = view.slots().stream().map(NativeHostAdapter.SlotView::quote).toArray(ModdingCapacity.SlotQuote[]::new);
            var installed = view.slots().stream().map(NativeHostAdapter.SlotView::card).toArray(ItemStack[]::new);
            var summary = new ModdingCapacity.Summary(view.used(), view.capacity(), view.catalyzed(),
                    view.used() > view.capacity(), quotes, false, view.status() == NativeHostAdapter.Status.OK);
            return new HudSnapshot(null, summary, catalystCount, installed, view);
        }
        ItemStack[] installed = new ItemStack[WeaponMods.slotCount()];
        for (int i = 0; i < installed.length; i++) installed[i] = menu.installedMod(i);
        return new HudSnapshot(ModdingStateNbt.read(weapon), ModdingCapacity.summarize(weapon, installed),
                catalystCount, installed, null);
    }

}
